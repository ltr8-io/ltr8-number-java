package io.ltr8.number;

import static io.ltr8.number.AllocationProbe.doubleSink;
import static io.ltr8.number.AllocationProbe.floatSink;
import static io.ltr8.number.AllocationProbe.longSink;
import static io.ltr8.number.AllocationProbe.sink;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What each read allocates, on success and on a refusal, by the throwing form and through a refusal function that
 * answers with a value it holds. The README's tables state these figures as JDK 25.0.2 gives them.
 *
 * <p>A read that hands its text to the JDK costs what the JDK running it does, so it is held to exactly the bytes of
 * the calls it is made of, measured beside it. Every other figure is zero, held exactly, but a raised exception's,
 * held as a ceiling with the caller's stack made up to {@link AllocationProbe#CALLER_DEPTH} frames. A text is read
 * in place, so each read is measured whole, as a range of a larger buffer and from a {@code StringBuilder}.
 */
class NumberParseAllocationTest {

    private static final NumberParser PARSER = NumberParser.builder(NumberGrammar.JSON).build();
    private static final NumberParser SEPARATED = NumberParser.builder(NumberGrammar.builder()
            .allowSeparators(true).allowRadixPrefixes(true).build()).build();

    private static final String INTEGER = "1234567890123";
    private static final String DECIMAL = "-122.4194155";
    private static final String WIDE = "123456789012345678901234567890";
    private static final String BUFFER = "[1234567890123,-122.4194155,123456789012345678901234567890,1.5]";
    private static final int INTEGER_BEGIN = 1;
    private static final int INTEGER_END = INTEGER_BEGIN + INTEGER.length();
    private static final int DECIMAL_BEGIN = INTEGER_END + 1;
    private static final int DECIMAL_END = DECIMAL_BEGIN + DECIMAL.length();
    private static final int WIDE_BEGIN = DECIMAL_END + 1;
    private static final int WIDE_END = WIDE_BEGIN + WIDE.length();
    private static final int FRACTION_BEGIN = WIDE_END + 1;
    private static final int FRACTION_END = FRACTION_BEGIN + 3;
    private static final StringBuilder INTEGER_BUILDER = new StringBuilder(INTEGER);
    private static final StringBuilder DECIMAL_BUILDER = new StringBuilder(DECIMAL);
    private static final String REFUSED = "12x";

    /** Answers every refusal with one object, so that what is measured is what the read allocated before it refused. */
    private record Held<T>(T value) implements NumberRefusal<T> {

        @Override
        public T syntax(CharSequence text, int begin, int end, NumberSyntaxException.Reason reason, int index) {
            return value;
        }

        @Override
        public T constraint(CharSequence text, int begin, int end, NumberConstraintException.Constraint broken,
                            int bound) {
            return value;
        }

        @Override
        public T size(CharSequence text, int begin, int end, IntegerSize size) {
            return constraint(text, begin, end, NumberConstraintException.Constraint.SIZE, (int) size.bits());
        }

        @Override
        public T limit(CharSequence text, int begin, int end, NumberLimitException.Limit limit, long bound, int index) {
            return value;
        }
    }

    private static final NumberRefusal<Long> LONG_SENTINEL = new Held<>(Long.valueOf(-1));
    private static final NumberRefusal<Double> DOUBLE_SENTINEL = new Held<>(Double.NaN);
    private static final NumberRefusal<Float> FLOAT_SENTINEL = new Held<>(Float.NaN);
    private static final NumberRefusal<BigInteger> BIG_INTEGER_SENTINEL = new Held<>(BigInteger.ZERO);
    private static final NumberRefusal<BigDecimal> BIG_DECIMAL_SENTINEL = new Held<>(BigDecimal.ZERO);

    /** {@code parser}'s options, each read answering a refusal with a value its refusal holds. */
    private static NumberParser held(NumberParser parser) {
        return Parsers.builderOf(parser).longRefusal(LONG_SENTINEL).doubleRefusal(DOUBLE_SENTINEL)
                .floatRefusal(FLOAT_SENTINEL).bigIntegerRefusal(BIG_INTEGER_SENTINEL)
                .bigDecimalRefusal(BIG_DECIMAL_SENTINEL).build();
    }

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
    }

    @Test
    void longAndDouble() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("long and double");
        ledger.none("parseLong \"" + INTEGER + "\"", () -> longSink = PARSER.parseLong(INTEGER));
        ledger.none("parseLong ranged", () -> longSink = PARSER.parseLong(BUFFER, INTEGER_BEGIN, INTEGER_END));
        ledger.none("parseLong StringBuilder", () -> longSink = PARSER.parseLong(INTEGER_BUILDER, 0,
                INTEGER.length()));
        ledger.none("parseLong \"1_234_567_890_123\", separators",
                () -> longSink = SEPARATED.parseLong("1_234_567_890_123"));
        ledger.none("parseLong \"0x7fff_ffff\"", () -> longSink = SEPARATED.parseLong("0x7fff_ffff"));
        ledger.none("parseLong refused, a held sentinel",
                () -> longSink = PARSER_HELD.parseLong(REFUSED, 0, REFUSED.length()));
        ledger.none("parseLong of a decimal refused, a held sentinel",
                () -> longSink = PARSER_HELD.parseLong(BUFFER, FRACTION_BEGIN, FRACTION_END));
        ledger.none("parseLong out of range refused, a held sentinel",
                () -> longSink = PARSER_HELD.parseLong(BUFFER, WIDE_BEGIN, WIDE_END));
        ledger.throwsAtMost("parseLong refused \"" + REFUSED + "\"", NumberSyntaxException.class,
                () -> longSink = PARSER.parseLong(REFUSED), 2_880);

        ledger.sameAs("parseDouble \"" + DECIMAL + "\"", () -> doubleSink = PARSER.parseDouble(DECIMAL),
                () -> doubleSink = Double.parseDouble(DECIMAL));
        ledger.sameAs("parseDouble ranged", () -> doubleSink = PARSER.parseDouble(BUFFER, DECIMAL_BEGIN,
                DECIMAL_END),
                () -> doubleSink = Double.parseDouble(BUFFER.substring(DECIMAL_BEGIN, DECIMAL_END)));
        ledger.sameAs("parseDouble StringBuilder", () -> doubleSink = PARSER.parseDouble(DECIMAL_BUILDER, 0,
                DECIMAL.length()),
                () -> doubleSink = Double.parseDouble(DECIMAL_BUILDER.substring(0, DECIMAL.length())));
        ledger.sameAs("parseDouble \"" + INTEGER + "\"", () -> doubleSink = PARSER.parseDouble(INTEGER),
                () -> doubleSink = Double.parseDouble(INTEGER));
        ledger.none("parseDouble refused, a held sentinel",
                () -> doubleSink = PARSER_HELD.parseDouble(REFUSED, 0, REFUSED.length()));
    }

    @Test
    void bigIntegerAndBigDecimal() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("BigInteger and BigDecimal");
        ledger.noneBeyond("parseBigInteger \"" + INTEGER + "\"", () -> sink = PARSER.parseBigInteger(INTEGER),
                () -> sink = BigInteger.valueOf(1234567890123L));
        ledger.noneBeyond("parseBigInteger \"" + WIDE + "\"", () -> sink = PARSER.parseBigInteger(WIDE),
                () -> sink = new BigInteger(WIDE));
        ledger.sameAs("parseBigInteger ranged", () -> sink = PARSER.parseBigInteger(BUFFER, WIDE_BEGIN,
                WIDE_END),
                () -> sink = new BigInteger(BUFFER.substring(WIDE_BEGIN, WIDE_END)));
        ledger.noneBeyond("parseBigDecimal \"" + INTEGER + "\"", () -> sink = PARSER.parseBigDecimal(INTEGER),
                () -> sink = BigDecimal.valueOf(1234567890123L));
        ledger.sameAs("parseBigDecimal \"" + DECIMAL + "\"",
                () -> sink = PARSER.parseBigDecimal(DECIMAL), () -> sink = new BigDecimal(DECIMAL));
        ledger.sameAs("parseBigDecimal ranged", () -> sink = PARSER.parseBigDecimal(BUFFER, DECIMAL_BEGIN,
                DECIMAL_END), () -> sink = new BigDecimal(DECIMAL.toCharArray()));
        ledger.none("parseBigInteger refused, a held sentinel",
                () -> sink = PARSER_HELD.parseBigInteger(REFUSED, 0, REFUSED.length()));
        ledger.sameAs("parseBigDecimal \"2.5e3\"", () -> sink = PARSER.parseBigDecimal("2.5e3"),
                () -> sink = exact("2.5", 3));
        ledger.sameAs("parseBigDecimal \"9.99e6144\"", () -> sink = PARSER.parseBigDecimal("9.99e6144"),
                () -> sink = exact("9.99", 6144));
        ledger.none("parseBigDecimal refused, a held sentinel",
                () -> sink = PARSER_HELD.parseBigDecimal(REFUSED, 0, REFUSED.length()));
    }

    private static final NumberParser BOUNDED = NumberParser.builder(NumberGrammar.JSON).min(new BigDecimal("-1e15"))
            .max(new BigDecimal("1e40")).build();
    private static final NumberParser STEPPED = NumberParser.builder(NumberGrammar.JSON)
            .multipleOf(new BigDecimal("3")).build();
    private static final NumberParser FRACTION_STEPPED = NumberParser.builder(NumberGrammar.JSON)
            .multipleOf(new BigDecimal("1e-7")).build();
    private static final NumberParser AT_A_BOUND = NumberParser.builder(NumberGrammar.JSON)
            .min(new BigDecimal(DECIMAL)).build();
    private static final NumberParser BELOW_INTEGER = NumberParser.builder(NumberGrammar.JSON).max(BigDecimal.ONE)
            .build();
    /** The exact value of a decimal's {@code digits} and {@code exponent}, by the calls a read makes to settle one. */
    private static BigDecimal exact(String digits, int exponent) {
        return new BigDecimal(digits.toCharArray()).scaleByPowerOfTen(exponent);
    }

    /** A parser's constraints, each judged on a value it admits, and a refusal by one. */
    @Test
    void underConstraints() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("under constraints");
        ledger.none("parseLong, bounds", () -> longSink = BOUNDED.parseLong(INTEGER));
        ledger.none("parseLong ranged, bounds", () -> longSink = BOUNDED.parseLong(BUFFER, INTEGER_BEGIN,
                INTEGER_END));
        ledger.none("parseLong, multipleOf 3", () -> longSink = STEPPED.parseLong(INTEGER));
        ledger.none("parseLong, multipleOf 1e-7", () -> longSink = FRACTION_STEPPED.parseLong(INTEGER));
        ledger.none("parseLong refused by max, a held sentinel",
                () -> longSink = BELOW_INTEGER_HELD.parseLong(BUFFER, INTEGER_BEGIN, INTEGER_END));
        // The refusal's count, a long, is its eight bytes above the figure before it.
        ledger.throwsAtMost("parseLong refused by max", NumberConstraintException.class,
                () -> longSink = BELOW_INTEGER.parseLong(INTEGER), 2_816);
        ledger.sameAs("parseDouble, bounds", () -> doubleSink = BOUNDED.parseDouble(DECIMAL),
                () -> doubleSink = Double.parseDouble(DECIMAL));
        // A float's bound is rounded once at build, so a read on its double compares two doubles and makes no decimal.
        ledger.sameAs("parseDouble, at a bound's double", () -> doubleSink = AT_A_BOUND.parseDouble(DECIMAL),
                () -> doubleSink = Double.parseDouble(DECIMAL));
        ledger.sameAs("parseDouble, multipleOf 1e-7", () -> doubleSink = FRACTION_STEPPED.parseDouble(DECIMAL), () -> {
            doubleSink = Double.parseDouble(DECIMAL);
            sink = exact(DECIMAL, 0).unscaledValue().multiply(BigInteger.TEN.pow(0)).remainder(BigInteger.ONE);
        });
        ledger.noneBeyond("parseBigInteger \"" + INTEGER + "\", bounds", () -> sink = BOUNDED.parseBigInteger(INTEGER),
                () -> sink = BigInteger.valueOf(1234567890123L));
        ledger.sameAs("parseBigInteger \"" + WIDE + "\", bounds", () -> sink = BOUNDED.parseBigInteger(WIDE),
                () -> sink = new BigDecimal(new BigInteger(WIDE)));
        ledger.sameAs("parseBigDecimal \"" + DECIMAL + "\", bounds", () -> sink = BOUNDED.parseBigDecimal(DECIMAL),
                () -> sink = new BigDecimal(DECIMAL));
        ledger.sameAs("parseBigDecimal \"" + DECIMAL + "\", multipleOf 1e-7",
                () -> sink = FRACTION_STEPPED.parseBigDecimal(DECIMAL), () -> sink = new BigDecimal(DECIMAL)
                        .unscaledValue().multiply(BigInteger.TEN.pow(0)).remainder(BigInteger.ONE));
    }

    private static final NumberParser INTEGRAL = NumberParser.builder(NumberGrammar.builder()
            .allowSpecialValues(true).build()).allowIntegralDecimals(true).max(BigDecimal.ONE).build();

    private static final NumberParser UNBOUNDED_INTEGRAL = NumberParser.builder(NumberGrammar.JSON)
            .allowIntegralDecimals(true).build();
    private static final NumberParser REFUSING_OVERFLOW = NumberParser.builder(NumberGrammar.JSON).refuseOverflow(true)
            .build();
    private static final BigInteger THREE = BigInteger.valueOf(3);

    /** The refusals made before a value is converted, which allocate nothing, whatever the read's target. */
    @Test
    void refusedBeforeConversion() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("refused before conversion, a held sentinel");
        ledger.none("parseLong \".inf\"", () -> longSink = INTEGRAL_HELD.parseLong(".inf", 0, 4));
        ledger.none("parseBigInteger \".inf\"",
                () -> sink = INTEGRAL_HELD.parseBigInteger(".inf", 0, 4));
        ledger.none("parseBigDecimal \".inf\"",
                () -> sink = INTEGRAL_HELD.parseBigDecimal(".inf", 0, 4));
        ledger.none("parseDouble \".nan\", no special values", () -> doubleSink = PARSER_HELD.parseDouble(".nan", 0, 4));
        ledger.none("parseLong \"-.infinity\", no special values",
                () -> longSink = PARSER_HELD.parseLong("-.infinity", 0, 10));
        ledger.none("parseBigInteger of a decimal",
                () -> sink = PARSER_HELD.parseBigInteger(DECIMAL, 0, DECIMAL.length()));
        ledger.none("parseBigDecimal \"1e99999999999\"",
                () -> sink = PARSER_HELD.parseBigDecimal("1e99999999999", 0, 13));
        ledger.none("parseBigDecimal \"1e6145\"", () -> sink = PARSER_HELD.parseBigDecimal("1e6145", 0, 6));
        ledger.none("parseBigDecimal \"-1.5e-6177\"",
                () -> sink = PARSER_HELD.parseBigDecimal("-1.5e-6177", 0, 10));
        ledger.none("parseBigInteger \"" + INTEGER + "\", max 1",
                () -> sink = INTEGRAL_HELD.parseBigInteger(INTEGER, 0, INTEGER.length()));
        ledger.none("parseBigDecimal \"" + INTEGER + "\", max 1",
                () -> sink = INTEGRAL_HELD.parseBigDecimal(INTEGER, 0, INTEGER.length()));
    }

    private static final String TOO_LONG = "1".repeat(129);

    /** A text past the bound on its length costs nothing to refuse, however long it is. */
    @Test
    void refusedForItsLength() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("refused for its length, a held sentinel");
        for (String text : List.of(TOO_LONG, "x".repeat(100_000), "€".repeat(43))) {
            int end = text.length();
            String of = " of " + end + " chars";
            ledger.none("parseLong" + of, () -> longSink = PARSER_HELD.parseLong(text, 0, end));
            ledger.none("parseDouble" + of, () -> doubleSink = PARSER_HELD.parseDouble(text, 0, end));
            ledger.none("parseBigInteger" + of, () -> sink = PARSER_HELD.parseBigInteger(text, 0, end));
            ledger.none("parseBigDecimal" + of, () -> sink = PARSER_HELD.parseBigDecimal(text, 0, end));
            ledger.none("parseHexFloat" + of,
                    () -> doubleSink = PARSER_HELD.parseHexFloat(text, 0, end));
            ledger.none("parseHexFloat32" + of,
                    () -> floatSink = PARSER_HELD.parseHexFloat32(text, 0, end));
            ledger.none("parseBinary32" + of,
                    () -> floatSink = PARSER_HELD.parseBinary32(text, 0, end));
            ledger.none("tryParse" + of, () -> sink = NumberGrammar.JSON.tryParse(text));
            ledger.none("isValid" + of, () -> sink = NumberGrammar.JSON.isValid(text));
        }
        ledger.throwsAtMost("parse refused for its length", NumberConstraintException.class,
                () -> sink = NumberGrammar.JSON.parse(TOO_LONG), 2_912);
    }

    /** The refusals that need the value, or part of it: each costs the conversion it follows. */
    @Test
    void refusedAfterConversion() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("refused after conversion, a held sentinel");
        ledger.sameAs("parseLong \"1.5\", integral decimals",
                () -> longSink = INTEGRAL_HELD.parseLong("1.5", 0, 3),
                () -> sink = exact("1.5", 0).stripTrailingZeros());
        ledger.sameAs("parseLong \"1e19\", integral decimals",
                () -> longSink = INTEGRAL_HELD.parseLong("1e19", 0, 4),
                () -> sink = exact("1", 19).stripTrailingZeros());
        ledger.sameAs("parseDouble \"1e400\", an overflow refused",
                () -> doubleSink = REFUSING_OVERFLOW_HELD.parseDouble("1e400", 0, 5),
                () -> doubleSink = Double.parseDouble("1e400"));
        ledger.sameAs("parseDouble \"2.5\", max 1",
                () -> doubleSink = BELOW_INTEGER_HELD.parseDouble("2.5", 0, 3),
                () -> doubleSink = Double.parseDouble("2.5"));
        ledger.sameAs("parseDouble \"2.5\", multipleOf 3",
                () -> doubleSink = STEPPED_HELD.parseDouble("2.5", 0, 3), () -> {
                    doubleSink = Double.parseDouble("2.5");
                    // 2.5 is 25 * 10^-1, so it is the step that is scaled.
                    sink = exact("2.5", 0).unscaledValue().remainder(THREE.multiply(BigInteger.TEN.pow(1)));
                });
        ledger.sameAs("parseBigDecimal \"2.5\", max 1",
                () -> sink = BELOW_INTEGER_HELD.parseBigDecimal("2.5", 0, 3),
                () -> sink = new BigDecimal("2.5"));
        ledger.sameAs("parseBigInteger \"1e99999999999\", integral decimals",
                () -> sink = UNBOUNDED_INTEGRAL_HELD.parseBigInteger("1e99999999999", 0, 13),
                () -> sink = exact("1", 999_999_999).stripTrailingZeros());
    }

    private static final String HEX_FLOAT = "-0x1.91eb851eb851fp1";
    private static final String HEX_BUFFER = "[" + HEX_FLOAT + "]";
    private static final NumberParser ALL_ON = NumberParser.builder(NumberGrammar.builder().allowPlusSign(true)
            .allowLeadingPoint(true).allowSeparators(true).allowRadixPrefixes(true).allowSpecialValues(true).build())
            .build();

    /** The host's readings of a hexadecimal text, which the library calls once the grammar has taken the text. */
    @Test
    void hexFloatAndBinary32() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("hex-float and binary32");
        ledger.sameAs("parseHexFloat \"" + HEX_FLOAT + "\"",
                () -> doubleSink = PARSER.parseHexFloat(HEX_FLOAT),
                () -> doubleSink = Double.parseDouble(HEX_FLOAT));
        ledger.sameAs("parseHexFloat ranged", () -> doubleSink = PARSER.parseHexFloat(HEX_BUFFER, 1,
                HEX_BUFFER.length() - 1),
                () -> doubleSink = Double.parseDouble(HEX_BUFFER.substring(1, HEX_BUFFER.length() - 1)));
        ledger.none("parseHexFloat refused, a held sentinel", () -> doubleSink = PARSER_HELD.parseHexFloat(
                REFUSED, 0, REFUSED.length()));
        ledger.sameAs("parseBinary32 \"" + DECIMAL + "\"",
                () -> floatSink = PARSER.parseBinary32(DECIMAL),
                () -> floatSink = Float.parseFloat(DECIMAL));
        ledger.sameAs("parseBinary32 ranged", () -> floatSink = PARSER.parseBinary32(BUFFER,
                DECIMAL_BEGIN, DECIMAL_END),
                () -> floatSink = Float.parseFloat(BUFFER.substring(DECIMAL_BEGIN, DECIMAL_END)));
        ledger.sameAs("parseHexFloat32 \"" + HEX_FLOAT + "\"",
                () -> floatSink = PARSER.parseHexFloat32(HEX_FLOAT),
                () -> floatSink = Float.parseFloat(HEX_FLOAT));
        ledger.none("parseHexFloat32 refused, a held sentinel", () -> floatSink = PARSER_HELD.parseHexFloat32(
                REFUSED, 0, REFUSED.length()));
        ledger.sameAs("parseHexFloat, bounds", () -> doubleSink = BOUNDED.parseHexFloat(HEX_FLOAT),
                () -> doubleSink = Double.parseDouble(HEX_FLOAT));
        ledger.sameAs("parseHexFloat32, bounds", () -> floatSink = BOUNDED.parseHexFloat32(HEX_FLOAT),
                () -> floatSink = Float.parseFloat(HEX_FLOAT));
        ledger.sameAs("parseBinary32, bounds", () -> floatSink = BOUNDED.parseBinary32(DECIMAL),
                () -> floatSink = Float.parseFloat(DECIMAL));
        ledger.none("parseBinary32 \"0x7fff_ffff\", radix prefixes",
                () -> floatSink = ALL_ON.parseBinary32("0x7fff_ffff"));
        ledger.none("parseBinary32 refused, a held sentinel", () -> floatSink = PARSER_HELD.parseBinary32(
                REFUSED, 0, REFUSED.length()));
    }

    /**
     * A validating parser's refusal: it keeps the reason, the index, the constraint and the limit, and answers a value
     * it holds, so that whether a text was read is whether it has one of them.
     */
    private static final class Kept<T> implements NumberRefusal<T> {

        private final T held;
        NumberSyntaxException.Reason reason;
        int index = -1;
        NumberConstraintException.Constraint constraint;
        NumberLimitException.Limit limit;

        Kept(T held) {
            this.held = held;
        }

        void clear() {
            reason = null;
            index = -1;
            constraint = null;
            limit = null;
        }

        @Override
        public T syntax(CharSequence text, int begin, int end, NumberSyntaxException.Reason reason, int index) {
            this.reason = reason;
            this.index = index;
            return held;
        }

        @Override
        public T constraint(CharSequence text, int begin, int end, NumberConstraintException.Constraint constraint,
                            int bound) {
            this.constraint = constraint;
            return held;
        }

        @Override
        public T size(CharSequence text, int begin, int end, IntegerSize size) {
            return constraint(text, begin, end, NumberConstraintException.Constraint.SIZE, (int) size.bits());
        }

        @Override
        public T limit(CharSequence text, int begin, int end, NumberLimitException.Limit limit, long bound, int index) {
            this.limit = limit;
            this.index = index;
            return held;
        }
    }

    /** The refusal bound once, and every read through it: whole, ranged and over a {@code StringBuilder}. */
    @Test
    void boundRefusals() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("bound refusals");
        ledger.none("parseLong whole, refused, a held sentinel", () -> longSink = PARSER_HELD.parseLong(REFUSED));
        ledger.none("parseLong whole, a held sentinel", () -> longSink = PARSER_HELD.parseLong(INTEGER));
        ledger.sameAs("parseDouble whole, a held sentinel", () -> doubleSink = PARSER_HELD.parseDouble(DECIMAL),
                () -> doubleSink = Double.parseDouble(DECIMAL));
        ledger.none("parseBigDecimal whole, refused, a held sentinel",
                () -> sink = PARSER_HELD.parseBigDecimal(REFUSED));
        ledger.none("validating parseLong", () -> longSink = validate(INTEGER));
        ledger.none("validating parseLong ranged",
                () -> longSink = validate(BUFFER, INTEGER_BEGIN, INTEGER_END));
        ledger.none("validating parseLong StringBuilder",
                () -> longSink = validate(INTEGER_BUILDER, 0, INTEGER.length()));
        ledger.none("validating parseLong refused", () -> longSink = validate(REFUSED));
        ledger.none("validating parseLong refused, ranged",
                () -> longSink = validate(BUFFER, FRACTION_BEGIN, FRACTION_END));
        ledger.none("validating parseLong refused, past a long",
                () -> longSink = validate(BUFFER, WIDE_BEGIN, WIDE_END));
        ledger.none("validating parseLong refused by max", () -> longSink = validate("9999999999999999"));
        ledger.none("validating parseLong refused for its length", () -> longSink = validate(TOO_LONG));
    }

    /** A validating read as the README writes it: what the refusal kept is cleared first. */
    private static long validate(CharSequence text) {
        KEPT.clear();
        return VALIDATING.parseLong(text);
    }

    private static long validate(CharSequence text, int begin, int end) {
        KEPT.clear();
        return VALIDATING.parseLong(text, begin, end);
    }

    private static final Optional<NumberForm.Sign> MINUS = Optional.of(NumberForm.Sign.MINUS);

    /** The form of {@link #DECIMAL}, its strings copied from the text as a parse copies them. */
    private static NumberForm decimalForm() {
        return new NumberForm.FloatForm(MINUS, Optional.of(DECIMAL.substring(1, 4)), Optional.of(DECIMAL.substring(5)),
                Optional.empty());
    }

    @Test
    void theGrammar() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("the grammar");
        ledger.none("isValid \"" + DECIMAL + "\"", () -> sink = NumberGrammar.JSON.isValid(DECIMAL));
        ledger.none("isValid ranged", () -> sink = NumberGrammar.JSON.isValid(BUFFER, DECIMAL_BEGIN, DECIMAL_END));
        ledger.none("isValid refused", () -> sink = NumberGrammar.JSON.isValid(REFUSED));
        ledger.none("scan of a buffer", () -> sink = NumberGrammar.JSON.scan(BUFFER, DECIMAL_BEGIN, BUFFER.length()));
        ledger.none("scan refused", () -> sink = NumberGrammar.JSON.scan("1.x", 0, 3));
        ledger.none("tryParse refused", () -> sink = NumberGrammar.JSON.tryParse(REFUSED));
        ledger.noneBeyond("tryParse \"" + DECIMAL + "\"", () -> sink = NumberGrammar.JSON.tryParse(DECIMAL),
                () -> sink = Optional.of(decimalForm()));
        ledger.noneBeyond("parse \"" + DECIMAL + "\"", () -> sink = NumberGrammar.JSON.parse(DECIMAL),
                () -> sink = decimalForm());
        ledger.throwsAtMost("parse refused \"" + REFUSED + "\"", NumberSyntaxException.class,
                () -> sink = NumberGrammar.JSON.parse(REFUSED), 2_880);
    }

    // Declared last, after every parser they are made from.
    private static final NumberParser BELOW_INTEGER_HELD = held(BELOW_INTEGER);
    private static final NumberParser INTEGRAL_HELD = held(INTEGRAL);
    private static final NumberParser PARSER_HELD = held(PARSER);
    private static final NumberParser REFUSING_OVERFLOW_HELD = held(REFUSING_OVERFLOW);
    private static final NumberParser STEPPED_HELD = held(STEPPED);
    private static final NumberParser UNBOUNDED_INTEGRAL_HELD = held(UNBOUNDED_INTEGRAL);
    private static final Kept<Long> KEPT = new Kept<>(Long.valueOf(0));
    private static final NumberParser VALIDATING = NumberParser.builder(NumberGrammar.JSON).max(new BigDecimal("1e15"))
            .longRefusal(KEPT).build();
}
