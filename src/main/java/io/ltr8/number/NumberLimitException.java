package io.ltr8.number;

/**
 * Thrown by a read of {@link NumberParser}, by {@link NumberRefusal#throwing()} and by {@link NumberForms#toBigDecimal},
 * when the value a text or a form names is past what the read's target holds, a bound of the library that no option moves,
 * and so by a read or a write of {@link IntegerFormat}, {@link DecimalFormat}, {@link FloatFormat} or {@link ComplexFormat}
 * given no refusal of its own: a caller stores the value another way, or reads it with another read. It is a different type
 * from {@link NumberConstraintException} so that a refusal an option can lift is told apart from one none can.
 * {@link #limit()} names the limit, {@link #bound()} the end of its range the value is past, and {@link #index()} where the
 * number begins, for {@link Limit#RANGE}; the message is for reading, and may change. It states the limit and its figure and
 * holds nothing of the text or its value, so that a refusal is safe to log.
 */
public final class NumberLimitException extends NumberParserException {

    /**
     * The limit the value is past. A minor version may add a limit; a caller that matches every limit keeps a default
     * arm. A new kind of refusal, a new subclass of {@link NumberParserException}, is a change a caller sees: it breaks
     * a switch over that base with no default.
     */
    public enum Limit {

        /**
         * In a {@code BigDecimal} read, or {@link NumberForms#toBigDecimal}, the value is not zero and the power of
         * ten of its leading digit is outside IEEE 754 decimal128's, subnormals included: -6,176 to 6,144. The bound
         * is the end it is past. It has no index.
         */
        EXPONENT,

        /**
         * In a {@code long} read, the value is outside a {@code long}'s range, -2<sup>63</sup> to 2<sup>63</sup> - 1.
         * The bound is the end it is past, {@link Long#MIN_VALUE} or {@link Long#MAX_VALUE}, and the index is the
         * number's first character. In a read of {@link IntegerFormat} of a narrower integer, the range is that
         * type's, and the bound the end of it, {@link Integer#MAX_VALUE} for an {@code int}.
         */
        RANGE,

        /**
         * In a {@code float} read of a {@link FloatFormat} of {@link FloatFormat.Width#BINARY64}, or a {@code double}
         * write to one of {@link FloatFormat.Width#BINARY32}, the value is not exactly a {@code float}: it needs the
         * wider type. The bound is 32, the width in bits of the type that does not hold it, and the index is the
         * number's first character on a read. In a {@code BigDecimal} write to a {@link FloatFormat}, no value of its
         * width holds the decimal exactly, and the bound is that width, 32 or 64.
         */
        WIDTH
    }

    private final Limit limit;
    private final long bound;
    private final int index;

    NumberLimitException(Limit limit, long bound, int index) {
        super(switch (limit) {
            case EXPONENT -> "the value's exponent is past " + bound + ", the end of decimal128's range, "
                    + NumberParser.LEAST_EXPONENT + " to " + NumberParser.GREATEST_EXPONENT;
            case RANGE -> "a value at index " + index + " past " + bound + ", the end of the range " + holder(bound)
                    + " holds";
            case WIDTH -> "a value that no binary" + bound + " holds exactly";
        });
        this.limit = limit;
        this.bound = bound;
        this.index = index;
    }

    /** The type whose range ends at {@code bound}: a {@code long}'s, or a narrower read's. */
    private static String holder(long bound) {
        return bound == Byte.MIN_VALUE || bound == Byte.MAX_VALUE ? "a byte"
                : bound == Short.MIN_VALUE || bound == Short.MAX_VALUE ? "a short"
                : bound == Integer.MIN_VALUE || bound == Integer.MAX_VALUE ? "an int" : "a long";
    }

    /** The limit the value is past. */
    public Limit limit() {
        return limit;
    }

    /**
     * The end of {@link #limit()}'s range the value is past: -6,176 or 6,144 for {@link Limit#EXPONENT}, and
     * {@link Long#MIN_VALUE} or {@link Long#MAX_VALUE} for {@link Limit#RANGE}, or the end of a narrower integer's.
     */
    public long bound() {
        return bound;
    }

    /** The index, from 0, the {@link Limit} names, or -1 where it names none. */
    public int index() {
        return index;
    }
}
