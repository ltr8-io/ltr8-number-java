package io.ltr8.number;

/**
 * What the five formats share, {@link IntegerFormat}, {@link DecimalFormat}, {@link FloatFormat},
 * {@link RationalFormat} and {@link ComplexFormat}: the format a {@link ReadRefusal} or a {@link WriteRefusal} is
 * handed, so that a caller's refusal reads the options back from the format that refused. It holds the options every
 * format has; a caller that needs another matches the format's type, which is one of the five.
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
