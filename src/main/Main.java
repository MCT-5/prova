
package main;

import javax.swing.*;
import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;

import model.Transaction;
import service.FinanceManager;
import storage.FileManager;
import gui.FinanceGUI;

public class Main {

    private static final Logger LOGGER =
        Logger.getLogger(Main.class.getName());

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

                LOGGER.log(
                    Level.SEVERE,
                    "Failed to load saved transactions.",
                    ex
                );

                JOptionPane.showMessageDialog(
                    null,
                    "Could not load saved transactions.\n"
                        + "Please verify the data file is accessible and valid.",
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
