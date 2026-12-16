package io.ltr8.number;

/**
 * Thrown by a read of {@link NumberGrammar} or {@link NumberParser}, and by {@link NumberRefusal#throwing()}, when an
 * option or a limit refuses what was read: the grammar's {@code minLength} and {@code maxLength} a text, whatever it
 * holds, a parser's other options the value of a number its target holds, and a {@code BigDecimal} read a value whose
 * exponent is outside decimal128's. It is a different type from {@link NumberSyntaxException} so that a text of a
 * length refused, or a value outside the options, is told apart from a text the read cannot take. It has no index.
 * {@link #constraint()} names the option or the limit; the message is for reading, and may change. It states the
 * option, and a length's figure where the read knows it, and holds nothing of the text or its value, so that a refusal
 * is safe to log.
 */
public final class NumberConstraintException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    /**
     * The option that refused the text or its value, in the order a read judges them. A minor
     * version may add a constraint; a caller that matches every constraint keeps a default arm.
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
         * In a {@code BigDecimal} read, the value is not zero and the power of ten of its leading digit is outside
         * IEEE 754 decimal128's, subnormals included: -6,176 to 6,144. It is a limit of the library, which no option
         * sets or changes.
         */
        EXPONENT,

        /** The value is less than {@code min}. */
        MIN,

        /** The value is not greater than {@code exclusiveMin}. */
        EXCLUSIVE_MIN,

        /** The value is greater than {@code max}. */
        MAX,

        /** The value is not less than {@code exclusiveMax}. */
        EXCLUSIVE_MAX,

        /** The value is not an integer multiple of {@code multipleOf}. */
        MULTIPLE_OF
    }

    private final Constraint constraint;

    NumberConstraintException(Constraint constraint) {
        this(constraint, switch (constraint) {
            case MIN_LENGTH -> "the text is shorter than minLength";
            case MAX_LENGTH -> "the text is longer than maxLength, or the integer it names has more digits than that "
                    + "when written out";
            case EXPONENT -> "the value's exponent is outside decimal128's range, " + NumberParser.LEAST_EXPONENT
                    + " to " + NumberParser.GREATEST_EXPONENT;
            case MIN -> "the value is less than min";
            case EXCLUSIVE_MIN -> "the value is not greater than exclusiveMin";
            case MAX -> "the value is greater than max";
            case EXCLUSIVE_MAX -> "the value is not less than exclusiveMax";
            case MULTIPLE_OF -> "the value is not a multiple of multipleOf";
        });
    }

    /** {@code message} states how the text or its value breaks {@code constraint}, and nothing of either. */
    NumberConstraintException(Constraint constraint, String message) {
        super(message);
        this.constraint = constraint;
    }

    /** The option that refused the text or its value. */
    public Constraint constraint() {
        return constraint;
    }
}
