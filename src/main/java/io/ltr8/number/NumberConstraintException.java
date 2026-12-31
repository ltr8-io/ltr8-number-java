package io.ltr8.number;

/**
 * Thrown by a read of {@link NumberGrammar} when an option refuses what was read: the grammar's {@code minLength} and
 * {@code maxLength} a text, whatever it holds. Thrown too by a read or a write of a format,
 * {@link IntegerFormat}, {@link DecimalFormat}, {@link FloatFormat}, {@link RationalFormat} or {@link ComplexFormat},
 * given no refusal of its own, where the options refuse the text read or written or the value, and by
 * {@link DecimalWriter#write}, when its
 * {@code maxIntegerDigits} refuses the value given. It is a different type from
 * {@link NumberSyntaxException} so that a text of a length refused, or a value outside the options, is told apart from
 * a text the read cannot take, and from {@link NumberLimitException}, which no option moves. It has no index.
 * {@link #constraint()} names the option, {@link #bound()} gives a length's figure or a size's bits,
 * {@link #count()} a length's count, and {@link #signed()} a size's signedness; the message is for reading, and may
 * change. It states the option, and a length's or a size's figure, and holds nothing of the text or its value, so that
 * a refusal is safe to log.
 */
public final class NumberConstraintException extends NumberParserException {

    /**
     * The option that refused the text or its value, in the order a read judges them. A minor
     * version may add a constraint; a caller that matches every constraint keeps a default arm. A new kind of refusal,
     * a new subclass of {@link NumberParserException}, is a change a caller sees: it breaks a switch over that base
     * with no default.
     */
    public enum Constraint {

        /** The text has fewer code points than the grammar's {@code minLength}. It may be no number. */
        MIN_LENGTH,

        /**
         * The text has more code points than the grammar's {@code maxLength}, and nothing more is said of it: it may
         * be no number. Or, in a {@code BigInteger} read, the integer a text with an exponent names has more digits
         * than that when it is written out with none.
         */
        MAX_LENGTH,

        /**
         * A finite value rounds to an infinity of the width, where the read reads no infinity or
         * {@link FloatFormat.Builder#refuseOverflow} is on. A read that reads no infinity answers none, so a caller
         * meets this constraint without setting the option.
         */
        REFUSE_OVERFLOW,

        /** The value is less than {@code min}. */
        MIN,

        /** The value is not greater than {@code exclusiveMin}. */
        EXCLUSIVE_MIN,

        /** The value is greater than {@code max}. */
        MAX,

        /** The value is not less than {@code exclusiveMax}. */
        EXCLUSIVE_MAX,

        /** The value is not an integer multiple of {@code multipleOf}. */
        MULTIPLE_OF,

        /**
         * A {@link DecimalWriter}'s value has more digits before its point, once rounded, than the writer's
         * {@code maxIntegerDigits}. No read refuses for it.
         */
        MAX_INTEGER_DIGITS,

        /**
         * {@link FloatFormat.Builder#refuseSubnormal} is on, and the value is a subnormal of its type: of no zero, and
         * of a magnitude below the type's least normal.
         */
        REFUSE_SUBNORMAL,

        /** {@link FloatFormat.Builder#refuseNegativeZero} is on, and the value is a negative zero. */
        REFUSE_NEGATIVE_ZERO,

        /**
         * The value is outside {@link IntegerFormat.Builder#size}: an integer read or written of a format with a size.
         * {@link #bound()} is the size's bits and {@link #signed()} its signedness. It names no end: a negative value
         * is past the lower, and any other past the upper.
         */
        SIZE
    }

    private final Constraint constraint;
    private final long bound;
    private final long count;
    private final boolean signed;

    /** {@code constraint}, of its {@code bound}, and of no count. */
    NumberConstraintException(Constraint constraint, long bound) {
        this(constraint, -1, bound);
    }

    /** {@code constraint}, of the text's {@code count} and its {@code bound}: -1 for none of either. */
    NumberConstraintException(Constraint constraint, long count, long bound) {
        this(constraint, count, bound, switch (constraint) {
            case MIN_LENGTH -> "the text is shorter than minLength, " + bound + " code points";
            case MAX_LENGTH -> "the text is longer than maxLength, " + bound + " code points, or the integer it names "
                    + "has more digits than that when written out";
            case REFUSE_OVERFLOW -> "the value rounds to an infinity, which the read does not answer";
            case MIN -> "the value is less than min";
            case EXCLUSIVE_MIN -> "the value is not greater than exclusiveMin";
            case MAX -> "the value is greater than max";
            case EXCLUSIVE_MAX -> "the value is not less than exclusiveMax";
            case MULTIPLE_OF -> "the value is not a multiple of multipleOf";
            case MAX_INTEGER_DIGITS -> "the value has more than maxIntegerDigits, " + bound
                    + ", digits before its point once rounded";
            case REFUSE_SUBNORMAL -> "the value is a subnormal, which refuseSubnormal refuses";
            case REFUSE_NEGATIVE_ZERO -> "the value is a negative zero, which refuseNegativeZero refuses";
            case SIZE -> "the value is outside the size, " + bound + " bits";
        });
    }

    /** {@code message} states how the text or its value breaks {@code constraint}, and nothing of either. */
    NumberConstraintException(Constraint constraint, long count, long bound, String message) {
        this(constraint, count, bound, false, message);
    }

    /** A value outside {@code size}: {@link Constraint#SIZE}, of its bits and its signedness. */
    NumberConstraintException(IntegerSize size) {
        this(Constraint.SIZE, -1, size.bits(), size.signed(), "the value is outside the size, " + (size.signed()
                ? "signed of " + size.bits() + " bits: -2^" + (size.bits() - 1) + " to 2^" + (size.bits() - 1)
                        + " - 1"
                : "unsigned of " + size.bits() + " bits: 0 to 2^" + size.bits() + " - 1"));
    }

    private NumberConstraintException(Constraint constraint, long count, long bound, boolean signed, String message) {
        super(message);
        this.constraint = constraint;
        this.bound = bound;
        this.count = count;
        this.signed = signed;
    }

    /** The option that refused the text or its value. */
    public Constraint constraint() {
        return constraint;
    }

    /**
     * The figure {@link #constraint()} held the text or the value to: the grammar's {@code minLength} for
     * {@link Constraint#MIN_LENGTH} and its {@code maxLength} for {@link Constraint#MAX_LENGTH}, in code points or, of
     * an integer written out, in digits; a writer's {@code maxIntegerDigits} for {@link Constraint#MAX_INTEGER_DIGITS};
     * the size's bits for {@link Constraint#SIZE}; and -1 for any other constraint, which has none. A
     * {@code MAX_LENGTH} refusal whose {@code bound()} is the format's {@code maxLengthCeiling()} cannot be moved by
     * raising the option. A {@code long}, as a format's builder takes a length and as every refusal is handed one.
     */
    public long bound() {
        return bound;
    }

    /**
     * The code points of the text a length refused, {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}:
     * of the text read, or of the text a write would have written, whether or not it was made. It is -1, none, of any
     * other constraint, and of a {@code MAX_LENGTH} of a text within the bound whose integer, written out, has more
     * digits than it. The message states no count, since it is a figure of the text.
     */
    public long count() {
        return count;
    }

    /**
     * Whether the size a value is outside is signed: of {@link Constraint#SIZE}, the size's signedness, which with
     * {@link #bound()}, its bits, is the figure of that constraint; false for any other constraint, which has none.
     */
    public boolean signed() {
        return signed;
    }
}
