package io.ltr8.number;

import static io.ltr8.number.FormatWriteTest.READ;
import static io.ltr8.number.FormatWriteTest.WRITE;
import static io.ltr8.number.FormatWriteTest.refusal;
import static io.ltr8.number.FormatWriteTest.surface;
import static io.ltr8.number.RationalComplexFormatTest.complexText;
import static io.ltr8.number.RationalComplexFormatTest.complexes;
import static io.ltr8.number.RationalComplexFormatTest.formats;
import static io.ltr8.number.RationalComplexFormatTest.rationalText;
import static io.ltr8.number.RationalComplexFormatTest.rationals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.ComplexFormat.Component;
import io.ltr8.number.RationalComplexFormatTest.Format;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * A value function given at the read, {@link RationalValue} and {@link ComplexValue}, and the write by parts beside
 * it: over the formats and values {@link RationalComplexFormatTest} holds, a read with a caller's value is handed the
 * parts the read of the library's type holds, by the {@code long} method exactly where both fit, and refuses what it
 * refuses; and a write by parts answers what the write of the library's type answers.
 */
class FormatValueTest {

    /** Which of its methods a read called, and the parts it was handed. */
    private static final RationalValue<String> FRACTION = new RationalValue<>() {
        @Override
        public String of(BigInteger numerator, BigInteger denominator) {
            return "big " + numerator + "/" + denominator;
        }

        @Override
        public String of(long numerator, long denominator) {
            return "long " + numerator + "/" + denominator;
        }
    };

    private static final ComplexValue<String> PARTS = new ComplexValue<>() {
        @Override
        public String of(BigDecimal real, BigDecimal imaginary) {
            return "big " + part(real) + " " + part(imaginary);
        }

        @Override
        public String of(long real, long imaginary) {
            return "long " + real + " " + imaginary;
        }
    };

    /** A part by its digits and its scale, which {@code equals} judges and {@code toString} does not show alone. */
    private static String part(BigDecimal part) {
        return part.unscaledValue() + "e" + -part.scale();
    }

    private static boolean fits(BigInteger value) {
        return value.bitLength() < Long.SIZE;
    }

    /** The answer of {@code read}, or its refusal. */
    private static String answer(Supplier<String> read) {
        try {
            return read.get();
        } catch (NumberParserException e) {
            return refusal(e);
        }
    }

    /** What the read of the library's type gives, as the value function would be handed it. */
    private static String expected(Format of, String text, int begin, int end) {
        return answer(() -> switch (of.format()) {
            case RationalFormat r -> {
                Rational value = r.readRational(text, begin, end);
                assertEquals(independently(text.substring(begin, end)), List.of(value.numerator(),
                        value.denominator()), text);
                yield (fits(value.numerator()) && fits(value.denominator()) ? "long " : "big ") + value.numerator()
                        + "/" + value.denominator();
            }
            case ComplexFormat c -> {
                Complex value = c.readComplex(text, begin, end);
                if (of.name().startsWith("INTEGER")) {
                    assertEquals(independently(text.substring(begin, end)), List.of(value.real().toBigIntegerExact(),
                            value.imaginary().toBigIntegerExact()), text);
                }
                boolean longs = of.name().startsWith("INTEGER") && fits(value.real().unscaledValue())
                        && fits(value.imaginary().unscaledValue());
                yield longs ? "long " + value.real().longValueExact() + " " + value.imaginary().longValueExact()
                        : "big " + part(value.real()) + " " + part(value.imaginary());
            }
            default -> throw new AssertionError(of);
        });
    }

    /**
     * The two integers of a fraction's text, or of a complex number's of integer parts, read apart from the library:
     * the separators and a leading plus dropped, and split at the slash or at the sign between the parts.
     */
    private static List<BigInteger> independently(String text) {
        String t = text.replace("_", "");
        t = t.startsWith("+") ? t.substring(1) : t;
        if (t.contains("/")) {
            return List.of(new BigInteger(t.substring(0, t.indexOf('/'))),
                    new BigInteger(t.substring(t.indexOf('/') + 1)));
        }
        t = t.substring(0, t.length() - 1);
        int between = Math.max(t.lastIndexOf('+'), t.lastIndexOf('-'));
        return between <= 0 ? List.of(BigInteger.ZERO, new BigInteger(t))
                : List.of(new BigInteger(t.substring(0, between)), new BigInteger(t.substring(between).replace("+", "")));
    }

    private static List<String> rationalTexts() {
        List<String> texts = new ArrayList<>();
        for (Rational value : rationals()) {
            texts.add(rationalText(value));
        }
        texts.addAll(List.of("9223372036854775807/9223372036854775807", "-9223372036854775808/1",
                "9223372036854775808/1", "1/9223372036854775808", "-9223372036854775809/3", "+1_000/0_7", "007/010",
                "1/0", "1/00", "-1/-1", "1//2", "", "/", "1/", "+", "0.5/1"));
        return texts;
    }

    private static List<String> complexTexts(boolean plain) {
        List<String> texts = new ArrayList<>();
        for (Complex value : complexes()) {
            texts.add(complexText(value, plain));
        }
        texts.addAll(List.of("9223372036854775807-9223372036854775808i", "-9223372036854775808+0i",
                "9223372036854775808+0i", "0-9223372036854775809i", "-4i", "+4i", "1_000+0_2i", "007-1i", "1.5+2i",
                "3+2.0i", "1e3+1i", ".5+1i", "3+4", "3 +4i", "i", "+i", "3+4j"));
        return texts;
    }

    @Test
    void aReadWithAValueIsHandedThePartsTheReadOfItsTypeHolds() {
        for (Format format : formats()) {
            boolean rational = format.format() instanceof RationalFormat;
            for (String text : rational ? rationalTexts() : complexTexts(format.plain())) {
                String expected = expected(format, text, 0, text.length());
                String what = format.name() + ": " + text;
                String bracketed = "[" + text + "]";
                int end = text.length() + 1;
                String ranged = expected(format, bracketed, 1, end);
                switch (format.format()) {
                    case RationalFormat r -> {
                        assertEquals(expected, answer(() -> r.readValue(text, FRACTION)), what);
                        assertEquals(ranged, answer(() -> r.readValue(bracketed, 1, end, FRACTION)), what);
                    }
                    case ComplexFormat c -> {
                        assertEquals(expected, answer(() -> c.readValue(text, PARTS)), what);
                        assertEquals(ranged, answer(() -> c.readValue(bracketed, 1, end, PARTS)), what);
                    }
                    default -> throw new AssertionError(format);
                }
            }
        }
    }

    @Test
    void aValueIsCalledOnceForATextAdmittedAndNeverForOneRefused() {
        RationalFormat bounded = RationalFormat.builder().min(new Rational(BigInteger.ZERO, BigInteger.ONE))
                .multipleOf(new Rational(BigInteger.ONE, BigInteger.TWO)).readRefusal(READ).build();
        int[] calls = {0};
        RationalValue<Object> counted = (numerator, denominator) -> ++calls[0];
        for (String text : List.of("-1/2", "1/3", "1/0", "x", "")) {
            String bracketed = "[" + text + "]";
            assertEquals(assertThrows(FormatWriteTest.Refused.class, () -> bounded.readRational(text)).getMessage(),
                    assertThrows(FormatWriteTest.Refused.class, () -> bounded.readValue(text, counted)).getMessage());
            assertEquals(assertThrows(FormatWriteTest.Refused.class, () -> bounded.readRational(bracketed, 1,
                    text.length() + 1)).getMessage(), assertThrows(FormatWriteTest.Refused.class,
                    () -> bounded.readValue(bracketed, 1, text.length() + 1, counted)).getMessage());
        }
        assertEquals(0, calls[0]);
        assertEquals(1, bounded.readValue("3/2", counted));
        assertEquals(2, bounded.readValue("[30000000000000000000/2]", 1, 23, counted));
        ComplexFormat integers = ComplexFormat.builder().component(Component.INTEGER).readRefusal(READ).build();
        ComplexValue<Object> never = (real, imaginary) -> {
            throw new AssertionError("called");
        };
        for (String text : List.of("1.5+2i", "3+4", "1e2i", "99999999999999999999.5+1i")) {
            assertEquals(assertThrows(FormatWriteTest.Refused.class, () -> integers.readComplex(text)).getMessage(),
                    assertThrows(FormatWriteTest.Refused.class, () -> integers.readValue(text, never)).getMessage());
        }
        assertThrows(NullPointerException.class, () -> RationalFormat.builder().build().readValue("1/2", null));
        assertThrows(NullPointerException.class, () -> ComplexFormat.builder().build().readValue("1+2i", null));
    }

    /**
     * A value function that answers null is refused by both reads of both formats, whole and of a range, of parts a
     * {@code long} holds and of parts it does not; a text refused is still an empty try read, the function not called.
     */
    @Test
    void aValueFunctionThatAnswersNullMakesEveryReadThrow() {
        RationalValue<Object> nullFraction = (n, d) -> null;
        ComplexValue<Object> nullComplex = (r, i) -> null;
        ComplexFormat integers = ComplexFormat.builder().component(Component.INTEGER).build();
        List<Supplier<Object>> reads = new ArrayList<>();
        for (String text : List.of("1/2", "30000000000000000000/7")) {
            reads.add(() -> RationalFormat.STANDARD.readValue(text, nullFraction));
            reads.add(() -> RationalFormat.STANDARD.readValue("[" + text + "]", 1, text.length() + 1, nullFraction));
            reads.add(() -> RationalFormat.STANDARD.tryReadValue(text, nullFraction));
            reads.add(() -> RationalFormat.STANDARD.tryReadValue("[" + text + "]", 1, text.length() + 1,
                    nullFraction));
        }
        for (ComplexFormat format : List.of(ComplexFormat.STANDARD, integers)) {
            for (String text : List.of("1+2i", "3", "99999999999999999999+1i")) {
                reads.add(() -> format.readValue(text, nullComplex));
                reads.add(() -> format.readValue("[" + text + "]", 1, text.length() + 1, nullComplex));
                reads.add(() -> format.tryReadValue(text, nullComplex));
                reads.add(() -> format.tryReadValue("[" + text + "]", 1, text.length() + 1, nullComplex));
            }
        }
        for (Supplier<Object> read : reads) {
            assertEquals("the value function answered null",
                    assertThrows(NullPointerException.class, read::get).getMessage());
        }
        RationalValue<Object> neverFraction = (n, d) -> {
            throw new AssertionError("called");
        };
        ComplexValue<Object> neverComplex = (r, i) -> {
            throw new AssertionError("called");
        };
        assertEquals(Optional.empty(), RationalFormat.STANDARD.tryReadValue("1/0", neverFraction));
        assertEquals(Optional.empty(), RationalFormat.STANDARD.tryReadValue("x1/2", 0, 4, neverFraction));
        assertEquals(Optional.empty(), ComplexFormat.STANDARD.tryReadValue("1+2", neverComplex));
        assertEquals(Optional.empty(), integers.tryReadValue("1.5+2i", neverComplex));
        assertEquals(Optional.of("1/2"), RationalFormat.STANDARD.tryReadValue("1/2", (n, d) -> n + "/" + d));
        assertEquals(Optional.of("3+0"), ComplexFormat.STANDARD.tryReadValue("3", (r, i) -> r + "+" + i));
    }

    /** The text a write appends, or its refusal; a refused write leaves the sink as it was. */
    private static String written(Consumer<StringBuilder> write) {
        StringBuilder sink = new StringBuilder("~");
        try {
            write.accept(sink);
            return "text " + sink.substring(1);
        } catch (NumberParserException e) {
            assertEquals("~", sink.toString(), "a refused write leaves the sink as it was");
            return refusal(e);
        }
    }

    @Test
    void aWriteByPartsAnswersWhatTheWriteOfItsTypeAnswers() {
        List<long[]> longs = List.of(new long[] {0, 1}, new long[] {-2, 3}, new long[] {Long.MAX_VALUE, 1},
                new long[] {Long.MIN_VALUE, Long.MAX_VALUE}, new long[] {123456, -7}, new long[] {0, Long.MIN_VALUE},
                new long[] {-1, 0}, new long[] {99999, 9}, new long[] {1, -1}, new long[] {-9999, -9});
        for (Format format : formats()) {
            switch (format.format()) {
                case RationalFormat r -> {
                    for (Rational value : rationals()) {
                        BigInteger n = value.numerator();
                        BigInteger d = value.denominator();
                        String expected = written(sink -> r.write(sink, value));
                        assertEquals(expected, written(sink -> r.write(sink, n, d)), format.name() + ": " + value);
                        if (fits(n) && fits(d)) {
                            assertEquals(expected, written(sink -> r.write(sink, n.longValue(), d.longValue())),
                                    format.name() + ": " + value);
                        }
                    }
                }
                case ComplexFormat c -> {
                    for (Complex value : complexes()) {
                        assertEquals(written(sink -> c.write(sink, value)),
                                written(sink -> c.write(sink, value.real(), value.imaginary())),
                                format.name() + ": " + value);
                    }
                    for (long[] pair : longs) {
                        String expected = written(sink -> c.write(sink, BigDecimal.valueOf(pair[0]),
                                BigDecimal.valueOf(pair[1])));
                        assertEquals(expected, written(sink -> c.write(sink, pair[0], pair[1])),
                                format.name() + ": " + pair[0] + " " + pair[1]);
                        if (expected.startsWith("text ")) {
                            assertEquals(new Complex(BigDecimal.valueOf(pair[0]), BigDecimal.valueOf(pair[1])),
                                    c.readComplex(expected.substring(5)), format.name());
                        }
                    }
                }
                default -> throw new AssertionError(format);
            }
        }
    }

    @Test
    void aDenominatorOfZeroOrLessIsRefusedAsTheReadRefusesItsText() {
        long[][] pairs = {{3, 0}, {3, -4}, {-3, 0}, {0, -1}, {Long.MIN_VALUE, -1}, {1234567, 0}, {1, Long.MIN_VALUE}};
        for (Format format : formats()) {
            if (format.format() instanceof RationalFormat r) {
                for (long[] pair : pairs) {
                    String text = pair[0] + "/" + pair[1];
                    String read = answer(() -> String.valueOf(r.readRational(text)));
                    assertTrue(read.startsWith("syntax") || read.startsWith("constraint"),
                            format.name() + ": " + text + " " + read);
                    assertEquals(read, written(sink -> r.write(sink, pair[0], pair[1])), format.name() + ": " + text);
                    BigInteger wide = BigInteger.TEN.pow(30);
                    String wideText = wide + "/" + pair[1];
                    assertEquals(answer(() -> String.valueOf(r.readRational(wideText))),
                            written(sink -> r.write(sink, wide, BigInteger.valueOf(pair[1]))), format.name());
                }
            }
        }
        RationalFormat callers = RationalFormat.builder().writeRefusal(WRITE).build();
        assertEquals("write syntax CHARACTER 2", assertThrows(FormatWriteTest.Refused.class,
                () -> callers.write(new StringBuilder(), 3, 0)).getMessage());
        assertThrows(NullPointerException.class, () -> callers.write(new StringBuilder(), null, BigInteger.ONE));
        assertThrows(NullPointerException.class, () -> callers.write(null, 1, 2));
        assertThrows(NullPointerException.class, () -> ComplexFormat.builder().build().write(new StringBuilder(),
                BigDecimal.ONE, null));
        assertThrows(NullPointerException.class, () -> ComplexFormat.builder().build().write(null, 1, 2));
    }

    @Test
    void aCallersTypeIsReadAndWrittenBackTheSame() {
        record Money(long units, long cents) {
        }
        ComplexFormat integers = ComplexFormat.builder().component(Component.INTEGER).build();
        ComplexValue<Money> money = new ComplexValue<>() {
            @Override
            public Money of(BigDecimal real, BigDecimal imaginary) {
                return of(real.longValueExact(), imaginary.longValueExact());
            }

            @Override
            public Money of(long real, long imaginary) {
                return new Money(real, imaginary);
            }
        };
        Function<Money, String> write = m -> {
            StringBuilder sink = new StringBuilder();
            integers.write(sink, m.units(), m.cents());
            return sink.toString();
        };
        for (String text : List.of("3-4i", "0+0i", "-9223372036854775808+9223372036854775807i", "-1-1i")) {
            assertEquals(text, write.apply(integers.readValue(text, money)));
        }
        assertEquals(new Money(0, -4), integers.readValue("-4i", money));
        assertThrows(ArithmeticException.class, () -> integers.readValue("9223372036854775808+0i", money),
                "a part past a long is the caller's to refuse");
        record Fraction(long numerator, long denominator) {
        }
        RationalFormat rationals = RationalFormat.builder().allowPlusSign(true).build();
        for (String text : List.of("+2/4", "-9223372036854775808/9223372036854775807", "0/1")) {
            Fraction fraction = rationals.readValue(text, (n, d) -> new Fraction(n.longValueExact(),
                    d.longValueExact()));
            StringBuilder sink = new StringBuilder();
            rationals.write(sink, fraction.numerator(), fraction.denominator());
            assertEquals(text.replace("+", ""), sink.toString());
        }
    }

    @Test
    void eachValueIsAFunctionOfThePartsWithALongMethodByDefault() {
        assertEquals(Set.of("Object of(BigInteger, BigInteger)", "Object of(long, long)",
                "RationalValue rational()"), surface(RationalValue.class));
        assertEquals(Set.of("Object of(BigDecimal, BigDecimal)", "Object of(long, long)", "ComplexValue complex()"),
                surface(ComplexValue.class));
        for (Class<?> type : List.of(RationalValue.class, ComplexValue.class)) {
            assertTrue(type.isAnnotationPresent(FunctionalInterface.class));
            for (Method m : type.getDeclaredMethods()) {
                boolean longs = m.getParameterCount() > 0 && m.getParameterTypes()[0] == long.class;
                assertEquals(m.getName().equals("of") && longs, m.isDefault(), m.toString());
            }
        }
        RationalValue<String> text = (n, d) -> n + "/" + d;
        assertEquals("-3/4", text.of(-3L, 4L));
        assertEquals(new Rational(BigInteger.ONE, BigInteger.TWO), RationalValue.rational().of(1, 2));
        ComplexValue<String> parts = (real, imaginary) -> part(real) + " " + part(imaginary);
        assertEquals("-3e0 4e0", parts.of(-3L, 4L));
        assertEquals(new Complex(BigDecimal.ONE, BigDecimal.TWO), ComplexValue.complex().of(1, 2));
        assertEquals(RationalFormat.builder().build().readRational("6/8"),
                RationalFormat.builder().build().readValue("6/8", RationalValue.rational()));
    }
}
