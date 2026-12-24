package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;

/**
 * What a read of a format, an {@link IntegerFormat}, a {@link DecimalFormat}, a {@link FloatFormat}, a
 * {@link RationalFormat} or a {@link ComplexFormat}, throws in place of a value it refuses: the format is built with one,
 * and throws what it answers, so that the caller owns the refusal's type and its wording. Each method is given what the read
 * was, the sequence and the range, and why it refused, and answers the exception to throw, which must not be null. It is
 * called only where a read refuses, so a read of a primitive boxes nothing either way. The sequence must not be retained
 * past the call.
 *
 * <p>{@link #throwing()} is the refusal a format reads with where it is given none: the library's own exceptions.
 */
public interface ReadRefusal {

    /**
     * The exception for {@code [begin, end)} of {@code text}, which the read cannot take, for {@code reason}.
     *
     * @param index the index into {@code text}, not into the range, that {@code reason} names
     */
    RuntimeException syntax(CharSequence text, int begin, int end, Reason reason, int index);

    /**
     * The exception for {@code [begin, end)} of {@code text}, whose length or value breaks {@code constraint}, the first
     * option in judging order it breaks.
     *
     * @param bound the {@code minLength} or {@code maxLength} the text broke, and -1 for any other constraint
     */
    RuntimeException constraint(CharSequence text, int begin, int end, Constraint constraint, int bound);

    /**
     * The exception for {@code [begin, end)} of {@code text}, a number whose value is past {@code limit}, which no option
     * moves.
     *
     * @param bound the end of the limit's range the value is past
     * @param index the index into {@code text} that {@code limit} names, or -1
     */
    RuntimeException limit(CharSequence text, int begin, int end, Limit limit, long bound, int index);

    /**
     * The refusal that answers a {@link NumberSyntaxException}, a {@link NumberConstraintException} or a
     * {@link NumberLimitException}, each with what its method is given and nothing of the text.
     */
    static ReadRefusal throwing() {
        return Formats.READ;
    }
}
