package com.intellij.openapi.progress;

import com.intellij.openapi.project.Project;

public abstract class Task {
    public abstract void run(ProgressIndicator indicator);

    public abstract static class Backgroundable extends Task {
        public Backgroundable(Project project, String title, boolean canBeCancelled) {
        }
    }
}
