
package model;

public abstract class Transaction {

    private double amount;
    private String description;
    private String date;
    private Category category;

    public Transaction(double amount, String description,
                       String date, Category category) {

        if (!Double.isFinite(amount) || amount <= 0) {
            throw new IllegalArgumentException(
                "Amount must be a positive number."
            );
        }

        this.amount = amount;
        this.description = description;
        this.date = date;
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
