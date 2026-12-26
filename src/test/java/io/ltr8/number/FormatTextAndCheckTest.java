package io.ltr8.number;

import static io.ltr8.number.FormatWriteTest.READ;
import static io.ltr8.number.FormatWriteTest.WRITE;
import static io.ltr8.number.FormatWriteTest.refusal;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.ComplexFormat.Component;
import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * The read and the write of a {@code String}, the check and the try reads, on each of the five formats: over the
 * formats and values of {@link FormatWriteTest} and {@link RationalComplexFormatTest}, and texts of the spellings their
 * switches admit, each agrees with the throwing read of the format's widest type. A text admitted is answered as it was
 * given, and written as it is; a text refused is refused by {@code readString} and a write as that read refuses it,
 * and answered false and empty, with no refusal called.
 */
class FormatTextAndCheckTest {

    /** Spellings the formats' switches admit or refuse, beyond the texts the oracle writes. */
    private static final List<String> SPELLINGS = List.of("", "x", "+1", "-0", "0", "007", "1_000", "0x1F", "+0x1F",
            "-0b101", "0o17", "1.0", "1.5", "1e2", "1E+2", "-1.5e-3", ".5", "5.", "1.50", ".nan", ".inf", "-.inf",
            "+.inf", "0x1.8p3", "-0x1p-1074", "1e400", "1e-400", "1e6145", "1e-6177", "99999999999999999999",
            "-9223372036854775809", "9223372036854775807", "-9223372036854775808", "2147483648", "32768", "128",
            "-129", "255", "1000", "500", "2/4", "+2/4", "-1/3", "1/0", "007/010", "1_0/3", "3+4i", "-3-4i", "+3+4i",
            "4i", "-4i", "1.5+2i", "3+2.0i", "1e3+1i", ".5+1i", "3+4j", "3+4", "1_000+0_2i", "9223372036854775808+0i");

    /** The answer of {@code read}, or its refusal. */
    private static String answer(Supplier<String> read) {
        try {
            return read.get();
        } catch (NumberParserException e) {
            return refusal(e);
        }
    }

    private static String key(Object value) {
        return switch (value) {
            case BigDecimal d -> "decimal " + d.unscaledValue() + "e" + -d.scale();
            case Double d -> "double " + Long.toHexString(Double.doubleToRawLongBits(d));
            case Float f -> "float " + Integer.toHexString(Float.floatToRawIntBits(f));
            case Complex c -> "complex " + key(c.real()) + " " + key(c.imaginary());
            case Rational r -> "rational " + r.numerator() + "/" + r.denominator();
            default -> value.getClass().getSimpleName() + " " + value;
        };
    }

    /** What the throwing read of the format's widest type answers. */
    private static String widest(Object format, CharSequence text, int begin, int end) {
        return answer(() -> "value " + key(switch (format) {
            case IntegerFormat i -> i.readBigInteger(text, begin, end);
            case DecimalFormat d -> d.readBigDecimal(text, begin, end);
            case FloatFormat f -> f.readDouble(text, begin, end);
            case RationalFormat r -> r.readRational(text, begin, end);
            case ComplexFormat c -> c.readComplex(text, begin, end);
            default -> throw new AssertionError(format);
        }));
    }

    private static String present(Optional<?> value) {
        return value.map(v -> "value " + key(v)).orElse("empty");
    }

    /** What the try read of the format's widest type answers. */
    private static String tryWidest(Object format, CharSequence text, int begin, int end) {
        return switch (format) {
            case IntegerFormat i -> present(i.tryReadBigInteger(text, begin, end));
            case DecimalFormat d -> present(d.tryReadBigDecimal(text, begin, end));
            case FloatFormat f -> {
                OptionalDouble value = f.tryReadDouble(text, begin, end);
                yield value.isPresent() ? "value " + key(value.getAsDouble()) : "empty";
            }
            case RationalFormat r -> present(r.tryReadRational(text, begin, end));
            case ComplexFormat c -> present(c.tryReadComplex(text, begin, end));
            default -> throw new AssertionError(format);
        };
    }

    private static String readString(Object format, CharSequence text, int begin, int end) {
        return answer(() -> "string " + switch (format) {
            case IntegerFormat i -> i.readString(text, begin, end);
            case DecimalFormat d -> d.readString(text, begin, end);
            case FloatFormat f -> f.readString(text, begin, end);
            case RationalFormat r -> r.readString(text, begin, end);
            case ComplexFormat c -> c.readString(text, begin, end);
            default -> throw new AssertionError(format);
        });
    }

    private static boolean isValid(Object format, CharSequence text, int begin, int end) {
        return switch (format) {
            case IntegerFormat i -> i.isValid(text, begin, end);
            case DecimalFormat d -> d.isValid(text, begin, end);
            case FloatFormat f -> f.isValid(text, begin, end);
            case RationalFormat r -> r.isValid(text, begin, end);
            case ComplexFormat c -> c.isValid(text, begin, end);
            default -> throw new AssertionError(format);
        };
    }

    private static Optional<String> tryReadString(Object format, CharSequence text, int begin, int end) {
        return switch (format) {
            case IntegerFormat i -> i.tryReadString(text, begin, end);
            case DecimalFormat d -> d.tryReadString(text, begin, end);
            case FloatFormat f -> f.tryReadString(text, begin, end);
            case RationalFormat r -> r.tryReadString(text, begin, end);
            case ComplexFormat c -> c.tryReadString(text, begin, end);
            default -> throw new AssertionError(format);
        };
    }

    /** The text a write appends, or its refusal; a refused write leaves the sink as it was. */
    private static String written(Consumer<StringBuilder> write) {
        StringBuilder sink = new StringBuilder("~");
        try {
            write.accept(sink);
            return "string " + sink.substring(1);
        } catch (NumberParserException e) {
            assertEquals("~", sink.toString(), "a refused write leaves the sink as it was");
            return refusal(e);
        }
    }

    private static void writeString(Object format, StringBuilder sink, String text) {
        switch (format) {
            case IntegerFormat i -> i.write(sink, text);
            case DecimalFormat d -> d.write(sink, text);
            case FloatFormat f -> f.write(sink, text);
            case RationalFormat r -> r.write(sink, text);
            case ComplexFormat c -> c.write(sink, text);
            default -> throw new AssertionError(format);
        }
    }

    /** A read's refusal as a write gives it: a limit has no index there. */
    private static String asWritten(String refusal) {
        return refusal.startsWith("limit ") ? refusal.substring(0, refusal.lastIndexOf(' ')) + " -1" : refusal;
    }

    private static void assertAgrees(String name, Object format, String text) {
        String what = name + ": " + text;
        String bracketed = "[" + text + "]";
        int end = text.length() + 1;
        for (int[] range : new int[][] {{0, text.length()}, {1, end}}) {
            CharSequence of = range[0] == 0 ? text : bracketed;
            String read = widest(format, of, range[0], range[1]);
            boolean admitted = read.startsWith("value ");
            assertEquals(admitted ? "string " + text : read, readString(format, of, range[0], range[1]), what);
            assertEquals(admitted, isValid(format, of, range[0], range[1]), what);
            assertEquals(admitted ? read : "empty", tryWidest(format, of, range[0], range[1]), what);
            assertEquals(admitted ? Optional.of(text) : Optional.empty(), tryReadString(format, of, range[0],
                    range[1]), what);
        }
        String read = widest(format, text, 0, text.length());
        assertEquals(read.startsWith("value ") ? "string " + text : asWritten(read),
                written(sink -> writeString(format, sink, text)), what);
        if (read.startsWith("value ")) {
            assertSame(text, switch (format) {
                case IntegerFormat i -> i.readString(text);
                case DecimalFormat d -> d.readString(text);
                case FloatFormat f -> f.readString(text);
                case RationalFormat r -> r.readString(text);
                case ComplexFormat c -> c.readString(text);
                default -> throw new AssertionError(format);
            }, "a whole String is answered itself");
        }
        switch (format) {
            case IntegerFormat i -> {
                assertEquals(orEmpty(() -> "value " + i.readByte(text)), optional(i.tryReadByte(text)), what);
                assertEquals(orEmpty(() -> "value " + i.readShort(text)), optional(i.tryReadShort(text)), what);
                assertEquals(orEmpty(() -> "value " + i.readInt(text)), optional(i.tryReadInt(text)), what);
                assertEquals(orEmpty(() -> "value " + i.readLong(text)), optional(i.tryReadLong(text)), what);
            }
            case FloatFormat f -> {
                String expected = answer(() -> "value " + key((double) f.readFloat(text)));
                OptionalDouble value = f.tryReadFloat(text);
                assertEquals(expected.startsWith("value ") ? expected : "empty",
                        value.isPresent() ? "value " + key(value.getAsDouble()) : "empty", what);
            }
            default -> {
            }
        }
    }

    /** What {@code read} answers, and empty where it refuses. */
    private static String orEmpty(Supplier<String> read) {
        String answer = answer(read);
        return answer.startsWith("value ") ? answer : "empty";
    }

    private static String optional(Object value) {
        return switch (value) {
            case OptionalInt i -> i.isPresent() ? "value " + i.getAsInt() : "empty";
            case OptionalLong l -> l.isPresent() ? "value " + l.getAsLong() : "empty";
            default -> throw new AssertionError(value);
        };
    }

    @Test
    void eachFormatsStringReadCheckAndTryReadsAgreeWithItsRead() {
        List<Object> values = FormatWriteTest.values();
        for (FormatWriteTest.Format format : FormatWriteTest.formats()) {
            List<String> texts = new ArrayList<>(SPELLINGS);
            for (Object value : values) {
                if (format.takes(value)) {
                    texts.add(FormatWriteTest.expectedText(value, format.exponentRefused()));
                }
            }
            for (String text : texts) {
                assertAgrees(format.name(), format.format(), text);
                // A narrower integer's try read agrees with its read, whose refusal is otherwise not compared.
            }
        }
        for (RationalComplexFormatTest.Format format : RationalComplexFormatTest.formats()) {
            List<String> texts = new ArrayList<>(SPELLINGS);
            if (format.format() instanceof RationalFormat) {
                RationalComplexFormatTest.rationals().forEach(r -> texts.add(RationalComplexFormatTest.rationalText(r)));
            } else {
                RationalComplexFormatTest.complexes().forEach(c -> texts.add(RationalComplexFormatTest.complexText(c,
                        format.plain())));
            }
            for (String text : texts) {
                assertAgrees(format.name(), format.format(), text);
            }
        }
    }

    @Test
    void aStringIsReadAndWrittenAsGivenEvenInASpellingTheStandardRefuses() {
        IntegerFormat lenient = IntegerFormat.builder().allowPlusSign(true).allowRadixPrefixes(true)
                .allowSeparators(true).max(1_000).build();
        assertEquals("+0x1F", lenient.readString("+0x1F"));
        assertEquals("1_000", lenient.readString("[1_000]", 1, 6));
        StringBuilder sink = new StringBuilder();
        lenient.write(sink, "+0x1F");
        sink.append(',');
        lenient.write(sink, 31);
        assertEquals("+0x1F,31", sink.toString(), "a String is written as given, a value in the standard's spelling");
        assertEquals(Constraint.MAX, assertThrows(NumberConstraintException.class,
                () -> lenient.readString("0x401")).constraint(), "the bounds judge a text read as text");
        NumberSyntaxException refused = assertThrows(NumberSyntaxException.class,
                () -> IntegerFormat.builder().build().write(new StringBuilder(), "+0x1F"));
        assertEquals(Reason.CHARACTER, refused.reason());
        assertEquals(0, refused.index());
        FloatFormat floats = FloatFormat.builder().max(1.0).build();
        assertEquals("1.0000000000000000000000001", floats.readString("1.0000000000000000000000001"),
                "a float's bound is judged on the double the text rounds to");
        assertFalse(floats.isValid("1.0000000000000002"));
        assertEquals("1/2", RationalFormat.builder().multipleOf(new Rational(BigInteger.ONE, BigInteger.TWO)).build()
                .readString("1/2"));
        ComplexFormat integers = ComplexFormat.builder().component(Component.INTEGER).build();
        assertEquals(Reason.DECIMAL, assertThrows(NumberSyntaxException.class,
                () -> integers.readString("1.5+2i")).reason(), "the component judges a text read as text");
        assertThrows(NullPointerException.class, () -> lenient.write(null, "1"));
        assertThrows(NullPointerException.class, () -> lenient.write(new StringBuilder(), (String) null));
        assertThrows(NullPointerException.class, () -> lenient.readString(null));
        assertThrows(NullPointerException.class, () -> lenient.isValid(null));
    }

    @Test
    void aRefusedWriteOfAStringGoesThroughTheWriteRefusalWithTheReadsReasonAndIndex() {
        DecimalFormat decimals = DecimalFormat.builder().max(BigDecimal.TEN).readRefusal(READ).writeRefusal(WRITE)
                .build();
        assertEquals("write syntax CHARACTER 0", assertThrows(FormatWriteTest.Refused.class,
                () -> decimals.write(new StringBuilder(), "+1")).getMessage());
        assertEquals("write constraint MAX -1", assertThrows(FormatWriteTest.Refused.class,
                () -> decimals.write(new StringBuilder(), "11")).getMessage());
        assertEquals("write limit EXPONENT 6144", assertThrows(FormatWriteTest.Refused.class,
                () -> DecimalFormat.builder().writeRefusal(WRITE).build().write(new StringBuilder(), "1e6145"))
                .getMessage());
        assertEquals("read constraint MAX -1 of [1, 3)", assertThrows(FormatWriteTest.Refused.class,
                () -> decimals.readString("[11]", 1, 3)).getMessage());
        ComplexFormat complexes = ComplexFormat.builder().writeRefusal(WRITE).build();
        assertEquals("write syntax END 3", assertThrows(FormatWriteTest.Refused.class,
                () -> complexes.write(new StringBuilder(), "3+4")).getMessage());
        RationalFormat rationals = RationalFormat.builder().writeRefusal(WRITE).build();
        assertEquals("write syntax CHARACTER 2", assertThrows(FormatWriteTest.Refused.class,
                () -> rationals.write(new StringBuilder(), "1/0")).getMessage());
    }

    /** A refusal that counts each call and throws: the check and the try reads never call it. */
    private static final class Counting implements ReadRefusal {
        int calls;

        @Override
        public RuntimeException syntax(CharSequence text, int begin, int end, Reason reason, int index) {
            calls++;
            return new IllegalStateException("called");
        }

        @Override
        public RuntimeException constraint(CharSequence text, int begin, int end, Constraint constraint, int bound) {
            calls++;
            return new IllegalStateException("called");
        }

        @Override
        public RuntimeException limit(CharSequence text, int begin, int end, Limit limit, long bound, int index) {
            calls++;
            return new IllegalStateException("called");
        }
    }

    @Test
    void aCheckAndATryReadCallNoRefusal() {
        Counting counting = new Counting();
        IntegerFormat integers = IntegerFormat.builder().max(100).readRefusal(counting).build();
        DecimalFormat decimals = DecimalFormat.builder().max(BigDecimal.TEN).readRefusal(counting).build();
        FloatFormat floats = FloatFormat.builder().max(10).readRefusal(counting).build();
        RationalFormat rationals = RationalFormat.builder().max(new Rational(BigInteger.TEN, BigInteger.ONE))
                .readRefusal(counting).build();
        ComplexFormat complexes = ComplexFormat.builder().component(Component.INTEGER).readRefusal(counting).build();
        for (String text : SPELLINGS) {
            for (Object format : List.of(integers, decimals, floats, rationals, complexes)) {
                isValid(format, text, 0, text.length());
                tryWidest(format, text, 0, text.length());
                tryReadString(format, text, 0, text.length());
            }
            integers.tryReadByte(text);
            integers.tryReadShort(text);
            integers.tryReadInt(text);
            integers.tryReadLong(text);
            floats.tryReadFloat(text);
            rationals.tryReadRational(text, (n, d) -> n);
            complexes.tryReadComplex(text, (r, i) -> r);
        }
        assertEquals(0, counting.calls);
        assertTrue(integers.isValid("100") && !integers.isValid("101") && !integers.isValid("0x1"));
        assertEquals(Optional.empty(), rationals.tryReadRational("1/2", (n, d) -> null), "a null is empty");
        assertEquals(Optional.of("3+4i"), complexes.tryReadString("3+4i"));
        assertEquals(OptionalInt.empty(), integers.tryReadByte("-129"));
        assertEquals(OptionalInt.of(-128), IntegerFormat.builder().build().tryReadByte("-128"));
        assertEquals(OptionalLong.of(0), IntegerFormat.builder().build().tryReadLong("-0"), "a value of 0 is read");
        assertEquals(OptionalDouble.of(-0.0), FloatFormat.builder().build().tryReadDouble("-0"));
        assertEquals(OptionalDouble.of(0.0), FloatFormat.builder().build().tryReadFloat("0"));
        assertThrows(NullPointerException.class, () -> rationals.tryReadRational("1/2", null));
    }
}
