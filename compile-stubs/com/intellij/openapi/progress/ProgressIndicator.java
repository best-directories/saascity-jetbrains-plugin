package com.intellij.openapi.progress;

public interface ProgressIndicator {
    void setText(String text);
    void setIndeterminate(boolean indeterminate);
}
