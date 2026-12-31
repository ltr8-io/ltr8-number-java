# ltr8-number — a number's text and its value

A Java library, `io.ltr8.number`, that reads a number's text in full and gives its exact value: RFC 8259's `number`,
and the forms other standards define. Its runtime dependencies are of the ltr8 family alone: it may depend on another
ltr8 library, and on nothing outside the family. It has one, ltr8-unicode-units (`io.ltr8:ltr8-unicode-units`, module
`io.ltr8.unicode.units`), at 1.0.0: a text's length in code points is that library's, and this one holds no copy
of it. Where the JDK answers one of those questions alike and faster,
ltr8-unicode-units takes the JDK's answer itself; this library does not go round it.

`NumberGrammar` reads a text of a bounded length against a grammar of seven switches and three bounds on digits,
whole or as a range of a larger `CharSequence`, to the forms as written (`NumberForm`, `RationalForm`, `ComplexForm`),
or a scan's end; `NumberForms` reads a form to its exact value. Five formats, each built by its own builder under one
set of options, read a text straight to a host type and write the value back as text: `IntegerFormat` a `byte`, a
`short`, an `int`, a `long`, a `BigInteger`, and an unsigned `long` and `int` as their bits, under an `IntegerSize`
where given; `DecimalFormat` a `BigDecimal`; `FloatFormat` a `float` and a
`double` of one IEEE 754 width, and a hex float; `RationalFormat` a `Rational`; and `ComplexFormat` a `Complex`. Each
has `STANDARD`, the format of no option set, and nests its own `ReadRefusal` and `WriteRefusal`. `RationalValue` and
`ComplexValue` make a caller's own type of the parts a read admits. `DecimalWriter` writes a `BigDecimal` to a number
of places; `Rational` and `Complex` are the exact values the JDK lacks. `NumberParser` and `NumberRefusal` are
package-private: the formats read through them, and no caller sees them. The library is written and confirmed first
within the TSON implementations for Java and TypeScript, and imported here from the Java one. What it answers is
settled at the hub.

`README.md` is the account a consumer reads. Outstanding work is the hub's issues, and this repository keeps no list
of its own.

This repository is the Java port of the ltr8-number project, one library in several languages, managed from its hub,
`../ltr8-number` (`ltr8-io/ltr8-number`). The hub holds what every port shares: the issues, the conformance suite
(`conformance/`), each question's name in each language (`docs/surface.md`), the differences that are deliberate
(`docs/differences.md`) and the rules of a release (`docs/releasing.md`).

- **No port is the reference.** Two ports that differ are settled by the standard that defines the form, and never by
  what another port answers.
- **The value's type is the host's, where it has one.** A number's value is answered with the JDK's own type for it,
  preferably an immutable one, and no new type is defined beside it: the library parses strictly itself, answers with
  the JDK's type, and adds what the type lacks as functions over it. Where the JDK has no such type, or its type
  cannot hold the standard's value exactly, the library defines its own. The ports agree in their answers, not in
  their types.
- **A parser refuses with a typed syntax exception** that carries a stable reason code and an index, and nothing
  returns null. The reason and the index are the contract between ports; the message is this port's own. A check that
  answers a boolean, with no exception, may stand beside a parser.
- **A change starts from an issue at the hub**, which commits and pull requests reference as
  `Refs ltr8-io/ltr8-number#N` and never close: an issue that names ports is closed at the hub, when its fix is released
  in every port it names. No issue is opened in this repository, and no pull request is taken from outside the
  project: a change is made across every port at once.
- **The ports agree on `MAJOR.MINOR`, and the patch is this port's own**. Every port at `X.Y` gives the answers of the
  conformance suite at `X.Y`, which is the hub at the tag `vX.Y.0`, but for the differences `docs/differences.md`
  lists. A minor or major version changes what a caller sees, and is released in every port together. A patch fixes
  this port alone: a defect against the suite, the cost, the build, or packaging that Java alone needs and that breaks
  no dependent. It changes no answer the suite asks for, and moves no other port's number. A prerelease, `-SNAPSHOT`,
  is this port's own and claims no alignment.

The TSON implementation for Java is `litterat/ltr8-io-tson-java`, where the library is prepared as its module
`ltr8-number`. A commit imported from there carries an `Imported-from:` trailer naming the original, and an issue or
pull request such a message names is that repository's (`litterat/ltr8-io-tson-java#N`).

## Build

```
scripts/fetch-suite.sh           # the conformance suite at the hub commit SUITE_PIN names, into .suite/
./gradlew build                  # compiles, generates the Javadoc (doclint) and runs the tests
./gradlew test --tests "io.ltr8.number.<a test class>"
./gradlew parseAllocation        # the two *ParseAllocationTest classes alone, in the interpreter; `test` runs them
./gradlew publishToMavenLocal    # unsigned, and needs no key
scripts/check-line-length.sh     # lines this working tree adds over 125 characters
```

The build compiles for Java 21 on whichever JDK runs it. The tests run on that JDK, so a change is tested on Java 21
and on the latest by running the build under each (`JAVA_HOME`).

JDKs on the development machine are installed with SDKMAN, one directory a version under
`~/.sdkman/candidates/java/` (list it for what is there): `JAVA_HOME=~/.sdkman/candidates/java/<version> ./gradlew build`.

The module is `io.ltr8.number`, and exports the one package of that name.

The tests include the project's conformance suite, which `HubVectorsTest` reads through `HubSuite` from
`.suite/cases/`: the hub's `conformance/cases/` at the commit `SUITE_PIN` names, whose `README.md` is the contract the
reader is written to. `scripts/fetch-suite.sh` fetches it, from the sibling `../ltr8-number` when that holds the commit
and otherwise from GitHub, replaces a `.suite/` at another commit and leaves one at the pin alone. CI runs it before
the build. Without `.suite/`, or with `.suite/PIN` other than `SUITE_PIN`, the reader fails and says to run the
script; it never skips. `.suite/` is ignored by git and is in no jar. `HubVectorsTest` judges each case through every
entry point. Each format that writes an accepted case's `written` reads it back, held to the value the case's read
gave; a spelling out of bounds is written and read back by the format of the case's options with each bound `written`
breaks lifted, `maxLength` to its ceiling of 1,024, but where `written` is longer than that. It skips the cases of
octets that are no UTF-8, which no `CharSequence` holds and the hub's `docs/differences.md` declares. Moving the pin is
a change of its own, and the report gives the count of cases run and of those skipped, which `HubVectorsTest` asserts.

That count is not in the build's output, as Gradle does not show what a test prints. The suite's last test prints it,
and it is kept in the test's result: `grep "cases run" build/test-results/test/*HubVectorsTest.xml`.

## A change

All work goes through a pull request: a branch off `main`, a pull request against `main`, and nothing committed to
`main` directly. A commit to a branch waits for nothing.

A pull request of code is assessed by an agent that did not write it, one given this repository and the pull request
and nothing else, and its assessment is a comment on the pull request. Code is everything but prose: sources, tests,
the build, the workflow and the scripts. A pull request of documentation alone, the Markdown files, needs no
assessment. The hub's manager merges, as a merge commit, when the assessment is clean and CI is green for the head
commit. A finding goes back to the writer, and the pull request is assessed again.

Whoever writes a change does not assess it and does not merge it.

### Before a pull request

Run these and report the results; fix what fails.

1. **Tests for the area, then `./gradlew build`, on Java 21 and on the latest Java installed.** The build compiles for
   21 whichever JDK runs it, and the tests run on that JDK: `JAVA_HOME=<jdk> ./gradlew build` for each. `build` runs
   javadoc, so a dangling `{@link}` fails here. Count the tests that ran from `build/test-results`, not the last line.
2. **A fix's test fails without the fix.** Undo the main-code change in the working tree, rerun the new test, watch it
   fail, restore. Say in the report that you did. A test that passes either way guards nothing.
3. **`scripts/check-line-length.sh main`**: lines the branch adds over 125 *characters*. Long lines already in a
   touched file are not this change's to fix.
4. **Comments in every edited class say why, never what**: the ones the edit made untrue or unnecessary are deleted,
   and none was added to describe the change (Conventions).
5. **`README.md` says what the library now does.** A change a caller can see changes the README in the same pull
   request.
6. **This file's invariants are updated only if an invariant changed**, and each still names the test that holds it.
7. **Check the hub's open issues**, which are the outstanding work (`gh issue list -R ltr8-io/ltr8-number`). Ask of
   *each* "does this branch settle it, or make it false?", not only the issue the work started from, and name each
   one that it does in the report, for the manager. Closing an issue is the hub's.

### The pull request

1. The issue at the hub that the work starts from (`gh issue view <n> -R ltr8-io/ltr8-number`): the defect or the goal,
   with the reproduction, and the durable record of *why*. It exists before the work does. No issue is opened in this
   repository; where the work has none at the hub, say so and wait for it.
2. One commit, or the cadence the manager set; the message ends `Refs ltr8-io/ltr8-number#N`, then the co-author line.
   Never a closing keyword (`Closes`, `Fixes`), in the commit or in the pull request: it would close the hub issue at
   the merge, and an issue that names ports closes when its fix is released in every port it names.
3. `git push -u origin <branch>`, then `gh pr create --base main`.
4. CI, matched to the head commit: `gh pr checks --watch` can return at once with the *previous* commit's finished
   run.

   ```
   SHA=$(git rev-parse HEAD)
   gh run list --commit "$SHA" --json databaseId,status,conclusion
   gh run watch <id> --exit-status        # never piped: a pipe reports the last command's status
   ```

   Report the pull request's link and the conclusion for that SHA. Then stop: the assessment and the merge are not
   the writer's.

## Releasing

A release waits for the owner's word for that version, and it is the one thing here that does. It goes to Maven
Central as one signed archive, and once published it is permanent. A minor or major version is the project's: every
port releases it together, each by its own steps, under the rules of the hub's `docs/releasing.md`, and a port with
nothing to change still releases the number. A patch is this port's own: it is released here alone, by the same steps,
and moves no other port's number. Only Gradle's own plugins take part; the upload is `curl`.

1. A pull request sets `version` in `build.gradle.kts` to the release, and its merge commit is tagged `v<version>`.
2. `./gradlew centralBundle`, on that tag, makes `build/central/ltr8-number-<version>-central-bundle.zip`: the jars, the
   POM and the module metadata, each with its signature and checksums. It refuses a snapshot. The signer is the `gpg`
   on the path, with its default key or the one `signing.gnupg.keyName` names in `~/.gradle/gradle.properties`. A
   machine with no keyring passes the private key, ascii-armoured, in `ORG_GRADLE_PROJECT_signingKey` and its
   passphrase in `ORG_GRADLE_PROJECT_signingPassword`.
3. `scripts/upload-central-bundle.sh <the zip>` uploads it, with a Central Portal user token in
   `CENTRAL_TOKEN_USERNAME` and `CENTRAL_TOKEN_PASSWORD`. Maven Central validates the bundle and holds it.
4. The owner publishes the held deployment in the Central Portal. Nothing else publishes it.
5. A pull request sets `version` to the next snapshot, and the README's coordinates name the version released.

## Conventions

- Java 21. A runtime dependency is another ltr8 library and nothing outside the family, and there is one,
  ltr8-unicode-units; JUnit (Jupiter) for tests only.
- **A comment says why, never what.** The code says what it does and a test's name says what must hold. A comment
  earns its place with the invariant a reader would break or the reason the obvious alternative is wrong. Present
  tense, current contract: no dates, no "used to", no "no longer". An edit deletes the comments it makes untrue.
- Public API (the exported package) is the one place a comment says what: what a caller may pass and what comes back.
  Javadoc and the README describe the standards in words that read without them.
- A behaviour is pinned by a test that asserts results exactly, and a fix's test is shown to fail without the fix.
- Lines are at most 125 characters, comments and code.
- No literal control, BOM, NEL, LS or PS character and no lone surrogate in source or tests: `\uXXXX` escapes.
- Every jar carries `LICENSE` and `NOTICE` in its `META-INF`. `LICENSE` is the one every ltr8 repository carries.

## Invariants

Each is easy to break silently; the test that holds it is named.

- **The grammar is hand-written, one method per ABNF rule** (`NumberScanner`), and main code uses no
  `java.util.regex` (`NoRegexTest`, over the compiled classes): a pattern is stated in a dialect no other port shares,
  and I-Regexp has no groups to extract a form with. The scanner is single-pass and commits on the character that opens
  an optional group (a fraction, an exponent, a radix prefix), so a refusal's index is the first character no number
  continues with. `NumberScannerEquivalenceTest` holds it to a regex oracle written from the hub's ABNF for each of the
  128 grammars of the seven switches, forms and refusal indexes alike.
- **A text's length comes before every other refusal, and every read but `scan` has a bound**, 128 code points until a caller
  gives another, of 1,024 at most, in the JSON grammar too, which each format answers as `maxLengthCeiling()` from the figure
  its builder's check is held to (`MaxLengthCeilingTest`). The refusal is the constraint `MIN_LENGTH` or `MAX_LENGTH` through
  every read, never a syntax refusal, has no index, and carries the option's figure as `bound()`; a format's refusal is
  handed it by `length`, with the count. `IntegerFormat.readBigInteger`, through the parser's `parseBigInteger`, holds
  `maxLength` on the digits of an integral decimal's integer written out, after `DECIMAL` and before the bounds, and
  `readLong` and the narrower reads hold it to the text alone, as the hub's rule does for an `int64`; the README states where
  the two part. `LengthBoundTest` holds each, and the figure the README states, and
  `FormatCheckAndOptionsTest.underIntegralDecimalsTheLongReadsHoldMaxLengthToTheTextAndTheBigIntegerReadToTheDigits` the
  parting.
- **A refusal is of the kind its receiver's remedy names**: a syntax refusal where the text must change, a
  constraint where an option moves it, and a limit where none does (ltr8-io-standards' `docs/limits.md`). The
  sealed `NumberParserException` permits exactly the three. The limits read from the hub's suite are the hub's
  list, `EXPONENT` and `RANGE`, each carrying the end of its range it is past (`NumberParserExceptionTest`,
  `HubVectorsTest.theLimitsAreTheHubsList`, whose `PORT_LIMITS` maps those two, and every case of `HubVectorsTest`,
  by its kind and figure). `Limit.WIDTH`, given by `readFloat` of a `BINARY64` float format where no `float` holds
  the value exactly, is the port's own and on no hub list. A limit's index is the number's first character for
  `RANGE` and `WIDTH`, and -1 for `EXPONENT`, for which the hub's cases state none, and a read's
  `ReadRefusal.limit` and a write's `WriteRefusal.limit` are handed the index the library's exception names
  (`ReadRefusalHandedTheTextTest`, `WriteRefusalHandedTheTextTest`, `FormatWriteTest`).
- **A decimal's size is its exponent, not its digits written out.** `DecimalFormat.readBigDecimal`, through the
  parser's `parseBigDecimal`, and `NumberForms.toBigDecimal` hold the exponent of a value's leading digit to
  decimal128's, subnormals included, -6,176 to 6,144, judged from the text before a value is made, after the length
  and before the bounds, as the limit `EXPONENT`, which no option moves. A zero is read whatever its
  exponent, its scale held to 0 to 6,176 (`DecimalExponentTest`).
- **A text's length is asked before its scan, as two questions**: ltr8-unicode-units' `CodePoints.isShorterThan`
  and `CodePoints.isLongerThan`, a lone surrogate one code point and a pair one. Neither answers a number. Each
  reads no more of the text than tells, at most 2n UTF-16 units under a bound of n, and none of a text of more
  (`LengthBoundTest`, through every read, against the count written out, and by a count of the units read).
- **A text at the greatest bound is read by the code that reads a short one.** A bound whose texts
  need a path of their own is too high, and the hub is told so (`LengthBoundTest`,
  `theLongestTextsAreReadExactly` and `theLongestHexFloatsAreReadExactly`).
- **Only a published standard gets a named grammar.** `NumberGrammar.JSON`, every switch off, is RFC 8259 §6's
  `number` exactly, within the bound on a text's length, which is the library's
  (`JsonNumberGrammarTest`, against the RFC's grammar); any other setting is built by the caller. An
  `allow` switch only adds texts and `refuseExponent` only takes them away: a text two grammars both read is read to
  one form (`NumberGrammarSwitchesTest`).
- **A form is the text as written; a value is the number's.** `NumberGrammar` and `NumberForm` convert nothing; the
  value read from a form makes `255` and `0xFF`, `2/4` and `1/2` equal (`NumberGrammarTest`, `RationalTest`), and every
  typed read of the parser beneath the formats agrees with its form's value under every grammar (`NumberParserTest`).
- **A refusal of a text the grammar or the target cannot take is a reason and an index into the
  caller's sequence**, a range's counted from the start of the caller's buffer; the message is this
  port's own (`NumberSyntaxExceptionTest`, and every case of `HubVectorsTest`, read whole and as a range).
- **A refusal holds nothing of the text, and is safe to log**: no message or accessor holds a character of it or a
  value read from it, a syntax refusal's, a constraint's and a limit's alike, and there is no cause, no suppressed
  exception and no host exception's message (`RefusalHoldsNothingOfTheTextTest`).
- **The caller's surface is the formats, and the parser is not part of it.** `NumberParser` and `NumberRefusal` are
  package-private, and no public method takes or answers either
  (`PublicSurfaceTest.theParserAndItsRefusalAreNotPublicAndNoPublicMethodNamesThem`). Within the package, the
  parser's refusals are bound on its builder, one for each type a read answers, and none has a default
  (`BoundRefusalTest`, `LengthBoundTest.everyRefusalMethodIsRequired`).
- **A format's refusals are its own, given to its builder, one for reads and one for writes**:
  `IntegerFormat.ReadRefusal` and `IntegerFormat.WriteRefusal` and the like, each method handed that format, of its own
  type, and none with a default. No read or write takes a refusal, and no format is generic, so a read of a primitive
  boxes nothing on success. A refusal answers the exception the format throws; a format given none throws the library's
  own (`FormatWriteTest.aRefusalBoundAtConfigurationIsWhatAReadAndAWriteThrow` and
  `theLibrarysRefusalIsWhatAFormatGivenNoneThrows`). A read's refusal is handed the caller's very sequence and the
  range; a write's is handed text and never the value; and a bound broken is handed in the format's type, the step for
  `MULTIPLE_OF` (`ReadRefusalHandedTheTextTest`, `WriteRefusalHandedTheTextTest`, each for every constraint of every
  format).
- **A value function may not answer null: every read through it, `readValue` and `tryReadValue` alike, throws a
  `NullPointerException` whose message is `the value function answered null`.** The check is made straight after the
  function is called, so no read answers null and an empty `tryReadValue` is a refusal
  (`FormatValueTest.aValueFunctionThatAnswersNullMakesEveryReadThrow`).
- **A constraint's `bound()` is the option's whole figure, and -1 where it has none**: a length, a writer's
  `maxIntegerDigits` and a size's bits, never a figure of the text; a bound in the value's own type and a switch
  answer -1, and a format's refusal is handed the same figure (`ConstraintFigureTest`).
- **A write appends a text that the same format's read of the value's type reads back to the same value, and refuses
  where that read would refuse the text**, with the same kind and figure; a refused write leaves the sink as it was.
  The exceptions, a bound on the text's length or on a run of digits, are the README's and held to exactly their
  cases (`FormatWriteTest.everyWriteAnswersWhatAReadOfItsTextAnswers`, `WriteRuleHoldsTest`, over every text of the
  suite).
- **Every read, quiet read, check and write of a format gives the one verdict on a value**, `readString`, `isValid`,
  `tryRead`, `isWritable` and `write(StringBuilder, String)` among them, at the edges of every host type too, a bound or
  a step past it included (`FormatTextAndCheckTest.eachFormatsStringReadCheckAndTryReadsAgreeWithItsRead`,
  `HostTypeEdgeTest`). The one parting is the README's, of `allowIntegralDecimals` and `maxLength` above.
- **A format's reads, writes and checks are found by their signatures**, one of each shape for each host type, so
  that a caller binds a field's type to its read and write without a name (`tie.TsonTieTest`,
  `FormatWriteTest.eachHostTypeHasOneReadAndOneWriteOfEachPlainShape`). The unsigned reads and writes of a `long` and
  an `int` share the signed ones' shapes, and are apart by `Unsigned` in their names alone, one of each shape too.
- **An integer's size judges the value, as the constraint `SIZE`, on every read, check and write of every type**, after
  the length, the form, the bounds on digits and `DECIMAL`, and before the type's range, the bounds and the step, in the
  hub's order; a refusal from the digits alone is `SIZE` too, and a text past a `long` is judged from its digits with
  nothing allocated. A size never reinterprets the bits of a signed read or write, and `build()` refuses a size outside
  1 to 3,401 bits, a bound outside it, and bounds that leave no value inside it (`IntegerSizeTest`, `HubVectorsTest`;
  the hub's rule, ltr8-io/ltr8-number#84). The library's exception carries the bits as `bound()` and the signedness as
  `signed()`, and a format's refusal is handed the `IntegerSize`.
- **A read to a `double` or a `float` answers the nearest, rounded once from the exact value**: a `float` never through
  a `double`, and an infinity where that is the nearest and the read reads one. A read that reads no infinity answers
  none: a finite text that rounds to one is refused as the constraint `REFUSE_OVERFLOW` by a read of a grammar
  without `.inf` and by the parser's hex float always, whatever `refuseOverflow` is, and `refuseOverflow` refuses it
  where the read would read it; after the text's form and before the bounds, and never a special value or a zero
  (`FloatReadsTest`, `FloatOverflowTest` for a `FloatFormat`, whose hex float reads an infinity where `allowInfinity`
  admits one; the hub's rule, ltr8-io/ltr8-number#89).
- **A NaN is compared with no bound.** Where a `FloatFormat` has a bound, or the parser a bound or a step, `.nan` is
  refused as the syntax `NAN` at the number's start, after the length and before `refuseOverflow` and the bounds, by
  every read, check and write, and a write of NaN is refused `NAN` at 0, handed `.nan`. No `bound` refusal is handed a
  NaN, and `refuseSubnormal` and `refuseNegativeZero` are no bounds (`NanUnderABoundTest`, `NumberConstraintsTest`;
  the hub's rule, ltr8-io/ltr8-number#85).
- **A read of a `number` takes no hex float**, and a hex float is read by its own two reads (`FloatReadsTest`).
- **A based integer is read by the integer, decimal and float formats, and is no part of a `rational` or a `complex`**:
  with `allowRadixPrefixes` an integer and a decimal format read it to its value, a decimal of scale 0, and a float
  format rounds it once to its width; its `e` is a digit, and no bound on digits holds it, and no write of a value
  writes a prefix. A rational and a complex format take the switch and read nothing more by it. A float format refuses
  at `build()` the switch with `allowHexFloats`, since the hub does not say what a text opening `0x` reads as under both
  (`RadixPrefixFormatTest`, `HubVectorsTest`).
- **A production that holds no special value names one whole**: a `rational`, a `complex` and a `hex-float` refuse a
  text that `number` would read whole as a special value with the switch on as `NAN` or `INFINITY` at its first
  character where the switch is off, and `SPECIAL_VALUE` where it is on, and every other text at the production's own
  index (`NumberScannerEquivalenceTest` for the 128 grammars, `FloatReadsTest`, `RationalComplexFormatTest`; the hub's
  rule, ltr8-io/ltr8-number#90). `scan` does not change.
- **A read of an integer or a decimal judges the exact value the text writes, and a read of a float the value it
  rounds to**, against each bound rounded once to its width, ties to even, and its step against the exact value; a
  text's own refusal comes before the value's (`NumberConstraintsTest`, `FloatReadsTest` for a hex float; the hub's
  rule, ltr8-io/ltr8-number#94). A `FloatFormat` judges so: it builds its parsers with no bounds and no width, and
  judges its own bounds, refusing at `build()` a bound that rounds to an infinity and rounded bounds that leave no
  value (`FloatFormatBoundsTest`, `FormatWriteTest.aFloatIsJudgedAsTheValueOfItsType` and
  `aBoundIsRoundedOnceToTheWidthStraightFromItsDecimal`). A parser given a width (`NumberParser.Builder.floatWidth`),
  which the suite's reader and the tests set and no code of the library does, refuses at `build()` the same, and two
  bounds and a step that leave no multiple, as the hub's suite does
  (`NumberConstraintsTest.aFloatsBoundsAreJudgedAtBuildAsTheyRound`). A
  side's bound is one or the other: every builder refuses a `min` with an `exclusiveMin`, and a `max` with an
  `exclusiveMax`.
- **No exponent is multiplied out past what a verdict needs**: a `double` or `BigDecimal` read
  multiplies none, and a constraint none past what its own size settles. That is 10^3402 at most for
  a decimal, and for a hex float fewer than 31,400 decimal places, as many as its digits and the
  options' places have bits (`FloatReadsTest`, `aHexFloatsExponentIsNotMultipliedOutToJudgeIt`). The
  bound refuses `1e100000000` before a `BigInteger` is built, and the exponent's range before a
  `BigDecimal` is. A parser's bounds
  and step have at most 1,024 digits and an exponent of 8,192 either way (`NumberConstraintsTest`,
  `anExponentIsNotMultipliedOutToJudgeIt` and `theWidestOptionsBuildAtOnce`; `LengthBoundTest`,
  `theDigitsFollowTheBoundTheGrammarIsGiven`).
- **A character of a text is read by `NumberScanner.charAt`**, never by the sequence's own method,
  which is an interface call in a program that passes sequences of several types, and several times as
  slow for a `String` (`CharacterReadTest`, over the sources).
- **A refusal answered without raising allocates nothing where no conversion comes before it**: of a
  text whose length an option refuses, a text that is no number of the grammar, a special value, a
  decimal where integral decimals are not allowed, one whose exponent `parseBigDecimal` does not take,
  and, in `parseLong`, an integer past a `long` or refused by a bound. Any other costs the
  conversion it follows (`NumberParseAllocationTest`). An integer format's read and write of a primitive, a check of a
  text refused, and a read and a write of a rational's two `long` parts allocate nothing, and a format's refusal
  nothing where the caller's refusal holds its exception (`FormatParseAllocationTest`).
- **A read allocates exactly what the JDK calls and the copies it is made of allocate**, and nothing where it makes
  none, for the texts `NumberParseAllocationTest` measures, in the interpreter (`parseAllocation`). The test makes them
  beside each read, so it holds on every JDK, and does not hold the README's figures, which are JDK 25.0.2's: a change
  to what a read allocates measures them again and changes the table in the same change. Where an exception is raised,
  the test holds the README's figure as a ceiling, since a figure guards against a regression and a JDK that allocates
  less has made none: the stack is made up to `AllocationProbe.CALLER_DEPTH` frames, since the runner's is not fixed,
  and `parseAllocation` sets one object layout, since JDK 27's default differs. A refusal's message is built without
  `String.format`, whose `Formatter` allocates differently on each JDK.
- **The module requires `java.base` and `io.ltr8.unicode.units` alone, neither transitively**, and exports the one
  package: no type of ltr8-unicode-units is in the surface (`ModuleTest`).
