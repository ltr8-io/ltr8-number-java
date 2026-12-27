/**
 * A number's text, read in full against a grammar of seven switches and three bounds on digits, and its value.
 * {@link io.ltr8.number.NumberGrammar} states the grammar, {@link io.ltr8.number.NumberGrammar#JSON} being RFC 8259's,
 * and recognizes a text as a {@link io.ltr8.number.NumberForm}, a {@link io.ltr8.number.RationalForm} or a
 * {@link io.ltr8.number.ComplexForm}; {@link io.ltr8.number.NumberForms} reads a form to its exact value.
 * {@link io.ltr8.number.NumberParser} reads a text straight to a {@code long}, a {@code double}, a {@code float}, a
 * {@link java.math.BigInteger} or a {@link java.math.BigDecimal}, refusing what its target does not hold and judging
 * the value against bounds and a step; a refusal is a {@link io.ltr8.number.NumberParserException}, of one of three
 * kinds, or the caller's {@link io.ltr8.number.NumberRefusal}'s answer. {@link io.ltr8.number.IntegerFormat},
 * {@link io.ltr8.number.DecimalFormat}, {@link io.ltr8.number.FloatFormat}, {@link io.ltr8.number.RationalFormat} and
 * {@link io.ltr8.number.ComplexFormat} each read and write the host types of one family, an integer's, a decimal's, a
 * binary float's, a fraction's and a complex number's, under one set of options: each write writes the text its read
 * reads back to the value, and refuses what that read would refuse, each through a refusal the caller may give, a
 * {@code ReadRefusal} and a {@code WriteRefusal} of the format's own, each handed that format; a read of a fraction or
 * a complex number may be given a {@link io.ltr8.number.RationalValue} or a {@link io.ltr8.number.ComplexValue}, which
 * makes a caller's own type of the parts read. Each format reads and writes a {@code String} as well, judged as its
 * widest type, and has {@code isValid} and {@code tryRead} reads, which answer false and empty for a text refused, with
 * no exception. {@link io.ltr8.number.DecimalWriter} writes a {@link java.math.BigDecimal} as plain text to a number of
 * places, rounded by a {@link io.ltr8.number.DecimalRounding}. {@link io.ltr8.number.Rational} and
 * {@link io.ltr8.number.Complex} are an exact fraction and an exact complex number.
 */
package io.ltr8.number;
