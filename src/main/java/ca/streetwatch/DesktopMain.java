package ca.streetwatch;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;

/** Optional desktop entry point; the executable JAR still starts the existing CLI. */
public final class DesktopMain {
    private DesktopMain() { }

    public static void main(String[] args) {
        if (GraphicsEnvironment.isHeadless()) {
            System.err.println("StreetWatch desktop requires a graphical display. The CLI remains available.");
            return;
        }
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (ReflectiveOperationException | UnsupportedLookAndFeelException ex) {
                // Swing's default appearance is a usable fallback.
            }
            JFrame window = new JFrame("StreetWatch Montréal");
            window.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            window.setContentPane(new StreetWatchPanel());
            window.setMinimumSize(new Dimension(760, 640));
            window.setSize(1000, 800);
            window.setLocationRelativeTo(null);
            window.setVisible(true);
        });
    }
}
