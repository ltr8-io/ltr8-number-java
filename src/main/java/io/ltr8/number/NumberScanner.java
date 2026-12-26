package io.ltr8.number;

import java.util.Optional;

/**
 * The scanner every entry point of {@link NumberGrammar} and {@link NumberParser} reads through: one method per rule
 * of the ABNF {@link NumberGrammar} states, each reading the caller's sequence in place from a position and returning
 * the position after its rule, or {@code ~i} where no text of the rule continues with what stands at {@code i}, the
 * end included. Nothing is allocated, so a refusal is a value.
 *
 * <p><b>Why hand-written rather than a regex.</b> A grammar stated as a {@code java.util.regex} pattern is stated in a
 * dialect no other language shares, and a text tried against patterns in turn allocates a {@code Matcher} per attempt.
 * {@code NumberScannerEquivalenceTest} holds the grammar as regular expressions, as an oracle, and fuzzes both.
 *
 * <p><b>Each rule commits on the character that opens an optional part</b> ({@code .}, an exponent's {@code e}, a
 * radix prefix, a separator, the middle sign of a complex number) rather than backtracking past it. A whole-text entry
 * point would refuse a text that needs the backtrack either way, since none of those characters can follow a complete
 * rule; committing is what makes the refusal's index the first character no text of the rule continues with, so every
 * character before it is as the grammar requires. {@link NumberGrammar#scan}, which reads a number out of a larger
 * text, returns the commit as it stands: {@code 1.x} is refused at {@code x}, not read as {@code 1}.
 *
 * <p>A switch that is off removes its alternative and nothing else, and {@code refuseExponent} on removes the
 * exponent and nothing else: its character is then one no rule continues with, so a text read under two grammars
 * reads to one form.
 *
 * <p><b>A bound on digits is asked where its run ends, and only in a grammar that has one.</b> {@link #boundedNumber}
 * reads a run as with no bound, and compares the run's length in characters with the bound: a run of no more
 * characters than the bound holds no more digits, so nearly every number read takes the path it takes with none. A run
 * longer than its bound, or one refused, is counted again digit by digit in {@link #pastBound}. A grammar with no
 * bound and no radix prefixes asks one field of a number past its sign, as it did before the bounds.
 *
 * <p>The {@code *Form} methods decompose a text a rule has accepted, by the same rules.
 */
final class NumberScanner {

    /** {@link #refusal}'s answer where the rule reads the whole text. */
    static final int MATCH = -1;

    /** The two signed answers, held rather than rebuilt: a sign is asked for on every form built. */
    private static final Optional<NumberForm.Sign> PLUS = Optional.of(NumberForm.Sign.PLUS);
    private static final Optional<NumberForm.Sign> MINUS = Optional.of(NumberForm.Sign.MINUS);

    private NumberScanner() {
    }

    /** The index a rule's result refuses {@code [.., end)} at, or {@link #MATCH} where the rule read all of it. */
    static int refusal(int result, int end) {
        if (result < 0) {
            return ~result;
        }
        return result == end ? MATCH : result;
    }

    // ── Characters ──────────────────────────────────────────────────────

    /**
     * The character at {@code i}, as every read of one asks for it. A {@code String} is asked as one, so that its reads
     * stay direct in a program that passes other sequences too, where {@code text.charAt} is an interface call.
     */
    static char charAt(CharSequence text, int i) {
        return text instanceof String string ? string.charAt(i) : text.charAt(i);
    }

    /** The four digit classes the grammar names, by radix. */
    static boolean isDigit(char c, int radix) {
        return switch (radix) {
            case 10 -> c >= '0' && c <= '9';
            case 16 -> (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
            case 8 -> c >= '0' && c <= '7';
            default -> c == '0' || c == '1';
        };
    }

    private static boolean is(CharSequence t, int at, int end, char c) {
        return at < end && charAt(t, at) == c;
    }

    /** {@code word} at {@code at}, or {@code ~i} at its first character not there. */
    private static int word(CharSequence t, int at, int end, String word) {
        for (int k = 0; k < word.length(); k++) {
            if (!is(t, at + k, end, charAt(word, k))) {
                return ~(at + k);
            }
        }
        return at + word.length();
    }

    // ── Digits and signs ────────────────────────────────────────────────

    /** {@code digits = digit *( [sep] digit )} in {@code radix}: a separator is a promise of the digit after it. */
    static int digits(CharSequence t, int at, int end, int radix, NumberGrammar g) {
        if (at >= end || !isDigit(charAt(t, at), radix)) {
            return ~at;
        }
        at++;
        if (radix == 10) {
            // A decimal run without separators is nearly every number read: it skips the radix's switch per digit.
            for (char c; at < end && (c = charAt(t, at)) >= '0' && c <= '9'; ) {
                at++;
            }
        }
        while (at < end) {
            char c = charAt(t, at);
            if (isDigit(c, radix)) {
                at++;
            } else if (c == '_' && g.separators) {
                if (at + 1 >= end || !isDigit(charAt(t, at + 1), radix)) {
                    return ~(at + 1);
                }
                at += 2;
            } else {
                break;
            }
        }
        return at;
    }

    /**
     * {@code decimal-natural = "0" / nonzero-digit *( [sep] digit )}: nothing continues a leading {@code 0}, unless
     * the grammar allows leading zeros, when it is {@code digits}. The switch is asked only at a leading {@code 0}, so
     * that a number that opens with another digit, nearly every one read, takes the path it took before the switch.
     */
    static int decimalNatural(CharSequence t, int at, int end, NumberGrammar g) {
        if (is(t, at, end, '0')) {
            return g.leadingZeros ? digits(t, at, end, 10, g) : at + 1;
        }
        return nonZeroDigits(t, at, end, g);
    }

    /** {@code nonzero-digit *( [sep] digit )}. */
    private static int nonZeroDigits(CharSequence t, int at, int end, NumberGrammar g) {
        if (at >= end || charAt(t, at) < '1' || charAt(t, at) > '9') {
            return ~at;
        }
        return digits(t, at, end, 10, g);
    }

    /**
     * {@code denominator}: {@code nonzero-digit *( [sep] digit )}, or with leading zeros allowed
     * {@code *( "0" [sep] ) nonzero-digit *( [sep] digit )}, so that no denominator is zero.
     */
    private static int denominator(CharSequence t, int at, int end, NumberGrammar g) {
        if (!g.leadingZeros) {
            return nonZeroDigits(t, at, end, g);
        }
        int i = digits(t, at, end, 10, g);
        return i < 0 || !onlyZeros(t, at, i) ? i : zeroDenominator(at);
    }

    /**
     * Where a denominator of zeros alone, whose run begins at {@code at} and is whole, is refused: at its first
     * character, where the grammar without leading zeros refuses it too, and not at the end of the zeros, as though
     * a nonzero digit after them were the one thing missing.
     */
    private static int zeroDenominator(int at) {
        return ~at;
    }

    private static boolean onlyZeros(CharSequence t, int from, int to) {
        for (int i = from; i < to; i++) {
            char c = charAt(t, i);
            if (c != '0' && c != '_') {
                return false;
            }
        }
        return true;
    }

    /** {@code lead-sign}: past a {@code -}, or a {@code +} where the grammar allows it. */
    static int leadSign(CharSequence t, int at, int end, NumberGrammar g) {
        return is(t, at, end, '-') || (g.plusSign && is(t, at, end, '+')) ? at + 1 : at;
    }

    /** {@code sign = "+" / "-"}: an exponent's, and the one between a complex number's parts. */
    private static int sign(CharSequence t, int at, int end) {
        return is(t, at, end, '+') || is(t, at, end, '-') ? at + 1 : at;
    }

    /**
     * {@code [exponent]}, {@code exponent = ("e" / "E") [sign] digits}; none where the grammar refuses one. The switch
     * is asked only at an {@code e} or {@code E}, so that a number with no exponent takes the path it took before it.
     */
    private static int optionalExponent(CharSequence t, int at, int end, NumberGrammar g) {
        if (!is(t, at, end, 'e') && !is(t, at, end, 'E')) {
            return at;
        }
        return g.exponentRefused ? at : digits(t, sign(t, at + 1, end), end, 10, g);
    }

    /** The radix a {@code 0x}, {@code 0o} or {@code 0b} at {@code at} names, or 0. The letters are lowercase only. */
    static int radixPrefix(CharSequence t, int at, int end) {
        if (!is(t, at, end, '0') || at + 1 >= end) {
            return 0;
        }
        return switch (charAt(t, at + 1)) {
            case 'x' -> 16;
            case 'o' -> 8;
            case 'b' -> 2;
            default -> 0;
        };
    }

    // ── number ──────────────────────────────────────────────────────────

    /**
     * {@code number}. Its four alternatives are told apart by the character after the sign: {@code .} opens a special
     * value or a fraction-only float, a radix prefix a based integer, and a decimal digit an integer or a float.
     */
    static int number(CharSequence t, int at, int end, NumberGrammar g) {
        int s = leadSign(t, at, end, g);
        if (is(t, s, end, '.')) {
            return dotLeading(t, s, end, g, s > at);
        }
        int path = g.numberPath;
        if (path != NumberGrammar.PLAIN) {
            if (path == NumberGrammar.BOUNDED) {
                return boundedNumber(t, s, end, g);
            }
            int radix = radixPrefix(t, s, end);
            if (radix != 0) {
                return digits(t, s + 2, end, radix, g);
            }
        }
        int i = decimalNatural(t, s, end, g);
        if (i >= 0 && is(t, i, end, '.')) {
            i = digits(t, i + 1, end, 10, g);
        }
        return i < 0 ? i : optionalExponent(t, i, end, g);
    }

    /**
     * The rest of {@link #number} from {@code s}, past its sign, under a grammar with a bound on digits. It reads each
     * run as with no bound and then compares the run's length in characters with its bound: a run of no more
     * characters holds no more digits. A run that is longer, or refused, is counted again by {@link #boundedDecimal}
     * or {@link #boundedFraction}. A grammar with no bound never comes here, and asks for none: {@link #number} asks
     * one field, the grammar's path, which says whether it has radix prefixes and whether it has a bound.
     */
    private static int boundedNumber(CharSequence t, int s, int end, NumberGrammar g) {
        if (g.radixPrefixes) {
            int radix = radixPrefix(t, s, end);
            if (radix != 0) {
                return digits(t, s + 2, end, radix, g);
            }
        }
        int i = decimalNatural(t, s, end, g);
        if (i < 0 || i - s > g.decimalIntegerDigits) {
            return boundedDecimal(t, s, i, end, g);
        }
        if (is(t, i, end, '.')) {
            int f = digits(t, i + 1, end, 10, g);
            if (f < 0 || f - i - 1 > g.fractionDigits) {
                return boundedFraction(t, i + 1, f, end, g);
            }
            i = f;
        }
        return optionalExponent(t, i, end, g);
    }

    /**
     * {@code [lead] decimal} and {@code [lead] natural} under the grammar's bounds, where the {@code decimal-natural}
     * from {@code s}, which {@link #decimalNatural} read as {@code natural}, is refused or may pass a bound. A run past
     * {@code maxIntegerDigits} is refused at the first character past it. A point, or an exponent's letter the
     * grammar reads, after more digits than {@code maxDecimalIntegerDigits} is refused at itself.
     */
    private static int boundedDecimal(CharSequence t, int s, int natural, int end, NumberGrammar g) {
        int past = pastBound(t, s, natural < 0 ? ~natural : natural, g.integerDigits, g);
        if (past >= 0 || natural < 0) {
            return past >= 0 ? ~past : natural;
        }
        boolean point = is(t, natural, end, '.');
        boolean decimal = point || !g.exponentRefused && (is(t, natural, end, 'e') || is(t, natural, end, 'E'));
        if (decimal && pastBound(t, s, natural, g.decimalIntegerDigits, g) >= 0) {
            return ~natural;
        }
        return point ? boundedFraction(t, natural + 1, digits(t, natural + 1, end, 10, g), end, g)
                : optionalExponent(t, natural, end, g);
    }

    /**
     * The rest of a {@code number} whose fraction's digits from {@code from} {@link #digits} read as {@code fraction},
     * under {@code maxFractionDigits}: refused at the first character past it, and otherwise as with none.
     */
    private static int boundedFraction(CharSequence t, int from, int fraction, int end, NumberGrammar g) {
        int past = pastBound(t, from, fraction < 0 ? ~fraction : fraction, g.fractionDigits, g);
        if (past >= 0 || fraction < 0) {
            return past >= 0 ? ~past : fraction;
        }
        return optionalExponent(t, fraction, end, g);
    }

    /**
     * The first index of {@code [from, to)}, a run of digits and separators the grammar reads, past {@code bound}
     * digits, or -1 where there is none: the digit after the last the bound admits, or the separator after it, which
     * promises a digit past the bound. Every digit is counted, a leading zero among them, and no separator. A grammar
     * with no separators reads a run of digits alone, whose count is its length.
     */
    static int pastBound(CharSequence t, int from, int to, int bound, NumberGrammar g) {
        if (!g.separators) {
            return to - from > bound ? from + bound : -1;
        }
        int digits = 0;
        for (int i = from; i < to; i++) {
            if (charAt(t, i) == '_' ? digits == bound : ++digits > bound) {
                return i;
            }
        }
        return -1;
    }

    /**
     * What a leading {@code .} opens: {@code .nan}, {@code .inf}, {@code .infinity}, or {@code "." digits [exponent]}.
     * {@code .nan} is never signed: {@code special-value = [lead-sign] infinity / ".nan"}.
     */
    private static int dotLeading(CharSequence t, int at, int end, NumberGrammar g, boolean signed) {
        if (!g.leadingPoint && !g.specialValues) {
            return ~at;
        }
        int i = at + 1;
        if (g.infinity && is(t, i, end, 'i')) {
            i = word(t, i, end, "inf");
            return i >= 0 && is(t, i, end, 'i') ? word(t, i, end, "inity") : i;
        }
        if (g.nan && !signed && is(t, i, end, 'n')) {
            return word(t, i, end, "nan");
        }
        if (!g.leadingPoint) {
            return ~i;
        }
        int f = digits(t, i, end, 10, g);
        if (f < 0 || f - i > g.fractionDigits) {
            return g.digitBounds ? boundedFraction(t, i, f, end, g) : f;
        }
        return optionalExponent(t, f, end, g);
    }

    /**
     * {@code special-value}, as the grammar would read it were both special values allowed, every other option as it
     * is: the position after the special value that opens {@code [at, end)}, or -1 where none opens it. The grammar
     * refuses one it does not allow for what it is, and not at a character in it, so it asks this only of a number it
     * has refused: {@link NumberGrammar#refusal} where it is the whole range, and {@link NumberGrammar#scan} where
     * any opens it, since a scan with them allowed would end after it.
     */
    static int special(CharSequence t, int at, int end, NumberGrammar g) {
        int s = leadSign(t, at, end, g);
        if (!is(t, s, end, '.')) {
            return -1;
        }
        int i;
        if (is(t, s + 1, end, 'i')) {
            i = word(t, s + 1, end, "inf");
            i = i >= 0 && is(t, i, end, 'i') ? word(t, i, end, "inity") : i;
        } else if (s == at && is(t, s + 1, end, 'n')) {
            i = word(t, s + 1, end, "nan");
        } else {
            return -1;
        }
        return i < 0 ? -1 : i;
    }

    /** Whether the {@link #special} value at {@code at} is {@code .nan}, and not an infinity. */
    static boolean isNan(CharSequence t, int at) {
        return charAt(t, at + 1) == 'n';
    }

    // ── The extended forms, each read only through its own entry point ──

    /** {@code hex-float}. */
    static int hexFloat(CharSequence t, int at, int end, NumberGrammar g) {
        int i = word(t, leadSign(t, at, end, g), end, "0x");
        if (i < 0) {
            return i;
        }
        if (is(t, i, end, '.')) {
            i = digits(t, i + 1, end, 16, g);
        } else {
            i = digits(t, i, end, 16, g);
            if (i >= 0 && is(t, i, end, '.')) {
                i = digits(t, i + 1, end, 16, g);
            }
        }
        return i < 0 ? i : hexExponent(t, i, end, g);
    }

    /**
     * {@code hex-exponent = ("p" / "P") [sign] digits}, which no hex float is without: so {@code refuseExponent},
     * which refuses a decimal's {@code exponent}, does not reach it.
     */
    private static int hexExponent(CharSequence t, int at, int end, NumberGrammar g) {
        if (!is(t, at, end, 'p') && !is(t, at, end, 'P')) {
            return ~at;
        }
        return digits(t, sign(t, at + 1, end), end, 10, g);
    }

    /** {@code rational = [lead-sign] decimal-natural "/" denominator}. */
    static int rational(CharSequence t, int at, int end, NumberGrammar g) {
        int i = decimalNatural(t, leadSign(t, at, end, g), end, g);
        if (i < 0) {
            return i;
        }
        return is(t, i, end, '/') ? denominator(t, i + 1, end, g) : ~i;
    }

    /** {@code magnitude = decimal-natural [ "." digits ] [ exponent ] / "." digits [ exponent ]}. */
    private static int magnitude(CharSequence t, int at, int end, NumberGrammar g) {
        int i;
        if (is(t, at, end, '.')) {
            if (!g.leadingPoint) {
                return ~at;
            }
            i = digits(t, at + 1, end, 10, g);
        } else {
            i = decimalNatural(t, at, end, g);
            if (i >= 0 && is(t, i, end, '.')) {
                i = digits(t, i + 1, end, 10, g);
            }
        }
        return i < 0 ? i : optionalExponent(t, i, end, g);
    }

    /**
     * {@code complex = [lead-sign] magnitude sign magnitude imag-unit / [lead-sign] magnitude imag-unit /
     * [lead-sign] magnitude}. A real alone is a whole range that ends after the first magnitude, so where a character
     * follows it the read goes on as it would with no third alternative, and no refusal moves.
     */
    static int complex(CharSequence t, int at, int end, NumberGrammar g) {
        int i = magnitude(t, leadSign(t, at, end, g), end, g);
        if (i == end) {
            return i;
        }
        if (i >= 0 && (is(t, i, end, '+') || is(t, i, end, '-'))) {
            i = magnitude(t, i + 1, end, g);
        }
        if (i < 0) {
            return i;
        }
        return is(t, i, end, 'i') || is(t, i, end, 'j') ? i + 1 : ~i;
    }

    // ── Forms of an accepted text ───────────────────────────────────────

    private static Optional<NumberForm.Sign> signAt(CharSequence t, int at) {
        return switch (charAt(t, at)) {
            case '+' -> PLUS;
            case '-' -> MINUS;
            default -> Optional.empty();
        };
    }

    private static String text(CharSequence t, int from, int to) {
        return t.subSequence(from, to).toString();
    }

    /** The form of {@code [begin, end)}, which {@link #number} has read in full. */
    static NumberForm numberForm(CharSequence t, int begin, int end, NumberGrammar g) {
        Optional<NumberForm.Sign> sign = signAt(t, begin);
        int s = sign.isPresent() ? begin + 1 : begin;
        if (charAt(t, s) == '.' && !isDigit(charAt(t, s + 1), 10)) {
            return new NumberForm.SpecialValueForm(sign, charAt(t, s + 1) == 'n'
                    ? NumberForm.SpecialValueForm.Kind.NAN : NumberForm.SpecialValueForm.Kind.INFINITY);
        }
        int radix = g.radixPrefixes ? radixPrefix(t, s, end) : 0;
        if (radix != 0) {
            NumberForm.BasedIntegerForm.Radix named = switch (radix) {
                case 16 -> NumberForm.BasedIntegerForm.Radix.HEX;
                case 8 -> NumberForm.BasedIntegerForm.Radix.OCTAL;
                default -> NumberForm.BasedIntegerForm.Radix.BINARY;
            };
            return new NumberForm.BasedIntegerForm(sign, named, text(t, s + 2, end));
        }
        int i = charAt(t, s) == '.' ? s : decimalNatural(t, s, end, g);
        Optional<String> integerPart = i > s ? Optional.of(text(t, s, i)) : Optional.empty();
        if (i == end) {
            return new NumberForm.IntegerForm(sign, integerPart.orElseThrow());
        }
        Optional<String> fraction = Optional.empty();
        if (charAt(t, i) == '.') {
            int f = digits(t, i + 1, end, 10, g);
            fraction = Optional.of(text(t, i + 1, f));
            i = f;
        }
        Optional<NumberForm.ExponentPart> exponent = Optional.empty();
        if (i < end) {
            int digits = sign(t, i + 1, end);
            exponent = Optional.of(new NumberForm.ExponentPart(digits > i + 1 ? signAt(t, i + 1) : Optional.empty(),
                    text(t, digits, end)));
        }
        return new NumberForm.FloatForm(sign, integerPart, fraction, exponent);
    }

    /** The form of {@code [begin, end)}, which {@link #rational} has read in full. */
    static RationalForm rationalForm(CharSequence t, int begin, int end, NumberGrammar g) {
        Optional<NumberForm.Sign> sign = signAt(t, begin);
        int s = sign.isPresent() ? begin + 1 : begin;
        int slash = decimalNatural(t, s, end, g);
        return new RationalForm(sign, text(t, s, slash), text(t, slash + 1, end));
    }

    /** The form of {@code [begin, end)}, which {@link #complex} has read in full. */
    static ComplexForm complexForm(CharSequence t, int begin, int end, NumberGrammar g) {
        Optional<NumberForm.Sign> sign = signAt(t, begin);
        int s = sign.isPresent() ? begin + 1 : begin;
        int i = magnitude(t, s, end, g);
        if (i == end) {
            return new ComplexForm(sign, Optional.of(text(t, s, i)), Optional.empty(), Optional.empty());
        }
        if (i == end - 1) {
            return new ComplexForm(Optional.empty(), Optional.empty(), sign, Optional.of(text(t, s, i)));
        }
        return new ComplexForm(sign, Optional.of(text(t, s, i)), signAt(t, i), Optional.of(text(t, i + 1, end - 1)));
    }
}
