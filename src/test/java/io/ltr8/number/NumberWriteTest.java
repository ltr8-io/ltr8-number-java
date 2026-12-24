package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.NumberConstraintException.Constraint;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * A parser's writes, against an oracle built apart from them: the text a write gives for a value, and the verdict a
 * read of that text by the same parser gives. A write appends that text where the read gives the value back, and
 * otherwise refuses with the read's own kind, reason, index, constraint, bound and limit, leaving the sink as it was.
 */
class NumberWriteTest {

    private static final long SEED = 0x5EED_0F_7E27L;

    // ---- the oracle of a value's text, built without NumberText

    /** The text a write gives for {@code value} under {@code grammar}, from the JDK and ECMAScript's rule alone. */
    static String expectedText(Object value, NumberGrammar grammar) {
        return switch (value) {
            case Long l -> Long.toString(l);
            case BigInteger i -> i.toString();
            case BigDecimal d -> decimalText(d, grammar.exponentRefused);
            case Double d -> binaryText(d, true, grammar.exponentRefused);
            case Float f -> binaryText(f, false, grammar.exponentRefused);
            default -> throw new AssertionError(value);
        };
    }

    private static String decimalText(BigDecimal value, boolean exponentRefused) {
        BigDecimal v = value.signum() == 0 ? BigDecimal.valueOf(0, Math.max(0, Math.min(value.scale(), 6_176))) : value;
        return exponentRefused ? v.toPlainString() : v.toString().replace('E', 'e');
    }

    /**
     * A binary float's text: the fewest digits of which a decimal reads back to it, found by trying the decimals on
     * each side of its exact value at one digit, then two, and so on; the nearer of two that read back, the even at a
     * tie; and laid out as ECMAScript's Number::toString lays out its digits, but that a negative zero keeps its sign.
     */
    private static String binaryText(double value, boolean binary64, boolean exponentRefused) {
        if (Double.isNaN(value)) {
            return ".nan";
        }
        if (Double.isInfinite(value)) {
            return value > 0 ? ".inf" : "-.inf";
        }
        boolean negative = Double.doubleToRawLongBits(value) < 0;
        if (value == 0) {
            return negative ? "-0" : "0";
        }
        BigDecimal exact = new BigDecimal(Math.abs(value));
        BigDecimal chosen = null;
        for (int k = 1; chosen == null; k++) {
            BigDecimal down = exact.round(new MathContext(k, RoundingMode.FLOOR));
            BigDecimal up = exact.round(new MathContext(k, RoundingMode.CEILING));
            boolean downReads = readsBack(down, Math.abs(value), binary64);
            boolean upReads = readsBack(up, Math.abs(value), binary64);
            if (downReads && upReads && down.compareTo(up) != 0) {
                int side = exact.subtract(down).compareTo(up.subtract(exact));
                chosen = side < 0 ? down : side > 0 ? up
                        : down.unscaledValue().testBit(0) ? up : down;
            } else if (downReads) {
                chosen = down;
            } else if (upReads) {
                chosen = up;
            }
        }
        BigDecimal stripped = chosen.stripTrailingZeros();
        String digits = stripped.unscaledValue().toString();
        int k = digits.length();
        int n = k - stripped.scale();
        String text;
        if (!exponentRefused && (n <= -6 || n > 21)) {
            text = digits.charAt(0) + (k > 1 ? "." + digits.substring(1) : "") + "e" + (n - 1 >= 0 ? "+" : "-")
                    + Math.abs(n - 1);
        } else if (k <= n) {
            text = digits + "0".repeat(n - k);
        } else if (n > 0) {
            text = digits.substring(0, n) + "." + digits.substring(n);
        } else {
            text = "0." + "0".repeat(-n) + digits;
        }
        return (negative ? "-" : "") + text;
    }

    private static boolean readsBack(BigDecimal decimal, double magnitude, boolean binary64) {
        String text = decimal.toString();
        return binary64 ? Double.parseDouble(text) == magnitude : Float.parseFloat(text) == (float) magnitude;
    }

    // ---- what a write and a read answer, as one string each

    private static String refusal(NumberParserException e) {
        return switch (e) {
            case NumberSyntaxException s -> "syntax " + s.reason() + " " + s.index();
            case NumberConstraintException c -> "constraint " + c.constraint() + " " + c.bound();
            case NumberLimitException l -> "limit " + l.limit() + " " + l.bound() + " " + l.index();
        };
    }

    /** The text {@code parser} writes for {@code value}, or its refusal, the sink holding something before. */
    static String written(NumberParser parser, Object value) {
        StringBuilder sink = new StringBuilder("~");
        try {
            switch (value) {
                case Long l -> parser.write(sink, (long) l);
                case Double d -> parser.write(sink, (double) d);
                case Float f -> parser.write(sink, (float) f);
                case BigInteger i -> parser.write(sink, i);
                case BigDecimal d -> parser.write(sink, d);
                default -> throw new AssertionError(value);
            }
            return "text " + sink.substring(1);
        } catch (NumberParserException e) {
            assertEquals("~", sink.toString(), "a refused write leaves the sink as it was");
            return refusal(e);
        }
    }

    /** What {@code parser}'s read of {@code value}'s type answers of {@code text}. */
    private static String read(NumberParser parser, Object value, String text) {
        try {
            Object answer = switch (value) {
                case Long l -> parser.parseLong(text);
                case Double d -> parser.parseDouble(text);
                case Float f -> parser.parseBinary32(text);
                case BigInteger i -> parser.parseBigInteger(text);
                case BigDecimal d -> parser.parseBigDecimal(text);
                default -> throw new AssertionError(value);
            };
            return "value " + key(answer);
        } catch (NumberParserException e) {
            return refusal(e);
        }
    }

    /** A value as equality of its type has it: a float by its bits, a decimal by its digits and its scale. */
    private static String key(Object value) {
        return switch (value) {
            case Double d -> Long.toHexString(Double.doubleToLongBits(d));
            case Float f -> Integer.toHexString(Float.floatToIntBits(f));
            case BigDecimal d -> d.unscaledValue() + "e" + -d.scale();
            default -> value.toString();
        };
    }

    /** The value a read of the written text gives back: a decimal of the scale its text can say. */
    private static Object readBack(Object value, NumberGrammar grammar) {
        if (value instanceof BigDecimal d) {
            if (d.signum() == 0) {
                return BigDecimal.valueOf(0, Math.max(0, Math.min(d.scale(), 6_176)));
            }
            return grammar.exponentRefused && d.scale() < 0 ? d.setScale(0) : d;
        }
        return value;
    }

    /** The write of {@code value} answers what a read of its text answers: the text, or the read's own refusal. */
    private static void assertAgrees(NumberParser parser, Object value) {
        String text = expectedText(value, parser.grammar());
        String read = read(parser, value, text);
        String written = written(parser, value);
        String what = value.getClass().getSimpleName() + " " + key(value) + " as " + text;
        if (read.startsWith("value ")) {
            assertEquals("value " + key(readBack(value, parser.grammar())), read, what);
            assertEquals("text " + text, written, what);
        } else {
            assertEquals(read, written, what);
        }
    }

    // ---- the values and the parsers

    private static List<Object> values() {
        Random random = new Random(SEED);
        List<Object> values = new ArrayList<>();
        for (long l : new long[] {0, 1, -1, 7, -7, 9, 10, 99, 100, 101, 999, 1000, 1234, -1234, 12345, 255,
                Long.MAX_VALUE, Long.MIN_VALUE, Long.MAX_VALUE - 1, Long.MIN_VALUE + 1, 1L << 53, (1L << 53) + 1}) {
            values.add(l);
        }
        for (int i = 0; i < 300; i++) {
            values.add(random.nextLong() >> random.nextInt(64));
        }
        for (double d : new double[] {0.0, -0.0, 1.0, -1.0, 0.1, 0.2, 0.3, 0.25, 1.5, 2.5, 100, 1000, 1e20, 1e21,
                1e22, 1e23, 1e-6, 1e-7, 1.5e-6, 123e-20, 1.0 / 3, 2.0 / 3, Math.PI, 99.99, 0.1 + 0.2, 1e300, 1e-300,
                Double.MAX_VALUE, Double.MIN_VALUE, Double.MIN_NORMAL, Math.nextDown(Double.MIN_NORMAL),
                2 * Double.MIN_VALUE, 3 * Double.MIN_VALUE, 1000 * Double.MIN_VALUE, Math.nextUp(0.1),
                Math.nextDown(0.1), Math.nextUp(100.0), 9007199254740992.0, 9007199254740994.0, 1.2345678901234568e20,
                Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            values.add(d);
        }
        for (int i = 0; i < 400; i++) {
            double d = Double.longBitsToDouble(random.nextLong());
            values.add(Double.isNaN(d) ? random.nextGaussian() : d);
            values.add(Math.round(random.nextGaussian() * 1e6) / 100.0);
        }
        for (float f : new float[] {0f, -0f, 1f, 0.1f, 0.2f, 0.3f, 1.5f, 1e10f, 1e20f, 1e21f, 1e22f, 1e-7f,
                16777216f, 16777217f, Float.MAX_VALUE, Float.MIN_VALUE, Float.MIN_NORMAL, 2 * Float.MIN_VALUE,
                7 * Float.MIN_VALUE, Math.nextUp(0.1f), Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY}) {
            values.add(f);
        }
        for (int i = 0; i < 400; i++) {
            float f = Float.intBitsToFloat(random.nextInt());
            values.add(Float.isNaN(f) ? (float) random.nextGaussian() : f);
        }
        for (String i : new String[] {"0", "1", "-1", "9223372036854775808", "-9223372036854775809",
                "1" + "0".repeat(127), "9".repeat(128), "1" + "0".repeat(128), "-" + "9".repeat(1_024),
                "1" + "0".repeat(1_024), "1" + "0".repeat(5_000)}) {
            values.add(new BigInteger(i));
        }
        for (int i = 0; i < 100; i++) {
            values.add(new BigInteger(1 + random.nextInt(400), random).multiply(BigInteger.valueOf(
                    random.nextBoolean() ? 1 : -1)));
        }
        for (String d : new String[] {"0", "0.0", "0.00", "-0.0", "0E+3", "0E-7", "0E-6176", "0E-7000", "1", "-1",
                "1.50", "19.90", "1E+3", "1.23E+4", "100", "1E-6", "1E-7", "1.23E-7", "0.000001", "0.0000001",
                "1E+6144", "1E+6145", "1E-6176", "1E-6177", "9.99E+6144", "123456789.123456789", "1E+127",
                "1E+1000", "1" + "0".repeat(1_100)}) {
            values.add(new BigDecimal(d));
        }
        for (int i = 0; i < 400; i++) {
            BigInteger unscaled = new BigInteger(1 + random.nextInt(100), random);
            values.add(new BigDecimal(random.nextBoolean() ? unscaled : unscaled.negate(), random.nextInt(61) - 30));
        }
        return values;
    }

    private static List<NumberParser> parsers() {
        NumberGrammar json = NumberGrammar.JSON;
        NumberGrammar specials = NumberGrammar.builder().allowSpecialValues(true).build();
        NumberGrammar noExponent = NumberGrammar.builder().refuseExponent(true).allowSpecialValues(true).build();
        NumberGrammar widest = NumberGrammar.builder().refuseExponent(true).maxLength(1_024).build();
        NumberGrammar shortTexts = NumberGrammar.builder().maxLength(6).build();
        NumberGrammar longTexts = NumberGrammar.builder().minLength(4).allowSpecialValues(true).build();
        NumberGrammar digits = NumberGrammar.builder().maxIntegerDigits(4).maxDecimalIntegerDigits(2)
                .maxFractionDigits(3).build();
        NumberGrammar integerDigits = NumberGrammar.builder().maxIntegerDigits(15).refuseExponent(true).build();
        NumberGrammar fractionDigits = NumberGrammar.builder().maxFractionDigits(10).maxLength(30).build();
        List<NumberParser> parsers = new ArrayList<>();
        for (NumberGrammar grammar : List.of(json, specials, noExponent, widest, shortTexts, longTexts, digits,
                integerDigits, fractionDigits, TestGrammars.ALL_ON)) {
            parsers.add(NumberParser.builder(grammar).build());
        }
        parsers.add(NumberParser.builder(specials).min(BigDecimal.ZERO).max(new BigDecimal(100)).build());
        parsers.add(NumberParser.builder(specials).exclusiveMin(BigDecimal.ONE.negate())
                .exclusiveMax(new BigDecimal("0.1")).build());
        parsers.add(NumberParser.builder(json).multipleOf(new BigDecimal("0.25")).build());
        parsers.add(NumberParser.builder(json).multipleOf(BigDecimal.valueOf(3)).min(BigDecimal.valueOf(-1000))
                .build());
        parsers.add(NumberParser.builder(json).max(new BigDecimal("1e400")).min(new BigDecimal("-1e-400"))
                .build());
        parsers.add(NumberParser.builder(json).refuseOverflow(true).allowIntegralDecimals(true).build());
        parsers.add(NumberParser.builder(noExponent).min(new BigDecimal("1e-5")).multipleOf(new BigDecimal("1e-5"))
                .build());
        return parsers;
    }

    @Test
    void everyWriteAnswersWhatAReadOfItsTextAnswers() {
        List<Object> values = values();
        for (NumberParser parser : parsers()) {
            for (Object value : values) {
                assertAgrees(parser, value);
            }
        }
    }

    // ---- the text written, case by case

    private static final NumberParser JSON = NumberParser.builder(NumberGrammar.JSON).build();
    private static final NumberParser SPECIALS = NumberParser.builder(
            NumberGrammar.builder().allowSpecialValues(true).build()).build();
    private static final NumberParser NO_EXPONENT = NumberParser.builder(
            NumberGrammar.builder().refuseExponent(true).build()).build();

    @Test
    void aDoubleIsWrittenAsECMAScriptWritesItsDigits() {
        Object[][] cases = {{0.1, "0.1"}, {0.3, "0.3"}, {0.1 + 0.2, "0.30000000000000004"}, {1.0, "1"}, {100.0, "100"},
            {1e20, "100000000000000000000"}, {1e21, "1e+21"}, {1e23, "1e+23"}, {1e-6, "0.000001"}, {1e-7, "1e-7"},
            {1.5e-6, "0.0000015"}, {123e-20, "1.23e-18"}, {1.0 / 3, "0.3333333333333333"},
            {9007199254740992.0, "9007199254740992"}, {1.2345678901234568e20, "123456789012345680000"},
            {Double.MAX_VALUE, "1.7976931348623157e+308"}, {Double.MIN_NORMAL, "2.2250738585072014e-308"},
            {Double.MIN_VALUE, "5e-324"}, {-2.5, "-2.5"}, {-0.0, "-0"}, {0.0, "0"}};
        for (Object[] c : cases) {
            assertEquals("text " + c[1], written(JSON, c[0]), c[1].toString());
        }
    }

    @Test
    void aFloatIsWrittenInTheDigitsThatReadBackAsAFloat() {
        Object[][] cases = {{0.1f, "0.1"}, {1.5f, "1.5"}, {16777216f, "16777216"}, {1e10f, "10000000000"},
            {1e21f, "1e+21"}, {Float.MAX_VALUE, "3.4028235e+38"}, {Float.MIN_VALUE, "1e-45"},
            {Float.MIN_NORMAL, "1.1754944e-38"}, {-0f, "-0"}};
        for (Object[] c : cases) {
            assertEquals("text " + c[1], written(JSON, c[0]), c[1].toString());
        }
    }

    @Test
    void theJdksTwoDigitsAreWrittenAsOneWhereOneReadsBack() {
        assertEquals("4.9E-324", Double.toString(Double.MIN_VALUE));
        assertEquals("text 5e-324", written(JSON, Double.MIN_VALUE));
        assertEquals("1.4E-45", Float.toString(Float.MIN_VALUE));
        assertEquals("text 1e-45", written(JSON, Float.MIN_VALUE));
    }

    @Test
    void aDecimalIsWrittenWithItsScale() {
        Object[][] cases = {{"1.50", "1.50"}, {"19.90", "19.90"}, {"1E+3", "1e+3"}, {"1.23E+4", "1.23e+4"},
            {"1000", "1000"}, {"0.000001", "0.000001"}, {"1E-7", "1e-7"}, {"1.23E-7", "1.23e-7"}, {"-0.50", "-0.50"},
            {"0.00", "0.00"}, {"0E+3", "0"}, {"0E-7", "0e-7"}, {"0E-7000", "0e-6176"}};
        for (Object[] c : cases) {
            BigDecimal value = new BigDecimal(c[0].toString());
            assertEquals("text " + c[1], written(JSON, value), c[0].toString());
            BigDecimal back = JSON.parseBigDecimal(c[1].toString());
            assertEquals(0, back.compareTo(value));
        }
        assertEquals(2, JSON.parseBigDecimal("1.50").scale());
        assertEquals(-3, JSON.parseBigDecimal("1e+3").scale());
    }

    @Test
    void aGrammarThatRefusesAnExponentHasEveryValueWrittenPlain() {
        assertEquals("text 1000000000000000000000", written(NO_EXPONENT, 1e21));
        assertEquals("text 0.0000001", written(NO_EXPONENT, 1e-7));
        assertEquals("text 1000", written(NO_EXPONENT, new BigDecimal("1E+3")));
        assertEquals(0, NO_EXPONENT.parseBigDecimal("1000").scale());
        assertEquals("constraint MAX_LENGTH 128", written(NO_EXPONENT, 1e300));
        assertEquals("constraint MAX_LENGTH 128", written(NO_EXPONENT, Double.MIN_VALUE));
        assertEquals("constraint MAX_LENGTH 128", written(NO_EXPONENT, new BigDecimal("1E+1000")));
    }

    @Test
    void aSpecialValueIsWrittenWhereTheGrammarAllowsOneAndRefusedAsItsTextIsWhereItDoesNot() {
        assertEquals("text .nan", written(SPECIALS, Double.NaN));
        assertEquals("text .inf", written(SPECIALS, Double.POSITIVE_INFINITY));
        assertEquals("text -.inf", written(SPECIALS, Float.NEGATIVE_INFINITY));
        assertEquals("syntax CHARACTER 0", written(JSON, Double.NaN));
        assertEquals("syntax CHARACTER 1", written(JSON, Double.NEGATIVE_INFINITY));
        NumberParser bounded = NumberParser.builder(SPECIALS.grammar()).max(BigDecimal.TEN).build();
        assertEquals("constraint MAX -1", written(bounded, Double.NaN));
        assertEquals("constraint MAX -1", written(bounded, Double.POSITIVE_INFINITY));
        assertEquals("text -.inf", written(bounded, Double.NEGATIVE_INFINITY));
    }

    @Test
    void eachBoundRefusesAWriteAsItRefusesTheTextARead() {
        NumberParser digits = NumberParser.builder(NumberGrammar.builder().maxIntegerDigits(3)
                .maxFractionDigits(3).build()).build();
        assertEquals("text 999", written(digits, 999L));
        assertEquals("syntax CHARACTER 3", written(digits, 1234L));
        assertEquals("syntax CHARACTER 4", written(digits, -1234L));
        assertEquals("syntax CHARACTER 5", written(digits, 0.1234));
        assertEquals("syntax CHARACTER 5", written(digits, new BigDecimal("1.2340")));
        assertEquals("syntax CHARACTER 3", written(digits, new BigInteger("1000")));
        NumberParser lengths = NumberParser.builder(NumberGrammar.builder().minLength(3).maxLength(4).build()).build();
        assertEquals("constraint MIN_LENGTH 3", written(lengths, 7L));
        assertEquals("constraint MAX_LENGTH 4", written(lengths, 12345L));
        assertEquals("text -123", written(lengths, -123L));
        NumberParser bounds = NumberParser.builder(NumberGrammar.JSON).min(BigDecimal.ZERO)
                .exclusiveMax(new BigDecimal("0.1")).multipleOf(new BigDecimal("0.01")).build();
        assertEquals("constraint MIN -1", written(bounds, -1L));
        assertEquals("constraint EXCLUSIVE_MAX -1", written(bounds, 0.1));
        assertEquals("constraint MULTIPLE_OF -1", written(bounds, 0.015));
        assertEquals("text 0.09", written(bounds, 0.09));
        assertEquals("constraint EXCLUSIVE_MAX -1", written(bounds, new BigInteger("100")));
        assertEquals("limit EXPONENT 6144 -1", written(JSON, new BigDecimal("1E+6145")));
        assertEquals("limit EXPONENT -6176 -1", written(JSON, new BigDecimal("1E-6177")));
    }

    @Test
    void aValueIsJudgedByTheTextWrittenAndNotByItsBinaryValue() {
        NumberParser max = NumberParser.builder(NumberGrammar.JSON).max(new BigDecimal("0.1")).build();
        assertTrue(new BigDecimal(0.1).compareTo(new BigDecimal("0.1")) > 0);
        assertEquals("text 0.1", written(max, 0.1));
        assertEquals("text 0.1", written(max, 0.1f));
        assertEquals("constraint MAX -1", written(max, Math.nextUp(0.1)));
        NumberParser step = NumberParser.builder(NumberGrammar.JSON).multipleOf(new BigDecimal("0.1")).build();
        assertEquals("text 0.3", written(step, 0.3));
        assertEquals("constraint MULTIPLE_OF -1", written(step, 0.1 + 0.2));
    }

    @Test
    void nothingIsRoundedToFitABound() {
        NumberParser places = NumberParser.builder(NumberGrammar.builder().maxFractionDigits(3).build()).build();
        assertEquals("syntax CHARACTER 5", written(places, new BigDecimal("1.23456789")));
        assertEquals("syntax CHARACTER 5", written(places, 1.23456789));
        assertEquals("text 1.235", written(places, new BigDecimal("1.235")));
        NumberParser integers = NumberParser.builder(NumberGrammar.JSON).multipleOf(BigDecimal.ONE).build();
        assertEquals("constraint MULTIPLE_OF -1", written(integers, new BigDecimal("2.5")));
        assertEquals("text 2.0", written(integers, new BigDecimal("2.0")));
    }

    @Test
    void aValueOfMoreDigitsThanTheBoundIsRefusedBeforeItsTextIsMade() {
        BigInteger vast = BigInteger.TEN.pow(1_000_000);
        long started = System.nanoTime();
        assertEquals("constraint MAX_LENGTH 128", written(JSON, vast));
        assertEquals("constraint MAX_LENGTH 128", written(JSON, new BigDecimal(vast)));
        assertTrue(System.nanoTime() - started < 1_000_000_000L, "no million digits written out");
        assertEquals("constraint MAX_LENGTH 128", written(JSON, BigInteger.TEN.pow(128)));
        assertEquals("text 1" + "0".repeat(127), written(JSON, BigInteger.TEN.pow(127)));
    }

    @Test
    void aRefusedWriteHoldsNothingOfTheValue() {
        NumberParser bounded = NumberParser.builder(NumberGrammar.builder().maxFractionDigits(2).build())
                .max(BigDecimal.TEN).build();
        for (Object value : List.of(987654321L, 31415.9265, new BigDecimal("27182.818"), new BigInteger("4242424242"),
                271.82f)) {
            NumberParserException e = assertThrows(NumberParserException.class, () -> {
                StringBuilder sink = new StringBuilder();
                switch (value) {
                    case Long l -> bounded.write(sink, (long) l);
                    case Double d -> bounded.write(sink, (double) d);
                    case Float f -> bounded.write(sink, (float) f);
                    case BigInteger i -> bounded.write(sink, i);
                    case BigDecimal d -> bounded.write(sink, d);
                    default -> throw new AssertionError(value);
                }
            });
            String digits = value.toString().replace("-", "").replace(".", "");
            for (int i = 0; i + 3 <= digits.length(); i++) {
                assertFalse(e.getMessage().contains(digits.substring(i, i + 3)), e.getMessage());
            }
            assertEquals(null, e.getCause());
        }
    }

    @Test
    void aWriteAppendsToWhatTheSinkHolds() {
        StringBuilder sink = new StringBuilder("[");
        JSON.write(sink, 1L);
        sink.append(',');
        JSON.write(sink, 2.5);
        sink.append(',');
        JSON.write(sink, new BigDecimal("3.50"));
        assertEquals("[1,2.5,3.50", sink.toString());
        assertThrows(NullPointerException.class, () -> JSON.write(null, 1L));
        assertThrows(NullPointerException.class, () -> JSON.write(sink, (BigDecimal) null));
    }

    @Test
    void theParserWritesEachTypeItReadsAndNoHexFloat() {
        Set<String> writes = Arrays.stream(NumberParser.class.getDeclaredMethods())
                .filter(m -> Modifier.isPublic(m.getModifiers()) && m.getName().startsWith("write"))
                .map(m -> m.getReturnType().getSimpleName() + " " + m.getName() + Arrays.stream(m.getParameterTypes())
                        .map(Class::getSimpleName).collect(Collectors.joining(", ", "(", ")")))
                .collect(Collectors.toSet());
        assertEquals(Set.of("void write(StringBuilder, long)", "void write(StringBuilder, double)",
                "void write(StringBuilder, float)", "void write(StringBuilder, BigInteger)",
                "void write(StringBuilder, BigDecimal)"), writes);
        for (Method m : NumberParser.class.getDeclaredMethods()) {
            if (m.getName().equals("write")) {
                assertEquals(List.of(), Arrays.stream(m.getExceptionTypes()).toList());
            }
        }
    }

    @Test
    void theWriterOfPlacesIsUnchanged() {
        DecimalWriter rfc9651 = DecimalWriter.builder().maxFractionDigits(3).minFractionDigits(1)
                .rounding(DecimalRounding.HALF_EVEN).maxIntegerDigits(12).build();
        assertEquals("2.0", rfc9651.write(new BigDecimal("2.0005")));
        assertEquals("constraint MAX_INTEGER_DIGITS 12", refusal(assertThrows(NumberConstraintException.class,
                () -> rfc9651.write(new BigDecimal("1E+12")))));
        assertEquals(Constraint.MAX_INTEGER_DIGITS, Constraint.valueOf("MAX_INTEGER_DIGITS"));
    }
}
