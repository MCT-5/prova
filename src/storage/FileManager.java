
package storage;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;

import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

import java.util.ArrayList;
import java.util.List;

import model.Transaction;
import model.Income;
import model.Expense;
import model.Category;

public class FileManager {

    private static final String FILE_NAME = "transactions.csv";

    private static final String HEADER =
        "Type,Amount,Description,Date,Category";

    // Save all transactions safely
    public void saveTransactions(
        ArrayList<Transaction> transactions
    ) throws IOException {

        Path target = Paths.get(FILE_NAME).toAbsolutePath();
        Path directory = target.getParent();

        // Create a temporary file in the same folder
        Path temporaryFile = Files.createTempFile(
            directory, "transactions-", ".tmp"
        );

        try {

            // Write the updated data to the temporary file
            try (BufferedWriter writer =
                Files.newBufferedWriter(
                    temporaryFile,
                    StandardCharsets.UTF_8
                )) {

                writer.write(HEADER);
                writer.newLine();

                for (Transaction transaction : transactions) {

                    String type;

                    if (transaction instanceof Income) {
                        type = "Income";
                    } else if (transaction instanceof Expense) {
                        type = "Expense";
                    } else {
                        throw new IOException(
                            "Unknown transaction type."
                        );
                    }

                    String description =
                        transaction.getDescription();

                    // Keep each transaction on one CSV line
                    if (description.contains("\n") ||
                        description.contains("\r")) {

                        throw new IOException(
                            "Transaction descriptions cannot " +
                            "contain line breaks."
                        );
                    }

                    String row =
                        escapeCSV(type) + "," +
                        transaction.getAmount() + "," +
                        escapeCSV(description) + "," +
                        escapeCSV(transaction.getDate()) + "," +
                        transaction.getCategory().name();

                    writer.write(row);
                    writer.newLine();
                }
            }

            // Replace the original only after writing succeeds
            try {

                Files.move(
                    temporaryFile,
                    target,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                );

            } catch (AtomicMoveNotSupportedException ex) {

                // Fallback for file systems without atomic moves
                Files.move(
                    temporaryFile,
                    target,
                    StandardCopyOption.REPLACE_EXISTING
                );
            }

        } finally {

            // Clean up if something goes wrong
            Files.deleteIfExists(temporaryFile);
        }
    }

    // Load transactions from CSV
    public ArrayList<Transaction> loadTransactions()
        throws IOException {

        ArrayList<Transaction> transactions =
            new ArrayList<>();

        Path filePath = Paths.get(FILE_NAME);

        // First launch: no CSV file exists
        if (!Files.exists(filePath)) {
            return transactions;
        }

        try (BufferedReader reader =
            Files.newBufferedReader(
                filePath,
                StandardCharsets.UTF_8
            )) {

            String header = reader.readLine();

            if (header == null || !header.equals(HEADER)) {
                throw new IOException(
                    "Invalid CSV file header."
                );
            }

            String line;
            int lineNumber = 1;

            while ((line = reader.readLine()) != null) {

                lineNumber++;

                if (line.trim().isEmpty()) {
                    continue;
                }

                List<String> fields;

                try {
                    fields = parseCSVLine(line);
                } catch (IOException ex) {
                    throw new IOException(
                        "Invalid CSV on line " + lineNumber,
                        ex
                    );
                }

                if (fields.size() != 5) {
                    throw new IOException(
                        "Expected 5 columns on line " +
                        lineNumber
                    );
                }

                try {

                    String type = fields.get(0);

                    double amount = Double.parseDouble(
                        fields.get(1)
                    );

                    String description = fields.get(2);
                    String date = fields.get(3);

                    Category category = Category.valueOf(
                        fields.get(4)
                    );

                    Transaction transaction;

                    if (type.equals("Income")) {

                        transaction = new Income(
                            amount,
                            description,
                            date,
                            category
                        );

                    } else if (type.equals("Expense")) {

                        transaction = new Expense(
                            amount,
                            description,
                            date,
                            category
                        );

                    } else {

                        throw new IllegalArgumentException(
                            "Unknown type: " + type
                        );
                    }

                    transactions.add(transaction);

                } catch (IllegalArgumentException ex) {

                    throw new IOException(
                        "Invalid transaction on line " +
                        lineNumber,
                        ex
                    );
                }
            }
        }

        return transactions;
    }

    // Escape special characters for CSV
    private String escapeCSV(String value) {

        if (value.contains(",") ||
            value.contains("\"")) {

            return "\"" +
                value.replace("\"", "\"\"") +
                "\"";
        }

        return value;
    }

    // Parse a CSV line with support for quoted fields
    private List<String> parseCSVLine(String line)
        throws IOException {

        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        boolean insideQuotes = false;
        boolean fieldStartedWithQuote = false;
        boolean quoteClosed = false;

        for (int i = 0; i < line.length(); i++) {

            char character = line.charAt(i);

            if (insideQuotes) {

                if (character == '"') {

                    if (i + 1 < line.length() &&
                        line.charAt(i + 1) == '"') {

                        current.append('"');
                        i++;

                    } else {
                        insideQuotes = false;
                        quoteClosed = true;
                    }

                } else {
                    current.append(character);
                }

            } else if (character == ',') {

                fields.add(current.toString());
                current.setLength(0);

                fieldStartedWithQuote = false;
                quoteClosed = false;

            } else if (character == '"') {

                if (current.length() == 0 &&
                    !fieldStartedWithQuote &&
                    !quoteClosed) {

                    insideQuotes = true;
                    fieldStartedWithQuote = true;

                } else {

                    throw new IOException(
                        "Unexpected quotation mark."
                    );
                }

            } else {

                if (quoteClosed) {
                    throw new IOException(
                        "Unexpected text after closing quote."
                    );
                }

                current.append(character);
            }
        }

        if (insideQuotes) {
            throw new IOException(
                "Unclosed quotation mark."
            );
        }

        fields.add(current.toString());

        return fields;
    }
}
