package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.OptionalDouble;

/**
 * Reads a number's text to the nearest value of one IEEE 754 type, binary32 or binary64, its {@link Width}, and writes
 * that value back, under one set of options: from {@link #builder()}. Immutable, and as safe to share between threads
 * as the refusals it is built with; safe where it is given none.
 *
 * <p>A read takes every spelling the options admit: RFC 8259's {@code number}; what the builder's switches add or take
 * away, a {@code +}, a leading point, separators, leading zeros, no exponent; {@code .nan} with
 * {@link Builder#allowNan}, {@code .inf} and {@code .infinity}, signed or not, with {@link Builder#allowInfinity}; and
 * a based integer, {@code 0x}, {@code 0o} or {@code 0b} and its digits, with {@link Builder#allowRadixPrefixes}; and
 * a {@code hex-float} with {@link Builder#allowHexFloats}, where the text opens with {@code 0x} after its sign. It
 * rounds once from the text's exact value to the nearest value of the format's type, ties to even, a binary32 never
 * through a {@code double}. A finite text that rounds to an infinity of that type, decimal or hex, is refused as
 * {@link Constraint#REFUSE_OVERFLOW} where {@link Builder#allowInfinity} is off, since a format that reads no infinity
 * answers none, and where {@link Builder#refuseOverflow} is on; with {@code allowInfinity} alone it reads as the
 * infinity of its sign. It is judged after the form and before the bounds. Each bound is rounded once to the type
 * too, from the value given, and the value read is judged against it as a value of the type: under binary32,
 * {@code 0.1} is within a {@code max} of
 * {@code 0.1}, since both are the {@code float} nearest 0.1, and {@code 0.0999999999} is not below an
 * {@code exclusiveMax} of {@code 0.1}, since it rounds to that same {@code float}. A NaN is compared with no bound:
 * where any bound is set, {@code .nan} is refused for what it is, the syntax {@link Reason#NAN NAN} at the number's
 * start, as a format that reads no NaN refuses it, after the length and before the bounds, by every read, check and
 * write alike; a NaN with no bound set is read where {@link Builder#allowNan} is on. An infinity is compared: it breaks
 * the bound on its side.
 * {@link Builder#refuseSubnormal} and {@link Builder#refuseNegativeZero} refuse a subnormal of the type and a negative
 * zero, after the bounds. A read boxes nothing, and refuses through the format's {@link ReadRefusal}.
 *
 * <p>{@link #readDouble} answers the value read, a binary32 widened, which a {@code double} holds exactly.
 * {@link #readFloat} answers it as a {@code float}: under binary64, only a value a {@code float} holds exactly, and any
 * other is refused as the limit {@link Limit#WIDTH}, before the bounds, as a narrower integer's read refuses past its
 * range. {@link #width()} says which, so that a caller that binds a read to a type knows before its first call.
 * {@link #readBigDecimal} answers the exact decimal of the value read, so {@code 0.1} under binary64 is
 * {@code 0.1000000000000000055511151231257827021181583404541015625}, and refuses NaN and the infinities the format
 * reads, which no {@code BigDecimal} holds, as the syntax {@link NumberSyntaxException.Reason#SPECIAL_VALUE
 * SPECIAL_VALUE} at the number's start: the reason for a special value read to a target that holds none.
 *
 * <p>So each width's reads hold, without a refusal of the type: under binary64, a {@code double} and a
 * {@code BigDecimal} of any finite value, and a {@code float} only where it holds the value; under binary32, a
 * {@code float}, a {@code double} and a {@code BigDecimal} of any finite value. Its writes take, without a refusal of
 * the type: under binary64, a {@code double} and a {@code float}, widened, and a {@code BigDecimal} only where a
 * {@code double} holds it exactly; under binary32, a {@code float}, and a {@code double} or a {@code BigDecimal} only
 * where a {@code float} holds it exactly.
 *
 * <p>{@link #write(StringBuilder, double)} and {@link #write(StringBuilder, float)} append the fewest digits that read
 * back to the same value of the format's type, the nearest it of those, and of two as near the one whose last digit is
 * even, laid out as ECMAScript lays out a number: plain where the power of ten of the first digit is -6 to 20, and
 * otherwise with an exponent, {@code 1e+21}, {@code 1e-7}; always plain where the exponent is refused. Under binary32,
 * {@code 0.1f} is {@code 0.1}, and a {@code double} a {@code float} does not hold exactly is refused as unwritable,
 * {@link NumberTextException.Reason#WIDTH}; under binary64 a {@code float} is the {@code double} it widens to, so
 * {@code 0.1f} is {@code 0.10000000149011612}. A negative zero is {@code -0}, NaN {@code .nan} and the infinities
 * {@code .inf} and {@code -.inf}. For NaN the same value is NaN: a NaN of any sign or payload is written {@code .nan},
 * which reads back as {@link Double#NaN}, or {@link Float#NaN}, so its bits are not kept. No hex float is written.
 * {@link #write(StringBuilder, BigDecimal)} writes a decimal that a value of the format's type holds exactly, judged by
 * its value and not its scale, as that value is written, so {@code 0.50} is {@code 0.5}; any other is refused as
 * unwritable, {@link NumberTextException.Reason#WIDTH}. A write refuses where the read would refuse that text, through
 * the format's {@link WriteRefusal}, and the sink is then as it was.
 *
 * <p>{@link #readString} judges a text as the read of the format's type does and answers it as given, and
 * {@link #write(StringBuilder, String)} appends a text as given where that read admits it: the one write that may
 * write a spelling the switches admit beyond the standard's. {@link #isValid} answers whether that read admits a
 * text, and each {@code tryRead} read answers its read's value or empty; neither makes an exception or calls a
 * refusal for a text refused.
 */
public final class FloatFormat {

    /** The IEEE 754 type of a format's values. */
    public enum Width {

        /** binary32, which a {@code float} holds: a read answers a {@code float}, or a {@code double} widened. */
        BINARY32,

        /** binary64, which a {@code double} holds: a read answers a {@code double}, or a {@code float} it holds. */
        BINARY64
    }

    private final Width width;
    private final boolean binary32;
    private final NumberGrammar grammar;
    private final boolean hexFloats;
    private final boolean hasMin;
    private final double min;
    private final boolean hasExclusiveMin;
    private final double exclusiveMin;
    private final boolean hasMax;
    private final double max;
    private final boolean hasExclusiveMax;
    /** Whether any bound is set, under which a NaN is refused as a NaN and compared with none. */
    private final boolean bounded;
    private final double exclusiveMax;
    /** Whether the options on a text's length or its digits could refuse a finite value's text. */
    private final boolean textJudged;
    private final boolean subnormalRefused;
    private final boolean negativeZeroRefused;
    /** The format's read refusal, bound to it, as the parsers and the judging call it. */
    private final Formats.Refusals reads;
    /** The format's write refusal, bound to it. */
    private final Formats.Refusals writes;
    private final NumberParser floats;
    /**
     * A parser of the same reading for the check and the try reads, whose refusal reports the verdict apart from the
     * value ({@link Formats#checking()}): one scan of a text, and none again for a refused text or a zero.
     */
    private final NumberParser checks;
    /** A parser of the same reading whose refusals answer what {@link #writes} does: a write of a text. */
    private final NumberParser written;

    private static final ReadRefusal THROWING_READ = new ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, FloatFormat format, Reason reason,
                int index) {
            return Formats.THROWING.syntax(text, from, to, reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, FloatFormat format,
                Constraint constraint, long count, long bound) {
            return Formats.THROWING.length(text, from, to, constraint, count, bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, FloatFormat format,
                Constraint constraint, double bound) {
            return Formats.THROWING.constraint(text, from, to, constraint);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, FloatFormat format,
                Constraint constraint) {
            return Formats.THROWING.constraint(text, from, to, constraint);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, FloatFormat format, Limit limit,
                long bound, int index) {
            return Formats.THROWING.limit(text, from, to, limit, bound, index);
        }
    };

    private static final WriteRefusal THROWING_WRITE = new WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, FloatFormat format, Reason reason, int index) {
            return Formats.THROWING.syntax(text, 0, 0, reason, index);
        }

        @Override
        public RuntimeException length(FloatFormat format, Constraint constraint, long count, long bound) {
            return Formats.THROWING.length(null, 0, 0, constraint, count, bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, FloatFormat format, Constraint constraint,
                double bound) {
            return Formats.THROWING.constraint(text, 0, 0, constraint);
        }

        @Override
        public RuntimeException constraint(CharSequence text, FloatFormat format, Constraint constraint) {
            return Formats.THROWING.constraint(text, 0, 0, constraint);
        }

        @Override
        public RuntimeException unwritable(FloatFormat format, NumberTextException.Reason reason) {
            return Formats.THROWING.unwritable(reason);
        }
    };

    /**
     * The format of no option set and the library's refusals: by the family's rule, the standard's reading under the
     * library's default bounds. The one place its name is given.
     */
    public static final FloatFormat STANDARD = builder().build();

    /** The options the format was built of, which no caller holds. */
    private final Builder options;

    private FloatFormat(Builder builder, NumberGrammar grammar) {
        this.options = builder.copy();
        this.width = builder.width;
        this.binary32 = builder.width == Width.BINARY32;
        this.grammar = grammar;
        this.hexFloats = builder.hexFloats;
        this.hasMin = builder.min != null;
        this.min = hasMin ? builder.rounded(builder.min, "min") : 0;
        this.hasExclusiveMin = builder.exclusiveMin != null;
        this.exclusiveMin = hasExclusiveMin ? builder.rounded(builder.exclusiveMin, "exclusiveMin") : 0;
        this.hasMax = builder.max != null;
        this.max = hasMax ? builder.rounded(builder.max, "max") : 0;
        this.hasExclusiveMax = builder.exclusiveMax != null;
        this.exclusiveMax = hasExclusiveMax ? builder.rounded(builder.exclusiveMax, "exclusiveMax") : 0;
        this.bounded = hasMin || hasExclusiveMin || hasMax || hasExclusiveMax;
        this.subnormalRefused = builder.subnormalRefused;
        this.negativeZeroRefused = builder.negativeZeroRefused;
        this.reads = reads(builder.readRefusal);
        this.writes = writes(builder.writeRefusal);
        this.floats = NumberParser.builder(grammar).refuseOverflow(builder.overflowRefused).hexInfinity(true)
                .doubleRefusal(Formats.reading(reads)).floatRefusal(Formats.reading(reads)).build();
        this.checks = NumberParser.builder(grammar).refuseOverflow(builder.overflowRefused).hexInfinity(true)
                .doubleRefusal(Formats.checking()).floatRefusal(Formats.checking()).build();
        this.written = NumberParser.builder(grammar).refuseOverflow(builder.overflowRefused).hexInfinity(true)
                .doubleRefusal(Formats.reading(writes)).floatRefusal(Formats.reading(writes)).build();
        // No text of a finite value is longer than 25 code points, unless written plain, nor shorter than one.
        this.textJudged = grammar.exponentRefused || grammar.digitBounds || grammar.minLength > 1
                || grammar.maxLength < 32;
    }

    /** {@code refusal} bound to the format: the library's own as the library's exceptions. */
    private Formats.Refusals reads(ReadRefusal refusal) {
        if (refusal == THROWING_READ) {
            return Formats.THROWING;
        }
        return new Formats.Refusals() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return refusal.syntax(text, from, to, FloatFormat.this, reason, index);
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, Constraint constraint, long count,
                    long bound) {
                return refusal.length(text, from, to, FloatFormat.this, constraint, count, bound);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint) {
                return isBound(constraint) ? refusal.bound(text, from, to, FloatFormat.this, constraint,
                        option(constraint)) : refusal.constraint(text, from, to, FloatFormat.this, constraint);
            }

            @Override
            public RuntimeException limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
                return refusal.limit(text, from, to, FloatFormat.this, limit, bound, index);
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
                return refusal.syntax(text, FloatFormat.this, reason, index);
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, Constraint constraint, long count,
                    long bound) {
                return refusal.length(FloatFormat.this, constraint, count, bound);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint) {
                return isBound(constraint) ? refusal.bound(text, FloatFormat.this, constraint, option(constraint))
                        : refusal.constraint(text, FloatFormat.this, constraint);
            }

            @Override
            public RuntimeException limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
                throw new AssertionError("no write of a float format reaches a limit: " + limit);
            }

            @Override
            public RuntimeException unwritable(NumberTextException.Reason reason) {
                return refusal.unwritable(FloatFormat.this, reason);
            }
        };
    }

    private static boolean isBound(Constraint constraint) {
        return constraint == Constraint.MIN || constraint == Constraint.EXCLUSIVE_MIN || constraint == Constraint.MAX
                || constraint == Constraint.EXCLUSIVE_MAX;
    }

    /** The bound {@code constraint} names, rounded to the width as the format judges by it: the bound a value broke. */
    private double option(Constraint constraint) {
        return switch (constraint) {
            case MIN -> min;
            case EXCLUSIVE_MIN -> exclusiveMin;
            case MAX -> max;
            default -> exclusiveMax;
        };
    }

    /** The IEEE 754 type of the format's values: {@link Width#BINARY64} until given. */
    public Width width() {
        return width;
    }

    /** A builder of RFC 8259's {@code number}, every switch off, no bound, and the library's refusals. */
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

    /** Whether {@code .nan} is read and NaN written: as {@link Builder#allowNan} was given. */
    public boolean allowNan() {
        return options.nan;
    }

    /** Whether the infinities are read and written: as {@link Builder#allowInfinity} was given. */
    public boolean allowInfinity() {
        return options.infinity;
    }

    /** Whether a {@code hex-float} is read: as {@link Builder#allowHexFloats} was given. */
    public boolean allowHexFloats() {
        return options.hexFloats;
    }

    /** Whether a finite text that rounds to an infinity is refused: as {@link Builder#refuseOverflow} was given. */
    public boolean refuseOverflow() {
        return options.overflowRefused;
    }

    /** Whether a subnormal is refused: as {@link Builder#refuseSubnormal} was given. */
    public boolean refuseSubnormal() {
        return options.subnormalRefused;
    }

    /** Whether a negative zero is refused: as {@link Builder#refuseNegativeZero} was given. */
    public boolean refuseNegativeZero() {
        return options.negativeZeroRefused;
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

    /**
     * The least value admitted, where given, as the builder was given it: a {@code BigDecimal} as it is, and a
     * {@code double} as the shortest decimal that reads back to it, so {@code 0.1} under binary32 is {@code 0.1}. The
     * format judges {@link #roundedMin()}. A {@code BigDecimal} holds no negative zero, so a bound of {@code -0.0} is
     * answered {@code 0.0}, here and by the other three bounds; {@link #roundedMin()} and the others answer
     * {@code -0.0}, and the two judge alike, since {@code -0.0 == 0.0}.
     */
    public Optional<BigDecimal> min() {
        return Optional.ofNullable(options.min).map(FloatFormat::decimal);
    }

    /**
     * The least value admitted, where given, rounded once to the width, a binary32 widened: what the format judges a
     * value by, so {@code 0.1} under binary32 is {@code 0.10000000149011612}.
     */
    public OptionalDouble roundedMin() {
        return hasMin ? OptionalDouble.of(min) : OptionalDouble.empty();
    }

    /**
     * The value every value admitted is greater than, where given, as the builder was given it: a {@code BigDecimal} as
     * it is, and a {@code double} as the shortest decimal that reads back to it, so {@code 0.1} under binary32 is
     * {@code 0.1}. The format judges {@link #roundedExclusiveMin()}.
     */
    public Optional<BigDecimal> exclusiveMin() {
        return Optional.ofNullable(options.exclusiveMin).map(FloatFormat::decimal);
    }

    /**
     * The value every value admitted is greater than, where given, rounded once to the width, a binary32 widened: what
     * the format judges a value by, so {@code 0.1} under binary32 is {@code 0.10000000149011612}.
     */
    public OptionalDouble roundedExclusiveMin() {
        return hasExclusiveMin ? OptionalDouble.of(exclusiveMin) : OptionalDouble.empty();
    }

    /**
     * The greatest value admitted, where given, as the builder was given it: a {@code BigDecimal} as it is, and a
     * {@code double} as the shortest decimal that reads back to it, so {@code 0.1} under binary32 is {@code 0.1}. The
     * format judges {@link #roundedMax()}.
     */
    public Optional<BigDecimal> max() {
        return Optional.ofNullable(options.max).map(FloatFormat::decimal);
    }

    /**
     * The greatest value admitted, where given, rounded once to the width, a binary32 widened: what the format judges a
     * value by, so {@code 0.1} under binary32 is {@code 0.10000000149011612}.
     */
    public OptionalDouble roundedMax() {
        return hasMax ? OptionalDouble.of(max) : OptionalDouble.empty();
    }

    /**
     * The value every value admitted is less than, where given, as the builder was given it: a {@code BigDecimal} as it
     * is, and a {@code double} as the shortest decimal that reads back to it, so {@code 0.1} under binary32 is
     * {@code 0.1}. The format judges {@link #roundedExclusiveMax()}.
     */
    public Optional<BigDecimal> exclusiveMax() {
        return Optional.ofNullable(options.exclusiveMax).map(FloatFormat::decimal);
    }

    /**
     * The value every value admitted is less than, where given, rounded once to the width, a binary32 widened: what the
     * format judges a value by, so {@code 0.1} under binary32 is {@code 0.10000000149011612}.
     */
    public OptionalDouble roundedExclusiveMax() {
        return hasExclusiveMax ? OptionalDouble.of(exclusiveMax) : OptionalDouble.empty();
    }

    private static BigDecimal decimal(Number bound) {
        return bound instanceof BigDecimal decimal ? decimal : BigDecimal.valueOf(bound.doubleValue());
    }

    /** As {@link #readFloat(CharSequence, int, int)}, of the whole of {@code text}. */
    public float readFloat(CharSequence text) {
        return readFloat(text, 0, Formats.length(text));
    }

    /**
     * The value {@code [from, to)} of {@code text} names, as a {@code float}: under binary32 the {@code float}
     * nearest it, and under binary64 the {@code double} nearest it where a {@code float} holds that exactly.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused, its value is outside the bounds, or, under
     *         binary64, no {@code float} holds it, the limit {@link Limit#WIDTH}
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public float readFloat(CharSequence text, int from, int to) {
        if (binary32) {
            float value = hexPrefixed(text, from, to) ? floats.parseHexFloat32(text, from, to)
                    : floats.parseBinary32(text, from, to);
            judged(value, text, from, to);
            return value;
        }
        double value = toDouble(floats, text, from, to);
        if (!heldByFloat(value)) {
            throw reads.limit(text, from, to, Limit.WIDTH, 32, from);
        }
        judged(value, text, from, to);
        return (float) value;
    }

    private void judged(double value, CharSequence text, int from, int to) {
        if (unbounded(value)) {
            throw reads.syntax(text, from, to, Reason.NAN, from);
        }
        Constraint broken = judge(value);
        if (broken != null) {
            throw reads.constraint(text, from, to, broken);
        }
    }

    /** Whether a {@code float} holds {@code value} exactly; NaN is held, as NaN. */
    private static boolean heldByFloat(double value) {
        return (double) (float) value == value || value != value;
    }

    /** As {@link #readDouble(CharSequence, int, int)}, of the whole of {@code text}. */
    public double readDouble(CharSequence text) {
        return readDouble(text, 0, Formats.length(text));
    }

    /**
     * The value of the format's type nearest the value {@code [from, to)} of {@code text} names, as a
     * {@code double}: a binary32 widened, which a {@code double} holds exactly.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused or its value is outside the bounds
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public double readDouble(CharSequence text, int from, int to) {
        double value = toDouble(floats, text, from, to);
        judged(value, text, from, to);
        return value;
    }

    /** As {@link #readBigDecimal(CharSequence, int, int)}, of the whole of {@code text}. */
    public BigDecimal readBigDecimal(CharSequence text) {
        return readBigDecimal(text, 0, Formats.length(text));
    }

    /**
     * The exact decimal of the value {@link #readDouble(CharSequence, int, int)} reads of {@code [from, to)} of
     * {@code text}: under binary64, {@code 0.1} is {@code 0.1000000000000000055511151231257827021181583404541015625},
     * and a zero, negative or not, is {@code 0}. Its scale is 0 for an integral value, {@code 100} and not
     * {@code 1E+2}, and otherwise the fewest places that hold it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     * {@link NumberParserException}, where the text is refused or its value is outside the bounds, and where the value
     * is NaN or an infinity the format reads, which no {@code BigDecimal} holds: the syntax
     * {@link NumberSyntaxException.Reason#SPECIAL_VALUE SPECIAL_VALUE} at {@code from}, the number's start. That
     * includes a finite text past the width's range, {@code 1e999}, which reads as an infinity where
     * {@code allowInfinity} is on and {@code refuseOverflow} off, and is otherwise refused as {@code REFUSE_OVERFLOW}.
     * A special value the format does not read is refused as it is for any read, {@code NAN} or {@code INFINITY} at
     * the number's start.
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public BigDecimal readBigDecimal(CharSequence text, int from, int to) {
        double value = readDouble(text, from, to);
        if (!Double.isFinite(value)) {
            throw reads.syntax(text, from, to, Reason.SPECIAL_VALUE, from);
        }
        return new BigDecimal(value);
    }

    /**
     * Whether the format reads hex floats and {@code [from, to)} opens as one does, {@code 0x} after an optional sign:
     * the hex float's own grammar then judges it, so that its refusal is the hex float's.
     */
    private boolean hexPrefixed(CharSequence text, int from, int to) {
        if (!hexFloats) {
            return false;
        }
        Objects.checkFromToIndex(from, to, Formats.length(text));
        int i = from;
        if (i < to && (NumberScanner.charAt(text, i) == '-' || NumberScanner.charAt(text, i) == '+')) {
            i++;
        }
        return i + 1 < to && NumberScanner.charAt(text, i) == '0' && NumberScanner.charAt(text, i + 1) == 'x';
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as written, where {@link #readDouble}, the read of the format's
     * type, admits it: judged by every
     * option, and answered as text and not as a number. A whole {@code String} is answered itself.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where {@link #readDouble} refuses the text
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public String readString(CharSequence text, int from, int to) {
        readDouble(text, from, to);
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
     * Whether {@link #readDouble}, the read of the format's type, admits {@code [from, to)} of {@code text}, the
     * bounds judged on the value of that type it rounds to. It makes no exception, and calls no refusal, for a text
     * refused.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public boolean isValid(CharSequence text, int from, int to) {
        try {
            return admits(toDouble(checks, text, from, to));
        } catch (Formats.Refused refused) {
            return false;
        }
    }

    /** As {@link #tryReadFloat(CharSequence, int, int)}, of the whole of {@code text}. */
    public OptionalDouble tryReadFloat(CharSequence text) {
        return tryReadFloat(text, 0, Formats.length(text));
    }

    /**
     * What {@link #readFloat(CharSequence, int, int)} answers, widened to a {@code double}, which holds it exactly,
     * and empty where it would refuse, with no exception made and no refusal called. The JDK has no optional
     * {@code float}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public OptionalDouble tryReadFloat(CharSequence text, int from, int to) {
        try {
            double value = toDouble(checks, text, from, to);
            return admits(value) && (binary32 || heldByFloat(value)) ? OptionalDouble.of(value)
                    : OptionalDouble.empty();
        } catch (Formats.Refused refused) {
            return OptionalDouble.empty();
        }
    }

    /** As {@link #tryReadDouble(CharSequence, int, int)}, of the whole of {@code text}. */
    public OptionalDouble tryReadDouble(CharSequence text) {
        return tryReadDouble(text, 0, Formats.length(text));
    }

    /**
     * What {@link #readDouble(CharSequence, int, int)} answers, and empty where it would refuse, with no exception
     * made and no refusal called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public OptionalDouble tryReadDouble(CharSequence text, int from, int to) {
        try {
            double value = toDouble(checks, text, from, to);
            return admits(value) ? OptionalDouble.of(value) : OptionalDouble.empty();
        } catch (Formats.Refused refused) {
            return OptionalDouble.empty();
        }
    }

    /** As {@link #tryReadBigDecimal(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<BigDecimal> tryReadBigDecimal(CharSequence text) {
        return tryReadBigDecimal(text, 0, Formats.length(text));
    }

    /**
     * What {@link #readBigDecimal(CharSequence, int, int)} answers, and empty where it would refuse, NaN and the
     * infinities among them, with no exception made and no refusal called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public Optional<BigDecimal> tryReadBigDecimal(CharSequence text, int from, int to) {
        try {
            double value = toDouble(checks, text, from, to);
            return admits(value) && Double.isFinite(value) ? Optional.of(new BigDecimal(value)) : Optional.empty();
        } catch (Formats.Refused refused) {
            return Optional.empty();
        }
    }

    /** {@code parser}'s read of {@code [from, to)} to the format's type, a binary32 widened. */
    private double toDouble(NumberParser parser, CharSequence text, int from, int to) {
        boolean hex = hexPrefixed(text, from, to);
        if (binary32) {
            return hex ? parser.parseHexFloat32(text, from, to) : parser.parseBinary32(text, from, to);
        }
        return hex ? parser.parseHexFloat(text, from, to) : parser.parseDouble(text, from, to);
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
        double value = toDouble(written, text, 0, Formats.length(text));
        if (unbounded(value)) {
            throw writes.syntax(text, 0, Formats.length(text), Reason.NAN, 0);
        }
        Constraint broken = judge(value);
        if (broken != null) {
            throw Formats.constraint(writes, text, broken);
        }
        sink.append(text);
    }

    /**
     * Appends {@code value}'s text to {@code sink}, which {@link #readDouble} reads back to the same {@code double}:
     * under binary32 a {@code float}'s own fewest digits, where a {@code float} holds the value exactly. A NaN of any
     * sign or payload is written {@code .nan}, which reads back as {@link Double#NaN}.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link NumberParserException}, where the read would refuse the text or the value, or, under binary32, no
     *         {@code float} holds the value, by default a {@link NumberTextException} of
     *         {@link NumberTextException.Reason#WIDTH}
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, double value) {
        write(Objects.requireNonNull(sink, "sink"), value, writes);
    }

    /** As {@link #isWritable(double)}, of the {@code double} {@code value} widens to, as its write writes it. */
    public boolean isWritable(float value) {
        return isWritable((double) value);
    }

    /**
     * Whether a write of {@code value} would succeed: true exactly where the write would write it, and false where
     * its refusal would be called. No refusal is called and nothing
     * is written. The digits are made only where a bound on the text's length or its digits, or a refused exponent,
     * could refuse them; otherwise nothing is allocated.
     */
    public boolean isWritable(double value) {
        try {
            write(null, value, Formats.QUIET);
            return true;
        } catch (Formats.Refused refused) {
            return false;
        }
    }

    /**
     * Appends the text of {@code value}, where a value of the format's type holds it exactly, judged by its value and
     * not its scale: the text {@link #write(StringBuilder, double)} writes of that value, which
     * {@link #readBigDecimal} reads back to the same value, so {@code 0.50} is {@code 0.5} and
     * {@code 0.1000000000000000055511151231257827021181583404541015625} is {@code 0.1} under binary64.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link NumberParserException}, where the read would refuse the text or the value, or where no value of
     *         the type holds {@code value} exactly, {@code 0.1} among them, by default a {@link NumberTextException} of
     *         {@link NumberTextException.Reason#WIDTH}, handed nothing of the value
     * @throws NullPointerException if {@code sink} or {@code value} is null
     */
    public void write(StringBuilder sink, BigDecimal value) {
        write(Objects.requireNonNull(sink, "sink"), value, writes);
    }

    /**
     * Whether a write of {@code value} would succeed: true exactly where the write would write it, and false where
     * its refusal would be called. No refusal is called and nothing is written.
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

    private void write(StringBuilder sink, BigDecimal value, Formats.Refusals refusal) {
        Objects.requireNonNull(value, "value");
        double held = binary32 ? value.floatValue() : value.doubleValue();
        if (!Double.isFinite(held) || new BigDecimal(held).compareTo(value) != 0) {
            throw refusal.unwritable(NumberTextException.Reason.WIDTH);
        }
        writeFinite(sink, held, refusal);
    }

    /** The write of {@code value} through {@code refusal}, into {@code sink}, or into nothing where it is null. */
    private void write(StringBuilder sink, double value, Formats.Refusals refusal) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            writeSpecial(sink, value, refusal);
            return;
        }
        if (binary32 && !heldByFloat(value)) {
            throw refusal.unwritable(NumberTextException.Reason.WIDTH);
        }
        writeFinite(sink, value, refusal);
    }

    /** The write of {@code value}, finite and of the format's type, through {@code refusal}. */
    private void writeFinite(StringBuilder sink, double value, Formats.Refusals refusal) {
        NumberText text = sink == null && !textJudged ? null : text(value);
        int refused = text == null ? NumberScanner.MATCH : Formats.text(grammar, text);
        if (refused != NumberScanner.MATCH) {
            throw Formats.refused(grammar, refusal, text, refused);
        }
        Constraint broken = judge(value);
        if (broken != null) {
            // A check makes no text, and is spelled none: a caller's refusal is spelled the text a write makes.
            throw Formats.constraint(refusal, refusal.spells() ? (text == null ? text(value) : text).toString() : "",
                    broken);
        }
        if (sink != null) {
            text.appendTo(sink);
        }
    }

    /**
     * Appends {@code value}'s text to {@code sink}, which {@link #readFloat} reads back to the same {@code float}.
     * Under binary32 it is the {@code float}'s own fewest digits, so {@code 0.1f} is {@code 0.1}; under binary64 the
     * value is the {@code double} it widens to, written as {@link #write(StringBuilder, double)} writes it, so
     * {@code 0.1f} is {@code 0.10000000149011612}.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link NumberParserException}, where the read would refuse the text or the value
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, float value) {
        write(sink, (double) value);
    }

    /** The text a write of {@code value}, finite and of the format's type, appends. */
    private NumberText text(double value) {
        return binary32 ? NumberText.ofFloat((float) value, grammar.exponentRefused)
                : NumberText.ofDouble(value, grammar.exponentRefused);
    }

    private void writeSpecial(StringBuilder sink, double value, Formats.Refusals refusal) {
        boolean nan = Double.isNaN(value);
        String text = nan ? ".nan" : value > 0 ? ".inf" : "-.inf";
        int refused = Formats.special(grammar, text, nan ? grammar.nan : grammar.infinity);
        if (refused != NumberScanner.MATCH) {
            throw Formats.refused(grammar, refusal, text, refused, text.length());
        }
        if (unbounded(value)) {
            throw refusal.syntax(text, 0, text.length(), Reason.NAN, 0);
        }
        Constraint broken = judge(value);
        if (broken != null) {
            throw Formats.constraint(refusal, text, broken);
        }
        if (sink != null) {
            sink.append(text);
        }
    }

    /**
     * Whether {@code value} is a NaN under a bound: neither below a bound nor above one, so it is refused for what it
     * is, the syntax {@code NAN} at the number's start, as a format that reads no NaN refuses it, before any bound is
     * judged. The refusal of a bound is never handed a NaN.
     */
    private boolean unbounded(double value) {
        return bounded && Double.isNaN(value);
    }

    /** Whether a read admits {@code value}, of the format's type: no NaN under a bound, and no constraint broken. */
    private boolean admits(double value) {
        return !unbounded(value) && judge(value) == null;
    }

    /**
     * The first constraint {@code value}, a value of the format's type, breaks, in the order of {@link Constraint}'s
     * values, or null: the bounds, each a value of the type, then {@code refuseSubnormal}, a value of no zero below the
     * type's least normal magnitude, then {@code refuseNegativeZero}. A NaN breaks none: under a bound it is refused
     * before it is judged ({@link #unbounded}).
     */
    private Constraint judge(double value) {
        if (Double.isNaN(value)) {
            return null;
        }
        if (hasMin && !(value >= min)) {
            return Constraint.MIN;
        }
        if (hasExclusiveMin && !(value > exclusiveMin)) {
            return Constraint.EXCLUSIVE_MIN;
        }
        if (hasMax && !(value <= max)) {
            return Constraint.MAX;
        }
        if (hasExclusiveMax && !(value < exclusiveMax)) {
            return Constraint.EXCLUSIVE_MAX;
        }
        if (subnormalRefused && value != 0 && Math.abs(value) < (binary32 ? Float.MIN_NORMAL : Double.MIN_NORMAL)) {
            return Constraint.REFUSE_SUBNORMAL;
        }
        if (negativeZeroRefused && Double.doubleToRawLongBits(value) == Long.MIN_VALUE) {
            return Constraint.REFUSE_NEGATIVE_ZERO;
        }
        return null;
    }

    /**
     * What a read of a {@code FloatFormat} throws in place of a value it refuses: the format is built with one, and
     * throws what it answers, so that the caller owns the refusal's type and its wording. It is called only where a
     * read refuses, so a read of a primitive boxes nothing either way, and it answers the exception to throw, which
     * must not be null.
     *
     * <p>Each method is handed the text the read was given, the very sequence and not a copy, with the range read; then
     * the format, whose options a caller may read back; then why it refused and the figures of what was broken. The
     * sequence must not be retained past the call. An index is into the sequence, counted from its start and not from
     * {@code from}.
     */
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which the read cannot take, for {@code reason} at
         * {@code index}: a run of digits past a bound on digits as the syntax {@code CHARACTER} at its first digit
         * past the bound, and a {@code BigDecimal} read of NaN or an infinity the format reads as
         * {@code SPECIAL_VALUE} at {@code from}.
         */
        RuntimeException syntax(CharSequence text, int from, int to, FloatFormat format, Reason reason, int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, of {@code count} code points, whose length breaks
         * {@code constraint}, {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}, of the bound in force
         * {@code bound}.
         */
        RuntimeException length(CharSequence text, int from, int to, FloatFormat format, Constraint constraint,
                long count, long bound);

        /**
         * The exception for {@code [from, to)} of {@code text}, whose value breaks {@code constraint}, the first bound
         * it breaks in that order: {@link Constraint#MIN}, {@link Constraint#EXCLUSIVE_MIN}, {@link Constraint#MAX} or
         * {@link Constraint#EXCLUSIVE_MAX}. {@code bound} is that bound as the format judges by it, rounded once to its
         * width, a binary32 widened, as {@link FloatFormat#roundedMin()} answers it. It is never handed a NaN, which
         * under a bound is refused {@link Reason#NAN NAN} by {@link #syntax}, and compared with none.
         */
        RuntimeException bound(CharSequence text, int from, int to, FloatFormat format, Constraint constraint,
                double bound);

        /**
         * The exception for {@code [from, to)} of {@code text}, whose value breaks {@code constraint}, a constraint
         * with no figure. {@link Constraint#REFUSE_OVERFLOW}, a finite text that rounds to an infinity of the width,
         * is judged after the form and before the bounds, where {@link Builder#allowInfinity} is off whatever
         * {@link Builder#refuseOverflow} is, and where {@code refuseOverflow} is on: a caller that switches over the
         * options it set meets it without setting one. {@link Constraint#REFUSE_SUBNORMAL} and
         * {@link Constraint#REFUSE_NEGATIVE_ZERO} are judged after the bounds.
         */
        RuntimeException constraint(CharSequence text, int from, int to, FloatFormat format, Constraint constraint);

        /**
         * The exception for {@code [from, to)} of {@code text}, whose value a {@code float} read of a binary64 format
         * does not hold exactly, the limit {@link Limit#WIDTH}, which no option moves: {@code bound} is 32.
         * {@code index} is {@code from}, the number's first character: the fault is of the whole value, and the
         * library's exception names it as {@link NumberLimitException#index()}.
         */
        RuntimeException limit(CharSequence text, int from, int to, FloatFormat format, Limit limit, long bound,
                int index);

        /** The refusal that answers the library's exceptions, each with its figures and nothing of the text. */
        static ReadRefusal throwing() {
            return THROWING_READ;
        }
    }

    /**
     * What a write of a {@code FloatFormat} throws in place of a value it refuses: the format is built with one, and
     * throws what it answers. A write refuses where the format's read would refuse the text it writes, and the sink is
     * then as it was. It answers the exception to throw, which must not be null.
     *
     * <p>A method is handed text, not the value: of a write of a {@code String}, the caller's own; of a write of a
     * value, the text the write would have appended had it not refused, the fewest digits of the format's width, plain
     * with {@code refuseExponent}, and {@code .nan}, {@code .inf} or {@code -.inf} for a special value, whether or not
     * the format admits it. The bounds do not change it. That text is made only where this refusal is called, and never
     * by {@link #throwing()} or a check. An index is into the text handed, from 0. A length is handed no text. A value
     * no value of the width holds has no text of the format, and its limit is handed none.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, which the format's read would refuse for {@code reason} at {@code index}. Of
         * a finite value, a run of digits past a bound on digits, at the index the read of its text stops at. Of a
         * special value the format does not read, {@link Reason#NAN NAN} for NaN and {@link Reason#INFINITY INFINITY}
         * for an infinity, at 0; and of NaN where a bound is set, which compares no NaN, {@code NAN} at 0, handed
         * {@code .nan}. Of a {@code String}, the reason and the index the read of it gives.
         */
        RuntimeException syntax(CharSequence text, FloatFormat format, Reason reason, int index);

        /**
         * The exception for a text of {@code count} code points, which breaks {@code constraint},
         * {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}, of the bound in force {@code bound}.
         */
        RuntimeException length(FloatFormat format, Constraint constraint, long count, long bound);

        /**
         * The exception for {@code text}, whose value breaks {@code constraint}, a bound, as {@link ReadRefusal#bound}
         * is handed it: {@code bound} is that bound rounded to the width. It is never handed a NaN, which under a
         * bound is refused {@link Reason#NAN NAN} by {@link #syntax}, handed {@code .nan} at 0.
         */
        RuntimeException bound(CharSequence text, FloatFormat format, Constraint constraint, double bound);

        /**
         * The exception for {@code text}, whose value breaks {@code constraint}, {@link Constraint#REFUSE_SUBNORMAL}
         * or {@link Constraint#REFUSE_NEGATIVE_ZERO}, and of a {@code String}, {@link Constraint#REFUSE_OVERFLOW} too.
         */
        RuntimeException constraint(CharSequence text, FloatFormat format, Constraint constraint);

        /**
         * The exception for a value the form cannot spell, for {@code reason}: {@link NumberTextException.Reason#WIDTH}
         * where no value of the format's width holds it exactly, a {@code double} a binary32 format does not hold or a
         * {@code BigDecimal} the width does not hold. It is handed nothing of the value, since no text of the format
         * spells it; the width is the format's {@link FloatFormat#width()}. No write of a float format reaches a limit.
         */
        RuntimeException unwritable(FloatFormat format, NumberTextException.Reason reason);

        /** The refusal that answers the library's exceptions, each with its figures and nothing of the text. */
        static WriteRefusal throwing() {
            return THROWING_WRITE;
        }
    }

    /**
     * The options of a {@link FloatFormat}, each off or unset until given, and its refusals, each the library's until
     * given; an option given twice is the second. {@code min} and {@code exclusiveMin} are one or the other, and so are
     * {@code max} and {@code exclusiveMax}: {@link #build()} refuses both of either given.
     *
     * <p>Every option is judged at {@link #build()}, and not when given, so a value given and then given again is judged
     * as the second alone: {@code max(Double.NaN).max(2)} builds, of a {@code max} of 2. Where more than one option
     * would be refused, which is named is not promised: no order among the refusals at {@code build()} is, and it does
     * not follow the order in which the setters were called.
     */
    public static final class Builder {

        private boolean plusSign;
        private boolean leadingPoint;
        private boolean separators;
        private boolean radixPrefixes;
        private boolean leadingZeros;
        private boolean exponentRefused;
        private boolean nan;
        private boolean infinity;
        private boolean hexFloats;
        private boolean overflowRefused;
        private boolean subnormalRefused;
        private boolean negativeZeroRefused;
        private Long integerDigits;
        private Long decimalIntegerDigits;
        private Long fractionDigits;
        private Long minLength;
        private Long maxLength;
        private Width width = Width.BINARY64;
        /** Each bound as given, a {@code Double} or a {@code BigDecimal}, or null; rounded to the type at build. */
        private Number min;
        private Number exclusiveMin;
        private Number max;
        private Number exclusiveMax;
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
            copy.nan = nan;
            copy.infinity = infinity;
            copy.hexFloats = hexFloats;
            copy.overflowRefused = overflowRefused;
            copy.subnormalRefused = subnormalRefused;
            copy.negativeZeroRefused = negativeZeroRefused;
            copy.integerDigits = integerDigits;
            copy.decimalIntegerDigits = decimalIntegerDigits;
            copy.fractionDigits = fractionDigits;
            copy.minLength = minLength;
            copy.maxLength = maxLength;
            copy.width = width;
            copy.min = min;
            copy.exclusiveMin = exclusiveMin;
            copy.max = max;
            copy.exclusiveMax = exclusiveMax;
            copy.readRefusal = readRefusal;
            copy.writeRefusal = writeRefusal;
            return copy;
        }

        /**
         * The IEEE 754 type of the format's values, {@link Width#BINARY64} until given: the type a text and each bound
         * are rounded to, and the one the bounds, the overflow, a subnormal and a negative zero are judged in.
         */
        public Builder width(Width width) {
            this.width = Objects.requireNonNull(width, "width");
            return this;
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

        /** As {@link NumberGrammar.Builder#allowSeparators}, in a hex float's digits too. */
        public Builder allowSeparators(boolean allow) {
            separators = allow;
            return this;
        }

        /**
         * As {@link NumberGrammar.Builder#allowRadixPrefixes}: a based integer is read and rounded once to the nearest
         * value of the width, as a decimal's text is. No write of a value writes a prefix. It is not given with
         * {@link #allowHexFloats}: what a text that opens with {@code 0x} reads as under both is not settled.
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

        /**
         * Whether {@code .nan} is read, and NaN written. Off, it is refused as syntax, as a grammar refuses a special
         * value it does not allow. With {@link #allowInfinity} it is the grammar's {@code allowSpecialValues}.
         */
        public Builder allowNan(boolean allow) {
            nan = allow;
            return this;
        }

        /** Whether {@code .inf} and {@code .infinity} are read, signed or not, and the infinities written. */
        public Builder allowInfinity(boolean allow) {
            infinity = allow;
            return this;
        }

        /**
         * Whether a {@code hex-float} is read: {@code 0x1.8p3}, its {@code p} exponent required. A text that opens with
         * {@code 0x} after its sign is then read as one, and refused as one. A hex float's {@code p} is no decimal's
         * exponent, and {@link #refuseExponent} does not refuse it. None is written.
         */
        public Builder allowHexFloats(boolean allow) {
            hexFloats = allow;
            return this;
        }

        /**
         * Refuses a finite text that rounds to an infinity of the format's width, as the constraint
         * {@link Constraint#REFUSE_OVERFLOW}, where {@link #allowInfinity} would read it; off, it reads as that infinity
         * there. Without {@code allowInfinity} such a text is refused so whatever this is: a format that reads no
         * infinity answers none. It changes no write: no finite value's text overflows.
         */
        public Builder refuseOverflow(boolean refuse) {
            overflowRefused = refuse;
            return this;
        }

        /**
         * Refuses a subnormal value: one of no zero whose magnitude is below the least normal of the format's width,
         * {@link Float#MIN_NORMAL} for binary32 and {@link Double#MIN_NORMAL} for binary64, whatever the type read or
         * written, after the bounds. A text that rounds to zero is a zero, and no subnormal. A
         * read refuses one as the constraint {@link Constraint#REFUSE_SUBNORMAL}, and a write of one as well. Off
         * until given, which is the standard's reading.
         */
        public Builder refuseSubnormal(boolean refuse) {
            subnormalRefused = refuse;
            return this;
        }

        /**
         * Refuses a negative zero: {@code -0}, {@code -0.0}, {@code -0x0p0}, and a negative text that rounds to zero,
         * {@code -1e-999}, judged on the value read, after the bounds. A read refuses one as the constraint
         * {@link Constraint#REFUSE_NEGATIVE_ZERO}, and a write of {@code -0.0} as well. Off until given, which is the
         * standard's reading.
         */
        public Builder refuseNegativeZero(boolean refuse) {
            negativeZeroRefused = refuse;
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
         * As {@link NumberGrammar.Builder#maxLength}, 128 until given, and {@link FloatFormat#maxLengthCeiling()} at most.
         */
        public Builder maxLength(long codePoints) {
            maxLength = codePoints;
            return this;
        }

        /**
         * The least value admitted, rounded once at {@link #build()} to the nearest value of the format's type, ties to
         * even, straight from its exact value: {@code 0.1} under binary32 is the {@code float} nearest 0.1.
         */
        public Builder min(BigDecimal min) {
            this.min = Objects.requireNonNull(min, "min");
            return this;
        }

        /**
         * The least value admitted, finite: under binary64 this {@code double}, and under binary32 the {@code float}
         * nearest its exact value. A decimal written in code is then rounded twice, to a {@code double} and to a
         * {@code float}, which may differ from once: {@link #min(BigDecimal)} rounds it once. A NaN or an infinity
         * is refused at {@link #build()}.
         */
        public Builder min(double min) {
            this.min = min;
            return this;
        }

        /** The value every value admitted is greater than, rounded as {@link #min(BigDecimal)} is. */
        public Builder exclusiveMin(BigDecimal exclusiveMin) {
            this.exclusiveMin = Objects.requireNonNull(exclusiveMin, "exclusiveMin");
            return this;
        }

        /** The value every value admitted is greater than, finite, rounded as {@link #min(double)} is. */
        public Builder exclusiveMin(double exclusiveMin) {
            this.exclusiveMin = exclusiveMin;
            return this;
        }

        /** The greatest value admitted, rounded as {@link #min(BigDecimal)} is. */
        public Builder max(BigDecimal max) {
            this.max = Objects.requireNonNull(max, "max");
            return this;
        }

        /** The greatest value admitted, finite, rounded as {@link #min(double)} is. */
        public Builder max(double max) {
            this.max = max;
            return this;
        }

        /** The value every value admitted is less than, rounded as {@link #min(BigDecimal)} is. */
        public Builder exclusiveMax(BigDecimal exclusiveMax) {
            this.exclusiveMax = Objects.requireNonNull(exclusiveMax, "exclusiveMax");
            return this;
        }

        /** The value every value admitted is less than, finite, rounded as {@link #min(double)} is. */
        public Builder exclusiveMax(double exclusiveMax) {
            this.exclusiveMax = exclusiveMax;
            return this;
        }

        /**
         * {@code bound} rounded once to the nearest value of the width, as a {@code double}: a binary32 widened.
         *
         * @throws IllegalArgumentException where a {@code double} bound is NaN or an infinity, or a finite bound rounds
         *         to an infinity
         */
        double rounded(Number bound, String option) {
            if (bound instanceof Double given && !Double.isFinite(given)) {
                throw new IllegalArgumentException(option + " is " + given + ", which no decimal holds: allowInfinity "
                        + "and allowNan admit or refuse the special values");
            }
            boolean b32 = width == Width.BINARY32;
            double value = bound instanceof BigDecimal d ? b32 ? d.floatValue() : d.doubleValue()
                    : b32 ? (float) bound.doubleValue() : bound.doubleValue();
            if (Double.isInfinite(value)) {
                throw new IllegalArgumentException(option + " rounds to an infinity, past the greatest finite "
                        + (b32 ? "binary32" : "binary64"));
            }
            return value;
        }

        /** The next value of the width above {@code value}, or below it. */
        private double next(double value, boolean up) {
            if (width == Width.BINARY32) {
                return up ? Math.nextUp((float) value) : Math.nextDown((float) value);
            }
            return up ? Math.nextUp(value) : Math.nextDown(value);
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

        /** A bound given as a decimal, or null: a {@code double} given is within the size of a bound. */
        private static BigDecimal given(Number bound) {
            return bound instanceof BigDecimal decimal ? decimal : null;
        }

        /**
         * The format of these options and refusals.
         *
         * @throws IllegalArgumentException naming the options, where a grammar of them would not be built
         *         ({@link NumberGrammar.Builder#build()}), where {@code allowRadixPrefixes} and {@code allowHexFloats}
         *         are both given, where {@code min} and {@code exclusiveMin} are both given, or
         *         {@code max} and {@code exclusiveMax}, where a {@code BigDecimal} bound has more than 1,024 digits or a
         *         power of ten, its scale negated, outside -8,192 to 8,192, where a {@code double} bound is NaN or an
         *         infinity, where a finite bound rounds to an infinity of the width, or where the bounds, once rounded to
         *         the width, admit no value of it
         */
        public FloatFormat build() {
            if (radixPrefixes && hexFloats) {
                throw new IllegalArgumentException("allowRadixPrefixes and allowHexFloats are both set, and what a text"
                        + " that opens with 0x reads as under both is not settled");
            }
            NumberGrammar.Builder grammar = NumberGrammar.builder().allowPlusSign(plusSign)
                    .allowLeadingPoint(leadingPoint).allowSeparators(separators).allowRadixPrefixes(radixPrefixes)
                    .allowLeadingZeros(leadingZeros).refuseExponent(exponentRefused).specialValues(nan, infinity)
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
            if (min != null && exclusiveMin != null) {
                throw new IllegalArgumentException("min " + min + " and exclusiveMin " + exclusiveMin
                        + " are both set, and a lower bound is one or the other");
            }
            if (max != null && exclusiveMax != null) {
                throw new IllegalArgumentException("max " + max + " and exclusiveMax " + exclusiveMax
                        + " are both set, and an upper bound is one or the other");
            }
            // A bound past the size of a bound is refused, as every read's is, though it would round within the width.
            NumberConstraints.requireWithinSize("min", given(min));
            NumberConstraints.requireWithinSize("exclusiveMin", given(exclusiveMin));
            NumberConstraints.requireWithinSize("max", given(max));
            NumberConstraints.requireWithinSize("exclusiveMax", given(exclusiveMax));
            // The least and the greatest value of the type the bounds admit, each rounded to the type first.
            double least = Double.NEGATIVE_INFINITY;
            double greatest = Double.POSITIVE_INFINITY;
            if (min != null) {
                least = rounded(min, "min");
            }
            if (exclusiveMin != null) {
                double bound = rounded(exclusiveMin, "exclusiveMin");
                least = Math.max(least, next(bound, true));
            }
            if (max != null) {
                greatest = rounded(max, "max");
            }
            if (exclusiveMax != null) {
                double bound = rounded(exclusiveMax, "exclusiveMax");
                greatest = Math.min(greatest, next(bound, false));
            }
            if (least > greatest) {
                throw new IllegalArgumentException("the bounds leave no value of " + (width == Width.BINARY32
                        ? "binary32" : "binary64") + " between them, once rounded to it");
            }
            return new FloatFormat(this, grammar.build());
        }
    }
}
