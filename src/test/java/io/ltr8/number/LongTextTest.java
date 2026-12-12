package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberConstraintsTest.Options;
import io.ltr8.number.NumberConstraintsTest.Verdict;
import io.ltr8.number.NumberParserTest.Target;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * The reads of a text too long to hand to the JDK, which only a caller who raised the limit or took it away meets: the
 * same answers as the short reads', by the same oracles, and the answers no {@link BigInteger} can be built to check, over
 * texts that are written out nowhere.
 */
class LongTextTest {

    private static final NumberParser PARSER = NumberParser.builder(TestGrammars.ALL_ON).allowIntegralDecimals(true)
            .build();

    /** {@code before}, {@code count} of {@code run}, and {@code after}, with no more than these held. */
    private record Run(String before, char run, int count, String after) implements CharSequence {

        @Override
        public int length() {
            return before.length() + count + after.length();
        }

        @Override
        public char charAt(int index) {
            int i = index - before.length();
            return i < 0 ? before.charAt(index) : i < count ? run : after.charAt(i - count);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            throw new AssertionError("a text of " + length() + " characters was copied");
        }

        @Override
        public String toString() {
            return before + run + "{" + count + "}" + after;
        }
    }

    // ── Against the oracles ─────────────────────────────────────────────

    private static String digits(Random random, int count, String alphabet) {
        StringBuilder digits = new StringBuilder();
        // Long runs of one digit, zeros most of all, are where a leading or a trailing digit is told from the rest.
        while (digits.length() < count) {
            int run = Math.min(count - digits.length(), 1 + random.nextInt(random.nextBoolean() ? 3 : 1_200));
            char c = random.nextBoolean() ? '0' : alphabet.charAt(random.nextInt(alphabet.length()));
            for (int i = 0; i < run; i++) {
                digits.append(run > 3 ? c : alphabet.charAt(random.nextInt(alphabet.length())));
                if (random.nextInt(50) == 0 && digits.length() < count) {
                    digits.append('_').append(alphabet.charAt(random.nextInt(alphabet.length())));
                }
            }
        }
        return digits.toString();
    }

    private static String decimal(Random random) {
        int total = LongText.LONG + 1 + random.nextInt(1_500);
        int before = switch (random.nextInt(4)) {
            case 0 -> 0;
            case 1 -> total;
            default -> random.nextInt(total);
        };
        String text = random.nextInt(3) == 0 ? "-" : "";
        text += before == 0 ? "0" : "1" + digits(random, before, "0123456789");
        if (before < total) {
            text += "." + digits(random, total - before, "0123456789");
        }
        return switch (random.nextInt(4)) {
            case 0 -> text;
            case 1 -> text + "e" + (random.nextInt(2 * total) - total);
            case 2 -> text + "e" + (total - before);
            default -> text + "e-" + before;
        };
    }

    private static String based(Random random) {
        int which = random.nextInt(3);
        String sign = random.nextInt(3) == 0 ? "-" : "";
        return sign + List.of("0x", "0o", "0b").get(which) + digits(random, LongText.LONG + 1 + random.nextInt(500),
                List.of("0123456789abcdefABCDEF", "01234567", "01").get(which));
    }

    @Test
    void everyReadOfALongTextAgreesWithTheFormsValue() {
        Random random = new Random(20261212L);
        NumberParser strict = NumberParser.builder(TestGrammars.ALL_ON).build();
        for (int i = 0; i < 1_500; i++) {
            String text = i % 4 == 0 ? based(random) : decimal(random);
            NumberParserTest.assertReads(PARSER, text);
            NumberParserTest.assertReads(strict, text);
        }
    }

    @Test
    void everyLongTextIsJudgedOnTheExactValueItWrites() {
        Random random = new Random(20261212L);
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            texts.add(i % 4 == 0 ? based(random) : decimal(random));
        }
        texts.add("0." + "0".repeat(3_000));
        texts.add("-" + "0." + "9".repeat(3_000));
        texts.add("3" + "0".repeat(3_000) + "e-3000");
        for (Options options : NumberConstraintsTest.OPTIONS) {
            NumberParser parser = options.parser(TestGrammars.ALL_ON, true);
            for (String text : texts) {
                NumberConstraintsTest.assertJudges(options, parser, text, new int[2]);
            }
        }
    }

    /** Bounds and steps at a long text's own value, a digit in its last place to either side, and cut short. */
    @Test
    void aLongTextIsJudgedAtItsOwnValue() {
        Random random = new Random(20261212L);
        for (int i = 0; i < 60; i++) {
            String text = i % 4 == 0 ? based(random) : decimal(random);
            NumberForm form = TestGrammars.ALL_ON.parse(text);
            BigDecimal value = form instanceof NumberForm.FloatForm f ? NumberForms.toBigDecimal(f)
                    : new BigDecimal(NumberForms.toBigInteger(form));
            if (value.signum() == 0) {
                continue;
            }
            for (BigDecimal bound : List.of(value, value.add(value.ulp()), value.subtract(value.ulp()),
                    value.round(new MathContext(20)), value.stripTrailingZeros())) {
                for (Options options : List.of(new Options(bound, null, null, null, null),
                        new Options(null, bound, null, null, null), new Options(null, null, bound, null, null),
                        new Options(null, null, null, bound, null),
                        new Options(null, null, null, null, bound.signum() == 0 ? BigDecimal.ONE : bound.abs()))) {
                    NumberConstraintsTest.assertJudges(options, options.parser(TestGrammars.ALL_ON, true), text,
                            new int[2]);
                }
            }
        }
    }

    /** A {@code double}, a {@code float} and a hex float of one value are one, however long it is written. */
    @Test
    void aLongTextRoundsOnceFromItsExactValue() {
        String zeros = "0".repeat(3_000);
        String half = new BigDecimal("1.00000000000000011102230246251565404236316680908203125").toString();
        assertEquals(1.0, PARSER.parseDouble(half + zeros));
        assertEquals(Math.nextUp(1.0), PARSER.parseDouble(half + zeros + "1"));
        assertEquals(-Math.nextUp(1.0), PARSER.parseDouble("-" + half + zeros + "1"));
        NumberGrammar grammar = TestGrammars.ALL_ON;
        assertEquals(1.0f, grammar.parseBinary32("1.000000059604644775390625" + zeros));
        assertEquals(Math.nextUp(1.0f), grammar.parseBinary32("1.000000059604644775390625" + zeros + "1"));
        assertEquals(1.0, grammar.parseHexFloat("0x1.00000000000008" + zeros + "p0"));
        assertEquals(Math.nextUp(1.0), grammar.parseHexFloat("0x1.00000000000008" + zeros + "1p0"));
        assertEquals(-Math.nextUp(1.0), grammar.parseHexFloat("-0x1.00000000000008" + zeros + "1p0"));
        assertEquals(Math.nextUp(1.0f), grammar.parseBinary32("0x1.000001" + zeros + "1p0"));
        assertEquals(1.0f, grammar.parseBinary32("0x1.000001" + zeros + "p0"));
        assertEquals(6.0, grammar.parseHexFloat("0x" + zeros + ".0" + zeros + "_6p12008"));
        assertEquals(6.0, grammar.tryParseHexFloat("0x6" + zeros + "p-12000").orElseThrow());
        assertEquals(Double.POSITIVE_INFINITY, grammar.parseHexFloat("0x6" + zeros + "p0"));
        assertEquals(-0.0, grammar.parseHexFloat("-0x0" + zeros + "p0"));
        assertEquals(0.0, grammar.parseHexFloat("0x1" + zeros + "p-99999999999"));
        assertEquals(255.0f, grammar.parseBinary32("0x" + zeros + "ff"));
        assertEquals(Float.NEGATIVE_INFINITY, grammar.parseBinary32("-0x1" + zeros));
        assertEquals(0x1p127f, grammar.parseBinary32("0b" + zeros + "1" + "0".repeat(127)));
        assertEquals(Float.POSITIVE_INFINITY, grammar.parseBinary32("0b" + zeros + "1".repeat(128)));
        assertEquals(0x1p1023, PARSER.parseDouble("0b" + zeros + "1" + "0".repeat(1023)));
        assertEquals(Verdict.refused(Reason.RANGE, 0),
                NumberConstraintsTest.readThrowing(PARSER, Target.DOUBLE, "0b" + zeros + "1".repeat(1024)));
        assertEquals(-0.0, PARSER.parseDouble("-0." + zeros));
    }

    // ── What a BigInteger holds ─────────────────────────────────────────

    /** 2<sup>2147483647</sup>, the least magnitude no {@link BigInteger} holds, to 60 digits. */
    @Test
    void theGreatestIntegerIsJudgedByItsLeadingDigits() {
        MathContext digits = new MathContext(60);
        BigDecimal third = BigDecimal.TWO.pow(715_827_882, digits);
        BigDecimal past = third.multiply(third, digits).multiply(third, digits).multiply(BigDecimal.TWO, digits);
        assertEquals(LongText.GREATEST_DIGITS, (long) past.precision() - past.scale());
        assertTrue(past.unscaledValue().toString().startsWith(LongText.GREATEST));
        String below = LongText.GREATEST.substring(0, 39) + "4";
        assertEquals("5", LongText.GREATEST.substring(39));
        assertFalse(LongText.isPastBigInteger("9", 646_456_992));
        assertFalse(LongText.isPastBigInteger("1", 646_456_993));
        assertFalse(LongText.isPastBigInteger("88", 646_456_993));
        assertFalse(LongText.isPastBigInteger(below, 646_456_993));
        assertTrue(LongText.isPastBigInteger(LongText.GREATEST, 646_456_993));
        assertTrue(LongText.isPastBigInteger("89", 646_456_993));
        assertTrue(LongText.isPastBigInteger("1", 646_456_994));
    }

    @Test
    void anIntegerIsPastABigIntegerAtTheBitItStopsAt() {
        // 2^31 - 1 bits: 7 and 536,870,911 digits after it. A leading zero adds none, and 8 is one bit more.
        assertFalse(LongText.of(new Run("7", 'f', 536_870_911, ""), 0, 536_870_912, 16).isPastBigInteger());
        assertTrue(LongText.of(new Run("8", '0', 536_870_911, ""), 0, 536_870_912, 16).isPastBigInteger());
        assertFalse(LongText.of(new Run("007", 'f', 536_870_911, ""), 0, 536_870_914, 16).isPastBigInteger());
    }

    private static Verdict judged(NumberParser parser, Target target, CharSequence text) {
        return NumberConstraintsTest.read(parser, target, text, 0, text.length());
    }

    /**
     * Texts of more digits than a {@link BigInteger} holds, each read answered without one: the host's own error, of a
     * conversion or of a comparison, is let through nowhere.
     */
    @Test
    void aTextOfMoreDigitsThanABigIntegerHoldsIsAnsweredByEveryRead() {
        Verdict range = Verdict.refused(Reason.RANGE, 0);
        NumberParser ten = NumberParser.builder(TestGrammars.ALL_ON).allowIntegralDecimals(true).min(BigDecimal.ONE)
                .max(BigDecimal.TEN).build();
        NumberParser one = NumberParser.builder(TestGrammars.ALL_ON).exclusiveMax(BigDecimal.ONE).build();
        Run nines = new Run("", '9', 650_000_000, "");
        Run fraction = new Run("0.", '9', 650_000_000, "");
        Run hex = new Run("0x", 'f', 536_870_912, "");
        assertTimeoutPreemptively(Duration.ofMinutes(10), () -> {
            assertEquals(range, judged(PARSER, Target.BIG_INTEGER, nines));
            assertEquals(Verdict.broken(Constraint.MAX), judged(ten, Target.BIG_INTEGER, nines));
            assertEquals(range, judged(ten, Target.BIG_DECIMAL, nines));
            assertEquals(range, judged(ten, Target.DOUBLE, nines));
            assertEquals(range, judged(one, Target.BIG_DECIMAL, fraction));
            assertEquals(Verdict.of(1.0), judged(one, Target.DOUBLE, fraction));
            assertEquals(range, judged(PARSER, Target.BIG_INTEGER, hex));
            assertEquals(Verdict.broken(Constraint.MAX), judged(ten, Target.BIG_INTEGER, hex));
            assertEquals(range, judged(PARSER, Target.BIG_DECIMAL, hex));
            assertEquals(Float.POSITIVE_INFINITY, TestGrammars.ALL_ON.parseBinary32(hex));
        });
    }

    /** The exponent is past an {@code int} and the value is one: Java 21's own read answers zero. */
    @Test
    void aHexFloatsDigitsAndItsExponentAreCountedPastAnInt() {
        assertEquals(1.0, TestGrammars.JSON.parseHexFloat(new Run("0x1", '0', 540_000_000, "p-2160000000")));
        assertEquals(1.0f, TestGrammars.JSON.parseBinary32(new Run("0x0.", '0', 540_000_000, "1p2160000004")));
    }

    /** {@link BigInteger#pow} of ten stops on Java 21 at a power a {@link BigInteger} holds. */
    @Test
    void aValueIsWrittenOutWithItsZeros() {
        for (int zeros : new int[] {0, 1, 7, 1_000}) {
            assertEquals(BigInteger.TEN.pow(zeros).multiply(BigInteger.valueOf(-12)),
                    LongText.withZeros(BigInteger.valueOf(-12), zeros));
        }
    }

    // ── An integer no BigInteger holds, judged as if it were short ──────

    /** Its comparison and its step are asked here of integers a {@link BigInteger} holds, so that one can check them. */
    @Test
    void anIntegerWithAPrefixIsJudgedOnItsDigits() {
        Random random = new Random(20261212L);
        for (int i = 0; i < 4_000; i++) {
            int radix = List.of(2, 8, 16).get(i % 3);
            String text = digits(random, 1 + random.nextInt(600), radix == 2 ? "01" : radix == 8 ? "01234567"
                    : "0123456789abcdef");
            BigInteger value = new BigInteger(text.replace("_", ""), radix);
            if (value.signum() == 0) {
                continue;
            }
            LongText digits = LongText.of(text, 0, text.length(), radix);
            BigDecimal exact = new BigDecimal(value);
            for (String factor : List.of("0.999", "1.001", "1e-30", "1e30")) {
                BigDecimal bound = exact.multiply(new BigDecimal(factor));
                assertEquals(exact.compareTo(bound), digits.compareMagnitude(bound), text);
                assertEquals(exact.compareTo(bound), digits.compareMagnitude(bound.negate()), text);
            }
            for (String step : List.of("1", "3", "8", "0.4", "7e1", "1e2", "16e3", "5e7", "0.0375", "1e40")) {
                BigDecimal stripped = new BigDecimal(step).stripTrailingZeros();
                BigInteger unscaled = stripped.unscaledValue();
                // Any count no less than the twos and the fives in the step answers alike.
                assertEquals(exact.remainder(stripped).signum() == 0,
                        digits.isMultiple(unscaled, stripped.scale(), unscaled.bitLength()), () -> text + " of " + step);
            }
        }
        assertTrue(LongText.of("8" + "0".repeat(60), 0, 61, 16).isMultiple(BigInteger.ONE, 0, 0));
        assertFalse(LongText.of("8" + "0".repeat(60), 0, 61, 16).isMultiple(BigInteger.ONE, Integer.MIN_VALUE, 0));
    }
}
