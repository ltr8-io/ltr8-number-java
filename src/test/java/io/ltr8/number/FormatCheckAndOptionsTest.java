package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

/**
 * What every format has beside its reads and writes: a check of a value with no text, {@code isWritable}, which answers
 * whether its write would write it; a {@code String} write whose refusal is handed the text; the options read back from
 * a format; and {@code STANDARD}, the format of no option set.
 */
class FormatCheckAndOptionsTest {

    /** The kind of a refusal: its reason, its constraint or its limit. */
    private static Enum<?> kind(NumberParserException e) {
        return switch (e) {
            case NumberSyntaxException s -> s.reason();
            case NumberConstraintException c -> c.constraint();
            case NumberLimitException l -> l.limit();
        };
    }

    /** Whether a write of {@code value} writes it, and is not refused. */
    private static boolean writes(Runnable write) {
        try {
            write.run();
            return true;
        } catch (NumberParserException | NumberTextException e) {
            return false;
        }
    }

    private static boolean isWritable(Object format, Object value) {
        return switch (format) {
            case IntegerFormat i -> switch (value) {
                case Byte b -> i.isWritable((byte) b);
                case Short h -> i.isWritable((short) h);
                case Integer n -> i.isWritable((int) n);
                case Long l -> i.isWritable((long) l);
                case BigInteger b -> i.isWritable(b);
                default -> throw new AssertionError(value);
            };
            case DecimalFormat d -> d.isWritable((BigDecimal) value);
            case FloatFormat f -> value instanceof Float g ? f.isWritable((float) g) : f.isWritable((double) value);
            default -> throw new AssertionError(format);
        };
    }

    @Test
    void aValueIsWritableExactlyWhereItsWriteWritesIt() {
        List<Object> values = FormatWriteTest.values();
        int refused = 0;
        for (FormatWriteTest.Format format : FormatWriteTest.formats()) {
            for (Object value : values) {
                if (format.takes(value)) {
                    boolean expected = writes(() -> FormatWriteTest.write(format.format(), new StringBuilder(), value));
                    assertEquals(expected, isWritable(format.format(), value), () -> format.name() + ": " + value);
                    refused += expected ? 0 : 1;
                }
            }
        }
        assertTrue(refused > 1_000, "the values refused are many: " + refused);
    }

    @Test
    void aFractionOrAComplexNumberIsWritableExactlyWhereItsWriteWritesIt() {
        List<Rational> rationals = RationalComplexFormatTest.rationals();
        List<Complex> complexes = RationalComplexFormatTest.complexes();
        for (RationalComplexFormatTest.Format each : RationalComplexFormatTest.formats()) {
            if (each.format() instanceof RationalFormat format) {
                for (Rational r : rationals) {
                    boolean expected = writes(() -> format.write(new StringBuilder(), r));
                    assertEquals(expected, format.isWritable(r), () -> each.name() + ": " + r);
                    assertEquals(expected, format.isWritable(r.numerator(), r.denominator()));
                    if (r.numerator().bitLength() < Long.SIZE && r.denominator().bitLength() < Long.SIZE) {
                        assertEquals(expected, format.isWritable(r.numerator().longValue(),
                                r.denominator().longValue()));
                    }
                }
                assertFalse(format.isWritable(1, 0), "a denominator of zero");
                assertFalse(format.isWritable(BigInteger.ONE, BigInteger.ONE.negate()));
            } else {
                ComplexFormat format = (ComplexFormat) each.format();
                for (Complex c : complexes) {
                    boolean expected = writes(() -> format.write(new StringBuilder(), c));
                    assertEquals(expected, format.isWritable(c), () -> each.name() + ": " + c);
                    assertEquals(expected, format.isWritable(c.real(), c.imaginary()));
                }
                assertEquals(writes(() -> format.write(new StringBuilder(), Long.MIN_VALUE, Long.MAX_VALUE)),
                        format.isWritable(Long.MIN_VALUE, Long.MAX_VALUE));
            }
        }
    }

    /** A text of each family and its faults, which some format of each family admits and some refuses. */
    private static final List<String> TEXTS = List.of("0", "-0", "+1", "007", "1_000", "0x1F", "+0x1F", "12x", "", "-",
            "1.5", ".5", "1.", "1e3", "1E+3", "-1.25e-7", "1e7000", "0.1", "1e-40", "1e39", "0x1.8p3", ".nan", ".inf",
            "-.inf", "101", "1001", "-129", "128", "32768", "9223372036854775808", "1".repeat(129), "2/4", "-1/3",
            "1/0", "1/-2", "12/12", "3-4i", "0.5+1i", "4i", "-2j", "1e+7000+1i", "3+4", "1/5", "1e2/3");

    private static boolean isWritable(Object format, CharSequence text) {
        return switch (format) {
            case IntegerFormat f -> f.isWritable(text);
            case DecimalFormat f -> f.isWritable(text);
            case FloatFormat f -> f.isWritable(text);
            case RationalFormat f -> f.isWritable(text);
            case ComplexFormat f -> f.isWritable(text);
            default -> throw new AssertionError(format);
        };
    }

    private static void write(Object format, StringBuilder sink, String text) {
        switch (format) {
            case IntegerFormat f -> f.write(sink, text);
            case DecimalFormat f -> f.write(sink, text);
            case FloatFormat f -> f.write(sink, text);
            case RationalFormat f -> f.write(sink, text);
            case ComplexFormat f -> f.write(sink, text);
            default -> throw new AssertionError(format);
        }
    }

    @Test
    void aTextIsWritableExactlyWhereItsWriteWritesIt() {
        List<Object> formats = new java.util.ArrayList<>();
        FormatWriteTest.formats().forEach(f -> formats.add(f.format()));
        RationalComplexFormatTest.formats().forEach(f -> formats.add(f.format()));
        int admitted = 0;
        int refused = 0;
        for (Object format : formats) {
            for (String text : TEXTS) {
                boolean expected = writes(() -> write(format, new StringBuilder(), text));
                assertEquals(expected, isWritable(format, text), () -> format + ": " + text);
                assertEquals(expected, isWritable(format, new StringBuilder(text)), () -> format + ": " + text);
                admitted += expected ? 1 : 0;
                refused += expected ? 0 : 1;
            }
        }
        assertTrue(admitted > 200 && refused > 200, admitted + " admitted, " + refused + " refused");
        assertThrows(NullPointerException.class, () -> IntegerFormat.STANDARD.isWritable((CharSequence) null));
    }

    @Test
    void aValueIsNotWritableForEachKindOfRefusal() {
        IntegerFormat bounded = IntegerFormat.builder().max(100).maxIntegerDigits(4).maxLength(6).build();
        assertFalse(bounded.isWritable(101), "a constraint");
        assertFalse(RationalFormat.STANDARD.isWritable(1, 0), "a denominator of 0, as syntax");
        assertFalse(bounded.isWritable(-12345), "past maxIntegerDigits, as syntax");
        assertFalse(bounded.isWritable(BigInteger.TEN.pow(10).negate()), "a length");
        assertTrue(bounded.isWritable((byte) 7));
        FloatFormat float32 = FloatFormat.builder().width(FloatFormat.Width.BINARY32).refuseNegativeZero(true).build();
        assertFalse(float32.isWritable(0.1), "the limit WIDTH");
        assertFalse(float32.isWritable(Double.NaN), "no NaN is allowed");
        assertFalse(float32.isWritable(Double.NEGATIVE_INFINITY), "nor an infinity");
        assertFalse(float32.isWritable(-0.0f));
        assertTrue(float32.isWritable(0.1f));
        assertFalse(DecimalFormat.STANDARD.isWritable(new BigDecimal("1E+7000")), "the limit EXPONENT");
        assertThrows(NullPointerException.class, () -> DecimalFormat.STANDARD.isWritable((BigDecimal) null));
    }

    /** A write refusal that keeps the text it is handed, and words the rest as the library does. */
    private static final class Quoting extends TestRefusals.Writes {

        CharSequence quoted;

        @Override
        void handed(CharSequence text) {
            quoted = text;
        }

        @Override
        RuntimeException syntax(Reason reason, int index) {
            return new NumberSyntaxException(reason, index);
        }

        @Override
        RuntimeException constraint(Constraint constraint, int bound) {
            return new NumberConstraintException(constraint, bound);
        }

        @Override
        RuntimeException limit(Limit limit, long bound) {
            return new NumberLimitException(limit, bound, -1);
        }

        @Override
        RuntimeException unwritable(NumberTextException.Reason reason) {
            return new NumberTextException(reason);
        }
    }

    @Test
    void aStringWritesRefusalIsHandedTheCallersOwnText() {
        Quoting q = new Quoting();
        IntegerFormat integers = IntegerFormat.builder().max(100).writeRefusal(q).build();
        DecimalFormat decimals = DecimalFormat.builder().writeRefusal(q).build();
        FloatFormat floats = FloatFormat.builder().max(1).writeRefusal(q).build();
        RationalFormat rationals = RationalFormat.builder().writeRefusal(q).build();
        ComplexFormat complexes = ComplexFormat.builder().writeRefusal(q).build();
        Object[][] cases = {{integers, "12x", Reason.CHARACTER}, {integers, "101", Constraint.MAX},
            {integers, "99999999999999999999", Constraint.MAX}, {decimals, "1e9999", Limit.EXPONENT},
            {floats, "2", Constraint.MAX}, {floats, "1.", Reason.END}, {rationals, "1/0", Reason.CHARACTER},
            {complexes, "3+4", Reason.END}};
        for (Object[] c : cases) {
            q.quoted = null;
            String text = (String) c[1];
            NumberParserException e = assertThrows(NumberParserException.class, () -> {
                switch (c[0]) {
                    case IntegerFormat f -> f.write(new StringBuilder(), text);
                    case DecimalFormat f -> f.write(new StringBuilder(), text);
                    case FloatFormat f -> f.write(new StringBuilder(), text);
                    case RationalFormat f -> f.write(new StringBuilder(), text);
                    case ComplexFormat f -> f.write(new StringBuilder(), text);
                    default -> throw new AssertionError(c[0]);
                }
            }, text);
            assertEquals(c[2], kind(e), text);
            assertSame(text, q.quoted, "the refusal is handed the caller's own text: " + text);
        }
        // The library's own refusal answers the same for the text as for a value.
        assertEquals(Constraint.MAX, ((NumberConstraintException) IntegerFormat.WriteRefusal.throwing()
                .bound("101", integers, Constraint.MAX, BigInteger.valueOf(100))).constraint());
    }

    @Test
    void aFormatReadsBackTheOptionsItWasBuiltOf() {
        IntegerFormat integers = IntegerFormat.builder().allowPlusSign(true).allowRadixPrefixes(true)
                .maxIntegerDigits(9).minLength(2).maxLength(40).min(-5).max(BigInteger.TEN.pow(30)).multipleOf(5)
                .build();
        assertTrue(integers.allowPlusSign());
        assertTrue(integers.allowRadixPrefixes());
        assertFalse(integers.allowSeparators());
        assertEquals(OptionalLong.of(9), integers.maxIntegerDigits());
        assertEquals(2, integers.minLength());
        assertEquals(40, integers.maxLength());
        assertEquals(Optional.of(BigInteger.valueOf(-5)), integers.min());
        assertEquals(Optional.of(BigInteger.TEN.pow(30)), integers.max());
        assertEquals(Optional.empty(), integers.exclusiveMin());
        assertEquals(Optional.of(BigInteger.valueOf(5)), integers.multipleOf());
        DecimalFormat decimals = DecimalFormat.builder().refuseExponent(true).maxDecimalIntegerDigits(3)
                .allowRadixPrefixes(true).exclusiveMax(new BigDecimal("1.50")).build();
        assertTrue(decimals.refuseExponent());
        assertTrue(decimals.allowRadixPrefixes());
        assertEquals(OptionalLong.of(3), decimals.maxDecimalIntegerDigits());
        assertEquals(OptionalLong.empty(), decimals.maxIntegerDigits(), "what was given, not what the grammar folds");
        assertEquals(Optional.of(new BigDecimal("1.50")), decimals.exclusiveMax());
        FloatFormat floats = FloatFormat.builder().width(FloatFormat.Width.BINARY32).allowNan(true)
                .refuseSubnormal(true).allowRadixPrefixes(true).max(new BigDecimal("0.1")).build();
        assertEquals(FloatFormat.Width.BINARY32, floats.width());
        assertTrue(floats.allowRadixPrefixes());
        assertFalse(floats.allowHexFloats());
        assertTrue(floats.allowNan());
        assertFalse(floats.allowInfinity());
        assertTrue(floats.refuseSubnormal());
        assertEquals(Optional.of(new BigDecimal("0.1")), floats.max(), "the bound as it was given");
        assertEquals(OptionalDouble.of(0.1f), floats.roundedMax(), "the bound as the width holds it");
        assertEquals(Optional.empty(), floats.min());
        assertEquals(OptionalDouble.empty(), floats.roundedMin());
        FloatFormat given = FloatFormat.builder().width(FloatFormat.Width.BINARY32).min(0.1).build();
        assertEquals(Optional.of(new BigDecimal("0.1")), given.min(), "a double as the shortest decimal of it");
        assertEquals(OptionalDouble.of(0.1f), given.roundedMin());
        RationalFormat rationals = RationalFormat.builder().allowSeparators(true).max(RationalComplexFormatTest.r(2, 3))
                .allowRadixPrefixes(true).build();
        assertTrue(rationals.allowSeparators());
        assertTrue(rationals.allowRadixPrefixes());
        assertEquals(Optional.of(RationalComplexFormatTest.r(2, 3)), rationals.max());
        ComplexFormat complexes = ComplexFormat.builder().component(ComplexFormat.Component.INTEGER)
                .allowRadixPrefixes(true).build();
        assertEquals(ComplexFormat.Component.INTEGER, complexes.component());
        assertTrue(complexes.allowRadixPrefixes());
        IntegerFormat.Builder builder = IntegerFormat.builder().max(10);
        IntegerFormat built = builder.build();
        builder.max(20).allowPlusSign(true);
        assertEquals(Optional.of(BigInteger.TEN), built.max(), "a builder changed after does not change a format");
        assertFalse(built.allowPlusSign());
    }

    @Test
    void theStandardFormatIsTheFormatOfNoOptionSet() {
        assertEquals(128, IntegerFormat.STANDARD.maxLength(), "the default in force");
        assertEquals(0, IntegerFormat.STANDARD.minLength());
        assertFalse(IntegerFormat.STANDARD.allowPlusSign());
        assertEquals(Optional.empty(), IntegerFormat.STANDARD.min());
        assertEquals(FloatFormat.Width.BINARY64, FloatFormat.STANDARD.width());
        assertEquals(ComplexFormat.Component.DECIMAL, ComplexFormat.STANDARD.component());
        assertEquals(42, IntegerFormat.STANDARD.readInt("42"));
        assertEquals(new BigDecimal("19.90"), DecimalFormat.STANDARD.readBigDecimal("19.90"));
        assertEquals(0.1, FloatFormat.STANDARD.readDouble("0.1"));
        assertEquals(RationalComplexFormatTest.r(-2, 3), RationalFormat.STANDARD.readRational("-2/3"));
        assertFalse(IntegerFormat.STANDARD.isValid("+1"), "the standard's reading: no plus sign");
        assertFalse(FloatFormat.STANDARD.isValid(".nan"));
        assertFalse(ComplexFormat.STANDARD.isValid("+3+4i"));
        assertTrue(ComplexFormat.STANDARD.isValid("3+4i"));
    }

    /**
     * Under {@code allowIntegralDecimals} and a {@code maxLength}, a text within the bound whose integer has more
     * digits than it written out: {@code readBigInteger}, and the reads and checks that mirror it, refuse it
     * {@code MAX_LENGTH}; {@code readLong}, the narrower reads and their {@code tryRead} reads hold the bound to the
     * text and admit it where the value is of their type; and a write of the value they answer is refused. A byte's read
     * never parts, and {@code 1E2} under 3 is 100 to every read. The narrower reads keep the hub's rule and are not
     * held to the widest read's: the manager recommended keeping it, and the owner agreed on 2026-12-27.
     */
    @Test
    void underIntegralDecimalsTheLongReadsHoldMaxLengthToTheTextAndTheBigIntegerReadToTheDigits() {
        record Case(String text, long value, IntegerFormat format) {
        }
        List<Case> cases = List.of(
                new Case("777E12", 777000000000000L,
                        IntegerFormat.builder().allowIntegralDecimals(true).maxLength(9).build()),
                new Case("-4E+14", -400000000000000L,
                        IntegerFormat.builder().allowIntegralDecimals(true).maxLength(10).build()),
                new Case("3537E+9", 3537000000000L,
                        IntegerFormat.builder().allowIntegralDecimals(true).allowPlusSign(true).maxLength(8).build()),
                new Case("2E9", 2000000000L, IntegerFormat.builder().allowIntegralDecimals(true).maxLength(3).build()),
                new Case("1E4", 10000L, IntegerFormat.builder().allowIntegralDecimals(true).maxLength(3).build()));
        for (Case c : cases) {
            IntegerFormat format = c.format();
            String text = c.text();
            // the long reads: the text is within maxLength
            assertEquals(c.value(), format.readLong(text), text);
            assertEquals(c.value(), format.tryReadLong(text).getAsLong(), text);
            if (c.value() == (int) c.value()) {
                assertEquals(c.value(), format.readInt(text), text);
                assertEquals(c.value(), format.tryReadInt(text).getAsInt(), text);
            } else {
                assertEquals(Limit.RANGE, assertThrows(NumberLimitException.class, () -> format.readInt(text), text)
                        .limit(), text);
            }
            if (c.value() == (short) c.value()) {
                assertEquals(c.value(), format.readShort(text), text);
                assertEquals(c.value(), format.tryReadShort(text).getAsInt(), text);
            } else {
                assertEquals(Limit.RANGE, assertThrows(NumberLimitException.class, () -> format.readShort(text), text)
                        .limit(), text);
            }
            assertEquals(Limit.RANGE, assertThrows(NumberLimitException.class, () -> format.readByte(text), text)
                    .limit(), text + ": no byte text parts");
            // the BigInteger read, and those that mirror it: the integer written out is past it
            for (Runnable read : List.<Runnable>of(() -> format.readBigInteger(text), () -> format.readString(text),
                    () -> format.write(new StringBuilder(), text))) {
                NumberConstraintException refused = assertThrows(NumberConstraintException.class, read::run, text);
                assertEquals(Constraint.MAX_LENGTH, refused.constraint(), text);
                assertEquals(format.maxLength(), refused.bound(), text);
            }
            assertEquals(Optional.empty(), format.tryReadBigInteger(text), text);
            assertEquals(Optional.empty(), format.tryReadString(text), text);
            assertFalse(format.isValid(text), text);
            assertFalse(format.isWritable((CharSequence) text), text);
            // the value the long read answers is not written
            assertFalse(format.isWritable(c.value()), text);
            NumberConstraintException refused = assertThrows(NumberConstraintException.class,
                    () -> format.write(new StringBuilder(), c.value()), text);
            assertEquals(Constraint.MAX_LENGTH, refused.constraint(), text);
        }
        // A byte's read never parts: a text with an exponent has at least as many code points as a byte written out.
        IntegerFormat three = IntegerFormat.builder().allowIntegralDecimals(true).maxLength(3).build();
        assertEquals(100, three.readByte("1E2"));
        assertEquals(100, three.tryReadByte("1E2").getAsInt());
        assertEquals(BigInteger.valueOf(100), three.readBigInteger("1E2"));
        assertEquals("1E2", three.readString("1E2"));
        assertTrue(three.isValid("1E2"));
        assertTrue(three.isWritable((byte) 100));
        // Without allowIntegralDecimals the text's length is its digits', and the reads agree.
        IntegerFormat plain = IntegerFormat.builder().maxLength(9).build();
        assertThrows(NumberConstraintException.class, () -> plain.readLong("777000000000000"));
        assertThrows(NumberConstraintException.class, () -> plain.readBigInteger("777000000000000"));
    }
}
