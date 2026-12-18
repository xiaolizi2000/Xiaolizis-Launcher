import java.awt.AlphaComposite;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import javax.swing.JPanel;
import javax.swing.Timer;

public final class AnimatedCardPanel extends JPanel {
    private static final int TRANSITION_MILLIS = 260;
    private final CardLayout cardLayout = new CardLayout();
    private String currentCard;
    private BufferedImage previousFrame;
    private long transitionStart;
    private int transitionDirection = 1;
    private final Timer transitionTimer;

    public AnimatedCardPanel() {
        super();
        setLayout(cardLayout);
        transitionTimer = new Timer(15, event -> advanceTransition());
        transitionTimer.setCoalesce(true);
    }

    public void addCard(Component component, String name) {
        add(component, name);
        if (currentCard == null) currentCard = name;
    }

    public void showCard(String name) {
        if (name == null || name.equals(currentCard)) return;

        BufferedImage frame = captureCurrentFrame();
        cardLayout.show(this, name);
        currentCard = name;

        if (frame == null) {
            clearTransition();
            repaint();
            return;
        }

        previousFrame = frame;
        transitionDirection = "tools".equals(name) ? -1 : 1;
        transitionStart = System.nanoTime();
        if (!transitionTimer.isRunning()) transitionTimer.start();
        repaint();
    }

    private BufferedImage captureCurrentFrame() {
        if (currentCard == null || getWidth() <= 0 || getHeight() <= 0
                || !isShowing() || hasVisibleNativeCanvas(this)) {
            return null;
        }
        BufferedImage frame = new BufferedImage(getWidth(), getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = frame.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        paint(graphics);
        graphics.dispose();
        return frame;
    }

    private boolean hasVisibleNativeCanvas(Component component) {
        if (!component.isVisible()) return false;
        if (component instanceof java.awt.Canvas && component.isShowing()) return true;
        if (component instanceof Container) {
            for (Component child : ((Container) component).getComponents()) {
                if (hasVisibleNativeCanvas(child)) return true;
            }
        }
        return false;
    }

    private void advanceTransition() {
        if (System.nanoTime() - transitionStart >= TRANSITION_MILLIS * 1_000_000L) {
            clearTransition();
        }
        repaint();
    }

    private void clearTransition() {
        transitionTimer.stop();
        previousFrame = null;
    }

    @Override
    protected void paintChildren(Graphics graphics) {
        super.paintChildren(graphics);
        BufferedImage frame = previousFrame;
        if (frame == null) return;

        float progress = Math.min(1f, (System.nanoTime() - transitionStart)
            / (TRANSITION_MILLIS * 1_000_000f));
        float eased = 1f - (1f - progress) * (1f - progress) * (1f - progress);
        int offset = Math.round(18f * eased * transitionDirection);
        Graphics2D overlay = (Graphics2D) graphics.create();
        overlay.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        overlay.setComposite(AlphaComposite.SrcOver.derive(1f - eased));
        overlay.drawImage(frame, offset, 0, getWidth(), getHeight(), null);
        overlay.dispose();
    }
}
