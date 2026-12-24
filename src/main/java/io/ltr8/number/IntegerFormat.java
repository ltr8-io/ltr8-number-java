package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Objects;

/**
 * Reads an integer's text to a {@code byte}, a {@code short}, an {@code int}, a {@code long} or a {@link BigInteger},
 * and writes each back, under one set of options: from {@link #builder()}. Immutable, and as safe to share between
 * threads as the refusals it is built with; safe where it is given none.
 *
 * <p>Each read is named for the type it answers, {@code read} and the type's name, and each write is
 * {@code write(StringBuilder, value)}, overloaded by the value's type. A read takes a whole text or a range
 * {@code [begin, end)} of one. It reads RFC 8259's integer, {@code -} and digits with no leading zero, and what the
 * builder's switches add: a {@code +}, separators, a radix prefix, leading zeros, and with
 * {@link Builder#allowIntegralDecimals} a decimal whose value is an integer. A text of a length the options refuse is
 * refused first, then one that is no integer, then a value past the read's type, as the limit
 * {@link NumberLimitException.Limit#RANGE} whose bound is the end of that type's range it is past, and then a value
 * the bounds or the step refuse. A read of a {@code byte}, a {@code short}, an {@code int} or a {@code long} boxes
 * nothing, and refuses through the format's {@link ReadRefusal}.
 *
 * <p>A write appends the value's digits, and a {@code -} before a negative one, which every read of a type that holds
 * the value reads back to it. It refuses where such a read would refuse that text, through the format's
 * {@link WriteRefusal}, and the sink is then as it was: the bounds on the text's length and on its digits refuse a
 * text written as they refuse one read, and the bounds and the step judge the value.
 */
public final class IntegerFormat {

    private static final long LEAST_INT = Integer.MIN_VALUE;
    private static final long GREATEST_INT = Integer.MAX_VALUE;

    private final NumberGrammar grammar;
    /** Null where no bound and no step is set, so that such a format judges nothing. */
    private final Bounds bounds;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;
    /** Each a parser of the grammar with no constraint, whose {@code long} refusal names its own type's range. */
    private final NumberParser longs;
    private final NumberParser ints;
    private final NumberParser shorts;
    private final NumberParser bytes;

    private IntegerFormat(Builder builder, NumberGrammar grammar, Bounds bounds) {
        this.grammar = grammar;
        this.bounds = bounds;
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
        this.longs = NumberParser.builder(grammar).allowIntegralDecimals(builder.integralDecimals)
                .longRefusal(Formats.reading(readRefusal)).bigIntegerRefusal(Formats.reading(readRefusal)).build();
        this.ints = narrower(builder, grammar, LEAST_INT, GREATEST_INT);
        this.shorts = narrower(builder, grammar, Short.MIN_VALUE, Short.MAX_VALUE);
        this.bytes = narrower(builder, grammar, Byte.MIN_VALUE, Byte.MAX_VALUE);
    }

    private static NumberParser narrower(Builder builder, NumberGrammar grammar, long least, long greatest) {
        return NumberParser.builder(grammar).allowIntegralDecimals(builder.integralDecimals)
                .longRefusal(Formats.narrowing(builder.readRefusal, least, greatest)).build();
    }

    /** A builder of RFC 8259's integer, every switch off, no bound and no step, and every refusal the library's. */
    public static Builder builder() {
        return new Builder();
    }

    /** As {@link #readByte(CharSequence, int, int)}, of the whole of {@code text}. */
    public byte readByte(CharSequence text) {
        return readByte(text, 0, Formats.length(text));
    }

    /**
     * The {@code byte} {@code [begin, end)} of {@code text} names.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused or its value is past a {@code byte}'s range
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public byte readByte(CharSequence text, int begin, int end) {
        return (byte) narrow(bytes.parseLong(text, begin, end), text, begin, end, Byte.MIN_VALUE, Byte.MAX_VALUE);
    }

    /** As {@link #readShort(CharSequence, int, int)}, of the whole of {@code text}. */
    public short readShort(CharSequence text) {
        return readShort(text, 0, Formats.length(text));
    }

    /**
     * The {@code short} {@code [begin, end)} of {@code text} names.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused or its value is past a {@code short}'s range
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public short readShort(CharSequence text, int begin, int end) {
        return (short) narrow(shorts.parseLong(text, begin, end), text, begin, end, Short.MIN_VALUE,
                Short.MAX_VALUE);
    }

    /** As {@link #readInt(CharSequence, int, int)}, of the whole of {@code text}. */
    public int readInt(CharSequence text) {
        return readInt(text, 0, Formats.length(text));
    }

    /**
     * The {@code int} {@code [begin, end)} of {@code text} names.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused or its value is past an {@code int}'s range
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public int readInt(CharSequence text, int begin, int end) {
        return (int) narrow(ints.parseLong(text, begin, end), text, begin, end, LEAST_INT, GREATEST_INT);
    }

    /** As {@link #readLong(CharSequence, int, int)}, of the whole of {@code text}. */
    public long readLong(CharSequence text) {
        return readLong(text, 0, Formats.length(text));
    }

    /**
     * The {@code long} {@code [begin, end)} of {@code text} names.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused or its value is past a {@code long}'s range
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public long readLong(CharSequence text, int begin, int end) {
        long value = longs.parseLong(text, begin, end);
        Constraint broken = bounds == null ? null : bounds.judge(value);
        if (broken != null) {
            throw readRefusal.constraint(text, begin, end, broken, -1);
        }
        return value;
    }

    /** As {@link #readBigInteger(CharSequence, int, int)}, of the whole of {@code text}. */
    public BigInteger readBigInteger(CharSequence text) {
        return readBigInteger(text, 0, Formats.length(text));
    }

    /**
     * The {@link BigInteger} {@code [begin, end)} of {@code text} names. The grammar's {@code maxLength} holds the
     * digits of an integral decimal's value written out, as {@link NumberParser#parseBigInteger} holds them.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public BigInteger readBigInteger(CharSequence text, int begin, int end) {
        BigInteger value = longs.parseBigInteger(text, begin, end);
        Constraint broken = bounds == null ? null : bounds.judge(value);
        if (broken != null) {
            throw readRefusal.constraint(text, begin, end, broken, -1);
        }
        return value;
    }

    private long narrow(long value, CharSequence text, int begin, int end, long least, long greatest) {
        if (value < least || value > greatest) {
            throw readRefusal.limit(text, begin, end, Limit.RANGE, value < least ? least : greatest, begin);
        }
        Constraint broken = bounds == null ? null : bounds.judge(value);
        if (broken != null) {
            throw readRefusal.constraint(text, begin, end, broken, -1);
        }
        return value;
    }

    /** As {@link #write(StringBuilder, long)}. */
    public void write(StringBuilder sink, byte value) {
        writeLong(sink, value);
    }

    /** As {@link #write(StringBuilder, long)}. */
    public void write(StringBuilder sink, short value) {
        writeLong(sink, value);
    }

    /** As {@link #write(StringBuilder, long)}. */
    public void write(StringBuilder sink, int value) {
        writeLong(sink, value);
    }

    /**
     * Appends {@code value}'s digits to {@code sink}, a {@code -} before a negative one.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link NumberParserException}, where a read would refuse the text or the value
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, long value) {
        writeLong(sink, value);
    }

    private void writeLong(StringBuilder sink, long value) {
        Objects.requireNonNull(sink, "sink");
        int digits = 1;
        for (long rest = value / 10; rest != 0; rest /= 10) {
            digits++;
        }
        Formats.length(grammar, writeRefusal, digits + (value < 0 ? 1L : 0L));
        if (grammar.digitBounds && digits > grammar.integerDigits) {
            Formats.asRead(grammar, writeRefusal, Long.toString(value));
        }
        Constraint broken = bounds == null ? null : bounds.judge(value);
        if (broken != null) {
            throw writeRefusal.constraint(broken, -1);
        }
        sink.append(value);
    }

    /**
     * Appends {@code value}'s digits to {@code sink}, a {@code -} before a negative one. A value of more digits than the
     * grammar's {@code maxLength} is refused before its text is made.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link NumberParserException}, where a read would refuse the text or the value
     * @throws NullPointerException if {@code sink} or {@code value} is null
     */
    public void write(StringBuilder sink, BigInteger value) {
        Objects.requireNonNull(sink, "sink");
        // Past 4 bits a digit of the bound, the value is past 16^maxLength, and its digits past the bound.
        if (value.bitLength() > 4L * grammar.maxLength) {
            Formats.length(grammar, writeRefusal, Long.MAX_VALUE);
        }
        String text = value.toString();
        Formats.length(grammar, writeRefusal, text.length());
        if (grammar.digitBounds && text.length() - (value.signum() < 0 ? 1 : 0) > grammar.integerDigits) {
            Formats.asRead(grammar, writeRefusal, text);
        }
        Constraint broken = bounds == null ? null : value.bitLength() < Long.SIZE ? bounds.judge(value.longValue())
                : bounds.judge(value);
        if (broken != null) {
            throw writeRefusal.constraint(broken, -1);
        }
        sink.append(text);
    }

    /**
     * The bounds and the step, in integers: a {@code long} judged in {@code long} arithmetic, each option held as a
     * {@code long} where one holds it.
     */
    private static final class Bounds {

        private final BigInteger min;
        private final BigInteger exclusiveMin;
        private final BigInteger max;
        private final BigInteger exclusiveMax;
        private final BigInteger step;
        private final long minLong;
        private final long exclusiveMinLong;
        private final long maxLong;
        private final long exclusiveMaxLong;
        private final long stepLong;

        Bounds(BigInteger min, BigInteger exclusiveMin, BigInteger max, BigInteger exclusiveMax, BigInteger step) {
            this.min = min;
            this.exclusiveMin = exclusiveMin;
            this.max = max;
            this.exclusiveMax = exclusiveMax;
            this.step = step;
            this.minLong = asLong(min);
            this.exclusiveMinLong = asLong(exclusiveMin);
            this.maxLong = asLong(max);
            this.exclusiveMaxLong = asLong(exclusiveMax);
            this.stepLong = asLong(step);
        }

        private static boolean fits(BigInteger option) {
            return option.bitLength() < Long.SIZE;
        }

        private static long asLong(BigInteger option) {
            return option != null && fits(option) ? option.longValue() : 0;
        }

        /**
         * The first constraint {@code value} breaks, or null. An option past a {@code long}'s range is above or below
         * every {@code long}, by its sign, and a step past it divides none but zero.
         */
        Constraint judge(long value) {
            if (min != null && (fits(min) ? value < minLong : min.signum() > 0)) {
                return Constraint.MIN;
            }
            if (exclusiveMin != null && (fits(exclusiveMin) ? value <= exclusiveMinLong : exclusiveMin.signum() > 0)) {
                return Constraint.EXCLUSIVE_MIN;
            }
            if (max != null && (fits(max) ? value > maxLong : max.signum() < 0)) {
                return Constraint.MAX;
            }
            if (exclusiveMax != null && (fits(exclusiveMax) ? value >= exclusiveMaxLong : exclusiveMax.signum() < 0)) {
                return Constraint.EXCLUSIVE_MAX;
            }
            if (step != null && (fits(step) ? value % stepLong != 0 : value != 0)) {
                return Constraint.MULTIPLE_OF;
            }
            return null;
        }

        Constraint judge(BigInteger value) {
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
            return step != null && value.remainder(step).signum() != 0 ? Constraint.MULTIPLE_OF : null;
        }
    }

    /**
     * The options of an {@link IntegerFormat}, each off or unset until given, and its refusals, each the library's
     * until given; an option given twice is the second. {@code min} and {@code exclusiveMin} may both be set, and so may
     * {@code max} and {@code exclusiveMax}: each is judged, and a value that breaks one is refused for that one.
     */
    public static final class Builder {

        private boolean plusSign;
        private boolean separators;
        private boolean radixPrefixes;
        private boolean leadingZeros;
        private boolean integralDecimals;
        private Integer integerDigits;
        private int minLength;
        private int maxLength = NumberGrammar.DEFAULT_MAX_LENGTH;
        private BigInteger min;
        private BigInteger exclusiveMin;
        private BigInteger max;
        private BigInteger exclusiveMax;
        private BigInteger multipleOf;
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /** As {@link NumberGrammar.Builder#allowPlusSign}. */
        public Builder allowPlusSign(boolean allow) {
            plusSign = allow;
            return this;
        }

        /** As {@link NumberGrammar.Builder#allowSeparators}. */
        public Builder allowSeparators(boolean allow) {
            separators = allow;
            return this;
        }

        /** As {@link NumberGrammar.Builder#allowRadixPrefixes}. */
        public Builder allowRadixPrefixes(boolean allow) {
            radixPrefixes = allow;
            return this;
        }

        /** As {@link NumberGrammar.Builder#allowLeadingZeros}. */
        public Builder allowLeadingZeros(boolean allow) {
            leadingZeros = allow;
            return this;
        }

        /**
         * As {@link NumberParser.Builder#allowIntegralDecimals}: a decimal whose value is an integer, {@code 1.0} or
         * {@code 1e3}, is read as that integer. It changes no write.
         */
        public Builder allowIntegralDecimals(boolean allow) {
            integralDecimals = allow;
            return this;
        }

        /** As {@link NumberGrammar.Builder#maxIntegerDigits}. */
        public Builder maxIntegerDigits(int digits) {
            integerDigits = digits;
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
        public Builder min(long min) {
            return min(BigInteger.valueOf(min));
        }

        /** The least value admitted. */
        public Builder min(BigInteger min) {
            this.min = Objects.requireNonNull(min, "min");
            return this;
        }

        /** The value every value admitted is greater than. */
        public Builder exclusiveMin(long exclusiveMin) {
            return exclusiveMin(BigInteger.valueOf(exclusiveMin));
        }

        /** The value every value admitted is greater than. */
        public Builder exclusiveMin(BigInteger exclusiveMin) {
            this.exclusiveMin = Objects.requireNonNull(exclusiveMin, "exclusiveMin");
            return this;
        }

        /** The greatest value admitted. */
        public Builder max(long max) {
            return max(BigInteger.valueOf(max));
        }

        /** The greatest value admitted. */
        public Builder max(BigInteger max) {
            this.max = Objects.requireNonNull(max, "max");
            return this;
        }

        /** The value every value admitted is less than. */
        public Builder exclusiveMax(long exclusiveMax) {
            return exclusiveMax(BigInteger.valueOf(exclusiveMax));
        }

        /** The value every value admitted is less than. */
        public Builder exclusiveMax(BigInteger exclusiveMax) {
            this.exclusiveMax = Objects.requireNonNull(exclusiveMax, "exclusiveMax");
            return this;
        }

        /** Admits only a multiple of {@code multipleOf}, which is greater than zero. */
        public Builder multipleOf(long multipleOf) {
            return multipleOf(BigInteger.valueOf(multipleOf));
        }

        /** Admits only a multiple of {@code multipleOf}, which is greater than zero. */
        public Builder multipleOf(BigInteger multipleOf) {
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
         *         ({@link NumberGrammar.Builder#build()}), where a bound or the step has more than 1,024 digits, where
         *         {@code multipleOf} is not greater than zero, or where the options admit no value
         */
        public IntegerFormat build() {
            NumberGrammar.Builder grammar = NumberGrammar.builder().allowPlusSign(plusSign)
                    .allowSeparators(separators).allowRadixPrefixes(radixPrefixes).allowLeadingZeros(leadingZeros)
                    .minLength(minLength).maxLength(maxLength);
            if (integerDigits != null) {
                grammar.maxIntegerDigits(integerDigits);
            }
            Formats.step(decimal(min), decimal(exclusiveMin), decimal(max), decimal(exclusiveMax), decimal(multipleOf));
            BigInteger least = tighter(min, exclusiveMin == null ? null : exclusiveMin.add(BigInteger.ONE), 1);
            BigInteger greatest = tighter(max, exclusiveMax == null ? null : exclusiveMax.subtract(BigInteger.ONE), -1);
            if (least != null && greatest != null && least.compareTo(greatest) > 0) {
                throw new IllegalArgumentException("the bounds leave no integer between them");
            }
            Bounds bounds = min == null && exclusiveMin == null && max == null && exclusiveMax == null
                    && multipleOf == null ? null : new Bounds(min, exclusiveMin, max, exclusiveMax, multipleOf);
            return new IntegerFormat(this, grammar.build(), bounds);
        }

        private static BigInteger tighter(BigInteger a, BigInteger b, int sign) {
            return a == null ? b : b == null || a.compareTo(b) * sign >= 0 ? a : b;
        }

        private static BigDecimal decimal(BigInteger option) {
            return option == null ? null : new BigDecimal(option);
        }
    }
}
