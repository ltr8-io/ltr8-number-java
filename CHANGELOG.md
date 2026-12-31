# Changelog

What each version of `ltr8-number` changed. Its `MAJOR.MINOR` is the project's, the same in every
port; its patch is this port's own.

## 1.1.0 - YYYY-MM-DD

- **A break**: `NumberConstraintException.Constraint` has a new value, `MAX_INTEGER_DIGITS`, `DecimalWriter`'s
  refusal, whose `bound()` is its figure. A caller's `switch` over `Constraint` with no `default`
  no longer compiles until it names the value; no read gives it.
- **A break**: a special value the grammar does not read is refused for what it is, with two new reasons of
  `NumberSyntaxException.Reason`, `NAN` and `INFINITY`, after 1.0.0's (ltr8-io/ltr8-number#82).
  Where `allowSpecialValues` is off, a text that the grammar with it on would read whole as `.nan`
  is refused `NAN`, and one it would read as `.inf` or `.infinity`, signed or not, `INFINITY`, at
  the number's first character, its sign where it has one. So `.nan` is `NAN` at 0, and `-.inf` is
  `INFINITY` at 0 where 1.0.0 gave `CHARACTER` at 1, or at 2 under `allowLeadingPoint`. `parse`
  gives them after the length. `scan` refuses at the range's start where a scan that read special
  values would end after one: `.nan,` is `~0`. A near miss, `-.nan`, `+.inf` without
  `allowPlusSign`, and `.NaN` are refused as in 1.0.0. A rational, a complex number and a hex float
  name a special value too, below. A `switch` over `Reason` with no `default` must name the two.
- **A break**: a rational, a complex number and a hex float name a special value whole, as `number`
  does, where 1.0.0 and the formats' first form refused it `CHARACTER` at their production's stop
  (ltr8-io/ltr8-number#90). A text that `number` would read whole as a special value with
  `allowSpecialValues` on, every other option as it is, is refused `NAN` or `INFINITY` at its first
  character where the switch is off, and `SPECIAL_VALUE` there where it is on. So `.nan` is `NAN` at
  0 to `parseComplex`, `-.inf` is `INFINITY` at 0 to `parseRational`, where it was `CHARACTER` at 1,
  and `.inf` is `SPECIAL_VALUE` at 0 to a parser's hex float under `allowSpecialValues`. It holds
  for `NumberGrammar.parseRational` and `parseComplex`, and for every read, check and write of a
  text of `RationalFormat` and `ComplexFormat`, which have no switch for the special values and
  answer as with it off. A special value as a part, `.inf+1i`, `1+.nani` or `.inf/2`, a near miss,
  and every other text are refused as before, and `scan`, `IntegerFormat`, `DecimalFormat` and
  `FloatFormat` answer as before: a float format reads `.inf` by its `number` under
  `allowHexFloats` too, and refuses it `INFINITY` at 0 without `allowInfinity`.
- **A break**: `ComplexForm.imaginaryMagnitude()` is an `Optional<String>`, where 1.0.0 had a
  `String`, empty for a real alone, as `realMagnitude()` is for an imaginary part alone
  (ltr8-io/ltr8-number#83). A caller's source that takes it as a `String` no longer compiles. The
  owner ruled that the break be made now and recorded.
- **A break**: `NumberForms.floatToken` writes the positive infinity as `.inf`, where 1.0.0 wrote
  `+.inf`, as `FloatFormat` writes it (ltr8-io/ltr8-number#95). It holds for every `Number` that
  is, or narrows by `doubleValue()` to, the positive infinity: a `Float` or a `Double` infinity, and
  a `BigDecimal` or a `BigInteger` past the largest `double`, among others. A grammar with `allowSpecialValues` alone reads
  `.inf` back, where `+.inf` needed `allowPlusSign` too. NaN is still `.nan` and the negative
  infinity `-.inf`. A caller who compares the helper's text with `+.inf` compares with `.inf`. A
  read of `+.inf` is unchanged.
- Gained: `allowRadixPrefixes` on `FloatFormat`, `DecimalFormat`, `RationalFormat` and `ComplexFormat`, off
  until given, as `IntegerFormat` has it. A float and a decimal format read a based integer, `0x`,
  `0o` or `0b` and its digits, to its value: `0x10` is 16, a decimal of scale 0, and a float rounded
  once to its width, an infinity where the format reads one and `REFUSE_OVERFLOW` where it does not.
  `0x1e5` is 485, and no bound on digits holds a based integer. No write of a value writes a prefix.
  A float format refuses at `build()` the switch given with `allowHexFloats`. A rational and a
  complex format read no text by it that they would not read without it: a based integer is no term
  of a `rational` and no part of a `complex`. With it unset, every answer is the one before.
- Gained: two switches of the grammar, each off until given (ltr8-io/ltr8-number#71). `allowLeadingZeros`
  reads a decimal integer part, a rational's numerator and denominator, and a complex number's
  magnitudes with zeros before their first digit, in decimal: `042` is 42, `-007.50` is -7.50 with
  a scale of 2, and `1/02` is 1/2. A denominator is still no zero, and a radix prefix is `0x`,
  `0o` or `0b` alone at the number's start, so `00x1F` is refused at the `x`. `refuseExponent`
  refuses a decimal's exponent, so that a scan of `1e5` ends at the `e` and every other read
  refuses it there; a hex float's `p` exponent is read as before. A text either refuses is a
  `NumberSyntaxException`, `CHARACTER` or `END`, at the index the grammar stops at. With both
  unset, every answer is the one 1.0.0 gives.
- Gained: three bounds on digits of the grammar, each unset until given, 1 to 1,024
  (ltr8-io/ltr8-number#72). `maxIntegerDigits` holds a number's digits before its point,
  `maxDecimalIntegerDigits` those of a decimal, a number with a point or an exponent, in its place,
  and `maxFractionDigits` those after the point. Every digit as written is counted, and no
  separator, sign, prefix or exponent's digit. A text past a bound is a `NumberSyntaxException`,
  `CHARACTER`, at the first character past it, in `scan` too, which does not end before it. They
  hold `number` and every typed read, and no rational, complex number, hex float, based integer or
  special value. With every bound unset, every answer is the one 1.0.0 gives.
- Gained: `DecimalWriter`, made by `DecimalWriter.builder()`, writes a `BigDecimal` as plain text, rounded
  to `maxFractionDigits` places by a `DecimalRounding`, `HALF_EVEN` or `HALF_AWAY_FROM_ZERO`, with
  at least `minFractionDigits`, and refuses a value of more than `maxIntegerDigits` before its point
  once rounded (ltr8-io/ltr8-number#72). RFC 9651's Decimal is written with 3, 1 and 12.
- Gained: a complex number may be a real part alone, `42` or `-3.14`, which 1.0.0 refused `END` at its end
  (ltr8-io/ltr8-number#83). `parseComplex`, `tryParseComplex` and `isComplex` read it under the
  switches `parse` reads an integer or a decimal under, and no based integer, hex float, special
  value or rational. Its imaginary part is zero, of scale 0. No other refusal moves.

The lines below are the formats that take the parser's place (ltr8-io/ltr8-io-standards#99), against 1.0.0: what a
caller of 1.0.0 gains, loses and must change.

- Lost: `NumberParser`, `NumberParser.Builder` and `NumberRefusal`, with its `SyntaxFunction`, `ConstraintFunction`
  and `LimitFunction`, are no longer public, and a caller of them no longer compiles. Each read has a format's in its
  place: `parseLong` and `parseBigInteger` are `IntegerFormat`'s `readLong` and `readBigInteger`; `parseBigDecimal`
  is `DecimalFormat.readBigDecimal`; `parseDouble` is `FloatFormat.readDouble`, and `parseBinary32` `readFloat` of a
  `BINARY32` format; `parseHexFloat` and `parseHexFloat32` are the same two reads with `allowHexFloats`, which then
  read a decimal and a hex float alike. A parser's grammar is a format's own switches, on its builder, and no format
  takes a `NumberGrammar`.
- Lost: a refusal that answers a value in place of a refused read. A `NumberRefusal<T>` answered a `T`; a format's
  `ReadRefusal` answers the exception to throw. A caller that took a default value reads by `tryRead` and supplies it.
- Must change: a bound is given in the format's own type, a `long` or a `BigInteger`, a `BigDecimal`, a `double` or a
  `BigDecimal`, or a `Rational`, where the parser took a `BigDecimal` for every read. A `FloatFormat` judges a value
  of its width against each bound rounded once to that width, where the parser judged the text's exact value; so under
  `BINARY32` the text `0.1` is within a `max` of `0.1`. A `double` bound that is NaN or an infinity is refused at
  `build()`. Every option is judged at `build()` and not when given, so a bound given again before it is judged as the
  second alone, and `max(Double.NaN).max(2)` builds; no order among the refusals at `build()` is promised, and it does
  not follow the order in which the setters were called.
- Must change: `NumberConstraintException.bound()` answers a `long`, where it answered an `int`. A caller that stores
  it in an `int` no longer compiles until it casts.
- Must change: a NaN under a bound is refused as a NaN, and is compared with no bound (ltr8-io/ltr8-number#85). Where
  a `FloatFormat` has any of `min`, `exclusiveMin`, `max` or `exclusiveMax`, a read of `.nan` its options admit is
  refused as the syntax `NAN` at the number's start, where 1.0.0's `parseDouble` and `parseBinary32` refused it as a
  constraint, the first bound set: `MIN`, `EXCLUSIVE_MIN`, `MAX`, `EXCLUSIVE_MAX` or `MULTIPLE_OF`. The owner ruled
  the old answer a fault. Every read, check and write of the format refuses it so: `readBigDecimal` gives `NAN` and
  not `SPECIAL_VALUE`, a write of NaN or of the text `.nan` is refused `NAN` at 0 and handed `.nan`, `isWritable` is
  false, and no `bound` refusal is handed a NaN. It is refused after the length and before `refuseOverflow` and the
  bounds, and the bounds on digits do not move it. An infinity is compared as before, a NaN with no bound is read
  under `allowNan`, a signed or misspelled NaN is refused as the grammar refuses it, and `refuseSubnormal` and
  `refuseNegativeZero` are no bounds.
- Must change: `IntegerFormat.ReadRefusal` and `IntegerFormat.WriteRefusal` each have a new method, `size`, with no
  default, handed the text, the format and the `IntegerSize`. A caller's own refusal no longer compiles until it
  implements it.
- Must change: a caller that binds `IntegerFormat`'s reads and writes by their parameters and answer alone now meets
  two of each shape for a `long` and an `int`, `readLong` and `readUnsignedLong`, `write(StringBuilder, long)` and
  `writeUnsigned(StringBuilder, long)`, and tells them apart by the name.
- **A break**: a float format that reads no infinity refuses a finite text that rounds to one
  (ltr8-io/ltr8-number#89). Without `allowInfinity`, `1e999`, `-1e999` and, under `BINARY32`, `1e39`
  are refused as the constraint `REFUSE_OVERFLOW`, whatever `refuseOverflow` is, where 1.0.0's
  `parseDouble` and `parseBinary32` and the formats' first form read them as an infinity. So is a
  hex float under `allowHexFloats`, `0x1p1024`, where 1.0.0's `parseHexFloat` and `parseHexFloat32`
  read it as an infinity. With `allowInfinity` the text is the infinity of its sign, and
  `refuseOverflow` refuses it as before. The overflow is judged after the form and before the
  bounds, so `1e999` under a `max` of 10 is `REFUSE_OVERFLOW` without `allowInfinity`, where it was
  `MAX`. Every read, check and write of a text follows: `readFloat` and `readDouble` refuse it,
  `readBigDecimal` gives `REFUSE_OVERFLOW` where it gave `SPECIAL_VALUE`, `isValid` and `isWritable`
  are false, the try reads are empty, and `readString` and `write(StringBuilder, String)` refuse it.
  A format that reads no infinity no longer reads one, so the write rule's exception of an infinity
  read from a finite text is closed. A caller that read an infinity from such a text sets
  `allowInfinity`.
- Must change: a caller's `FloatFormat.ReadRefusal.constraint` that switches over the options it set
  needs an arm for `REFUSE_OVERFLOW` even where `refuseOverflow` is off, since a format that reads no
  infinity refuses an overflow so by default (ltr8-io/ltr8-number#89). The exception's message for it
  is now "the value rounds to an infinity, which the read does not answer", where it named
  `refuseOverflow`; a message is no part of what the library promises.
- Must change: each format's `ReadRefusal.limit` is handed the index the library's
  `NumberLimitException` names, as a last parameter, `int index`: `IntegerFormat`'s, `DecimalFormat`'s,
  `FloatFormat`'s and `ComplexFormat`'s. It is the number's first character, its sign where it has
  one, for `RANGE` and `WIDTH`, whose fault is of the whole value, and -1 for `EXPONENT`, for which
  the hub's cases state none. A caller's own refusal no longer compiles until it takes the index. The
  exception's `index()` answers as before, and no write's `limit` changes.
- Must change: `IntegerFormat.build()` builds bounds that leave a fraction and no integer, `exclusiveMin(254)` with
  `exclusiveMax(255)`, with a size or without one, as 1.0.0's `NumberParser` did and the hub's rule has it; every read
  and write of the format then refuses by the bounds. The formats' first form on `main` threw an
  `IllegalArgumentException` for them, "the bounds leave no integer between them"; a caller that counted on that
  refusal now gets a format.
- Must change: a refused write's `length` is handed the count of code points of the text the write would have
  written, exactly, where a value is too long for its text to be made: a `BigInteger` to `IntegerFormat`, a
  numerator and denominator to `RationalFormat`, a `BigDecimal` to `DecimalFormat`, and two parts to `ComplexFormat`.
  The formats' first form on `main` handed the fewest the text could have, from the value's bits or its precision, so
  that under the default `maxLength` `IntegerFormat` handed 10^155 a count of 155 where its text is 156 code points,
  and `DecimalFormat` handed a decimal of 129 digits and a scale of 1, whose text is 130 code points, its 129 digits.
- Must change: `IntegerFormat`'s `readBigInteger` with `allowIntegralDecimals`, and the reads and the write of a text
  that judge as it does, hand a caller's `length` a count of -1, none, where the text is within `maxLength` and its
  integer written out is past it: `1e128` under the default. A text past the bound is handed its code points, as
  before. The formats' first form on `main` handed the text's code points there too, a count within the bound it
  broke. The library's own exception holds no count, and is unchanged.
- **A break**: `build()` refuses a `min` set with an `exclusiveMin`, and a `max` with an `exclusiveMax`, with an
  `IllegalArgumentException`, in `IntegerFormat`, `DecimalFormat`, `FloatFormat` and `RationalFormat`, as 1.0.0's
  `NumberParser` did and the hub's suite has it (ltr8-io/ltr8-number#94). The formats' first form on `main` judged
  both. A caller that set both sets one bound for each side, the one that binds: of a `min` of -50 and an
  `exclusiveMin` of -20, the `exclusiveMin`.
- Must change: `FloatFormat.build()` refuses a `BigDecimal` bound of more than 1,024 digits, or of an exponent, its
  `scale()` negated, outside -8,192 to 8,192, as 1.0.0's `NumberParser` did and the hub's suite has it
  (ltr8-io/ltr8-number#94). It is judged on the decimal given, before it is rounded, so `0e8193` and `-1.0e-8192` are
  refused, though each would round to a zero; the formats' first form on `main` built them. A `double` bound is within
  it always.
- **A break**: a value function may not answer null: every read through it, `readValue` and
  `tryReadValue` alike, throws a `NullPointerException` whose message is
  `the value function answered null` (ltr8-io/ltr8-io-standards#118). It holds for `RationalFormat`
  and `ComplexFormat`, whose `readValue` answered the null and `tryReadValue` an empty `Optional`,
  so an empty `tryReadValue` now always means a refusal. A caller whose `RationalValue` or
  `ComplexValue` answered null for a value answers a value of its own for it.
- Must change: `DecimalFormat.WriteRefusal.limit` and `ComplexFormat.WriteRefusal.limit` are handed
  the index, as a last parameter, `int index`, as the read's `limit` of each format is
  (ltr8-io/ltr8-io-standards#118). It is -1: a write reaches the limit by `EXPONENT` alone, which
  names no place. A caller's own `WriteRefusal` of a decimal or a complex format no longer compiles
  until it takes the parameter. The library's own write refusal answers as before.
- **A break**: the constraints `REFUSE_SUBNORMAL` and `REFUSE_NEGATIVE_ZERO`, after `MAX_INTEGER_DIGITS`, and the limit
  `NumberLimitException.Limit.WIDTH`, after `RANGE`, each given by a float format alone. No ordinal of 1.0.0 moves. A
  caller's `switch` over `Constraint` or `Limit` with no `default` no longer compiles until it names them.
- **A break**: `NumberConstraintException.Constraint.SIZE`, after `REFUSE_NEGATIVE_ZERO`, whose `bound()` is the bits, and
  `NumberConstraintException.signed()`, the size's signedness, false for every other constraint. No ordinal moves. A
  caller's `switch` over `Constraint` with no `default` no longer compiles until it names `SIZE`.
- Gained: five formats, `IntegerFormat`, `DecimalFormat`, `FloatFormat`, `RationalFormat` and `ComplexFormat`, each
  immutable, made by its own `builder()`, with `STANDARD`, the format of no option set, and accessors of every option
  it was built of. A read is `read` and the type's name, of a whole text or a range `from, to`, and a write is
  `write(StringBuilder, value)`: `IntegerFormat` a `byte`, a `short`, an `int`, a `long` and a `BigInteger`;
  `DecimalFormat` a `BigDecimal`, its scale as written; `FloatFormat` a `float`, a `double` and the exact
  `BigDecimal` of a value of its width, `FloatFormat.Width.BINARY64` until given or `BINARY32`; `RationalFormat` a
  `Rational`; and `ComplexFormat` a `Complex`, whose parts are `ComplexFormat.Component.DECIMAL` until given or
  `INTEGER`. A write appends a text the same format's read reads back to the same value, and refuses where that read
  would refuse the text, with the same kind and figure.
- Gained: on every format, `readString` and `write(StringBuilder, String)`, which judge a text by every option and
  answer or append it as given; `isValid`; a `tryRead` read of each type, which answers an `Optional`, an
  `OptionalInt`, an `OptionalLong` or an `OptionalDouble`; and `isWritable` of each type written, by parts and of a
  `CharSequence`. None of these makes an exception or calls a refusal.
- Gained: each format's own `ReadRefusal` and `WriteRefusal`, nested in it and given to its builder, which answer the
  exception a refused read or write throws. A read's refusal is handed the caller's sequence, the range and the
  format; a write's is handed text and never the value. A bound broken is handed in the format's type, the step for
  `MULTIPLE_OF`. A format given none throws the library's exceptions.
- Gained: `RationalValue` and `ComplexValue`, given to `readValue` and `tryReadValue` of `RationalFormat` and
  `ComplexFormat`, which make a caller's own type of the parts read; `write` by parts writes one back.
- Gained: `NumberTextException`, an `IllegalArgumentException` of `NumberTextException.Reason.WIDTH`, which a float
  format's write throws by default for a value no value of its width holds. It is no `NumberParserException`.
- Gained: a format refuses a special value it does not read for what it is, `NAN` or `INFINITY` at the number's start,
  on a read and on a write, and `isWritable` is false: a refused write of NaN is handed `.nan`, and of an infinity
  `.inf` or `-.inf`, at 0. A float format with `allowNan` alone refuses `.inf` as `INFINITY`, and with `allowInfinity`
  alone `.nan` as `NAN`. `FloatFormat.readBigDecimal` refuses a NaN or an infinity the format reads, and a finite text
  read as an infinity of the width, `1e999` under `allowInfinity` where `refuseOverflow` is off, as the syntax
  `SPECIAL_VALUE` at the number's start.
- Gained: `ComplexFormat` reads a real part alone as a `Complex` of a zero imaginary part, of scale 0, and writes a
  zero imaginary part as `+0`, so `42+0i` reads back as the value `42` reads as. A real part alone within three code
  points of `maxLength` is therefore not written, by the length bound's exception to the write rule.
- Gained: the size of an integer (ltr8-io/ltr8-number#84). `IntegerFormat.Builder.size` takes an `IntegerSize`, a record
  of `bits` and `signed`, made by its canonical constructor, `new IntegerSize(bits, signed)`, or by
  `IntegerSize.signed(bits)` or `IntegerSize.unsigned(bits)`, unset until given, and `IntegerFormat.size()` answers it
  as given. A signed size of N bits holds -2^(N-1) to 2^(N-1) - 1 and an unsigned one 0 to 2^N - 1, and the size judges
  the value read, so `0xff` is 255. A value outside it is refused as the constraint `SIZE` by every read, try read,
  check and write of every type, after the length, the form, the bounds on digits and `DECIMAL`, and before the type's
  range, the bounds and the step. `build()` refuses a size of fewer than 1 or more than 3,401 bits, a bound outside the
  size, and bounds and a step that leave no value, or no multiple of the step, inside it; the step itself is held to no
  size. With no size, every answer is as before.
- Gained: `IntegerFormat.readUnsignedLong` and `readUnsignedInt`, each of a whole text and of a range, with
  `tryReadUnsignedLong` and `tryReadUnsignedInt`, which read 0 to 2^64 - 1 and 0 to 2^32 - 1 and answer the value's
  bits in a `long` and an `int`; and `writeUnsigned(StringBuilder, long)` and `writeUnsigned(StringBuilder, int)`, with
  `isWritableUnsigned` of each, which write such bits as the unsigned value. A value past the unsigned range is the
  limit `RANGE`: of the figure 0 below it, and above it -1 for a `long`, the bits of 2^64 - 1, and 4294967295 for an
  `int`. A size never reinterprets the bits of a signed read or write: it judges the signed value, so under an
  unsigned size of 64 bits `write(sink, -1L)` is refused `SIZE` and never writes `18446744073709551615`.
- Gained: `NumberConstraintException.count()`, the code points of the text a length refused, `MIN_LENGTH` or
  `MAX_LENGTH`, beside its `bound()`: of the text read, or of the text a write would have written, whether or not it
  was made. It is -1, none, of every other constraint, and of a `MAX_LENGTH` of a text within the bound whose integer,
  written out, has more digits than it, as a caller's `length` is handed. A read or a write refused for its length now
  counts the text once it is refused, a pass that allocates nothing. The message is unchanged, and states no count.
- Gained: `IntegerFormat.Builder` takes the grammar's other switches and bounds, each off or unset until given, with
  its accessor on the format: `allowLeadingPoint`, `allowSpecialValues`, `refuseExponent`, `maxDecimalIntegerDigits`
  and `maxFractionDigits`, as the hub's `int64`, `uint64` and `integer` take them. Each changes what the grammar
  reads, and refuses as syntax with a reason and an index: with `allowSpecialValues` a special value is
  `SPECIAL_VALUE` at the number's first character, where without it it is `NAN` or `INFINITY`; with
  `allowLeadingPoint` `.5` is `DECIMAL` at 0, and `.5e1` is 5 with `allowIntegralDecimals`; `refuseExponent` refuses
  `1e3` `CHARACTER` at 1. The two bounds hold a decimal's digits with or without `allowIntegralDecimals`, judged
  before the decimal is refused as `DECIMAL`: a point or an exponent's letter after more digits than
  `maxDecimalIntegerDigits` is the character refused, so that under 2 `123.5` and `123e5` are each `CHARACTER` at 3,
  and under a `maxFractionDigits` of 3 `1.2345` is `CHARACTER` at 5, the first digit past it. None changes a write.
- Gained: `maxLengthCeiling()`, a `long`, on `IntegerFormat`, `DecimalFormat`, `FloatFormat`,
  `RationalFormat` and `ComplexFormat`: the greatest `maxLength` the format's builder takes, 1,024,
  the figure the builder's own check is held to (ltr8-io/ltr8-io-standards#118). A `MAX_LENGTH`
  refusal whose `bound()` is the format's `maxLengthCeiling()` cannot be moved by raising the
  option. Nothing else changes.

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
