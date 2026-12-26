package io.ltr8.number;

import java.util.Optional;

/**
 * {@code complex = [lead-sign] magnitude sign magnitude imag-unit / [lead-sign] magnitude imag-unit /
 * [lead-sign] magnitude} -- an extended form, recognised only through {@link NumberGrammar#parseComplex} and its kin.
 * Each part is present exactly where the text writes it, and a part not written is zero:
 * <ul>
 * <li>a real and an imaginary part, {@code 3+4i}: both magnitudes, {@code imaginarySign} the sign between them, which
 * the grammar requires ({@code 3 4i} is no {@code complex}), and {@code realSign} where the text opens with one;</li>
 * <li>an imaginary part alone, {@code 4i} or {@code -2.5j}: {@code realSign} and {@code realMagnitude} empty, and
 * {@code imaginarySign} the sign the text opens with, where it has one;</li>
 * <li>a real part alone, {@code 42} or {@code -3.14}: {@code imaginarySign} and {@code imaginaryMagnitude} empty, and
 * {@code realSign} the sign the text opens with, where it has one.</li>
 * </ul>
 * So {@code 42} and {@code 42+0i} are told apart by their forms alone, and name the same complex number.
 *
 * <p>A magnitude is raw and unsigned, exponent included, and the unit, {@code i} or {@code j}, is not held. Each one
 * is exactly what the same grammar's {@link NumberGrammar#tryParse} recognizes as an {@code integer} or {@code float}
 * shape, so a caller decomposes it by reading it again rather than this record extracting further structure itself.
 */
public record ComplexForm(
        Optional<NumberForm.Sign> realSign,
        Optional<String> realMagnitude,
        Optional<NumberForm.Sign> imaginarySign,
        Optional<String> imaginaryMagnitude) {
}
