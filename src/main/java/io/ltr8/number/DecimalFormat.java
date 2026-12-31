package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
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
 * exactly: a zero's scale is 0 to 6,176, an integer's 0, and a value whose first
 * digit's power of ten is outside decimal128's, -6,176 to 6,144, is refused as the limit
 * {@link NumberLimitException.Limit#EXPONENT}. With {@link Builder#allowRadixPrefixes} it reads a based integer,
 * {@code 0x}, {@code 0o} or {@code 0b} and its digits, to an integer of scale 0: {@code 0x10} is 16. It takes no
 * special value.
 *
 * <p>{@link #write} appends every digit of the value's unscaled value, with a point where its scale is positive and an
 * exponent where its scale is negative or its first digit's power of ten is below -6, as {@link BigDecimal#toString()}
 * has it but for a lowercase {@code e}: {@code 19.90}, {@code 1e+3}, {@code 1.23e-7}. A read gives back the scale. With
 * {@code refuseExponent} the text is plain, and a negative scale's zeros are written out: {@code 1e+3} is written
 * {@code 1000}, which reads back as the same number of scale 0. A zero is written of the scale a read gives it, 0 to
 * 6,176: {@code 0E+17} is written {@code 0}, and {@code 0E-7000} {@code 0e-6176}, or under {@code refuseExponent} is
 * refused for its length. A write refuses where the read would refuse that text, through the format's
 * {@link WriteRefusal}, and the sink is then as it was.
 *
 * <p>{@link #readString} judges a text as the read of a {@link java.math.BigDecimal} does and answers it as given, and
 * {@link #write(StringBuilder, String)} appends a text as given where that read admits it: the one write that may
 * write a spelling the switches admit beyond the standard's. {@link #isValid} answers whether that read admits a
 * text, and each {@code tryRead} read answers its read's value or empty; neither makes an exception or calls a
 * refusal for a text refused.
 */
public final class DecimalFormat {

    private final NumberGrammar grammar;
    private final BigDecimal min;
    private final BigDecimal exclusiveMin;
    private final BigDecimal max;
    private final BigDecimal exclusiveMax;
    /** Null where no step is set. */
    private final NumberConstraints step;
    /** The format's read refusal, bound to it, as the parsers and the judging call it. */
    private final Formats.Refusals reads;
    /** The format's write refusal, bound to it. */
    private final Formats.Refusals writes;
    private final NumberParser decimals;
    /** A parser of the same reading whose refusals answer {@link #NO_DECIMAL} and throw nothing. */
    private final NumberParser checks;
    /** A parser of the same reading whose refusals answer what {@link #writes} does: a write of a text. */
    private final NumberParser written;

    /** What {@link #checks} answers for a text refused: no read answers this instance. */
    private static final BigDecimal NO_DECIMAL = new BigDecimal(java.math.BigInteger.ZERO, 0);

    private static final ReadRefusal THROWING_READ = new ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DecimalFormat format, Reason reason,
                int index) {
            return Formats.THROWING.syntax(text, from, to, reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, DecimalFormat format,
                Constraint constraint, long count, long bound) {
            return Formats.THROWING.length(text, from, to, constraint, count, bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, DecimalFormat format,
                Constraint constraint, BigDecimal bound) {
            return Formats.THROWING.constraint(text, from, to, constraint);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, DecimalFormat format, Limit limit,
                long bound, int index) {
            return Formats.THROWING.limit(text, from, to, limit, bound, index);
        }
    };

    private static final WriteRefusal THROWING_WRITE = new WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, DecimalFormat format, Reason reason, int index) {
            return Formats.THROWING.syntax(text, 0, 0, reason, index);
        }

        @Override
        public RuntimeException length(DecimalFormat format, Constraint constraint, long count, long bound) {
            return Formats.THROWING.length(null, 0, 0, constraint, count, bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, DecimalFormat format, Constraint constraint,
                BigDecimal bound) {
            return Formats.THROWING.constraint(text, 0, 0, constraint);
        }

        @Override
        public RuntimeException limit(CharSequence text, DecimalFormat format, Limit limit, long bound, int index) {
            return Formats.THROWING.limit(text, 0, 0, limit, bound, index);
        }
    };

    /**
     * The format of no option set and the library's refusals: by the family's rule, the standard's reading under the
     * library's default bounds. The one place its name is given.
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
        this.reads = reads(builder.readRefusal);
        this.writes = writes(builder.writeRefusal);
        this.decimals = NumberParser.builder(grammar).bigDecimalRefusal(Formats.reading(reads)).build();
        this.checks = NumberParser.builder(grammar).bigDecimalRefusal(Formats.answering(NO_DECIMAL)).build();
        this.written = NumberParser.builder(grammar)
                .bigDecimalRefusal(Formats.reading(writes)).build();
    }

    /** {@code refusal} bound to the format: the library's own as the library's exceptions. */
    private Formats.Refusals reads(ReadRefusal refusal) {
        if (refusal == THROWING_READ) {
            return Formats.THROWING;
        }
        return new Formats.Refusals() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return refusal.syntax(text, from, to, DecimalFormat.this, reason, index);
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, Constraint constraint, long count,
                    long bound) {
                return refusal.length(text, from, to, DecimalFormat.this, constraint, count, bound);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint) {
                return refusal.bound(text, from, to, DecimalFormat.this, constraint, option(constraint));
            }

            @Override
            public RuntimeException limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
                return refusal.limit(text, from, to, DecimalFormat.this, limit, bound, index);
            }
        };
    }

    /** {@code refusal} bound to the format: the library's own as the library's exceptions. */
    private Formats.Refusals writes(WriteRefusal refusal) {
        if (refusal == THROWING_WRITE) {
            return Formats.THROWING;
        }
        return new Formats.Refusals() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return refusal.syntax(text, DecimalFormat.this, reason, index);
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, Constraint constraint, long count,
                    long bound) {
                return refusal.length(DecimalFormat.this, constraint, count, bound);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint) {
                return refusal.bound(text, DecimalFormat.this, constraint, option(constraint));
            }

            @Override
            public RuntimeException limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
                return refusal.limit(text, DecimalFormat.this, limit, bound, index);
            }
        };
    }

    /** The option {@code constraint}, a bound or the step, names: the bound a value broke. */
    private BigDecimal option(Constraint constraint) {
        return switch (constraint) {
            case MIN -> options.min;
            case EXCLUSIVE_MIN -> options.exclusiveMin;
            case MAX -> options.max;
            case EXCLUSIVE_MAX -> options.exclusiveMax;
            default -> options.multipleOf;
        };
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

    /** Whether a radix prefix is read: as {@link Builder#allowRadixPrefixes} was given. */
    public boolean allowRadixPrefixes() {
        return options.radixPrefixes;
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
    public long minLength() {
        return Formats.inForce(options.minLength, 0);
    }

    /** The greatest length of a text in force, in code points: as {@link Builder#maxLength} was given, else 128. */
    public long maxLength() {
        return Formats.inForce(options.maxLength, NumberGrammar.DEFAULT_MAX_LENGTH);
    }

    /**
     * The greatest {@link Builder#maxLength} the builder takes, in code points: 1,024, eight times the default. A
     * {@code MAX_LENGTH} refusal whose {@code bound()} is the format's {@code maxLengthCeiling()} cannot be moved by
     * raising the option.
     */
    public long maxLengthCeiling() {
        return NumberGrammar.GREATEST_MAX_LENGTH;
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
            throw reads.constraint(text, from, to, broken);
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
     * Whether {@link #write(StringBuilder, String)} would write {@code text}: true exactly where the write would append
     * it, and false where its refusal would be called. It is {@link #isValid(CharSequence)}, by the name a write's
     * check has; it writes nothing and calls no refusal.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public boolean isWritable(CharSequence text) {
        return isValid(Objects.requireNonNull(text, "text"));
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
            throw Formats.constraint(writes, text, broken);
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
        write(Objects.requireNonNull(sink, "sink"), value, writes);
    }

    /**
     * Whether a write of {@code value} would succeed: true exactly where the write would write it, and false where
     * its refusal would be called. No refusal is called and nothing
     * is written; the digits are made, as the write makes them, since the bounds on the text's length and its runs of
     * digits judge them.
     *
     * @throws NullPointerException if {@code value} is null
     */
    public boolean isWritable(BigDecimal value) {
        try {
            write(null, value, Formats.QUIET);
            return true;
        } catch (Formats.Refused refused) {
            return false;
        }
    }

    /** The write of {@code value} through {@code refusal}, into {@code sink}, or into nothing where it is null. */
    private void write(StringBuilder sink, BigDecimal value, Formats.Refusals refusal) {
        int precision = value.precision();
        long scale = value.scale();
        if (value.signum() == 0) {
            scale = Math.max(0, Math.min(scale, -NumberParser.LEAST_EXPONENT));
        }
        // Every text of the value writes each of its digits.
        if (precision > grammar.maxLength) {
            throw Formats.refused(grammar, refusal, null, Formats.length(grammar, Long.MAX_VALUE),
                    NumberText.decimalLength(value.signum() < 0, precision, scale, grammar.exponentRefused));
        }
        NumberText text = NumberText.ofDecimal(value.signum() < 0, value.unscaledValue().abs().toString(), scale,
                grammar.exponentRefused);
        int refused = Formats.text(grammar, text);
        if (refused != NumberScanner.MATCH) {
            throw Formats.refused(grammar, refusal, text, refused);
        }
        if (value.signum() != 0) {
            long leading = precision - scale - 1;
            if (leading < NumberParser.LEAST_EXPONENT || leading > NumberParser.GREATEST_EXPONENT) {
                CharSequence spelled = Formats.spelled(refusal, text);
                throw refusal.limit(spelled, 0, spelled.length(), Limit.EXPONENT,
                        leading < NumberParser.LEAST_EXPONENT ? NumberParser.LEAST_EXPONENT
                                : NumberParser.GREATEST_EXPONENT, -1);
            }
        }
        Constraint broken = judge(value);
        if (broken != null) {
            throw Formats.constraint(refusal, Formats.spelled(refusal, text), broken);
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
     * What a read of a {@code DecimalFormat} throws in place of a value it refuses: the format is built with one, and
     * throws what it answers, so that the caller owns the refusal's type and its wording. It is called only where a
     * read refuses, and answers the exception to throw, which must not be null.
     *
     * <p>Each method is handed the text the read was given, the very sequence and not a copy, with the range read; then
     * the format, whose options a caller may read back; then why it refused and the figures of what was broken. The
     * sequence must not be retained past the call. An index is into the sequence, counted from its start and not from
     * {@code from}. No read of a decimal refuses for a constraint without a figure, so there is no method for one.
     */
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which the read cannot take, for {@code reason} at
         * {@code index}. A run of digits past a bound on digits is refused here, as the syntax {@code CHARACTER} at
         * its first digit past the bound.
         */
        RuntimeException syntax(CharSequence text, int from, int to, DecimalFormat format, Reason reason, int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, of {@code count} code points, whose length breaks
         * {@code constraint}, {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}, of the bound in force
         * {@code bound}.
         */
        RuntimeException length(CharSequence text, int from, int to, DecimalFormat format, Constraint constraint,
                long count, long bound);

        /**
         * The exception for {@code [from, to)} of {@code text}, whose value breaks {@code constraint}, the first of the
         * bounds and the step it breaks in that order: {@link Constraint#MIN}, {@link Constraint#EXCLUSIVE_MIN},
         * {@link Constraint#MAX}, {@link Constraint#EXCLUSIVE_MAX} or {@link Constraint#MULTIPLE_OF}. {@code bound} is
         * that option as the builder was given it, the step for the last. It is never handed a NaN: a decimal holds none.
         */
        RuntimeException bound(CharSequence text, int from, int to, DecimalFormat format, Constraint constraint,
                BigDecimal bound);

        /**
         * The exception for {@code [from, to)} of {@code text}, whose value's first digit has a power of ten past
         * decimal128's, the limit {@link Limit#EXPONENT}, which no option moves: {@code bound} is the end it is past,
         * -6,176 or 6,144. {@code index} is -1: the suite states no position for the limit, and the library's exception
         * names none.
         */
        RuntimeException limit(CharSequence text, int from, int to, DecimalFormat format, Limit limit, long bound,
                int index);

        /** The refusal that answers the library's exceptions, each with its figures and nothing of the text. */
        static ReadRefusal throwing() {
            return THROWING_READ;
        }
    }

    /**
     * What a write of a {@code DecimalFormat} throws in place of a value it refuses: the format is built with one, and
     * throws what it answers. A write refuses where the format's read would refuse the text it writes, and the sink is
     * then as it was. It answers the exception to throw, which must not be null.
     *
     * <p>A method is handed text, not the value: of a write of a {@code String}, the caller's own; of a write of a
     * value, the text the write would have appended had it not refused, laid out by the format's own options, plain
     * with {@code refuseExponent}, and not changed by its bounds. That text is made only where this refusal is called,
     * and never by {@link #throwing()} or a check. An index is into the text handed, from 0. A length is handed no
     * text, since a value of many digits is a large one. The text must not be retained past the call.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, which the format's read would refuse for {@code reason} at {@code index}: of
         * a value, a run of digits past a bound on digits, the syntax {@code CHARACTER} at the first past it.
         */
        RuntimeException syntax(CharSequence text, DecimalFormat format, Reason reason, int index);

        /**
         * The exception for a text of {@code count} code points, which breaks {@code constraint},
         * {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}, of the bound in force {@code bound}. Of a
         * value of more digits than the bound, whose text is not made, {@code count} is still the text's, exactly.
         */
        RuntimeException length(DecimalFormat format, Constraint constraint, long count, long bound);

        /**
         * The exception for {@code text}, whose value breaks {@code constraint}, a bound or the step, as
         * {@link ReadRefusal#bound} is handed it: {@code bound} is that option. It is never handed a NaN.
         */
        RuntimeException bound(CharSequence text, DecimalFormat format, Constraint constraint, BigDecimal bound);

        /**
         * The exception for {@code text}, whose value's first digit has a power of ten past decimal128's, the limit
         * {@link Limit#EXPONENT}: {@code bound} is the end it is past. {@code index} is -1, as the read's is: the limit
         * names no place.
         */
        RuntimeException limit(CharSequence text, DecimalFormat format, Limit limit, long bound, int index);

        /** The refusal that answers the library's exceptions, each with its figures and nothing of the text. */
        static WriteRefusal throwing() {
            return THROWING_WRITE;
        }
    }

    /**
     * The options of a {@link DecimalFormat}, each off or unset until given, and its refusals, each the library's until
     * given; an option given twice is the second. {@code min} and {@code exclusiveMin} are one or the other, and so are
     * {@code max} and {@code exclusiveMax}: {@link #build()} refuses both of either given.
     */
    public static final class Builder {

        private boolean plusSign;
        private boolean leadingPoint;
        private boolean separators;
        private boolean radixPrefixes;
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
            copy.radixPrefixes = radixPrefixes;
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

        /**
         * As {@link NumberGrammar.Builder#allowRadixPrefixes}: a based integer is read to its value, of scale 0. No write
         * of a value writes a prefix.
         */
        public Builder allowRadixPrefixes(boolean allow) {
            radixPrefixes = allow;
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

        /**
         * As {@link NumberGrammar.Builder#maxLength}, 128 until given, and {@link DecimalFormat#maxLengthCeiling()} at most.
         */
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
         *         decimal read is held to, where {@code min} and {@code exclusiveMin} are both set, or {@code max}
         *         and {@code exclusiveMax}, where {@code multipleOf} is not greater than zero, or where the options
         *         admit no value
         */
        public DecimalFormat build() {
            NumberGrammar.Builder grammar = NumberGrammar.builder().allowPlusSign(plusSign)
                    .allowLeadingPoint(leadingPoint).allowSeparators(separators).allowRadixPrefixes(radixPrefixes)
                    .allowLeadingZeros(leadingZeros).refuseExponent(exponentRefused)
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
