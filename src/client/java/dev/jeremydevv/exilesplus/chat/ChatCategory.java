package dev.jeremydevv.exilesplus.chat;

public enum ChatCategory {
    PUBLIC("Public chat"),
    PRIVATE("Private chat"),
    PROGRESS("Level & prestige"),
    STORE("Store broadcasts"),
    SERVER("Other server messages");

    private final String label;

    ChatCategory(String label) { this.label = label; }

    public String label() { return label; }
}
