package io.ltr8.number;

/**
 * Thrown by a write of {@link FloatFormat}, through its write refusal's {@code unwritable} by default, when the form
 * has no text for the value: no value of the format's width holds it exactly, so that any text written would read
 * back to another value. It is the value's fault and no limit of a text, and is told apart from
 * {@link NumberParserException}, which a read and a text's refusals throw. {@link #reason()} says what the form cannot
 * spell. The message says it too, and holds nothing of the value; it is for reading, and may change. Refusals are not
 * meant to be serialized; no serialized form is kept between versions.
 */
public final class NumberTextException extends IllegalArgumentException {

    /**
     * What the form cannot spell. A minor version may add a reason; a caller that matches every reason keeps a
     * default arm.
     */
    public enum Reason {

        /**
         * No value of the format's width holds the value exactly: a {@code double} written to a format of
         * {@link FloatFormat.Width#BINARY32} that no {@code float} holds, or a {@code BigDecimal} that no value of the
         * format's width holds. The width is the format's {@link FloatFormat#width()}.
         */
        WIDTH
    }

    private final Reason reason;

    NumberTextException(Reason reason) {
        super(switch (reason) {
            case WIDTH -> "the value has no text in the format: no value of its width holds it exactly";
        });
        this.reason = reason;
    }

    /** What the form cannot spell. */
    public Reason reason() {
        return reason;
    }
}
