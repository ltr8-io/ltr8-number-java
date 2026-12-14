package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

/** The two checks of a text's length, against each code point's bytes added up, and how much of a text each reads. */
class Utf8LengthTest {

    /** The rule with no shortcut, a lone surrogate being a code point of three. */
    private static int bytes(String text) {
        return text.codePoints().map(c -> c < 0x80 ? 1 : c < 0x800 ? 2 : c < 0x1_0000 ? 3 : 4).sum();
    }

    private static void holds(String text, int from, int to, int limit) {
        int bytes = bytes(text.substring(from, to));
        String of = "[" + from + ", " + to + ") of " + Quoting.quote(text) + ", " + bytes + " bytes, at " + limit;
        assertEquals(bytes > limit, Utf8Length.isLongerThan(text, from, to, limit), of);
        assertEquals(bytes < limit, Utf8Length.isShorterThan(text, from, to, limit), of);
    }

    @Test
    void everyTextAndRangeIsHeldToItsBytes() {
        char[] units = {'a', '7', '\u007F', '\u0080', 'é', '߿', 'ࠀ', '中', '퟿', '\uD83D',
            '\uDBFF', '\uDE00', '\uDC00', '', '￿'};
        Random random = new Random(3);
        for (int i = 0; i < 300_000; i++) {
            char[] text = new char[random.nextInt(24)];
            for (int k = 0; k < text.length; k++) {
                text[k] = units[random.nextInt(i % 3 == 0 ? 3 : units.length)];
            }
            int from = random.nextInt(text.length + 1);
            int to = from + random.nextInt(text.length - from + 1);
            String whole = new String(text);
            holds(whole, from, to, Math.max(0, bytes(whole.substring(from, to)) + random.nextInt(-2, 3)));
            holds(whole, from, to, random.nextInt(72));
        }
    }

    @Test
    void aPairIsFourBytesAndEachHalfAloneThree() {
        String text = "😀";
        for (int limit = 0; limit < 6; limit++) {
            holds(text, 0, 2, limit);
            holds(text, 0, 1, limit);
            holds(text, 1, 2, limit);
            holds(text, 1, 1, limit);
        }
    }

    /** The units either side of the surrogates pair with none: three bytes each, as a lone surrogate is. */
    @Test
    void aNeighbourOfTheSurrogatesIsNoHalfOfAPair() {
        for (String text : new String[] {"\uD7FF\uDC00", "\uDBFF\uE000"}) {
            for (int limit = 4; limit < 9; limit++) {
                assertEquals(limit < 6, Utf8Length.isLongerThan(text, 0, 2, limit));
                assertEquals(limit > 6, Utf8Length.isShorterThan(text, 0, 2, limit));
            }
        }
    }

    /** One unit repeated, that counts how many were read. */
    private static final class Watched implements CharSequence {

        private final int length;
        private final char unit;
        private int read;

        Watched(int length, char unit) {
            this.length = length;
            this.unit = unit;
        }

        @Override
        public int length() {
            return length;
        }

        @Override
        public char charAt(int index) {
            read++;
            return unit;
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            throw new AssertionError("a text was copied to count it");
        }
    }

    private static void longer(boolean answer, int read, int length, char unit, int maxBytes) {
        Watched text = new Watched(length, unit);
        assertEquals(answer, Utf8Length.isLongerThan(text, 0, length, maxBytes));
        assertEquals(read, text.read);
    }

    private static void shorter(boolean answer, int read, int length, char unit, int minBytes) {
        Watched text = new Watched(length, unit);
        assertEquals(answer, Utf8Length.isShorterThan(text, 0, length, minBytes));
        assertEquals(read, text.read);
    }

    /** More units than the limit are more bytes, and a third of the limit or fewer are no more: either is told unread. */
    @Test
    void noCharacterIsReadWhereTheUnitsTell() {
        longer(true, 0, Integer.MAX_VALUE, '中', 128);
        longer(true, 0, 129, 'a', 128);
        longer(false, 0, 42, '中', 128);
        longer(false, 0, 0, 'a', 0);
        shorter(false, 0, Integer.MAX_VALUE, 'a', 128);
        shorter(false, 0, 128, 'a', 128);
        shorter(true, 0, 42, '中', 128);
        shorter(false, 0, 0, 'a', 0);
    }

    /** Of 100 units at 128 bytes, 28 are spare: 14 of three bytes use them up, and 86 of one leave too few to. */
    @Test
    void aTextIsReadNoFurtherThanTells() {
        longer(true, 15, 100, '中', 128);
        longer(false, 86, 100, 'a', 128);
        shorter(false, 14, 100, '中', 128);
        shorter(true, 87, 100, 'a', 128);
        assertTrue(Utf8Length.isLongerThan("é".repeat(65), 0, 65, 128));
        assertFalse(Utf8Length.isLongerThan("é".repeat(64), 0, 64, 128));
    }
}
