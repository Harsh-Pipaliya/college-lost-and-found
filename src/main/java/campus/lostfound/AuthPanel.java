package campus.lostfound;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

final class AuthPanel extends JPanel {
    private enum Mode { SETUP, LOGIN, REGISTER }
    private final LostFoundService service;
    private final Consumer<User> signedIn;
    private final JPanel stage = Ui.panel(new GridBagLayout(), Ui.PAPER);
    private Mode mode;
    private JTextField name, email;
    private JPasswordField password, confirm;
    private JLabel message;
    private JButton submit, switchMode;

    AuthPanel(LostFoundService service, BufferedImage cover, boolean setup, Consumer<User> signedIn) {
        super(new GridLayout(1, 2));
        this.service = service;
        this.signedIn = signedIn;
        add(new Cover(cover));
        JScrollPane scroll = new JScrollPane(stage, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        add(scroll);
        showForm(setup ? Mode.SETUP : Mode.LOGIN);
    }

    private void showForm(Mode next) {
        mode = next;
        stage.removeAll();
        stage.setBorder(new EmptyBorder(20, 20, 20, 20));
        JPanel form = Ui.panel(null, Ui.PAPER);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.add(Ui.label(switch (mode) {
            case SETUP -> "FIRST-TIME SETUP";
            case LOGIN -> "CAMPUS ACCOUNT";
            case REGISTER -> "STUDENT REGISTRATION";
        }, Font.BOLD, 11, Ui.TEAL));
        form.add(Box.createVerticalStrut(8));
        JLabel heading = Ui.label(switch (mode) {
            case SETUP -> "Set up your campus";
            case LOGIN -> "Welcome back";
            case REGISTER -> "Create an account";
        }, Font.PLAIN, 34, Ui.INK);
        heading.setFont(Ui.titleFont(34));
        form.add(heading);
        form.add(Box.createVerticalStrut(8));
        form.add(Ui.label(switch (mode) {
            case SETUP -> "<html>Create the administrator account to start<br>reviewing reports and claims.</html>";
            case LOGIN -> "<html>Sign in to your lost and found workspace.</html>";
            case REGISTER -> "<html>Report lost or found items and track your claims.</html>";
        }, Font.PLAIN, 14, Ui.MUTED));
        form.add(Box.createVerticalStrut(24));
        if (mode != Mode.LOGIN) {
            name = new JTextField();
            field(form, "Full name", name);
        }
        email = new JTextField();
        field(form, "Email address", email);
        password = new JPasswordField();
        field(form, mode == Mode.LOGIN ? "Password" : "Password (8–128 characters)", password);
        if (mode != Mode.LOGIN) {
            confirm = new JPasswordField();
            field(form, "Confirm password", confirm);
        }
        message = Ui.label(" ", Font.PLAIN, 12, new Color(0xA2362D));
        message.setVisible(false);
        form.add(message);
        form.add(Box.createVerticalStrut(4));
        String action = switch (mode) {
            case SETUP -> "Create administrator account";
            case REGISTER -> "Create student account";
            case LOGIN -> "Sign in";
        };
        submit = Ui.primary(action);
        submit.setMaximumSize(new Dimension(Integer.MAX_VALUE, 43));
        submit.setPreferredSize(new Dimension(340, 43));
        submit.setAlignmentX(LEFT_ALIGNMENT);
        submit.addActionListener(e -> authenticate(action));
        form.add(submit);
        switchMode = null;
        if (mode != Mode.SETUP) {
            form.add(Box.createVerticalStrut(16));
            switchMode = Ui.secondary(mode == Mode.LOGIN ? "Register as a student" : "Back to sign in");
            switchMode.setAlignmentX(LEFT_ALIGNMENT);
            switchMode.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
            switchMode.addActionListener(e -> showForm(mode == Mode.LOGIN ? Mode.REGISTER : Mode.LOGIN));
            form.add(switchMode);
        }
        stage.add(form);
        stage.revalidate();
        stage.repaint();
        SwingUtilities.invokeLater(() -> {
            if (getRootPane() != null) getRootPane().setDefaultButton(submit);
            (mode == Mode.LOGIN ? email : name).requestFocusInWindow();
        });
    }

    private void field(JPanel form, String caption, JTextField input) {
        JLabel label = Ui.label(caption, Font.BOLD, 13, Ui.INK);
        label.setLabelFor(input);
        form.add(label);
        form.add(Box.createVerticalStrut(4));
        input.setForeground(Ui.INK);
        input.setAlignmentX(LEFT_ALIGNMENT);
        input.setPreferredSize(new Dimension(340, 37));
        input.setMaximumSize(new Dimension(Integer.MAX_VALUE, 37));
        form.add(input);
        form.add(Box.createVerticalStrut(12));
    }

    private void authenticate(String action) {
        if (!submit.isEnabled()) return;
        char[] secret = password.getPassword();
        if (mode != Mode.LOGIN) {
            char[] again = confirm.getPassword();
            boolean matches = Arrays.equals(secret, again);
            Arrays.fill(again, '\0');
            if (!matches) {
                Arrays.fill(secret, '\0');
                showError("The passwords do not match.");
                confirm.requestFocusInWindow();
                return;
            }
        }
        String address = email.getText(), fullName = mode == Mode.LOGIN ? "" : name.getText();
        Mode request = mode;
        message.setVisible(false);
        submit.setEnabled(false);
        submit.setText(mode == Mode.LOGIN ? "Signing in…" : "Creating account…");
        if (switchMode != null) switchMode.setEnabled(false);
        new SwingWorker<User, Void>() {
            @Override protected User doInBackground() {
                try {
                    return switch (request) {
                        case LOGIN -> service.login(address, secret);
                        case REGISTER -> service.register(fullName, address, secret);
                        case SETUP -> service.createAdministrator(fullName, address, secret);
                    };
                } finally {
                    Arrays.fill(secret, '\0');
                }
            }
            @Override protected void done() {
                submit.setEnabled(true);
                submit.setText(action);
                if (switchMode != null) switchMode.setEnabled(true);
                try {
                    User account = get();
                    password.setText("");
                    if (request != Mode.LOGIN) confirm.setText("");
                    signedIn.accept(account);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    showError("Sign-in was interrupted. Try again.");
                } catch (ExecutionException ex) {
                    showError(ex.getCause().getMessage());
                }
            }
        }.execute();
    }

    private void showError(String text) {
        message.setText("<html><div style='width:240px'>" + text.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;") + "</div></html>");
        message.setVisible(true);
        stage.revalidate();
    }

    private static class Cover extends JPanel {
        private final BufferedImage image;

        Cover(BufferedImage image) {
            super(new BorderLayout());
            this.image = image;
            setBackground(Ui.NAVY);
            setBorder(new EmptyBorder(30, 34, 34, 24));
            add(Ui.brand(), BorderLayout.NORTH);
            JPanel caption = new JPanel();
            caption.setOpaque(false);
            caption.setLayout(new BoxLayout(caption, BoxLayout.Y_AXIS));
            JPanel rule = Ui.panel(null, Ui.GOLD);
            rule.setAlignmentX(LEFT_ALIGNMENT);
            rule.setMaximumSize(new Dimension(42, 4));
            rule.setPreferredSize(new Dimension(42, 4));
            caption.add(rule);
            caption.add(Box.createVerticalStrut(14));
            JLabel title = Ui.label("<html>College lost<br>&amp; found.</html>", Font.PLAIN, 44, Ui.WHITE);
            title.setFont(Ui.titleFont(44));
            caption.add(title);
            add(caption, BorderLayout.SOUTH);
        }

        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D p = (Graphics2D) g.create();
            int w = getWidth(), h = getHeight();
            if (image != null) {
                double scale = Math.max(w / (double) image.getWidth(), h / (double) image.getHeight());
                int iw = (int) Math.ceil(image.getWidth() * scale), ih = (int) Math.ceil(image.getHeight() * scale);
                p.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                p.drawImage(image, (w - iw) / 2, (h - ih) / 2, iw, ih, null);
            }
            Color clear = new Color(7, 26, 20, 0);
            p.setPaint(new GradientPaint(0, 0, new Color(7, 26, 20, 172), 0, h * .28f, clear));
            p.fillRect(0, 0, w, h);
            p.setPaint(new GradientPaint(0, h * .54f, clear, 0, h, new Color(7, 26, 20, 215)));
            p.fillRect(0, 0, w, h);
            p.dispose();
        }
    }
}
