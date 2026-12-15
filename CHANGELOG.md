# Changelog

What each version of `ltr8-number` changed. The versions are the project's, the same in every port.

## Unreleased

The first release. It reads a number's text in full, against a grammar the caller sets, from the
`number` of RFC 8259 to wider forms other standards define, and gives its form as written and its
exact value. It depends on ltr8-unicode-units 1.0.0, by which it counts a text's code points for the limits on
its length, and quotes the text in a refusal's message.

- A read to a `double` or a `float` answers the nearest one, which may be an infinity or a zero.
  `refuseOverflow`, an option of `NumberParser`'s builder that is off by default, refuses a finite text
  that rounds to an infinity, with `RANGE`.
- `NumberParser` reads a number to a `float`, `parseBinary32`, and a hexadecimal float to a `double` or
  a `float`, `parseHexFloat` and `parseHexFloat32`, each under the parser's bounds and step.
