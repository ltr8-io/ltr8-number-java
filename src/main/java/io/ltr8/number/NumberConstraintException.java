package io.ltr8.number;

/**
 * Thrown by a read of {@link NumberGrammar} or {@link NumberParser}, and by {@link NumberRefusal#constraint} unless a
 * caller overrides it, when an option refuses what was read: the grammar's {@code maxTextLength} a text, whatever it
 * holds, and a parser's other options the value of a number its target holds. It is a different type from
 * {@link NumberSyntaxException} so that a text longer than the limit, or a value outside the options, is told apart from
 * a text the read cannot take. It has no index. {@link #constraint()} names the option; the message is for reading, and
 * may change.
 */
public final class NumberConstraintException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    /** The option that refused the text or its value, in the order a read judges them. */
    public enum Constraint {

        /**
         * The text has more characters than the grammar's {@code maxTextLength}, and nothing more is said of it: it may
         * be no number. Or, in a {@code BigInteger} read that takes integral decimals, the integer its exponent writes
         * has more digits than that.
         */
        MAX_TEXT_LENGTH,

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

    NumberConstraintException(Constraint constraint, CharSequence text, int begin, int end) {
        super(Quoting.quote(text, begin, end) + " " + switch (constraint) {
            case MAX_TEXT_LENGTH -> "is longer than maxTextLength, as written or in the digits of its value";
            case MIN -> "is less than min";
            case EXCLUSIVE_MIN -> "is not greater than exclusiveMin";
            case MAX -> "is greater than max";
            case EXCLUSIVE_MAX -> "is not less than exclusiveMax";
            case MULTIPLE_OF -> "is not a multiple of multipleOf";
        });
        this.constraint = constraint;
    }

    /** The option that refused the text or its value. */
    public Constraint constraint() {
        return constraint;
    }
}
