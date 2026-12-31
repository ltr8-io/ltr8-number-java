package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberGrammar.Rule;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigInteger;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Reads a {@code rational}'s text to a {@link Rational}, its numerator and denominator as written, and writes one
 * back, under one set of options: from {@link #builder()}. Nothing is reduced or rounded, either way. Immutable, and
 * as safe to share between threads as the refusals it is built with; safe where it is given none.
 *
 * <p>{@link #readRational} reads {@code rational = [lead-sign] decimal-natural "/" denominator}, and what the builder's
 * switches add: a {@code +}, separators, and leading zeros, which reach the denominator too, a denominator of zero
 * still refused. {@link Builder#allowRadixPrefixes} adds no text: a based integer is no term of a {@code rational}, and
 * {@code 0x1/2} is refused with the switch as without it. A text of a length the options refuse is refused first, then
 * one that is no {@code rational}, as the grammar refuses it, and then a value the bounds or the step refuse. An
 * integer with no denominator is no {@code rational}, and is refused. A read gives the fraction as written: {@code 2/4}
 * is {@code 2/4}, which {@link Rational#equals} has equal to {@code 1/2}. A text that a {@code number} reads whole as a
 * special value, {@code .nan}, {@code .inf} or {@code -.inf}, and {@code +.inf} with {@code allowPlusSign}, is refused
 * through {@link ReadRefusal#syntax} as {@link Reason#NAN NAN} or {@link Reason#INFINITY INFINITY} at its first
 * character, since the format reads none and has no switch for them; a special value as a part, {@code .inf/2}, is the
 * grammar's {@code CHARACTER} where it stops.
 *
 * <p>{@link #write} appends the numerator, a {@code -} before a negative one, a {@code /} and the denominator, as the
 * value holds them, so that a read gives back the same fields. It refuses where the read would refuse that text,
 * through the format's {@link WriteRefusal}, and the sink is then as it was: a text of a length the options refuse,
 * and a value the bounds or the step refuse. No other refusal can arise, since every {@link Rational} has a positive
 * denominator and a text of it is a {@code rational}.
 *
 * <p>The bounds and the step are {@link Rational}s, and are judged exactly, by cross-multiplication: a value is a
 * multiple of the step where the value divided by it is an integer. They are judged on the parts read or given, and no
 * {@code Rational} is made to judge them; where the parts and a bound's fit a {@code long}, nothing is allocated.
 *
 * <p>A caller's own type is read by a {@link RationalValue} given at the read, which is handed the numerator and the
 * denominator the read admits, and written by its parts, two {@code long}s or two {@link BigInteger}s. The value
 * changes what is made of a fraction read, and nothing of what is admitted or refused. A write by parts refuses a
 * denominator of zero or less, which no {@link Rational} holds, as the read refuses its text.
 *
 * <p>{@link #readString} judges a text as the read of a {@link Rational} does and answers it as given, and
 * {@link #write(StringBuilder, String)} appends a text as given where that read admits it: the one write that may
 * write a spelling the switches admit beyond the standard's. {@link #isValid} answers whether that read admits a
 * text, and each {@code tryRead} read answers its read's value or empty; neither makes an exception or calls a
 * refusal for a text refused.
 */
public final class RationalFormat {

    private final NumberGrammar grammar;
    private final Rational min;
    private final Rational exclusiveMin;
    private final Rational max;
    private final Rational exclusiveMax;
    private final Rational multipleOf;
    /** Whether any bound or the step is set: where none is, a read and a write judge nothing. */
    private final boolean judged;
    /**
     * The numerator and the denominator of each bound, in the order of {@link #BOUNDS}, and of the step, as {@code long}s
     * where both fit one, so that a value of two {@code long}s is judged with no object made; and a mark for each.
     */
    private final long[] longParts = new long[10];
    private final boolean[] longBound = new boolean[5];
    /** The four bounds, in the order of {@link #BOUNDS}, each null where it is not set. */
    private final Rational[] bounds;
    /** The format's read refusal, bound to it, as the judging calls it. */
    private final Formats.Refusals reads;
    /** The format's write refusal, bound to it: of a text a write is given, the read's judging of it too. */
    private final Formats.Refusals writes;

    private static final ReadRefusal THROWING_READ = new ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, RationalFormat format, Reason reason,
                int index) {
            return Formats.THROWING.syntax(text, from, to, reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, RationalFormat format,
                Constraint constraint, long count, long bound) {
            return Formats.THROWING.length(text, from, to, constraint, count, bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, RationalFormat format,
                Constraint constraint, Rational bound) {
            return Formats.THROWING.constraint(text, from, to, constraint);
        }
    };

    private static final WriteRefusal THROWING_WRITE = new WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, RationalFormat format, Reason reason, int index) {
            return Formats.THROWING.syntax(text, 0, 0, reason, index);
        }

        @Override
        public RuntimeException length(RationalFormat format, Constraint constraint, long count, long bound) {
            return Formats.THROWING.length(null, 0, 0, constraint, count, bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, RationalFormat format, Constraint constraint,
                Rational bound) {
            return Formats.THROWING.constraint(text, 0, 0, constraint);
        }
    };

    /**
     * The format of no option set and the library's refusals: by the family's rule, the standard's reading under the
     * library's default bounds. The one place its name is given.
     */
    public static final RationalFormat STANDARD = builder().build();

    /** The options the format was built of, which no caller holds. */
    private final Builder options;

    private RationalFormat(Builder builder, NumberGrammar grammar) {
        this.options = builder.copy();
        this.grammar = grammar;
        this.min = builder.min;
        this.exclusiveMin = builder.exclusiveMin;
        this.max = builder.max;
        this.exclusiveMax = builder.exclusiveMax;
        this.multipleOf = builder.multipleOf;
        this.bounds = new Rational[] {min, exclusiveMin, max, exclusiveMax};
        boolean any = false;
        for (int i = 0; i < 5; i++) {
            Rational bound = i < 4 ? bounds[i] : multipleOf;
            any |= bound != null;
            if (bound != null && bound.numerator().bitLength() < Long.SIZE
                    && bound.denominator().bitLength() < Long.SIZE) {
                longBound[i] = true;
                longParts[2 * i] = bound.numerator().longValue();
                longParts[2 * i + 1] = bound.denominator().longValue();
            }
        }
        this.judged = any;
        this.reads = reads(builder.readRefusal);
        this.writes = writes(builder.writeRefusal);
    }

    /** {@code refusal} bound to the format: the library's own as the library's exceptions. */
    private Formats.Refusals reads(ReadRefusal refusal) {
        if (refusal == THROWING_READ) {
            return Formats.THROWING;
        }
        return new Formats.Refusals() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return refusal.syntax(text, from, to, RationalFormat.this, reason, index);
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, Constraint constraint, long count,
                    long bound) {
                return refusal.length(text, from, to, RationalFormat.this, constraint, count, bound);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint) {
                return refusal.bound(text, from, to, RationalFormat.this, constraint, option(constraint));
            }

            @Override
            public RuntimeException limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
                throw new AssertionError("no read of a fraction reaches a limit");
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
                return refusal.syntax(text, RationalFormat.this, reason, index);
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, Constraint constraint, long count,
                    long bound) {
                return refusal.length(RationalFormat.this, constraint, count, bound);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint) {
                return refusal.bound(text, RationalFormat.this, constraint, option(constraint));
            }

            @Override
            public RuntimeException limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
                throw new AssertionError("no write of a fraction reaches a limit");
            }
        };
    }

    /** The option {@code constraint}, a bound or the step, names: the bound a value broke. */
    private Rational option(Constraint constraint) {
        return switch (constraint) {
            case MIN -> min;
            case EXCLUSIVE_MIN -> exclusiveMin;
            case MAX -> max;
            case EXCLUSIVE_MAX -> exclusiveMax;
            default -> multipleOf;
        };
    }

    /** A builder of the hub's {@code rational}, every switch off, no bound and no step, and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    /** Whether a {@code +} is read: as {@link Builder#allowPlusSign} was given. */
    public boolean allowPlusSign() {
        return options.plusSign;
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
    public Optional<Rational> min() {
        return Optional.ofNullable(options.min);
    }

    /** The value every value admitted is greater than, where given. */
    public Optional<Rational> exclusiveMin() {
        return Optional.ofNullable(options.exclusiveMin);
    }

    /** The greatest value admitted, where given. */
    public Optional<Rational> max() {
        return Optional.ofNullable(options.max);
    }

    /** The value every value admitted is less than, where given. */
    public Optional<Rational> exclusiveMax() {
        return Optional.ofNullable(options.exclusiveMax);
    }

    /** The step every value admitted is a multiple of, where given. */
    public Optional<Rational> multipleOf() {
        return Optional.ofNullable(options.multipleOf);
    }

    /** As {@link #readRational(CharSequence, int, int)}, of the whole of {@code text}. */
    public Rational readRational(CharSequence text) {
        return (Rational) read(text, 0, Formats.length(text), reads, null);
    }

    /**
     * The {@link Rational} {@code [from, to)} of {@code text} names, its numerator and denominator as written.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused or its value is outside the bounds or the step
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public Rational readRational(CharSequence text, int from, int to) {
        return (Rational) read(text, from, to, reads, null);
    }

    /** As {@link #readValue(CharSequence, int, int, RationalValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, RationalValue<T> value) {
        return readValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@code value} makes of the fraction {@code [from, to)} of {@code text} names, its numerator and denominator
     * as written. The text, the bounds and the step are judged as {@link #readRational(CharSequence)} judges them, and
     * {@code value} is called only where they admit it. A value function may not answer null: every read through it,
     * {@code readValue} and {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused or its value is outside the bounds or the step
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code value} is null, or answers null
     */
    @SuppressWarnings("unchecked")
    public <T> T readValue(CharSequence text, int from, int to, RationalValue<T> value) {
        return (T) read(text, from, to, reads, Objects.requireNonNull(value, "value"));
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, Formats.length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as written, where {@link #readRational} admits it: judged by every
     * option, the bounds and the step among them, and answered as text and not as a fraction. A whole {@code String}
     * is answered itself.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused or its value is outside the bounds or the step
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public String readString(CharSequence text, int from, int to) {
        read(text, from, to, reads, Formats.NO_FRACTION);
        return Formats.string(text, from, to);
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the whole of {@code text}. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, Formats.length(text));
    }

    /**
     * Whether {@link #readRational} admits {@code [from, to)} of {@code text}, the bounds and the step judged. It
     * makes no exception, and calls no refusal, for a text refused.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public boolean isValid(CharSequence text, int from, int to) {
        return read(text, from, to, null, Formats.NO_FRACTION) != Formats.FAULT;
    }

    /** As {@link #tryReadRational(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<Rational> tryReadRational(CharSequence text) {
        return tryReadRational(text, 0, Formats.length(text));
    }

    /**
     * What {@link #readRational(CharSequence, int, int)} answers, and empty where it would refuse, with no exception
     * made and no refusal called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public Optional<Rational> tryReadRational(CharSequence text, int from, int to) {
        Object read = read(text, from, to, null, null);
        return read == Formats.FAULT ? Optional.empty() : Optional.of((Rational) read);
    }

    /** As {@link #tryReadValue(CharSequence, int, int, RationalValue)}, of the whole of {@code text}. */
    public <T> Optional<T> tryReadValue(CharSequence text, RationalValue<T> value) {
        return tryReadValue(text, 0, Formats.length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, RationalValue)} answers, and empty where it would refuse, with no
     * exception made and no refusal called. A value function may not answer null: every read through it,
     * {@code readValue} and {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code value} is null, or answers null
     */
    @SuppressWarnings("unchecked")
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, RationalValue<T> value) {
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
     * The read, by {@code value} or, where it is null, as the {@link Rational} judged; where {@code refusal} is null,
     * it throws nothing, and answers {@link Formats#FAULT} for a text it would refuse.
     */
    private Object read(CharSequence text, int from, int to, Formats.Refusals refusal, RationalValue<?> value) {
        int refused = grammar.refusal(Rule.RATIONAL, text, from, to);
        if (refused != NumberScanner.MATCH) {
            if (refusal == null) {
                return Formats.FAULT;
            }
            throw Formats.refuse(grammar, refusal, text, from, to, refused);
        }
        boolean negative = NumberScanner.charAt(text, from) == '-';
        int s = negative || NumberScanner.charAt(text, from) == '+' ? from + 1 : from;
        int slash = s;
        while (NumberScanner.charAt(text, slash) != '/') {
            slash++;
        }
        long n = Formats.negatedDigits(text, s, slash);
        long d = Formats.negatedDigits(text, slash + 1, to);
        // A long holds both where each, negated, fits one, and a magnitude of 2^63 is a negative numerator.
        boolean longs = n <= 0 && d <= 0 && d != Long.MIN_VALUE && (negative || n != Long.MIN_VALUE);
        BigInteger numerator = null;
        BigInteger denominator = null;
        if (!longs) {
            numerator = Formats.integer(text, s, slash, negative);
            denominator = Formats.integer(text, slash + 1, to, false);
        }
        // The bounds and the step are judged on the parts read, so that a value function is handed parts no
        // Rational was made of.
        Constraint broken = !judged ? null : longs ? judge(negative ? n : -n, -d) : judge(numerator, denominator);
        if (broken != null) {
            if (refusal == null) {
                return Formats.FAULT;
            }
            throw refusal.constraint(text, from, to, broken);
        }
        if (value == null) {
            return longs ? new Rational(BigInteger.valueOf(negative ? n : -n), BigInteger.valueOf(-d))
                    : new Rational(numerator, denominator);
        }
        return longs ? Objects.requireNonNull(value.of(negative ? n : -n, -d), "the value function answered null")
                : Objects.requireNonNull(value.of(numerator, denominator), "the value function answered null");
    }

    /**
     * Appends {@code value}'s numerator, a {@code /} and its denominator to {@code sink}, which {@link #readRational}
     * reads back to the same numerator and denominator.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link NumberParserException}, where the read would refuse the text or the value
     * @throws NullPointerException if {@code sink} or {@code value} is null
     */
    public void write(StringBuilder sink, Rational value) {
        write(Objects.requireNonNull(sink, "sink"), value.numerator(), value.denominator(), writes);
    }

    /**
     * Whether a write of {@code value} would succeed: true exactly where the write would write it, and false where
     * its refusal would be called. No refusal
     * is called and nothing is written; parts past a {@code long} have their digits made, as the write makes them.
     *
     * @throws NullPointerException if {@code value} is null
     */
    public boolean isWritable(Rational value) {
        try {
            write(null, value.numerator(), value.denominator(), Formats.QUIET);
            return true;
        } catch (Formats.Refused refused) {
            return false;
        }
    }

    /** As {@link #isWritable(Rational)}, of a numerator and a denominator a write by parts is given. */
    public boolean isWritable(BigInteger numerator, BigInteger denominator) {
        try {
            write(null, Objects.requireNonNull(numerator, "numerator"), Objects.requireNonNull(denominator,
                    "denominator"), Formats.QUIET);
            return true;
        } catch (Formats.Refused refused) {
            return false;
        }
    }

    /** As {@link #isWritable(Rational)}, of two {@code long}s: where the format has no bound and no step, no allocation. */
    public boolean isWritable(long numerator, long denominator) {
        try {
            write(null, numerator, denominator, Formats.QUIET);
            return true;
        } catch (Formats.Refused refused) {
            return false;
        }
    }

    /**
     * Appends {@code numerator}, a {@code /} and {@code denominator} to {@code sink}, which
     * {@link #readValue(CharSequence, RationalValue)} reads back to the same two: the write of a caller's own type
     * of fraction. A denominator of zero or less is refused as the read refuses its text, as the syntax
     * {@code CHARACTER} at the denominator.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link NumberParserException}, where the read would refuse the text or the value
     * @throws NullPointerException if {@code sink}, {@code numerator} or {@code denominator} is null
     */
    public void write(StringBuilder sink, BigInteger numerator, BigInteger denominator) {
        write(Objects.requireNonNull(sink, "sink"), Objects.requireNonNull(numerator, "numerator"),
                Objects.requireNonNull(denominator, "denominator"), writes);
    }

    /**
     * The write of two BigIntegers through {@code refusal}, into {@code sink}, or into nothing where it is null.
     */
    private void write(StringBuilder sink, BigInteger numerator, BigInteger denominator, Formats.Refusals refusal) {
        if (numerator.bitLength() < Long.SIZE && denominator.bitLength() < Long.SIZE) {
            write(sink, numerator.longValue(), denominator.longValue(), refusal);
            return;
        }
        // Past 4 bits a digit of the bound, either part alone has more digits than the bound.
        if (numerator.bitLength() > 4L * grammar.maxLength || denominator.bitLength() > 4L * grammar.maxLength) {
            throw Formats.refused(grammar, refusal, null, Formats.length(grammar, Long.MAX_VALUE),
                    Formats.characters(numerator) + 1 + Formats.characters(denominator));
        }
        String n = numerator.toString();
        String d = denominator.toString();
        long count = n.length() + 1L + d.length();
        int refused = Formats.length(grammar, count);
        if (refused != NumberScanner.MATCH) {
            throw Formats.refused(grammar, refusal, null, refused, count);
        }
        if (denominator.signum() <= 0) {
            CharSequence text = refusal.spells() ? n + "/" + d : "";
            throw refusal.syntax(text, 0, text.length(), Reason.CHARACTER, n.length() + 1);
        }
        Constraint broken = judged ? judge(numerator, denominator) : null;
        if (broken != null) {
            throw Formats.constraint(refusal, refusal.spells() ? n + "/" + d : "", broken);
        }
        if (sink != null) {
            sink.append(n).append('/').append(d);
        }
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
        read(text, 0, Formats.length(text), writes, Formats.NO_FRACTION);
        sink.append(text);
    }

    /**
     * As {@link #write(StringBuilder, BigInteger, BigInteger)}, of a numerator and a denominator a {@code long}
     * holds. Where the format has no bound and no step, it allocates nothing.
     */
    public void write(StringBuilder sink, long numerator, long denominator) {
        write(Objects.requireNonNull(sink, "sink"), numerator, denominator, writes);
    }

    /** The write of two {@code long}s, as the write of two BigIntegers. */
    private void write(StringBuilder sink, long numerator, long denominator, Formats.Refusals refusal) {
        int numeratorLength = Formats.characters(numerator);
        long count = numeratorLength + 1L + Formats.characters(denominator);
        int refused = Formats.length(grammar, count);
        if (refused != NumberScanner.MATCH) {
            throw Formats.refused(grammar, refusal, null, refused, count);
        }
        if (denominator <= 0) {
            CharSequence text = refusal.spells() ? numerator + "/" + denominator : "";
            throw refusal.syntax(text, 0, text.length(), Reason.CHARACTER, numeratorLength + 1);
        }
        if (judged) {
            Constraint broken = judge(numerator, denominator);
            if (broken != null) {
                throw Formats.constraint(refusal, refusal.spells() ? numerator + "/" + denominator : "", broken);
            }
        }
        if (sink != null) {
            sink.append(numerator).append('/').append(denominator);
        }
    }

    /** The constraints the four bounds break, in the order of {@link #bounds}. */
    private static final Constraint[] BOUNDS = {Constraint.MIN, Constraint.EXCLUSIVE_MIN, Constraint.MAX,
            Constraint.EXCLUSIVE_MAX};

    /** The bounds that {@code numerator}/{@code denominator}, the denominator positive, breaks, judged on its parts. */
    private Constraint judge(long numerator, long denominator) {
        for (int i = 0; i < BOUNDS.length; i++) {
            if (bounds[i] != null && breaks(i, longBound[i] ? compare(numerator, denominator, longParts[2 * i],
                    longParts[2 * i + 1]) : compare(BigInteger.valueOf(numerator), BigInteger.valueOf(denominator),
                    bounds[i]))) {
                return BOUNDS[i];
            }
        }
        if (multipleOf == null) {
            return null;
        }
        if (longBound[4]) {
            // a/b over c/d is a·d over b·c; where both products fit a long, the remainder is a long's.
            long dividend = numerator * longParts[9];
            long divisor = denominator * longParts[8];
            if (Math.multiplyHigh(numerator, longParts[9]) == dividend >> 63
                    && Math.multiplyHigh(denominator, longParts[8]) == divisor >> 63
                    && !(dividend == Long.MIN_VALUE && divisor == -1)) {
                return dividend % divisor == 0 ? null : Constraint.MULTIPLE_OF;
            }
        }
        return isMultiple(BigInteger.valueOf(numerator), BigInteger.valueOf(denominator), multipleOf) ? null
                : Constraint.MULTIPLE_OF;
    }

    /** As {@link #judge(long, long)}, of parts past a {@code long}. */
    private Constraint judge(BigInteger numerator, BigInteger denominator) {
        for (int i = 0; i < BOUNDS.length; i++) {
            if (bounds[i] != null && breaks(i, compare(numerator, denominator, bounds[i]))) {
                return BOUNDS[i];
            }
        }
        return multipleOf != null && !isMultiple(numerator, denominator, multipleOf) ? Constraint.MULTIPLE_OF : null;
    }

    /** Whether a value that compares to the {@code i}th bound as {@code sign} does breaks it. */
    private static boolean breaks(int i, int sign) {
        return switch (i) {
            case 0 -> sign < 0;
            case 1 -> sign <= 0;
            case 2 -> sign > 0;
            default -> sign >= 0;
        };
    }

    /**
     * The sign of a/b − c/d, both denominators positive: of a·d − c·b, each product exact in 128 bits, its high words
     * compared signed and its low words unsigned.
     */
    private static int compare(long a, long b, long c, long d) {
        long high = Math.multiplyHigh(a, d);
        long otherHigh = Math.multiplyHigh(c, b);
        return high != otherHigh ? Long.compare(high, otherHigh) : Long.compareUnsigned(a * d, c * b);
    }

    private static int compare(BigInteger numerator, BigInteger denominator, Rational bound) {
        return numerator.multiply(bound.denominator()).compareTo(bound.numerator().multiply(denominator));
    }

    /** Whether {@code value} / {@code step} is an integer: a/b over c/d is a·d over b·c, both denominators positive. */
    private static boolean isMultiple(BigInteger numerator, BigInteger denominator, Rational step) {
        BigInteger dividend = numerator.multiply(step.denominator());
        BigInteger divisor = denominator.multiply(step.numerator());
        return dividend.remainder(divisor).signum() == 0;
    }

    /**
     * What a read of a {@code RationalFormat} throws in place of a value it refuses: the format is built with one, and
     * throws what it answers, so that the caller owns the refusal's type and its wording. It is called only where a
     * read refuses, and answers the exception to throw, which must not be null.
     *
     * <p>Each method is handed the text the read was given, the very sequence and not a copy, with the range read; then
     * the format, whose options a caller may read back; then why it refused and the figures of what was broken. The
     * sequence must not be retained past the call. An index is into the sequence, counted from its start and not from
     * {@code from}. No read of a fraction refuses for a limit, or for a constraint without a figure, so there is no
     * method for either.
     */
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which the read cannot take, for {@code reason} at
         * {@code index}: no {@code rational}, a denominator of zero among them, and a special value whole, {@code NAN}
         * or {@code INFINITY} at its first character.
         */
        RuntimeException syntax(CharSequence text, int from, int to, RationalFormat format, Reason reason, int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, of {@code count} code points, whose length breaks
         * {@code constraint}, {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}, of the bound in force
         * {@code bound}.
         */
        RuntimeException length(CharSequence text, int from, int to, RationalFormat format, Constraint constraint,
                long count, long bound);

        /**
         * The exception for {@code [from, to)} of {@code text}, whose value breaks {@code constraint}, the first of the
         * bounds and the step it breaks in that order: {@link Constraint#MIN}, {@link Constraint#EXCLUSIVE_MIN},
         * {@link Constraint#MAX}, {@link Constraint#EXCLUSIVE_MAX} or {@link Constraint#MULTIPLE_OF}. {@code bound} is
         * that option as the builder was given it, the step for the last. It is never handed a NaN: a fraction holds none.
         */
        RuntimeException bound(CharSequence text, int from, int to, RationalFormat format, Constraint constraint,
                Rational bound);

        /** The refusal that answers the library's exceptions, each with its figures and nothing of the text. */
        static ReadRefusal throwing() {
            return THROWING_READ;
        }
    }

    /**
     * What a write of a {@code RationalFormat} throws in place of a value it refuses: the format is built with one, and
     * throws what it answers. A write refuses where the format's read would refuse the text it writes, and the sink is
     * then as it was. It answers the exception to throw, which must not be null.
     *
     * <p>A method is handed text, not the value: of a write of a {@code String}, the caller's own; of a write of a
     * value, the text the write would have appended had it not refused, the numerator, a {@code /} and the denominator
     * as they were given, which the bounds do not change. That text is made only where this refusal is called, and
     * never by {@link #throwing()} or a check. An index is into the text handed, from 0. A length is handed no text,
     * since a fraction of many digits is a large value. No write of a fraction reaches a limit.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, which the format's read would refuse for {@code reason} at {@code index}: of
         * a write by parts, a denominator of zero or less, {@code 1/0} or {@code 1/-2}, the syntax {@code CHARACTER}
         * at the denominator's first character; of a text given, any the read refuses so, a special value whole as
         * {@code NAN} or {@code INFINITY} at its first character among them.
         */
        RuntimeException syntax(CharSequence text, RationalFormat format, Reason reason, int index);

        /**
         * The exception for a text of {@code count} code points, which breaks {@code constraint},
         * {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}, of the bound in force {@code bound}. Of
         * parts too long for their digits to be made, {@code count} is still the text's, exactly.
         */
        RuntimeException length(RationalFormat format, Constraint constraint, long count, long bound);

        /**
         * The exception for {@code text}, whose value breaks {@code constraint}, a bound or the step, as
         * {@link ReadRefusal#bound} is handed it: {@code bound} is that option. It is never handed a NaN.
         */
        RuntimeException bound(CharSequence text, RationalFormat format, Constraint constraint, Rational bound);

        /** The refusal that answers the library's exceptions, each with its figures and nothing of the text. */
        static WriteRefusal throwing() {
            return THROWING_WRITE;
        }
    }

    /**
     * The options of a {@link RationalFormat}, each off or unset until given, and its refusals, each the library's
     * until given; an option given twice is the second. {@code min} and {@code exclusiveMin} are one or the other, and
     * so are {@code max} and {@code exclusiveMax}: {@link #build()} refuses both of either given.
     */
    public static final class Builder {

        private boolean plusSign;
        private boolean separators;
        private boolean radixPrefixes;
        private boolean leadingZeros;
        private Long minLength;
        private Long maxLength;
        private Rational min;
        private Rational exclusiveMin;
        private Rational max;
        private Rational exclusiveMax;
        private Rational multipleOf;
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /** A builder of the same options, which nothing else holds: what a format keeps of the options it was built of. */
        Builder copy() {
            Builder copy = new Builder();
            copy.plusSign = plusSign;
            copy.separators = separators;
            copy.radixPrefixes = radixPrefixes;
            copy.leadingZeros = leadingZeros;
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

        /** As {@link NumberGrammar.Builder#allowSeparators}, in the numerator and the denominator. */
        public Builder allowSeparators(boolean allow) {
            separators = allow;
            return this;
        }

        /**
         * As {@link NumberGrammar.Builder#allowRadixPrefixes}, which reads no {@code rational} it would not read
         * without it: a based integer is no term of one.
         */
        public Builder allowRadixPrefixes(boolean allow) {
            radixPrefixes = allow;
            return this;
        }

        /**
         * As {@link NumberGrammar.Builder#allowLeadingZeros}, in the numerator and the denominator; a denominator of
         * zeros alone is still refused.
         */
        public Builder allowLeadingZeros(boolean allow) {
            leadingZeros = allow;
            return this;
        }

        /** As {@link NumberGrammar.Builder#minLength}. */
        public Builder minLength(long codePoints) {
            minLength = codePoints;
            return this;
        }

        /**
         * As {@link NumberGrammar.Builder#maxLength}, 128 until given, and {@link RationalFormat#maxLengthCeiling()} at
         * most.
         */
        public Builder maxLength(long codePoints) {
            maxLength = codePoints;
            return this;
        }

        /** The least value admitted. */
        public Builder min(Rational min) {
            this.min = Objects.requireNonNull(min, "min");
            return this;
        }

        /** The value every value admitted is greater than. */
        public Builder exclusiveMin(Rational exclusiveMin) {
            this.exclusiveMin = Objects.requireNonNull(exclusiveMin, "exclusiveMin");
            return this;
        }

        /** The greatest value admitted. */
        public Builder max(Rational max) {
            this.max = Objects.requireNonNull(max, "max");
            return this;
        }

        /** The value every value admitted is less than. */
        public Builder exclusiveMax(Rational exclusiveMax) {
            this.exclusiveMax = Objects.requireNonNull(exclusiveMax, "exclusiveMax");
            return this;
        }

        /** Admits only an integer multiple of {@code multipleOf}, which is greater than zero. */
        public Builder multipleOf(Rational multipleOf) {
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
         *         ({@link NumberGrammar.Builder#build()}), where a part of a bound or the step has more than 1,024
         *         digits, where {@code min} and {@code exclusiveMin} are both set, or {@code max} and
         *         {@code exclusiveMax}, where {@code multipleOf} is not greater than zero, or where the options admit
         *         no value
         */
        public RationalFormat build() {
            NumberGrammar grammar = NumberGrammar.builder().allowPlusSign(plusSign).allowSeparators(separators)
                    .allowRadixPrefixes(radixPrefixes).allowLeadingZeros(leadingZeros)
                    .minLength(Formats.figure(minLength, 0))
                    .maxLength(Formats.figure(maxLength, NumberGrammar.DEFAULT_MAX_LENGTH)).build();
            for (Rational option : new Rational[] {min, exclusiveMin, max, exclusiveMax, multipleOf}) {
                if (option != null && (Formats.tooWide(option.numerator()) || Formats.tooWide(option.denominator()))) {
                    throw new IllegalArgumentException(option + " has a part of more than "
                            + NumberConstraints.MOST_DIGITS + " digits, and an option has at most that many");
                }
            }
            if (min != null && exclusiveMin != null) {
                throw new IllegalArgumentException("min " + min + " and exclusiveMin " + exclusiveMin
                        + " are both set, and a lower bound is one or the other");
            }
            if (max != null && exclusiveMax != null) {
                throw new IllegalArgumentException("max " + max + " and exclusiveMax " + exclusiveMax
                        + " are both set, and an upper bound is one or the other");
            }
            if (multipleOf != null && multipleOf.numerator().signum() <= 0) {
                throw new IllegalArgumentException("multipleOf " + multipleOf + " is not greater than zero, and a step "
                        + "is");
            }
            boolean lowerExclusive = exclusiveMin != null;
            boolean upperExclusive = exclusiveMax != null;
            Rational lower = lowerExclusive ? exclusiveMin : min;
            Rational upper = upperExclusive ? exclusiveMax : max;
            if (lower != null && upper != null) {
                int sign = lower.compareTo(upper);
                if (sign > 0 || sign == 0 && (lowerExclusive || upperExclusive)) {
                    throw new IllegalArgumentException("the bounds " + lower + " and " + upper
                            + " leave no value between them");
                }
                if (multipleOf != null) {
                    // The multiples k·step within the bounds: k from the least above lower to the greatest below upper.
                    BigInteger first = Formats.quotientFloor(lower, multipleOf).add(BigInteger.ONE);
                    if (!lowerExclusive && isMultiple(lower.numerator(), lower.denominator(), multipleOf)) {
                        first = first.subtract(BigInteger.ONE);
                    }
                    BigInteger last = Formats.quotientFloor(upper, multipleOf);
                    if (upperExclusive && isMultiple(upper.numerator(), upper.denominator(), multipleOf)) {
                        last = last.subtract(BigInteger.ONE);
                    }
                    if (first.compareTo(last) > 0) {
                        throw new IllegalArgumentException("the bounds " + lower + " and " + upper
                                + " leave no multiple of multipleOf " + multipleOf + " between them");
                    }
                }
            }
            return new RationalFormat(this, grammar);
        }
    }
}
