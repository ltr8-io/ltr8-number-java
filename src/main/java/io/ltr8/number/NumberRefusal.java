package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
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
 * boxed by the function, not the read ({@code Long.valueOf} caches -128 to 127). Neither method has a default: every
 * grammar has a limit on a text's length, so {@link #constraint} may be called whether or not the parser has a bound.
 * {@link #of} makes a refusal of a function for each.
 *
 * <p>Besides what the function allocates, a refusal costs what the read allocated before it refused. That is nothing
 * for a text of a length the grammar refuses or no number of it, for a special value, for a decimal where integral
 * decimals are not allowed, for a decimal whose exponent a {@code BigDecimal} read does not take, and, in a {@code long}
 * read, for an integer past a {@code long} or refused by a bound. Any other refusal follows the conversion it needed
 * and costs what that did.
 *
 * @param <T> the value the read returns
 */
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
     * it breaks. For {@link Constraint#MIN_LENGTH} and {@link Constraint#MAX_LENGTH} it is the text's length that
     * breaks the grammar's option, and the text may be no number; or, for {@code MAX_LENGTH}, the integer the text
     * names has more digits than that when written out. For {@link Constraint#EXPONENT}, the decimal's exponent is
     * outside the range a {@code BigDecimal} read takes. For any other, it is a number its target holds, and its value
     * breaks the option.
     *
     * @return the read's result
     */
    T constraint(CharSequence text, int begin, int end, Constraint constraint);

    /**
     * The refusal that calls {@code syntax} for a text the read cannot take and {@code constraint} for one an option
     * refuses, passing what the method it answers receives. A kind the caller does not answer itself it passes on to
     * {@link #throwing()}'s, as {@code NumberRefusal.<T>throwing()::constraint}.
     */
    static <T> NumberRefusal<T> of(SyntaxFunction<T> syntax, ConstraintFunction<T> constraint) {
        Objects.requireNonNull(syntax, "syntax");
        Objects.requireNonNull(constraint, "constraint");
        return new NumberRefusal<>() {
            @Override
            public T syntax(CharSequence text, int begin, int end, Reason reason, int index) {
                return syntax.syntax(text, begin, end, reason, index);
            }

            @Override
            public T constraint(CharSequence text, int begin, int end, Constraint option) {
                return constraint.constraint(text, begin, end, option);
            }
        };
    }

    /**
     * The refusal a parser reads with where it is given none: it throws a {@link NumberSyntaxException} for a text the
     * read cannot take and a {@link NumberConstraintException} for a text or a value the options refuse, each with the
     * reason, index, constraint and message they give, and returns nothing, so it serves a read of any type. Called by
     * a caller, as through {@link #of}, its {@link #constraint} names a length's option without its figure, which it
     * is not given.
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
        T constraint(CharSequence text, int begin, int end, Constraint constraint);
    }
}
