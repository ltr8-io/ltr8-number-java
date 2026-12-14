package io.ltr8.number;

/**
 * Whether a range of a text is longer, or shorter, than a number of UTF-8 bytes, told without encoding it.
 *
 * <p>A UTF-16 unit is one byte below U+0080, two below U+0800 and three from there, but the two units of a surrogate
 * pair are four together. A surrogate whose other half is not in the range, which UTF-8 does not encode, is three. So a
 * unit is one byte at least and three at most. Each check counts one for every unit before it reads any, then reads
 * them for what each has more, and stops as soon as those left can change nothing, either way.
 */
final class Utf8Length {

    private Utf8Length() {
    }

    /** Whether {@code [from, to)} of {@code text} is more than {@code maxBytes} of UTF-8. */
    static boolean isLongerThan(CharSequence text, int from, int to, int maxBytes) {
        int spare = maxBytes - (to - from);
        for (int i = from; spare >= 0 && spare < 2L * (to - i); i++) {
            char c = NumberScanner.charAt(text, i);
            if (c >= 0x800) {
                spare -= 2;
                if (isPair(text, i, to, c)) {
                    i++;
                }
            } else if (c >= 0x80) {
                spare--;
            }
        }
        return spare < 0;
    }

    /** Whether {@code [from, to)} of {@code text} is fewer than {@code minBytes} of UTF-8. */
    static boolean isShorterThan(CharSequence text, int from, int to, int minBytes) {
        int missing = minBytes - (to - from);
        for (int i = from; missing > 0 && missing <= 2L * (to - i); i++) {
            char c = NumberScanner.charAt(text, i);
            if (c >= 0x800) {
                missing -= 2;
                if (isPair(text, i, to, c)) {
                    i++;
                }
            } else if (c >= 0x80) {
                missing--;
            }
        }
        return missing > 0;
    }

    private static boolean isPair(CharSequence text, int i, int to, char c) {
        return Character.isHighSurrogate(c) && i + 1 < to && Character.isLowSurrogate(NumberScanner.charAt(text, i + 1));
    }
}
