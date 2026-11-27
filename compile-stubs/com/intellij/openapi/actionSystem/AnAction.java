package com.intellij.openapi.actionSystem;

public abstract class AnAction {
    public AnAction() {
    }

    public ActionUpdateThread getActionUpdateThread() {
        return ActionUpdateThread.BGT;
    }

    public abstract void actionPerformed(AnActionEvent e);
}
