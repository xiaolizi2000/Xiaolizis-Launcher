import org.jcodec.api.FrameGrab;
import org.jcodec.common.model.Picture;
import org.jcodec.scale.AWTUtil;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

public class RenderTest {
    public static void main(String[] a) throws Exception {
        BufferedImage out = new BufferedImage(640, 360, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, 640, 360);
        Picture pic = FrameGrab.getFrameAtSec(new File(a[0]), 0.1);
        BufferedImage img = AWTUtil.toBufferedImage(pic);
        int cw = (int) Math.round(0.9926470588235294 * 640);
        int ch = (int) Math.round(1.0 * 360);
        int cx = (int) Math.round(0.003676470588235281 * 640 + 0.9926470588235294 * 640 / 2.0);
        int cy = (int) Math.round(0 * 360 + 1.0 * 360 / 2.0);
        g.setComposite(AlphaComposite.SrcOver.derive(1f));
        g.translate(cx, cy);
        g.drawImage(img, -cw / 2, -ch / 2, cw, ch, null);
        g.dispose();
        ImageIO.write(out, "png", new File(a[1]));
        System.out.println("saved " + out.getWidth() + "x" + out.getHeight() + " src=" + img.getWidth() + "x" + img.getHeight());
    }
}
