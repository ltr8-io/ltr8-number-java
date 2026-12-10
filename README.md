# ltr8-number

ltr8-number is a Java library that reads a number's text in full, against a grammar the caller sets, and gives the
number's form as written and its exact value. The grammar's plainest setting reads exactly the `number` of
[RFC 8259](https://www.rfc-editor.org/rfc/rfc8259), JSON's. Its wider settings read forms other standards define: the
hexadecimal floating constant of C99, ISO/IEC 9899:1999 ([WG14](https://www.open-std.org/jtc1/sc22/wg14/www/standards)),
which [IEEE 754-2019](https://standards.ieee.org/ieee/754/6210/) names for a hexadecimal significand, and the special
values `.nan` and `.inf` of the core schema of [YAML 1.2.2](https://yaml.org/spec/1.2.2/).

It is the Java port of the ltr8-number project, one library in several languages, whose hub is
[ltr8-io/ltr8-number](https://github.com/ltr8-io/ltr8-number). The documentation of the ltr8 libraries is published at
https://ltr8.io.

The repository holds the build and no implementation yet, and nothing is released.

## Requirements

- Java 21 or later.
- No dependencies.

The coordinates are `io.ltr8:ltr8-number`, and the module is `io.ltr8.number`.

## Building

```
./gradlew build                  # compiles, generates the Javadoc and runs the tests
./gradlew publishToMavenLocal    # installs io.ltr8:ltr8-number:1.0.0-SNAPSHOT in ~/.m2
```

The build compiles for Java 21 on whichever JDK runs it, 21 or later, and the tests run on that JDK. To test on
another, run the build with `JAVA_HOME` set to it.

## Issues and contributions

Every port of the project answers the same questions, and the same version number means the same answers in each, but
for the [differences the hub lists](https://github.com/ltr8-io/ltr8-number/blob/main/docs/differences.md).

A problem with this library, or with the project, is reported at the hub's
[issues](https://github.com/ltr8-io/ltr8-number/issues), whichever port it concerns. Pull requests are not accepted
here: the ports must answer alike, so a change is made by the project across every port at once, from an issue at the
hub, which a pull request to one port cannot do. The hub's
[CONTRIBUTING.md](https://github.com/ltr8-io/ltr8-number/blob/main/CONTRIBUTING.md) gives the policy in full.

## Origin

ltr8-number is being prepared within [the TSON implementations](https://tson.io) for Java and TypeScript, which write
and confirm it first, and it moves here once they have confirmed it. It is written to know nothing of TSON (Typed Schema
Object Notation) and to be useful without it.

## Licence

Copyright (c) 2026, [Litterat Pty Ltd](https://litterat.io).

Apache License 2.0; see [LICENSE](LICENSE).
