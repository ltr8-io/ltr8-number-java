# Changelog

What each version of `ltr8-number` changed. Its `MAJOR.MINOR` is the project's, the same in every
port; its patch is this port's own.

## Unreleased

- Two switches of the grammar, each off until given (ltr8-io/ltr8-number#71). `allowLeadingZeros`
  reads a decimal integer part, a rational's numerator and denominator, and a complex number's
  magnitudes with zeros before their first digit, in decimal: `042` is 42, `-007.50` is -7.50 with
  a scale of 2, and `1/02` is 1/2. A denominator is still no zero, and a radix prefix is `0x`,
  `0o` or `0b` alone at the number's start, so `00x1F` is refused at the `x`. `refuseExponent`
  refuses a decimal's exponent, so that a scan of `1e5` ends at the `e` and every other read
  refuses it there; a hex float's `p` exponent is read as before. A text either refuses is a
  `NumberSyntaxException`, `CHARACTER` or `END`, at the index the grammar stops at. With both
  unset, every answer is the one 1.0.0 gives.
- Three bounds on digits of the grammar, each unset until given, 1 to 1,024
  (ltr8-io/ltr8-number#72). `maxIntegerDigits` holds a number's digits before its point,
  `maxDecimalIntegerDigits` those of a decimal, a number with a point or an exponent, in its place,
  and `maxFractionDigits` those after the point. Every digit as written is counted, and no
  separator, sign, prefix or exponent's digit. A text past a bound is a `NumberSyntaxException`,
  `CHARACTER`, at the first character past it, in `scan` too, which does not end before it. They
  hold `number` and every typed read, and no rational, complex number, hex float, based integer or
  special value. With every bound unset, every answer is the one 1.0.0 gives.
- `DecimalWriter`, made by `DecimalWriter.builder()`, writes a `BigDecimal` as plain text, rounded
  to `maxFractionDigits` places by a `DecimalRounding`, `HALF_EVEN` or `HALF_AWAY_FROM_ZERO`, with
  at least `minFractionDigits`, and refuses a value of more than `maxIntegerDigits` before its point
  once rounded (ltr8-io/ltr8-number#72). RFC 9651's Decimal is written with 3, 1 and 12.
- `NumberConstraintException.Constraint` has a new value, `MAX_INTEGER_DIGITS`, the writer's
  refusal, whose `bound()` is its figure. A caller's `switch` over `Constraint` with no `default`
  no longer compiles until it names the value; no read gives it.
- `IntegerFormat`, `DecimalFormat` and `FloatFormat`, on an experiment branch for
  ltr8-io/ltr8-io-standards#99, each read and write the host types of one family under one set of
  options from its own builder: a `byte`, a `short`, an `int`, a `long` and a `BigInteger`; a
  `BigDecimal`; a `float` and a `double`. A read is `read` and the type's name, whole or of a range,
  and a write `write(StringBuilder, value)`. A write appends the text the read of that type reads
  back to the same value, and refuses where that read would refuse the text, with the same refusal.
  Nothing is rounded. A narrower integer's read is held to its type's range as the limit `RANGE`;
  an exclusive bound is kept apart from an inclusive one; a float format allows NaN and the
  infinities apart, and reads a hex float by the same read. `ReadRefusal` and `WriteRefusal`,
  given to a builder, answer what a refused read or write throws. `NumberParser` is unchanged.
- `RationalFormat` and `ComplexFormat`, on the same branch, read and write a `Rational` and a
  `Complex` by the same rules. A rational is read and written as its numerator and denominator are
  held, and judged against `Rational` bounds and a step exactly. A complex number's parts are
  decimals, each read and written as `DecimalFormat` does, or integers with
  `component(INTEGER)`.
- `RationalValue` and `ComplexValue`, on the same branch, given to `readValue` of `RationalFormat`
  or `ComplexFormat`, make a caller's own type of the parts that read admits, in place of a
  `Rational` or a `Complex`; the format's options and refusals are unchanged by them. Each is
  handed two `long`s where the parts fit one, and otherwise two `BigInteger`s or two
  `BigDecimal`s. `write(sink, numerator, denominator)` and `write(sink, real, imaginary)` write a
  caller's type by its parts, under the same rule; a denominator of zero or less is refused as the
  read refuses its text.
- On the same branch, a write's refusal is handed what the write was asked to write, first: 13
  more methods of `WriteRefusal`, beside the three of a `String`'s text, one for each of `syntax`,
  `constraint` and `limit` and each shape of value that can reach it, a `long`, a `double`, a
  `Number`, two `long`s and two `Number`s; no limit refuses a `long` or two `long` parts. Each
  answers what the method without the value answers until overridden, so a refusal of the three
  alone is answered as before. A primitive is widened, and nothing is boxed; the library's own
  exceptions hold nothing of the value.
- On the same branch, every format has `violation(value)` for each type it writes, what a write of
  the value would be refused for, with no text made; reads back each option it was built of; and
  has `STANDARD`, the format of no option set. A `String` write's refusal is handed the text,
  through three new methods of `WriteRefusal` that answer what the others do until overridden.
  The formats name a range `from, to`. `IntegerFormat.readString` and `write(StringBuilder,
  String)` try a `long` first.
- On the same branch, `FloatFormat` is of one IEEE 754 type, its `width`, `BINARY64` until given or
  `BINARY32`. A text and each bound, a `BigDecimal` or a `double`, are rounded once to it, and the
  bounds, the overflow, a subnormal and a negative zero are judged in it. Under `BINARY64` a
  `float` read answers only a value a `float` holds, and under `BINARY32` a `double` write writes
  only one; any other is refused as the new limit `WIDTH`. A `switch` over
  `NumberLimitException.Limit` with no `default` must name it. A `float` written to a `BINARY64`
  format is the `double` it widens to.
- On the same branch, `FloatFormat`'s `refuseSubnormal` and `refuseNegativeZero`, off until given,
  refuse a subnormal of the value's type and a negative zero, on a read and on a write, as the
  new constraints `REFUSE_SUBNORMAL` and `REFUSE_NEGATIVE_ZERO`, judged after the bounds. A
  `switch` over `NumberConstraintException.Constraint` with no `default` must name the two.
- On the same branch, every format reads and writes a `String`: `readString` judges a text by
  every option and answers it as given, and `write(sink, String)` appends it as given where the
  same read admits it. `isValid` answers whether the read of the format's widest type admits a
  text, and `tryRead` and each type's name answer its read or empty, an `Optional`, an
  `OptionalInt`, an `OptionalLong` or an `OptionalDouble`. Neither makes an exception or calls a
  refusal for a text refused.
- On the same branch, an alignment of the Java formats' surface, each a break of the branch's
  earlier shape. Every method of `ReadRefusal` and `WriteRefusal` is handed the format that
  refused, after what was read or written, as a `NumberFormat`, a new sealed interface the five
  formats implement. A refusal of the text's length is `length`, a method of its own, handed the
  count of code points and the bound in force, each a `long`, and is no longer a `constraint`,
  which is handed no bound. A limit is handed the index on a write as on a read. No method of
  either interface has a default: `ReadRefusal` has 4 methods and `WriteRefusal` 22, each of one
  kind and one shape, and the three methods without the value are removed. Every index counts
  from the start of the text. `minLength` and `maxLength` and each bound on digits take a `long`;
  `minLength()` and `maxLength()` answer the bound in force, a `long`, and the bounds on digits an
  `OptionalLong`, in place of an `OptionalInt`. `FloatFormat`'s `min()` and the other bounds
  answer the decimal the builder was given, an `Optional<BigDecimal>`, and `roundedMin()` and the
  others the bound rounded to the width; a `double` bound that is NaN or an infinity is refused at
  `build()`.
- On the same branch, `violation(value)` is replaced by `boolean isWritable(value)`, for every type
  a format writes and by parts: true exactly where the same format's write would succeed. A check
  and a try read of an integer or a float scan a text once, where a zero or a refused text was
  read a second time; an integer past a `long` is still scanned twice.
- On the same branch, `FloatFormat` reads and writes a `BigDecimal`: `readBigDecimal` and
  `tryReadBigDecimal` answer the exact decimal of the value of the width, and refuse NaN and the
  infinities as the syntax `CHARACTER` at the number's start; `write(StringBuilder, BigDecimal)` and
  `isWritable(BigDecimal)` take a decimal that a value of the width holds exactly, by its value and
  not its scale, and refuse any other as the limit `WIDTH`, of bound 64 or 32.
- On the same branch, the tie test binds a format's reads, writes and checks by their signature
  alone, and a surface test holds one read and one write of each host type in each plain shape.
  The write rule is stated from the read's side, with its exception for a bound on the text's
  length, and two cases this library has beyond it, the bounds on digits and an infinity read from
  a finite text, are stated and held by a test of every text of the suite.
- On the same branch, `NumberConstraintException.bound()` is a `long`, as every format's builder
  takes a length and every refusal is handed one. A caller that stores it in an `int` no longer
  compiles until it casts.
- On the same branch, the second pass. `NumberFormat` is removed, and so are the top-level
  `ReadRefusal` and `WriteRefusal`: each format has a `ReadRefusal` and a `WriteRefusal` of its
  own, nested in it, each method handed that format, of its own type. A method is kept only for a
  kind of refusal the format's reads or writes reach: an integer's and a fraction's write refusal
  have 3 methods, a decimal's and a complex number's 4, a float's 5; the read refusals have 4, 4,
  5, 3 and 3. A value's bound broken is `bound`, handed the bound in the format's type for it, a
  `BigInteger`, a `BigDecimal`, a `double` rounded to the width or a `Rational`, the step for
  `MULTIPLE_OF`; `constraint` is left to a float format's three options with no figure. A read's
  `limit` names no index, which was always `from` or none. A write's refusal is handed text and
  not the value: of a `String`, the caller's own; of a value, the text the write would have
  appended had it not refused, made only to be handed; of a value no text of a float format
  spells, none. A write's `length` is handed no text. A write's `WIDTH` names the index -1, where
  it named 0. A caller's refusal of the earlier shape no longer compiles.
- On the same branch, a `RationalFormat` judges its bounds and its step on the numerator and the
  denominator read, and makes no `Rational` to judge them: a bounded `readValue` of two `long`
  parts allocates nothing where the bounds' parts fit a `long`.
- On the same branch, every format has `isWritable(CharSequence)`, the check of its write of a
  `String`, which answers as `isValid(CharSequence)` does. A call of `isWritable(null)`, of a
  bare `null`, no longer compiles without a cast, on any format.
- On the same branch, `NumberParser` and `NumberRefusal` are no longer public. The formats read
  through them, and a caller reads through a format: `IntegerFormat` for `parseLong` and
  `parseBigInteger`, `FloatFormat` for `parseDouble`, `parseBinary32` and the hex float reads,
  under `allowHexFloats`, and `DecimalFormat` for `parseBigDecimal`. A caller of either type no
  longer compiles. The README's section on them is now of the formats' reads.
- On the same branch, a float format's write of a value no value of its width holds, a `double`
  to a `BINARY32` format that no `float` holds or a `BigDecimal` the width does not hold, is
  refused through a new `FloatFormat.WriteRefusal.unwritable(FloatFormat,
  NumberTextException.Reason)`, handed nothing of the value, and by default throws the new `NumberTextException`, of
  `Reason.WIDTH`, an `IllegalArgumentException` and no `NumberParserException`. The write
  refusal's `limit` is removed, since nothing else reached it, and the write no longer throws
  `NumberLimitException`. `Limit.WIDTH` stays, for `readFloat`.
- On the same branch, `FloatFormat.readBigDecimal` of a NaN or an infinity the format reads is
  refused as the syntax `SPECIAL_VALUE` at the number's start, where it was `CHARACTER`, and so is
  a finite text that reads as an infinity of the width, `1e999` where `refuseOverflow` is off. A
  special value the format does not read is refused as any read refuses it.
- A special value the grammar does not read is refused for what it is, with two new reasons of
  `NumberSyntaxException.Reason`, `NAN` and `INFINITY` (ltr8-io/ltr8-number#82). Where
  `allowSpecialValues` is off, a text that the grammar with it on would read whole as `.nan` is
  refused `NAN`, and one it would read as `.inf` or `.infinity`, signed or not, `INFINITY`, at the
  number's first character, its sign where it has one. So `.nan` is `NAN` at 0, and `-.inf` is
  `INFINITY` at 0 where 1.0.0 gave `CHARACTER` at 1, or at 2 under `allowLeadingPoint`. `parse`
  and every typed read give them, before the bounds and `refuseOverflow` and after the length.
  `scan` refuses at the range's start where a scan that read special values would end after one:
  `.nan,` is `~0`. A near miss, `-.nan`, `+.inf` without `allowPlusSign`, `.NaN`, and every
  rational, complex number and hex float are refused as in 1.0.0. A `switch` over `Reason`
  with no `default` must name the two.
- A complex number may be a real part alone, `42` or `-3.14`, which 1.0.0 refused `END` at its
  end (ltr8-io/ltr8-number#83). `parseComplex`, `tryParseComplex` and `isComplex` read it under
  the switches `parse` reads an integer or a decimal under, and no based integer, hex float,
  special value or rational. Its imaginary part is zero, of scale 0. No other refusal moves.
- **A break**: `ComplexForm.imaginaryMagnitude()` is an `Optional<String>`, where 1.0.0 had a
  `String`, empty for a real alone, as `realMagnitude()` is for an imaginary part alone
  (ltr8-io/ltr8-number#83). A caller's source that takes it as a `String` no longer compiles. The
  owner ruled that the break be made now and recorded.
- On the experiment branch, `ComplexFormat` reads a real alone as a `Complex` of a zero imaginary
  part, of scale 0, and writes a zero imaginary part as `+0`, so `42+0i` reads back as the value
  `42` reads as; a real alone within three code points of `maxLength` is therefore not written, by
  the length bound's exception to the write rule. A format refuses a special value it does not read
  as `NAN` or `INFINITY` at 0, on a read and on a write, and `isWritable` is false: a refused
  write of NaN is handed `.nan`, and of an infinity `.inf` or `-.inf`, at 0, where the branch gave
  `CHARACTER` at the point a read of that text stops; a float format with `allowNan` alone refuses
  `.inf` as `INFINITY`, and with `allowInfinity` alone `.nan` as `NAN`. An infinity read from a
  finite text, which a format that allows none refuses to write, is refused `INFINITY` at 0 where it
  was `CHARACTER`.
- A NaN under a bound is refused as a NaN, and is compared with no bound (ltr8-io/ltr8-number#85).
  Where any of `min`, `exclusiveMin`, `max`, `exclusiveMax` or `multipleOf` is set, a `double` or
  `float` read of `.nan` with the special values allowed is refused as the syntax `NAN` at the
  number's start, as it is with them off, where 1.0.0 refused it as a constraint, the first bound
  set: `MIN`, `EXCLUSIVE_MIN`, `MAX`, `EXCLUSIVE_MAX` or `MULTIPLE_OF`. This changes a released
  answer; the owner ruled the old one a fault. It is refused after the length and before
  `refuseOverflow` and the bounds, and the bounds on digits do not move it. An infinity is compared
  as before, a NaN with no bound is read as before, and a signed or misspelled NaN is refused as the
  grammar refuses it. On the experiment branch a `FloatFormat` with a bound refuses it the same way
  in every read, check and write: `readBigDecimal` gives `NAN` and not `SPECIAL_VALUE`, a write of
  NaN or of the text `.nan` is refused `NAN` at 0, handed `.nan`, `isWritable` is false, and no
  `bound` refusal is handed a NaN. `refuseSubnormal` and `refuseNegativeZero` are no bounds, and
  refuse no NaN. `SUITE_PIN` moves to the hub's commit that holds the rule.

## 1.0.0 - 2026-12-17

The first release (ltr8-io/ltr8-number#6). It reads a number's text in full, against a grammar the
caller sets, from the `number` of RFC 8259 to wider forms other standards define, and gives its
form as written and its exact value. It needs Java 21, and depends on ltr8-unicode-units 1.0.0
alone, by which it counts a text's code points.

- `NumberGrammar`, made by `NumberGrammar.builder()`, reads a text under five switches, each off
  until given: `allowPlusSign`, `allowLeadingPoint`, `allowSeparators`, `allowRadixPrefixes` and
  `allowSpecialValues`. `NumberGrammar.JSON`, every switch off, reads exactly RFC 8259's `number`.
  `parse`, `tryParse` and `isValid` read a `number` to its `NumberForm`; `parseRational` and
  `parseComplex`, with their `tryParse` and `is` reads, read a `RationalForm` and a `ComplexForm`;
  `isHexFloat` answers whether a text is a hexadecimal float; and `scan(text, begin, end)` answers
  where the number that opens a text ends. Every read takes a whole text or a range of one.
- A text is held to `minLength` and `maxLength`, in code points, before it is read: 128 at most
  unless the builder sets another, and 1,024 at most whatever it sets. `scan` is held to neither.
- `NumberParser`, made by `NumberParser.builder(grammar)`, reads a text to a `long`
  (`parseLong`), a `BigInteger` (`parseBigInteger`), the nearest `double` or `float`
  (`parseDouble`, `parseBinary32`), a hexadecimal float to the nearest `double` or `float`
  (`parseHexFloat`, `parseHexFloat32`), and a `BigDecimal` with its scale as written
  (`parseBigDecimal`). A float is rounded once from the exact value, ties to even, and may be an
  infinity or a zero.
- The parser's options: `allowIntegralDecimals`, which reads `1.0` and `1e3` as integers;
  `refuseOverflow`, which refuses a finite text that rounds to an infinity; and the bounds and the
  step, `min`, `exclusiveMin`, `max`, `exclusiveMax` and `multipleOf`, each judging the exact value
  the text writes.
- `parseBigInteger` holds `maxLength` on its value's digits written out too. `parseBigDecimal`
  holds the power of ten of a value's leading digit to IEEE 754 decimal128's, -6,176 to 6,144,
  subnormals included, and reads a zero whatever its exponent, with a scale of 0 to 6,176.
- A refusal is a `NumberParserException`, a sealed `IllegalArgumentException` of three kinds: a
  `NumberSyntaxException`, with a `reason()`, `CHARACTER`, `END`, `DECIMAL` or `SPECIAL_VALUE`, and
  an `index()`; a `NumberConstraintException`, with the `constraint()` broken and the `bound()` of
  a length, or -1; and a `NumberLimitException`, with the `limit()`, `EXPONENT` or `RANGE`, its
  `bound()` and an `index()`, or -1. A message holds nothing of the text. Refusals are not meant to
  be serialized, and no serialized form is kept between versions.
- A parser's builder binds a `NumberRefusal` for each type a read answers: `longRefusal`,
  `doubleRefusal`, `floatRefusal`, `bigIntegerRefusal` and `bigDecimalRefusal`, each
  `NumberRefusal.throwing()` until given. `NumberRefusal.of(syntax, constraint, limit)` makes one
  of three functions, each required.
- `NumberForms` reads a form to its exact value: `toBigInteger` of an integer form, and
  `toBigDecimal` of a float form, which refuses an exponent past decimal128's as
  `parseBigDecimal` does, and a form of more than 1,024 digits, which no grammar's text holds, with
  `ArithmeticException`. `floatToken` writes a `double` or a `float` as a token the grammar reads.
- `Rational` and `Complex` are an exact fraction and an exact complex number.
