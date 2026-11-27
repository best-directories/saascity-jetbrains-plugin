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

import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.GridLayout;

public class RecommendDirectoriesAction extends AnAction implements DumbAware {

    @Override
    public ActionUpdateThread getActionUpdateThread() {
        return ActionUpdateThread.BGT;
    }

    @Override
    public void actionPerformed(AnActionEvent e) {
        Project project = e.getProject();
        String[] labels = {
                "SaaS (B2B / B2C software)",
                "AI (AI apps, agents, models)",
                "Developer Tools (APIs, CLIs, SDKs, IDEs)",
                "General / All Categories"
        };
        String[] values = {"saas", "ai", "devtools", "any"};

        JComboBox<String> categoryBox = new JComboBox<>(labels);
        JCheckBox freeOnlyCheck = new JCheckBox("Free and freemium directories only ($0 route)");

        JPanel panel = new JPanel(new GridLayout(0, 1, 0, 6));
        panel.add(new JLabel("Product category:"));
        panel.add(categoryBox);
        panel.add(freeOnlyCheck);

        int choice = JOptionPane.showConfirmDialog(
                null,
                panel,
                "SaaSCity: Recommend Launch Directories",
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE
        );
        if (choice != JOptionPane.OK_OPTION) {
            return;
        }

        int idx = Math.max(0, categoryBox.getSelectedIndex());
        String productType = values[idx];
        boolean freeOnly = freeOnlyCheck.isSelected();

        ProgressManager.getInstance().run(new Task.Backgroundable(project, "SaaSCity: Loading launch directories...", false) {
            @Override
            public void run(ProgressIndicator indicator) {
                indicator.setIndeterminate(true);
                indicator.setText("Calling SaaSCity MCP recommend_launch_directories...");
                try {
                    SaasCityClient.ReportPayload report = SaasCityClient.recommendDirectories(productType, freeOnly);
                    SwingUtilities.invokeLater(() -> ReportDialog.show(report));
                } catch (Exception ex) {
                    String msg = ex.getMessage() != null ? ex.getMessage() : ex.toString();
                    SwingUtilities.invokeLater(() -> Messages.showErrorDialog(project, "Could not load directories: " + msg, "SaaSCity"));
                }
            }
        });
    }
}
