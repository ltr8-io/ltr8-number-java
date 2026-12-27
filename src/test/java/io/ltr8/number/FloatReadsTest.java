package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberConstraintsTest.Options;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * The reads to a {@code double} and to a {@code float}: the nearest one, an infinity where that is the nearest, and
 * {@link NumberParser.Builder#refuseOverflow}. The two of a {@code hex-float} are held to an oracle here, under bounds
 * and a step, as {@link NumberConstraintsTest} holds the reads of a {@code number}: the value read against each bound
 * rounded once to its type, and the step against the exact value.
 */
class FloatReadsTest {

    private static final NumberParser STRICT = NumberParser.builder(NumberGrammar.JSON).build();
    private static final NumberParser ALL_ON = NumberParser.builder(TestGrammars.ALL_ON).build();
    private static final NumberParser REFUSING = NumberParser.builder(TestGrammars.ALL_ON).refuseOverflow(true).build();
    /** A parser whose hex floats read an infinity, as {@link FloatFormat}'s do where it admits one. */
    private static final NumberParser INFINITE = NumberParser.builder(TestGrammars.ALL_ON).hexInfinity(true).build();
    /** {@link TestGrammars#ALL_ON} but for the special values: its reads read no infinity. */
    private static final NumberParser FINITE = NumberParser.builder(NumberGrammar.builder().allowPlusSign(true)
            .allowLeadingPoint(true).allowSeparators(true).allowRadixPrefixes(true).maxLength(1_024).build()).build();

    private static String refusal(Runnable read) {
        return switch (assertThrows(NumberParserException.class, read::run)) {
            case NumberSyntaxException e -> e.reason() + " " + e.index();
            case NumberConstraintException e -> e.constraint() + " " + e.bound();
            case NumberLimitException e -> e.limit() + " " + e.bound();
        };
    }

    private static String bits(float value) {
        return String.format("%08x", Float.floatToIntBits(value));
    }

    // ── The nearest ─────────────────────────────────────────────────────

    @Test
    void aHexFloatIsReadToTheNearestDouble() {
        assertEquals(12.0, STRICT.parseHexFloat("0x1.8p3"));
        assertEquals(-0.0, STRICT.parseHexFloat("-0x1p-1075"));
        assertEquals(Double.MIN_VALUE, STRICT.parseHexFloat("0x1.0000000000001p-1075"));
        assertEquals(Double.POSITIVE_INFINITY, INFINITE.parseHexFloat("0x1.fffffffffffff8p1023"));
        assertEquals(Double.POSITIVE_INFINITY, INFINITE.parseHexFloat("0x1p99999999999999999999999"));
        assertEquals("REFUSE_OVERFLOW -1", refusal(() -> STRICT.parseHexFloat("0x1.fffffffffffff8p1023")));
        assertEquals("REFUSE_OVERFLOW -1", refusal(() -> ALL_ON.parseHexFloat("0x1p99999999999999999999999")));
        assertEquals(0.0, STRICT.parseHexFloat("0x1p-99999999999999999999999"));
        assertEquals(32.0, ALL_ON.parseHexFloat("+0x1_0p1"));
    }

    /** Through a double first, each of these rounds twice and lands on the other neighbour. */
    @Test
    void aFloatIsRoundedOnceFromTheExactValue() {
        assertEquals("3f800001", bits(STRICT.parseHexFloat32("0x1.000001000000001p0")));
        assertEquals("00000001", bits(STRICT.parseHexFloat32("0x1.0000000000001p-150")));
        assertEquals("3f800001", bits(STRICT.parseBinary32("1.0000000596046447753906251")));
        assertEquals("3f800000", bits(STRICT.parseBinary32("1.0000000596046447753906249")));
        assertEquals("3dcccccd", bits(STRICT.parseBinary32("0.1")));
        assertEquals("80000000", bits(STRICT.parseBinary32("-1e-46")));
        // 2^60 + 2^36 + 1, within a long, and 2^64 + 2^40 + 1, past one
        assertEquals("5d800001", bits(ALL_ON.parseBinary32("0x1000001000000001")));
        assertEquals("5f800001", bits(ALL_ON.parseBinary32("0x10000010000000001")));
        assertEquals("df800001", bits(ALL_ON.parseBinary32("-0x10000010000000001")));
    }

    @Test
    void aBinary32ReadsTheNumbersTheGrammarsSwitchesAdmit() {
        assertEquals("7fc00000", bits(ALL_ON.parseBinary32(".nan")));
        assertEquals("ff800000", bits(ALL_ON.parseBinary32("-.inf")));
        assertEquals("41f80000", bits(ALL_ON.parseBinary32("0x1F")));
        assertEquals("4d7fffff", bits(ALL_ON.parseBinary32("0xFFFFFF1")));
        assertEquals("3f800000", bits(ALL_ON.parseBinary32("0b1")));
        assertEquals("00000000", bits(ALL_ON.parseBinary32("0x0")));
        assertEquals("80000000", bits(ALL_ON.parseBinary32("-0x0")));
        assertEquals("447a2000", bits(ALL_ON.parseBinary32("1_000.5")));
        assertEquals("3f000000", bits(ALL_ON.parseBinary32(".5")));
        assertEquals("3f800000", bits(ALL_ON.parseBinary32("+1")));
    }

    // ── What is no text of the read ─────────────────────────────────────

    /** The JDK reads each of these, so the grammar's verdict is what refuses them. */
    @Test
    void aTextTheGrammarRefusesIsRefusedAtItsIndexThoughTheHostReadsIt() {
        for (Function<String, Object> read : List.<Function<String, Object>>of(STRICT::parseHexFloat,
                STRICT::parseHexFloat32)) {
            assertEquals("CHARACTER 5", refusal(() -> read.apply("0x1p0d")));
            assertEquals("CHARACTER 0", refusal(() -> read.apply(" 0x1p0")));
            assertEquals("CHARACTER 1", refusal(() -> read.apply("0X1p0")));
            assertEquals("CHARACTER 4", refusal(() -> read.apply("0x1.p0")));
            assertEquals("CHARACTER 0", refusal(() -> read.apply("+0x1p0")));
            assertEquals("END 4", refusal(() -> read.apply("0x1p")));
            assertEquals("CHARACTER 0", refusal(() -> read.apply("1.5")));
        }
        assertEquals("CHARACTER 4", refusal(() -> STRICT.parseHexFloat("[0x1_0p0]", 1, 8)));
        assertEquals("CHARACTER 4", refusal(() -> STRICT.parseHexFloat32("[0x1_0p0]", 1, 8)));
        assertEquals("CHARACTER 1", refusal(() -> STRICT.parseBinary32("1f")));
        assertEquals("CHARACTER 2", refusal(() -> STRICT.parseBinary32("[1f]", 1, 3)));
    }

    /**
     * A hex float holds no special value under any switch, and names one whole, of ltr8-io/ltr8-number#90: {@code NAN}
     * or {@code INFINITY} at its first character without the switch and {@code SPECIAL_VALUE} with it, before the
     * overflow and the bounds. A special value as a part is refused at the hex float's own index.
     */
    @Test
    void aHexFloatNamesASpecialValueWholeThatItHoldsNone() {
        NumberParser bounded = NumberParser.builder(TestGrammars.ALL_ON).min(BigDecimal.ZERO).refuseOverflow(true)
                .hexInfinity(true).build();
        for (Function<String, Object> read : List.<Function<String, Object>>of(STRICT::parseHexFloat,
                STRICT::parseHexFloat32)) {
            assertEquals("NAN 0", refusal(() -> read.apply(".nan")));
            assertEquals("INFINITY 0", refusal(() -> read.apply(".infinity")));
            assertEquals("INFINITY 0", refusal(() -> read.apply("-.inf")));
            assertEquals("CHARACTER 0", refusal(() -> read.apply("+.inf")));
            assertEquals("CHARACTER 1", refusal(() -> read.apply("-.nan")));
            assertEquals("CHARACTER 0", refusal(() -> read.apply(".infx")));
            assertEquals("CHARACTER 3", refusal(() -> read.apply("0x.inf")));
            assertEquals("CHARACTER 4", refusal(() -> read.apply("0x1p.inf")));
        }
        for (Function<String, Object> read : List.<Function<String, Object>>of(ALL_ON::parseHexFloat,
                ALL_ON::parseHexFloat32, INFINITE::parseHexFloat, bounded::parseHexFloat, bounded::parseHexFloat32)) {
            assertEquals("SPECIAL_VALUE 0", refusal(() -> read.apply(".nan")));
            assertEquals("SPECIAL_VALUE 0", refusal(() -> read.apply("+.inf")));
            assertEquals("SPECIAL_VALUE 0", refusal(() -> read.apply("-.infinity")));
            assertEquals("CHARACTER 1", refusal(() -> read.apply("-.nan")), "a hex float's sign, then its 0x");
        }
        assertEquals("SPECIAL_VALUE 3", refusal(() -> ALL_ON.parseHexFloat("[x .inf", 3, 7)));
        assertEquals("NAN 1", refusal(() -> STRICT.parseHexFloat32("[.nan]", 1, 5)));
        assertEquals("MAX_LENGTH 3", refusal(() -> NumberParser.builder(NumberGrammar.builder().maxLength(3).build())
                .build().parseHexFloat(".inf")));
        assertEquals(false, STRICT.grammar().isHexFloat(".inf"));
    }

    /** A {@code hex-float} is refused where {@code number} stops, by the read to either type. */
    @Test
    void aReadOfANumberTakesNoHexFloat() {
        for (String text : List.of("0x1p0", "0x1.8p3", "0x1p9999")) {
            int point = text.indexOf(text.contains(".") ? '.' : 'p');
            assertEquals("CHARACTER 1", refusal(() -> STRICT.parseBinary32(text)));
            assertEquals("CHARACTER 1", refusal(() -> STRICT.parseDouble(text)));
            assertEquals("CHARACTER " + point, refusal(() -> ALL_ON.parseBinary32(text)));
            assertEquals("CHARACTER " + point, refusal(() -> ALL_ON.parseDouble(text)));
        }
    }

    // ── The overflow ────────────────────────────────────────────────────

    /** Two texts beside the point halfway to the next power of two, the first below it, of one read. */
    private record Edge(Function<NumberParser, Function<String, Number>> read, String below, String at) {
    }

    private static final String HALFWAY_DOUBLE = BigInteger.TWO.pow(1_024).subtract(BigInteger.TWO.pow(970)).toString();
    private static final String HALFWAY_FLOAT = BigInteger.TWO.pow(128).subtract(BigInteger.TWO.pow(103)).toString();

    private static String oneLess(String integer) {
        return new BigInteger(integer).subtract(BigInteger.ONE).toString();
    }

    private static final List<Edge> EDGES = List.of(
            new Edge(p -> p::parseDouble, oneLess(HALFWAY_DOUBLE), HALFWAY_DOUBLE),
            new Edge(p -> p::parseDouble, oneLess(HALFWAY_DOUBLE) + ".9", HALFWAY_DOUBLE + ".0"),
            new Edge(p -> p::parseDouble, "0x" + new BigInteger(oneLess(HALFWAY_DOUBLE)).toString(16),
                    "0x" + new BigInteger(HALFWAY_DOUBLE).toString(16)),
            new Edge(p -> p::parseHexFloat, "0x1.fffffffffffff7ffp1023", "0x1.fffffffffffff8p1023"),
            new Edge(p -> p::parseBinary32, oneLess(HALFWAY_FLOAT), HALFWAY_FLOAT),
            new Edge(p -> p::parseBinary32, oneLess(HALFWAY_FLOAT) + ".9", HALFWAY_FLOAT + ".0"),
            new Edge(p -> p::parseBinary32, "0x" + new BigInteger(oneLess(HALFWAY_FLOAT)).toString(16),
                    "0x" + new BigInteger(HALFWAY_FLOAT).toString(16)),
            new Edge(p -> p::parseHexFloat32, "0x1.fffffeffffffffffp127", "0x1.ffffffp127"));

    @Test
    void aTextIsAnInfinityFromThePointHalfwayOnAndRefusedThereWhereTheOptionIsOn() {
        for (Edge edge : EDGES) {
            Function<String, Number> plain = edge.read().apply(INFINITE);
            Function<String, Number> refusing = edge.read().apply(Parsers.builderOf(INFINITE).refuseOverflow(true)
                    .build());
            boolean single = plain.apply(edge.below()) instanceof Float;
            double greatest = single ? Float.MAX_VALUE : Double.MAX_VALUE;
            for (String sign : List.of("", "-", "+")) {
                int by = sign.equals("-") ? -1 : 1;
                assertEquals(by * greatest, plain.apply(sign + edge.below()).doubleValue(), edge.below());
                assertEquals(by * greatest, refusing.apply(sign + edge.below()).doubleValue(), edge.below());
                assertEquals(by * Double.POSITIVE_INFINITY, plain.apply(sign + edge.at()).doubleValue(), edge.at());
                assertEquals("REFUSE_OVERFLOW -1", refusal(() -> refusing.apply(sign + edge.at())), edge.at());
            }
        }
    }

    /**
     * A read that reads no infinity answers none, of ltr8-io/ltr8-number#89: a number's read of a grammar without
     * {@code .inf}, and a hex float's under every switch but the one {@link FloatFormat} gives it, refuse the text from
     * the point halfway on, the option unset, and read the one below it.
     */
    @Test
    void aReadThatReadsNoInfinityRefusesATextThatRoundsToOne() {
        for (Edge edge : EDGES) {
            boolean hex = edge.below().contains("p");
            for (NumberParser parser : hex ? List.of(FINITE, ALL_ON, REFUSING) : List.of(FINITE)) {
                Function<String, Number> read = edge.read().apply(parser);
                boolean single = read.apply(edge.below()) instanceof Float;
                double greatest = single ? Float.MAX_VALUE : Double.MAX_VALUE;
                for (String sign : List.of("", "-", "+")) {
                    int by = sign.equals("-") ? -1 : 1;
                    assertEquals(by * greatest, read.apply(sign + edge.below()).doubleValue(), edge.below());
                    assertEquals("REFUSE_OVERFLOW -1", refusal(() -> read.apply(sign + edge.at())), edge.at());
                }
            }
        }
        assertEquals("REFUSE_OVERFLOW -1", refusal(() -> STRICT.parseDouble("1e999")));
        assertEquals("REFUSE_OVERFLOW -1", refusal(() -> STRICT.parseDouble("-1e999")));
        assertEquals("REFUSE_OVERFLOW -1", refusal(() -> STRICT.parseBinary32("1e40")));
        assertEquals(1e308, STRICT.parseDouble("1e308"));
        assertEquals("INFINITY 0", refusal(() -> STRICT.parseDouble(".inf")));
        assertEquals(Double.POSITIVE_INFINITY, ALL_ON.parseDouble("1e999"));
        assertEquals("REFUSE_OVERFLOW -1", refusal(() -> REFUSING.parseDouble("1e999")));
    }

    /** {@code .inf} alone is read apart from {@code .nan}: the infinities decide whether an overflow is read. */
    @Test
    void theInfinitiesAloneDecideWhetherAnOverflowIsRead() {
        NumberParser nan = NumberParser.builder(NumberGrammar.builder().specialValues(true, false).build())
                .hexInfinity(true).build();
        NumberParser infinity = NumberParser.builder(NumberGrammar.builder().specialValues(false, true).build())
                .hexInfinity(true).build();
        assertEquals("REFUSE_OVERFLOW -1", refusal(() -> nan.parseDouble("1e999")));
        assertEquals("REFUSE_OVERFLOW -1", refusal(() -> nan.parseHexFloat32("0x1p128")));
        assertEquals(Double.NEGATIVE_INFINITY, infinity.parseDouble("-1e999"));
        assertEquals(Float.POSITIVE_INFINITY, infinity.parseHexFloat32("0x1p128"));
    }

    @Test
    void aZeroAndASpecialValueAreNoOverflow() {
        assertEquals(0.0, REFUSING.parseDouble("1e-99999999999"));
        assertEquals(-0.0, REFUSING.parseDouble("-1e-400"));
        assertEquals(0.0f, REFUSING.parseBinary32("1e-50"));
        assertEquals(-0.0, REFUSING.parseHexFloat("-0x1p-99999999999"));
        assertEquals(0.0f, REFUSING.parseHexFloat32("0x1p-200"));
        assertEquals(Double.POSITIVE_INFINITY, REFUSING.parseDouble(".inf"));
        assertEquals(Double.NaN, REFUSING.parseDouble(".nan"));
        assertEquals(Float.NEGATIVE_INFINITY, REFUSING.parseBinary32("-.inf"));
        assertEquals(Float.NaN, REFUSING.parseBinary32(".nan"));
    }

    /** The option is a constraint, named for itself, with no figure: no range moves it but the option's own. */
    @Test
    void anOverflowIsRefusedAsTheConstraintOfItsOption() {
        Double held = -7.25;
        List<String> told = new ArrayList<>();
        NumberRefusal<Double> refusal = NumberRefusal.of(NumberRefusal.<Double>throwing()::syntax,
                (text, begin, end, constraint, bound) -> {
                    told.add(constraint + " " + bound + " of " + begin + " to " + end);
                    return held;
                }, NumberRefusal.<Double>throwing()::limit);
        NumberParser doubles = Parsers.builderOf(REFUSING).doubleRefusal(refusal).build();
        assertEquals(held, doubles.parseDouble("[-1e999]", 1, 7));
        assertEquals(held, doubles.parseHexFloat("[-0x1p9999]", 1, 10));
        assertEquals(List.of("REFUSE_OVERFLOW -1 of 1 to 7", "REFUSE_OVERFLOW -1 of 1 to 10"), told);
        Float heldFloat = -7.25f;
        NumberRefusal<Float> single = NumberRefusal.of(NumberRefusal.<Float>throwing()::syntax,
                (text, begin, end, constraint, bound) -> {
                    told.add(constraint + " " + bound + " of " + begin + " to " + end);
                    return heldFloat;
                }, NumberRefusal.<Float>throwing()::limit);
        told.clear();
        NumberParser floats = Parsers.builderOf(REFUSING).floatRefusal(single).build();
        assertEquals(heldFloat, floats.parseBinary32("[-1e99]", 1, 6));
        assertEquals(heldFloat, floats.parseHexFloat32("[-0x1p999]", 1, 9));
        assertEquals(List.of("REFUSE_OVERFLOW -1 of 1 to 6", "REFUSE_OVERFLOW -1 of 1 to 9"), told);
        assertEquals("the value rounds to an infinity, which the read does not answer",
                assertThrows(NumberConstraintException.class, () -> REFUSING.parseDouble("1e999")).getMessage());
    }

    @Test
    void theOptionIsOffUnlessItIsSetAndChangesNoOtherRead() {
        assertEquals(false, STRICT.refuseOverflow());
        assertEquals(true, REFUSING.refuseOverflow());
        assertEquals(false, NumberParser.builder(NumberGrammar.JSON).refuseOverflow(true).refuseOverflow(false).build()
                .refuseOverflow());
        assertEquals(new BigDecimal("1e999"), REFUSING.parseBigDecimal("1e999"));
        assertEquals(new BigInteger("1" + "0".repeat(400)), REFUSING.parseBigInteger("1" + "0".repeat(400)));
    }

    // ── A hex float under bounds and a step ─────────────────────────────

    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    private static String verdict(Function<String, Object> read, String text) {
        try {
            return read.apply(text).toString();
        } catch (NumberSyntaxException e) {
            return e.reason() + " " + e.index();
        } catch (NumberConstraintException e) {
            return e.constraint().name();
        }
    }

    /**
     * Each read of {@code text}, whose exact value is {@code exact}, answers as the oracle does: its value of each width,
     * by the JDK's {@link BigDecimal} rounding, judged by {@link Options#broken(double, boolean, BigDecimal)}. Answers
     * what the read of binary64 breaks, or null.
     */
    private static Constraint assertJudges(Options options, NumberParser parser, String text, BigDecimal exact) {
        boolean negative = text.startsWith("-");
        double wide = negative ? -exact.abs().doubleValue() : exact.abs().doubleValue();
        float single = negative ? -exact.abs().floatValue() : exact.abs().floatValue();
        Constraint broken = options.broken(wide, false, exact);
        Constraint brokenSingle = options.broken(single, true, exact);
        String context = text + " under " + options + ", overflow refused " + parser.refuseOverflow();
        assertEquals(parser.refuseOverflow() && Double.isInfinite(wide) ? "REFUSE_OVERFLOW" : broken != null ? broken.name()
                : String.valueOf(wide), verdict(parser::parseHexFloat, text), context);
        assertEquals(parser.refuseOverflow() && Float.isInfinite(single) ? "REFUSE_OVERFLOW"
                : brokenSingle != null ? brokenSingle.name() : String.valueOf(single),
                verdict(parser::parseHexFloat32, text), context);
        // The suite's hex float, which reads no infinity, refuses one before it judges a bound.
        NumberParser finite = Parsers.builderOf(parser).build();
        assertEquals(Double.isInfinite(wide) ? "REFUSE_OVERFLOW" : broken != null ? broken.name()
                : String.valueOf(wide), verdict(finite::parseHexFloat, text), context);
        assertEquals(Float.isInfinite(single) ? "REFUSE_OVERFLOW" : brokenSingle != null ? brokenSingle.name()
                : String.valueOf(single), verdict(finite::parseHexFloat32, text), context);
        return broken;
    }

    private static String hexFloat(Random random, BigInteger digits, int fraction, long exponent) {
        StringBuilder text = new StringBuilder(digits.toString(16));
        while (text.length() <= fraction) {
            text.insert(0, '0');
        }
        if (fraction > 0) {
            text.insert(text.length() - fraction, '.');
        }
        if (random.nextBoolean() && text.length() > 3 && text.charAt(1) != '.' && text.charAt(0) != '.') {
            text.insert(1, '_');
        }
        return (random.nextBoolean() ? "-0x" : "0x") + text + (random.nextBoolean() ? "p" : "P") + exponent;
    }

    @Test
    void aHexFloatIsJudgedAsTheFloatItRoundsTo() {
        Random random = new Random(20261214L);
        List<Options> all = new ArrayList<>(NumberConstraintsTest.OPTIONS);
        all.add(Options.of(null, "-1", null, "1", null));
        all.add(Options.of(null, "-2", "1", null, "1"));
        all.add(Options.of("0.5", null, "12", null, null));
        all.add(Options.of(null, "-12", null, "0.5", "0.5"));
        all.add(Options.of(null, null, null, null, "1e-400"));
        all.add(Options.of(null, null, null, null, "6e400"));
        all.add(Options.of(null, "1e-400", "1e400", null, null));
        for (Options options : all) {
            int admitted = 0;
            int refused = 0;
            for (boolean on : new boolean[] {false, true}) {
                NumberParser parser = options.parser(TestGrammars.ALL_ON, on);
                for (int i = 0; i < 4_000; i++) {
                    BigInteger digits = i % 50 == 0 ? BigInteger.ZERO : switch (i % 4) {
                        case 0 -> BigInteger.valueOf(1 + random.nextInt(48));
                        case 1 -> BigInteger.valueOf(random.nextLong() >>> 1);
                        case 2 -> BigInteger.valueOf(375 * (1 + random.nextInt(9)));
                        default -> new BigInteger(1 + random.nextInt(300), random);
                    };
                    int fraction = switch (random.nextInt(6)) {
                        case 0, 1 -> 1 + random.nextInt(8);
                        case 2 -> 40 + random.nextInt(60);
                        default -> 0;
                    };
                    int exponent = switch (random.nextInt(4)) {
                        case 0 -> random.nextInt(-8, 9);
                        case 1 -> random.nextInt(-160, 160);
                        case 2 -> random.nextInt(-1_100, 1_100);
                        default -> (random.nextBoolean() ? 1 : -1) * random.nextInt(1_000, 1_500);
                    };
                    String text = hexFloat(random, digits, fraction, exponent);
                    int power = exponent - 4 * fraction;
                    BigDecimal magnitude = power >= 0 ? new BigDecimal(digits.shiftLeft(power))
                            : new BigDecimal(digits).divide(TWO.pow(-power));
                    if (assertJudges(options, parser, text, text.startsWith("-") ? magnitude.negate() : magnitude)
                            == null) {
                        admitted++;
                    } else {
                        refused++;
                    }
                }
            }
            int a = admitted;
            int r = refused;
            // A bound that rounds to an infinity admits every value on its side, or none past it.
            boolean infinite = java.util.stream.Stream.of(options.min(), options.exclusiveMin(), options.max(),
                    options.exclusiveMax()).anyMatch(b -> b != null && Double.isInfinite(b.doubleValue()));
            assertTrue(infinite ? a + r == 8_000 : a > 10 && r > 10, () -> options + " admitted " + a + " and broke "
                    + r);
        }
    }

    /**
     * Beside a bound by one part in 2^200, so that the two round to one float of either type: an inclusive bound admits
     * each, and an exclusive one refuses each.
     */
    @Test
    void aHexFloatRoundingToABoundsFloatIsJudgedAsThatFloat() {
        Random random = new Random(20261214L);
        for (int i = 0; i < 2_000; i++) {
            BigInteger digits = BigInteger.valueOf(1 + random.nextInt(1 << 24));
            int exponent = random.nextInt(-1_200, 1_200);
            BigInteger wide = digits.shiftLeft(200);
            for (int nudge = -1; nudge <= 1; nudge++) {
                BigInteger near = wide.add(BigInteger.valueOf(nudge));
                BigDecimal exact = scaled(near, exponent - 200);
                BigDecimal bound = scaled(wide, exponent - 200);
                if (bound.precision() > 1_024) {
                    continue;
                }
                String text = "0x" + near.toString(16) + "p" + (exponent - 200);
                for (Options options : List.of(new Options(bound, null, null, null, null),
                        new Options(null, bound, null, null, null), new Options(null, null, bound, null, null),
                        new Options(null, null, null, bound, null))) {
                    assertJudges(options, options.parser(TestGrammars.ALL_ON, false), text, exact);
                }
            }
        }
    }

    private static BigDecimal scaled(BigInteger digits, int power) {
        return power >= 0 ? new BigDecimal(digits.shiftLeft(power)) : new BigDecimal(digits).divide(TWO.pow(-power));
    }

    /**
     * An exponent of any size, under bounds of every size: a value is judged as the float it rounds to, a zero or an
     * infinity, against each bound rounded, which may be either too, and a step still divides one of as many twos as it
     * needs, without its own power of two multiplied out.
     */
    @Test
    void aHexFloatsExponentIsNotMultipliedOutToJudgeIt() {
        List<String> exponents = List.of("9999", "35000", "40001", "100000000", "2147483648", "18446744073709551616");
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            for (String exponent : exponents) {
                String vast = "0x1p" + exponent;
                String slight = "0x1p-" + exponent;
                assertHex(bounds().exclusiveMin(BigDecimal.ZERO), slight, "EXCLUSIVE_MIN");
                assertHex(bounds().exclusiveMax(BigDecimal.ZERO), "-" + slight, "EXCLUSIVE_MAX");
                assertHex(bounds().max(BigDecimal.ZERO), slight, "0.0");
                assertHex(bounds().min(BigDecimal.ZERO), "-" + slight, "-0.0");
                // A bound past the floats rounds to the infinity, as the text does: a parser of a float's width is
                // not made of it.
                assertHex(bounds().max(new BigDecimal("1e400")), vast, "Infinity");
                assertHex(bounds().exclusiveMax(new BigDecimal("1e400")), vast, "EXCLUSIVE_MAX");
                assertHex(bounds().min(new BigDecimal("1e400")), vast, "Infinity");
                assertHex(bounds().min(new BigDecimal("-1e400")), "-" + vast, "-Infinity");
                assertHex(bounds().exclusiveMin(new BigDecimal("-1e400")), "-" + vast, "EXCLUSIVE_MIN");
                assertHex(bounds().multipleOf(new BigDecimal(BigInteger.TWO.pow(3_000))), vast, "Infinity");
                assertHex(bounds().multipleOf(new BigDecimal("1e-8192")), vast, "Infinity");
                assertHex(bounds().multipleOf(new BigDecimal("3")), vast, "MULTIPLE_OF");
                assertHex(bounds().multipleOf(new BigDecimal("3")), "0x3p" + exponent, "Infinity");
                assertHex(bounds().multipleOf(new BigDecimal("3")), slight, "MULTIPLE_OF");
                assertHex(bounds().multipleOf(new BigDecimal("3")), "0x0p" + exponent, "0.0");
            }
            for (String exponent : exponents.subList(2, exponents.size())) {
                BigDecimal greatest = new BigDecimal("9".repeat(1_024) + "e8192");
                BigDecimal least = new BigDecimal("1e-8192");
                assertHex(bounds().max(greatest), "0x1p" + exponent, "Infinity");
                assertHex(bounds().exclusiveMax(greatest), "0x1p" + exponent, "EXCLUSIVE_MAX");
                assertHex(bounds().min(greatest), "0x1p" + exponent, "Infinity");
                assertHex(bounds().min(least), "0x1p-" + exponent, "0.0");
                assertHex(bounds().exclusiveMin(least), "0x1p-" + exponent, "EXCLUSIVE_MIN");
                assertHex(bounds().max(least), "0x1p-" + exponent, "0.0");
                assertHex(bounds().multipleOf(least), "0x1p-" + exponent, "MULTIPLE_OF");
                assertHex(bounds().multipleOf(new BigDecimal("1e8192")), "0x" + fives(1_000) + "p" + exponent,
                        "MULTIPLE_OF");
            }
        });
    }

    /** 5^{@code count} in hexadecimal, which a step of as many tens divides with the twos, and one of more does not. */
    private static String fives(int count) {
        return BigInteger.valueOf(5).pow(count).toString(16);
    }

    @Test
    void aStepOfTensDividesAHexFloatOfAsManyFives() {
        for (String exponent : List.of("400", "401", "5000", "99999999999")) {
            assertHex(bounds().multipleOf(new BigDecimal("1e400")), "0x" + fives(400) + "p" + exponent, "Infinity");
            assertHex(bounds().multipleOf(new BigDecimal("1e400")), "0x" + fives(399) + "p" + exponent, "MULTIPLE_OF");
        }
        assertHex(bounds().multipleOf(new BigDecimal("1e400")), "0x" + fives(400) + "p399", "MULTIPLE_OF");
    }

    /** A hex float's bounds are reached past the greatest float only where it reads an infinity, as FloatFormat's. */
    private static NumberParser.Builder bounds() {
        return NumberParser.builder(TestGrammars.ALL_ON).hexInfinity(true);
    }

    private static void assertHex(NumberParser.Builder builder, String text, String expected) {
        NumberParser parser = builder.build();
        assertEquals(expected, verdict(parser::parseHexFloat, text), text);
        assertEquals(expected, verdict(parser::parseHexFloat32, text), text);
    }

    /** The order of a read's refusals: the length, the form, the overflow, the bounds and the step. */
    @Test
    void anOverflowComesAfterTheFormAndBeforeTheBounds() {
        NumberGrammar six = NumberGrammar.builder().maxLength(6).build();
        NumberParser.Builder builder = NumberParser.builder(six).max(BigDecimal.TEN).multipleOf(BigDecimal.TWO);
        NumberParser finite = builder.build();
        NumberParser plain = NumberParser.builder(NumberGrammar.builder().maxLength(6).allowSpecialValues(true).build())
                .max(BigDecimal.TEN).multipleOf(BigDecimal.TWO).build();
        NumberParser refusing = builder.refuseOverflow(true).build();
        for (Function<NumberParser, Function<String, Object>> read
                : List.<Function<NumberParser, Function<String, Object>>>of(p -> p::parseHexFloat,
                        p -> p::parseHexFloat32)) {
            assertEquals("MAX_LENGTH", verdict(read.apply(refusing), "0x1p9999"));
            assertEquals("CHARACTER 5", verdict(read.apply(refusing), "0x1p9x"));
            assertEquals("MAX", verdict(read.apply(plain), "0x1p9"));
        }
        assertEquals("REFUSE_OVERFLOW", verdict(refusing::parseBinary32, "1e99"));
        assertEquals("MAX", verdict(plain::parseBinary32, "1e99"));
        assertEquals("MAX", verdict(refusing::parseDouble, "1e99"));
        assertEquals("REFUSE_OVERFLOW", verdict(refusing::parseDouble, "1e999"));
        assertEquals("MAX", verdict(plain::parseDouble, "1e999"));
        assertEquals("REFUSE_OVERFLOW", verdict(finite::parseDouble, "1e999"));
        assertEquals("REFUSE_OVERFLOW", verdict(finite::parseBinary32, "1e99"));
        NumberParser hex = NumberParser.builder(NumberGrammar.builder().maxLength(8).allowSpecialValues(true).build())
                .max(BigDecimal.TEN).build();
        assertEquals("REFUSE_OVERFLOW", verdict(hex::parseHexFloat, "0x1p1100"));
        assertEquals("REFUSE_OVERFLOW", verdict(hex::parseHexFloat32, "-0x1p128"));
        assertEquals("MAX", verdict(hex::parseHexFloat, "0x1p9"));
        assertEquals("MULTIPLE_OF", verdict(plain::parseDouble, "-1"));
        assertEquals("-Infinity", verdict(plain::parseDouble, "-1e999"));
    }

    /** An option whose value has few bits, beside an exponent of many: a bound of one digit, and a step of 100 twos. */
    @Test
    void aVastHexFloatIsAboveABoundOfOneDigitAndHoldsEveryTwoOfAStep() {
        // The step has the exact value asked for, where the bound alone is told from the infinity.
        assertHex(bounds().max(new BigDecimal("9")).multipleOf(BigDecimal.ONE), "0x1p5000", "MAX");
        assertHex(bounds().min(new BigDecimal("9")).multipleOf(BigDecimal.ONE), "0x1p5000", "Infinity");
        BigDecimal twos = new BigDecimal(BigInteger.TWO.pow(100), 30);
        assertHex(bounds().multipleOf(twos), "0x1p5000", "Infinity");
        assertHex(bounds().multipleOf(twos.multiply(BigDecimal.valueOf(3))), "0x1p5000", "MULTIPLE_OF");
    }

    /**
     * Through a {@code double}, the bound's own {@code float} would be 1, its double lying halfway between 1 and the
     * {@code float} above, and a tie going to the even one; once from its exact value, it is the one above.
     */
    @Test
    void aBoundIsRoundedToAFloatOnce() {
        BigDecimal bound = new BigDecimal("1.0000000596046447753906251");
        for (String text : List.of("1.00000005960464477539062505", "1.00000005960464477539062515", "1.00000006")) {
            assertEquals("1.0000001", verdict(bounds().min(bound).build()::parseBinary32, text));
            assertEquals("1.0000001", verdict(bounds().max(bound).build()::parseBinary32, text));
            assertEquals("EXCLUSIVE_MIN", verdict(bounds().exclusiveMin(bound).build()::parseBinary32, text));
        }
        assertEquals("1.0", verdict(bounds().exclusiveMax(bound).build()::parseBinary32, "1"));
    }

    /** 60 digits after the point: every one of them moves it, whether it is a zero or the value's last digit. */
    @Test
    void everyDigitOfALongFractionIsCounted() {
        String eight = "0x0." + "0".repeat(59) + "8p240";
        assertHex(bounds().min(new BigDecimal("8")).max(new BigDecimal("8")), eight, "8.0");
        assertHex(bounds().exclusiveMin(new BigDecimal("8")), eight, "EXCLUSIVE_MIN");
        assertHex(bounds().multipleOf(new BigDecimal("8")), eight, "8.0");
        assertHex(bounds().multipleOf(new BigDecimal("16")), eight, "MULTIPLE_OF");
        String odd = "0x1." + "0".repeat(59) + "1p240";
        BigDecimal even = new BigDecimal(BigInteger.TWO.pow(240));
        NumberParser.Builder within = bounds().min(even).max(even.add(BigDecimal.ONE)).multipleOf(BigDecimal.ONE);
        assertEquals(0x1p240, within.build().parseHexFloat(odd));
        // 2^240 + 1 is the double 2^240, which its bound admits; the step judges the exact value, which is odd.
        assertEquals(0x1p240, bounds().max(even).build().parseHexFloat(odd));
        assertEquals("EXCLUSIVE_MAX", verdict(bounds().exclusiveMax(even).build()::parseHexFloat, odd));
        assertEquals("MULTIPLE_OF", verdict(bounds().multipleOf(BigDecimal.TWO).build()::parseHexFloat, odd));
    }

    /** A negative power of two is one bit shorter than the positive, and is judged as itself. */
    @Test
    void aNegativePowerOfTwoIsJudgedOnItsOwnValue() {
        for (String one : List.of("-0x1p0", "-0x2p-1", "-0x.1p4")) {
            assertHex(bounds().exclusiveMin(new BigDecimal("-1")), one, "EXCLUSIVE_MIN");
            assertHex(bounds().multipleOf(BigDecimal.ONE), one, "-1.0");
            assertHex(bounds().max(new BigDecimal("-1")), one, "-1.0");
        }
    }

    /**
     * A {@code max} at or past the point halfway to the next power of two rounds to the infinity, as a text there does:
     * it bounds no float, and a parser of a float's width makes none of it; one below rounds to the greatest finite
     * float, which every finite text past it, read as the infinity, breaks.
     */
    @Test
    void aMaxAtOrPastThePointHalfwayIsTheInfinity() {
        BigDecimal halfway = new BigDecimal(HALFWAY_FLOAT);
        NumberParser at = bounds().max(halfway).build();
        assertEquals(Float.POSITIVE_INFINITY, at.parseBinary32(HALFWAY_FLOAT));
        assertEquals(Float.POSITIVE_INFINITY, at.parseBinary32(".inf"));
        assertThrows(IllegalArgumentException.class, () -> bounds().max(halfway)
                .floatWidth(FloatFormat.Width.BINARY32).build());
        assertEquals("MAX", verdict(bounds().max(halfway.subtract(BigDecimal.ONE)).build()::parseBinary32, HALFWAY_FLOAT));
        assertEquals("MAX", verdict(bounds().max(new BigDecimal("3.4028235e38")).build()::parseBinary32, "3.4028236e38"));
        NumberParser wide = bounds().max(new BigDecimal("1e400")).build();
        assertEquals(Double.POSITIVE_INFINITY, wide.parseDouble("1e350"));
        assertEquals(Float.POSITIVE_INFINITY, wide.parseBinary32("1e350"));
        assertEquals(Double.POSITIVE_INFINITY, wide.parseHexFloat("0x1p1200"));
        assertEquals(Double.POSITIVE_INFINITY, wide.parseDouble(".inf"));
        assertEquals("EXCLUSIVE_MAX", verdict(bounds().exclusiveMax(new BigDecimal("1e400")).build()::parseDouble,
                ".inf"));
        assertThrows(IllegalArgumentException.class, () -> bounds().max(new BigDecimal("1e400"))
                .floatWidth(FloatFormat.Width.BINARY64).build());
        assertEquals("REFUSE_OVERFLOW", verdict(NumberParser.builder(TestGrammars.ALL_ON).refuseOverflow(true)
                .max(new BigDecimal("1e400")).build()::parseDouble, "1e350"));
    }
}
