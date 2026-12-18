import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/**
 * 微软账号（Minecraft 正版）登录：OAuth 2.0 设备码流程。
 *
 * 链路：Microsoft 设备码 → 用户浏览器授权 → MSA token → Xbox Live → XSTS → Minecraft Services。
 * 不依赖任何第三方 SDK，官方公开接口即可；clientId 可在 launcher.properties 的 msa.clientId 覆盖。
 */
public final class MicrosoftAuth {

    /** 公开的 Xbox Live 客户端 ID，设备码流程可用；可用 msa.clientId 覆盖。 */
    public static final String DEFAULT_CLIENT_ID = "00000000402b5328";
    private static final String SCOPE = "XboxLive.signin offline_access";
    private static final String DEVICE_CODE_URL = "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode";
    private static final String TOKEN_URL = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token";
    private static final String XBL_URL = "https://user.auth.xboxlive.com/user/authenticate";
    private static final String XSTS_URL = "https://xsts.auth.xboxlive.com/xsts/authorize";
    private static final String MC_LOGIN_URL = "https://api.minecraftservices.com/authentication/login_with_xbox";
    private static final String MC_PROFILE_URL = "https://api.minecraftservices.com/minecraft/profile";

    private MicrosoftAuth() {}

    /** 设备码：把 userCode 和 verificationUri 展示给用户。 */
    public static final class DeviceCode {
        public final String userCode;
        public final String deviceCode;
        public final String verificationUri;
        public final long intervalSeconds;
        public final long expiresAtMillis;

        DeviceCode(String userCode, String deviceCode, String verificationUri, long intervalSeconds, long expiresAtMillis) {
            this.userCode = userCode;
            this.deviceCode = deviceCode;
            this.verificationUri = verificationUri;
            this.intervalSeconds = Math.max(2, intervalSeconds);
            this.expiresAtMillis = expiresAtMillis;
        }
    }

    /** 登录结果：可直接用于启动游戏。 */
    public static final class Result {
        public final String username;
        public final String uuid;
        public final String accessToken;
        public final String refreshToken;
        public final String skinUrl;
        public final long obtainedAtMillis;

        Result(String username, String uuid, String accessToken, String refreshToken, String skinUrl, long obtainedAtMillis) {
            this.username = username;
            this.uuid = uuid;
            this.accessToken = accessToken;
            this.refreshToken = refreshToken;
            this.skinUrl = skinUrl;
            this.obtainedAtMillis = obtainedAtMillis;
        }
    }

    // ---------------- 入口 ----------------

    public static DeviceCode requestDeviceCode(String clientId) throws IOException {
        JsonObject form = new JsonObject();
        form.addProperty("client_id", clientId);
        form.addProperty("scope", SCOPE);
        JsonObject json = postForm(DEVICE_CODE_URL, form);
        if (!json.has("device_code")) throw new IOException("微软返回异常：" + json);
        String uri = json.has("verification_uri") ? json.get("verification_uri").getAsString() : "https://microsoft.com/link";
        long interval = json.has("interval") ? json.get("interval").getAsLong() : 5;
        long expiresIn = json.has("expires_in") ? json.get("expires_in").getAsLong() : 900;
        return new DeviceCode(json.get("user_code").getAsString(), json.get("device_code").getAsString(),
            uri, interval, System.currentTimeMillis() + expiresIn * 1000L);
    }

    /** 轮询直到用户完成授权；status 用来把进度抛给界面。 */
    public static Result waitForLogin(DeviceCode deviceCode, String clientId, Consumer<String> status) throws Exception {
        String refreshToken = null;
        long interval = deviceCode.intervalSeconds;
        while (System.currentTimeMillis() < deviceCode.expiresAtMillis) {
            Thread.sleep(interval * 1000L);
            JsonObject form = new JsonObject();
            form.addProperty("grant_type", "urn:ietf:params:oauth:grant-type:device_code");
            form.addProperty("client_id", clientId);
            form.addProperty("device_code", deviceCode.deviceCode);
            JsonObject token = postForm(TOKEN_URL, form);
            if (token.has("access_token")) {
                refreshToken = token.has("refresh_token") ? token.get("refresh_token").getAsString() : null;
                return exchangeForMinecraft(token.get("access_token").getAsString(), refreshToken, status);
            }
            String error = token.has("error") ? token.get("error").getAsString() : "";
            switch (error) {
                case "authorization_pending":
                    if (status != null) status.accept("等待浏览器确认…");
                    break;
                case "slow_down":
                    interval += 5;
                    if (status != null) status.accept("微软要求放慢轮询…");
                    break;
                case "authorization_declined":
                    throw new IOException("用户在浏览器里拒绝了授权。");
                case "expired_token":
                    throw new IOException("设备码已过期，请重新发起登录。");
                default:
                    throw new IOException("登录失败：" + (token.has("error_description")
                        ? token.get("error_description").getAsString() : token.toString()));
            }
        }
        throw new IOException("设备码已过期，请重新发起登录。");
    }

    // ---------------- 官方网页授权（内嵌 WebView2 捕获 code） ----------------

    /** 微软账号授权页：登录成功后浏览器会跳到 oauth20_desktop.srf?code=...，从中取 code。 */
    public static String authorizeUrl(String clientId) {
        return "https://login.live.com/oauth20_authorize.srf"
            + "?client_id=" + enc(clientId)
            + "&response_type=code"
            + "&scope=" + enc("service::user.auth.xboxlive.com::MBI_SSL")
            + "&redirect_uri=" + enc("https://login.live.com/oauth20_desktop.srf")
            + "&prompt=select_account";
    }

    /** 从重定向 URL 中解析 code，没有则返回 null。 */
    public static String extractCode(String location) {
        if (location == null) return null;
        int index = location.indexOf("code=");
        if (index < 0) return null;
        String rest = location.substring(index + 5);
        int end = rest.indexOf('&');
        if (end >= 0) rest = rest.substring(0, end);
        return rest.isEmpty() ? null : rest;
    }

    /** 授权码换令牌，然后走 Xbox Live → XSTS → Minecraft。 */
    public static Result loginWithCode(String code, String clientId, Consumer<String> status) throws Exception {
        if (status != null) status.accept("正在用授权码换取令牌…");
        JsonObject form = new JsonObject();
        form.addProperty("client_id", clientId);
        form.addProperty("code", code);
        form.addProperty("grant_type", "authorization_code");
        form.addProperty("redirect_uri", "https://login.live.com/oauth20_desktop.srf");
        form.addProperty("scope", "service::user.auth.xboxlive.com::MBI_SSL");
        JsonObject token = postForm("https://login.live.com/oauth20_token.srf", form);
        if (!token.has("access_token")) {
            throw new IOException("微软令牌交换失败：" + (token.has("error_description")
                ? token.get("error_description").getAsString() : token.toString()));
        }
        String refresh = token.has("refresh_token") ? token.get("refresh_token").getAsString() : null;
        return exchangeForMinecraft(token.get("access_token").getAsString(), refresh, status);
    }

    /** 用保存的 refresh_token 静默续期（live.com 端点）。 */
    public static Result refresh(String clientId, String refreshToken, Consumer<String> status) throws Exception {
        JsonObject form = new JsonObject();
        form.addProperty("client_id", clientId);
        form.addProperty("refresh_token", refreshToken);
        form.addProperty("grant_type", "refresh_token");
        form.addProperty("redirect_uri", "https://login.live.com/oauth20_desktop.srf");
        form.addProperty("scope", "service::user.auth.xboxlive.com::MBI_SSL");
        JsonObject token = postForm("https://login.live.com/oauth20_token.srf", form);
        if (!token.has("access_token")) throw new IOException("刷新令牌失败：" + token);
        String newRefresh = token.has("refresh_token") ? token.get("refresh_token").getAsString() : refreshToken;
        return exchangeForMinecraft(token.get("access_token").getAsString(), newRefresh, status);
    }

    // ---------------- MSA → XBL → XSTS → Minecraft ----------------

    private static Result exchangeForMinecraft(String msaToken, String refreshToken, Consumer<String> status) throws Exception {
        if (status != null) status.accept("正在验证 Xbox Live 账号…");

        JsonObject xblProps = new JsonObject();
        xblProps.addProperty("AuthMethod", "RPS");
        xblProps.addProperty("SiteName", "user.auth.xboxlive.com");
        xblProps.addProperty("RpsTicket", "d=" + msaToken);
        JsonObject xblBody = new JsonObject();
        xblBody.add("Properties", xblProps);
        xblBody.addProperty("RelyingParty", "http://auth.xboxlive.com");
        xblBody.addProperty("TokenType", "JWT");
        JsonObject xbl = postJson(XBL_URL, xblBody);
        String xblToken = xbl.has("Token") ? xbl.get("Token").getAsString() : null;
        String uhs = null;
        if (xbl.has("DisplayClaims")) {
            JsonObject claims = xbl.getAsJsonObject("DisplayClaims");
            if (claims.has("xui") && claims.getAsJsonArray("xui").size() > 0) {
                uhs = claims.getAsJsonArray("xui").get(0).getAsJsonObject().get("uhs").getAsString();
            }
        }
        if (xblToken == null || uhs == null) throw new IOException("Xbox Live 认证失败：" + xbl);

        if (status != null) status.accept("正在获取 XSTS 授权…");
        JsonObject xstsProps = new JsonObject();
        xstsProps.addProperty("SandboxId", "RETAIL");
        com.google.gson.JsonArray userTokens = new com.google.gson.JsonArray();
        userTokens.add(xblToken);
        xstsProps.add("UserTokens", userTokens);
        JsonObject xstsBody = new JsonObject();
        xstsBody.add("Properties", xstsProps);
        xstsBody.addProperty("RelyingParty", "rp://api.minecraftservices.com/");
        xstsBody.addProperty("TokenType", "JWT");
        JsonObject xsts = postJson(XSTS_URL, xstsBody);
        if (!xsts.has("Token")) {
            String xerr = xsts.has("XErr") ? xsts.get("XErr").getAsString() : "";
            if ("2148916233".equals(xerr)) throw new IOException("这个微软账号还没有 Xbox 账号，请先在 xbox.com 创建。");
            if ("2148916238".equals(xerr)) throw new IOException("未成年账号需要先在微软家庭组里获得批准。");
            throw new IOException("XSTS 授权失败：" + xsts);
        }
        String xstsToken = xsts.get("Token").getAsString();

        if (status != null) status.accept("正在登录 Minecraft 服务…");
        JsonObject mcBody = new JsonObject();
        mcBody.addProperty("identityToken", "XBL3.0 x=" + uhs + ";" + xstsToken);
        JsonObject mc = postJson(MC_LOGIN_URL, mcBody);
        if (!mc.has("access_token")) throw new IOException("Minecraft 登录失败：" + mc);
        String mcToken = mc.get("access_token").getAsString();

        if (status != null) status.accept("正在读取游戏档案…");
        JsonObject profile = getJson(MC_PROFILE_URL, mcToken);
        if (!profile.has("id")) {
            throw new IOException("这个账号没有 Minecraft: Java Edition 的拥有记录（或档案未创建）。");
        }
        String uuid = profile.get("id").getAsString();
        String name = profile.get("name").getAsString();
        String skinUrl = null;
        if (profile.has("skins") && profile.getAsJsonArray("skins").size() > 0) {
            JsonObject skin = profile.getAsJsonArray("skins").get(0).getAsJsonObject();
            if (skin.has("url")) skinUrl = skin.get("url").getAsString();
        }
        return new Result(name, uuid, mcToken, refreshToken, skinUrl, System.currentTimeMillis());
    }

    // ---------------- HTTP ----------------

    private static JsonObject postForm(String url, JsonObject fields) throws IOException {
        StringBuilder body = new StringBuilder();
        for (String key : fields.keySet()) {
            if (body.length() > 0) body.append('&');
            body.append(enc(key)).append('=').append(enc(fields.get(key).getAsString()));
        }
        return post(url, body.toString(), "application/x-www-form-urlencoded", null);
    }

    private static JsonObject postJson(String url, JsonObject body) throws IOException {
        return post(url, body.toString(), "application/json", null);
    }

    private static JsonObject post(String url, String body, String contentType, String bearer) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(20000);
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", contentType);
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("User-Agent", "XiaoliziLauncher/1.4.1");
        if (bearer != null) connection.setRequestProperty("Authorization", "Bearer " + bearer);
        try (OutputStream out = connection.getOutputStream()) {
            out.write(body.getBytes(StandardCharsets.UTF_8));
        }
        return readJson(connection);
    }

    private static JsonObject getJson(String url, String bearer) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(20000);
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("User-Agent", "XiaoliziLauncher/1.4.1");
        connection.setRequestProperty("Authorization", "Bearer " + bearer);
        return readJson(connection);
    }

    private static JsonObject readJson(HttpURLConnection connection) throws IOException {
        int code = connection.getResponseCode();
        InputStream stream = code >= 400 ? connection.getErrorStream() : connection.getInputStream();
        StringBuilder text = new StringBuilder();
        if (stream != null) {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) text.append(line);
            }
        }
        String raw = text.toString();
        try {
            return raw.isEmpty() ? new JsonObject() : JsonParser.parseString(raw).getAsJsonObject();
        } catch (Exception parse) {
            throw new IOException("接口返回无法解析（HTTP " + code + "）：" + raw);
        }
    }

    private static String enc(String value) {
        try {
            return java.net.URLEncoder.encode(value, "UTF-8");
        } catch (Exception ex) {
            return value;
        }
    }
}
