import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Window;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;

public final class DownloadProgressDialog {
    private final JDialog dialog;
    private final JLabel status = new JLabel("准备中...");
    private final JProgressBar progress = new JProgressBar(0, 100);
    private final JButton close = new ModernButton("关闭");
    private volatile boolean finished;

    public DownloadProgressDialog(Window owner, String title) {
        dialog = new JDialog(owner, title, JDialog.ModalityType.MODELESS);
        dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        progress.setStringPainted(true);
        progress.setValue(0);
        close.setEnabled(false);
        close.addActionListener(event -> {
            if (finished) dialog.dispose();
        });
        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        footer.add(close);
        JPanel content = new JPanel(new BorderLayout(8, 12));
        content.setBorder(javax.swing.BorderFactory.createEmptyBorder(14, 16, 12, 16));
        content.add(status, BorderLayout.NORTH);
        content.add(progress, BorderLayout.CENTER);
        content.add(footer, BorderLayout.SOUTH);
        dialog.setContentPane(content);
        dialog.setSize(520, 145);
        dialog.setLocationRelativeTo(owner);
    }

    public void show() {
        SwingUtilities.invokeLater(() -> dialog.setVisible(true));
    }

    public LauncherAPI.ProgressListener listener() {
        return (percent, detail) -> update(percent, detail);
    }

    public void update(int percent, String detail) {
        SwingUtilities.invokeLater(() -> {
            progress.setIndeterminate(percent < 0);
            if (percent >= 0) progress.setValue(Math.max(0, Math.min(100, percent)));
            status.setText(detail == null || detail.isEmpty() ? "处理中..." : detail);
        });
    }

    public void complete(String message) {
        finish(message, 100);
    }

    public void fail(String message) {
        finish(message, progress.getValue());
    }

    private void finish(String message, int value) {
        finished = true;
        SwingUtilities.invokeLater(() -> {
            progress.setIndeterminate(false);
            progress.setValue(value);
            status.setText(message);
            close.setEnabled(true);
            dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        });
    }
}
