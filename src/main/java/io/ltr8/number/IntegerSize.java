package io.ltr8.number;

/**
 * The size of an integer, of {@code bits} and whether it is {@code signed}: the option
 * {@link IntegerFormat.Builder#size} takes, and the figure a refusal of {@link NumberConstraintException.Constraint#SIZE}
 * is handed. A signed size of N bits holds two's complement's range, -2<sup>N-1</sup> to 2<sup>N-1</sup> - 1, and an
 * unsigned one the raw bits', 0 to 2<sup>N</sup> - 1. So a signed size of 8 bits holds -128 to 127, and an unsigned
 * one 0 to 255.
 *
 * <p>A size judges the value a text names, and nothing in a text is a bit pattern: {@code 0xff} is 255, and
 * {@code -1} is refused by every unsigned size and is not 2<sup>N</sup> - 1.
 *
 * <p>Any figure makes a size: a format's {@link IntegerFormat.Builder#build()} refuses one of {@code bits} 0 or
 * below, or above 3,401, as it refuses any option outside its range. 3,401 is the most bits whose ends have no more
 * digits than a bound may hold, 1,024.
 *
 * @param bits the bits of the size, 1 to 3,401 in a format
 * @param signed whether the size holds two's complement's range, and not the raw bits'
 */
public record IntegerSize(long bits, boolean signed) {

    /** A signed size of {@code bits}: -2<sup>bits-1</sup> to 2<sup>bits-1</sup> - 1. */
    public static IntegerSize signed(long bits) {
        return new IntegerSize(bits, true);
    }

    /** An unsigned size of {@code bits}: 0 to 2<sup>bits</sup> - 1. */
    public static IntegerSize unsigned(long bits) {
        return new IntegerSize(bits, false);
    }
}
