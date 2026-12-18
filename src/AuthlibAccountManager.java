import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.swing.ImageIcon;

public final class AuthlibAccountManager {
    private static final String INJECTOR_METADATA_URL = "https://authlib-injector.yushi.moe/artifact/latest.json";
    private static final String INJECTOR_HOST = "authlib-injector.yushi.moe";
    private static final int MAX_RESPONSE_BYTES = 4 * 1024 * 1024;
    private static final int MAX_INJECTOR_BYTES = 20 * 1024 * 1024;

    private AuthlibAccountManager() {}

    public static Session authenticate(String server, String username, char[] password) throws Exception {
        String baseUrl = normalizeServer(server);
        String accountName = username == null ? "" : username.trim();
        if (accountName.isEmpty()) throw new IllegalArgumentException("Enter the account name.");
        if (password == null || password.length == 0) throw new IllegalArgumentException("Enter the account password.");

        JsonObject metadata = getServerMetadata(baseUrl);
        List<String> skinDomains = readSkinDomains(metadata);

        String passwordValue = new String(password);
        JsonObject request = new JsonObject();
        JsonObject agent = new JsonObject();
        agent.addProperty("name", "Minecraft");
        agent.addProperty("version", 1);
        request.add("agent", agent);
        request.addProperty("username", accountName);
        request.addProperty("password", passwordValue);
        request.addProperty("clientToken", UUID.randomUUID().toString());
        request.addProperty("requestUser", true);
        JsonObject response = postJson(baseUrl + "/authserver/authenticate", request);
        JsonObject profile = response.has("selectedProfile") && response.get("selectedProfile").isJsonObject()
            ? response.getAsJsonObject("selectedProfile") : null;
        if (profile == null || !profile.has("id") || !profile.has("name") || !response.has("accessToken")) {
            throw new IOException("The authentication server response did not contain a selected game profile.");
        }
        String uuid = normalizeUuid(profile.get("id").getAsString());
        return new Session(baseUrl, profile.get("name").getAsString(), uuid,
            response.get("accessToken").getAsString(),
            response.has("clientToken") ? response.get("clientToken").getAsString() : "",
            skinDomains, null);
    }

    private static JsonObject getServerMetadata(String baseUrl) throws Exception {
        Exception rootFailure;
        try {
            JsonObject metadata = getJson(baseUrl);
            if (isServerMetadata(metadata)) return metadata;
            rootFailure = new IOException("The authentication server root did not contain Yggdrasil metadata.");
        } catch (Exception ex) {
            rootFailure = ex;
        }

        try {
            JsonObject metadata = getJson(baseUrl + "/.well-known/yggdrasil");
            if (isServerMetadata(metadata)) return metadata;
            throw new IOException("The .well-known endpoint did not contain Yggdrasil metadata.");
        } catch (Exception ex) {
            ex.addSuppressed(rootFailure);
            throw ex;
        }
    }

    private static boolean isServerMetadata(JsonObject metadata) {
        return metadata.has("meta") && metadata.get("meta").isJsonObject();
    }

    public static Session createOfflineSession(String username, File skinFile, File capeFile,
                                               String model) throws Exception {
        String accountName = username == null ? "" : username.trim();
        if (accountName.isEmpty()) throw new IllegalArgumentException("离线玩家名不能为空。");
        String uuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + accountName).getBytes(StandardCharsets.UTF_8)).toString();
        OfflineProfileServer localServer = OfflineProfileServer.start(accountName, uuid, skinFile, capeFile, model);
        return new Session(localServer.getBaseUrl(), accountName, uuid, localServer.getToken(),
            localServer.getToken(), Collections.singletonList("127.0.0.1"), localServer);
    }

    public static ImageIcon loadAvatar(Session session, int size) throws Exception {
        JsonObject profile = getJson(session.serverUrl + "/sessionserver/session/minecraft/profile/"
            + session.uuid.replace("-", ""));
        if (!profile.has("properties") || !profile.get("properties").isJsonArray()) return null;

        String textureValue = null;
        for (JsonElement element : profile.getAsJsonArray("properties")) {
            if (element.isJsonObject()) {
                JsonObject property = element.getAsJsonObject();
                if (property.has("name") && "textures".equals(property.get("name").getAsString())
                        && property.has("value")) {
                    textureValue = property.get("value").getAsString();
                    break;
                }
            }
        }
        if (textureValue == null) return null;

        JsonObject textureData = JsonParser.parseString(
            new String(Base64.getDecoder().decode(textureValue), StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject textures = textureData.has("textures") ? textureData.getAsJsonObject("textures") : null;
        JsonObject skin = textures != null && textures.has("SKIN") && textures.get("SKIN").isJsonObject()
            ? textures.getAsJsonObject("SKIN") : null;
        if (skin == null || !skin.has("url")) return null;

        URI skinUri = URI.create(skin.get("url").getAsString());
        if (!"https".equalsIgnoreCase(skinUri.getScheme()) || !isAllowedSkinHost(skinUri.getHost(), session.skinDomains)) {
            throw new IOException("The skin URL is not hosted on a domain declared by the authentication server.");
        }
        URL skinUrl = skinUri.toURL();
        HttpURLConnection skinConnection = openConnection(skinUrl);
        BufferedImage skinImage;
        try {
            int status = skinConnection.getResponseCode();
            if (status < 200 || status >= 300) throw new IOException("Could not download player skin (HTTP " + status + ").");
            try (InputStream input = skinConnection.getInputStream()) {
                skinImage = decodeSkin(readBounded(input, MAX_RESPONSE_BYTES));
            }
        } finally {
            skinConnection.disconnect();
        }
        if (skinImage == null || skinImage.getWidth() < 16 || skinImage.getHeight() < 16
                || skinImage.getWidth() > 1024 || skinImage.getHeight() > 1024) {
            throw new IOException("The authentication server returned an invalid skin image.");
        }
        return OfflineSkinManager.createAvatarIcon(skinImage, size);
    }

    public static File ensureInjectorJar(File minecraftDirectory) throws Exception {
        File cached = findCachedInjector(minecraftDirectory);
        if (cached != null) {
            LauncherActivityLog.info("[账户] 使用已缓存的 authlib-injector：" + cached.getName());
            return cached;
        }

        JsonObject metadata = getJson(INJECTOR_METADATA_URL);
        String downloadUrl = metadata.get("download_url").getAsString();
        String expectedHash = metadata.getAsJsonObject("checksums").get("sha256").getAsString().toLowerCase(Locale.ROOT);
        String version = metadata.get("version").getAsString();
        URI uri = URI.create(downloadUrl);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || !INJECTOR_HOST.equalsIgnoreCase(uri.getHost())
                || !expectedHash.matches("[0-9a-f]{64}") || !version.matches("[0-9A-Za-z._-]+")) {
            throw new IOException("The authlib-injector release metadata is invalid.");
        }

        File directory = new File(minecraftDirectory, "libraries/org/to2mbn/authlib-injector/" + version);
        Files.createDirectories(directory.toPath());
        File target = new File(directory, "authlib-injector-" + version + ".jar");
        if (target.isFile() && expectedHash.equals(sha256(target))) return target;

        File temporary = File.createTempFile("authlib-injector-", ".part", directory);
        try {
            downloadBounded(uri.toURL(), temporary, MAX_INJECTOR_BYTES);
            if (!expectedHash.equals(sha256(temporary))) {
                throw new IOException("The authlib-injector download failed its SHA-256 integrity check.");
            }
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return target;
        } finally {
            Files.deleteIfExists(temporary.toPath());
        }
    }

    private static File findCachedInjector(File minecraftDirectory) {
        File root = new File(minecraftDirectory, "libraries/org/to2mbn/authlib-injector");
        File[] versions = root.listFiles(File::isDirectory);
        if (versions == null) return null;
        java.util.Arrays.sort(versions,
            (left, right) -> right.getName().compareToIgnoreCase(left.getName()));
        for (File versionDirectory : versions) {
            File candidate = new File(versionDirectory,
                "authlib-injector-" + versionDirectory.getName() + ".jar");
            if (!candidate.isFile() || candidate.length() <= 0
                    || candidate.length() > MAX_INJECTOR_BYTES) continue;
            try (JarFile jar = new JarFile(candidate)) {
                Manifest manifest = jar.getManifest();
                if (manifest == null) continue;
                java.util.jar.Attributes attributes = manifest.getMainAttributes();
                String title = attributes.getValue("Implementation-Title");
                String version = attributes.getValue("Implementation-Version");
                String premain = attributes.getValue("Premain-Class");
                if ("authlib-injector".equalsIgnoreCase(title)
                        && version != null && version.equals(versionDirectory.getName())
                        && "moe.yushi.authlibinjector.Premain".equals(premain)
                        && jar.getJarEntry(premain.replace('.', '/') + ".class") != null) {
                    return candidate;
                }
            } catch (IOException ex) {
                LauncherActivityLog.warning("[账户] 忽略无效的 authlib-injector 缓存 "
                    + candidate.getAbsolutePath() + "：" + ex.getMessage());
            }
        }
        return null;
    }

    private static String normalizeServer(String value) {
        String input = value == null ? "" : value.trim();
        if (input.isEmpty()) throw new IllegalArgumentException("Enter the authentication server address.");
        URI uri = URI.create(input.contains("://") ? input : "https://" + input);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null) {
            throw new IllegalArgumentException("Use a valid HTTPS authentication server address.");
        }
        String path = uri.getPath() == null ? "" : uri.getPath().replaceAll("/+$", "");
        return "https://" + uri.getAuthority() + path;
    }

    private static JsonObject getJson(String address) throws Exception {
        URL current = new URL(address);
        URL original = current;
        for (int redirects = 0; redirects <= 3; redirects++) {
            HttpURLConnection connection = openConnection(current);
            connection.setRequestMethod("GET");
            int status = connection.getResponseCode();
            if (status >= 300 && status < 400) {
                String location = connection.getHeaderField("Location");
                connection.disconnect();
                if (redirects == 3 || location == null) {
                    throw new IOException("Authentication server returned too many or invalid redirects.");
                }
                URL redirected = new URL(current, location);
                if (!"https".equalsIgnoreCase(redirected.getProtocol())
                        || !original.getHost().equalsIgnoreCase(redirected.getHost())
                        || effectivePort(original) != effectivePort(redirected)) {
                    throw new IOException("Authentication metadata redirected outside the configured HTTPS server.");
                }
                current = redirected;
            } else {
                return readJsonResponse(connection);
            }
        }
        throw new IOException("Authentication metadata redirect handling failed.");
    }

    private static int effectivePort(URL url) {
        return url.getPort() == -1 ? url.getDefaultPort() : url.getPort();
    }

    private static JsonObject postJson(String address, JsonObject request) throws Exception {
        HttpURLConnection connection = openConnection(new URL(address));
        connection.setRequestMethod("POST");
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        byte[] body = request.toString().getBytes(StandardCharsets.UTF_8);
        connection.setFixedLengthStreamingMode(body.length);
        try (java.io.OutputStream output = connection.getOutputStream()) {
            output.write(body);
        }
        return readJsonResponse(connection);
    }

    private static HttpURLConnection openConnection(URL url) throws IOException {
        if (!"https".equalsIgnoreCase(url.getProtocol())) throw new IOException("Only HTTPS authentication endpoints are allowed.");
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(30000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("User-Agent", "Xiaolizi-Launcher/1.0");
        return connection;
    }

    private static JsonObject readJsonResponse(HttpURLConnection connection) throws Exception {
        try {
            int status = connection.getResponseCode();
            InputStream response = status >= 200 && status < 300 ? connection.getInputStream() : connection.getErrorStream();
            byte[] data = response == null ? new byte[0] : readBounded(response, MAX_RESPONSE_BYTES);
            if (status < 200 || status >= 300) {
                String detail = new String(data, StandardCharsets.UTF_8);
                throw new IOException("Authentication server returned HTTP " + status
                    + (detail.isEmpty() ? "." : ": " + detail.substring(0, Math.min(detail.length(), 300))));
            }
            return JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
        } finally {
            connection.disconnect();
        }
    }

    private static List<String> readSkinDomains(JsonObject metadata) throws IOException {
        List<String> domains = new ArrayList<>();
        if (metadata.has("skinDomains") && metadata.get("skinDomains").isJsonArray()) {
            for (JsonElement domain : metadata.getAsJsonArray("skinDomains")) {
                if (!domain.isJsonPrimitive()) continue;
                String value = domain.getAsString().trim().toLowerCase(Locale.ROOT);
                if (value.matches("[a-z0-9.-]+") && !value.startsWith(".") && !value.endsWith(".")) domains.add(value);
            }
        }
        return Collections.unmodifiableList(domains);
    }

    private static BufferedImage decodeSkin(byte[] bytes) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(new java.io.ByteArrayInputStream(bytes))) {
            if (input == null) throw new IOException("The authentication server returned an invalid skin image.");
            java.util.Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException("The authentication server returned an unsupported skin image.");
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 16 || height < 16 || width > 1024 || height > 1024) {
                    throw new IOException("The authentication server returned an invalid skin image.");
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        }
    }

    private static boolean isAllowedSkinHost(String host, List<String> domains) {
        if (host == null) return false;
        String candidate = host.toLowerCase(Locale.ROOT);
        for (String domain : domains) {
            if (candidate.equals(domain) || candidate.endsWith("." + domain)) return true;
        }
        return false;
    }

    private static String normalizeUuid(String value) throws IOException {
        String hex = value.replace("-", "");
        if (!hex.matches("(?i)[0-9a-f]{32}")) throw new IOException("The authentication server returned an invalid profile UUID.");
        return hex.substring(0, 8) + "-" + hex.substring(8, 12) + "-" + hex.substring(12, 16) + "-"
            + hex.substring(16, 20) + "-" + hex.substring(20);
    }

    private static void downloadBounded(URL url, File target, int maximumBytes) throws IOException {
        HttpURLConnection connection = openConnection(url);
        try {
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) throw new IOException("Could not download authlib-injector (HTTP " + status + ").");
            try (InputStream input = connection.getInputStream();
                 java.io.OutputStream output = Files.newOutputStream(target.toPath())) {
                byte[] buffer = new byte[8192];
                int total = 0;
                int count;
                while ((count = input.read(buffer)) != -1) {
                    total += count;
                    if (total > maximumBytes) throw new IOException("The authlib-injector download exceeds the permitted size.");
                    output.write(buffer, 0, count);
                }
            }
        } finally {
            connection.disconnect();
        }
    }

    private static byte[] readBounded(InputStream input, int maximumBytes) throws IOException {
        try (InputStream source = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int count;
            while ((count = source.read(buffer)) != -1) {
                total += count;
                if (total > maximumBytes) throw new IOException("Authentication server response is too large.");
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        }
    }

    private static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = Files.newInputStream(file.toPath())) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
        }
        StringBuilder result = new StringBuilder();
        for (byte value : digest.digest()) result.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        return result.toString();
    }

    /** 正版（微软）会话：不走 authlib-injector，直接把 MSA 令牌交给游戏。 */
    public static Session createMicrosoftSession(String username, String uuid, String accessToken) {
        return new Session(null, username, uuid, accessToken, null, java.util.Collections.emptyList(), null);
    }

    public static final class Session {
        public final String serverUrl;
        public final String username;
        public final String uuid;
        public final String accessToken;
        public final String clientToken;
        private final List<String> skinDomains;
        public final OfflineProfileServer localProfileServer;

        public boolean isMicrosoft() { return serverUrl == null && accessToken != null && !accessToken.isEmpty(); }

        private Session(String serverUrl, String username, String uuid, String accessToken,
                        String clientToken, List<String> skinDomains,
                        OfflineProfileServer localProfileServer) {
            this.serverUrl = serverUrl;
            this.username = username;
            this.uuid = uuid;
            this.accessToken = accessToken;
            this.clientToken = clientToken;
            this.skinDomains = skinDomains;
            this.localProfileServer = localProfileServer;
        }
    }
}
