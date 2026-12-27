package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * {@code allowLeadingZeros} and {@code refuseExponent}: the texts each reads and refuses, the reason and the index of
 * each refusal, and the value every typed read answers, which a leading zero does not change.
 */
class LeadingZerosAndExponentTest {

    private static final NumberGrammar ZEROS = NumberGrammar.builder().allowLeadingZeros(true).build();
    private static final NumberGrammar NO_EXPONENT = NumberGrammar.builder().refuseExponent(true).build();
    private static final NumberGrammar BOTH = NumberGrammar.builder().allowLeadingZeros(true).refuseExponent(true).build();

    /** A scan's end, or the reason and index of a parse's refusal, or the form read. */
    private static String answer(NumberGrammar grammar, String text) {
        int scanned = grammar.scan(text, 0, text.length());
        String scan = scanned >= 0 ? "ends " + scanned : "refused at " + ~scanned;
        try {
            return scan + "; " + grammar.parse(text);
        } catch (NumberSyntaxException e) {
            return scan + "; " + e.reason() + " " + e.index();
        }
    }

    /** The issue's table, ltr8-io/ltr8-number#71: the four settings of the two switches, by text. */
    @Test
    void eachSettingAnswersTheIssuesTable() {
        String[][] table = {
                {"042", "ends 1; CHARACTER 1", "int 042", "ends 1; CHARACTER 1", "int 042"},
                {"00", "ends 1; CHARACTER 1", "int 00", "ends 1; CHARACTER 1", "int 00"},
                {"-007.50", "ends 2; CHARACTER 2", "float -007.50", "ends 2; CHARACTER 2", "float -007.50"},
                {"1e5", "float", "float", "ends 1; CHARACTER 1", "ends 1; CHARACTER 1"},
                {"0e0", "float", "float", "ends 1; CHARACTER 1", "ends 1; CHARACTER 1"},
                {"1.5e", "refused at 4; END 4", "refused at 4; END 4", "ends 3; CHARACTER 3", "ends 3; CHARACTER 3"},
                {"-", "refused at 1; END 1", "refused at 1; END 1", "refused at 1; END 1", "refused at 1; END 1"},
                {"1.", "refused at 2; END 2", "refused at 2; END 2", "refused at 2; END 2", "refused at 2; END 2"}};
        List<NumberGrammar> settings = List.of(NumberGrammar.JSON, ZEROS, NO_EXPONENT, BOTH);
        for (String[] row : table) {
            for (int k = 0; k < settings.size(); k++) {
                String expected = row[k + 1];
                String answered = answer(settings.get(k), row[0]);
                String context = "\"" + row[0] + "\" under " + TestGrammars.describe(settings.get(k));
                if (expected.startsWith("int ") || expected.startsWith("float ")) {
                    assertEquals("ends " + row[0].length(), answered.substring(0, answered.indexOf(';')), context);
                    NumberForm form = settings.get(k).parse(row[0]);
                    assertEquals(expected.startsWith("int ") ? NumberForm.IntegerForm.class
                            : NumberForm.FloatForm.class, form.getClass(), context);
                } else if (expected.equals("float")) {
                    assertEquals(NumberForm.FloatForm.class, settings.get(k).parse(row[0]).getClass(), context);
                } else {
                    assertEquals(expected, answered, context);
                }
            }
        }
    }

    @Test
    void aFormKeepsTheLeadingZerosAsWritten() {
        assertEquals(new NumberForm.IntegerForm(Optional.empty(), "042"), ZEROS.parse("042"));
        assertEquals(new NumberForm.FloatForm(Optional.of(NumberForm.Sign.MINUS), Optional.of("007"), Optional.of("50"),
                Optional.empty()), ZEROS.parse("-007.50"));
        assertEquals(BigInteger.valueOf(42), NumberForms.toBigInteger(ZEROS.parse("042")));
        assertEquals(new BigDecimal("-7.50"), NumberForms.toBigDecimal((NumberForm.FloatForm) ZEROS.parse("-007.50")));
        assertEquals(new RationalForm(Optional.empty(), "01", "002"), ZEROS.parseRational("01/002"));
        assertEquals(new ComplexForm(Optional.empty(), Optional.of("01"), Optional.of(NumberForm.Sign.PLUS),
                Optional.of("002.5")),
                ZEROS.parseComplex("01+002.5i"));
    }

    private static NumberGrammar grammar(boolean separators, boolean radixPrefixes, boolean plusSign) {
        return NumberGrammar.builder().allowLeadingZeros(true).allowSeparators(separators)
                .allowRadixPrefixes(radixPrefixes).allowPlusSign(plusSign).build();
    }

    private static void assertRefused(Reason reason, int index, Supplier<Object> read) {
        NumberSyntaxException e = assertThrows(NumberSyntaxException.class, read::get);
        assertEquals(List.of(reason, index), List.of(e.reason(), e.index()));
    }

    @Test
    void aSeparatorStandsBetweenLeadingZerosAndAPrefixAloneOpensANumber() {
        NumberGrammar separated = grammar(true, false, false);
        assertEquals("0_0", ((NumberForm.IntegerForm) separated.parse("0_0")).digits());
        assertEquals("0_42", ((NumberForm.IntegerForm) separated.parse("0_42")).digits());
        assertRefused(Reason.CHARACTER, 2, () -> separated.parse("0__1"));
        assertRefused(Reason.END, 2, () -> separated.parse("0_"));
        assertRefused(Reason.CHARACTER, 1, () -> ZEROS.parse("0_0"));
        NumberGrammar prefixed = grammar(true, true, true);
        assertEquals(NumberForm.BasedIntegerForm.class, prefixed.parse("0x1F").getClass());
        for (String text : List.of("00x1F", "00b1", "00o7", "0_0x1")) {
            int at = text.indexOf(text.contains("x") ? 'x' : text.contains("b") ? 'b' : 'o');
            assertRefused(Reason.CHARACTER, at, () -> prefixed.parse(text));
            assertEquals(at, prefixed.scan(text, 0, text.length()), text);
        }
        assertRefused(Reason.CHARACTER, 3, () -> prefixed.parse("-00x1F"));
        assertRefused(Reason.CHARACTER, 3, () -> prefixed.parse("+00b1"));
        assertRefused(Reason.CHARACTER, 1, () -> ZEROS.parse("0x1F"));
    }

    @Test
    void aDenominatorTakesLeadingZerosAndIsStillNoZero() {
        assertEquals(new RationalForm(Optional.empty(), "1", "02"), ZEROS.parseRational("1/02"));
        assertEquals(new RationalForm(Optional.empty(), "1", "0_2"), grammar(true, false, false).parseRational("1/0_2"));
        // A whole run of zeros is refused at its first; a run the grammar does not finish, where it stops.
        assertRefused(Reason.CHARACTER, 2, () -> ZEROS.parseRational("1/00"));
        assertRefused(Reason.CHARACTER, 2, () -> ZEROS.parseRational("1/0"));
        assertRefused(Reason.CHARACTER, 2, () -> ZEROS.parseRational("1/00x"));
        assertRefused(Reason.CHARACTER, 4, () -> ZEROS.parseRational("-01/00"));
        assertRefused(Reason.CHARACTER, 2, () -> grammar(true, false, false).parseRational("1/0_0"));
        assertRefused(Reason.END, 4, () -> grammar(true, false, false).parseRational("1/0_"));
        assertRefused(Reason.CHARACTER, 4, () -> grammar(true, false, false).parseRational("1/0__1"));
        assertRefused(Reason.CHARACTER, 2, () -> NumberGrammar.JSON.parseRational("1/0"));
        assertRefused(Reason.CHARACTER, 2, () -> NumberGrammar.JSON.parseRational("1/02"));
    }

    @Test
    void aHexFloatsExponentIsNoDecimalsAndIsReadWithTheExponentRefused() {
        NumberParser parser = NumberParser.builder(BOTH).build();
        assertEquals(true, BOTH.isHexFloat("0x1p3"));
        assertEquals(8.0, parser.parseHexFloat("0x1p3"));
        assertEquals(0.5f, parser.parseHexFloat32("0x01p-1"));
        assertRefused(Reason.CHARACTER, 1, () -> parser.parseHexFloat("00x1p0"));
        assertRefused(Reason.CHARACTER, 1, () -> BOTH.parseComplex("1e5i"));
        assertRefused(Reason.CHARACTER, 3, () -> BOTH.parseComplex("1+2e3i"));
        assertEquals(new ComplexForm(Optional.empty(), Optional.of("1"), Optional.of(NumberForm.Sign.PLUS),
                Optional.of("2")),
                BOTH.parseComplex("1+2i"));
    }

    @Test
    void aLeadingZeroIsReadInDecimalByEveryTypedRead() {
        NumberParser parser = NumberParser.builder(ZEROS).build();
        assertEquals(42L, parser.parseLong("042"));
        assertEquals(0L, parser.parseLong("00"));
        assertEquals(0L, parser.parseLong("-00"));
        assertEquals(BigInteger.valueOf(-7), parser.parseBigInteger("-007"));
        BigDecimal decimal = parser.parseBigDecimal("-007.50");
        assertEquals(List.of(BigInteger.valueOf(-750), 2), List.of(decimal.unscaledValue(), decimal.scale()));
        assertEquals(new BigDecimal("0.000"), parser.parseBigDecimal("000.000"));
        assertEquals(-7.5, parser.parseDouble("-007.50"));
        assertEquals(-0.0, parser.parseDouble("-00"));
        assertEquals(42.0f, parser.parseBinary32("00042"));
        assertEquals(Long.MAX_VALUE, parser.parseLong("0".repeat(100) + Long.MAX_VALUE));
        assertEquals(new BigInteger("9223372036854775808"), parser.parseBigInteger("0".repeat(100) + "9223372036854775808"));
        NumberLimitException range = assertThrows(NumberLimitException.class,
                () -> parser.parseLong("-" + "0".repeat(100) + "9223372036854775809"));
        assertEquals(List.of(Limit.RANGE, Long.MIN_VALUE, 0), List.of(range.limit(), range.bound(), range.index()));
        assertRefused(Reason.DECIMAL, 3, () -> parser.parseLong("007.0"));
    }

    @Test
    void aFloatRoundsTheSameWithZerosBeforeIt() {
        // The special values, so that a text past the greatest float reads as the host reads it, an infinity.
        NumberGrammar wide = NumberGrammar.builder().allowLeadingZeros(true).allowSpecialValues(true).maxLength(1_024)
                .build();
        NumberParser parser = NumberParser.builder(wide).build();
        for (String text : List.of("1.0000000596046447753906251", "1.00000005960464477539062499", "4.9e-324",
                "2.4703282292062327e-324", "1.7976931348623157e308", "3.4028235677973366e38", "1e-46", "0.1")) {
            for (String zeros : List.of("0", "000", "0".repeat(900))) {
                assertEquals(Float.floatToRawIntBits(Float.parseFloat(text)),
                        Float.floatToRawIntBits(parser.parseBinary32(zeros + text)), zeros.length() + " zeros, " + text);
                assertEquals(Double.doubleToRawLongBits(Double.parseDouble(text)),
                        Double.doubleToRawLongBits(parser.parseDouble(zeros + text)), zeros.length() + " zeros, " + text);
            }
        }
    }

    @Test
    void aLengthCountsTheLeadingZerosAsTheCharactersTheyAre() {
        NumberParser parser = NumberParser.builder(ZEROS).allowIntegralDecimals(true).build();
        NumberConstraintException e = assertThrows(NumberConstraintException.class,
                () -> parser.parseLong("0".repeat(128) + "1"));
        assertEquals(List.of(Constraint.MAX_LENGTH, 128L), List.of(e.constraint(), e.bound()));
        assertEquals(1L, parser.parseLong("0".repeat(127) + "1"));
        // The digits of an integer written out are the value's, and a leading zero is none of them.
        assertEquals(BigInteger.TEN.pow(127), parser.parseBigInteger("0".repeat(120) + "1e127"));
        NumberConstraintException digits = assertThrows(NumberConstraintException.class,
                () -> parser.parseBigInteger("0".repeat(120) + "1e128"));
        assertEquals(List.of(Constraint.MAX_LENGTH, 128L), List.of(digits.constraint(), digits.bound()));
        assertEquals(new BigDecimal("1e6144"), NumberParser.builder(ZEROS).build().parseBigDecimal("0".repeat(100)
                + "1e6144"));
        NumberLimitException exponent = assertThrows(NumberLimitException.class,
                () -> NumberParser.builder(ZEROS).build().parseBigDecimal("0".repeat(100) + "1e6145"));
        assertEquals(List.of(Limit.EXPONENT, 6_144L), List.of(exponent.limit(), exponent.bound()));
        NumberGrammar three = NumberGrammar.builder().allowLeadingZeros(true).maxLength(3).build();
        assertEquals(false, three.isValid("0042"));
        assertEquals(true, three.isValid("042"));
    }

    @Test
    void anExponentRefusedIsRefusedAtItsLetterByEveryTypedRead() {
        NumberParser parser = NumberParser.builder(NO_EXPONENT).allowIntegralDecimals(true).build();
        assertRefused(Reason.CHARACTER, 1, () -> parser.parseLong("1e5"));
        assertRefused(Reason.CHARACTER, 1, () -> parser.parseBigInteger("1E5"));
        assertRefused(Reason.CHARACTER, 3, () -> parser.parseDouble("1.5e3"));
        assertRefused(Reason.CHARACTER, 3, () -> parser.parseBinary32("1.5e"));
        assertRefused(Reason.CHARACTER, 3, () -> parser.parseBigDecimal("1.5E-3"));
        assertEquals(1L, parser.parseLong("1.0"));
        assertEquals(new BigDecimal("1.50"), parser.parseBigDecimal("1.50"));
    }

    /** Numerals some of whose integer parts, numerators and denominators open with zeros. */
    private static List<String> zeroLed(int count) {
        Random random = new Random(20261222L);
        List<String> texts = new ArrayList<>();
        for (String text : NumberParserTest.fuzzed(count)) {
            int at = text.startsWith("-") || text.startsWith("+") ? 1 : 0;
            texts.add(text);
            texts.add(text.substring(0, at) + "0".repeat(1 + random.nextInt(random.nextBoolean() ? 3 : 200))
                    + text.substring(at));
        }
        return texts;
    }

    /** Every typed read answers the value of its text's form, under the three settings that turn either switch on. */
    @Test
    void everyReadAgreesWithTheFormsValueUnderTheTwoSwitches() {
        List<String> texts = zeroLed(1_000);
        List<NumberGrammar> grammars = TestGrammars.allSeven();
        for (int g = 32; g < grammars.size(); g++) {
            if (!List.of(0, 4, 8, 31).contains(g & 31)) {
                continue;
            }
            NumberGrammar grammar = grammars.get(g);
            NumberParser strict = NumberParser.builder(grammar).build();
            NumberParser integral = NumberParser.builder(grammar).allowIntegralDecimals(true).refuseOverflow(true)
                    .build();
            for (String text : texts) {
                NumberParserTest.assertReads(strict, text);
                NumberParserTest.assertReads(integral, text);
            }
        }
    }
}
