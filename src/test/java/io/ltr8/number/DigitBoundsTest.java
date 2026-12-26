package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.number.NumberSyntaxException.Reason;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The three bounds on digits of ltr8-io/ltr8-number#72, held to an oracle written apart from the scanner: the bounded
 * grammar as regular expressions from the hub's ABNF, each run of digits a bounded repetition, so that a refusal's
 * index is the end of the longest prefix some bounded number begins with ({@link Matcher#hitEnd}), and a scan is that
 * prefix but where the grammar of no bound reads the next character into the number. Every text is read whole and as
 * a range of a larger text, by {@code parse}, {@code tryParse}, {@code isValid} and {@code scan}, and by the typed
 * reads, which answer as the grammar of no bound does wherever the bounded one reads the text. {@code rational},
 * {@code complex} and {@code hex-float} read as with no bound.
 */
class DigitBoundsTest {

    /** A grammar's switches, as {@link TestGrammars#allSeven} numbers them, and its three bounds, 0 for unset. */
    private record Setting(int switches, int integer, int decimal, int fraction) {

        boolean on(int bit) {
            return (switches & (1 << bit)) != 0;
        }

        NumberGrammar.Builder unbounded() {
            return NumberGrammar.builder().allowPlusSign(on(0)).allowLeadingPoint(on(1)).allowSeparators(on(2))
                    .allowRadixPrefixes(on(3)).allowSpecialValues(on(4)).allowLeadingZeros(on(5))
                    .refuseExponent(on(6)).maxLength(1_024);
        }

        NumberGrammar grammar() {
            NumberGrammar.Builder b = unbounded();
            if (integer > 0) {
                b.maxIntegerDigits(integer);
            }
            if (decimal > 0) {
                b.maxDecimalIntegerDigits(decimal);
            }
            if (fraction > 0) {
                b.maxFractionDigits(fraction);
            }
            return b.build();
        }
    }

    /** The bounded grammar's {@code number} as patterns, and the same switches' with no bound. */
    private record Oracle(List<Pattern> bounded, List<Pattern> unbounded, Pattern special) {

        static Oracle of(Setting s) {
            // A special value the switch leaves out, as one that a scan with the switch on ends after opens a text.
            String sign = s.on(0) ? "[+-]?" : "-?";
            Pattern special = s.on(4) ? null
                    : Pattern.compile("(?<nan>\\.nan)|" + sign + "\\.infinity|" + sign + "\\.inf(?!i)");
            return new Oracle(patterns(s, s.integer(), s.decimal() > 0 ? s.decimal() : s.integer(), s.fraction()),
                    patterns(s, 0, 0, 0), special);
        }

        /** The reason a special value the switch leaves out is refused for, at 0, or null where the text is none. */
        Reason special(String text) {
            Matcher m = special == null ? null : special.matcher(text);
            return m == null || !m.matches() ? null : m.group("nan") != null ? Reason.NAN : Reason.INFINITY;
        }

        /** A run of decimal digits, at most {@code most} of them where it is above 0. */
        private static String run(String sep, int most) {
            return "[0-9](?:" + sep + "[0-9])" + (most > 0 ? "{0," + (most - 1) + "}" : "*");
        }

        private static List<Pattern> patterns(Setting s, int integer, int decimal, int fraction) {
            String sep = s.on(2) ? "_?" : "";
            String sign = s.on(0) ? "[+-]?" : "-?";
            String exponent = s.on(6) ? null : "[eE][+-]?" + run(sep, 0);
            String optionalExponent = exponent == null ? "" : "(?:" + exponent + ")?";
            String integerNatural = natural(s, sep, integer);
            String decimalNatural = natural(s, sep, decimal);
            List<String> sources = new ArrayList<>();
            sources.add(sign + "(?:" + integerNatural + ")");
            sources.add(sign + "(?:" + decimalNatural + ")\\." + run(sep, fraction) + optionalExponent);
            if (exponent != null) {
                sources.add(sign + "(?:" + decimalNatural + ")" + exponent);
            }
            if (s.on(1)) {
                sources.add(sign + "\\." + run(sep, fraction) + optionalExponent);
            }
            if (s.on(3)) {
                sources.add(sign + "0x[0-9A-Fa-f](?:" + sep + "[0-9A-Fa-f])*");
                sources.add(sign + "0o[0-7](?:" + sep + "[0-7])*");
                sources.add(sign + "0b[01](?:" + sep + "[01])*");
            }
            if (s.on(4)) {
                sources.add(sign + "\\.(?:inf|infinity)");
                sources.add("\\.nan");
            }
            return sources.stream().map(Pattern::compile).toList();
        }

        private static String natural(Setting s, String sep, int most) {
            return s.on(5) ? run(sep, most)
                    : "0|[1-9](?:" + sep + "[0-9])" + (most > 0 ? "{0," + (most - 1) + "}" : "*");
        }

        static boolean matches(List<Pattern> patterns, String text) {
            return patterns.stream().anyMatch(p -> p.matcher(text).matches());
        }

        static boolean viable(List<Pattern> patterns, String prefix) {
            for (Pattern p : patterns) {
                Matcher m = p.matcher(prefix);
                if (m.matches() || m.hitEnd()) {
                    return true;
                }
            }
            return false;
        }

        /** The end of the longest prefix of {@code text} some number of {@code patterns} begins with. */
        static int longest(List<Pattern> patterns, String text) {
            int k = 0;
            while (k < text.length() && viable(patterns, text.substring(0, k + 1))) {
                k++;
            }
            return k;
        }

        /** The index a whole read of {@code text} refuses at, or -1 where the bounded grammar reads it. */
        int refusal(String text) {
            return matches(bounded, text) ? -1 : longest(bounded, text);
        }

        /** What a scan answers: the end, or the complement of the index refused. */
        int scan(String text) {
            if (special != null && special.matcher(text).lookingAt()) {
                return ~0;
            }
            int k = longest(bounded, text);
            if (k < text.length() && viable(unbounded, text.substring(0, k + 1))) {
                return ~k;
            }
            return matches(bounded, text.substring(0, k)) ? k : ~k;
        }
    }

    private static final String BEFORE = "x9.";
    private static final String AFTER = "5e";

    /** The reason and index a read refused at, the scan's answer, or the value read. */
    private static String answer(Supplier<Object> read, int offset) {
        try {
            return "read " + read.get();
        } catch (NumberSyntaxException e) {
            return e.reason() + " " + (e.index() - offset);
        } catch (NumberLimitException e) {
            return "limit " + e.limit() + " " + e.bound() + " " + (e.index() < 0 ? e.index() : e.index() - offset);
        } catch (NumberConstraintException e) {
            return "constraint " + e.constraint() + " " + e.bound();
        }
    }

    private static int checked;

    /** Every read of {@code text} under {@code s} agrees with the oracle. */
    private static void assertAgrees(Setting s, NumberGrammar g, NumberGrammar free, Oracle oracle, String text) {
        String buffer = BEFORE + text + AFTER;
        int from = BEFORE.length();
        int to = from + text.length();
        int refusal = oracle.refusal(text);
        Reason special = oracle.special(text);
        String expected = refusal < 0 ? "read " + free.parse(text) : special != null ? special + " 0"
                : (refusal == text.length() ? Reason.END : Reason.CHARACTER) + " " + refusal;
        String where = s + " \"" + text + "\"";
        assertEquals(expected, answer(() -> g.parse(text), 0), where);
        assertEquals(expected, answer(() -> g.parse(buffer, from, to), from), where);
        assertEquals(refusal < 0, g.isValid(text), where);
        assertEquals(refusal < 0, g.tryParse(buffer, from, to).isPresent(), where);
        int scan = oracle.scan(text);
        assertEquals(scan, g.scan(text, 0, text.length()), where + " scan");
        int ranged = g.scan(buffer, from, to);
        assertEquals(scan, ranged < 0 ? ~(~ranged - from) : ranged - from, where + " scan of a range");
        NumberParser bounded = NumberParser.builder(g).build();
        NumberParser unbounded = NumberParser.builder(free).build();
        List<Read> reads = List.of(
                new Read(p -> p.parseLong(text), p -> p.parseLong(buffer, from, to)),
                new Read(p -> p.parseBigDecimal(text), p -> p.parseBigDecimal(buffer, from, to)),
                new Read(p -> p.parseDouble(text), p -> p.parseDouble(buffer, from, to)),
                new Read(p -> p.parseBigInteger(text), p -> p.parseBigInteger(buffer, from, to)));
        for (Read read : reads) {
            String typed = refusal < 0 ? answer(() -> read.whole().apply(unbounded), 0) : expected;
            assertEquals(typed, answer(() -> read.whole().apply(bounded), 0), where + " typed");
            assertEquals(typed, answer(() -> read.ranged().apply(bounded), from), where + " typed, ranged");
        }
        assertEquals(answer(() -> free.parseRational(text), 0), answer(() -> g.parseRational(text), 0), where);
        assertEquals(answer(() -> free.parseComplex(text), 0), answer(() -> g.parseComplex(text), 0), where);
        assertEquals(free.isHexFloat(text), g.isHexFloat(text), where);
        checked++;
    }

    private record Read(Function<NumberParser, Object> whole, Function<NumberParser, Object> ranged) {
    }

    /** The switch sets: none, separators, leading zeros, RFC 9651's two, the five, and every one but refuseExponent. */
    private static final int[] SWITCHES = {0, 1 << 2, 1 << 5, (1 << 5) | (1 << 6), 31, 63, (1 << 2) | (1 << 1) | 64};

    /** The bounds at 1, and at each figure from 1 to 4 for each run, alone and together. */
    private static List<Setting> settings() {
        List<Setting> all = new ArrayList<>();
        for (int sw : SWITCHES) {
            for (int[] b : new int[][] {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}, {2, 0, 0}, {3, 0, 0}, {0, 2, 0}, {0, 0, 2},
                    {3, 2, 0}, {3, 3, 0}, {2, 1, 1}, {3, 2, 2}, {4, 2, 3}, {1, 1, 1}, {0, 3, 1}}) {
                all.add(new Setting(sw, b[0], b[1], b[2]));
            }
        }
        return all;
    }

    /**
     * Numerals of every form, each run of digits 1 to 5 long, so that every bound above is met at the run's length, one
     * below it and one above it: integers, decimals with a point, an exponent or both, a leading point, leading zeros,
     * separators in each place, signs, radix prefixes, special values, rationals, complex numbers and hex floats.
     */
    private static Set<String> numerals() {
        Set<String> texts = new LinkedHashSet<>();
        List<String> runs = new ArrayList<>();
        for (int n = 1; n <= 5; n++) {
            runs.add("123456789".substring(0, n));
            runs.add("0".repeat(n));
            runs.add("0" + "987654321".substring(0, n - 1));
            runs.add("1" + "0".repeat(n - 1));
            if (n >= 2) {
                runs.add("12345".substring(0, n - 1) + "_" + "6");
                runs.add("1_" + "23456".substring(0, n - 1));
            }
        }
        for (String a : runs) {
            for (String sign : List.of("", "-", "+")) {
                texts.add(sign + a);
                texts.add(sign + a + "_");
                texts.add(sign + a + "_x");
                texts.add(sign + a + ",");
                texts.add(sign + a + ".");
                texts.add(sign + a + "e5");
                texts.add(sign + a + "E-1_2");
                texts.add(sign + a + "e");
                texts.add(sign + "." + a);
                texts.add(sign + "." + a + "e3");
                texts.add(sign + "0x" + a);
                texts.add(sign + a + "/7");
                texts.add(sign + "1/" + a);
                texts.add(sign + a + "i");
                texts.add(sign + a + "+1i");
                texts.add(sign + "0x" + a + "p1");
            }
            for (String b : runs) {
                texts.add(a + "." + b);
                texts.add("-" + a + "." + b + "e-7");
                texts.add(a + "." + b + "x");
                texts.add(a + "." + b + ".4");
                texts.add(a + "/" + b);
                texts.add(a + "." + b + "i");
                texts.add(a + "+" + b + "." + a + "j");
            }
        }
        texts.addAll(List.of("", "-", "+", ".", ".nan", ".inf", "-.infinity", "1..4", "- 42", "0x", "00x1", "1_",
                "_1", "1__2", "1.5.4", "1.2_", "1.2_x", "1._2", "1e_2", "1e5_", ".5_", "._5"));
        return texts;
    }

    @Test
    void everyReadAgreesWithTheBoundedGrammarsOracle() {
        checked = 0;
        Set<String> numerals = numerals();
        for (Setting s : settings()) {
            NumberGrammar g = s.grammar();
            NumberGrammar free = s.unbounded().build();
            Oracle oracle = Oracle.of(s);
            for (String text : numerals) {
                assertAgrees(s, g, free, oracle, text);
            }
        }
        assertEquals(settings().size() * numerals.size(), checked);
    }

    /** Short texts over the characters a bound turns on, every one to five characters, under eight settings. */
    @Test
    void everyShortTextAgreesWithTheOracle() {
        char[] alphabet = {'0', '1', '9', '_', '.', 'e', '-', 'x'};
        List<String> texts = new ArrayList<>(List.of(""));
        for (int length = 1, from = 0; length <= 5; length++) {
            int to = texts.size();
            for (int i = from; i < to; i++) {
                for (char c : alphabet) {
                    texts.add(texts.get(i) + c);
                }
            }
            from = to;
        }
        for (Setting s : List.of(new Setting(4, 2, 0, 0), new Setting(4, 0, 1, 0), new Setting(4, 0, 0, 1),
                new Setting(4 | 32, 3, 2, 1), new Setting(31 | 32, 2, 1, 2), new Setting(96, 2, 1, 1),
                new Setting(0, 1, 1, 1), new Setting(127 - 64, 3, 0, 2))) {
            NumberGrammar g = s.grammar();
            NumberGrammar free = s.unbounded().build();
            Oracle oracle = Oracle.of(s);
            for (String text : texts) {
                assertAgrees(s, g, free, oracle, text);
            }
        }
    }

    /** Random numerals of up to 24 characters, mutated, under random settings. */
    @Test
    void randomTextsAgreeWithTheOracle() {
        Random random = new Random(72);
        String characters = "0123456789_._.e-+xi/";
        for (int round = 0; round < 3_000; round++) {
            int sw = random.nextInt(128);
            int integer = random.nextInt(6);
            int decimal = integer == 0 ? random.nextInt(4) : random.nextInt(integer + 1);
            Setting s = new Setting(sw, integer, decimal, random.nextInt(5));
            NumberGrammar g = s.grammar();
            NumberGrammar free = s.unbounded().build();
            Oracle oracle = Oracle.of(s);
            for (int k = 0; k < 10; k++) {
                StringBuilder text = new StringBuilder();
                int length = random.nextInt(25);
                for (int i = 0; i < length; i++) {
                    text.append(random.nextInt(3) == 0 ? characters.charAt(random.nextInt(characters.length()))
                            : (char) ('0' + random.nextInt(10)));
                }
                assertAgrees(s, g, free, oracle, text.toString());
            }
        }
    }

    /** The hub's table under RFC 9651's grammar, ltr8-io/ltr8-number#72. */
    @Test
    void theIssuesTable() {
        NumberGrammar rfc = NumberGrammar.builder().allowLeadingZeros(true).refuseExponent(true).maxIntegerDigits(15)
                .maxDecimalIntegerDigits(12).maxFractionDigits(3).build();
        String[][] table = {
            {"123456789012345", "ends 15", "read"},
            {"1234567890123456", "CHARACTER 15", "CHARACTER 15"},
            {"0000000000000001", "CHARACTER 15", "CHARACTER 15"},
            {"-000000000000001", "ends 16", "read"},
            {"1234567890123456, 1", "CHARACTER 15", "CHARACTER 15"},
            {"123456789012.123", "ends 16", "read"},
            {"1234567890123.0", "CHARACTER 13", "CHARACTER 13"},
            {"1234567890123.", "CHARACTER 13", "CHARACTER 13"},
            {"1.1234", "CHARACTER 5", "CHARACTER 5"},
            {"-1.1234", "CHARACTER 6", "CHARACTER 6"},
            {"1.230", "ends 5", "read"},
            {"1.", "END 2", "END 2"},
            {"1..4", "CHARACTER 2", "CHARACTER 2"},
            {"- 42", "CHARACTER 1", "CHARACTER 1"},
            {"1.5.4", "ends 3", "CHARACTER 3"},
        };
        for (String[] row : table) {
            String text = row[0];
            int scan = rfc.scan(text, 0, text.length());
            assertEquals(row[1], scan >= 0 ? "ends " + scan
                    : (~scan == text.length() ? "END " : "CHARACTER ") + ~scan, text);
            String read = answer(() -> rfc.parse(text), 0);
            assertEquals(row[2], read.startsWith("read") ? "read" : read, text);
        }
    }

    /** The examples of the hub's README, The bounds on digits and {@code scan}. */
    @Test
    void theReadmesExamples() {
        NumberGrammar three = NumberGrammar.builder().maxIntegerDigits(3).build();
        NumberGrammar threeSep = NumberGrammar.builder().allowSeparators(true).maxIntegerDigits(3).build();
        NumberGrammar decimalTwo = NumberGrammar.builder().maxDecimalIntegerDigits(2).build();
        NumberGrammar noExponent = NumberGrammar.builder().refuseExponent(true).maxDecimalIntegerDigits(2).build();
        assertEquals("CHARACTER 3", answer(() -> three.parse("1234"), 0));
        assertEquals("CHARACTER 3", answer(() -> threeSep.parse("123_4"), 0));
        assertEquals("CHARACTER 4", answer(() -> threeSep.parse("1_234"), 0));
        assertEquals("CHARACTER 3", answer(() -> decimalTwo.parse("123.5"), 0));
        assertEquals("CHARACTER 3", answer(() -> decimalTwo.parse("123e5"), 0));
        assertEquals("read 1234", answer(() -> NumberParser.builder(decimalTwo).build().parseLong("1234"), 0));
        assertEquals(3, three.scan("123,", 0, 4));
        for (String text : List.of("123_4", "123_x", "123_,", "123_")) {
            assertEquals(~3, threeSep.scan(text, 0, text.length()), text);
        }
        assertEquals(3, noExponent.scan("123e5", 0, 5));
        assertEquals("CHARACTER 3", answer(() -> noExponent.parse("123e5"), 0));
        NumberGrammar hex = NumberGrammar.builder().allowRadixPrefixes(true).maxIntegerDigits(3).build();
        assertEquals(6, hex.scan("0x1234", 0, 6));
        NumberGrammar point = NumberGrammar.builder().allowLeadingPoint(true).maxIntegerDigits(1).maxFractionDigits(1)
                .build();
        assertEquals("CHARACTER 2", answer(() -> point.parse(".55"), 0));
        assertEquals(~2, point.scan(".55", 0, 3));
        NumberGrammar special = NumberGrammar.builder().allowSpecialValues(true).maxIntegerDigits(1)
                .maxFractionDigits(1).build();
        assertEquals(9, special.scan(".infinity", 0, 9));
        NumberGrammar rfc9651 = NumberGrammar.builder().allowLeadingZeros(true).refuseExponent(true)
                .maxIntegerDigits(15).maxDecimalIntegerDigits(12).maxFractionDigits(3).build();
        assertEquals(3, rfc9651.scan("1.5;q", 0, 5));
        assertEquals(~5, rfc9651.scan("1.1234;q", 0, 8));
    }

    /** A range that ends where a bound does is a number: the next character is that of the range read. */
    @Test
    void aRangeEndingAtABoundIsANumber() {
        NumberGrammar three = NumberGrammar.builder().maxIntegerDigits(3).build();
        assertEquals(3, three.scan("1234", 0, 3));
        assertEquals(123L, NumberParser.builder(three).build().parseLong("1234", 0, 3));
        assertEquals("CHARACTER 3", answer(() -> three.parse("1234", 0, 4), 0));
    }

    /** Each bound is 1 to 1,024, a decimal's no greater than an integer's, and unset until it is given. */
    @Test
    void eachBoundsRange() {
        for (int figure : new int[] {Integer.MIN_VALUE, -1, 0, 1_025, Integer.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class, () -> NumberGrammar.builder().maxIntegerDigits(figure).build());
            assertThrows(IllegalArgumentException.class,
                    () -> NumberGrammar.builder().maxDecimalIntegerDigits(figure).build());
            assertThrows(IllegalArgumentException.class, () -> NumberGrammar.builder().maxFractionDigits(figure).build());
        }
        for (int figure : new int[] {1, 2, 15, 1_024}) {
            NumberGrammar.builder().maxIntegerDigits(figure).maxDecimalIntegerDigits(figure).maxFractionDigits(figure)
                    .build();
            NumberGrammar.builder().maxDecimalIntegerDigits(figure).build();
        }
        assertThrows(IllegalArgumentException.class,
                () -> NumberGrammar.builder().maxIntegerDigits(3).maxDecimalIntegerDigits(4).build());
        assertThrows(IllegalArgumentException.class,
                () -> NumberGrammar.builder().maxDecimalIntegerDigits(1_024).maxIntegerDigits(1).build());
        // The second of an option given twice: a figure refused, then one admitted.
        NumberGrammar.builder().maxIntegerDigits(0).maxIntegerDigits(3).build();
        // A bound of 1,024 meets a text of 1,024 digits.
        NumberGrammar widest = NumberGrammar.builder().maxLength(1_024).maxIntegerDigits(1_024).build();
        assertEquals(true, widest.isValid("1".repeat(1_024)));
        assertEquals(Optional.empty(), NumberGrammar.builder().maxLength(1_024).maxIntegerDigits(1_023).build()
                .tryParse("1".repeat(1_024)));
    }
}
