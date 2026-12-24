package io.ltr8.number;

import static io.ltr8.number.AllocationProbe.doubleSink;
import static io.ltr8.number.AllocationProbe.floatSink;
import static io.ltr8.number.AllocationProbe.longSink;
import static io.ltr8.number.AllocationProbe.sink;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.math.BigInteger;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What the formats' reads and writes allocate, as {@link NumberParseAllocationTest} measures the parser's. A read of
 * an integer, of any width, and a write of one into a sink of room enough allocate nothing; a read of a binary float
 * allocates what the parser's read of its spelling does; and a refusal allocates nothing where the caller's refusal
 * answers an exception it holds. What a write of a binary float or a decimal allocates is printed and not held.
 */
class FormatParseAllocationTest {

    private static final IntegerFormat INTEGERS = IntegerFormat.builder().allowSeparators(true)
            .allowRadixPrefixes(true).build();
    private static final IntegerFormat BOUNDED = IntegerFormat.builder().min(0).max(1_000).build();
    private static final FloatFormat FLOATS = FloatFormat.builder().allowHexFloats(true).build();
    private static final NumberParser PARSER = NumberParser.builder(NumberGrammar.JSON).build();
    private static final DecimalFormat DECIMALS = DecimalFormat.builder().build();

    /** One exception, of no stack trace, that every refusal answers. */
    private static final RuntimeException HELD = new RuntimeException("refused", null, false, false) {
    };

    private static final ReadRefusal HOLDS = new ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int begin, int end, Reason reason, int index) {
            return HELD;
        }

        @Override
        public RuntimeException constraint(CharSequence text, int begin, int end, Constraint constraint, int bound) {
            return HELD;
        }

        @Override
        public RuntimeException limit(CharSequence text, int begin, int end, Limit limit, long bound, int index) {
            return HELD;
        }
    };

    private static final WriteRefusal WRITES_HELD = new WriteRefusal() {
        @Override
        public RuntimeException syntax(Reason reason, int index) {
            return HELD;
        }

        @Override
        public RuntimeException constraint(Constraint constraint, int bound) {
            return HELD;
        }

        @Override
        public RuntimeException limit(Limit limit, long bound) {
            return HELD;
        }
    };

    private static final IntegerFormat HELD_INTEGERS = IntegerFormat.builder().max(1_000).readRefusal(HOLDS)
            .writeRefusal(WRITES_HELD).build();
    private static final FloatFormat HELD_FLOATS = FloatFormat.builder().readRefusal(HOLDS).writeRefusal(WRITES_HELD)
            .build();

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
        ledger.none("write int past max", () -> refused(() -> HELD_INTEGERS.write(SINK, 1001)));
        ledger.none("write NaN refused", () -> refused(() -> HELD_FLOATS.write(SINK, Double.NaN)));
    }

    @Test
    void aFloatIsReadAsTheParserReadsIt() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("FloatFormat");
        ledger.sameAs("readDouble \"-122.4194155\"", () -> doubleSink = FLOATS.readDouble("-122.4194155"),
                () -> doubleSink = PARSER.parseDouble("-122.4194155"));
        ledger.sameAs("readDouble ranged", () -> doubleSink = FLOATS.readDouble(BUFFER, 19, 31),
                () -> doubleSink = PARSER.parseDouble(BUFFER, 19, 31));
        ledger.sameAs("readFloat \"-122.4194155\"", () -> floatSink = FLOATS.readFloat("-122.4194155"),
                () -> floatSink = PARSER.parseBinary32("-122.4194155"));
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
    private static final ComplexFormat COMPLEXES = ComplexFormat.builder().build();
    private static final String FRACTIONS = "[-2/3,1234567/7654321,3.5-2e1i]";
    private static final Rational TWO_THIRDS = new Rational(BigInteger.TWO.negate(), BigInteger.valueOf(3));
    private static final Complex PARTS = new Complex(new BigDecimal("3.5"), new BigDecimal("-2E+1"));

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
        System.out.printf("%-72s %6d%n", "write Complex 3.5-2e+1i, measured and not held",
                AllocationProbe.bytesPerCall(() -> {
                    SINK.setLength(0);
                    COMPLEXES.write(SINK, PARTS);
                }));
    }
}
