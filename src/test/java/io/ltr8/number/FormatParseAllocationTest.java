package io.ltr8.number;

import static io.ltr8.number.AllocationProbe.doubleSink;
import static io.ltr8.number.AllocationProbe.floatSink;
import static io.ltr8.number.AllocationProbe.longSink;
import static io.ltr8.number.AllocationProbe.sink;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.OptionalLong;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What the formats' reads and writes allocate, as {@link NumberParseAllocationTest} measures the parser's. A read of
 * an integer, of any width, and a write of one into a sink of room enough allocate nothing; a read of a binary float
 * allocates what the parser's read of its spelling does; and a refusal allocates nothing where the caller's refusal
 * answers an exception it holds. A read by a value function of two {@code long}s that builds nothing, and a write by
 * two {@code long}s, allocate nothing. What a write of a binary float or a decimal allocates is printed and not held.
 */
class FormatParseAllocationTest {

    private static final IntegerFormat INTEGERS = IntegerFormat.builder().allowSeparators(true)
            .allowRadixPrefixes(true).build();
    private static final IntegerFormat BOUNDED = IntegerFormat.builder().min(0).max(1_000).build();
    private static final FloatFormat FLOATS = FloatFormat.builder().allowHexFloats(true).build();
    private static final FloatFormat FLOATS32 = FloatFormat.builder().width(FloatFormat.Width.BINARY32)
            .allowHexFloats(true).build();
    private static final NumberParser PARSER = NumberParser.builder(NumberGrammar.JSON).build();
    private static final DecimalFormat DECIMALS = DecimalFormat.builder().build();

    /** One exception, of no stack trace, that every refusal answers. */
    private static final RuntimeException HELD = new RuntimeException("refused", null, false, false) {
    };

    private static final TestRefusals.Reads HOLDS = new TestRefusals.Reads() {
        @Override
        RuntimeException syntax(CharSequence text, int begin, int end, Reason reason, int index) {
            return HELD;
        }

        @Override
        RuntimeException constraint(CharSequence text, int begin, int end, Constraint constraint, int bound) {
            return HELD;
        }

        @Override
        RuntimeException limit(CharSequence text, int begin, int end, Limit limit, long bound, int index) {
            return HELD;
        }
    };

    private static final TestRefusals.Writes WRITES_HELD = new TestRefusals.Writes() {
        @Override
        RuntimeException syntax(Reason reason, int index) {
            return HELD;
        }

        @Override
        RuntimeException constraint(Constraint constraint, int bound) {
            return HELD;
        }

        @Override
        RuntimeException limit(Limit limit, long bound) {
            return HELD;
        }

        @Override
        RuntimeException unwritable(NumberTextException.Reason reason) {
            return HELD;
        }
    };

    /**
     * As {@link #WRITES_HELD}, and reads the text each method of a write is handed: so that what a refused write makes
     * to hand it is shown, and nothing beyond it.
     */
    private static final TestRefusals.Writes WRITES_HELD_HANDED = new TestRefusals.Writes() {
        @Override
        RuntimeException syntax(Reason reason, int index) {
            return HELD;
        }

        @Override
        RuntimeException constraint(Constraint constraint, int bound) {
            return HELD;
        }

        @Override
        RuntimeException limit(Limit limit, long bound) {
            return HELD;
        }

        @Override
        RuntimeException unwritable(NumberTextException.Reason reason) {
            return HELD;
        }

        @Override
        void handed(CharSequence text) {
            longSink = text.length();
        }
    };

    private static final IntegerFormat HANDED_INTEGERS = IntegerFormat.builder().max(1_000)
            .writeRefusal(WRITES_HELD_HANDED).build();
    private static final FloatFormat HANDED_FLOATS = FloatFormat.builder().max(1_000).writeRefusal(WRITES_HELD_HANDED)
            .build();
    private static final FloatFormat HANDED_FLOATS32 = FloatFormat.builder().width(FloatFormat.Width.BINARY32)
            .writeRefusal(WRITES_HELD_HANDED).build();
    private static final RationalFormat HANDED_FRACTIONS = RationalFormat.builder().writeRefusal(WRITES_HELD_HANDED)
            .build();
    private static final ComplexFormat HANDED_COMPLEXES = ComplexFormat.builder().maxLength(4)
            .writeRefusal(WRITES_HELD_HANDED).build();

    private static final IntegerFormat HELD_INTEGERS = IntegerFormat.builder().max(1_000).readRefusal(HOLDS)
            .writeRefusal(WRITES_HELD).build();
    private static final FloatFormat HELD_FLOATS = FloatFormat.builder().readRefusal(HOLDS).writeRefusal(WRITES_HELD)
            .build();

    private static final IntegerFormat SIZED = IntegerFormat.builder().allowRadixPrefixes(true)
            .size(IntegerSize.signed(48)).build();
    private static final IntegerFormat UNSIGNED = IntegerFormat.builder().size(IntegerSize.unsigned(64)).build();
    private static final IntegerFormat HELD_SIZED = IntegerFormat.builder().size(IntegerSize.unsigned(32))
            .readRefusal(HOLDS).writeRefusal(WRITES_HELD).build();
    private static final IntegerFormat HELD_WIDE_SIZE = IntegerFormat.builder().size(IntegerSize.signed(128))
            .readRefusal(HOLDS).build();

    private static final String BUFFER = "[1234567890123,127,-122.4194155,0x1.8p3]";
    private static final StringBuilder SINK = new StringBuilder(64);
    private static final BigInteger WIDE = new BigInteger("123456789012345678901234567890");

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
    }

    private static void refused(Runnable call) {
        try {
            call.run();
        } catch (RuntimeException e) {
            sink = e;
        }
    }

    @Test
    void anIntegerOfEveryWidthIsReadAndWrittenWithNoAllocation() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("IntegerFormat");
        ledger.none("readLong \"1234567890123\"", () -> longSink = INTEGERS.readLong("1234567890123"));
        ledger.none("readLong ranged", () -> longSink = INTEGERS.readLong(BUFFER, 1, 14));
        ledger.none("readInt \"0x7fff_ffff\"", () -> longSink = INTEGERS.readInt("0x7fff_ffff"));
        ledger.none("readShort \"-32_768\"", () -> longSink = INTEGERS.readShort("-32_768"));
        ledger.none("readByte ranged", () -> longSink = INTEGERS.readByte(BUFFER, 15, 18));
        ledger.none("readInt \"999\", bounded", () -> longSink = BOUNDED.readInt("999"));
        ledger.none("write long", () -> {
            SINK.setLength(0);
            INTEGERS.write(SINK, 1234567890123L);
        });
        ledger.none("write int, bounded", () -> {
            SINK.setLength(0);
            BOUNDED.write(SINK, 999);
        });
        ledger.none("write byte", () -> {
            SINK.setLength(0);
            INTEGERS.write(SINK, (byte) -128);
        });
        // A size is judged with nothing allocated, of the value or of its digits past a long, signed or unsigned.
        ledger.none("readLong \"1234567890123\", sized", () -> longSink = SIZED.readLong("1234567890123"));
        ledger.none("readInt \"0x7fffffff\", sized", () -> longSink = SIZED.readInt("0x7fffffff"));
        ledger.none("readUnsignedLong \"18446744073709551615\", sized",
                () -> longSink = UNSIGNED.readUnsignedLong("18446744073709551615"));
        ledger.none("readUnsignedLong ranged", () -> longSink = INTEGERS.readUnsignedLong(BUFFER, 1, 14));
        ledger.none("readUnsignedInt \"4_294_967_295\"", () -> longSink = INTEGERS.readUnsignedInt("4_294_967_295"));
        ledger.none("write long, sized", () -> {
            SINK.setLength(0);
            SIZED.write(SINK, 1234567890123L);
        });
        ledger.none("writeUnsigned long of 2^64 - 1, sized", () -> {
            SINK.setLength(0);
            UNSIGNED.writeUnsigned(SINK, -1L);
        });
        ledger.none("writeUnsigned int of 2^32 - 1", () -> {
            SINK.setLength(0);
            INTEGERS.writeUnsigned(SINK, -1);
        });
        ledger.none("isWritableUnsigned long of 2^64 - 1, sized",
                () -> sink = UNSIGNED.isWritableUnsigned(-1L) ? null : SINK);
        ledger.noneBeyond("write BigInteger of 30 digits", () -> {
            SINK.setLength(0);
            INTEGERS.write(SINK, WIDE);
        }, () -> sink = WIDE.toString());
    }

    @Test
    void aRefusalAllocatesNothingWhereTheCallersRefusalHoldsItsException() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("refusals, a held exception");
        ledger.none("readLong \"12x\" refused", () -> refused(() -> longSink = HELD_INTEGERS.readLong("12x")));
        ledger.none("readByte \"128\" past a byte", () -> refused(() -> longSink = HELD_INTEGERS.readByte("128")));
        ledger.none("readInt \"1001\" past max", () -> refused(() -> longSink = HELD_INTEGERS.readInt("1001")));
        ledger.none("readDouble \"1.\" refused", () -> refused(() -> doubleSink = HELD_FLOATS.readDouble("1.")));
        ledger.none("readLong \"4294967296\" past the size",
                () -> refused(() -> longSink = HELD_SIZED.readLong("4294967296")));
        ledger.none("readUnsignedLong \"-1\" past the size",
                () -> refused(() -> longSink = HELD_SIZED.readUnsignedLong("-1")));
        ledger.none("readUnsignedInt of 25 digits past the size",
                () -> refused(() -> longSink = HELD_SIZED.readUnsignedInt("1234567890123456789012345")));
        ledger.none("readLong of 40 digits past the size",
                () -> refused(() -> longSink = HELD_WIDE_SIZE.readLong("1234567890123456789012345678901234567890")));
        ledger.none("readLong of 25 digits within the size, past a long",
                () -> refused(() -> longSink = HELD_WIDE_SIZE.readLong("1234567890123456789012345")));
        // A caller's refusal is handed the text the write would have appended, made only to be handed: a long's
        // digits, a fraction's parts and its slash, and a special value's text, which is a constant.
        ledger.sameAs("write int past max", () -> refused(() -> HELD_INTEGERS.write(SINK, 1001)),
                () -> sink = Long.toString(1001));
        ledger.none("write NaN refused", () -> refused(() -> HELD_FLOATS.write(SINK, Double.NaN)));
        ledger.sameAs("write long past max, handed", () -> refused(() -> HANDED_INTEGERS.write(SINK, 1001L)),
                () -> sink = Long.toString(1001L));
        // A double's text is made before its bounds are judged, as a read judges its length first, and spelled once.
        ledger.sameAs("write double past max, handed", () -> refused(() -> HANDED_FLOATS.write(SINK, 1000.5)),
                () -> sink = NumberText.ofDouble(1000.5, false).toString());
        ledger.sameAs("write float past max, handed", () -> refused(() -> HANDED_FLOATS.write(SINK, 1000.5f)),
                () -> sink = NumberText.ofDouble(1000.5, false).toString());
        ledger.none("write NaN refused, handed", () -> refused(() -> HANDED_FLOATS.write(SINK, Double.NaN)));
        // No text of a binary32 format spells a double no float holds, and none is made.
        ledger.none("write 0.1 to binary32, handed", () -> refused(() -> HANDED_FLOATS32.write(SINK, 0.1)));
        long three = 3;
        long zero = 0;
        ledger.sameAs("write 3/0 by longs, handed", () -> refused(() -> HANDED_FRACTIONS.write(SINK, 3L, 0L)),
                () -> sink = three + "/" + zero);
        // A length is handed no text.
        ledger.none("write 12-5i by longs past maxLength, handed",
                () -> refused(() -> HANDED_COMPLEXES.write(SINK, 12L, -5L)));
    }

    @Test
    void aFloatIsReadAsTheParserReadsIt() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("FloatFormat");
        ledger.sameAs("readDouble \"-122.4194155\"", () -> doubleSink = FLOATS.readDouble("-122.4194155"),
                () -> doubleSink = PARSER.parseDouble("-122.4194155"));
        ledger.sameAs("readDouble ranged", () -> doubleSink = FLOATS.readDouble(BUFFER, 19, 31),
                () -> doubleSink = PARSER.parseDouble(BUFFER, 19, 31));
        ledger.sameAs("readFloat \"-122.4194155\", binary32", () -> floatSink = FLOATS32.readFloat("-122.4194155"),
                () -> floatSink = PARSER.parseBinary32("-122.4194155"));
        ledger.sameAs("readDouble \"-122.4194155\", binary32", () -> doubleSink = FLOATS32.readDouble("-122.4194155"),
                () -> doubleSink = PARSER.parseBinary32("-122.4194155"));
        ledger.sameAs("readFloat \"0x1.8p3\" ranged, binary64", () -> floatSink = FLOATS.readFloat(BUFFER, 32, 39),
                () -> doubleSink = PARSER.parseHexFloat(BUFFER, 32, 39));
        ledger.sameAs("readDouble \"0x1.8p3\" ranged", () -> doubleSink = FLOATS.readDouble(BUFFER, 32, 39),
                () -> doubleSink = PARSER.parseHexFloat(BUFFER, 32, 39));
    }

    @Test
    void whatAWriteOfAFloatOrADecimalAllocatesIsPrinted() {
        BigDecimal price = new BigDecimal("19.90");
        System.out.printf("writes, measured and not held (JDK %s)%n", Runtime.version());
        for (Object[] row : new Object[][] {
            {"write double -122.4194155", (Runnable) () -> {
                SINK.setLength(0);
                FLOATS.write(SINK, -122.4194155);
            }},
            {"write float -122.4194155f", (Runnable) () -> {
                SINK.setLength(0);
                FLOATS.write(SINK, -122.4194155f);
            }},
            {"write BigDecimal 19.90", (Runnable) () -> {
                SINK.setLength(0);
                DECIMALS.write(SINK, price);
            }}}) {
            System.out.printf("%-72s %6d%n", row[0], AllocationProbe.bytesPerCall((Runnable) row[1]));
        }
    }

    private static final RationalFormat RATIONALS = RationalFormat.builder().max(new Rational(BigInteger.TEN,
            BigInteger.ONE)).build();
    private static final RationalFormat FRACTIONS_ONLY = RationalFormat.builder().build();
    private static final RationalFormat JUDGED = RationalFormat.builder().min(new Rational(BigInteger.valueOf(-1),
            BigInteger.ONE)).exclusiveMax(new Rational(BigInteger.TEN, BigInteger.ONE)).multipleOf(new Rational(
            BigInteger.ONE, BigInteger.valueOf(3))).build();
    private static final ComplexFormat COMPLEXES = ComplexFormat.builder().build();
    private static final String FRACTIONS = "[-2/3,1234567/7654321,3.5-2e1i]";
    private static final Rational TWO_THIRDS = new Rational(BigInteger.TWO.negate(), BigInteger.valueOf(3));
    private static final Complex PARTS = new Complex(new BigDecimal("3.5"), new BigDecimal("-2E+1"));

    /** The parts a value function was last handed, and the one instance it answers: it builds nothing. */
    private static long first;
    private static long second;
    private static final Object HELD_VALUE = new Object();
    private static final RationalValue<Object> HELD_PARTS = new RationalValue<>() {
        @Override
        public Object of(BigInteger numerator, BigInteger denominator) {
            return HELD_VALUE;
        }

        @Override
        public Object of(long numerator, long denominator) {
            first = numerator;
            second = denominator;
            return HELD_VALUE;
        }
    };
    private static final ComplexValue<Object> HELD_COMPLEX = new ComplexValue<>() {
        @Override
        public Object of(BigDecimal real, BigDecimal imaginary) {
            return HELD_VALUE;
        }

        @Override
        public Object of(long real, long imaginary) {
            first = real;
            second = imaginary;
            return HELD_VALUE;
        }
    };
    private static final ComplexFormat GAUSSIANS = ComplexFormat.builder().component(ComplexFormat.Component.INTEGER)
            .build();
    private static final String GAUSSIAN = "[3-4i,-9223372036854775808+9223372036854775807i]";
    private static final String WIDE_FRACTION = "123456789012345678901234567890/7";

    @Test
    void aReadByAValueOfTwoLongsAndAWriteByPartsAllocateNothing() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("RationalValue, ComplexValue, a write by parts");
        // A bound and a step are judged on the parts read, and no Rational is made of them.
        ledger.none("readRational \"-2/3\" ranged, bounded and stepped, by a value of two longs",
                () -> sink = JUDGED.readValue(FRACTIONS, 1, 5, HELD_PARTS));
        ledger.none("readRational \"-2/3\" ranged, by a value of two longs",
                () -> sink = FRACTIONS_ONLY.readValue(FRACTIONS, 1, 5, HELD_PARTS));
        ledger.none("readRational \"1234567/7654321\" ranged, by a value of two longs",
                () -> sink = FRACTIONS_ONLY.readValue(FRACTIONS, 6, 21, HELD_PARTS));
        ledger.none("readComplex \"3-4i\" ranged, INTEGER, by a value of two longs",
                () -> sink = GAUSSIANS.readValue(GAUSSIAN, 1, 5, HELD_COMPLEX));
        ledger.none("readComplex of two longs' ends ranged, INTEGER, by a value of two longs",
                () -> sink = GAUSSIANS.readValue(GAUSSIAN, 6, 47, HELD_COMPLEX));
        // A bound and a step are judged on the parts given, and no Rational is made of them.
        ledger.none("write -2/3 by two longs, bounded and stepped", () -> {
            SINK.setLength(0);
            JUDGED.write(SINK, -2L, 3L);
        });
        ledger.none("write -2/3 by two longs", () -> {
            SINK.setLength(0);
            FRACTIONS_ONLY.write(SINK, -2L, 3L);
        });
        ledger.none("write -2/3 by two BigIntegers a long holds", () -> {
            SINK.setLength(0);
            FRACTIONS_ONLY.write(SINK, TWO_THIRDS.numerator(), TWO_THIRDS.denominator());
        });
        ledger.none("write 3-4i by two longs", () -> {
            SINK.setLength(0);
            GAUSSIANS.write(SINK, 3L, -4L);
        });
        ledger.none("write Long.MIN_VALUE+Long.MAX_VALUEi by two longs", () -> {
            SINK.setLength(0);
            COMPLEXES.write(SINK, Long.MIN_VALUE, Long.MAX_VALUE);
        });
        assertEquals(Long.MIN_VALUE, first);
        assertEquals(Long.MAX_VALUE, second);
    }

    @Test
    void aCheckOfATextRefusedMakesNoException() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("isValid and tryRead, refused and admitted");
        ledger.none("IntegerFormat isValid \"x\"", () -> sink = BOUNDED.isValid("x"));
        ledger.none("IntegerFormat isValid \"+1\"", () -> sink = BOUNDED.isValid("+1"));
        ledger.none("IntegerFormat isValid \"2000\", above the max", () -> sink = BOUNDED.isValid("2000"));
        ledger.none("IntegerFormat tryReadInt \"2000\", above the max", () -> sink = BOUNDED.tryReadInt("2000"));
        ledger.none("DecimalFormat isValid \"x\"", () -> sink = DECIMALS.isValid("x"));
        ledger.none("FloatFormat isValid \"x\"", () -> sink = FLOATS.isValid("x"));
        ledger.none("IntegerFormat isValid \"0\", one scan", () -> sink = BOUNDED.isValid("0"));
        ledger.none("FloatFormat tryReadDouble \".nan\"", () -> sink = FLOATS.tryReadDouble(".nan"));
        ledger.none("RationalFormat isValid \"1/0\"", () -> sink = FRACTIONS_ONLY.isValid("1/0"));
        ledger.none("RationalFormat isValid \"2/3x\", a max set", () -> sink = RATIONALS.isValid("2/3x"));
        ledger.none("ComplexFormat isValid \"3+4\"", () -> sink = GAUSSIANS.isValid("3+4"));
        ledger.none("ComplexFormat isValid \"1.5+2i\", INTEGER", () -> sink = GAUSSIANS.isValid("1.5+2i"));
        ledger.none("IntegerFormat isValid \"1234567890123\" ranged", () -> sink = INTEGERS.isValid(BUFFER, 1, 14));
        ledger.none("IntegerFormat isValid \"127\" ranged, bounded", () -> sink = BOUNDED.isValid(BUFFER, 15, 18));
        ledger.none("RationalFormat isValid \"-2/3\" ranged", () -> sink = FRACTIONS_ONLY.isValid(FRACTIONS, 1, 5));
        ledger.none("ComplexFormat isValid \"3-4i\" ranged, INTEGER", () -> sink = GAUSSIANS.isValid(GAUSSIAN, 1, 5));
        ledger.noneBeyond("IntegerFormat tryReadLong \"1234567890123\" ranged",
                () -> sink = INTEGERS.tryReadLong(BUFFER, 1, 14), () -> sink = OptionalLong.of(1234567890123L));
        ledger.none("IntegerFormat readString \"12345\", a whole String, a long first",
                () -> sink = INTEGERS.readString("12345"));
        ledger.none("IntegerFormat write String \"12345\", a long first", () -> {
            SINK.setLength(0);
            INTEGERS.write(SINK, "12345");
        });
        ledger.none("RationalFormat readString \"-2/3\", a whole String", () -> sink = FRACTIONS_ONLY.readString(THIRDS));
        ledger.none("ComplexFormat readString \"3-4i\", a whole String", () -> sink = GAUSSIANS.readString(PLAIN));
        ledger.none("RationalFormat write String \"-2/3\"", () -> {
            SINK.setLength(0);
            FRACTIONS_ONLY.write(SINK, THIRDS);
        });
        ledger.none("ComplexFormat write String \"3-4i\", INTEGER", () -> {
            SINK.setLength(0);
            GAUSSIANS.write(SINK, PLAIN);
        });
        Object[][] printed = {
            {"DecimalFormat isValid \"19.90\"", (Runnable) () -> sink = DECIMALS.isValid("19.90")},
            {"FloatFormat isValid \"-122.4194155\"", (Runnable) () -> sink = FLOATS.isValid("-122.4194155")},
            {"FloatFormat tryReadDouble \"-122.4194155\"", (Runnable) () -> sink = FLOATS.tryReadDouble("-122.4194155")},
            {"ComplexFormat isValid \"3.5-2e1i\" ranged, DECIMAL",
                (Runnable) () -> sink = COMPLEXES.isValid(FRACTIONS, 22, 30)}};
        for (Object[] row : printed) {
            System.out.printf("%-72s %6d%n", row[0] + ", measured and not held",
                    AllocationProbe.bytesPerCall((Runnable) row[1]));
        }
    }

    @Test
    void isWritableAllocatesNothingWhereTheWriteAllocatesNothing() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("isWritable");
        ledger.none("IntegerFormat isWritable(long) admitted", () -> sink = INTEGERS.isWritable(1234567890123L));
        ledger.none("IntegerFormat isWritable(int) admitted, bounded", () -> sink = BOUNDED.isWritable(999));
        ledger.none("IntegerFormat isWritable(int) above the max", () -> sink = BOUNDED.isWritable(1001));
        ledger.none("IntegerFormat isWritable(BigInteger) a long holds", () -> sink = BOUNDED.isWritable(TEN));
        ledger.none("FloatFormat isWritable(double) admitted", () -> sink = FLOATS.isWritable(-122.4194155));
        ledger.none("FloatFormat isWritable(float) admitted, binary32", () -> sink = FLOATS32.isWritable(-122.4194f));
        ledger.none("FloatFormat isWritable(double) no float holds, binary32", () -> sink = FLOATS32.isWritable(0.1));
        ledger.none("FloatFormat isWritable(double) NaN refused", () -> sink = FLOATS.isWritable(Double.NaN));
        ledger.none("FloatFormat isWritable(double) admitted, both refused", () -> sink = REFUSING.isWritable(1.5));
        ledger.none("FloatFormat isWritable(double) a negative zero refused", () -> sink = REFUSING.isWritable(-0.0));
        ledger.none("RationalFormat isWritable(long, long) admitted", () -> sink = FRACTIONS_ONLY.isWritable(-2, 3));
        ledger.none("RationalFormat isWritable(long, long) a denominator of 0", () -> sink = FRACTIONS_ONLY
                .isWritable(1, 0));
        ledger.none("ComplexFormat isWritable(long, long) admitted", () -> sink = GAUSSIANS.isWritable(3, -4));
    }

    private static final BigInteger TEN = BigInteger.TEN;

    private static final FloatFormat REFUSING = FloatFormat.builder().allowHexFloats(true).refuseSubnormal(true)
            .refuseNegativeZero(true).build();
    private static final FloatFormat REFUSING32 = FloatFormat.builder().width(FloatFormat.Width.BINARY32)
            .allowHexFloats(true).refuseSubnormal(true).refuseNegativeZero(true).build();

    @Test
    void refusingASubnormalAndANegativeZeroCostsNothingOnAValueAdmitted() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("refuseSubnormal and refuseNegativeZero");
        ledger.sameAs("readDouble \"-122.4194155\" ranged, both refused", () -> doubleSink = REFUSING.readDouble(BUFFER,
                19, 31), () -> doubleSink = FLOATS.readDouble(BUFFER, 19, 31));
        ledger.sameAs("readFloat \"-122.4194155\" ranged, both refused", () -> floatSink = REFUSING32.readFloat(
                BUFFER, 19, 31), () -> floatSink = FLOATS32.readFloat(BUFFER, 19, 31));
        ledger.sameAs("readDouble \"0x1.8p3\" ranged, both refused", () -> doubleSink = REFUSING.readDouble(BUFFER,
                32, 39), () -> doubleSink = FLOATS.readDouble(BUFFER, 32, 39));
        ledger.sameAs("isValid \"-122.4194155\" ranged, both refused", () -> sink = REFUSING.isValid(BUFFER, 19, 31),
                () -> sink = FLOATS.isValid(BUFFER, 19, 31));
        ledger.sameAs("write -122.4194155, both refused", () -> {
            SINK.setLength(0);
            REFUSING.write(SINK, -122.4194155);
        }, () -> {
            SINK.setLength(0);
            FLOATS.write(SINK, -122.4194155);
        });
    }

    private static final String THIRDS = "-2/3";
    private static final String PLAIN = "3-4i";

    @Test
    void aRationalAndAComplexNumberAllocateTheirValues() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("RationalFormat and ComplexFormat");
        ledger.noneBeyond("readRational \"-2/3\" ranged", () -> sink = FRACTIONS_ONLY.readRational(FRACTIONS, 1, 5),
                () -> sink = new Rational(BigInteger.valueOf(-2), BigInteger.valueOf(3)));
        ledger.noneBeyond("readRational \"1234567/7654321\" ranged",
                () -> sink = FRACTIONS_ONLY.readRational(FRACTIONS, 6, 21),
                () -> sink = new Rational(BigInteger.valueOf(1234567), BigInteger.valueOf(7654321)));
        System.out.printf("%-72s %6d%n", "readRational \"-2/3\" ranged, a max judged, measured and not held",
                AllocationProbe.bytesPerCall(() -> sink = RATIONALS.readRational(FRACTIONS, 1, 5)));
        ledger.none("write Rational -2/3", () -> {
            SINK.setLength(0);
            FRACTIONS_ONLY.write(SINK, TWO_THIRDS);
        });
        System.out.printf("%-72s %6d%n", "write Rational -2/3, a max judged, measured and not held",
                AllocationProbe.bytesPerCall(() -> {
                    SINK.setLength(0);
                    RATIONALS.write(SINK, TWO_THIRDS);
                }));
        ledger.sameAs("readComplex \"3.5-2e1i\" ranged", () -> sink = COMPLEXES.readComplex(FRACTIONS, 22, 30),
                () -> sink = new Complex(PARSER.parseBigDecimal(FRACTIONS, 22, 25),
                        PARSER.parseBigDecimal(FRACTIONS, 26, 29).negate()));
        System.out.printf("%-72s %6d%n", "readRational \"-2/3\" ranged by a value, a max judged, measured and not held",
                AllocationProbe.bytesPerCall(() -> sink = RATIONALS.readValue(FRACTIONS, 1, 5, HELD_PARTS)));
        System.out.printf("%-72s %6d%n", "readRational of 30 digits by a value, measured and not held",
                AllocationProbe.bytesPerCall(() -> sink = FRACTIONS_ONLY.readValue(WIDE_FRACTION, HELD_PARTS)));
        System.out.printf("%-72s %6d%n", "write Complex 3.5-2e+1i, measured and not held",
                AllocationProbe.bytesPerCall(() -> {
                    SINK.setLength(0);
                    COMPLEXES.write(SINK, PARTS);
                }));
    }
}
