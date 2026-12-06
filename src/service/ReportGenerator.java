
package service;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Map;

import model.Transaction;
import model.Income;
import model.Expense;
import model.Category;

public class ReportGenerator {

    private FinanceManager manager;

    // Constructor
    public ReportGenerator(FinanceManager manager) {
        this.manager = manager;
    }

    // Calculate total expenses for each category
    public Map<Category, Double> getExpensesByCategory() {

        Map<Category, Double> categoryTotals =
            new EnumMap<>(Category.class);

        // Start every category at zero
        for (Category category : Category.values()) {
            categoryTotals.put(category, 0.0);
        }

        // Read all transactions
        ArrayList<Transaction> transactions =
            manager.getTransactions();

        for (Transaction transaction : transactions) {

            // Only calculate expenses
            if (transaction instanceof Expense) {

                Category category =
                    transaction.getCategory();

                double currentTotal =
                    categoryTotals.get(category);

                categoryTotals.put(
                    category,
                    currentTotal + transaction.getAmount()
                );
            }
        }

        return categoryTotals;
    }

    // Calculate total income for each category
    public Map<Category, Double> getIncomeByCategory() {

        Map<Category, Double> categoryTotals =
            new EnumMap<>(Category.class);

        for (Category category : Category.values()) {
            categoryTotals.put(category, 0.0);
        }

        ArrayList<Transaction> transactions =
            manager.getTransactions();

        for (Transaction transaction : transactions) {

            if (transaction instanceof Income) {

                Category category =
                    transaction.getCategory();

                double currentTotal =
                    categoryTotals.get(category);

                categoryTotals.put(
                    category,
                    currentTotal + transaction.getAmount()
                );
            }
        }

        return categoryTotals;
    }

    // Find the category with the highest expenses
    public Category getHighestExpenseCategory() {

        Map<Category, Double> totals =
            getExpensesByCategory();

        Category highestCategory = null;
        double highestAmount = 0;

        for (Map.Entry<Category, Double> entry :
                totals.entrySet()) {

            if (entry.getValue() > highestAmount) {

                highestAmount = entry.getValue();
                highestCategory = entry.getKey();
            }
        }

        return highestCategory;
    }

    // Calculate the savings rate as a percentage
    public double getSavingsRate() {

        double income = manager.getTotalIncome();
        double expenses = manager.getTotalExpenses();

        if (income <= 0) {
            return 0;
        }

        return ((income - expenses) / income) * 100;
    }

    // Count all transactions
    public int getTransactionCount() {

        return manager.getTransactions().size();
    }
}
