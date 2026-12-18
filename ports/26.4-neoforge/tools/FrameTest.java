import org.jcodec.api.FrameGrab;
import org.jcodec.common.model.Picture;
import org.jcodec.scale.AWTUtil;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;

public class FrameTest {
    public static void main(String[] a) throws Exception {
        for (double t : new double[]{0.0, 0.1, 0.15, 1.0}) {
            try {
                Picture pic = FrameGrab.getFrameAtSec(new File(a[0]), t);
                System.out.println(t + " pic=" + pic);
                if (pic != null) {
                    BufferedImage img = AWTUtil.toBufferedImage(pic);
                    System.out.println("  img=" + img.getWidth() + "x" + img.getHeight()
                            + " argb@10,10=" + Integer.toHexString(img.getRGB(10, 10)));
                    if (t == 0.1) ImageIO.write(img, "png", new File(a[1]));
                }
            } catch (Throwable e) {
                System.out.println(t + " ERR " + e);
            }
        }
    }
}
