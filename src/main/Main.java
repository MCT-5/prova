
package main;

import javax.swing.*;
import java.io.IOException;

import model.Transaction;
import service.FinanceManager;
import storage.FileManager;
import gui.FinanceGUI;

public class Main {

    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {

            FinanceManager manager = new FinanceManager();
            FileManager fileManager = new FileManager();

            try {

                // Load saved transactions from CSV
                for (Transaction transaction :
                        fileManager.loadTransactions()) {

                    manager.addTransaction(transaction);
                }

            } catch (IOException ex) {

                JOptionPane.showMessageDialog(
                    null,
                    "Could not load saved transactions:\n"
                        + ex.getMessage(),
                    "Loading Error",
                    JOptionPane.ERROR_MESSAGE
                );

                // Stop rather than risk overwriting
                // an existing file with empty data
                return;
            }

            // Open the application
            FinanceGUI gui = new FinanceGUI(manager);
            gui.setVisible(true);

        });
    }
}
