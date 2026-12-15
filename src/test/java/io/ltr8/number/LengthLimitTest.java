package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberSyntaxException.Reason;
import io.ltr8.unicode.units.Quote;
import java.io.IOException;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * The limit on a text's length, through each entry point that holds it: what it counts, that it comes before every other
 * refusal, that no more of a text is read than tells it, that a {@code BigInteger} read holds it on its value's digits,
 * and the options that move it. The suite holds the texts at the limit and past it; what no case states is here.
 */
class LengthLimitTest {

    /** U+1D7D8, a digit of no grammar: one character, and two {@code char}s. */
    private static final String PAIR = "𝟘";
    private static final String TOO_LONG = "MAX_LENGTH";

    private static NumberGrammar.Builder all() {
        return NumberGrammar.builder().allowPlusSign(true).allowLeadingPoint(true).allowSeparators(true)
                .allowRadixPrefixes(true).allowSpecialValues(true);
    }

    private static NumberParser integral(NumberGrammar grammar) {
        return NumberParser.builder(grammar).allowIntegralDecimals(true).build();
    }

    /** Answers a refusal as the text of what refused it. */
    private static final class Told<T> implements NumberRefusal<T> {

        private final T sentinel;
        String told;

        Told(T sentinel) {
            this.sentinel = sentinel;
        }

        @Override
        public T syntax(CharSequence text, int begin, int end, Reason reason, int index) {
            told = reason + " " + (index - begin);
            return sentinel;
        }

        @Override
        public T constraint(CharSequence text, int begin, int end, Constraint constraint) {
            told = constraint.name();
            return sentinel;
        }
    }

    @FunctionalInterface
    private interface RefusingRead<T> {
        T read(NumberRefusal<T> refusal);
    }

    private static <T> String told(T sentinel, RefusingRead<T> read) {
        Told<T> told = new Told<>(sentinel);
        T value = read.read(told);
        return told.told != null ? told.told : "read " + value;
    }

    private static String raised(int begin, Supplier<Object> read) {
        try {
            return "read " + read.get();
        } catch (NumberSyntaxException e) {
            return e.reason() + " " + (e.index() - begin);
        } catch (NumberConstraintException e) {
            return e.constraint().name();
        }
    }

    /** What each entry point that names a refusal answers for {@code [b, e)} of {@code t}. */
    private static Map<String, String> told(NumberGrammar g, CharSequence t, int b, int e) {
        NumberParser p = integral(g);
        Map<String, String> answers = new LinkedHashMap<>();
        answers.put("parse", raised(b, () -> g.parse(t, b, e)));
        answers.put("parseRational", raised(b, () -> g.parseRational(t, b, e)));
        answers.put("parseComplex", raised(b, () -> g.parseComplex(t, b, e)));
        answers.put("parseLong", raised(b, () -> p.parseLong(t, b, e, NumberRefusal.throwing())));
        answers.put("parseDouble", raised(b, () -> p.parseDouble(t, b, e, NumberRefusal.throwing())));
        answers.put("parseBinary32", raised(b, () -> p.parseBinary32(t, b, e, NumberRefusal.throwing())));
        answers.put("parseHexFloat", raised(b, () -> p.parseHexFloat(t, b, e, NumberRefusal.throwing())));
        answers.put("parseHexFloat32", raised(b, () -> p.parseHexFloat32(t, b, e, NumberRefusal.throwing())));
        answers.put("parseBigInteger", raised(b, () -> p.parseBigInteger(t, b, e, NumberRefusal.throwing())));
        answers.put("parseBigDecimal", raised(b, () -> p.parseBigDecimal(t, b, e, NumberRefusal.throwing())));
        if (b == 0 && e == t.length()) {
            answers.put("parse, whole", raised(0, () -> g.parse(t)));
            answers.put("parseRational, whole", raised(0, () -> g.parseRational(t)));
            answers.put("parseComplex, whole", raised(0, () -> g.parseComplex(t)));
            answers.put("parseLong, whole", raised(0, () -> p.parseLong(t)));
            answers.put("parseDouble, whole", raised(0, () -> p.parseDouble(t)));
            answers.put("parseBinary32, whole", raised(0, () -> p.parseBinary32(t)));
            answers.put("parseHexFloat, whole", raised(0, () -> p.parseHexFloat(t)));
            answers.put("parseHexFloat32, whole", raised(0, () -> p.parseHexFloat32(t)));
            answers.put("parseBigInteger, whole", raised(0, () -> p.parseBigInteger(t)));
            answers.put("parseBigDecimal, whole", raised(0, () -> p.parseBigDecimal(t)));
        }
        answers.putAll(refused(g, t, b, e));
        return answers;
    }

    /** The same of the entry points given a refusal function, none of which raises. */
    private static Map<String, String> refused(NumberGrammar g, CharSequence t, int b, int e) {
        NumberParser p = integral(g);
        return new LinkedHashMap<>(Map.of(
                "parseHexFloat, refusal", told(Double.NaN, r -> p.parseHexFloat(t, b, e, r)),
                "parseHexFloat32, refusal", told(Float.NaN, r -> p.parseHexFloat32(t, b, e, r)),
                "parseBinary32, refusal", told(Float.NaN, r -> p.parseBinary32(t, b, e, r)),
                "parseLong, refusal", told(-1L, r -> p.parseLong(t, b, e, r)),
                "parseDouble, refusal", told(Double.NaN, r -> p.parseDouble(t, b, e, r)),
                "parseBigInteger, refusal", told(null, (RefusingRead<BigInteger>) r -> p.parseBigInteger(t, b, e, r)),
                "parseBigDecimal, refusal",
                told(null, (RefusingRead<BigDecimal>) r -> p.parseBigDecimal(t, b, e, r))));
    }

    private static void assertNothingQuiet(NumberGrammar g, CharSequence t, int b, int e) {
        assertEquals(List.of(Optional.empty(), Optional.empty(), Optional.empty()),
                List.of(g.tryParse(t, b, e), g.tryParseRational(t, b, e), g.tryParseComplex(t, b, e)));
        assertEquals(List.of(false, false, false, false),
                List.of(g.isValid(t, b, e), g.isRational(t, b, e), g.isComplex(t, b, e), g.isHexFloat(t, b, e)));
        if (b == 0 && e == t.length()) {
            assertEquals(List.of(Optional.empty(), Optional.empty(), Optional.empty()),
                    List.of(g.tryParse(t), g.tryParseRational(t), g.tryParseComplex(t)));
            assertEquals(List.of(false, false, false, false),
                    List.of(g.isValid(t), g.isRational(t), g.isComplex(t), g.isHexFloat(t)));
        }
    }

    /** Every read of {@code text}, whole and as a range between two digits, answers {@code refusal}. */
    private static void assertRefusedByEveryRead(NumberGrammar grammar, String text, String refusal) {
        String buffer = "12" + text + "34";
        assertNothingQuiet(grammar, text, 0, text.length());
        assertNothingQuiet(grammar, buffer, 2, 2 + text.length());
        told(grammar, text, 0, text.length()).forEach((read, answer) -> assertEquals(refusal, answer, read));
        told(grammar, buffer, 2, 2 + text.length())
                .forEach((read, answer) -> assertEquals(refusal, answer, () -> read + " of a range"));
    }

    @Test
    void everyReadRefusesATextPastTheLimitForItsLengthWhateverItHolds() {
        for (NumberGrammar grammar : List.of(NumberGrammar.JSON, all().build())) {
            assertRefusedByEveryRead(grammar, "1".repeat(129), TOO_LONG);
            assertRefusedByEveryRead(grammar, "x".repeat(129), TOO_LONG);
            assertRefusedByEveryRead(grammar, "x".repeat(128), "CHARACTER 0");
        }
        NumberGrammar five = all().maxLength(5).build();
        for (String text : List.of("0x1.p9", "1/2345", "1+234i", ".infinity", "1.2345", "-00000", "      ")) {
            assertRefusedByEveryRead(five, text, TOO_LONG);
        }
    }

    @Test
    void eachFormIsReadAtTheLimit() {
        String run = "1".repeat(128);
        assertEquals(new BigInteger(run), NumberParser.builder(NumberGrammar.JSON).build().parseBigInteger(run));
        assertTrue(NumberGrammar.JSON.isValid(run));
        assertTrue(NumberGrammar.JSON.isRational("1".repeat(64) + "/" + "1".repeat(63)));
        assertTrue(NumberGrammar.JSON.isComplex("1".repeat(64) + "+" + "1".repeat(62) + "i"));
        assertTrue(NumberGrammar.JSON.isHexFloat("0x" + "1".repeat(123) + "p+1"));
    }

    /** Refused for its length at 129 code points and for its first character at 128 or fewer, however many units. */
    @Test
    void theLengthIsInCodePoints() {
        NumberGrammar grammar = all().build();
        for (String character : List.of("\u0080", "\u07FF", "\u0800", "\uFFFF", "\uD835", "\uDFD8", PAIR)) {
            assertEquals(1, codePoints(character));
            assertRefusedByEveryRead(grammar, character.repeat(128), "CHARACTER 0");
            assertRefusedByEveryRead(grammar, character.repeat(127) + "x", "CHARACTER 0");
            assertRefusedByEveryRead(grammar, character.repeat(128) + "x", TOO_LONG);
            assertRefusedByEveryRead(grammar, character.repeat(129), TOO_LONG);
        }
        assertEquals("CHARACTER 127", raised(0, () -> grammar.parse("1".repeat(127) + PAIR)));
        assertEquals(TOO_LONG, raised(0, () -> grammar.parse("1".repeat(128) + PAIR)));
    }

    /** A range that cuts a pair holds one half, which is one code point, as the pair is. */
    @Test
    void aRangeCountsItsOwnCodePointsAlone() {
        NumberGrammar two = all().minLength(2).maxLength(2).build();
        String buffer = "€" + PAIR + "€";
        assertEquals("CHARACTER 0", raised(0, () -> two.parse(buffer, 0, 3)));
        assertEquals("CHARACTER 0", raised(1, () -> two.parse(buffer, 1, 4)));
        assertEquals("CHARACTER 0", raised(0, () -> two.parse(buffer, 0, 2)));
        assertEquals("CHARACTER 0", raised(2, () -> two.parse(buffer, 2, 4)));
        assertEquals("MIN_LENGTH", raised(1, () -> two.parse(buffer, 1, 3)));
        assertEquals("MIN_LENGTH", raised(1, () -> two.parse(buffer, 1, 2)));
        assertEquals(TOO_LONG, raised(0, () -> two.parse(buffer, 0, 4)));
    }

    /** The rule, with no shortcut: each code point one, a lone surrogate among them. */
    private static int codePoints(String text) {
        return (int) text.codePoints().count();
    }

    /** Texts of every width of character, whole and as a range, under lengths about their own. */
    @Test
    void everyTextIsHeldToItsCodePoints() {
        String[] pieces = {"1", "1", "1", "x", "é", "€", PAIR, "\uD835", "\uDFD8"};
        Random random = new Random(21);
        for (int i = 0; i < 20_000; i++) {
            StringBuilder written = new StringBuilder();
            for (int n = 1 + random.nextInt(12); n > 0; n--) {
                written.append(pieces[random.nextInt(i % 4 == 0 ? 3 : pieces.length)]);
            }
            String text = written.toString();
            int length = codePoints(text);
            int max = Math.max(1, length + random.nextInt(-3, 4));
            int min = Math.clamp(length + random.nextInt(-3, 4), 0, max);
            NumberGrammar grammar = all().minLength(min).maxLength(max).build();
            int other = 0;
            while (other < text.length() && text.charAt(other) == '1') {
                other++;
            }
            String expected = length < min ? "MIN_LENGTH" : length > max ? TOO_LONG
                    : other < text.length() ? "CHARACTER " + other : "read " + text;
            String of = Quote.of(text) + ", " + length + " code points, min " + min + ", max " + max;
            NumberParser parser = integral(grammar);
            assertEquals(expected, raised(0, () -> parser.parseBigInteger(text)), of);
            // beside each end, the other half of a pair the text may begin or end with half of
            String buffer = "\uD835" + text + "\uDFD8";
            assertEquals(expected, told(null, (RefusingRead<BigInteger>) r -> parser.parseBigInteger(buffer, 1,
                    1 + text.length(), r)), of);
            assertEquals(expected.startsWith("read"), grammar.isValid(buffer, 1, 1 + text.length()), of);
        }
    }

    /** A text of {@code length} that says how much of it was read. */
    private static final class Watched implements CharSequence {

        private final int length;
        private final String repeated;
        long read;

        Watched(int length, String repeated) {
            this.length = length;
            this.repeated = repeated;
        }

        @Override
        public int length() {
            return length;
        }

        @Override
        public char charAt(int index) {
            read++;
            return repeated.charAt(index % repeated.length());
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            throw new AssertionError("a text past the limit was copied");
        }
    }

    /** Each code point is one or two units, so a text of more than twice the limit in units is refused unread. */
    @Test
    void noCharacterIsReadOfATextOfMoreThanTwiceTheLimit() {
        for (int length : new int[] {257, 1 << 20, Integer.MAX_VALUE}) {
            Watched text = new Watched(length, "1");
            assertNothingQuiet(NumberGrammar.JSON, text, 0, length);
            refused(NumberGrammar.JSON, text, 0, length).forEach((read, answer) -> assertEquals(TOO_LONG, answer, read));
            assertEquals(0, text.read, () -> "of " + length + " characters");
        }
    }

    /**
     * A text of 129 to 256 units is read only while its pairs could still bring it within the limit, one unit at a
     * time and a pair's two: 256 units of {@code 1} are told by the first, 200 by the 57th, when too few are left to
     * hold the 72 pairs it needs, and 129 by the 128th. 256 units of pairs are 128 code points, fewer than a least
     * length of 129, and are counted to their end; no text has more than twice the limit read.
     */
    @Test
    void aTextIsCountedNoFurtherThanTheLimit() {
        NumberParser parser = integral(NumberGrammar.JSON);
        for (int[] each : new int[][] {{256, 1}, {200, 57}, {129, 128}}) {
            Watched text = new Watched(each[0], "1");
            assertEquals(TOO_LONG, told(-1L, r -> parser.parseLong(text, 0, each[0], r)));
            assertEquals(each[1], text.read, () -> "of " + each[0] + " characters");
        }
        Watched pairs = new Watched(256, PAIR);
        NumberParser least = integral(NumberGrammar.builder().minLength(129).maxLength(1_024).build());
        assertEquals("MIN_LENGTH", told(-1L, r -> least.parseLong(pairs, 0, 256, r)));
        assertEquals(256, pairs.read);
    }

    @Test
    void aRefusedRangeIsCountedFromItsOwnStart() {
        String buffer = "1".repeat(500);
        assertEquals(new BigInteger("1".repeat(128)),
                ((NumberForm.IntegerForm) NumberGrammar.JSON.parse(buffer, 300, 428)).digits().transform(BigInteger::new));
        assertEquals(TOO_LONG, raised(300, () -> NumberGrammar.JSON.parse(buffer, 300, 429)));
        assertThrows(IndexOutOfBoundsException.class, () -> NumberGrammar.JSON.parse(buffer, 300, 501));
        assertThrows(IndexOutOfBoundsException.class, () -> integral(NumberGrammar.JSON)
                .parseLong(buffer, 0, 501, NumberRefusal.throwing()));
    }

    @Test
    void aScanHasNoLimit() {
        String run = "1".repeat(5_000);
        assertEquals(5_000, NumberGrammar.JSON.scan(run, 0, 5_000));
        assertEquals(~5_001, NumberGrammar.JSON.scan(run + ".x", 0, 5_002));
        assertEquals(5_000, NumberGrammar.builder().maxLength(1).build().scan(run + ",", 0, 5_001));
    }

    // ── The digits of an integer ────────────────────────────────────────

    private static String integer(NumberParser parser, String text) {
        String answer = raised(0, () -> parser.parseBigInteger(text));
        String buffer = "9" + text + "9";
        assertEquals(answer, told(null, (RefusingRead<BigInteger>) r -> parser.parseBigInteger(buffer, 1,
                1 + text.length(), r)), text);
        return answer;
    }

    @Test
    void anIntegerReadFromADecimalIsHeldToTheLimitOnItsDigits() {
        NumberParser parser = integral(all().build());
        assertEquals("read " + BigInteger.TEN.pow(127), integer(parser, "1e127"));
        assertEquals(TOO_LONG, integer(parser, "1e128"));
        assertEquals(TOO_LONG, integer(parser, "-1e128"));
        assertEquals("read " + BigInteger.TEN.pow(127), integer(parser, "0.0001e131"));
        assertEquals(TOO_LONG, integer(parser, "0.0001e132"));
        assertEquals("read " + BigInteger.TEN.pow(127).multiply(BigInteger.valueOf(12)).divide(BigInteger.TEN),
                integer(parser, "1_2.00e126"));
        assertEquals(TOO_LONG, integer(parser, "12.00e127"));
        assertEquals(TOO_LONG, integer(parser, "1e99999999999"));
        assertEquals("read 0", integer(parser, "0.0e99999999999"));
        assertEquals("DECIMAL 1", integer(parser, "1.5e-700000000"));
        // Its text alone is counted, and not its 152 digits.
        assertEquals("read " + new BigInteger("f".repeat(126), 16), integer(parser, "0x" + "f".repeat(126)));
    }

    @Test
    void theDigitsAreJudgedBeforeABoundAndOnlyOfAnExactRead() {
        NumberParser bounded = NumberParser.builder(NumberGrammar.JSON).allowIntegralDecimals(true)
                .min(BigDecimal.ZERO).max(BigDecimal.TEN).multipleOf(new BigDecimal("3")).build();
        assertEquals(TOO_LONG, integer(bounded, "1e128"));
        assertEquals(TOO_LONG, integer(bounded, "-1e128"));
        assertEquals("MAX", integer(bounded, "1e127"));
        assertEquals("DECIMAL 1", integer(NumberParser.builder(NumberGrammar.JSON).build(), "1e128"));
        NumberParser parser = integral(NumberGrammar.JSON);
        assertEquals("RANGE 0", raised(0, () -> parser.parseLong("1e128")));
        assertEquals(1e128, parser.parseDouble("1e128"));
        assertEquals(1e-300, parser.parseDouble("1e-300"));
        assertEquals(TOO_LONG, decimal(bounded, "1e128"));
        assertEquals(TOO_LONG, decimal(bounded, "-1e-128"));
        assertEquals("MAX", decimal(bounded, "1e127"));
        assertEquals("MULTIPLE_OF", decimal(bounded, "1e-127"));
    }

    private static String decimal(NumberParser parser, String text) {
        String answer = raised(0, () -> parser.parseBigDecimal(text));
        String buffer = "9" + text + "9";
        assertEquals(answer, told(null, (RefusingRead<BigDecimal>) r -> parser.parseBigDecimal(buffer, 1,
                1 + text.length(), r)), text);
        return answer;
    }

    /** The limit, the values of so many digits, each way an exponent and a zero may write them, and those of one more. */
    @Test
    void aDecimalIsHeldToTheLimitOnItsDigitsWrittenOut() {
        for (int limit : new int[] {5, 128, 1_024}) {
            NumberParser parser = NumberParser.builder(all().maxLength(limit).build()).build();
            int most = limit - 1;
            for (String text : List.of("1e" + most, "-1e-" + most, "0e-" + most, "9E+" + most)) {
                if (text.length() <= limit) {
                    assertEquals("read " + new BigDecimal(text), decimal(parser, text));
                }
            }
            for (String text : List.of("1e" + limit, "1e-" + limit, "0e-" + limit, "1e-" + 10 * limit)) {
                assertEquals(TOO_LONG, decimal(parser, text));
            }
            assertEquals("read 0", decimal(parser, "0e" + limit));
        }
        NumberParser parser = NumberParser.builder(all().build()).build();
        assertEquals("read " + new BigDecimal("12e126"), decimal(parser, "1_2e1_26"));
        assertEquals(TOO_LONG, decimal(parser, "12e127"));
        assertEquals("read " + new BigDecimal("0.0012e130"), decimal(parser, "0.0012e130"));
        assertEquals(TOO_LONG, decimal(parser, ".0012e131"));
        assertEquals("read " + new BigDecimal("1.2e-126"), decimal(parser, "1.2e-126"));
        assertEquals(TOO_LONG, decimal(parser, "1.2e-127"));
        assertEquals("read " + new BigDecimal("0.00e-125"), decimal(parser, "0.00e-125"));
        assertEquals(TOO_LONG, decimal(parser, "0.00e-126"));
        // Its text alone is counted, and not its 152 digits.
        assertEquals("read " + new BigInteger("f".repeat(126), 16), decimal(parser, "0x" + "f".repeat(126)));
        for (String exponent : List.of("2147483647", "2147483648", "4294967296", "18446744073709551616")) {
            assertEquals(TOO_LONG, decimal(parser, "1e" + exponent));
            assertEquals(TOO_LONG, decimal(parser, "1e-" + exponent));
            assertEquals(TOO_LONG, decimal(parser, "0e-" + exponent));
            assertEquals("read 0", decimal(parser, "0.000e" + exponent));
        }
    }

    /** Texts made at random, under limits about their own count, against the count of the JDK's plain string of each. */
    @Test
    void theDigitsOfADecimalAreThoseOfItsPlainString() {
        int[] answered = new int[2];
        for (int i = 0; i < 20_000; i++) {
            String digits = (RANDOM.nextInt(3) == 0 ? "0" : digits(1 + RANDOM.nextInt(9), 10)) + (RANDOM.nextBoolean() ? ""
                    : "." + "0".repeat(RANDOM.nextInt(6)) + RANDOM.nextInt(RANDOM.nextBoolean() ? 1 : 1_000));
            String text = (RANDOM.nextBoolean() ? "-" : "") + digits + "e" + RANDOM.nextInt(-40, 41);
            BigDecimal value = new BigDecimal(text);
            String plain = value.abs().toPlainString();
            int count = value.signum() == 0 && value.scale() <= 0 ? 1 : plain.replace(".", "").length();
            int limit = Math.max(text.length(), count + RANDOM.nextInt(-2, 2));
            NumberParser parser = NumberParser.builder(all().maxLength(limit).build()).build();
            boolean read = count <= limit;
            assertEquals(read ? "read " + (value.signum() == 0 && value.scale() < 0 ? "0" : value) : TOO_LONG,
                    decimal(parser, text), () -> text + " under " + limit);
            answered[read ? 0 : 1]++;
        }
        assertTrue(answered[0] > 2_000 && answered[1] > 2_000, () -> answered[0] + " read, " + answered[1] + " refused");
    }

    /**
     * The two values farthest apart that a read answers: their sum has 2,047 digits, and takes microseconds. Without the
     * limit, {@code 1e999999999} and 1 make a sum of a billion digits.
     */
    @Test
    void theSlowestSumOfTwoDecimalsReadIsSoonMade() {
        NumberParser parser = NumberParser.builder(all().maxLength(1_024).build()).build();
        BigDecimal large = parser.parseBigDecimal("9e1023");
        BigDecimal small = parser.parseBigDecimal("9e-1023");
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            for (int i = 0; i < 1_000; i++) {
                assertEquals(2_047, large.add(small).precision());
            }
        });
    }

    @Test
    void theDigitsFollowTheLimitTheGrammarIsGiven() {
        NumberParser five = integral(NumberGrammar.builder().maxLength(5).build());
        assertEquals("read 10000", integer(five, "1e4"));
        assertEquals(TOO_LONG, integer(five, "1e5"));
        NumberParser widest = integral(NumberGrammar.builder().maxLength(1_024).build());
        assertEquals("read 1" + "0".repeat(1_023), integer(widest, "1e1023"));
        assertEquals(TOO_LONG, integer(widest, "1e1024"));
        assertEquals(TOO_LONG, integer(widest, "1e99999999999"));
        String opening = "1" + "0".repeat(1_000);
        assertEquals("read " + opening + "0".repeat(23), integer(widest, opening + "e23"));
        assertEquals(TOO_LONG, integer(widest, opening + "e24"));
        assertEquals("DECIMAL 1001", integer(widest, opening + "e-1001"));
        assertEquals("read 1", integer(widest, opening + "e-1000"));
    }

    // ── The options ─────────────────────────────────────────────────────

    /** Every text about the ends of each pair of options, against the rule written out. */
    @Test
    void theTwoLengthsAdmitWhatTheySayAndNameTheOneBroken() {
        int[] ends = {0, 1, 2, 5, 127, 128, 129, 1_023, 1_024};
        for (int min : ends) {
            for (int max : ends) {
                NumberGrammar.Builder builder = all().minLength(min).maxLength(max);
                if (max == 0 || min > max) {
                    assertThrows(IllegalArgumentException.class, builder::build);
                    continue;
                }
                NumberGrammar grammar = builder.build();
                for (int end : ends) {
                    for (int n = Math.max(1, end - 1); n <= end + 1; n++) {
                        String digits = "1".repeat(n);
                        String of = n + " bytes, min " + min + ", max " + max;
                        String refusal = n < min ? "MIN_LENGTH" : n > max ? "MAX_LENGTH" : null;
                        assertEquals(refusal == null, grammar.isValid(digits), of);
                        assertEquals(refusal == null ? "read " + digits : refusal,
                                raised(0, () -> integral(grammar).parseBigInteger(digits)), of);
                        assertEquals(refusal == null ? "CHARACTER 0" : refusal,
                                raised(0, () -> grammar.parse("x".repeat(digits.length()))), of);
                    }
                }
            }
        }
    }

    @Test
    void everyReadRefusesATextTooShort() {
        NumberGrammar fiveOrMore = all().minLength(5).build();
        for (String text : List.of("", "1", "x", "0x1p", "1/23", "1+2i")) {
            assertRefusedByEveryRead(fiveOrMore, text, "MIN_LENGTH");
        }
        assertRefusedByEveryRead(fiveOrMore, "xxxxx", "CHARACTER 0");
        assertRefusedByEveryRead(all().minLength(0).build(), "", "END 0");
        assertEquals(1, fiveOrMore.scan("1", 0, 1));
        // The integer has 100 digits, and only maxLength is held on those.
        assertEquals("read " + BigInteger.TEN.pow(99), integer(integral(all().minLength(4).build()), "1e99"));
        assertEquals("read 1", integer(integral(all().minLength(4).build()), "10e-1"));
    }

    @Test
    void optionsThatAdmitNothingOrArePastTheGreatestBuildNoGrammar() {
        for (int value : new int[] {0, -1, 1_025, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            refusesToBuild("maxLength is " + value + ", and it is 1 to 1024", NumberGrammar.builder().maxLength(value));
        }
        for (int value : new int[] {-1, Integer.MIN_VALUE}) {
            refusesToBuild("minLength is " + value + ", and no length is negative",
                    NumberGrammar.builder().minLength(value));
        }
        refusesToBuild("minLength 6 is above maxLength 5, so the grammar would admit nothing",
                NumberGrammar.builder().minLength(6).maxLength(5));
        refusesToBuild("minLength 129 is above maxLength 128, so the grammar would admit nothing",
                NumberGrammar.builder().minLength(129));
    }

    /** The builder is not spent by a refusal: the options given next are built, each the last given. */
    private static void refusesToBuild(String message, NumberGrammar.Builder builder) {
        assertEquals(message, assertThrows(IllegalArgumentException.class, builder::build).getMessage());
        assertTrue(builder.minLength(1).maxLength(1).build().isValid("1"));
    }

    @Test
    void aBoundsLengthRaisesNoLimitOfTheText() {
        BigDecimal bound = new BigDecimal("1".repeat(1_024));
        NumberParser parser = NumberParser.builder(NumberGrammar.JSON).min(bound).build();
        assertEquals(TOO_LONG, raised(0, () -> parser.parseBigInteger("1".repeat(1_024))));
        assertEquals("MIN", raised(0, () -> parser.parseBigInteger("1".repeat(128))));
    }

    @Test
    void aRefusalStatesTheLimitInForceAndNothingOfTheText() {
        NumberGrammar grammar = NumberGrammar.builder().minLength(5).maxLength(40).build();
        NumberParser parser = integral(grammar);
        assertMessage("the text is shorter than minLength, 5 code points", () -> grammar.parse("1234"));
        assertMessage("the text is shorter than minLength, 5 code points", () -> parser.parseLong("éééé"));
        assertMessage("the text is longer than maxLength, 40 code points", () -> grammar.parse("1".repeat(41)));
        assertMessage("the text is longer than maxLength, 40 code points", () -> parser.parseDouble(PAIR.repeat(41)));
        assertMessage("the value has more digits than maxLength, 40, when written out",
                () -> parser.parseBigInteger("12e39"));
        assertMessage("the value has more digits than maxLength, 128, when written out", () -> integral(NumberGrammar.JSON)
                .parseBigInteger("[1e128]", 1, 6, NumberRefusal.throwing()));
        assertMessage("the value has more digits than maxLength, 128, when written out",
                () -> integral(NumberGrammar.JSON).parseBigDecimal("1e-128"));
    }

    private static void assertMessage(String message, Supplier<Object> read) {
        assertEquals(message, assertThrows(NumberConstraintException.class, read::get).getMessage());
    }

    /** A length passed on to the throwing refusal's {@code constraint} is thrown without its figure, not given it. */
    @Test
    void aLengthPassedOnToTheThrowingRefusalIsThrown() {
        NumberRefusal<Long> lambda = NumberRefusal.of((text, begin, end, reason, index) -> -1L,
                NumberRefusal.<Long>throwing()::constraint);
        NumberConstraintException e = assertThrows(NumberConstraintException.class,
                () -> integral(NumberGrammar.JSON).parseLong("1".repeat(129), 0, 129, lambda));
        assertEquals(Constraint.MAX_LENGTH, e.constraint());
        NumberRefusal<BigInteger> other = NumberRefusal.of((text, begin, end, reason, index) -> null,
                NumberRefusal.<BigInteger>throwing()::constraint);
        assertMessage("the text is longer than maxLength, as written or when written out with no exponent",
                () -> integral(NumberGrammar.JSON).parseBigInteger("1e128", 0, 5, other));
        NumberGrammar two = NumberGrammar.builder().minLength(2).build();
        assertMessage("the text is shorter than minLength", () -> integral(two).parseBigInteger("1", 0, 1, other));
    }

    /** Each kind reaches its own function, and none of the library's: no default throws in its place. */
    @Test
    void aRefusalMadeByOfAnswersEachKindByItsOwnFunction() {
        List<String> told = new ArrayList<>();
        NumberRefusal<BigDecimal> refusal = NumberRefusal.of((text, begin, end, reason, index) -> {
            told.add("syntax " + reason + " " + index);
            return BigDecimal.ONE;
        }, (text, begin, end, constraint) -> {
            told.add("constraint " + constraint + " " + begin + " " + end);
            return BigDecimal.TEN;
        });
        NumberParser bounded = NumberParser.builder(NumberGrammar.builder().minLength(2).build())
                .max(new BigDecimal("100")).build();
        assertEquals(BigDecimal.ONE, bounded.parseBigDecimal("[12x]", 1, 4, refusal));
        assertEquals(BigDecimal.TEN, bounded.parseBigDecimal("[1]", 1, 2, refusal));
        assertEquals(BigDecimal.TEN, bounded.parseBigDecimal("[150]", 1, 4, refusal));
        assertEquals(List.of("syntax CHARACTER 3", "constraint MIN_LENGTH 1 2", "constraint MAX 1 4"), told);
        assertThrows(NullPointerException.class, () -> NumberRefusal.of(null, NumberRefusal.throwing()::constraint));
        assertThrows(NullPointerException.class, () -> NumberRefusal.of(NumberRefusal.throwing()::syntax, null));
    }

    /** A refusal of functions that never throw never throws, for a text past every grammar's limit on its length. */
    @Test
    void aRefusalMadeByOfNeverThrowsForALongText() {
        String longest = "1".repeat(100_000);
        NumberParser parser = NumberParser.builder(NumberGrammar.JSON).build();
        assertEquals(-1L, parser.parseLong(longest, 0, longest.length(), NumberRefusal.of(
                (text, begin, end, reason, index) -> -1L, (text, begin, end, constraint) -> -1L)));
        assertEquals(-1.0, parser.parseDouble(longest, 0, longest.length(), NumberRefusal.of(
                (text, begin, end, reason, index) -> -1.0, (text, begin, end, constraint) -> -1.0)));
        assertEquals(null, parser.parseBigInteger(longest, 0, longest.length(), NumberRefusal.of(
                (text, begin, end, reason, index) -> null, (text, begin, end, constraint) -> null)));
        assertEquals(null, parser.parseBigDecimal(longest, 0, longest.length(), NumberRefusal.of(
                (text, begin, end, reason, index) -> null, (text, begin, end, constraint) -> null)));
    }

    /** The refusal is no functional interface, and none of its methods has a default. */
    @Test
    void everyRefusalMethodIsRequired() {
        assertFalse(NumberRefusal.class.isAnnotationPresent(FunctionalInterface.class));
        for (Method method : NumberRefusal.class.getDeclaredMethods()) {
            assertFalse(method.isDefault(), method::toString);
        }
    }

    // ── The longest texts there are ─────────────────────────────────────

    private static final Random RANDOM = new Random(14);

    private static String digits(int count, int radix) {
        StringBuilder digits = new StringBuilder().append(Character.forDigit(1 + RANDOM.nextInt(radix - 1), radix));
        while (digits.length() < count) {
            digits.append(Character.forDigit(RANDOM.nextInt(radix), radix));
        }
        return digits.toString();
    }

    /** A text of 1,024 characters is read by the calls a short one is, so it is held to the same oracles. */
    @Test
    void theLongestTextsAreReadExactly() {
        NumberParser parser = integral(TestGrammars.ALL_ON);
        assertTimeoutPreemptively(Duration.ofSeconds(20), () -> {
            for (int i = 0; i < 200; i++) {
                String integer = digits(1_024, 10);
                assertEquals(new BigInteger(integer), parser.parseBigInteger(integer));
                String based = "0x" + digits(1_022, 16);
                assertEquals(new BigInteger(based.substring(2), 16), parser.parseBigInteger(based));
                int whole = 1 + RANDOM.nextInt(1_000);
                String decimal = digits(whole, 10) + "." + digits(1_017 - whole, 10) + "e-" + (whole + RANDOM.nextInt(7));
                BigDecimal exact = new BigDecimal(decimal);
                assertEquals(exact, parser.parseBigDecimal(decimal));
                assertEquals(exact.doubleValue(), parser.parseDouble(decimal));
                assertEquals(exact.floatValue(), parser.parseBinary32(decimal));
                String zeros = "0".repeat(RANDOM.nextInt(1_000));
                String integral = "7" + "0".repeat(1_023 - zeros.length() - 5) + "." + zeros;
                assertEquals(new BigDecimal(integral).toBigIntegerExact(), parser.parseBigInteger(integral));
            }
        });
    }

    /** A hex float of 1,024 characters at the exponents a double's end at, and at an {@code int}'s, by its exact value. */
    @Test
    void theLongestHexFloatsAreReadExactly() {
        NumberParser parser = integral(TestGrammars.ALL_ON);
        for (int i = 0; i < 400; i++) {
            int whole = RANDOM.nextInt(1_000);
            String point = digits(whole + 1, 16) + "." + digits(1_004 - whole, 16);
            BigDecimal digits = new BigDecimal(new BigInteger(point.replace(".", ""), 16));
            int fraction = 4 * (1_004 - whole);
            int exponent = RANDOM.nextInt(-5_100, 5_100);
            int binary = exponent - fraction;
            BigDecimal exact = binary >= 0 ? digits.multiply(new BigDecimal(BigInteger.TWO.pow(binary)))
                    : digits.divide(new BigDecimal(BigInteger.TWO.pow(-binary)));
            String text = "0x" + point + "p" + exponent;
            assertTrue(text.length() <= 1_024, () -> text.length() + " characters");
            assertEquals(exact.doubleValue(), parser.parseHexFloat(text), text);
            assertEquals(exact.floatValue(), parser.parseHexFloat32(text), text);
        }
        String tiny = "0x0." + "0".repeat(1_000) + "1p";
        String large = "0x1" + "0".repeat(1_000) + "p-";
        for (String exponent : List.of("2147483647", "2147483648", "2147487647", "99999999999")) {
            assertEquals(Double.POSITIVE_INFINITY, parser.parseHexFloat(tiny + exponent));
            assertEquals(0.0, parser.parseHexFloat(large + exponent));
            assertEquals(Float.POSITIVE_INFINITY, parser.parseHexFloat32(tiny + exponent));
            assertEquals(0.0f, parser.parseHexFloat32(large + exponent));
        }
    }

    // ── The README ──────────────────────────────────────────────────────

    @Test
    void theReadmeStatesTheDefault() throws IOException {
        String readme = Files.readString(Path.of("README.md"));
        int limit = NumberGrammar.DEFAULT_MAX_LENGTH;
        assertTrue(NumberGrammar.JSON.isValid("1".repeat(limit)));
        assertEquals(TOO_LONG, raised(0, () -> NumberGrammar.JSON.parse("1".repeat(limit + 1))));
        List<String> defaults = readme.lines().dropWhile(line -> !line.startsWith("| What is read | Default | At most |"))
                .skip(2).takeWhile(line -> line.startsWith("|")).map(row -> row.split("\\|"))
                .map(cells -> cells[2].strip() + " to " + cells[3].strip()).toList();
        String stated = limit + " to " + String.format(Locale.ROOT, "%,d", NumberGrammar.GREATEST_MAX_LENGTH);
        assertEquals(List.of(stated, stated), defaults);
        assertTrue(readme.contains("A text of more than " + limit + " code points is refused for its length"));
        assertTrue(readme.contains("to " + limit + " code points unless"));
    }

    /** The README's examples, as they stand there. */
    @Test
    void theReadmesExamplesDoWhatItSays() throws IOException {
        String readme = Files.readString(Path.of("README.md"));
        assertTrue(readme.contains("NumberGrammar longer = NumberGrammar.builder().maxLength(1_000).build();"));
        NumberGrammar longer = NumberGrammar.builder().maxLength(1_000).build();
        assertTrue(readme.contains("BigInteger modulus = wide.parseBigInteger(\"1\".repeat(617));"));
        NumberParser wide = NumberParser.builder(longer).build();
        assertEquals(new BigInteger("1".repeat(617)), wide.parseBigInteger("1".repeat(617)));
        assertEquals(TOO_LONG, raised(0, () -> NumberParser.builder(NumberGrammar.JSON).build()
                .parseBigInteger("1".repeat(617))));
        assertTrue(readme.contains("`1e-300` has\n301 digits."));
        NumberParser shortest = NumberParser.builder(NumberGrammar.builder().maxLength(6).build()).build();
        assertEquals(1e-300, shortest.parseDouble("1e-300"));
        assertEquals(TOO_LONG, decimal(NumberParser.builder(all().maxLength(300).build()).build(), "1e-300"));
        assertEquals("read 1E-300", decimal(NumberParser.builder(all().maxLength(301).build()).build(), "1e-300"));
        assertTrue(readme.contains("form.isEmpty() && grammar.scan(token, 0, token.length()) == token.length()"));
        for (String token : List.of("1".repeat(129), "x".repeat(129))) {
            assertEquals(Optional.empty(), NumberGrammar.JSON.tryParse(token));
            assertEquals(token.startsWith("1"), NumberGrammar.JSON.scan(token, 0, token.length()) == token.length());
        }
    }
}
