package io.ltr8.number;

import java.math.BigDecimal;
import java.math.BigInteger;

/**
 * An {@link IntegerSize} a parser or a format judges values by: its two ends, held as {@code long}s where a value of a
 * {@code long} is judged, and as the digits of their magnitudes in each radix a text is read in, so that a text past a
 * {@code long} is judged from its digits, with nothing allocated, before {@link NumberLimitException.Limit#RANGE}.
 */
final class SizeRange {

    /** The most bits a size has: 2^3401 has 1,024 digits, the most a bound has, and 2^3402 has 1,025. */
    static final long MOST_BITS = 3_401;

    /** The radixes a text names an integer in. */
    private static final int[] RADIXES = {2, 8, 10, 16};

    final IntegerSize size;
    private final int bits;
    private final boolean signed;
    final BigInteger least;
    final BigInteger greatest;
    /** The ends as {@code long}s, each held at a {@code long}'s end where it is past it. */
    private final long leastLong;
    private final long greatestLong;
    /** The digit values of the magnitudes of the lower end and of the upper, by radix: none for a magnitude of 0. */
    private final byte[][] lowerDigits = new byte[17][];
    private final byte[][] upperDigits = new byte[17][];
    /** The decimal digits of the larger end's magnitude: no integer of more is within the size. */
    private final int mostDigits;

    private SizeRange(IntegerSize size) {
        this.size = size;
        this.bits = (int) size.bits();
        this.signed = size.signed();
        this.least = signed ? BigInteger.ONE.shiftLeft(bits - 1).negate() : BigInteger.ZERO;
        this.greatest = (signed ? BigInteger.ONE.shiftLeft(bits - 1) : BigInteger.ONE.shiftLeft(bits))
                .subtract(BigInteger.ONE);
        this.leastLong = least.bitLength() < Long.SIZE ? least.longValue() : Long.MIN_VALUE;
        this.greatestLong = greatest.bitLength() < Long.SIZE ? greatest.longValue() : Long.MAX_VALUE;
        for (int radix : RADIXES) {
            lowerDigits[radix] = digits(least.negate(), radix);
            upperDigits[radix] = digits(greatest, radix);
        }
        this.mostDigits = Math.max(least.negate().toString().length(), greatest.toString().length());
    }

    /**
     * The range of {@code size}.
     *
     * @throws IllegalArgumentException naming the option, where its bits are 0 or below, or above 3,401
     */
    static SizeRange of(IntegerSize size) {
        if (size.bits() < 1 || size.bits() > MOST_BITS) {
            throw new IllegalArgumentException("the size's bits, " + size.bits() + ", are outside 1 to 3,401");
        }
        return new SizeRange(size);
    }

    private static byte[] digits(BigInteger magnitude, int radix) {
        if (magnitude.signum() == 0) {
            return new byte[0];
        }
        char[] text = magnitude.toString(radix).toCharArray();
        byte[] digits = new byte[text.length];
        for (int i = 0; i < digits.length; i++) {
            digits[i] = (byte) Character.digit(text[i], radix);
        }
        return digits;
    }

    /** Whether {@code value} is within the size. */
    boolean holds(long value) {
        return value >= leastLong && value <= greatestLong;
    }

    /** Whether the unsigned value of {@code bits}, 0 to 2^64 - 1, is within the size. */
    boolean holdsUnsigned(long bits) {
        if (bits >= 0) {
            return holds(bits);
        }
        // 2^63 or more: a signed size holds it from 65 bits, and an unsigned one from 64.
        return this.bits >= (signed ? Long.SIZE + 1 : Long.SIZE);
    }

    /** Whether {@code value} is within the size. Its bit length decides, so this allocates nothing. */
    boolean holds(BigInteger value) {
        return signed ? value.bitLength() <= bits - 1 : value.signum() >= 0 && value.bitLength() <= bits;
    }

    /**
     * Whether {@code integral}, an integer of no fraction, is within the size: one of more digits than an end's is past
     * it, which is judged before it is written out, so that {@code 1e700000000} is refused at once.
     */
    boolean holdsIntegral(BigDecimal integral) {
        if (integral.signum() == 0) {
            return true;
        }
        if (!signed && integral.signum() < 0) {
            return false;
        }
        if ((long) integral.precision() - integral.scale() > mostDigits) {
            return false;
        }
        return holds(integral.toBigInteger());
    }

    /**
     * Whether the integer the digits {@code [from, end)} of {@code text} name in {@code radix}, negated where
     * {@code negative}, is within the size: judged from the digits, separators and leading zeros skipped, against
     * those of the end on the value's side, with nothing allocated.
     */
    boolean holdsDigits(CharSequence text, int from, int end, int radix, boolean negative) {
        byte[] bound = negative ? lowerDigits[radix] : upperDigits[radix];
        int first = from;
        while (first < end && (NumberScanner.charAt(text, first) == '_' || NumberScanner.charAt(text, first) == '0')) {
            first++;
        }
        int count = 0;
        for (int i = first; i < end; i++) {
            if (NumberScanner.charAt(text, i) != '_') {
                count++;
            }
        }
        if (count != bound.length) {
            return count < bound.length;
        }
        int at = 0;
        for (int i = first; i < end; i++) {
            char c = NumberScanner.charAt(text, i);
            if (c == '_') {
                continue;
            }
            int digit = Character.digit(c, radix);
            if (digit != bound[at]) {
                return digit < bound[at];
            }
            at++;
        }
        return true;
    }

    /**
     * Refuses {@code bound}, the option {@code name}, where it lies outside the size's range, whatever its kind: an
     * exclusive bound one past an end is outside it.
     *
     * @throws IllegalArgumentException naming the option
     */
    void requireWithin(String name, BigDecimal bound) {
        if (bound != null && (bound.compareTo(new BigDecimal(least)) < 0
                || bound.compareTo(new BigDecimal(greatest)) > 0)) {
            throw new IllegalArgumentException("the option " + name + " is outside the size's range");
        }
    }

    /**
     * Refuses bounds that, with the size, leave no value, or no multiple of {@code multipleOf}, between them: each
     * bound is first held within the size, and a size's end stands for a bound not given. Where {@code width} is given,
     * of a read of a float, the bounds are judged as rounded to it ({@link NumberConstraints#of}), and an end that
     * rounds to an infinity stands for no bound, since no finite value of the width is past it.
     *
     * @throws IllegalArgumentException naming the options
     */
    void requireCoherent(BigDecimal min, BigDecimal exclusiveMin, BigDecimal max, BigDecimal exclusiveMax,
            BigDecimal multipleOf, FloatFormat.Width width) {
        requireWithin("min", min);
        requireWithin("exclusiveMin", exclusiveMin);
        requireWithin("max", max);
        requireWithin("exclusiveMax", exclusiveMax);
        BigDecimal lower = min == null && exclusiveMin == null ? end(least, width) : min;
        BigDecimal upper = max == null && exclusiveMax == null ? end(greatest, width) : max;
        try {
            NumberConstraints.of(lower, exclusiveMin, upper, exclusiveMax, multipleOf, width);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("the bounds and the size leave no value between them: "
                    + e.getMessage(), e);
        }
    }

    /** The end {@code end} as a bound, or null where it rounds to an infinity of {@code width}. */
    private static BigDecimal end(BigInteger end, FloatFormat.Width width) {
        BigDecimal bound = new BigDecimal(end);
        double rounded = width == null ? 0 : width == FloatFormat.Width.BINARY32 ? bound.floatValue()
                : bound.doubleValue();
        return Double.isInfinite(rounded) ? null : bound;
    }
}
