import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Minecraft 服务器状态 ping（1.7+ 的 Server List Ping 协议）。
 *
 * <p>握手包 → status request → 读 JSON → ping/pong 测延迟。只发握手，不会真正进服，
 * 服务器列表里的 MMO 风格在线人数/图标就是这么来的。</p>
 */
public final class ServerPinger {

    private ServerPinger() {}

    public static final class Status {
        public boolean online;
        public String motd = "";
        public int onlinePlayers;
        public int maxPlayers;
        public String version = "";
        public int latency = -1;
        public int port = 25565;
        public String error = "";
        public String iconDataUrl;
    }

    /** host:port 拆分，缺省端口 25565。 */
    public static String[] split(String address) {
        String input = address == null ? "" : address.trim();
        if (input.isEmpty()) return new String[]{"", "25565"};
        // 支持 [ipv6]:port
        if (input.startsWith("[")) {
            int close = input.indexOf(']');
            if (close > 0) {
                String host = input.substring(1, close);
                String port = input.length() > close + 2 ? input.substring(close + 2) : "25565";
                return new String[]{host, port};
            }
        }
        int colon = input.lastIndexOf(':');
        if (colon > 0 && input.indexOf(':') == colon) {
            return new String[]{input.substring(0, colon), input.substring(colon + 1)};
        }
        return new String[]{input, "25565"};
    }

    public static Status ping(String address, int timeoutMillis) {
        Status status = new Status();
        String[] parts = split(address);
        String host = parts[0];
        int port;
        try { port = Integer.parseInt(parts[1]); } catch (Exception ex) { port = 25565; }
        if (host.isEmpty()) { status.error = "地址为空"; return status; }
        status.port = port;

        long start = System.nanoTime();
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), timeoutMillis);
            socket.setSoTimeout(timeoutMillis);
            OutputStream rawOut = socket.getOutputStream();
            DataOutputStream out = new DataOutputStream(rawOut);
            DataInputStream in = new DataInputStream(socket.getInputStream());

            ByteArrayOutputStream handshake = new ByteArrayOutputStream();
            DataOutputStream hs = new DataOutputStream(handshake);
            writeVarInt(hs, 0x00);
            writeVarInt(hs, 765);            // protocol version（1.20.4），状态查询对版本不敏感
            writeString(hs, host);
            hs.writeShort(port);
            writeVarInt(hs, 0x01);            // next state = status
            writeVarInt(out, handshake.size());
            out.write(handshake.toByteArray());
            out.flush();

            writeVarInt(out, 1);              // status request 长度
            writeVarInt(out, 0x00);
            out.flush();

            int length = readVarInt(in);
            if (length <= 0 || length > 2 * 1024 * 1024) throw new IOException("响应长度异常: " + length);
            int packetId = readVarInt(in);
            if (packetId != 0x00) throw new IOException("非预期包 id: " + packetId);
            String json = readString(in, length);
            status.latency = (int) ((System.nanoTime() - start) / 1_000_000L);
            parse(status, json);
            status.online = true;
            // 主动收尾 ping，避免服务器等我们超时
            try {
                writeVarInt(out, 9);
                writeVarInt(out, 0x01);
                out.writeLong(System.currentTimeMillis());
                out.flush();
            } catch (IOException ignored) {}
            return status;
        } catch (Exception ex) {
            status.online = false;
            status.error = ex.getClass().getSimpleName() + (ex.getMessage() == null ? "" : ": " + ex.getMessage());
            return status;
        }
    }

    private static void parse(Status status, String json) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            if (root.has("description")) status.motd = flattenMotd(root.get("description"));
            if (root.has("players") && root.get("players").isJsonObject()) {
                JsonObject players = root.getAsJsonObject("players");
                status.onlinePlayers = players.has("online") ? players.get("online").getAsInt() : 0;
                status.maxPlayers = players.has("max") ? players.get("max").getAsInt() : 0;
            }
            if (root.has("version") && root.get("version").isJsonObject()) {
                JsonObject version = root.getAsJsonObject("version");
                status.version = version.has("name") ? version.get("name").getAsString() : "";
            }
            if (root.has("favicon")) status.iconDataUrl = root.get("favicon").getAsString();
        } catch (Exception ex) {
            status.motd = "";
        }
    }

    /** MOTD 可能是字符串，也可能是 {text, extra[]} 结构，这里压平成纯文本。 */
    private static String flattenMotd(JsonElement element) {
        StringBuilder builder = new StringBuilder();
        flatten(element, builder);
        return builder.toString().trim();
    }

    private static void flatten(JsonElement element, StringBuilder builder) {
        if (element == null || element.isJsonNull()) return;
        if (element.isJsonPrimitive()) {
            builder.append(stripCodes(element.getAsString()));
            return;
        }
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) flatten(child, builder);
            return;
        }
        JsonObject object = element.getAsJsonObject();
        if (object.has("text")) builder.append(stripCodes(object.get("text").getAsString()));
        if (object.has("extra")) {
            JsonArray extra = object.getAsJsonArray("extra");
            for (JsonElement child : extra) flatten(child, builder);
        }
    }

    /** 去掉 §a 这种颜色/格式码。 */
    private static String stripCodes(String input) {
        if (input.indexOf('\u00a7') < 0) return input;
        StringBuilder builder = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '\u00a7') { i++; continue; }
            builder.append(c);
        }
        return builder.toString();
    }

    private static void writeVarInt(DataOutputStream out, int value) throws IOException {
        while (true) {
            int part = value & 0x7F;
            value >>>= 7;
            if (value != 0) out.write(part | 0x80); else { out.write(part); break; }
        }
    }

    private static int readVarInt(DataInputStream in) throws IOException {
        int value = 0, position = 0;
        while (true) {
            int read = in.read();
            if (read < 0) throw new IOException("连接被关闭");
            value |= (read & 0x7F) << position;
            if ((read & 0x80) == 0) return value;
            position += 7;
            if (position >= 35) throw new IOException("VarInt 过长");
        }
    }

    private static void writeString(DataOutputStream out, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        writeVarInt(out, bytes.length);
        out.write(bytes);
    }

    private static String readString(DataInputStream in, int packetLength) throws IOException {
        int length = readVarInt(in);
        if (length < 0 || length > packetLength + 4) throw new IOException("字符串长度异常: " + length);
        byte[] bytes = new byte[length];
        in.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
