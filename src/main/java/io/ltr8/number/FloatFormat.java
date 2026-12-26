package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Reads a number's text to the nearest {@code float} or {@code double}, and writes each back, under one set of
 * options: from {@link #builder()}. Immutable, and as safe to share between threads as the refusals it is built with;
 * safe where it is given none.
 *
 * <p>{@link #readFloat} and {@link #readDouble} each read every spelling the options admit: RFC 8259's {@code number};
 * what the builder's switches add or take away, a {@code +}, a leading point, separators, leading zeros, no exponent;
 * {@code .nan} with {@link Builder#allowNan}, {@code .inf} and {@code .infinity}, signed or not, with
 * {@link Builder#allowInfinity}; and a {@code hex-float} with {@link Builder#allowHexFloats}, where the text opens with
 * {@code 0x} after its sign. Each rounds once from the text's exact value to the nearest of its type, ties to even, a
 * {@code float} never through a {@code double}, as {@link NumberParser}'s reads do; {@link Builder#refuseOverflow}
 * refuses a finite text that rounds to an infinity. A value read is judged against the bounds, each a {@code double},
 * as a value of its type: {@code 0.1} is within a {@code max} of {@code 0.1}, and so is every text that rounds to
 * the same {@code double}. NaN breaks every bound. {@link Builder#refuseSubnormal} and
 * {@link Builder#refuseNegativeZero} refuse a subnormal and a negative zero, judged on the value as its type holds it,
 * after the bounds. A read boxes nothing, and refuses through the format's {@link ReadRefusal}.
 *
 * <p>{@link #write(StringBuilder, double)} and {@link #write(StringBuilder, float)} append the fewest digits that read
 * back to the same value, the nearest it of those, and of two as near the one whose last digit is even, laid out as
 * ECMAScript lays out a number: plain where the power of ten of the first digit is -6 to 20, and otherwise with an
 * exponent, {@code 1e+21}, {@code 1e-7}; always plain where the exponent is refused. A negative zero is {@code -0}, NaN
 * {@code .nan} and the infinities {@code .inf} and {@code -.inf}. No hex float is written. A write refuses where the
 * read would refuse that text, through the format's {@link WriteRefusal}, and the sink is then as it was.
 *
 * <p>{@link #readString} judges a text as the read of a {@code double} does and answers it as given, and
 * {@link #write(StringBuilder, String)} appends a text as given where that read admits it: the one write that may
 * write a spelling the switches admit beyond the standard's. {@link #isValid} answers whether that read admits a
 * text, and each {@code tryRead} read answers its read's value or empty; neither makes an exception or calls a
 * refusal for a text refused.
 */
public final class FloatFormat {

    private final NumberGrammar grammar;
    private final boolean hexFloats;
    private final boolean hasMin;
    private final double min;
    private final boolean hasExclusiveMin;
    private final double exclusiveMin;
    private final boolean hasMax;
    private final double max;
    private final boolean hasExclusiveMax;
    private final double exclusiveMax;
    private final boolean subnormalRefused;
    private final boolean negativeZeroRefused;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;
    private final NumberParser floats;
    /**
     * Two parsers of the same reading whose refusals answer 0 and 1 and throw nothing, and so tell a refused text from
     * one of the value 0 with no exception made: the check and the try reads.
     */
    private final NumberParser checks;
    private final NumberParser checksAgain;
    /** A parser of the same reading whose refusals answer what {@link #writeRefusal} does: a write of a text. */
    private final NumberParser written;

    private FloatFormat(Builder builder, NumberGrammar grammar) {
        this.grammar = grammar;
        this.hexFloats = builder.hexFloats;
        this.hasMin = builder.hasMin;
        this.min = builder.min;
        this.hasExclusiveMin = builder.hasExclusiveMin;
        this.exclusiveMin = builder.exclusiveMin;
        this.hasMax = builder.hasMax;
        this.max = builder.max;
        this.hasExclusiveMax = builder.hasExclusiveMax;
        this.exclusiveMax = builder.exclusiveMax;
        this.subnormalRefused = builder.subnormalRefused;
        this.negativeZeroRefused = builder.negativeZeroRefused;
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
        this.floats = NumberParser.builder(grammar).refuseOverflow(builder.overflowRefused)
                .doubleRefusal(Formats.reading(readRefusal)).floatRefusal(Formats.reading(readRefusal)).build();
        this.checks = NumberParser.builder(grammar).refuseOverflow(builder.overflowRefused)
                .doubleRefusal(Formats.answering(0.0)).floatRefusal(Formats.answering(0.0f)).build();
        this.checksAgain = NumberParser.builder(grammar).refuseOverflow(builder.overflowRefused)
                .doubleRefusal(Formats.answering(1.0)).floatRefusal(Formats.answering(1.0f)).build();
        this.written = NumberParser.builder(grammar).refuseOverflow(builder.overflowRefused)
                .doubleRefusal(Formats.reading(Formats.asWritten(writeRefusal))).build();
    }

    /** A builder of RFC 8259's {@code number}, every switch off, no bound, and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    /** As {@link #readFloat(CharSequence, int, int)}, of the whole of {@code text}. */
    public float readFloat(CharSequence text) {
        return readFloat(text, 0, Formats.length(text));
    }

    /**
     * The {@code float} nearest the value {@code [begin, end)} of {@code text} names.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused or its value is outside the bounds
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public float readFloat(CharSequence text, int begin, int end) {
        float value = hexPrefixed(text, begin, end) ? floats.parseHexFloat32(text, begin, end)
                : floats.parseBinary32(text, begin, end);
        Constraint broken = judge(value);
        if (broken != null) {
            throw readRefusal.constraint(text, begin, end, broken, -1);
        }
        return value;
    }

    /** As {@link #readDouble(CharSequence, int, int)}, of the whole of {@code text}. */
    public double readDouble(CharSequence text) {
        return readDouble(text, 0, Formats.length(text));
    }

    /**
     * The {@code double} nearest the value {@code [begin, end)} of {@code text} names.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused or its value is outside the bounds
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public double readDouble(CharSequence text, int begin, int end) {
        double value = hexPrefixed(text, begin, end) ? floats.parseHexFloat(text, begin, end)
                : floats.parseDouble(text, begin, end);
        Constraint broken = judge(value);
        if (broken != null) {
            throw readRefusal.constraint(text, begin, end, broken, -1);
        }
        return value;
    }

    /**
     * Whether the format reads hex floats and {@code [begin, end)} opens as one does, {@code 0x} after an optional sign:
     * the hex float's own grammar then judges it, so that its refusal is the hex float's.
     */
    private boolean hexPrefixed(CharSequence text, int begin, int end) {
        if (!hexFloats) {
            return false;
        }
        Objects.checkFromToIndex(begin, end, Formats.length(text));
        int i = begin;
        if (i < end && (NumberScanner.charAt(text, i) == '-' || NumberScanner.charAt(text, i) == '+')) {
            i++;
        }
        return i + 1 < end && NumberScanner.charAt(text, i) == '0' && NumberScanner.charAt(text, i + 1) == 'x';
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [begin, end)} of {@code text}, as written, where {@link #readDouble} admits it: judged by every
     * option, and answered as text and not as a number. A whole {@code String} is answered itself.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where {@link #readDouble} refuses the text
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public String readString(CharSequence text, int begin, int end) {
        readDouble(text, begin, end);
        return Formats.string(text, begin, end);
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
    public Optional<String> tryReadString(CharSequence text, int begin, int end) {
        return isValid(text, begin, end) ? Optional.of(Formats.string(text, begin, end)) : Optional.empty();
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the whole of {@code text}. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, Formats.length(text));
    }

    /**
     * Whether {@link #readDouble} admits {@code [begin, end)} of {@code text}, the bounds judged on the {@code double}
     * it rounds to. It makes no exception, and calls no refusal, for a text refused.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public boolean isValid(CharSequence text, int begin, int end) {
        double value = toDouble(checks, text, begin, end);
        return admitted(value, text, begin, end) && judge(value) == null;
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
    public OptionalDouble tryReadFloat(CharSequence text, int begin, int end) {
        boolean hex = hexPrefixed(text, begin, end);
        float value = hex ? checks.parseHexFloat32(text, begin, end) : checks.parseBinary32(text, begin, end);
        // 0 is every refusal's answer as well as a value's; the second parser's refusals answer 1.
        boolean admitted = Float.floatToRawIntBits(value) != 0 || Float.floatToRawIntBits(hex
                ? checksAgain.parseHexFloat32(text, begin, end) : checksAgain.parseBinary32(text, begin, end)) == 0;
        return admitted && judge(value) == null ? OptionalDouble.of(value) : OptionalDouble.empty();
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
    public OptionalDouble tryReadDouble(CharSequence text, int begin, int end) {
        double value = toDouble(checks, text, begin, end);
        return admitted(value, text, begin, end) && judge(value) == null ? OptionalDouble.of(value)
                : OptionalDouble.empty();
    }

    private double toDouble(NumberParser parser, CharSequence text, int begin, int end) {
        return hexPrefixed(text, begin, end) ? parser.parseHexFloat(text, begin, end)
                : parser.parseDouble(text, begin, end);
    }

    /** Whether {@link #checks}' read of {@code [begin, end)}, which answered {@code value}, admitted it. */
    private boolean admitted(double value, CharSequence text, int begin, int end) {
        // 0 is every refusal's answer as well as a value's, -0 apart; the second parser's refusals answer 1.
        return Double.doubleToRawLongBits(value) != 0
                || Double.doubleToRawLongBits(toDouble(checksAgain, text, begin, end)) == 0;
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
        Constraint broken = judge(value);
        if (broken != null) {
            throw writeRefusal.constraint(broken, -1);
        }
        sink.append(text);
    }

    /**
     * Appends {@code value}'s text to {@code sink}, which {@link #readDouble} reads back to the same {@code double}.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link NumberParserException}, where the read would refuse the text or the value
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, double value) {
        Objects.requireNonNull(sink, "sink");
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            writeSpecial(sink, value);
            return;
        }
        NumberText text = NumberText.ofDouble(value, grammar.exponentRefused);
        Formats.text(grammar, writeRefusal, text);
        Constraint broken = judge(value);
        if (broken != null) {
            throw writeRefusal.constraint(broken, -1);
        }
        text.appendTo(sink);
    }

    /**
     * Appends {@code value}'s text to {@code sink}, which {@link #readFloat} reads back to the same {@code float}: its
     * own fewest digits, so {@code 0.1f} is {@code 0.1}, and not the digits of the {@code double} it widens to.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link NumberParserException}, where the read would refuse the text or the value
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, float value) {
        Objects.requireNonNull(sink, "sink");
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            writeSpecial(sink, value);
            return;
        }
        NumberText text = NumberText.ofFloat(value, grammar.exponentRefused);
        Formats.text(grammar, writeRefusal, text);
        Constraint broken = judge(value);
        if (broken != null) {
            throw writeRefusal.constraint(broken, -1);
        }
        text.appendTo(sink);
    }

    private void writeSpecial(StringBuilder sink, double value) {
        boolean nan = Double.isNaN(value);
        String text = nan ? ".nan" : value > 0 ? ".inf" : "-.inf";
        Formats.special(grammar, writeRefusal, text, nan ? grammar.nan : grammar.infinity);
        Constraint broken = judge(value);
        if (broken != null) {
            throw writeRefusal.constraint(broken, -1);
        }
        sink.append(text);
    }

    /** As {@link #judge(double, double)}, of a {@code double}. */
    private Constraint judge(double value) {
        return judge(value, Double.MIN_NORMAL);
    }

    /**
     * As {@link #judge(double, double)}, of a {@code float}: its bounds judged as the {@code double} it widens to, which
     * holds it exactly, and its subnormal by a {@code float}'s least normal.
     */
    private Constraint judge(float value) {
        return judge(value, Float.MIN_NORMAL);
    }

    /**
     * The first constraint {@code value} breaks, in the order of {@link Constraint}'s values, or null: the bounds,
     * then {@code refuseSubnormal}, a value of no zero below {@code leastNormal}, its type's least normal magnitude,
     * then {@code refuseNegativeZero}.
     */
    private Constraint judge(double value, double leastNormal) {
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
        if (subnormalRefused && value != 0 && Math.abs(value) < leastNormal) {
            return Constraint.REFUSE_SUBNORMAL;
        }
        if (negativeZeroRefused && Double.doubleToRawLongBits(value) == Long.MIN_VALUE) {
            return Constraint.REFUSE_NEGATIVE_ZERO;
        }
        return null;
    }

    /**
     * The options of a {@link FloatFormat}, each off or unset until given, and its refusals, each the library's until
     * given; an option given twice is the second. {@code min} and {@code exclusiveMin} may both be set, and so may
     * {@code max} and {@code exclusiveMax}: each is judged, and a value that breaks one is refused for that one.
     */
    public static final class Builder {

        private boolean plusSign;
        private boolean leadingPoint;
        private boolean separators;
        private boolean leadingZeros;
        private boolean exponentRefused;
        private boolean nan;
        private boolean infinity;
        private boolean hexFloats;
        private boolean overflowRefused;
        private boolean subnormalRefused;
        private boolean negativeZeroRefused;
        private Integer integerDigits;
        private Integer decimalIntegerDigits;
        private Integer fractionDigits;
        private int minLength;
        private int maxLength = NumberGrammar.DEFAULT_MAX_LENGTH;
        private boolean hasMin;
        private double min;
        private boolean hasExclusiveMin;
        private double exclusiveMin;
        private boolean hasMax;
        private double max;
        private boolean hasExclusiveMax;
        private double exclusiveMax;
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

        /** As {@link NumberGrammar.Builder#allowSeparators}, in a hex float's digits too. */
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

        /** As {@link NumberParser.Builder#refuseOverflow}. It changes no write: no finite value's text overflows. */
        public Builder refuseOverflow(boolean refuse) {
            overflowRefused = refuse;
            return this;
        }

        /**
         * Refuses a subnormal value: one of no zero whose magnitude is below its type's least normal,
         * {@link Float#MIN_NORMAL} for a {@code float} and {@link Double#MIN_NORMAL} for a {@code double}, judged on
         * the value as its type holds it, after the bounds. A text that rounds to zero is a zero, and no subnormal. A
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

        /** The least value admitted, not NaN. */
        public Builder min(double min) {
            this.min = notNaN(min, "min");
            hasMin = true;
            return this;
        }

        /** The value every value admitted is greater than, not NaN. */
        public Builder exclusiveMin(double exclusiveMin) {
            this.exclusiveMin = notNaN(exclusiveMin, "exclusiveMin");
            hasExclusiveMin = true;
            return this;
        }

        /** The greatest value admitted, not NaN. */
        public Builder max(double max) {
            this.max = notNaN(max, "max");
            hasMax = true;
            return this;
        }

        /** The value every value admitted is less than, not NaN. */
        public Builder exclusiveMax(double exclusiveMax) {
            this.exclusiveMax = notNaN(exclusiveMax, "exclusiveMax");
            hasExclusiveMax = true;
            return this;
        }

        private static double notNaN(double bound, String option) {
            if (Double.isNaN(bound)) {
                throw new IllegalArgumentException(option + " is NaN, which bounds nothing");
            }
            return bound;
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
         *         ({@link NumberGrammar.Builder#build()}), or where the bounds admit no value
         */
        public FloatFormat build() {
            NumberGrammar.Builder grammar = NumberGrammar.builder().allowPlusSign(plusSign)
                    .allowLeadingPoint(leadingPoint).allowSeparators(separators).allowLeadingZeros(leadingZeros)
                    .refuseExponent(exponentRefused).specialValues(nan, infinity).minLength(minLength)
                    .maxLength(maxLength);
            if (integerDigits != null) {
                grammar.maxIntegerDigits(integerDigits);
            }
            if (decimalIntegerDigits != null) {
                grammar.maxDecimalIntegerDigits(decimalIntegerDigits);
            }
            if (fractionDigits != null) {
                grammar.maxFractionDigits(fractionDigits);
            }
            boolean lowerExclusive = hasExclusiveMin && (!hasMin || exclusiveMin >= min);
            boolean upperExclusive = hasExclusiveMax && (!hasMax || exclusiveMax <= max);
            boolean hasLower = hasMin || hasExclusiveMin;
            boolean hasUpper = hasMax || hasExclusiveMax;
            double lower = lowerExclusive ? exclusiveMin : min;
            double upper = upperExclusive ? exclusiveMax : max;
            if (hasLower && hasUpper && (lower > upper || lower == upper && (lowerExclusive || upperExclusive))) {
                throw new IllegalArgumentException("the bounds leave no value between them");
            }
            return new FloatFormat(this, grammar.build());
        }
    }
}
