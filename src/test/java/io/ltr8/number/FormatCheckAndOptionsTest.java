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
 * What every format has beside its reads and writes: a check of a value with no text, {@code violation}, which answers
 * what its write would be refused for; a {@code String} write whose refusal is handed the text; the options read back
 * from a format; and {@code STANDARD}, the format of no option set.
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

    /** What a write of {@code value} is refused for, or empty where it writes it. */
    private static Optional<Enum<?>> refusedFor(Runnable write) {
        try {
            write.run();
            return Optional.empty();
        } catch (NumberParserException e) {
            return Optional.of(kind(e));
        }
    }

    private static Optional<Enum<?>> violation(Object format, Object value) {
        return switch (format) {
            case IntegerFormat i -> switch (value) {
                case Byte b -> i.violation((byte) b);
                case Short h -> i.violation((short) h);
                case Integer n -> i.violation((int) n);
                case Long l -> i.violation((long) l);
                case BigInteger b -> i.violation(b);
                default -> throw new AssertionError(value);
            };
            case DecimalFormat d -> d.violation((BigDecimal) value);
            case FloatFormat f -> value instanceof Float g ? f.violation((float) g) : f.violation((double) value);
            default -> throw new AssertionError(format);
        };
    }

    @Test
    void aViolationIsWhatTheWriteOfTheValueIsRefusedFor() {
        List<Object> values = FormatWriteTest.values();
        int refused = 0;
        for (FormatWriteTest.Format format : FormatWriteTest.formats()) {
            for (Object value : values) {
                if (format.takes(value)) {
                    Optional<Enum<?>> expected = refusedFor(() -> FormatWriteTest.write(format.format(),
                            new StringBuilder(), value));
                    assertEquals(expected, violation(format.format(), value), () -> format.name() + ": " + value);
                    refused += expected.isPresent() ? 1 : 0;
                }
            }
        }
        assertTrue(refused > 1_000, "the values refused are many: " + refused);
    }

    @Test
    void aFractionsAndAComplexNumbersViolationIsWhatItsWriteIsRefusedFor() {
        List<Rational> rationals = RationalComplexFormatTest.rationals();
        List<Complex> complexes = RationalComplexFormatTest.complexes();
        for (RationalComplexFormatTest.Format each : RationalComplexFormatTest.formats()) {
            if (each.format() instanceof RationalFormat format) {
                for (Rational r : rationals) {
                    Optional<Enum<?>> expected = refusedFor(() -> format.write(new StringBuilder(), r));
                    assertEquals(expected, format.violation(r), () -> each.name() + ": " + r);
                    assertEquals(expected, format.violation(r.numerator(), r.denominator()));
                    if (r.numerator().bitLength() < Long.SIZE && r.denominator().bitLength() < Long.SIZE) {
                        assertEquals(expected, format.violation(r.numerator().longValue(),
                                r.denominator().longValue()));
                    }
                }
                assertEquals(refusedFor(() -> format.write(new StringBuilder(), 1, 0)), format.violation(1, 0),
                        "a denominator of zero");
                assertEquals(refusedFor(() -> format.write(new StringBuilder(), BigInteger.ONE, BigInteger.ONE
                        .negate())), format.violation(BigInteger.ONE, BigInteger.ONE.negate()));
            } else {
                ComplexFormat format = (ComplexFormat) each.format();
                for (Complex c : complexes) {
                    Optional<Enum<?>> expected = refusedFor(() -> format.write(new StringBuilder(), c));
                    assertEquals(expected, format.violation(c), () -> each.name() + ": " + c);
                    assertEquals(expected, format.violation(c.real(), c.imaginary()));
                }
                assertEquals(refusedFor(() -> format.write(new StringBuilder(), Long.MIN_VALUE, Long.MAX_VALUE)),
                        format.violation(Long.MIN_VALUE, Long.MAX_VALUE));
            }
        }
    }

    @Test
    void aViolationNamesEachKindOfRefusal() {
        IntegerFormat bounded = IntegerFormat.builder().max(100).maxIntegerDigits(4).maxLength(6).build();
        assertEquals(Optional.of(Constraint.MAX), bounded.violation(101));
        assertEquals(Optional.of(Reason.CHARACTER), RationalFormat.STANDARD.violation(1, 0), "a denominator of 0");
        assertEquals(Optional.of(Reason.CHARACTER), bounded.violation(-12345), "past maxIntegerDigits, as syntax");
        assertEquals(Optional.of(Constraint.MAX_LENGTH), bounded.violation(BigInteger.TEN.pow(10).negate()));
        assertEquals(Optional.empty(), bounded.violation((byte) 7));
        FloatFormat float32 = FloatFormat.builder().width(FloatFormat.Width.BINARY32).refuseNegativeZero(true).build();
        assertEquals(Optional.of(Limit.WIDTH), float32.violation(0.1));
        assertEquals(Optional.of(Reason.CHARACTER), float32.violation(Double.NaN), "no NaN is allowed");
        assertEquals(Optional.of(Constraint.REFUSE_NEGATIVE_ZERO), float32.violation(-0.0f));
        assertEquals(Optional.empty(), float32.violation(0.1f));
        assertEquals(Optional.of(Limit.EXPONENT), DecimalFormat.STANDARD.violation(new BigDecimal("1E+7000")));
        assertSame(bounded.violation(101), bounded.violation(102), "one answer for each kind, made once");
        assertThrows(NullPointerException.class, () -> DecimalFormat.STANDARD.violation(null));
    }

    /** A write refusal that keeps the text a {@code String} write hands it, and words the rest as the library does. */
    private static final class Quoting extends Formats.Kinds {

        String quoted;

        @Override
        RuntimeException syntaxOf(NumberFormat format, Reason reason, int index) {
            return WriteRefusal.throwing().syntax(0L, format, reason, index);
        }

        @Override
        RuntimeException lengthOf(NumberFormat format, Constraint constraint, long count, long bound) {
            return WriteRefusal.throwing().length(0L, format, constraint, count, bound);
        }

        @Override
        RuntimeException constraintOf(NumberFormat format, Constraint constraint) {
            return WriteRefusal.throwing().constraint(0L, format, constraint);
        }

        @Override
        RuntimeException limitOf(NumberFormat format, Limit limit, long bound, int index) {
            return WriteRefusal.throwing().limit(0.0, format, limit, bound, index);
        }

        @Override
        public RuntimeException syntax(CharSequence text, NumberFormat format, Reason reason, int index) {
            quoted = text.toString();
            return syntaxOf(format, reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, NumberFormat format, Constraint constraint, long count,
                long bound) {
            quoted = text.toString();
            return lengthOf(format, constraint, count, bound);
        }

        @Override
        public RuntimeException constraint(CharSequence text, NumberFormat format, Constraint constraint) {
            quoted = text.toString();
            return constraintOf(format, constraint);
        }

        @Override
        public RuntimeException limit(CharSequence text, NumberFormat format, Limit limit, long bound, int index) {
            quoted = text.toString();
            return limitOf(format, limit, bound, index);
        }
    }

    @Test
    void aStringWritesRefusalIsHandedTheTextAndATypedWritesIsNot() {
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
            assertEquals(text, q.quoted, "the refusal is handed the text: " + text);
        }
        q.quoted = null;
        assertThrows(NumberConstraintException.class, () -> integers.write(new StringBuilder(), 101));
        assertThrows(NumberSyntaxException.class, () -> floats.write(new StringBuilder(), Double.NaN));
        assertEquals(null, q.quoted, "a typed write has no text to hand");
        // The library's own refusal answers the same for the text as for a value.
        WriteRefusal plain = WriteRefusal.throwing();
        assertEquals(Constraint.MAX, ((NumberConstraintException) plain.constraint("101", integers, Constraint.MAX))
                .constraint());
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
                .exclusiveMax(new BigDecimal("1.50")).build();
        assertTrue(decimals.refuseExponent());
        assertEquals(OptionalLong.of(3), decimals.maxDecimalIntegerDigits());
        assertEquals(OptionalLong.empty(), decimals.maxIntegerDigits(), "what was given, not what the grammar folds");
        assertEquals(Optional.of(new BigDecimal("1.50")), decimals.exclusiveMax());
        FloatFormat floats = FloatFormat.builder().width(FloatFormat.Width.BINARY32).allowNan(true)
                .refuseSubnormal(true).max(new BigDecimal("0.1")).build();
        assertEquals(FloatFormat.Width.BINARY32, floats.width());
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
                .build();
        assertTrue(rationals.allowSeparators());
        assertEquals(Optional.of(RationalComplexFormatTest.r(2, 3)), rationals.max());
        ComplexFormat complexes = ComplexFormat.builder().component(ComplexFormat.Component.INTEGER).build();
        assertEquals(ComplexFormat.Component.INTEGER, complexes.component());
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
}
