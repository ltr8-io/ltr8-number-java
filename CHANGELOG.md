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

The pin moves on to the hub's daa25b3: ltr8-io/ltr8-number#58 refuses 109 cases of `refuse_overflow`
under that constraint's own name, and lists the limits in the cases' README. This port runs 7,223
cases, all passing, and skips the 779 of octets.

### What breaks

A refusal is one of three kinds under a sealed base, and a limit, which no option moves, is a kind
of its own (ltr8-io/ltr8-number#59, after ltr8-io/ltr8-io-standards' `docs/limits.md`). A caller
catches `NumberParserException` and switches over it with no `default`, or catches
`IllegalArgumentException` as before. A new kind of refusal is a change a caller sees: it breaks
such a switch.

```java
// before
} catch (NumberSyntaxException e) {        // RANGE, of a long or of refuseOverflow
} catch (NumberConstraintException e) {    // EXPONENT among the options
// after
} catch (NumberParserException e) {
    switch (e) {
        case NumberSyntaxException s -> ...;
        case NumberConstraintException c -> ...;   // c.bound(): a length's figure, or -1
        case NumberLimitException l -> ...;        // l.limit(), l.bound(), l.index()
    }
}
```

Added:

- `NumberParserException`, the sealed base of `NumberSyntaxException`, `NumberConstraintException`
  and `NumberLimitException`, each of which now extends it.
- `NumberLimitException`, with `Limit` (`EXPONENT`, `RANGE`), `limit()`, `bound()`, the end of the
  range the value is past, and `index()`, the number's first character for `RANGE` and -1 for
  `EXPONENT`.
- `NumberConstraintException.bound()`: the `minLength` or `maxLength` a text broke, -1 for any other
  constraint.
- `NumberConstraintException.Constraint.REFUSE_OVERFLOW`, between `MAX_LENGTH` and `MIN`.
- `NumberRefusal.limit(text, begin, end, limit, bound, index)`, with no default, and
  `NumberRefusal.LimitFunction`.

Changed:

- `parseLong` refuses a value past a `long` as the limit `RANGE`, and `parseBigDecimal` an exponent
  past decimal128's as the limit `EXPONENT`, each a `NumberLimitException` carrying the end it is
  past.
- `refuseOverflow` refuses as the constraint `REFUSE_OVERFLOW`, with no index.
- `NumberRefusal.constraint` takes the constraint's `bound`, and `NumberRefusal.of` takes a third
  function, the `limit`'s: `NumberRefusal.of(syntax, constraint, limit)`.
- A constraint's message given through `NumberRefusal.throwing()` states a length's figure.

Removed: `NumberSyntaxException.Reason.RANGE`, `NumberConstraintException.Constraint.EXPONENT`, and
every `serialVersionUID`: refusals are not meant to be serialized, and no serialized form is kept
between versions.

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
default, use `NumberRefusal.of(syntax, constraint, limit)`, passing
`NumberRefusal.<T>throwing()::constraint` for a constraint the caller does not answer itself. A
caller that shows the refused text quotes it itself, with ltr8-unicode-units' `Quote`.

Removed:

- The default body of `NumberRefusal.constraint`, now abstract, and `@FunctionalInterface` on
  `NumberRefusal`.

Changed:

- `NumberSyntaxException`'s message no longer quotes the text: it states the reason and the index,
  as `a character out of place at index 4`.
- `NumberConstraintException`'s message no longer quotes the text: it states the option, and a
  length's figure where the read knows it, as `the value is greater than max` or `the text is
  longer than maxLength, 128 code points`.

Added: `NumberRefusal.of(SyntaxFunction, ConstraintFunction, LimitFunction)`, with its nested
functional interfaces `NumberRefusal.SyntaxFunction`, `NumberRefusal.ConstraintFunction` and
`NumberRefusal.LimitFunction`.

An exact decimal is bounded by IEEE 754 decimal128's exponents, not by its digits written out
(ltr8-io/ltr8-number#50). One that relied on `parseBigDecimal` refusing a value of many digits
written out bounds the value itself.

Changed:

- `parseBigDecimal` holds the exponent of a value's leading digit to decimal128's, subnormals
  included, -6,176 to 6,144, and no longer holds `maxLength` on its digits written out: `1e200`,
  `1e1024` and `1e-6176` are read under the default bound, and `1e6145` and `1e-6177` are refused as
  the limit `EXPONENT` (above). A zero is read whatever its exponent, its scale held to 0 to 6,176.
- `NumberForms.toBigDecimal` follows the same rule, and refuses a value past it as `parseBigDecimal`
  does, with a `NumberLimitException` of the limit `EXPONENT`, `bound()` -6,176 or 6,144 and
  `index()` -1, where it threw `ArithmeticException`. A caller that catches `ArithmeticException` for
  an exponent must now catch `NumberLimitException`, an `IllegalArgumentException`. A form of more
  than 1,024 digits, which no grammar's text makes, is still an `ArithmeticException`.
- `NumberForms.toBigDecimal` counts only the digits the form holds, its leading zeros among them:
  a form of 1,024 fraction digits and no integer part is read, where the `0` written before its
  fraction was counted and refused it.
- `parseBigInteger` keeps `maxLength` on its integer's digits written out, and its message says
  so: `the integer has more digits than maxLength, 128, when written out`.

### The first release

It reads a number's text in full, against a grammar the caller sets, from the `number` of RFC 8259
to wider forms other standards define, and gives its form as written and its exact value. It
depends on ltr8-unicode-units 1.0.0, by which it counts a text's code points for the bounds on its
length.

- A read to a `double` or a `float` answers the nearest one, which may be an infinity or a zero.
  `refuseOverflow`, an option of `NumberParser`'s builder that is off by default, refuses a finite text
  that rounds to an infinity, with `RANGE`.
- `NumberParser` reads a number to a `float`, `parseBinary32`, and a hexadecimal float to a `double` or
  a `float`, `parseHexFloat` and `parseHexFloat32`, each under the parser's bounds and step.
