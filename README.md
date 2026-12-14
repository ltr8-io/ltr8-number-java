# ltr8-number

ltr8-number is a Java library that reads a number's text in full, against a grammar the caller sets, and gives the
number's form as written and its exact value. The grammar's plainest setting reads exactly the `number` of
[RFC 8259](https://www.rfc-editor.org/rfc/rfc8259), JSON's, to 128 characters unless
[the caller sets another limit](#the-limit-on-a-texts-length). Its wider settings read forms other standards define: the
hexadecimal floating constant of C99, ISO/IEC 9899:1999 ([WG14](https://www.open-std.org/jtc1/sc22/wg14/www/standards)),
which [IEEE 754-2019](https://standards.ieee.org/ieee/754/6210/) names for a hexadecimal significand, and the special
values `.nan` and `.inf` of the core schema of [YAML 1.2.2](https://yaml.org/spec/1.2.2/).

`NumberGrammar` recognizes a text and decomposes it into the grammar's own components, as written (`NumberForm`,
`RationalForm`, `ComplexForm`); `NumberForms` reads a form to its exact `BigInteger` or `BigDecimal`. `NumberParser`
reads a text straight to a `long`, a `double`, a `BigInteger` or a `BigDecimal`, building no form, refuses what its
target does not hold, and judges the value against bounds and a step. `Rational` and `Complex` are an exact fraction
and an exact complex number.

The library keeps two things apart: a form preserves the text as written, digits, separators, radix and sign each as
they stand, and the value read from a form is the number's, so equal values read equal (`255` and `0xFF`, `.5` and
`0.5`, `1_000` and `1000`).

It is the Java port of the ltr8-number project, one library in several languages, whose hub is
[ltr8-io/ltr8-number](https://github.com/ltr8-io/ltr8-number). The documentation of the ltr8 libraries is published at
https://ltr8.io.

Nothing is released yet.

## Requirements

- Java 21 or later: the jar is compiled with `--release 21`.
- No dependencies.

The coordinates are `io.ltr8:ltr8-number`, and the module is `io.ltr8.number`, exporting the package
`io.ltr8.number`.

## What it implements

- **`NumberGrammar.JSON`**, every switch off: `parse` reads exactly RFC 8259 §6's `number`, in a
  text of 128 characters or fewer. The limit is this library's and not the RFC's, and
  `NumberGrammar.builder()` builds the same grammar with another, or with none.
- **The hex float** (`isHexFloat`, `parseHexFloat`) is C99's hexadecimal floating constant (ISO/IEC 9899:1999
  §6.4.4.2), the form IEEE 754-2019 §5.12.3 names for a hexadecimal significand. It differs from C99's in that the
  prefix is lowercase `0x` only, a point is followed by a digit (`0x1.p0` is refused), there is no suffix (`f`, `l`),
  and it may open with a sign.
- **The special values** `.nan`, `.inf` and `.infinity` follow YAML 1.2.2's core schema (§10.3.2), except that they
  are lowercase only and `.infinity` is also read. As there, `.nan` is never signed.
- **Everything else is a switch**, stated below: a leading `+`, a leading point, `_` separators, radix prefixes and
  the special values. The rational and complex forms are this grammar's own, read only through their entry points.

## The grammar

```java
NumberGrammar grammar = NumberGrammar.builder()   // every switch off until given
        .allowPlusSign(true)
        .allowLeadingPoint(true)
        .allowSeparators(true)
        .allowRadixPrefixes(true)
        .allowSpecialValues(true)
        .maxLength(1_000)                     // 128 until given; unlimitedLength() for none
        .build();                                 // immutable, and safe to share between threads
```

In ABNF ([RFC 5234](https://www.rfc-editor.org/rfc/rfc5234)), except that a quoted string matches its exact characters
rather than either case: the radix prefixes and the special values are lowercase only, and `e`/`E` and `p`/`P` are
each written out. A rule marked with a switch is absent where the switch is off. `number` is what `parse` reads,
and its four alternatives are pairwise disjoint; `rational`, `hex-float` and `complex` are each read only through
their own entry points (`parseRational`, `isHexFloat` and `parseHexFloat`, `parseComplex`), and `parseBinary32`
reads `number / hex-float`, under the switches of each.

```
number          = special-value / based-integer / float / integer
lead-sign       = "+" / "-"                         ; "+" only with allowPlusSign
sign            = "+" / "-"
sep             = "_"                               ; only with allowSeparators
digits          = DIGIT *( [sep] DIGIT )
decimal-natural = "0" / ( nonzero-digit *( [sep] DIGIT ) ) ; no leading zeros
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
exponent        = ( "e" / "E" ) [sign] digits
special-value   = [lead-sign] infinity / ".nan"     ; only with allowSpecialValues
infinity        = ".inf" / ".infinity"

rational        = [lead-sign] decimal-natural "/" denominator
denominator     = nonzero-digit *( [sep] DIGIT )
hex-float       = [lead-sign] "0x" hex-digits [ "." hex-digits ] hex-exponent
                / [lead-sign] "0x" "." hex-digits hex-exponent
hex-exponent    = ( "p" / "P" ) [sign] digits
complex         = [lead-sign] magnitude sign magnitude imag-unit
                / [lead-sign] magnitude imag-unit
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

An exponent's sign and the sign between a complex number's parts are never governed: RFC 8259 has the first, and the
second is the operator the form requires. Only `JSON` is named here, a published standard's; a consumer wanting
another grammar, every switch on included, builds it as above. A switch only adds texts: a text two grammars both
read is read to one form.

## Use

```java
NumberForm form = grammar.parse("0x1F");                       // NumberSyntaxException if not
Optional<NumberForm> maybe = grammar.tryParse(text);
boolean isOne = grammar.isValid(buffer, begin, end);           // a range of a larger CharSequence
RationalForm half = grammar.parseRational("1/2");              // and tryParseRational, isRational
ComplexForm z = grammar.parseComplex("3+4i");                  // and tryParseComplex, isComplex
boolean hex = grammar.isHexFloat("0x1.8p3");
double twelve = grammar.parseHexFloat("0x1.8p3");              // and tryParseHexFloat, as an OptionalDouble
float tenth = grammar.parseBinary32("0.1");                    // a number or a hex float, rounded once
int end = grammar.scan(buffer, begin, buffer.length());        // where the number opening the range ends
```

Each takes any `CharSequence`, whole or as a range `[begin, end)`, and reads it in place, by index. It must not change
during a call, and nothing retains it after the call returns.

`parseHexFloat` reads a hex float to the `double` nearest its value, and `parseBinary32` a number or a hex float to the
`float` nearest its value, each rounded once: a binary32 is never read through a `double`, which rounds
`0x1.000001000000001p0` and `1.0000000596046447753906251` twice and to the wrong `float`. A value past the largest
finite one is an infinity, one below the smallest a zero, each of the text's sign; neither is refused for its range.
A special value reads as what it says. Each judges the text by the grammar before the JDK reads it, the JDK taking
texts the grammar refuses (`0x1p0f`, ` 1`, `1.`). A refusal is `CHARACTER` or `END` at its index, a binary32's at the
end of the longer prefix either production begins with, and each has a ranged form taking a `NumberRefusal`, whose
`constraint` it calls for a text whose length an option refuses and for nothing else.

`scan` is for a tokenizer reading a number out of a larger text. It returns the index after the number, where the
next character, or the end, continues no number; or, where the text stops being a number first, `~index` (a negative
value) at the first character no number continues with. It commits as `parse` does: in `[1.x]` it refuses at `x`
rather than ending at `1`, and in `[1-2]` it ends at `-`. It has no limit on the text's length.

## What it refuses

A text of more than 128 characters is refused for its length, unless the caller sets another limit:
[below](#the-limit-on-a-texts-length). What follows is of a text within it.

Every entry point but `scan` reads the whole text or range, and a text the grammar does not match in full is no number,
never a prefix. So, under every grammar, `007`, `5.`, `1_`, `1__0`, `0X1F`, `+.nan`, `.NaN`, `3e`, `1/0`, `1/05` and
`3 4i` are refused. `tryParse` returns `Optional.empty()` and `isValid` `false`; `parse` throws a
`NumberSyntaxException` with a reason and an index into the caller's sequence. Every character before the index is as
the grammar requires.

| Reason | What is wrong | Index |
|---|---|---|
| `CHARACTER` | a character no text of the form continues with; a construct whose switch is off is refused here | that character |
| `END` | the text ends before its form is complete: an empty text, `-`, `1.`, `1e+`, `0x` | the end, one past the last character |
| `DECIMAL` | a decimal, with a point or an exponent, read as an integer (below) | the point, or the `e` where there is none |
| `SPECIAL_VALUE` | `.nan` or an infinity read to a target that has none | the number's first character |
| `RANGE` | a value the target does not hold (below) | the number's first character |

A grammar's entry points refuse with the first two; the last three are a `NumberParser`'s, which refuses a value
its options exclude with a `NumberConstraintException` instead (below). `1e` is refused at its
end, not at the `e`: no text that `e` begins is a number, so the scan commits to the exponent and finds it missing.

### The limit on a text's length

Every read but `scan` has a limit on the length of its text, and it is there whether or not the
caller sets one. It is this library's own and no standard's: RFC 8259 sets none, and lets an
implementation set limits on the range and precision of numbers.

| What is read | Default | What is counted |
|---|---|---|
| a number, a rational, a complex or a hex float, by every entry point but `scan` | 128 | characters of the text |
| besides, the integer `parseBigInteger` reads from a decimal, with `allowIntegralDecimals` | 128 | decimal digits of its value, those its exponent adds among them |

The length is the text's own `length()`, or `end - begin` where a range is read: signs, points,
separators, prefixes and letters are in it, and both parts of a rational or a complex. An unsigned
256-bit integer fits, at 78 digits, and at 103 characters with a separator every three. A large
`double` written out with no exponent does not, at up to 309 digits, nor does a 2,048-bit integer,
at 617.

**It is told from a malformed text by its type.** The length is judged first, before any character
is read for its form, so a text past the limit is refused for its length whether or not it is a
number, at a cost that does not grow with the text. The refusal is a `NumberConstraintException`,
whose `constraint()` is `MAX_LENGTH` and which has no index. A text that is no number is a
`NumberSyntaxException`. A read given a `NumberRefusal` calls its `constraint` for the one and its
`syntax` for the other.

A read that answers nothing, `tryParse` or `isValid`, answers the same for both. A caller that reads
a token as text where it is no number must tell them apart, or a long number becomes text with
nothing said. `scan` has no limit, builds nothing, and tells whether the token has a number's form:

```java
Optional<NumberForm> form = grammar.tryParse(token);
if (form.isEmpty() && grammar.scan(token, 0, token.length()) == token.length()) {
    // a number longer than the limit, and not text
}
```

**To raise it**, a caller gives the grammar another:

```java
NumberGrammar longer = NumberGrammar.builder().maxLength(1_000).build();       // JSON's number, to 1,000 characters
NumberParser wide = NumberParser.builder(longer).build();
BigInteger modulus = wide.parseBigInteger("1".repeat(617));                    // refused under NumberGrammar.JSON
```

**To take it away**, a caller says so, and bounds the length of the text itself:

```java
NumberGrammar unlimited = NumberGrammar.builder().unlimitedLength().build();
```

What a text costs is then the text's to choose. A `BigInteger` or a `BigDecimal` takes the JDK a time
that grows with the square of its digits: 1,000,000 digits took 19 s on JDK 25.0.2. With
`allowIntegralDecimals`, `parseBigInteger` writes out every zero an exponent adds, so the eleven
characters `1e646456992` took seven minutes there and a quarter of a gigabyte. A `long`, a `double`
and a `float` cost a time linear in the text. No read raises an error of the JDK's for a value too
large: an integer that no `BigInteger` holds, one of 2^2147483647 or more, is refused as `RANGE`,
and is judged so before it is built.

**To ask for a length**, `minLength` refuses a text of fewer characters and `length` one of any other
number, as `MIN_LENGTH` and `LENGTH`. Neither has a default. They are counted, judged and refused as
`maxLength` is, in the order `minLength`, `maxLength`, `length`, and the refusal names the first
broken. A `length` takes the place of `maxLength`'s default, so a text of any other length is refused as
`LENGTH`, and the digits of an integer are held to 128 or to the `length`, whichever is more. A
`minLength` does not: one above 128 needs a `maxLength` beside it.

```java
NumberGrammar account = NumberGrammar.builder().length(12).build();   // JSON's number, in exactly 12 characters
```

Options that admit no number build no grammar, and `build()` throws an `IllegalArgumentException`: a
negative, a `maxLength` or a `length` of 0, a `minLength` above `maxLength`, given or by default, and a
`length` below the `minLength` or above the `maxLength` given.

**The limit is of the text and not of the value.** `1e999999999` is eleven characters, and
`parseBigDecimal` reads it. A caller that wants no value past some size sets
[`max`](#the-constraints), and no bound moves the limit: a `min` of 5,000 digits builds a parser,
whose reads still refuse a text of 129 characters.

## The typed reads

```java
NumberParser parser = NumberParser.builder(NumberGrammar.JSON)   // a grammar, and every option off until given
        .allowIntegralDecimals(true)
        .min(BigDecimal.ZERO)                                    // and exclusiveMin, max, exclusiveMax
        .multipleOf(new BigDecimal("0.01"))
        .build();                                                // immutable, and safe to share between threads
long id = parser.parseLong("1234567890123");                     // NumberSyntaxException if not
double d = parser.parseDouble(buffer, begin, end, NumberRefusal.throwing());
BigDecimal price = parser.parseBigDecimal("19.90");              // scale 2
```

Each read scans the text as `parse` does and converts it, building no form: by the JDK's own conversion where one
reads the text exactly (`Double.parseDouble`, `new BigDecimal`, `new BigInteger`), and by its own exact accumulation
for a `long`. A radix prefix and separators read to the value they spell. Nothing is lost silently: a value the target
does not hold is refused with a reason.

| Read | Returns | Refuses |
|---|---|---|
| `parseLong` | the integer, a radix's included | `RANGE` outside `-2^63` to `2^63 - 1`; `SPECIAL_VALUE`; `DECIMAL` for any decimal, or, with `allowIntegralDecimals`, one whose value is not an integer |
| `parseDouble` | the `double` nearest the value; a special value as what it says; `-0` and `-0.0` as `-0.0` | `RANGE` where the value rounds to an infinity |
| `parseBigInteger` | the integer, a radix's included | `SPECIAL_VALUE`; `DECIMAL` as `parseLong`; the constraint `MAX_LENGTH` for a decimal whose integer has more digits than the grammar's limit; `RANGE` past what a `BigInteger` holds, which no text within the default limit reaches |
| `parseBigDecimal` | the value with its scale as written (`1.50` is scale 2, `1e3` scale -3); an integer, of any radix, scale 0 | `SPECIAL_VALUE`; `RANGE` where the scale is beyond an `int`, as `BigDecimal` holds one, zero included |

Rounding to the nearest `double` is accepted, to zero included: `1e-400` reads as `0.0` and `-1e-400` as `-0.0`.
With `allowIntegralDecimals`, `1.0`, `1e3` and `100e-2` read as integers, and `1.5` and `1e-1` are still refused; the
value is judged on its digits with the point moved by the exponent, so a zero with any exponent is `0`. A `BigInteger`
read of such a decimal writes out every digit, so the grammar's limit is held on those too: under the default, `1e127`
is read, and `1e128` and `1e100000000` are refused before they are built.

### The constraints

`min`, `exclusiveMin`, `max`, `exclusiveMax` and `multipleOf` each take an exact `BigDecimal`. A read judges the value
it holds against the lower bound, then the upper, then `multipleOf`, and refuses the first it breaks with a
`NumberConstraintException` whose `constraint()` names it (`MIN`, `EXCLUSIVE_MIN`, `MAX`, `EXCLUSIVE_MAX`,
`MULTIPLE_OF`). A text the read cannot take is refused for that first, with its `Reason`: `1.5` read as a `long` is
`DECIMAL` whatever the bounds, and one whose length the grammar's options refuse is refused for that
whatever they are, as is an integer of more digits than `maxLength`. The one exception is `parseBigInteger`'s
`RANGE`, which an integer past what a `BigInteger` holds is refused with only where no constraint refuses it: with
`allowIntegralDecimals`, no limit on the length and a `max` of `10`, `1e99999999999` is `MAX`, and `RANGE` for the
other three reads.

Every constraint judges the exact value the text writes, whatever the read's target, so the four reads of one text
agree on every verdict, and a value is a multiple where the division is exact (`0.3` of `0.1`, `-7.5` of `2.5`).

| Read | Under the constraints |
|---|---|
| `parseLong`, `parseBigInteger` | the integer, as written; a bound outside a `long` admits every `long` or none |
| `parseBigDecimal` | the value, whatever its scale: `5.00` equals a bound of `5` |
| `parseDouble` | the text's value, not the `double` it rounds to: `0.1` is admitted under `max` `0.1` and is a multiple of `0.1`, though the `double` nearest `0.1` is above it and no multiple of it; `0.10000000000000001`, which rounds to the same `double`, is refused under that `max`. So a value admitted under an exclusive bound may round onto it: `1e-400` under `exclusiveMin` `0` reads as `0.0`. `.nan` breaks every bound and is no multiple; `.inf` meets every lower bound and breaks every upper, `-.inf` the reverse, and neither is a multiple. |

`build()` throws an `IllegalArgumentException` naming the options where they cannot hold together: `min` and
`exclusiveMin` both set, or `max` and `exclusiveMax`; a `multipleOf` that is not greater than zero; and options that
admit no value: the lower bound greater than the upper, the two one value and either exclusive, or no multiple of
`multipleOf` between them. Bounds that admit only fractions (`min` `0.2`, `max` `0.8`) are coherent, and an integer
read refuses every value under them. With both bounds and a `multipleOf` set, `build()` writes out how many multiples
reach each bound, so its time grows with the digits of those counts, and with their square on Java 21, where a `max` of
`1e200000` over a `multipleOf` of `1` takes ten seconds: a caller that takes options from an untrusted source limits
their exponents first.

**What protects a reader of untrusted text** is the limit on the text's length, which every read has
unless the caller takes it away. Within it, no read multiplies an exponent out past the limit's own
number of digits: `parseBigInteger` refuses such an integer, a `double` or `BigDecimal` read never
multiplies one out, and a constraint is judged on the position of the leading digit before any digit
is. So `1e100000000` costs what `1e1` does. A reader that raises the limit, or takes it away, and
allows integral decimals sets both bounds, or reads to a `long`: an upper bound refuses
`1e100000000` and a lower bound `-1e100000000` before either is built. A `multipleOf` alone does not,
nor does a bound on the other side.

### The caller's refusal

The whole-text reads throw. The ranged read takes a `NumberRefusal<T>`, which answers a refusal and returns the read's
result or throws: the caller's own exception, or a value standing for the refused one. Its one abstract method,
`syntax`, receives the sequence, the range, the reason and the index; `constraint` receives the sequence, the range
and the constraint broken, and throws what the whole-text reads throw unless it is overridden. With both given, a
refusal builds no library exception. A caller that writes `syntax` alone, as one lambda, is thrown a
`NumberConstraintException` for a text whose length the grammar refuses, whether or not its parser has a bound.
`NumberRefusal.throwing()` is the one the whole-text reads use.

```java
long n = parser.parseLong(buffer, begin, end, (text, b, e, reason, index) -> {
    throw new BadRequest("not an integer at " + index);
});
```

A `long` or `double` read returns its primitive and boxes nothing; it unboxes what a refusal returns, so a `Long` or
`Double` held in a field costs nothing, and a literal is boxed by the function, not the read.

## The values

- `NumberForms.toBigInteger` and `toBigDecimal` read an integer, based-integer or float form to its exact value;
  `toBigDecimal` throws `ArithmeticException` for a value whose scale lies outside an `int`, as `BigDecimal` holds
  one (`1e2147483649`), and each throws it for a form of more digits than a `BigInteger` holds, over 646 million. A
  form is the text's, so it is no longer than the grammar's limit.
  `floatToken` writes a `float` or `double` back in the grammar with every switch on, the special values as `.nan`,
  `+.inf` and `-.inf`. It takes any `Number`, and narrows one of another type to a `double` first, losing what that
  does not hold.
- `Rational` is a numerator and a strictly positive denominator, preserved as written (2/4 stays 2/4) and compared by
  value (2/4 equals 1/2). `Complex` is a real and an imaginary `BigDecimal`, compared by the record's own equality.

## What a parse allocates

Bytes allocated per call, under `NumberGrammar.JSON`, for `1234567890123`, `-122.4194155` and a 30-digit integer, and
refused for `12x`. **Beyond the value** is what a successful call allocates and drops: its bytes less those of the
value built directly. A `long` and a `double` are no object, so every byte of those reads is beyond. A thrown refusal
is the exception, its message and its stack trace, most of it the stack trace, which grows with the caller's stack:
these were measured with the read called from a frame 94 deep. A refusal function returning a value it holds is
measured for each read.

The text is scanned in place, so a whole text, a range `[begin, end)` and a `StringBuilder` cost the same to scan;
each is measured.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `parseLong`, whole, ranged or a `StringBuilder`, separators and a radix included | `long` | 0 | 2,984 | 0, of the form, a decimal or the range |
| `parseDouble`, a whole `String` | `double` | 64: `Double.parseDouble`'s own, the same as calling it | | 0 |
| `parseDouble`, a range, or another `CharSequence` | `double` | 120: the range as a `String` (56), and the 64 | | 0 |
| `parseBigInteger`, a value a `long` holds | `BigInteger` (64) | 0 | | 0 |
| `parseBigInteger`, `123456789012345678901234567890`, a whole `String` | `BigInteger` (288) | 0 | | 0 |
| the same, a range | `BigInteger` (288) | 72: the range as a `String`, which `new BigInteger` takes | | 0 |
| `parseBigDecimal`, an integer a `long` holds | `BigDecimal` (40) | 0 | | 0 |
| `parseBigDecimal`, `-122.4194155`, whole or ranged | `BigDecimal` (40) | 40: the characters copied for the JDK's constructor, as `new BigDecimal(String)` copies them | | 0 |
| `parseLong` under bounds or a `multipleOf`, whole or ranged | `long` | 0 | 2,992, refused by a constraint | 0 |
| `parseDouble` under bounds, the value not at a bound's `double` | `double` | 64, as without them | | |
| `parseDouble` at a bound's `double`, or under a `multipleOf` | `double` | 560 and 600 in all: the 64, and the text's exact value to settle the verdict | | |
| `parseBigInteger` under bounds, a value a `long` holds | `BigInteger` (64) | 0 | | |
| `parseBigInteger` under bounds, `123456789012345678901234567890` | `BigInteger` (288) | 40: the value as a `BigDecimal`, to compare | | |
| `parseBigDecimal`, `-122.4194155`, under bounds | `BigDecimal` (40) | 40, as without them | | |
| `parseBigDecimal`, `-122.4194155`, under a `multipleOf` of `1e-7` | `BigDecimal` (40) | 312: the 40, and the unscaled value and its remainder | | |
| `NumberGrammar.isValid`, whole or ranged | `boolean` | 0 | | 0 |
| `NumberGrammar.scan` | `int` | 0 | | 0 |
| `NumberGrammar.tryParse` | `Optional<NumberForm>` | 176: the form, its strings and the `Optional` | | 0 |
| `NumberGrammar.parse` | `NumberForm` | 160 | 2,984; 3,128 for a text past the limit | |
| `NumberGrammar.parseHexFloat`, `-0x1.91eb851eb851fp1`, a whole `String` | `double` | 24: `Double.parseDouble`'s own | | 0 |
| the same, a range | `double` | 88: the range as a `String`, and the 24 | | 0 |
| `NumberGrammar.parseBinary32`, `-122.4194155`, a whole `String` | `float` | 304: `Float.parseFloat`'s own | | 0 |
| the same, a range | `float` | 360: the range as a `String`, and the 304 | | 0 |
| `NumberGrammar.parseBinary32`, `-0x1.91eb851eb851fp1` | `float` | 24: `Float.parseFloat`'s own | | |
| `NumberGrammar.parseBinary32`, `0x7fff_ffff` | `float` | 272: the digits as a `String`, and the `BigInteger` rounded | | |

A refusal function returning a value it holds costs what the read allocated before it refused. That
is nothing for a text whose length the grammar refuses, a text that is no number of the grammar, a
special value, a decimal where integral decimals are not allowed, and, in `parseLong`, an integer
past a `long` or refused by a bound. A refusal that follows a conversion costs it:

| Refused | Bytes |
|---|---|
| `parseLong` of `1.5`, `DECIMAL`, and of `1e19`, `RANGE`, with `allowIntegralDecimals` | 24: the digits copied |
| `parseDouble` of `1e400`, `RANGE` | 0: `Double.parseDouble`'s own |
| `parseDouble` of `2.5`, by a `max` of `1` | 56: `Double.parseDouble`'s own |
| `parseDouble` of `2.5`, by a `multipleOf` of `3` | 464: the 56, and the text's exact value |
| `parseBigDecimal` of `2.5`, by a `max` of `1` | 64: `new BigDecimal(String)`'s own |
| `parseBigDecimal` of `1e2147483649`, `RANGE` | 2,872: the JDK's exception, which the read catches, its stack trace included |
| `parseBigInteger` of `1e99999999999`, `MAX_LENGTH`, with `allowIntegralDecimals` | 48: the digits copied |
| the same with no limit, `RANGE` | 160: the digits copied, and the `BigInteger` of those that are not zeros |

A `double` read costs what `Double.parseDouble` costs, because it is that call, and a ranged one a `String` of the
range besides, the JDK reading no other sequence. A conversion of its own could read a short decimal to a `double`
without either; at 64 to 120 bytes a read, it is not written.

Measured on JDK 25.0.2 (Oracle HotSpot, 64-bit, arm64), with compressed oops and class pointers and without compact
object headers, **in the interpreter** (`-Xint`). The interpreter allocates exactly what the bytecode does, the same
on every run; compiled code only allocates less. So each figure is the most a call allocates.

A hex float's figures are the JDK's own read, and so the JDK's: on Java 21, `Double.parseDouble` allocates 584 bytes
for `-0x1.91eb851eb851fp1`, where Java 25's allocates 24, and each hex float read allocates that much more. The other
figures that are a JDK call's move with the JDK in the same way.

`NumberParseAllocationTest` holds the reads to these on whichever JDK runs it, and not the JDK to its own figures. Where
a figure is zero it asserts zero. Where a read is made of JDK calls it asserts exactly what those calls allocate, made
beside it. Where an exception is raised it asserts a ceiling, a quarter above the figure here, as the stack trace is
the caller's. `./gradlew parseAllocation` runs it, and `test` runs it.

## Speed

A read scans its text against the grammar first and converts it second, so it costs the scan more than the JDK's own
call, which judges less: `Long.parseLong` takes `+1` and `007`, and `Double.parseDouble` takes `1.`, `NaN` and a
trailing `d`. Nanoseconds a call, median of 15 timed runs, each reading 4,096 texts 300 times (interquartile range in
brackets), each read in a JVM of its own, JDK 25.0.2, Apple M3 Max, JIT warmed, under `NumberGrammar.JSON`:

| Texts | The JDK | ltr8-number |
|---|---|---|
| integers of 1 to 19 digits | `Long.parseLong` 27.4 (27.1-28.1) | `parseLong` 37.8 (37.4-38.4) |
| the same | `new BigInteger(String)` 50.7 (50.3-51.5) | `parseBigInteger` 38.5 (38.5-38.6) |
| integers of 30 and 31 digits | `new BigInteger(String)` 76.7 (76.0-77.9) | `parseBigInteger` 196.6 (195.0-198.2) |
| decimals as JSON writes them: `412.07`, `-122.4194155`, `1.2345E-7` | `Double.parseDouble` 103.2 (103.0-104.1) | `parseDouble` 120.7 (120.0-121.2); a range of a buffer 127.2 (126.9-128.6) |
| the same | `new BigDecimal(String)` 34.5 (34.1-35.0) | `parseBigDecimal` 61.8 (60.6-62.4) |
| the integers of the first row, the scan alone | | `NumberGrammar.isValid` 17.2 (17.2-17.2) |

A `long` read and a `BigInteger` read of a value a `long` holds accumulate the digits themselves, so they cost the
scan and one pass; the others cost the scan and the JDK's call. A wide `BigInteger` costs more than the two measured
apart, as does `NumberGrammar.isValid` followed by `new BigInteger` written by hand (181 ns).

The harness is not part of the build, and no test asserts a time.

## Building

```
scripts/fetch-suite.sh           # fetches the project's conformance suite, which the tests read
./gradlew build                  # compiles, generates the Javadoc and runs the tests
./gradlew publishToMavenLocal    # installs io.ltr8:ltr8-number:1.0.0-SNAPSHOT in ~/.m2
```

The build compiles for Java 21 on whichever JDK runs it, 21 or later, and the tests run on that JDK. To test on
another, run the build with `JAVA_HOME` set to it.

The tests include the project's conformance suite, which `scripts/fetch-suite.sh` copies into `.suite/` at the hub
commit the file `SUITE_PIN` names: from a clone of the hub beside this repository, `../ltr8-number`, when it holds that
commit, and otherwise from GitHub. Without it the tests fail, saying to run the script.

## Issues and contributions

Every port of the project answers the same questions, and the same version number means the same answers in each, but
for the [differences the hub lists](https://github.com/ltr8-io/ltr8-number/blob/main/docs/differences.md). The hub
keeps the project's conformance suite, texts and the answers every port must give, and this library passes every case
of it at the hub commit its file `SUITE_PIN` names.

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
