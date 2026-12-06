
package service;

import java.util.ArrayList;
import model.Transaction;
import model.Income;
import model.Expense;

public class FinanceManager {

    private ArrayList<Transaction> transactions;

    public FinanceManager() {
        transactions = new ArrayList<>();
    }

    public void addTransaction(Transaction transaction) {
        if (transaction == null) {
            throw new IllegalArgumentException(
                "Transaction cannot be null."
            );
        }

        transactions.add(transaction);
    }

    public void deleteTransaction(int index) {
        transactions.remove(index);
    }

    public void updateTransaction(int index,
                                  Transaction transaction) {
        if (transaction == null) {
            throw new IllegalArgumentException(
                "Transaction cannot be null."
            );
        }

        transactions.set(index, transaction);
    }

    public ArrayList<Transaction> getTransactions() {
        return new ArrayList<>(transactions);
    }

    public double getTotalIncome() {
        double total = 0;

        for (Transaction transaction : transactions) {
            if (transaction instanceof Income) {
                total += transaction.getAmount();
            }
        }

        return total;
    }

    public double getTotalExpenses() {
        double total = 0;

        for (Transaction transaction : transactions) {
            if (transaction instanceof Expense) {
                total += transaction.getAmount();
            }
        }

        return total;
    }

    public double getBalance() {
        return getTotalIncome() - getTotalExpenses();
    }
}
