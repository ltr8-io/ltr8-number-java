package io.ltr8.number;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;

/**
 * The digits of one number where they stand in its text, for a text too long to hand to the JDK: what a bound, a step
 * and the range of a {@link BigInteger} are judged on with no integer built of them, and what a {@code double} and a
 * {@code float} are read from. Each answer but {@link #toBigInteger} is found in time linear in the text. Such a text is
 * read only where a caller has raised the grammar's limit or taken it away.
 *
 * <p>The JDK is not handed such a text as it stands for three reasons. {@code new BigInteger(String)} takes a time that
 * grows with the square of the digits, and raises an {@link ArithmeticException} of its own where they are too many;
 * {@link BigDecimal#precision()} builds a power of ten, which on Java 21 stops short of what a {@code BigInteger}
 * holds; and Java 21's {@code Double.parseDouble} reads a hex float whose exponent is past an {@code int} as a zero or
 * an infinity, whatever its digits make of it.
 */
final class LongText {

    /** The most characters after a sign and a prefix that a read hands to the JDK as they stand. */
    static final int LONG = 2_000;

    /**
     * The significant digits a {@code double} or a {@code float} is read from, a 1 standing for any after them. A value
     * halfway between two {@code double}s has fewer than 800, so it is one that this many digits write, and a text cut
     * here with a 1 after it lies on the side of it the whole text does.
     */
    private static final int KEPT = 1_100;

    /** The digits of 2<sup>2147483647</sup>, which every {@link BigInteger} is below in magnitude, and its first 40. */
    static final long GREATEST_DIGITS = 646_456_993;
    static final String GREATEST = "8808065258419816766037465748959201428335";

    private static final BigInteger FIVE = BigInteger.valueOf(5);

    /** The digits a remainder is taken over at a time. */
    private static final int CHUNK = 256;

    private final CharSequence text;
    private final int radix;
    /** Whether the digits are a hex float's, whose exponent is of two. */
    private final boolean hexFloat;
    /** The index of the first digit that is not zero, or -1 where the value is zero. */
    private final int first;
    /** How many digits stand from it to the last that is not zero, and how many to the last written. */
    private final int count;
    private final int written;
    /** The power of the radix the last digit that is not zero is multiplied by, the exponent apart. */
    private final long place;
    private final long exponent;
    /** {@link #magnitude}'s answer once it is built, which a judgement and then a read ask for. */
    private BigInteger built;

    private LongText(CharSequence text, int radix, boolean hexFloat, int first, int count, int written, long place,
            long exponent) {
        this.text = text;
        this.radix = radix;
        this.hexFloat = hexFloat;
        this.first = first;
        this.count = count;
        this.written = written;
        this.place = place;
        this.exponent = exponent;
    }

    /**
     * The digits of {@code [s, end)}, which the grammar has read: a decimal, an integer, or a hex float in radix 16, the
     * sign and the prefix before {@code s}.
     */
    static LongText of(CharSequence text, int s, int end, int radix) {
        int first = -1;
        int firstAt = 0;
        int lastAt = 0;
        int read = 0;
        int point = -1;
        int i = s;
        for (; i < end; i++) {
            char c = text.charAt(i);
            if (c == '.') {
                point = read;
            } else if (c != '_') {
                if (NumberParser.digit(c) >= radix) {
                    break;
                }
                if (c != '0') {
                    if (first < 0) {
                        first = i;
                        firstAt = read;
                    }
                    lastAt = read;
                }
                read++;
            }
        }
        boolean hexFloat = radix == 16 && i < end;
        if (first < 0) {
            return new LongText(text, radix, hexFloat, -1, 0, 0, 0, 0);
        }
        return new LongText(text, radix, hexFloat, first, lastAt - firstAt + 1, read - firstAt,
                (long) (point < 0 ? read : point) - lastAt - 1, NumberParser.exponent(text, i, end));
    }

    boolean isZero() {
        return first < 0;
    }

    boolean isDecimal() {
        return radix == 10;
    }

    /** The power of ten a decimal's last digit that is not zero is multiplied by: below zero, the value has a fraction. */
    long power() {
        return place + exponent;
    }

    /** The decimal digits before a decimal's point with its exponent applied: zero or fewer, the value is below one. */
    long integerDigits() {
        return count + power();
    }

    // ── What a BigInteger holds ─────────────────────────────────────────

    /** Whether no {@link BigInteger} holds the integer these digits name, by its exponent, its digits or its prefix. */
    boolean isPastBigInteger() {
        return isDecimal() ? isPastBigInteger(leading(), integerDigits()) : bits() > Integer.MAX_VALUE;
    }

    /** Whether no {@link BigInteger} holds a decimal's digits as written, its point dropped and its exponent unread. */
    boolean isUnscaledPastBigInteger() {
        return isPastBigInteger(leading(), written);
    }

    private String leading() {
        return digits(Math.min(count, GREATEST.length()));
    }

    /**
     * Whether no {@link BigInteger} holds the integer of {@code digits} decimal digits that opens with {@code leading}
     * and has zeros, or digits not given, after it. One whose first 40 digits are {@link #GREATEST}'s is taken to be
     * past it.
     */
    static boolean isPastBigInteger(String leading, long digits) {
        if (digits != GREATEST_DIGITS) {
            return digits > GREATEST_DIGITS;
        }
        for (int i = 0; i < GREATEST.length(); i++) {
            char c = i < leading.length() ? leading.charAt(i) : '0';
            if (c != GREATEST.charAt(i)) {
                return c > GREATEST.charAt(i);
            }
        }
        return true;
    }

    /** {@code value} with {@code zeros} zeros after it: {@code TEN.pow} stops, on Java 21, at 10^536870920. */
    static BigInteger withZeros(BigInteger value, int zeros) {
        return zeros == 0 ? value : value.multiply(FIVE.pow(zeros)).shiftLeft(zeros);
    }

    /** The integer, not {@link #isPastBigInteger past} what a {@link BigInteger} holds, negated where {@code negative}. */
    BigInteger toBigInteger(boolean negative) {
        return negative ? magnitude().negate() : magnitude();
    }

    private BigInteger magnitude() {
        if (built == null) {
            if (isZero()) {
                built = BigInteger.ZERO;
            } else {
                BigInteger significant = new BigInteger(digits(count), radix);
                built = isDecimal() ? withZeros(significant, (int) power())
                        : significant.shiftLeft((int) (place * bitsPerDigit()));
            }
        }
        return built;
    }

    // ── A double and a float ────────────────────────────────────────────

    /** The {@code double} nearest the magnitude, rounded once. */
    double toDouble() {
        if (isDecimal() || hexFloat) {
            return Double.parseDouble(shortened());
        }
        return bits() > Double.MAX_EXPONENT + 1 ? Double.POSITIVE_INFINITY : magnitude().doubleValue();
    }

    /** The {@code float} nearest the magnitude, rounded once. */
    float toFloat() {
        if (isDecimal() || hexFloat) {
            return Float.parseFloat(shortened());
        }
        return bits() > Float.MAX_EXPONENT + 1 ? Float.POSITIVE_INFINITY : magnitude().floatValue();
    }

    /** A text of a few digits that rounds as these do: the first {@link #KEPT}, and a 1 where any digit is after them. */
    private String shortened() {
        if (isZero()) {
            return "0";
        }
        boolean cut = count > KEPT;
        String digits = cut ? digits(KEPT) + "1" : digits(count);
        long dropped = cut ? count - KEPT - 1L : 0;
        if (isDecimal()) {
            return digits + "e" + (power() + dropped);
        }
        // The digits kept move an exponent by under 4,500, so one past this is past it whatever they are.
        long binary = Math.clamp((place + dropped) * 4 + exponent, -100_000, 100_000);
        return "0x" + digits + "p" + binary;
    }

    // ── A bound and a step ──────────────────────────────────────────────

    /**
     * This magnitude against {@code bound}'s, neither of them zero. A decimal is told by the position of its leading
     * digit, and then by as many digits as {@code bound} has. An integer with a prefix is asked of only where no
     * {@link BigInteger} holds it, and is told by its logarithm, which tells it from every bound not within a part in
     * 10,000 of it: one of 646,456,993 digits, then, or more.
     */
    int compareMagnitude(BigDecimal bound) {
        int precision = bound.precision();
        if (!isDecimal()) {
            BigDecimal rounded = new BigDecimal(bound.unscaledValue(), new MathContext(15)).abs();
            int read = Math.min(count, 48 / bitsPerDigit());
            return Double.compare(Math.log10(Long.parseLong(digits(read), radix)) + (count - read + place)
                    * Math.log10(radix), Math.log10(rounded.unscaledValue().doubleValue())
                    - ((double) rounded.scale() + bound.scale()));
        }
        long boundDigits = (long) precision - bound.scale();
        if (integerDigits() != boundDigits) {
            return Long.compare(integerDigits(), boundDigits);
        }
        int read = Math.min(count, precision);
        int sign = withZeros(new BigInteger(digits(read)), precision - read).compareTo(bound.unscaledValue().abs());
        return sign != 0 ? sign : count > read ? 1 : 0;
    }

    /**
     * Whether the value is an integer multiple of {@code step * 10^-stepScale}, {@code step} having no zero at its end
     * and {@code twosFives} being the greater of the twos and the fives in it.
     */
    boolean isMultiple(BigInteger step, int stepScale, int twosFives) {
        if (isZero()) {
            return true;
        }
        if (isDecimal()) {
            // The last digit is no zero, so a step scaled up by any power of ten does not divide the digits.
            long k = stepScale + power();
            return k >= 0 && withZeros(remainder(step), (int) Math.min(k, twosFives)).remainder(step).signum() == 0;
        }
        BigInteger modulus = step;
        if (stepScale < 0) {
            // 10^n divides only what 2^n does. A step no BigInteger holds is taken to divide nothing: the value, which
            // none holds either, is refused whichever is said.
            if (-(long) stepScale >= (place + 1) * bitsPerDigit()
                    || (long) new BigDecimal(step).precision() - stepScale >= GREATEST_DIGITS) {
                return false;
            }
            modulus = withZeros(step, -stepScale);
        }
        BigInteger remainder = remainder(modulus)
                .multiply(BigInteger.valueOf(radix).modPow(BigInteger.valueOf(place), modulus));
        return withZeros(remainder, Math.min(Math.max(stepScale, 0), twosFives)).remainder(modulus).signum() == 0;
    }

    /** The digits, as an integer, modulo {@code modulus}. */
    private BigInteger remainder(BigInteger modulus) {
        BigInteger scale = BigInteger.valueOf(radix).pow(CHUNK);
        BigInteger remainder = BigInteger.ZERO;
        char[] chunk = new char[CHUNK];
        int read = 0;
        for (int i = first; read < count; i++) {
            char c = text.charAt(i);
            if (c == '_' || c == '.') {
                continue;
            }
            chunk[read++ % CHUNK] = c;
            if (read % CHUNK == 0) {
                remainder = remainder.multiply(scale).add(new BigInteger(new String(chunk), radix)).remainder(modulus);
            }
        }
        int left = count % CHUNK;
        return left == 0 ? remainder : remainder.multiply(BigInteger.valueOf(radix).pow(left))
                .add(new BigInteger(new String(chunk, 0, left), radix)).remainder(modulus);
    }

    // ── The digits ──────────────────────────────────────────────────────

    private int bitsPerDigit() {
        return Integer.numberOfTrailingZeros(radix);
    }

    /** The bits of an integer with a prefix. */
    private long bits() {
        return isZero() ? 0 : Integer.SIZE - Integer.numberOfLeadingZeros(NumberParser.digit(text.charAt(first)))
                + (count - 1 + place) * bitsPerDigit();
    }

    /** The first {@code n} digits from the first that is not zero, {@code n} being {@link #count} at most. */
    private String digits(int n) {
        char[] digits = new char[n];
        int read = 0;
        for (int i = first; read < n; i++) {
            char c = text.charAt(i);
            if (c != '_' && c != '.') {
                digits[read++] = c;
            }
        }
        return new String(digits);
    }
}
