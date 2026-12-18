import java.awt.Dimension;
import java.awt.Rectangle;
import javax.swing.JPanel;
import javax.swing.Scrollable;

/**
 * 配合 {@link WrapLayout} 用的容器：宽度跟着视口走，高度按换行结果自己长。
 *
 * <p>不实现 {@link Scrollable} 的话，JScrollPane 会按"一行排开"的宽度给视口，
 * 于是永远不换行、右边的胶囊被直接裁掉。</p>
 */
public class WrapPanel extends JPanel implements Scrollable {

    public WrapPanel() {
        super(new WrapLayout(java.awt.FlowLayout.LEFT, 8, 8));
    }

    @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
    @Override public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 18; }
    @Override public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) { return visible.height; }
    @Override public boolean getScrollableTracksViewportWidth() { return true; }
    @Override public boolean getScrollableTracksViewportHeight() { return false; }
}
