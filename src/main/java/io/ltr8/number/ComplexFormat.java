package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberGrammar.Rule;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Reads a {@code complex}'s text to a {@link Complex}, each part a {@link BigDecimal} with its scale as written, and
 * writes one back, under one set of options: from {@link #builder()}. Nothing is rounded, either way. Immutable, and
 * as safe to share between threads as the refusals it is built with; safe where it is given none.
 *
 * <p>{@link #readComplex} reads {@code complex = [lead-sign] magnitude sign magnitude imag-unit / [lead-sign] magnitude
 * imag-unit / [lead-sign] magnitude}, the unit {@code i} or {@code j}, and what the builder's switches add or take
 * away: a leading {@code +}, a leading point, separators, leading zeros, and no exponent with {@link
 * Builder#refuseExponent}. They are given once, and reach both parts. {@link Builder#allowRadixPrefixes} adds no text:
 * a based integer is no {@code magnitude}, and {@code 0x1F} is refused with the switch as without it. A text of a
 * length the options refuse is refused first, then one that is no {@code complex}, as the grammar refuses it, and then
 * a part its {@link Component} refuses, the real part first. A part not written is zero, of scale 0: the real part of
 * an imaginary part alone, {@code 4i}, and the imaginary part of a real part alone, {@code 42} or {@code -3.14}, which
 * has no unit. Each part is read as {@link DecimalFormat} reads a decimal: a zero's scale is 0 to 6,176, and a part
 * whose first digit's power of ten is outside decimal128's is refused as the limit {@link
 * NumberLimitException.Limit#EXPONENT}, the whole number with it. A text that a {@code number} reads whole as a special
 * value, {@code .nan}, {@code .inf} or {@code -.inf}, and {@code +.inf} with {@code allowPlusSign}, is refused through
 * {@link ReadRefusal#syntax} as {@link Reason#NAN NAN} or {@link Reason#INFINITY INFINITY} at its first character,
 * since the format reads none and has no switch for them; a special value as a part, {@code .inf+1i}, is the grammar's
 * {@code CHARACTER} where it stops.
 *
 * <p>{@link #write} appends the real part, the imaginary part's sign, {@code +} or {@code -}, its magnitude, and
 * {@code i}, each part laid out as {@link DecimalFormat} lays out a decimal, its scale kept, and a zero's held as that
 * format holds it: {@code 3+4i}, {@code 0.50-0.25i}, {@code 1e+3+0i}. Both parts are always written, and a zero
 * imaginary part as {@code +0}, so that the text is one a reader of a {@code complex} with a unit alone takes too: the
 * complex number 42 is written {@code 42+0i}, which reads back as the same {@link Complex} that {@code 42} reads as, an
 * imaginary part of zero of scale 0. A zero imaginary part of another scale is written with it, {@code 42+0.00i}, and
 * reads back so. A write refuses where the read would refuse that text, through the format's {@link WriteRefusal},
 * and the sink is then as it was. With {@code refuseExponent}, or for {@link Component#INTEGER}, a part of a negative
 * scale is written with its zeros, and reads back as the same number of scale 0.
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

        /** A decimal of any magnitude the grammar reads, its scale as written. */
        DECIMAL
    }

    /** A part's value where a refusal's sentinel stands in for it: only the limit {@code EXPONENT} gives it. */
    private static final BigDecimal PAST = new BigDecimal(java.math.BigInteger.ZERO, 0);

    private final NumberGrammar grammar;
    private final Component component;
    /** The format's read refusal, bound to it, as the judging calls it. */
    private final Formats.Refusals reads;
    /** The format's write refusal, bound to it: of a text a write is given or makes, the read's judging of it too. */
    private final Formats.Refusals writes;
    /** Reads one part, a magnitude, as a {@code number} of the same grammar and no bound on its length but the most. */
    private final NumberParser parts;

    private static final ReadRefusal THROWING_READ = new ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, ComplexFormat format, Reason reason,
                int index) {
            return Formats.THROWING.syntax(text, from, to, reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, ComplexFormat format,
                Constraint constraint, long count, long bound) {
            return Formats.THROWING.length(text, from, to, constraint, count, bound);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, ComplexFormat format, Limit limit,
                long bound, int index) {
            return Formats.THROWING.limit(text, from, to, limit, bound, index);
        }
    };

    private static final WriteRefusal THROWING_WRITE = new WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, ComplexFormat format, Reason reason, int index) {
            return Formats.THROWING.syntax(text, 0, 0, reason, index);
        }

        @Override
        public RuntimeException length(ComplexFormat format, Constraint constraint, long count, long bound) {
            return Formats.THROWING.length(null, 0, 0, constraint, count, bound);
        }

        @Override
        public RuntimeException limit(CharSequence text, ComplexFormat format, Limit limit, long bound, int index) {
            return Formats.THROWING.limit(text, 0, 0, limit, bound, index);
        }
    };

    /**
     * The format of no option set and the library's refusals: by the family's rule, the standard's reading under the
     * library's default bounds. The one place its name is given.
     */
    public static final ComplexFormat STANDARD = builder().build();

    /** The options the format was built of, which no caller holds. */
    private final Builder options;

    private ComplexFormat(Builder builder, NumberGrammar grammar) {
        this.options = builder.copy();
        this.grammar = grammar;
        this.component = builder.component;
        this.reads = reads(builder.readRefusal);
        this.writes = writes(builder.writeRefusal);
        this.parts = NumberParser.builder(NumberGrammar.builder().allowLeadingPoint(builder.leadingPoint)
                .allowSeparators(builder.separators).allowLeadingZeros(builder.leadingZeros)
                .refuseExponent(builder.exponentRefused).maxLength(grammar.maxLength).build())
                .bigDecimalRefusal(new NumberRefusal<>() {
                    @Override
                    public BigDecimal syntax(CharSequence text, int from, int to, Reason reason, int index) {
                        throw new AssertionError("the complex grammar has read the part");
                    }

                    @Override
                    public BigDecimal constraint(CharSequence text, int from, int to, Constraint broken,
                                                 int bound) {
                        throw new AssertionError("a part has no bound but the whole number's length");
                    }

                    @Override
                    public BigDecimal size(CharSequence text, int from, int to, IntegerSize size) {
                        throw new AssertionError("a part is read with no size");
                    }

                    @Override
                    public BigDecimal limit(CharSequence text, int from, int to, Limit limit, long bound,
                                            int index) {
                        return PAST;
                    }
                }).build();
    }

    /** {@code refusal} bound to the format: the library's own as the library's exceptions. */
    private Formats.Refusals reads(ReadRefusal refusal) {
        if (refusal == THROWING_READ) {
            return Formats.THROWING;
        }
        return new Formats.Refusals() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return refusal.syntax(text, from, to, ComplexFormat.this, reason, index);
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, Constraint constraint, long count,
                    long bound) {
                return refusal.length(text, from, to, ComplexFormat.this, constraint, count, bound);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint) {
                throw new AssertionError("no read of a complex number refuses for a constraint");
            }

            @Override
            public RuntimeException limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
                return refusal.limit(text, from, to, ComplexFormat.this, limit, bound, index);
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
                return refusal.syntax(text, ComplexFormat.this, reason, index);
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, Constraint constraint, long count,
                    long bound) {
                return refusal.length(ComplexFormat.this, constraint, count, bound);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint) {
                throw new AssertionError("no write of a complex number refuses for a constraint");
            }

            @Override
            public RuntimeException limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
                return refusal.limit(text, ComplexFormat.this, limit, bound, index);
            }
        };
    }

    /** A builder of the hub's {@code complex}, every switch off, each part a {@link Component#DECIMAL}. */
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

    /** The type of each part, {@link Component#DECIMAL} until given: as {@link Builder#component} was given. */
    public Component component() {
        return options.component;
    }

    /** As {@link #readComplex(CharSequence, int, int)}, of the whole of {@code text}. */
    public Complex readComplex(CharSequence text) {
        return (Complex) read(text, 0, Formats.length(text), reads, ComplexValue.complex());
    }

    /**
     * The {@link Complex} {@code [from, to)} of {@code text} names, each part's scale as written.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text or a part is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public Complex readComplex(CharSequence text, int from, int to) {
        return (Complex) read(text, from, to, reads, ComplexValue.complex());
    }

    /** As {@link #readValue(CharSequence, int, int, ComplexValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, ComplexValue<T> value) {
        return readValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@code value} makes of the complex number {@code [from, to)} of {@code text} names. The text and each part
     * are judged as {@link #readComplex(CharSequence)} judges them, and {@code value} is called only where they admit
     * it. A value function may not answer null: every read through it, {@code readValue} and {@code tryReadValue}
     * alike, throws a {@link NullPointerException} whose message is {@code the value function answered null}.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text or a part is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code value} is null, or answers null
     */
    @SuppressWarnings("unchecked")
    public <T> T readValue(CharSequence text, int from, int to, ComplexValue<T> value) {
        return (T) read(text, from, to, reads, Objects.requireNonNull(value, "value"));
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as written, where {@link #readComplex} admits it: judged by every
     * option, and answered as text and not as a number. A whole {@code String} is answered itself.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text or a part is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public String readString(CharSequence text, int from, int to) {
        read(text, from, to, reads, Formats.NO_COMPLEX);
        return Formats.string(text, from, to);
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the whole of {@code text}. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, Formats.length(text));
    }

    /**
     * Whether {@link #readComplex} admits {@code [from, to)} of {@code text}. It makes no exception, and calls no
     * refusal, for a text refused.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public boolean isValid(CharSequence text, int from, int to) {
        return read(text, from, to, null, Formats.NO_COMPLEX) != Formats.FAULT;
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
    public Optional<Complex> tryReadComplex(CharSequence text, int from, int to) {
        return tryReadValue(text, from, to, ComplexValue.complex());
    }

    /** As {@link #tryReadValue(CharSequence, int, int, ComplexValue)}, of the whole of {@code text}. */
    public <T> Optional<T> tryReadValue(CharSequence text, ComplexValue<T> value) {
        return tryReadValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, ComplexValue)} answers, and empty where it would refuse, with no
     * exception made and no refusal called. A value function may not answer null: every read through it,
     * {@code readValue} and {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code value} is null, or answers null
     */
    @SuppressWarnings("unchecked")
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, ComplexValue<T> value) {
        Object read = read(text, from, to, null, Objects.requireNonNull(value, "value"));
        return read == Formats.FAULT ? Optional.empty() : Optional.of((T) read);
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

    /**
     * The read, by {@code value}; where {@code refusal} is null, it throws nothing, and answers {@link Formats#FAULT}
     * for a text it would refuse.
     */
    private Object read(CharSequence text, int from, int to, Formats.Refusals refusal, ComplexValue<?> value) {
        int refused = grammar.refusal(Rule.COMPLEX, text, from, to);
        if (refused != NumberScanner.MATCH) {
            if (refusal == null) {
                return Formats.FAULT;
            }
            throw Formats.refuse(grammar, refusal, text, from, to, refused);
        }
        char first = NumberScanner.charAt(text, from);
        int s = first == '-' || first == '+' ? from + 1 : from;
        // A magnitude ends with a digit, so a text the grammar read that ends with none is a real alone.
        char last = NumberScanner.charAt(text, to - 1);
        boolean realAlone = last != 'i' && last != 'j';
        // The sign between the parts is the first + or - that follows no exponent's e.
        int between = -1;
        for (int i = s; !realAlone && i < to - 1; i++) {
            char c = NumberScanner.charAt(text, i);
            if ((c == '+' || c == '-') && !isExponent(NumberScanner.charAt(text, i - 1))) {
                between = i;
                break;
            }
        }
        boolean hasReal = realAlone || between >= 0;
        int realTo = realAlone ? to : between;
        boolean realNegative = hasReal && first == '-';
        int imaginaryFrom = between < 0 ? s : between + 1;
        boolean imaginaryNegative = !realAlone
                && (between < 0 ? first == '-' : NumberScanner.charAt(text, between) == '-');
        if (component == Component.INTEGER) {
            long real = hasReal ? integer(text, from, to, s, realTo, realNegative, refusal) : 0;
            long imaginary = real == FAULTED ? FAULTED : realAlone ? 0
                    : integer(text, from, to, imaginaryFrom, to - 1, imaginaryNegative, refusal);
            if (real == FAULTED || imaginary == FAULTED) {
                return Formats.FAULT;
            }
            if (real <= 0 && imaginary <= 0) {
                return Objects.requireNonNull(value.of(realNegative ? real : -real,
                        imaginaryNegative ? imaginary : -imaginary), "the value function answered null");
            }
        }
        BigDecimal real = hasReal ? part(text, from, to, s, realTo, realNegative, refusal) : BigDecimal.ZERO;
        if (real == PAST) {
            return Formats.FAULT;
        }
        BigDecimal imaginary = realAlone ? BigDecimal.ZERO
                : part(text, from, to, imaginaryFrom, to - 1, imaginaryNegative, refusal);
        return imaginary == PAST ? Formats.FAULT
                : Objects.requireNonNull(value.of(real, imaginary), "the value function answered null");
    }

    /** What {@link #integer} answers, where it is given no refusal, for a part it would refuse. */
    private static final long FAULTED = 2;

    /**
     * The negated digits of an integer component's part {@code [from, to)}, refused as {@code DECIMAL} where it has a
     * point or an exponent; 1 where its value, of the sign {@code negative} gives, is past a {@code long}'s range;
     * {@link #FAULTED} where it would be refused and {@code refusal} is null.
     */
    private long integer(CharSequence text, int from, int to, int partFrom, int partTo, boolean negative,
            Formats.Refusals refusal) {
        for (int i = partFrom; i < partTo; i++) {
            char c = NumberScanner.charAt(text, i);
            if (c == '.' || isExponent(c)) {
                if (refusal == null) {
                    return FAULTED;
                }
                throw refusal.syntax(text, from, to, Reason.DECIMAL, i);
            }
        }
        long digits = Formats.negatedDigits(text, partFrom, partTo);
        return digits == Long.MIN_VALUE && !negative ? 1 : digits;
    }

    private static boolean isExponent(char c) {
        return c == 'e' || c == 'E';
    }

    /**
     * The part {@code [from, to)} of the number {@code [from, to)}, an unsigned magnitude the grammar has read;
     * {@link #PAST} where it would be refused and {@code refusal} is null.
     */
    private BigDecimal part(CharSequence text, int from, int to, int partFrom, int partTo, boolean negative,
            Formats.Refusals refusal) {
        if (component == Component.INTEGER) {
            for (int i = partFrom; i < partTo; i++) {
                char c = NumberScanner.charAt(text, i);
                if (c == '.' || isExponent(c)) {
                    if (refusal == null) {
                        return PAST;
                    }
                    throw refusal.syntax(text, from, to, Reason.DECIMAL, i);
                }
            }
        }
        BigDecimal value = parts.parseBigDecimal(text, partFrom, partTo);
        if (value == PAST) {
            if (refusal == null) {
                return PAST;
            }
            int e = partFrom;
            while (!isExponent(NumberScanner.charAt(text, e))) {
                e++;
            }
            throw refusal.limit(text, from, to, Limit.EXPONENT,
                    NumberParser.decimal128EndPast(text, partFrom, e, partTo), -1);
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
     * Whether a write of {@code value} would succeed: true exactly where the write would write it, and false where
     * its refusal would be called. No refusal is called and nothing
     * is written; the parts' digits are made, as the write makes them, to judge the text's length.
     *
     * @throws NullPointerException if {@code value} is null
     */
    public boolean isWritable(Complex value) {
        return isWritable(value.real(), value.imaginary());
    }

    /** As {@link #isWritable(Complex)}, of the two parts a write by parts is given. */
    public boolean isWritable(BigDecimal real, BigDecimal imaginary) {
        Objects.requireNonNull(real, "real");
        Objects.requireNonNull(imaginary, "imaginary");
        try {
            write(null, real, imaginary, Formats.QUIET);
            return true;
        } catch (Formats.Refused refused) {
            return false;
        }
    }

    /** As {@link #isWritable(Complex)}, of two integer parts a {@code long} holds; it allocates nothing. */
    public boolean isWritable(long real, long imaginary) {
        try {
            write(null, real, imaginary, Formats.QUIET);
            return true;
        } catch (Formats.Refused refused) {
            return false;
        }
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
        write(sink, real, imaginary, writes);
    }

    /** The write of two parts through {@code refusal}, into {@code sink}, or into nothing where it is null. */
    private void write(StringBuilder sink, BigDecimal real, BigDecimal imaginary, Formats.Refusals refusal) {
        // Every text of a part writes each of its digits.
        if (real.precision() > grammar.maxLength || imaginary.precision() > grammar.maxLength) {
            throw Formats.refused(grammar, refusal, null, Formats.length(grammar, Long.MAX_VALUE),
                    length(real) + 1 + length(imaginary.abs()) + 1);
        }
        NumberText realText = text(real);
        NumberText imaginaryText = text(imaginary.abs());
        long length = realText.length() + 1L + imaginaryText.length() + 1L;
        int refused = Formats.length(grammar, length);
        if (refused != NumberScanner.MATCH) {
            throw Formats.refused(grammar, refusal, null, refused, length);
        }
        if (refusable(real) || refusable(imaginary)) {
            // The text is judged by the read, whose refusal is handed it: made only on this path, of a part a read
            // could refuse.
            String text = realText + (imaginary.signum() < 0 ? "-" : "+") + imaginaryText + "i";
            read(text, 0, text.length(), refusal, Formats.NO_COMPLEX);
        }
        if (sink == null) {
            return;
        }
        realText.appendTo(sink);
        sink.append(imaginary.signum() < 0 ? '-' : '+');
        imaginaryText.appendTo(sink);
        sink.append('i');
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
        read(text, 0, Formats.length(text), writes, Formats.NO_COMPLEX);
        sink.append(text);
    }

    /**
     * As {@link #write(StringBuilder, BigDecimal, BigDecimal)}, of two integer parts a {@code long} holds, which every
     * component reads: {@code 3-4i}. It refuses only a text of a length the options refuse, and allocates nothing.
     */
    public void write(StringBuilder sink, long real, long imaginary) {
        write(Objects.requireNonNull(sink, "sink"), real, imaginary, writes);
    }

    /** The write of two {@code long} parts through {@code refusal}, into {@code sink}, or into nothing where null. */
    private void write(StringBuilder sink, long real, long imaginary, Formats.Refusals refusal) {
        long count = Formats.characters(real) + Formats.characters(imaginary) + (imaginary < 0 ? 1L : 2L);
        int refused = Formats.length(grammar, count);
        if (refused != NumberScanner.MATCH) {
            throw Formats.refused(grammar, refusal, null, refused, count);
        }
        if (sink == null) {
            return;
        }
        sink.append(real);
        if (imaginary >= 0) {
            sink.append('+');
        }
        sink.append(imaginary).append('i');
    }

    /** The text of {@code part}, as a decimal format writes it: plain for an integer component. */
    private NumberText text(BigDecimal part) {
        return NumberText.ofDecimal(part.signum() < 0, part.unscaledValue().abs().toString(), scale(part),
                grammar.exponentRefused || component == Component.INTEGER);
    }

    /** The code points of {@link #text(BigDecimal)}, without its digits. */
    private long length(BigDecimal part) {
        return NumberText.decimalLength(part.signum() < 0, part.precision(), scale(part),
                grammar.exponentRefused || component == Component.INTEGER);
    }

    /** The scale a part is written to: a zero's held to decimal128's. */
    private static long scale(BigDecimal part) {
        long scale = part.scale();
        return part.signum() == 0 ? Math.max(0, Math.min(scale, -NumberParser.LEAST_EXPONENT)) : scale;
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
     * What a read of a {@code ComplexFormat} throws in place of a value it refuses: the format is built with one, and
     * throws what it answers, so that the caller owns the refusal's type and its wording. It is called only where a
     * read refuses, and answers the exception to throw, which must not be null.
     *
     * <p>Each method is handed the text the read was given, the very sequence and not a copy, with the range read; then
     * the format, whose options a caller may read back; then why it refused and the figures of what was broken. The
     * sequence must not be retained past the call. An index is into the sequence, counted from its start and not from
     * {@code from}. A complex number has no bound on its value, so there is no method for a constraint.
     */
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which the read cannot take, for {@code reason} at
         * {@code index}: no {@code complex}, and of {@link Component#INTEGER}, a part with a point or an exponent, the
         * syntax {@code DECIMAL} at it. A special value whole is {@code NAN} or {@code INFINITY} at its first
         * character.
         */
        RuntimeException syntax(CharSequence text, int from, int to, ComplexFormat format, Reason reason, int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, of {@code count} code points, whose length breaks
         * {@code constraint}, {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}, of the bound in force
         * {@code bound}.
         */
        RuntimeException length(CharSequence text, int from, int to, ComplexFormat format, Constraint constraint,
                long count, long bound);

        /**
         * The exception for {@code [from, to)} of {@code text}, a part of which has its first digit's power of ten past
         * decimal128's, the limit {@link Limit#EXPONENT}, which no option moves: {@code bound} is the end it is past.
         * {@code index} is -1: the suite states no position for the limit, and the library's exception names none.
         */
        RuntimeException limit(CharSequence text, int from, int to, ComplexFormat format, Limit limit, long bound,
                int index);

        /** The refusal that answers the library's exceptions, each with its figures and nothing of the text. */
        static ReadRefusal throwing() {
            return THROWING_READ;
        }
    }

    /**
     * What a write of a {@code ComplexFormat} throws in place of a value it refuses: the format is built with one, and
     * throws what it answers. A write refuses where the format's read would refuse the text it writes, and the sink is
     * then as it was. It answers the exception to throw, which must not be null.
     *
     * <p>A method is handed text, not the value: of a write of a {@code String}, the caller's own; of a write of a
     * value, the text the write would have appended had it not refused, each part laid out as {@link DecimalFormat}
     * lays out a decimal, plain with {@code refuseExponent}. That text is made only where this refusal is called, and
     * never by {@link #throwing()} or a check. An index is into the text handed, from 0. A length is handed no text.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, which the format's read would refuse for {@code reason} at {@code index}: of
         * a value, a part of a positive scale to {@link Component#INTEGER}, the syntax {@code DECIMAL} at its point;
         * of a text given, any the read refuses so, a special value whole as {@code NAN} or {@code INFINITY} at its
         * first character among them.
         */
        RuntimeException syntax(CharSequence text, ComplexFormat format, Reason reason, int index);

        /**
         * The exception for a text of {@code count} code points, which breaks {@code constraint},
         * {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}, of the bound in force {@code bound}. Of
         * parts of more digits than the bound, whose text is not made, {@code count} is still the text's, exactly.
         */
        RuntimeException length(ComplexFormat format, Constraint constraint, long count, long bound);

        /**
         * The exception for {@code text}, a part of which has its first digit's power of ten past decimal128's, the
         * limit {@link Limit#EXPONENT}: {@code bound} is the end it is past. {@code index} is -1, as the read's is: the
         * limit names no place.
         */
        RuntimeException limit(CharSequence text, ComplexFormat format, Limit limit, long bound, int index);

        /** The refusal that answers the library's exceptions, each with its figures and nothing of the text. */
        static WriteRefusal throwing() {
            return THROWING_WRITE;
        }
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
        private boolean radixPrefixes;
        private boolean leadingZeros;
        private boolean exponentRefused;
        private Long minLength;
        private Long maxLength;
        private Component component = Component.DECIMAL;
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
            copy.minLength = minLength;
            copy.maxLength = maxLength;
            copy.component = component;
            copy.readRefusal = readRefusal;
            copy.writeRefusal = writeRefusal;
            return copy;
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

        /**
         * As {@link NumberGrammar.Builder#allowRadixPrefixes}, which reads no {@code complex} it would not read without
         * it: a based integer is no part of one.
         */
        public Builder allowRadixPrefixes(boolean allow) {
            radixPrefixes = allow;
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
        public Builder minLength(long codePoints) {
            minLength = codePoints;
            return this;
        }

        /**
         * As {@link NumberGrammar.Builder#maxLength}, of the whole number, 128 until given, and
         * {@link ComplexFormat#maxLengthCeiling()} at most.
         */
        public Builder maxLength(long codePoints) {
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
                    .allowSeparators(separators).allowRadixPrefixes(radixPrefixes).allowLeadingZeros(leadingZeros)
                    .refuseExponent(exponentRefused).minLength(Formats.figure(minLength, 0))
                    .maxLength(Formats.figure(maxLength, NumberGrammar.DEFAULT_MAX_LENGTH)).build();
            return new ComplexFormat(this, grammar);
        }
    }
}
