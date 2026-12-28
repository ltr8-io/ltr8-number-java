package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;

/**
 * A {@link NumberParser}'s bounds and {@code multipleOf}. An integer's and a decimal's bounds judge the exact value a
 * text names. A float's bounds are each rounded once to the read's width, and judge the float the text rounds to, as
 * the hub's suite has it of ltr8-io/ltr8-number#93; its step judges the text's exact value still. Prepared once, so
 * that a {@code long} judges in {@code long} arithmetic and a {@code double} or a {@code float} in comparisons of its
 * own type.
 */
final class NumberConstraints {

    /** The most digits an option has, and the greatest magnitude of its exponent. */
    static final int MOST_DIGITS = 1_024;
    static final int MOST_EXPONENT = 8_192;

    private static final BigInteger LEAST_LONG = BigInteger.valueOf(Long.MIN_VALUE);
    private static final BigInteger GREATEST_LONG = BigInteger.valueOf(Long.MAX_VALUE);

    /** Each bound null where unset, and its constraint null with it. */
    private final BigDecimal lower;
    private final Constraint lowerConstraint;
    private final BigDecimal upper;
    private final Constraint upperConstraint;

    /** {@code multipleOf} as {@code step * 10^-stepScale}, trailing zeros stripped; {@code step} null where unset. */
    private final BigInteger step;
    private final int stepScale;

    /** The least and greatest {@code long} the bounds admit, each flag set where the bound admits none. */
    private final long leastLong;
    private final boolean lowerAboveLongs;
    private final long greatestLong;
    private final boolean upperBelowLongs;
    /** The integer whose multiples are the integer multiples of {@code multipleOf}, or 0 where no {@code long} holds it. */
    private final long longStep;

    /** Each bound rounded once to the nearest {@code double} and {@code float}, as a read to either rounds its text. */
    private final double lowerDouble;
    private final double upperDouble;
    private final float lowerFloat;
    private final float upperFloat;

    /** Every option but a zero is 10^-{@code leastPlaces} or more in magnitude, and every one is below 2^{@code topBits}. */
    private final int leastPlaces;
    private final int topBits;

    private NumberConstraints(BigDecimal lower, boolean lowerExclusive, BigDecimal upper, boolean upperExclusive,
            BigDecimal multipleOf) {
        this.lower = lower;
        this.lowerConstraint = lower == null ? null : lowerExclusive ? Constraint.EXCLUSIVE_MIN : Constraint.MIN;
        this.upper = upper;
        this.upperConstraint = upper == null ? null : upperExclusive ? Constraint.EXCLUSIVE_MAX : Constraint.MAX;
        BigInteger least = lower == null ? LEAST_LONG
                : lowerExclusive ? floor(lower).add(BigInteger.ONE) : floor(lower.negate()).negate();
        BigInteger greatest = upper == null ? GREATEST_LONG
                : upperExclusive ? floor(upper.negate()).negate().subtract(BigInteger.ONE) : floor(upper);
        this.lowerAboveLongs = least.compareTo(GREATEST_LONG) > 0;
        this.leastLong = least.max(LEAST_LONG).min(GREATEST_LONG).longValue();
        this.upperBelowLongs = greatest.compareTo(LEAST_LONG) < 0;
        this.greatestLong = greatest.max(LEAST_LONG).min(GREATEST_LONG).longValue();
        this.lowerDouble = lower == null ? Double.NEGATIVE_INFINITY : lower.doubleValue();
        this.upperDouble = upper == null ? Double.POSITIVE_INFINITY : upper.doubleValue();
        this.lowerFloat = lower == null ? Float.NEGATIVE_INFINITY : lower.floatValue();
        this.upperFloat = upper == null ? Float.POSITIVE_INFINITY : upper.floatValue();
        this.leastPlaces = Math.max(places(lower), Math.max(places(upper), places(multipleOf)));
        this.topBits = bits(Math.max(integerDigits(lower), Math.max(integerDigits(upper), integerDigits(multipleOf))));
        if (multipleOf == null) {
            this.step = null;
            this.stepScale = 0;
            this.longStep = 0;
            return;
        }
        BigDecimal stripped = multipleOf.stripTrailingZeros();
        this.step = stripped.unscaledValue();
        this.stepScale = stripped.scale();
        // v * 10^stepScale supplies what it shares with step, and v holds the rest
        BigInteger integerStep = stepScale > 0 ? step.divide(step.gcd(BigInteger.TEN.pow(stepScale)))
                : stripped.toBigInteger();
        this.longStep = integerStep.bitLength() < Long.SIZE ? integerStep.longValue() : 0;
    }

    /**
     * The constraints of these options, or null where none is set.
     *
     * @throws IllegalArgumentException as {@link NumberParser.Builder#build()} states
     */
    static NumberConstraints of(BigDecimal min, BigDecimal exclusiveMin, BigDecimal max, BigDecimal exclusiveMax,
            BigDecimal multipleOf) {
        return of(min, exclusiveMin, max, exclusiveMax, multipleOf, null);
    }

    /**
     * The constraints of these options, or null where none is set, whose coherence is judged on the exact bounds where
     * {@code width} is null, and on the bounds rounded to {@code width} where it is given ({@link #requireCoherent}).
     *
     * @throws IllegalArgumentException as {@link NumberParser.Builder#build()} states
     */
    static NumberConstraints of(BigDecimal min, BigDecimal exclusiveMin, BigDecimal max, BigDecimal exclusiveMax,
            BigDecimal multipleOf, FloatFormat.Width width) {
        requireWithinSize("min", min);
        requireWithinSize("exclusiveMin", exclusiveMin);
        requireWithinSize("max", max);
        requireWithinSize("exclusiveMax", exclusiveMax);
        requireWithinSize("multipleOf", multipleOf);
        if (min != null && exclusiveMin != null) {
            throw new IllegalArgumentException("min " + min + " and exclusiveMin " + exclusiveMin
                    + " are both set, and a lower bound is one or the other");
        }
        if (max != null && exclusiveMax != null) {
            throw new IllegalArgumentException("max " + max + " and exclusiveMax " + exclusiveMax
                    + " are both set, and an upper bound is one or the other");
        }
        if (multipleOf != null && multipleOf.signum() <= 0) {
            throw new IllegalArgumentException("multipleOf " + multipleOf + " is not greater than zero, and a step "
                    + "is");
        }
        BigDecimal lower = min != null ? min : exclusiveMin;
        BigDecimal upper = max != null ? max : exclusiveMax;
        if (width != null) {
            requireCoherent(width, lower, exclusiveMin != null, upper, exclusiveMax != null, multipleOf);
        } else if (lower != null && upper != null) {
            String bounds = (min != null ? "min " : "exclusiveMin ") + lower + (max != null ? " and max "
                    : " and exclusiveMax ") + upper;
            int sign = lower.compareTo(upper);
            if (sign > 0) {
                throw new IllegalArgumentException(bounds + " leave nothing between them: the lower is greater "
                        + "than the upper");
            }
            if (sign == 0 && (exclusiveMin != null || exclusiveMax != null)) {
                throw new IllegalArgumentException(bounds + " leave nothing between them: they are one value, "
                        + "which an exclusive bound excludes");
            }
            if (multipleOf != null) {
                BigInteger first = exclusiveMin != null ? quotientFloor(lower, multipleOf).add(BigInteger.ONE)
                        : quotientFloor(lower.negate(), multipleOf).negate();
                BigInteger last = exclusiveMax != null
                        ? quotientFloor(upper.negate(), multipleOf).negate().subtract(BigInteger.ONE)
                        : quotientFloor(upper, multipleOf);
                if (first.compareTo(last) > 0) {
                    throw new IllegalArgumentException(bounds + " leave no multiple of multipleOf " + multipleOf
                            + " between them");
                }
            }
        }
        if (lower == null && upper == null && multipleOf == null) {
            return null;
        }
        return new NumberConstraints(lower, exclusiveMin != null, upper, exclusiveMax != null, multipleOf);
    }

    /**
     * Refuses the bounds of a read of a float of {@code width} that leave it no value, judged on each bound rounded once
     * to the width: a bound that rounds to an infinity; two bounds that leave no value of the width between them, an
     * infinity being one where a bound is exclusive of the greatest finite value; and two bounds and a step where no
     * multiple of the step lies among the exact values that round to a value between them. So two bounds are ordered
     * as they round: a {@code min} of {@code 1.00000000000000000002} and a {@code max} of
     * {@code 1.00000000000000000001}, both 1 to binary64, admit 1. A step with one bound is not judged so.
     */
    private static void requireCoherent(FloatFormat.Width width, BigDecimal lower, boolean lowerExclusive,
            BigDecimal upper, boolean upperExclusive, BigDecimal multipleOf) {
        boolean b32 = width == FloatFormat.Width.BINARY32;
        String type = b32 ? "binary32" : "binary64";
        double least = Double.NEGATIVE_INFINITY;
        double greatest = Double.POSITIVE_INFINITY;
        if (lower != null) {
            double rounded = rounded(lower, b32, type);
            least = lowerExclusive ? next(rounded, true, b32) : rounded;
        }
        if (upper != null) {
            double rounded = rounded(upper, b32, type);
            greatest = upperExclusive ? next(rounded, false, b32) : rounded;
        }
        if (lower == null || upper == null) {
            return;
        }
        if (least > greatest) {
            throw new IllegalArgumentException("the bounds leave no value of " + type + " between them, once rounded "
                    + "to it");
        }
        if (multipleOf == null) {
            return;
        }
        // The exact values that round to a value of [least, greatest] lie from halfway below least to halfway above
        // greatest, an end held where a value at it rounds into the range: where its value's last bit is even.
        BigDecimal low = halfway(least, next(least, false, b32), b32);
        BigDecimal high = halfway(greatest, next(greatest, true, b32), b32);
        BigInteger first = even(least, b32) ? quotientFloor(low.negate(), multipleOf).negate()
                : quotientFloor(low, multipleOf).add(BigInteger.ONE);
        BigInteger last = even(greatest, b32) ? quotientFloor(high, multipleOf)
                : quotientFloor(high.negate(), multipleOf).negate().subtract(BigInteger.ONE);
        if (first.compareTo(last) > 0) {
            throw new IllegalArgumentException("the bounds leave no multiple of multipleOf " + multipleOf + " whose "
                    + type + " is between them, once rounded to it");
        }
    }

    /** {@code bound} rounded once to the width, a binary32 widened; refused where it rounds to an infinity. */
    private static double rounded(BigDecimal bound, boolean b32, String type) {
        double value = b32 ? bound.floatValue() : bound.doubleValue();
        if (Double.isInfinite(value)) {
            throw new IllegalArgumentException("the bound " + bound + " rounds to an infinity, past the greatest "
                    + "finite " + type);
        }
        return value;
    }

    /** The next value of the width above {@code value}, or below it. */
    private static double next(double value, boolean up, boolean b32) {
        if (b32) {
            return up ? Math.nextUp((float) value) : Math.nextDown((float) value);
        }
        return up ? Math.nextUp(value) : Math.nextDown(value);
    }

    /**
     * The exact value halfway between the finite {@code value} and its neighbour {@code next}; an infinity stands for
     * the power of two past the greatest finite value, which a value past halfway to it rounds to.
     */
    private static BigDecimal halfway(double value, double next, boolean b32) {
        BigDecimal beyond = Double.isInfinite(next) ? new BigDecimal(BigInteger.TWO.pow(b32 ? 128 : 1024))
                .multiply(BigDecimal.valueOf((long) Math.signum(next))) : new BigDecimal(next);
        return new BigDecimal(value).add(beyond).divide(BigDecimal.TWO);
    }

    /** Whether the last bit of {@code value}'s significand is 0, as a tie between it and a neighbour rounds to it. */
    private static boolean even(double value, boolean b32) {
        return b32 ? (Float.floatToRawIntBits((float) value) & 1) == 0 : (Double.doubleToRawLongBits(value) & 1) == 0;
    }

    /** Refuses {@code value}, the option named {@code option}, where it is past the size of an option. */
    static void requireWithinSize(String option, BigDecimal value) {
        if (value != null && (value.precision() > MOST_DIGITS || Math.abs((long) value.scale()) > MOST_EXPONENT)) {
            throw new IllegalArgumentException(option + " has " + value.precision() + " digits and the exponent "
                    + -(long) value.scale() + ", and an option has at most " + MOST_DIGITS + " and one of -"
                    + MOST_EXPONENT + " to " + MOST_EXPONENT);
        }
    }

    private static int places(BigDecimal option) {
        return option == null ? 0 : Math.max(0, option.scale());
    }

    private static int integerDigits(BigDecimal option) {
        return option == null ? 0 : Math.max(0, option.precision() - option.scale());
    }

    /** A power of two that 10^{@code digits} is not above: 2^10 is above 10^3. */
    private static int bits(int digits) {
        return (10 * digits + 2) / 3;
    }

    /** The first constraint {@code value} breaks, or null; in {@code long} arithmetic. */
    Constraint judge(long value) {
        if (value < leastLong || lowerAboveLongs) {
            return lowerConstraint;
        }
        if (value > greatestLong || upperBelowLongs) {
            return upperConstraint;
        }
        if (step != null && (longStep != 0 ? value % longStep != 0 : !isMultiple(BigDecimal.valueOf(value)))) {
            return Constraint.MULTIPLE_OF;
        }
        return null;
    }

    /** Whether a step is set, which a float's bounds leave to the text's exact value. */
    boolean hasStep() {
        return step != null;
    }

    /**
     * The first bound a float read of a binary64, {@code value}, breaks, or null: each bound rounded once to a
     * {@code double}, and compared as IEEE 754 compares, so that two zeros are equal. A NaN is never judged: a read
     * refuses it under a bound before it is compared. An infinity breaks every bound on its side but one that rounds
     * to it, which an inclusive bound admits and an exclusive one refuses, and is within every other. The step is
     * judged apart, on the text's exact value ({@link #step}).
     */
    Constraint bounds(double value) {
        return bounds(value, lowerDouble, upperDouble);
    }

    /** {@link #bounds(double)} of a binary32, each bound rounded once to a {@code float}. */
    Constraint bounds(float value) {
        return bounds(value, lowerFloat, upperFloat);
    }

    private Constraint bounds(double value, double roundedLower, double roundedUpper) {
        if (lower != null && (lowerConstraint == Constraint.MIN ? !(value >= roundedLower) : !(value > roundedLower))) {
            return lowerConstraint;
        }
        if (upper != null && (upperConstraint == Constraint.MAX ? !(value <= roundedUpper) : !(value < roundedUpper))) {
            return upperConstraint;
        }
        return null;
    }

    /** {@link Constraint#MULTIPLE_OF} where a step is set and {@code value} is no multiple of it, or null. */
    Constraint step(BigDecimal value) {
        return step != null && !isMultiple(value) ? Constraint.MULTIPLE_OF : null;
    }

    /** {@link #step(BigDecimal)} of {@code digits * 2^exponent}, of a hex float's exact value. */
    Constraint step(BigInteger digits, int exponent) {
        return step(value(digits, exponent));
    }

    /**
     * A decimal that every option judges as it judges {@code digits * 2^exponent}, of no more digits than they need. No
     * power of two is multiplied out past what the options' own size settles, so an exponent costs nothing: a value
     * nearer zero than every option but zero is answered as another is, and so is one greater than them all, which keeps
     * twos enough for the step to divide.
     */
    private BigDecimal value(BigInteger digits, int exponent) {
        // Not at 2^-bits itself, which a negative power of two has the bit length of: -1 has none.
        if (digits.bitLength() + exponent < -bits(leastPlaces)) {
            return BigDecimal.valueOf(digits.signum(), leastPlaces + 1);
        }
        if (exponent < 0) {
            return new BigDecimal(digits.multiply(BigInteger.valueOf(5).pow(-exponent)), -exponent);
        }
        // A step of decimal places may have more twos than its value has bits: 2^100 * 10^-30 is 1.26.
        int twos = Math.max(topBits, step == null ? 0 : step.bitLength());
        return new BigDecimal(digits.shiftLeft(Math.min(exponent, twos)));
    }

    /** The first constraint {@code value} breaks, or null. */
    Constraint judge(BigDecimal value) {
        if (lower != null && broken(value.compareTo(lower), lowerConstraint)) {
            return lowerConstraint;
        }
        if (upper != null && broken(-value.compareTo(upper), upperConstraint)) {
            return upperConstraint;
        }
        return step != null && !isMultiple(value) ? Constraint.MULTIPLE_OF : null;
    }

    /** Whether a value on the {@code inside} side of a bound, by its sign, breaks it. */
    private static boolean broken(int inside, Constraint bound) {
        return bound == Constraint.EXCLUSIVE_MIN || bound == Constraint.EXCLUSIVE_MAX ? inside <= 0 : inside < 0;
    }

    /**
     * Whether {@code value} is an integer multiple of {@code multipleOf}: whether {@code step} divides
     * {@code a * 10^k}, {@code a} being {@code value}'s digits and {@code k} the two scales' difference. No power of ten
     * is multiplied out past what the verdict needs, so an exponent costs nothing.
     */
    private boolean isMultiple(BigDecimal value) {
        BigInteger a = value.unscaledValue();
        long k = (long) stepScale - value.scale();
        if (k >= 0) {
            // step has fewer twos and fewer fives than bits, so a power of ten past them changes nothing it divides
            return a.multiply(BigInteger.TEN.pow((int) Math.min(k, step.bitLength()))).remainder(step).signum() == 0;
        }
        // step * 10^-k divides zero, and no other a whose magnitude is below 10^-k
        return a.signum() == 0
                || -k < a.bitLength() && a.remainder(step.multiply(BigInteger.TEN.pow((int) -k))).signum() == 0;
    }

    /** The greatest integer not above {@code x}. */
    private static BigInteger floor(BigDecimal x) {
        return x.setScale(0, RoundingMode.FLOOR).toBigInteger();
    }

    /** The greatest integer not above {@code x / step}. */
    private static BigInteger quotientFloor(BigDecimal x, BigDecimal step) {
        BigDecimal[] qr = x.divideAndRemainder(step);
        BigInteger q = qr[0].toBigInteger();
        return qr[1].signum() < 0 ? q.subtract(BigInteger.ONE) : q;
    }
}
