package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;

/**
 * Reads an integer's text to a {@code byte}, a {@code short}, an {@code int}, a {@code long} or a {@link BigInteger},
 * and writes each back, under one set of options: from {@link #builder()}. Immutable, and as safe to share between
 * threads as the refusals it is built with; safe where it is given none.
 *
 * <p>Each read is named for the type it answers, {@code read} and the type's name, and each write is
 * {@code write(StringBuilder, value)}, overloaded by the value's type. A read takes a whole text or a range
 * {@code [from, to)} of one. It reads RFC 8259's integer, {@code -} and digits with no leading zero, and what the
 * builder's switches add: a {@code +}, separators, a radix prefix, leading zeros, and with
 * {@link Builder#allowIntegralDecimals} a decimal whose value is an integer. A text of a length the options refuse is
 * refused first, then one that is no integer, then a value outside the format's {@link Builder#size size}, as the
 * constraint {@link NumberConstraintException.Constraint#SIZE}, then a value past the read's type, as the limit
 * {@link NumberLimitException.Limit#RANGE} whose bound is the end of that type's range it is past, and then a value
 * the bounds or the step refuse. A read of a {@code byte}, a {@code short}, an {@code int} or a {@code long} boxes
 * nothing, and refuses through the format's {@link ReadRefusal}.
 *
 * <p>{@link #readUnsignedLong} and {@link #readUnsignedInt} read an unsigned {@code long} and an unsigned {@code int},
 * 0 to 2^64 - 1 and 0 to 2^32 - 1, and answer the value's bits in the signed type, as {@link Long#parseUnsignedLong}
 * does: {@code 18446744073709551615} is {@code -1L}. {@link #writeUnsigned(StringBuilder, long)} and
 * {@link #writeUnsigned(StringBuilder, int)} write such bits as the unsigned value, and {@code write} of the same
 * {@code -1L} writes {@code -1}. The two of each shape are apart by their names alone: a caller that binds a read or a
 * write by its parameters and its answer meets both, and tells them apart by the name or by a wrapper of its own. The
 * size judges the value read, and never reinterprets the bits of a signed read or write: under an unsigned size of 64
 * bits {@code write(sink, -1L)} is refused {@code SIZE} and never writes {@code 18446744073709551615}.
 *
 * <p>A write appends the value's digits, and a {@code -} before a negative one, which every read of a type that holds
 * the value reads back to it. It refuses where such a read would refuse that text, through the format's
 * {@link WriteRefusal}, and the sink is then as it was: the bounds on the text's length and on its digits refuse a
 * text written as they refuse one read, and the bounds and the step judge the value.
 *
 * <p>{@link #readString} judges a text as the read of a {@link BigInteger} does and answers it as given, and
 * {@link #write(StringBuilder, String)} appends a text as given where that read admits it: the one write that may
 * write a spelling the switches admit beyond the standard's. {@link #isValid} answers whether that read admits a
 * text, and each {@code tryRead} read answers its read's value or empty; neither makes an exception or calls a
 * refusal for a text refused.
 *
 * <p>With {@link Builder#allowIntegralDecimals} and a {@code maxLength}, the reads part on a text within
 * {@code maxLength} whose value has more digits than it written out: {@code 777E12} under a {@code maxLength} of 9.
 * {@link #readBigInteger} refuses it {@code MAX_LENGTH}, by the hub's rule for an {@code integer}, which holds the
 * value's digits; so do {@link #readString}, {@link #isValid}, {@link #isWritable(CharSequence)} and
 * {@link #write(StringBuilder, String)}, which judge a text as it does. {@link #readLong}, {@link #readInt},
 * {@link #readShort}, {@link #readByte} and their {@code tryRead} reads hold {@code maxLength} to the text alone, by
 * the hub's rule for an {@code int64}, and answer 777000000000000, which {@link #write(StringBuilder, long)} then
 * refuses {@code MAX_LENGTH}, since its text is the 15 digits. Without {@code allowIntegralDecimals} a text's length
 * is its digits', and every read agrees.
 */
public final class IntegerFormat {

    private static final long LEAST_INT = Integer.MIN_VALUE;
    private static final long GREATEST_INT = Integer.MAX_VALUE;
    /** The upper end of an unsigned {@code int}'s range, 2^32 - 1. */
    private static final long GREATEST_UNSIGNED_INT = 0xffff_ffffL;

    private final NumberGrammar grammar;
    /** Null where no bound and no step is set, so that such a format judges nothing. */
    private final Bounds bounds;
    /** Null where no size is set. */
    private final SizeRange size;
    /** The format's read refusal, bound to it, as the parsers and the judging call it. */
    private final Formats.Refusals reads;
    /** The format's write refusal, bound to it. */
    private final Formats.Refusals writes;
    /** Each a parser of the grammar with no constraint, whose {@code long} refusal names its own type's range. */
    private final NumberParser longs;
    private final NumberParser ints;
    private final NumberParser shorts;
    private final NumberParser bytes;
    /** A parser of the same reading, whose unsigned read's refusal names an unsigned {@code int}'s range. */
    private final NumberParser unsignedInts;
    /**
     * A parser of the same reading for the check and the try reads, whose refusal reports the verdict apart from the
     * value ({@link Formats#checking()}): one scan of a text, and none again for a refused text or the value 0.
     */
    private final NumberParser checks;
    /** A parser of the same reading whose refusals answer what {@link #writes} does: a write of a text. */
    private final NumberParser written;
    private final boolean integralDecimals;

    private static final ReadRefusal THROWING_READ = new ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, IntegerFormat format, Reason reason,
                int index) {
            return Formats.THROWING.syntax(text, from, to, reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, IntegerFormat format,
                Constraint constraint, long count, long bound) {
            return Formats.THROWING.length(text, from, to, constraint, count, bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, IntegerFormat format,
                Constraint constraint, BigInteger bound) {
            return Formats.THROWING.constraint(text, from, to, constraint);
        }

        @Override
        public RuntimeException size(CharSequence text, int from, int to, IntegerFormat format, IntegerSize size) {
            return Formats.THROWING.size(text, from, to, size);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, IntegerFormat format, Limit limit,
                long bound, int index) {
            return Formats.THROWING.limit(text, from, to, limit, bound, index);
        }
    };

    private static final WriteRefusal THROWING_WRITE = new WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, IntegerFormat format, Reason reason, int index) {
            return Formats.THROWING.syntax(text, 0, 0, reason, index);
        }

        @Override
        public RuntimeException length(IntegerFormat format, Constraint constraint, long count, long bound) {
            return Formats.THROWING.length(null, 0, 0, constraint, count, bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, IntegerFormat format, Constraint constraint,
                BigInteger bound) {
            return Formats.THROWING.constraint(text, 0, 0, constraint);
        }

        @Override
        public RuntimeException size(CharSequence text, IntegerFormat format, IntegerSize size) {
            return Formats.THROWING.size(text, 0, 0, size);
        }
    };

    /**
     * The format of no option set and the library's refusals: by the family's rule, the standard's reading under the
     * library's default bounds. The one place its name is given.
     */
    public static final IntegerFormat STANDARD = builder().build();

    /** The options the format was built of, which no caller holds. */
    private final Builder options;

    private IntegerFormat(Builder builder, NumberGrammar grammar, Bounds bounds, SizeRange size) {
        this.options = builder.copy();
        this.grammar = grammar;
        this.bounds = bounds;
        this.size = size;
        this.reads = reads(builder.readRefusal);
        this.writes = writes(builder.writeRefusal);
        this.longs = parser(builder, grammar).longRefusal(Formats.reading(reads))
                .bigIntegerRefusal(Formats.reading(reads)).build();
        this.ints = parser(builder, grammar).longRefusal(Formats.narrowing(reads, LEAST_INT, GREATEST_INT)).build();
        this.shorts = parser(builder, grammar).longRefusal(Formats.narrowing(reads, Short.MIN_VALUE, Short.MAX_VALUE))
                .build();
        this.bytes = parser(builder, grammar).longRefusal(Formats.narrowing(reads, Byte.MIN_VALUE, Byte.MAX_VALUE))
                .build();
        this.unsignedInts = parser(builder, grammar)
                .longRefusal(Formats.narrowingUnsigned(reads, GREATEST_UNSIGNED_INT)).build();
        this.checks = parser(builder, grammar).longRefusal(Formats.checking()).bigIntegerRefusal(Formats.checking())
                .build();
        this.written = parser(builder, grammar).bigIntegerRefusal(Formats.reading(writes)).build();
        this.integralDecimals = builder.integralDecimals;
    }

    /** A parser of the grammar and the size, with no bound: the format judges the bounds itself, after the range. */
    private static NumberParser.Builder parser(Builder builder, NumberGrammar grammar) {
        NumberParser.Builder parser = NumberParser.builder(grammar).allowIntegralDecimals(builder.integralDecimals);
        return builder.size == null ? parser : parser.size(builder.size);
    }

    /** {@code refusal} bound to the format: the library's own as the library's exceptions. */
    private Formats.Refusals reads(ReadRefusal refusal) {
        if (refusal == THROWING_READ) {
            return Formats.THROWING;
        }
        return new Formats.Refusals() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return refusal.syntax(text, from, to, IntegerFormat.this, reason, index);
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, Constraint constraint, long count,
                    long bound) {
                return refusal.length(text, from, to, IntegerFormat.this, constraint, count, bound);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint) {
                return refusal.bound(text, from, to, IntegerFormat.this, constraint, option(constraint));
            }

            @Override
            public RuntimeException size(CharSequence text, int from, int to, IntegerSize size) {
                return refusal.size(text, from, to, IntegerFormat.this, size);
            }

            @Override
            public RuntimeException limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
                return refusal.limit(text, from, to, IntegerFormat.this, limit, bound, index);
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
                return refusal.syntax(text, IntegerFormat.this, reason, index);
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, Constraint constraint, long count,
                    long bound) {
                return refusal.length(IntegerFormat.this, constraint, count, bound);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint) {
                return refusal.bound(text, IntegerFormat.this, constraint, option(constraint));
            }

            @Override
            public RuntimeException size(CharSequence text, int from, int to, IntegerSize size) {
                return refusal.size(text, IntegerFormat.this, size);
            }

            @Override
            public RuntimeException limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
                throw new AssertionError("no write of an integer reaches a limit");
            }
        };
    }

    /** The option {@code constraint}, a bound or the step, names: the bound a value broke. */
    private BigInteger option(Constraint constraint) {
        return switch (constraint) {
            case MIN -> options.min;
            case EXCLUSIVE_MIN -> options.exclusiveMin;
            case MAX -> options.max;
            case EXCLUSIVE_MAX -> options.exclusiveMax;
            default -> options.multipleOf;
        };
    }

    /** A builder of RFC 8259's integer, every switch off, no bound and no step, and every refusal the library's. */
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

    /** Whether the grammar reads a special value: as {@link Builder#allowSpecialValues} was given. */
    public boolean allowSpecialValues() {
        return options.specialValues;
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

    /** Whether a decimal whose value is an integer is read: as {@link Builder#allowIntegralDecimals} was given. */
    public boolean allowIntegralDecimals() {
        return options.integralDecimals;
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
    public Optional<BigInteger> min() {
        return Optional.ofNullable(options.min);
    }

    /** The value every value admitted is greater than, where given. */
    public Optional<BigInteger> exclusiveMin() {
        return Optional.ofNullable(options.exclusiveMin);
    }

    /** The greatest value admitted, where given. */
    public Optional<BigInteger> max() {
        return Optional.ofNullable(options.max);
    }

    /** The value every value admitted is less than, where given. */
    public Optional<BigInteger> exclusiveMax() {
        return Optional.ofNullable(options.exclusiveMax);
    }

    /** The step every value admitted is a multiple of, where given. */
    public Optional<BigInteger> multipleOf() {
        return Optional.ofNullable(options.multipleOf);
    }

    /** The size every value admitted is within, where given: as {@link Builder#size} was given. */
    public Optional<IntegerSize> size() {
        return Optional.ofNullable(options.size);
    }

    /** As {@link #readByte(CharSequence, int, int)}, of the whole of {@code text}. */
    public byte readByte(CharSequence text) {
        return readByte(text, 0, Formats.length(text));
    }

    /**
     * The {@code byte} {@code [from, to)} of {@code text} names. With {@code allowIntegralDecimals}, the grammar's
     * {@code maxLength} holds the text and not the value's digits written out, but a byte's read never parts from
     * {@link #readBigInteger} (the class's note): a text with an exponent has at least as many code points as a byte
     * written out, so {@code 1E2} under a {@code maxLength} of 3 is 100 to both.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused or its value is past a {@code byte}'s range
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public byte readByte(CharSequence text, int from, int to) {
        return (byte) narrow(bytes.parseLong(text, from, to), text, from, to, Byte.MIN_VALUE, Byte.MAX_VALUE);
    }

    /** As {@link #readShort(CharSequence, int, int)}, of the whole of {@code text}. */
    public short readShort(CharSequence text) {
        return readShort(text, 0, Formats.length(text));
    }

    /**
     * The {@code short} {@code [from, to)} of {@code text} names. With {@code allowIntegralDecimals}, the grammar's
     * {@code maxLength} holds the text and not the value's digits written out, so this admits a text such as
     * {@code 1E4} under a {@code maxLength} of 3 that {@link #readBigInteger} refuses (the class's note).
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused or its value is past a {@code short}'s range
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public short readShort(CharSequence text, int from, int to) {
        return (short) narrow(shorts.parseLong(text, from, to), text, from, to, Short.MIN_VALUE,
                Short.MAX_VALUE);
    }

    /** As {@link #readInt(CharSequence, int, int)}, of the whole of {@code text}. */
    public int readInt(CharSequence text) {
        return readInt(text, 0, Formats.length(text));
    }

    /**
     * The {@code int} {@code [from, to)} of {@code text} names. With {@code allowIntegralDecimals}, the grammar's
     * {@code maxLength} holds the text and not the value's digits written out, so this admits a text such as
     * {@code 2E9} under a {@code maxLength} of 3 that {@link #readBigInteger} refuses (the class's note).
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused or its value is past an {@code int}'s range
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public int readInt(CharSequence text, int from, int to) {
        return (int) narrow(ints.parseLong(text, from, to), text, from, to, LEAST_INT, GREATEST_INT);
    }

    /** As {@link #readLong(CharSequence, int, int)}, of the whole of {@code text}. */
    public long readLong(CharSequence text) {
        return readLong(text, 0, Formats.length(text));
    }

    /**
     * The {@code long} {@code [from, to)} of {@code text} names. With {@code allowIntegralDecimals}, the grammar's
     * {@code maxLength} holds the text and not the value's digits written out, so this admits a text such as
     * {@code 777E12} under a {@code maxLength} of 9 that {@link #readBigInteger} refuses (the class's note).
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused or its value is past a {@code long}'s range
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public long readLong(CharSequence text, int from, int to) {
        long value = longs.parseLong(text, from, to);
        Constraint broken = bounds == null ? null : bounds.judge(value);
        if (broken != null) {
            throw reads.constraint(text, from, to, broken);
        }
        return value;
    }

    /** As {@link #readUnsignedInt(CharSequence, int, int)}, of the whole of {@code text}. */
    public int readUnsignedInt(CharSequence text) {
        return readUnsignedInt(text, 0, Formats.length(text));
    }

    /**
     * The unsigned {@code int} {@code [from, to)} of {@code text} names, 0 to 4,294,967,295, as its 32 bits: so
     * {@code 4294967295} is -1, as {@link Integer#toUnsignedLong} reads it back. A negative value is past the range's
     * lower end, the limit {@link Limit#RANGE} of the figure 0, and {@code -0} is 0; one past 2<sup>32</sup> - 1 is
     * past its upper end, of the figure 4,294,967,295. A value outside the format's size is refused
     * {@link Constraint#SIZE} before the range is judged, so {@code -1} is that under an unsigned size. The bounds and
     * the step judge the unsigned value. With
     * {@code allowIntegralDecimals}, the grammar's {@code maxLength} holds the text alone, as {@link #readInt} does.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused or its value is past an unsigned {@code int}'s
     *         range
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public int readUnsignedInt(CharSequence text, int from, int to) {
        long value = unsignedInts.parseUnsignedLong(text, from, to);
        if (Long.compareUnsigned(value, GREATEST_UNSIGNED_INT) > 0) {
            throw reads.limit(text, from, to, Limit.RANGE, GREATEST_UNSIGNED_INT, from);
        }
        Constraint broken = bounds == null ? null : bounds.judge(value);
        if (broken != null) {
            throw reads.constraint(text, from, to, broken);
        }
        return (int) value;
    }

    /** As {@link #readUnsignedLong(CharSequence, int, int)}, of the whole of {@code text}. */
    public long readUnsignedLong(CharSequence text) {
        return readUnsignedLong(text, 0, Formats.length(text));
    }

    /**
     * The unsigned {@code long} {@code [from, to)} of {@code text} names, 0 to 2<sup>64</sup> - 1, as its 64 bits: so
     * {@code 18446744073709551615} is -1, as {@link Long#toUnsignedString(long)} writes it back. A negative value is
     * past the range's lower end, the limit {@link Limit#RANGE} of the figure 0, and {@code -0} is 0; one past
     * 2<sup>64</sup> - 1 is past its upper end, whose figure is that end's bits, -1, since no {@code long} holds the
     * end. A value outside the format's size is refused {@link Constraint#SIZE} before the range is judged, so
     * {@code -1} is that under an unsigned size. The bounds and the step judge the unsigned value. With
     * {@code allowIntegralDecimals}, the grammar's
     * {@code maxLength} holds the text alone, as {@link #readLong} does.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused or its value is past an unsigned
     *         {@code long}'s range
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public long readUnsignedLong(CharSequence text, int from, int to) {
        long value = longs.parseUnsignedLong(text, from, to);
        Constraint broken = bounds == null ? null : bounds.judgeUnsigned(value);
        if (broken != null) {
            throw reads.constraint(text, from, to, broken);
        }
        return value;
    }

    /** As {@link #readBigInteger(CharSequence, int, int)}, of the whole of {@code text}. */
    public BigInteger readBigInteger(CharSequence text) {
        return readBigInteger(text, 0, Formats.length(text));
    }

    /**
     * The {@link BigInteger} {@code [from, to)} of {@code text} names. The grammar's {@code maxLength} holds the
     * digits of an integral decimal's value written out, as well as the text, so that this refuses a text such as
     * {@code 777E12} under a {@code maxLength} of 9 that {@link #readLong} and the narrower reads admit (the class's
     * note).
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public BigInteger readBigInteger(CharSequence text, int from, int to) {
        BigInteger value = longs.parseBigInteger(text, from, to);
        Constraint broken = bounds == null ? null : bounds.judge(value);
        if (broken != null) {
            throw reads.constraint(text, from, to, broken);
        }
        return value;
    }

    private long narrow(long value, CharSequence text, int from, int to, long least, long greatest) {
        if (value < least || value > greatest) {
            throw reads.limit(text, from, to, Limit.RANGE, value < least ? least : greatest, from);
        }
        Constraint broken = bounds == null ? null : bounds.judge(value);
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
     * The text {@code [from, to)} of {@code text}, as written, where {@link #readBigInteger} admits it: judged by every
     * option, and answered as text and not as a number. A whole {@code String} is answered itself. With
     * {@code allowIntegralDecimals} it refuses, as {@link #readBigInteger} does, a text such as {@code 777E12} under a
     * {@code maxLength} of 9, which {@link #readLong} and the narrower reads admit (the class's note).
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where {@link #readBigInteger} refuses the text
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public String readString(CharSequence text, int from, int to) {
        // A long first, as the check does, so that a text a long holds builds no BigInteger.
        if (!integralDecimals) {
            long value;
            try {
                value = checks.parseLong(text, from, to);
            } catch (Formats.Refused refused) {
                // Refused, or past a long: the BigInteger read refuses it through the caller's refusal, or reads it.
                readBigInteger(text, from, to);
                return Formats.string(text, from, to);
            }
            Constraint broken = bounds == null ? null : bounds.judge(value);
            if (broken != null) {
                throw reads.constraint(text, from, to, broken);
            }
            return Formats.string(text, from, to);
        }
        readBigInteger(text, from, to);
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
     * Whether {@link #readBigInteger} admits {@code [from, to)} of {@code text}, the bounds and the step judged: the
     * verdict of an integer of any width, which says nothing of a narrower type's range. It makes no exception, and
     * calls no refusal, for a text refused. With {@code allowIntegralDecimals} it is false, as {@link #readBigInteger}
     * refuses it, for a text such as {@code 777E12} under a {@code maxLength} of 9, which {@link #readLong} and the
     * narrower reads admit (the class's note).
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public boolean isValid(CharSequence text, int from, int to) {
        // An integral decimal is held to maxLength written out by a BigInteger read alone, and so read by it.
        if (!integralDecimals) {
            try {
                long value = checks.parseLong(text, from, to);
                return bounds == null || bounds.judge(value) == null;
            } catch (Formats.Refused refused) {
                if (refused != Formats.PAST) {
                    return false;
                }
            }
        }
        // Past a long, a second scan, which builds the BigInteger; or an integral decimal, read by it alone.
        try {
            BigInteger value = checks.parseBigInteger(text, from, to);
            return bounds == null || bounds.judge(value) == null;
        } catch (Formats.Refused refused) {
            return false;
        }
    }

    /** As {@link #tryReadByte(CharSequence, int, int)}, of the whole of {@code text}. */
    public OptionalInt tryReadByte(CharSequence text) {
        return tryReadByte(text, 0, Formats.length(text));
    }

    /**
     * What {@link #readByte(CharSequence, int, int)} answers, as an {@code int}, and empty where it would refuse, with
     * no exception made and no refusal called. The JDK has no optional {@code byte}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public OptionalInt tryReadByte(CharSequence text, int from, int to) {
        try {
            long value = checks.parseLong(text, from, to);
            return within(value, Byte.MIN_VALUE, Byte.MAX_VALUE) ? OptionalInt.of((int) value) : OptionalInt.empty();
        } catch (Formats.Refused refused) {
            return OptionalInt.empty();
        }
    }

    /** As {@link #tryReadShort(CharSequence, int, int)}, of the whole of {@code text}. */
    public OptionalInt tryReadShort(CharSequence text) {
        return tryReadShort(text, 0, Formats.length(text));
    }

    /**
     * What {@link #readShort(CharSequence, int, int)} answers, as an {@code int}, and empty where it would refuse,
     * with no exception made and no refusal called. The JDK has no optional {@code short}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public OptionalInt tryReadShort(CharSequence text, int from, int to) {
        try {
            long value = checks.parseLong(text, from, to);
            return within(value, Short.MIN_VALUE, Short.MAX_VALUE) ? OptionalInt.of((int) value) : OptionalInt.empty();
        } catch (Formats.Refused refused) {
            return OptionalInt.empty();
        }
    }

    /** As {@link #tryReadInt(CharSequence, int, int)}, of the whole of {@code text}. */
    public OptionalInt tryReadInt(CharSequence text) {
        return tryReadInt(text, 0, Formats.length(text));
    }

    /**
     * What {@link #readInt(CharSequence, int, int)} answers, and empty where it would refuse, with no exception made
     * and no refusal called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public OptionalInt tryReadInt(CharSequence text, int from, int to) {
        try {
            long value = checks.parseLong(text, from, to);
            return within(value, LEAST_INT, GREATEST_INT) ? OptionalInt.of((int) value) : OptionalInt.empty();
        } catch (Formats.Refused refused) {
            return OptionalInt.empty();
        }
    }

    /** As {@link #tryReadLong(CharSequence, int, int)}, of the whole of {@code text}. */
    public OptionalLong tryReadLong(CharSequence text) {
        return tryReadLong(text, 0, Formats.length(text));
    }

    /**
     * What {@link #readLong(CharSequence, int, int)} answers, and empty where it would refuse, with no exception made
     * and no refusal called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public OptionalLong tryReadLong(CharSequence text, int from, int to) {
        try {
            long value = checks.parseLong(text, from, to);
            return within(value, Long.MIN_VALUE, Long.MAX_VALUE) ? OptionalLong.of(value) : OptionalLong.empty();
        } catch (Formats.Refused refused) {
            return OptionalLong.empty();
        }
    }

    /** As {@link #tryReadUnsignedInt(CharSequence, int, int)}, of the whole of {@code text}. */
    public OptionalInt tryReadUnsignedInt(CharSequence text) {
        return tryReadUnsignedInt(text, 0, Formats.length(text));
    }

    /**
     * What {@link #readUnsignedInt(CharSequence, int, int)} answers, its 32 bits, and empty where it would refuse,
     * with no exception made and no refusal called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public OptionalInt tryReadUnsignedInt(CharSequence text, int from, int to) {
        try {
            long value = checks.parseUnsignedLong(text, from, to);
            return Long.compareUnsigned(value, GREATEST_UNSIGNED_INT) <= 0
                    && (bounds == null || bounds.judge(value) == null) ? OptionalInt.of((int) value)
                    : OptionalInt.empty();
        } catch (Formats.Refused refused) {
            return OptionalInt.empty();
        }
    }

    /** As {@link #tryReadUnsignedLong(CharSequence, int, int)}, of the whole of {@code text}. */
    public OptionalLong tryReadUnsignedLong(CharSequence text) {
        return tryReadUnsignedLong(text, 0, Formats.length(text));
    }

    /**
     * What {@link #readUnsignedLong(CharSequence, int, int)} answers, its 64 bits, and empty where it would refuse,
     * with no exception made and no refusal called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public OptionalLong tryReadUnsignedLong(CharSequence text, int from, int to) {
        try {
            long value = checks.parseUnsignedLong(text, from, to);
            return bounds == null || bounds.judgeUnsigned(value) == null ? OptionalLong.of(value)
                    : OptionalLong.empty();
        } catch (Formats.Refused refused) {
            return OptionalLong.empty();
        }
    }

    /** As {@link #tryReadBigInteger(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<BigInteger> tryReadBigInteger(CharSequence text) {
        return tryReadBigInteger(text, 0, Formats.length(text));
    }

    /**
     * What {@link #readBigInteger(CharSequence, int, int)} answers, and empty where it would refuse, with no exception
     * made and no refusal called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public Optional<BigInteger> tryReadBigInteger(CharSequence text, int from, int to) {
        try {
            BigInteger value = checks.parseBigInteger(text, from, to);
            return bounds == null || bounds.judge(value) == null ? Optional.of(value) : Optional.empty();
        } catch (Formats.Refused refused) {
            return Optional.empty();
        }
    }

    private boolean within(long value, long least, long greatest) {
        return value >= least && value <= greatest && (bounds == null || bounds.judge(value) == null);
    }

    /**
     * Whether {@link #write(StringBuilder, String)} would write {@code text}: true exactly where the write would append
     * it, and false where its refusal would be called. It is {@link #isValid(CharSequence)}, by the name a write's
     * check has, and so mirrors {@link #readBigInteger}, and not {@link #readLong} where the two part (the class's
     * note); it writes nothing and calls no refusal.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public boolean isWritable(CharSequence text) {
        return isValid(Objects.requireNonNull(text, "text"));
    }

    /**
     * Appends {@code text} to {@code sink} as it is, where {@link #readString} admits it, so that a field held as text
     * is written as it was read: the one write that may write a spelling the switches admit beyond the standard's.
     * It mirrors {@link #readBigInteger}, so that with {@code allowIntegralDecimals} it refuses a text such as
     * {@code 777E12} under a {@code maxLength} of 9 that {@link #readLong} admits (the class's note).
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link NumberParserException}, where the read would refuse the text, with the read's reason and index
     * @throws NullPointerException if {@code sink} or {@code text} is null
     */
    public void write(StringBuilder sink, String text) {
        Objects.requireNonNull(sink, "sink");
        int to = Formats.length(text);
        Constraint broken = null;
        boolean held = false;
        // A long first, as the check does, so that a text a long holds builds no BigInteger.
        if (!integralDecimals) {
            try {
                long value = checks.parseLong(text, 0, to);
                broken = bounds == null ? null : bounds.judge(value);
                held = true;
            } catch (Formats.Refused refused) {
                // Refused, or past a long: the BigInteger read refuses it through the write's refusal, or reads it.
            }
        }
        if (!held) {
            BigInteger value = written.parseBigInteger(text, 0, to);
            broken = bounds == null ? null : bounds.judge(value);
        }
        if (broken != null) {
            throw Formats.constraint(writes, text, broken);
        }
        sink.append(text);
    }

    /** As {@link #write(StringBuilder, long)}. */
    public void write(StringBuilder sink, byte value) {
        writeLong(Objects.requireNonNull(sink, "sink"), value, writes);
    }

    /** As {@link #write(StringBuilder, long)}. */
    public void write(StringBuilder sink, short value) {
        writeLong(Objects.requireNonNull(sink, "sink"), value, writes);
    }

    /** As {@link #write(StringBuilder, long)}. */
    public void write(StringBuilder sink, int value) {
        writeLong(Objects.requireNonNull(sink, "sink"), value, writes);
    }

    /**
     * Appends {@code value}'s digits to {@code sink}, a {@code -} before a negative one.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link NumberParserException}, where a read would refuse the text or the value
     * @throws NullPointerException if {@code sink} is null
     */
    public void write(StringBuilder sink, long value) {
        writeLong(Objects.requireNonNull(sink, "sink"), value, writes);
    }

    /**
     * Appends the digits of the unsigned value of {@code bits}, 0 to 4,294,967,295, to {@code sink}: so -1 is written
     * {@code 4294967295}, which {@link #readUnsignedInt} reads back to -1. It refuses where that read would refuse the
     * text, and the sink is then as it was. It is named apart from {@link #write(StringBuilder, int)}, which writes
     * -1 as {@code -1}, since the two take the same types.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link NumberParserException}, where a read would refuse the text or the value
     * @throws NullPointerException if {@code sink} is null
     */
    public void writeUnsigned(StringBuilder sink, int bits) {
        writeLong(Objects.requireNonNull(sink, "sink"), Integer.toUnsignedLong(bits), writes);
    }

    /**
     * Appends the digits of the unsigned value of {@code bits}, 0 to 2<sup>64</sup> - 1, to {@code sink}: so -1 is
     * written {@code 18446744073709551615}, which {@link #readUnsignedLong} reads back to -1. It refuses where that
     * read would refuse the text, and the sink is then as it was. It is named apart from
     * {@link #write(StringBuilder, long)}, which writes -1 as {@code -1}, since the two take the same types.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link NumberParserException}, where a read would refuse the text or the value
     * @throws NullPointerException if {@code sink} is null
     */
    public void writeUnsigned(StringBuilder sink, long bits) {
        writeUnsignedLong(Objects.requireNonNull(sink, "sink"), bits, writes);
    }

    /**
     * Whether {@link #writeUnsigned(StringBuilder, int)} would write {@code bits}: true exactly where it would, and
     * false where its refusal would be called. No text is made, no refusal is called, and nothing is allocated.
     */
    public boolean isWritableUnsigned(int bits) {
        return isWritable(Integer.toUnsignedLong(bits));
    }

    /**
     * Whether {@link #writeUnsigned(StringBuilder, long)} would write {@code bits}: true exactly where it would, and
     * false where its refusal would be called. No text is made, no refusal is called, and nothing is allocated.
     */
    public boolean isWritableUnsigned(long bits) {
        try {
            writeUnsignedLong(null, bits, Formats.QUIET);
            return true;
        } catch (Formats.Refused refused) {
            return false;
        }
    }

    /** As {@link #isWritable(long)}. */
    public boolean isWritable(byte value) {
        return isWritable((long) value);
    }

    /** As {@link #isWritable(long)}. */
    public boolean isWritable(short value) {
        return isWritable((long) value);
    }

    /** As {@link #isWritable(long)}. */
    public boolean isWritable(int value) {
        return isWritable((long) value);
    }

    /**
     * Whether a write of {@code value} would succeed: true exactly where the write would write it, and false where
     * its refusal would be called. No text is made, no refusal is
     * called, and nothing is allocated.
     */
    public boolean isWritable(long value) {
        try {
            writeLong(null, value, Formats.QUIET);
            return true;
        } catch (Formats.Refused refused) {
            return false;
        }
    }

    /**
     * As {@link #isWritable(long)}, of a {@link BigInteger}: its digits are made where a bound on the text's length or
     * on its digits needs them, as the write makes them, but nothing is written.
     *
     * @throws NullPointerException if {@code value} is null
     */
    public boolean isWritable(BigInteger value) {
        try {
            write(null, value, Formats.QUIET);
            return true;
        } catch (Formats.Refused refused) {
            return false;
        }
    }

    /** The write of a {@code long} through {@code refusal}, into {@code sink}, or into nothing where it is null. */
    private void writeLong(StringBuilder sink, long value, Formats.Refusals refusal) {
        int digits = 1;
        for (long rest = value / 10; rest != 0; rest /= 10) {
            digits++;
        }
        int length = digits + (value < 0 ? 1 : 0);
        int refused = Formats.length(grammar, length);
        String text = null;
        if (refused == NumberScanner.MATCH && grammar.digitBounds && digits > grammar.integerDigits) {
            text = Long.toString(value);
            refused = Formats.asRead(grammar, text);
        }
        if (refused != NumberScanner.MATCH) {
            throw Formats.refused(grammar, refusal, text, refused, length);
        }
        if (size != null && !size.holds(value)) {
            CharSequence spelled = Formats.spelled(refusal, value);
            throw refusal.size(spelled, 0, spelled.length(), size.size);
        }
        Constraint broken = bounds == null ? null : bounds.judge(value);
        if (broken != null) {
            throw Formats.constraint(refusal, Formats.spelled(refusal, value), broken);
        }
        if (sink != null) {
            sink.append(value);
        }
    }

    /**
     * The write of the unsigned value of {@code bits} through {@code refusal}, into {@code sink}, or into nothing where
     * it is null. A value a {@code long} holds is the {@code long}'s write.
     */
    private void writeUnsignedLong(StringBuilder sink, long bits, Formats.Refusals refusal) {
        if (bits >= 0) {
            writeLong(sink, bits, refusal);
            return;
        }
        // 2^63 or more: a tenth of it, which a long holds, and its last digit, so that nothing is made to write it.
        long tenth = Long.divideUnsigned(bits, 10);
        long last = Long.remainderUnsigned(bits, 10);
        int digits = Formats.characters(tenth) + 1;
        int refused = Formats.length(grammar, digits);
        String text = null;
        if (refused == NumberScanner.MATCH && grammar.digitBounds && digits > grammar.integerDigits) {
            text = Long.toUnsignedString(bits);
            refused = Formats.asRead(grammar, text);
        }
        if (refused != NumberScanner.MATCH) {
            throw Formats.refused(grammar, refusal, text, refused, digits);
        }
        if (size != null && !size.holdsUnsigned(bits)) {
            CharSequence spelled = refusal.spells() ? Long.toUnsignedString(bits) : "";
            throw refusal.size(spelled, 0, spelled.length(), size.size);
        }
        Constraint broken = bounds == null ? null : bounds.judgeUnsigned(bits);
        if (broken != null) {
            throw Formats.constraint(refusal, refusal.spells() ? Long.toUnsignedString(bits) : "", broken);
        }
        if (sink != null) {
            sink.append(tenth).append(last);
        }
    }

    /**
     * Appends {@code value}'s digits to {@code sink}, a {@code -} before a negative one. A value of more digits than
     * the grammar's {@code maxLength} is refused before its text is made.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link NumberParserException}, where a read would refuse the text or the value
     * @throws NullPointerException if {@code sink} or {@code value} is null
     */
    public void write(StringBuilder sink, BigInteger value) {
        write(Objects.requireNonNull(sink, "sink"), value, writes);
    }

    /** The write of a {@link BigInteger} through {@code refusal}, into {@code sink}, or into nothing where null. */
    private void write(StringBuilder sink, BigInteger value, Formats.Refusals refusal) {
        // Past 4 bits a digit of the bound, the value is past 16^maxLength, and its digits past the bound.
        if (value.bitLength() > 4L * grammar.maxLength) {
            throw Formats.refused(grammar, refusal, null, Formats.length(grammar, Long.MAX_VALUE),
                    Formats.characters(value));
        }
        if (sink == null && value.bitLength() < Long.SIZE) {
            // A check alone: its refusal is handed nothing, so the long's write judges the same.
            writeLong(null, value.longValue(), refusal);
            return;
        }
        String text = value.toString();
        int refused = Formats.length(grammar, text.length());
        if (refused == NumberScanner.MATCH && grammar.digitBounds
                && text.length() - (value.signum() < 0 ? 1 : 0) > grammar.integerDigits) {
            refused = Formats.asRead(grammar, text);
        }
        if (refused != NumberScanner.MATCH) {
            throw Formats.refused(grammar, refusal, text, refused, text.length());
        }
        if (size != null && !size.holds(value)) {
            throw refusal.size(text, 0, text.length(), size.size);
        }
        Constraint broken = bounds == null ? null : value.bitLength() < Long.SIZE ? bounds.judge(value.longValue())
                : bounds.judge(value);
        if (broken != null) {
            throw Formats.constraint(refusal, text, broken);
        }
        if (sink != null) {
            sink.append(text);
        }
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
        /** Whether the step is 2^63, which no {@code long} holds and which divides {@link Long#MIN_VALUE}. */
        private final boolean stepTwoTo63;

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
            this.stepTwoTo63 = step != null && step.equals(BigInteger.ONE.shiftLeft(Long.SIZE - 1));
        }

        private static boolean fits(BigInteger option) {
            return option.bitLength() < Long.SIZE;
        }

        private static long asLong(BigInteger option) {
            return option != null && fits(option) ? option.longValue() : 0;
        }

        /**
         * The first constraint {@code value} breaks, or null. An option past a {@code long}'s range is above or below
         * every {@code long}, by its sign. A step past it divides no {@code long} but zero, and {@link Long#MIN_VALUE}
         * where the step is 2^63, its magnitude; no other step past a {@code long} divides it, so this allocates
         * nothing.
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
            if (step != null && (fits(step) ? value % stepLong != 0
                    : value != 0 && !(value == Long.MIN_VALUE && stepTwoTo63))) {
                return Constraint.MULTIPLE_OF;
            }
            return null;
        }

        /**
         * The first constraint the unsigned value of {@code bits}, 0 to 2^64 - 1, breaks, or null. A value of 2^63 or
         * more is above every option a {@code long} holds, and is compared with a wider one by its bits, so that this
         * allocates nothing.
         */
        Constraint judgeUnsigned(long bits) {
            if (bits >= 0) {
                return judge(bits);
            }
            if (min != null && above(min, bits) > 0) {
                return Constraint.MIN;
            }
            if (exclusiveMin != null && above(exclusiveMin, bits) >= 0) {
                return Constraint.EXCLUSIVE_MIN;
            }
            if (max != null && above(max, bits) < 0) {
                return Constraint.MAX;
            }
            if (exclusiveMax != null && above(exclusiveMax, bits) <= 0) {
                return Constraint.EXCLUSIVE_MAX;
            }
            if (step == null) {
                return null;
            }
            // A step below 2^64 that is 2^63 or more divides such a value only where it is the value.
            boolean multiple = fits(step) ? Long.remainderUnsigned(bits, stepLong) == 0
                    : step.bitLength() == Long.SIZE && step.longValue() == bits;
            return multiple ? null : Constraint.MULTIPLE_OF;
        }

        /** The sign of {@code option} less the unsigned value of {@code bits}, which is 2^63 or more. */
        private static int above(BigInteger option, long bits) {
            if (option.signum() < 0 || fits(option)) {
                return -1;
            }
            return option.bitLength() > Long.SIZE ? 1 : Long.compareUnsigned(option.longValue(), bits);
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
     * What a read of an {@code IntegerFormat} throws in place of a value it refuses: the format is built with one, and
     * throws what it answers, so that the caller owns the refusal's type and its wording. It is called only where a
     * read refuses, so a read of a primitive boxes nothing either way, and it answers the exception to throw, which
     * must not be null.
     *
     * <p>Each method is handed the text the read was given, the very sequence and not a copy, with the range read; then
     * the format, whose options a caller may read back; then why it refused and the figures of what was broken. The
     * sequence must not be retained past the call. An index is into the sequence, counted from its start and not from
     * {@code from}. No read of an integer refuses for a constraint without a figure, so there is no method for one.
     */
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which the read cannot take, for {@code reason} at
         * {@code index}. A run of digits past {@code maxIntegerDigits} is refused here, as the syntax
         * {@code CHARACTER} at its first digit past the bound.
         */
        RuntimeException syntax(CharSequence text, int from, int to, IntegerFormat format, Reason reason, int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, of {@code count} code points, whose length breaks
         * {@code constraint}, {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}, of the bound in force
         * {@code bound}. A {@code BigInteger} read with {@code allowIntegralDecimals} refuses {@code MAX_LENGTH} too
         * where the text is within {@code bound} and the integer has more digits than it written out, and
         * {@code count} is then -1: no count. A text past the bound is handed its count, whatever its value.
         */
        RuntimeException length(CharSequence text, int from, int to, IntegerFormat format, Constraint constraint,
                long count, long bound);

        /**
         * The exception for {@code [from, to)} of {@code text}, whose value breaks {@code constraint}, the first of the
         * bounds and the step it breaks in that order: {@link Constraint#MIN}, {@link Constraint#EXCLUSIVE_MIN},
         * {@link Constraint#MAX}, {@link Constraint#EXCLUSIVE_MAX} or {@link Constraint#MULTIPLE_OF}. {@code bound} is
         * that option as the builder was given it, the step for the last. It is never handed a NaN: an integer holds none.
         */
        RuntimeException bound(CharSequence text, int from, int to, IntegerFormat format, Constraint constraint,
                BigInteger bound);

        /**
         * The exception for {@code [from, to)} of {@code text}, whose value is outside the format's
         * {@link Builder#size}, the constraint {@link Constraint#SIZE}: {@code size} is that option, its bits and its
         * signedness. It is judged after the form and before the range of the type read, the bounds and the step, so
         * that a value past the size and past an {@code int} is refused here by {@link #readInt}.
         */
        RuntimeException size(CharSequence text, int from, int to, IntegerFormat format, IntegerSize size);

        /**
         * The exception for {@code [from, to)} of {@code text}, whose value is past the range of the type read, the
         * limit {@link Limit#RANGE}, which no option moves: {@code bound} is the end of that range it is past,
         * {@link Integer#MAX_VALUE} for an {@code int}, 0 for an unsigned type's lower end, 4,294,967,295 for an
         * unsigned {@code int}'s upper, and -1, the bits of 2<sup>64</sup> - 1, for an unsigned {@code long}'s.
         * {@code index} is {@code from}, the number's first character, its sign where it has one: the fault is of the
         * whole value, and the library's exception names it as {@link NumberLimitException#index()}.
         */
        RuntimeException limit(CharSequence text, int from, int to, IntegerFormat format, Limit limit, long bound,
                int index);

        /** The refusal that answers the library's exceptions, each with its figures and nothing of the text. */
        static ReadRefusal throwing() {
            return THROWING_READ;
        }
    }

    /**
     * What a write of an {@code IntegerFormat} throws in place of a value it refuses: the format is built with one, and
     * throws what it answers. A write refuses where the format's read would refuse the text it writes, and the sink is
     * then as it was. It answers the exception to throw, which must not be null.
     *
     * <p>A method is handed text, not the value: of a write of a {@code String}, the caller's own; of a write of a
     * value, the digits the write would have appended had it not refused, a {@code -} before a negative one, which the
     * bounds do not change. That text is made only where this refusal is called, and never by {@link #throwing()} or a
     * check. An index is into the text handed, from 0. A length is handed no text, since a value of many digits is a
     * large one. The text must not be retained past the call. No write of an integer reaches a limit.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, which the format's read would refuse for {@code reason} at {@code index}: of
         * a value, a run of digits past {@code maxIntegerDigits}, the syntax {@code CHARACTER} at the first past it.
         */
        RuntimeException syntax(CharSequence text, IntegerFormat format, Reason reason, int index);

        /**
         * The exception for a text of {@code count} code points, which breaks {@code constraint},
         * {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}, of the bound in force {@code bound}. Of a
         * value too long for its digits to be made, {@code count} is still the text's, exactly. A text
         * {@link #write(StringBuilder, String)} is given is judged as {@link ReadRefusal#length} is handed it: -1 where
         * the text is within {@code bound} and its integer written out is past it.
         */
        RuntimeException length(IntegerFormat format, Constraint constraint, long count, long bound);

        /**
         * The exception for {@code text}, whose value breaks {@code constraint}, a bound or the step, as
         * {@link ReadRefusal#bound} is handed it: {@code bound} is that option. It is never handed a NaN.
         */
        RuntimeException bound(CharSequence text, IntegerFormat format, Constraint constraint, BigInteger bound);

        /**
         * The exception for {@code text}, whose value is outside the format's {@link Builder#size}, as
         * {@link ReadRefusal#size} is handed it: {@code size} is that option. Of an unsigned write, {@code text} is the
         * unsigned value's digits.
         */
        RuntimeException size(CharSequence text, IntegerFormat format, IntegerSize size);

        /** The refusal that answers the library's exceptions, each with its figures and nothing of the text. */
        static WriteRefusal throwing() {
            return THROWING_WRITE;
        }
    }

    /**
     * The options of an {@link IntegerFormat}, each off or unset until given, and its refusals, each the library's
     * until given; an option given twice is the second. {@code min} and {@code exclusiveMin} are one or the other, and
     * so are {@code max} and {@code exclusiveMax}: {@link #build()} refuses both of either given.
     */
    public static final class Builder {

        private boolean plusSign;
        private boolean leadingPoint;
        private boolean separators;
        private boolean radixPrefixes;
        private boolean specialValues;
        private boolean leadingZeros;
        private boolean exponentRefused;
        private boolean integralDecimals;
        private Long integerDigits;
        private Long decimalIntegerDigits;
        private Long fractionDigits;
        private Long minLength;
        private Long maxLength;
        private BigInteger min;
        private BigInteger exclusiveMin;
        private BigInteger max;
        private BigInteger exclusiveMax;
        private BigInteger multipleOf;
        private IntegerSize size;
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
            copy.specialValues = specialValues;
            copy.leadingZeros = leadingZeros;
            copy.exponentRefused = exponentRefused;
            copy.integralDecimals = integralDecimals;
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
            copy.size = size;
            copy.readRefusal = readRefusal;
            copy.writeRefusal = writeRefusal;
            return copy;
        }

        /** As {@link NumberGrammar.Builder#allowPlusSign}. */
        public Builder allowPlusSign(boolean allow) {
            plusSign = allow;
            return this;
        }

        /**
         * As {@link NumberGrammar.Builder#allowLeadingPoint}: {@code .5} is then a decimal, which a read refuses as
         * the syntax {@code DECIMAL}, and {@code .5e1} one it reads with {@link #allowIntegralDecimals}. It changes no
         * write.
         */
        public Builder allowLeadingPoint(boolean allow) {
            leadingPoint = allow;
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

        /**
         * As {@link NumberGrammar.Builder#allowSpecialValues}: the grammar then reads {@code .nan}, {@code .inf} and
         * {@code .infinity}, and a read refuses each as the syntax {@code SPECIAL_VALUE}, at the number's first
         * character, where without it {@code .nan} is {@code NAN} and an infinity {@code INFINITY}. No integer is a
         * special value, so it changes no answer but the reason, and no write.
         */
        public Builder allowSpecialValues(boolean allow) {
            specialValues = allow;
            return this;
        }

        /** As {@link NumberGrammar.Builder#allowLeadingZeros}. */
        public Builder allowLeadingZeros(boolean allow) {
            leadingZeros = allow;
            return this;
        }

        /**
         * As {@link NumberGrammar.Builder#refuseExponent}: a text with an exponent is refused as syntax, at the
         * {@code e}, and so {@code 1e3} under {@link #allowIntegralDecimals} too. An integer's text has none, so it
         * changes no write.
         */
        public Builder refuseExponent(boolean refuse) {
            exponentRefused = refuse;
            return this;
        }

        /**
         * Admits a decimal whose value is an integer, {@code 1.0} or
         * {@code 1e3}, is read as that integer. It changes no write.
         */
        public Builder allowIntegralDecimals(boolean allow) {
            integralDecimals = allow;
            return this;
        }

        /** As {@link NumberGrammar.Builder#maxIntegerDigits}. */
        public Builder maxIntegerDigits(long digits) {
            integerDigits = digits;
            return this;
        }

        /**
         * As {@link NumberGrammar.Builder#maxDecimalIntegerDigits}: it bounds the digits before a decimal's point or
         * exponent, with or without {@link #allowIntegralDecimals}, and is judged before a decimal is refused as one. A
         * point or an exponent's letter after more digits than the bound is the character refused: under 2,
         * {@code 123.5} and {@code 123e5} are each {@code CHARACTER} at 3, where with no bound and no switch they are
         * {@code DECIMAL}. It refuses no write, whose text has no point.
         */
        public Builder maxDecimalIntegerDigits(long digits) {
            decimalIntegerDigits = digits;
            return this;
        }

        /**
         * As {@link NumberGrammar.Builder#maxFractionDigits}: it bounds the digits after a decimal's point, with or
         * without {@link #allowIntegralDecimals}, and is judged before a decimal is refused as one: the first digit past
         * the bound is refused, so that under 3 {@code 1.2345} is {@code CHARACTER} at 5. It refuses no write, whose text
         * has no point.
         */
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
         * As {@link NumberGrammar.Builder#maxLength}, 128 until given, and {@link IntegerFormat#maxLengthCeiling()} at most.
         */
        public Builder maxLength(long codePoints) {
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

        /**
         * The size every value read or written is within, {@link IntegerSize#signed(long)} or
         * {@link IntegerSize#unsigned(long)}, of 1 to 3,401 bits; unset until given, and while unset no value is held
         * to one. A value outside it is refused {@link Constraint#SIZE}, through {@link ReadRefusal#size} and
         * {@link WriteRefusal#size}, after the text's length, its form and the bounds on digits, and before the range of
         * the type read, the bounds and the step. It judges the value and not the bits of a text: {@code 0xff} is 255,
         * and {@code -1} is outside every unsigned size. It changes no answer of a value within it, and a read of a
         * type narrower than the size meets that type's range as it does with none.
         */
        public Builder size(IntegerSize size) {
            this.size = Objects.requireNonNull(size, "size");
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
         *         {@code min} and {@code exclusiveMin} are both set, or {@code max} and {@code exclusiveMax}, where
         *         {@code multipleOf} is not greater than zero, where the options admit no value, where the size's bits
         *         are 0 or below, or above 3,401, where a bound, exclusive or not, lies outside the size's range, or
         *         where the bounds and the size leave no value, or no multiple of the step, between them
         */
        public IntegerFormat build() {
            NumberGrammar.Builder grammar = NumberGrammar.builder().allowPlusSign(plusSign)
                    .allowLeadingPoint(leadingPoint).allowSeparators(separators).allowRadixPrefixes(radixPrefixes)
                    .allowSpecialValues(specialValues).allowLeadingZeros(leadingZeros).refuseExponent(exponentRefused)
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
            SizeRange range = size == null ? null : SizeRange.of(size);
            Formats.step(decimal(min), decimal(exclusiveMin), decimal(max), decimal(exclusiveMax), decimal(multipleOf));
            if (range != null) {
                range.requireCoherent(decimal(min), decimal(exclusiveMin), decimal(max), decimal(exclusiveMax),
                        decimal(multipleOf), null);
            }
            // Bounds that leave a fraction and no integer make a format, by the hub's rule for a parser, and every
            // read under them refuses by the bounds.
            Bounds bounds = min == null && exclusiveMin == null && max == null && exclusiveMax == null
                    && multipleOf == null ? null : new Bounds(min, exclusiveMin, max, exclusiveMax, multipleOf);
            return new IntegerFormat(this, grammar.build(), bounds, range);
        }

        private static BigDecimal decimal(BigInteger option) {
            return option == null ? null : new BigDecimal(option);
        }
    }
}
