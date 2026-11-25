package vn.sacompay.chat.model;

public record SourceAccountOption(String ref, String display, long balance) {
    public SourceAccount summary() {
        return new SourceAccount(ref, display);
    }
}
