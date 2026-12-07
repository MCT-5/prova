
package model;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

public abstract class Transaction {

    public static final int MAX_DESCRIPTION_LENGTH = 200;
    public static final double MAX_AMOUNT = 1_000_000_000.00;

    private final double amount;
    private final String description;
    private final String date;
    private final Category category;

    public Transaction(double amount, String description,
                       String date, Category category) {

        if (!Double.isFinite(amount) || amount <= 0 || amount > MAX_AMOUNT) {
            throw new IllegalArgumentException(
                "Amount must be a positive finite number up to "
                    + MAX_AMOUNT + "."
            );
        }

        if (description == null) {
            throw new IllegalArgumentException(
                "Description cannot be null."
            );
        }

        String trimmedDescription = description.trim();
        if (trimmedDescription.isEmpty() ||
            trimmedDescription.length() > MAX_DESCRIPTION_LENGTH) {
            throw new IllegalArgumentException(
                "Description must be between 1 and "
                    + MAX_DESCRIPTION_LENGTH + " characters."
            );
        }

        for (int i = 0; i < trimmedDescription.length(); i++) {
            if (Character.isISOControl(trimmedDescription.charAt(i))) {
                throw new IllegalArgumentException(
                    "Description cannot contain control characters."
                );
            }
        }

        if (date == null) {
            throw new IllegalArgumentException("Date cannot be null.");
        }

        String trimmedDate = date.trim();
        try {
            LocalDate parsed = LocalDate.parse(trimmedDate);
            if (!parsed.toString().equals(trimmedDate)) {
                throw new IllegalArgumentException(
                    "Please enter a valid date in YYYY-MM-DD format."
                );
            }
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(
                "Please enter a valid date in YYYY-MM-DD format.", ex
            );
        }

        if (category == null) {
            throw new IllegalArgumentException("Category cannot be null.");
        }

        this.amount = amount;
        this.description = trimmedDescription;
        this.date = trimmedDate;
        this.category = category;
    }

    public double getAmount() {
        return amount;
    }

    public String getDescription() {
        return description;
    }

    public String getDate() {
        return date;
    }

    public Category getCategory() {
        return category;
    }

    public abstract double getSignedAmount();
}
