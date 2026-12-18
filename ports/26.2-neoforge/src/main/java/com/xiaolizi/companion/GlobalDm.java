package com.xiaolizi.companion;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.lang.reflect.Type;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * 跨世界私信：不依赖游戏服务器，也不自建服务器。
 *
 * <p>消息用 AES-GCM 在客户端加密，只把密文发到免费的公共 MQTT 中转
 * （broker.emqx.io）。每个人的收件主题由私信号哈希得到，broker 看不到明文，
 * 也不知道私信号本身。QoS1 + cleanSession=false，对方离线时 broker 会先排队，
 * 上线后补收。</p>
 */
public final class GlobalDm {

    private static final String HOST = "broker.emqx.io";
    private static final int TLS_PORT = 8883;
    private static final int PLAIN_PORT = 1883;
    private static final String TOPIC_PREFIX = "xl/dm/v1/";
    private static final int MAX_HISTORY = 300;
    private static final int MAX_TEXT = 500;

    private static final Object LOCK = new Object();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Set<String> SEEN = Collections.synchronizedSet(new HashSet<>());

    private static Data data = new Data();
    private static Mqtt mqtt;
    private static volatile boolean started;
    private static String handle = "";

    private GlobalDm() {
    }

    // ------------------------------------------------------------------ 对外

    public static void init() {
        if (started) return;
        synchronized (LOCK) {
            if (started) return;
            started = true;
            Minecraft mc = Minecraft.getInstance();
            load(mc);
            ensureHandle(mc);
            mqtt = new Mqtt();
            Thread thread = new Thread(() -> {
                while (true) {
                    try {
                        if (!mqtt.connected()) mqtt.connect();
                    } catch (Throwable ignored) {
                    }
                    try {
                        Thread.sleep(12000L);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }, "xl-dm-mqtt");
            thread.setDaemon(true);
            thread.start();
        }
    }

    public static String mine() {
        init();
        return handle;
    }

    public static String status() {
        init();
        return mqtt != null && mqtt.connected() ? "已连接 · 免费中转" : "连接中…";
    }

    public static List<String> contacts() {
        init();
        synchronized (LOCK) {
            List<String> list = new ArrayList<>(data.chats.keySet());
            list.sort(String.CASE_INSENSITIVE_ORDER);
            return list;
        }
    }

    public static List<Msg> history(String peer) {
        init();
        String key = normalize(peer);
        synchronized (LOCK) {
            List<Msg> list = data.chats.get(key);
            return list == null ? List.of() : new ArrayList<>(list);
        }
    }

    public static int unread(String peer) {
        init();
        return data.unread.getOrDefault(normalize(peer), 0);
    }

    public static void markRead(String peer) {
        init();
        synchronized (LOCK) {
            data.unread.remove(normalize(peer));
            save();
        }
    }

    public static void addContact(String raw) {
        init();
        String key = normalize(raw);
        if (key.isEmpty()) return;
        synchronized (LOCK) {
            data.chats.computeIfAbsent(key, k -> new ArrayList<>());
            save();
        }
    }

    public static String lastLine(String peer) {
        init();
        synchronized (LOCK) {
            List<Msg> list = data.chats.get(normalize(peer));
            if (list == null || list.isEmpty()) return "还没有消息";
            Msg last = list.get(list.size() - 1);
            return (last.out ? "我：" : "") + last.text;
        }
    }

    public static long lastTime(String peer) {
        init();
        synchronized (LOCK) {
            List<Msg> list = data.chats.get(normalize(peer));
            return list == null || list.isEmpty() ? 0L : list.get(list.size() - 1).ts;
        }
    }

    /** 返回 false 表示私信号不合法或收件人是自己。 */
    public static boolean send(String rawPeer, String text) {
        init();
        String peer = normalize(rawPeer);
        String body = text == null ? "" : text.trim();
        if (peer.isEmpty() || body.isEmpty() || peer.equals(handle)) return false;
        if (body.length() > MAX_TEXT) body = body.substring(0, MAX_TEXT);

        Msg msg = new Msg();
        msg.id = UUID.randomUUID().toString();
        msg.from = handle;
        msg.to = peer;
        msg.text = body;
        msg.ts = System.currentTimeMillis();
        msg.out = true;

        synchronized (LOCK) {
            append(peer, msg);
            data.chats.computeIfAbsent(peer, k -> new ArrayList<>());
            save();
        }
        try {
            byte[] payload = encrypt(peer, GSON.toJson(msg));
            mqtt.publish(topic(peer), payload);
        } catch (Throwable t) {
            // 发不出去也保留在本地，重连后补发
            mqtt.enqueue(topic(peer), encryptedOrEmpty(peer, msg));
        }
        return true;
    }

    public static String normalize(String raw) {
        if (raw == null) return "";
        String s = raw.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
        if (s.length() > 24) s = s.substring(0, 24);
        return s;
    }

    static String topicFor(String peer) {
        return topic(normalize(peer));
    }

    // -------------------------------------------------------------- 生命周期

    private static void ensureHandle(Minecraft mc) {
        if (data.handle == null || data.handle.isBlank()) {
            String name = mc.getUser() == null ? "" : mc.getUser().getName();
            String base = normalize(name);
            if (base.isEmpty() || base.equals("player")) {
                base = "p" + Integer.toHexString(name == null ? 0 : name.hashCode());
            }
            data.handle = base;
            save();
        }
        handle = data.handle;
    }

    private static Path file() {
        Minecraft mc = Minecraft.getInstance();
        return mc.gameDirectory.toPath().resolve("config").resolve("xiaolizi-dm.json");
    }

    private static void load(Minecraft mc) {
        try {
            Path path = file();
            if (!Files.isRegularFile(path)) return;
            Data loaded = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), Data.class);
            if (loaded != null) data = loaded;
            if (data.chats == null) data.chats = new HashMap<>();
            if (data.unread == null) data.unread = new HashMap<>();
            for (List<Msg> list : data.chats.values()) {
                if (list == null) continue;
                for (Msg msg : list) {
                    if (msg != null && msg.id != null) SEEN.add(msg.id);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    static void save() {
        synchronized (LOCK) {
            try {
                Path path = file();
                Files.createDirectories(path.getParent());
                Files.writeString(path, GSON.toJson(data), StandardCharsets.UTF_8);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void append(String peer, Msg msg) {
        List<Msg> list = data.chats.computeIfAbsent(peer, k -> new ArrayList<>());
        list.add(msg);
        while (list.size() > MAX_HISTORY) list.remove(0);
    }

    // ---------------------------------------------------------------- 收消息

    private static void incoming(byte[] payload) {
        try {
            Msg msg = GSON.fromJson(decrypt(handle, payload), Msg.class);
            if (msg == null || msg.from == null || msg.text == null) return;
            if (!handle.equals(normalize(msg.to))) return;
            if (!SEEN.add(msg.id)) return;
            String peer = normalize(msg.from);
            if (peer.isEmpty()) return;
            msg.out = false;
            synchronized (LOCK) {
                append(peer, msg);
                data.unread.merge(peer, 1, Integer::sum);
                save();
            }
            notify(msg);
        } catch (Throwable ignored) {
        }
    }

    private static void notify(Msg msg) {
        Minecraft mc = Minecraft.getInstance();
        String line = "§a[私信] §f" + msg.from + "§7: §f" + msg.text;
        mc.execute(() -> {
            try {
                if (mc.gui != null) mc.gui.chatListener().handleSystemMessage(Component.literal(line), false);
            } catch (Throwable ignored) {
            }
        });
    }

    // ------------------------------------------------------------------ 加密

    private static byte[] key(String peer) throws Exception {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        return sha.digest(("xiaolizi-dm-v1|" + normalize(peer)).getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] encrypt(String peer, String json) throws Exception {
        byte[] iv = new byte[12];
        RANDOM.nextBytes(iv);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key(peer), "AES"), new GCMParameterSpec(128, iv));
        byte[] body = cipher.doFinal(json.getBytes(StandardCharsets.UTF_8));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(1);
        out.write(iv);
        out.write(body);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray())
                .getBytes(StandardCharsets.US_ASCII);
    }

    private static String decrypt(String peer, byte[] payload) throws Exception {
        byte[] raw = Base64.getUrlDecoder().decode(new String(payload, StandardCharsets.US_ASCII).trim());
        if (raw.length < 1 + 12 + 16 || raw[0] != 1) throw new IOException("bad payload");
        byte[] iv = new byte[12];
        System.arraycopy(raw, 1, iv, 0, 12);
        byte[] body = new byte[raw.length - 13];
        System.arraycopy(raw, 13, body, 0, body.length);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key(peer), "AES"), new GCMParameterSpec(128, iv));
        return new String(cipher.doFinal(body), StandardCharsets.UTF_8);
    }

    private static byte[] encryptedOrEmpty(String peer, Msg msg) {
        try {
            return encrypt(peer, GSON.toJson(msg));
        } catch (Throwable t) {
            return new byte[0];
        }
    }

    private static String topic(String peer) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] hash = sha.digest(("xiaolizi-dm-topic-v1|" + normalize(peer)).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(TOPIC_PREFIX);
            for (int i = 0; i < 12; i++) sb.append(String.format("%02x", hash[i]));
            return sb.toString();
        } catch (Throwable t) {
            return TOPIC_PREFIX + Integer.toHexString(normalize(peer).hashCode());
        }
    }

    // ------------------------------------------------------------------ 模型

    public static final class Msg {
        public String id;
        public String from;
        public String to;
        public String text;
        public long ts;
        public boolean out;
    }

    public static final class Data {
        public String handle;
        public Map<String, List<Msg>> chats = new HashMap<>();
        public Map<String, Integer> unread = new HashMap<>();
    }

    // ------------------------------------------------------------------ MQTT

    private static final class Mqtt {
        private final Object writeLock = new Object();
        private final ConcurrentLinkedDeque<Object[]> pending = new ConcurrentLinkedDeque<>();
        private Socket socket;
        private DataInputStream in;
        private DataOutputStream out;
        private volatile boolean connected;
        private int packetId = 1;
        private Thread reader;

        boolean connected() {
            return connected;
        }

        void enqueue(String topic, byte[] payload) {
            if (payload == null || payload.length == 0) return;
            pending.addLast(new Object[]{topic, payload});
        }

        synchronized void connect() {
            if (connected) return;
            close();
            Socket s = null;
            try {
                s = tls();
            } catch (Throwable tlsError) {
                try {
                    s = plain();
                } catch (Throwable plainError) {
                    close();
                    return;
                }
            }
            try {
                s.setSoTimeout(76000);
                s.setTcpNoDelay(true);
                in = new DataInputStream(s.getInputStream());
                out = new DataOutputStream(s.getOutputStream());
                socket = s;
                writeConnect();
                Packet ack = readPacket(in);
                if (ack == null || ack.type != 2 || ack.body.length < 2 || (ack.body[1] & 0xFF) != 0) {
                    close();
                    return;
                }
                boolean session = (ack.body[0] & 1) != 0;
                connected = true;
                if (!session) subscribe();
                startReader();
                drain();
            } catch (Throwable t) {
                close();
            }
        }

        private Socket tls() throws IOException {
            SSLSocket ssl = (SSLSocket) SSLSocketFactory.getDefault().createSocket();
            ssl.connect(new InetSocketAddress(HOST, TLS_PORT), 8000);
            ssl.setSoTimeout(8000);
            ssl.startHandshake();
            ssl.setSoTimeout(76000);
            return ssl;
        }

        private Socket plain() throws IOException {
            Socket s = new Socket();
            s.connect(new InetSocketAddress(HOST, PLAIN_PORT), 8000);
            return s;
        }

        private void writeConnect() throws IOException {
            byte[] id = clientId().getBytes(StandardCharsets.UTF_8);
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            body.write(u16(4));
            body.write("MQTT".getBytes(StandardCharsets.US_ASCII));
            body.write(4);      // MQTT 3.1.1
            body.write(0);      // cleanSession = false
            body.write(u16(60));
            body.write(u16(id.length));
            body.write(id);
            write(0x10, body.toByteArray());
        }

        private void subscribe() throws IOException {
            int id = nextId();
            byte[] t = topic(handle).getBytes(StandardCharsets.US_ASCII);
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            body.write(u16(id));
            body.write(u16(t.length));
            body.write(t);
            body.write(1);
            write(0x82, body.toByteArray());
        }

        synchronized void publish(String topic, byte[] payload) {
            if (!connected) {
                enqueue(topic, payload);
                return;
            }
            try {
                writePublish(topic, payload);
            } catch (IOException e) {
                enqueue(topic, payload);
                close();
            }
        }

        private void writePublish(String topic, byte[] payload) throws IOException {
            int id = nextId();
            byte[] t = topic.getBytes(StandardCharsets.US_ASCII);
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            body.write(u16(t.length));
            body.write(t);
            body.write(u16(id));
            body.write(payload);
            write(0x32, body.toByteArray());
        }

        private void drain() {
            while (!pending.isEmpty()) {
                Object[] item = pending.pollFirst();
                try {
                    writePublish((String) item[0], (byte[]) item[1]);
                } catch (IOException e) {
                    pending.addFirst(item);
                    close();
                    return;
                }
            }
        }

        private void startReader() {
            reader = new Thread(() -> {
                try {
                    while (connected) {
                        Packet p;
                        try {
                            p = readPacket(in);
                        } catch (SocketTimeoutException timeout) {
                            ping();
                            continue;
                        }
                        if (p == null) break;
                        handle(p);
                    }
                } catch (Throwable ignored) {
                } finally {
                    close();
                }
            }, "xl-dm-reader");
            reader.setDaemon(true);
            reader.start();
        }

        private void handle(Packet p) throws IOException {
            if (p.type == 3) {
                int qos = (p.header >> 1) & 3;
                int len = u16read(p.body, 0);
                String topic = new String(p.body, 2, len, StandardCharsets.US_ASCII);
                int pos = 2 + len;
                int id = 0;
                if (qos > 0) {
                    id = u16read(p.body, pos);
                    pos += 2;
                }
                byte[] payload = new byte[p.body.length - pos];
                System.arraycopy(p.body, pos, payload, 0, payload.length);
                boolean retain = (p.header & 1) != 0;
                if (qos > 0) puback(id);
                if (!retain && topic.equals(topic(handle))) incoming(payload);
            }
        }

        private void ping() throws IOException {
            write(0xC0, new byte[0]);
        }

        private void puback(int id) throws IOException {
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            body.write(u16(id));
            write(0x40, body.toByteArray());
        }

        private int nextId() {
            packetId = packetId >= 65535 ? 1 : packetId + 1;
            return packetId;
        }

        private void write(int type, byte[] body) throws IOException {
            synchronized (writeLock) {
                if (out == null) throw new IOException("not connected");
                out.write(type);
                writeVarInt(out, body.length);
                out.write(body);
                out.flush();
            }
        }

        private void close() {
            connected = false;
            try {
                if (socket != null) socket.close();
            } catch (Throwable ignored) {
            }
            socket = null;
            in = null;
            out = null;
        }

        private String clientId() {
            String h = topic(handle).substring(TOPIC_PREFIX.length());
            return "xlz-" + h.substring(0, Math.min(16, h.length()));
        }

        private Packet readPacket(DataInputStream input) throws IOException {
            int header = input.readUnsignedByte();
            int remaining = readVarInt(input);
            byte[] body = new byte[remaining];
            input.readFully(body);
            return new Packet(header, body);
        }
    }

    private static final class Packet {
        final int header;
        final byte[] body;
        final int type;

        Packet(int header, byte[] body) {
            this.header = header;
            this.body = body;
            this.type = header >> 4;
        }
    }

    // ------------------------------------------------------------- MQTT 编码

    private static int readVarInt(DataInputStream in) throws IOException {
        int multiplier = 1;
        int value = 0;
        int count = 0;
        while (true) {
            int b = in.readUnsignedByte();
            value += (b & 127) * multiplier;
            if ((b & 128) == 0) return value;
            multiplier *= 128;
            if (++count > 4) throw new IOException("bad remaining length");
        }
    }

    private static void writeVarInt(DataOutputStream out, int value) throws IOException {
        do {
            int b = value & 127;
            value >>>= 7;
            if (value > 0) b |= 128;
            out.write(b);
        } while (value > 0);
    }

    private static byte[] u16(int value) {
        return new byte[]{(byte) ((value >>> 8) & 0xFF), (byte) (value & 0xFF)};
    }

    private static int u16read(byte[] data, int offset) {
        if (offset + 1 >= data.length) return 0;
        return ((data[offset] & 0xFF) << 8) | (data[offset + 1] & 0xFF);
    }
}
