
package storage;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;

import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.nio.file.attribute.UserPrincipal;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;

import model.Transaction;
import model.Income;
import model.Expense;
import model.Category;

public class FileManager {

    private static final String FILE_NAME = "transactions.csv";

    private static final String HEADER =
        "Type,Amount,Description,Date,Category";

    public static final long MAX_FILE_BYTES = 10L * 1024L * 1024L;
    public static final int MAX_TRANSACTIONS = 50_000;
    public static final int MAX_LINE_LENGTH = 4_096;
    public static final int MAX_FIELD_LENGTH = 2_048;
    private static final int EXPECTED_COLUMNS = 5;
    private static final int MAX_TOTAL_LINES = 100_000;

    private final Path filePath;

    public FileManager() {
        this(Paths.get(FILE_NAME));
    }

    public FileManager(Path filePath) {
        this.filePath = Objects.requireNonNull(
            filePath, "File path cannot be null."
        ).toAbsolutePath().normalize();
    }

    // Save all transactions safely
    public void saveTransactions(
        ArrayList<Transaction> transactions
    ) throws IOException {

        if (transactions == null) {
            throw new IllegalArgumentException(
                "Transactions list cannot be null."
            );
        }

        Path target = this.filePath;
        Path directory = target.getParent();
        if (directory == null) {
            throw new IOException("Invalid storage path.");
        }

        if (!Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) {
            Files.createDirectories(directory);
            restrictToOwner(directory);
        }
        validateStoragePath(target);

        // Create a temporary file in the same folder
        Path temporaryFile = Files.createTempFile(
            directory, "transactions-", ".tmp"
        );
        restrictToOwner(temporaryFile);

        Throwable primary = null;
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

                    if (transaction == null) {
                        throw new IllegalArgumentException(
                            "Transactions list cannot contain null entries."
                        );
                    }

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
                    String date = transaction.getDate();

                    if (description == null ||
                        date == null ||
                        transaction.getCategory() == null) {

                        throw new IOException(
                            "Transaction contains missing required fields."
                        );
                    }

                    // Keep each transaction on one CSV line
                    if (description.contains("\n") ||
                        description.contains("\r") ||
                        date.contains("\n") ||
                        date.contains("\r")) {

                        throw new IOException(
                            "Transaction fields cannot " +
                            "contain line breaks."
                        );
                    }

                    String row =
                        escapeCSV(type) + "," +
                        transaction.getAmount() + "," +
                        escapeCSV(description) + "," +
                        escapeCSV(date) + "," +
                        escapeCSV(transaction.getCategory().name());

                    writer.write(row);
                    writer.newLine();
                }
            }

            validateStoragePath(target);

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

            restrictToOwner(target);

        } catch (Throwable t) {
            primary = t;
            throw t;
        } finally {

            // Clean up if something goes wrong without masking primary errors
            try {
                Files.deleteIfExists(temporaryFile);
            } catch (IOException cleanupEx) {
                if (primary != null) {
                    primary.addSuppressed(cleanupEx);
                } else {
                    throw cleanupEx;
                }
            }
        }
    }

    // Load transactions from CSV
    public ArrayList<Transaction> loadTransactions()
        throws IOException {

        ArrayList<Transaction> transactions =
            new ArrayList<>();

        Path targetPath = this.filePath;
        validateStoragePath(targetPath);

        // First launch: no CSV file exists
        if (!Files.exists(targetPath, LinkOption.NOFOLLOW_LINKS)) {
            return transactions;
        }

        if (Files.size(targetPath) > MAX_FILE_BYTES) {
            throw new IOException(
                "CSV file exceeds maximum allowed size."
            );
        }

        try (BufferedReader reader =
            new BufferedReader(
                new InputStreamReader(
                    Files.newInputStream(
                        targetPath,
                        LinkOption.NOFOLLOW_LINKS
                    ),
                    StandardCharsets.UTF_8
                )
            )) {

            String header = readBoundedLine(reader, MAX_LINE_LENGTH);

            if (header == null || !header.equals(HEADER)) {
                throw new IOException(
                    "Invalid CSV file header."
                );
            }

            String line;
            int lineNumber = 1;

            while ((line = readBoundedLine(reader, MAX_LINE_LENGTH)) != null) {

                lineNumber++;
                if (lineNumber > MAX_TOTAL_LINES) {
                    throw new IOException(
                        "CSV file exceeds maximum line limit."
                    );
                }

                if (line.trim().isEmpty()) {
                    continue;
                }

                if (transactions.size() >= MAX_TRANSACTIONS) {
                    throw new IOException(
                        "Transaction count exceeds limit of " +
                        MAX_TRANSACTIONS
                    );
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

                if (fields.size() != EXPECTED_COLUMNS) {
                    throw new IOException(
                        "Expected 5 columns on line " +
                        lineNumber
                    );
                }

                try {

                    String type = fields.get(0);

                    String rawAmount = fields.get(1);
                    if (!rawAmount.matches("\\d+(\\.\\d+)?([eE][+-]?\\d+)?")) {
                        throw new IllegalArgumentException(
                            "Invalid amount format."
                        );
                    }

                    double amount = Double.parseDouble(rawAmount);

                    String description =
                        unescapeFormulaPrefix(fields.get(2));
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

    private void validateStoragePath(Path target) throws IOException {

        Path directory = target.getParent();
        if (directory == null) {
            throw new IOException("Invalid storage directory.");
        }

        if (Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) {
            if (Files.isSymbolicLink(directory) ||
                !Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException(
                    "Storage directory must not be a symbolic link."
                );
            }
        }

        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            if (Files.isSymbolicLink(target) ||
                !Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException(
                    "Storage file must be a regular non-linked file."
                );
            }
        }
    }

    private void restrictToOwner(Path path) throws IOException {
        try {
            if (Files.getFileStore(path).supportsFileAttributeView("posix")) {
                String perms = Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)
                    ? "rwx------"
                    : "rw-------";
                Files.setPosixFilePermissions(
                    path, PosixFilePermissions.fromString(perms)
                );
                return;
            }

            AclFileAttributeView aclView = Files.getFileAttributeView(
                path,
                AclFileAttributeView.class,
                LinkOption.NOFOLLOW_LINKS
            );
            if (aclView != null) {
                UserPrincipal owner = Files.getOwner(
                    path, LinkOption.NOFOLLOW_LINKS
                );
                AclEntry entry = AclEntry.newBuilder()
                    .setType(AclEntryType.ALLOW)
                    .setPrincipal(owner)
                    .setPermissions(EnumSet.allOf(AclEntryPermission.class))
                    .build();
                aclView.setAcl(List.of(entry));
            }
        } catch (UnsupportedOperationException ignored) {
            // Filesystem does not expose POSIX or ACL views
        }
    }

    private String readBoundedLine(
        BufferedReader reader,
        int maxLength
    ) throws IOException {

        StringBuilder sb = new StringBuilder();
        int ch;
        boolean readAny = false;

        while ((ch = reader.read()) != -1) {
            readAny = true;

            if (ch == '\n') {
                break;
            }

            if (ch == '\r') {
                reader.mark(1);
                int next = reader.read();
                if (next != '\n' && next != -1) {
                    reader.reset();
                }
                break;
            }

            if (sb.length() >= maxLength) {
                throw new IOException(
                    "CSV line exceeds maximum length of " + maxLength
                );
            }

            sb.append((char) ch);
        }

        return readAny ? sb.toString() : null;
    }

    private boolean startsWithFormulaTrigger(String value) {
        String stripped = value.stripLeading();
        if (stripped.isEmpty()) {
            return false;
        }
        char first = stripped.charAt(0);
        return first == '=' ||
            first == '+' ||
            first == '-' ||
            first == '@' ||
            first == '\t' ||
            first == '\r';
    }

    private String unescapeFormulaPrefix(String value) {
        if (value.length() >= 2 &&
            value.charAt(0) == '\'' &&
            startsWithFormulaTrigger(value.substring(1))) {
            return value.substring(1);
        }
        return value;
    }

    // Escape special characters and neutralize spreadsheet formulas for CSV
    private String escapeCSV(String value) {

        String neutralized = startsWithFormulaTrigger(value)
            ? "'" + value
            : value;

        if (neutralized.contains(",") ||
            neutralized.contains("\"") ||
            neutralized.contains("\n") ||
            neutralized.contains("\r")) {

            return "\"" +
                neutralized.replace("\"", "\"\"") +
                "\"";
        }

        return neutralized;
    }

    // Parse a CSV line with support for quoted fields and resource bounds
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

                        appendBoundedChar(current, '"');
                        i++;

                    } else {
                        insideQuotes = false;
                        quoteClosed = true;
                    }

                } else {
                    appendBoundedChar(current, character);
                }

            } else if (character == ',') {

                if (fields.size() >= EXPECTED_COLUMNS - 1) {
                    throw new IOException(
                        "Too many columns in CSV row."
                    );
                }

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

                appendBoundedChar(current, character);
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

    private void appendBoundedChar(
        StringBuilder current,
        char character
    ) throws IOException {
        if (current.length() >= MAX_FIELD_LENGTH) {
            throw new IOException(
                "CSV field exceeds maximum length of " + MAX_FIELD_LENGTH
            );
        }
        current.append(character);
    }
}
