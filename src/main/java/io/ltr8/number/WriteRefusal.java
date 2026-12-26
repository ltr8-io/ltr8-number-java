package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;

/**
 * What a write of a format, an {@link IntegerFormat}, a {@link DecimalFormat}, a {@link FloatFormat}, a
 * {@link RationalFormat} or a {@link ComplexFormat}, throws in place of a value it refuses: the format is built with one,
 * and throws what it answers, so that the caller owns the refusal's type and its wording. A write refuses where the format's
 * read would refuse the text it writes, and each method is given what that read would be given, but the text, of which
 * nothing is written: the reason and the index into the text the write would have written, counted from its start, or the
 * constraint or the limit and its figure. A write of a {@code String} calls the methods that are given that text too, which
 * answer what the others do until overridden. Each answers the exception to throw, which must not be null. It is called only
 * where a write refuses, and the sink is then as it was.
 *
 * <p>{@link #throwing()} is the refusal a format writes with where it is given none: the library's own exceptions.
 */
public interface WriteRefusal {

    /** The exception for a value whose text the format's read would refuse for {@code reason} at {@code index}. */
    RuntimeException syntax(Reason reason, int index);

    /**
     * The exception for a value whose text, or the value itself, breaks {@code constraint}.
     *
     * @param bound the {@code minLength} or {@code maxLength} the text broke, and -1 for any other constraint
     */
    RuntimeException constraint(Constraint constraint, int bound);

    /**
     * The exception for a value past {@code limit}, which no option moves.
     *
     * @param bound the end of the limit's range the value is past
     */
    RuntimeException limit(Limit limit, long bound);

    /**
     * The exception for {@code text}, a {@code String} a write was given, which the format's read refuses for
     * {@code reason} at {@code index}, an index into {@code text}, so that a caller may quote the text it was given.
     * The text must not be retained past the call. Until overridden, what {@link #syntax(Reason, int)} answers.
     */
    default RuntimeException syntax(CharSequence text, Reason reason, int index) {
        return syntax(reason, index);
    }

    /**
     * The exception for {@code text}, a {@code String} a write was given, which breaks {@code constraint}, as
     * {@link #syntax(CharSequence, Reason, int)} is given its text. Until overridden, what
     * {@link #constraint(Constraint, int)} answers.
     */
    default RuntimeException constraint(CharSequence text, Constraint constraint, int bound) {
        return constraint(constraint, bound);
    }

    /**
     * The exception for {@code text}, a {@code String} a write was given, whose value is past {@code limit}, as
     * {@link #syntax(CharSequence, Reason, int)} is given its text. Until overridden, what
     * {@link #limit(Limit, long)} answers.
     */
    default RuntimeException limit(CharSequence text, Limit limit, long bound) {
        return limit(limit, bound);
    }

    /**
     * The refusal that answers a {@link NumberSyntaxException}, a {@link NumberConstraintException} or a
     * {@link NumberLimitException}, each with what its method is given and nothing of the value, the limit's index -1.
     */
    static WriteRefusal throwing() {
        return Formats.WRITE;
    }
}
