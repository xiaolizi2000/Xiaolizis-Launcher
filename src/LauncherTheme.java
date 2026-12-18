import java.awt.Color;
import javax.swing.UIManager;

public final class LauncherTheme {
    public static final Color GREEN = new Color(76, 175, 80);
    public static final Color GREEN_DARK = new Color(56, 142, 60);
    public static final Color GREEN_LIGHT = new Color(139, 195, 74);

    private LauncherTheme() {}

    public static void apply() {
        UIManager.put("Component.accentColor", GREEN);
        UIManager.put("Component.focusColor", new Color(76, 175, 80, 120));
        UIManager.put("ProgressBar.foreground", GREEN);
        UIManager.put("TabbedPane.underlineColor", GREEN);
        UIManager.put("TabbedPane.selectedBackground", Color.WHITE);
    }
}
