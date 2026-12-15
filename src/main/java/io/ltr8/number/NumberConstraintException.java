package io.ltr8.number;

import io.ltr8.unicode.units.Quote;

/**
 * Thrown by a read of {@link NumberGrammar} or {@link NumberParser}, and by {@link NumberRefusal#constraint} unless a
 * caller overrides it, when an option refuses what was read: the grammar's {@code minLength} and {@code maxLength} a
 * text, whatever it holds, and a parser's other options the value of a number its target holds. It is a different type
 * from {@link NumberSyntaxException} so that a text of a length refused, or a value outside the options, is told apart
 * from a text the read cannot take. It has no index. {@link #constraint()} names the option; the message is for reading,
 * and may change. It quotes the text as {@link NumberSyntaxException}'s does, and holds nothing more of it.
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
         * be no number. Or, in a {@code BigInteger} or a {@code BigDecimal} read, the value of a text with an exponent has
         * more digits than that when it is written out with none.
         */
        MAX_LENGTH,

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
        this(constraint, switch (constraint) {
            case MIN_LENGTH -> "is shorter than minLength";
            case MAX_LENGTH -> "is longer than maxLength, as written or when written out with no exponent";
            case MIN -> "is less than min";
            case EXCLUSIVE_MIN -> "is not greater than exclusiveMin";
            case MAX -> "is greater than max";
            case EXCLUSIVE_MAX -> "is not less than exclusiveMax";
            case MULTIPLE_OF -> "is not a multiple of multipleOf";
        }, text, begin, end);
    }

    /** {@code broken} says of the text, quoted before it, how it breaks {@code constraint}. */
    NumberConstraintException(Constraint constraint, String broken, CharSequence text, int begin, int end) {
        super(Quote.of(text, begin, end) + " " + broken);
        this.constraint = constraint;
    }

    /** The option that refused the text or its value. */
    public Constraint constraint() {
        return constraint;
    }
}
