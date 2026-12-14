package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * The limit on a text's length, through each entry point that holds it: what it counts, that it comes before every other
 * refusal and reads no text to be told, that a {@code BigInteger} read holds it on its value's digits, and the options
 * that move it. The suite holds the texts at the limit and past it; what no case states is here.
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
        answers.put("parseHexFloat", raised(b, () -> g.parseHexFloat(t, b, e)));
        answers.put("parseBinary32", raised(b, () -> g.parseBinary32(t, b, e)));
        answers.put("parseLong", raised(b, () -> p.parseLong(t, b, e, NumberRefusal.throwing())));
        answers.put("parseDouble", raised(b, () -> p.parseDouble(t, b, e, NumberRefusal.throwing())));
        answers.put("parseBigInteger", raised(b, () -> p.parseBigInteger(t, b, e, NumberRefusal.throwing())));
        answers.put("parseBigDecimal", raised(b, () -> p.parseBigDecimal(t, b, e, NumberRefusal.throwing())));
        if (b == 0 && e == t.length()) {
            answers.put("parse, whole", raised(0, () -> g.parse(t)));
            answers.put("parseRational, whole", raised(0, () -> g.parseRational(t)));
            answers.put("parseComplex, whole", raised(0, () -> g.parseComplex(t)));
            answers.put("parseHexFloat, whole", raised(0, () -> g.parseHexFloat(t)));
            answers.put("parseBinary32, whole", raised(0, () -> g.parseBinary32(t)));
            answers.put("parseLong, whole", raised(0, () -> p.parseLong(t)));
            answers.put("parseDouble, whole", raised(0, () -> p.parseDouble(t)));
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
                "parseHexFloat, refusal", told(Double.NaN, r -> g.parseHexFloat(t, b, e, r)),
                "parseBinary32, refusal", told(Float.NaN, r -> g.parseBinary32(t, b, e, r)),
                "parseLong, refusal", told(-1L, r -> p.parseLong(t, b, e, r)),
                "parseDouble, refusal", told(Double.NaN, r -> p.parseDouble(t, b, e, r)),
                "parseBigInteger, refusal", told(null, (RefusingRead<BigInteger>) r -> p.parseBigInteger(t, b, e, r)),
                "parseBigDecimal, refusal",
                told(null, (RefusingRead<BigDecimal>) r -> p.parseBigDecimal(t, b, e, r))));
    }

    private static void assertNothingQuiet(NumberGrammar g, CharSequence t, int b, int e) {
        assertEquals(List.of(Optional.empty(), Optional.empty(), Optional.empty(), OptionalDouble.empty()),
                List.of(g.tryParse(t, b, e), g.tryParseRational(t, b, e), g.tryParseComplex(t, b, e),
                        g.tryParseHexFloat(t, b, e)));
        assertEquals(List.of(false, false, false, false),
                List.of(g.isValid(t, b, e), g.isRational(t, b, e), g.isComplex(t, b, e), g.isHexFloat(t, b, e)));
        if (b == 0 && e == t.length()) {
            assertEquals(List.of(Optional.empty(), Optional.empty(), Optional.empty(), OptionalDouble.empty()),
                    List.of(g.tryParse(t), g.tryParseRational(t), g.tryParseComplex(t), g.tryParseHexFloat(t)));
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

    /** A character of two {@code char}s is two, and a range is as long as its own two ends say. */
    @Test
    void theLimitIsOfTheTextsOwnLength() {
        NumberGrammar grammar = all().build();
        assertRefusedByEveryRead(grammar, PAIR.repeat(64), "CHARACTER 0");
        assertRefusedByEveryRead(grammar, PAIR.repeat(64) + "1", TOO_LONG);
        assertRefusedByEveryRead(grammar, "\uD835".repeat(128), "CHARACTER 0");
        assertRefusedByEveryRead(grammar, "\uD835".repeat(129), TOO_LONG);
        assertEquals("CHARACTER 126", raised(0, () -> grammar.parse("1".repeat(126) + PAIR)));
        assertEquals(TOO_LONG, raised(0, () -> grammar.parse("1".repeat(127) + PAIR)));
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

    @Test
    void noCharacterOfATextIsReadToRefuseItsLength() {
        for (int length : new int[] {129, 1 << 20, Integer.MAX_VALUE}) {
            assertNoCharacterRead(NumberGrammar.JSON, length, TOO_LONG);
        }
        assertNoCharacterRead(all().minLength(3).build(), 2, "MIN_LENGTH");
        assertNoCharacterRead(all().length(3).build(), 2, "LENGTH");
        assertNoCharacterRead(all().length(3).build(), 4, "LENGTH");
    }

    private static void assertNoCharacterRead(NumberGrammar grammar, int length, String refusal) {
        Watched text = new Watched(length, "1");
        assertNothingQuiet(grammar, text, 0, length);
        refused(grammar, text, 0, length).forEach((read, answer) -> assertEquals(refusal, answer, read));
        assertEquals(0, text.read, () -> "of " + length + " characters");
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
    void theDigitsAreJudgedBeforeABoundAndOnlyForAnInteger() {
        NumberParser bounded = NumberParser.builder(NumberGrammar.JSON).allowIntegralDecimals(true)
                .min(BigDecimal.ZERO).max(BigDecimal.TEN).multipleOf(new BigDecimal("3")).build();
        assertEquals(TOO_LONG, integer(bounded, "1e128"));
        assertEquals(TOO_LONG, integer(bounded, "-1e128"));
        assertEquals("MAX", integer(bounded, "1e127"));
        assertEquals("DECIMAL 1", integer(NumberParser.builder(NumberGrammar.JSON).build(), "1e128"));
        NumberParser parser = integral(NumberGrammar.JSON);
        assertEquals("RANGE 0", raised(0, () -> parser.parseLong("1e128")));
        assertEquals(1e128, parser.parseDouble("1e128"));
        assertEquals(new BigDecimal("1e128"), parser.parseBigDecimal("1e128"));
    }

    @Test
    void theDigitsFollowTheLimitTheGrammarIsGiven() {
        NumberParser five = integral(NumberGrammar.builder().maxLength(5).build());
        assertEquals("read 10000", integer(five, "1e4"));
        assertEquals(TOO_LONG, integer(five, "1e5"));
        NumberParser widest = integral(NumberGrammar.builder().maxLength(Integer.MAX_VALUE).build());
        assertEquals(TOO_LONG, integer(widest, "1e2147483647"));
        assertEquals("RANGE 0", integer(widest, "1e2147483646"));
        assertEquals("RANGE 0", integer(integral(TestGrammars.JSON), "1e2147483647"));
        // A text of more than LongText.LONG characters takes another path to the same verdicts.
        NumberParser thousands = integral(NumberGrammar.builder().maxLength(3_000).build());
        String long2500 = "1" + "0".repeat(2_500);
        assertEquals("read " + long2500 + "0".repeat(499), integer(thousands, long2500 + "e499"));
        assertEquals(TOO_LONG, integer(thousands, long2500 + "e500"));
        assertEquals("DECIMAL 2501", integer(thousands, long2500 + "e-2501"));
        assertEquals("read 1", integer(thousands, long2500 + "e-2500"));
    }

    // ── The options ─────────────────────────────────────────────────────

    /** Every text of 1 to 12 characters and of 126 to 202 under options about it, against the rule written out. */
    @Test
    void theThreeLengthsAreJudgedInOrderAndNameTheFirstBroken() {
        Integer[] values = {null, 1, 2, 5, 127, 128, 129, 200};
        int judged = 0;
        for (Integer min : values) {
            for (Integer max : values) {
                for (Integer length : values) {
                    NumberGrammar.Builder builder = all();
                    if (min != null) {
                        builder.minLength(min);
                    }
                    if (max != null) {
                        builder.maxLength(max);
                    }
                    if (length != null) {
                        builder.length(length);
                    }
                    int most = max != null ? max : length != null ? Integer.MAX_VALUE : 128;
                    if (min != null && min > most || length != null && (min != null && length < min || length > most)) {
                        assertThrows(IllegalArgumentException.class, builder::build);
                        continue;
                    }
                    NumberGrammar grammar = builder.build();
                    for (int n = 1; n <= 202; n = n == 12 ? 126 : n + 1) {
                        String refusal = min != null && n < min ? "MIN_LENGTH" : n > most ? "MAX_LENGTH"
                                : length != null && n != length ? "LENGTH" : null;
                        String digits = "1".repeat(n);
                        String of = n + " characters, min " + min + ", max " + max + ", length " + length;
                        assertEquals(refusal == null, grammar.isValid(digits), of);
                        assertEquals(refusal == null ? "read " + digits : refusal,
                                raised(0, () -> integral(grammar).parseBigInteger(digits)), of);
                        assertEquals(refusal == null ? "CHARACTER 0" : refusal,
                                raised(0, () -> grammar.parse("x".repeat(digits.length()))), of);
                        judged++;
                    }
                }
            }
        }
        assertTrue(judged > 10_000, judged + " texts judged");
    }

    @Test
    void everyReadRefusesATextTooShortOrOfAnotherLength() {
        NumberGrammar fiveOrMore = all().minLength(5).build();
        NumberGrammar five = all().length(5).build();
        for (String text : List.of("", "1", "x", "0x1p", "1/23", "1+2i")) {
            assertRefusedByEveryRead(fiveOrMore, text, "MIN_LENGTH");
            assertRefusedByEveryRead(five, text, "LENGTH");
        }
        assertRefusedByEveryRead(fiveOrMore, "xxxxx", "CHARACTER 0");
        assertRefusedByEveryRead(five, "xxxxx", "CHARACTER 0");
        assertRefusedByEveryRead(five, "111111", "LENGTH");
        assertRefusedByEveryRead(all().minLength(0).build(), "", "END 0");
        assertEquals(1, five.scan("1", 0, 1));
        assertEquals(1, fiveOrMore.scan("1", 0, 1));
    }

    /** An integer's digits are held to {@code maxLength} alone, or where a {@code length} replaced its default, the more. */
    @Test
    void theDigitsAreHeldToMaxLengthAlone() {
        NumberParser three = integral(all().length(3).build());
        assertEquals("read 1000000000", integer(three, "1e9"));
        assertEquals("read " + BigInteger.TEN.pow(99), integer(integral(all().minLength(4).build()), "1e99"));
        assertEquals("LENGTH", integer(three, "1000"));
        NumberParser raised = integral(all().length(150).build());
        String opening = "1" + "0".repeat(145);
        assertEquals("read 1" + "0".repeat(149), integer(raised, opening + "e004"));
        assertEquals(TOO_LONG, integer(raised, opening + "e005"));
    }

    @Test
    void optionsThatAdmitNoNumberBuildNoGrammar() {
        for (int value : new int[] {0, -1, -128, Integer.MIN_VALUE}) {
            refusesToBuild("maxLength is " + value + ", and no number has fewer characters than 1",
                    NumberGrammar.builder().maxLength(value));
            refusesToBuild("length is " + value + ", and no number has fewer characters than 1",
                    NumberGrammar.builder().length(value));
        }
        refusesToBuild("minLength is -1, and no length is negative", NumberGrammar.builder().minLength(-1));
        refusesToBuild("minLength 6 is above maxLength 5, so the grammar would admit nothing",
                NumberGrammar.builder().minLength(6).maxLength(5));
        refusesToBuild("minLength 6 is above length 5, so the grammar would admit nothing",
                NumberGrammar.builder().minLength(6).length(5));
        refusesToBuild("minLength 129 is above the default maxLength 128, so the grammar would admit nothing",
                NumberGrammar.builder().minLength(129));
        assertTrue(NumberGrammar.builder().minLength(129).length(130).build().isValid("1".repeat(130)));
        assertTrue(NumberGrammar.builder().minLength(129).maxLength(129).build().isValid("1".repeat(129)));
        refusesToBuild("length 6 is above maxLength 5, so the grammar would admit nothing",
                NumberGrammar.builder().length(6).maxLength(5));
    }

    /** The builder is not spent by a refusal: the options given next are built. */
    private static void refusesToBuild(String message, NumberGrammar.Builder builder) {
        assertEquals(message, assertThrows(IllegalArgumentException.class, builder::build).getMessage());
        assertTrue(builder.minLength(1).maxLength(1).length(1).build().isValid("1"));
    }

    @Test
    void theLastLimitGivenHolds() {
        String long5000 = "1".repeat(5_000);
        assertTrue(NumberGrammar.builder().maxLength(1).unlimitedLength().build().isValid(long5000));
        assertEquals(false, NumberGrammar.builder().unlimitedLength().maxLength(1).build().isValid("11"));
        assertEquals("LENGTH", raised(0, () -> NumberGrammar.builder().length(5).unlimitedLength().build()
                .parse(long5000)));
        assertTrue(NumberGrammar.builder().minLength(129).unlimitedLength().build().isValid(long5000));
    }

    @Test
    void aBoundIsNotLimitedAndRaisesNoLimit() {
        BigDecimal bound = new BigDecimal("1".repeat(5_000));
        NumberParser parser = NumberParser.builder(NumberGrammar.JSON).min(bound).build();
        assertEquals(TOO_LONG, raised(0, () -> parser.parseBigInteger("1".repeat(5_000))));
        assertEquals("MIN", raised(0, () -> parser.parseBigInteger("1".repeat(128))));
    }

    @Test
    void aRefusalNamesTheOption() {
        assertEquals("\"" + "1".repeat(40) + "...\" is longer than maxLength, as written or in the digits of its value",
                assertThrows(NumberConstraintException.class, () -> NumberGrammar.JSON.parse("1".repeat(129)))
                        .getMessage());
    }

    /** A caller's function of {@code syntax} alone is not asked of a text past the limit: it is thrown, as a bound is. */
    @Test
    void aRefusalLambdaOfTheSyntaxAloneThrowsForTheLength() {
        NumberRefusal<Long> lambda = (text, begin, end, reason, index) -> -1L;
        NumberConstraintException e = assertThrows(NumberConstraintException.class,
                () -> integral(NumberGrammar.JSON).parseLong("1".repeat(129), 0, 129, lambda));
        assertEquals(Constraint.MAX_LENGTH, e.constraint());
    }

    // ── Where there is none ─────────────────────────────────────────────

    /** Each is refused on its digits and its exponent: built, the first takes minutes. */
    @Test
    void anIntegerNoBigIntegerHoldsIsRefusedBeforeItIsBuilt() {
        NumberParser parser = integral(TestGrammars.ALL_ON);
        NumberParser bounded = NumberParser.builder(TestGrammars.ALL_ON).allowIntegralDecimals(true)
                .min(BigDecimal.ZERO).multipleOf(new BigDecimal("3")).build();
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            for (String text : List.of("1e700000000", "1e646456993", "9e646456992", "1e2147483647", "1e2147483648",
                    "1e99999999999", "0.0001e646456997")) {
                assertEquals("RANGE 0", integer(parser, text), text);
                assertEquals("RANGE 0", integer(parser, "-" + text), text);
                assertEquals("MIN", integer(bounded, "-" + text), text);
            }
            assertEquals("MULTIPLE_OF", integer(bounded, "1e700000000"));
            assertEquals("RANGE 0", integer(bounded, "9e700000000"));
            assertEquals("read 0", integer(parser, "0e700000000"));
            assertEquals("RANGE 0", raised(0, () -> parser.parseLong("1e700000000")));
            assertEquals("RANGE 0", raised(0, () -> parser.parseDouble("1e700000000")));
            assertEquals(new BigDecimal("1e700000000"), parser.parseBigDecimal("1e700000000"));
        });
    }

    // ── The README ──────────────────────────────────────────────────────

    @Test
    void theReadmeStatesTheDefault() throws IOException {
        String readme = Files.readString(Path.of("README.md"));
        int limit = NumberGrammar.DEFAULT_MAX_LENGTH;
        assertTrue(NumberGrammar.JSON.isValid("1".repeat(limit)));
        assertEquals(TOO_LONG, raised(0, () -> NumberGrammar.JSON.parse("1".repeat(limit + 1))));
        List<String> defaults = readme.lines().dropWhile(line -> !line.startsWith("| What is read | Default |"))
                .skip(2).takeWhile(line -> line.startsWith("|")).map(row -> row.split("\\|")[2].strip()).toList();
        assertEquals(List.of(String.valueOf(limit), String.valueOf(limit)), defaults);
        assertTrue(readme.contains("A text of more than " + limit + " characters is refused for its length"));
        assertTrue(readme.contains("to " + limit + " characters unless"));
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
        assertTrue(readme.contains("NumberGrammar unlimited = NumberGrammar.builder().unlimitedLength().build();"));
        NumberGrammar unlimited = NumberGrammar.builder().unlimitedLength().build();
        assertTrue(unlimited.isValid("1".repeat(1_000_000)));
        assertTrue(readme.contains("NumberGrammar account = NumberGrammar.builder().length(12).build();"));
        NumberGrammar account = NumberGrammar.builder().length(12).build();
        assertEquals(List.of(false, true, false), List.of(account.isValid("1".repeat(11)),
                account.isValid("1".repeat(12)), account.isValid("1".repeat(13))));
        assertTrue(readme.contains("form.isEmpty() && grammar.scan(token, 0, token.length()) == token.length()"));
        for (String token : List.of("1".repeat(129), "x".repeat(129))) {
            assertEquals(Optional.empty(), NumberGrammar.JSON.tryParse(token));
            assertEquals(token.startsWith("1"), NumberGrammar.JSON.scan(token, 0, token.length()) == token.length());
        }
    }
}
