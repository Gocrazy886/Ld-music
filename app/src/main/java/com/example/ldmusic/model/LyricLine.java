package com.example.ldmusic.model;

public class LyricLine {
    private int timeMs;
    private String text;

    public LyricLine(int timeMs, String text) {
        this.timeMs = timeMs;
        this.text = text;
    }

    public int getTimeMs() {
        return timeMs;
    }

    public String getText() {
        return text;
    }
}
