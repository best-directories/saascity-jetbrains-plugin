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
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.util.prefs.Preferences;

public class CheckLaunchReadinessAction extends AnAction implements DumbAware {
    private static final String PREF_LAST_URL = "lastUrl";

    @Override
    public ActionUpdateThread getActionUpdateThread() {
        return ActionUpdateThread.BGT;
    }

    @Override
    public void actionPerformed(AnActionEvent e) {
        Project project = e.getProject();
        Preferences prefs = Preferences.userNodeForPackage(CheckLaunchReadinessAction.class);
        String detected = project != null ? SaasCityClient.detectProjectHomepage(project.getBasePath()) : "";
        String initial = !detected.isEmpty() ? detected : prefs.get(PREF_LAST_URL, "");

        JPanel panel = new JPanel(new BorderLayout(0, 6));
        panel.add(new JLabel("Enter your product homepage URL (static HTML, SEO, OG image, sitemap, response time):"), BorderLayout.NORTH);
        JTextField urlField = new JTextField(initial, 38);
        panel.add(urlField, BorderLayout.CENTER);

        int choice = JOptionPane.showConfirmDialog(
                null,
                panel,
                "SaaSCity: Check Launch Readiness",
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE
        );
        if (choice != JOptionPane.OK_OPTION) {
            return;
        }
        String targetUrl = urlField.getText() == null ? "" : urlField.getText().trim();
        if (targetUrl.isEmpty()) {
            Messages.showErrorDialog(project, "Please enter a homepage URL or domain, e.g. https://saascity.io.", "SaaSCity");
            return;
        }
        prefs.put(PREF_LAST_URL, targetUrl);

        ProgressManager.getInstance().run(new Task.Backgroundable(project, "SaaSCity: Auditing " + targetUrl + "...", false) {
            @Override
            public void run(ProgressIndicator indicator) {
                indicator.setIndeterminate(true);
                indicator.setText("Calling SaaSCity MCP check_launch_readiness...");
                try {
                    SaasCityClient.ReportPayload report = SaasCityClient.checkLaunchReadiness(targetUrl);
                    SwingUtilities.invokeLater(() -> ReportDialog.show(report));
                } catch (Exception ex) {
                    String msg = ex.getMessage() != null ? ex.getMessage() : ex.toString();
                    SwingUtilities.invokeLater(() -> Messages.showErrorDialog(project, "Launch readiness audit failed: " + msg, "SaaSCity"));
                }
            }
        });
    }
}
