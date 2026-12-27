package io.ltr8.number;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.function.Function;
import java.util.stream.Stream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import static io.ltr8.number.TestGrammars.ALL_ON;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * The hand-written {@link NumberScanner} against the grammar written a second way, as regexes, held here as an oracle.
 *
 * <p>A scanner's mistakes live in the cases nobody thought of -- a longest-alternative tie, an underscore at an edge, a
 * refusal's index one character out -- which tests of chosen cases miss. So both are run over the same texts: every
 * string of up to three characters over an alphabet of the grammar's significant characters, then a seeded fuzz over
 * longer ones. Equality is over the whole {@link NumberForm}, not just match or no match, so a difference in an
 * extracted digit group fails too; and a refusal's index is the end of the longest prefix the patterns can still match,
 * which {@link Matcher#hitEnd} tells, but for a special value the switch leaves out, which the patterns of the same
 * grammar with the switch on tell, and which is refused at its start for what it is. Each text is read whole and as a
 * range of a larger buffer, as a {@code String} and as other {@link CharSequence}s.
 *
 * <p>The patterns are written for each of the 128 grammars of seven switches from the ABNF the hub's cases README
 * states, and each grammar is held to its own. A deliberate change to the grammar changes the patterns first, so the
 * two still agree and the diff says what changed.
 */
class NumberScannerEquivalenceTest {

    // ── The grammar, as patterns ────────────────────────────────────────

    /**
     * The grammar of seven switches as patterns, each written from the ABNF of the hub's cases README with the
     * switches' alternatives in or out; a pattern a switch removes is null.
     */
    record Patterns(Pattern integer, Pattern hex, Pattern octal, Pattern binary, Pattern floatDotWithInt,
                    Pattern floatDotNoInt, Pattern floatExpNoDot, Pattern infinity, Pattern nan, Pattern hexFloatWithInt,
                    Pattern hexFloatNoInt, Pattern rational, Pattern zeroDenominator, Pattern complexTwoPart,
                    Pattern complexImaginaryOnly, Pattern complexRealOnly, Patterns specials) {

        static Patterns of(boolean plusSign, boolean leadingPoint, boolean separators, boolean radixPrefixes,
                           boolean specialValues, boolean leadingZeros, boolean exponentRefused) {
            String sep = separators ? "_?" : "";
            String lead = plusSign ? "[+-]" : "-";
            String digits = "[0-9](?:" + sep + "[0-9])*";
            String natural = leadingZeros ? digits : "0|[1-9](?:" + sep + "[0-9])*";
            String denominator = (leadingZeros ? "(?:0" + sep + ")*" : "") + "[1-9](?:" + sep + "[0-9])*";
            String hexDigits = "[0-9A-Fa-f](?:" + sep + "[0-9A-Fa-f])*";
            String exponent = exponentRefused ? null : "[eE](?<expsign>[+-])?(?<expdigits>" + digits + ")";
            String optionalExponent = exponent == null ? "" : "(?:" + exponent + ")?";
            String signGroup = "(?<sign>" + lead + ")?";
            // Parenthesized, unlike every other use of the natural, which a named group wraps: a magnitude appears
            // twice and a named group cannot repeat, and the bare | of "0|[1-9]..." would end the whole first
            // alternative at its 0, refusing 0.5i, 0e3i and 0.5-1i.
            String magnitudeExponent = exponent == null ? "" : "(?:[eE][+-]?" + digits + ")?";
            String magnitude = "(?:(?:" + natural + ")(?:\\." + digits + ")?" + magnitudeExponent
                    + (leadingPoint ? "|\\." + digits + magnitudeExponent : "") + ")";
            return new Patterns(
                    Pattern.compile(signGroup + "(?<digits>" + natural + ")"),
                    radixPrefixes ? Pattern.compile(signGroup + "0x(?<digits>" + hexDigits + ")") : null,
                    radixPrefixes ? Pattern.compile(signGroup + "0o(?<digits>[0-7](?:" + sep + "[0-7])*)") : null,
                    radixPrefixes ? Pattern.compile(signGroup + "0b(?<digits>[01](?:" + sep + "[01])*)") : null,
                    Pattern.compile(signGroup + "(?<intpart>" + natural + ")\\.(?<frac>" + digits + ")"
                            + optionalExponent),
                    leadingPoint ? Pattern.compile(signGroup + "\\.(?<frac>" + digits + ")" + optionalExponent) : null,
                    exponent == null ? null
                            : Pattern.compile(signGroup + "(?<intpart>" + natural + ")(?:" + exponent + ")"),
                    specialValues ? Pattern.compile(signGroup + "\\.(?:inf|infinity)") : null,
                    specialValues ? Pattern.compile("\\.nan") : null,
                    Pattern.compile("(?:" + lead + ")?0x" + hexDigits + "(?:\\." + hexDigits + ")?[pP][+-]?" + digits),
                    Pattern.compile("(?:" + lead + ")?0x\\." + hexDigits + "[pP][+-]?" + digits),
                    Pattern.compile(signGroup + "(?<num>" + natural + ")/(?<den>" + denominator + ")"),
                    // A run is whole where neither a digit nor a separator follows it.
                    Pattern.compile("(?:" + lead + ")?(?:" + natural + ")/(?<zeros>0(?:" + sep + "0)*)(?![0-9"
                            + (separators ? "_" : "") + "])"),
                    Pattern.compile("(?<sign1>" + lead + ")?(?<mag1>" + magnitude + ")(?<sign2>[+-])(?<mag2>"
                            + magnitude + ")(?<unit>[ij])"),
                    Pattern.compile("(?<sign1>" + lead + ")?(?<mag1>" + magnitude + ")(?<unit>[ij])"),
                    Pattern.compile("(?<sign1>" + lead + ")?(?<mag1>" + magnitude + ")"),
                    // A special value the switch leaves out is refused for what it is, which the same grammar with the
                    // switch on, every other option as it is, tells.
                    specialValues ? null : of(plusSign, leadingPoint, separators, radixPrefixes, true, leadingZeros,
                            exponentRefused));
        }

        static Patterns of(NumberGrammar g) {
            return of(g.plusSign, g.leadingPoint, g.separators, g.radixPrefixes, g.specialValues, g.leadingZeros,
                    g.exponentRefused);
        }

        /** The patterns of each production, for {@link #viable}. */
        List<Pattern> number() {
            return Stream.of(nan, infinity, hex, octal, binary, floatDotWithInt, floatDotNoInt, floatExpNoDot, integer)
                    .filter(Objects::nonNull).toList();
        }

        List<Pattern> rationals() {
            return List.of(rational);
        }

        /**
         * Where a refused {@code text} is refused as a {@code rational}: at the end of its longest prefix some rational
         * begins with, but that a denominator whose run is whole and holds no digit but zero is refused at its first
         * character. Without leading zeros the two are one place.
         */
        int rationalRefusal(String text) {
            Matcher zeros = zeroDenominator.matcher(text);
            return zeros.lookingAt() ? zeros.start("zeros") : expectedIndex(rationals(), text);
        }

        List<Pattern> complexes() {
            return List.of(complexTwoPart, complexImaginaryOnly, complexRealOnly);
        }

        /** Whether {@code text} is, whole, a special value of these patterns. */
        boolean special(String text) {
            return nan != null && (nan.matcher(text).matches() || infinity.matcher(text).matches());
        }

        /**
         * Where and why a refused {@code text} is refused as a {@code number}: a special value the switch leaves out
         * at 0, for what it is, and any other text at the end of its longest prefix some number begins with.
         */
        Refusal numberRefusal(String text) {
            if (specials != null && specials.special(text)) {
                return new Refusal(specials.nan.matcher(text).matches() ? NumberSyntaxException.Reason.NAN
                        : NumberSyntaxException.Reason.INFINITY, 0);
            }
            return Refusal.at(expectedIndex(number(), text), text);
        }

        /**
         * Where and why a refused {@code text} is refused by a production that holds no special value, its own refusal
         * at {@code index} apart: a special value whole is named at 0, {@code SPECIAL_VALUE} where the switch reads it
         * and {@code NAN} or {@code INFINITY} where it leaves it out, as of ltr8-io/ltr8-number#90.
         */
        Refusal noSpecialRefusal(String text, int index) {
            if (special(text)) {
                return new Refusal(NumberSyntaxException.Reason.SPECIAL_VALUE, 0);
            }
            return specials != null && specials.special(text) ? numberRefusal(text) : Refusal.at(index, text);
        }

        // ── The oracle: the patterns read to forms ──────────────────────

        Optional<NumberForm> parse(String text) {
            if (nan != null && nan.matcher(text).matches()) {
                return Optional.of(new NumberForm.SpecialValueForm(Optional.empty(),
                        NumberForm.SpecialValueForm.Kind.NAN));
            }
            Matcher inf = infinity == null ? null : infinity.matcher(text);
            if (inf != null && inf.matches()) {
                return Optional.of(new NumberForm.SpecialValueForm(sign(inf),
                        NumberForm.SpecialValueForm.Kind.INFINITY));
            }
            if (hex != null) {
                for (var radix : List.of(Map.entry(hex, NumberForm.BasedIntegerForm.Radix.HEX),
                        Map.entry(octal, NumberForm.BasedIntegerForm.Radix.OCTAL),
                        Map.entry(binary, NumberForm.BasedIntegerForm.Radix.BINARY))) {
                    Matcher m = radix.getKey().matcher(text);
                    if (m.matches()) {
                        return Optional.of(new NumberForm.BasedIntegerForm(sign(m), radix.getValue(),
                                m.group("digits")));
                    }
                }
            }
            Matcher withInt = floatDotWithInt.matcher(text);
            if (withInt.matches()) {
                return Optional.of(new NumberForm.FloatForm(sign(withInt), Optional.of(withInt.group("intpart")),
                        Optional.of(withInt.group("frac")), exponent(withInt)));
            }
            Matcher noInt = floatDotNoInt == null ? null : floatDotNoInt.matcher(text);
            if (noInt != null && noInt.matches()) {
                return Optional.of(new NumberForm.FloatForm(sign(noInt), Optional.empty(),
                        Optional.of(noInt.group("frac")), exponent(noInt)));
            }
            Matcher expNoDot = floatExpNoDot == null ? null : floatExpNoDot.matcher(text);
            if (expNoDot != null && expNoDot.matches()) {
                return Optional.of(new NumberForm.FloatForm(sign(expNoDot), Optional.of(expNoDot.group("intpart")),
                        Optional.empty(), exponent(expNoDot)));
            }
            Matcher m = integer.matcher(text);
            if (m.matches()) {
                return Optional.of(new NumberForm.IntegerForm(sign(m), m.group("digits")));
            }
            return Optional.empty();
        }

        boolean hexFloat(String text) {
            return hexFloatWithInt.matcher(text).matches() || hexFloatNoInt.matcher(text).matches();
        }

        Optional<RationalForm> parseRational(String text) {
            Matcher m = rational.matcher(text);
            return m.matches()
                    ? Optional.of(new RationalForm(sign(m), m.group("num"), m.group("den")))
                    : Optional.empty();
        }

        Optional<ComplexForm> parseComplex(String text) {
            Matcher two = complexTwoPart.matcher(text);
            if (two.matches()) {
                return Optional.of(new ComplexForm(toSign(two.group("sign1")), Optional.of(two.group("mag1")),
                        toSign(two.group("sign2")), Optional.of(two.group("mag2"))));
            }
            Matcher only = complexImaginaryOnly.matcher(text);
            if (only.matches()) {
                return Optional.of(new ComplexForm(Optional.empty(), Optional.empty(),
                        toSign(only.group("sign1")), Optional.of(only.group("mag1"))));
            }
            Matcher real = complexRealOnly.matcher(text);
            if (real.matches()) {
                return Optional.of(new ComplexForm(toSign(real.group("sign1")), Optional.of(real.group("mag1")),
                        Optional.empty(), Optional.empty()));
            }
            return Optional.empty();
        }

        /**
         * What {@link NumberGrammar#scan} answers for {@code text}: its longest prefix some number begins with, read
         * up to its end where that prefix is a number, and refused there where it is not; but refused at 0 where the
         * same grammar with the special values allowed would end after one.
         */
        int scan(String text) {
            if (specials != null) {
                int read = specials.scan(text);
                if (read >= 0 && specials.special(text.substring(0, read))) {
                    return ~0;
                }
            }
            int end = expectedIndex(number(), text);
            return parse(text.substring(0, end)).isPresent() ? end : ~end;
        }
    }

    /** A refusal the patterns name: its reason and its index. */
    record Refusal(NumberSyntaxException.Reason reason, int index) {

        /** The refusal at {@code index} of {@code text}, as the grammar refuses at the end of a longest prefix. */
        static Refusal at(int index, String text) {
            return new Refusal(index == text.length() ? NumberSyntaxException.Reason.END
                    : NumberSyntaxException.Reason.CHARACTER, index);
        }
    }

    private static Optional<NumberForm.Sign> sign(Matcher m) {
        return toSign(m.group("sign"));
    }

    private static Optional<NumberForm.Sign> toSign(String s) {
        return s == null ? Optional.empty()
                : Optional.of(s.equals("+") ? NumberForm.Sign.PLUS : NumberForm.Sign.MINUS);
    }

    private static Optional<NumberForm.ExponentPart> exponent(Matcher m) {
        if (!m.pattern().pattern().contains("<expdigits>")) {
            return Optional.empty();
        }
        String digits = m.group("expdigits");
        return digits == null ? Optional.empty()
                : Optional.of(new NumberForm.ExponentPart(toSign(m.group("expsign")), digits));
    }

    private static final Patterns ALL_ON_PATTERNS = Patterns.of(ALL_ON);

    // ── The comparison ──────────────────────────────────────────────────

    /** Every significant character of the grammar, plus one that is significant nowhere. */
    private static final char[] ALPHABET =
            {'0', '1', '7', '9', '_', '.', 'x', 'o', 'b', 'e', 'E', '+', '-', 'i', 'n', 'f', 'a', '/', 'p', 'q'};

    /** Whether some text of the production begins with {@code prefix}: a match, or one the end cut short. */
    private static boolean viable(List<Pattern> patterns, String prefix) {
        for (Pattern pattern : patterns) {
            Matcher m = pattern.matcher(prefix);
            if (m.matches() || m.hitEnd()) {
                return true;
            }
        }
        return false;
    }

    /**
     * The index a refusal of {@code text} names: the end of its longest prefix some text of the production has. Every
     * prefix of a viable prefix is one, so it is found by halving.
     */
    private static int expectedIndex(List<Pattern> patterns, String text) {
        int low = 0;
        int high = text.length();
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            if (viable(patterns, text.substring(0, mid))) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return low;
    }

    /**
     * {@code read} of every placement of {@code text} answers {@code expected}, and a refusal names the index the
     * patterns give, with the reason they give.
     */
    private static <T> void assertReads(Optional<T> expected, String text, List<Placements> placements,
            Function<String, Refusal> refusal, String name, Read<T> tryRead, Read<T> parse) {
        Refusal refused = expected.isPresent() ? null : refusal.apply(text);
        Integer index = refused == null ? null : refused.index();
        for (Placements at : placements) {
            assertEquals(expected, tryRead.read(at.sequence(), at.begin(), at.end()),
                    () -> name + "(\"" + text + "\") over a " + at.name());
            if (index == null) {
                assertEquals(expected.orElseThrow(), parse.read(at.sequence(), at.begin(), at.end()).orElseThrow());
                continue;
            }
            if (!at.measuresIndex()) {
                continue;
            }
            NumberSyntaxException e = assertThrows(NumberSyntaxException.class,
                    () -> parse.read(at.sequence(), at.begin(), at.end()));
            assertEquals(at.shift(index), e.index(), () -> name + " index of \"" + text + "\" over a " + at.name());
            assertEquals(refused.reason(), e.reason(), () -> name + " reason of \"" + text + "\"");
        }
    }

    @FunctionalInterface
    private interface Read<T> {
        Optional<T> read(CharSequence text, int begin, int end);
    }

    private static void assertAgrees(String text) {
        assertAgrees(ALL_ON, ALL_ON_PATTERNS, text, Placements.of(text));
    }

    /** {@code grammar} agrees with {@code patterns}, its own, on {@code text} placed as {@code placements} has it. */
    private static void assertAgrees(NumberGrammar grammar, Patterns patterns, String text,
                                     List<Placements> placements) {
        String under = " under " + TestGrammars.describe(grammar);
        Optional<NumberForm> number = patterns.parse(text);
        Optional<RationalForm> rational = patterns.parseRational(text);
        Optional<ComplexForm> complex = patterns.parseComplex(text);
        boolean hexFloat = patterns.hexFloat(text);
        assertReads(number, text, placements, patterns::numberRefusal, "tryParse" + under,
                grammar::tryParse,
                (t, b, e) -> Optional.of(grammar.parse(t, b, e)));
        assertReads(rational, text, placements, t -> patterns.noSpecialRefusal(t, patterns.rationalRefusal(t)),
                "tryParseRational" + under,
                grammar::tryParseRational, (t, b, e) -> Optional.of(grammar.parseRational(t, b, e)));
        assertReads(complex, text, placements,
                t -> patterns.noSpecialRefusal(t, expectedIndex(patterns.complexes(), t)),
                "tryParseComplex" + under,
                grammar::tryParseComplex, (t, b, e) -> Optional.of(grammar.parseComplex(t, b, e)));
        int scanned = patterns.scan(text);
        for (Placements at : placements) {
            CharSequence t = at.sequence();
            assertEquals(scanned >= 0 ? at.shift(scanned) : ~at.shift(~scanned), grammar.scan(t, at.begin(), at.end()),
                    () -> "scan(\"" + text + "\") over a " + at.name() + under);
            assertEquals(number.isPresent(), grammar.isValid(t, at.begin(), at.end()), text + under);
            assertEquals(rational.isPresent(), grammar.isRational(t, at.begin(), at.end()), text + under);
            assertEquals(complex.isPresent(), grammar.isComplex(t, at.begin(), at.end()), text + under);
            assertEquals(hexFloat, grammar.isHexFloat(t, at.begin(), at.end()),
                    () -> "isHexFloat(\"" + text + "\") over a " + at.name() + under);
        }
    }

    /** The 128 grammars of seven switches, each with the patterns written for it. */
    private static Map<NumberGrammar, Patterns> everyGrammar() {
        Map<NumberGrammar, Patterns> all = new LinkedHashMap<>();
        for (NumberGrammar grammar : TestGrammars.allSeven()) {
            all.put(grammar, Patterns.of(grammar));
        }
        return all;
    }

    /** The two placements that measure a refusal's index, which between them read a text at 0 and past it. */
    private static List<Placements> measuring(String text) {
        return Placements.of(text).stream().filter(Placements::measuresIndex).toList();
    }

    /**
     * The characters where the grammars differ: a digit and a zero, each switch's own, an exponent's, the forms', and
     * one significant nowhere.
     */
    private static final char[] SWITCHED = {'0', '1', '_', '.', 'x', 'b', 'e', '+', '-', '/', 'i', 'n', 'p', 'q'};

    /** Every string to length three over {@code alphabet}, the empty one among them. */
    private static List<String> shortStrings(char[] alphabet) {
        List<String> all = new ArrayList<>(List.of(""));
        List<String> previous = List.of("");
        for (int length = 1; length <= 3; length++) {
            List<String> next = new ArrayList<>();
            for (String prefix : previous) {
                for (char c : alphabet) {
                    next.add(prefix + c);
                }
            }
            all.addAll(next);
            previous = next;
        }
        return all;
    }

    /** Exhaustive to length three: 8,421 strings. */
    @Test
    void agreesOnEveryShortStringOverTheGrammarsOwnAlphabet() {
        for (String text : shortStrings(ALPHABET)) {
            assertAgrees(text);
        }
    }

    /** Exhaustive to length three over {@link #SWITCHED}, 2,955 strings, under each of the 128 grammars. */
    @Test
    void everyGrammarAgreesWithItsPatternsOnEveryShortString() {
        List<String> texts = shortStrings(SWITCHED);
        everyGrammar().forEach((grammar, patterns) -> {
            for (String text : texts) {
                assertAgrees(grammar, patterns, text, measuring(text));
            }
        });
    }

    /**
     * Under each of the 128 grammars, the texts where the two switches of leading zeros and of the exponent meet the
     * other five, and each with a character of {@link #ALPHABET} before it and after it.
     */
    @Test
    void everyGrammarAgreesWithItsPatternsWhereTheSwitchesMeet() {
        List<String> seeds = List.of(
                "042", "00", "0_0", "0_42", "00_1", "0__1", "-007.50", "+007", "00.5", "00x1F", "-00x1", "+00b1",
                "00o7", "0x1F", "0b01", "0o007", "1e5", "0e0", "1.5e", "1.5e3", ".5e3", "00e0", "1e1_0", "0x1p3",
                "0x01p01", "-0x.8p-1", ".inf", "-00.inf", "0.nan", "1/02", "01/002", "1/0_2", "1/00", "1/0", "1/00x",
                "1/0_", "1/0_0", "1/00_", "1/0__1", "-01/00", "0/1", "00/0", "01+02i", "1e5i", "1+2e3i", "00.5j",
                "0_1-.5i", "007/5", "1/05");

        Random random = new Random(20261222L);
        everyGrammar().forEach((grammar, patterns) -> {
            for (String seed : seeds) {
                assertAgrees(grammar, patterns, seed, Placements.of(seed));
                char c = ALPHABET[random.nextInt(ALPHABET.length)];
                assertAgrees(grammar, patterns, seed + c, measuring(seed + c));
                assertAgrees(grammar, patterns, c + seed, measuring(c + seed));
            }
            for (int i = 0; i < 400; i++) {
                StringBuilder text = new StringBuilder(seeds.get(random.nextInt(seeds.size())));
                for (int k = 0; k < 1 + random.nextInt(4); k++) {
                    text.insert(random.nextInt(text.length() + 1), ALPHABET[random.nextInt(ALPHABET.length)]);
                }
                assertAgrees(grammar, patterns, text.toString(), measuring(text.toString()));
            }
        });
    }

    /** Longer strings, where the backtracking corners live -- seeded, so a failure is reproducible. */
    @Test
    void agreesOnFuzzedLongerStrings() {
        Random random = new Random(20260824L);
        for (int i = 0; i < 120_000; i++) {
            int length = 4 + random.nextInt(10);
            StringBuilder text = new StringBuilder(length);
            for (int c = 0; c < length; c++) {
                text.append(ALPHABET[random.nextInt(ALPHABET.length)]);
            }
            assertAgrees(text.toString());
        }
    }

    /** Shapes a random walk reaches rarely: real numbers, and near-misses one character away from one. */
    @Test
    void agreesOnRealNumbersAndTheirNearMisses() {
        List<String> seeds = List.of(
                "0", "-0", "+0", "255", "1_000", "0xFF", "0Xff", "0o777", "0b1010", "-0x1_F",
                ".5", "0.5", "1.", "1.5e3", "1.5E+3", "1e10", "1e+10", "1e-10", "3e", "1_0.2_5e1_0",
                ".inf", "-.inf", ".infinity", "+.infinity", ".nan", "+.nan", "-.nan", ".INF", ".Inf",
                "0x1.8p3", "0x.8p3", "-0x1p-2", "0x1p", "1/2", "-3/4", "1/0", "0/1", "1/01", "1/",
                "3+4i", "3-4i", "-3+4i", "4i", "-4j", "1e+5i", "1e+5+2i", "3.5-2e1j", "3++4i", "3+4",
                "01", "0_1", "1__2", "_1", "1_", "1._5", "1.5_", "00", "0x", "0o8", "0b2", "0xG");
        for (String seed : seeds) {
            assertAgrees(seed);
            for (char c : ALPHABET) {
                assertAgrees(seed + c);
                assertAgrees(c + seed);
            }
        }
    }
}
