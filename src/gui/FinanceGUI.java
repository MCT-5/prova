
package gui;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

import java.awt.*;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import model.Transaction;
import model.Income;
import model.Expense;
import model.Category;

import service.FinanceManager;
import service.ReportGenerator;
import storage.FileManager;

public class FinanceGUI extends JFrame {

    private static final long serialVersionUID = 1L;
    private static final Logger LOGGER =
        Logger.getLogger(FinanceGUI.class.getName());

    private final transient FinanceManager manager;
    private final transient FileManager fileManager;

    private JLabel incomeLabel;
    private JLabel expenseLabel;
    private JLabel balanceLabel;

    private JTable transactionTable;
    private DefaultTableModel tableModel;

    // Dark theme colours
    private final Color BACKGROUND = new Color(17, 24, 39);
    private final Color CARD = new Color(31, 41, 55);
    private final Color TEXT = new Color(248, 250, 252);
    private final Color MUTED = new Color(148, 163, 184);
    private final Color GREEN = new Color(74, 222, 128);
    private final Color RED = new Color(251, 113, 133);

    @SuppressWarnings("this-escape")
    public FinanceGUI(FinanceManager manager) {

        this.manager = manager;
        this.fileManager = new FileManager();

        setTitle("Smart Finance Tracker");
        setSize(1000, 650);
        setMinimumSize(new Dimension(750, 500));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(0, 25));
        root.setBackground(BACKGROUND);
        root.setBorder(
            BorderFactory.createEmptyBorder(25, 30, 25, 30)
        );

        setContentPane(root);

        // Header
        JPanel header = new JPanel(
            new GridLayout(2, 1, 0, 5)
        );
        header.setOpaque(false);

        JLabel title = new JLabel("Smart Finance Tracker");
        title.setFont(new Font("SansSerif", Font.BOLD, 28));
        title.setForeground(TEXT);

        JLabel subtitle = new JLabel(
            "Your personal financial overview"
        );
        subtitle.setFont(new Font("SansSerif", Font.PLAIN, 14));
        subtitle.setForeground(MUTED);

        header.add(title);
        header.add(subtitle);

        root.add(header, BorderLayout.NORTH);

        // Main content
        JPanel content = new JPanel(
            new BorderLayout(0, 20)
        );
        content.setOpaque(false);

        // Dashboard cards
        JPanel dashboard = new JPanel(
            new GridLayout(1, 3, 15, 0)
        );
        dashboard.setOpaque(false);
        dashboard.setPreferredSize(new Dimension(0, 115));

        incomeLabel = createValueLabel(GREEN);
        expenseLabel = createValueLabel(RED);
        balanceLabel = createValueLabel(TEXT);

        dashboard.add(createCard("TOTAL INCOME", incomeLabel));
        dashboard.add(createCard("TOTAL EXPENSES", expenseLabel));
        dashboard.add(createCard("BALANCE", balanceLabel));

        content.add(dashboard, BorderLayout.NORTH);

        // Transaction history panel
        JPanel historyPanel = new JPanel(
            new BorderLayout(0, 15)
        );
        historyPanel.setBackground(CARD);
        historyPanel.setBorder(
            BorderFactory.createEmptyBorder(20, 20, 20, 20)
        );

        JLabel historyTitle = new JLabel(
            "Transaction History"
        );
        historyTitle.setFont(
            new Font("SansSerif", Font.BOLD, 18)
        );
        historyTitle.setForeground(TEXT);

        historyPanel.add(historyTitle, BorderLayout.NORTH);

        // Transaction table
        String[] columns = {
            "Type", "Description", "Amount",
            "Date", "Category"
        };

        tableModel = new DefaultTableModel(columns, 0) {

            private static final long serialVersionUID = 1L;

            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        transactionTable = new JTable(tableModel);
        transactionTable.setRowHeight(34);
        transactionTable.setBackground(CARD);
        transactionTable.setForeground(TEXT);
        transactionTable.setGridColor(new Color(55, 65, 81));

        transactionTable.setSelectionBackground(
            new Color(51, 65, 85)
        );
        transactionTable.setSelectionForeground(TEXT);
        transactionTable.setShowVerticalLines(false);
        transactionTable.setFillsViewportHeight(true);

        transactionTable.setSelectionMode(
            ListSelectionModel.SINGLE_SELECTION
        );

        transactionTable.setFont(
            new Font("SansSerif", Font.PLAIN, 13)
        );

        transactionTable.getTableHeader().setBackground(
            new Color(55, 65, 81)
        );
        transactionTable.getTableHeader().setForeground(TEXT);
        transactionTable.getTableHeader().setFont(
            new Font("SansSerif", Font.BOLD, 12)
        );
        transactionTable.getTableHeader().setOpaque(true);
        transactionTable.getTableHeader().setReorderingAllowed(false);

        // Colour-code transaction types and amounts
        DefaultTableCellRenderer renderer =
            new DefaultTableCellRenderer() {

                private static final long serialVersionUID = 1L;

                {
                    putClientProperty("html.disable", Boolean.TRUE);
                }

                @Override
                public Component getTableCellRendererComponent(
                    JTable table,
                    Object value,
                    boolean isSelected,
                    boolean hasFocus,
                    int row,
                    int column
                ) {

                    super.getTableCellRendererComponent(
                        table, value, isSelected,
                        hasFocus, row, column
                    );

                    if (!isSelected) {

                        setBackground(CARD);
                        setForeground(TEXT);

                        String type = table.getValueAt(
                            row, 0
                        ).toString();

                        if (column == 0 || column == 2) {
                            setForeground(
                                type.equals("Income") ? GREEN : RED
                            );
                        }
                    }

                    setBorder(
                        BorderFactory.createEmptyBorder(
                            0, 10, 0, 10
                        )
                    );

                    return this;
                }
            };

        transactionTable.setDefaultRenderer(
            Object.class, renderer
        );

        JScrollPane scrollPane = new JScrollPane(
            transactionTable
        );
        scrollPane.setBorder(null);
        scrollPane.getViewport().setBackground(CARD);

        historyPanel.add(scrollPane, BorderLayout.CENTER);
        content.add(historyPanel, BorderLayout.CENTER);

        root.add(content, BorderLayout.CENTER);

        // Buttons
        JButton reportsButton = createButton(
            "View Reports", new Color(37, 99, 235)
        );

        JButton addButton = createButton(
            "+ Add Transaction", new Color(4, 120, 87)
        );

        JButton editButton = createButton(
            "Edit Transaction", new Color(51, 65, 85)
        );

        JButton deleteButton = createButton(
            "Delete Transaction", new Color(159, 18, 57)
        );

        reportsButton.addActionListener(
            e -> showReportsDialog()
        );

        addButton.addActionListener(
            e -> showAddTransactionDialog()
        );

        editButton.addActionListener(
            e -> editSelectedTransaction()
        );

        deleteButton.addActionListener(
            e -> deleteSelectedTransaction()
        );

        JPanel buttonPanel = new JPanel(
            new FlowLayout(FlowLayout.RIGHT, 10, 0)
        );
        buttonPanel.setOpaque(false);

        buttonPanel.add(reportsButton);
        buttonPanel.add(addButton);
        buttonPanel.add(editButton);
        buttonPanel.add(deleteButton);

        root.add(buttonPanel, BorderLayout.SOUTH);

        refreshDashboard();
        refreshTable();
    }

    // Create dashboard value label
    private JLabel createValueLabel(Color colour) {

        JLabel label = new JLabel("€0.00");
        label.setFont(
            new Font("SansSerif", Font.BOLD, 24)
        );
        label.setForeground(colour);

        return label;
    }

    // Create dashboard card
    private JPanel createCard(
        String heading, JLabel valueLabel
    ) {

        JPanel card = new JPanel(
            new BorderLayout(0, 12)
        );

        card.setBackground(CARD);
        card.setBorder(
            BorderFactory.createEmptyBorder(20, 20, 20, 20)
        );

        JLabel headingLabel = new JLabel(heading);
        headingLabel.setForeground(MUTED);
        headingLabel.setFont(
            new Font("SansSerif", Font.BOLD, 12)
        );

        card.add(headingLabel, BorderLayout.NORTH);
        card.add(valueLabel, BorderLayout.CENTER);

        return card;
    }

    // Create styled button
    private JButton createButton(
        String text, Color background
    ) {

        JButton button = new JButton(text);
        button.setBackground(background);
        button.setForeground(Color.WHITE);

        button.setFont(
            new Font("SansSerif", Font.BOLD, 13)
        );

        button.setFocusPainted(false);
        button.setOpaque(true);

        button.setBorder(
            BorderFactory.createEmptyBorder(12, 18, 12, 18)
        );

        button.setCursor(
            new Cursor(Cursor.HAND_CURSOR)
        );

        return button;
    }

    // Refresh dashboard totals
    public void refreshDashboard() {

        incomeLabel.setText(String.format(
            "€%.2f", manager.getTotalIncome()
        ));

        expenseLabel.setText(String.format(
            "€%.2f", manager.getTotalExpenses()
        ));

        balanceLabel.setText(String.format(
            "€%.2f", manager.getBalance()
        ));
    }

    // Refresh transaction history
    public void refreshTable() {

        tableModel.setRowCount(0);

        for (Transaction transaction : manager.getTransactions()) {

            String type = transaction instanceof Income
                ? "Income" : "Expense";

            Object[] row = {
                type,
                transaction.getDescription(),
                String.format("€%.2f", transaction.getAmount()),
                transaction.getDate(),
                transaction.getCategory()
            };

            tableModel.addRow(row);
        }
    }

    // Save proposed changes before updating FinanceManager
    private boolean saveTransactions(
        ArrayList<Transaction> updatedTransactions
    ) {

        try {

            fileManager.saveTransactions(updatedTransactions);
            return true;

        } catch (IOException ex) {

            LOGGER.log(
                Level.SEVERE,
                "Failed to save transactions.",
                ex
            );

            JOptionPane.showMessageDialog(
                this,
                createSafeDialogMessage(
                    "Could not save transactions due to a storage error."
                        + "\n\nYour changes were not applied."
                ),
                "Saving Error",
                JOptionPane.ERROR_MESSAGE
            );

            return false;
        }
    }

    // Add Transaction
    private void showAddTransactionDialog() {

        JComboBox<String> typeBox = new JComboBox<>(
            new String[]{"Income", "Expense"}
        );

        JTextField amountField = new JTextField();
        JTextField descriptionField = new JTextField();

        JTextField dateField = new JTextField(
            LocalDate.now().toString()
        );

        JComboBox<Category> categoryBox = new JComboBox<>(
            Category.values()
        );

        JPanel formPanel = createTransactionForm(
            typeBox, amountField, descriptionField,
            dateField, categoryBox
        );

        while (true) {

            int result = JOptionPane.showConfirmDialog(
                this,
                formPanel,
                "Add Transaction",
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE
            );

            if (result != JOptionPane.OK_OPTION) {
                return;
            }

            try {

                Transaction transaction = createTransaction(
                    typeBox, amountField, descriptionField,
                    dateField, categoryBox
                );

                ArrayList<Transaction> updatedTransactions =
                    manager.getTransactions();

                updatedTransactions.add(transaction);

                if (saveTransactions(updatedTransactions)) {

                    manager.addTransaction(transaction);

                    refreshDashboard();
                    refreshTable();

                    JOptionPane.showMessageDialog(
                        this, "Transaction added and saved!"
                    );
                }

                return;

            } catch (IllegalArgumentException ex) {
                showValidationError(ex);
            }
        }
    }

    // Edit Transaction
    private void editSelectedTransaction() {

        int selectedRow = transactionTable.getSelectedRow();

        if (selectedRow == -1) {

            JOptionPane.showMessageDialog(
                this,
                "Please select a transaction to edit.",
                "No Transaction Selected",
                JOptionPane.WARNING_MESSAGE
            );

            return;
        }

        int modelRow = transactionTable.convertRowIndexToModel(
            selectedRow
        );

        Transaction existing = manager.getTransactions().get(
            modelRow
        );

        JComboBox<String> typeBox = new JComboBox<>(
            new String[]{"Income", "Expense"}
        );

        typeBox.setSelectedItem(
            existing instanceof Income ? "Income" : "Expense"
        );

        JTextField amountField = new JTextField(
            String.valueOf(existing.getAmount())
        );

        JTextField descriptionField = new JTextField(
            existing.getDescription()
        );

        JTextField dateField = new JTextField(
            existing.getDate()
        );

        JComboBox<Category> categoryBox = new JComboBox<>(
            Category.values()
        );

        categoryBox.setSelectedItem(
            existing.getCategory()
        );

        JPanel formPanel = createTransactionForm(
            typeBox, amountField, descriptionField,
            dateField, categoryBox
        );

        while (true) {

            int result = JOptionPane.showConfirmDialog(
                this,
                formPanel,
                "Edit Transaction",
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE
            );

            if (result != JOptionPane.OK_OPTION) {
                return;
            }

            try {

                Transaction updated = createTransaction(
                    typeBox, amountField, descriptionField,
                    dateField, categoryBox
                );

                ArrayList<Transaction> updatedTransactions =
                    manager.getTransactions();

                updatedTransactions.set(modelRow, updated);

                if (saveTransactions(updatedTransactions)) {

                    manager.updateTransaction(modelRow, updated);

                    refreshDashboard();
                    refreshTable();

                    JOptionPane.showMessageDialog(
                        this, "Transaction updated and saved!"
                    );
                }

                return;

            } catch (IllegalArgumentException ex) {
                showValidationError(ex);
            }
        }
    }

    // Delete Transaction
    private void deleteSelectedTransaction() {

        int selectedRow = transactionTable.getSelectedRow();

        if (selectedRow == -1) {

            JOptionPane.showMessageDialog(
                this,
                "Please select a transaction to delete.",
                "No Transaction Selected",
                JOptionPane.WARNING_MESSAGE
            );

            return;
        }

        int modelRow = transactionTable.convertRowIndexToModel(
            selectedRow
        );

        String description = tableModel.getValueAt(
            modelRow, 1
        ).toString();

        int confirmation = JOptionPane.showConfirmDialog(
            this,
            createSafeDialogMessage(
                "Are you sure you want to delete: "
                    + description + "?"
            ),
            "Confirm Deletion",
            JOptionPane.YES_NO_OPTION,
            JOptionPane.WARNING_MESSAGE
        );

        if (confirmation == JOptionPane.YES_OPTION) {

            ArrayList<Transaction> updatedTransactions =
                manager.getTransactions();

            updatedTransactions.remove(modelRow);

            if (saveTransactions(updatedTransactions)) {

                manager.deleteTransaction(modelRow);

                refreshDashboard();
                refreshTable();

                JOptionPane.showMessageDialog(
                    this, "Transaction deleted and saved!"
                );
            }
        }
    }

    // Create reusable transaction form
    private JPanel createTransactionForm(
        JComboBox<String> typeBox,
        JTextField amountField,
        JTextField descriptionField,
        JTextField dateField,
        JComboBox<Category> categoryBox
    ) {

        JPanel formPanel = new JPanel(
            new GridLayout(5, 2, 10, 10)
        );

        formPanel.add(new JLabel("Type:"));
        formPanel.add(typeBox);

        formPanel.add(new JLabel("Amount (€):"));
        formPanel.add(amountField);

        formPanel.add(new JLabel("Description:"));
        formPanel.add(descriptionField);

        formPanel.add(new JLabel("Date (YYYY-MM-DD):"));
        formPanel.add(dateField);

        formPanel.add(new JLabel("Category:"));
        formPanel.add(categoryBox);

        return formPanel;
    }

    // Validate and create transaction
    private Transaction createTransaction(
        JComboBox<String> typeBox,
        JTextField amountField,
        JTextField descriptionField,
        JTextField dateField,
        JComboBox<Category> categoryBox
    ) {

        double amount;

        try {

            amount = Double.parseDouble(
                amountField.getText().trim()
            );

        } catch (NumberFormatException ex) {

            throw new IllegalArgumentException(
                "Please enter a valid numeric amount."
            );
        }

        if (!Double.isFinite(amount) || amount <= 0) {

            throw new IllegalArgumentException(
                "Amount must be greater than zero."
            );
        }

        String description =
            descriptionField.getText().trim();

        if (description.isEmpty()) {

            throw new IllegalArgumentException(
                "Description cannot be empty."
            );
        }

        String date = dateField.getText().trim();

        try {

            LocalDate.parse(date);

        } catch (DateTimeParseException ex) {

            throw new IllegalArgumentException(
                "Please enter a valid date in YYYY-MM-DD format."
            );
        }

        Category category =
            (Category) categoryBox.getSelectedItem();

        String type =
            (String) typeBox.getSelectedItem();

        if ("Income".equals(type)) {

            return new Income(
                amount, description, date, category
            );

        } else {

            return new Expense(
                amount, description, date, category
            );
        }
    }

    // Render dialog text safely without Swing HTML interpretation
    private JTextArea createSafeDialogMessage(String message) {

        JTextArea area = new JTextArea(message);
        area.setEditable(false);
        area.setOpaque(false);
        area.setBorder(null);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setColumns(36);

        return area;
    }

    // Display validation error
    private void showValidationError(
        IllegalArgumentException ex
    ) {

        JOptionPane.showMessageDialog(
            this,
            createSafeDialogMessage(ex.getMessage()),
            "Invalid Input",
            JOptionPane.ERROR_MESSAGE
        );
    }

    // Open Financial Reports window
    private void showReportsDialog() {

        ReportGenerator report = new ReportGenerator(manager);

        JDialog dialog = new JDialog(
            this, "Financial Reports", true
        );

        dialog.setSize(650, 650);
        dialog.setLocationRelativeTo(this);

        JPanel mainPanel = new JPanel(
            new BorderLayout(0, 20)
        );

        mainPanel.setBackground(BACKGROUND);
        mainPanel.setBorder(
            BorderFactory.createEmptyBorder(25, 25, 25, 25)
        );

        JLabel title = new JLabel("Financial Reports");
        title.setFont(
            new Font("SansSerif", Font.BOLD, 24)
        );
        title.setForeground(TEXT);

        mainPanel.add(title, BorderLayout.NORTH);

        JPanel reportContent = new JPanel();

        reportContent.setLayout(
            new BoxLayout(reportContent, BoxLayout.Y_AXIS)
        );

        reportContent.setBackground(BACKGROUND);

        // Report summary
        JPanel summaryPanel = new JPanel(
            new GridLayout(1, 2, 15, 0)
        );

        summaryPanel.setBackground(BACKGROUND);
        summaryPanel.setMaximumSize(
            new Dimension(Integer.MAX_VALUE, 100)
        );
        summaryPanel.setAlignmentX(Component.LEFT_ALIGNMENT);

        summaryPanel.add(
            createReportCard(
                "SAVINGS RATE",
                String.format(
                    "%.1f%%", report.getSavingsRate()
                ),
                GREEN
            )
        );

        summaryPanel.add(
            createReportCard(
                "TRANSACTIONS",
                String.valueOf(report.getTransactionCount()),
                TEXT
            )
        );

        reportContent.add(summaryPanel);
        reportContent.add(Box.createVerticalStrut(20));

        // Highest spending category
        Category highest = report.getHighestExpenseCategory();

        String highestText = highest == null
            ? "No expenses yet"
            : highest.name();

        JLabel highestLabel = new JLabel(
            "Highest Spending Category: " + highestText
        );

        highestLabel.setFont(
            new Font("SansSerif", Font.BOLD, 15)
        );
        highestLabel.setForeground(TEXT);
        highestLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        reportContent.add(highestLabel);
        reportContent.add(Box.createVerticalStrut(20));

        // Expense breakdown
        JPanel expensePanel = createCategoryReportPanel(
            "Expenses by Category",
            report.getExpensesByCategory(),
            RED
        );

        reportContent.add(expensePanel);
        reportContent.add(Box.createVerticalStrut(20));

        // Income breakdown
        JPanel incomePanel = createCategoryReportPanel(
            "Income by Category",
            report.getIncomeByCategory(),
            GREEN
        );

        reportContent.add(incomePanel);

        JScrollPane scrollPane = new JScrollPane(
            reportContent
        );

        scrollPane.setBorder(null);
        scrollPane.getViewport().setBackground(BACKGROUND);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);

        mainPanel.add(scrollPane, BorderLayout.CENTER);

        JButton closeButton = createButton(
            "Close", new Color(51, 65, 85)
        );

        closeButton.addActionListener(
            e -> dialog.dispose()
        );

        JPanel bottomPanel = new JPanel(
            new FlowLayout(FlowLayout.RIGHT)
        );

        bottomPanel.setBackground(BACKGROUND);
        bottomPanel.add(closeButton);

        mainPanel.add(bottomPanel, BorderLayout.SOUTH);

        dialog.setContentPane(mainPanel);
        dialog.setVisible(true);
    }

    // Create report summary card
    private JPanel createReportCard(
        String heading,
        String value,
        Color valueColor
    ) {

        JPanel card = new JPanel(
            new GridLayout(2, 1, 0, 10)
        );

        card.setBackground(CARD);
        card.setBorder(
            BorderFactory.createEmptyBorder(15, 15, 15, 15)
        );

        JLabel headingLabel = new JLabel(heading);
        headingLabel.setForeground(MUTED);
        headingLabel.setFont(
            new Font("SansSerif", Font.BOLD, 12)
        );

        JLabel valueLabel = new JLabel(value);
        valueLabel.setForeground(valueColor);
        valueLabel.setFont(
            new Font("SansSerif", Font.BOLD, 24)
        );

        card.add(headingLabel);
        card.add(valueLabel);

        return card;
    }

    // Create category breakdown panel
    private JPanel createCategoryReportPanel(
        String heading,
        Map<Category, Double> totals,
        Color barColor
    ) {

        JPanel panel = new JPanel();

        panel.setLayout(
            new BoxLayout(panel, BoxLayout.Y_AXIS)
        );

        panel.setBackground(CARD);
        panel.setBorder(
            BorderFactory.createEmptyBorder(15, 15, 15, 15)
        );

        panel.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel titleLabel = new JLabel(heading);
        titleLabel.setForeground(TEXT);
        titleLabel.setFont(
            new Font("SansSerif", Font.BOLD, 17)
        );
        titleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        panel.add(titleLabel);
        panel.add(Box.createVerticalStrut(15));

        double maximum = 0;

        for (double amount : totals.values()) {

            if (amount > maximum) {
                maximum = amount;
            }
        }

        boolean hasData = false;

        for (Category category : Category.values()) {

            double amount = totals.getOrDefault(
                category, 0.0
            );

            if (amount <= 0) {
                continue;
            }

            hasData = true;

            JPanel row = new JPanel(
                new BorderLayout(0, 5)
            );

            row.setBackground(CARD);
            row.setMaximumSize(
                new Dimension(Integer.MAX_VALUE, 55)
            );
            row.setAlignmentX(Component.LEFT_ALIGNMENT);

            JLabel categoryLabel = new JLabel(
                category.name()
            );
            categoryLabel.setForeground(TEXT);

            JLabel amountLabel = new JLabel(
                String.format("€%.2f", amount)
            );
            amountLabel.setForeground(TEXT);

            JPanel labelPanel = new JPanel(
                new BorderLayout()
            );

            labelPanel.setBackground(CARD);
            labelPanel.add(
                categoryLabel, BorderLayout.WEST
            );
            labelPanel.add(
                amountLabel, BorderLayout.EAST
            );

            row.add(labelPanel, BorderLayout.NORTH);

            JProgressBar bar = new JProgressBar(0, 100);

            bar.setValue(
                (int) Math.round(
                    (amount / maximum) * 100
                )
            );

            bar.setForeground(barColor);
            bar.setBackground(new Color(55, 65, 81));
            bar.setBorderPainted(false);
            bar.setStringPainted(false);

            row.add(bar, BorderLayout.CENTER);

            panel.add(row);
            panel.add(Box.createVerticalStrut(10));
        }

        if (!hasData) {

            JLabel emptyLabel = new JLabel(
                "No transactions to display."
            );

            emptyLabel.setForeground(MUTED);
            panel.add(emptyLabel);
        }

        return panel;
    }
}
