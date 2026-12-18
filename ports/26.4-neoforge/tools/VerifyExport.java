import org.jcodec.api.FrameGrab;
import org.jcodec.common.io.NIOUtils;
import org.jcodec.common.io.SeekableByteChannel;
import org.jcodec.common.model.Picture;
import org.jcodec.scale.AWTUtil;

import javax.imageio.ImageIO;
import java.io.File;

public class VerifyExport {
    public static void main(String[] args) throws Exception {
        File f = new File(args[0]);
        try (SeekableByteChannel ch = NIOUtils.readableChannel(f)) {
            FrameGrab grab = FrameGrab.createFrameGrab(ch);
            var meta = grab.getVideoTrack().getMeta();
            System.out.println("duration=" + meta.getTotalDuration() + " frames=" + meta.getTotalFrames());
            Picture p = grab.getNativeFrame();
            System.out.println("size=" + p.getWidth() + "x" + p.getHeight());
            ImageIO.write(AWTUtil.toBufferedImage(p), "png", new File(args[1]));
            System.out.println("first-frame ok");
        }
    }
}
