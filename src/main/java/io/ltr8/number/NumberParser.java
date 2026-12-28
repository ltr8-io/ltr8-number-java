package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberGrammar.Rule;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads a {@code number} of its grammar straight to a {@code long}, a {@code double}, a {@code float}, a
 * {@link BigInteger} or a {@link BigDecimal}, building no {@link NumberForm}, and a {@code hex-float} to a
 * {@code double} or a {@code float}: from {@link #builder(NumberGrammar)}. Immutable, and as safe to share between
 * threads as the refusals it is built with: safe where it is given none, since {@link NumberRefusal#throwing()} keeps
 * nothing.
 *
 * <p>Each read scans the text as {@link NumberGrammar#parse} does, or {@link NumberGrammar#isHexFloat}, and then
 * converts it, by the JDK's own conversion where one reads the text exactly. A radix prefix and separators read to the
 * value they spell. A read refuses what its target does not hold rather than lose it: with a
 * {@link NumberSyntaxException.Reason}, a special value where the target has none, and a decimal read as an integer
 * unless {@link Builder#allowIntegralDecimals} admits it and its value is integral; and with
 * {@link NumberLimitException.Limit#RANGE}, a value outside a {@code long}.
 *
 * <p><b>A read to a {@code double} or a {@code float} answers the nearest one</b>, ties to even, rounded once from the
 * text's exact value. The nearest may be an infinity, as of {@code 1e999}, or a zero, as of {@code 1e-400}, each of the
 * text's sign. A read that reads no infinity answers none: a finite text that rounds to one is refused as
 * {@link NumberConstraintException.Constraint#REFUSE_OVERFLOW} by a {@code double} or {@code float} read of a grammar
 * that reads no {@code .inf}, and by a {@code hex-float} read always, whose grammar holds no special value. Where the
 * read reads an infinity it answers one, unless {@link Builder#refuseOverflow} refuses it. No option refuses a text that
 * rounds to a zero.
 *
 * <p>A text of a length the grammar's options refuse, {@link NumberGrammar.Builder#maxLength maxLength} until others
 * are given, is refused for it by every read, before anything else of it is judged. {@link #parseBigInteger} refuses
 * with {@link NumberConstraintException.Constraint#MAX_LENGTH} too an integer of more digits than {@code maxLength}
 * says, counted as if it were written out with no exponent: {@code 1e128} has 129. {@link #parseBigDecimal} holds the
 * value's exponent instead, the power of ten of its leading digit, to IEEE 754 decimal128's, subnormals included: from
 * -6,176 to 6,144, so {@code 1e6144} and {@code 1e-6176} are read, and {@code 1e6145} and {@code 1e-6177} refused with
 * {@link NumberLimitException.Limit#EXPONENT}, which no option moves. A zero is read whatever its exponent.
 *
 * <p>An integer read, of a {@code long}, an unsigned {@code long} or a {@code BigInteger}, holds its value to the
 * {@link Builder#size} where one is set, as {@link NumberConstraintException.Constraint#SIZE}: after the form,
 * {@code SPECIAL_VALUE} and {@code DECIMAL}, and before the digits of a {@code BigInteger}, {@code RANGE}, the bounds
 * and the step. A value of more digits than the size's ends have is refused before it is built.
 *
 * <p>A value the read holds is then judged against its lower bound, {@code min} or {@code exclusiveMin}, its upper,
 * {@code max} or {@code exclusiveMax}, and then {@code multipleOf}, and refused with the first
 * {@link NumberConstraintException.Constraint} it breaks. A read of an integer or a decimal judges the exact value the
 * text writes. A read of a {@code double} or a {@code float} judges the value it answers against each bound rounded
 * once to its type, ties to even, as the hub's README states it in A float's bound: under {@code max} {@code 0.1} it
 * admits {@code 0.10000000000000001}, whose {@code double} is the bound's, which a decimal read refuses. Two zeros are
 * equal, and a bound that rounds to an infinity is that infinity: {@code 1e401} reads as one within a {@code max} of
 * {@code 1e400}, and as one beyond an {@code exclusiveMax} of it. {@code multipleOf} judges the exact value in every
 * read, so a {@code double} read admits {@code 0.3} as a multiple of {@code 0.1}, and neither infinity is a multiple. A
 * parser given a float's width makes none of bounds that bound no float of it ({@link Builder#floatWidth}). A NaN is
 * compared with none: where any bound or the step is set, a {@code double} or {@code float} read refuses {@code .nan}
 * for what it is, the syntax {@code NAN} at the number's start, as a grammar that reads no special value refuses it,
 * after the grammar and before {@code refuseOverflow} and the bounds.
 *
 * <p>A read refuses through the {@link NumberRefusal} of its answer's type that the parser was built with, one for each
 * of {@code long}, {@code double}, {@code float}, {@code BigInteger} and {@code BigDecimal}, and
 * {@link NumberRefusal#throwing()} for each not given; whole and ranged reads alike. Text is read in place, by index,
 * and copied only where the JDK's conversion takes a {@code String} or an array. It must not change during a call, and
 * nothing retains it after the call returns.
 */
final class NumberParser {

    /**
     * The least and the greatest power of ten of a non-zero decimal's leading digit that a {@code BigDecimal} read
     * takes: IEEE 754 decimal128's, its subnormals among them, so that every finite decimal128 is read.
     */
    static final int LEAST_EXPONENT = -6_176;
    static final int GREATEST_EXPONENT = 6_144;

    /** {@link #negatedMagnitude}'s answers that are not a magnitude, each positive where every magnitude is not. */
    private static final long OVERFLOW = 1;
    private static final long STOPPED = 2;

    private final NumberGrammar grammar;
    private final boolean integralDecimals;
    private final boolean overflowRefused;
    private final boolean hexInfinity;
    /** Each null where unset. */
    private final BigDecimal min;
    private final BigDecimal exclusiveMin;
    private final BigDecimal max;
    private final BigDecimal exclusiveMax;
    private final BigDecimal multipleOf;
    /** Null where no constraint is set, so that such a parser judges nothing. */
    private final NumberConstraints constraints;
    /** Null where no size is set: an integer read judges its value by it, and no other read. */
    private final SizeRange size;
    private final NumberRefusal<Long> longRefusal;
    private final NumberRefusal<Double> doubleRefusal;
    private final NumberRefusal<Float> floatRefusal;
    private final NumberRefusal<BigInteger> bigIntegerRefusal;
    private final NumberRefusal<BigDecimal> bigDecimalRefusal;

    private NumberParser(Builder builder, NumberConstraints constraints, SizeRange size) {
        this.grammar = builder.grammar;
        this.integralDecimals = builder.integralDecimals;
        this.overflowRefused = builder.overflowRefused;
        this.hexInfinity = builder.hexInfinity;
        this.min = builder.min;
        this.exclusiveMin = builder.exclusiveMin;
        this.max = builder.max;
        this.exclusiveMax = builder.exclusiveMax;
        this.multipleOf = builder.multipleOf;
        this.constraints = constraints;
        this.size = size;
        this.longRefusal = builder.longRefusal;
        this.doubleRefusal = builder.doubleRefusal;
        this.floatRefusal = builder.floatRefusal;
        this.bigIntegerRefusal = builder.bigIntegerRefusal;
        this.bigDecimalRefusal = builder.bigDecimalRefusal;
    }

    /** A builder reading {@code grammar}'s {@code number}, with every option off and every refusal throwing. */
    public static Builder builder(NumberGrammar grammar) {
        return new Builder(Objects.requireNonNull(grammar, "grammar"));
    }

    public NumberGrammar grammar() {
        return grammar;
    }

    public boolean allowIntegralDecimals() {
        return integralDecimals;
    }

    public boolean refuseOverflow() {
        return overflowRefused;
    }

    /** Whether a finite text that rounds to an infinity is refused, by a read that reads one where {@code read}. */
    private boolean overflowRefused(boolean read) {
        return overflowRefused || !read;
    }

    public Optional<BigDecimal> min() {
        return Optional.ofNullable(min);
    }

    public Optional<BigDecimal> exclusiveMin() {
        return Optional.ofNullable(exclusiveMin);
    }

    public Optional<BigDecimal> max() {
        return Optional.ofNullable(max);
    }

    public Optional<BigDecimal> exclusiveMax() {
        return Optional.ofNullable(exclusiveMax);
    }

    public Optional<BigDecimal> multipleOf() {
        return Optional.ofNullable(multipleOf);
    }

    public Optional<IntegerSize> size() {
        return size == null ? Optional.empty() : Optional.of(size.size);
    }

    /**
     * The {@code long} {@code text} names, and otherwise what {@link Builder#longRefusal} answers, which by default
     * throws.
     *
     * @throws NumberSyntaxException if it is no number of the grammar, or names no integer
     * @throws NumberConstraintException if an option refuses its length or its value
     * @throws NumberLimitException if its value is outside a {@code long}'s range
     */
    public long parseLong(CharSequence text) {
        return parseLong(text, 0, length(text));
    }

    /**
     * As {@link #parseLong(CharSequence)}, of {@code [begin, end)} of {@code text}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public long parseLong(CharSequence text, int begin, int end) {
        NumberRefusal<Long> refusal = longRefusal;
        int refused = scan(text, begin, end);
        if (refused != NumberScanner.MATCH) {
            return grammar.refuse(refusal, text, begin, end, refused);
        }
        boolean negative = NumberScanner.charAt(text, begin) == '-';
        int s = digitsBegin(text, begin);
        if (isSpecial(text, s)) {
            return refusal.syntax(text, begin, end, Reason.SPECIAL_VALUE, begin);
        }
        int radix = radix(text, s, end, grammar);
        if (radix != 10) {
            s += 2;
        }
        long m = negatedMagnitude(text, s, end, radix);
        long value;
        if (m == STOPPED || m == OVERFLOW && radix == 10 && marker(text, s, end) < end) {
            BigDecimal integral = integral(text, begin, end);
            if (integral == null) {
                return refusal.syntax(text, begin, end, Reason.DECIMAL, marker(text, s, end));
            }
            if (size != null && !size.holdsIntegral(integral)) {
                return refusal.size(text, begin, end, size.size);
            }
            if (digits(integral) > 19 || integral.toBigInteger().bitLength() >= Long.SIZE) {
                return refusal.limit(text, begin, end, Limit.RANGE, negative ? Long.MIN_VALUE : Long.MAX_VALUE, begin);
            }
            value = integral.longValue();
        } else if (m == OVERFLOW || !negative && m == Long.MIN_VALUE) {
            // A size is judged before the range, from the digits, so that nothing is built to refuse the text.
            if (size != null && !size.holdsDigits(text, s, end, radix, negative)) {
                return refusal.size(text, begin, end, size.size);
            }
            return refusal.limit(text, begin, end, Limit.RANGE, negative ? Long.MIN_VALUE : Long.MAX_VALUE, begin);
        } else {
            value = negative ? m : -m;
            if (size != null && !size.holds(value)) {
                return refusal.size(text, begin, end, size.size);
            }
        }
        Constraint broken = constraints == null ? null : constraints.judge(value);
        return broken == null ? value : refusal.constraint(text, begin, end, broken, -1);
    }

    /** As {@link #parseUnsignedLong(CharSequence, int, int)}, of the whole of {@code text}. */
    public long parseUnsignedLong(CharSequence text) {
        return parseUnsignedLong(text, 0, length(text));
    }

    /**
     * The unsigned integer {@code [begin, end)} of {@code text} names, 0 to 2<sup>64</sup> - 1, as its 64 bits in a
     * {@code long}, so that 2<sup>64</sup> - 1 is -1; and otherwise what {@link Builder#longRefusal} answers. A
     * negative value is past the range's lower end, whose figure is 0, and one past 2<sup>64</sup> - 1 past its upper,
     * whose figure is that end's bits, -1; {@code -0} is 0. The bounds and the step judge the unsigned value.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public long parseUnsignedLong(CharSequence text, int begin, int end) {
        NumberRefusal<Long> refusal = longRefusal;
        int refused = scan(text, begin, end);
        if (refused != NumberScanner.MATCH) {
            return grammar.refuse(refusal, text, begin, end, refused);
        }
        boolean negative = NumberScanner.charAt(text, begin) == '-';
        int s = digitsBegin(text, begin);
        if (isSpecial(text, s)) {
            return refusal.syntax(text, begin, end, Reason.SPECIAL_VALUE, begin);
        }
        int radix = radix(text, s, end, grammar);
        if (radix != 10) {
            s += 2;
        }
        long m = negatedMagnitude(text, s, end, radix);
        long bits;
        if (m == STOPPED || m == OVERFLOW && radix == 10 && marker(text, s, end) < end) {
            BigDecimal integral = integral(text, begin, end);
            if (integral == null) {
                return refusal.syntax(text, begin, end, Reason.DECIMAL, marker(text, s, end));
            }
            if (size != null && !size.holdsIntegral(integral)) {
                return refusal.size(text, begin, end, size.size);
            }
            if (integral.signum() < 0) {
                return refusal.limit(text, begin, end, Limit.RANGE, 0, begin);
            }
            if (digits(integral) > 20 || integral.toBigInteger().bitLength() > Long.SIZE) {
                return refusal.limit(text, begin, end, Limit.RANGE, -1, begin);
            }
            bits = integral.toBigInteger().longValue();
        } else if (m == OVERFLOW) {
            if (size != null && !size.holdsDigits(text, s, end, radix, negative)) {
                return refusal.size(text, begin, end, size.size);
            }
            bits = negative ? 0 : unsignedBits(text, s, end, radix);
            if (bits == 0) {
                return refusal.limit(text, begin, end, Limit.RANGE, negative ? 0 : -1, begin);
            }
        } else if (negative && m != 0) {
            return size != null && !size.holds(m) ? refusal.size(text, begin, end, size.size)
                    : refusal.limit(text, begin, end, Limit.RANGE, 0, begin);
        } else {
            // The magnitude, 2^63 at most: Long.MIN_VALUE's negation is its own bits, 2^63.
            bits = -m;
        }
        if (size != null && !size.holdsUnsigned(bits)) {
            return refusal.size(text, begin, end, size.size);
        }
        Constraint broken = constraints == null ? null
                : bits >= 0 ? constraints.judge(bits) : constraints.judge(new BigDecimal(unsigned(bits)));
        return broken == null ? bits : refusal.constraint(text, begin, end, broken, -1);
    }

    /** The unsigned value of {@code bits}, 0 to 2^64 - 1. */
    static BigInteger unsigned(long bits) {
        BigInteger low = BigInteger.valueOf(bits & Long.MAX_VALUE);
        return bits < 0 ? low.setBit(Long.SIZE - 1) : low;
    }

    /**
     * The bits of the unsigned magnitude of the digits {@code [from, end)} in {@code radix}, separators skipped, which
     * is 2^63 or more; 0 where it is past 2^64 - 1, which no such magnitude is.
     */
    private static long unsignedBits(CharSequence text, int from, int end, int radix) {
        long most = Long.divideUnsigned(-1L, radix);
        long result = 0;
        for (int i = from; i < end; i++) {
            char c = NumberScanner.charAt(text, i);
            if (c == '_') {
                continue;
            }
            if (Long.compareUnsigned(result, most) > 0) {
                return 0;
            }
            long next = result * radix + digit(c);
            if (Long.compareUnsigned(next, result * radix) < 0) {
                return 0;
            }
            result = next;
        }
        return result;
    }

    /**
     * The {@code double} nearest the value {@code text} names, which may be an infinity or a zero, and otherwise what
     * {@link Builder#doubleRefusal} answers, which by default throws. A special value reads as what it says, and a
     * minus sign is kept on a zero.
     *
     * @throws NumberSyntaxException if it is no number of the grammar
     * @throws NumberConstraintException if an option refuses its length or its value, or it rounds to an infinity
     *         where the grammar reads no {@code .inf} or {@link Builder#refuseOverflow} is on
     */
    public double parseDouble(CharSequence text) {
        return parseDouble(text, 0, length(text));
    }

    /**
     * As {@link #parseDouble(CharSequence)}, of {@code [begin, end)} of {@code text}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public double parseDouble(CharSequence text, int begin, int end) {
        NumberRefusal<Double> refusal = doubleRefusal;
        int refused = scan(text, begin, end);
        if (refused != NumberScanner.MATCH) {
            return grammar.refuse(refusal, text, begin, end, refused);
        }
        boolean negative = NumberScanner.charAt(text, begin) == '-';
        int s = digitsBegin(text, begin);
        boolean special = isSpecial(text, s);
        int radix = special ? 10 : radix(text, s, end, grammar);
        double value;
        if (special) {
            value = NumberScanner.charAt(text, s + 1) == 'n' ? Double.NaN
                    : negative ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;
        } else if (radix == 10) {
            value = Double.parseDouble(string(text, begin, end));
        } else {
            long m = negatedMagnitude(text, s + 2, end, radix);
            double magnitude = m == OVERFLOW ? new BigInteger(string(text, s + 2, end), radix).doubleValue()
                    : m == 0 ? 0.0 : -(double) m;
            value = negative ? -magnitude : magnitude;
        }
        if (special && constraints != null && Double.isNaN(value)) {
            return refusal.syntax(text, begin, end, Reason.NAN, begin);
        }
        if (overflowRefused(grammar.infinity) && !special && Double.isInfinite(value)) {
            return refusal.constraint(text, begin, end, Constraint.REFUSE_OVERFLOW, -1);
        }
        if (constraints == null) {
            return value;
        }
        Constraint broken = constraints.bounds(value);
        if (broken == null && constraints.hasStep()) {
            broken = special ? Constraint.MULTIPLE_OF : constraints.step(exact(text, begin, end, s, radix, negative));
        }
        return broken == null ? value : refusal.constraint(text, begin, end, broken, -1);
    }

    /**
     * The {@code float} nearest the value {@code text} names, which may be an infinity or a zero: rounded once,
     * and never through a {@code double}; and otherwise what {@link Builder#floatRefusal} answers, which by default
     * throws. A special value reads as what it says, and a minus sign is kept on a zero.
     *
     * @throws NumberSyntaxException if it is no number of the grammar
     * @throws NumberConstraintException if an option refuses its length or its value, or it rounds to an infinity
     *         where the grammar reads no {@code .inf} or {@link Builder#refuseOverflow} is on
     */
    public float parseBinary32(CharSequence text) {
        return parseBinary32(text, 0, length(text));
    }

    /**
     * As {@link #parseBinary32(CharSequence)}, of {@code [begin, end)} of {@code text}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public float parseBinary32(CharSequence text, int begin, int end) {
        NumberRefusal<Float> refusal = floatRefusal;
        int refused = scan(text, begin, end);
        if (refused != NumberScanner.MATCH) {
            return grammar.refuse(refusal, text, begin, end, refused);
        }
        boolean negative = NumberScanner.charAt(text, begin) == '-';
        int s = digitsBegin(text, begin);
        boolean special = isSpecial(text, s);
        int radix = special ? 10 : radix(text, s, end, grammar);
        float value;
        if (special) {
            value = NumberScanner.charAt(text, s + 1) == 'n' ? Float.NaN
                    : negative ? Float.NEGATIVE_INFINITY : Float.POSITIVE_INFINITY;
        } else if (radix == 10) {
            value = Float.parseFloat(string(text, begin, end));
        } else {
            long m = negatedMagnitude(text, s + 2, end, radix);
            float magnitude = m == OVERFLOW ? new BigInteger(string(text, s + 2, end), radix).floatValue()
                    : m == 0 ? 0.0f : -(float) m;
            value = negative ? -magnitude : magnitude;
        }
        if (special && constraints != null && Float.isNaN(value)) {
            return refusal.syntax(text, begin, end, Reason.NAN, begin);
        }
        if (overflowRefused(grammar.infinity) && !special && Float.isInfinite(value)) {
            return refusal.constraint(text, begin, end, Constraint.REFUSE_OVERFLOW, -1);
        }
        if (constraints == null) {
            return value;
        }
        Constraint broken = constraints.bounds(value);
        if (broken == null && constraints.hasStep()) {
            broken = special ? Constraint.MULTIPLE_OF : constraints.step(exact(text, begin, end, s, radix, negative));
        }
        return broken == null ? value : refusal.constraint(text, begin, end, broken, -1);
    }

    /**
     * The {@code double} nearest the value the {@code hex-float} {@code text} names, which may be a zero, and otherwise
     * what {@link Builder#doubleRefusal} answers, which by default throws. A minus sign is kept on a zero.
     * {@link #parseDouble} reads no {@code hex-float}. A special value whole is refused for what it is, as
     * {@link NumberGrammar#isHexFloat} says.
     *
     * @throws NumberSyntaxException if it is no {@code hex-float} of the grammar
     * @throws NumberConstraintException if an option refuses its length or its value, or it rounds to an infinity,
     *         which a {@code hex-float} read reads no more than {@code .inf}
     */
    public double parseHexFloat(CharSequence text) {
        return parseHexFloat(text, 0, length(text));
    }

    /**
     * As {@link #parseHexFloat(CharSequence)}, of {@code [begin, end)} of {@code text}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public double parseHexFloat(CharSequence text, int begin, int end) {
        NumberRefusal<Double> refusal = doubleRefusal;
        int refused = grammar.refusal(Rule.HEX_FLOAT, text, begin, end);
        if (refused != NumberScanner.MATCH) {
            return grammar.refuse(refusal, text, begin, end, refused);
        }
        // The JDK's reading is laxer than the grammar (a suffix, a space, an upper-case prefix): it is given no other text.
        double value = Double.parseDouble(string(text, begin, end));
        if (overflowRefused(hexInfinity && grammar.infinity) && Double.isInfinite(value)) {
            return refusal.constraint(text, begin, end, Constraint.REFUSE_OVERFLOW, -1);
        }
        if (constraints == null) {
            return value;
        }
        Constraint broken = constraints.bounds(value);
        if (broken == null && constraints.hasStep()) {
            broken = stepOfHexFloat(text, begin, end);
        }
        return broken == null ? value : refusal.constraint(text, begin, end, broken, -1);
    }

    /**
     * The {@code float} nearest the value the {@code hex-float} {@code text} names, which may be a zero: rounded once,
     * and never through a {@code double}; and otherwise what {@link Builder#floatRefusal} answers, which by default
     * throws. A minus sign is kept on a zero. {@link #parseBinary32} reads no {@code hex-float}.
     *
     * @throws NumberSyntaxException if it is no {@code hex-float} of the grammar
     * @throws NumberConstraintException if an option refuses its length or its value, or it rounds to an infinity,
     *         which a {@code hex-float} read reads no more than {@code .inf}
     */
    public float parseHexFloat32(CharSequence text) {
        return parseHexFloat32(text, 0, length(text));
    }

    /**
     * As {@link #parseHexFloat32(CharSequence)}, of {@code [begin, end)} of {@code text}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public float parseHexFloat32(CharSequence text, int begin, int end) {
        NumberRefusal<Float> refusal = floatRefusal;
        int refused = grammar.refusal(Rule.HEX_FLOAT, text, begin, end);
        if (refused != NumberScanner.MATCH) {
            return grammar.refuse(refusal, text, begin, end, refused);
        }
        float value = Float.parseFloat(string(text, begin, end));
        if (overflowRefused(hexInfinity && grammar.infinity) && Float.isInfinite(value)) {
            return refusal.constraint(text, begin, end, Constraint.REFUSE_OVERFLOW, -1);
        }
        if (constraints == null) {
            return value;
        }
        Constraint broken = constraints.bounds(value);
        if (broken == null && constraints.hasStep()) {
            broken = stepOfHexFloat(text, begin, end);
        }
        return broken == null ? value : refusal.constraint(text, begin, end, broken, -1);
    }

    /**
     * The {@link BigInteger} {@code text} names, and otherwise what {@link Builder#bigIntegerRefusal} answers, which
     * by default throws.
     *
     * @throws NumberSyntaxException if it is no number of the grammar, or names no integer
     * @throws NumberConstraintException if an option refuses its length or its value
     */
    public BigInteger parseBigInteger(CharSequence text) {
        return parseBigInteger(text, 0, length(text));
    }

    /**
     * As {@link #parseBigInteger(CharSequence)}, of {@code [begin, end)} of {@code text}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public BigInteger parseBigInteger(CharSequence text, int begin, int end) {
        NumberRefusal<BigInteger> refusal = bigIntegerRefusal;
        int refused = scan(text, begin, end);
        if (refused != NumberScanner.MATCH) {
            return grammar.refuse(refusal, text, begin, end, refused);
        }
        boolean negative = NumberScanner.charAt(text, begin) == '-';
        int s = digitsBegin(text, begin);
        if (isSpecial(text, s)) {
            return refusal.syntax(text, begin, end, Reason.SPECIAL_VALUE, begin);
        }
        int radix = radix(text, s, end, grammar);
        if (radix != 10) {
            s += 2;
        }
        // Past 19 characters a decimal integer is read by BigInteger whether or not it would have fit a long.
        long m = radix == 10 && end - s > 19 ? OVERFLOW : negatedMagnitude(text, s, end, radix);
        if (m == STOPPED || m == OVERFLOW && radix == 10 && marker(text, s, end) < end) {
            BigDecimal integral = integral(text, begin, end);
            if (integral == null) {
                return refusal.syntax(text, begin, end, Reason.DECIMAL, marker(text, s, end));
            }
            if (size != null && !size.holdsIntegral(integral)) {
                return refusal.size(text, begin, end, size.size);
            }
            if (digits(integral) > grammar.maxLength) {
                return grammar.refuse(refusal, text, begin, end, NumberGrammar.TOO_MANY_DIGITS);
            }
            Constraint broken = constraints == null ? null : constraints.judge(integral);
            return broken == null ? integral.toBigInteger() : refusal.constraint(text, begin, end, broken, -1);
        }
        if (m == OVERFLOW || !negative && m == Long.MIN_VALUE) {
            BigInteger value = radix == 10 ? new BigInteger(string(text, begin, end))
                    : signed(text, s, end, radix, negative);
            if (size != null && !size.holds(value)) {
                return refusal.size(text, begin, end, size.size);
            }
            Constraint broken = constraints == null ? null : constraints.judge(new BigDecimal(value));
            return broken == null ? value : refusal.constraint(text, begin, end, broken, -1);
        }
        long value = negative ? m : -m;
        if (size != null && !size.holds(value)) {
            return refusal.size(text, begin, end, size.size);
        }
        Constraint broken = constraints == null ? null : constraints.judge(value);
        return broken == null ? BigInteger.valueOf(value) : refusal.constraint(text, begin, end, broken, -1);
    }

    /**
     * The {@link BigDecimal} {@code text} names, its scale as written, but that a zero's is from 0 to 6,176, and an
     * integer's, of any radix, is 0; and otherwise what {@link Builder#bigDecimalRefusal} answers, which by default
     * throws.
     *
     * @throws NumberSyntaxException if it is no number of the grammar, or a special value
     * @throws NumberConstraintException if an option refuses its length or its value
     * @throws NumberLimitException if the value's exponent is outside decimal128's, -6,176 to 6,144
     */
    public BigDecimal parseBigDecimal(CharSequence text) {
        return parseBigDecimal(text, 0, length(text));
    }

    /**
     * As {@link #parseBigDecimal(CharSequence)}, of {@code [begin, end)} of {@code text}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public BigDecimal parseBigDecimal(CharSequence text, int begin, int end) {
        NumberRefusal<BigDecimal> refusal = bigDecimalRefusal;
        int refused = scan(text, begin, end);
        if (refused != NumberScanner.MATCH) {
            return grammar.refuse(refusal, text, begin, end, refused);
        }
        boolean negative = NumberScanner.charAt(text, begin) == '-';
        int s = digitsBegin(text, begin);
        if (isSpecial(text, s)) {
            return refusal.syntax(text, begin, end, Reason.SPECIAL_VALUE, begin);
        }
        int radix = radix(text, s, end, grammar);
        if (radix != 10) {
            s += 2;
        }
        long m = negatedMagnitude(text, s, end, radix);
        if (m <= 0 && (negative || m != Long.MIN_VALUE)) {
            long integer = negative ? m : -m;
            Constraint broken = constraints == null ? null : constraints.judge(integer);
            return broken == null ? BigDecimal.valueOf(integer) : refusal.constraint(text, begin, end, broken, -1);
        }
        BigDecimal value;
        int e = radix == 10 ? exponentAt(text, s, end) : end;
        if (radix != 10) {
            value = new BigDecimal(signed(text, s, end, radix, negative));
        } else if (e < end) {
            // Without an exponent, a text's digits put its value well within decimal128's range.
            int past = decimal128EndPast(text, s, e, end);
            if (past != 0) {
                return refusal.limit(text, begin, end, Limit.EXPONENT, past, -1);
            }
            value = decimal(text, begin, end);
        } else if (text instanceof String whole && begin == 0 && end == whole.length()
                && !separated(text, begin, end)) {
            value = new BigDecimal(whole);
        } else {
            char[] chars = new char[end - begin];
            value = new BigDecimal(chars, 0, copy(text, begin, end, chars));
        }
        Constraint broken = constraints == null ? null : constraints.judge(value);
        return broken == null ? value : refusal.constraint(text, begin, end, broken, -1);
    }

    private static int length(CharSequence text) {
        return Objects.requireNonNull(text, "text").length();
    }

    /**
     * The index the grammar's {@code number} refuses {@code [begin, end)} at, or {@link NumberGrammar#TOO_SHORT} or
     * {@link NumberGrammar#TOO_LONG}, or {@link NumberScanner#MATCH}.
     */
    private int scan(CharSequence text, int begin, int end) {
        return grammar.refusal(Rule.NUMBER, text, begin, end);
    }

    static int digitsBegin(CharSequence text, int begin) {
        char c = NumberScanner.charAt(text, begin);
        return c == '-' || c == '+' ? begin + 1 : begin;
    }

    /** A point that opens a number and no digit after it is a special value's: the text is one of the grammar's. */
    static boolean isSpecial(CharSequence text, int s) {
        return NumberScanner.charAt(text, s) == '.' && !NumberScanner.isDigit(NumberScanner.charAt(text, s + 1), 10);
    }

    static int radix(CharSequence text, int s, int end, NumberGrammar grammar) {
        int radix = grammar.radixPrefixes ? NumberScanner.radixPrefix(text, s, end) : 0;
        return radix == 0 ? 10 : radix;
    }

    /**
     * The magnitude of the digits of {@code [from, end)} in {@code radix}, separators skipped, negated, so that
     * {@code Long.MIN_VALUE}'s is held; {@link #OVERFLOW} where it is past 2<sup>63</sup>, and {@link #STOPPED} at a
     * decimal's point or exponent. {@link Long#parseLong(CharSequence, int, int, int)} is not used: it throws to
     * refuse, which a refusal that does not throw must not pay for, and reads no separator.
     */
    private static long negatedMagnitude(CharSequence text, int from, int end, int radix) {
        long limit = Long.MIN_VALUE / radix;
        long result = 0;
        for (int i = from; i < end; i++) {
            char c = NumberScanner.charAt(text, i);
            if (c == '_') {
                continue;
            }
            int digit = digit(c);
            if (digit >= radix) {
                return STOPPED;
            }
            if (result < limit) {
                return OVERFLOW;
            }
            result *= radix;
            if (result < Long.MIN_VALUE + digit) {
                return OVERFLOW;
            }
            result -= digit;
        }
        return result;
    }

    /**
     * The value of an ASCII digit of radix 16 or less, and {@link Character#MAX_RADIX} for any other character: a
     * scanned text has no other digit, and {@link Character#digit} would look each one up as a code point.
     */
    private static int digit(char c) {
        if (c >= '0' && c <= '9') {
            return c - '0';
        }
        if (c >= 'a' && c <= 'f') {
            return c - 'a' + 10;
        }
        if (c >= 'A' && c <= 'F') {
            return c - 'A' + 10;
        }
        return Character.MAX_RADIX;
    }

    /** A decimal's point, or its exponent's {@code e} where it has no point: {@code end} for an integer. */
    private static int marker(CharSequence text, int s, int end) {
        for (int i = s; i < end; i++) {
            char c = NumberScanner.charAt(text, i);
            if (c == '.' || c == 'e' || c == 'E') {
                return i;
            }
        }
        return end;
    }

    /** The digits of {@code [from, end)} in {@code radix}, negated where {@code negative}. */
    private BigInteger signed(CharSequence text, int from, int end, int radix, boolean negative) {
        BigInteger value = new BigInteger(string(text, from, end), radix);
        return negative ? value.negate() : value;
    }

    /** {@code [from, end)} into {@code into} without separators; how many characters it holds. */
    private static int copy(CharSequence text, int from, int end, char[] into) {
        int n = 0;
        for (int i = from; i < end; i++) {
            char c = NumberScanner.charAt(text, i);
            if (c != '_') {
                into[n++] = c;
            }
        }
        return n;
    }

    private boolean separated(CharSequence text, int begin, int end) {
        return separated(text, begin, end, grammar.separators);
    }

    private static boolean separated(CharSequence text, int begin, int end, boolean separators) {
        return separators && (text instanceof String s ? s.indexOf('_', begin, end) >= 0
                : indexOf(text, begin, end, '_') < end);
    }

    /**
     * {@code [begin, end)} without separators, as the {@code String} {@link Double#parseDouble} and
     * {@link BigInteger#BigInteger(String)} take, copied only where it must be.
     */
    private String string(CharSequence text, int begin, int end) {
        return string(text, begin, end, grammar.separators);
    }

    /** As {@link #string(CharSequence, int, int)}, under a grammar whose separators switch is {@code separators}. */
    static String string(CharSequence text, int begin, int end, boolean separators) {
        if (!separated(text, begin, end, separators)) {
            if (text instanceof String s) {
                return begin == 0 && end == s.length() ? s : s.substring(begin, end);
            }
            return text.subSequence(begin, end).toString();
        }
        char[] chars = new char[end - begin];
        return new String(chars, 0, copy(text, begin, end, chars));
    }

    private static int indexOf(CharSequence text, int from, int end, char c) {
        for (int i = from; i < end; i++) {
            if (NumberScanner.charAt(text, i) == c) {
                return i;
            }
        }
        return end;
    }

    /**
     * The integer the decimal {@code [begin, end)} names, with no zero at its end but in its scale, or null where
     * integral decimals are not allowed or its value has a fraction. Nothing its exponent adds is written out.
     */
    private BigDecimal integral(CharSequence text, int begin, int end) {
        BigDecimal value = integralDecimals ? exact(text, begin, end).stripTrailingZeros() : null;
        return value == null || value.scale() > 0 ? null : value;
    }

    /** How many decimal digits an integer has, written out: those its scale adds among them. */
    private static int digits(BigDecimal integral) {
        return integral.precision() - integral.scale();
    }

    /** The exact value of a finite {@code number}, whose digits or radix prefix begin at {@code s}. */
    private BigDecimal exact(CharSequence text, int begin, int end, int s, int radix, boolean negative) {
        return radix == 10 ? exact(text, begin, end) : new BigDecimal(signed(text, s + 2, end, radix, negative));
    }

    /** {@link Constraint#MULTIPLE_OF} where the exact value of the {@code hex-float} {@code [begin, end)} is no multiple. */
    private Constraint stepOfHexFloat(CharSequence text, int begin, int end) {
        char[] digits = new char[end - begin];
        int n = 0;
        int fraction = 0;
        boolean point = false;
        int i = digitsBegin(text, begin) + 2;
        for (char c; (c = NumberScanner.charAt(text, i)) != 'p' && c != 'P'; i++) {
            if (c == '.') {
                point = true;
            } else if (c != '_') {
                digits[n++] = c;
                fraction += point ? 1 : 0;
            }
        }
        BigInteger value = new BigInteger(new String(digits, 0, n), 16);
        return constraints.step(NumberScanner.charAt(text, begin) == '-' ? value.negate() : value,
                exponent(text, i, end) - 4 * fraction);
    }

    /** The decimal {@code [begin, end)}, whatever its exponent: one past {@link #exponent}'s is read as that. */
    private static BigDecimal exact(CharSequence text, int begin, int end) {
        int e = exponentAt(text, begin, end);
        char[] digits = new char[e - begin];
        return new BigDecimal(digits, 0, copy(text, begin, e, digits)).scaleByPowerOfTen(exponent(text, e, end));
    }

    /**
     * As {@link #exact}, but a zero keeps no power of ten above 0, which adds a digit to no number, and none below
     * {@link #LEAST_EXPONENT}, as decimal128 holds a zero, so that no zero's scale is one {@link #exponent} has cut.
     */
    static BigDecimal decimal(CharSequence text, int begin, int end) {
        BigDecimal value = exact(text, begin, end);
        if (value.signum() != 0) {
            return value;
        }
        return value.scale() < 0 ? BigDecimal.ZERO
                : value.scale() > -LEAST_EXPONENT ? BigDecimal.valueOf(0, -LEAST_EXPONENT) : value;
    }

    /** Where the exponent of the decimal {@code [from, end)} begins, at its {@code e}: {@code end} where it has none. */
    static int exponentAt(CharSequence text, int from, int end) {
        int e = from;
        while (e < end && NumberScanner.charAt(text, e) != 'e' && NumberScanner.charAt(text, e) != 'E') {
            e++;
        }
        return e;
    }

    /**
     * Of {@link #LEAST_EXPONENT} and {@link #GREATEST_EXPONENT}, the one the power of ten of the leading digit of the
     * decimal {@code [from, end)}, whose exponent begins at {@code e}, is past; 0 where it is a zero or within both. It
     * is judged from the text, before a value is made: past the exponents {@link #exponent} answers exactly, the power
     * is past either.
     */
    static int decimal128EndPast(CharSequence text, int from, int e, int end) {
        int integerDigits = 0;
        int fractionZeros = 0;
        boolean point = false;
        boolean nonZero = false;
        for (int i = from; i < e; i++) {
            char c = NumberScanner.charAt(text, i);
            if (c == '.') {
                if (nonZero) {
                    break;
                }
                point = true;
            } else if (c >= '0' && c <= '9') {
                nonZero |= c != '0';
                if (point) {
                    if (nonZero) {
                        break;
                    }
                    fractionZeros++;
                } else if (nonZero) {
                    integerDigits++;
                }
            }
        }
        if (!nonZero) {
            return 0;
        }
        long leading = (integerDigits > 0 ? integerDigits - 1L : -1L - fractionZeros) + exponent(text, e, end);
        return leading < LEAST_EXPONENT ? LEAST_EXPONENT : leading > GREATEST_EXPONENT ? GREATEST_EXPONENT : 0;
    }

    /**
     * The exponent of {@code [e, end)}, from its {@code e} or {@code p}, or 0 where {@code e == end}: exact to 10^8,
     * and past it held to a magnitude past every verdict it changes, since no text and no bound has digits to bring it
     * back.
     */
    private static int exponent(CharSequence text, int e, int end) {
        if (e == end) {
            return 0;
        }
        int i = e + 1;
        boolean negative = NumberScanner.charAt(text, i) == '-';
        if (negative || NumberScanner.charAt(text, i) == '+') {
            i++;
        }
        int value = 0;
        for (; i < end; i++) {
            char c = NumberScanner.charAt(text, i);
            if (c != '_' && value < 100_000_000) {
                value = value * 10 + (c - '0');
            }
        }
        return negative ? -value : value;
    }

    /**
     * The options of a {@link NumberParser}, each off or unset until given, and its refusals, each
     * {@link NumberRefusal#throwing()} until given; an option or a refusal given twice is the second.
     */
    static final class Builder {

        private final NumberGrammar grammar;
        private boolean integralDecimals;
        private boolean overflowRefused;
        private boolean hexInfinity;
        private FloatFormat.Width floatWidth;
        private BigDecimal min;
        private BigDecimal exclusiveMin;
        private BigDecimal max;
        private BigDecimal exclusiveMax;
        private BigDecimal multipleOf;
        private IntegerSize size;
        private NumberRefusal<Long> longRefusal = NumberRefusal.throwing();
        private NumberRefusal<Double> doubleRefusal = NumberRefusal.throwing();
        private NumberRefusal<Float> floatRefusal = NumberRefusal.throwing();
        private NumberRefusal<BigInteger> bigIntegerRefusal = NumberRefusal.throwing();
        private NumberRefusal<BigDecimal> bigDecimalRefusal = NumberRefusal.throwing();

        private Builder(NumberGrammar grammar) {
            this.grammar = grammar;
        }

        /**
         * Whether a {@code long} or {@link BigInteger} read takes a decimal whose value is an integer, {@code 1.0}
         * or {@code 1e3}, refusing {@code 1.5} still. Off, every decimal is refused as an integer, whatever its value.
         * The integer a {@code BigInteger} read answers has no more digits than the grammar's
         * {@link NumberGrammar.Builder#maxLength maxLength}.
         */
        public Builder allowIntegralDecimals(boolean allow) {
            integralDecimals = allow;
            return this;
        }

        /**
         * Whether a read to a {@code double} or a {@code float} refuses a finite value that rounds to an infinity, with
         * {@link NumberConstraintException.Constraint#REFUSE_OVERFLOW}, where it reads an infinity. Off, {@code 1e999} is
         * read as an infinity by a grammar that reads {@code .inf}, and refused as this constraint by one that does not,
         * and by a {@code hex-float} read: a read that reads no infinity answers none. A value rounds to one from the
         * point halfway between the greatest finite one and the next power of two. One that rounds to a zero and a
         * special value are no overflow, and no other read changes. It is judged after the form and before the bounds
         * and the step, so a value past the greatest float is refused as the overflow whatever bound it meets.
         */
        public Builder refuseOverflow(boolean refuse) {
            overflowRefused = refuse;
            return this;
        }

        /**
         * Whether a {@code hex-float} read reads an infinity where the grammar reads {@code .inf}: a format whose one
         * read takes a hex float beside {@code number}, as {@link FloatFormat} does, reads one where it admits the
         * infinities. Off, as the suite's {@code hex-float}, a hex float that rounds to an infinity is refused as
         * {@link NumberConstraintException.Constraint#REFUSE_OVERFLOW}.
         */
        Builder hexInfinity(boolean read) {
            hexInfinity = read;
            return this;
        }

        /**
         * The width of the read of a float the parser is made for, which the suite's reader and the tests set; no code
         * of the library does, since a {@link FloatFormat} builds its parsers with no bounds and judges its own at its
         * own build. The bounds are then judged at {@link #build()} as the reads of a float judge them, each rounded
         * once to the width, so that a bound that rounds to an infinity, bounds that leave no value of the width, and
         * bounds and a step that leave no multiple whose value of the width is between them make no parser, and two
         * bounds are ordered as they round. Null, the default, judges them on their exact values, as an integer's and a
         * decimal's reads do.
         */
        Builder floatWidth(FloatFormat.Width width) {
            floatWidth = width;
            return this;
        }

        /** The least value admitted. */
        public Builder min(BigDecimal min) {
            this.min = Objects.requireNonNull(min, "min");
            return this;
        }

        /** The value every value admitted is greater than. */
        public Builder exclusiveMin(BigDecimal exclusiveMin) {
            this.exclusiveMin = Objects.requireNonNull(exclusiveMin, "exclusiveMin");
            return this;
        }

        /** The greatest value admitted. */
        public Builder max(BigDecimal max) {
            this.max = Objects.requireNonNull(max, "max");
            return this;
        }

        /** The value every value admitted is less than. */
        public Builder exclusiveMax(BigDecimal exclusiveMax) {
            this.exclusiveMax = Objects.requireNonNull(exclusiveMax, "exclusiveMax");
            return this;
        }

        /** Admits only a value that is an integer multiple of {@code multipleOf}: {@code 0.01} for a price. */
        public Builder multipleOf(BigDecimal multipleOf) {
            this.multipleOf = Objects.requireNonNull(multipleOf, "multipleOf");
            return this;
        }

        /**
         * The size an integer read holds its value to, {@link Constraint#SIZE} where it is outside it: judged after
         * the form, {@code SPECIAL_VALUE} and {@code DECIMAL}, and before a {@code BigInteger} read's digits,
         * {@link Limit#RANGE}, the bounds and the step. A {@code double}, {@code float} or {@code BigDecimal} read
         * takes it and reads as with none.
         */
        public Builder size(IntegerSize size) {
            this.size = Objects.requireNonNull(size, "size");
            return this;
        }

        /**
         * What {@link NumberParser#parseLong} answers, whole or ranged, in place of a {@code long} it refuses. The read
         * unboxes what it returns.
         */
        public Builder longRefusal(NumberRefusal<Long> refusal) {
            longRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /**
         * What {@link NumberParser#parseDouble} and {@link NumberParser#parseHexFloat} answer, whole or ranged, in
         * place of a {@code double} they refuse. The read unboxes what it returns.
         */
        public Builder doubleRefusal(NumberRefusal<Double> refusal) {
            doubleRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /**
         * What {@link NumberParser#parseBinary32} and {@link NumberParser#parseHexFloat32} answer, whole or ranged, in
         * place of a {@code float} they refuse. The read unboxes what it returns.
         */
        public Builder floatRefusal(NumberRefusal<Float> refusal) {
            floatRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /** What {@link NumberParser#parseBigInteger} answers, whole or ranged, in place of an integer it refuses. */
        public Builder bigIntegerRefusal(NumberRefusal<BigInteger> refusal) {
            bigIntegerRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /** What {@link NumberParser#parseBigDecimal} answers, whole or ranged, in place of a decimal it refuses. */
        public Builder bigDecimalRefusal(NumberRefusal<BigDecimal> refusal) {
            bigDecimalRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /**
         * The parser of these options and refusals.
         *
         * @throws IllegalArgumentException naming the options, where one has more than
         *         {@value NumberConstraints#MOST_DIGITS} digits, or an exponent, its {@link BigDecimal#scale() scale}
         *         negated, outside -{@value NumberConstraints#MOST_EXPONENT} to
         *         {@value NumberConstraints#MOST_EXPONENT}; where {@code min} and {@code exclusiveMin} are both
         *         set, or {@code max} and {@code exclusiveMax}; where {@code multipleOf} is not greater than zero; or
         *         where the options admit no value: the lower bound greater than the upper, the two one value and
         *         either exclusive, or no multiple of {@code multipleOf} between them, or, with a
         *         {@link #floatWidth}, as the bounds round to it: a bound rounds to an infinity, or the rounded bounds
         *         leave no value of the width, or no multiple of {@code multipleOf} whose value of the width is between
         *         them; where the size's bits are 0 or below, or above 3,401; or where a bound lies outside the size's
         *         range, or the bounds and the size leave no value, or no multiple of {@code multipleOf}, between them
         */
        public NumberParser build() {
            NumberConstraints constraints = NumberConstraints.of(min, exclusiveMin, max, exclusiveMax, multipleOf,
                    floatWidth);
            SizeRange range = size == null ? null : SizeRange.of(size);
            if (range != null) {
                range.requireCoherent(min, exclusiveMin, max, exclusiveMax, multipleOf, floatWidth);
            }
            return new NumberParser(this, constraints, range);
        }
    }
}
