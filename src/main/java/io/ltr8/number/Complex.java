package io.ltr8.number;

import java.math.BigDecimal;

/**
 * A real/imaginary pair, each part an exact {@link BigDecimal}.
 *
 * <p>Unlike {@link Rational}, this uses the record default equality (field-based, {@code BigDecimal.equals}, which
 * is itself scale-sensitive) -- each part is its own exact value, preserved as written, not normalized across
 * instances.
 *
 * <p>Neither part is checked for null: a value of a null part is built, and a format's write and check of it throw a
 * {@code NullPointerException}.
 */
public record Complex(BigDecimal real, BigDecimal imaginary) {
}
