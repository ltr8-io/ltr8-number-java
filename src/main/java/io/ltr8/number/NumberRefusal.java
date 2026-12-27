package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.util.Objects;

/**
 * Answers a read's refusal, given as arguments and not as an exception: what a read of a {@link NumberParser} calls in
 * place of throwing, so that the caller decides what a refusal is. A parser is built with one for each type its reads
 * answer, {@link NumberParser.Builder#longRefusal} and the others, and calls the one of the read's type. Each method
 * returns the read's result or throws: the caller's own exception, or a value standing for the refused one. What it
 * returns is not judged again.
 *
 * <p>Each method receives the sequence and the range the read was given, so a function capturing nothing serves every
 * call, and calling it allocates nothing. The sequence must not be retained past the call. A {@code long},
 * {@code double} or {@code float} read unboxes what it returns: a box held in a field costs nothing, and a literal is
 * boxed by the function, not the read ({@code Long.valueOf} caches -128 to 127). No method has a default: every
 * grammar has a bound on a text's length, so {@link #constraint} may be called whether or not the parser has a
 * {@code min} or a {@code max}, and {@link #limit} by a {@code long} or a {@code BigDecimal} read. {@link #of} makes a
 * refusal of a function for each.
 *
 * <p>Besides what the function allocates, a refusal costs what the read allocated before it refused. That is nothing
 * for a text of a length the grammar refuses or no number of it, for a special value, for a decimal where integral
 * decimals are not allowed, for a decimal whose exponent a {@code BigDecimal} read does not take, and, in a
 * {@code long} read, for an integer past a {@code long} or refused by a bound. Any other refusal follows the conversion
 * it needed and costs what that did.
 *
 * @param <T> the value the read returns
 */
interface NumberRefusal<T> {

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
     * it breaks. For {@link Constraint#MIN_LENGTH} and {@link Constraint#MAX_LENGTH} it is the text's length that
     * breaks the grammar's option, and the text may be no number; or, for {@code MAX_LENGTH}, the integer the text
     * names has more digits than that when written out. For any other, it is a number, and its value breaks the
     * option.
     *
     * @param bound the {@code minLength} or {@code maxLength} the text broke, and -1 for any other constraint:
     *        {@link NumberConstraintException#bound()}
     * @return the read's result
     */
    T constraint(CharSequence text, int begin, int end, Constraint constraint, int bound);

    /**
     * Answers {@code [begin, end)} of {@code text}, an integer whose value is outside {@code size}, the parser's
     * {@link NumberParser.Builder#size}: the constraint {@link Constraint#SIZE}, whose figure is the size, its bits
     * and its signedness.
     *
     * @return the read's result
     */
    T size(CharSequence text, int begin, int end, IntegerSize size);

    /**
     * Answers {@code [begin, end)} of {@code text}, a number whose value is past {@code limit}, which no option moves.
     *
     * @param bound the end of the limit's range the value is past: {@link NumberLimitException#bound()}
     * @param index the index into {@code text} that {@code limit} names, or -1: {@link NumberLimitException#index()}
     * @return the read's result
     */
    T limit(CharSequence text, int begin, int end, Limit limit, long bound, int index);

    /**
     * The refusal that calls {@code syntax} for a text the read cannot take, {@code constraint} for one an option
     * refuses and {@code limit} for a value past a limit, passing what the method it answers receives; a value outside
     * the size is handed to {@code constraint} as {@link Constraint#SIZE}, of the size's bits. A kind the
     * caller does not answer itself it passes on to {@link #throwing()}'s, as
     * {@code NumberRefusal.<T>throwing()::limit}.
     */
    static <T> NumberRefusal<T> of(SyntaxFunction<T> syntax, ConstraintFunction<T> constraint,
                                   LimitFunction<T> limit) {
        Objects.requireNonNull(syntax, "syntax");
        Objects.requireNonNull(constraint, "constraint");
        Objects.requireNonNull(limit, "limit");
        return new NumberRefusal<>() {
            @Override
            public T syntax(CharSequence text, int begin, int end, Reason reason, int index) {
                return syntax.syntax(text, begin, end, reason, index);
            }

            @Override
            public T constraint(CharSequence text, int begin, int end, Constraint option, int bound) {
                return constraint.constraint(text, begin, end, option, bound);
            }

            @Override
            public T size(CharSequence text, int begin, int end, IntegerSize size) {
                return constraint.constraint(text, begin, end, Constraint.SIZE, (int) size.bits());
            }

            @Override
            public T limit(CharSequence text, int begin, int end, Limit passed, long bound, int index) {
                return limit.limit(text, begin, end, passed, bound, index);
            }
        };
    }

    /**
     * The refusal a parser reads with where it is given none: it throws a {@link NumberSyntaxException} for a text the
     * read cannot take, a {@link NumberConstraintException} for a text or a value the options refuse and a
     * {@link NumberLimitException} for a value past a limit, each with what the method it answers is given, and
     * returns nothing, so it serves a read of any type.
     */
    @SuppressWarnings("unchecked")
    static <T> NumberRefusal<T> throwing() {
        return (NumberRefusal<T>) ThrowingRefusal.INSTANCE;
    }

    /** {@link NumberRefusal#syntax} as a function of its own, which {@link #of} takes. */
    @FunctionalInterface
    interface SyntaxFunction<T> {
        T syntax(CharSequence text, int begin, int end, Reason reason, int index);
    }

    /** {@link NumberRefusal#constraint} as a function of its own, which {@link #of} takes. */
    @FunctionalInterface
    interface ConstraintFunction<T> {
        T constraint(CharSequence text, int begin, int end, Constraint constraint, int bound);
    }

    /** {@link NumberRefusal#limit} as a function of its own, which {@link #of} takes. */
    @FunctionalInterface
    interface LimitFunction<T> {
        T limit(CharSequence text, int begin, int end, Limit limit, long bound, int index);
    }
}
