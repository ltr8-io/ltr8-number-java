package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Reads a decimal's text to a {@link BigDecimal} with its scale as written, and writes one back with its scale, under
 * one set of options: from {@link #builder()}. Nothing is rounded, either way. Immutable, and as safe to share between
 * threads as the refusals it is built with; safe where it is given none.
 *
 * <p>{@link #readBigDecimal} reads RFC 8259's {@code number}, and what the builder's switches add or take away: a
 * {@code +}, a leading point, separators, leading zeros, and no exponent with {@link Builder#refuseExponent}. It reads
 * as {@link NumberParser#parseBigDecimal} does: a zero's scale is 0 to 6,176, an integer's 0, and a value whose first
 * digit's power of ten is outside decimal128's, -6,176 to 6,144, is refused as the limit
 * {@link NumberLimitException.Limit#EXPONENT}. It takes no radix prefix and no special value.
 *
 * <p>{@link #write} appends every digit of the value's unscaled value, with a point where its scale is positive and an
 * exponent where its scale is negative or its first digit's power of ten is below -6, as {@link BigDecimal#toString()}
 * has it but for a lowercase {@code e}: {@code 19.90}, {@code 1e+3}, {@code 1.23e-7}. A read gives back the scale. With
 * {@code refuseExponent} the text is plain, and a negative scale's zeros are written out: {@code 1e+3} is written
 * {@code 1000}, which reads back as the same number of scale 0. A zero is written of the scale a read gives it. A write
 * refuses where the read would refuse that text, through the format's {@link WriteRefusal}, and the sink is then as it
 * was.
 */
public final class DecimalFormat {

    private final NumberGrammar grammar;
    private final BigDecimal min;
    private final BigDecimal exclusiveMin;
    private final BigDecimal max;
    private final BigDecimal exclusiveMax;
    /** Null where no step is set. */
    private final NumberConstraints step;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;
    private final NumberParser decimals;

    private DecimalFormat(Builder builder, NumberGrammar grammar, NumberConstraints step) {
        this.grammar = grammar;
        this.min = builder.min;
        this.exclusiveMin = builder.exclusiveMin;
        this.max = builder.max;
        this.exclusiveMax = builder.exclusiveMax;
        this.step = step;
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
        this.decimals = NumberParser.builder(grammar).bigDecimalRefusal(Formats.reading(readRefusal)).build();
    }

    /** A builder of RFC 8259's {@code number}, every switch off, no bound and no step, and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    /** As {@link #readBigDecimal(CharSequence, int, int)}, of the whole of {@code text}. */
    public BigDecimal readBigDecimal(CharSequence text) {
        return readBigDecimal(text, 0, Formats.length(text));
    }

    /**
     * The {@link BigDecimal} {@code [begin, end)} of {@code text} names, its scale as written.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public BigDecimal readBigDecimal(CharSequence text, int begin, int end) {
        BigDecimal value = decimals.parseBigDecimal(text, begin, end);
        Constraint broken = judge(value);
        if (broken != null) {
            throw readRefusal.constraint(text, begin, end, broken, -1);
        }
        return value;
    }

    /**
     * Appends {@code value}'s text to {@code sink}, which {@link #readBigDecimal} reads back to a decimal equal to it.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link NumberParserException}, where the read would refuse the text or the value
     * @throws NullPointerException if {@code sink} or {@code value} is null
     */
    public void write(StringBuilder sink, BigDecimal value) {
        Objects.requireNonNull(sink, "sink");
        int precision = value.precision();
        // Every text of the value writes each of its digits.
        if (precision > grammar.maxLength) {
            Formats.length(grammar, writeRefusal, Long.MAX_VALUE);
        }
        long scale = value.scale();
        if (value.signum() == 0) {
            scale = Math.max(0, Math.min(scale, -NumberParser.LEAST_EXPONENT));
        }
        NumberText text = NumberText.ofDecimal(value.signum() < 0, value.unscaledValue().abs().toString(), scale,
                grammar.exponentRefused);
        Formats.text(grammar, writeRefusal, text);
        if (value.signum() != 0) {
            long leading = precision - scale - 1;
            if (leading < NumberParser.LEAST_EXPONENT || leading > NumberParser.GREATEST_EXPONENT) {
                throw writeRefusal.limit(Limit.EXPONENT,
                        leading < NumberParser.LEAST_EXPONENT ? NumberParser.LEAST_EXPONENT
                                : NumberParser.GREATEST_EXPONENT);
            }
        }
        Constraint broken = judge(value);
        if (broken != null) {
            throw writeRefusal.constraint(broken, -1);
        }
        text.appendTo(sink);
    }

    private Constraint judge(BigDecimal value) {
        if (min != null && value.compareTo(min) < 0) {
            return Constraint.MIN;
        }
        if (exclusiveMin != null && value.compareTo(exclusiveMin) <= 0) {
            return Constraint.EXCLUSIVE_MIN;
        }
        if (max != null && value.compareTo(max) > 0) {
            return Constraint.MAX;
        }
        if (exclusiveMax != null && value.compareTo(exclusiveMax) >= 0) {
            return Constraint.EXCLUSIVE_MAX;
        }
        return step == null ? null : step.judge(value);
    }

    /**
     * The options of a {@link DecimalFormat}, each off or unset until given, and its refusals, each the library's until
     * given; an option given twice is the second. {@code min} and {@code exclusiveMin} may both be set, and so may
     * {@code max} and {@code exclusiveMax}: each is judged, and a value that breaks one is refused for that one.
     */
    public static final class Builder {

        private boolean plusSign;
        private boolean leadingPoint;
        private boolean separators;
        private boolean leadingZeros;
        private boolean exponentRefused;
        private Integer integerDigits;
        private Integer decimalIntegerDigits;
        private Integer fractionDigits;
        private int minLength;
        private int maxLength = NumberGrammar.DEFAULT_MAX_LENGTH;
        private BigDecimal min;
        private BigDecimal exclusiveMin;
        private BigDecimal max;
        private BigDecimal exclusiveMax;
        private BigDecimal multipleOf;
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /** As {@link NumberGrammar.Builder#allowPlusSign}. */
        public Builder allowPlusSign(boolean allow) {
            plusSign = allow;
            return this;
        }

        /** As {@link NumberGrammar.Builder#allowLeadingPoint}. */
        public Builder allowLeadingPoint(boolean allow) {
            leadingPoint = allow;
            return this;
        }

        /** As {@link NumberGrammar.Builder#allowSeparators}. */
        public Builder allowSeparators(boolean allow) {
            separators = allow;
            return this;
        }

        /** As {@link NumberGrammar.Builder#allowLeadingZeros}. */
        public Builder allowLeadingZeros(boolean allow) {
            leadingZeros = allow;
            return this;
        }

        /** As {@link NumberGrammar.Builder#refuseExponent}; a write then writes every value plain. */
        public Builder refuseExponent(boolean refuse) {
            exponentRefused = refuse;
            return this;
        }

        /** As {@link NumberGrammar.Builder#maxIntegerDigits}. */
        public Builder maxIntegerDigits(int digits) {
            integerDigits = digits;
            return this;
        }

        /** As {@link NumberGrammar.Builder#maxDecimalIntegerDigits}. */
        public Builder maxDecimalIntegerDigits(int digits) {
            decimalIntegerDigits = digits;
            return this;
        }

        /** As {@link NumberGrammar.Builder#maxFractionDigits}: a write refuses a value of more places, and rounds none. */
        public Builder maxFractionDigits(int digits) {
            fractionDigits = digits;
            return this;
        }

        /** As {@link NumberGrammar.Builder#minLength}. */
        public Builder minLength(int codePoints) {
            minLength = codePoints;
            return this;
        }

        /** As {@link NumberGrammar.Builder#maxLength}, 128 until given. */
        public Builder maxLength(int codePoints) {
            maxLength = codePoints;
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

        /** Admits only an integer multiple of {@code multipleOf}, which is greater than zero: {@code 0.01} for a price. */
        public Builder multipleOf(BigDecimal multipleOf) {
            this.multipleOf = Objects.requireNonNull(multipleOf, "multipleOf");
            return this;
        }

        /** What a read throws in place of a value it refuses. */
        public Builder readRefusal(ReadRefusal refusal) {
            readRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /** What a write throws in place of a value it refuses. */
        public Builder writeRefusal(WriteRefusal refusal) {
            writeRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /**
         * The format of these options and refusals.
         *
         * @throws IllegalArgumentException naming the options, where a grammar of them would not be built
         *         ({@link NumberGrammar.Builder#build()}), where a bound or the step is past the size a
         *         {@link NumberParser}'s is held to, where {@code multipleOf} is not greater than zero, or where the
         *         options admit no value
         */
        public DecimalFormat build() {
            NumberGrammar.Builder grammar = NumberGrammar.builder().allowPlusSign(plusSign)
                    .allowLeadingPoint(leadingPoint).allowSeparators(separators).allowLeadingZeros(leadingZeros)
                    .refuseExponent(exponentRefused).minLength(minLength).maxLength(maxLength);
            if (integerDigits != null) {
                grammar.maxIntegerDigits(integerDigits);
            }
            if (decimalIntegerDigits != null) {
                grammar.maxDecimalIntegerDigits(decimalIntegerDigits);
            }
            if (fractionDigits != null) {
                grammar.maxFractionDigits(fractionDigits);
            }
            NumberConstraints step = Formats.step(min, exclusiveMin, max, exclusiveMax, multipleOf);
            return new DecimalFormat(this, grammar.build(), step);
        }
    }
}
