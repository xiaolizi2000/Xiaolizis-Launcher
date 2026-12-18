import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JColorChooser;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;

public final class SkinEditorDialog extends JDialog {
    private final SkinCanvas canvas;
    private final SkinModelPreview preview;
    private final Consumer<File> onSave;
    private final JLabel colorSample = new JLabel(" ");
    private Color paintColor = new Color(40, 160, 80);

    public SkinEditorDialog(JDialog owner, boolean english, BufferedImage source,
                            BufferedImage cape, boolean slim, Consumer<File> onSave) {
        super(owner, english ? "Skin texture editor" : "皮肤展开图编辑器", ModalityType.APPLICATION_MODAL);
        this.onSave = onSave;
        canvas = new SkinCanvas(copyImage(source));
        preview = new SkinModelPreview();
        preview.setPreview(canvas.getImage(), cape, slim);
        canvas.setChangeListener(image -> preview.setPreview(image, cape, slim));

        JPanel tools = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 6));
        JButton chooseColor = new JButton(english ? "Color" : "选择颜色");
        JButton eraser = new JButton(english ? "Eraser" : "橡皮擦");
        JButton undo = new JButton(english ? "Undo" : "撤销");
        JButton zoomOut = new JButton("-");
        JButton zoomIn = new JButton("+");
        JButton export = new JButton(english ? "Save PNG..." : "另存为 PNG...");
        colorSample.setOpaque(true);
        colorSample.setBackground(paintColor);
        colorSample.setPreferredSize(new Dimension(24, 24));
        tools.add(chooseColor);
        tools.add(colorSample);
        tools.add(eraser);
        tools.add(undo);
        tools.add(zoomOut);
        tools.add(zoomIn);
        tools.add(new JLabel(english
            ? "Left-drag: paint  |  Right-click: pick color"
            : "左键拖动绘制  |  右键吸取颜色"));
        tools.add(export);

        chooseColor.addActionListener(event -> {
            Color selected = JColorChooser.showDialog(this,
                english ? "Choose paint color" : "选择绘制颜色", paintColor);
            if (selected != null) {
                paintColor = selected;
                colorSample.setBackground(selected);
                canvas.setPaintColor(selected);
            }
        });
        eraser.addActionListener(event -> {
            canvas.setEraser(true);
            colorSample.setBackground(new Color(220, 220, 220));
        });
        undo.addActionListener(event -> canvas.undo());
        zoomOut.addActionListener(event -> canvas.setPixelSize(canvas.getPixelSize() - 1));
        zoomIn.addActionListener(event -> canvas.setPixelSize(canvas.getPixelSize() + 1));
        export.addActionListener(event -> savePng(english));

        JPanel texturePanel = new JPanel(new BorderLayout());
        texturePanel.add(tools, BorderLayout.NORTH);
        texturePanel.add(new JScrollPane(canvas), BorderLayout.CENTER);
        JPanel previewPanel = new JPanel(new BorderLayout());
        previewPanel.add(new JLabel(english ? "Live 3D preview" : "实时 3D 预览",
            JLabel.CENTER), BorderLayout.NORTH);
        previewPanel.add(preview, BorderLayout.CENTER);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, texturePanel, previewPanel);
        split.setResizeWeight(0.58);
        add(split, BorderLayout.CENTER);
        setPreferredSize(new Dimension(1050, 700));
        pack();
        setLocationRelativeTo(owner);
    }

    private void savePng(boolean english) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(english ? "Save edited skin" : "保存编辑后的皮肤");
        chooser.setFileFilter(new FileNameExtensionFilter("PNG image", "png"));
        chooser.setSelectedFile(new File("edited-skin.png"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File selected = chooser.getSelectedFile();
        if (!selected.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".png")) {
            selected = new File(selected.getParentFile(), selected.getName() + ".png");
        }
        try {
            if (!ImageIO.write(canvas.getImage(), "png", selected)) {
                throw new IOException("PNG 编码器不可用。");
            }
            onSave.accept(selected);
            dispose();
        } catch (IOException ex) {
            LauncherActivityLog.error("[皮肤编辑] 保存 PNG 失败：" + ex.getMessage());
            javax.swing.JOptionPane.showMessageDialog(this, ex.getMessage(),
                english ? "Could not save skin" : "无法保存皮肤", javax.swing.JOptionPane.ERROR_MESSAGE);
        }
    }

    private static BufferedImage copyImage(BufferedImage source) {
        BufferedImage copy = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = copy.createGraphics();
        graphics.drawImage(source, 0, 0, null);
        graphics.dispose();
        return copy;
    }

    private static final class SkinCanvas extends JPanel {
        private BufferedImage image;
        private int pixelSize = 10;
        private Color paintColor = new Color(40, 160, 80);
        private boolean eraser;
        private final ArrayDeque<BufferedImage> undo = new ArrayDeque<>();
        private Consumer<BufferedImage> changeListener = ignored -> { };

        SkinCanvas(BufferedImage image) {
            this.image = image;
            setOpaque(true);
            setBackground(new Color(235, 235, 235));
            setPixelSize(pixelSize);
            MouseAdapter mouse = new MouseAdapter() {
                private boolean strokeStarted;
                @Override public void mousePressed(MouseEvent event) {
                    if (SwingUtilities.isRightMouseButton(event)) {
                        pickColor(event.getX(), event.getY());
                    } else if (SwingUtilities.isLeftMouseButton(event)) {
                        remember();
                        strokeStarted = true;
                        paintAt(event.getX(), event.getY());
                    }
                }
                @Override public void mouseDragged(MouseEvent event) {
                    if (strokeStarted && (event.getModifiersEx() & MouseEvent.BUTTON1_DOWN_MASK) != 0) {
                        paintAt(event.getX(), event.getY());
                    }
                }
                @Override public void mouseReleased(MouseEvent event) { strokeStarted = false; }
            };
            addMouseListener(mouse);
            addMouseMotionListener(mouse);
        }

        void setChangeListener(Consumer<BufferedImage> listener) {
            changeListener = listener;
        }

        BufferedImage getImage() { return image; }
        int getPixelSize() { return pixelSize; }

        void setPixelSize(int value) {
            pixelSize = Math.max(4, Math.min(20, value));
            setPreferredSize(new Dimension(image.getWidth() * pixelSize, image.getHeight() * pixelSize));
            revalidate();
            repaint();
        }

        void setPaintColor(Color color) { paintColor = color; eraser = false; }
        void setEraser(boolean value) { eraser = value; }

        void undo() {
            if (!undo.isEmpty()) {
                image = undo.removeLast();
                repaint();
                changeListener.accept(image);
            }
        }

        private void remember() {
            BufferedImage snapshot = copyImage(image);
            if (undo.size() == 30) undo.removeFirst();
            undo.addLast(snapshot);
        }

        private void paintAt(int x, int y) {
            int imageX = x / pixelSize;
            int imageY = y / pixelSize;
            if (imageX < 0 || imageX >= image.getWidth() || imageY < 0 || imageY >= image.getHeight()) return;
            image.setRGB(imageX, imageY, eraser ? 0x00000000 : paintColor.getRGB());
            repaint(imageX * pixelSize, imageY * pixelSize, pixelSize, pixelSize);
            changeListener.accept(image);
        }

        private void pickColor(int x, int y) {
            int imageX = x / pixelSize;
            int imageY = y / pixelSize;
            if (imageX >= 0 && imageX < image.getWidth() && imageY >= 0 && imageY < image.getHeight()) {
                paintColor = new Color(image.getRGB(imageX, imageY), true);
                eraser = false;
                repaint();
            }
        }

        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            int tile = Math.max(4, pixelSize / 2);
            for (int y = 0; y < image.getHeight() * pixelSize; y += tile) {
                for (int x = 0; x < image.getWidth() * pixelSize; x += tile) {
                    g.setColor(((x / tile + y / tile) & 1) == 0 ? Color.WHITE : new Color(210, 210, 210));
                    g.fillRect(x, y, tile, tile);
                }
            }
            g.drawImage(image, 0, 0, image.getWidth() * pixelSize, image.getHeight() * pixelSize, null);
            if (pixelSize >= 6) {
                g.setColor(new Color(0, 0, 0, 45));
                for (int x = 0; x <= image.getWidth(); x++) g.drawLine(x * pixelSize, 0, x * pixelSize, image.getHeight() * pixelSize);
                for (int y = 0; y <= image.getHeight(); y++) g.drawLine(0, y * pixelSize, image.getWidth() * pixelSize, y * pixelSize);
            }
            g.dispose();
        }
    }
}
