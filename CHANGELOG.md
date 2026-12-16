# Changelog

What each version of `ltr8-number` changed. Its `MAJOR.MINOR` is the project's, the same in every
port; its patch is this port's own.

## Unreleased

The conformance suite's pin moves to the hub's f105400, which holds the decimal128 cases
(ltr8-io/ltr8-number#50); the pending cases this port carried for them are gone.

The pin moves on to the hub's 6c74e39: ltr8-io/ltr8-number#53 and #54 word the cases' README, and
ltr8-io/ltr8-number#55 adds ten cases of the order of judgement around the exponent,
`choice-decimal-exponent.order`. This port runs 7,223 cases, all passing, and skips the 779 of
octets.

### What breaks

A parser's refusals are bound on its builder, one for each type a read answers, and the ranged
reads no longer take one (ltr8-io/ltr8-number#52). Every read, whole or ranged, refuses through
the refusal of its own type, `NumberRefusal.throwing()` where none is given.

```java
// before
long n = parser.parseLong(buffer, begin, end, refusal);
double d = parser.parseDouble(buffer, begin, end, NumberRefusal.throwing());
// after
NumberParser parser = NumberParser.builder(grammar).longRefusal(refusal).build();
long n = parser.parseLong(buffer, begin, end);
double d = parser.parseDouble(buffer, begin, end);
```

Removed: the `NumberRefusal` parameter of the seven ranged reads, `parseLong`, `parseDouble`,
`parseBinary32`, `parseHexFloat`, `parseHexFloat32`, `parseBigInteger` and `parseBigDecimal`.

Added: `NumberParser.Builder`'s `longRefusal`, `doubleRefusal` (of `parseDouble` and
`parseHexFloat`), `floatRefusal` (of `parseBinary32` and `parseHexFloat32`), `bigIntegerRefusal` and
`bigDecimalRefusal`. A whole read now refuses through them too.

A refusal holds nothing of the input, and every refusal method is required
(ltr8-io/ltr8-number#45, after ltr8-io/ltr8-io-standards#64). Compile again; where a
`NumberRefusal` was written as a lambda of `syntax` alone, or a class that left `constraint` to its
default, use `NumberRefusal.of(syntax, constraint)`, passing `NumberRefusal.<T>throwing()::constraint`
for a constraint the caller does not answer itself. A caller that shows the refused text quotes it
itself, with ltr8-unicode-units' `Quote`.

Removed:

- The default body of `NumberRefusal.constraint`, now abstract, and `@FunctionalInterface` on
  `NumberRefusal`.

Changed:

- `NumberSyntaxException`'s message no longer quotes the text: it states the reason and the index,
  as `a character out of place at index 4`.
- `NumberConstraintException`'s message no longer quotes the text: it states the option, and a
  length's figure where the read knows it, as `the value is greater than max` or `the text is
  longer than maxLength, 128 code points`.

Added: `NumberRefusal.of(SyntaxFunction, ConstraintFunction)`, with its nested functional interfaces
`NumberRefusal.SyntaxFunction` and `NumberRefusal.ConstraintFunction`.

An exact decimal is bounded by IEEE 754 decimal128's exponents, not by its digits written out
(ltr8-io/ltr8-number#50). A caller that matches every constraint in an exhaustive `switch` adds an
arm for the new one; one that relied on `parseBigDecimal` refusing a value of many digits written
out bounds the value itself.

Changed:

- `parseBigDecimal` holds the exponent of a value's leading digit to decimal128's, subnormals
  included, -6,176 to 6,144, and no longer holds `maxLength` on its digits written out: `1e200`,
  `1e1024` and `1e-6176` are read under the default limit, and `1e6145` and `1e-6177` are refused as
  the constraint `EXPONENT`. A zero is read whatever its exponent, its scale held to 0 to 6,176.
- `NumberForms.toBigDecimal` follows the same rule, and throws `ArithmeticException` for a value
  past it, or for a form of more than 1,024 digits.
- `NumberForms.toBigDecimal` counts only the digits the form holds, its leading zeros among them:
  a form of 1,024 fraction digits and no integer part is read, where the `0` written before its
  fraction was counted and refused it.
- `parseBigInteger` keeps `maxLength` on its integer's digits written out, and its message says
  so: `the integer has more digits than maxLength, 128, when written out`.

Added: `NumberConstraintException.Constraint.EXPONENT`, between `MAX_LENGTH` and `MIN`.

### The first release

It reads a number's text in full, against a grammar the caller sets, from the `number` of RFC 8259
to wider forms other standards define, and gives its form as written and its exact value. It
depends on ltr8-unicode-units 1.0.0, by which it counts a text's code points for the limits on its
length.

- A read to a `double` or a `float` answers the nearest one, which may be an infinity or a zero.
  `refuseOverflow`, an option of `NumberParser`'s builder that is off by default, refuses a finite text
  that rounds to an infinity, with `RANGE`.
- `NumberParser` reads a number to a `float`, `parseBinary32`, and a hexadecimal float to a `double` or
  a `float`, `parseHexFloat` and `parseHexFloat32`, each under the parser's bounds and step.
