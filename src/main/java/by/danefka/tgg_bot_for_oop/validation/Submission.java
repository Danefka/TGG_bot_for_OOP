package by.danefka.tgg_bot_for_oop.validation;

public record Submission(String text, String filename, byte[] bytes) {
    public static Submission text(String value) {
        return new Submission(value, null, null);
    }

    public static Submission file(String name, byte[] bytes) {
        return new Submission(null, name, bytes);
    }
}
