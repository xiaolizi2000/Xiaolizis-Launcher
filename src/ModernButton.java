import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.AlphaComposite;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import javax.swing.JButton;
import javax.swing.Timer;

public class ModernButton extends JButton {
    private float scale = 1f;
    private float scaleVelocity;
    private float targetScale = 1f;
    private float hoverOpacity;
    private float targetHoverOpacity;
    private long lastFrameTime;
    private long rippleStartTime;
    private Timer animation;
    private Timer pulseReset;
    private float rippleX;
    private float rippleY;
    private float rippleRadius;
    private float rippleOpacity;
    private float maxRippleRadius;

    public ModernButton(String text) {
        super(text);
        putClientProperty("JButton.buttonType", "roundRect");
        setFont(new java.awt.Font(java.awt.Font.DIALOG, getFont().getStyle(), getFont().getSize()));
        setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        animation = new Timer(15, event -> updateAnimation());
        animation.setCoalesce(true);
        addPropertyChangeListener("enabled", event -> {
            if (!isEnabled()) {
                if (pulseReset != null) pulseReset.stop();
                animateTo(1f);
                targetHoverOpacity = 0f;
                startAnimation();
            }
        });
        addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent event) {
                if (isEnabled()) {
                    animateTo(1.015f);
                    targetHoverOpacity = 0.055f;
                    startAnimation();
                }
            }

            @Override public void mouseExited(MouseEvent event) {
                if (isEnabled()) {
                    animateTo(1f);
                    targetHoverOpacity = 0f;
                    startAnimation();
                }
            }

            @Override public void mousePressed(MouseEvent event) {
                if (isEnabled() && event.getButton() == MouseEvent.BUTTON1) {
                    animateTo(0.965f);
                    targetHoverOpacity = 0.085f;
                    startRipple(event.getX(), event.getY());
                }
            }

            @Override public void mouseReleased(MouseEvent event) {
                if (!isEnabled() || event.getButton() != MouseEvent.BUTTON1) return;
                animateTo(1.025f);
                targetHoverOpacity = getModel().isRollover() ? 0.055f : 0f;
                startAnimation();
                if (pulseReset != null) pulseReset.stop();
                pulseReset = new Timer(90, timerEvent -> {
                    pulseReset.stop();
                    animateTo(getModel().isRollover() ? 1.012f : 1f);
                });
                pulseReset.setRepeats(false);
                pulseReset.start();
            }
        });
    }

    private void animateTo(float target) {
        targetScale = target;
        startAnimation();
    }

    private void startRipple(float x, float y) {
        rippleX = x;
        rippleY = y;
        rippleRadius = 0f;
        rippleOpacity = 0.18f;
        maxRippleRadius = (float) Math.hypot(getWidth(), getHeight()) * 1.15f;
        rippleStartTime = System.nanoTime();
        startAnimation();
    }

    private void startAnimation() {
        if (!animation.isRunning()) {
            lastFrameTime = System.nanoTime();
            animation.start();
        }
    }

    private void updateAnimation() {
        long now = System.nanoTime();
        float deltaSeconds = Math.min((now - lastFrameTime) / 1_000_000_000f, 0.05f);
        lastFrameTime = now;

        float displacement = targetScale - scale;
        float acceleration = 260f * displacement - 32f * scaleVelocity;
        scaleVelocity += acceleration * deltaSeconds;
        scale += scaleVelocity * deltaSeconds;
        hoverOpacity += (targetHoverOpacity - hoverOpacity) * Math.min(1f, 18f * deltaSeconds);

        if (Math.abs(targetScale - scale) < 0.0008f && Math.abs(scaleVelocity) < 0.003f) {
            scale = targetScale;
            scaleVelocity = 0f;
        }
        if (Math.abs(targetHoverOpacity - hoverOpacity) < 0.002f) hoverOpacity = targetHoverOpacity;

        if (rippleOpacity > 0f) {
            float progress = Math.min(1f, (now - rippleStartTime) / 480_000_000f);
            float eased = 1f - (1f - progress) * (1f - progress) * (1f - progress);
            rippleRadius = maxRippleRadius * eased;
            rippleOpacity = 0.18f * (1f - progress);
            if (progress >= 1f) rippleOpacity = 0f;
        }

        repaint();
        if (scaleVelocity == 0f && rippleOpacity <= 0f && hoverOpacity == targetHoverOpacity) animation.stop();
    }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        if (hoverOpacity > 0f) {
            Graphics2D hover = (Graphics2D) graphics.create();
            hover.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            hover.setComposite(AlphaComposite.SrcOver.derive(hoverOpacity));
            hover.setColor(Color.WHITE);
            hover.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 16, 16));
            hover.dispose();
        }
        if (rippleOpacity <= 0f || rippleRadius <= 0f) return;
        Graphics2D ripple = (Graphics2D) graphics.create();
        ripple.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        ripple.clip(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 16, 16));
        ripple.setComposite(AlphaComposite.SrcOver.derive(rippleOpacity));
        ripple.setColor(Color.WHITE);
        ripple.fillOval((int) (rippleX - rippleRadius), (int) (rippleY - rippleRadius),
            (int) (rippleRadius * 2), (int) (rippleRadius * 2));
        ripple.dispose();
    }

    @Override public void paint(Graphics graphics) {
        if (Math.abs(scale - 1f) < 0.0001f || getWidth() <= 0 || getHeight() <= 0) {
            super.paint(graphics);
            return;
        }
        Graphics2D scaled = (Graphics2D) graphics.create();
        scaled.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        scaled.translate((getWidth() - getWidth() * scale) / 2f, (getHeight() - getHeight() * scale) / 2f);
        scaled.scale(scale, scale);
        super.paint(scaled);
        scaled.dispose();
    }
}
