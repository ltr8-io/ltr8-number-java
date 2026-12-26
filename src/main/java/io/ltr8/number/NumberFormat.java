package io.ltr8.number;

/**
 * What the five formats share, {@link IntegerFormat}, {@link DecimalFormat}, {@link FloatFormat},
 * {@link RationalFormat} and {@link ComplexFormat}: the format a {@link ReadRefusal} or a {@link WriteRefusal} is
 * handed, so that a caller's refusal reads the options back from the format that refused. It holds the options every
 * format has; a caller that needs another matches the format's type, which is one of the five.
 *
 * <p>Each format's write writes a value its own read answers, and the text written reads back to it, with one
 * exception the family's rule makes: a bound on the text's length judges the text, and a write chooses one spelling,
 * which may be shorter than {@link #minLength()} or longer than {@link #maxLength()} though the text read was within
 * them, as {@code 7}, read from {@code 007}, is under a {@code minLength} of 3. Two more are this library's and open: a
 * bound on a run of digits judges the spelling in the same way, and a finite text past a float's range reads as an
 * infinity that a format allowing none refuses to write. {@code readString} with {@code write(String)} always goes both
 * ways.
 */
public sealed interface NumberFormat permits IntegerFormat, DecimalFormat, FloatFormat, RationalFormat, ComplexFormat {

    /** Whether a {@code +} before a number is read: as the builder's {@code allowPlusSign} was given. */
    boolean allowPlusSign();

    /** Whether a {@code _} between two digits is read: as the builder's {@code allowSeparators} was given. */
    boolean allowSeparators();

    /** Whether zeros before a decimal's first digit are read: as the builder's {@code allowLeadingZeros} was given. */
    boolean allowLeadingZeros();

    /** The least length of a text in force, in code points: as the builder's {@code minLength} was given, else 0. */
    long minLength();

    /**
     * The greatest length of a text in force, in code points: as the builder's {@code maxLength} was given, else the
     * default, 128.
     */
    long maxLength();
}
