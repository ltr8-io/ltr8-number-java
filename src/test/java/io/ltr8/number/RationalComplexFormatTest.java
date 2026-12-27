package io.ltr8.number;

import static io.ltr8.number.FormatWriteTest.READ;
import static io.ltr8.number.FormatWriteTest.WRITE;
import static io.ltr8.number.FormatWriteTest.refusal;
import static io.ltr8.number.FormatWriteTest.surface;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.ComplexFormat.Component;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The rational and the complex formats, as {@link FormatWriteTest} holds the other three: each write against a read
 * of its text by the same format, over generated values and several formats, with the text from an oracle built apart
 * from the formats; then the texts, the refusals and the surface, case by case.
 */
class RationalComplexFormatTest {

    private static final long SEED = 0x2A710_C0DEL;

    // ---- the oracle

    /** A rational's text: its numerator, a slash, its denominator, as it holds them. */
    static String rationalText(Rational value) {
        return value.numerator() + "/" + value.denominator();
    }

    /** A part's text, as a decimal format writes it: {@code toString}'s layout, lowercase, or plain. */
    private static String partText(BigDecimal value, boolean plain) {
        BigDecimal v = value.signum() == 0 ? BigDecimal.valueOf(0, Math.max(0, Math.min(value.scale(), 6_176)))
                : value;
        return plain ? v.toPlainString() : v.toString().replace('E', 'e');
    }

    static String complexText(Complex value, boolean plain) {
        return partText(value.real(), plain) + (value.imaginary().signum() < 0 ? "-" : "+")
                + partText(value.imaginary().abs(), plain) + "i";
    }

    /** A rational by its fields, and a complex number by each part's digits and scale. */
    private static String key(Object value) {
        return switch (value) {
            case Rational r -> r.numerator() + " over " + r.denominator();
            case Complex c -> c.real().unscaledValue() + "e" + -c.real().scale() + " " + c.imaginary().unscaledValue()
                    + "e" + -c.imaginary().scale();
            default -> throw new AssertionError(value);
        };
    }

    /** The part a read of the written text gives back: a zero of the scale a read gives one, plain of scale 0. */
    private static BigDecimal partBack(BigDecimal part, boolean plain) {
        if (part.signum() == 0) {
            return BigDecimal.valueOf(0, Math.max(0, Math.min(part.scale(), 6_176)));
        }
        return plain && part.scale() < 0 ? part.setScale(0) : part;
    }

    record Format(String name, Object format, boolean plain) {
    }

    private static String written(Object format, Object value) {
        StringBuilder sink = new StringBuilder("~");
        try {
            write(format, sink, value);
            return "text " + sink.substring(1);
        } catch (NumberParserException e) {
            assertEquals("~", sink.toString(), "a refused write leaves the sink as it was");
            return refusal(e);
        }
    }

    private static void write(Object format, StringBuilder sink, Object value) {
        switch (format) {
            case RationalFormat r -> r.write(sink, (Rational) value);
            case ComplexFormat c -> c.write(sink, (Complex) value);
            default -> throw new AssertionError(format);
        }
    }

    private static String read(Object format, String text) {
        try {
            return "value " + key(switch (format) {
                case RationalFormat r -> r.readRational(text);
                case ComplexFormat c -> c.readComplex(text);
                default -> throw new AssertionError(format);
            });
        } catch (NumberParserException e) {
            return refusal(e);
        }
    }

    private static void assertAgrees(Format format, Object value) {
        String text = value instanceof Rational r ? rationalText(r) : complexText((Complex) value, format.plain());
        Object back = value instanceof Complex c ? new Complex(partBack(c.real(), format.plain()),
                partBack(c.imaginary(), format.plain())) : value;
        String read = read(format.format(), text);
        String written = written(format.format(), value);
        String what = format.name() + ": " + key(value) + " as " + text;
        if (read.startsWith("value ")) {
            assertEquals("value " + key(back), read, what);
            assertEquals("text " + text, written, what);
        } else {
            assertEquals(read, written, what);
        }
    }

    // ---- the values and the formats

    static List<Rational> rationals() {
        Random random = new Random(SEED);
        List<Rational> values = new ArrayList<>();
        long[][] fixed = {{0, 1}, {0, 5}, {1, 1}, {-1, 1}, {1, 2}, {2, 4}, {-2, 3}, {1, 3}, {2, 6}, {5, 1}, {-5, 2},
            {7, 10}, {100, 3}, {-1000, 7}, {1, 1000}, {Long.MAX_VALUE, 1}, {Long.MIN_VALUE, Long.MAX_VALUE},
            {123456789, 987654321}, {99, 100}, {-99, 100}};
        for (long[] f : fixed) {
            values.add(new Rational(BigInteger.valueOf(f[0]), BigInteger.valueOf(f[1])));
        }
        for (int i = 0; i < 400; i++) {
            BigInteger numerator = new BigInteger(1 + random.nextInt(i < 300 ? 40 : 500), random);
            BigInteger denominator = new BigInteger(1 + random.nextInt(i < 300 ? 40 : 500), random)
                    .add(BigInteger.ONE);
            values.add(new Rational(random.nextBoolean() ? numerator : numerator.negate(), denominator));
        }
        return values;
    }

    static List<Complex> complexes() {
        Random random = new Random(SEED + 1);
        List<BigDecimal> parts = new ArrayList<>();
        for (String d : new String[] {"0", "0.0", "0.00", "0E+3", "0E-7", "0E-7000", "1", "-1", "3", "-4", "1.50",
            "-0.25", "19.90", "1E+3", "-1.23E+4", "1E-7", "1.23E-7", "1E+6144", "1E+6145", "-1E-6177", "1E-6176",
            "123456789.123456789", "1E+40"}) {
            parts.add(new BigDecimal(d));
        }
        for (int i = 0; i < 60; i++) {
            BigInteger unscaled = new BigInteger(1 + random.nextInt(80), random);
            parts.add(new BigDecimal(random.nextBoolean() ? unscaled : unscaled.negate(), random.nextInt(31) - 15));
        }
        List<Complex> values = new ArrayList<>();
        for (BigDecimal real : parts) {
            for (int i = 0; i < 6; i++) {
                values.add(new Complex(real, parts.get(random.nextInt(parts.size()))));
            }
        }
        return values;
    }

    static List<Format> formats() {
        Rational half = r(1, 2);
        List<Format> formats = new ArrayList<>(List.of(
            new Format("rational", RationalFormat.builder().build(), false),
            new Format("rational, every switch", RationalFormat.builder().allowPlusSign(true).allowSeparators(true)
                    .allowLeadingZeros(true).build(), false),
            new Format("rational, maxLength 6", RationalFormat.builder().maxLength(6).build(), false),
            new Format("rational, minLength 5", RationalFormat.builder().minLength(5).build(), false),
            new Format("rational, maxLength 1024", RationalFormat.builder().maxLength(1_024).build(), false),
            new Format("rational, 0 to 1", RationalFormat.builder().min(r(0, 1)).max(r(1, 1)).build(), false),
            new Format("rational, exclusive", RationalFormat.builder().exclusiveMin(r(-1, 2))
                    .exclusiveMax(half).build(), false),
            new Format("rational, min and exclusiveMin", RationalFormat.builder().min(r(-1, 1)).exclusiveMin(r(-1, 3))
                    .max(r(10, 1)).exclusiveMax(r(19, 2)).build(), false),
            new Format("rational, multipleOf 1/3", RationalFormat.builder().multipleOf(r(1, 3)).build(), false),
            new Format("rational, multipleOf 5/2", RationalFormat.builder().multipleOf(r(5, 2)).min(r(-100, 1))
                    .build(), false),
            new Format("rational, vast bounds", RationalFormat.builder().min(new Rational(BigInteger.TEN.pow(300)
                    .negate(), BigInteger.ONE)).max(new Rational(BigInteger.ONE, BigInteger.TEN.pow(300))).build(),
                    false)));
        for (Component component : Component.values()) {
            boolean integer = component == Component.INTEGER;
            formats.addAll(List.of(
                new Format(component + " complex", ComplexFormat.builder().component(component).build(), integer),
                new Format(component + " complex, no exponent", ComplexFormat.builder().component(component)
                        .refuseExponent(true).build(), true),
                new Format(component + " complex, maxLength 8", ComplexFormat.builder().component(component)
                        .maxLength(8).build(), integer),
                new Format(component + " complex, minLength 6", ComplexFormat.builder().component(component)
                        .minLength(6).build(), integer),
                new Format(component + " complex, maxLength 1024", ComplexFormat.builder().component(component)
                        .maxLength(1_024).refuseExponent(true).build(), true),
                new Format(component + " complex, every switch", ComplexFormat.builder().component(component)
                        .allowPlusSign(true).allowLeadingPoint(true).allowSeparators(true).allowLeadingZeros(true)
                        .build(), integer)));
        }
        return formats;
    }

    static Rational r(long numerator, long denominator) {
        return new Rational(BigInteger.valueOf(numerator), BigInteger.valueOf(denominator));
    }

    @Test
    void everyWriteAnswersWhatAReadOfItsTextAnswers() {
        List<Rational> rationals = rationals();
        List<Complex> complexes = complexes();
        for (Format format : formats()) {
            for (Object value : format.format() instanceof RationalFormat ? rationals : complexes) {
                assertAgrees(format, value);
            }
        }
    }

    // ---- the rational, case by case

    private static final RationalFormat RATIONAL = RationalFormat.builder().build();
    private static final ComplexFormat COMPLEX = ComplexFormat.builder().build();
    private static final ComplexFormat INTEGERS = ComplexFormat.builder().component(Component.INTEGER).build();

    @Test
    void aRationalIsReadAsWrittenAndComparedByValue() {
        Rational twoFourths = RATIONAL.readRational("2/4");
        assertEquals(BigInteger.TWO, twoFourths.numerator());
        assertEquals(BigInteger.valueOf(4), twoFourths.denominator());
        assertEquals(r(1, 2), twoFourths);
        assertEquals("value -2 over 3", read(RATIONAL, "-2/3"));
        assertEquals("value 0 over 5", read(RATIONAL, "0/5"));
        assertEquals("value 12 over 1", read(RATIONAL, "[12/1]".substring(1, 5)));
        assertEquals(r(3, 4), RATIONAL.readRational("[3/4]", 1, 4));
        String wide = "1".repeat(40) + "/" + "7".repeat(30);
        assertEquals(new Rational(new BigInteger("1".repeat(40)), new BigInteger("7".repeat(30))),
                RATIONAL.readRational(wide));
    }

    /**
     * A bound and the step are judged on the parts read, without a Rational, and in 128 bits where both parts and the
     * bound's fit a {@code long}: each verdict is the one {@link Rational#compareTo} and a division give, at the ends
     * of a {@code long} and past them, through a read, a check and a write by parts.
     */
    @Test
    void aRationalsBoundsAndStepAreJudgedOnItsPartsAsTheRationalIsCompared() {
        long[] ends = {Long.MIN_VALUE, Long.MIN_VALUE + 1, -(1L << 32) - 1, -3, -1, 0, 1, 2, 3, 7, 1L << 32,
                (1L << 62) + 1, Long.MAX_VALUE - 1, Long.MAX_VALUE};
        List<BigInteger> parts = new ArrayList<>();
        for (long end : ends) {
            parts.add(BigInteger.valueOf(end));
        }
        parts.add(BigInteger.valueOf(Long.MIN_VALUE).subtract(BigInteger.ONE));
        parts.add(BigInteger.valueOf(Long.MAX_VALUE).add(BigInteger.ONE));
        parts.add(BigInteger.TEN.pow(30).negate());
        Random random = new Random(99);
        for (int i = 0; i < 12; i++) {
            parts.add(BigInteger.valueOf(random.nextLong()));
        }
        List<Rational> values = new ArrayList<>();
        for (BigInteger n : parts) {
            for (BigInteger d : parts) {
                if (d.signum() > 0) {
                    values.add(new Rational(n, d));
                }
            }
        }
        List<Rational> bounds = List.of(values.get(3), values.get(values.size() / 2), new Rational(BigInteger.valueOf(
                Long.MAX_VALUE), BigInteger.valueOf(Long.MAX_VALUE - 1)), new Rational(BigInteger.TEN.pow(30),
                BigInteger.valueOf(7)), new Rational(BigInteger.valueOf(-5), BigInteger.valueOf(1L << 40)));
        List<Rational> steps = List.of(new Rational(BigInteger.ONE, BigInteger.valueOf(3)), new Rational(
                BigInteger.valueOf(Long.MAX_VALUE), BigInteger.ONE), new Rational(BigInteger.valueOf(6),
                BigInteger.TEN.pow(25)));
        int judged = 0;
        for (Rational bound : bounds) {
            RationalFormat[] formats = {RationalFormat.builder().min(bound).build(),
                    RationalFormat.builder().exclusiveMin(bound).build(), RationalFormat.builder().max(bound).build(),
                    RationalFormat.builder().exclusiveMax(bound).build()};
            for (Rational value : values) {
                int sign = value.compareTo(bound);
                boolean[] expected = {sign >= 0, sign > 0, sign <= 0, sign < 0};
                for (int k = 0; k < 4; k++) {
                    judged += verdict(formats[k], value, expected[k]);
                }
            }
        }
        for (Rational step : steps) {
            RationalFormat format = RationalFormat.builder().multipleOf(step).build();
            for (Rational value : values) {
                BigInteger dividend = value.numerator().multiply(step.denominator());
                BigInteger divisor = value.denominator().multiply(step.numerator());
                judged += verdict(format, value, dividend.remainder(divisor).signum() == 0);
            }
        }
        assertTrue(judged > 4_000, "judged " + judged);
    }

    private static int verdict(RationalFormat format, Rational value, boolean expected) {
        String text = value.toString();
        assertEquals(expected, format.isValid(text), format + " " + text);
        assertEquals(expected, format.isWritable(value), "isWritable " + text);
        assertEquals(expected, format.isWritable(value.numerator(), value.denominator()), "by parts " + text);
        if (value.numerator().bitLength() < Long.SIZE && value.denominator().bitLength() < Long.SIZE) {
            assertEquals(expected, format.isWritable(value.numerator().longValue(), value.denominator().longValue()),
                    "by longs " + text);
            long[] handed = new long[2];
            Object read = format.tryReadValue(text, new RationalValue<long[]>() {
                @Override
                public long[] of(long numerator, long denominator) {
                    handed[0] = numerator;
                    handed[1] = denominator;
                    return handed;
                }

                @Override
                public long[] of(BigInteger numerator, BigInteger denominator) {
                    throw new AssertionError("parts a long holds are handed as longs: " + text);
                }
            }).orElse(null);
            assertEquals(expected, read != null, "readValue " + text);
        }
        return 1;
    }

    @Test
    void aRationalIsRefusedAsTheGrammarRefusesIt() {
        assertEquals("syntax CHARACTER 2", read(RATIONAL, "1/0"));
        assertEquals("syntax CHARACTER 2", read(RATIONAL, "1/05"));
        assertEquals("syntax CHARACTER 1", read(RATIONAL, "01/2"));
        assertEquals("syntax CHARACTER 2", read(RATIONAL, "1/-3"));
        assertEquals("syntax END 1", read(RATIONAL, "2"), "an integer with no denominator is no rational");
        assertEquals("syntax CHARACTER 0", read(RATIONAL, "+1/2"));
        assertEquals("syntax CHARACTER 1", read(RATIONAL, "1.5/2"));
        assertEquals("constraint MAX_LENGTH 128", read(RATIONAL, "1/" + "1".repeat(127)));
        RationalFormat lenient = RationalFormat.builder().allowPlusSign(true).allowSeparators(true)
                .allowLeadingZeros(true).build();
        assertEquals("value 1 over 1000", read(lenient, "+1/1_000"));
        assertEquals("value 1 over 5", read(lenient, "01/05"));
        assertEquals("syntax CHARACTER 2", read(lenient, "1/00"), "a denominator of zeros is still refused");
    }

    @Test
    void aRationalIsWrittenAsItsFieldsAreHeld() {
        assertEquals("text 2/4", written(RATIONAL, r(2, 4)));
        assertEquals("text -1/3", written(RATIONAL, r(-1, 3)));
        assertEquals("text 5/1", written(RATIONAL, r(5, 1)));
        assertEquals("text 0/7", written(RATIONAL, r(0, 7)));
        assertEquals("text -9223372036854775808/9223372036854775807",
                written(RATIONAL, r(Long.MIN_VALUE, Long.MAX_VALUE)));
        BigInteger past = BigInteger.TWO.pow(70);
        assertEquals("text " + past + "/3", written(RATIONAL, new Rational(past, BigInteger.valueOf(3))));
        assertEquals("constraint MAX_LENGTH 128", written(RATIONAL, new Rational(BigInteger.TEN.pow(1_000_000),
                BigInteger.ONE)));
        assertEquals("constraint MAX_LENGTH 6", written(RationalFormat.builder().maxLength(6).build(), r(1234, 567)));
        assertEquals("constraint MIN_LENGTH 4", written(RationalFormat.builder().minLength(4).build(), r(1, 2)));
    }

    @Test
    void aRationalsBoundsAndStepAreJudgedExactly() {
        RationalFormat unit = RationalFormat.builder().min(r(0, 1)).exclusiveMax(r(1, 1)).build();
        assertEquals("value 1 over 2", read(unit, "1/2"));
        assertEquals("constraint EXCLUSIVE_MAX -1", read(unit, "2/2"));
        assertEquals("constraint MIN -1", read(unit, "-1/1000000"));
        assertEquals("constraint EXCLUSIVE_MAX -1", written(unit, r(3, 3)));
        RationalFormat thirds = RationalFormat.builder().multipleOf(r(1, 3)).build();
        assertEquals("value 2 over 6", read(thirds, "2/6"));
        assertEquals("constraint MULTIPLE_OF -1", read(thirds, "1/4"));
        assertEquals("value -7 over 3", read(thirds, "-7/3"));
        assertEquals("text 0/9", written(thirds, r(0, 9)));
        RationalFormat both = RationalFormat.builder().min(r(0, 1)).exclusiveMin(r(1, 2)).build();
        assertEquals("constraint MIN -1", read(both, "-1/2"));
        assertEquals("constraint EXCLUSIVE_MIN -1", read(both, "2/4"));
        assertThrows(IllegalArgumentException.class, () -> RationalFormat.builder().multipleOf(r(0, 1)).build());
        assertThrows(IllegalArgumentException.class, () -> RationalFormat.builder().multipleOf(r(-1, 2)).build());
        assertThrows(IllegalArgumentException.class, () -> RationalFormat.builder().min(r(1, 2)).exclusiveMax(r(2, 4))
                .build());
        assertThrows(IllegalArgumentException.class, () -> RationalFormat.builder().min(r(3, 4)).max(r(1, 2))
                .build());
        assertThrows(IllegalArgumentException.class, () -> RationalFormat.builder().exclusiveMin(r(0, 1))
                .exclusiveMax(r(1, 1)).multipleOf(r(1, 1)).build());
        RationalFormat one = RationalFormat.builder().min(r(1, 3)).max(r(2, 6)).multipleOf(r(1, 3)).build();
        assertEquals("value 1 over 3", read(one, "1/3"));
        assertThrows(IllegalArgumentException.class, () -> RationalFormat.builder().max(new Rational(
                BigInteger.TEN.pow(1_024), BigInteger.ONE)).build());
    }

    // ---- the complex number, case by case

    @Test
    void aComplexNumberIsReadWithEachPartsScale() {
        assertEquals(new Complex(new BigDecimal("3"), new BigDecimal("4")), COMPLEX.readComplex("3+4i"));
        assertEquals(new Complex(new BigDecimal("3"), new BigDecimal("-4")), COMPLEX.readComplex("3-4j"));
        assertEquals(new Complex(BigDecimal.ZERO, new BigDecimal("4")), COMPLEX.readComplex("4i"));
        assertEquals(new Complex(BigDecimal.ZERO, new BigDecimal("-2.5")), COMPLEX.readComplex("-2.5j"));
        assertEquals(new Complex(new BigDecimal("0.50"), new BigDecimal("-0.25")), COMPLEX.readComplex("0.50-0.25i"));
        assertEquals(new Complex(new BigDecimal("1E+3"), new BigDecimal("-3E-2")), COMPLEX.readComplex("1e+3-3e-2i"));
        assertEquals(new Complex(new BigDecimal("-3.5"), new BigDecimal("-2E+1")), COMPLEX.readComplex("-3.5-2e1j"));
        assertEquals(new Complex(new BigDecimal("1"), new BigDecimal("2")), COMPLEX.readComplex("[1+2i]", 1, 5));
        assertEquals(new Complex(BigDecimal.ZERO, BigDecimal.valueOf(0, 6_176)), COMPLEX.readComplex("0e-7000i"));
        assertEquals(new Complex(BigDecimal.ZERO, BigDecimal.ZERO), COMPLEX.readComplex("-0-0i"),
                "a decimal has no negative zero");
    }

    @Test
    void aComplexNumberIsRefusedAsTheGrammarAndItsComponentRefuseIt() {
        assertEquals("syntax END 3", read(COMPLEX, "3+4"));
        assertEquals("syntax END 2", read(COMPLEX, "42"), "a real number alone is no complex");
        assertEquals("syntax CHARACTER 1", read(COMPLEX, "0xFFi"));
        assertEquals("syntax CHARACTER 0", read(COMPLEX, ".5i"));
        assertEquals("syntax CHARACTER 0", read(COMPLEX, ".infi"));
        assertEquals("syntax CHARACTER 0", read(COMPLEX, "+1+2i"));
        assertEquals("syntax CHARACTER 1", read(COMPLEX, "3 +4i"));
        assertEquals("limit EXPONENT 6144 -1", read(COMPLEX, "1+1e6145i"));
        assertEquals("limit EXPONENT -6176 -1", read(COMPLEX, "1e-6177+1i"));
        assertEquals("constraint MAX_LENGTH 128", read(COMPLEX, "1+" + "1".repeat(126) + "i"));
        ComplexFormat lenient = ComplexFormat.builder().allowPlusSign(true).allowLeadingPoint(true)
                .allowSeparators(true).allowLeadingZeros(true).build();
        assertEquals(new Complex(new BigDecimal("1000"), new BigDecimal("0.5")), lenient.readComplex("+1_000+.5i"));
        assertEquals(new Complex(new BigDecimal("7"), new BigDecimal("1")), lenient.readComplex("07+01i"));
        ComplexFormat noExponent = ComplexFormat.builder().refuseExponent(true).build();
        assertEquals("syntax CHARACTER 1", read(noExponent, "1e3+1i"));
        assertEquals("syntax DECIMAL 1", read(INTEGERS, "1.5+2i"));
        assertEquals("syntax DECIMAL 3", read(INTEGERS, "1+2e3i"));
        assertEquals("syntax DECIMAL 1", read(INTEGERS, "1.0+2.5i"), "the real part first");
        assertEquals(new Complex(new BigDecimal("3"), new BigDecimal("-4")), INTEGERS.readComplex("3-4i"));
        assertEquals(0, INTEGERS.readComplex("12345678901234567890+1i").real().scale());
    }

    @Test
    void aComplexNumberIsWrittenWithBothPartsAndTheirScale() {
        Object[][] cases = {{"3", "4", "3+4i"}, {"3", "-4", "3-4i"}, {"-3", "0", "-3+0i"}, {"0", "4", "0+4i"},
            {"0.50", "-0.25", "0.50-0.25i"}, {"1E+3", "0", "1e+3+0i"}, {"1E-7", "1.23E-7", "1e-7+1.23e-7i"},
            {"0E-7000", "0.0", "0e-6176+0.0i"}, {"19.90", "-1E+2", "19.90-1e+2i"}};
        for (Object[] c : cases) {
            Complex value = new Complex(new BigDecimal((String) c[0]), new BigDecimal((String) c[1]));
            assertEquals("text " + c[2], written(COMPLEX, value), (String) c[2]);
        }
        assertEquals("text 1000+0i", written(INTEGERS, new Complex(new BigDecimal("1E+3"), BigDecimal.ZERO)));
        assertEquals("text 0.0000001+1i", written(ComplexFormat.builder().refuseExponent(true).build(),
                new Complex(new BigDecimal("1E-7"), BigDecimal.ONE)));
        assertEquals("syntax DECIMAL 1", written(INTEGERS, new Complex(new BigDecimal("1.0"), BigDecimal.ZERO)));
        assertEquals("syntax DECIMAL 3", written(INTEGERS, new Complex(BigDecimal.ONE, new BigDecimal("-2.5"))));
        assertEquals("limit EXPONENT 6144 -1", written(COMPLEX, new Complex(new BigDecimal("1E+6145"),
                BigDecimal.ZERO)));
        assertEquals("limit EXPONENT -6176 -1", written(COMPLEX, new Complex(BigDecimal.ONE,
                new BigDecimal("-1E-6177"))));
        assertEquals("constraint MAX_LENGTH 128", written(COMPLEX, new Complex(new BigDecimal(BigInteger.TEN
                .pow(1_000_000)), BigDecimal.ZERO)));
        assertEquals("constraint MAX_LENGTH 8", written(ComplexFormat.builder().maxLength(8).build(),
                new Complex(new BigDecimal("1234"), new BigDecimal("5678"))));
    }

    // ---- refusals, the sink and the surface

    @Test
    void aRefusalBoundAtConfigurationIsWhatAReadAndAWriteThrow() {
        RationalFormat rationals = RationalFormat.builder().maxLength(8).max(r(1, 1)).readRefusal(READ)
                .writeRefusal(WRITE).build();
        assertEquals("read syntax CHARACTER 3 of [1, 4)", refused(() -> rationals.readRational("[1/0]", 1, 4)));
        assertEquals("read constraint MAX_LENGTH 8 of [0, 9)", refused(() -> rationals.readRational("123/45678")));
        assertEquals("read constraint MAX -1 of [0, 3)", refused(() -> rationals.readRational("3/2")));
        assertEquals("write constraint MAX -1", refused(() -> rationals.write(new StringBuilder(), r(3, 2))));
        assertEquals("write constraint MAX_LENGTH 8", refused(() -> rationals.write(new StringBuilder(),
                r(1, 123456789))));
        ComplexFormat complexes = ComplexFormat.builder().component(Component.INTEGER).readRefusal(READ)
                .writeRefusal(WRITE).build();
        assertEquals("read syntax DECIMAL 6 of [3, 9)", refused(() -> complexes.readComplex("[[[1+2.5i]", 3, 9)));
        assertEquals("read syntax END 5 of [3, 5)", refused(() -> complexes.readComplex("[[[12]", 3, 5)));
        assertEquals("write syntax DECIMAL 1", refused(() -> complexes.write(new StringBuilder(),
                new Complex(new BigDecimal("1.5"), BigDecimal.ONE))));
        ComplexFormat decimals = ComplexFormat.builder().readRefusal(READ).writeRefusal(WRITE).build();
        assertEquals("read limit EXPONENT 6144 -1 of [0, 9)", refused(() -> decimals.readComplex("1+1e6145i")));
        assertEquals("write limit EXPONENT 6144", refused(() -> decimals.write(new StringBuilder(),
                new Complex(new BigDecimal("1E+6145"), BigDecimal.ONE))));
    }

    private static String refused(Runnable call) {
        return assertThrows(FormatWriteTest.Refused.class, call::run).getMessage();
    }

    @Test
    void aRefusedWriteHoldsNothingOfTheValueAndAWriteAppends() {
        RationalFormat bounded = RationalFormat.builder().max(r(1, 1)).build();
        NumberParserException e = assertThrows(NumberParserException.class,
                () -> bounded.write(new StringBuilder(), r(987654321, 123)));
        for (String digits : List.of("987", "654", "321", "123")) {
            assertFalse(e.getMessage().contains(digits), e.getMessage());
        }
        assertEquals(null, e.getCause());
        StringBuilder sink = new StringBuilder("[");
        RATIONAL.write(sink, r(1, 2));
        sink.append(',');
        COMPLEX.write(sink, new Complex(BigDecimal.ONE, new BigDecimal("-2")));
        assertEquals("[1/2,1-2i", sink.toString());
        assertThrows(NullPointerException.class, () -> RATIONAL.write(null, r(1, 2)));
        assertThrows(NullPointerException.class, () -> COMPLEX.write(sink, (Complex) null));
        assertThrows(NullPointerException.class, () -> ComplexFormat.builder().component(null));
    }

    @Test
    void eachFormatReadsAndWritesItsTypeByTheOneRule() {
        Set<String> rationalFormat = new HashSet<>(Set.of("Rational readRational(CharSequence)",
                "Rational readRational(CharSequence, int, int)", "Object readValue(CharSequence, RationalValue)",
                "Object readValue(CharSequence, int, int, RationalValue)", "void write(StringBuilder, Rational)",
                "void write(StringBuilder, BigInteger, BigInteger)", "void write(StringBuilder, long, long)",
                "Builder builder()", "Optional tryReadValue(CharSequence, RationalValue)",
                "Optional tryReadValue(CharSequence, int, int, RationalValue)"));
        rationalFormat.addAll(FormatWriteTest.checks("Optional Rational"));
        assertEquals(rationalFormat, FormatWriteTest.operations(RationalFormat.class, Set.of("boolean isWritable(Rational)",
                "boolean isWritable(BigInteger, BigInteger)", "boolean isWritable(long, long)")));
        Set<String> complexFormat = new HashSet<>(Set.of("Complex readComplex(CharSequence)",
                "Complex readComplex(CharSequence, int, int)", "Object readValue(CharSequence, ComplexValue)",
                "Object readValue(CharSequence, int, int, ComplexValue)", "void write(StringBuilder, Complex)",
                "void write(StringBuilder, BigDecimal, BigDecimal)", "void write(StringBuilder, long, long)",
                "Builder builder()", "Optional tryReadValue(CharSequence, ComplexValue)",
                "Optional tryReadValue(CharSequence, int, int, ComplexValue)"));
        complexFormat.addAll(FormatWriteTest.checks("Optional Complex"));
        assertEquals(complexFormat, FormatWriteTest.operations(ComplexFormat.class, Set.of("boolean isWritable(Complex)",
                "boolean isWritable(BigDecimal, BigDecimal)", "boolean isWritable(long, long)")));
        Set<String> shared = Set.of("Builder allowPlusSign(boolean)", "Builder allowSeparators(boolean)",
                "Builder allowLeadingZeros(boolean)", "Builder minLength(long)", "Builder maxLength(long)",
                "Builder readRefusal(ReadRefusal)", "Builder writeRefusal(WriteRefusal)");
        Set<String> rational = new HashSet<>(shared);
        rational.addAll(Set.of("Builder min(Rational)", "Builder exclusiveMin(Rational)", "Builder max(Rational)",
                "Builder exclusiveMax(Rational)", "Builder multipleOf(Rational)", "RationalFormat build()"));
        assertEquals(rational, surface(RationalFormat.Builder.class));
        Set<String> complex = new HashSet<>(shared);
        complex.addAll(Set.of("Builder allowLeadingPoint(boolean)", "Builder refuseExponent(boolean)",
                "Builder component(Component)", "ComplexFormat build()"));
        assertEquals(complex, surface(ComplexFormat.Builder.class));
        assertEquals(List.of("INTEGER", "DECIMAL"), Arrays.stream(Component.values()).map(Enum::name).toList());
        for (Class<?> type : List.of(RationalFormat.class, ComplexFormat.class)) {
            assertTrue(Modifier.isFinal(type.getModifiers()));
            for (Method m : type.getDeclaredMethods()) {
                assertEquals(List.of(), Arrays.stream(m.getExceptionTypes()).toList(), m.toString());
            }
        }
    }
}
