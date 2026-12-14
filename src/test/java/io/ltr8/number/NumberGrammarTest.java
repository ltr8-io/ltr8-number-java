package io.ltr8.number;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import static io.ltr8.number.TestGrammars.ALL_ON;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NumberGrammarTest {

    private static Optional<NumberForm> parse(String text) {
        return ALL_ON.tryParse(text);
    }

    private static void assertNoMatch(String text) {
        assertTrue(parse(text).isEmpty(), () -> "expected '" + text + "' not to match the number grammar");
    }

    // ── Integers ─────────────────────────────────────────────────────────

    private static BigDecimal toBigDecimal(String text) {
        return NumberForms.toBigDecimal((NumberForm.FloatForm) ALL_ON.tryParse(text).orElseThrow());
    }

    /** A form holds no limit, so its value is held to the greatest there is, whichever grammar read it. */
    @Test
    void aFormsValueOfMoreThanTheMostDigitsIsArithmeticNotAFormError() {
        for (String text : List.of("1e1024", "-1e-1024", "0e-1024", "12e1023", "1.2e-1023", "1e2147483649",
                "1.5e-2147483648", "1e9007199254740993")) {
            assertEquals("the value has more than 1024 digits when written out",
                    assertThrows(ArithmeticException.class, () -> toBigDecimal(text), text).getMessage());
        }
        for (String text : List.of("1e1023", "-1e-1023", "0e-1023", "12e1022", "1.2e-1022", "-1.50e3", "0.00")) {
            assertEquals(new BigDecimal(text), toBigDecimal(text));
        }
        assertEquals(BigDecimal.ZERO, toBigDecimal("-0.0e2147483649"));
        assertEquals(new BigDecimal("0.0"), toBigDecimal("0.00e1"));
        NumberForm.FloatForm built = new NumberForm.FloatForm(Optional.empty(), Optional.of("1"),
                Optional.of("0".repeat(1_024)), Optional.empty());
        assertThrows(ArithmeticException.class, () -> NumberForms.toBigDecimal(built));
        NumberForm.FloatForm wide = new NumberForm.FloatForm(Optional.empty(), Optional.of("1".repeat(1_024)),
                Optional.of("5"), Optional.empty());
        assertThrows(ArithmeticException.class, () -> NumberForms.toBigDecimal(wide));
    }

    @Test
    void plainInteger() {
        NumberForm.IntegerForm f = assertInstanceOf(NumberForm.IntegerForm.class, parse("42").orElseThrow());
        assertTrue(f.sign().isEmpty());
        assertEquals("42", f.digits());
    }

    @Test
    void singleZeroIsValid() {
        NumberForm.IntegerForm f = assertInstanceOf(NumberForm.IntegerForm.class, parse("0").orElseThrow());
        assertEquals("0", f.digits());
    }

    @Test
    void signedIntegers() {
        NumberForm.IntegerForm plus = assertInstanceOf(NumberForm.IntegerForm.class, parse("+42").orElseThrow());
        assertEquals(NumberForm.Sign.PLUS, plus.sign().orElseThrow());
        NumberForm.IntegerForm minus = assertInstanceOf(NumberForm.IntegerForm.class, parse("-42").orElseThrow());
        assertEquals(NumberForm.Sign.MINUS, minus.sign().orElseThrow());
    }

    @Test
    void underscoreSeparatedInteger() {
        NumberForm.IntegerForm f = assertInstanceOf(NumberForm.IntegerForm.class, parse("1_000_000").orElseThrow());
        assertEquals("1_000_000", f.digits());
    }

    @Test
    void leadingZeroIsRejected() {
        assertNoMatch("007");
        assertNoMatch("00");
        assertNoMatch("01");
    }

    @Test
    void doubleUnderscoreIsRejected() {
        assertNoMatch("1__000");
    }

    @Test
    void trailingUnderscoreIsRejected() {
        assertNoMatch("100_");
    }

    // ── Based integers ───────────────────────────────────────────────────

    @Test
    void hexInteger() {
        NumberForm.BasedIntegerForm f = assertInstanceOf(NumberForm.BasedIntegerForm.class, parse("0xFF").orElseThrow());
        assertEquals(NumberForm.BasedIntegerForm.Radix.HEX, f.radix());
        assertEquals("FF", f.digits());
    }

    @Test
    void hexDigitsAllowMixedCase() {
        NumberForm.BasedIntegerForm f = assertInstanceOf(NumberForm.BasedIntegerForm.class, parse("0xFf1a").orElseThrow());
        assertEquals("Ff1a", f.digits());
    }

    @Test
    void hexPrefixMustBeLowercase() {
        assertNoMatch("0XFF");
    }

    @Test
    void octalInteger() {
        NumberForm.BasedIntegerForm f = assertInstanceOf(NumberForm.BasedIntegerForm.class, parse("0o755").orElseThrow());
        assertEquals(NumberForm.BasedIntegerForm.Radix.OCTAL, f.radix());
        assertEquals("755", f.digits());
    }

    @Test
    void binaryInteger() {
        NumberForm.BasedIntegerForm f = assertInstanceOf(NumberForm.BasedIntegerForm.class, parse("0b1010").orElseThrow());
        assertEquals(NumberForm.BasedIntegerForm.Radix.BINARY, f.radix());
        assertEquals("1010", f.digits());
    }

    @Test
    void signedBasedInteger() {
        NumberForm.BasedIntegerForm f = assertInstanceOf(NumberForm.BasedIntegerForm.class, parse("-0x1A").orElseThrow());
        assertEquals(NumberForm.Sign.MINUS, f.sign().orElseThrow());
    }

    @Test
    void blockchainAddressShapedHexMatches() {
        // A hex-shaped identifier is a based integer: the grammar knows nothing of what the digits stand for.
        assertTrue(parse("0x71C7656EC7ab88b098defB751B7401B5f6d8976F").isPresent());
    }

    @Test
    void basedIntegerRequiresAtLeastOneDigit() {
        assertNoMatch("0x");
        assertNoMatch("0o");
        assertNoMatch("0b");
    }

    // ── Floats ───────────────────────────────────────────────────────────

    @Test
    void simpleFloat() {
        NumberForm.FloatForm f = assertInstanceOf(NumberForm.FloatForm.class, parse("1.5").orElseThrow());
        assertEquals("1", f.integerPart().orElseThrow());
        assertEquals("5", f.fractionDigits().orElseThrow());
        assertTrue(f.exponent().isEmpty());
    }

    @Test
    void leadingDotFloat() {
        NumberForm.FloatForm f = assertInstanceOf(NumberForm.FloatForm.class, parse(".5").orElseThrow());
        assertTrue(f.integerPart().isEmpty());
        assertEquals("5", f.fractionDigits().orElseThrow());
    }

    @Test
    void floatWithExponent() {
        NumberForm.FloatForm f = assertInstanceOf(NumberForm.FloatForm.class, parse("6.02e23").orElseThrow());
        assertEquals("6", f.integerPart().orElseThrow());
        assertEquals("02", f.fractionDigits().orElseThrow());
        NumberForm.ExponentPart exp = f.exponent().orElseThrow();
        assertTrue(exp.sign().isEmpty());
        assertEquals("23", exp.digits());
    }

    @Test
    void negativeExponentWithSign() {
        NumberForm.FloatForm f = assertInstanceOf(NumberForm.FloatForm.class, parse("-2e-3").orElseThrow());
        assertEquals(NumberForm.Sign.MINUS, f.sign().orElseThrow());
        assertTrue(f.fractionDigits().isEmpty());
        NumberForm.ExponentPart exp = f.exponent().orElseThrow();
        assertEquals(NumberForm.Sign.MINUS, exp.sign().orElseThrow());
        assertEquals("3", exp.digits());
    }

    @Test
    void exponentUppercaseEAllowed() {
        assertTrue(parse("1E10").isPresent());
    }

    @Test
    void signedZeroFloatsPreserveSign() {
        NumberForm.FloatForm plus = assertInstanceOf(NumberForm.FloatForm.class, parse("+0.0").orElseThrow());
        assertEquals(NumberForm.Sign.PLUS, plus.sign().orElseThrow());
        NumberForm.FloatForm minus = assertInstanceOf(NumberForm.FloatForm.class, parse("-0.0").orElseThrow());
        assertEquals(NumberForm.Sign.MINUS, minus.sign().orElseThrow());
    }

    @Test
    void integerPartWithExponentNoDot() {
        NumberForm.FloatForm f = assertInstanceOf(NumberForm.FloatForm.class, parse("1e10").orElseThrow());
        assertEquals("1", f.integerPart().orElseThrow());
        assertTrue(f.fractionDigits().isEmpty());
        assertEquals("10", f.exponent().orElseThrow().digits());
    }

    @Test
    void trailingDotWithNoDigitsIsRejected() {
        // RFC 8259 §6: a digit must follow the decimal point.
        assertNoMatch("5.");
    }

    @Test
    void secondDotIsRejected() {
        assertNoMatch("1.2.3");
    }

    // ── Special values ───────────────────────────────────────────────────

    @Test
    void infinityForms() {
        assertEquals(NumberForm.SpecialValueForm.Kind.INFINITY,
                ((NumberForm.SpecialValueForm) parse(".inf").orElseThrow()).kind());
        assertEquals(NumberForm.SpecialValueForm.Kind.INFINITY,
                ((NumberForm.SpecialValueForm) parse(".infinity").orElseThrow()).kind());
    }

    @Test
    void signedInfinity() {
        NumberForm.SpecialValueForm f = assertInstanceOf(NumberForm.SpecialValueForm.class, parse("-.inf").orElseThrow());
        assertEquals(NumberForm.Sign.MINUS, f.sign().orElseThrow());
        NumberForm.SpecialValueForm f2 =
                assertInstanceOf(NumberForm.SpecialValueForm.class, parse("+.infinity").orElseThrow());
        assertEquals(NumberForm.Sign.PLUS, f2.sign().orElseThrow());
    }

    @Test
    void nan() {
        NumberForm.SpecialValueForm f = assertInstanceOf(NumberForm.SpecialValueForm.class, parse(".nan").orElseThrow());
        assertEquals(NumberForm.SpecialValueForm.Kind.NAN, f.kind());
        assertTrue(f.sign().isEmpty());
    }

    @Test
    void nanIsNeverSigned() {
        assertNoMatch("+.nan");
        assertNoMatch("-.nan");
    }

    @Test
    void specialValueNamesAreLowercaseOnly() {
        assertNoMatch(".Inf");
        assertNoMatch(".NAN");
        assertNoMatch(".Infinity");
    }

    // ── Non-numeric fall-through ─────────────────────────────────────────

    @Test
    void complexFormDoesNotMatch() {
        // A complex is read only through parseComplex.
        assertNoMatch("3+4i");
    }

    @Test
    void plainWordsDoNotMatch() {
        assertNoMatch("GOLD");
        assertNoMatch("A-100");
    }

    @Test
    void emptyStringDoesNotMatch() {
        assertNoMatch("");
    }

    @Test
    void dateLikeTokenDoesNotMatch() {
        assertNoMatch("2025-03-13");
    }

    @Test
    void versionLikeTokenDoesNotMatch() {
        assertNoMatch("v1.2.3");
    }

    // ── Equivalent representations all parse ─────────────────────────────

    @Test
    void equivalentRepresentationsAllRecognized() {
        assertTrue(parse("255").isPresent());
        assertTrue(parse("0xFF").isPresent());
        assertTrue(parse("6.02e23").isPresent());
        assertTrue(parse("602e21").isPresent());
        assertTrue(parse(".5").isPresent());
        assertTrue(parse("0.5").isPresent());
        assertTrue(parse("1_000").isPresent());
        assertTrue(parse("1000").isPresent());
        assertTrue(parse("+42").isPresent());
        assertTrue(parse("42").isPresent());
    }

    @Test
    void disjointFormsNeverBothMatch() {
        // Sanity check on the README's "pairwise disjoint" claim for a representative sample.
        for (String s : new String[]{"42", "0xFF", "1.5", ".inf", ".nan", "1e10", "-0.0"}) {
            assertFalse(parse(s).isEmpty(), s);
        }
    }

    // ── Extended forms (read only through their own entry points, not tryParse) ────────────────

    @Test
    void hexFloatNotRecognizedByTryParse() {
        assertNoMatch("0x1.8p3");
    }

    @Test
    void rationalNotRecognizedByTryParse() {
        assertNoMatch("2/3");
    }

    @Test
    void complexNotRecognizedByTryParse() {
        assertNoMatch("3+4i");
    }

    @Test
    void hexFloatRecognized() {
        assertTrue(ALL_ON.isHexFloat("0x1.8p3"));
        assertTrue(ALL_ON.isHexFloat("0x.8p1"));
        assertTrue(ALL_ON.isHexFloat("-0x1p-1074"));
        assertFalse(ALL_ON.isHexFloat("0xFF")); // based-integer, no 'p' exponent -- not a hex-float
        assertFalse(ALL_ON.isHexFloat("1.5")); // plain decimal float, no "0x"
    }

    @Test
    void rationalRecognized() {
        RationalForm f = ALL_ON.tryParseRational("2/3").orElseThrow();
        assertEquals(Optional.empty(), f.sign());
        assertEquals("2", f.numerator());
        assertEquals("3", f.denominator());
    }

    @Test
    void rationalSignAppliesToNumeratorOnly() {
        RationalForm f = ALL_ON.tryParseRational("-2/3").orElseThrow();
        assertEquals(Optional.of(NumberForm.Sign.MINUS), f.sign());
        assertEquals("2", f.numerator());
        assertEquals("3", f.denominator());
    }

    @Test
    void rationalNumeratorMayBeZero() {
        RationalForm f = ALL_ON.tryParseRational("0/5").orElseThrow();
        assertEquals("0", f.numerator());
    }

    @Test
    void rationalDenominatorCannotBeZeroOrLeadingZero() {
        // denominator = nonzero-digit *( ["_"] DIGIT ) -- no "0" alternative, unlike the numerator.
        assertTrue(ALL_ON.tryParseRational("1/0").isEmpty());
        assertTrue(ALL_ON.tryParseRational("1/05").isEmpty());
    }

    @Test
    void rationalDenominatorCannotBeSigned() {
        assertTrue(ALL_ON.tryParseRational("1/-3").isEmpty());
    }

    @Test
    void rationalUnderscoreSeparatorsInDenominator() {
        RationalForm f = ALL_ON.tryParseRational("1/1_000").orElseThrow();
        assertEquals("1_000", f.denominator());
    }

    @Test
    void complexTwoPartForm() {
        ComplexForm f = ALL_ON.tryParseComplex("3+4i").orElseThrow();
        assertEquals(Optional.empty(), f.realSign());
        assertEquals(Optional.of("3"), f.realMagnitude());
        assertEquals(Optional.of(NumberForm.Sign.PLUS), f.imaginarySign());
        assertEquals("4", f.imaginaryMagnitude());
    }

    @Test
    void complexTwoPartFormWithNegativeRealAndImaginary() {
        ComplexForm f = ALL_ON.tryParseComplex("-3.5-2e1j").orElseThrow();
        assertEquals(Optional.of(NumberForm.Sign.MINUS), f.realSign());
        assertEquals(Optional.of("3.5"), f.realMagnitude());
        assertEquals(Optional.of(NumberForm.Sign.MINUS), f.imaginarySign());
        assertEquals("2e1", f.imaginaryMagnitude());
    }

    @Test
    void complexTwoPartFormRequiresAnExplicitMiddleSign() {
        // "3 4i" or "3,4i" -- no separator sign between the parts -- doesn't match at all.
        assertTrue(ALL_ON.tryParseComplex("3 4i").isEmpty());
    }

    /**
     * A magnitude may be zero-led -- {@code magnitude = decimal-natural [ "." digits ] [ exponent ]}, and
     * {@code decimal-natural} is {@code "0" / nonzero-digit ...}. The patterns this grammar was written as
     * refused these: {@code decimal-natural}'s own alternation was spliced unparenthesized into the
     * magnitude's, so the {@code 0} branch ended the alternative and nothing could follow the zero.
     * {@code 1.5i} worked throughout, which is how it stayed hidden.
     */
    @Test
    void complexAdmitsAZeroLedMagnitude() {
        assertEquals("0.5", ALL_ON.tryParseComplex("0.5i").orElseThrow().imaginaryMagnitude());
        assertEquals("0e3", ALL_ON.tryParseComplex("0e3j").orElseThrow().imaginaryMagnitude());

        ComplexForm twoPart = ALL_ON.tryParseComplex("0.5-0.25i").orElseThrow();
        assertEquals(Optional.of("0.5"), twoPart.realMagnitude());
        assertEquals("0.25", twoPart.imaginaryMagnitude());
    }

    /** A radix prefix whose digits do not follow is not a number, and must not leave the prefix eaten. */
    @Test
    void aRadixPrefixWithNoDigitsOfItsOwnIsNotANumber() {
        assertTrue(ALL_ON.tryParse("0o9").isEmpty());
        assertTrue(ALL_ON.tryParse("0b2").isEmpty());
        assertTrue(ALL_ON.tryParse("0xG").isEmpty());
        assertTrue(ALL_ON.tryParse("0x").isEmpty());
    }

    @Test
    void complexImaginaryOnlyForm() {
        ComplexForm f = ALL_ON.tryParseComplex("4i").orElseThrow();
        assertEquals(Optional.empty(), f.realSign());
        assertEquals(Optional.empty(), f.realMagnitude());
        assertEquals(Optional.empty(), f.imaginarySign());
        assertEquals("4", f.imaginaryMagnitude());
    }

    @Test
    void complexImaginaryOnlyFormNegative() {
        ComplexForm f = ALL_ON.tryParseComplex("-2.5j").orElseThrow();
        assertEquals(Optional.empty(), f.realSign());
        assertEquals(Optional.empty(), f.realMagnitude());
        assertEquals(Optional.of(NumberForm.Sign.MINUS), f.imaginarySign());
        assertEquals("2.5", f.imaginaryMagnitude());
    }

    @Test
    void complexBareMagnitudeWithoutImagUnitDoesNotMatch() {
        // "3+4" (no trailing i/j) is not a complex form at all.
        assertTrue(ALL_ON.tryParseComplex("3+4").isEmpty());
    }

    @Test
    void complexMagnitudeAcceptsBareNaturalNumberWithNoDotOrExponent() {
        // magnitude, unlike base float, allows a bare natural number (no dot, no exponent).
        ComplexForm f = ALL_ON.tryParseComplex("3+4i").orElseThrow();
        assertEquals(Optional.of("3"), f.realMagnitude());
        assertEquals("4", f.imaginaryMagnitude());
    }
}
