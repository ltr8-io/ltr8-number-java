package io.ltr8.number;

import java.math.BigInteger;

/**
 * Makes the value of a fraction a read admits, from its numerator and denominator: given to
 * {@link RationalFormat#readValue} in place of {@link Rational}'s constructor, so that the caller decides what is built.
 * {@link #rational()} is one, and the one {@link RationalFormat#readRational(CharSequence)} reads with.
 *
 * <p>A read calls it once for a text it admits, after the text is read and the format's options, the bounds and the
 * step, are judged, and never for a text it refuses. It is handed the numerator and the denominator as written, not
 * reduced, the sign on the numerator and the denominator always greater than zero. Where both are within a
 * {@code long}'s range the read calls {@link #of(long, long)}, and otherwise {@link #of(BigInteger, BigInteger)}. A
 * function that overrides the first and builds nothing in it makes such a read allocate nothing, where the format
 * has no bound and no step.
 *
 * @param <T> the value the read returns
 */
@FunctionalInterface
public interface RationalValue<T> {

    /**
     * The value of the fraction {@code numerator}/{@code denominator}, {@code denominator} greater than zero. What it
     * returns is the read's result. A value function may not answer null: every read through it, {@code readValue} and
     * {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}.
     */
    T of(BigInteger numerator, BigInteger denominator);

    /**
     * As {@link #of(BigInteger, BigInteger)}, of a numerator and a denominator a {@code long} holds; by default that
     * method, of each as a {@link BigInteger}. A value function may not answer null: every read through it,
     * {@code readValue} and {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}.
     */
    default T of(long numerator, long denominator) {
        return of(BigInteger.valueOf(numerator), BigInteger.valueOf(denominator));
    }

    /** The value a read gives where it is given none: a {@link Rational} of the two as written. */
    static RationalValue<Rational> rational() {
        return Rational::new;
    }
}
