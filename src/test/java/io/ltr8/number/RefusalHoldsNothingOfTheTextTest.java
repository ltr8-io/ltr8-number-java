package io.ltr8.number;

import static io.ltr8.number.TestGrammars.ALL_ON;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.CharBuffer;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * A refusal holds nothing of the text, nor of a value made from it, and is safe to log. By every read, whole and
 * ranged, syntax, length, constraint and limit, no message and no accessor holds three characters in a row of the
 * refused text, and there is no cause and no suppressed exception. The refused texts are chosen to share no three
 * characters with the library's own wording or with the options' values, which a message may state.
 */
class RefusalHoldsNothingOfTheTextTest {

    /** A read of {@code [begin, end)} of {@code text} by a parser built with {@code refusal}, or by a grammar. */
    @FunctionalInterface
    private interface Read {
        Object read(CharSequence text, int begin, int end, NumberRefusal<Object> refusal);
    }

    /** A refused text and the reads that refuse it, whole and ranged. */
    private record Case(String text, Executable whole, Read ranged) {
    }

    private static final NumberParser PARSER = NumberParser.builder(ALL_ON).refuseOverflow(true).build();
    private static final NumberParser JSON = NumberParser.builder(NumberGrammar.JSON).allowIntegralDecimals(true).build();
    private static final NumberGrammar LEAST = NumberGrammar.builder().minLength(20).build();
    private static final FloatFormat REFUSING = FloatFormat.builder().refuseSubnormal(true).refuseNegativeZero(true)
            .build();

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T> NumberRefusal<T> as(NumberRefusal<Object> refusal) {
        return (NumberRefusal) refusal;
    }

    private static NumberParser.Builder bound(NumberParser parser) {
        return Parsers.builderOf(parser);
    }

    private static List<Case> cases() {
        NumberParser least = NumberParser.builder(LEAST).build();
        NumberParser bounded = NumberParser.builder(NumberGrammar.JSON).min(new BigDecimal("100"))
                .max(new BigDecimal("1000")).build();
        NumberParser exclusive = NumberParser.builder(NumberGrammar.JSON).exclusiveMin(new BigDecimal("100"))
                .exclusiveMax(new BigDecimal("1000")).build();
        NumberParser even = NumberParser.builder(NumberGrammar.JSON).multipleOf(new BigDecimal("2")).build();
        NumberParser sized = NumberParser.builder(NumberGrammar.JSON).size(IntegerSize.unsigned(8)).build();
        return List.of(
                new Case("7654x", () -> ALL_ON.parse("7654x"), (t, b, e, r) -> ALL_ON.parse(t, b, e)),
                new Case("7654e", () -> ALL_ON.parse("7654e"), (t, b, e, r) -> ALL_ON.parse(t, b, e)),
                new Case("77/x", () -> ALL_ON.parseRational("77/x"), (t, b, e, r) -> ALL_ON.parseRational(t, b, e)),
                new Case("77+7q", () -> ALL_ON.parseComplex("77+7q"), (t, b, e, r) -> ALL_ON.parseComplex(t, b, e)),
                new Case("76.54", () -> PARSER.parseLong("76.54"),
                        (t, b, e, r) -> bound(PARSER).longRefusal(as(r)).build().parseLong(t, b, e)),
                new Case(".inf", () -> PARSER.parseBigInteger(".inf"),
                        (t, b, e, r) -> bound(PARSER).bigIntegerRefusal(as(r)).build().parseBigInteger(t, b, e)),
                new Case("-.inf", () -> PARSER.parseBigDecimal("-.inf"),
                        (t, b, e, r) -> bound(PARSER).bigDecimalRefusal(as(r)).build().parseBigDecimal(t, b, e)),
                new Case(".nan", () -> JSON.parseDouble(".nan"),
                        (t, b, e, r) -> bound(JSON).doubleRefusal(as(r)).build().parseDouble(t, b, e)),
                new Case("-.infinity", () -> NumberGrammar.JSON.parse("-.infinity"),
                        (t, b, e, r) -> NumberGrammar.JSON.parse(t, b, e)),
                new Case("99999999999999999999", () -> PARSER.parseLong("99999999999999999999"),
                        (t, b, e, r) -> bound(PARSER).longRefusal(as(r)).build().parseLong(t, b, e)),
                new Case("9e999", () -> PARSER.parseDouble("9e999"),
                        (t, b, e, r) -> bound(PARSER).doubleRefusal(as(r)).build().parseDouble(t, b, e)),
                new Case("9e99", () -> PARSER.parseBinary32("9e99"),
                        (t, b, e, r) -> bound(PARSER).floatRefusal(as(r)).build().parseBinary32(t, b, e)),
                new Case("0x1p9999", () -> PARSER.parseHexFloat("0x1p9999"),
                        (t, b, e, r) -> bound(PARSER).doubleRefusal(as(r)).build().parseHexFloat(t, b, e)),
                new Case("0x1p999", () -> PARSER.parseHexFloat32("0x1p999"),
                        (t, b, e, r) -> bound(PARSER).floatRefusal(as(r)).build().parseHexFloat32(t, b, e)),
                new Case("7654", () -> LEAST.parse("7654"), (t, b, e, r) -> LEAST.parse(t, b, e)),
                new Case("7654", () -> least.parseLong("7654"),
                        (t, b, e, r) -> bound(least).longRefusal(as(r)).build().parseLong(t, b, e)),
                new Case("7".repeat(200), () -> JSON.parseDouble("7".repeat(200)),
                        (t, b, e, r) -> bound(JSON).doubleRefusal(as(r)).build().parseDouble(t, b, e)),
                new Case("7e999", () -> JSON.parseBigInteger("7e999"),
                        (t, b, e, r) -> bound(JSON).bigIntegerRefusal(as(r)).build().parseBigInteger(t, b, e)),
                new Case("7e7777", () -> JSON.parseBigDecimal("7e7777"),
                        (t, b, e, r) -> bound(JSON).bigDecimalRefusal(as(r)).build().parseBigDecimal(t, b, e)),
                new Case("77", () -> bounded.parseLong("77"),
                        (t, b, e, r) -> bound(bounded).longRefusal(as(r)).build().parseLong(t, b, e)),
                new Case("7777", () -> bounded.parseDouble("7777"),
                        (t, b, e, r) -> bound(bounded).doubleRefusal(as(r)).build().parseDouble(t, b, e)),
                new Case("77.5", () -> exclusive.parseBigDecimal("77.5"),
                        (t, b, e, r) -> bound(exclusive).bigDecimalRefusal(as(r)).build().parseBigDecimal(t, b, e)),
                new Case("7777", () -> exclusive.parseBigInteger("7777"),
                        (t, b, e, r) -> bound(exclusive).bigIntegerRefusal(as(r)).build().parseBigInteger(t, b, e)),
                new Case("777", () -> even.parseBinary32("777"),
                        (t, b, e, r) -> bound(even).floatRefusal(as(r)).build().parseBinary32(t, b, e)),
                // A size, judged from a long's value and from the digits of one past an unsigned long.
                new Case("7777", () -> sized.parseLong("7777"),
                        (t, b, e, r) -> bound(sized).longRefusal(as(r)).build().parseLong(t, b, e)),
                new Case("777777777777777777777", () -> sized.parseUnsignedLong("777777777777777777777"),
                        (t, b, e, r) -> bound(sized).longRefusal(as(r)).build().parseUnsignedLong(t, b, e)),
                // The two constraints of a FloatFormat alone, which takes no NumberRefusal.
                new Case("7e-322", () -> REFUSING.readDouble("7e-322"), (t, b, e, r) -> REFUSING.readDouble(t, b, e)),
                new Case("-0e-7", () -> REFUSING.readFloat("-0e-7"), (t, b, e, r) -> REFUSING.readFloat(t, b, e)),
                // A binary64 format's float read of a value no float holds: the limit WIDTH.
                new Case("0.7", () -> REFUSING.readFloat("0.7"), (t, b, e, r) -> REFUSING.readFloat(t, b, e)));
    }

    @Test
    void noRefusalHoldsTheTextOrACause() {
        Set<Reason> reasons = EnumSet.noneOf(Reason.class);
        Set<Constraint> constraints = EnumSet.noneOf(Constraint.class);
        Set<Limit> limits = EnumSet.noneOf(Limit.class);
        int refusals = 0;
        for (Case each : cases()) {
            String buffer = "«" + each.text() + "»";
            int end = 1 + each.text().length();
            NumberRefusal<Object> passedOn = NumberRefusal.of(NumberRefusal.throwing()::syntax,
                    NumberRefusal.throwing()::constraint, NumberRefusal.throwing()::limit);
            List<Executable> reads = List.of(each.whole(),
                    () -> each.ranged().read(each.text(), 0, each.text().length(), NumberRefusal.throwing()),
                    () -> each.ranged().read(buffer, 1, end, NumberRefusal.throwing()),
                    () -> each.ranged().read(new StringBuilder(buffer), 1, end, NumberRefusal.throwing()),
                    () -> each.ranged().read(CharBuffer.wrap(buffer), 1, end, passedOn));
            for (Executable read : reads) {
                NumberParserException thrown = assertThrows(NumberParserException.class, read, each::text);
                assertHoldsNothingOf(each.text(), thrown);
                switch (thrown) {
                    case NumberSyntaxException syntax -> reasons.add(syntax.reason());
                    case NumberConstraintException constraint -> constraints.add(constraint.constraint());
                    case NumberLimitException limit -> limits.add(limit.limit());
                }
                refusals++;
            }
        }
        assertEquals(EnumSet.allOf(Reason.class), reasons);
        // A writer's MAX_INTEGER_DIGITS is no read's: aWritersRefusalHoldsNothingOfTheValue has it.
        assertEquals(EnumSet.complementOf(EnumSet.of(Constraint.MAX_INTEGER_DIGITS)), constraints);
        assertEquals(EnumSet.allOf(Limit.class), limits);
        assertEquals(145, refusals);
    }

    /** A writer's refusal holds nothing of the value: its figure alone, and no cause. */
    @Test
    void aWritersRefusalHoldsNothingOfTheValue() {
        DecimalWriter writer = DecimalWriter.builder().maxFractionDigits(3).maxIntegerDigits(12).build();
        for (String value : List.of("7777777777777.5", "-99999999999999.9996", "7e6144")) {
            NumberConstraintException thrown = assertThrows(NumberConstraintException.class,
                    () -> writer.write(new BigDecimal(value)), value);
            assertEquals(Constraint.MAX_INTEGER_DIGITS, thrown.constraint());
            assertEquals(12, thrown.bound());
            assertHoldsNothingOf(value, thrown);
            assertHoldsNothingOf(new BigDecimal(value).toPlainString(), thrown);
        }
        assertEquals("the value has more than maxIntegerDigits, 12, digits before its point once rounded",
                message(() -> writer.write(new BigDecimal("7777777777777.5"))));
    }

    /**
     * A format's write refusal is handed the value, and the library's own, the refusal a format writes with where it is
     * given none, holds nothing of it: by each shape of value, and by syntax, length, constraint and limit.
     */
    @Test
    void aFormatsWriteRefusalHoldsNothingOfTheValue() {
        IntegerFormat integers = IntegerFormat.builder().max(100).build();
        IntegerFormat digits = IntegerFormat.builder().maxIntegerDigits(2).build();
        DecimalFormat decimals = DecimalFormat.builder().max(BigDecimal.TEN).build();
        FloatFormat floats = FloatFormat.builder().max(10).build();
        FloatFormat binary32 = FloatFormat.builder().width(FloatFormat.Width.BINARY32).build();
        RationalFormat fractions = RationalFormat.builder().max(new Rational(BigInteger.ONE, BigInteger.ONE)).build();
        ComplexFormat shortest = ComplexFormat.builder().maxLength(4).build();
        ComplexFormat integral = ComplexFormat.builder().component(ComplexFormat.Component.INTEGER).build();
        BigInteger wide = new BigInteger("7777777777777777777777");
        StringBuilder sink = new StringBuilder();
        Map<String, Executable> writes = new LinkedHashMap<>();
        writes.put("7777", () -> integers.write(sink, (short) 7777));
        writes.put("77777", () -> integers.write(sink, 77777L));
        writes.put("-7777", () -> digits.write(sink, -7777));
        writes.put(wide.toString(), () -> integers.write(sink, wide));
        writes.put("7777.5", () -> decimals.write(sink, new BigDecimal("7777.5")));
        writes.put("7e7777", () -> decimals.write(sink, new BigDecimal("7e7777")));
        writes.put("7777.25", () -> floats.write(sink, 7777.25f));
        writes.put("7777/77", () -> fractions.write(sink, new Rational(BigInteger.valueOf(7777), BigInteger.valueOf(77))));
        writes.put("777/0", () -> fractions.write(sink, 777L, 0L));
        writes.put(wide + "/7", () -> fractions.write(sink, wide, BigInteger.valueOf(7)));
        writes.put("7777+77i", () -> shortest.write(sink, 7777L, 77L));
        writes.put("777.5+7i", () -> integral.write(sink, new BigDecimal("777.5"), BigDecimal.valueOf(7)));
        writes.put("7777 as text", () -> integers.write(sink, "7777"));
        Set<Class<?>> kinds = new HashSet<>();
        for (Map.Entry<String, Executable> each : writes.entrySet()) {
            NumberParserException thrown = assertThrows(NumberParserException.class, each.getValue(), each::getKey);
            assertHoldsNothingOf(each.getKey().replace(" as text", ""), thrown);
            kinds.add(thrown.getClass());
        }
        assertEquals(Set.of(NumberSyntaxException.class, NumberConstraintException.class, NumberLimitException.class),
                kinds);
        // A value the form cannot spell: its exception holds nothing of the value either.
        assertHoldsNothingOf("0.7", assertThrows(NumberTextException.class, () -> binary32.write(sink, 0.7)));
        assertHoldsNothingOf("0.1", assertThrows(NumberTextException.class,
                () -> FloatFormat.STANDARD.write(sink, new BigDecimal("0.1"))));
        assertEquals("", sink.toString());
    }

    @Test
    void aMessageStatesTheReasonTheIndexAndTheFigureAlone() {
        assertEquals("a character out of place at index 4", message(() -> ALL_ON.parse("7654x")));
        assertEquals("a character out of place at index 5", message(() -> ALL_ON.parse("«7654x»", 1, 6)));
        assertEquals("a special value at index 1 that is no number, which the grammar or a bound does not read",
                message(() -> NumberGrammar.JSON.parse("«.nan»", 1, 5)));
        assertEquals("an unbounded special value at index 0, which the grammar does not read",
                message(() -> JSON.parseLong("-.inf")));
        assertEquals("the text is shorter than minLength, 20 code points", message(() -> LEAST.parse("7654")));
        assertEquals("the integer has more digits than maxLength, 128, when written out",
                message(() -> JSON.parseBigInteger("7e999")));
        assertEquals("the value's exponent is past 6144, the end of decimal128's range, -6176 to 6144",
                message(() -> JSON.parseBigDecimal("7e7777")));
        assertEquals("a value at index 0 past -9223372036854775808, the end of the range a long holds",
                message(() -> JSON.parseLong("-77777777777777777777")));
        assertEquals("the value rounds to an infinity, which the read does not answer",
                message(() -> PARSER.parseDouble("9e999")));
        assertEquals("the value is less than min", message(() -> NumberParser.builder(NumberGrammar.JSON)
                .min(new BigDecimal("100")).build().parseLong("77")));
    }

    private static String message(Executable read) {
        return assertThrows(IllegalArgumentException.class, read).getMessage();
    }

    /** No three characters in a row of {@code refused} are in the message or in what an accessor returns. */
    private static void assertHoldsNothingOf(String refused, RuntimeException thrown) {
        assertNull(thrown.getCause(), thrown::toString);
        assertEquals(0, thrown.getSuppressed().length, thrown::toString);
        List<String> said = new ArrayList<>();
        said.add(thrown.getMessage());
        for (Method method : thrown.getClass().getDeclaredMethods()) {
            if (!Modifier.isPublic(method.getModifiers()) || Modifier.isStatic(method.getModifiers())
                    || method.getParameterCount() != 0) {
                continue;
            }
            Object answer;
            try {
                answer = method.invoke(thrown);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(method.toString(), e);
            }
            // A boolean is a size's signedness, the option's: one bit, which spells no three characters of a text.
            if (answer instanceof String string) {
                said.add(string);
            } else if (!(answer instanceof Enum<?>) && !(answer instanceof Integer) && !(answer instanceof Long)
                    && !(answer instanceof Boolean)) {
                fail(method + " answers " + answer + ", which may be made from the input");
            }
        }
        for (String each : said) {
            for (int i = 0; i + 3 <= refused.length(); i++) {
                String piece = refused.substring(i, i + 3);
                assertFalse(each.contains(piece), () -> refused + ": " + each);
            }
        }
    }
}
