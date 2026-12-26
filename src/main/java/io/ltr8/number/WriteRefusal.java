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
 * constraint or the limit and its figure. Each answers the exception to throw, which must not be null. It is called only
 * where a write refuses, and the sink is then as it was.
 *
 * <p>Each kind of refusal is also handed what the write was asked to write, so that a caller that binds a write as a
 * handle, and gives its refusal to the builder, can word its message from the value: a {@code long} for a write of a
 * {@code byte}, a {@code short}, an {@code int} or a {@code long}, each widened; a {@code double} for a write of a
 * {@code double} or a {@code float}, which widens exactly; a {@link Number} for a {@link java.math.BigInteger} or a
 * {@link java.math.BigDecimal}, as it was given; two of them for the parts of a fraction or a complex number, the parts a
 * {@link Rational} or a {@link Complex} holds where one was given; and the text of a write of a {@code String}. Nothing is
 * boxed or made to hand it over. Each such method answers, until overridden, what its method without the value answers,
 * so a caller overrides only the ones it needs. What it is handed must not be retained past the call.
 *
 * <p>{@link #throwing()} is the refusal a format writes with where it is given none: the library's own exceptions, which
 * hold nothing of what they are handed.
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
     * As {@link #syntax(Reason, int)}, handed the {@code long} a write was given, or the {@code byte}, {@code short} or
     * {@code int}, widened.
     */
    default RuntimeException syntax(long value, Reason reason, int index) {
        return syntax(reason, index);
    }

    /** As {@link #syntax(Reason, int)}, handed the {@code double} a write was given, or the {@code float}, widened. */
    default RuntimeException syntax(double value, Reason reason, int index) {
        return syntax(reason, index);
    }

    /** As {@link #syntax(Reason, int)}, handed the {@code BigInteger} or {@code BigDecimal} a write was given. */
    default RuntimeException syntax(Number value, Reason reason, int index) {
        return syntax(reason, index);
    }

    /** As {@link #syntax(Reason, int)}, handed the two {@code long} parts a write by parts was given. */
    default RuntimeException syntax(long first, long second, Reason reason, int index) {
        return syntax(reason, index);
    }

    /**
     * As {@link #syntax(Reason, int)}, handed the two parts a write by parts was given, or that the value it was given
     * holds.
     */
    default RuntimeException syntax(Number first, Number second, Reason reason, int index) {
        return syntax(reason, index);
    }

    /**
     * As {@link #syntax(Reason, int)}, handed the {@code String} a write was given, into which {@code index} counts.
     */
    default RuntimeException syntax(CharSequence text, Reason reason, int index) {
        return syntax(reason, index);
    }

    /**
     * As {@link #constraint(Constraint, int)}, handed the {@code long} a write was given, or the {@code byte},
     * {@code short} or {@code int}, widened.
     */
    default RuntimeException constraint(long value, Constraint constraint, int bound) {
        return constraint(constraint, bound);
    }

    /**
     * As {@link #constraint(Constraint, int)}, handed the {@code double} a write was given, or the {@code float},
     * widened.
     */
    default RuntimeException constraint(double value, Constraint constraint, int bound) {
        return constraint(constraint, bound);
    }

    /**
     * As {@link #constraint(Constraint, int)}, handed the {@code BigInteger} or {@code BigDecimal} a write was given.
     */
    default RuntimeException constraint(Number value, Constraint constraint, int bound) {
        return constraint(constraint, bound);
    }

    /** As {@link #constraint(Constraint, int)}, handed the two {@code long} parts a write by parts was given. */
    default RuntimeException constraint(long first, long second, Constraint constraint, int bound) {
        return constraint(constraint, bound);
    }

    /**
     * As {@link #constraint(Constraint, int)}, handed the two parts a write by parts was given, or that the value it
     * was given holds.
     */
    default RuntimeException constraint(Number first, Number second, Constraint constraint, int bound) {
        return constraint(constraint, bound);
    }

    /** As {@link #constraint(Constraint, int)}, handed the {@code String} a write was given. */
    default RuntimeException constraint(CharSequence text, Constraint constraint, int bound) {
        return constraint(constraint, bound);
    }

    /**
     * As {@link #limit(Limit, long)}, handed the {@code long} a write was given, or the {@code byte}, {@code short} or
     * {@code int}, widened.
     */
    default RuntimeException limit(long value, Limit limit, long bound) {
        return limit(limit, bound);
    }

    /** As {@link #limit(Limit, long)}, handed the {@code double} a write was given, or the {@code float}, widened. */
    default RuntimeException limit(double value, Limit limit, long bound) {
        return limit(limit, bound);
    }

    /** As {@link #limit(Limit, long)}, handed the {@code BigInteger} or {@code BigDecimal} a write was given. */
    default RuntimeException limit(Number value, Limit limit, long bound) {
        return limit(limit, bound);
    }

    /** As {@link #limit(Limit, long)}, handed the two {@code long} parts a write by parts was given. */
    default RuntimeException limit(long first, long second, Limit limit, long bound) {
        return limit(limit, bound);
    }

    /**
     * As {@link #limit(Limit, long)}, handed the two parts a write by parts was given, or that the value it was given
     * holds.
     */
    default RuntimeException limit(Number first, Number second, Limit limit, long bound) {
        return limit(limit, bound);
    }

    /** As {@link #limit(Limit, long)}, handed the {@code String} a write was given. */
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
