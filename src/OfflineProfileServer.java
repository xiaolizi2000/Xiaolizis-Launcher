import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.Executors;

public final class OfflineProfileServer implements AutoCloseable {
    private static final int MAX_REQUEST_BYTES = 64 * 1024;
    private final HttpServer server;
    private final String baseUrl;
    private final String username;
    private final String uuid;
    private final String token;
    private final byte[] skin;
    private final byte[] cape;
    private final String model;
    private final KeyPair signingKey;

    private OfflineProfileServer(HttpServer server, String username, String uuid,
                                 byte[] skin, byte[] cape, String model, KeyPair signingKey) {
        this.server = server;
        this.baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        this.username = username;
        this.uuid = uuid.replace("-", "");
        this.token = UUID.randomUUID().toString().replace("-", "");
        this.skin = skin;
        this.cape = cape;
        this.model = model;
        this.signingKey = signingKey;
        configureRoutes();
        server.setExecutor(Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable, "launcher-offline-profile");
            thread.setDaemon(true);
            return thread;
        }));
        server.start();
    }

    public static OfflineProfileServer start(String username, String uuid, File skinFile,
                                             File capeFile, String model) throws Exception {
        if (username == null || username.trim().isEmpty()) throw new IllegalArgumentException("离线玩家名不能为空。");
        if (skinFile == null && capeFile == null) throw new IllegalArgumentException("未选择自定义皮肤或披风。");
        byte[] skin = skinFile == null ? null : readBoundedImage(skinFile, false);
        byte[] cape = capeFile == null ? null : readBoundedImage(capeFile, true);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return new OfflineProfileServer(server, username.trim(), uuid, skin, cape,
            "slim".equalsIgnoreCase(model) ? "slim" : "default", generator.generateKeyPair());
    }

    private static byte[] readBoundedImage(File file, boolean cape) throws Exception {
        if (file.length() > 2 * 1024 * 1024) throw new IOException("皮肤或披风图片不能超过 2 MB。");
        if (cape) OfflineSkinManager.readCapeImage(file);
        else OfflineSkinManager.readSkinImage(file);
        return Files.readAllBytes(file.toPath());
    }

    public String getBaseUrl() { return baseUrl; }
    public String getUsername() { return username; }
    public String getUuid() { return uuid; }
    public String getToken() { return token; }

    private void configureRoutes() {
        server.createContext("/", exchange -> sendJson(exchange, 200, metadata()));
        server.createContext("/.well-known/yggdrasil", exchange -> sendJson(exchange, 200, metadata()));
        server.createContext("/authserver/authenticate", exchange -> {
            readRequest(exchange);
            JsonObject profile = profileSummary();
            JsonObject response = new JsonObject();
            response.addProperty("accessToken", token);
            response.addProperty("clientToken", token);
            response.add("selectedProfile", profile);
            JsonArray profiles = new JsonArray();
            profiles.add(profile);
            response.add("availableProfiles", profiles);
            sendJson(exchange, 200, response);
        });
        server.createContext("/authserver/refresh", exchange -> {
            readRequest(exchange);
            JsonObject response = new JsonObject();
            response.addProperty("accessToken", token);
            response.addProperty("clientToken", token);
            response.add("selectedProfile", profileSummary());
            sendJson(exchange, 200, response);
        });
        server.createContext("/authserver/validate", exchange -> {
            readRequest(exchange);
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        server.createContext("/authserver/invalidate", exchange -> sendEmpty(exchange, 204));
        server.createContext("/authserver/signout", exchange -> sendEmpty(exchange, 204));
        server.createContext("/sessionserver/session/minecraft/profile", exchange -> {
            String requested = exchange.getRequestURI().getPath();
            if (!requested.endsWith("/" + uuid)) {
                sendEmpty(exchange, 204);
                return;
            }
            JsonObject response;
            try {
                response = profileWithTextures();
            } catch (Exception ex) {
                sendJson(exchange, 500, errorResponse(ex.getMessage()));
                return;
            }
            sendJson(exchange, 200, response);
        });
        server.createContext("/sessionserver/session/minecraft/join", exchange -> {
            readRequest(exchange);
            sendEmpty(exchange, 204);
        });
        server.createContext("/sessionserver/session/minecraft/hasJoined", exchange ->
            sendJson(exchange, 200, profileSummary()));
        server.createContext("/skin.png", exchange -> sendImage(exchange, skin, "image/png"));
        server.createContext("/cape.png", exchange -> sendImage(exchange, cape, "image/png"));
    }

    private JsonObject metadata() {
        JsonObject response = new JsonObject();
        JsonObject meta = new JsonObject();
        meta.addProperty("serverName", "Xiaolizi Launcher Offline Profile");
        meta.addProperty("implementationName", "Xiaolizi Local Yggdrasil");
        meta.addProperty("implementationVersion", "1.0");
        response.add("meta", meta);
        String encodedKey = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
            .encodeToString(signingKey.getPublic().getEncoded());
        response.addProperty("signaturePublickey",
            "-----BEGIN PUBLIC KEY-----\n" + encodedKey + "\n-----END PUBLIC KEY-----");
        JsonArray domains = new JsonArray();
        domains.add("127.0.0.1");
        response.add("skinDomains", domains);
        return response;
    }

    private JsonObject profileSummary() {
        JsonObject profile = new JsonObject();
        profile.addProperty("id", uuid);
        profile.addProperty("name", username);
        return profile;
    }

    private JsonObject profileWithTextures() throws Exception {
        JsonObject profile = profileSummary();
        JsonArray properties = new JsonArray();
        JsonObject texturesProperty = new JsonObject();
        String value = encodedTextures();
        texturesProperty.addProperty("name", "textures");
        texturesProperty.addProperty("value", value);
        Signature signer = Signature.getInstance("SHA1withRSA");
        signer.initSign(signingKey.getPrivate());
        signer.update(value.getBytes(StandardCharsets.UTF_8));
        texturesProperty.addProperty("signature", Base64.getEncoder().encodeToString(signer.sign()));
        properties.add(texturesProperty);
        profile.add("properties", properties);
        return profile;
    }

    private JsonObject errorResponse(String message) {
        JsonObject error = new JsonObject();
        error.addProperty("error", "Internal Server Error");
        error.addProperty("errorMessage", message == null ? "Unable to provide offline profile." : message);
        return error;
    }

    private String encodedTextures() {
        JsonObject payload = new JsonObject();
        payload.addProperty("timestamp", System.currentTimeMillis());
        payload.addProperty("profileId", uuid);
        payload.addProperty("profileName", username);
        JsonObject textures = new JsonObject();
        if (skin != null) {
            JsonObject skinEntry = new JsonObject();
            skinEntry.addProperty("url", baseUrl + "/skin.png");
            JsonObject metadata = new JsonObject();
            if ("slim".equals(model)) metadata.addProperty("model", "slim");
            skinEntry.add("metadata", metadata);
            textures.add("SKIN", skinEntry);
        }
        if (cape != null) {
            JsonObject capeEntry = new JsonObject();
            capeEntry.addProperty("url", baseUrl + "/cape.png");
            textures.add("CAPE", capeEntry);
        }
        payload.add("textures", textures);
        return Base64.getEncoder().encodeToString(payload.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] readRequest(HttpExchange exchange) throws IOException {
        try (InputStream input = exchange.getRequestBody(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int total = 0;
            int count;
            while ((count = input.read(buffer)) != -1) {
                total += count;
                if (total > MAX_REQUEST_BYTES) throw new IOException("Request body is too large.");
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        }
    }

    private static void sendJson(HttpExchange exchange, int status, JsonObject response) throws IOException {
        byte[] body = response.toString().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, body.length);
        try (java.io.OutputStream output = exchange.getResponseBody()) {
            output.write(body);
        }
    }

    private static void sendImage(HttpExchange exchange, byte[] image, String contentType) throws IOException {
        if (image == null) {
            sendEmpty(exchange, 404);
            return;
        }
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(200, image.length);
        try (java.io.OutputStream output = exchange.getResponseBody()) {
            output.write(image);
        }
    }

    private static void sendEmpty(HttpExchange exchange, int status) throws IOException {
        exchange.sendResponseHeaders(status, -1);
        exchange.close();
    }

    @Override public void close() {
        server.stop(0);
    }
}
