import javax.swing.*;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.HashSet;
import java.io.File;
import java.util.Random;
import java.util.Set;

/** 统一的视觉基元：配色、字体、毛玻璃面板、圆角卡片、按钮样式。 */
final class UiKit {
    static final Color BG_TOP = new Color(0xF7FAF8);
    static final Color BG_BOTTOM = new Color(0xE6F0E8);
    static final Color CARD = Color.WHITE;
    static final Color BORDER = new Color(0xE1E8E3);
    static final Color TEXT = new Color(0x1F2937);
    static final Color MUTED = new Color(0x6B7280);
    static final Color ACCENT_DEFAULT = new Color(0x3F9E5B);
    static final Color SIDEBAR_DEFAULT = new Color(0x37713C);
    /** 主题色：可被外观设置改写。 */
    static Color ACCENT = ACCENT_DEFAULT;
    static Color SIDEBAR = SIDEBAR_DEFAULT;
    /** 毛玻璃卡片默认白度（0-255），外观设置可调。 */
    static int GLASS_ALPHA = 212;
    static final Color SIDEBAR_DEFAULT_TOP = new Color(0x3E7C46);
    static final Color SIDEBAR_DEFAULT_BOTTOM = new Color(0x32693A);
    static Color SIDEBAR_TOP = SIDEBAR_DEFAULT_TOP;
    static Color SIDEBAR_BOTTOM = SIDEBAR_DEFAULT_BOTTOM;
    /** 窗口底色：取自启动器图标上的草地绿。 */
    static final Color ICON_GREEN = new Color(0x5CA842);
    static final Color ICON_GREEN_LIGHT = new Color(0x74B84F);

    static Color mix(Color a, Color b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        return new Color(
            Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
            Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
            Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    /** 侧栏渐变由主题色推导，换主题不必改任何绘制代码。 */
    static void setAccent(Color accent, Color sidebar) {
        ACCENT = accent;
        SIDEBAR = sidebar;
        SIDEBAR_TOP = mix(sidebar, Color.WHITE, 0.10f);
        SIDEBAR_BOTTOM = mix(sidebar, Color.BLACK, 0.08f);
    }


    private static final String[] FONT_CANDIDATES = {
        "MiSans", "Microsoft YaHei UI", "Microsoft YaHei", "PingFang SC",
        "Noto Sans CJK SC", "Source Han Sans SC", "SansSerif"
    };
    private static Font baseFont;
    private static Font bundledFont;
    /** 当前窗口的模糊底图，供所有 GlassPanel 共用，避免各自重算。 */
    private static BufferedImage glassSource;

    private UiKit() {}

    static synchronized Font baseFont() {
        if (baseFont == null) {
            Font bundled = loadBundledFont();
            if (bundled != null) {
                baseFont = bundled.deriveFont(13f);
                return baseFont;
            }
            Set<String> available = new HashSet<>();
            for (String name : GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()) available.add(name);
            String chosen = "SansSerif";
            for (String candidate : FONT_CANDIDATES) {
                if (available.contains(candidate)) { chosen = candidate; break; }
            }
            baseFont = new Font(chosen, Font.PLAIN, 13);
        }
        return baseFont;
    }

    /** 优先加载随包分发的 MiSans（res/fonts/MiSans-Regular.ttf），缺失时退回系统字体。 */
    private static Font loadBundledFont() {
        if (bundledFont != null) return bundledFont;
        File[] candidates = {
            new File("res/font.ttf"),
            new File("font.ttf"),
            new File("res/fonts/MiSans-Regular.ttf"),
            new File("res/fonts/MiSans-Regular.otf")
        };
        for (File file : candidates) {
            if (!file.isFile()) continue;
            try {
                Font font = Font.createFont(Font.TRUETYPE_FONT, file);
                GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(font);
                bundledFont = font;
                return bundledFont;
            } catch (Exception ignored) {}
        }
        return null;
    }

    static Font bundledFont() { return loadBundledFont(); }

    static Font font(int style, float size) { return baseFont().deriveFont(style, size); }

    // ---------- 毛玻璃底图 ----------

    static void setGlassSource(BufferedImage source) { glassSource = source; }
    static BufferedImage glassSource() { return glassSource; }

    /** 等比覆盖缩放（图片铺满窗口，多出的部分居中裁掉）。 */
    static BufferedImage cover(BufferedImage source, int width, int height) {
        BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = out.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        double scale = Math.max(width / (double) source.getWidth(), height / (double) source.getHeight());
        int w = Math.max(width, (int) Math.ceil(source.getWidth() * scale));
        int h = Math.max(height, (int) Math.ceil(source.getHeight() * scale));
        g2.drawImage(source, (width - w) / 2, (height - h) / 2, w, h, null);
        g2.dispose();
        return out;
    }

    /** 缩小 → 三遍可分离盒模糊 → 放大，近似高斯，用来做毛玻璃底图。 */
    static BufferedImage blur(BufferedImage source, int radius) {
        return blur(source, radius, 1f, 0f);
    }

    /**
     * iOS 那种"毛玻璃"：大半径模糊 + 提饱和 + 轻微提亮。
     *
     * <p>只模糊会显得灰、脏（像蒙了一层雾），系统级毛玻璃真正好看的地方是模糊后的
     * 颜色被"提纯"了：饱和度上去、暗部抬一点，玻璃后面才通透。</p>
     */
    static BufferedImage frost(BufferedImage source, int radius) {
        return blur(source, radius, 1.34f, 0.06f);
    }

    private static BufferedImage blur(BufferedImage source, int radius, float saturation, float lift) {
        if (source == null || radius <= 0) return source;
        int factor = Math.max(2, radius / 3);
        int w = Math.max(1, source.getWidth() / factor);
        int h = Math.max(1, source.getHeight() / factor);
        BufferedImage small = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = small.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(source, 0, 0, w, h, null);
        g.dispose();
        for (int i = 0; i < 3; i++) small = boxBlur(small);
        BufferedImage out = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = out.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g2.drawImage(small, 0, 0, source.getWidth(), source.getHeight(), null);
        g2.dispose();
        if (saturation != 1f || lift != 0f) saturate(out, saturation, lift);
        return out;
    }

    /** 就地调整饱和度 / 亮度（逐像素，只在重建底图时跑一次）。 */
    private static void saturate(BufferedImage image, float saturation, float lift) {
        int w = image.getWidth(), h = image.getHeight();
        int[] pixels = image.getRGB(0, 0, w, h, null, 0, w);
        for (int i = 0; i < pixels.length; i++) {
            int p = pixels[i];
            int a = (p >>> 24) & 0xFF;
            int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
            float gray = 0.299f * r + 0.587f * g + 0.114f * b;
            r = clampColor(gray + (r - gray) * saturation + 255f * lift);
            g = clampColor(gray + (g - gray) * saturation + 255f * lift);
            b = clampColor(gray + (b - gray) * saturation + 255f * lift);
            pixels[i] = (a << 24) | (r << 16) | (g << 8) | b;
        }
        image.setRGB(0, 0, w, h, pixels, 0, w);
    }

    private static int clampColor(float value) {
        return value < 0 ? 0 : value > 255 ? 255 : (int) value;
    }

    /** 可分离盒模糊（先横后竖），比逐像素 3×3 快且更均匀。 */
    private static BufferedImage boxBlur(BufferedImage src) {
        int w = src.getWidth(), h = src.getHeight();
        int[] pixels = src.getRGB(0, 0, w, h, null, 0, w);
        int[] temp = new int[pixels.length];
        int[] result = new int[pixels.length];
        blurAxis(pixels, temp, w, h, true);
        blurAxis(temp, result, w, h, false);
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        out.setRGB(0, 0, w, h, result, 0, w);
        return out;
    }

    private static void blurAxis(int[] in, int[] out, int w, int h, boolean horizontal) {
        int length = horizontal ? w : h;
        int lines = horizontal ? h : w;
        for (int line = 0; line < lines; line++) {
            for (int i = 0; i < length; i++) {
                int a = 0, r = 0, g = 0, b = 0, count = 0;
                for (int d = -1; d <= 1; d++) {
                    int j = i + d;
                    if (j < 0 || j >= length) continue;
                    int index = horizontal ? line * w + j : j * w + line;
                    int p = in[index];
                    a += (p >>> 24) & 0xFF;
                    r += (p >> 16) & 0xFF;
                    g += (p >> 8) & 0xFF;
                    b += p & 0xFF;
                    count++;
                }
                int index = horizontal ? line * w + i : i * w + line;
                out[index] = ((a / count) << 24) | ((r / count) << 16) | ((g / count) << 8) | (b / count);
            }
        }
    }

    /** 玻璃表面那层极细的颗粒，避免大面积纯色渐变出现色带（缓存一份，用纹理平铺）。 */
    private static java.awt.TexturePaint grainPaint;

    static java.awt.TexturePaint grain() {
        if (grainPaint != null) return grainPaint;
        int size = 96;
        BufferedImage tile = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Random random = new Random(20261204L);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int alpha = 2 + random.nextInt(5);
                int value = random.nextBoolean() ? 255 : 0;
                tile.setRGB(x, y, (alpha << 24) | (value << 16) | (value << 8) | value);
            }
        }
        grainPaint = new java.awt.TexturePaint(tile, new java.awt.Rectangle(0, 0, size, size));
        return grainPaint;
    }

    /** 没选自定义背景时的默认底图：草地绿渐变 + 几团柔和的浅色。 */
    static BufferedImage defaultBackdrop(int width, int height) {
        BufferedImage out = new BufferedImage(Math.max(1, width), Math.max(1, height), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = out.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setPaint(new GradientPaint(0, 0, new Color(0xAACF8C), 0, height, new Color(0x6E9A5C)));
        g2.fillRect(0, 0, width, height);
        Random random = new Random(7);
        for (int i = 0; i < 26; i++) {
            int size = 120 + random.nextInt(Math.max(1, width / 3));
            int x = random.nextInt(Math.max(1, width));
            int y = random.nextInt(Math.max(1, height));
            int alpha = 10 + random.nextInt(16);
            g2.setColor(new Color(255, 255, 255, alpha));
            g2.fillOval(x - size / 2, y - size / 2, size, size);
        }
        g2.dispose();
        return out;
    }

    /** 版本横幅用的像素草方块纹理。 */
    static BufferedImage grassTexture(int width, int height, int seed) {
        BufferedImage out = new BufferedImage(Math.max(1, width), Math.max(1, height), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = out.createGraphics();
        g2.setPaint(new GradientPaint(0, 0, new Color(0x8DBB63), 0, height, new Color(0x5C8B45)));
        g2.fillRect(0, 0, width, height);
        Random random = new Random(seed);
        Color[] palette = {
            new Color(0x93C56E), new Color(0xA5D27F), new Color(0x7FB259),
            new Color(0xAFDA8A), new Color(0x74A550), new Color(0x9CCB76)
        };
        int cell = 8;
        for (int y = 0; y < height; y += cell) {
            for (int x = 0; x < width; x += cell) {
                g2.setColor(palette[random.nextInt(palette.length)]);
                g2.fillRect(x, y, cell, cell);
            }
        }
        g2.dispose();
        return out;
    }

    // ---------- 毛玻璃面板 ----------

    /** 半透明圆角面板：底层是自己位置上的模糊背景切片，再叠一层浅色玻璃。 */
    static class GlassPanel extends JPanel {
        private Color tint = Color.WHITE;
        private int alpha = 170;
        private int arc = 22;
        private boolean outline = true;
        private boolean shadow = true;

        GlassPanel(LayoutManager layout) {
            super(layout);
            setOpaque(false);
        }

        void setGlass(Color tint, int alpha) { this.tint = tint; this.alpha = alpha; repaint(); }
        void setArc(int arc) { this.arc = arc; repaint(); }
        void setOutline(boolean outline) { this.outline = outline; repaint(); }
        void setShadow(boolean shadow) { this.shadow = shadow; repaint(); }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) { g2.dispose(); return; }
            Shape shape = new RoundRectangle2D.Float(0.5f, 0.5f, w - 1f, h - 1f, arc, arc);
            if (shadow && arc > 0) {
                // 两层很淡的投影：近处紧、远处散，比单层实心投影更像系统面板浮在背景上
                g2.setColor(new Color(15, 23, 42, 14));
                g2.fillRoundRect(0, 5, w, h - 3, arc, arc);
                g2.setColor(new Color(15, 23, 42, 22));
                g2.fillRoundRect(1, 2, w - 2, h - 2, arc, arc);
            }
            BufferedImage source = glassSource();
            Component root = SwingUtilities.getRoot(this);
            if (source != null && root != null
                && source.getWidth() == root.getWidth() && source.getHeight() == root.getHeight()) {
                Point origin = SwingUtilities.convertPoint(this, 0, 0, root);
                // 用 clip 求交，不能 setClip：覆盖裁剪后毛玻璃会画到脏区之外，
                // 透明窗口上就表现为“悬停某处，别的地方被擦掉”。
                g2.clip(shape);
                g2.drawImage(source, -origin.x, -origin.y, null);
            } else {
                g2.clip(shape);
                g2.setPaint(new GradientPaint(0, 0, BG_TOP, 0, h, BG_BOTTOM));
                g2.fill(shape);
            }
            // 玻璃本体的浅色染层：上淡下浓，模拟 iOS 材质的"顶部泛白"
            g2.setPaint(new java.awt.GradientPaint(0, 0,
                new Color(tint.getRed(), tint.getGreen(), tint.getBlue(), Math.max(0, alpha - 26)),
                0, h,
                new Color(tint.getRed(), tint.getGreen(), tint.getBlue(), alpha)));
            g2.fill(shape);
            // 顶部高光：只在上面三分之一，边缘就"亮"起来了
            g2.setPaint(new java.awt.GradientPaint(0, 0, new Color(255, 255, 255, 66),
                0, h * 0.42f, new Color(255, 255, 255, 0)));
            g2.fill(shape);
            // 极细颗粒，压掉渐变色带
            g2.setPaint(grain());
            g2.fill(shape);
            if (outline) {
                // 双色描边：上亮下暗，圆角就有了厚度感
                g2.setPaint(new java.awt.GradientPaint(0, 0, new Color(255, 255, 255, 165),
                    0, h, new Color(255, 255, 255, 60)));
                g2.setStroke(new BasicStroke(1f));
                g2.draw(shape);
            }
            g2.dispose();
        }
    }

    static JPanel card() {
        JPanel panel = new JPanel() {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g2 = (Graphics2D) graphics.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int width = getWidth(), height = getHeight(), arc = 18;
                g2.setColor(new Color(15, 23, 42, 14));
                g2.fillRoundRect(2, 3, width - 4, height - 5, arc, arc);
                g2.setColor(new Color(15, 23, 42, 8));
                g2.fillRoundRect(4, 6, width - 8, height - 8, arc, arc);
                g2.setColor(CARD);
                g2.fillRoundRect(0, 0, width - 5, height - 7, arc, arc);
                g2.setColor(BORDER);
                g2.drawRoundRect(0, 0, width - 6, height - 8, arc, arc);
                g2.dispose();
            }
        };
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(16, 18, 18, 18));
        return panel;
    }

    static JLabel fieldLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(font(Font.PLAIN, 12));
        label.setForeground(MUTED);
        return label;
    }

    static JButton secondary(String text) {
        JButton button = new JButton(text);
        button.setFont(font(Font.PLAIN, 13));
        button.putClientProperty("JButton.buttonType", "roundRect");
        button.setBackground(CARD);
        button.setForeground(TEXT);
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setBorder(BorderFactory.createEmptyBorder(6, 16, 6, 16));
        return button;
    }

    static void stylePrimary(JButton button) {
        button.putClientProperty("glass.primary", Boolean.TRUE);
        button.putClientProperty("JButton.buttonType", "roundRect");
        button.setBackground(ACCENT);
        button.setForeground(Color.WHITE);
        button.setFont(font(Font.BOLD, 15));
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    // ---------- 点击动效 ----------

    /** 一次点击的动画状态：按下的缩放量 + 从点击点扩散的涟漪进度。 */
    static final class ClickFX {
        float press;
        float ripple;
        Point origin = new Point(0, 0);
        Timer timer;
        long rippleStart;
        boolean held;
    }

    private static ClickFX fxOf(JComponent component) {
        Object existing = component.getClientProperty("ui.clickfx");
        if (existing instanceof ClickFX) return (ClickFX) existing;
        ClickFX fx = new ClickFX();
        component.putClientProperty("ui.clickfx", fx);
        return fx;
    }

    /** 给任意按钮装上“按下缩一点 + 涟漪扩散”的点击反馈，重复调用无副作用。 */
    static void animateClick(final AbstractButton button) {
        final ClickFX fx = fxOf(button);
        if (!Boolean.TRUE.equals(button.getClientProperty("ui.clickfx.on"))) {
            button.putClientProperty("ui.clickfx.on", Boolean.TRUE);
            button.addMouseListener(new java.awt.event.MouseAdapter() {
                @Override public void mousePressed(java.awt.event.MouseEvent event) {
                    if (!button.isEnabled() || !SwingUtilities.isLeftMouseButton(event)) return;
                    fx.held = true;
                    fx.press = 1f;
                    fx.ripple = 0f;
                    fx.origin = event.getPoint();
                    fx.rippleStart = System.currentTimeMillis();
                    startClickTimer(button, fx);
                    button.repaint();
                }
                @Override public void mouseReleased(java.awt.event.MouseEvent event) { fx.held = false; }
                @Override public void mouseExited(java.awt.event.MouseEvent event) { fx.held = false; }
            });
        }
    }

    private static void startClickTimer(final JComponent component, final ClickFX fx) {
        if (fx.timer != null && fx.timer.isRunning()) return;
        fx.timer = new Timer(16, null);
        fx.timer.addActionListener(event -> {
            long elapsed = System.currentTimeMillis() - fx.rippleStart;
            fx.ripple = Math.min(1f, elapsed / 380f);
            float target = fx.held ? 1f : 0f;
            fx.press += (target - fx.press) * 0.32f;
            if (!fx.held && fx.press < 0.03f) fx.press = 0f;
            component.repaint();
            if (!fx.held && fx.press == 0f && fx.ripple >= 1f) ((Timer) event.getSource()).stop();
        });
        fx.timer.start();
    }

    /** 按下的缩放系数，画背景前用它套一层 AffineTransform 就能得到“按下去”的手感。 */
    static float pressScale(JComponent component) {
        Object existing = component.getClientProperty("ui.clickfx");
        if (!(existing instanceof ClickFX)) return 1f;
        return 1f - 0.035f * ((ClickFX) existing).press;
    }

    /** 按下进度 0~1，用来做"整体下沉 + 投影收拢"。 */
    static float pressValue(JComponent component) {
        Object existing = component.getClientProperty("ui.clickfx");
        if (!(existing instanceof ClickFX)) return 0f;
        return ((ClickFX) existing).press;
    }

    /** 在按钮形状里画一圈从点击点扩散、逐渐变淡的白色涟漪。 */
    static void paintRipple(Graphics2D g2, JComponent component, Shape clip) {
        Object existing = component.getClientProperty("ui.clickfx");
        if (!(existing instanceof ClickFX)) return;
        ClickFX fx = (ClickFX) existing;
        if (fx.ripple <= 0f || fx.ripple >= 1f) return;
        float eased = 1f - (float) Math.pow(1f - fx.ripple, 2.2);
        int width = component.getWidth(), height = component.getHeight();
        float maxRadius = (float) Math.max(width, height) * 1.15f;
        Shape oldClip = g2.getClip();
        g2.setClip(clip);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        float radius = Math.max(6f, maxRadius * eased);
        int alpha = (int) (96 * (1f - fx.ripple));
        g2.setColor(new Color(255, 255, 255, alpha));
        g2.fill(new java.awt.geom.Ellipse2D.Float(fx.origin.x - radius, fx.origin.y - radius, radius * 2, radius * 2));
        g2.setClip(oldClip);
    }

    // ---------- 转圈加载图标 ----------

    /** 旋转圆弧：挂到 JLabel 上就是“检查更新 / 重新扫描”这类操作的加载动画。 */
    static final class SpinnerIcon implements Icon {
        private final Component target;
        private final int size;
        private final Color color;
        private final Timer timer;
        private float angle;

        SpinnerIcon(Component target, int size, Color color) {
            this.target = target;
            this.size = size;
            this.color = color;
            this.timer = new Timer(28, event -> {
                angle = (angle + 0.22f) % ((float) Math.PI * 2);
                if (target != null) target.repaint();
            });
            timer.start();
        }

        void stop() { timer.stop(); }

        @Override public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g2.translate(x, y);
            g2.setColor(color);
            g2.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            float pad = 3f;
            g2.draw(new java.awt.geom.Arc2D.Float(pad, pad, size - pad * 2, size - pad * 2,
                (float) Math.toDegrees(angle), 250f, java.awt.geom.Arc2D.OPEN));
            g2.dispose();
        }

        @Override public int getIconWidth() { return size; }
        @Override public int getIconHeight() { return size; }
    }

    // ---------- 毛玻璃按钮 ----------

    /** 把组件树里所有普通按钮换成自绘毛玻璃按钮（复选框/单选框除外）。 */
    static void glassifyButtons(Component component) {
        if (component instanceof AbstractButton) {
            AbstractButton button = (AbstractButton) component;
            boolean skip = Boolean.TRUE.equals(button.getClientProperty("glass.skip"));
            if (!(button instanceof JCheckBox) && !(button instanceof JRadioButton)) animateClick(button);
            if (!skip && !(button instanceof JCheckBox) && !(button instanceof JRadioButton)
                && !(button.getUI() instanceof GlassButtonUI)) {
                button.setUI(new GlassButtonUI());
                // setUI 会重置部分外观属性，装完再压一遍，避免又画出不透明底色
                button.setOpaque(false);
                button.setContentAreaFilled(false);
                button.setBorderPainted(false);
                button.setFocusPainted(false);
                button.setBorder(BorderFactory.createEmptyBorder(7, 16, 7, 16));
                if (button.getFont() == null || button.getFont().getSize() < 12) button.setFont(font(Font.PLAIN, 13));
                boolean primary = Boolean.TRUE.equals(button.getClientProperty("glass.primary"));
                button.setForeground(button.isEnabled() ? (primary ? Color.WHITE : TEXT) : MUTED);
            }
        }
        if (component instanceof Container) {
            for (Component child : ((Container) component).getComponents()) glassifyButtons(child);
        }
    }

    /** 半透明圆角按钮：底色取决于是否主按钮，带顶部高光、细白描边与浅投影。 */
    static final class GlassButtonUI extends javax.swing.plaf.basic.BasicButtonUI {
        @Override public void installUI(JComponent c) {
            super.installUI(c);
            AbstractButton button = (AbstractButton) c;
            button.setOpaque(false);
            button.setContentAreaFilled(false);
            button.setBorderPainted(false);
            button.setFocusPainted(false);
            if (!Boolean.TRUE.equals(button.getClientProperty("glass.hover.on"))) {
                button.putClientProperty("glass.hover.on", Boolean.TRUE);
                button.putClientProperty("glass.hover", 0f);
                button.addMouseListener(new java.awt.event.MouseAdapter() {
                    @Override public void mouseEntered(java.awt.event.MouseEvent event) { animateHover(button, 1f); }
                    @Override public void mouseExited(java.awt.event.MouseEvent event) { animateHover(button, 0f); }
                });
            }
        }

        /** 悬停不再瞬间变色：150ms 内插值，鼠标扫过一排按钮时才不会"跳"。 */
        private static void animateHover(AbstractButton button, float target) {
            Object current = button.getClientProperty("glass.hover");
            float from = current instanceof Float ? (Float) current : 0f;
            if (Math.abs(from - target) < 0.01f) return;
            Anim.run(150, Anim::easeOutCubic, t -> {
                button.putClientProperty("glass.hover", Anim.lerp(from, target, t));
                button.repaint();
            }, null);
        }

        @Override public void paint(Graphics graphics, JComponent component) {
            AbstractButton button = (AbstractButton) component;
            paintGlass(graphics, button);
            super.paint(graphics, component);
        }

        private void paintGlass(Graphics graphics, AbstractButton button) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int width = button.getWidth(), height = button.getHeight();
            if (width <= 0 || height <= 0) { g2.dispose(); return; }
            // 按下不再缩放整块玻璃（文字不跟着缩，看着就像阴影跑偏）：
            // 改成玻璃整体往下沉 2px，同时投影同步收掉，手感是"压进阴影里"。
            float press = pressValue(button);
            int sink = Math.round(2f * press);
            boolean primary = Boolean.TRUE.equals(button.getClientProperty("glass.primary"));
            boolean pressed = button.getModel().isPressed();
            Object hoverValue = button.getClientProperty("glass.hover");
            float hoverT = hoverValue instanceof Float ? (Float) hoverValue : 0f;
            if (button.getModel().isRollover() && hoverT < 0.05f) hoverT = 0.05f;
            int baseAlpha = primary ? 192 : 170;
            int hoverAlpha = primary ? 224 : 206;
            int alpha = (int) (baseAlpha + (hoverAlpha - baseAlpha) * hoverT);
            if (pressed) alpha = primary ? 168 : 128;
            if (!button.isEnabled()) alpha = primary ? 90 : 74;
            Color base = primary ? ACCENT : Color.WHITE;
            int arc = Math.min(18, height);
            Shape shape = new RoundRectangle2D.Float(0.5f, 0.5f, width - 1f, height - 1f, arc, arc);

            int shadowAlpha = (int) ((button.isEnabled() ? 24 : 10) * (1f - 0.85f * press));
            if (shadowAlpha > 0) {
                g2.setColor(new Color(15, 23, 42, shadowAlpha));
                g2.fillRoundRect(1, 3 + sink, width - 2, height - 3, arc, arc);
            }

            g2.translate(0, sink);
            g2.setColor(new Color(base.getRed(), base.getGreen(), base.getBlue(), alpha));
            g2.fill(shape);

            g2.clip(shape);
            g2.setPaint(new GradientPaint(0, 0, new Color(255, 255, 255, primary ? 70 : 110), 0, height * 0.6f, new Color(255, 255, 255, 0)));
            g2.fillRect(0, 0, width, height);

            g2.setPaint(new GradientPaint(0, 0, new Color(255, 255, 255, primary ? 130 : 205),
                0, height, new Color(255, 255, 255, 70)));
            g2.setStroke(new BasicStroke(1f));
            g2.draw(shape);
            paintRipple(g2, button, shape);
            g2.dispose();
        }
    }
}
