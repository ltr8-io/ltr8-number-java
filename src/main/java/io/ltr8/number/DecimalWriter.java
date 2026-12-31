package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * A writer of an exact decimal as plain text to a number of places, made from options by {@link #builder()}: the
 * suite's {@code decimal-text}. The text is an optional {@code -}, the integer digits with no leading zero, {@code 0}
 * where there are none, and then, where there is a fraction digit to write, a {@code .} and the fraction. It is never
 * written with an exponent. It is the number that is written and not its scale: trailing zeros are dropped down to
 * {@code minFractionDigits}, so {@code 1.50} is written {@code 1.5}. A zero, and any value that rounds to one, has no
 * sign. The text is a {@code number} of RFC 8259 that {@link NumberGrammar#JSON} reads back to the number written,
 * once rounded, under a {@code maxLength} that admits it.
 *
 * <p>RFC 9651's Decimal is written by {@code maxFractionDigits} 3, {@code minFractionDigits} 1,
 * {@link DecimalRounding#HALF_EVEN} and {@code maxIntegerDigits} 12: {@code 1E+3} is {@code 1000.0}, {@code 2.0005} is
 * {@code 2.0} and {@code 9.9995} is {@code 10.0}.
 *
 * <p><b>No float.</b> The writer takes a {@link BigDecimal} and never a binary float. A caller with a {@code double}
 * converts it through its shortest text, {@link BigDecimal#valueOf(double)}. The exact conversion,
 * {@code new BigDecimal(double)}, gives the binary value, and rounds another number: {@code 0.0025} is {@code 0.002} by
 * its shortest text and {@code 0.003} by its binary value.
 *
 * <p>Immutable, and safe to share between threads.
 */
public final class DecimalWriter {

    /** The greatest figure of each option. */
    private static final int GREATEST = 1_024;

    private final int maxFractionDigits;
    private final int minFractionDigits;
    private final RoundingMode rounding;
    private final int maxIntegerDigits;

    private DecimalWriter(Builder builder) {
        this.maxFractionDigits = builder.maxFractionDigits == null ? -1 : builder.maxFractionDigits;
        this.minFractionDigits = builder.minFractionDigits;
        this.rounding = switch (builder.rounding) {
            case HALF_EVEN -> RoundingMode.HALF_EVEN;
            case HALF_AWAY_FROM_ZERO -> RoundingMode.HALF_UP;
        };
        this.maxIntegerDigits = builder.maxIntegerDigits == null ? -1 : builder.maxIntegerDigits;
    }

    /** A builder with no option set: no rounding, no fraction digit written that the value lacks, and no bound. */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * {@code value} as plain text: rounded to {@code maxFractionDigits} places where it has more, by the writer's
     * rounding, and then written with at least {@code minFractionDigits} places.
     *
     * <p>A write takes time and memory in proportion to the value's own digits and to the text written, whatever its
     * scale. A value below half a unit of the last place kept is rounded to zero from its precision alone, and one of
     * exactly as many digits as places dropped by one comparison, with no division by a power of ten. The value is
     * judged by its digits before the point once rounded, which are counted from its precision and its scale before
     * any digit is written, so {@code 1E+6144} is refused under a {@code maxIntegerDigits} of 12 without its 6,145
     * digits written out. With no {@code maxIntegerDigits}, nothing bounds the text of a value of a vast positive
     * exponent, which is written out digit by digit; nor, with no {@code maxFractionDigits}, that of a vast negative
     * one. Such a text is as long as the value's scale asks: a value of a scale near {@code Integer.MIN_VALUE} or
     * {@code Integer.MAX_VALUE} asks for two billion characters, and the write throws an {@code OutOfMemoryError}.
     *
     * @throws NumberConstraintException naming {@link Constraint#MAX_INTEGER_DIGITS}, whose {@code bound()} is the
     *         writer's {@code maxIntegerDigits}, where the value once rounded has more digits than that before its
     *         point; it holds nothing of the value
     * @throws NullPointerException if {@code value} is null
     */
    public String write(BigDecimal value) {
        BigDecimal v = Objects.requireNonNull(value, "value");
        if (v.signum() == 0) {
            return zero();
        }
        if (maxFractionDigits >= 0 && v.scale() > maxFractionDigits) {
            v = round(v);
            if (v.signum() == 0) {
                return zero();
            }
        }
        if (maxIntegerDigits >= 0 && (long) v.precision() - v.scale() > maxIntegerDigits) {
            throw new NumberConstraintException(Constraint.MAX_INTEGER_DIGITS, maxIntegerDigits);
        }
        return plain(v);
    }

    /** Zero, and any value that rounds to it: {@code 0}, its point and {@code minFractionDigits} zeros, no sign. */
    private String zero() {
        return minFractionDigits == 0 ? "0" : "0." + "0".repeat(minFractionDigits);
    }

    /**
     * {@code v}, nonzero and of more places than {@code maxFractionDigits}, rounded to that many. With {@code k} the
     * places dropped and {@code p} the value's precision, a value of {@code k > p} is less than a tenth of a unit of
     * the last place kept, and rounds to zero; one of {@code k == p} is below one unit, and is compared with half of
     * it, {@code 5} and {@code p - 1} zeros; and one of {@code k < p} is divided by {@code 10^k}, a divisor of fewer
     * digits than the value's own.
     */
    private BigDecimal round(BigDecimal v) {
        long dropped = (long) v.scale() - maxFractionDigits;
        int precision = v.precision();
        if (dropped > precision) {
            return BigDecimal.ZERO;
        }
        if (dropped == precision) {
            BigInteger magnitude = v.unscaledValue().abs();
            int half = magnitude.compareTo(BigInteger.TEN.pow(precision - 1).multiply(BigInteger.valueOf(5)));
            boolean up = half > 0 || half == 0 && rounding == RoundingMode.HALF_UP;
            return up ? BigDecimal.valueOf(v.signum(), maxFractionDigits) : BigDecimal.ZERO;
        }
        return v.setScale(maxFractionDigits, rounding);
    }

    /**
     * {@code v}, nonzero, as plain text: its digits from {@code unscaledValue()}, the point placed by its scale, the
     * fraction's trailing zeros dropped down to {@code minFractionDigits} and zeros added up to it. The zeros are
     * counted on the characters, since the JDK's {@code stripTrailingZeros} takes a division for each on JDK 21.
     */
    private String plain(BigDecimal v) {
        String digits = v.unscaledValue().abs().toString();
        int n = digits.length();
        long scale = v.scale();
        StringBuilder text = new StringBuilder();
        if (v.signum() < 0) {
            text.append('-');
        }
        if (scale <= 0) {
            text.append(digits);
            appendZeros(text, -scale);
            if (minFractionDigits > 0) {
                text.append('.');
                appendZeros(text, minFractionDigits);
            }
            return text.toString();
        }
        int trailing = 0;
        while (trailing < n && trailing < scale && NumberScanner.charAt(digits, n - 1 - trailing) == '0') {
            trailing++;
        }
        long fraction = scale - trailing;
        long written = Math.max(fraction, minFractionDigits);
        if (n > scale) {
            text.append(digits, 0, (int) (n - scale));
        } else {
            text.append('0');
        }
        if (written > 0) {
            text.append('.');
            if (n < scale) {
                appendZeros(text, scale - n);
                text.append(digits, 0, n - trailing);
            } else {
                text.append(digits, (int) (n - scale), n - trailing);
            }
            appendZeros(text, written - fraction);
        }
        return text.toString();
    }

    /** {@code zeros} zeros, in pieces, so that a count past an {@code int} is no {@code int} of its own. */
    private static void appendZeros(StringBuilder text, long zeros) {
        for (long left = zeros; left > 0; left -= 1 << 20) {
            text.repeat('0', (int) Math.min(left, 1 << 20));
        }
    }

    /**
     * The options of a {@link DecimalWriter}, each unset until given but the rounding, which is
     * {@link DecimalRounding#HALF_EVEN}. An option given twice is the second. A writer with no
     * {@code maxIntegerDigits} or no {@code maxFractionDigits} writes a text as long as a value's scale asks, and a
     * value of a scale near {@code Integer.MIN_VALUE} or {@code Integer.MAX_VALUE} exhausts memory.
     */
    public static final class Builder {

        private Integer maxFractionDigits;
        private int minFractionDigits;
        private DecimalRounding rounding = DecimalRounding.HALF_EVEN;
        private Integer maxIntegerDigits;

        private Builder() {
        }

        /**
         * The most places written: a value of more is rounded to this many by {@link #rounding}. 0 to 1,024, where 0
         * rounds to an integer, and unset until given, when no value is rounded.
         */
        public Builder maxFractionDigits(int digits) {
            maxFractionDigits = digits;
            return this;
        }

        /**
         * The fewest places written, with zeros where the value has fewer: under 1, {@code 1} is {@code 1.0} and zero
         * {@code 0.0}. 0 to {@code maxFractionDigits}, or to 1,024 where that is unset, and 0 until given.
         */
        public Builder minFractionDigits(int digits) {
            minFractionDigits = digits;
            return this;
        }

        /** The rule at a tie, {@link DecimalRounding#HALF_EVEN} until given. */
        public Builder rounding(DecimalRounding rounding) {
            this.rounding = Objects.requireNonNull(rounding, "rounding");
            return this;
        }

        /**
         * The most digits before the point of a value once rounded, a value of more being refused: under 12,
         * {@code 999999999999.9996} rounds to {@code 1000000000000.000} and is refused. 1 to 1,024, and unset until
         * given, when none is refused. Zero has none before its point.
         */
        public Builder maxIntegerDigits(int digits) {
            maxIntegerDigits = digits;
            return this;
        }

        /**
         * The writer of these options.
         *
         * @throws IllegalArgumentException naming the options, where {@code maxFractionDigits} is outside 0 to 1,024,
         *         {@code minFractionDigits} is below 0 or above {@code maxFractionDigits}, or above 1,024 where that is
         *         unset, or {@code maxIntegerDigits} is outside 1 to 1,024
         */
        public DecimalWriter build() {
            if (maxFractionDigits != null && (maxFractionDigits < 0 || maxFractionDigits > GREATEST)) {
                throw new IllegalArgumentException("maxFractionDigits is " + maxFractionDigits + ", and it is 0 to "
                        + GREATEST);
            }
            int most = maxFractionDigits == null ? GREATEST : maxFractionDigits;
            if (minFractionDigits < 0 || minFractionDigits > most) {
                throw new IllegalArgumentException("minFractionDigits is " + minFractionDigits + ", and it is 0 to "
                        + (maxFractionDigits == null ? GREATEST + "" : "maxFractionDigits, " + maxFractionDigits));
            }
            if (maxIntegerDigits != null && (maxIntegerDigits < 1 || maxIntegerDigits > GREATEST)) {
                throw new IllegalArgumentException("maxIntegerDigits is " + maxIntegerDigits + ", and it is 1 to "
                        + GREATEST);
            }
            return new DecimalWriter(this);
        }
    }
}
