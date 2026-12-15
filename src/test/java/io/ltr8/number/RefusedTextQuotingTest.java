package io.ltr8.number;

import static io.ltr8.number.TestGrammars.ALL_ON;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.unicode.units.Quote;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * A refusal's message quotes the text by ltr8-unicode-units' quotation, and holds nothing of the text but that
 * quotation: no character past its 40 code points, by any read and any refusal.
 */
class RefusedTextQuotingTest {

    /**
     * Controls (U+0007, U+0085), a format character beyond the Basic Multilingual Plane (U+E0001) and in it
     * (U+200B), the separators, a lone high and a lone low surrogate, and the Hangul fillers, which are default
     * ignorable: each escaped. U+00E9 is written as it is.
     */
    private static final String MIXED = "\u0007\u0085​󠀁  \uD800ᅟㅤﾠ"
            + "\uDC00é";

    private static final String QUOTED = "\"\\u0007\\u0085\\u200B\\u{E0001}\\u2028\\u2029\\uD800\\u115F\\u3164"
            + "\\uFFA0\\uDC00é\"";

    /** Answers a text the read cannot take, and leaves a constraint to the refusal's default, which throws. */
    private static <T> NumberRefusal<T> syntaxAlone() {
        return (text, begin, end, reason, index) -> null;
    }

    @Test
    void aRefusedTextIsQuotedByTheUnitsQuotation() {
        assertEquals(QUOTED, Quote.of(MIXED));
        NumberGrammar least = NumberGrammar.builder().minLength(100).build();
        StringBuilder buffer = new StringBuilder("x=" + MIXED + ";");
        List<String> messages = List.of(
                assertThrows(NumberSyntaxException.class, () -> ALL_ON.parse(MIXED)).getMessage(),
                assertThrows(NumberSyntaxException.class, () -> ALL_ON.parse(buffer, 2, 2 + MIXED.length()))
                        .getMessage(),
                assertThrows(NumberConstraintException.class, () -> least.parse(MIXED)).getMessage(),
                assertThrows(NumberConstraintException.class, () -> NumberParser.builder(least).build()
                        .parseLong(buffer, 2, 2 + MIXED.length(), syntaxAlone())).getMessage());
        for (String message : messages) {
            assertTrue(message.startsWith(QUOTED + " "), message);
        }
    }

    /**
     * Each text is refused after its 40th code point, and its characters past those are of none of the first 40: no
     * message names one, whatever refused the text.
     */
    @Test
    void aMessageHoldsNothingOfTheTextBeyondTheQuotation() {
        String syntax = "1".repeat(44) + "*~#";
        String tooLong = "1".repeat(100) + "*~#".repeat(10);
        String value = "1".repeat(45) + ".5";
        NumberParser bounded = NumberParser.builder(NumberGrammar.JSON).max(BigDecimal.ONE).build();
        StringBuilder buffer = new StringBuilder("x=" + syntax + ";");
        List<String> messages = new ArrayList<>();
        for (Executable read : List.<Executable>of(
                () -> NumberGrammar.JSON.parse(syntax),
                () -> NumberGrammar.JSON.parse(buffer, 2, 2 + syntax.length()),
                () -> NumberParser.builder(NumberGrammar.JSON).build().parseDouble(syntax),
                () -> NumberGrammar.JSON.parse(tooLong),
                () -> NumberParser.builder(NumberGrammar.JSON).build().parseBigInteger(tooLong, 0, tooLong.length(),
                        syntaxAlone()),
                () -> bounded.parseDouble(value),
                () -> bounded.parseBigDecimal(value, 0, value.length(), NumberRefusal.throwing()))) {
            messages.add(assertThrows(IllegalArgumentException.class, read).getMessage());
        }
        String quoted = "\"" + "1".repeat(40) + "...\" ";
        for (String message : messages) {
            assertTrue(message.startsWith(quoted), message);
            String rest = message.substring(quoted.length());
            for (char c : "*~#.5".toCharArray()) {
                assertFalse(rest.indexOf(c) >= 0, message);
            }
        }
    }
}
