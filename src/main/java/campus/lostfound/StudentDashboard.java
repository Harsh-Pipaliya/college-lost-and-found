package campus.lostfound;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;

public final class StudentDashboard extends JPanel {
    private static final String BROWSE = "Browse items";
    private static final String REPORT = "Report an item";
    private static final String MY_REPORTS = "My reports";
    private static final String MY_CLAIMS = "My claims";
    private static final String[] PAGES = { BROWSE, REPORT, MY_REPORTS, MY_CLAIMS };
    private static final String[] CATEGORIES = {
        "ID cards", "Books & stationery", "Bags & wallets", "Electronics",
        "Clothing & accessories", "Keys", "Other"
    };

    private final LostFoundService service;
    private final User user;
    private final WorkspaceShell shell;
    private JPanel reportDraft;
    private int navigation;

    private record Directory(List<Item> items, List<Claim> claims) {}

    public StudentDashboard(LostFoundService service, User user, Runnable logout) {
        super(new BorderLayout());
        this.service = service;
        this.user = user;
        shell = new WorkspaceShell("Student", user.name(), PAGES, this::open, () -> {
            navigation++;
            logout.run();
        });
        add(shell, BorderLayout.CENTER);
        open(BROWSE);
    }

    private void open(String page) {
        navigation++;
        try {
            switch (page) {
                case BROWSE -> load(page, "CAMPUS DIRECTORY",
                    "Search verified lost and found reports from across campus.",
                    () -> new Directory(service.items(user), service.claims(user)), this::browse);
                case REPORT -> {
                    if (reportDraft == null) {
                        reportDraft = reportForm();
                    }
                    shell.showPage(page, "ITEM REPORT", page,
                        "Describe the item and where you last saw it. An administrator will review your report.", reportDraft);
                }
                case MY_REPORTS -> load(page, "STUDENT ACTIVITY",
                    "Track the reports you have submitted to the campus lost and found.",
                    () -> service.items(user), this::myReports);
                case MY_CLAIMS -> load(page, "STUDENT ACTIVITY",
                    "Check the review status of your ownership claims.",
                    () -> service.claims(user), this::myClaims);
                default -> throw new IllegalArgumentException("Unknown student page.");
            }
        } catch (RuntimeException e) {
            Ui.error(this, e);
        }
    }

    private <T> void load(String page, String eyebrow, String subtitle, Supplier<T> query, Function<T, JPanel> render) {
        int request = navigation;
        JPanel status = Ui.panel(new FlowLayout(FlowLayout.LEFT), Ui.PAPER);
        JLabel message = Ui.label("Loading records…", Font.PLAIN, 14, Ui.MUTED);
        status.add(message);
        shell.showPage(page, eyebrow, page, subtitle, status);
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() { return query.get(); }

            @Override protected void done() {
                if (request != navigation) return;
                try {
                    shell.showPage(page, eyebrow, page, subtitle, render.apply(get()));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException | RuntimeException e) {
                    Throwable cause = e instanceof ExecutionException ? e.getCause() : e;
                    message.setText("Could not load these records.");
                    JButton retry = Ui.secondary("Try again");
                    retry.addActionListener(event -> open(page));
                    status.add(retry);
                    status.revalidate();
                    Ui.error(StudentDashboard.this, cause instanceof RuntimeException problem
                        ? problem : new IllegalStateException("Unable to read records.", cause));
                }
            }
        }.execute();
    }

    private JPanel browse(Directory directory) {
        List<Item> available = directory.items().stream()
            .filter(item -> item.status() == ItemStatus.AVAILABLE).toList();
        List<Claim> claims = directory.claims();
        JPanel page = Ui.panel(new BorderLayout(0, 14), Ui.PAPER);
        JTextField search = new JTextField();
        JComboBox<String> type = new JComboBox<>(new String[] { "All reports", "Lost", "Found" });
        JPanel filters = Ui.panel(new BorderLayout(14, 0), Ui.PAPER);
        filters.add(field("Search by item, category, or location", search), BorderLayout.CENTER);
        filters.add(field("Report type", type), BorderLayout.EAST);
        page.add(filters, BorderLayout.NORTH);

        Listing<Item> list = new Listing<>(new String[] { "Item", "Reported as", "Category", "Location", "Date" },
            item -> new Object[] { item.title(), display(item.type()), item.category(), item.location(), item.date() },
            available.isEmpty() ? "No verified reports yet" : "No matching reports",
            available.isEmpty() ? "Lost and found reports appear here once an administrator verifies them."
                                : "Try a different search or report type.");
        list.addRefresh(() -> open(BROWSE));
        list.addDetails(this::itemDetails);
        JButton claim = Ui.primary("Claim this item");
        claim.setEnabled(false);
        list.actions.add(claim);
        list.table.getSelectionModel().addListSelectionListener(event -> {
            Item item = list.selected();
            boolean eligible = item != null && item.type() == ReportType.FOUND && item.reporterId() != user.id();
            boolean alreadyClaimed = item != null && claims.stream().anyMatch(c -> c.itemId() == item.id());
            claim.setText(alreadyClaimed ? "Claim submitted" : "Claim this item");
            claim.setEnabled(eligible && !alreadyClaimed);
        });
        claim.addActionListener(event -> {
            Item item = list.selected();
            if (item != null) {
                claimDialog(item);
            }
        });
        Runnable filter = () -> {
            String query = search.getText().strip().toLowerCase(Locale.ROOT);
            List<Item> matching = available.stream()
                .filter(item -> type.getSelectedIndex() == 0 || display(item.type()).equals(type.getSelectedItem()))
                .filter(item -> String.join(" ", item.title(), item.category(), item.location(), item.description())
                    .toLowerCase(Locale.ROOT).contains(query))
                .toList();
            list.setRows(matching);
        };
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent event) { filter.run(); }
            public void removeUpdate(DocumentEvent event) { filter.run(); }
            public void changedUpdate(DocumentEvent event) { filter.run(); }
        });
        type.addActionListener(event -> filter.run());
        filter.run();
        page.add(list, BorderLayout.CENTER);
        return page;
    }

    private JPanel myReports(List<Item> items) {
        Listing<Item> list = new Listing<>(new String[] { "Item", "Reported as", "Location", "Date", "Status" },
            item -> new Object[] { item.title(), display(item.type()), item.location(), item.date(), display(item.status()) },
            "You haven't reported any items", "Use Report an item to submit a lost or found report.");
        list.addRefresh(() -> open(MY_REPORTS));
        list.addDetails(this::itemDetails);
        JButton create = Ui.primary("Report an item");
        create.addActionListener(event -> open(REPORT));
        list.actions.add(create);
        list.setRows(items.stream().filter(item -> item.reporterId() == user.id()).toList());
        return list;
    }

    private JPanel myClaims(List<Claim> claims) {
        Listing<Claim> list = new Listing<>(new String[] { "Claim ID", "Item", "Status" },
            claim -> new Object[] { claim.id(), claim.itemTitle(), display(claim.status()) },
            "You haven't submitted any claims", "Choose a found item in Browse items to submit a claim.");
        list.addRefresh(() -> open(MY_CLAIMS));
        list.addDetails(claim -> {
            JPanel details = dialogBody();
            detail(details, "Item", claim.itemTitle());
            detail(details, "Claim status", display(claim.status()));
            detail(details, "Your ownership evidence", claim.evidence());
            showDetails(details, "Claim #" + claim.id());
        });
        list.setRows(claims);
        return list;
    }

    private JPanel reportForm() {
        JPanel page = Ui.panel(new BorderLayout(), Ui.PAPER);
        JPanel card = Ui.panel(new BorderLayout(), Ui.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(Ui.BORDER),
            BorderFactory.createEmptyBorder(22, 24, 22, 24)));
        JPanel form = Ui.panel(new GridBagLayout(), Ui.WHITE);
        JTextField title = new JTextField();
        JComboBox<String> type = new JComboBox<>(new String[] { "Lost", "Found" });
        JComboBox<String> category = new JComboBox<>(CATEGORIES);
        category.setSelectedIndex(-1);
        JTextField location = new JTextField();
        JTextField date = new JTextField(LocalDate.now().toString());
        JTextArea description = textArea(4);
        description.setName("Item description");
        addField(form, field("Report type", type), 0, 0, 1);
        addField(form, field("Category", category), 1, 0, 1);
        addField(form, field("Item name", title), 0, 1, 2);
        addField(form, field("Campus location", location), 0, 2, 1);
        addField(form, field("Date lost or found (YYYY-MM-DD)", date), 1, 2, 1);
        JPanel descriptionField = field("Description", new JScrollPane(description));
        descriptionField.add(Ui.label("Include visible details. Keep private identifiers for claim verification.",
            Font.PLAIN, 12, Ui.MUTED), BorderLayout.SOUTH);
        addField(form, descriptionField, 0, 3, 2);
        JButton submit = Ui.primary("Submit report");
        submit.addActionListener(event -> {
            try {
                LocalDate day;
                try {
                    day = LocalDate.parse(date.getText().strip());
                } catch (DateTimeParseException e) {
                    throw new IllegalArgumentException("Enter the date as YYYY-MM-DD, for example " + LocalDate.now() + ".");
                }
                if (category.getSelectedItem() == null) {
                    throw new IllegalArgumentException("Choose an item category.");
                }
                service.report(user, type.getSelectedIndex() == 0 ? ReportType.LOST : ReportType.FOUND,
                    title.getText(), (String) category.getSelectedItem(), location.getText(), day, description.getText());
                reportDraft = null;
                open(MY_REPORTS);
                JOptionPane.showMessageDialog(this, "Your report is pending administrator review.",
                    "Report submitted", JOptionPane.INFORMATION_MESSAGE);
            } catch (RuntimeException e) {
                Ui.error(this, e);
            }
        });
        JPanel buttons = Ui.panel(new FlowLayout(FlowLayout.RIGHT, 0, 0), Ui.WHITE);
        buttons.add(submit);
        addField(form, buttons, 0, 4, 2);
        card.add(form, BorderLayout.NORTH);
        JPanel wrapper = Ui.panel(new BorderLayout(), Ui.PAPER);
        wrapper.add(card, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(wrapper);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        page.add(scroll);
        return page;
    }

    private void claimDialog(Item item) {
        JTextArea evidence = textArea(5);
        JPanel body = dialogBody();
        detail(body, "Found item", item.title());
        JPanel evidenceField = field("What identifies this item as yours?", new JScrollPane(evidence));
        body.add(evidenceField);
        body.add(Box.createVerticalStrut(8));
        body.add(readable("Describe a detail only the owner would know, such as an engraving or contents.", Ui.MUTED));
        while (JOptionPane.showOptionDialog(this, body, "Submit ownership claim", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE, null, new String[] { "Submit claim", "Cancel" }, "Submit claim") == 0) {
            if (evidence.getText().isBlank() || evidence.getText().strip().length() > 2000) {
                Ui.error(this, new IllegalArgumentException("Enter ownership evidence of up to 2,000 characters."));
                continue;
            }
            try {
                service.claim(user, item.id(), evidence.getText());
                open(MY_CLAIMS);
                JOptionPane.showMessageDialog(this, "Your claim is pending administrator review.",
                    "Claim submitted", JOptionPane.INFORMATION_MESSAGE);
            } catch (RuntimeException e) {
                Ui.error(this, e);
                open(BROWSE);
            }
            return;
        }
    }

    private void itemDetails(Item item) {
        JPanel details = dialogBody();
        detail(details, "Item", item.title());
        detail(details, "Report type and status", display(item.type()) + "  /  " + display(item.status()));
        detail(details, "Category", item.category());
        detail(details, "Location and date", item.location() + "  /  " + item.date());
        detail(details, "Description", item.description());
        showDetails(details, "Item report #" + item.id());
    }

    private void showDetails(JPanel content, String title) {
        JScrollPane scroll = new JScrollPane(content);
        scroll.setPreferredSize(new Dimension(430, 350));
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.setBorder(null);
        JOptionPane.showMessageDialog(this, scroll, title, JOptionPane.PLAIN_MESSAGE);
    }

    private static JPanel dialogBody() {
        JPanel panel = Ui.panel(null, Ui.WHITE);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        return panel;
    }

    private static void detail(JPanel panel, String name, String value) {
        panel.add(Ui.label(name, Font.BOLD, 12, Ui.MUTED));
        panel.add(Box.createVerticalStrut(3));
        panel.add(readable(value, Ui.INK));
        panel.add(Box.createVerticalStrut(12));
    }

    private static JTextArea readable(String value, Color color) {
        JTextArea area = new JTextArea(value, 0, 30);
        area.setFont(Ui.font(Font.PLAIN, 14));
        area.setForeground(color);
        area.setOpaque(false);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setAlignmentX(Component.LEFT_ALIGNMENT);
        return area;
    }

    private static JTextArea textArea(int rows) {
        JTextArea area = new JTextArea(rows, 30);
        area.setFont(Ui.font(Font.PLAIN, 14));
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setMargin(new Insets(6, 8, 6, 8));
        return area;
    }

    private static void addField(JPanel panel, JComponent part, int column, int row, int span) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = column;
        c.gridy = row;
        c.gridwidth = span;
        c.weightx = span;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(0, column == 0 ? 0 : 8, 16, span == 1 && column == 0 ? 8 : 0);
        panel.add(part, c);
    }

    private static JPanel field(String name, JComponent input) {
        JPanel wrapper = new JPanel(new BorderLayout(0, 6));
        wrapper.setOpaque(false);
        wrapper.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel label = Ui.label(name, Font.BOLD, 12, Ui.INK);
        label.setLabelFor(input instanceof JScrollPane scroll ? scroll.getViewport().getView() : input);
        if (input instanceof JTextField || input instanceof JComboBox<?>) {
            Dimension preferred = input.getPreferredSize();
            input.setPreferredSize(new Dimension(Math.max(preferred.width, 110), Math.max(preferred.height, 36)));
        }
        wrapper.add(label, BorderLayout.NORTH);
        wrapper.add(input, BorderLayout.CENTER);
        return wrapper;
    }

    private static String display(Enum<?> value) {
        String name = value.name().toLowerCase(Locale.ROOT);
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    private static final class Listing<T> extends JPanel {
        private final Rows<T> rows;
        private final JTable table;
        private final JPanel actions = Ui.panel(new FlowLayout(FlowLayout.RIGHT, 8, 0), Ui.WHITE);
        private final JLabel count = Ui.label("", Font.PLAIN, 12, Ui.MUTED);
        private final CardLayout card = new CardLayout();
        private final JPanel center = Ui.panel(card, Ui.WHITE);

        Listing(String[] columns, Function<T, Object[]> cells, String emptyTitle, String emptyHint) {
            super(new BorderLayout());
            setBackground(Ui.WHITE);
            setBorder(BorderFactory.createLineBorder(Ui.BORDER));
            rows = new Rows<>(columns, cells);
            table = new JTable(rows);
            table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            table.setAutoCreateRowSorter(true);
            Ui.styleTable(table);
            table.getTableHeader().setReorderingAllowed(false);
            table.getColumnModel().getColumn(0).setPreferredWidth(160);
            JScrollPane scroller = new JScrollPane(table);
            scroller.getViewport().setBackground(Ui.WHITE);
            scroller.setBorder(null);
            center.add(scroller, "rows");
            JPanel empty = Ui.panel(new GridBagLayout(), Ui.WHITE);
            JPanel message = Ui.panel(new GridLayout(0, 1, 0, 7), Ui.WHITE);
            JLabel headline = Ui.label(emptyTitle, Font.BOLD, 20, Ui.INK);
            headline.setHorizontalAlignment(JLabel.CENTER);
            JLabel hint = Ui.label(emptyHint, Font.PLAIN, 13, Ui.MUTED);
            hint.setHorizontalAlignment(JLabel.CENTER);
            message.add(headline);
            message.add(hint);
            empty.add(message);
            center.add(empty, "empty");
            add(center, BorderLayout.CENTER);
            JPanel footer = Ui.panel(new BorderLayout(10, 0), Ui.WHITE);
            footer.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, Ui.BORDER),
                BorderFactory.createEmptyBorder(10, 14, 10, 6)));
            footer.add(count, BorderLayout.WEST);
            footer.add(actions, BorderLayout.EAST);
            add(footer, BorderLayout.SOUTH);
        }

        void setRows(List<T> values) {
            table.clearSelection();
            rows.values = values;
            rows.fireTableDataChanged();
            count.setText(values.size() + (values.size() == 1 ? " record" : " records"));
            card.show(center, values.isEmpty() ? "empty" : "rows");
        }

        T selected() {
            int row = table.getSelectedRow();
            return row == -1 ? null : rows.values.get(table.convertRowIndexToModel(row));
        }

        void addRefresh(Runnable reload) {
            JButton refresh = Ui.secondary("Refresh");
            refresh.addActionListener(event -> reload.run());
            actions.add(refresh);
        }

        void addDetails(Consumer<T> inspect) {
            JButton button = Ui.secondary("View details");
            button.setEnabled(false);
            actions.add(button);
            table.getSelectionModel().addListSelectionListener(event -> button.setEnabled(selected() != null));
            button.addActionListener(event -> {
                T row = selected();
                if (row != null) {
                    inspect.accept(row);
                }
            });
            table.addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent event) {
                    if (event.getClickCount() == 2 && table.rowAtPoint(event.getPoint()) >= 0) {
                        button.doClick();
                    }
                }
            });
            table.getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "inspect");
            table.getActionMap().put("inspect", new AbstractAction() {
                @Override public void actionPerformed(ActionEvent event) { button.doClick(); }
            });
        }
    }

    private static final class Rows<T> extends AbstractTableModel {
        private final String[] columns;
        private final Function<T, Object[]> cells;
        private List<T> values = List.of();

        Rows(String[] columns, Function<T, Object[]> cells) {
            this.columns = columns;
            this.cells = cells;
        }

        @Override public int getRowCount() { return values.size(); }
        @Override public int getColumnCount() { return columns.length; }
        @Override public String getColumnName(int col) { return columns[col]; }
        @Override public Object getValueAt(int row, int col) { return cells.apply(values.get(row))[col]; }
    }
}
