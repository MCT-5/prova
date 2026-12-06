
package model;

public class Income extends Transaction {

    public Income(double amount, String description,
                  String date, Category category) {

        super(amount, description, date, category);
    }

    @Override
    public double getSignedAmount() {
        return getAmount();
    }
}
