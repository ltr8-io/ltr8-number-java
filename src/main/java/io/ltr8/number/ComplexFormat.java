package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberGrammar.Rule;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads a {@code complex}'s text to a {@link Complex}, each part a {@link BigDecimal} with its scale as written, and
 * writes one back, under one set of options: from {@link #builder()}. Nothing is rounded, either way. Immutable, and
 * as safe to share between threads as the refusals it is built with; safe where it is given none.
 *
 * <p>{@link #readComplex} reads {@code complex = [lead-sign] magnitude sign magnitude imag-unit / [lead-sign]
 * magnitude imag-unit}, the unit {@code i} or {@code j}, and what the builder's switches add or take away: a leading
 * {@code +}, a leading point, separators, leading zeros, and no exponent with {@link Builder#refuseExponent}. They
 * are given once, and reach both parts. A text of a length the options refuse is refused first, then one that is no
 * {@code complex}, as the grammar refuses it, and then a part its {@link Component} refuses, the real part first. A
 * text with no imaginary unit is no {@code complex}, and is refused. A text of the imaginary part alone has a real
 * part of zero, of scale 0. Each part is read as {@link DecimalFormat} reads a decimal: a zero's scale is 0 to
 * 6,176, and a part whose first digit's power of ten is outside decimal128's is refused as the limit
 * {@link NumberLimitException.Limit#EXPONENT}, the whole number with it.
 *
 * <p>{@link #write} appends the real part, the imaginary part's sign, {@code +} or {@code -}, its magnitude, and
 * {@code i}, each part laid out as {@link DecimalFormat} lays out a decimal, its scale kept: {@code 3+4i},
 * {@code 0.50-0.25i}, {@code 1e+3+0i}. Both parts are always written, and a zero imaginary part as {@code +0}. A
 * write refuses where the read would refuse that text, through the format's {@link WriteRefusal}, and the sink is then
 * as it was. With {@code refuseExponent}, or for {@link Component#INTEGER}, a part of a negative scale is written with
 * its zeros, and reads back as the same number of scale 0.
 *
 * <p>A caller's own type is read by a {@link ComplexValue} given at the read, which is handed the two parts the read
 * admits, and written by its parts, two {@link BigDecimal}s or two {@code long}s. The value changes what is made of
 * a number read, and nothing of what is admitted or refused.
 *
 * <p>{@link #readString} judges a text as the read of a {@link Complex} does and answers it as given, and
 * {@link #write(StringBuilder, String)} appends a text as given where that read admits it: the one write that may
 * write a spelling the switches admit beyond the standard's. {@link #isValid} answers whether that read admits a
 * text, and each {@code tryRead} read answers its read's value or empty; neither makes an exception or calls a
 * refusal for a text refused.
 */
public final class ComplexFormat {

    /** What each part of a complex number is: the reading of its magnitude, and the value it is read to. */
    public enum Component {

        /**
         * An integer: a magnitude of digits alone, of scale 0. A part with a point or an exponent is refused as the
         * syntax {@link NumberSyntaxException.Reason#DECIMAL}, at the point or the exponent.
         */
        INTEGER,

        /** A decimal of any magnitude the grammar reads, its scale as written. TSON's {@code NUMBER}. */
        DECIMAL
    }

    /** A part's value where a refusal's sentinel stands in for it: only the limit {@code EXPONENT} gives it. */
    private static final BigDecimal PAST = new BigDecimal(java.math.BigInteger.ZERO, 0);

    private final NumberGrammar grammar;
    private final Component component;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;
    /** Reads one part, a magnitude, as a {@code number} of the same grammar and no bound on its length but the most. */
    private final NumberParser parts;
    /** The format's refusals as a read of its own text gives them to a write. */
    private final ReadRefusal asWritten;

    private ComplexFormat(Builder builder, NumberGrammar grammar) {
        this.grammar = grammar;
        this.component = builder.component;
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
        this.parts = NumberParser.builder(NumberGrammar.builder().allowLeadingPoint(builder.leadingPoint)
                .allowSeparators(builder.separators).allowLeadingZeros(builder.leadingZeros)
                .refuseExponent(builder.exponentRefused).maxLength(grammar.maxLength).build())
                .bigDecimalRefusal(new NumberRefusal<>() {
                    @Override
                    public BigDecimal syntax(CharSequence text, int begin, int end, Reason reason, int index) {
                        throw new AssertionError("the complex grammar has read the part");
                    }

                    @Override
                    public BigDecimal constraint(CharSequence text, int begin, int end, Constraint broken,
                                                 int bound) {
                        throw new AssertionError("a part has no bound but the whole number's length");
                    }

                    @Override
                    public BigDecimal limit(CharSequence text, int begin, int end, Limit limit, long bound,
                                            int index) {
                        return PAST;
                    }
                }).build();
        WriteRefusal written = writeRefusal;
        this.asWritten = Formats.asWritten(writeRefusal);
    }

    /** A builder of the hub's {@code complex}, every switch off, each part a {@link Component#DECIMAL}. */
    public static Builder builder() {
        return new Builder();
    }

    /** As {@link #readComplex(CharSequence, int, int)}, of the whole of {@code text}. */
    public Complex readComplex(CharSequence text) {
        return (Complex) read(text, 0, Formats.length(text), readRefusal, ComplexValue.complex());
    }

    /**
     * The {@link Complex} {@code [begin, end)} of {@code text} names, each part's scale as written.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text or a part is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public Complex readComplex(CharSequence text, int begin, int end) {
        return (Complex) read(text, begin, end, readRefusal, ComplexValue.complex());
    }

    /** As {@link #readComplex(CharSequence, int, int, ComplexValue)}, of the whole of {@code text}. */
    public <T> T readComplex(CharSequence text, ComplexValue<T> value) {
        return readComplex(text, 0, Formats.length(text), value);
    }

    /**
     * What {@code value} makes of the complex number {@code [begin, end)} of {@code text} names. The text and each
     * part are judged as {@link #readComplex(CharSequence)} judges them, and {@code value} is called only where they
     * admit it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text or a part is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code value} is null
     */
    @SuppressWarnings("unchecked")
    public <T> T readComplex(CharSequence text, int begin, int end, ComplexValue<T> value) {
        return (T) read(text, begin, end, readRefusal, Objects.requireNonNull(value, "value"));
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [begin, end)} of {@code text}, as written, where {@link #readComplex} admits it: judged by every
     * option, and answered as text and not as a number. A whole {@code String} is answered itself.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text or a part is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public String readString(CharSequence text, int begin, int end) {
        read(text, begin, end, readRefusal, Formats.NO_COMPLEX);
        return Formats.string(text, begin, end);
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the whole of {@code text}. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, Formats.length(text));
    }

    /**
     * Whether {@link #readComplex} admits {@code [begin, end)} of {@code text}. It makes no exception, and calls no
     * refusal, for a text refused.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public boolean isValid(CharSequence text, int begin, int end) {
        return read(text, begin, end, null, Formats.NO_COMPLEX) != Formats.FAULT;
    }

    /** As {@link #tryReadComplex(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<Complex> tryReadComplex(CharSequence text) {
        return tryReadComplex(text, 0, Formats.length(text));
    }

    /**
     * What {@link #readComplex(CharSequence, int, int)} answers, and empty where it would refuse, with no exception
     * made and no refusal called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public Optional<Complex> tryReadComplex(CharSequence text, int begin, int end) {
        return tryReadComplex(text, begin, end, ComplexValue.complex());
    }

    /** As {@link #tryReadComplex(CharSequence, int, int, ComplexValue)}, of the whole of {@code text}. */
    public <T> Optional<T> tryReadComplex(CharSequence text, ComplexValue<T> value) {
        return tryReadComplex(text, 0, Formats.length(text), value);
    }

    /**
     * What {@link #readComplex(CharSequence, int, int, ComplexValue)} answers, and empty where it would refuse or
     * {@code value} answers null, with no exception made and no refusal called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code value} is null
     */
    @SuppressWarnings("unchecked")
    public <T> Optional<T> tryReadComplex(CharSequence text, int begin, int end, ComplexValue<T> value) {
        Object read = read(text, begin, end, null, Objects.requireNonNull(value, "value"));
        return read == Formats.FAULT ? Optional.empty() : Optional.ofNullable((T) read);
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

    /**
     * The read, by {@code value}; where {@code refusal} is null, it throws nothing, and answers {@link Formats#FAULT}
     * for a text it would refuse.
     */
    private Object read(CharSequence text, int begin, int end, ReadRefusal refusal, ComplexValue<?> value) {
        int refused = grammar.refusal(Rule.COMPLEX, text, begin, end);
        if (refused != NumberScanner.MATCH) {
            if (refusal == null) {
                return Formats.FAULT;
            }
            throw Formats.refuse(grammar, refusal, text, begin, end, refused);
        }
        char first = NumberScanner.charAt(text, begin);
        int s = first == '-' || first == '+' ? begin + 1 : begin;
        // The sign between the parts is the first + or - that follows no exponent's e.
        int between = -1;
        for (int i = s; i < end - 1; i++) {
            char c = NumberScanner.charAt(text, i);
            if ((c == '+' || c == '-') && !isExponent(NumberScanner.charAt(text, i - 1))) {
                between = i;
                break;
            }
        }
        boolean realNegative = between >= 0 && first == '-';
        int imaginaryFrom = between < 0 ? s : between + 1;
        boolean imaginaryNegative = between < 0 ? first == '-' : NumberScanner.charAt(text, between) == '-';
        if (component == Component.INTEGER) {
            long real = between < 0 ? 0 : integer(text, begin, end, s, between, realNegative, refusal);
            long imaginary = real == FAULTED ? FAULTED
                    : integer(text, begin, end, imaginaryFrom, end - 1, imaginaryNegative, refusal);
            if (real == FAULTED || imaginary == FAULTED) {
                return Formats.FAULT;
            }
            if (real <= 0 && imaginary <= 0) {
                return value.of(realNegative ? real : -real, imaginaryNegative ? imaginary : -imaginary);
            }
        }
        BigDecimal real = between < 0 ? BigDecimal.ZERO : part(text, begin, end, s, between, realNegative, refusal);
        if (real == PAST) {
            return Formats.FAULT;
        }
        BigDecimal imaginary = part(text, begin, end, imaginaryFrom, end - 1, imaginaryNegative, refusal);
        return imaginary == PAST ? Formats.FAULT : value.of(real, imaginary);
    }

    /** What {@link #integer} answers, where it is given no refusal, for a part it would refuse. */
    private static final long FAULTED = 2;

    /**
     * The negated digits of an integer component's part {@code [from, to)}, refused as {@code DECIMAL} where it has a
     * point or an exponent; 1 where its value, of the sign {@code negative} gives, is past a {@code long}'s range;
     * {@link #FAULTED} where it would be refused and {@code refusal} is null.
     */
    private static long integer(CharSequence text, int begin, int end, int from, int to, boolean negative,
            ReadRefusal refusal) {
        for (int i = from; i < to; i++) {
            char c = NumberScanner.charAt(text, i);
            if (c == '.' || isExponent(c)) {
                if (refusal == null) {
                    return FAULTED;
                }
                throw refusal.syntax(text, begin, end, Reason.DECIMAL, i);
            }
        }
        long digits = Formats.negatedDigits(text, from, to);
        return digits == Long.MIN_VALUE && !negative ? 1 : digits;
    }

    private static boolean isExponent(char c) {
        return c == 'e' || c == 'E';
    }

    /**
     * The part {@code [from, to)} of the number {@code [begin, end)}, an unsigned magnitude the grammar has read;
     * {@link #PAST} where it would be refused and {@code refusal} is null.
     */
    private BigDecimal part(CharSequence text, int begin, int end, int from, int to, boolean negative,
            ReadRefusal refusal) {
        if (component == Component.INTEGER) {
            for (int i = from; i < to; i++) {
                char c = NumberScanner.charAt(text, i);
                if (c == '.' || isExponent(c)) {
                    if (refusal == null) {
                        return PAST;
                    }
                    throw refusal.syntax(text, begin, end, Reason.DECIMAL, i);
                }
            }
        }
        BigDecimal value = parts.parseBigDecimal(text, from, to);
        if (value == PAST) {
            if (refusal == null) {
                return PAST;
            }
            int e = from;
            while (!isExponent(NumberScanner.charAt(text, e))) {
                e++;
            }
            throw refusal.limit(text, begin, end, Limit.EXPONENT, NumberParser.decimal128EndPast(text, from, e, to),
                    -1);
        }
        return negative ? value.negate() : value;
    }

    /**
     * Appends {@code value}'s text to {@code sink}, which {@link #readComplex} reads back to a complex number equal to
     * it.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link NumberParserException}, where the read would refuse the text or a part
     * @throws NullPointerException if {@code sink} or {@code value} is null
     */
    public void write(StringBuilder sink, Complex value) {
        write(sink, value.real(), value.imaginary());
    }

    /**
     * Appends the complex number {@code real} + {@code imaginary}i to {@code sink}, as
     * {@link #write(StringBuilder, Complex)} does: the write of a caller's own type of complex number.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link NumberParserException}, where the read would refuse the text or a part
     * @throws NullPointerException if {@code sink}, {@code real} or {@code imaginary} is null
     */
    public void write(StringBuilder sink, BigDecimal real, BigDecimal imaginary) {
        Objects.requireNonNull(sink, "sink");
        Objects.requireNonNull(real, "real");
        Objects.requireNonNull(imaginary, "imaginary");
        // Every text of a part writes each of its digits.
        if (real.precision() > grammar.maxLength || imaginary.precision() > grammar.maxLength) {
            Formats.length(grammar, writeRefusal, Long.MAX_VALUE);
        }
        NumberText realText = text(real);
        NumberText imaginaryText = text(imaginary.abs());
        long length = realText.length() + 1L + imaginaryText.length() + 1L;
        Formats.length(grammar, writeRefusal, length);
        if (refusable(real) || refusable(imaginary)) {
            String text = realText + (imaginary.signum() < 0 ? "-" : "+") + imaginaryText + "i";
            read(text, 0, text.length(), asWritten, Formats.NO_COMPLEX);
        }
        realText.appendTo(sink);
        sink.append(imaginary.signum() < 0 ? '-' : '+');
        imaginaryText.appendTo(sink);
        sink.append('i');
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
        read(text, 0, Formats.length(text), asWritten, Formats.NO_COMPLEX);
        sink.append(text);
    }

    /**
     * As {@link #write(StringBuilder, BigDecimal, BigDecimal)}, of two integer parts a {@code long} holds, which every
     * component reads: {@code 3-4i}. It refuses only a text of a length the options refuse, and allocates nothing.
     */
    public void write(StringBuilder sink, long real, long imaginary) {
        Objects.requireNonNull(sink, "sink");
        Formats.length(grammar, writeRefusal, Formats.characters(real) + Formats.characters(imaginary)
                + (imaginary < 0 ? 1L : 2L));
        sink.append(real);
        if (imaginary >= 0) {
            sink.append('+');
        }
        sink.append(imaginary).append('i');
    }

    /** The text of {@code part}, as a decimal format writes it: plain for an integer component. */
    private NumberText text(BigDecimal part) {
        long scale = part.scale();
        if (part.signum() == 0) {
            scale = Math.max(0, Math.min(scale, -NumberParser.LEAST_EXPONENT));
        }
        return NumberText.ofDecimal(part.signum() < 0, part.unscaledValue().abs().toString(), scale,
                grammar.exponentRefused || component == Component.INTEGER);
    }

    /**
     * Whether a read of {@code part}'s text could refuse it: an integer component's part of a positive scale, and a
     * part whose first digit's power of ten is past decimal128's. The read of the text then gives the verdict.
     */
    private boolean refusable(BigDecimal part) {
        if (component == Component.INTEGER && part.scale() > 0) {
            return true;
        }
        if (part.signum() == 0) {
            return false;
        }
        long leading = (long) part.precision() - part.scale() - 1;
        return leading < NumberParser.LEAST_EXPONENT || leading > NumberParser.GREATEST_EXPONENT;
    }

    /**
     * The options of a {@link ComplexFormat}, each off until given, its component a {@link Component#DECIMAL} until
     * given, and its refusals, each the library's until given; an option given twice is the second. Each switch
     * reaches both parts.
     */
    public static final class Builder {

        private boolean plusSign;
        private boolean leadingPoint;
        private boolean separators;
        private boolean leadingZeros;
        private boolean exponentRefused;
        private int minLength;
        private int maxLength = NumberGrammar.DEFAULT_MAX_LENGTH;
        private Component component = Component.DECIMAL;
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /** As {@link NumberGrammar.Builder#allowPlusSign}: a {@code +} before the first part. */
        public Builder allowPlusSign(boolean allow) {
            plusSign = allow;
            return this;
        }

        /** As {@link NumberGrammar.Builder#allowLeadingPoint}, in either part. */
        public Builder allowLeadingPoint(boolean allow) {
            leadingPoint = allow;
            return this;
        }

        /** As {@link NumberGrammar.Builder#allowSeparators}, in either part. */
        public Builder allowSeparators(boolean allow) {
            separators = allow;
            return this;
        }

        /** As {@link NumberGrammar.Builder#allowLeadingZeros}, in either part. */
        public Builder allowLeadingZeros(boolean allow) {
            leadingZeros = allow;
            return this;
        }

        /** As {@link NumberGrammar.Builder#refuseExponent}, in either part; a write then writes both parts plain. */
        public Builder refuseExponent(boolean refuse) {
            exponentRefused = refuse;
            return this;
        }

        /** As {@link NumberGrammar.Builder#minLength}, of the whole number. */
        public Builder minLength(int codePoints) {
            minLength = codePoints;
            return this;
        }

        /** As {@link NumberGrammar.Builder#maxLength}, of the whole number, 128 until given. */
        public Builder maxLength(int codePoints) {
            maxLength = codePoints;
            return this;
        }

        /** What each part is. */
        public Builder component(Component component) {
            this.component = Objects.requireNonNull(component, "component");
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
         *         ({@link NumberGrammar.Builder#build()})
         */
        public ComplexFormat build() {
            NumberGrammar grammar = NumberGrammar.builder().allowPlusSign(plusSign).allowLeadingPoint(leadingPoint)
                    .allowSeparators(separators).allowLeadingZeros(leadingZeros).refuseExponent(exponentRefused)
                    .minLength(minLength).maxLength(maxLength).build();
            return new ComplexFormat(this, grammar);
        }
    }
}
