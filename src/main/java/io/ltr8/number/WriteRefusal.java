package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;

/**
 * What a write of a format, an {@link IntegerFormat}, a {@link DecimalFormat}, a {@link FloatFormat}, a
 * {@link RationalFormat} or a {@link ComplexFormat}, throws in place of a value it refuses: the format is built with
 * one, and throws what it answers, so that the caller owns the refusal's type and its wording. A write refuses where
 * the format's read would refuse the text it writes, and each method is handed what that read would be handed, but the
 * text, of which nothing is written. It answers the exception to throw, which must not be null. It is called only where
 * a write refuses, and the sink is then as it was.
 *
 * <p>Each method is handed, first, what the write was asked to write: a {@code long} for a write of a {@code byte}, a
 * {@code short}, an {@code int} or a {@code long}, each widened; a {@code double} for a write of a {@code double} or a
 * {@code float}, which widens exactly; a {@link Number} for a {@link java.math.BigInteger} or a
 * {@link java.math.BigDecimal}, as it was given; two of them for the parts of a fraction or a complex number, the parts
 * a {@link Rational} or a {@link Complex} holds where one was given; and the text of a write of a {@code String}. Then
 * the format that refused, so that a caller may read its options back; then why it refused and its figures. An index is
 * into the text the write would have written, counted from its start, and for a {@code String} into the text as it was
 * given. Nothing is boxed or made to hand any of it over, and what is handed must not be retained past the call. There
 * is a method for each kind of refusal and each shape of value that can reach it: no limit refuses an integer of a
 * primitive type or two {@code long} parts.
 *
 * <p>{@link #throwing()} is the refusal a format writes with where it is given none: the library's own exceptions,
 * which hold nothing of what they are handed.
 */
public interface WriteRefusal {

    /**
     * The exception for an integer of a primitive type, widened to a {@code long}, whose text the format's read would
     * refuse for {@code reason} at {@code index}.
     */
    RuntimeException syntax(long value, NumberFormat format, Reason reason, int index);

    /**
     * The exception for a {@code double}, or a {@code float} widened to one, whose text the format's read would refuse
     * for {@code reason} at {@code index}.
     */
    RuntimeException syntax(double value, NumberFormat format, Reason reason, int index);

    /**
     * The exception for a {@code BigInteger} or a {@code BigDecimal}, as it was given, whose text the format's read
     * would refuse for {@code reason} at {@code index}.
     */
    RuntimeException syntax(Number value, NumberFormat format, Reason reason, int index);

    /**
     * The exception for two {@code long} parts, whose text the format's read would refuse for {@code reason} at
     * {@code index}.
     */
    RuntimeException syntax(long first, long second, NumberFormat format, Reason reason, int index);

    /**
     * The exception for two parts, as they were given or as the value given holds them, whose text the format's read
     * would refuse for {@code reason} at {@code index}.
     */
    RuntimeException syntax(Number first, Number second, NumberFormat format, Reason reason, int index);

    /**
     * The exception for a {@code String}, into which {@code index} counts, whose text the format's read would refuse
     * for {@code reason} at {@code index}.
     */
    RuntimeException syntax(CharSequence text, NumberFormat format, Reason reason, int index);

    /**
     * The exception for an integer of a primitive type, widened to a {@code long}, whose text's length, {@code count}
     * code points, breaks {@code constraint}, {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}, whose
     * figure is {@code bound}.
     */
    RuntimeException length(long value, NumberFormat format, Constraint constraint, long count, long bound);

    /**
     * The exception for a {@code double}, or a {@code float} widened to one, whose text's length, {@code count} code
     * points, breaks {@code constraint}, {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}, whose figure
     * is {@code bound}.
     */
    RuntimeException length(double value, NumberFormat format, Constraint constraint, long count, long bound);

    /**
     * The exception for a {@code BigInteger} or a {@code BigDecimal}, as it was given, whose text's length,
     * {@code count} code points, breaks {@code constraint}, {@link Constraint#MIN_LENGTH} or
     * {@link Constraint#MAX_LENGTH}, whose bound in force is {@code bound}.
     */
    RuntimeException length(Number value, NumberFormat format, Constraint constraint, long count, long bound);

    /**
     * The exception for two {@code long} parts, whose text's length, {@code count} code points, breaks
     * {@code constraint}, {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}, whose bound in force is
     * {@code bound}.
     */
    RuntimeException length(long first, long second,
            NumberFormat format, Constraint constraint, long count, long bound);

    /**
     * The exception for two parts, as they were given or as the value given holds them, whose text's length,
     * {@code count} code points, breaks {@code constraint}, {@link Constraint#MIN_LENGTH} or
     * {@link Constraint#MAX_LENGTH}, whose bound in force is {@code bound}.
     */
    RuntimeException length(Number first, Number second,
            NumberFormat format, Constraint constraint, long count, long bound);

    /**
     * The exception for a {@code String}, into which {@code index} counts, whose text's length, {@code count} code
     * points, breaks {@code constraint}, {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}, whose figure
     * is {@code bound}.
     */
    RuntimeException length(CharSequence text, NumberFormat format, Constraint constraint, long count, long bound);

    /**
     * The exception for an integer of a primitive type, widened to a {@code long}, that breaks {@code constraint}, the
     * first option in judging order it breaks.
     */
    RuntimeException constraint(long value, NumberFormat format, Constraint constraint);

    /**
     * The exception for a {@code double}, or a {@code float} widened to one, that breaks {@code constraint}, the first
     * option in judging order it breaks.
     */
    RuntimeException constraint(double value, NumberFormat format, Constraint constraint);

    /**
     * The exception for a {@code BigInteger} or a {@code BigDecimal}, as it was given, that breaks {@code constraint},
     * the first option in judging order it breaks.
     */
    RuntimeException constraint(Number value, NumberFormat format, Constraint constraint);

    /**
     * The exception for two {@code long} parts, that breaks {@code constraint}, the first option in judging order it
     * breaks.
     */
    RuntimeException constraint(long first, long second, NumberFormat format, Constraint constraint);

    /**
     * The exception for two parts, as they were given or as the value given holds them, that breaks {@code constraint},
     * the first option in judging order it breaks.
     */
    RuntimeException constraint(Number first, Number second, NumberFormat format, Constraint constraint);

    /**
     * The exception for a {@code String}, into which {@code index} counts, that breaks {@code constraint}, the first
     * option in judging order it breaks.
     */
    RuntimeException constraint(CharSequence text, NumberFormat format, Constraint constraint);

    /**
     * The exception for a {@code double}, or a {@code float} widened to one, past {@code limit}, which no option moves:
     * {@code bound} is the end of its range, and {@code index} the index the read of its text would name, or -1.
     */
    RuntimeException limit(double value, NumberFormat format, Limit limit, long bound, int index);

    /**
     * The exception for a {@code BigInteger} or a {@code BigDecimal}, as it was given, past {@code limit}, which no
     * option moves: {@code bound} is the end of its range, and {@code index} the index the read of its text would name,
     * or -1.
     */
    RuntimeException limit(Number value, NumberFormat format, Limit limit, long bound, int index);

    /**
     * The exception for two parts, as they were given or as the value given holds them, past {@code limit}, which no
     * option moves: {@code bound} is the end of its range, and {@code index} the index the read of its text would name,
     * or -1.
     */
    RuntimeException limit(Number first, Number second, NumberFormat format, Limit limit, long bound, int index);

    /**
     * The exception for a {@code String}, into which {@code index} counts, past {@code limit}, which no option moves:
     * {@code bound} is the end of its range, and {@code index} the index the read of its text would name, or -1.
     */
    RuntimeException limit(CharSequence text, NumberFormat format, Limit limit, long bound, int index);

    /**
     * The refusal that answers a {@link NumberSyntaxException}, a {@link NumberConstraintException} or a
     * {@link NumberLimitException}, each with what its method is given and nothing of the value, the limit's index -1.
     */
    static WriteRefusal throwing() {
        return Formats.WRITE;
    }
}
