# Lab 2: Threat Modelling & Secure Coding Review — Final Deliverable (`SmartFinanceTracker`)

## 1. Executive Summary & Selected Security-Critical Module

### 1.1 Application Overview
**SmartFinanceTracker** is a standalone **Java SE 21** Swing desktop application (zero external dependencies) that tracks personal income and expenses and persists records in a local UTF-8 CSV data store (`transactions.csv`).

| Layer | Files | Responsibilities |
| :--- | :--- | :--- |
| **Entry Point** | `src/main/Main.java` | Bootstraps `FinanceManager` and `FileManager` on the Swing EDT, fails closed on startup `IOException`, and launches `FinanceGUI`. |
| **Storage (Target)** | `src/storage/FileManager.java` | Serializes and deserializes `Transaction` objects to/from `transactions.csv`, manages temporary staging files, atomic replacement, and CSV escaping/parsing. |
| **Presentation** | `src/gui/FinanceGUI.java` | Renders dashboard cards, non-editable `JTable` history, CRUD modal dialogs, UI input validation, and financial reports. |
| **Service** | `src/service/FinanceManager.java`, `src/service/ReportGenerator.java` | Manages in-memory `ArrayList<Transaction>`, totals, balance, category breakdowns (`EnumMap`), and savings rate. |
| **Domain Model** | `src/model/Transaction.java`, `Income.java`, `Expense.java`, `Category.java` | Immutable domain hierarchy (`Income` / `Expense` extending `Transaction`) and `Category` enum. |
| **Data Store** | `transactions.csv` | Local UTF-8 CSV file persisting transaction history. |

### 1.2 Selected Security-Critical Module
- **Primary Target Module:** `src/storage/FileManager.java`
- **Adjacent Trust-Boundary Interfaces:** `src/model/Transaction.java`, `src/gui/FinanceGUI.java`, and `src/main/Main.java`.

**Selection Justification:**
1. **Crosses Two External Trust Boundaries:** While `FinanceManager` and `ReportGenerator` operate strictly on in-memory Java objects, `FileManager` bridges the JVM process to the untrusted local OS filesystem (**TB-2**) and emits CSV output interpreted by external spreadsheet applications and co-located OS actors (**TB-3**).
2. **Deserialization Entry Point into Domain & UI:** `FileManager.loadTransactions()` instantiates `Income` and `Expense` objects directly from disk, which are then rendered by `FinanceGUI`. Any validation gap between `FileManager`, `Transaction`, and `FinanceGUI` allows tampered disk data to bypass UI checks.
3. **Filesystem & Error-Handling Surface:** `FileManager` governs path resolution, symbolic link exposure, file permissions, temporary file cleanup, and exception propagation on I/O failures.

---

## 2. System Data Flow Diagram (DFD) & Trust Boundaries

```mermaid
flowchart TD
    subgraph TB1_ExtUser["Untrusted User Domain"]
        User["Actor: Local User"]
    end

    subgraph JVM_Domain["JVM Application Process Domain"]
        P_Main["Process: Main (Startup)"]
        P_GUI["Process: FinanceGUI (Swing UI)"]
        P_FM["Process: FinanceManager (Service)"]
        P_RG["Process: ReportGenerator (Analytics)"]
        DS_Mem[("Data Store: In-Memory ArrayList")]
        P_File["Process: FileManager (CSV Storage)"]
    end

    subgraph FS_Domain["Local Filesystem Persistence Domain"]
        DS_Tmp[("Data Store: Temp transactions-.tmp")]
        DS_CSV[("Data Store: transactions.csv")]
    end

    subgraph Ext_Domain["External Consumer and Shared OS Domain"]
        ExtApp["Actor: Spreadsheet App / Local OS Processes / Shared Users"]
    end

    User -->|"DF-1: Transaction Inputs and CRUD Actions (TB-1)"| P_GUI
    P_GUI -->|"DF-2: Totals, JTable Rows, Reports, Error Dialogs (TB-1)"| User
    P_Main -->|"DF-3: Startup Load Request"| P_File
    P_File -->|"DF-4: Loaded Transaction List or IOException"| P_Main
    P_Main -->|"DF-5: Populate Initial Transactions"| P_FM
    P_Main -->|"DF-6: Launch GUI with FinanceManager"| P_GUI
    P_GUI -->|"DF-7: Add, Edit, Delete, Query Transactions"| P_FM
    P_FM <-->|"DF-8: Read and Mutate Transaction List"| DS_Mem
    P_GUI -->|"DF-9: Request Financial Reports"| P_RG
    P_RG -->|"DF-10: Read Defensive Copy of Transactions"| P_FM
    P_RG -->|"DF-11: Category Totals, Savings Rate, Count"| P_GUI
    P_GUI -->|"DF-12: Save Proposed Transaction List"| P_File
    P_File -->|"DF-13: Write UTF-8 Header and Rows (TB-2)"| DS_Tmp
    DS_Tmp -->|"DF-14: Atomic or Fallback Replace Move (TB-2)"| DS_CSV
    DS_CSV -->|"DF-15: Read UTF-8 CSV Lines on Startup (TB-2)"| P_File
    DS_CSV <-->|"DF-16: External Spreadsheet Open, OS Read or Tamper (TB-3)"| ExtApp
    DS_Tmp -.->|"DF-17: Transient Temp File Exposure (TB-3)"| ExtApp
```

### 2.1 Trust Boundaries
- **TB-1 (UI Input/Output Boundary):** Untrusted interactive strings flow from `Local User` into `FinanceGUI` forms (`DF-1`), and stored transaction strings/error messages flow back to Swing renderers and `JOptionPane` dialogs (`DF-2`).
- **TB-2 (Persistence / Filesystem Boundary):** Serialized CSV records cross between `FileManager`, staging `.tmp` files, and `transactions.csv` (`DF-13`, `DF-14`, `DF-15`).
- **TB-3 (External Consumer / Shared OS Boundary):** `transactions.csv` and transient `.tmp` files on disk are readable/writable by co-located OS processes, shared OS users, and external spreadsheet parsers (`DF-16`, `DF-17`).

---

## 3. STRIDE Threat Model & Qualitative Risk Matrix

### 3.1 STRIDE Threat Matrix Across DFD Elements

| DFD Element / Flow | STRIDE | Threat Description & Code Reference | Likelihood | Impact | Risk | Treatment |
| :--- | :---: | :--- | :---: | :---: | :---: | :--- |
| **P-5 / DS-3 -> A-2 (TB-3)** | **T, E** | **CSV Formula Injection (CWE-1236) & CRLF in `date` (CWE-93):** `FileManager.escapeCSV()` only escaped `,` and `"`, leaving leading `=`, `+`, `-`, `@`, `\t`, `\r` active in spreadsheets, while `saveTransactions()` omitted `\n`/`\r` checks on `date`. | High | High | **Critical** | **Mitigated (F-04)** |
| **DS-3 / DS-2 (TB-2/TB-3)** | **I** | **Cleartext Financial Data & Inherited ACLs (CWE-312/276):** `transactions.csv` stores plaintext financial records; temp and target files inherited directory ACLs. | High | High | **Critical** | **ACL Hardened (F-06); Encryption Deferred (Architectural Backlog)** |
| **P-5 / DS-3 (TB-2)** | **S, T, R** | **Missing Cryptographic File Integrity (CWE-353):** No HMAC/AEAD tag verifies `transactions.csv` against silent external disk tampering. | High | High | **High** | **Deferred (Requires Key Management / Passphrase UX)** |
| **P-5 / P-1 (TB-2)** | **T, D** | **Domain Validation Bypass on Deserialization (CWE-20):** `Transaction` only validated `amount`, letting `FileManager.loadTransactions()` load invalid dates, blank descriptions, control characters, or `null` categories. | Medium | High | **High** | **Mitigated (F-01)** |
| **P-5 / P-2 (TB-2)** | **D** | **Unbounded CSV Read & Parser Memory/CPU DoS (CWE-400/770):** `loadTransactions()` and `parseCSVLine()` had no file size, line length, column count, or row count caps. | Medium | High | **High** | **Mitigated (F-01)** |
| **P-5 / P-1 (TB-2)** | **S, T, E** | **Path & Symlink/Junction Following (CWE-59/61/426):** File operations followed symbolic links by default and lacked `NOFOLLOW_LINKS` / regular-file validation. | Medium | High | **High** | **Mitigated (F-06)** |
| **P-5 / P-3 (TB-2)** | **T, D** | **TOCTOU Multi-Instance Lost Updates (CWE-362/367):** Separate `FileManager` instances in `Main` and `FinanceGUI` without `FileChannel.lock()` or file digest checks. | Medium | High | **High** | **Deferred (Multi-Instance Locking Backlog)** |
| **P-2 / P-1 (TB-1)** | **T, I** | **Swing HTML Injection / UI Spoofing (CWE-79/451):** `DefaultTableCellRenderer` and `JOptionPane` parsed `<html>...` descriptions as Swing HTML. | Medium | Medium | **Medium** | **Mitigated (F-07)** |
| **P-3 / P-4 / DS-1** | **T, D** | **Floating-Point Drift & Numeric Overflow (CWE-681/190):** `double` lacked an upper cap (`1e308` overflowed totals to `Infinity`/`NaN`). | Medium | Medium | **Medium** | **Upper Bound Mitigated (F-01); `BigDecimal` Migration Backlog** |
| **P-1 / P-2 / P-5 (TB-1/TB-2)** | **I, D** | **Verbose Error Disclosure & Exception Masking (CWE-209/755):** UI dialogs displayed raw `ex.getMessage()`; `FileManager` `finally` could mask primary `IOException` during `.tmp` cleanup. | Low | Medium | **Low–Med** | **Mitigated (F-08)** |

---

## 4. Top 5 Vulnerability Analyses & Hardened Code Fixes

### F-01 [BLOCKING] Domain Model Validation Bypass & Unbounded CSV Deserialization DoS
- **Vulnerability Class & CWE:** Improper Input Validation (**CWE-20**), Allocation of Resources Without Limits or Throttling (**CWE-400 / CWE-770**)
- **Violated Lecture 06 Principle:** *Input Validation & Resource Bounds* — enforce canonical allow-list and range validation inside the domain model (not solely in the GUI), and bound untrusted input sizes prior to memory allocation.
- **File & Exact Line Range:**
  - `src/model/Transaction.java` (original lines 11–24; hardened lines 1–77)
  - `src/storage/FileManager.java` (original lines 122–234, 251–329; hardened lines 40–45, 214–339, 439–580)
- **Conceptual Step-by-Step Exploitation Scenario:**
  1. While `FinanceGUI.createTransaction()` checked empty descriptions and `LocalDate.parse(date)`, `Transaction`'s constructor only validated `Double.isFinite(amount) && amount > 0`. Any caller—including `FileManager.loadTransactions()`—could instantiate `Transaction` with `null`/blank descriptions, ISO control characters (`\0`, `\n`, `\r`), invalid dates (`2026-99-99`), `null` categories, or `1e308` amounts that overflow `FinanceManager` sums to `Infinity`/`NaN`.
  2. In `FileManager.loadTransactions()`, calling `BufferedReader.readLine()` on an oversized file or a single multi-hundred-megabyte line without `\n` caused unbounded heap allocation (`OutOfMemoryError`), and `parseCSVLine()` allocated arbitrary numbers of comma-separated fields before `fields.size() != 5` was checked.
- **Fix Rationale:**
  - Hardened `Transaction` constructor to validate `0 < amount <= 1_000_000_000.00`, non-null/trimmed description (`1..200` chars, no ISO control characters), strict ISO-8601 `YYYY-MM-DD` `date` via `LocalDate.parse`, and non-null `category`, marking all fields `final`.
  - Hardened `FileManager.loadTransactions()` and `parseCSVLine()` with explicit resource limits (`MAX_FILE_BYTES = 10 MiB`, `MAX_LINE_LENGTH = 4096`, `MAX_FIELD_LENGTH = 2048`, `EXPECTED_COLUMNS = 5`, `MAX_TRANSACTIONS = 50_000`, `MAX_TOTAL_LINES = 100_000`), a character-bounded `readBoundedLine()` reader, and strict numeric regex checking on `amount`.

---

### F-04 [MAJOR] CSV Formula / Spreadsheet Injection & Missing Line-Break Validation on `date`
- **Vulnerability Class & CWE:** Improper Neutralization of Formula Elements in a CSV File (**CWE-1236**), Improper Neutralization of CRLF Sequences (**CWE-93**)
- **Violated Lecture 06 Principle:** *Output Encoding & Injection Prevention* — neutralize output interpreted by external spreadsheet applications and enforce record-delimiter checks uniformly across all serialized fields.
- **File & Exact Line Range:**
  - `src/storage/FileManager.java` (original lines 69–90, 237–248; hardened lines 120–155, 326–334, 480–517)
- **Conceptual Step-by-Step Exploitation Scenario:**
  1. A `description` starting with `=`, `+`, `-`, `@`, `\t`, or `\r` (e.g., `=HYPERLINK(...)`) was written unneutralized by `escapeCSV()`, which only checked for `,` and `"`. Opening `transactions.csv` in Excel or LibreOffice Calc causes the spreadsheet engine to evaluate the cell as an active formula.
  2. `saveTransactions()` rejected `\n` and `\r` in `description`, but omitted the same check on `transaction.getDate()`, permitting multi-line row injection if a `Transaction` carried a newline in `date`.
- **Fix Rationale:**
  - Enforced `\n`/`\r` rejection on both `description` and `date` in `saveTransactions()` (and inside `Transaction`).
  - Updated `escapeCSV()` to detect leading formula trigger characters (`=`, `+`, `-`, `@`, `\t`, `\r`, ignoring leading whitespace) via `startsWithFormulaTrigger()` and prefix a single apostrophe (`'`) before RFC-4180 quoting.
  - Added `unescapeFormulaPrefix()` in `loadTransactions()` so legitimate user descriptions starting with `=`, `+`, `-`, or `@` round-trip back into the GUI without displaying an extra leading `'`.

---

### F-06 [MAJOR] Symlink/Junction Following & Inherited File Permissions
- **Vulnerability Class & CWE:** Improper Link Resolution Before File Access (**CWE-59 / CWE-61**), Incorrect Permission Assignment for Critical Resource (**CWE-276 / CWE-732**)
- **Violated Lecture 06 Principle:** *Least Privilege & Fail-Secure Filesystem Handling* — refuse symbolic links/non-regular files and restrict file permissions to the owning user.
- **File & Exact Line Range:**
  - `src/storage/FileManager.java` (original lines 25, 35–41, 95–112, 128–139; hardened lines 47–96, 175–183, 210–233, 381–437)
- **Conceptual Step-by-Step Exploitation Scenario:**
  1. `FileManager` used `Files.exists(filePath)` and `Files.newBufferedReader(filePath)` which silently follow symbolic links, and `Files.createTempFile(...)` inherited default directory ACLs. A local attacker placing a symlink at `transactions.csv` (or its parent folder) could redirect file reads/writes to unintended targets or inherit overly permissive access.
- **Fix Rationale:**
  - Added constructor injection `FileManager(Path)` alongside default `FileManager()` (preserving seamless compatibility with `transactions.csv` in the working directory).
  - Added `validateStoragePath()` using `Files.isSymbolicLink()` and `LinkOption.NOFOLLOW_LINKS` on both parent directory and target file, and opened `loadTransactions()` via `Files.newInputStream(targetPath, LinkOption.NOFOLLOW_LINKS)`.
  - Added best-effort `restrictToOwner()` applying owner-only POSIX permissions (`rwx------` / `rw-------`) or Windows `AclFileAttributeView` entries to the directory, temporary `.tmp` file, and target file.

---

### F-07 [MAJOR] Swing HTML Injection / UI Spoofing in `JTable` & `JOptionPane`
- **Vulnerability Class & CWE:** Improper Neutralization of Input / Swing HTML Injection (**CWE-79**), UI Misrepresentation of Critical Information (**CWE-451**)
- **Violated Lecture 06 Principle:** *Context-Specific Output Encoding* — disable HTML interpretation in Swing components rendering untrusted user or file-loaded strings.
- **File & Exact Line Range:**
  - `src/gui/FinanceGUI.java` (original lines 172–218, 606–613, 742–752; hardened lines 181–190, 627–637, 765–789)
- **Conceptual Step-by-Step Exploitation Scenario:**
  1. Swing `JLabel`s—including `DefaultTableCellRenderer` and `JOptionPane` message lines—automatically parse text starting with `<html>` as HTML unless disabled.
  2. A transaction description beginning with `<html>` rendered styled HTML in `transactionTable` and in the delete confirmation dialog (`"Are you sure you want to delete: " + description + "?"`), enabling UI layout spoofing or `<img src="...">` resource probes.
- **Fix Rationale:**
  - Added `putClientProperty("html.disable", Boolean.TRUE)` in the `DefaultTableCellRenderer` instance initializer.
  - Added `createSafeDialogMessage(String)` returning a read-only, transparent `JTextArea` (which never interprets HTML) for deletion confirmation, save error, and validation error `JOptionPane` dialogs.

---

### F-08 [MAJOR] Verbose Error Disclosure (`ex.getMessage()`) & Exception Masking in `finally`
- **Vulnerability Class & CWE:** Generation of Error Message Containing Sensitive Information (**CWE-209**), Improper Check for Unusual or Exceptional Conditions (**CWE-755 / CWE-390**)
- **Violated Lecture 06 Principle:** *Fail-Secure Error Handling* — log detailed diagnostics internally, show sanitized generic messages to users, and never allow cleanup exceptions to mask primary failures.
- **File & Exact Line Range:**
  - `src/main/Main.java` (original lines 30–43; hardened lines 34–49)
  - `src/gui/FinanceGUI.java` (original lines 393–405; hardened lines 407–426)
  - `src/storage/FileManager.java` (original lines 43–118; hardened lines 86–198)
- **Conceptual Step-by-Step Exploitation Scenario:**
  1. `Main.java` and `FinanceGUI.java` concatenated raw `ex.getMessage()` directly into `JOptionPane` error dialogs, exposing OS paths, temp filenames, and internal failure details.
  2. In `FileManager.saveTransactions()`, if writing/moving threw an `IOException` and `Files.deleteIfExists(temporaryFile)` in `finally` also threw an `IOException`, the cleanup exception overwrote and hid the primary error.
  3. Calling `saveTransactions(null)` previously created a `.tmp` file before throwing `NullPointerException`.
- **Fix Rationale:**
  - Added `java.util.logging.Logger` in `Main` and `FinanceGUI` to log full `IOException` stack traces internally while presenting sanitized generic messages in `JOptionPane`.
  - Validated `transactions != null` (and non-null elements) before creating temporary files, and preserved primary exceptions in `saveTransactions()` via `primary.addSuppressed(cleanupEx)`.

---

## 5. Complete Hardened Module Diff (`git diff`)

```diff
diff --git a/src/gui/FinanceGUI.java b/src/gui/FinanceGUI.java
index bcc2465..77f9ac9 100644
--- a/src/gui/FinanceGUI.java
+++ b/src/gui/FinanceGUI.java
@@ -11,6 +11,8 @@ import java.time.LocalDate;
 import java.time.format.DateTimeParseException;
 import java.util.ArrayList;
 import java.util.Map;
+import java.util.logging.Level;
+import java.util.logging.Logger;
 
 import model.Transaction;
 import model.Income;
@@ -23,8 +25,12 @@ import storage.FileManager;
 
 public class FinanceGUI extends JFrame {
 
-    private final FinanceManager manager;
-    private final FileManager fileManager;
+    private static final long serialVersionUID = 1L;
+    private static final Logger LOGGER =
+        Logger.getLogger(FinanceGUI.class.getName());
+
+    private final transient FinanceManager manager;
+    private final transient FileManager fileManager;
 
     private JLabel incomeLabel;
     private JLabel expenseLabel;
@@ -41,6 +47,7 @@ public class FinanceGUI extends JFrame {
     private final Color GREEN = new Color(74, 222, 128);
     private final Color RED = new Color(251, 113, 133);
 
+    @SuppressWarnings("this-escape")
     public FinanceGUI(FinanceManager manager) {
 
         this.manager = manager;
@@ -131,6 +138,8 @@ public class FinanceGUI extends JFrame {
 
         tableModel = new DefaultTableModel(columns, 0) {
 
+            private static final long serialVersionUID = 1L;
+
             @Override
             public boolean isCellEditable(int row, int column) {
                 return false;
@@ -172,6 +181,12 @@ public class FinanceGUI extends JFrame {
         DefaultTableCellRenderer renderer =
             new DefaultTableCellRenderer() {
 
+                private static final long serialVersionUID = 1L;
+
+                {
+                    putClientProperty("html.disable", Boolean.TRUE);
+                }
+
                 @Override
                 public Component getTableCellRendererComponent(
                     JTable table,
@@ -392,11 +407,18 @@ public class FinanceGUI extends JFrame {
 
         } catch (IOException ex) {
 
+            LOGGER.log(
+                Level.SEVERE,
+                "Failed to save transactions.",
+                ex
+            );
+
             JOptionPane.showMessageDialog(
                 this,
-                "Could not save transactions:\n"
-                    + ex.getMessage()
-                    + "\n\nYour changes were not applied.",
+                createSafeDialogMessage(
+                    "Could not save transactions due to a storage error."
+                        + "\n\nYour changes were not applied."
+                ),
                 "Saving Error",
                 JOptionPane.ERROR_MESSAGE
             );
@@ -605,8 +627,10 @@ public class FinanceGUI extends JFrame {
 
         int confirmation = JOptionPane.showConfirmDialog(
             this,
-            "Are you sure you want to delete: "
-                + description + "?",
+            createSafeDialogMessage(
+                "Are you sure you want to delete: "
+                    + description + "?"
+            ),
             "Confirm Deletion",
             JOptionPane.YES_NO_OPTION,
             JOptionPane.WARNING_MESSAGE
@@ -738,6 +762,20 @@ public class FinanceGUI extends JFrame {
         }
     }
 
+    // Render dialog text safely without Swing HTML interpretation
+    private JTextArea createSafeDialogMessage(String message) {
+
+        JTextArea area = new JTextArea(message);
+        area.setEditable(false);
+        area.setOpaque(false);
+        area.setBorder(null);
+        area.setLineWrap(true);
+        area.setWrapStyleWord(true);
+        area.setColumns(36);
+
+        return area;
+    }
+
     // Display validation error
     private void showValidationError(
         IllegalArgumentException ex
@@ -745,7 +783,7 @@ public class FinanceGUI extends JFrame {
 
         JOptionPane.showMessageDialog(
             this,
-            ex.getMessage(),
+            createSafeDialogMessage(ex.getMessage()),
             "Invalid Input",
             JOptionPane.ERROR_MESSAGE
         );
diff --git a/src/main/Main.java b/src/main/Main.java
index e350b5e..67643d1 100644
--- a/src/main/Main.java
+++ b/src/main/Main.java
@@ -3,6 +3,8 @@ package main;
 
 import javax.swing.*;
 import java.io.IOException;
+import java.util.logging.Level;
+import java.util.logging.Logger;
 
 import model.Transaction;
 import service.FinanceManager;
@@ -11,6 +13,9 @@ import gui.FinanceGUI;
 
 public class Main {
 
+    private static final Logger LOGGER =
+        Logger.getLogger(Main.class.getName());
+
     public static void main(String[] args) {
 
         SwingUtilities.invokeLater(() -> {
@@ -29,10 +34,16 @@ public class Main {
 
             } catch (IOException ex) {
 
+                LOGGER.log(
+                    Level.SEVERE,
+                    "Failed to load saved transactions.",
+                    ex
+                );
+
                 JOptionPane.showMessageDialog(
                     null,
-                    "Could not load saved transactions:\n"
-                        + ex.getMessage(),
+                    "Could not load saved transactions.\n"
+                        + "Please verify the data file is accessible and valid.",
                     "Loading Error",
                     JOptionPane.ERROR_MESSAGE
                 );
diff --git a/src/model/Transaction.java b/src/model/Transaction.java
index f509f69..511db19 100644
--- a/src/model/Transaction.java
+++ b/src/model/Transaction.java
@@ -1,25 +1,77 @@
 
 package model;
 
+import java.time.LocalDate;
+import java.time.format.DateTimeParseException;
+
 public abstract class Transaction {
 
-    private double amount;
-    private String description;
-    private String date;
-    private Category category;
+    public static final int MAX_DESCRIPTION_LENGTH = 200;
+    public static final double MAX_AMOUNT = 1_000_000_000.00;
+
+    private final double amount;
+    private final String description;
+    private final String date;
+    private final Category category;
 
     public Transaction(double amount, String description,
                        String date, Category category) {
 
-        if (!Double.isFinite(amount) || amount <= 0) {
+        if (!Double.isFinite(amount) || amount <= 0 || amount > MAX_AMOUNT) {
+            throw new IllegalArgumentException(
+                "Amount must be a positive finite number up to "
+                    + MAX_AMOUNT + "."
+            );
+        }
+
+        if (description == null) {
+            throw new IllegalArgumentException(
+                "Description cannot be null."
+            );
+        }
+
+        String trimmedDescription = description.trim();
+        if (trimmedDescription.isEmpty() ||
+            trimmedDescription.length() > MAX_DESCRIPTION_LENGTH) {
             throw new IllegalArgumentException(
-                "Amount must be a positive number."
+                "Description must be between 1 and "
+                    + MAX_DESCRIPTION_LENGTH + " characters."
             );
         }
 
+        for (int i = 0; i < trimmedDescription.length(); i++) {
+            if (Character.isISOControl(trimmedDescription.charAt(i))) {
+                throw new IllegalArgumentException(
+                    "Description cannot contain control characters."
+                );
+            }
+        }
+
+        if (date == null) {
+            throw new IllegalArgumentException("Date cannot be null.");
+        }
+
+        String trimmedDate = date.trim();
+        try {
+            LocalDate parsed = LocalDate.parse(trimmedDate);
+            if (!parsed.toString().equals(trimmedDate)) {
+                throw new IllegalArgumentException(
+                    "Please enter a valid date in YYYY-MM-DD format."
+                );
+            }
+        } catch (DateTimeParseException ex) {
+            throw new IllegalArgumentException(
+                "Please enter a valid date in YYYY-MM-DD format.", ex
+            );
+        }
+
+        if (category == null) {
+            throw new IllegalArgumentException("Category cannot be null.");
+        }
+
         this.amount = amount;
-        this.description = description;
-        this.date = date;
+        this.description = trimmedDescription;
+        this.date = trimmedDate;
         this.category = category;
     }
 
diff --git a/src/storage/FileManager.java b/src/storage/FileManager.java
index 6918157..3d28dec 100644
--- a/src/storage/FileManager.java
+++ b/src/storage/FileManager.java
@@ -4,16 +4,26 @@ package storage;
 import java.io.BufferedReader;
 import java.io.BufferedWriter;
 import java.io.IOException;
+import java.io.InputStreamReader;
 
 import java.nio.charset.StandardCharsets;
 import java.nio.file.AtomicMoveNotSupportedException;
 import java.nio.file.Files;
+import java.nio.file.LinkOption;
 import java.nio.file.Path;
 import java.nio.file.Paths;
 import java.nio.file.StandardCopyOption;
+import java.nio.file.attribute.AclEntry;
+import java.nio.file.attribute.AclEntryPermission;
+import java.nio.file.attribute.AclEntryType;
+import java.nio.file.attribute.AclFileAttributeView;
+import java.nio.file.attribute.PosixFilePermissions;
+import java.nio.file.attribute.UserPrincipal;
 
 import java.util.ArrayList;
+import java.util.EnumSet;
 import java.util.List;
+import java.util.Objects;
 
 import model.Transaction;
 import model.Income;
@@ -27,19 +37,55 @@ public class FileManager {
     private static final String HEADER =
         "Type,Amount,Description,Date,Category";
 
+    public static final long MAX_FILE_BYTES = 10L * 1024L * 1024L;
+    public static final int MAX_TRANSACTIONS = 50_000;
+    public static final int MAX_LINE_LENGTH = 4_096;
+    public static final int MAX_FIELD_LENGTH = 2_048;
+    private static final int EXPECTED_COLUMNS = 5;
+    private static final int MAX_TOTAL_LINES = 100_000;
+
+    private final Path filePath;
+
+    public FileManager() {
+        this(Paths.get(FILE_NAME));
+    }
+
+    public FileManager(Path filePath) {
+        this.filePath = Objects.requireNonNull(
+            filePath, "File path cannot be null."
+        ).toAbsolutePath().normalize();
+    }
+
     // Save all transactions safely
     public void saveTransactions(
         ArrayList<Transaction> transactions
     ) throws IOException {
 
-        Path target = Paths.get(FILE_NAME).toAbsolutePath();
+        if (transactions == null) {
+            throw new IllegalArgumentException(
+                "Transactions list cannot be null."
+            );
+        }
+
+        Path target = this.filePath;
         Path directory = target.getParent();
+        if (directory == null) {
+            throw new IOException("Invalid storage path.");
+        }
+
+        if (!Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) {
+            Files.createDirectories(directory);
+            restrictToOwner(directory);
+        }
+        validateStoragePath(target);
 
         // Create a temporary file in the same folder
         Path temporaryFile = Files.createTempFile(
             directory, "transactions-", ".tmp"
         );
+        restrictToOwner(temporaryFile);
 
+        Throwable primary = null;
         try {
 
             // Write the updated data to the temporary file
@@ -54,6 +100,12 @@ public class FileManager {
 
                 for (Transaction transaction : transactions) {
 
+                    if (transaction == null) {
+                        throw new IllegalArgumentException(
+                            "Transactions list cannot contain null entries."
+                        );
+                    }
+
                     String type;
 
                     if (transaction instanceof Income) {
@@ -68,13 +120,25 @@ public class FileManager {
 
                     String description =
                         transaction.getDescription();
+                    String date = transaction.getDate();
+
+                    if (description == null ||
+                        date == null ||
+                        transaction.getCategory() == null) {
+
+                        throw new IOException(
+                            "Transaction contains missing required fields."
+                        );
+                    }
 
                     // Keep each transaction on one CSV line
                     if (description.contains("\n") ||
-                        description.contains("\r")) {
+                        description.contains("\r") ||
+                        date.contains("\n") ||
+                        date.contains("\r")) {
 
                         throw new IOException(
-                            "Transaction descriptions cannot " +
+                            "Transaction fields cannot " +
                             "contain line breaks."
                         );
                     }
@@ -83,14 +147,16 @@ public class FileManager {
                         escapeCSV(type) + "," +
                         transaction.getAmount() + "," +
                         escapeCSV(description) + "," +
-                        escapeCSV(transaction.getDate()) + "," +
-                        transaction.getCategory().name();
+                        escapeCSV(date) + "," +
+                        escapeCSV(transaction.getCategory().name());
 
                     writer.write(row);
                     writer.newLine();
                 }
             }
 
+            validateStoragePath(target);
+
             // Replace the original only after writing succeeds
             try {
 
@@ -111,10 +177,23 @@ public class FileManager {
                 );
             }
 
+            restrictToOwner(target);
+
+        } catch (Throwable t) {
+            primary = t;
+            throw t;
         } finally {
 
-            // Clean up if something goes wrong
-            Files.deleteIfExists(temporaryFile);
+            // Clean up if something goes wrong without masking primary errors
+            try {
+                Files.deleteIfExists(temporaryFile);
+            } catch (IOException cleanupEx) {
+                if (primary != null) {
+                    primary.addSuppressed(cleanupEx);
+                } else {
+                    throw cleanupEx;
+                }
+            }
         }
     }
 
@@ -125,20 +204,32 @@ public class FileManager {
         ArrayList<Transaction> transactions =
             new ArrayList<>();
 
-        Path filePath = Paths.get(FILE_NAME);
+        Path targetPath = this.filePath;
+        validateStoragePath(targetPath);
 
         // First launch: no CSV file exists
-        if (!Files.exists(filePath)) {
+        if (!Files.exists(targetPath, LinkOption.NOFOLLOW_LINKS)) {
             return transactions;
         }
 
+        if (Files.size(targetPath) > MAX_FILE_BYTES) {
+            throw new IOException(
+                "CSV file exceeds maximum allowed size."
+            );
+        }
+
         try (BufferedReader reader =
-            Files.newBufferedReader(
-                filePath,
-                StandardCharsets.UTF_8
+            new BufferedReader(
+                new InputStreamReader(
+                    Files.newInputStream(
+                        targetPath,
+                        LinkOption.NOFOLLOW_LINKS
+                    ),
+                    StandardCharsets.UTF_8
+                )
             )) {
 
-            String header = reader.readLine();
+            String header = readBoundedLine(reader, MAX_LINE_LENGTH);
 
             if (header == null || !header.equals(HEADER)) {
                 throw new IOException(
@@ -149,14 +240,26 @@ public class FileManager {
             String line;
             int lineNumber = 1;
 
-            while ((line = reader.readLine()) != null) {
+            while ((line = readBoundedLine(reader, MAX_LINE_LENGTH)) != null) {
 
                 lineNumber++;
+                if (lineNumber > MAX_TOTAL_LINES) {
+                    throw new IOException(
+                        "CSV file exceeds maximum line limit."
+                    );
+                }
 
                 if (line.trim().isEmpty()) {
                     continue;
                 }
 
+                if (transactions.size() >= MAX_TRANSACTIONS) {
+                    throw new IOException(
+                        "Transaction count exceeds limit of " +
+                        MAX_TRANSACTIONS
+                    );
+                }
+
                 List<String> fields;
 
                 try {
@@ -168,7 +271,7 @@ public class FileManager {
                     );
                 }
 
-                if (fields.size() != 5) {
+                if (fields.size() != EXPECTED_COLUMNS) {
                     throw new IOException(
                         "Expected 5 columns on line " +
                         lineNumber
@@ -179,11 +282,17 @@ public class FileManager {
 
                     String type = fields.get(0);
 
-                    double amount = Double.parseDouble(
-                        fields.get(1)
-                    );
+                    String rawAmount = fields.get(1);
+                    if (!rawAmount.matches("\\d+(\\.\\d+)?([eE][+-]?\\d+)?")) {
+                        throw new IllegalArgumentException(
+                            "Invalid amount format."
+                        );
+                    }
+
+                    double amount = Double.parseDouble(rawAmount);
 
-                    String description = fields.get(2);
+                    String description =
+                        unescapeFormulaPrefix(fields.get(2));
                     String date = fields.get(3);
 
                     Category category = Category.valueOf(
@@ -233,21 +342,146 @@ public class FileManager {
         return transactions;
     }
 
-    // Escape special characters for CSV
+    private void validateStoragePath(Path target) throws IOException {
+
+        Path directory = target.getParent();
+        if (directory == null) {
+            throw new IOException("Invalid storage directory.");
+        }
+
+        if (Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) {
+            if (Files.isSymbolicLink(directory) ||
+                !Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
+                throw new IOException(
+                    "Storage directory must not be a symbolic link."
+                );
+            }
+        }
+
+        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
+            if (Files.isSymbolicLink(target) ||
+                !Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
+                throw new IOException(
+                    "Storage file must be a regular non-linked file."
+                );
+            }
+        }
+    }
+
+    private void restrictToOwner(Path path) throws IOException {
+        try {
+            if (Files.getFileStore(path).supportsFileAttributeView("posix")) {
+                String perms = Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)
+                    ? "rwx------"
+                    : "rw-------";
+                Files.setPosixFilePermissions(
+                    path, PosixFilePermissions.fromString(perms)
+                );
+                return;
+            }
+
+            AclFileAttributeView aclView = Files.getFileAttributeView(
+                path,
+                AclFileAttributeView.class,
+                LinkOption.NOFOLLOW_LINKS
+            );
+            if (aclView != null) {
+                UserPrincipal owner = Files.getOwner(
+                    path, LinkOption.NOFOLLOW_LINKS
+                );
+                AclEntry entry = AclEntry.newBuilder()
+                    .setType(AclEntryType.ALLOW)
+                    .setPrincipal(owner)
+                    .setPermissions(EnumSet.allOf(AclEntryPermission.class))
+                    .build();
+                aclView.setAcl(List.of(entry));
+            }
+        } catch (UnsupportedOperationException ignored) {
+            // Filesystem does not expose POSIX or ACL views
+        }
+    }
+
+    private String readBoundedLine(
+        BufferedReader reader,
+        int maxLength
+    ) throws IOException {
+
+        StringBuilder sb = new StringBuilder();
+        int ch;
+        boolean readAny = false;
+
+        while ((ch = reader.read()) != -1) {
+            readAny = true;
+
+            if (ch == '\n') {
+                break;
+            }
+
+            if (ch == '\r') {
+                reader.mark(1);
+                int next = reader.read();
+                if (next != '\n' && next != -1) {
+                    reader.reset();
+                }
+                break;
+            }
+
+            if (sb.length() >= maxLength) {
+                throw new IOException(
+                    "CSV line exceeds maximum length of " + maxLength
+                );
+            }
+
+            sb.append((char) ch);
+        }
+
+        return readAny ? sb.toString() : null;
+    }
+
+    private boolean startsWithFormulaTrigger(String value) {
+        String stripped = value.stripLeading();
+        if (stripped.isEmpty()) {
+            return false;
+        }
+        char first = stripped.charAt(0);
+        return first == '=' ||
+            first == '+' ||
+            first == '-' ||
+            first == '@' ||
+            first == '\t' ||
+            first == '\r';
+    }
+
+    private String unescapeFormulaPrefix(String value) {
+        if (value.length() >= 2 &&
+            value.charAt(0) == '\'' &&
+            startsWithFormulaTrigger(value.substring(1))) {
+            return value.substring(1);
+        }
+        return value;
+    }
+
+    // Escape special characters and neutralize spreadsheet formulas for CSV
     private String escapeCSV(String value) {
 
-        if (value.contains(",") ||
-            value.contains("\"")) {
+        String neutralized = startsWithFormulaTrigger(value)
+            ? "'" + value
+            : value;
+
+        if (neutralized.contains(",") ||
+            neutralized.contains("\"") ||
+            neutralized.contains("\n") ||
+            neutralized.contains("\r")) {
 
             return "\"" +
-                value.replace("\"", "\"\"") +
+                neutralized.replace("\"", "\"\"") +
                 "\"";
         }
 
-        return value;
+        return neutralized;
     }
 
-    // Parse a CSV line with support for quoted fields
+    // Parse a CSV line with support for quoted fields and resource bounds
     private List<String> parseCSVLine(String line)
         throws IOException {
 
@@ -269,7 +503,7 @@ public class FileManager {
                     if (i + 1 < line.length() &&
                         line.charAt(i + 1) == '"') {
 
-                        current.append('"');
+                        appendBoundedChar(current, '"');
                         i++;
 
                     } else {
@@ -278,11 +512,17 @@ public class FileManager {
                     }
 
                 } else {
-                    current.append(character);
+                    appendBoundedChar(current, character);
                 }
 
             } else if (character == ',') {
 
+                if (fields.size() >= EXPECTED_COLUMNS - 1) {
+                    throw new IOException(
+                        "Too many columns in CSV row."
+                    );
+                }
+
                 fields.add(current.toString());
                 current.setLength(0);
 
@@ -313,7 +553,7 @@ public class FileManager {
                     );
                 }
 
-                current.append(character);
+                appendBoundedChar(current, character);
             }
         }
 
@@ -327,4 +567,16 @@ public class FileManager {
 
         return fields;
     }
+
+    private void appendBoundedChar(
+        StringBuilder current,
+        char character
+    ) throws IOException {
+        if (current.length() >= MAX_FIELD_LENGTH) {
+            throw new IOException(
+                "CSV field exceeds maximum length of " + MAX_FIELD_LENGTH
+            );
+        }
+        current.append(character);
+    }
 }
```

---

## 6. Verification Results

### 6.1 Compiler Check (`javac -Xlint:all -Werror`)
Compiled all 9 source files cleanly under Temurin JDK 21.0.5 with zero errors and zero warnings:

```powershell
javac.exe -Xlint:all -Werror -d bin src\main\Main.java src\gui\FinanceGUI.java src\model\Category.java src\model\Expense.java src\model\Income.java src\model\Transaction.java src\service\FinanceManager.java src\service\ReportGenerator.java src\storage\FileManager.java
# Exit code: 0 (0 errors, 0 warnings)
```

### 6.2 Adversarial & Functional Verification Summary
An external verification harness (`SecuritySmokeTest`, executed against compiled `bin/`) verified **35/35 assertions** across all 7 test groups:

| Verification Check | Scope / Inputs Tested | Outcome |
| :--- | :--- | :--- |
| **Normal CSV Save/Load Round-Trip** | `Income` and `Expense` records containing commas and embedded quotes (`Salary, "Main" Job`). | **PASS** — exact values preserved on reload. |
| **F-04 Formula Injection & Round-Trip** | Descriptions starting with `=SUM(A1:A2)`, `+1+1`, `-50 refund`, `@coffee`, `=HYPERLINK(...)`. | **PASS** — raw CSV prefixes `'` (`'=SUM...`); `loadTransactions()` restores original descriptions cleanly. |
| **F-01 Domain & CSV Validation** | `null`/blank/`>200`-char descriptions, `\n`/`\u0007` control chars, newline in `date`, `2026-99-99`, `not-a-date`, `null` category, `1e308` amount; CSV rows with invalid dates or blank descriptions. | **PASS** — `Transaction` throws `IllegalArgumentException`; `FileManager.loadTransactions()` throws `IOException`. |
| **F-01 Bounded CSV DoS Guards** | Line `> 4096` chars, row with `500` comma-separated columns, and `> 10 MiB` CSV file. | **PASS** — fails fast with `IOException` without OOM or excess allocation. |
| **F-06 Path & Non-Regular File Guard** | Directory passed as storage path (plus `LinkOption.NOFOLLOW_LINKS` / `Files.isSymbolicLink` check; OS unprivileged symlink creation restricted on Windows without Developer Mode). | **PASS** — non-regular target rejected with `IOException`. |
| **F-08/F-09 Null Guards & Cleanup** | `saveTransactions(null)` and list containing `null` element. | **PASS** — throws `IllegalArgumentException` with zero orphan `.tmp` files left on disk. |
| **F-07 Swing HTML Disable** | Instantiated `FinanceGUI` with `<html><b>Spoof</b></html>` description and inspected `transactionTable` default renderer. | **PASS** — `renderer.getClientProperty("html.disable")` equals `Boolean.TRUE`. |
