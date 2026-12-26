package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;

/**
 * What a read of a format, an {@link IntegerFormat}, a {@link DecimalFormat}, a {@link FloatFormat}, a
 * {@link RationalFormat} or a {@link ComplexFormat}, throws in place of a value it refuses: the format is built with
 * one, and throws what it answers, so that the caller owns the refusal's type and its wording. Each method is handed
 * what the read was, the sequence and the range, then the format that refused, so that a caller may read its options
 * back, then why it refused and its figures. It answers the exception to throw, which must not be null. It is called
 * only where a read refuses, so a read of a primitive boxes nothing either way. The sequence must not be retained past
 * the call. Every index is into the sequence as it was given, counted from its start and not from {@code from}.
 *
 * <p>{@link #throwing()} is the refusal a format reads with where it is given none: the library's own exceptions.
 */
public interface ReadRefusal {

    /**
     * The exception for {@code [from, to)} of {@code text}, which the read cannot take, for {@code reason} at
     * {@code index}.
     */
    RuntimeException syntax(CharSequence text, int from, int to, NumberFormat format, Reason reason, int index);

    /**
     * The exception for {@code [from, to)} of {@code text}, whose length breaks {@code constraint},
     * {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}, whose bound in force,
     * {@link NumberFormat#minLength()} or {@link NumberFormat#maxLength()}, is {@code bound}.
     *
     * @param count the range's length in code points
     */
    RuntimeException length(CharSequence text, int from, int to, NumberFormat format, Constraint constraint, long count,
            long bound);

    /**
     * The exception for {@code [from, to)} of {@code text}, whose value breaks {@code constraint}, the first option in
     * judging order it breaks: a bound, the step, or an option that refuses a kind of value. The option's own value is
     * the format's to read back.
     */
    RuntimeException constraint(CharSequence text, int from, int to, NumberFormat format, Constraint constraint);

    /**
     * The exception for {@code [from, to)} of {@code text}, a number whose value is past {@code limit}, which no option
     * moves.
     *
     * @param bound the end of the limit's range the value is past
     * @param index the index into {@code text} that {@code limit} names, or -1 where it names none
     */
    RuntimeException limit(CharSequence text, int from, int to, NumberFormat format, Limit limit, long bound, int index);

    /**
     * The refusal that answers a {@link NumberSyntaxException}, a {@link NumberConstraintException} or a
     * {@link NumberLimitException}, each with what its method is given and nothing of the text.
     */
    static ReadRefusal throwing() {
        return Formats.READ;
    }
}
