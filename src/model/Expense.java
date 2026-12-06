
package model;

public class Expense extends Transaction {

    public Expense(double amount, String description,
                   String date, Category category) {

        super(amount, description, date, category);
    }

    @Override
    public double getSignedAmount() {
        return -getAmount();
    }
}
