package by.danefka.tgg_bot_for_oop.model;

public enum TaskType {
    SHORT,
    COMMANDS,
    ODT,
    ODP,
    ODS,
    ROBOT,
    PYTHON;

    public boolean acceptsText() {
        return this == SHORT || this == COMMANDS;
    }
}
