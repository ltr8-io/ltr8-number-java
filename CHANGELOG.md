# Changelog

What each version of `ltr8-number` changed. The versions are the project's, the same in every port.

## Unreleased

### What breaks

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
