package io.ltr8.number;

/**
 * Thrown by a {@code parse} of {@link NumberGrammar} when a text is not of the grammar's form; and by a read or a
 * write of a format, {@link IntegerFormat},
 * {@link DecimalFormat}, {@link FloatFormat}, {@link RationalFormat} or {@link ComplexFormat}, given no refusal of its
 * own, a write when the text it would write is not of the format's form,
 * with the reason and the index a read of that text gives, counted from the text's start. {@link #reason()} and
 * {@link #index()} say what was wrong and where, and are the same in every port of this library; the message is for
 * reading, and may change. It states the reason and the index and holds nothing of the text, so that a refusal is safe
 * to log; a caller that shows its text quotes it itself.
 *
 * <p>An index counts from the start of the sequence given, so where a range of it was read the index is into the
 * caller's own buffer. Every character of the text before it is ASCII, so its offset into the text is the same counted
 * in UTF-16 units, in code points or in UTF-8 bytes.
 */
public final class NumberSyntaxException extends NumberParserException {

    /**
     * What was wrong with the text: the first two of its form, the next two of its value, and the last two of a special
     * value the grammar's switches leave out. A minor version may add a reason; a caller that matches every reason
     * keeps a default arm. A new kind of refusal, a new subclass of {@link NumberParserException}, is a change a
     * caller sees: it breaks a switch over that base with no default.
     */
    public enum Reason {

        /**
         * A character no text of the form continues with: every character before it is as the grammar requires, and
         * this one is not, so a construct whose switch is off is refused here at its first character, and an exponent
         * at its {@code e} where the grammar refuses one. The index is that character.
         */
        CHARACTER,

        /**
         * The text ends before its form is complete, every character of it as the grammar requires: an empty text,
         * {@code -}, {@code 1.}, {@code 1e+}, {@code 0x}. The index is the end of the text, one past its last
         * character.
         */
        END,

        /**
         * A decimal, written with a point or an exponent, read as an integer: refused unless the read allows an
         * integral decimal, as {@link IntegerFormat.Builder#allowIntegralDecimals} does, and then where its value is
         * not an integer ({@code 1.5}, {@code 1e-1}). The index is the point, or the exponent's {@code e} where there
         * is no point.
         */
        DECIMAL,

        /**
         * A special value, {@code .nan} or an infinity, read to a target that has none: a {@code long}, a
         * {@code BigInteger} or a {@code BigDecimal}. The index is the number's first character.
         */
        SPECIAL_VALUE,

        /**
         * {@code .nan}, where it is not read. Where the grammar reads no NaN: a text that the grammar with the special
         * values allowed, every other option as it is, would read whole as {@code .nan}, or a
         * {@link NumberGrammar#scan} that it would end after one. And where a {@link FloatFormat} has a bound,
         * {@code min}, {@code exclusiveMin}, {@code max} or {@code exclusiveMax}: a {@code .nan} its options read, which
         * is compared with no bound, by every read, check and write of the format, {@code readBigDecimal} among them,
         * after the length and before {@code refuseOverflow} and the bounds; a write of NaN is refused so at 0. The
         * index is the number's first character. A text that only begins like one, or goes on past it, {@code -.nan},
         * which no grammar reads, and {@code .NaN} are refused as {@code CHARACTER} or {@code END}.
         */
        NAN,

        /**
         * {@code .inf} or {@code .infinity}, signed or not, where the grammar reads no infinity, as {@link #NAN} is
         * of {@code .nan}. The index is the number's first character, its sign where it has one: {@code -.inf} is
         * refused at 0. A {@code +} the grammar does not allow is refused first, as {@code CHARACTER}.
         */
        INFINITY
    }

    private final Reason reason;
    private final int index;

    NumberSyntaxException(Reason reason, int index) {
        super(switch (reason) {
            case CHARACTER -> "a character out of place at index " + index;
            case END -> "the text ends at index " + index + " before its form is complete";
            case DECIMAL -> "a decimal, written so at index " + index + ", where an integer is read";
            case SPECIAL_VALUE -> "a special value at index " + index + ", which the target does not hold";
            // Neither names the value as the text spells it, which a refusal would then hold.
            case NAN -> "a special value at index " + index
                    + " that is no number, which the grammar or a bound does not read";
            case INFINITY -> "an unbounded special value at index " + index + ", which the grammar does not read";
        });
        this.reason = reason;
        this.index = index;
    }

    /** Why the text was refused. */
    public Reason reason() {
        return reason;
    }

    /** The index, from 0, the {@link Reason} names. */
    public int index() {
        return index;
    }
}
