package campus.lostfound;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.*;
import java.awt.event.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;

/** Administrator's report, claim and student registers. */
public final class AdminDashboard extends JPanel {
    private enum View {
        REPORTS("Item reports", "Review submissions and update item availability.",
                new String[]{"Item", "Type", "Location", "Reported by", "Status"},
                new String[]{"All statuses", "Pending", "Available", "Returned", "Closed", "Rejected"},
                "No item reports yet", "Student reports will appear here for review.", "View report"),
        CLAIMS("Claims", "Review ownership evidence and record claim decisions.",
                new String[]{"Item", "Claimant", "Email address", "Status"},
                new String[]{"All statuses", "Pending", "Approved", "Rejected"},
                "No claims yet", "Claims submitted for found items will appear here.", "View claim"),
        STUDENTS("Students", "Manage access to student accounts.",
                new String[]{"Student", "Email address", "Status"},
                new String[]{"All statuses", "Active", "Inactive"},
                "No student accounts yet", "Students will appear here when they register.", "View account");

        final String title, subtitle, empty, emptyHint, open;
        final String[] columns, filters;

        View(String title, String subtitle, String[] columns, String[] filters,
             String empty, String emptyHint, String open) {
            this.title = title;
            this.subtitle = subtitle;
            this.columns = columns;
            this.filters = filters;
            this.empty = empty;
            this.emptyHint = emptyHint;
            this.open = open;
        }
    }

    private record Field(String label, String value) {}
    private record Decision(String label, String success, Runnable save) {}
    private record Row(String title, String reference, String status, String[] cells,
                       List<Field> details, List<Decision> decisions) {
        boolean matches(String query) {
            if (query.isEmpty()) return true;
            if (reference.toLowerCase(Locale.ROOT).contains(query)) return true;
            for (String cell : cells) {
                if (cell.toLowerCase(Locale.ROOT).contains(query)) return true;
            }
            return details.stream().anyMatch(field -> field.value().toLowerCase(Locale.ROOT).contains(query));
        }
    }

    private final LostFoundService service;
    private final User user;
    private final WorkspaceShell shell;
    private final JPanel content = Ui.panel(new BorderLayout(0, 12), Ui.PAPER);
    private final JTextField search = new JTextField();
    private final JComboBox<String> filter = new JComboBox<>();
    private final JButton refresh = Ui.secondary("Refresh");
    private final JButton open = Ui.primary("View report");
    private final JLabel count = Ui.label(" ", Font.PLAIN, 13, Ui.MUTED);
    private final CardLayout cards = new CardLayout();
    private final JPanel cardPanel = Ui.panel(cards, Ui.WHITE);
    private final JLabel emptyTitle = Ui.label("Loading records…", Font.BOLD, 18, Ui.INK);
    private final JLabel emptyHint = Ui.label(" ", Font.PLAIN, 13, Ui.MUTED);
    private final RegisterModel model = new RegisterModel();
    private final JTable table = new JTable(model);
    private View current = View.REPORTS;
    private List<Row> records = List.of();
    private int request;
    private boolean loading;
    private boolean failed;

    public AdminDashboard(LostFoundService service, User user, Runnable logout) {
        super(new BorderLayout());
        this.service = service;
        this.user = user;
        String[] pages = Arrays.stream(View.values()).map(view -> view.title).toArray(String[]::new);
        shell = new WorkspaceShell("Administrator", user.name(), pages, this::navigate, logout);
        buildRegister();
        add(shell);
        navigate(View.REPORTS.title);
    }

    private void buildRegister() {
        JPanel toolbar = Ui.panel(new BorderLayout(10, 0), Ui.PAPER);
        search.setFont(Ui.font(Font.PLAIN, 14));
        search.setMargin(new Insets(6, 9, 6, 9));
        search.getAccessibleContext().setAccessibleName("Search records");
        JLabel searchLabel = Ui.label("Search", Font.BOLD, 13, Ui.INK);
        searchLabel.setLabelFor(search);
        JPanel searchBox = Ui.panel(new BorderLayout(8, 0), Ui.PAPER);
        searchBox.add(searchLabel, BorderLayout.WEST);
        searchBox.add(search, BorderLayout.CENTER);
        toolbar.add(searchBox, BorderLayout.CENTER);
        JPanel scope = Ui.panel(new FlowLayout(FlowLayout.RIGHT, 6, 0), Ui.PAPER);
        filter.getAccessibleContext().setAccessibleName("Filter by status");
        filter.setFont(Ui.font(Font.PLAIN, 13));
        scope.add(filter);
        scope.add(refresh);
        toolbar.add(scope, BorderLayout.EAST);
        content.add(toolbar, BorderLayout.NORTH);

        Ui.styleTable(table);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(Ui.WHITE);
        cardPanel.add(scroll, "table");
        JPanel empty = Ui.panel(new GridBagLayout(), Ui.WHITE);
        JPanel message = Ui.panel(new GridLayout(0, 1, 0, 5), Ui.WHITE);
        emptyTitle.setHorizontalAlignment(SwingConstants.CENTER);
        emptyHint.setHorizontalAlignment(SwingConstants.CENTER);
        message.add(emptyTitle);
        message.add(emptyHint);
        empty.add(message);
        cardPanel.add(empty, "empty");
        cardPanel.setBorder(BorderFactory.createLineBorder(Ui.BORDER));
        content.add(cardPanel, BorderLayout.CENTER);

        JPanel footer = Ui.panel(new BorderLayout(12, 0), Ui.PAPER);
        footer.add(count, BorderLayout.CENTER);
        footer.add(open, BorderLayout.EAST);
        content.add(footer, BorderLayout.SOUTH);
        refresh.addActionListener(event -> load(""));
        filter.addActionListener(event -> applyFilter());
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent event) { applyFilter(); }
            public void removeUpdate(DocumentEvent event) { applyFilter(); }
            public void changedUpdate(DocumentEvent event) { applyFilter(); }
        });
        table.getSelectionModel().addListSelectionListener(event ->
                open.setEnabled(!loading && table.getSelectedRow() >= 0));
        open.addActionListener(event -> openSelected());
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent event) {
                if (SwingUtilities.isLeftMouseButton(event) && event.getClickCount() == 2
                        && table.rowAtPoint(event.getPoint()) >= 0) openSelected();
            }
        });
        table.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "review-record");
        table.getActionMap().put("review-record", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) { openSelected(); }
        });
    }

    private void navigate(String page) {
        current = Arrays.stream(View.values()).filter(view -> view.title.equals(page)).findFirst().orElseThrow();
        records = List.of();
        model.rows = List.of();
        model.columns = current.columns;
        model.fireTableStructureChanged();
        table.getColumnModel().getColumn(0).setPreferredWidth(180);
        table.getColumnModel().getColumn(current.columns.length - 1).setCellRenderer(new StatusRenderer());
        search.setText("");
        filter.setModel(new DefaultComboBoxModel<>(current.filters));
        open.setText(current.open);
        shell.showPage(page, "ADMINISTRATION", current.title, current.subtitle, content);
        load("");
    }

    private void load(String notice) {
        View view = current;
        int ticket = ++request;
        loading = true;
        failed = false;
        refresh.setEnabled(false);
        applyFilter();
        new SwingWorker<List<Row>, Void>() {
            @Override protected List<Row> doInBackground() {
                return switch (view) {
                    case REPORTS -> service.items(user).stream().map(AdminDashboard.this::reportRow).toList();
                    case CLAIMS -> claimRows();
                    case STUDENTS -> service.students(user).stream().map(AdminDashboard.this::studentRow).toList();
                };
            }
            @Override protected void done() {
                if (request != ticket) return;
                loading = false;
                refresh.setEnabled(true);
                try {
                    records = get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    failed = true;
                } catch (ExecutionException e) {
                    failed = true;
                    Ui.error(AdminDashboard.this, errorCause(e));
                }
                applyFilter();
                if (!notice.isEmpty() && !failed) count.setText(notice + "    " + count.getText());
            }
        }.execute();
    }

    private void applyFilter() {
        String query = search.getText().strip().toLowerCase(Locale.ROOT);
        String status = (String) filter.getSelectedItem();
        model.rows = records.stream().filter(row -> filter.getSelectedIndex() <= 0 || row.status().equals(status))
                .filter(row -> row.matches(query)).toList();
        model.fireTableDataChanged();
        int size = model.rows.size();
        open.setEnabled(false);
        if (loading || failed || size == 0) {
            boolean filtered = !records.isEmpty();
            emptyTitle.setText(loading ? "Loading records…" : failed ? "Records could not be loaded"
                    : filtered ? "No matching records" : current.empty);
            emptyHint.setText(loading ? " " : failed ? "Select Refresh to try again."
                    : filtered ? "Try another search or status." : current.emptyHint);
            cards.show(cardPanel, "empty");
        } else {
            cards.show(cardPanel, "table");
        }
        count.setText(loading || failed ? " " : size == records.size()
                ? size + (size == 1 ? " record" : " records") : size + " of " + records.size() + " records");
    }

    private Row reportRow(Item item) {
        String status = display(item.status()), type = display(item.type());
        List<Decision> decisions = switch (item.status()) {
            case PENDING -> List.of(
                    new Decision("Reject report", "Report rejected.", () -> service.reviewItem(user, item.id(), false)),
                    new Decision("Approve report", "Report approved.", () -> service.reviewItem(user, item.id(), true)));
            case AVAILABLE -> List.of(new Decision("Close report", "Report closed.", () -> service.closeItem(user, item.id())));
            default -> List.of();
        };
        List<Field> fields = new ArrayList<>(List.of(new Field("Report type", type), new Field("Reported by", item.reporterName()),
                new Field("Category", item.category()), new Field("Where", item.location()),
                new Field("Date " + type.toLowerCase(Locale.ROOT), item.date().toString()), new Field("Description", item.description())));
        if (item.status() == ItemStatus.AVAILABLE) {
            fields.add(new Field("Closing this report", "The item leaves the public listing and any pending claims are rejected."));
        }
        return new Row(item.title(), "Report #" + item.id(), status,
                new String[]{item.title(), type, item.location(), item.reporterName(), status}, fields, decisions);
    }

    private List<Row> claimRows() {
        List<Claim> claims = service.claims(user);
        if (claims.isEmpty()) return List.of();
        Map<Long, Item> items = new HashMap<>();
        for (Item item : service.items(user)) items.put(item.id(), item);
        Map<Long, User> students = new HashMap<>();
        for (User student : service.students(user)) students.put(student.id(), student);
        List<Row> rows = new ArrayList<>();
        for (Claim claim : claims) {
            Item item = items.get(claim.itemId());
            User claimant = students.get(claim.claimantId());
            String email = claimant == null ? "Unavailable" : claimant.email();
            String status = display(claim.status());
            List<Field> details = new ArrayList<>(List.of(new Field("Claimant", claim.claimantName()),
                    new Field("Email address", email), new Field("Ownership evidence", claim.evidence()),
                    new Field("Item report", "#" + claim.itemId() + " · " + claim.itemTitle())));
            if (item != null) {
                details.add(new Field("Found by", item.reporterName()));
                details.add(new Field("Location and date", item.location() + " · " + item.date()));
                details.add(new Field("Item description", item.description()));
            }
            List<Decision> decisions = List.of();
            if (claim.status() == ClaimStatus.PENDING) {
                details.add(new Field("Approving this claim", "The item is marked returned and any other pending claims are rejected."));
                decisions = List.of(new Decision("Reject claim", "Claim rejected.", () -> service.reviewClaim(user, claim.id(), false)),
                        new Decision("Approve claim", "Claim approved.", () -> service.reviewClaim(user, claim.id(), true)));
            }
            rows.add(new Row(claim.itemTitle(), "Claim #" + claim.id(), status,
                    new String[]{claim.itemTitle(), claim.claimantName(), email, status}, details, decisions));
        }
        return rows;
    }

    private Row studentRow(User student) {
        boolean active = student.active();
        String status = active ? "Active" : "Inactive";
        return new Row(student.name(), "Student #" + student.id(), status,
                new String[]{student.name(), student.email(), status},
                List.of(new Field("Email address", student.email()),
                        new Field("Account access", active ? "This student can sign in and use the lost and found."
                                : "Reactivate this account to restore the student's access.")),
                List.of(new Decision(active ? "Deactivate account" : "Reactivate account",
                        active ? "Account deactivated." : "Account reactivated.",
                        () -> service.setStudentActive(user, student.id(), !active))));
    }

    private void openSelected() {
        int selected = table.getSelectedRow();
        if (loading || selected < 0) return;
        Row row = model.rows.get(table.convertRowIndexToModel(selected));
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this), row.reference(), Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        JPanel body = Ui.panel(new BorderLayout(0, 14), Ui.WHITE);
        body.setBorder(new EmptyBorder(20, 22, 18, 22));
        JPanel header = Ui.panel(new BorderLayout(0, 8), Ui.WHITE);
        header.add(Ui.label(row.reference() + "   ·   " + row.status(), Font.BOLD, 13, Ui.TEAL), BorderLayout.NORTH);
        JTextArea title = readOnlyText(row.title(), 22, Font.BOLD);
        header.add(title, BorderLayout.CENTER);
        body.add(header, BorderLayout.NORTH);

        JPanel fields = Ui.panel(new GridBagLayout(), Ui.WHITE);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.NORTHWEST;
        for (Field field : row.details()) {
            c.insets = new Insets(8, 0, 2, 12);
            fields.add(Ui.label(field.label(), Font.BOLD, 12, Ui.MUTED), c);
            c.insets = new Insets(0, 0, 5, 12);
            fields.add(readOnlyText(field.value(), 14, Font.PLAIN), c);
        }
        JPanel topAligned = Ui.panel(new BorderLayout(), Ui.WHITE);
        topAligned.add(fields, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(topAligned, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createMatteBorder(1, 0, 1, 0, Ui.BORDER));
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        body.add(scroll, BorderLayout.CENTER);
        JPanel buttons = Ui.panel(new FlowLayout(FlowLayout.RIGHT, 6, 0), Ui.WHITE);
        JButton cancel = Ui.secondary("Back");
        cancel.addActionListener(event -> dialog.dispose());
        buttons.add(cancel);
        for (Decision decision : row.decisions()) {
            JButton button = decision.label().startsWith("Approve") || decision.label().startsWith("Reactivate")
                    ? Ui.primary(decision.label()) : Ui.secondary(decision.label());
            button.addActionListener(event -> save(dialog, buttons, decision));
            buttons.add(button);
        }
        body.add(buttons, BorderLayout.SOUTH);
        dialog.setContentPane(body);
        dialog.getRootPane().registerKeyboardAction(event -> {
            if (cancel.isEnabled()) dialog.dispose();
        }, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        dialog.setSize(Math.min(screen.width, 560), Math.min(screen.height, 570));
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    private static JTextArea readOnlyText(String value, int size, int style) {
        JTextArea text = new JTextArea(value);
        text.setColumns(24);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setEditable(false);
        text.setBackground(Ui.WHITE);
        text.setForeground(Ui.INK);
        text.setFont(Ui.font(style, size));
        text.setBorder(null);
        return text;
    }

    private void save(JDialog dialog, JPanel buttons, Decision decision) {
        for (Component button : buttons.getComponents()) button.setEnabled(false);
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() {
                decision.save().run();
                return null;
            }
            @Override protected void done() {
                try {
                    get();
                    dialog.dispose();
                    load(decision.success());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    dialog.dispose();
                    load("");
                } catch (ExecutionException e) {
                    dialog.dispose();
                    Ui.error(AdminDashboard.this, errorCause(e));
                    load("");
                }
            }
        }.execute();
    }

    private static RuntimeException errorCause(ExecutionException e) {
        return e.getCause() instanceof RuntimeException error ? error : new IllegalStateException("The operation could not be completed.", e);
    }

    private static String display(Enum<?> value) {
        String word = value.name().toLowerCase(Locale.ROOT);
        return Character.toUpperCase(word.charAt(0)) + word.substring(1);
    }

    private static final class RegisterModel extends AbstractTableModel {
        private String[] columns = {};
        private List<Row> rows = List.of();
        public int getRowCount() { return rows.size(); }
        public int getColumnCount() { return columns.length; }
        public String getColumnName(int column) { return columns[column]; }
        public Object getValueAt(int row, int column) { return rows.get(row).cells()[column]; }
        public Class<?> getColumnClass(int column) { return String.class; }
    }

    private static final class StatusRenderer extends DefaultTableCellRenderer {
        @Override public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                                  boolean focus, int row, int column) {
            super.getTableCellRendererComponent(table, value, selected, focus, row, column);
            setBorder(new EmptyBorder(0, 7, 0, 7));
            setFont(Ui.font(Font.BOLD, 13));
            if (!selected) setForeground(switch (String.valueOf(value)) {
                case "Pending" -> new Color(135, 88, 22);
                case "Available", "Approved", "Active" -> Ui.TEAL;
                case "Rejected", "Inactive" -> new Color(154, 66, 56);
                default -> Ui.MUTED;
            });
            return this;
        }
    }
}
