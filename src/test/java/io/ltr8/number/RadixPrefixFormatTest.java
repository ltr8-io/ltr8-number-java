package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Random;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * {@code allowRadixPrefixes} of {@link FloatFormat}, {@link DecimalFormat}, {@link ComplexFormat} and
 * {@link RationalFormat}, by the hub's README: a based integer is read by the float and the decimal formats to its
 * value, rounded once to a float's width, and is no part of a {@code complex} or a {@code rational}; no write of a value
 * writes a prefix, where the write of a text writes the text as given; and off, as it is until given, the formats read as
 * without it.
 */
class RadixPrefixFormatTest {

    private static final FloatFormat DOUBLES = FloatFormat.builder().allowRadixPrefixes(true).build();
    private static final FloatFormat FLOATS = FloatFormat.builder().width(FloatFormat.Width.BINARY32)
            .allowRadixPrefixes(true).build();
    private static final DecimalFormat DECIMALS = DecimalFormat.builder().allowRadixPrefixes(true).build();

    private static NumberSyntaxException syntax(Supplier<?> read) {
        return assertThrows(NumberSyntaxException.class, read::get);
    }

    private static void refused(Reason reason, int index, Supplier<?> read) {
        NumberSyntaxException e = syntax(read);
        assertEquals(reason, e.reason());
        assertEquals(index, e.index());
    }

    @Test
    void theSwitchIsOffUntilGivenAndEachFormatReadsItBack() {
        assertFalse(FloatFormat.STANDARD.allowRadixPrefixes());
        assertFalse(DecimalFormat.STANDARD.allowRadixPrefixes());
        assertFalse(ComplexFormat.STANDARD.allowRadixPrefixes());
        assertFalse(RationalFormat.STANDARD.allowRadixPrefixes());
        assertTrue(DOUBLES.allowRadixPrefixes());
        assertTrue(DECIMALS.allowRadixPrefixes());
        assertTrue(ComplexFormat.builder().allowRadixPrefixes(true).build().allowRadixPrefixes());
        assertTrue(RationalFormat.builder().allowRadixPrefixes(true).build().allowRadixPrefixes());
        FloatFormat.Builder builder = FloatFormat.builder().allowRadixPrefixes(true);
        FloatFormat built = builder.build();
        builder.allowRadixPrefixes(false);
        assertTrue(built.allowRadixPrefixes(), "a builder changed after does not change a format");
    }

    @Test
    void withoutTheSwitchABasedIntegerIsRefusedAtItsPrefix() {
        refused(Reason.CHARACTER, 1, () -> FloatFormat.STANDARD.readDouble("0x10"));
        refused(Reason.CHARACTER, 1, () -> DecimalFormat.STANDARD.readBigDecimal("0x10"));
        refused(Reason.CHARACTER, 2, () -> FloatFormat.STANDARD.readDouble("-0b1"));
    }

    @Test
    void aBasedIntegerIsReadToItsValue() {
        assertEquals(16.0, DOUBLES.readDouble("0x10"));
        assertEquals(15.0, DOUBLES.readDouble("0o17"));
        assertEquals(5.0, DOUBLES.readDouble("0b101"));
        assertEquals(-16.0, DOUBLES.readDouble("-0x10"));
        assertEquals(Double.doubleToRawLongBits(-0.0), Double.doubleToRawLongBits(DOUBLES.readDouble("-0x0")),
                "a zero of the text's sign");
        assertEquals(255f, FLOATS.readFloat("0xff"));
        assertEquals(new BigDecimal("16"), DECIMALS.readBigDecimal("0x10"));
        assertEquals(0, DECIMALS.readBigDecimal("0x10").scale(), "an integer of any radix is of exponent 0");
        assertEquals(new BigDecimal("-5"), DECIMALS.readBigDecimal("-0b101"));
        assertEquals("0x10", DECIMALS.readString("0x10"), "a text read as given");
    }

    @Test
    void aHexadecimalDigitEIsNoExponent() {
        assertEquals(485.0, DOUBLES.readDouble("0x1e5"));
        assertEquals(485f, FLOATS.readFloat("0x1e5"));
        assertEquals(new BigDecimal("485"), DECIMALS.readBigDecimal("0x1e5"));
        assertEquals(new BigDecimal("485"), DecimalFormat.builder().allowRadixPrefixes(true).refuseExponent(true)
                .build().readBigDecimal("0x1e5"), "refuseExponent refuses no hexadecimal digit");
    }

    @Test
    void aPrefixStandsAloneAtTheStartAndTakesSeparatorsAndSignsAsTheSwitchesSay() {
        DecimalFormat zeros = DecimalFormat.builder().allowRadixPrefixes(true).allowLeadingZeros(true).build();
        refused(Reason.CHARACTER, 2, () -> zeros.readBigDecimal("00x1F"));
        refused(Reason.CHARACTER, 3, () -> zeros.readBigDecimal("-00x1F"));
        refused(Reason.CHARACTER, 2, () -> FloatFormat.builder().allowRadixPrefixes(true).allowLeadingZeros(true)
                .build().readDouble("00b1"));
        FloatFormat separated = FloatFormat.builder().allowRadixPrefixes(true).allowSeparators(true).build();
        assertEquals(31.0, separated.readDouble("0x1_F"));
        refused(Reason.CHARACTER, 2, () -> separated.readDouble("0x_1F"));
        refused(Reason.CHARACTER, 0, () -> DOUBLES.readDouble("+0x1"));
        assertEquals(1.0, FloatFormat.builder().allowRadixPrefixes(true).allowPlusSign(true).build().readDouble("+0x1"));
        refused(Reason.CHARACTER, 1, () -> DOUBLES.readDouble("0X1"));
        refused(Reason.END, 2, () -> DOUBLES.readDouble("0x"));
        refused(Reason.CHARACTER, 3, () -> DOUBLES.readDouble("0x1p0"), "a hex float is no number");
    }

    private static void refused(Reason reason, int index, Supplier<?> read, String why) {
        NumberSyntaxException e = syntax(read);
        assertEquals(reason, e.reason(), why);
        assertEquals(index, e.index(), why);
    }

    @Test
    void theBoundsOnDigitsHoldNoBasedInteger() {
        assertEquals(new BigDecimal("4660"), DecimalFormat.builder().allowRadixPrefixes(true).maxIntegerDigits(3)
                .build().readBigDecimal("0x1234"));
        assertEquals(4660.0, FloatFormat.builder().allowRadixPrefixes(true).maxIntegerDigits(3).build()
                .readDouble("0x1234"));
    }

    @Test
    void aBasedIntegerPastAFloatRoundsToAnInfinityWhereTheFormatReadsOneAndIsRefusedElsewhere() {
        String past = "0x" + "f".repeat(257);
        FloatFormat infinities = FloatFormat.builder().allowRadixPrefixes(true).allowInfinity(true).maxLength(1024)
                .build();
        assertEquals(Double.POSITIVE_INFINITY, infinities.readDouble(past));
        assertEquals(Double.NEGATIVE_INFINITY, infinities.readDouble("-" + past));
        NumberConstraintException e = assertThrows(NumberConstraintException.class, () -> FloatFormat.builder()
                .allowRadixPrefixes(true).maxLength(1024).build().readDouble(past));
        assertEquals(Constraint.REFUSE_OVERFLOW, e.constraint());
        assertThrows(NumberConstraintException.class, () -> FloatFormat.builder().allowRadixPrefixes(true)
                .allowInfinity(true).refuseOverflow(true).maxLength(1024).build().readDouble(past));
        assertEquals(Float.POSITIVE_INFINITY, FloatFormat.builder().width(FloatFormat.Width.BINARY32)
                .allowRadixPrefixes(true).allowInfinity(true).build().readFloat("0x" + "f".repeat(33)));
    }

    /**
     * Based integers past 63 bits whose float rounded once differs from the float of their double, in each base. The
     * bits are worked by hand: 2^64 + 2^40 + 2^4 is past the halfway point of 2^64 and its next float, by 2^4, and its
     * double, which drops the 2^4, is that point and rounds to the even 2^64. 2^66 + 2^43 + 2^42 - 2^6 is short of the
     * halfway point above 2^66 + 2^43, and its double is that point, which rounds to the even 2^66 + 2^44.
     */
    @Test
    void aBinary32IsRoundedOnceAndNotThroughADouble() {
        assertEquals(0x5f800001, Float.floatToRawIntBits(FLOATS.readFloat("0x10000010000000010")), "2^64 + 2^40 + 2^4");
        assertEquals(0x60800001, Float.floatToRawIntBits(FLOATS.readFloat("0o10000000277777777777700")),
                "2^66 + 2^43 + 2^42 - 2^6");
        assertEquals(0x62800001, Float.floatToRawIntBits(FLOATS.readFloat(
                "0b10000000000000000000000010000000000000000000000000000000000010000000000")), "2^70 + 2^46 + 2^10");
        assertEquals(0xf1800001, Float.floatToRawIntBits(FLOATS.readFloat("-0x10000010000000010000000000")),
                "-(2^100 + 2^76 + 2^40)");
        assertEquals(0x5f800000, Float.floatToRawIntBits((float) DOUBLES.readDouble("0x10000010000000010")),
                "the float of the double is another");
    }

    @Test
    void aWriteOfAValueWritesNoPrefix() {
        StringBuilder sink = new StringBuilder();
        DOUBLES.write(sink, DOUBLES.readDouble("0x10"));
        assertEquals("16", sink.toString());
        sink.setLength(0);
        DECIMALS.write(sink, DECIMALS.readBigDecimal("0x1e5"));
        assertEquals("485", sink.toString());
        sink.setLength(0);
        FLOATS.write(sink, FLOATS.readFloat("0b11"));
        assertEquals("3", sink.toString());
        sink.setLength(0);
        DECIMALS.write(sink, "0x10");
        assertEquals("0x10", sink.toString(), "a text the format reads is written as given");
    }

    @Test
    void aFloatFormatTakesNoRadixPrefixesBesideHexFloats() {
        assertThrows(IllegalArgumentException.class, () -> FloatFormat.builder().allowRadixPrefixes(true)
                .allowHexFloats(true).build());
        assertEquals(1.0, FloatFormat.builder().allowHexFloats(true).build().readDouble("0x1p0"));
    }

    @Test
    void aBasedIntegerIsNoPartOfAComplexOrARational() {
        ComplexFormat complexes = ComplexFormat.builder().allowRadixPrefixes(true).build();
        RationalFormat rationals = RationalFormat.builder().allowRadixPrefixes(true).build();
        for (String text : new String[] {"0x1F", "0x1F+2i", "1+0x2i", "0b1i", "-0o7"}) {
            NumberSyntaxException without = syntax(() -> ComplexFormat.STANDARD.readComplex(text));
            for (NumberSyntaxException with : new NumberSyntaxException[] {syntax(() -> complexes.readComplex(text)),
                    syntax(() -> complexes.readComplex(text, 0, text.length()))}) {
                assertEquals(without.reason(), with.reason(), text);
                assertEquals(without.index(), with.index(), text);
            }
            assertFalse(complexes.isValid(text), text);
        }
        refused(Reason.CHARACTER, 1, () -> complexes.readComplex("0x1F"));
        for (String text : new String[] {"0x1/2", "1/0x2", "0b1/1", "-0o7/3"}) {
            NumberSyntaxException without = syntax(() -> RationalFormat.STANDARD.readRational(text));
            for (NumberSyntaxException with : new NumberSyntaxException[] {syntax(() -> rationals.readRational(text)),
                    syntax(() -> rationals.readRational(text, 0, text.length()))}) {
                assertEquals(without.reason(), with.reason(), text);
                assertEquals(without.index(), with.index(), text);
            }
            assertFalse(rationals.isValid(text), text);
        }
        assertEquals(new Complex(new BigDecimal("3"), new BigDecimal("4")), complexes.readComplex("3+4i"));
    }

    /**
     * Generated based texts, of each radix, signed or not, with separators, up to 1,022 digits, held to a model: the
     * {@code BigInteger} of the digits in the base, negated by the sign, and then a {@code BigDecimal} of it, or the
     * {@code double} or {@code float} nearest it, ties to even, an infinity past the greatest, and a zero of the sign.
     */
    @Test
    void basedTextsAreReadAsTheirIntegerRoundedOnce() {
        FloatFormat doubles = FloatFormat.builder().allowRadixPrefixes(true).allowSeparators(true).allowPlusSign(true)
                .allowInfinity(true).maxLength(1024).build();
        FloatFormat floats = FloatFormat.builder().width(FloatFormat.Width.BINARY32).allowRadixPrefixes(true)
                .allowSeparators(true).allowPlusSign(true).allowInfinity(true).maxLength(1024).build();
        DecimalFormat decimals = DecimalFormat.builder().allowRadixPrefixes(true).allowSeparators(true)
                .allowPlusSign(true).maxLength(1024).build();
        Random random = new Random(20261230L);
        int[] radixes = {16, 8, 2};
        String[] prefixes = {"0x", "0o", "0b"};
        for (int n = 0; n < 20_000; n++) {
            int which = random.nextInt(3);
            int radix = radixes[which];
            int length = 1 + random.nextInt(random.nextInt(10) == 0 ? 1_000 : 40);
            StringBuilder digits = new StringBuilder();
            StringBuilder text = new StringBuilder();
            String sign = switch (random.nextInt(3)) {
                case 0 -> "-";
                case 1 -> "+";
                default -> "";
            };
            text.append(sign).append(prefixes[which]);
            for (int i = 0; i < length; i++) {
                // Runs of the greatest digit and of zeros, so that halfway points and their neighbours are reached.
                int kind = random.nextInt(4);
                char d = Character.forDigit(kind == 0 ? radix - 1 : kind == 1 ? 0 : random.nextInt(radix), radix);
                if (random.nextInt(9) == 0 && random.nextBoolean()) {
                    d = Character.toUpperCase(d);
                }
                digits.append(d);
                text.append(d);
                if (i + 1 < length && random.nextInt(15) == 0) {
                    text.append('_');
                }
            }
            if (text.length() > 1024) {
                continue;
            }
            String t = text.toString();
            BigInteger magnitude = new BigInteger(digits.toString(), radix);
            boolean negative = sign.equals("-");
            BigInteger value = negative ? magnitude.negate() : magnitude;
            double d = magnitude.doubleValue();
            float f = magnitude.floatValue();
            assertEquals(Double.doubleToRawLongBits(negative ? -d : d), Double.doubleToRawLongBits(doubles.readDouble(t)),
                    t);
            assertEquals(Float.floatToRawIntBits(negative ? -f : f), Float.floatToRawIntBits(floats.readFloat(t)), t);
            assertEquals(new BigDecimal(value), decimals.readBigDecimal(t), t);
        }
    }
}
