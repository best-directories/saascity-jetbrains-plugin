package com.intellij.openapi.progress;

public abstract class ProgressManager {
    public static ProgressManager getInstance() {
        return null;
    }

    public abstract void run(Task task);
}
