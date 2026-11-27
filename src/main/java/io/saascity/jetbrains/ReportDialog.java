package io.saascity.jetbrains;

import com.intellij.ide.BrowserUtil;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.event.HyperlinkEvent;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.datatransfer.StringSelection;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Interactive report dialog for JetBrains IDEs with Markdown copy and browser preview.
 */
public final class ReportDialog {
    private ReportDialog() {
    }

    public static void show(SaasCityClient.ReportPayload payload) {
        JDialog dialog = new JDialog((Window) null, payload.title);
        dialog.setModal(false);
        dialog.setLayout(new BorderLayout(8, 8));

        JEditorPane editorPane = new JEditorPane("text/html", payload.html);
        editorPane.setEditable(false);
        editorPane.setCaretPosition(0);
        editorPane.addHyperlinkListener(evt -> {
            if (evt.getEventType() == HyperlinkEvent.EventType.ACTIVATED && evt.getURL() != null) {
                String safe = SaasCityClient.safeHttpsUrl(evt.getURL().toString(), false);
                if (safe != null) {
                    BrowserUtil.browse(safe);
                }
            }
        });

        JScrollPane scrollPane = new JScrollPane(editorPane);
        scrollPane.setPreferredSize(new Dimension(860, 560));
        scrollPane.setBorder(BorderFactory.createEmptyBorder(8, 8, 0, 8));
        dialog.add(scrollPane, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));

        JButton copyMdBtn = new JButton("Copy Markdown");
        copyMdBtn.addActionListener(e -> {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(payload.markdown), null);
            copyMdBtn.setText("Copied!");
        });

        JButton openBrowserBtn = new JButton("Open Report in Browser");
        openBrowserBtn.addActionListener(e -> {
            try {
                Path tmp = Files.createTempFile("saascity-report-", ".html");
                Files.writeString(tmp, payload.html, StandardCharsets.UTF_8);
                tmp.toFile().deleteOnExit();
                BrowserUtil.browse(tmp.toUri());
            } catch (Exception ignored) {
                BrowserUtil.browse("https://saascity.io");
            }
        });

        JButton submitBtn = new JButton("Submit on SaaSCity");
        submitBtn.addActionListener(e -> BrowserUtil.browse("https://saascity.io/submit"));

        JButton closeBtn = new JButton("Close");
        closeBtn.addActionListener(e -> dialog.dispose());

        footer.add(copyMdBtn);
        footer.add(openBrowserBtn);
        footer.add(submitBtn);
        footer.add(closeBtn);

        dialog.add(footer, BorderLayout.SOUTH);
        dialog.pack();
        dialog.setLocationRelativeTo(null);
        dialog.setVisible(true);
    }
}
