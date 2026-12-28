package io.ltr8.number;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.function.Predicate;

/**
 * A number's text that a write of {@link DecimalFormat}, {@link FloatFormat} or {@link ComplexFormat} is to write, held as
 * its parts, so that the write judges the text's length and its runs of digits before a character of it reaches a sink, and
 * a sink of another kind takes the same parts. Every character is ASCII, so a length in characters is one in code points,
 * and in octets.
 *
 * <p>The value is {@code 0.digits * 10^point}, of the sign {@code negative} gives. Written plain, the text is the digits and
 * then zeros up to the point, the digits on either side of the point, or {@code 0.}, zeros and the digits. Written with an
 * exponent, it is the first digit, a point and the others where there are others, and {@code e}, a sign and the power of ten
 * of the first digit.
 */
final class NumberText {

    /** The text of a binary float with no exponent where its first digit's power of ten is -6 to 20, as ECMAScript's. */
    private static final int LEAST_PLAIN_POWER = -6;
    private static final int GREATEST_PLAIN_POWER = 20;

    final boolean negative;
    /** No zero opens them but a zero's own, and of a binary float none ends them. */
    final String digits;
    final long point;
    final boolean exponent;

    private NumberText(boolean negative, String digits, long point, boolean exponent) {
        this.negative = negative;
        this.digits = digits;
        this.point = point;
        this.exponent = exponent;
    }

    /**
     * The text of a finite {@code double}: the fewest digits that read back to it, the nearest it of those, and, of
     * two as near, the one whose last digit is even; with an exponent where its first digit's power of ten is outside
     * -6 to 20, unless {@code exponentRefused}. A zero is {@code 0}, and {@code -0} with its sign.
     */
    static NumberText ofDouble(double value, boolean exponentRefused) {
        boolean negative = Double.doubleToRawLongBits(value) < 0;
        double magnitude = Math.abs(value);
        if (magnitude == 0) {
            return new NumberText(negative, "0", 1, false);
        }
        NumberText text = parse(Double.toString(magnitude), negative);
        // The JDK writes two digits where one reads back only where a double's spacing is a tenth of it or more:
        // 4.9E-324 for 5e-324. No normal double is spaced so widely.
        if (magnitude < Double.MIN_NORMAL && text.digits.length() == 2) {
            text = fewer(text, new BigDecimal(magnitude), candidate -> Double.parseDouble(candidate) == magnitude);
        }
        return text.laidOut(binaryExponent(text.point, exponentRefused));
    }

    /** As {@link #ofDouble}, of a finite {@code float}, whose digits are those that read back to it as a float. */
    static NumberText ofFloat(float value, boolean exponentRefused) {
        boolean negative = Float.floatToRawIntBits(value) < 0;
        float magnitude = Math.abs(value);
        if (magnitude == 0) {
            return new NumberText(negative, "0", 1, false);
        }
        NumberText text = parse(Float.toString(magnitude), negative);
        if (magnitude < Float.MIN_NORMAL && text.digits.length() == 2) {
            text = fewer(text, new BigDecimal(magnitude), candidate -> Float.parseFloat(candidate) == magnitude);
        }
        return text.laidOut(binaryExponent(text.point, exponentRefused));
    }

    /**
     * The text of the decimal {@code unscaled * 10^-scale}, {@code unscaled} the digits of its magnitude: every digit
     * written, so that a read gives back the scale; with an exponent where the scale is negative or the first digit's
     * power of ten below -6, as {@link BigDecimal#toString()} has it, unless {@code exponentRefused}, when a negative
     * scale's zeros are written out.
     */
    static NumberText ofDecimal(boolean negative, String unscaled, long scale, boolean exponentRefused) {
        long point = unscaled.length() - scale;
        return new NumberText(negative, unscaled, point, decimalExponent(point, scale, exponentRefused));
    }

    /** The {@link #length()} of {@link #ofDecimal}'s text of {@code digits} digits, without the digits. */
    static long decimalLength(boolean negative, long digits, long scale, boolean exponentRefused) {
        long point = digits - scale;
        return length(negative, digits, point, decimalExponent(point, scale, exponentRefused));
    }

    private static boolean decimalExponent(long point, long scale, boolean exponentRefused) {
        return !exponentRefused && (scale < 0 || point - 1 < LEAST_PLAIN_POWER);
    }

    private static boolean binaryExponent(long point, boolean exponentRefused) {
        return !exponentRefused && (point - 1 < LEAST_PLAIN_POWER || point - 1 > GREATEST_PLAIN_POWER);
    }

    private NumberText laidOut(boolean withExponent) {
        return new NumberText(negative, digits, point, withExponent);
    }

    /** {@code Double.toString} or {@code Float.toString} of a positive finite value, as digits and a point. */
    private static NumberText parse(String jdk, boolean negative) {
        int e = jdk.indexOf('E');
        int to = e < 0 ? jdk.length() : e;
        int exponent = e < 0 ? 0 : Integer.parseInt(jdk, e + 1, jdk.length(), 10);
        StringBuilder all = new StringBuilder(to);
        int dot = to;
        for (int i = 0; i < to; i++) {
            char c = NumberScanner.charAt(jdk, i);
            if (c == '.') {
                dot = i;
            } else {
                all.append(c);
            }
        }
        int lead = 0;
        while (NumberScanner.charAt(all, lead) == '0') {
            lead++;
        }
        int trail = all.length();
        while (NumberScanner.charAt(all, trail - 1) == '0') {
            trail--;
        }
        return new NumberText(negative, all.substring(lead, trail), (long) dot + exponent - lead, false);
    }

    /**
     * {@code two}, of two digits, or one digit that reads back to the same value where one does: the nearer
     * {@code magnitude}, and the even of two as near.
     */
    private static NumberText fewer(NumberText two, BigDecimal magnitude, Predicate<String> readsBack) {
        int first = NumberScanner.charAt(two.digits, 0) - '0';
        NumberText down = new NumberText(two.negative, String.valueOf(first), two.point, false);
        NumberText up = first == 9 ? new NumberText(two.negative, "1", two.point + 1, false)
                : new NumberText(two.negative, String.valueOf(first + 1), two.point, false);
        boolean downReads = readsBack.test(down.digits + "e" + (down.point - 1));
        boolean upReads = readsBack.test(up.digits + "e" + (up.point - 1));
        if (downReads && upReads) {
            int side = magnitude.compareTo(new BigDecimal(BigInteger.valueOf(first * 10L + 5), (int) (2 - two.point)));
            return side < 0 || side == 0 && first % 2 == 0 ? down : up;
        }
        return downReads ? down : upReads ? up : two;
    }

    /** The characters of the text. */
    long length() {
        return length(negative, digits.length(), point, exponent);
    }

    private static long length(boolean negative, long n, long point, boolean exponent) {
        long sign = negative ? 1 : 0;
        if (exponent) {
            long power = Math.abs(point - 1);
            return sign + (n > 1 ? n + 1 : 1) + 2 + Long.toString(power).length();
        }
        return sign + (point >= n ? point : point > 0 ? n + 1 : 2 - point + n);
    }

    /** Whether the text has a point or an exponent, and is a decimal to the grammar's bounds on digits. */
    boolean isDecimal() {
        return exponent || point < digits.length();
    }

    /** The digits of the text's {@code decimal-natural}, as the grammar's bounds count them. */
    long integerDigits() {
        return exponent || point <= 0 ? 1 : point;
    }

    /** The digits after the text's point, as the grammar's bounds count them. */
    long fractionDigits() {
        return exponent ? digits.length() - 1 : Math.max(0, digits.length() - point);
    }

    /** Whether {@code grammar}'s bounds on digits admit the text: its scan is the authority where they may not. */
    boolean withinDigitBounds(NumberGrammar grammar) {
        if (!grammar.digitBounds) {
            return true;
        }
        if (!isDecimal()) {
            return integerDigits() <= grammar.integerDigits;
        }
        return integerDigits() <= grammar.decimalIntegerDigits && fractionDigits() <= grammar.fractionDigits;
    }

    /** The exact value the text writes. */
    BigDecimal exact() {
        BigInteger unscaled = new BigInteger(digits);
        return new BigDecimal(negative ? unscaled.negate() : unscaled, Math.toIntExact(digits.length() - point));
    }

    /** Appends the text to {@code sink}: called only once {@link #length()} is within a grammar's bound. */
    void appendTo(StringBuilder sink) {
        int n = digits.length();
        if (negative) {
            sink.append('-');
        }
        if (exponent) {
            sink.append(NumberScanner.charAt(digits, 0));
            if (n > 1) {
                sink.append('.').append(digits, 1, n);
            }
            long power = point - 1;
            sink.append('e').append(power < 0 ? '-' : '+').append(Math.abs(power));
        } else if (point >= n) {
            sink.append(digits).repeat('0', (int) (point - n));
        } else if (point > 0) {
            sink.append(digits, 0, (int) point).append('.').append(digits, (int) point, n);
        } else {
            sink.append("0.").repeat('0', (int) -point).append(digits);
        }
    }

    @Override
    public String toString() {
        StringBuilder text = new StringBuilder();
        appendTo(text);
        return text.toString();
    }
}
