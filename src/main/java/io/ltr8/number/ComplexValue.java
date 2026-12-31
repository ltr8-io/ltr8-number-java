package io.ltr8.number;

import java.math.BigDecimal;

/**
 * Makes the value of a complex number a read admits, from its real and imaginary parts: given to
 * {@link ComplexFormat#readValue} in place of {@link Complex}'s constructor, so that the caller decides what is built.
 * {@link #complex()} is one, and the one {@link ComplexFormat#readComplex(CharSequence)} reads with.
 *
 * <p>A read calls it once for a text it admits, after the text and each part are judged, and never for a text it
 * refuses. Each part is handed as the format's {@link ComplexFormat.Component} reads it: a {@link BigDecimal} of its
 * scale as written for {@code DECIMAL}, and of scale 0 for {@code INTEGER}. Where the component is {@code INTEGER}
 * and both parts are within a {@code long}'s range, the read calls {@link #of(long, long)} instead. A function that
 * overrides it and builds nothing in it makes such a read allocate nothing.
 *
 * @param <T> the value the read returns
 */
@FunctionalInterface
public interface ComplexValue<T> {

    /**
     * The value of the complex number {@code real} + {@code imaginary}i. What it returns is the read's. A value
     * function may not answer null: every read through it, {@code readValue} and {@code tryReadValue} alike, throws a
     * {@link NullPointerException} whose message is {@code the value function answered null}.
     */
    T of(BigDecimal real, BigDecimal imaginary);

    /**
     * As {@link #of(BigDecimal, BigDecimal)}, of two integer parts a {@code long} holds, where the component is
     * {@code INTEGER}; by default that method, of each as a {@link BigDecimal} of scale 0. A value function may not
     * answer null: every read through it, {@code readValue} and {@code tryReadValue} alike, throws a
     * {@link NullPointerException} whose message is {@code the value function answered null}.
     */
    default T of(long real, long imaginary) {
        return of(BigDecimal.valueOf(real), BigDecimal.valueOf(imaginary));
    }

    /** The value a read gives where it is given none: a {@link Complex} of the two parts. */
    static ComplexValue<Complex> complex() {
        return Complex::new;
    }
}
