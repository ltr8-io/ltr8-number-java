package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * A {@code BigDecimal} read, and {@link NumberForms#toBigDecimal}, hold a value's exponent, the power of ten of its
 * leading digit, to decimal128's, -6,176 to 6,144, and not its digits written out, refusing one past either as the
 * limit {@link Limit#EXPONENT} with the end it is past; a {@code BigInteger} read keeps the bound on its digits written
 * out. The suite holds the texts at each end and past it; what no case states is here.
 */
class DecimalExponentTest {

    /** A refusal past the greatest exponent, and past the least. */
    private static final String ABOVE = "EXPONENT 6144";
    private static final String BELOW = "EXPONENT -6176";
    private static final Random RANDOM = new Random(6_144);

    private static NumberGrammar.Builder all() {
        return NumberGrammar.builder().allowPlusSign(true).allowLeadingPoint(true).allowSeparators(true)
                .allowRadixPrefixes(true).allowSpecialValues(true);
    }

    private static final NumberParser DEFAULT = NumberParser.builder(NumberGrammar.JSON).build();
    private static final NumberParser ALL_ON = NumberParser.builder(all().build()).build();

    /** What the raising read answers, which the ranged read with a refusal of its own must answer alike. */
    private static String decimal(NumberParser parser, String text) {
        String raised;
        try {
            raised = "read " + parser.parseBigDecimal(text).toString();
        } catch (NumberConstraintException e) {
            raised = e.constraint().name();
        } catch (NumberLimitException e) {
            assertEquals(-1, e.index());
            raised = e.limit() + " " + e.bound();
        }
        String[] told = {null};
        String buffer = "[" + text + "]";
        BigDecimal value = Parsers.builderOf(parser).bigDecimalRefusal(NumberRefusal.of(
                (t, b, e, reason, index) -> {
                    told[0] = reason.name();
                    return null;
                }, (t, b, e, constraint, bound) -> {
                    told[0] = constraint.name();
                    return null;
                }, (t, b, e, limit, bound, index) -> {
                    told[0] = limit + " " + bound + (index < 0 ? "" : " at " + index);
                    return null;
                })).build().parseBigDecimal(buffer, 1, 1 + text.length());
        assertEquals(raised, told[0] != null ? told[0] : "read " + value, text);
        return raised;
    }

    private static String read(String text) {
        return "read " + new BigDecimal(text);
    }

    private static BigDecimal toBigDecimal(String text) {
        return NumberForms.toBigDecimal((NumberForm.FloatForm) TestGrammars.ALL_ON.parse(text));
    }

    private static String converted(String text) {
        try {
            return "read " + toBigDecimal(text);
        } catch (NumberLimitException e) {
            assertEquals(-1, e.index());
            return e.limit() + " " + e.bound();
        }
    }

    @Test
    void decimal128sGreatestAndLeastExponentAreRead() {
        for (String text : List.of("1e6144", "-1e6144", "9.99e6144", "10e6143", "0.1e6145", "1e-6143", "-1e-6143",
                "1e-6144", "1e-6176", "-1e-6176", "1.5e-6176", "10e-6177", "0.1e-6175")) {
            assertEquals(read(text), decimal(DEFAULT, text));
            assertEquals(new BigDecimal(text), toBigDecimal(text));
        }
        String widest = "9." + "9".repeat(1_000) + "e6144";
        assertEquals(read(widest), decimal(NumberParser.builder(all().maxLength(1_024).build()).build(), widest));
    }

    @Test
    void anExponentPastEitherIsRefusedForIt() {
        for (String text : List.of("1e6145", "-1e6145", "10e6144", "0.1e6146", "1e-6177", "-1e-6177", "9.99e-6177",
                "0.1e-6176", "1e9007199254740993", "-1e-9007199254740993", "1e18446744073709551617",
                "1e99999999999999999999999999")) {
            assertEquals(text.contains("e-") ? BELOW : ABOVE, decimal(DEFAULT, text));
            assertEquals(text.contains("e-") ? BELOW : ABOVE, converted(text));
        }
        NumberLimitException e = assertThrows(NumberLimitException.class, () -> DEFAULT.parseBigDecimal("1e6145"));
        assertEquals(Limit.EXPONENT, e.limit());
        assertEquals(6_144, e.bound());
        assertEquals(-1, e.index());
        assertEquals("the value's exponent is past 6144, the end of decimal128's range, -6176 to 6144", e.getMessage());
        assertEquals(-6_176, assertThrows(NumberLimitException.class, () -> DEFAULT.parseBigDecimal("1e-6177")).bound());
    }

    @Test
    void aFormPastEitherIsRefusedAsTheReadRefusesItsText() {
        for (String text : List.of("1e6145", "1e-6177")) {
            NumberLimitException read = assertThrows(NumberLimitException.class, () -> DEFAULT.parseBigDecimal(text));
            NumberLimitException converted = assertThrows(NumberLimitException.class, () -> toBigDecimal(text));
            assertEquals(Limit.EXPONENT, converted.limit());
            assertEquals(text.contains("e-") ? -6_176 : 6_144, converted.bound());
            assertEquals(-1, converted.index());
            assertEquals(read.getMessage(), converted.getMessage());
        }
        assertEquals(new BigDecimal("1e6144"), toBigDecimal("1e6144"));
        assertEquals(new BigDecimal("1e-6176"), toBigDecimal("1e-6176"));
        assertEquals(BigDecimal.ZERO, toBigDecimal("0e99999999999"));
        assertEquals(BigDecimal.valueOf(0, 6_176), toBigDecimal("0e-99999999999"));
    }

    /** The bound on digits written out is gone for a decimal: these were each refused for it. */
    @Test
    void aDecimalIsReadWhateverItsDigitsWrittenOut() {
        for (String text : List.of("1e128", "1e200", "-1e-200", "1e1024", "1e-1024", "1e4932", "12e127", "1.2e-127")) {
            assertEquals(read(text), decimal(DEFAULT, text));
            assertEquals(new BigDecimal(text), toBigDecimal(text));
        }
        NumberParser five = NumberParser.builder(all().maxLength(5).build()).build();
        assertEquals(read("1e999"), decimal(five, "1e999"));
        assertEquals("MAX_LENGTH", decimal(five, "1e6145"));
        assertEquals(read("1E+6144"), decimal(ALL_ON, "+1e6_144"));
        assertEquals(ABOVE, decimal(ALL_ON, "+1e6_145"));
        assertEquals(read("1e-6176"), decimal(ALL_ON, ".1e-6_175"));
        assertEquals(BELOW, decimal(ALL_ON, ".1e-6_176"));
    }

    /** A zero's exponent is held to decimal128's for a zero, 0 at most and -6,176 at least, as decimal128 holds it. */
    @Test
    void aZeroIsReadWhateverItsExponent() {
        for (String text : List.of("0e9007199254740993", "-0e9007199254740993", "0e6145", "0.000e99999999999")) {
            assertEquals("read 0", decimal(DEFAULT, text));
            assertEquals(BigDecimal.ZERO, toBigDecimal(text));
        }
        for (String text : List.of("0e-6177", "-0e-9007199254740993", "0.000e-6174", "-0.0e-99999999999")) {
            assertEquals("read 0E-6176", decimal(DEFAULT, text));
            assertEquals(BigDecimal.valueOf(0, 6_176), toBigDecimal(text));
        }
        assertEquals("read 0E-6176", decimal(DEFAULT, "0e-6176"));
        assertEquals("read 0E-6175", decimal(DEFAULT, "0.000e-6172"));
    }

    @Test
    void theExponentIsJudgedAfterTheLengthAndBeforeTheBounds() {
        NumberParser bounded = NumberParser.builder(NumberGrammar.JSON).min(BigDecimal.ZERO).max(BigDecimal.TEN)
                .multipleOf(new BigDecimal("3")).build();
        assertEquals(ABOVE, decimal(bounded, "1e6145"));
        assertEquals(ABOVE, decimal(bounded, "-1e6145"));
        assertEquals(BELOW, decimal(bounded, "1e-6177"));
        assertEquals("MAX", decimal(bounded, "1e6144"));
        assertEquals("MIN", decimal(bounded, "-1e6144"));
        assertEquals("MULTIPLE_OF", decimal(bounded, "1e-6176"));
        assertEquals("MAX_LENGTH", decimal(NumberParser.builder(all().maxLength(5).build()).build(), "1e-6177"));
    }

    @Test
    void anIntegerKeepsTheBoundOnItsDigitsWrittenOut() {
        NumberParser integral = NumberParser.builder(NumberGrammar.JSON).allowIntegralDecimals(true).build();
        assertEquals(BigInteger.TEN.pow(127), integral.parseBigInteger("1e127"));
        for (String text : List.of("1e128", "1e129", "-1e129", "1e200", "1e6144")) {
            assertEquals(Constraint.MAX_LENGTH,
                    assertThrows(NumberConstraintException.class, () -> integral.parseBigInteger(text)).constraint());
        }
        assertEquals("the integer has more digits than maxLength, 128, when written out",
                assertThrows(NumberConstraintException.class, () -> integral.parseBigInteger("1e129")).getMessage());
    }

    /** Texts made at random about each end, against the exponent of the leading digit of the JDK's own value. */
    @Test
    void theExponentIsThatOfTheLeadingDigitOfTheValue() {
        NumberParser parser = NumberParser.builder(all().maxLength(64).build()).build();
        int[] answered = new int[2];
        for (int i = 0; i < 20_000; i++) {
            String whole = RANDOM.nextInt(3) == 0 ? "0" : String.valueOf(1 + RANDOM.nextInt(999_999));
            String fraction = RANDOM.nextBoolean() ? "" : "." + "0".repeat(RANDOM.nextInt(6))
                    + RANDOM.nextInt(RANDOM.nextBoolean() ? 1 : 1_000);
            int end = RANDOM.nextBoolean() ? 6_144 : -6_176;
            String text = (RANDOM.nextBoolean() ? "-" : "") + whole + fraction + "e" + (end + RANDOM.nextInt(-12, 13));
            BigDecimal value = new BigDecimal(text);
            long leading = value.precision() - (long) value.scale() - 1;
            boolean read = value.signum() == 0 || leading >= -6_176 && leading <= 6_144;
            String expected = !read ? leading > 0 ? ABOVE : BELOW : value.signum() != 0 ? "read " + value
                    : "read " + BigDecimal.valueOf(0, Math.min(6_176, Math.max(0, value.scale())));
            assertEquals(expected, decimal(parser, text), text);
            answered[read ? 0 : 1]++;
        }
        assertTrue(answered[0] > 5_000 && answered[1] > 5_000, () -> answered[0] + " read, " + answered[1] + " refused");
    }

    /** A form a program builds is held to the digits a grammar's text has, besides the exponent. */
    @Test
    void aFormsDigitsAreHeldToTheMostATextHas() {
        NumberForm.FloatForm most = new NumberForm.FloatForm(Optional.empty(), Optional.of("1"),
                Optional.of("0".repeat(1_023)), Optional.empty());
        assertEquals(1_024, NumberForms.toBigDecimal(most).precision());
        NumberForm.FloatForm built = new NumberForm.FloatForm(Optional.empty(), Optional.of("1"),
                Optional.of("0".repeat(1_024)), Optional.empty());
        assertEquals("the form has more than 1024 digits",
                assertThrows(ArithmeticException.class, () -> NumberForms.toBigDecimal(built)).getMessage());
        NumberForm.FloatForm wide = new NumberForm.FloatForm(Optional.empty(), Optional.of("1".repeat(1_024)),
                Optional.of("5"), Optional.empty());
        assertThrows(ArithmeticException.class, () -> NumberForms.toBigDecimal(wide));
        for (Optional<NumberForm.Sign> sign : List.of(Optional.<NumberForm.Sign>empty(),
                Optional.of(NumberForm.Sign.MINUS))) {
            NumberForm.FloatForm past = new NumberForm.FloatForm(Optional.empty(), Optional.of("1"),
                    Optional.of("0".repeat(1_024)), Optional.of(new NumberForm.ExponentPart(sign, "9999")));
            assertEquals(ArithmeticException.class,
                    assertThrows(RuntimeException.class, () -> NumberForms.toBigDecimal(past)).getClass());
        }
    }

    /** The digits counted are the form's own: its leading zeros, and no {@code 0} written before a fraction it holds. */
    @Test
    void aFormsDigitsAreTheDigitsItHolds() {
        NumberForm.FloatForm fraction = new NumberForm.FloatForm(Optional.empty(), Optional.empty(),
                Optional.of("1".repeat(1_024)), Optional.empty());
        assertEquals(1_024, NumberForms.toBigDecimal(fraction).precision());
        NumberForm.FloatForm longer = new NumberForm.FloatForm(Optional.of(NumberForm.Sign.MINUS), Optional.empty(),
                Optional.of("1".repeat(1_025)), Optional.empty());
        ArithmeticException tooMany = assertThrows(ArithmeticException.class, () -> NumberForms.toBigDecimal(longer));
        assertEquals(ArithmeticException.class, tooMany.getClass());
        assertEquals("the form has more than 1024 digits", tooMany.getMessage());
        NumberForm.FloatForm zeros = new NumberForm.FloatForm(Optional.empty(), Optional.of("0".repeat(1_023) + "1"),
                Optional.empty(), Optional.empty());
        assertEquals(BigDecimal.ONE, NumberForms.toBigDecimal(zeros));
        NumberForm.FloatForm moreZeros = new NumberForm.FloatForm(Optional.empty(),
                Optional.of("0".repeat(1_024) + "1"), Optional.empty(), Optional.empty());
        assertThrows(ArithmeticException.class, () -> NumberForms.toBigDecimal(moreZeros));
        NumberForm.FloatForm separated = new NumberForm.FloatForm(Optional.empty(), Optional.empty(),
                Optional.of("1_".repeat(1_023) + "1"), Optional.empty());
        assertEquals(1_024, NumberForms.toBigDecimal(separated).precision());
    }

    /**
     * The two values farthest apart that a read answers: the greatest, and the one whose last digit is the least a text
     * of the bound reaches, its leading digit at the least exponent. Their sum has 12,442 digits under the default
     * bound and 13,338 under the greatest, and takes microseconds. Without the range, {@code 1e999999999} and 1 make a
     * sum of a billion digits.
     */
    @Test
    void theSlowestSumOfTwoDecimalsReadIsSoonMade() {
        NumberParser widest = NumberParser.builder(NumberGrammar.builder().maxLength(1_024).build()).build();
        BigDecimal large = DEFAULT.parseBigDecimal("9e6144");
        BigDecimal small = DEFAULT.parseBigDecimal("9".repeat(122) + "e-6297");
        BigDecimal least = widest.parseBigDecimal("9".repeat(1_018) + "e-7193");
        assertEquals("MAX_LENGTH", decimal(DEFAULT, "9".repeat(123) + "e-6298"));
        assertEquals(BELOW, decimal(DEFAULT, "9".repeat(122) + "e-6298"));
        assertEquals("MAX_LENGTH", decimal(widest, "9".repeat(1_019) + "e-7194"));
        assertEquals(BELOW, decimal(widest, "9".repeat(1_018) + "e-7194"));
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            for (int i = 0; i < 1_000; i++) {
                assertEquals(12_442, large.add(small).precision());
                assertEquals(13_338, large.add(least).precision());
            }
        });
    }
}
