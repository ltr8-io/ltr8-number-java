package io.ltr8.number;

/**
 * The rule a {@link DecimalWriter} rounds a tie by, where a value has more places than its {@code maxFractionDigits}.
 * A value nearer one neighbour is always rounded to it. A minor version may add a rule.
 */
public enum DecimalRounding {

    /**
     * A tie goes to the neighbour whose last digit is even: {@code 0.0025} is {@code 0.002} to three places and
     * {@code 0.0035} is {@code 0.004}. IEEE 754's default, RFC 9651's, and the JDK's
     * {@link java.math.RoundingMode#HALF_EVEN}.
     */
    HALF_EVEN,

    /**
     * A tie goes to the neighbour further from zero: {@code 0.0025} is {@code 0.003} and {@code -0.0005} is
     * {@code -0.001}. The JDK's {@link java.math.RoundingMode#HALF_UP}.
     */
    HALF_AWAY_FROM_ZERO
}
