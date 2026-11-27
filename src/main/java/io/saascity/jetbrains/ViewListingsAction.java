package io.saascity.jetbrains;

import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;

import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.util.prefs.Preferences;

public class ViewListingsAction extends AnAction implements DumbAware {
    private static final String PREF_API_KEY = "makerApiKey";

    @Override
    public ActionUpdateThread getActionUpdateThread() {
        return ActionUpdateThread.BGT;
    }

    @Override
    public void actionPerformed(AnActionEvent e) {
        Project project = e.getProject();
        Preferences prefs = Preferences.userNodeForPackage(ViewListingsAction.class);
        String savedKey = prefs.get(PREF_API_KEY, "");

        JPanel panel = new JPanel(new BorderLayout(0, 6));
        panel.add(new JLabel("Maker API key from saascity.io/dashboard/settings/api (starts with scm_live_):"), BorderLayout.NORTH);
        JPasswordField keyField = new JPasswordField(savedKey, 40);
        panel.add(keyField, BorderLayout.CENTER);

        int choice = JOptionPane.showConfirmDialog(
                null,
                panel,
                "SaaSCity: Check My Listings",
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE
        );
        if (choice != JOptionPane.OK_OPTION) {
            return;
        }

        String apiKey = new String(keyField.getPassword()).trim();
        if (apiKey.isEmpty()) {
            prefs.remove(PREF_API_KEY);
            return;
        }
        if (!apiKey.startsWith("scm_live_")) {
            Messages.showErrorDialog(project, "SaaSCity Maker API keys start with scm_live_.", "SaaSCity");
            return;
        }
        prefs.put(PREF_API_KEY, apiKey);

        ProgressManager.getInstance().run(new Task.Backgroundable(project, "SaaSCity: Fetching listings...", false) {
            @Override
            public void run(ProgressIndicator indicator) {
                indicator.setIndeterminate(true);
                indicator.setText("Reading listings from SaaSCity Maker API...");
                try {
                    SaasCityClient.ReportPayload report = SaasCityClient.fetchListings(apiKey);
                    SwingUtilities.invokeLater(() -> ReportDialog.show(report));
                } catch (Exception ex) {
                    String msg = ex.getMessage() != null ? ex.getMessage() : ex.toString();
                    SwingUtilities.invokeLater(() -> Messages.showErrorDialog(project, "Could not load SaaSCity listings: " + msg, "SaaSCity"));
                }
            }
        });
    }
}
