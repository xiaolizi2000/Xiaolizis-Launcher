import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.awt.Image;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;
import javax.swing.ImageIcon;

public final class OfflineSkinManager {
    private static final String PACK_NAME = "XiaoliziOfflineSkin.zip";
    private static final String PACK_ID = "file/" + PACK_NAME;

    private OfflineSkinManager() {}

    public static ImageIcon preview(File skinFile, int size) throws IOException {
        BufferedImage image = readSkinImage(skinFile);
        int height = Math.max(1, (int) Math.round(size * image.getHeight() / (double) image.getWidth()));
        return new ImageIcon(image.getScaledInstance(size, height, Image.SCALE_SMOOTH));
    }

    public static BufferedImage readSkinImage(File skinFile) throws IOException {
        return readSkin(skinFile);
    }

    public static ImageIcon createAvatarIcon(BufferedImage skin, int size) {
        int faceSize = 8;
        BufferedImage face = new BufferedImage(faceSize, faceSize, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = face.createGraphics();
        graphics.drawImage(skin, 0, 0, faceSize, faceSize, 8, 8, 16, 16, null);
        if (skin.getWidth() >= 48 && skin.getHeight() >= 16) {
            graphics.drawImage(skin, 0, 0, faceSize, faceSize, 40, 8, 48, 16, null);
        }
        graphics.dispose();

        BufferedImage scaled = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D scaledGraphics = scaled.createGraphics();
        scaledGraphics.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
            java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        scaledGraphics.drawImage(face, 0, 0, size, size, null);
        scaledGraphics.dispose();
        return new ImageIcon(scaled);
    }

    public static BufferedImage readCapeImage(File capeFile) throws IOException {
        if (capeFile == null || !capeFile.isFile()) throw new IOException("披风 PNG 文件不存在。");
        if (!capeFile.getName().toLowerCase(Locale.ROOT).endsWith(".png")) {
            throw new IOException("披风必须使用 PNG 格式。");
        }
        BufferedImage image = ImageIO.read(capeFile);
        if (image == null || image.getWidth() > 1024 || image.getHeight() > 1024
                || !((image.getWidth() == 64 && image.getHeight() == 32)
                    || (image.getWidth() == 22 && image.getHeight() == 17))) {
            throw new IOException("披风图片必须为 64x32 或 22x17 PNG。");
        }
        return image;
    }

    public static Map<String, DefaultSkin> findDefaultSkins(File minecraftDirectory, String preferredVersion) throws IOException {
        String[] names = {"steve", "alex", "noor", "sunny", "ari", "zuri", "makena", "kai", "efe"};
        Map<String, DefaultSkin> result = new LinkedHashMap<>();
        File versionsDirectory = new File(minecraftDirectory, "versions");
        if (!versionsDirectory.isDirectory()) return result;
        java.util.List<File> jars = new ArrayList<>();
        File preferred = preferredVersion == null ? null
            : new File(versionsDirectory, preferredVersion + File.separator + preferredVersion + ".jar");
        if (preferred != null && preferred.isFile()) jars.add(preferred);
        File[] versionDirectories = versionsDirectory.listFiles(File::isDirectory);
        if (versionDirectories != null) {
            Arrays.sort(versionDirectories, (left, right) -> {
                if (preferredVersion != null && left.getName().equals(preferredVersion)) return -1;
                if (preferredVersion != null && right.getName().equals(preferredVersion)) return 1;
                return right.getName().compareToIgnoreCase(left.getName());
            });
            for (File directory : versionDirectories) {
                File[] candidates = directory.listFiles((parent, name) -> name.toLowerCase(Locale.ROOT).endsWith(".jar"));
                if (candidates != null) {
                    for (File candidate : candidates) if (!jars.contains(candidate)) jars.add(candidate);
                }
            }
        }

        for (File jarFile : jars) {
            try (ZipFile jar = new ZipFile(jarFile)) {
                for (String name : names) {
                    DefaultSkin skin = result.computeIfAbsent(name, DefaultSkin::new);
                    if (skin.wide == null) skin.wide = readDefaultSkin(jar, "wide", name);
                    if (skin.slim == null) skin.slim = readDefaultSkin(jar, "slim", name);
                }
            } catch (IOException ex) {
                System.err.println("Unable to read default skins from " + jarFile + ": " + ex.getMessage());
            }
            if (result.values().stream().allMatch(skin -> skin.wide != null && skin.slim != null)) break;
        }
        result.entrySet().removeIf(entry -> entry.getValue().wide == null && entry.getValue().slim == null);
        return result;
    }

    public static File exportDefaultSkin(File minecraftDirectory, String preferredVersion, String skinName,
                                         boolean slimModel) throws IOException {
        Map<String, DefaultSkin> defaults = findDefaultSkins(minecraftDirectory, preferredVersion);
        DefaultSkin selected = defaults.get(skinName == null ? "" : skinName.toLowerCase(Locale.ROOT));
        if (selected == null) throw new IOException("找不到 Minecraft 默认皮肤纹理：" + skinName);
        BufferedImage image = selected.getTexture(slimModel);
        if (image == null) throw new IOException("默认皮肤没有可用纹理：" + skinName);
        File directory = new File(minecraftDirectory, "xiaolizi/skins");
        Files.createDirectories(directory.toPath());
        File output = new File(directory, "default-" + skinName.toLowerCase(Locale.ROOT)
            + (slimModel ? "-slim.png" : "-classic.png"));
        if (!ImageIO.write(image, "png", output)) throw new IOException("无法保存默认皮肤纹理。");
        return output;
    }

    private static BufferedImage readDefaultSkin(ZipFile jar, String model, String name) throws IOException {
        String entryName = "assets/minecraft/textures/entity/player/" + model + "/" + name + ".png";
        java.util.zip.ZipEntry entry = jar.getEntry(entryName);
        if (entry == null) return null;
        try (InputStream input = jar.getInputStream(entry)) {
            return ImageIO.read(input);
        }
    }

    public static final class DefaultSkin {
        public final String name;
        private BufferedImage wide;
        private BufferedImage slim;

        private DefaultSkin(String name) { this.name = name; }

        public BufferedImage getTexture(boolean slimModel) {
            BufferedImage selected = slimModel ? slim : wide;
            return selected != null ? selected : (slimModel ? wide : slim);
        }
    }

    public static File apply(File skinFile, File gameDirectory, String version) throws IOException {
        return apply(skinFile, skinFile, gameDirectory, version);
    }

    public static File apply(File wideSkinFile, File slimSkinFile, File gameDirectory, String version) throws IOException {
        if (wideSkinFile == null && slimSkinFile == null) throw new IOException("Choose at least one skin PNG.");
        BufferedImage wideSkin = wideSkinFile == null ? null : normalizeSkin(readSkin(wideSkinFile));
        BufferedImage slimSkin = slimSkinFile == null ? null : normalizeSkin(readSkin(slimSkinFile));
        if (wideSkin == null) wideSkin = slimSkin;
        if (slimSkin == null) slimSkin = wideSkin;
        File resourcePacks = new File(gameDirectory, "resourcepacks");
        Files.createDirectories(resourcePacks.toPath());
        File output = new File(resourcePacks, PACK_NAME);
        File temporary = File.createTempFile("xiaolizi-skin-", ".zip", resourcePacks);
        try {
            writePack(temporary, wideSkin, slimSkin, version);
            replaceFile(temporary, output);
            enablePack(new File(gameDirectory, "options.txt"));
        } finally {
            Files.deleteIfExists(temporary.toPath());
        }
        return output;
    }

    private static void writePack(File output, BufferedImage wideSkin, BufferedImage slimSkin, String version) throws IOException {
        String metadata = packMetadata(version);
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(output.toPath()))) {
            addEntry(zip, "pack.mcmeta", metadata.getBytes(StandardCharsets.UTF_8));
            byte[] wide = encodePng(wideSkin);
            byte[] slim = encodePng(slimSkin);
            addEntry(zip, "assets/minecraft/textures/entity/player/wide/steve.png", wide);
            addEntry(zip, "assets/minecraft/textures/entity/player/slim/alex.png", slim);
            addEntry(zip, "assets/minecraft/textures/entity/steve.png", wide);
            addEntry(zip, "assets/minecraft/textures/entity/alex.png", slim);
        }
    }

    private static void addEntry(ZipOutputStream zip, String path, byte[] contents) throws IOException {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(contents);
        zip.closeEntry();
    }

    private static byte[] encodePng(BufferedImage image) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "png", output)) throw new IOException("Unable to encode skin image as PNG.");
        return output.toByteArray();
    }

    private static BufferedImage normalizeSkin(BufferedImage image) {
        if (image.getHeight() == 64) return image;
        BufferedImage normalized = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D graphics = normalized.createGraphics();
        graphics.drawImage(image, 0, 0, null);
        graphics.dispose();
        return normalized;
    }

    private static void enablePack(File optionsFile) throws IOException {
        List<String> lines = optionsFile.isFile()
            ? new ArrayList<>(Files.readAllLines(optionsFile.toPath(), StandardCharsets.UTF_8))
            : new ArrayList<>();
        boolean found = false;
        for (int i = 0; i < lines.size(); i++) {
            if (!lines.get(i).startsWith("resourcePacks:")) continue;
            JsonArray configured;
            try {
                JsonElement parsed = JsonParser.parseString(lines.get(i).substring("resourcePacks:".length()));
                if (!parsed.isJsonArray()) throw new IllegalStateException("resourcePacks is not an array.");
                configured = parsed.getAsJsonArray();
            } catch (RuntimeException ex) {
                throw new IOException("Unable to parse resourcePacks in " + optionsFile + ": " + ex.getMessage(), ex);
            }
            JsonArray updated = new JsonArray();
            boolean hasVanilla = false;
            for (JsonElement element : configured) {
                if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) continue;
                String pack = element.getAsString();
                if (PACK_ID.equals(pack)) continue;
                updated.add(pack);
                if ("vanilla".equals(pack)) hasVanilla = true;
            }
            if (!hasVanilla) updated.add("vanilla");
            updated.add(PACK_ID);
            lines.set(i, "resourcePacks:" + updated);
            found = true;
            break;
        }
        if (!found) lines.add("resourcePacks:[\"vanilla\",\"" + PACK_ID + "\"]");

        File parent = optionsFile.getAbsoluteFile().getParentFile();
        Files.createDirectories(parent.toPath());
        File temporary = File.createTempFile("xiaolizi-options-", ".tmp", parent);
        try {
            Files.write(temporary.toPath(), lines, StandardCharsets.UTF_8);
            replaceFile(temporary, optionsFile);
        } finally {
            Files.deleteIfExists(temporary.toPath());
        }
    }

    private static void replaceFile(File source, File destination) throws IOException {
        try {
            Files.move(source.toPath(), destination.toPath(),
                StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(source.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String packMetadata(String version) throws IOException {
        if (version == null) throw new IOException("Select a Minecraft version first.");
        java.util.regex.Matcher matcher = java.util.regex.Pattern
            .compile("^(\\d+)\\.(\\d+)(?:\\.(\\d+))?(?:[-+].*)?$").matcher(version);
        if (!matcher.find()) throw new IOException("Unable to determine Minecraft version from: " + version);
        int major = Integer.parseInt(matcher.group(1));
        int minor = Integer.parseInt(matcher.group(2));
        int patch = matcher.group(3) == null ? 0 : Integer.parseInt(matcher.group(3));
        if (major >= 26) {
            int formatMajor;
            int formatMinor;
            if (major == 26 && minor == 1) {
                formatMajor = 84; formatMinor = 0;
            } else if (major == 26 && minor == 2) {
                formatMajor = 88; formatMinor = 0;
            } else if (major == 26 && minor == 3) {
                formatMajor = 97; formatMinor = 1;
            } else {
                throw new IOException("Unsupported Minecraft resource-pack version: " + version);
            }
            return "{\"pack\":{\"description\":\"Xiaolizi Launcher offline default skins\","
                + "\"min_format\":[" + formatMajor + "," + formatMinor + "],"
                + "\"max_format\":[" + formatMajor + "," + formatMinor + "]}}";
        }
        if (major != 1) throw new IOException("Unsupported Minecraft resource-pack format for version: " + version);
        int format;
        if (minor <= 8) format = 1;
        else if (minor <= 10) format = 2;
        else if (minor <= 12) format = 3;
        else if (minor <= 14) format = 4;
        else if (minor == 15) format = 5;
        else if (minor == 16) format = patch < 2 ? 5 : 6;
        else if (minor == 17) format = 7;
        else if (minor == 18) format = 8;
        else if (minor == 19) format = patch == 3 ? 12 : patch >= 4 ? 13 : 9;
        else if (minor == 20) {
            if (patch <= 1) format = 15;
            else if (patch == 2) format = 18;
            else if (patch <= 4) format = 22;
            else format = 32;
        } else if (minor == 21) {
            if (patch <= 1) format = 34;
            else if (patch <= 3) format = 42;
            else if (patch == 4) format = 46;
            else if (patch == 5) format = 55;
            else if (patch == 6) format = 63;
            else if (patch <= 8) format = 64;
            else if (patch <= 10) format = 69;
            else format = 75;
        } else {
            throw new IOException("Unsupported Minecraft resource-pack version: " + version);
        }
        return "{\"pack\":{\"pack_format\":" + format
            + ",\"description\":\"Xiaolizi Launcher offline default skins\"}}";
    }

    private static BufferedImage readSkin(File skinFile) throws IOException {
        if (skinFile == null || !skinFile.isFile()) throw new IOException("Skin PNG file does not exist.");
        if (!skinFile.getName().toLowerCase(Locale.ROOT).endsWith(".png")) {
            throw new IOException("Skin must be a PNG file.");
        }
        BufferedImage image = ImageIO.read(skinFile);
        if (image == null || !((image.getWidth() == 64 && image.getHeight() == 64)
                || (image.getWidth() == 64 && image.getHeight() == 32))) {
            throw new IOException("Skin image must be a 64x64 PNG (64x32 legacy skins are also supported).");
        }
        return image;
    }
}
