package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberSyntaxException.Reason;

/**
 * Answers a read's refusal, given as arguments and not as an exception: what a ranged read of {@link NumberParser}, and
 * {@link NumberGrammar#parseHexFloat} and {@link NumberGrammar#parseBinary32} of a range, call in place of throwing, so
 * that the caller decides what a refusal is. Each method returns the read's result or throws: the caller's own
 * exception, or a value standing for the refused one. What it returns is not judged again.
 *
 * <p>Each method receives the sequence and the range the read was given, so a function capturing nothing serves every
 * call, and calling it allocates nothing. The sequence must not be retained past the call. A {@code long} or
 * {@code double} read unboxes what it returns: a {@code Long} or {@code Double} held in a field costs nothing, and a
 * literal is boxed by the function, not the read ({@code Long.valueOf} caches -128 to 127). {@link #constraint} throws
 * what the whole-text reads throw unless it is overridden. Every grammar has a limit on a text's length, so a caller
 * that must not be thrown at overrides it, whether or not the parser has a bound.
 *
 * <p>Besides what the function allocates, a refusal costs what the read allocated before it refused. That is nothing for
 * a text of a length the grammar refuses or no number of it, for a special value, for a decimal where integral
 * decimals are not allowed, and, in a {@code long} read, for an integer past a {@code long} or refused by a bound. Any
 * other refusal follows the conversion it needed and costs what that did; a {@code BigDecimal} read's
 * {@link Reason#RANGE} costs an exception of the JDK's besides, which the read catches.
 *
 * @param <T> the value the read returns
 */
@FunctionalInterface
public interface NumberRefusal<T> {

    /**
     * Answers {@code [begin, end)} of {@code text}, which the read cannot take, for {@code reason}.
     *
     * @param index the index into {@code text}, not into the range, that {@code reason} names:
     *        {@link NumberSyntaxException#index()}
     * @return the read's result
     */
    T syntax(CharSequence text, int begin, int end, Reason reason, int index);

    /**
     * Answers {@code [begin, end)} of {@code text}, which breaks {@code constraint}, the first option in judging order
     * it breaks. For {@link Constraint#MIN_LENGTH} and {@link Constraint#MAX_LENGTH} it is the text's length that breaks the
     * grammar's option, and the text may be no number; or, for {@code MAX_LENGTH}, the integer the text names has more
     * digits than that. For any other, it is a number its target holds, and its value
     * breaks the option.
     *
     * @return the read's result
     * @throws NumberConstraintException unless overridden, as the whole-text reads throw it, but that its message names
     *         the option on a length without its figure, which this method is not given
     */
    default T constraint(CharSequence text, int begin, int end, Constraint constraint) {
        throw new NumberConstraintException(constraint, text, begin, end);
    }

    /**
     * The refusal the whole-text reads use: it throws a {@link NumberSyntaxException} for a text the read cannot take
     * and a {@link NumberConstraintException} for a text or a value the options refuse, each with the reason, index,
     * constraint and message they give, and returns nothing, so it serves a read of any type.
     */
    @SuppressWarnings("unchecked")
    static <T> NumberRefusal<T> throwing() {
        return (NumberRefusal<T>) ThrowingRefusal.INSTANCE;
    }
}
