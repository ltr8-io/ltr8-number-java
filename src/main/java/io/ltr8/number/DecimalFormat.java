package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;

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
 *
 * <p>{@link #readString} judges a text as the read of a {@link java.math.BigDecimal} does and answers it as given, and
 * {@link #write(StringBuilder, String)} appends a text as given where that read admits it: the one write that may
 * write a spelling the switches admit beyond the standard's. {@link #isValid} answers whether that read admits a
 * text, and each {@code tryRead} read answers its read's value or empty; neither makes an exception or calls a
 * refusal for a text refused.
 */
public final class DecimalFormat implements NumberFormat {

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
    /** A parser of the same reading whose refusals answer {@link #NO_DECIMAL} and throw nothing. */
    private final NumberParser checks;
    /** A parser of the same reading whose refusals answer what {@link #writeRefusal} does: a write of a text. */
    private final NumberParser written;

    /** What {@link #checks} answers for a text refused: no read answers this instance. */
    private static final BigDecimal NO_DECIMAL = new BigDecimal(java.math.BigInteger.ZERO, 0);

    /**
     * The format of no option set and the library's refusals: by the family's rule, the standard's reading. The one
     * place its name is given.
     */
    public static final DecimalFormat STANDARD = builder().build();

    /** The options the format was built of, which no caller holds. */
    private final Builder options;

    private DecimalFormat(Builder builder, NumberGrammar grammar, NumberConstraints step) {
        this.options = builder.copy();
        this.grammar = grammar;
        this.min = builder.min;
        this.exclusiveMin = builder.exclusiveMin;
        this.max = builder.max;
        this.exclusiveMax = builder.exclusiveMax;
        this.step = step;
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
        this.decimals = NumberParser.builder(grammar).bigDecimalRefusal(Formats.reading(this, readRefusal)).build();
        this.checks = NumberParser.builder(grammar).bigDecimalRefusal(Formats.answering(NO_DECIMAL)).build();
        this.written = NumberParser.builder(grammar)
                .bigDecimalRefusal(Formats.reading(this, Formats.asWrittenText(writeRefusal))).build();
    }

    /** A builder of RFC 8259's {@code number}, every switch off, no bound and no step, and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    /** Whether a {@code +} is read: as {@link Builder#allowPlusSign} was given. */
    public boolean allowPlusSign() {
        return options.plusSign;
    }

    /** Whether a number may open with its point: as {@link Builder#allowLeadingPoint} was given. */
    public boolean allowLeadingPoint() {
        return options.leadingPoint;
    }

    /** Whether separators are read between digits: as {@link Builder#allowSeparators} was given. */
    public boolean allowSeparators() {
        return options.separators;
    }

    /** Whether leading zeros are read: as {@link Builder#allowLeadingZeros} was given. */
    public boolean allowLeadingZeros() {
        return options.leadingZeros;
    }

    /** Whether an exponent is refused: as {@link Builder#refuseExponent} was given. */
    public boolean refuseExponent() {
        return options.exponentRefused;
    }

    /** The most digits before the point, where given: as {@link Builder#maxIntegerDigits} was given. */
    public OptionalLong maxIntegerDigits() {
        return Formats.given(options.integerDigits);
    }

    /** The most digits before a decimal's point, where given: as {@link Builder#maxDecimalIntegerDigits} was given. */
    public OptionalLong maxDecimalIntegerDigits() {
        return Formats.given(options.decimalIntegerDigits);
    }

    /** The most digits after the point, where given: as {@link Builder#maxFractionDigits} was given. */
    public OptionalLong maxFractionDigits() {
        return Formats.given(options.fractionDigits);
    }

    /** The least length of a text in force, in code points: as {@link Builder#minLength} was given, else 0. */
    @Override
    public long minLength() {
        return Formats.inForce(options.minLength, 0);
    }

    /** The greatest length of a text in force, in code points: as {@link Builder#maxLength} was given, else 128. */
    @Override
    public long maxLength() {
        return Formats.inForce(options.maxLength, NumberGrammar.DEFAULT_MAX_LENGTH);
    }

    /** The least value admitted, where given. */
    public Optional<BigDecimal> min() {
        return Optional.ofNullable(options.min);
    }

    /** The value every value admitted is greater than, where given. */
    public Optional<BigDecimal> exclusiveMin() {
        return Optional.ofNullable(options.exclusiveMin);
    }

    /** The greatest value admitted, where given. */
    public Optional<BigDecimal> max() {
        return Optional.ofNullable(options.max);
    }

    /** The value every value admitted is less than, where given. */
    public Optional<BigDecimal> exclusiveMax() {
        return Optional.ofNullable(options.exclusiveMax);
    }

    /** The step every value admitted is a multiple of, where given. */
    public Optional<BigDecimal> multipleOf() {
        return Optional.ofNullable(options.multipleOf);
    }

    /** As {@link #readBigDecimal(CharSequence, int, int)}, of the whole of {@code text}. */
    public BigDecimal readBigDecimal(CharSequence text) {
        return readBigDecimal(text, 0, Formats.length(text));
    }

    /**
     * The {@link BigDecimal} {@code [from, to)} of {@code text} names, its scale as written.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public BigDecimal readBigDecimal(CharSequence text, int from, int to) {
        BigDecimal value = decimals.parseBigDecimal(text, from, to);
        Constraint broken = judge(value);
        if (broken != null) {
            throw readRefusal.constraint(text, from, to, this, broken);
        }
        return value;
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as written, where {@link #readBigDecimal} admits it: judged by every
     * option, and answered as text and not as a number. A whole {@code String} is answered itself.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where {@link #readBigDecimal} refuses the text
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public String readString(CharSequence text, int from, int to) {
        readBigDecimal(text, from, to);
        return Formats.string(text, from, to);
    }

    /** As {@link #tryReadString(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<String> tryReadString(CharSequence text) {
        return tryReadString(text, 0, Formats.length(text));
    }

    /**
     * What {@link #readString(CharSequence, int, int)} answers, and empty where it would refuse, with no exception
     * made and no refusal called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public Optional<String> tryReadString(CharSequence text, int from, int to) {
        return isValid(text, from, to) ? Optional.of(Formats.string(text, from, to)) : Optional.empty();
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the whole of {@code text}. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, Formats.length(text));
    }

    /**
     * Whether {@link #readBigDecimal} admits {@code [from, to)} of {@code text}, the bounds and the step judged. It
     * makes no exception, and calls no refusal, for a text refused.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public boolean isValid(CharSequence text, int from, int to) {
        BigDecimal value = checks.parseBigDecimal(text, from, to);
        return value != NO_DECIMAL && judge(value) == null;
    }

    /** As {@link #tryReadBigDecimal(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<BigDecimal> tryReadBigDecimal(CharSequence text) {
        return tryReadBigDecimal(text, 0, Formats.length(text));
    }

    /**
     * What {@link #readBigDecimal(CharSequence, int, int)} answers, and empty where it would refuse, with no exception
     * made and no refusal called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public Optional<BigDecimal> tryReadBigDecimal(CharSequence text, int from, int to) {
        BigDecimal value = checks.parseBigDecimal(text, from, to);
        return value != NO_DECIMAL && judge(value) == null ? Optional.of(value) : Optional.empty();
    }

    /**
     * Appends {@code text} to {@code sink} as it is, where {@link #readString} admits it, so that a field held as text
     * is written as it was read: the one write that may write a spelling the switches admit beyond the standard's.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link NumberParserException}, where the read would refuse the text, with the read's reason and index
     * @throws NullPointerException if {@code sink} or {@code text} is null
     */
    public void write(StringBuilder sink, String text) {
        Objects.requireNonNull(sink, "sink");
        BigDecimal value = written.parseBigDecimal(text, 0, Formats.length(text));
        Constraint broken = judge(value);
        if (broken != null) {
            throw writeRefusal.constraint(text, this, broken);
        }
        sink.append(text);
    }

    /**
     * Appends {@code value}'s text to {@code sink}, which {@link #readBigDecimal} reads back to a decimal equal to it.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link NumberParserException}, where the read would refuse the text or the value
     * @throws NullPointerException if {@code sink} or {@code value} is null
     */
    public void write(StringBuilder sink, BigDecimal value) {
        write(Objects.requireNonNull(sink, "sink"), value, writeRefusal);
    }

    /**
     * What a write of {@code value} would be refused for, and empty where it would be written: a
     * {@link NumberSyntaxException.Reason}, a {@link Constraint} or a {@link Limit}. No refusal is called and nothing
     * is written; the digits are made, as the write makes them, since the bounds on the text's length and its runs of
     * digits judge them.
     *
     * @throws NullPointerException if {@code value} is null
     */
    public Optional<Enum<?>> violation(BigDecimal value) {
        try {
            write(null, value, Formats.QUIET);
            return Optional.empty();
        } catch (Formats.Violation violation) {
            return violation.kind;
        }
    }

    /** The write of {@code value} through {@code refusal}, into {@code sink}, or into nothing where it is null. */
    private void write(StringBuilder sink, BigDecimal value, WriteRefusal refusal) {
        int precision = value.precision();
        // Every text of the value writes each of its digits.
        if (precision > grammar.maxLength) {
            throw Formats.refused(grammar, refusal, this, value, Formats.length(grammar, Long.MAX_VALUE),
                    Formats.fewest(value));
        }
        long scale = value.scale();
        if (value.signum() == 0) {
            scale = Math.max(0, Math.min(scale, -NumberParser.LEAST_EXPONENT));
        }
        NumberText text = NumberText.ofDecimal(value.signum() < 0, value.unscaledValue().abs().toString(), scale,
                grammar.exponentRefused);
        int refused = Formats.text(grammar, text);
        if (refused != NumberScanner.MATCH) {
            throw Formats.refused(grammar, refusal, this, value, refused, text.length());
        }
        if (value.signum() != 0) {
            long leading = precision - scale - 1;
            if (leading < NumberParser.LEAST_EXPONENT || leading > NumberParser.GREATEST_EXPONENT) {
                throw refusal.limit(value, this, Limit.EXPONENT,
                        leading < NumberParser.LEAST_EXPONENT ? NumberParser.LEAST_EXPONENT
                                : NumberParser.GREATEST_EXPONENT, -1);
            }
        }
        Constraint broken = judge(value);
        if (broken != null) {
            throw refusal.constraint(value, this, broken);
        }
        if (sink != null) {
            text.appendTo(sink);
        }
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
        private Long integerDigits;
        private Long decimalIntegerDigits;
        private Long fractionDigits;
        private Long minLength;
        private Long maxLength;
        private BigDecimal min;
        private BigDecimal exclusiveMin;
        private BigDecimal max;
        private BigDecimal exclusiveMax;
        private BigDecimal multipleOf;
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /** A builder of the same options, which nothing else holds: what a format keeps of the options it was built of. */
        Builder copy() {
            Builder copy = new Builder();
            copy.plusSign = plusSign;
            copy.leadingPoint = leadingPoint;
            copy.separators = separators;
            copy.leadingZeros = leadingZeros;
            copy.exponentRefused = exponentRefused;
            copy.integerDigits = integerDigits;
            copy.decimalIntegerDigits = decimalIntegerDigits;
            copy.fractionDigits = fractionDigits;
            copy.minLength = minLength;
            copy.maxLength = maxLength;
            copy.min = min;
            copy.exclusiveMin = exclusiveMin;
            copy.max = max;
            copy.exclusiveMax = exclusiveMax;
            copy.multipleOf = multipleOf;
            copy.readRefusal = readRefusal;
            copy.writeRefusal = writeRefusal;
            return copy;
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
        public Builder maxIntegerDigits(long digits) {
            integerDigits = digits;
            return this;
        }

        /** As {@link NumberGrammar.Builder#maxDecimalIntegerDigits}. */
        public Builder maxDecimalIntegerDigits(long digits) {
            decimalIntegerDigits = digits;
            return this;
        }

        /** As {@link NumberGrammar.Builder#maxFractionDigits}: a write refuses a value of more places, and rounds none. */
        public Builder maxFractionDigits(long digits) {
            fractionDigits = digits;
            return this;
        }

        /** As {@link NumberGrammar.Builder#minLength}. */
        public Builder minLength(long codePoints) {
            minLength = codePoints;
            return this;
        }

        /** As {@link NumberGrammar.Builder#maxLength}, 128 until given. */
        public Builder maxLength(long codePoints) {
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
                    .refuseExponent(exponentRefused)
                    .minLength(Formats.figure(minLength, 0))
                    .maxLength(Formats.figure(maxLength, NumberGrammar.DEFAULT_MAX_LENGTH));
            if (integerDigits != null) {
                grammar.maxIntegerDigits(Formats.figure(integerDigits, 0));
            }
            if (decimalIntegerDigits != null) {
                grammar.maxDecimalIntegerDigits(Formats.figure(decimalIntegerDigits, 0));
            }
            if (fractionDigits != null) {
                grammar.maxFractionDigits(Formats.figure(fractionDigits, 0));
            }
            NumberConstraints step = Formats.step(min, exclusiveMin, max, exclusiveMax, multipleOf);
            return new DecimalFormat(this, grammar.build(), step);
        }
    }
}
