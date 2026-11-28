package campus.lostfound;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;

public final class Main {
    private final LostFoundService service;
    private final BufferedImage cover;
    private final JFrame window = new JFrame("Campus Return — College Lost and Found");

    private Main(LostFoundService service, BufferedImage cover, boolean setup) {
        this.service = service;
        this.cover = cover;
        window.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        window.setMinimumSize(new Dimension(Math.min(860, screen.width), Math.min(560, screen.height)));
        window.setSize(Math.min(1120, screen.width), Math.min(740, screen.height));
        window.setLocationRelativeTo(null);
        signIn(setup);
        window.setVisible(true);
    }

    private void signIn(boolean setup) {
        window.setContentPane(new AuthPanel(service, cover, setup, this::signedIn));
        window.setTitle("Campus Return — College Lost and Found");
        window.revalidate();
        window.repaint();
    }

    private void signedIn(User user) {
        Runnable logout = () -> signIn(false);
        JPanel workspace = user.isAdmin() ? new AdminDashboard(service, user, logout)
                                         : new StudentDashboard(service, user, logout);
        window.getRootPane().setDefaultButton(null);
        window.setContentPane(workspace);
        window.setTitle("Campus Return — " + (user.isAdmin() ? "Administrator" : "Student") + " workspace");
        window.revalidate();
        window.repaint();
    }

    public static void main(String[] args) {
        Path data = Path.of(System.getProperty("campusreturn.dataDir",
                Path.of(System.getProperty("user.home"), ".campus-return").toString())).toAbsolutePath().normalize();
        try {
            Files.createDirectories(data);
            Class.forName("org.h2.Driver");
            LostFoundService service = new LostFoundService("jdbc:h2:file:"
                    + data.resolve("records").toString().replace('\\', '/') + ";DB_CLOSE_DELAY=-1");
            boolean setup = service.needsAdministrator();
            URL resource = Main.class.getResource("campus.jpg");
            BufferedImage cover = resource == null ? null : ImageIO.read(resource);
            SwingUtilities.invokeLater(() -> {
                Ui.install();
                new Main(service, cover, setup);
            });
        } catch (IOException | RuntimeException | ClassNotFoundException e) {
            e.printStackTrace(System.err);
            String message = e instanceof ClassNotFoundException
                    ? "The H2 JDBC driver is missing. Keep the lib folder beside CampusReturn.jar."
                    : "Could not open the campus records in " + data + ".\nClose any other running copy and check that this folder is writable.";
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(null, message,
                    "Campus Return could not start", JOptionPane.ERROR_MESSAGE));
        }
    }
}
