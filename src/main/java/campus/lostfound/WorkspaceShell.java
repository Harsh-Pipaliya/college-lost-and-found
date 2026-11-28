package campus.lostfound;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Shared navigation frame for the two role-specific workspaces. */
final class WorkspaceShell extends JPanel {
    private static final Color PALE = new Color(0xBBD0C3);
    private final Map<String, JButton> links = new LinkedHashMap<>();
    private final JPanel pageArea = Ui.panel(new BorderLayout(0, 22), Ui.PAPER);

    WorkspaceShell(String role, String name, String[] pages, Consumer<String> navigate, Runnable logout) {
        super(new BorderLayout());
        JPanel side = Ui.panel(new BorderLayout(), Ui.NAVY);
        side.setPreferredSize(new Dimension(222, 100));
        side.setBorder(new EmptyBorder(26, 17, 20, 17));
        JPanel menu = column(Ui.NAVY);
        JLabel brand = Ui.brand();
        brand.setAlignmentX(LEFT_ALIGNMENT);
        menu.add(brand);
        menu.add(Box.createVerticalStrut(37));
        JLabel group = Ui.label(role.toUpperCase(java.util.Locale.ROOT) + " WORKSPACE", Font.BOLD, 11, PALE);
        group.setBorder(new EmptyBorder(0, 8, 12, 0));
        menu.add(group);
        for (String page : pages) {
            JButton link = new JButton(page, new NavIcon(page));
            link.setIconTextGap(12);
            link.setFont(Ui.font(Font.PLAIN, 14));
            link.setHorizontalAlignment(SwingConstants.LEFT);
            link.setAlignmentX(LEFT_ALIGNMENT);
            link.setContentAreaFilled(false);
            link.setOpaque(true);
            link.setBorder(new EmptyBorder(10, 10, 10, 4));
            link.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
            link.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            link.addActionListener(e -> navigate.accept(page));
            links.put(page, link);
            menu.add(link);
            menu.add(Box.createVerticalStrut(3));
        }
        side.add(menu, BorderLayout.NORTH);
        JPanel account = column(Ui.NAVY);
        account.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(0x426356)));
        account.add(Box.createVerticalStrut(14));
        JLabel who = Ui.label("", Font.BOLD, 15, Ui.WHITE);
        who.putClientProperty("html.disable", true);
        who.setText(name);
        account.add(who);
        JButton signout = new JButton("Sign out");
        signout.setFont(Ui.font(Font.PLAIN, 13));
        signout.setForeground(PALE);
        signout.setBorder(new EmptyBorder(5, 0, 3, 8));
        signout.setContentAreaFilled(false);
        signout.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        signout.addActionListener(e -> logout.run());
        account.add(signout);
        side.add(account, BorderLayout.SOUTH);
        pageArea.setBorder(new EmptyBorder(26, 28, 22, 28));
        add(side, BorderLayout.WEST);
        add(pageArea, BorderLayout.CENTER);
    }

    void showPage(String page, String eyebrow, String title, String subtitle, JComponent body) {
        for (var entry : links.entrySet()) {
            boolean selected = entry.getKey().equals(page);
            JButton link = entry.getValue();
            link.setBackground(selected ? new Color(0x30594B) : Ui.NAVY);
            link.setForeground(selected ? Ui.GOLD : Ui.WHITE);
            link.setFont(Ui.font(selected ? Font.BOLD : Font.PLAIN, 14));
        }
        JPanel head = column(Ui.PAPER);
        head.add(Ui.label(eyebrow, Font.BOLD, 11, Ui.TEAL));
        head.add(Box.createVerticalStrut(6));
        JLabel heading = Ui.label(title, Font.PLAIN, 33, Ui.INK);
        heading.setFont(Ui.titleFont(33));
        head.add(heading);
        head.add(Box.createVerticalStrut(6));
        JTextArea sub = new JTextArea(subtitle);
        sub.setFont(Ui.font(Font.PLAIN, 14));
        sub.setForeground(Ui.MUTED);
        sub.setLineWrap(true);
        sub.setWrapStyleWord(true);
        sub.setEditable(false);
        sub.setFocusable(false);
        sub.setOpaque(false);
        sub.setAlignmentX(LEFT_ALIGNMENT);
        head.add(sub);
        pageArea.removeAll();
        pageArea.add(head, BorderLayout.NORTH);
        pageArea.add(body, BorderLayout.CENTER);
        pageArea.revalidate();
        pageArea.repaint();
    }

    private static JPanel column(Color color) {
        JPanel p = Ui.panel(null, color);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        return p;
    }

    private record NavIcon(String page) implements Icon {
        public int getIconWidth() { return 18; }
        public int getIconHeight() { return 18; }
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D p = (Graphics2D) g.create();
            p.translate(x, y);
            p.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            p.setColor(c.getForeground());
            p.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            if (page.equals("Browse items")) {
                p.drawOval(2, 2, 9, 9);
                p.drawLine(10, 10, 16, 16);
            } else if (page.equals("Students")) {
                p.drawOval(6, 2, 6, 6);
                p.drawArc(2, 10, 14, 10, 0, 180);
            } else if (page.toLowerCase(java.util.Locale.ROOT).contains("claim")) {
                p.drawRoundRect(2, 3, 14, 12, 3, 3);
                p.drawLine(5, 9, 8, 12);
                p.drawLine(8, 12, 13, 6);
            } else {
                p.drawRoundRect(3, 2, 12, 14, 2, 2);
                p.drawLine(6, 8, 12, 8);
                if (page.equals("Report an item")) p.drawLine(9, 5, 9, 11);
                else p.drawLine(6, 11, 10, 11);
            }
            p.dispose();
        }
    }
}
