package io.ltr8.number;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.regex.Pattern;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link NumberGrammar#JSON} against RFC 8259 §6's {@code number}, held here as a regex. */
class JsonNumberGrammarTest {

    /**
     * {@code number = [ minus ] int [ frac ] [ exp ]}, {@code int = zero / ( digit1-9 *DIGIT )},
     * {@code frac = decimal-point 1*DIGIT}, {@code exp = e [ minus / plus ] 1*DIGIT}, {@code e = %x65 / %x45}.
     */
    private static final Pattern RFC_8259 = Pattern.compile("-?(?:0|[1-9][0-9]*)(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?");

    /**
     * The special values the grammar refuses for what they are, which the RFC does not name: a scan of the grammar with
     * them allowed would end after the one that opens a text here, since an {@code i} after {@code .inf} commits it to
     * {@code .infinity}.
     */
    private static final Pattern SPECIAL = Pattern.compile("(?<nan>\\.nan)|-?\\.infinity|-?\\.inf(?!i)");

    /**
     * The grammar agrees with the RFC on {@code text}, and refuses it at the end of its longest prefix some RFC 8259
     * number begins with, which {@link java.util.regex.Matcher#hitEnd} tells of each prefix. A scan reads that prefix,
     * and refuses at its end where it is no number. A special value is refused at 0 for what it is, whole by a read and
     * opening the text by a scan (the hub's cases README, Refusals of the grammar).
     */
    private static void assertAgrees(String text) {
        boolean matches = RFC_8259.matcher(text).matches();
        assertEquals(matches, NumberGrammar.JSON.tryParse(text).isPresent(), () -> "\"" + text + "\"");
        var special = SPECIAL.matcher(text);
        boolean opens = special.lookingAt();
        if (opens && special.end() == text.length()) {
            assertEquals(~0, NumberGrammar.JSON.scan(text, 0, text.length()), () -> "scanning \"" + text + "\"");
            NumberSyntaxException e = assertThrows(NumberSyntaxException.class, () -> NumberGrammar.JSON.parse(text));
            assertEquals(0, e.index(), () -> "the index refusing \"" + text + "\"");
            assertEquals(special.group("nan") != null ? NumberSyntaxException.Reason.NAN
                    : NumberSyntaxException.Reason.INFINITY, e.reason(), () -> "the reason refusing \"" + text + "\"");
            return;
        }
        int index = 0;
        while (index < text.length()) {
            var prefix = RFC_8259.matcher(text.substring(0, index + 1));
            if (!prefix.matches() && !prefix.hitEnd()) {
                break;
            }
            index++;
        }
        int scanned = opens ? ~0 : RFC_8259.matcher(text.substring(0, index)).matches() ? index : ~index;
        assertEquals(scanned, NumberGrammar.JSON.scan(text, 0, text.length()), () -> "scanning \"" + text + "\"");
        if (matches) {
            return;
        }
        int expected = index;
        NumberSyntaxException e = assertThrows(NumberSyntaxException.class, () -> NumberGrammar.JSON.parse(text));
        assertEquals(expected, e.index(), () -> "the index refusing \"" + text + "\"");
        assertEquals(expected == text.length() ? NumberSyntaxException.Reason.END
                : NumberSyntaxException.Reason.CHARACTER, e.reason(), () -> "the reason refusing \"" + text + "\"");
    }

    @Test
    void readsRfc8259sNumbers() {
        for (String text : List.of("-0", "0", "1.5e+10", "1E5", "123", "-1.0", "0.0e0", "1e-5", "-0.5E-07", "10")) {
            assertTrue(NumberGrammar.JSON.tryParse(text).isPresent(), text);
        }
    }

    @Test
    void refusesWhatRfc8259Refuses() {
        for (String text : List.of("+1", ".5", "5.", "01", "-01", "00", "1_000", "0x1F", "0o7", "0b1", ".nan", ".inf",
                "-.inf", "-", "1e", "1e+", "", "-.5", "1.e5", "--1", "1ee5", "Infinity", "NaN", " 1", "1 ", "1.5.5")) {
            assertTrue(NumberGrammar.JSON.tryParse(text).isEmpty(), text);
        }
    }

    @Test
    void aNumberReadsToItsComponentsAsWritten() {
        assertEquals(Optional.of(new NumberForm.IntegerForm(Optional.of(NumberForm.Sign.MINUS), "0")),
                NumberGrammar.JSON.tryParse("-0"));
        assertEquals(Optional.of(new NumberForm.FloatForm(Optional.empty(), Optional.of("1"), Optional.of("5"),
                        Optional.of(new NumberForm.ExponentPart(Optional.of(NumberForm.Sign.PLUS), "10")))),
                NumberGrammar.JSON.tryParse("1.5e+10"));
    }

    @Test
    void aScanFindsWhereANumberInALargerTextEnds() {
        String text = "[12,-0.5e3]";
        assertEquals(3, NumberGrammar.JSON.scan(text, 1, text.length()));
        assertEquals(10, NumberGrammar.JSON.scan(text, 4, text.length()));
        assertEquals(~2, NumberGrammar.JSON.scan("1.x", 0, 3));
        assertEquals(~3, NumberGrammar.JSON.scan("1e+", 0, 3));
        assertEquals(1, NumberGrammar.JSON.scan("01", 0, 2));
    }

    /** Every string up to length four over the characters a JSON number is made of, and two more. */
    @Test
    void agreesWithTheRfcOnEveryShortString() {
        char[] alphabet = {'0', '1', '9', '-', '+', '.', 'e', 'E', '_', 'x'};
        List<String> previous = List.of("");
        List<String> all = new ArrayList<>(previous);
        for (int length = 1; length <= 4; length++) {
            List<String> next = new ArrayList<>();
            for (String prefix : previous) {
                for (char c : alphabet) {
                    next.add(prefix + c);
                }
            }
            all.addAll(next);
            previous = next;
        }
        all.forEach(JsonNumberGrammarTest::assertAgrees);
    }

    @Test
    void agreesWithTheRfcOnFuzzedFragments() {
        Random random = new Random(20261210L);
        for (int i = 0; i < 200_000; i++) {
            assertAgrees(NumberFragments.fuzz(random));
        }
    }
}
