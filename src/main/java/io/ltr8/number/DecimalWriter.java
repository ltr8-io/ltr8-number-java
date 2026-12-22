package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import java.math.BigDecimal;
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
     * <p>The value is judged by its digits before the point once rounded, which are counted from its precision and its
     * scale before any digit is written, so {@code 1E+6144} is refused under a {@code maxIntegerDigits} of 12 without
     * its 6,145 digits written out.
     *
     * @throws NumberConstraintException naming {@link Constraint#MAX_INTEGER_DIGITS}, whose {@code bound()} is the
     *         writer's {@code maxIntegerDigits}, where the value once rounded has more digits than that before its
     *         point; it holds nothing of the value
     * @throws NullPointerException if {@code value} is null
     */
    public String write(BigDecimal value) {
        BigDecimal v = Objects.requireNonNull(value, "value");
        if (maxFractionDigits >= 0 && v.scale() > maxFractionDigits) {
            v = v.setScale(maxFractionDigits, rounding);
        }
        if (maxIntegerDigits >= 0 && v.signum() != 0 && (long) v.precision() - v.scale() > maxIntegerDigits) {
            throw new NumberConstraintException(Constraint.MAX_INTEGER_DIGITS, maxIntegerDigits);
        }
        // Every zero strips to BigDecimal.ZERO, of scale 0, and is written with no sign.
        BigDecimal stripped = v.stripTrailingZeros();
        return stripped.setScale(Math.max(stripped.scale(), minFractionDigits)).toPlainString();
    }

    /**
     * The options of a {@link DecimalWriter}, each unset until given but the rounding, which is
     * {@link DecimalRounding#HALF_EVEN}. An option given twice is the second.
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
