/**
 * A number's text, read in full against a grammar of seven switches and three bounds on digits, and its value.
 * {@link io.ltr8.number.NumberGrammar} states the grammar, {@link io.ltr8.number.NumberGrammar#JSON} being RFC 8259's,
 * and recognizes a text as a {@link io.ltr8.number.NumberForm}, a {@link io.ltr8.number.RationalForm} or a
 * {@link io.ltr8.number.ComplexForm}; {@link io.ltr8.number.NumberForms} reads a form to its exact value.
 * {@link io.ltr8.number.NumberParser} reads a text straight to a {@code long}, a {@code double}, a {@code float}, a
 * {@link java.math.BigInteger} or a {@link java.math.BigDecimal}, refusing what its target does not hold and judging
 * the value against bounds and a step; a refusal is a {@link io.ltr8.number.NumberParserException}, of one of three
 * kinds, or the caller's {@link io.ltr8.number.NumberRefusal}'s answer; and writes a value of each of those types as
 * the text its read reads back to it, refusing what that read would refuse. {@link io.ltr8.number.DecimalWriter} writes a
 * {@link java.math.BigDecimal} as plain text to a number of places, rounded by a
 * {@link io.ltr8.number.DecimalRounding}. {@link io.ltr8.number.Rational} and {@link io.ltr8.number.Complex} are an
 * exact fraction and an exact complex number.
 */
package io.ltr8.number;
