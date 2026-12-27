package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;

/**
 * A {@link NumberParser}'s bounds and {@code multipleOf}, which judge the exact value a text names whatever the read's
 * target, so that the reads of one text agree on every verdict. Prepared once, so that a {@code long} judges in
 * {@code long} arithmetic and a {@code double} or a {@code float} in comparisons of its own type, falling back to the
 * text's exact value only where those cannot tell.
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

    /** Each bound rounded to the nearest {@code double} and {@code float}, as a read to either rounds its text. */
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
        if (lower != null && upper != null) {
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

    private static void requireWithinSize(String option, BigDecimal value) {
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

    /**
     * Whether the verdict on a text of a finite number, whose nearest {@code double} is {@code value}, needs its exact
     * value: {@code multipleOf} is set, which no {@code double} comparison answers, or {@code value} is a bound's own
     * nearest {@code double}, which a text on either side of the bound rounds to. That may be an infinity, of a text and
     * a bound that are both past the largest {@code double}.
     */
    boolean settlesExactly(double value) {
        return settlesExactly(value, lowerDouble, upperDouble);
    }

    /** {@link #settlesExactly(double)} of the text's nearest {@code float}. */
    boolean settlesExactly(float value) {
        return settlesExactly(value, lowerFloat, upperFloat);
    }

    private boolean settlesExactly(double value, double nearestLower, double nearestUpper) {
        return step != null || lower != null && value == nearestLower || upper != null && value == nearestUpper;
    }

    /**
     * The first constraint a special value breaks, or a number of this nearest {@code double} that does not
     * {@link #settlesExactly(double) settle exactly}, or null. Rounding to the nearest {@code double} keeps order, so a
     * text whose {@code double} lies to one side of a bound's own lies to that side of the bound. A NaN is never
     * judged: a read refuses it under a bound before it is compared. An infinity lies beyond every bound on its side
     * and within every other, which is asked of the infinity itself: a bound past the largest {@code double} rounds to
     * one, and the two compare equal. Neither is a multiple.
     */
    Constraint judge(double value) {
        return judge(value, lowerDouble, upperDouble);
    }

    /** {@link #judge(double)} of a special value or the text's nearest {@code float}. */
    Constraint judge(float value) {
        return judge(value, lowerFloat, upperFloat);
    }

    private Constraint judge(double value, double nearestLower, double nearestUpper) {
        if (lower != null && !(value > nearestLower || value == Double.POSITIVE_INFINITY)) {
            return lowerConstraint;
        }
        if (upper != null && !(value < nearestUpper || value == Double.NEGATIVE_INFINITY)) {
            return upperConstraint;
        }
        return step != null ? Constraint.MULTIPLE_OF : null;
    }

    /**
     * The first constraint {@code digits * 2^exponent} breaks, or null. No power of two is multiplied out past what the
     * options' own size settles, so an exponent costs nothing: a value nearer zero than every option but zero is answered
     * as another is, and so is one greater than them all, which keeps twos enough for the step to divide.
     */
    Constraint judge(BigInteger digits, int exponent) {
        // Not at 2^-bits itself, which a negative power of two has the bit length of: -1 has none.
        if (digits.bitLength() + exponent < -bits(leastPlaces)) {
            return judge(BigDecimal.valueOf(digits.signum(), leastPlaces + 1));
        }
        if (exponent < 0) {
            return judge(new BigDecimal(digits.multiply(BigInteger.valueOf(5).pow(-exponent)), -exponent));
        }
        // A step of decimal places may have more twos than its value has bits: 2^100 * 10^-30 is 1.26.
        int twos = Math.max(topBits, step == null ? 0 : step.bitLength());
        return judge(new BigDecimal(digits.shiftLeft(Math.min(exponent, twos))));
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
