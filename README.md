# ltr8-number

ltr8-number is a Java library that reads a number's text in full, against a grammar the caller sets, and gives the
number's form as written and its exact value. The grammar's plainest setting reads exactly the `number` of
[RFC 8259](https://www.rfc-editor.org/rfc/rfc8259), JSON's, to 128 code points unless
[the caller sets another bound](#the-bound-on-a-texts-length). Its wider settings read forms other standards define: the
hexadecimal floating constant of C99, ISO/IEC 9899:1999 ([WG14](https://www.open-std.org/jtc1/sc22/wg14/www/standards)),
which [IEEE 754-2019](https://standards.ieee.org/ieee/754/6210/) names for a hexadecimal significand, and the special
values `.nan` and `.inf` of the core schema of [YAML 1.2.2](https://yaml.org/spec/1.2.2/).

`NumberGrammar` recognizes a text and decomposes it into the grammar's own components, as written (`NumberForm`,
`RationalForm`, `ComplexForm`); `NumberForms` reads a form to its exact `BigInteger` or `BigDecimal`. The formats,
`IntegerFormat`, `DecimalFormat`, `FloatFormat`, `RationalFormat` and `ComplexFormat`, read a text straight to a host
type, building no form, refuse what the type does not hold, judge the value against bounds and a step, and write the
value back as text. `Rational` and `Complex` are an exact fraction and an exact complex number. `DecimalWriter` writes
an exact decimal as plain text to a number of places.

The library keeps two things apart: a form preserves the text as written, digits, separators, radix and sign each as
they stand, and the value read from a form is the number's, so equal values read equal (`255` and `0xFF`, `.5` and
`0.5`, `1_000` and `1000`).

It is the Java port of the ltr8-number project, one library in several languages, whose hub is
[ltr8-io/ltr8-number](https://github.com/ltr8-io/ltr8-number). The documentation of the ltr8 libraries is published at
https://ltr8.io.

## Requirements

- Java 21 or later: the jar is compiled with `--release 21`.
- One dependency, [ltr8-unicode-units](https://github.com/ltr8-io/ltr8-unicode-units) 1.0.0
  (`io.ltr8:ltr8-unicode-units`, module `io.ltr8.unicode.units`), which counts a text's code points, and none
  outside the ltr8 libraries.

The module is `io.ltr8.number`, exporting the package `io.ltr8.number`.
The coordinates are `io.ltr8:ltr8-number:1.0.0`, on Maven Central:

```kotlin
implementation("io.ltr8:ltr8-number:1.0.0")
```

```xml
<dependency>
    <groupId>io.ltr8</groupId>
    <artifactId>ltr8-number</artifactId>
    <version>1.0.0</version>
</dependency>
```

## What it implements

- **`NumberGrammar.JSON`**, every switch off: `parse` reads exactly RFC 8259 §6's `number`, in a
  text of 128 code points or fewer. The bound is this library's and not the RFC's, and
  `NumberGrammar.builder()` builds the same grammar with another.
- **The hex float** (`isHexFloat`, and the reads of a `FloatFormat` given `allowHexFloats`) is C99's hexadecimal
  floating constant (ISO/IEC 9899:1999 §6.4.4.2), the form IEEE 754-2019 §5.12.3 names for a hexadecimal significand. It
  differs from C99's in that the prefix is lowercase `0x` only, a point is followed by a digit (`0x1.p0` is refused),
  there is no suffix (`f`, `l`), and it may open with a sign.
- **The special values** `.nan`, `.inf` and `.infinity` follow YAML 1.2.2's core schema (§10.3.2), except that they
  are lowercase only and `.infinity` is also read. As there, `.nan` is never signed. A grammar that does not read
  them refuses one for what it is, `NAN` or `INFINITY`, and not as a character out of place.
- **Everything else is a switch**, stated below: a leading `+`, a leading point, `_` separators, radix prefixes, the
  special values and leading zeros, each of which admits what RFC 8259 refuses, and `refuseExponent`, which refuses
  the exponent RFC 8259 admits. The rational and complex forms are this grammar's own, read only through their entry
  points.

## The grammar

```java
NumberGrammar grammar = NumberGrammar.builder()   // every switch off until given
        .allowPlusSign(true)
        .allowLeadingPoint(true)
        .allowSeparators(true)
        .allowRadixPrefixes(true)
        .allowSpecialValues(true)
        .allowLeadingZeros(true)
        .maxLength(1_000)                     // 128 until given, and 1,024 at most
        .build();                                 // immutable, and safe to share between threads
```

In ABNF ([RFC 5234](https://www.rfc-editor.org/rfc/rfc5234)), except that a quoted string matches its exact characters
rather than either case: the radix prefixes and the special values are lowercase only, and `e`/`E` and `p`/`P` are
each written out. A rule marked with a switch is absent where the switch is off. `number` is what `parse` reads,
and its four alternatives are pairwise disjoint; `rational`, `hex-float` and `complex` are each read only through
their own entry points: `parseRational`, `parseComplex`, and `isHexFloat` with the reads of a `FloatFormat` given
`allowHexFloats`. A `complex` may be a real part alone, so every integer and decimal that `parse` reads, with no bound
on digits, `parseComplex` reads too, as a complex number of no imaginary part.

```
number          = special-value / based-integer / float / integer
lead-sign       = "+" / "-"                         ; "+" only with allowPlusSign
sign            = "+" / "-"
sep             = "_"                               ; only with allowSeparators
digits          = DIGIT *( [sep] DIGIT )
decimal-natural = "0" / ( nonzero-digit *( [sep] DIGIT ) ) ; no leading zeros
                / digits                            ; only with allowLeadingZeros
nonzero-digit   = %x31-39
integer         = [lead-sign] decimal-natural
based-integer   = [lead-sign] ( "0x" hex-digits / "0o" octal-digits / "0b" binary-digits )
                                                    ; only with allowRadixPrefixes
hex-digits      = HEXDIG *( [sep] HEXDIG )
octal-digits    = ODIGIT *( [sep] ODIGIT )
binary-digits   = BDIGIT *( [sep] BDIGIT )
float           = [lead-sign] decimal-float
decimal-float   = decimal-natural "." digits [ exponent ]
                / "." digits [ exponent ]           ; only with allowLeadingPoint
                / decimal-natural exponent
exponent        = ( "e" / "E" ) [sign] digits       ; never with refuseExponent
special-value   = [lead-sign] infinity / ".nan"     ; only with allowSpecialValues, and
                                                    ; refused NAN or INFINITY without it
infinity        = ".inf" / ".infinity"

rational        = [lead-sign] decimal-natural "/" denominator
denominator     = nonzero-digit *( [sep] DIGIT )
                / *( "0" [sep] ) nonzero-digit *( [sep] DIGIT )
                                                    ; only with allowLeadingZeros
hex-float       = [lead-sign] "0x" hex-digits [ "." hex-digits ] hex-exponent
                / [lead-sign] "0x" "." hex-digits hex-exponent
hex-exponent    = ( "p" / "P" ) [sign] digits
complex         = [lead-sign] magnitude sign magnitude imag-unit
                / [lead-sign] magnitude imag-unit
                / [lead-sign] magnitude             ; a real alone
magnitude       = decimal-natural [ "." digits ] [ exponent ]
                / "." digits [ exponent ]           ; only with allowLeadingPoint
imag-unit       = "i" / "j"

DIGIT           = %x30-39
ODIGIT          = %x30-37
BDIGIT          = "0" / "1"
HEXDIG          = DIGIT / %x41-46 / %x61-66
```

What each switch governs, by entry point:

| Switch | `parse` | `isHexFloat` | `parseRational` | `parseComplex` |
|---|---|---|---|---|
| `allowPlusSign` | `+` opening the number, an infinity's included | `+` opening it | `+` opening it | `+` opening it |
| `allowLeadingPoint` | `.5` | nothing: `0x.8p1` is the form's own | nothing | `.5` as either magnitude |
| `allowSeparators` | every digit run | every digit run | both digit runs | every digit run |
| `allowRadixPrefixes` | `0x`, `0o`, `0b` integers | nothing: `0x` is the form's own | nothing | nothing |
| `allowSpecialValues` | `.nan`, `.inf`, `.infinity` | nothing | nothing | nothing |
| `allowLeadingZeros` | `042`, `00`, `-007.50` | nothing: its digits take zeros anyway | `007/5`, `1/02` | `01+02i` |
| `refuseExponent` | refuses `1e5`, `1.5E-3` | nothing: `p` is no decimal's exponent | nothing | refuses `1e5i` |

An exponent's sign and the sign between a complex number's parts are never governed: RFC 8259 has the first, and the
second is the operator the form requires. Only `JSON` is named here, a published standard's; a consumer wanting
another grammar, every switch on included, builds it as above. An `allow` switch only adds texts, and
`refuseExponent` only takes them away: a text two grammars both read is read to one form.

**Leading zeros** are read in decimal, never as octal: `042` is 42 to every read, `00` and `-00` are zero, and
`-007.50` is the `BigDecimal` -7.50, of scale 2, as `-7.50` is. A float is rounded from the same exact value, so a
zero before it changes no bit. A form keeps the zeros as written (`IntegerForm` of `042` has the digits `"042"`), and
a value does not: the `long` read from `042` is 42, and what the JDK writes back for it is `42`, as for a `BigInteger`
or a `BigDecimal` read from it; no write of this library puts the zeros back. A separator may stand among them, `0_0`
and `0_42`, with `allowSeparators`. A radix prefix is `0x`, `0o` or `0b` alone at the number's start, so with
`allowRadixPrefixes` `00x1F` is refused `CHARACTER` at 2, where the integer `00` ends. A rational's denominator takes
leading zeros and is still no zero: `1/00`, `1/0` and `1/00x` are each refused `CHARACTER` at 2, the denominator's
first zero, as without the switch. The bound on a text's length counts every zero, and the digits `readBigInteger`
holds to `maxLength` are its value's, which have none.

**With `refuseExponent`** the grammar reads no `e` or `E`: `scan` ends before it, and every other read refuses it,
`CHARACTER` at the `e`, so `1e5` is refused at 1 and `1.5e` at 3. A hex float's `p` exponent, without which no hex
float is written, is read as before.

### The bounds on digits

Three options of the builder bound the digits of a run of `number`, each unset until given, and 1 to 1,024:

| Option | Holds | RFC 9651 |
|---|---|---|
| `maxIntegerDigits` | the digits of a number with no point and no exponent, and of a decimal's integer part where `maxDecimalIntegerDigits` is unset | 15 |
| `maxDecimalIntegerDigits` | the integer part of a decimal, a number with a point or an exponent; no greater than `maxIntegerDigits` where both are given | 12 |
| `maxFractionDigits` | the digits after a decimal's point, `.5`'s with `allowLeadingPoint` | 3 |

Every digit as written is counted, leading and trailing zeros among them: `0000000000000001` has 16 and `1.230` has
three after its point. No separator, sign, radix prefix or digit of an exponent is counted. A bound changes no
production: a text past one is refused as syntax, `CHARACTER` at the first character the bound does not let the number
go on with, and no new reason. Under a `maxIntegerDigits` of 3, `1234` is refused at 3; with `allowSeparators`,
`123_4` at the separator, 3, and `1_234` at 4. Under a `maxDecimalIntegerDigits` of 2, the point of `123.5` and the
`e` of `123e5` are each refused, at 3, and `1234` is read.

The bounds hold `parse`, `tryParse`, `isValid`, `scan` and every read of a format of `number`. They hold no rational,
complex number, hex float, radix-prefixed integer or special value: `0x1234` is read under a `maxIntegerDigits` of 3.
A typed read judges them after the bound on the text's length and before the reads' own refusals, its constraints and
its limits.

A bound refuses in `scan` as well, and does not end the number early. A scan never ends between two digits a bound
parts, at a separator after the last digit a bound admits, or before a point or an exponent's `e` a decimal's bound
refuses: under a `maxIntegerDigits` of 3, `1234` is refused at 3, and with `allowSeparators` `123_4`, `123_x` and
`123_` each at the separator. A character that ends a number with no bound ends it with one: `123,` ends at 3. With
`refuseExponent` an `e` ends a scan in any case, so under a `maxDecimalIntegerDigits` of 2 a scan of `123e5` ends at 3.

With `allowLeadingZeros`, `refuseExponent` and the bounds 15, 12 and 3, and no other switch, `number` reads exactly an
Integer and a Decimal of [RFC 9651](https://www.rfc-editor.org/rfc/rfc9651) (sections 3.3.1 and 3.3.2, read by
4.2.4): `-`, up to 15 digits, or up to 12, a point and one to three digits.

```java
NumberGrammar rfc9651 = NumberGrammar.builder()
        .allowLeadingZeros(true).refuseExponent(true)
        .maxIntegerDigits(15).maxDecimalIntegerDigits(12).maxFractionDigits(3)
        .build();
rfc9651.scan("1.5;q", 0, 5);                                  // 3
rfc9651.scan("1.1234;q", 0, 8);                               // ~5: refused at the fourth fraction digit
```

## Use

```java
NumberForm form = grammar.parse("0x1F");                       // a NumberParserException if not
Optional<NumberForm> maybe = grammar.tryParse(text);
boolean isOne = grammar.isValid(buffer, begin, end);           // a range of a larger CharSequence
RationalForm half = grammar.parseRational("1/2");              // and tryParseRational, isRational
ComplexForm z = grammar.parseComplex("3+4i");                  // and tryParseComplex, isComplex
ComplexForm r = grammar.parseComplex("42");                    // a real alone: no imaginary part
boolean hex = grammar.isHexFloat("0x1.8p3");
int stop = grammar.scan(buffer, begin, buffer.length());       // where the number opening the range ends
```

Each takes any `CharSequence`, whole or as a range `[begin, end)`, and reads it in place, by index. It must not change
during a call, and nothing retains it after the call returns.

A `ComplexForm` holds each part as written, and each part is an `Optional`: `3+4i` has both, `4i` no real part and
`42` no imaginary part, its `imaginarySign()` and `imaginaryMagnitude()` empty. So `42` and `42+0i` have two forms
and name one complex number. A caller who asks which kind a text is asks `parse` first, and `parseComplex` of a text
`parse` refuses, where no bound on digits is set. The bounds hold no `complex`: under a `maxIntegerDigits` of 3,
`parse` refuses `1234` at 3 and `parseComplex` reads it as a real alone, a number past its bound and not a complex.

`isHexFloat` tells whether a text has the form, whatever its value. The value is a read of a `FloatFormat` given
`allowHexFloats` ([below](#the-formats)), as a hex float has no form of its own.

`scan` is for a tokenizer reading a number out of a larger text. It returns the index after the number, where the
next character, or the end, continues no number; or, where the text stops being a number first, `~index` (a negative
value) at the first character no number continues with. It commits as `parse` does: in `[1.x]` it refuses at `x`
rather than ending at `1`, and in `[1-2]` it ends at `-`. It has no bound on the text's length. A special value the
grammar does not read is refused at the range's start wherever a scan that read it would end after it: `.nan,` and
`.infx` are each `~0`, and so is `-.inf,` under `allowLeadingPoint`. The answer is an index and no reason, so whether
such a refusal is of a special value or of a character, a caller tells by the text there.

## What it refuses

A refusal is one of three kinds, each a subclass of the sealed `NumberParserException`, and told apart by what its
receiver must do:

| Kind | The receiver | Carries |
|---|---|---|
| `NumberSyntaxException` | changes the text: it is no number the read takes | `reason()`, `index()` |
| `NumberConstraintException` | moves an option: the text's length or the value is outside what the options admit | `constraint()`, `bound()`: a length's or a writer's `maxIntegerDigits`'s figure, a `SIZE`'s bits, and -1 for any other constraint; `count()`: a length's count of code points, and -1 for any other constraint; `signed()`: a `SIZE`'s signedness, and false for any other |
| `NumberLimitException` | stores the value another way, or reads it with another read: no option moves it ([below](#the-limits)) | `limit()`, `bound()`, `index()` |

A caller catches the one type and switches over it with no `default`, which the compiler checks covers the three, or
catches the `IllegalArgumentException` it extends:

```java
try {
    long n = IntegerFormat.STANDARD.readLong(text);
} catch (NumberParserException e) {
    switch (e) {
        case NumberSyntaxException s -> reject(s.reason(), s.index());
        case NumberConstraintException c -> reject(c.constraint(), c.bound());
        case NumberLimitException l -> storeAnotherWay(l.limit(), l.bound());
    }
}
```

A new kind, a new subclass of `NumberParserException`, is a change a caller sees: it breaks a switch with no
`default`. Refusals are not meant to be serialized; no serialized form is kept between versions.

A write of a value its form cannot spell is refused apart, with a `NumberTextException`, an `IllegalArgumentException`
and no `NumberParserException`, since it is the value's fault and no text's: its `reason()`, of
`NumberTextException.Reason`, says what the form cannot spell, and it holds nothing of the value. Its one reason is
`WIDTH`, a value no value of a float format's width holds exactly ([the formats](#the-formats)). No read throws it.

A text of more than 128 code points is refused for its length, unless the caller sets another bound:
[below](#the-bound-on-a-texts-length). What follows is of a text within it.

Every entry point but `scan` reads the whole text or range, and a text the grammar does not match in full is no
number, never a prefix. So, under every grammar, `5.`, `1_`, `1__0`, `0X1F`, `+.nan`, `.NaN`, `3e`, `1/0` and `3 4i`
are refused, and `007` and `1/05` under every grammar without `allowLeadingZeros`. `tryParse` returns
`Optional.empty()` and `isValid` `false`; `parse` throws a `NumberSyntaxException` with a reason and an index into the
caller's sequence. Every character before the index is as the grammar requires.

| Reason | What is wrong | Index |
|---|---|---|
| `CHARACTER` | a character no text of the form continues with; a construct whose switch is off is refused here; a rational's denominator of zeros alone | that character; the denominator's first |
| `END` | the text ends before its form is complete: an empty text, `-`, `1.`, `1e+`, `0x` | the end, one past the last character |
| `DECIMAL` | a decimal, with a point or an exponent, read as an integer (below) | the point, or the `e` where there is none |
| `SPECIAL_VALUE` | `.nan` or an infinity read to a target that has none | the number's first character |
| `NAN` | `.nan`, where the grammar does not read it; and `.nan` read by a float format with a bound, which compares no NaN (below), and a write of NaN by it | the number's first character; 0 on a write |
| `INFINITY` | `.inf` or `.infinity`, signed or not, where the grammar does not read it | the number's first character, its sign where it has one |

A minor version may add a reason; a caller that matches every reason keeps a default arm. A new kind of refusal is a
change a caller sees, as above.

`NAN` and `INFINITY` are given exactly where the grammar with `allowSpecialValues` on, every other option as it is,
would read the text whole as a special value: `.nan` is `NAN` at 0, and `-.inf` `INFINITY` at 0, under
`allowLeadingPoint` too. A text that only begins like one or goes on past it (`.nanx`, `.infinit`), one the switch
would refuse too (`-.nan`, and `+.inf` without `allowPlusSign`), and one of another case (`.NaN`) are refused
`CHARACTER` or `END` as before. The length is judged first, and every read of a format gives the two reasons before
its bounds and `refuseOverflow`.

A rational, a complex number and a hex float hold no special value under any switch, and name one whole as `number`
does: `NAN` or `INFINITY` where the switch is off, and `SPECIAL_VALUE` where it is on, at the same index. So `.nan` is
`NAN` at 0 to `parseComplex`, `-.inf` `INFINITY` at 0 to `parseRational`, and `.inf` `SPECIAL_VALUE` at 0 to a
parser's hex float with `allowSpecialValues`. A rational format and a complex format have no switch for the special
values, and answer as with it off. A special value as a part, `.inf+1i`, `1+.nani` or `.inf/2`, is no special value
whole, and is refused at its production's own index, as is a text that only begins like one.

A grammar's entry points refuse with `CHARACTER`, `END`, `NAN` and `INFINITY`; `DECIMAL` and `SPECIAL_VALUE` are of a
typed read, which refuses a value its options exclude with a `NumberConstraintException` instead, and a value past a
limit with a `NumberLimitException` (below). `1e` is refused at its end, not at the `e`: no text that `e` begins is a
number, so the scan commits to the exponent and finds it missing.

**A refusal holds nothing of the text, and is safe to log**: no character of it and no value read from it. A
`NumberSyntaxException`'s message states the reason and the index, counted in the caller's own sequence, as `a
character out of place at index 4`; a `NumberConstraintException`'s the option, and a length's or a size's figure, as
`the value is greater than max`; a `NumberLimitException`'s the limit and its figure. A refusal has no cause. A caller
that wants to show its text quotes it itself, with ltr8-unicode-units' `io.ltr8.unicode.units.Quote`.

### The bound on a text's length

Every read but `scan` has a bound on the length of its text, and it is there whether or not the
caller sets one. It is this library's own and no standard's: RFC 8259 sets none, and lets an
implementation set limits on the range and precision of numbers.

| What is read | Default | At most | What is counted |
|---|---|---|---|
| a number, a rational, a complex or a hex float, by every entry point but `scan` | 128 | 1,024 | code points of the text |
| besides, the integer that `readBigInteger` reads with `allowIntegralDecimals` from a text with an exponent | 128 | 1,024 | decimal digits of the integer written out with no exponent |

The length is the text's code points, or the range's where one is read: signs, points, separators,
prefixes and letters, and both parts of a rational or a complex. A character past ASCII is one, a
surrogate pair one, and a lone surrogate one, so 129 characters past ASCII are refused for their
length and 128 for their form. Nothing is encoded to count them. An unsigned 256-bit integer fits,
at 78 digits, and at 103 code points with a separator every three. A large
`double` written out with no exponent does not, at up to 309 digits, nor does a 2,048-bit integer,
at 617.

**It is told from a malformed text by its type.** The length comes first, so a text past the bound
is refused for its length whether or not it is a number. A code point is one or two UTF-16 units, so
a bound of n reads at most 2n units of a text: one of more than 2n is refused before any is read. The refusal is a
`NumberConstraintException` with no index: its `constraint()` is `MAX_LENGTH`, its `bound()` the `maxLength` it broke,
its `count()` the text's code points, counted once the text is refused, with no allocation, and its message states the
bound, as `the text is longer than maxLength, 128 code points`, or `the integer has more digits than maxLength, 128,
when written out`, whose text is within the bound and whose `count()` is -1, none. A refused write's `count()` is the
code points of the text it would have written, as a caller's `length` is handed it. A text that is
no number is a `NumberSyntaxException`. A format built with a `ReadRefusal` calls its `length` for the one and its
`syntax` for the other.

A read that answers nothing, `tryParse` or `isValid`, answers the same for both. A caller that reads
a token as text where it is no number must tell them apart, or a long number becomes text with
nothing said. `scan` has no bound, builds nothing, and tells whether the token has a number's form:

```java
Optional<NumberForm> form = grammar.tryParse(token);
if (form.isEmpty() && grammar.scan(token, 0, token.length()) == token.length()) {
    // a number longer than the bound, and not text
}
```

**To raise it**, a caller gives the grammar another, or the format, which builds its grammar:

```java
NumberGrammar longer = NumberGrammar.builder().maxLength(1_000).build();       // JSON's number, to 1,000 code points
IntegerFormat wide = IntegerFormat.builder().maxLength(1_000).build();
BigInteger modulus = wide.readBigInteger("1".repeat(617));                     // refused by IntegerFormat.STANDARD
```

A `maxLength` is 1 to 1,024, eight times the default, and there is no way to ask for none: a longer text
is for a parser of the caller's own, and `scan` finds where it ends. Each format answers that ceiling,
`maxLengthCeiling()`, a `long`, which its builder's check is held to. A `MAX_LENGTH` refusal whose `bound()` is the
format's `maxLengthCeiling()` cannot be moved by raising the option.

**To ask for a least length**, `minLength` refuses a shorter text as `MIN_LENGTH`, whose `bound()` is the
`minLength`. It is counted, judged and refused as `maxLength` is, and before it, and none is refused for being short
until it is given.

`build()` throws an `IllegalArgumentException` for a `maxLength` outside 1 to 1,024, a negative
`minLength`, and a `minLength` above the `maxLength`, so one above 128 needs a `maxLength` beside it.

**An exact integer is held to the same bound on its digits.** `1e999999999` is eleven code points, and
as an integer it has a billion digits. So an integer format's `readBigInteger` refuses, as `MAX_LENGTH`, an integer of
more digits than `maxLength` when it is written out with no exponent. Under the default `1e127` is
read, of 128 digits, and `1e128` is refused. A text with no exponent never has more digits than code
points, so this refuses none of them, and an integer with a radix is judged by its text alone.

**An exact decimal is held to decimal128's exponents instead.** A `BigDecimal` holds `1e999999999` as
a digit and an exponent, cheaply, as every arbitrary-precision decimal does (Python's `Decimal`, Go's
`apd`, Rust's `bigdecimal`, `decimal.js`): it is writing it out that costs. So a decimal format's `readBigDecimal`
holds the exponent of a value's leading digit, `precision() - scale() - 1`, to IEEE 754 decimal128's,
subnormals included: -6,176 to 6,144. `1e6144`, `9.99e6144` and `1e-6176` are read, and `1e6145`
and `1e-6177` are refused as the limit `EXPONENT`, with the message `the value's exponent is past
6144, the end of decimal128's range, -6176 to 6144`. Every finite decimal128 is read, with the digits of the
text, which are not held to decimal128's 34. A zero is read whatever its exponent, which is held to
0 at most and -6,176 at least, as decimal128 holds a zero's: `0e-9999` is `0E-6176`. The range is
fixed, and no option moves it.

So `1e-300`, which a `double` reads, is read as a `BigDecimal` under the default bound too, and so
is `1e4932`, about the greatest binary128. The slowest sum of two values read is of `9e6144` and
the value whose last digit is the least a text reaches: 122 nines and `e-6297` under the default
bound, a sum of 12,442 digits, and 1,018 nines and `e-7193` under a bound of 1,024, a sum of 13,338
digits. On JDK 25 each takes under 100 microseconds.

No `min` or `max` moves the bound on a text's length: a `min` of 1,000 digits builds a format, whose reads still
refuse a text of 129 code points.

### The limits

A limit is a bound no option moves: the value is past what the read's target holds, and its receiver stores it
another way, or reads it with another read. Each is refused with a `NumberLimitException`, whose `limit()` names it and
whose `bound()` is the end of its range the value is past.

| `limit()` | Read | What it holds | `bound()` | `index()`, and the `index` a read's refusal is handed |
|---|---|---|---|---|
| `EXPONENT` | a decimal format's `readBigDecimal` and its writes, a complex format's parts, and `NumberForms.toBigDecimal` | the power of ten of a non-zero value's leading digit, as IEEE 754 decimal128 holds it: -6,176 to 6,144 | -6,176 or 6,144 | -1 |
| `RANGE` | an integer format's `readLong`, `readInt`, `readShort`, `readByte`, `readUnsignedLong` and `readUnsignedInt` | the value, as the type holds it: -2^63 to 2^63 - 1 for a `long`, 0 to 2^64 - 1 for an unsigned `long` | the end of the type's range it is past, `127` for a `byte`; 0 below an unsigned type, -1 above an unsigned `long`, the bits of 2^64 - 1, and 4294967295 above an unsigned `int` | the number's first character |
| `WIDTH` | a float format's `readFloat` under `BINARY64` | the value, as a `float` holds it exactly | 32 | the number's first character |

Where the grammar gives no exact position, the index is the start of the part at fault: the value is past the range
as a whole, and no one character of it is. The hub's cases state the index of `RANGE`, the number's first character,
and none for the exponent, which is -1. A read's `ReadRefusal.limit` and a write's `WriteRefusal.limit` are handed
the same index as the exception names.

A minor version may add a limit; a caller that matches every limit keeps a default arm.

## How a format reads

```java
IntegerFormat ids = IntegerFormat.builder().allowIntegralDecimals(true).min(0).build();
long id = ids.readLong("1234567890123");                         // a NumberParserException if not
FloatFormat floats = FloatFormat.builder().allowInfinity(true).build();         // 1e999 is an infinity
double d = floats.readDouble(buffer, from, to);                  // a range of a larger CharSequence
BigDecimal price = DecimalFormat.STANDARD.readBigDecimal("19.90"); // scale 2
```

Each read scans the text as `parse` does and converts it, building no form: by the JDK's own conversion where one
reads the text exactly (`Double.parseDouble`, `Float.parseFloat`, `new BigDecimal`, `new BigInteger`), and by its own
exact accumulation for a `long`. The grammar judges the text first, the JDK taking texts that it refuses (`0x1p0f`, `
1`, `1.`). A radix prefix and separators read to the value they spell. A float format given `allowHexFloats` reads the
grammar's `hex-float` where the text opens with `0x` after its sign, and its `number` otherwise.

| Read | Returns | Refuses |
|---|---|---|
| an integer format's `readLong`, `readInt`, `readShort`, `readByte` | the integer, a radix's included | the limit `RANGE` past the type's range; `DECIMAL` for any decimal, or, with `allowIntegralDecimals`, one whose value is not an integer |
| an integer format's `readBigInteger` | the integer, a radix's included | `DECIMAL` as above; the constraint `MAX_LENGTH` for a decimal whose integer has more digits than the grammar's bound (above) |
| a decimal format's `readBigDecimal` | the value with its scale as written (`1.50` is scale 2, `1e3` scale -3), but that a zero's is 0 to 6,176 (`0.00` is scale 2, `0e3` scale 0, `0e-9999` scale 6,176) | the limit `EXPONENT` for a decimal whose exponent is outside decimal128's (above) |
| a float format's `readDouble`, `readFloat` | the value of the format's width nearest the text's; a special value as what it says, where it is admitted; `-0` and `-0.0` as `-0.0` | the constraint `REFUSE_OVERFLOW` where a finite value rounds to an infinity, without `allowInfinity` or with `refuseOverflow`; the limit `WIDTH` for a `float` under `BINARY64` that does not hold the value |

With `allowIntegralDecimals`, `1.0`, `1e3` and `100e-2` read as integers, and `1.5` and `1e-1` are still refused; the
value is judged on its digits with the point moved by the exponent, so a zero with any exponent is `0`. An integer
of more digits than the bound, and a decimal whose exponent is outside decimal128's, is refused before it is built.

**The reads of one integer format part on such a text.** Under `allowIntegralDecimals` and a `maxLength`, a text
within the bound whose integer has more digits than it written out is refused `MAX_LENGTH` by `readBigInteger`, and
by `readString`, `isValid`, `isWritable(CharSequence)` and `write(StringBuilder, String)`, which judge a text as it
does. `readLong`, `readInt`, `readShort`, `readByte` and their `tryRead` reads hold the bound to the text alone, and
admit it where the value is of their type: `777E12` under a `maxLength` of 9 is 777000000000000 to `readLong`, and
`-4E+14` under 10 is -400000000000000; `2E9` under 3 is 2000000000 to `readInt`; and `1E4` under 3 is 10000 to
`readShort`. Each of the narrower reads refuses `777E12` as the limit `RANGE`. A byte's read never parts: a text with
an exponent has at least as many code points as a byte written out, so `1E2` under 3 is 100 to every read. A write
of a value that parts is then refused `MAX_LENGTH`, for its text is the digits. A caller's `length` is handed no
count for a text within the bound whose integer written out is past it, -1, and a text past the bound its own count,
whatever its value: under the default `1e128` is handed -1, and a text of 129 digits 129. It is the hub's
rule, under which an `integer`'s `max_length` holds the value's digits and an `int64`'s does not. Without
`allowIntegralDecimals` a text's length is its digits', and every read of the format agrees.

### A float

A read to a `double` or a `float` answers the nearest one to the text's exact value, ties to even, rounded once. A
`float` is never read through a `double`, which rounds `1.0000000596046447753906251` and the hex float
`0x1.000001000000001p0` twice and to the wrong `float`.

**The nearest may be an infinity or a zero**, of the text's sign: `1e999` rounds to a `double`'s infinity, and `1e40`
to a `float`'s; `1e-400` reads as `0.0` and `-1e-400` as `-0.0`. A value rounds to an infinity from the point halfway
between the greatest finite one and the next power of two: 2^1024 - 2^970 for a `double`, and 2^128 - 2^103 for a
`float`.

**A read that reads no infinity answers none.** A finite text that rounds to an infinity is refused as the constraint
`REFUSE_OVERFLOW` by a read that does not read `.inf`: a float format without `allowInfinity`, and a parser's read of
a grammar without the special values. So `FloatFormat.STANDARD` refuses `1e999` and `-1e999`, as it refuses `.inf`.
A parser's read of a hex float reads no infinity under any switch, as the hub's `hex-float` does, and refuses such a
text always. A float format's read takes a hex float beside a `number`, under `allowHexFloats`, and reads an
infinity from either where `allowInfinity` admits one: there `0x1p1024` is an infinity. The rule is the hub's, of
ltr8-io/ltr8-number#89.

**`refuseOverflow` refuses the overflow where the read would read it**, so that a caller who admits the infinities
still tells `.inf` from `1e999` rounded. It is off until given. The overflow is judged after the text's form and
before the bounds: under a `max` of 10, `1e999` is `REFUSE_OVERFLOW` without `allowInfinity`, and `MAX` with it. A
special value is no overflow, and no option refuses a text that rounds to a zero.

**No wider float is read.** The library reads to a binary64 and to a binary32, and to no other format of IEEE 754. A
binary128 and a binary256, `float128` and `float256`, are not supported. That is a decision on what the library is
for. Both are rare in data interchange, and call for handling of the caller's own. None of the languages that the
library is written in has a stable built-in type for either.

In place of them, the form of a number holds its text whole, whatever its exponent. Its exact decimal covers a
binary128's range, to about 1.19e4932, within decimal128's exponents, and not a binary256's.

### The bounds and the step

`min`, `exclusiveMin`, `max`, `exclusiveMax` and `multipleOf` are each of the format's own type for them: a `long` or
a `BigInteger` of an integer format, a `BigDecimal` of a decimal format, a `BigDecimal` or a `double` of a float
format, which takes no step, and a `Rational` of a fraction's; a complex format has none. So each builder takes a bound
in its exact type, and in the one primitive of its family that Java has, a `long` for an integer and a `double` for a
binary float; a `float` and an `int` widen to them exactly, and need no overload. A decimal and a fraction have no
primitive, since a `double` holds no decimal fraction exactly, and take theirs alone. A read judges the value
against the lower bounds, then the upper, then `multipleOf`, and refuses the first it breaks with a
`NumberConstraintException` whose `constraint()` names it (`MIN`, `EXCLUSIVE_MIN`, `MAX`, `EXCLUSIVE_MAX`,
`MULTIPLE_OF`), and whose `bound()` is -1; a caller's refusal is handed the bound itself. A text the read cannot take
is refused for that first, with its `Reason`: `1.5` read as a `long` is `DECIMAL` whatever the bounds, and one whose
length the options refuse is refused for that whatever they are, as is a `BigInteger` of more digits than
`maxLength`, a value past a limit, and a float that rounds to an infinity where the read reads none or
`refuseOverflow` is on, as `REFUSE_OVERFLOW`. A minor version may add a constraint; a caller that matches every
constraint keeps a default arm.

An integer's, a decimal's and a fraction's bounds judge the exact value the text writes, whatever its scale (`5.00`
equals a bound of `5`), and a value is a multiple where the division is exact (`0.3` of `0.1`, `-7.5` of `2.5`). A
float format's judge the value of its width the text rounds to, each bound rounded once to that width too
([below](#the-formats)).

`build()` throws an `IllegalArgumentException` naming the options where they cannot hold together: a `min` and an
`exclusiveMin` both set, or a `max` and an `exclusiveMax`, since a side's bound is one or the other, as the hub's suite
makes no parser of both; a `multipleOf` that is not greater than zero; and options that admit no value: the lower bound
greater than the upper, the two one value and either exclusive, or no multiple of `multipleOf` between them. Bounds that
admit only fractions (`min` `0.2`, `max` `0.8`) are coherent for a decimal format, and so are an integer format's that
leave a fraction and no integer (`exclusiveMin` 254, `exclusiveMax` 255), whose every read and write refuses by the
bounds, as the hub's parser is built for them. An integer's, a decimal's and a fraction's option has at most 1,024
digits, and a decimal's and a float's an exponent, its `scale()` negated, of -8,192 to 8,192, and one past either is
refused too: a float's is judged on the decimal given, before it is rounded, so `0e8193` and `-1.0e-8192`, of the
exponent -8,193, are refused, though each would round to a zero.

**What protects a reader of untrusted text** is the bound on the text's length, which every read has, and the range
of a `BigDecimal`'s exponents. Within them, no read multiplies an exponent out past the bound's own number of digits,
and a `BigDecimal` answered spans 13,344 places at most, from 10^6144 to 10^-7199, so that a caller's own sum of two is
soon made. Under a step, a decimal is multiplied by a power of ten that the step's own size bounds, 10^3402 at most. A
hex float is written out no further than its own digits and the options reach. So `1e100000000` costs what `1e1`
does, and `0x1p100000000` what `0x1p1` does.

## The formats

`IntegerFormat`, `DecimalFormat` and `FloatFormat` each read and write the host types of one family, an integer's, a
decimal's and a binary float's, under one set of options from the family's own builder. Each is immutable. A read is
named `read` and the type's name, and takes a whole text or a range of one; a write is `write(StringBuilder, value)`,
overloaded by the value's type:

```java
IntegerFormat percent = IntegerFormat.builder().allowRadixPrefixes(true).min(0).max(100).build();
byte b = percent.readByte("0x64");                               // readShort, readInt, readLong, readBigInteger
int i = percent.readInt(buffer, from, to);                       // a range, read in place
percent.write(sink, 95);                                         // a byte, short, int, long or BigInteger

FloatFormat floats = FloatFormat.builder().allowHexFloats(true).allowNan(true).build();
double d = floats.readDouble("0x1.8p3");                         // every spelling the options admit, in one read
floats.write(sink, 0.1);                                         // 0.1, a double's own fewest digits

DecimalFormat decimals = DecimalFormat.builder().multipleOf(new BigDecimal("0.01")).build();
decimals.write(sink, decimals.readBigDecimal("19.90"));          // 19.90, the scale kept both ways (but a zero's)
```

Each builder has only the switches that mean something for its family, named as the grammar's and the parser's are:

| Builder | Switches and bounds |
|---|---|
| `IntegerFormat` | `allowPlusSign`, `allowLeadingPoint`, `allowSeparators`, `allowRadixPrefixes`, `allowSpecialValues`, `allowLeadingZeros`, `refuseExponent`, `allowIntegralDecimals`, the three bounds on digits, `minLength`, `maxLength`; `size`, an `IntegerSize`; `min`, `exclusiveMin`, `max`, `exclusiveMax` and `multipleOf`, each a `long` or a `BigInteger` |
| `DecimalFormat` | `allowPlusSign`, `allowLeadingPoint`, `allowSeparators`, `allowRadixPrefixes`, `allowLeadingZeros`, `refuseExponent`, `maxIntegerDigits`, `maxDecimalIntegerDigits`, `maxFractionDigits`, `minLength`, `maxLength`; `min`, `exclusiveMin`, `max`, `exclusiveMax` and `multipleOf`, each a `BigDecimal` |
| `FloatFormat` | `allowPlusSign`, `allowLeadingPoint`, `allowSeparators`, `allowRadixPrefixes`, `allowLeadingZeros`, `refuseExponent`, `allowNan`, `allowInfinity`, `allowHexFloats`, `refuseOverflow`, `refuseSubnormal`, `refuseNegativeZero`, the three bounds on digits, `minLength`, `maxLength`; `width`, `BINARY64` until given or `BINARY32`; `min`, `exclusiveMin`, `max` and `exclusiveMax`, each a `BigDecimal` or a `double`, rounded to the width |

`allowRadixPrefixes` reads a based integer, `0x`, `0o` or `0b` and its digits, to its value: `0x10` is 16 to an integer
format, 16 of scale 0 to a decimal format, and 16.0 to a float format, which rounds a based integer once to its width as
it rounds a decimal's text, to an infinity where it reads one and refused `REFUSE_OVERFLOW` where it does not. A
hexadecimal digit `e` is no exponent: `0x1e5` is 485. The bounds on digits hold no based integer. No write of a value
writes a prefix. A float format is not built with both `allowRadixPrefixes` and `allowHexFloats`, since what a text that
opens with `0x` reads as under both is not settled. A rational format and a complex format take the switch and read no
text they would not read without it: a based integer is no term of a `rational` and no part of a `complex`.

An integer format reads no decimal, but with `allowIntegralDecimals`, and answers no special value: with
`allowSpecialValues` the grammar reads `.nan`, `.inf` and `.infinity`, and the read refuses each as `SPECIAL_VALUE` at the
number's first character, where without it they are `NAN` and `INFINITY`. With `allowLeadingPoint`, `.5` is a decimal,
refused `DECIMAL`, and `.5e1` read as 5 with `allowIntegralDecimals`; `refuseExponent` refuses `1e3` at the `e`; and
`maxDecimalIntegerDigits` and `maxFractionDigits` bound a decimal's digits with or without `allowIntegralDecimals`,
judged before the decimal is refused as one. A point or an exponent's letter after more digits than
`maxDecimalIntegerDigits` is the character refused: under 2, `123.5` and `123e5` are each `CHARACTER` at 3, where with
no bound and no switch they are `DECIMAL`. Under a `maxFractionDigits` of 3, `1.2345` is `CHARACTER` at 5, the first
digit past it. None changes a write, whose text has no point and no exponent. A decimal format reads no special
value. A float format allows NaN and the infinities apart: `allowNan` and `allowInfinity` both on are the
grammar's `allowSpecialValues`. Each refuses what it leaves out as the grammar does with the switch off: with `allowNan`
alone, `.inf` and `-.infinity` are refused `INFINITY` at 0, and with `allowInfinity` alone `.nan` is refused `NAN` at 0.
An integer format and a decimal format refuse `.nan` as `NAN` too. With `allowHexFloats`, a text that opens with `0x`
after its sign is read as a `hex-float`, and refused as one; a hex float's `p` is no decimal's exponent, and
`refuseExponent` does not refuse it.

A refusal names the bound as it was given, `EXCLUSIVE_MIN` where the option was `exclusiveMin`. A float format takes
no step.

**A float format is of one IEEE 754 type, its `width`**: `BINARY64` until given, or `BINARY32`. A text is rounded once
to that type, and so is each bound, at `build()`, straight from the value given: a `BigDecimal` from its decimal, and a
`double` from its own value, so that a decimal written in code as a `double` is rounded twice under `BINARY32`, which
may differ from once. The bounds, `refuseOverflow`, `refuseSubnormal` and `refuseNegativeZero` all judge a value of that
type. So under `BINARY32` the text `0.1` is within a `max` of `0.1`, since both are the `float` nearest 0.1, and
`0.0999999999` is not below an `exclusiveMax` of `0.1`, since it rounds to that same `float`; under `BINARY64` `0.1` is
within a `max` of `0.1` and every text that rounds to the same `double` is too. Two bounds are ordered as they round: a
`min` of `1.00000000000000000002` and a `max` of `1.00000000000000000001` round to the one `double` 1, and make a format
that reads it. Two zeros are equal, so a `min` of `1e-8192`, which rounds to 0, admits `1e-400`, which reads as a zero.
The overflow is judged before the bounds: under an `exclusiveMin` of the greatest finite `double`, `1e999` is refused as
`REFUSE_OVERFLOW` without `allowInfinity`, and read as the infinity, which is beyond it, with it. A NaN is compared with
no bound: where any bound is set, `.nan` is refused for what it is, the syntax `NAN` at the number's start (0, or the
range's start), as a format that reads no NaN refuses it, by every read, check and write, `readBigDecimal` among them,
after the length and before the bounds, the bounds on digits holding no special value; a write of NaN is handed `.nan`
and refused `NAN` at 0, and no `bound` refusal is ever handed a NaN. An infinity is compared, and breaks the bound on
its side. With no bound set, a NaN is read under `allowNan`, and `refuseSubnormal` and `refuseNegativeZero` are no
bounds. Version 1.0.0 refused a NaN under a bound for the first bound set, `MIN`, `EXCLUSIVE_MIN`, `MAX`,
`EXCLUSIVE_MAX` or `MULTIPLE_OF`; the owner ruled that a fault, and the hub's suite now states `NAN`
(ltr8-io/ltr8-number#85). `build()` refuses a finite bound that rounds to an infinity of the width, and bounds that,
once rounded, leave no value of the width between them, as an `exclusiveMin` and an `exclusiveMax` on adjacent `float`s,
and a `double` bound that is NaN or an infinity, which no decimal holds: `allowNan` and `allowInfinity` admit or refuse
the special values. Each with an `IllegalArgumentException` that names the option, as every builder of the library
refuses its options, at `build()` and not at the setter. `min()` and the other bounds answer a `double` bound as a
`BigDecimal`, which holds no negative zero, so a bound of `-0.0` is answered `0.0`; `roundedMin()` and the others answer
`-0.0`, and the two judge alike, since `-0.0 == 0.0`. `allowNan()` and `allowInfinity()` answer the options as given, a
bound set or not. `width()` answers the width.

`readDouble` answers the value read, a `BINARY32` widened, which a `double` holds exactly, and `readFloat` answers it
as a `float`: under `BINARY64`, only a value a `float` holds exactly, `0.5` but not `0.1`, and any other is refused as
the limit `WIDTH`, of bound 32 and the number's start as its index, before the bounds, as a narrower integer's read
is held to its range. A write of a `double` to a `BINARY32` format is refused as unwritable, `NumberTextException`'s
`WIDTH`, where no `float` holds it,
and written in the `float`'s own fewest digits where one does; a write of a `float` to a `BINARY64` format writes the
`double` it widens to, so `0.1f` is `0.10000000149011612`. A `readString`, a check, a try read and a `String` write
judge a text as the read of the format's own type does. A hex float is read to the width, rounded once, and a special
value is the same in each.

A float format reads and writes a `BigDecimal` too, for a caller that holds a float's value as a decimal.
`readBigDecimal` answers the exact decimal of the value of the width a text rounds to, so `0.1` under `BINARY64` is
`0.1000000000000000055511151231257827021181583404541015625`, of scale 0 where the value is integral; NaN and the
infinities the format reads, which no `BigDecimal` holds, are refused as the syntax `SPECIAL_VALUE` at the number's
start, the reason for a special value read to a target that holds none. So is a finite text past the width's range,
`1e999`, which the format reads as an infinity where `allowInfinity` is on and `refuseOverflow` off, and refuses as
`REFUSE_OVERFLOW` otherwise. A special value the format does not read is refused as any read refuses it, as `NAN` or
`INFINITY` at the number's start. `write(StringBuilder, BigDecimal)` writes a decimal only where a value of the width
holds it exactly, judged by its value and not its scale, as that value is written, so `0.50` is `0.5`; any other is
refused as unwritable, `NumberTextException`'s `WIDTH`, and its refusal is handed nothing of the value, since no text
of the format spells it. `tryReadBigDecimal` and `isWritable(BigDecimal)` are beside them. So each width holds,
without a refusal of the type: under `BINARY64`, a `double` and a `BigDecimal` of any finite value read, and a `float`
only where it holds the value; under `BINARY32`, all three read; a write takes a `double` and a `float` under
`BINARY64`, and a `float` under `BINARY32`, and any other only where the width holds it exactly.

`refuseSubnormal` and `refuseNegativeZero`, each off until given, refuse a subnormal and a negative zero, as the
constraints `REFUSE_SUBNORMAL` and `REFUSE_NEGATIVE_ZERO`, judged on the value of the width, after the bounds and so
after `refuseOverflow`, and only where the bounds admit it. A subnormal is a value of no zero below the width's least
normal magnitude, so `1e-40` is one under `BINARY32` and not under `BINARY64`, whichever type is read or written. A
text that rounds to zero is a zero and no subnormal: `1e-400` is `0.0` and `-1e-400`
is `-0.0`, which `refuseNegativeZero` refuses, as it refuses `-0`, `-0.0`, `-0e5` and `-0x0p0`. A write of either is
refused the same way, `-0.0` among them. No special value is either. With both off, a format reads and writes as it
does without them, and neither costs anything on a value admitted.

A read of a `byte`, a `short` or an `int` is held to its own type's range, value by value: a value past it is refused
as the limit `RANGE`, whose bound is the end of that type's range it is past, `127` for a `byte`, and whose index is
the number's start. The range is judged before the bounds. A read of a primitive boxes nothing.

A write appends the text that the format's read of the value's type reads back to the same value: an integer as its
digits; a `double` and a `float` in the fewest digits that read back to the same bits, the nearest of those, laid out as
ECMAScript lays out a number (`0.1`, `100`, `1e+21`, `1e-7`), and a negative zero `-0`; a `BigDecimal` with every digit,
so that its scale reads back too (`19.90`, `1e+3`, `1.23e-7`). A zero is the exception, since a read holds a zero's
scale to 0 to 6,176: a zero of a negative scale is written `0` (`0E+17`), and one of a scale past 6,176 is written at
6,176 (`0E-7000` is written `0e-6176`), each read back as the zero of that scale; so is each part of a complex number.
Under `refuseExponent` a zero of a negative scale is written `0` too, and one whose zeros written plain are past
`maxLength`, `0E-7000` among them, is refused `MAX_LENGTH`, as any value is. NaN and the infinities are `.nan`, `.inf`
and `-.inf`. A NaN of any sign or payload is written `.nan`, which reads back as `Double.NaN`, or `Float.NaN`: for NaN,
the same value is NaN, and its bits are not kept. No prefix, separator or hex float is written. `refuseExponent` has
every value written plain, a `BigDecimal` of a negative scale with its zeros, so that it reads back as of scale 0.

A write refuses what that read would refuse of the text: with the same exception, reason, index, constraint, bound
and limit, the index counted from the start of the text it would write. So the bounds on the text's length and on its
runs of digits refuse a value whose text they refuse, a format that allows no NaN refuses NaN as the syntax `NAN`
at 0, one that allows no infinity refuses an infinity as `INFINITY` at 0, and the bounds and the step judge the
value. Nothing is rounded. A refused write appends nothing.

From the read's side the rule is that a value a format's read answers is a value its write writes, and the text
written reads back to it. A bound on the text's length is the one exception the family's rule makes: the bound judges
the text, and a write chooses one spelling, which may be shorter than `minLength` or longer than `maxLength` though
the text read was within them. So `007` under `allowLeadingZeros` and a `minLength` of 3 reads as 7, whose text `7` is
refused as `MIN_LENGTH`, and `0x` and 120 hex digits, within the default 128, names an integer of 145 decimal digits,
refused as `MAX_LENGTH`. This library has one more, which is not the family's rule and is open: a bound on a run of
digits judges the spelling the same way, so `1e19` reads under a float's `maxIntegerDigits` of 6 and its text
`10000000000000000000` is refused as the syntax `CHARACTER`. A finite text past the width's range, `1e999`, is no
longer one: a format that allows no infinity refuses it as `REFUSE_OVERFLOW`, by the read and by the write of the
text, and a format that allows one reads the infinity and writes it, `.inf`. A real alone read as a complex number,
`42`, is written `42+0i`, three code points more, so one within three of `maxLength` is the length bound's exception
too. `readString` with `write(String)` always goes both ways. `WriteRuleHoldsTest` reads every text of the hub's suite
and texts of its own under 29 formats, writes each value read and reads the text back, and holds these two to exactly
their cases.

Each format has a `ReadRefusal` and a `WriteRefusal` of its own, nested in it, `IntegerFormat.ReadRefusal` and the
rest, and its builder takes one of each. They answer the exception a refused read or write throws, so that the caller
owns its type and its wording, and each is called only where a read or a write refuses. Each method is handed the
format that refused, of its own type, so that a caller reads the options back with no cast, and the figures of what was
broken, each in its own type: a count and a length's bound as a `long`, and a bound on the value as the format holds
it, a `BigInteger`, a `BigDecimal`, a `double` or a `Rational`. A method is kept only for a kind of refusal that the
format's reads or writes reach, so the formats' refusals differ in their methods:

| Method | Reached by | A caller uses it to |
|---|---|---|
| `syntax` | a text the grammar does not read, a run of digits past a bound on digits, and a write whose text the read would refuse so | word where the text went wrong: the `Reason` and the index |
| `length` | a text, read or written, of fewer code points than `minLength` or more than `maxLength`, and of an integer format an integer of more digits than `maxLength` written out | report the count and the bound in force, each a `long`: the count is -1, none, where the text is within the bound and its integer written out is past it |
| `bound` | a value past `min`, `exclusiveMin`, `max` or `exclusiveMax`, or no multiple of `multipleOf`, on a read or a write | report the bound broken, in the format's type for it, the step for `MULTIPLE_OF` |
| `constraint` | of a float format alone, `REFUSE_OVERFLOW`, a finite text that rounds to an infinity where `allowInfinity` is off or `refuseOverflow` on, and `refuseSubnormal` and `refuseNegativeZero`, which have no figure | report what refused: `REFUSE_OVERFLOW` comes without `refuseOverflow` set, wherever the format reads no infinity |
| `size` | of an integer format alone, a value outside its `size`, on a read or a write | report the size, its bits and its signedness, an `IntegerSize` |
| `limit` | a value past what the read's type holds, which no option moves: `RANGE`, `EXPONENT` or, on a read, `WIDTH` | report the limit and the end of its range, a `long`, and the index, an `int` |
| `unwritable` | of a float format's writes alone, a value no value of its width holds exactly, so that no text of the format spells it | report the `NumberTextException.Reason`, `WIDTH`; the width is the format's `width()` |

| Format | `ReadRefusal` | `WriteRefusal` | The bound's type |
|---|---|---|---|
| `IntegerFormat` | `syntax`, `length`, `bound`, `size`, `limit` (`RANGE`) | `syntax`, `length`, `bound`, `size` | `BigInteger` |
| `DecimalFormat` | `syntax`, `length`, `bound`, `limit` (`EXPONENT`) | `syntax`, `length`, `bound`, `limit` (`EXPONENT`) | `BigDecimal` |
| `FloatFormat` | `syntax`, `length`, `bound`, `constraint`, `limit` (`WIDTH`) | `syntax`, `length`, `bound`, `constraint`, `unwritable` (`WIDTH`) | `double`, rounded to the width |
| `RationalFormat` | `syntax`, `length`, `bound` | `syntax`, `length`, `bound` | `Rational` |
| `ComplexFormat` | `syntax`, `length`, `limit` (`EXPONENT`) | `syntax`, `length`, `limit` (`EXPONENT`) | none: it has no bound |

A float's bound is handed as the format judges by it, rounded once to its width, a `BINARY32` widened, as `roundedMin()`
answers it; the bound as it was given is the format's `min()`. A read's `limit` is handed the index the library's
exception names: `from`, the number's first character, for a `RANGE` and a `WIDTH`, which are of the whole number, and
-1 for an `EXPONENT`, which has none ([The limits](#the-limits)). A write's `limit`, a decimal's and a complex
number's, is handed it too, last, as the read's is: -1, since a write reaches it by an `EXPONENT` alone.

A read's refusal is handed the text the read was given, the very sequence and not a copy, with the range `[from, to)`,
so that a caller may know its call by it; every index counts from the start of the text and not from `from`. A write's
refusal is handed text and not the value. A write of a `String` hands the caller's own text, the same reference. A write
of a value hands the text the write would have appended had it not been refused: the format's own spelling options
apply, a float's width and `refuseExponent` among them, and its bounds are ignored, since the value broke one. So a
refused `NaN` is handed `.nan`, a refused negative zero `-0`, a fraction of a zero denominator `3/0`, and an integer
component's part of a positive scale `0.5+1i`, each the text a write of that value would write, refused as a read of it
is: `.nan` as `NAN` at 0, `-.inf` as `INFINITY` at 0, and the others where the read stops. A real part alone, read from
`42`, is handed `42+0i`, the text its write appends. Where no text of the format spells the value, a `double` no `float`
holds written to a `BINARY32` format and a `BigDecimal` no value of the width holds, `unwritable` is handed nothing of
it. In the other four formats every value a write is given has a text, which a write refused hands. A write's `length`
is handed no text, only the count of code points the text would have, exactly, even where a value is too long for its
text to be made, and the bound: a value of many digits is a large one. A write's index is into the text
it is handed, from 0.

The library spells a value only to hand it: never on a write that succeeds, never in `isWritable`, and never for its own
refusal, which reads no text. A refused write through a caller's refusal makes that text, a `long`'s digits, a
fraction's parts and its slash, or a float's digits once, beside the exception the refusal answers; a `BigInteger`, a
`BigDecimal` and a complex number have made their text already, to judge its length. `ReadRefusal.throwing()` and
`WriteRefusal.throwing()` of each format are the library's exceptions, which a format given none throws, and which hold
nothing of the text or the value. No method of either interface has a default. A format is as safe to share between
threads as its refusals are.

### The size of an integer, and its unsigned reads and writes

An integer format may hold every value to a size of a fixed width, as a schema's `int32` or `uint8` is: `size` takes
an `IntegerSize`, of `bits` and `signed`. A signed size of N bits holds -2^(N-1) to 2^(N-1) - 1, and an unsigned one 0
to 2^N - 1. The bits are 1 to 3,401, the hub's ceiling: 2^3401 - 1 has 1,024 digits, the greatest `maxLength`.
The size is unset until given, `size()` answers it as given, empty where unset, and a format built again from its
accessors judges every text as the first.

The size judges the value read, and not the bits a text spells: under `IntegerSize.unsigned(8)` the text `0xff` is 255
and admitted, and `-1` is refused; under `IntegerSize.signed(8)` `0xff` is refused, since 255 is above 127. `-0` is 0,
within every size. A value outside the size is refused as the constraint `SIZE`, by every read, try read, check and
write, of every type: after the text's length, its form, the bounds on digits and a fraction refused as `DECIMAL`, and
before the range of the type read, the bounds and the step. So `4294967296` read as a `long` under a signed size of 32
is `SIZE`, and `9223372036854775808` read as a `long` under a signed size of 128 is the `long`'s `RANGE`: a read of a
type narrower than the size meets its own range as it does with none. A refusal from the text's digits alone, of a
value past a `long` or of an exponent past any size, is still `SIZE`, judged on the value's digits and not on those
written, so leading zeros count for nothing. The library's exception answers
`SIZE` as its `constraint()`, the bits as its `bound()` and the signedness as `signed()`, and a caller's refusal is
handed the `IntegerSize`. A size changes no answer of a value within it.

`build()` refuses, with an `IllegalArgumentException` that names the option, a size of fewer than 1 bit or more than
3,401, a `min`, `exclusiveMin`, `max` or `exclusiveMax` outside the size, and bounds and a step that, with the size,
leave no value: an end of the size stands in for a bound not given, so `exclusiveMax(0)` under an unsigned size leaves
none, and `min(1)` and `multipleOf(256)` under an unsigned size of 8 leave none. The step itself is held to no size,
only its multiples are: `multipleOf(256)` alone under `IntegerSize.unsigned(8)` builds, and admits 0. Bounds within
the size that leave a fraction and no integer build, as they do with no size: `exclusiveMin(254)` and
`exclusiveMax(255)` under `IntegerSize.unsigned(8)` make a format whose every read refuses by the bounds.

`readUnsignedLong` and `readUnsignedInt` read the unsigned types of 64 and 32 bits, 0 to 2^64 - 1 and 0 to 2^32 - 1,
and answer the value's bits in a `long` and an `int`, as `Long.parseUnsignedLong` does: `18446744073709551615` is
`-1L`. Each has a range form and a `tryRead` form. A negative value is the limit `RANGE` of the figure 0, `-0` is 0,
and a value past the upper end is `RANGE` of that end's bits, -1 for an unsigned `long`, since no `long` holds 2^64 -
1, and 4294967295 for an unsigned `int`. A size is judged before the range, so `-1` under an unsigned size is `SIZE`,
and under `IntegerSize.signed(8)` `-1` is `RANGE` and `-129` is `SIZE`. The bounds and the step judge the unsigned
value. `writeUnsigned(StringBuilder, long)` and `writeUnsigned(StringBuilder, int)` write such bits as the unsigned
value, `isWritableUnsigned` beside each, and refuse where the unsigned read of their text would, writing nothing.

A size never reinterprets the bits of a signed read or write: it judges the signed value, as it judges every value.
So under `IntegerSize.unsigned(64)`, `readLong("18446744073709551615")` is the `long`'s `RANGE`, and
`write(sink, -1L)` judges -1, which is outside the size, and is refused `SIZE`; it never writes
`18446744073709551615`. The signed and the
unsigned of each type have the same parameters and answer, `(CharSequence)long` and `(StringBuilder, long)void`, so a
caller that binds a read or a write by its shape alone meets two and cannot tell them apart by the shape: it tells them
apart by the name, `Unsigned` in it, or by a wrapper of its own.

```java
IntegerFormat octet = IntegerFormat.builder().allowRadixPrefixes(true).size(IntegerSize.unsigned(8)).build();
int b = octet.readInt("0xff");                                   // 255; "-1" and "256" are refused SIZE
octet.write(sink, 255);                                          // 255; 256 is refused SIZE, and nothing is written

IntegerFormat u64 = IntegerFormat.builder().size(IntegerSize.unsigned(64)).build();
long bits = u64.readUnsignedLong("18446744073709551615");        // -1L, the value's bits
u64.writeUnsigned(sink, bits);                                   // 18446744073709551615
boolean signed = u64.isWritable(bits);                           // false: -1 is outside the size

try {
    IntegerFormat.builder().size(IntegerSize.signed(16)).build().readInt("40000");
} catch (NumberConstraintException e) {
    // e.constraint() is SIZE, e.bound() 16 and e.signed() true
}
```

### A fraction and a complex number

`RationalFormat` reads and writes a `Rational`, and `ComplexFormat` a `Complex`, by the same rules:

```java
Rational twelfth = new Rational(BigInteger.ONE, BigInteger.valueOf(12));
RationalFormat steps = RationalFormat.builder().allowSeparators(true).multipleOf(twelfth).build();
Rational r = steps.readRational("2/4");                          // 2/4, as written, which equals 1/2
steps.write(sink, r);                                            // 2/4

ComplexFormat gaussian = ComplexFormat.builder().component(ComplexFormat.Component.INTEGER).build();
Complex z = gaussian.readComplex("3-4i");                        // 3 and -4, each a BigDecimal of scale 0
gaussian.write(sink, z);                                         // 3-4i
```

| Builder | Switches and bounds |
|---|---|
| `RationalFormat` | `allowPlusSign`, `allowSeparators`, `allowRadixPrefixes`, `allowLeadingZeros`, which reach the denominator too, `minLength`, `maxLength`; `min`, `exclusiveMin`, `max`, `exclusiveMax` and `multipleOf`, each a `Rational` |
| `ComplexFormat` | `allowPlusSign`, `allowLeadingPoint`, `allowSeparators`, `allowRadixPrefixes`, `allowLeadingZeros`, `refuseExponent`, `minLength`, `maxLength`, each given once for both parts; `component`, `INTEGER` or `DECIMAL` |

A rational is read as written, and not reduced: `2/4` has the numerator 2 and the denominator 4, and
`Rational.equals` has it equal to `1/2`. It is written as it is held, its numerator, a `/` and its denominator, so
that a read gives back the same two. An integer with no denominator is no `rational`, and is refused, and so is a
denominator of zero, as the grammar refuses them. Its bounds and step are judged exactly, by cross-multiplication: a
value is a multiple of the step where the value divided by the step is an integer. They are judged on the numerator and
the denominator read, and no `Rational` is made to judge them: where both parts and a bound's fit a `long`, their
products are compared in 128 bits, and the step's remainder is a `long`'s where both products fit one.

A complex number is read from `[sign] magnitude sign magnitude i`, `[sign] magnitude i`, `j` for `i` too, or `[sign]
magnitude`, a real alone. A part not written is zero, of scale 0 and no sign: `4i` has a real part of zero, and `42` and
`-3.14` an imaginary part of zero, so `42` reads as the same `Complex` as `42+0i`. Each part is read as `DecimalFormat`
reads a decimal, its scale kept, and is refused as the limit `EXPONENT` where its exponent is past decimal128's. With
`component(INTEGER)` a part with a point or an exponent is refused as the syntax `DECIMAL`, at the point or the
exponent. A write writes both parts, each as `DecimalFormat` writes it, the imaginary part's sign always: `3+4i`,
`0.50-0.25i`, `1e+3+0i`. So a complex number of a zero imaginary part is written with it, `42+0i`, and never as a real
alone, and reads back as the same `Complex`; a zero of another scale is written with its scale, `42+0.00i`. An integer
component's parts are written plain. The grammar's complex has no special value and no hex float, so a complex number of
binary floats, and one of fractions, has no format here.

A caller's own type is read by `readValue`, given a value function, a `RationalValue` or a `ComplexValue`, in place of
the library's type, and written by its parts. The builder holds what is admitted and what a refusal throws, and the
value function only what is made of a value admitted, so one format serves every type a caller reads with it:

```java
record Fraction(long numerator, long denominator) {}
RationalValue<Fraction> fraction = new RationalValue<>() {
    public Fraction of(long numerator, long denominator) { return new Fraction(numerator, denominator); }
    public Fraction of(BigInteger numerator, BigInteger denominator) {
        return new Fraction(numerator.longValueExact(), denominator.longValueExact());
    }
};
Fraction f = steps.readValue("2/4", fraction);                   // Fraction[numerator=2, denominator=4]
steps.write(sink, f.numerator(), f.denominator());               // 2/4
```

A read calls the value once, for a text it admits, after the text, the bounds and the step are judged, and never for
one it refuses, so a refusal is the same with a value function or without. It is handed a rational's numerator and
denominator as written, the sign on the numerator, by `of(long, long)` where a `long` holds both and by
`of(BigInteger, BigInteger)` otherwise; the first is by default the second, of each as a `BigInteger`. It is handed a
complex number's parts as `BigDecimal`s, each of its scale as read, or, with `component(INTEGER)` and both parts within
a `long`, by `of(long, long)`. `RationalValue.rational()` and `ComplexValue.complex()` are the values the reads of the
library's types use.

`write(sink, numerator, denominator)`, of two `long`s or two `BigInteger`s, and `write(sink, real, imaginary)`, of two
`BigDecimal`s or two `long`s, write what the write of a `Rational` or a `Complex` of those parts writes, under the same
rule and refusals. A denominator of zero or less, which no `Rational` holds, is refused as the read refuses its text:
the syntax `CHARACTER`, at the denominator. A complex number's parts are any two that a `Complex` holds, so its write by
parts refuses nothing that the write of a `Complex` does not.

### Text, a check and a try read

Every format reads and writes a `String` too, for a field held as text, and has a check and a try read beside its
throwing reads:

```java
IntegerFormat lenient = IntegerFormat.builder().allowPlusSign(true).allowRadixPrefixes(true).max(1_000).build();
String hex = lenient.readString("+0x1F");                       // "+0x1F", as written, judged as 31
lenient.write(sink, hex);                                        // +0x1F, as given
lenient.isValid("0x401");                                        // false: 1025 is above the max
OptionalInt n = lenient.tryReadInt("+0x1F");                     // 31
Optional<Rational> r = steps.tryReadRational("1/5");              // empty: no multiple of the step
```

- `readString(text)` and `readString(text, from, to)` judge the text by every option the format has, its bounds,
  step and component among them, as the read of its widest type does: a `BigInteger`, a `BigDecimal`, a `double`, a
  `Rational` or a `Complex`. They answer the text as it was given, and not the text a write of its value would give;
  a whole `String` is answered itself. A float format judges a text as the read of its width does. An integer
  format tries a `long` first, as its check does, so that a text a `long` holds builds no `BigInteger`.
- `write(sink, String)` judges the text as `readString` does and appends it as it is. It is the one write that may
  write a spelling the format's switches admit beyond the standard's, `+0x1F` under `allowRadixPrefixes`; every other
  write writes the standard's spelling. It holds to the write rule all the same, since `readString` reads the text
  written back to the same text. A text refused is refused through the `WriteRefusal`, with the reason and the index
  the read gives, from the text's start, and handed the caller's own text, so that a caller may quote it. The
  library's own exceptions hold nothing of the text.
- `isValid(text)` and `isValid(text, from, to)` answer whether `readString`, and so the read of the widest type,
  admits the text. An integer format's says nothing of an `int`'s range: its try read of an `int` does.
- `tryRead` and a type's name, whole and of a range, answer what the read of that type answers, and empty where it
  would refuse: an `Optional` of an object, an `OptionalLong` of a `long`, an `OptionalInt` of an `int`, a `short` and
  a `byte`, and an `OptionalDouble` of a `double` and a `float`, which a `double` holds exactly, since the JDK has no
  optional of the three. `tryReadValue` is the try read of `readValue`. A value function may not answer null: every
  read through it, `readValue` and `tryReadValue` alike, throws a `NullPointerException` whose message is
  `the value function answered null`. So an empty `tryReadValue` always means a refusal, and nothing answers null.
- So one rule names every read: `read` and the name of a type the library answers, `readString` for text, and
  `readValue` for a caller's value function, each with `tryRead` beside it.
- A check and a try read make no exception and call no refusal for a text refused, and scan a text once. They read
  through a parser whose refusal reports the verdict apart from the value: it throws one exception the library holds,
  made once and of no stack trace, so that a refused text, a zero and a value are each told apart in one scan and
  nothing is allocated for it. A decimal read is refused as an instance no read answers. An integer past a `long` is
  scanned a second time, by the read that builds its `BigInteger`.
- `isWritable(value)`, one for each type a format writes, and by parts where there is a write by parts, answers true
  exactly where the same format's write of the value would write it, and false where its refusal would be called. It
  writes nothing, never throws for a value refused, and calls neither refusal. It allocates nothing for a primitive
  value, nor for a `float` or a `double` where no bound on the text's length or its digits, and no refused exponent,
  could refuse its text. A `BigInteger` past a `long`, a `BigDecimal` and the parts of a `Complex` have their digits
  made, as the write makes them. A check of a host value is so made with no text: `percent.isWritable(101)` is false.
  A caller who wants the reason, the figure and the index writes, and its refusal is handed them with the text.
  `isWritable(CharSequence)` is the check of `write(sink, String)`, true exactly where that write appends the text: it
  is `isValid(text)`, by the name a write's check has, so that every write has a check of the same name. The write of
  a text has no range, and so neither has its check.

Every format reads back the options in force, each by the builder's name with no argument. An option with a default
answers the value in force, the default included: `allowPlusSign()` and the other switches, `width()` and
`component()`, and `minLength()` and `maxLength()`, each a `long`, 0 and 128 where none was given. An option whose
absence means no restriction answers an empty `Optional` where none was given: `maxIntegerDigits()` and the other
bounds on digits, each an `OptionalLong`, and `min()` and the other bounds, an `Optional` of the bound's type. A
float's bound is answered as it was given, a `BigDecimal`, and `roundedMin()` and the others answer it rounded once to
the width, an `OptionalDouble`, which is what the format judges. A builder's lengths and bounds on digits take a
`long`. A format holds a copy of the options, so a builder changed after `build()` changes no format. Each
format has `STANDARD`, the format of no option set and the library's refusals, which by the family's rule reads the
standard's text: `IntegerFormat.STANDARD.readInt("42")`. A range of a text is `[from, to)` in every format, as in
the family's other ports; `NumberGrammar` keeps `begin` and `end`, as released.

`DecimalWriter`, below, rounds a decimal to a number of places, and is apart from the formats.

## The values

- `NumberForms.toBigInteger` and `toBigDecimal` read an integer, based-integer or float form to its exact value;
  `toBigDecimal` answers a zero as a decimal format's `readBigDecimal` does, and refuses a value whose exponent is
  outside decimal128's (`1e6145`) as that read refuses its text: a `NumberLimitException`, `EXPONENT`, with the end it
  is past and index -1 ([the limits](#the-limits)). It throws `ArithmeticException` for a form that holds more than
  1,024 digits, its leading zeros among them, since a form does not hold the bound of the grammar that read it, and no
  grammar's text has more. `floatToken` writes a `float` or `double` back in the grammar with every switch on, the
  special values as `.nan`, `.inf` and `-.inf`, as `FloatFormat` writes them, each read back with `allowSpecialValues`
  alone; 1.0.0 wrote `+.inf`. It takes any `Number`, and narrows one of another type to a `double` first, losing what
  that does not hold, so every `Number` that is or narrows to the positive infinity is written `.inf`. The bound is on
  a text that is read, so it may write a `BigInteger` or a `BigDecimal` as a text longer than a read admits.
- `DecimalWriter`, made by `DecimalWriter.builder()`, writes a `BigDecimal` as plain text: an optional `-`, the
  integer digits, `0` where there are none, and a point and the fraction where there is a fraction digit to write;
  never an exponent. `maxFractionDigits`, 0 to 1,024 and unset until given, rounds a value of more places by
  `rounding`, `DecimalRounding.HALF_EVEN` until given or `HALF_AWAY_FROM_ZERO`, the JDK's `HALF_UP`.
  `minFractionDigits`, 0 to `maxFractionDigits`, or to 1,024 where that is unset, pads with zeros; other trailing
  zeros are dropped, since it is the number that is written and not its scale. A zero, and a value that rounds to
  one, has no sign. `maxIntegerDigits`, 1 to 1,024 and unset until given, refuses a value with more digits before its
  point once rounded: a `NumberConstraintException`, `MAX_INTEGER_DIGITS`, whose `bound()` is the figure. It is judged
  from the value's precision and scale before a digit is written, so `1E+6144` is refused under 12 without its digits
  written out. A write takes time and memory in proportion to the value's own digits and the text written, whatever
  its scale: `1E-1000000000` rounds to zero from its precision alone. With no `maxIntegerDigits` nothing bounds the
  text of a vast positive exponent, nor with no `maxFractionDigits` that of a vast negative one. An option out of its
  range is an `IllegalArgumentException` from `build()`. RFC 9651's Decimal (section 4.1.5) is
  `maxFractionDigits(3).minFractionDigits(1).maxIntegerDigits(12)`: `1E+3` is `1000.0`, `2.0005` is `2.0` and
  `9.9995` is `10.0`. It takes no `double`: a caller with one converts it through its shortest text,
  `BigDecimal.valueOf`, since `new BigDecimal(double)` gives its binary value and rounds another number, `0.0025`
  being `0.002` to three places by the one and `0.003` by the other.
- `Rational` is a numerator and a strictly positive denominator, preserved as written (2/4 stays 2/4) and compared by
  value (2/4 equals 1/2). `Complex` is a real and an imaginary `BigDecimal`, compared by the record's own equality.

## What a parse allocates

The formats read through a parser of the library's own, which is not public: its reads, `parseLong`, `parseDouble`,
`parseBinary32`, `parseHexFloat`, `parseHexFloat32`, `parseBigInteger` and `parseBigDecimal`, are what an integer, a
float and a decimal format's reads call, and the figures below are theirs, named by them. What the formats allocate
beyond them is at the end of the section.

Bytes allocated per call, under `NumberGrammar.JSON`, for `1234567890123`, `-122.4194155` and a 30-digit integer, and
refused for `12x`. **Beyond the value** is what a successful call allocates and drops: its bytes less those of the
value built directly. A `long` and a `double` are no object, so every byte of those reads is beyond. A thrown refusal
is the exception, its message and its stack trace, most of it the stack trace, which grows with the caller's stack:
these were measured with the stack made up to 100 frames below the call. A parser built with refusals that return a
value they hold is measured for each read, and the refusal, bound once, adds nothing to a call.

The text is scanned in place, so a whole text, a range `[begin, end)` and a `StringBuilder` cost the same to scan;
each is measured.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `parseLong`, whole, ranged or a `StringBuilder`, separators and a radix included | `long` | 0 | 2,880 | 0, of the form, a decimal or the range |
| `parseDouble`, a whole `String` | `double` | 64: `Double.parseDouble`'s own, the same as calling it | | 0 |
| `parseDouble`, a range, or another `CharSequence` | `double` | 120: the range as a `String` (56), and the 64 | | 0 |
| `parseBigInteger`, a value a `long` holds | `BigInteger` (64) | 0 | | 0 |
| `parseBigInteger`, `123456789012345678901234567890`, a whole `String` | `BigInteger` (288) | 0 | | 0 |
| the same, a range | `BigInteger` (288) | 72: the range as a `String`, which `new BigInteger` takes | | 0 |
| `parseBigDecimal`, an integer a `long` holds | `BigDecimal` (40) | 0 | | 0 |
| `parseBigDecimal`, `-122.4194155`, whole or ranged | `BigDecimal` (40) | 40: the characters copied for the JDK's constructor, as `new BigDecimal(String)` copies them | | 0 |
| `parseLong` under bounds or a `multipleOf`, whole or ranged | `long` | 0 | 2,816, refused by a constraint | 0 |
| `parseDouble` under bounds, the value not at a bound's `double` | `double` | 64, as without them | | |
| `parseDouble` at a bound's `double`, or under a `multipleOf` | `double` | 184 and 456 in all: the 64, and the text's exact value to settle the verdict | | |
| `parseBigInteger` under bounds, a value a `long` holds | `BigInteger` (64) | 0 | | |
| `parseBigInteger` under bounds, `123456789012345678901234567890` | `BigInteger` (288) | 40: the value as a `BigDecimal`, to compare | | |
| `parseBigDecimal`, `-122.4194155`, under bounds | `BigDecimal` (40) | 40, as without them | | |
| `parseBigDecimal`, `-122.4194155`, under a `multipleOf` of `1e-7` | `BigDecimal` (40) | 312: the 40, and the unscaled value and its remainder | | |
| `NumberGrammar.isValid`, whole or ranged | `boolean` | 0 | | 0 |
| `NumberGrammar.scan` | `int` | 0 | | 0 |
| `NumberGrammar.tryParse` | `Optional<NumberForm>` | 176: the form, its strings and the `Optional` | | 0 |
| `NumberGrammar.parse` | `NumberForm` | 160 | 2,880; 2,912 for a text past the bound | |
| `parseHexFloat`, `-0x1.91eb851eb851fp1`, a whole `String` | `double` | 24: `Double.parseDouble`'s own | | 0 |
| the same, a range | `double` | 88: the range as a `String`, and the 24 | | 0 |
| `parseBinary32`, `-122.4194155`, a whole `String` | `float` | 304: `Float.parseFloat`'s own | | 0 |
| the same, a range | `float` | 360: the range as a `String`, and the 304 | | 0 |
| `parseHexFloat32`, `-0x1.91eb851eb851fp1` | `float` | 24: `Float.parseFloat`'s own | | 0 |
| `parseBinary32`, `0x7fff_ffff` | `float` | 0 | | |
| `parseBinary32`, `parseHexFloat` and `parseHexFloat32` under bounds, the value not at a bound's float | | as without them | | |
| A validating parser, `parseLong` whole, ranged or a `StringBuilder`, its refusal cleared and then keeping the reason and index, the constraint or the limit | `long` | 0 | | 0, of the form, a decimal, the range, a bound or the length |

A refusal returning a value it holds costs what the read allocated before it refused. That
is nothing for a text whose length the grammar refuses, a text that is no number of the grammar, a
special value, a decimal where integral decimals are not allowed, a decimal whose exponent
`parseBigDecimal` does not take, and, in `parseLong`, an integer past a `long` or refused by a bound. A
refusal that follows a conversion costs it:

| Refused | Bytes |
|---|---|
| `parseLong` of `1.5`, `DECIMAL`, and of `1e19`, `RANGE`, with `allowIntegralDecimals` | 144: the text's exact value |
| `parseDouble` of `1e400`, `REFUSE_OVERFLOW`, with `refuseOverflow` | 0: `Double.parseDouble`'s own |
| `parseDouble` of `2.5`, by a `max` of `1` | 56: `Double.parseDouble`'s own |
| `parseDouble` of `2.5`, by a `multipleOf` of `3` | 496: the 56, and the text's exact value |
| `parseBigDecimal` of `2.5`, by a `max` of `1` | 64: `new BigDecimal(String)`'s own |
| `parseBigInteger` of `1e99999999999`, `MAX_LENGTH`, with `allowIntegralDecimals` | 144: the text's exact value |

A `double` read costs what `Double.parseDouble` costs, because it is that call, and a ranged one a `String` of the
range besides, the JDK reading no other sequence. A conversion of its own could read a short decimal to a `double`
without either; at 64 to 120 bytes a read, it is not written.

Measured on JDK 25.0.2 (Oracle HotSpot, 64-bit, arm64), with compressed oops and class pointers and without compact
object headers, the layout every JDK from 21 to 26 has by default and `parseAllocation` sets on 27 and later,
**in the interpreter** (`-Xint`). The interpreter allocates exactly what the bytecode does, the same
on every run; compiled code only allocates less. So each figure is the most a call allocates.

A hex float's figures are the JDK's own read, and so the JDK's: on Java 21, `Double.parseDouble` allocates 584 bytes
for `-0x1.91eb851eb851fp1`, where Java 25's allocates 24, and each hex float read allocates that much more. The other
figures that are a JDK call's move with the JDK in the same way.

`NumberParseAllocationTest` holds the reads to these on whichever JDK runs it, and not the JDK to its own figures. Where
a figure is zero it asserts zero. Where a read is made of JDK calls it asserts exactly what those calls allocate, made
beside it. Where an exception is raised it asserts the figure here as a ceiling, with the caller's stack made up to
100 frames; on JDK 21, 25 and 27 the exception allocates the figure exactly. A call fails it only by allocating more,
since a figure guards against a regression and a JDK that allocates less has made none. `./gradlew parseAllocation`
runs it, and `test` runs it.

`FormatParseAllocationTest` holds the formats to the same, in the same task. A read of a `Rational` allocates its value
and nothing beyond, and a write of one whose parts a `long` holds allocates nothing, judged as a write by two `long`s
is; a read of a `Complex` allocates what reading its two parts as decimals does. A read by a value function whose
`of(long, long)` builds nothing allocates nothing, where the parts are within a `long`, and so does a write by two
`long`s, where the format judges no bound or step or where its bounds' parts, and the products of its step's and the
value's, are within a `long` too; a complex number's parts are handed as `long`s with `component(INTEGER)` alone. A
check of a text refused allocates nothing, on every format, and so does a check admitted where the value is a `long`, a
rational of two `long`s or a complex number of two under `component(INTEGER)`, and no bound needs a value of another
type; a try read allocates its `Optional` beyond that. A `readString` of a whole `String`, and a `write` of one,
allocate nothing more than the check does. A read of an integer, of any width, and a write of a `byte`, a `short`, an
`int` or a `long` into a sink of room enough allocate nothing; a write of a `BigInteger` allocates its digits' `String`
and nothing beyond. A read of a `double` or a `float`, hex floats included, allocates exactly what the parser's read of
the same spelling does. A refused read or write allocates nothing where the format's refusal answers an exception it
holds, of no stack trace, but the text it is handed: a write of NaN, whose text is a constant, of a `double` a binary32
format refuses as unwritable, which is handed none, and of two `long` parts past the length, which is handed none,
allocate nothing; a write of an integer of a primitive type allocates its digits' `String`, and of two `long` parts its
fraction's. A refused write of a `double` or a `float` past a bound makes its text first, as a read judges its length
first, and allocates that and its `String`, and nothing beyond. What a write of a `double`, a `float` or a `BigDecimal`
allocates is printed and not held: in the interpreter, 296 bytes for `-122.4194155` and 280 for the `float` nearest it
on JDK 21.0.12 and 27.0.1.1, and 448 for `19.90` on the first and 144 on the second.

## Speed

The figures are of the formats' parser, named by its reads, as in the section above. A read scans its text against the
grammar first and converts it second, so it costs the scan more than the JDK's own call, which judges less:
`Long.parseLong` takes `+1` and `007`, and `Double.parseDouble` takes `1.`, `NaN` and a trailing `d`. Nanoseconds a
call, median of 15 timed runs, each reading 4,096 texts 300 times (interquartile range in brackets), each read in a JVM
of its own and of five such JVMs the middle one, JDK 25.0.2, Apple M3 Max, JIT warmed, under `NumberGrammar.JSON`:

| Texts | The JDK | ltr8-number |
|---|---|---|
| integers of 1 to 19 digits | `Long.parseLong` 9.3 (9.2-9.3) | `parseLong` 22.9 (22.3-23.4) |
| the same | `new BigInteger(String)` 36.4 (34.8-42.3) | `parseBigInteger` 22.5 (21.7-23.2) |
| integers of 30 and 31 digits | `new BigInteger(String)` 125.2 (124.5-125.5) | `parseBigInteger` 149.8 (148.4-150.3) |
| decimals as JSON writes them: `412.07`, `-122.4194155`, `1.2345E-7` | `Double.parseDouble` 33.3 (32.7-35.1) | `parseDouble` 51.5 (51.4-53.6); a range of a buffer 56.6 (55.8-57.5) |
| the same | `new BigDecimal(String)` 16.9 (16.6-19.1) | `parseBigDecimal` 39.4 (39.1-40.4) |
| the integers of the first row, the scan alone | | `NumberGrammar.isValid` 6.2 (6.2-6.2) |

A `long` read and a `BigInteger` read of a value a `long` holds accumulate the digits themselves, so they cost the
scan and one pass; the others cost the scan and the JDK's call. For the wide integers, `NumberGrammar.isValid` followed
by `new BigInteger`, written by hand, takes 127.7.

A wider grammar costs a scan about the same. `NumberGrammar.scan` over 4,096 texts, a mix of integers and decimals with
and without an exponent, the median of five JVMs: under `JSON` 11.4 on JDK 21.0.12 and 13.3 on JDK 25.0.2; with
`allowPlusSign` and `allowLeadingPoint` 11.9 on JDK 21 and 12.3 on JDK 25; with `allowSeparators` 11.5 on JDK 21 and
13.3 on JDK 25; with `allowRadixPrefixes` and `allowSpecialValues` 11.6 on JDK 21 and 11.7 on JDK 25; with those five
12.0 on JDK 21 and 13.8 on JDK 25.

A bound on digits is asked only by a grammar that has one, and costs a number of a run no longer than its bound one
comparison. `NumberGrammar.scan` over 4,096 of RFC 9651's Integers and Decimals, a half of each, up to 15 digits and
up to 12 with one to three after the point, with `allowLeadingZeros` and `refuseExponent`, the median of seven JVMs
(the fastest and slowest in brackets): with the bounds 15, 12 and 3, 16.8 (14.8-17.0) on JDK 21.0.12, 21.4
(20.8-22.9) on JDK 25.0.2 and 20.9 (19.1-21.1) on JDK 27.0.1.1; with no bound, 16.1 (14.2-16.8), 21.2 (21.1-22.8) and
20.2 (20.0-21.3). `parseLong` over the Integers, with the bounds: 25.5 on JDK 21, 36.1 on JDK 25 and 35.0 on JDK 27;
with none, 25.3, 34.9 and 34.7.

The harness is not part of the build, and no test asserts a time.

## Building

```
scripts/fetch-suite.sh           # fetches the project's conformance suite, which the tests read
./gradlew build                  # compiles, generates the Javadoc and runs the tests
./gradlew publishToMavenLocal    # installs io.ltr8:ltr8-number:1.0.1-SNAPSHOT in ~/.m2
```

The build compiles for Java 21 on whichever JDK runs it, 21 or later, and the tests run on that JDK. To test on
another, run the build with `JAVA_HOME` set to it.

The tests include the project's conformance suite, which `scripts/fetch-suite.sh` copies into `.suite/` at the hub
commit the file `SUITE_PIN` names: from a clone of the hub beside this repository, `../ltr8-number`, when it holds that
commit, and otherwise from GitHub. Without it the tests fail, saying to run the script.

## Issues and contributions

Every port of the project answers the same questions, and the ports agree on a version's `MAJOR.MINOR`, which means the
same answers in each, but for the
[differences the hub lists](https://github.com/ltr8-io/ltr8-number/blob/main/docs/differences.md). The patch is each
port's own: a fix to that port alone, which changes no answer the suite asks for and moves no other port's number. The
hub keeps the project's conformance suite, texts and the answers every port must give, and this library passes every
case of it at the hub commit its file `SUITE_PIN` names, but those of octets that are no UTF-8, which it does not read.
The suite at version `MAJOR.MINOR` is the hub at the tag `vMAJOR.MINOR.0`.

A problem with this library, or with the project, is reported at the hub's
[issues](https://github.com/ltr8-io/ltr8-number/issues), whichever port it concerns. Pull requests are not accepted
here: the ports must answer alike, so a change is made by the project across every port at once, from an issue at the
hub, which a pull request to one port cannot do. The hub's
[CONTRIBUTING.md](https://github.com/ltr8-io/ltr8-number/blob/main/CONTRIBUTING.md) gives the policy in full.

## Origin

ltr8-number is written within [the TSON implementations](https://tson.io) for Java and TypeScript, which confirm it
first, and this port imports it from the Java one. It is written to know nothing of TSON (Typed Schema Object Notation)
and to be useful without it.

## Licence

Copyright (c) 2026, [Litterat Pty Ltd](https://litterat.io).

Apache License 2.0; see [LICENSE](LICENSE).
