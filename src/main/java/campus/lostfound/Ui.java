package campus.lostfound;

import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.plaf.FontUIResource;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import java.awt.*;
import java.awt.geom.Path2D;
import java.util.Arrays;
import java.util.Set;

final class Ui {
    static final Color INK = new Color(0x182F2A), MUTED = new Color(0x556861);
    static final Color BORDER = new Color(0xCBD3CD), PAPER = new Color(0xF8F8F2);
    static final Color WHITE = Color.WHITE, TEAL = new Color(0x205E4F);
    static final Color NAVY = new Color(0x163C33), GOLD = new Color(0xF2C874);
    private static final Set<String> FONTS = Set.copyOf(Arrays.asList(
            GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
    private static final String SANS = FONTS.contains("Inter") ? "Inter"
            : FONTS.contains("Segoe UI") ? "Segoe UI" : Font.SANS_SERIF;
    private static final String SERIF = FONTS.contains("Baskervville") ? "Baskervville"
            : FONTS.contains("Georgia") ? "Georgia" : Font.SERIF;

    private Ui() {}

    static Font font(int style, int size) { return new Font(SANS, style, size); }
    static Font titleFont(int size) { return new Font(SERIF, Font.PLAIN, size); }

    static void install() {
        FontUIResource base = new FontUIResource(font(Font.PLAIN, 14));
        for (Object key : UIManager.getDefaults().keySet().toArray()) {
            if (key.toString().endsWith(".font")) UIManager.put(key, base);
        }
        UIManager.put("TextField.border", fieldBorder());
        UIManager.put("PasswordField.border", fieldBorder());
        UIManager.put("TextField.selectionBackground", new Color(0xCCE4D6));
        UIManager.put("TextArea.selectionBackground", new Color(0xCCE4D6));
        UIManager.put("TextField.selectionForeground", INK);
        UIManager.put("TextArea.selectionForeground", INK);
        UIManager.put("ComboBox.background", WHITE);
        UIManager.put("Panel.background", PAPER);
        UIManager.put("OptionPane.background", PAPER);
        UIManager.put("OptionPane.messageForeground", INK);
        UIManager.put("Label.foreground", INK);
        UIManager.put("Button.foreground", INK);
        UIManager.put("ScrollPane.border", BorderFactory.createLineBorder(BORDER));
        UIManager.put("Button.select", new Color(0xD5E6DA));
        UIManager.put("swing.boldMetal", false);
    }

    private static Border fieldBorder() {
        return BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(BORDER),
                BorderFactory.createEmptyBorder(7, 10, 7, 10));
    }

    static JPanel panel(LayoutManager layout, Color bg) {
        JPanel p = new JPanel(layout);
        p.setBackground(bg);
        return p;
    }

    static JLabel label(String text, int style, int size, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(font(style, size));
        label.setForeground(color);
        return label;
    }

    static JButton primary(String text) { return button(text, true); }
    static JButton secondary(String text) { return button(text, false); }

    private static JButton button(String text, boolean primary) {
        JButton b = new JButton(text);
        b.setFont(font(Font.BOLD, 13));
        b.setBackground(primary ? TEAL : WHITE);
        b.setForeground(primary ? WHITE : INK);
        b.setContentAreaFilled(false);
        b.setOpaque(true);
        b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(primary ? TEAL : BORDER),
                BorderFactory.createEmptyBorder(9, 15, 9, 15)));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.getModel().addChangeListener(e -> {
            if (!b.isEnabled()) b.setBackground(new Color(0xE8ECE6));
            else if (b.getModel().isPressed() || b.getModel().isRollover())
                b.setBackground(primary ? NAVY : new Color(0xEEF3ED));
            else b.setBackground(primary ? TEAL : WHITE);
        });
        return b;
    }

    static void styleTable(JTable t) {
        t.setFont(font(Font.PLAIN, 14));
        t.setForeground(INK);
        t.setBackground(WHITE);
        t.setRowHeight(42);
        t.setShowVerticalLines(false);
        t.setGridColor(new Color(0xE4E9E2));
        t.setIntercellSpacing(new Dimension(0, 1));
        t.setSelectionBackground(new Color(0xD9EBDD));
        t.setSelectionForeground(INK);
        t.setFillsViewportHeight(true);
        t.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        DefaultTableCellRenderer cells = new DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(JTable table, Object value,
                    boolean selected, boolean focus, int row, int column) {
                super.getTableCellRendererComponent(table, value, selected, focus, row, column);
                setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 8));
                return this;
            }
        };
        cells.putClientProperty("html.disable", true);
        t.setDefaultRenderer(Object.class, cells);
        JTableHeader h = t.getTableHeader();
        h.setFont(font(Font.BOLD, 12));
        h.setBackground(new Color(0xECF0E9));
        h.setForeground(MUTED);
        h.setPreferredSize(new Dimension(0, 34));
        h.setReorderingAllowed(false);
    }

    static void error(Component parent, RuntimeException e) {
        JOptionPane.showMessageDialog(parent, e.getMessage() == null ? "Please try again." : e.getMessage(),
                "Unable to complete action", JOptionPane.WARNING_MESSAGE);
    }

    static JLabel brand() {
        JLabel b = label("Campus Return", Font.BOLD, 20, WHITE);
        b.setIcon(new BrandMark());
        b.setIconTextGap(10);
        return b;
    }

    /** A luggage tag with a cut-out eyelet. */
    private static class BrandMark implements Icon {
        public int getIconWidth() { return 31; }
        public int getIconHeight() { return 32; }
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D pen = (Graphics2D) g.create();
            pen.translate(x, y);
            pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            pen.setColor(GOLD);
            Path2D tag = new Path2D.Float();
            tag.moveTo(4, 13); tag.lineTo(13, 4); tag.lineTo(26, 4);
            tag.lineTo(26, 17); tag.lineTo(15, 28); tag.closePath();
            pen.fill(tag);
            pen.setColor(NAVY);
            pen.fillOval(18, 8, 4, 4);
            pen.dispose();
        }
    }
}
