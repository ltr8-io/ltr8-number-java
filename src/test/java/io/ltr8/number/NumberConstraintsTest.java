package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberParserTest.Outcome;
import io.ltr8.number.NumberParserTest.Target;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * A parser's bounds and {@code multipleOf} against an oracle: of {@link BigDecimal} arithmetic on the exact value
 * {@link NumberForms} reads the same text's form to, for an integer's and a decimal's reads; and for a read of a
 * {@code double} or a {@code float}, of IEEE 754 comparison of the value read with each bound rounded once to its type
 * by the JDK's reading of the bound's text, the step judged on the exact value still, as the hub's suite has it of
 * ltr8-io/ltr8-number#93. Every read of a text the target holds is refused with the first constraint broken, and
 * otherwise answers what the same read answers with no constraint. Fuzzed across the reads of a {@code number}, both
 * forms of each, and at the boundaries by hand.
 */
class NumberConstraintsTest {

    /**
     * A read's answer: its value, or the reason, limit or constraint it was refused for, with the index, -1 where there
     * is none.
     */
    record Verdict(Object value, Enum<?> refusal, int index) {

        static Verdict of(Object value) {
            return new Verdict(value, null, -1);
        }

        static Verdict refused(Reason reason, int index) {
            return new Verdict(null, reason, index);
        }

        static Verdict broken(Constraint constraint) {
            return new Verdict(null, constraint, -1);
        }

        static Verdict past(Limit limit, int index) {
            return new Verdict(null, limit, index);
        }

        Constraint constraint() {
            return refusal instanceof Constraint constraint ? constraint : null;
        }
    }

    /** The options of a parser, each null where unset. */
    record Options(BigDecimal min, BigDecimal exclusiveMin, BigDecimal max, BigDecimal exclusiveMax,
            BigDecimal multipleOf) {

        static Options of(String min, String exclusiveMin, String max, String exclusiveMax, String multipleOf) {
            return new Options(decimal(min), decimal(exclusiveMin), decimal(max), decimal(exclusiveMax),
                    decimal(multipleOf));
        }

        private static BigDecimal decimal(String text) {
            return text == null ? null : new BigDecimal(text);
        }

        /**
         * Both of the parser's other options are {@code on}, or neither: no read asks both. Its hex floats read an
         * infinity where the grammar does, as {@link FloatFormat}'s, so that a bound past the greatest float is reached.
         */
        NumberParser parser(NumberGrammar grammar, boolean on) {
            NumberParser.Builder builder = NumberParser.builder(grammar).allowIntegralDecimals(on).refuseOverflow(on)
                    .hexInfinity(true);
            if (min != null) {
                builder.min(min);
            }
            if (exclusiveMin != null) {
                builder.exclusiveMin(exclusiveMin);
            }
            if (max != null) {
                builder.max(max);
            }
            if (exclusiveMax != null) {
                builder.exclusiveMax(exclusiveMax);
            }
            if (multipleOf != null) {
                builder.multipleOf(multipleOf);
            }
            return builder.build();
        }

        /** The first constraint {@code value} breaks, by {@link BigDecimal} arithmetic, or null. */
        Constraint broken(BigDecimal value) {
            if (min != null && value.compareTo(min) < 0) {
                return Constraint.MIN;
            }
            if (exclusiveMin != null && value.compareTo(exclusiveMin) <= 0) {
                return Constraint.EXCLUSIVE_MIN;
            }
            if (max != null && value.compareTo(max) > 0) {
                return Constraint.MAX;
            }
            if (exclusiveMax != null && value.compareTo(exclusiveMax) >= 0) {
                return Constraint.EXCLUSIVE_MAX;
            }
            if (multipleOf != null && value.remainder(multipleOf).signum() != 0) {
                return Constraint.MULTIPLE_OF;
            }
            return null;
        }

        /**
         * The first constraint a read of a float breaks, of {@code value}, the {@code double} or the {@code float}
         * read, an infinity among them, and {@code exact}, the text's exact value, null for an infinity read: each bound
         * rounded once to the type, compared with the value as IEEE 754 compares, and the step judged on the exact
         * value, of which an infinity is none.
         */
        Constraint broken(double value, boolean single, BigDecimal exact) {
            if (min != null && !(value >= rounded(min, single))) {
                return Constraint.MIN;
            }
            if (exclusiveMin != null && !(value > rounded(exclusiveMin, single))) {
                return Constraint.EXCLUSIVE_MIN;
            }
            if (max != null && !(value <= rounded(max, single))) {
                return Constraint.MAX;
            }
            if (exclusiveMax != null && !(value < rounded(exclusiveMax, single))) {
                return Constraint.EXCLUSIVE_MAX;
            }
            return multipleOf != null && (exact == null || exact.remainder(multipleOf).signum() != 0)
                    ? Constraint.MULTIPLE_OF : null;
        }

        /** {@code bound} rounded once by the JDK's reading of its text, a {@code float} never through a double. */
        private static double rounded(BigDecimal bound, boolean single) {
            return single ? Float.parseFloat(bound.toString()) : Double.parseDouble(bound.toString());
        }

        /** Whether any bound or the step is set, under which a NaN is refused as a NaN and compared with none. */
        boolean any() {
            return min != null || exclusiveMin != null || max != null || exclusiveMax != null || multipleOf != null;
        }
    }

    static final List<Options> OPTIONS = List.of(
            Options.of("0", null, null, null, null),
            Options.of(null, "0", null, null, null),
            Options.of(null, null, "100", null, null),
            Options.of(null, null, null, "-1.5", null),
            Options.of("-9223372036854775808", null, "9223372036854775807", null, null),
            Options.of(null, "-9223372036854775808", null, "9223372036854775807", null),
            Options.of("1e30", null, null, null, null),
            Options.of(null, null, "-1e30", null, null),
            Options.of("-0.5", null, "0.5", null, null),
            Options.of(null, "1e-300", "1e300", null, null),
            Options.of(null, null, null, null, "0.1"),
            Options.of(null, null, null, null, "3"),
            Options.of(null, null, null, null, "1e3"),
            Options.of(null, null, null, null, "7e-3"),
            Options.of("-10", null, null, "1e25", "0.25"),
            Options.of(null, null, null, null, "18446744073709551616"),
            Options.of("1e400", null, null, null, null),
            Options.of(null, "1.7976931348623159e308", null, null, null),
            Options.of(null, null, "-1e400", null, null),
            Options.of(null, null, null, "-1.7976931348623159e308", null),
            Options.of("-1e400", null, "1e400", null, null),
            Options.of(null, "-1.7976931348623159e308", null, "1.7976931348623159e308", null),
            Options.of("1e400", null, null, null, "1e3"),
            Options.of("3.40282356e38", null, null, null, null),
            Options.of(null, "-3.40282357e38", null, "3.40282357e38", null));

    /** The answer of {@code target}'s read under {@code options}, from the oracle; empty where it declines. */
    private static Optional<Verdict> expected(Options options, NumberParser parser, Target target, String text) {
        Optional<Outcome> unconstrained = NumberParserTest.expected(parser, target, text);
        if (unconstrained.isEmpty()) {
            return Optional.empty();
        }
        Outcome outcome = unconstrained.get();
        if (outcome.refusal() != null) {
            return Optional.of(new Verdict(null, outcome.refusal(), outcome.index()));
        }
        boolean floating = target == Target.DOUBLE || target == Target.FLOAT;
        double read = floating ? ((Number) outcome.value()).doubleValue() : 0;
        Constraint broken;
        switch (parser.grammar().parse(text)) {
            case NumberForm.SpecialValueForm special -> {
                if (Double.isNaN(read) && options.any()) {
                    return Optional.of(Verdict.refused(Reason.NAN, 0));
                }
                broken = Double.isNaN(read) ? null : options.broken(read, target == Target.FLOAT, null);
            }
            case NumberForm.FloatForm form -> {
                BigDecimal value = NumberParserTest.exactly(form).orElse(null);
                if (value == null) {
                    return Optional.empty();
                }
                broken = floating ? options.broken(read, target == Target.FLOAT, value) : options.broken(value);
            }
            case NumberForm form -> {
                BigDecimal value = new BigDecimal(NumberForms.toBigInteger(form));
                broken = floating ? options.broken(read, target == Target.FLOAT, value) : options.broken(value);
            }
        }
        return Optional.of(broken != null ? Verdict.broken(broken) : Verdict.of(outcome.value()));
    }

    /** The answer a refusal function records, of either kind, in place of an exception. */
    private static final class Recorder<T> implements NumberRefusal<T> {

        private final CharSequence text;
        private final int begin;
        private final int end;
        private final T sentinel;
        Verdict verdict;

        Recorder(CharSequence text, int begin, int end, T sentinel) {
            this.text = text;
            this.begin = begin;
            this.end = end;
            this.sentinel = sentinel;
        }

        @Override
        public T syntax(CharSequence text, int begin, int end, Reason reason, int index) {
            assertRange(text, begin, end);
            verdict = Verdict.refused(reason, index - begin);
            return sentinel;
        }

        @Override
        public T constraint(CharSequence text, int begin, int end, Constraint constraint, int bound) {
            assertRange(text, begin, end);
            verdict = Verdict.broken(constraint);
            return sentinel;
        }

        @Override
        public T size(CharSequence text, int begin, int end, IntegerSize size) {
            return constraint(text, begin, end, Constraint.SIZE, (int) size.bits());
        }

        @Override
        public T limit(CharSequence text, int begin, int end, Limit limit, long bound, int index) {
            assertRange(text, begin, end);
            verdict = Verdict.past(limit, index < 0 ? -1 : index - begin);
            return sentinel;
        }

        private void assertRange(CharSequence text, int begin, int end) {
            assertSame(this.text, text);
            assertEquals(this.begin, begin);
            assertEquals(this.end, end);
        }
    }

    /** {@code target}'s ranged read, through a refusal function that records and does not throw. */
    static Verdict read(NumberParser parser, Target target, CharSequence text, int begin, int end) {
        Object value;
        Recorder<?> recorder;
        switch (target) {
            case LONG -> {
                Recorder<Long> r = new Recorder<>(text, begin, end, 7L);
                value = Parsers.builderOf(parser).longRefusal(r).build().parseLong(text, begin, end);
                recorder = r;
            }
            case DOUBLE -> {
                Recorder<Double> r = new Recorder<>(text, begin, end, 7.0);
                value = Parsers.builderOf(parser).doubleRefusal(r).build().parseDouble(text, begin, end);
                recorder = r;
            }
            case FLOAT -> {
                Recorder<Float> r = new Recorder<>(text, begin, end, 7.0f);
                value = Parsers.builderOf(parser).floatRefusal(r).build().parseBinary32(text, begin, end);
                recorder = r;
            }
            case BIG_INTEGER -> {
                Recorder<BigInteger> r = new Recorder<>(text, begin, end, null);
                value = Parsers.builderOf(parser).bigIntegerRefusal(r).build().parseBigInteger(text, begin, end);
                recorder = r;
            }
            default -> {
                Recorder<BigDecimal> r = new Recorder<>(text, begin, end, null);
                value = Parsers.builderOf(parser).bigDecimalRefusal(r).build().parseBigDecimal(text, begin, end);
                recorder = r;
            }
        }
        return recorder.verdict != null ? recorder.verdict : Verdict.of(value);
    }

    /** {@code target}'s whole-text read, which throws. */
    static Verdict readThrowing(NumberParser parser, Target target, String text) {
        try {
            return Verdict.of(switch (target) {
                case LONG -> parser.parseLong(text);
                case DOUBLE -> parser.parseDouble(text);
                case FLOAT -> parser.parseBinary32(text);
                case BIG_INTEGER -> parser.parseBigInteger(text);
                case BIG_DECIMAL -> parser.parseBigDecimal(text);
            });
        } catch (NumberSyntaxException e) {
            return Verdict.refused(e.reason(), e.index());
        } catch (NumberConstraintException e) {
            return Verdict.broken(e.constraint());
        } catch (NumberLimitException e) {
            return Verdict.past(e.limit(), e.index());
        }
    }

    // ── Fuzzed, against the oracle ──────────────────────────────────────

    @Test
    void everyReadJudgesTheExactValueTheTextWrites() {
        List<String> texts = new ArrayList<>(NumberParserTest.fuzzed(4_000));
        texts.addAll(aboutTheEdgesOfTheFloats());
        for (NumberGrammar grammar : List.of(TestGrammars.ALL_ON, TestGrammars.JSON)) {
            for (Options options : OPTIONS) {
                int[] admittedAndBroken = new int[2];
                for (boolean on : new boolean[] {false, true}) {
                    NumberParser parser = options.parser(grammar, on);
                    for (String text : texts) {
                        assertJudges(options, parser, text, admittedAndBroken);
                    }
                }
                assertTrue(admittedAndBroken[0] > 10 && admittedAndBroken[1] > 10,
                        () -> options + " admitted " + admittedAndBroken[0] + " and broke " + admittedAndBroken[1]);
            }
        }
    }

    /** Values at the largest {@code double} and {@code float} and past each, which few fuzzed texts are. */
    private static List<String> aboutTheEdgesOfTheFloats() {
        List<String> texts = new ArrayList<>(List.of(".inf", "-.inf"));
        for (String sign : List.of("", "-")) {
            for (int digit = 1; digit <= 9; digit++) {
                texts.add(sign + "1.797693134862315" + digit + "e308");
                texts.add(sign + "3.4028235" + digit + "e38");
                texts.add(sign + "3.402823" + digit + "e38");
                texts.add(sign + digit + "e400");
                texts.add(sign + digit + "e399");
            }
        }
        return texts;
    }

    /**
     * Texts that round to a bound's own {@code double} or {@code float}, on either side of the bound and on it: a read of
     * a float judges the value it rounds to against the bound rounded, so each is within an inclusive bound and outside
     * an exclusive one, and a read of an integer or a decimal judges the exact value.
     */
    @Test
    void aTextRoundingToABoundsDoubleIsJudgedAsThatDouble() {
        Random random = new Random(20261210L);
        int[] admittedAndBroken = new int[2];
        for (int i = 0; i < 3_000; i++) {
            double x = i % 2 == 0 ? Double.longBitsToDouble(random.nextLong()) : random.nextGaussian() * 1e3;
            if (!Double.isFinite(x)) {
                continue;
            }
            BigDecimal bound = new BigDecimal(Double.toString(x));
            BigDecimal nudge = BigDecimal.ONE.movePointLeft(bound.scale() + 25);
            List<String> texts = List.of(bound.toString(), new BigDecimal(x).toString(), bound.add(nudge).toString(),
                    bound.subtract(nudge).toString());
            for (Options options : List.of(new Options(bound, null, null, null, null),
                    new Options(null, bound, null, null, null), new Options(null, null, bound, null, null),
                    new Options(null, null, null, bound, null))) {
                NumberParser parser = options.parser(TestGrammars.JSON, false);
                for (String text : texts) {
                    assertJudges(options, parser, text, admittedAndBroken);
                }
            }
        }
        assertTrue(admittedAndBroken[0] > 1_000 && admittedAndBroken[1] > 1_000);
    }

    static void assertJudges(Options options, NumberParser parser, String text, int[] admittedAndBroken) {
        String buffer = "[" + text + "]";
        for (Target target : Target.values()) {
            Optional<Verdict> expected = expected(options, parser, target, text);
            if (expected.isEmpty()) {
                continue;
            }
            String context = target + " \"" + text + "\" under " + options + ", integral decimals "
                    + parser.allowIntegralDecimals() + ", overflow refused " + parser.refuseOverflow();
            assertEquals(expected.get(), read(parser, target, buffer, 1, buffer.length() - 1), context);
            assertEquals(expected.get(), readThrowing(parser, target, text), () -> context + ", throwing");
            if (expected.get().constraint() != null) {
                admittedAndBroken[1]++;
            } else if (expected.get().refusal() == null) {
                admittedAndBroken[0]++;
            }
        }
    }

    // ── The boundaries, by hand ─────────────────────────────────────────

    private static NumberParser.Builder strict() {
        return NumberParser.builder(TestGrammars.ALL_ON);
    }

    private static NumberParser.Builder all() {
        return NumberParser.builder(TestGrammars.ALL_ON).allowIntegralDecimals(true);
    }

    private static BigDecimal d(String text) {
        return new BigDecimal(text);
    }

    /** Every read of {@code text} under {@code parser} breaks {@code constraint}, by both forms. */
    private static void assertBroken(NumberParser parser, String text, Constraint constraint, Target... targets) {
        for (Target target : targets.length == 0 ? Target.values() : targets) {
            assertEquals(Verdict.broken(constraint), readThrowing(parser, target, text), () -> target + " " + text);
            assertEquals(Verdict.broken(constraint), read(parser, target, text, 0, text.length()),
                    () -> target + " " + text);
        }
    }

    /** Every read of {@code text} under {@code parser} is past {@code limit}, by both forms. */
    private static void assertPast(NumberParser parser, String text, Limit limit, Target... targets) {
        Verdict past = Verdict.past(limit, limit == Limit.RANGE ? 0 : -1);
        for (Target target : targets) {
            assertEquals(past, readThrowing(parser, target, text), () -> target + " " + text);
            assertEquals(past, read(parser, target, text, 0, text.length()), () -> target + " " + text);
        }
    }

    /** Every read of {@code text} under {@code parser} admits it. */
    private static void assertAdmitted(NumberParser parser, String text, Target... targets) {
        for (Target target : targets.length == 0 ? Target.values() : targets) {
            Verdict verdict = readThrowing(parser, target, text);
            assertEquals(null, verdict.refusal(), () -> target + " " + text);
            assertEquals(verdict, read(parser, target, text, 0, text.length()), () -> target + " " + text);
        }
    }

    @Test
    void aBoundEqualToTheValueAdmitsItInclusiveAndRefusesItExclusive() {
        for (String text : List.of("5", "5.0", "50e-1", "0x5", "+5", "5_0e-1")) {
            assertAdmitted(all().min(d("5")).build(), text);
            assertAdmitted(all().max(d("5.000")).build(), text);
            assertBroken(all().exclusiveMin(d("5")).build(), text, Constraint.EXCLUSIVE_MIN);
            assertBroken(all().exclusiveMax(d("5e0")).build(), text, Constraint.EXCLUSIVE_MAX);
        }
    }

    @Test
    void aLongsEdgesAreBoundsLikeAnyOther() {
        String least = "-9223372036854775808";
        String greatest = "9223372036854775807";
        NumberParser inclusive = all().min(d(least)).max(d(greatest)).build();
        assertEquals(Long.MIN_VALUE, inclusive.parseLong(least));
        assertEquals(Long.MAX_VALUE, inclusive.parseLong(greatest));
        assertBroken(inclusive, "-9223372036854775809", Constraint.MIN, Target.BIG_INTEGER, Target.BIG_DECIMAL);
        assertBroken(inclusive, "9223372036854775808", Constraint.MAX, Target.BIG_INTEGER, Target.BIG_DECIMAL);
        NumberParser exclusive = all().exclusiveMin(d(least)).exclusiveMax(d(greatest)).build();
        assertBroken(exclusive, least, Constraint.EXCLUSIVE_MIN);
        assertBroken(exclusive, greatest, Constraint.EXCLUSIVE_MAX);
        assertEquals(Long.MIN_VALUE + 1, exclusive.parseLong("-9223372036854775807"));
        assertEquals(Long.MAX_VALUE - 1, exclusive.parseLong("9223372036854775806"));
    }

    @Test
    void aBoundOutsideTheTargetsRangeRefusesEveryValueOrNone() {
        NumberParser above = all().min(d("1e30")).build();
        assertBroken(above, "9223372036854775807", Constraint.MIN);
        assertBroken(above, "1", Constraint.MIN);
        assertAdmitted(above, "1e30", Target.DOUBLE, Target.BIG_INTEGER, Target.BIG_DECIMAL);
        NumberParser below = all().max(d("-1e30")).build();
        assertBroken(below, "-9223372036854775808", Constraint.MAX);
        NumberParser wide = all().min(d("-1e30")).max(d("1e30")).build();
        assertAdmitted(wide, "-9223372036854775808");
        assertAdmitted(wide, "9223372036854775807");
        // A bound past the doubles rounds to an infinity, which the infinity read equals: a parser of a float's width
        // makes no parser of it (aFloatsBoundsAreJudgedAtBuildAsTheyRound), and one of none judges so.
        NumberParser pastDoubles = all().max(d("1e400")).build();
        assertAdmitted(pastDoubles, "1e308", Target.DOUBLE, Target.BIG_INTEGER, Target.BIG_DECIMAL);
        assertAdmitted(pastDoubles, "1e399", Target.BIG_DECIMAL);
        assertBroken(pastDoubles, "1e401", Constraint.MAX, Target.BIG_DECIMAL);
        assertAdmitted(pastDoubles, "1e401", Target.DOUBLE, Target.FLOAT);
        assertAdmitted(pastDoubles, ".inf", Target.DOUBLE);
        assertBroken(all().min(d("1e400")).build(), "1e308", Constraint.MIN, Target.DOUBLE, Target.BIG_INTEGER,
                Target.BIG_DECIMAL);
        assertAdmitted(all().min(d("-1e400")).build(), "-.inf", Target.DOUBLE);
        assertBroken(all().exclusiveMin(d("-1e400")).build(), "-.inf", Constraint.EXCLUSIVE_MIN, Target.DOUBLE);
        NumberParser fraction = all().min(d("0.2")).max(d("0.8")).build();
        assertBroken(fraction, "0", Constraint.MIN);
        assertBroken(fraction, "1", Constraint.MAX);
        assertAdmitted(fraction, "0.5", Target.DOUBLE, Target.BIG_DECIMAL);
    }

    @Test
    void negativeZeroIsZero() {
        NumberParser exclusive = all().exclusiveMax(d("0")).build();
        NumberParser inclusive = all().min(d("0")).build();
        for (String text : List.of("-0", "-0.0", "-0e5", "-0x0")) {
            assertBroken(exclusive, text, Constraint.EXCLUSIVE_MAX);
            assertAdmitted(inclusive, text);
        }
        assertEquals(-0.0, inclusive.parseDouble("-0.0"));
        assertBroken(all().exclusiveMin(d("0")).build(), "-0", Constraint.EXCLUSIVE_MIN);
    }

    @Test
    void multipleOfIsExactOnTheDecimalWritten() {
        NumberParser tenth = all().multipleOf(d("0.1")).build();
        assertAdmitted(tenth, "0.3", Target.DOUBLE, Target.BIG_DECIMAL);
        assertEquals(0.3, tenth.parseDouble("0.3"));
        assertAdmitted(tenth, "3");
        assertAdmitted(tenth, "-123.4", Target.DOUBLE, Target.BIG_DECIMAL);
        assertBroken(tenth, "0.35", Constraint.MULTIPLE_OF, Target.DOUBLE, Target.BIG_DECIMAL);
        assertBroken(tenth, "0.30000000000000004", Constraint.MULTIPLE_OF, Target.DOUBLE, Target.BIG_DECIMAL);
        assertBroken(tenth, "1e-400", Constraint.MULTIPLE_OF, Target.DOUBLE, Target.BIG_DECIMAL);
        assertAdmitted(tenth, "1e400", Target.BIG_INTEGER, Target.BIG_DECIMAL);
        NumberParser quarter = all().multipleOf(d("0.25")).build();
        assertAdmitted(quarter, "0.75", Target.DOUBLE, Target.BIG_DECIMAL);
        assertAdmitted(quarter, "-3");
        assertBroken(quarter, "0.7", Constraint.MULTIPLE_OF, Target.DOUBLE, Target.BIG_DECIMAL);
        NumberParser twoAndAHalf = all().multipleOf(d("2.5")).build();
        assertAdmitted(twoAndAHalf, "5");
        assertBroken(twoAndAHalf, "6", Constraint.MULTIPLE_OF);
        NumberParser three = all().multipleOf(d("3")).build();
        assertAdmitted(three, "-9");
        assertAdmitted(three, "0x1b");
        assertAdmitted(three, "9223372036854775806");
        assertBroken(three, "10", Constraint.MULTIPLE_OF);
        assertBroken(three, "9223372036854775807", Constraint.MULTIPLE_OF);
        NumberParser pastLongs = all().multipleOf(d("9223372036854775808")).build();
        assertAdmitted(pastLongs, "0");
        assertAdmitted(pastLongs, "-9223372036854775808");
        assertBroken(pastLongs, "9223372036854775807", Constraint.MULTIPLE_OF);
        NumberParser thousand = all().multipleOf(d("1e3")).build();
        assertAdmitted(thousand, "5000");
        assertAdmitted(thousand, "5e3");
        assertBroken(thousand, "500", Constraint.MULTIPLE_OF);
    }

    @Test
    void aNaNUnderABoundIsRefusedAsANaNAndAnInfinityLiesWithinNoBoundOnItsSide() {
        for (Target target : List.of(Target.DOUBLE, Target.FLOAT)) {
            for (NumberParser bounded : List.of(all().min(d("0")).build(), all().exclusiveMin(d("0")).build(),
                    all().max(d("0")).build(), all().exclusiveMax(d("0")).build(), all().multipleOf(d("1")).build(),
                    all().refuseOverflow(true).max(d("10")).build())) {
                assertEquals(Verdict.refused(Reason.NAN, 0), readThrowing(bounded, target, ".nan"), target.name());
                assertEquals(Verdict.refused(Reason.CHARACTER, 2), readThrowing(bounded, target, "-.nan"),
                        "a bound changes no production");
                assertEquals(Verdict.refused(Reason.CHARACTER, 1), readThrowing(bounded, target, ".NaN"));
                assertEquals(Verdict.refused(Reason.CHARACTER, 4), readThrowing(bounded, target, ".nanx"));
            }
            assertTrue(Double.isNaN(all().build().parseDouble(".nan")), "with no bound a NaN is read");
            NumberGrammar.Builder specials = NumberGrammar.builder().allowSpecialValues(true);
            assertEquals(Verdict.broken(Constraint.MIN_LENGTH), readThrowing(NumberParser.builder(
                    specials.minLength(5).build()).min(d("0")).build(), target, ".nan"), "the length first");
            assertEquals(Verdict.refused(Reason.NAN, 0), readThrowing(NumberParser.builder(
                    NumberGrammar.builder().allowSpecialValues(true).maxIntegerDigits(1).build()).max(d("10")).build(),
                    target, ".nan"), "the bounds on digits hold no special value");
        }
        assertEquals(Double.POSITIVE_INFINITY, all().min(d("0")).build().parseDouble("+.inf"));
        assertBroken(all().max(d("1e300")).build(), ".inf", Constraint.MAX, Target.DOUBLE);
        assertEquals(Double.NEGATIVE_INFINITY, all().max(d("0")).build().parseDouble("-.infinity"));
        assertBroken(all().exclusiveMin(d("0")).build(), "-.inf", Constraint.EXCLUSIVE_MIN, Target.DOUBLE);
        assertBroken(all().multipleOf(d("1")).build(), "-.inf", Constraint.MULTIPLE_OF, Target.DOUBLE);
        assertEquals(Verdict.refused(Reason.SPECIAL_VALUE, 0), readThrowing(all().min(d("0")).build(),
                Target.LONG, ".nan"));
    }

    /**
     * An infinity breaks the bounds on its side and meets the others, of every bound that rounds to a finite
     * {@code double}, the greatest among them; a bound that rounds to an infinity is that infinity, which an inclusive
     * bound admits and an exclusive one refuses, on its own side.
     */
    @Test
    void anInfinityMeetsEveryBoundOnTheOtherSide() {
        for (String bound : List.of("1.7976931348623159e308", "1e400", "1e8192")) {
            BigDecimal above = d(bound);
            assertReads(Double.POSITIVE_INFINITY, all().max(above).build(), ".inf");
            assertBroken(all().exclusiveMax(above).build(), ".inf", Constraint.EXCLUSIVE_MAX, Target.DOUBLE);
            assertReads(Double.POSITIVE_INFINITY, all().min(above).build(), ".inf");
            assertBroken(all().exclusiveMin(above).build(), ".inf", Constraint.EXCLUSIVE_MIN, Target.DOUBLE);
            assertReads(Double.NEGATIVE_INFINITY, all().min(above.negate()).build(), "-.inf");
            assertBroken(all().exclusiveMin(above.negate()).build(), "-.inf", Constraint.EXCLUSIVE_MIN, Target.DOUBLE);
            assertReads(Double.NEGATIVE_INFINITY, all().exclusiveMax(above).build(), "-.inf");
        }
        for (String bound : List.of("1e300", "1.7976931348623157e308", "1.7976931348623158e308")) {
            BigDecimal above = d(bound);
            BigDecimal below = above.negate();
            for (BigDecimal either : List.of(above, below)) {
                assertReads(Double.POSITIVE_INFINITY, all().min(either).build(), ".inf");
                assertReads(Double.POSITIVE_INFINITY, all().exclusiveMin(either).build(), ".inf");
                assertReads(Double.NEGATIVE_INFINITY, all().max(either).build(), "-.inf");
                assertReads(Double.NEGATIVE_INFINITY, all().exclusiveMax(either).build(), "-.inf");
                assertBroken(all().max(either).build(), ".inf", Constraint.MAX, Target.DOUBLE);
                assertBroken(all().exclusiveMax(either).build(), ".inf", Constraint.EXCLUSIVE_MAX, Target.DOUBLE);
                assertBroken(all().min(either).build(), "-.inf", Constraint.MIN, Target.DOUBLE);
                assertBroken(all().exclusiveMin(either).build(), "-.inf", Constraint.EXCLUSIVE_MIN, Target.DOUBLE);
            }
            assertBroken(all().min(above).multipleOf(d("1")).build(), ".inf", Constraint.MULTIPLE_OF, Target.DOUBLE);
            assertBroken(all().max(below).multipleOf(d("1")).build(), "-.inf", Constraint.MULTIPLE_OF, Target.DOUBLE);
        }
    }

    /** No finite {@code double} reaches a bound that rounds to an infinity, from either side. */
    @Test
    void theLargestDoubleLiesShortOfABoundPastTheDoubles() {
        String largest = "1.7976931348623157e308";
        BigDecimal past = d("1.7976931348623159e308");
        assertReads(Double.MAX_VALUE, all().max(past).build(), largest);
        assertReads(Double.MAX_VALUE, all().exclusiveMax(past).build(), largest);
        assertBroken(all().min(past).build(), largest, Constraint.MIN, Target.DOUBLE, Target.BIG_DECIMAL);
        assertBroken(all().exclusiveMin(past).build(), largest, Constraint.EXCLUSIVE_MIN, Target.DOUBLE,
                Target.BIG_DECIMAL);
        assertReads(-Double.MAX_VALUE, all().min(past.negate()).build(), "-" + largest);
        assertReads(-Double.MAX_VALUE, all().exclusiveMin(past.negate()).build(), "-" + largest);
        assertBroken(all().max(past.negate()).build(), "-" + largest, Constraint.MAX, Target.DOUBLE,
                Target.BIG_DECIMAL);
        assertBroken(all().exclusiveMax(past.negate()).build(), "-" + largest, Constraint.EXCLUSIVE_MAX,
                Target.DOUBLE, Target.BIG_DECIMAL);
    }

    /** {@code parser}'s {@code double} read of {@code text} answers {@code value}, by both forms. */
    private static void assertReads(double value, NumberParser parser, String text) {
        assertEquals(Verdict.of(value), readThrowing(parser, Target.DOUBLE, text));
        assertEquals(Verdict.of(value), read(parser, Target.DOUBLE, text, 0, text.length()));
    }

    /**
     * A read of a float judges the value it rounds to, against each bound rounded once to its type, as the hub's README
     * states it in A float's bound; a decimal read of the same text judges its exact value.
     */
    @Test
    void aFloatReadIsJudgedOnItsRoundingAgainstTheBoundRounded() {
        NumberParser tenth = all().max(d("0.1")).build();
        assertEquals(0.1, tenth.parseDouble("0.1"));
        assertEquals(0.1, tenth.parseDouble("0.10000000000000001"));
        assertBroken(tenth, "0.10000000000000001", Constraint.MAX, Target.BIG_DECIMAL);
        assertBroken(all().exclusiveMin(d("1")).build(), "1.00000000000000000000000001", Constraint.EXCLUSIVE_MIN,
                Target.DOUBLE, Target.FLOAT);
        assertEquals(1.0, all().min(d("1")).build().parseDouble("0.99999999999999999999999999"));
        assertEquals(0.0, all().min(d("1e-400")).build().parseDouble("0"));
        NumberParser aboveAZero = all().exclusiveMin(d("1e-400")).build();
        assertBroken(aboveAZero, "2e-400", Constraint.EXCLUSIVE_MIN, Target.DOUBLE);
        assertEquals(Double.MIN_VALUE, aboveAZero.parseDouble("5e-324"));
        assertBroken(all().exclusiveMin(d("0")).build(), "1e-400", Constraint.EXCLUSIVE_MIN, Target.DOUBLE);
        assertBroken(all().exclusiveMin(d("-0")).build(), "0", Constraint.EXCLUSIVE_MIN, Target.DOUBLE);
        assertEquals(-0.0, all().min(d("0")).build().parseDouble("-0"));
        assertEquals(0.0, all().max(d("0")).build().parseDouble("1e-99999999999"));
        assertBroken(all().exclusiveMax(d("1.00000000000000011102230246251565404236316680908203125")).build(), "1",
                Constraint.EXCLUSIVE_MAX, Target.DOUBLE);
        assertEquals(Double.MIN_VALUE, all().min(d("3e-324")).build().parseDouble("2.5e-324"));
        assertEquals(Double.MAX_VALUE, all().max(d("1.7976931348623157e308")).build()
                .parseDouble("1.7976931348623158e308"));
        assertEquals(1.00000006f, all().max(d("1.0000000596046447753906251")).build().parseBinary32("1.00000006"));
        assertEquals(16.0, all().max(d("16")).build().parseDouble("0x10"));
        assertBroken(all().exclusiveMax(d("16")).build(), "0x10", Constraint.EXCLUSIVE_MAX, Target.DOUBLE);
        // The step judges the exact value still: 1.00000000000000000000000001 is the double 1, and no multiple of 1.
        NumberParser whole = all().multipleOf(d("1")).build();
        assertEquals(1.0, whole.parseDouble("1"));
        assertBroken(whole, "1.00000000000000000000000001", Constraint.MULTIPLE_OF, Target.DOUBLE);
    }

    private static NumberParser.Builder binary64() {
        return all().floatWidth(FloatFormat.Width.BINARY64);
    }

    /**
     * A parser given a float's width judges its bounds at build as they round to it, as the hub's README states it in
     * The options: a bound that rounds to an infinity, bounds that leave no value of the width, and bounds and a step
     * that leave no multiple whose value of the width is between them make none; two bounds are ordered as they round;
     * and an infinity is a value of the width beyond an exclusive bound of the greatest finite one.
     */
    @Test
    void aFloatsBoundsAreJudgedAtBuildAsTheyRound() {
        assertRefusedBuild(binary64().max(d("1e400")),
                "the bound 1E+400 rounds to an infinity, past the greatest finite binary64");
        assertRefusedBuild(binary64().min(d("-1.7976931348623159e308")),
                "the bound -1.7976931348623159E+308 rounds to an infinity, past the greatest finite binary64");
        assertRefusedBuild(all().floatWidth(FloatFormat.Width.BINARY32).max(d("3.4028236e38")),
                "the bound 3.4028236E+38 rounds to an infinity, past the greatest finite binary32");
        all().max(d("3.4028236e38")).floatWidth(FloatFormat.Width.BINARY64).build();
        assertRefusedBuild(binary64().exclusiveMin(d("1")).exclusiveMax(d("1.0000000000000002")),
                "the bounds leave no value of binary64 between them, once rounded to it");
        assertRefusedBuild(binary64().exclusiveMin(d("1")).max(d("1.00000000000000000001")),
                "the bounds leave no value of binary64 between them, once rounded to it");
        NumberParser ordered = binary64().min(d("1.00000000000000000002")).max(d("1.00000000000000000001")).build();
        assertEquals(1.0, ordered.parseDouble("1"));
        assertRefusedBuild(all().min(d("1.00000000000000000002")).max(d("1.00000000000000000001")),
                "min 1.00000000000000000002 and max 1.00000000000000000001 leave nothing between them: the lower is "
                        + "greater than the upper");
        NumberParser greatest = binary64().exclusiveMin(d("1.7976931348623157e308")).build();
        assertEquals(Double.POSITIVE_INFINITY, greatest.parseDouble("1e999"));
        assertBroken(greatest, "1.7976931348623157e308", Constraint.EXCLUSIVE_MIN, Target.DOUBLE);
        // A step with two bounds: a multiple whose double is within the rounded bounds, though it is outside the exact.
        assertEquals(1.0, binary64().min(d("0.9999999999999999999")).max(d("0.99999999999999999995"))
                .multipleOf(d("1")).build().parseDouble("1"));
        assertRefusedBuild(binary64().exclusiveMin(d("0.99999999999999999999")).max(d("1.5")).multipleOf(d("1")),
                "the bounds leave no multiple of multipleOf 1 whose binary64 is between them, once rounded to it");
        // At the ends of the exact values that round to a double: 2 - 2^-53 rounds to 2, whose word is even, and
        // 1 + 2^-53 does not round to the double above 1, whose word is odd.
        binary64().min(d("2")).max(d("2")).multipleOf(d("2").subtract(new BigDecimal(0x1p-53))).build();
        BigDecimal aboveOne = new BigDecimal(Math.nextUp(1.0));
        assertRefusedBuild(binary64().min(aboveOne).max(aboveOne).multipleOf(d("1").add(new BigDecimal(0x1p-53))),
                "the bounds leave no multiple of multipleOf " + d("1").add(new BigDecimal(0x1p-53)) + " whose binary64 is "
                        + "between them, once rounded to it");
        // Past the greatest finite value, a value rounds to it up to halfway to the next power of two, 2^1024 or
        // 2^128, which is excluded: the greatest's word is odd.
        for (FloatFormat.Width width : FloatFormat.Width.values()) {
            boolean b32 = width == FloatFormat.Width.BINARY32;
            BigDecimal top = new BigDecimal(b32 ? Float.MAX_VALUE : Double.MAX_VALUE);
            BigDecimal half = new BigDecimal(BigInteger.TWO.pow(b32 ? 103 : 970));
            BigDecimal within = top.add(half.divide(BigDecimal.TWO));
            all().floatWidth(width).min(top).max(top).multipleOf(within).build();
            assertThrows(IllegalArgumentException.class, () -> all().floatWidth(width).min(top).max(top)
                    .multipleOf(top.add(half)).build());
            all().floatWidth(width).min(top.negate()).max(top.negate()).multipleOf(within).build();
        }
        // A step with one bound is not judged so: a min of the greatest double and a step of 1e300 reads nothing.
        binary64().min(d("1.7976931348623157e308")).multipleOf(d("1e300")).build();
        // A size changes neither rule.
        assertEquals(1.0, binary64().size(new IntegerSize(8, false)).min(d("1.00000000000000000002"))
                .max(d("1.00000000000000000001")).build().parseDouble("1"));
        assertRefusedBuild(binary64().size(new IntegerSize(8, false)).exclusiveMax(d("0")),
                "the bounds and the size leave no value between them: the bounds leave no value of binary64 between "
                        + "them, once rounded to it");
        binary64().size(new IntegerSize(3_401, true)).min(d("0")).build();
    }

    @Test
    void theTextsRefusalComesBeforeTheValues() {
        NumberParser bounded = strict().min(d("10")).max(d("20")).build();
        assertEquals(Verdict.refused(Reason.DECIMAL, 1), readThrowing(bounded, Target.LONG, "1.5"));
        assertEquals(Verdict.past(Limit.RANGE, 0), readThrowing(bounded, Target.LONG, "9223372036854775808"));
        assertBroken(bounded, "1e400", Constraint.MAX, Target.DOUBLE, Target.FLOAT);
        NumberParser refusing = strict().min(d("10")).max(d("20")).multipleOf(d("3")).refuseOverflow(true).build();
        assertBroken(refusing, "1e400", Constraint.REFUSE_OVERFLOW, Target.DOUBLE);
        assertBroken(refusing, "-1e40", Constraint.REFUSE_OVERFLOW, Target.FLOAT);
        assertBroken(refusing, "1e40", Constraint.MAX, Target.DOUBLE);
        assertBroken(refusing, ".inf", Constraint.MAX, Target.DOUBLE, Target.FLOAT);
        assertEquals(Verdict.refused(Reason.CHARACTER, 1), readThrowing(bounded, Target.LONG, "1x"));
    }

    /** A bound is compared by the position of its leading digit, and a step takes no power of ten past its own bits. */
    @Test
    void anExponentIsNotMultipliedOutToJudgeIt() {
        NumberParser bounded = all().min(d("-100")).max(d("100")).build();
        NumberParser tenth = all().multipleOf(d("0.1")).build();
        NumberParser seven = all().multipleOf(d("7")).build();
        NumberParser power = all().multipleOf(new BigDecimal(BigInteger.TWO.pow(1_024))).build();
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
            for (String exponent : List.of("100000000", "2147483647", "99999999999")) {
                for (NumberParser each : List.of(bounded, tenth, seven, power)) {
                    assertBroken(each, "1e" + exponent, Constraint.MAX_LENGTH, Target.BIG_INTEGER);
                    assertPast(each, "1e" + exponent, Limit.EXPONENT, Target.BIG_DECIMAL);
                    assertPast(each, "-14e-" + exponent, Limit.EXPONENT, Target.BIG_DECIMAL);
                }
                assertBroken(tenth, "1e-" + exponent, Constraint.MULTIPLE_OF, Target.DOUBLE);
                assertAdmitted(tenth, "0e-" + exponent, Target.DOUBLE);
                assertAdmitted(tenth, "0e" + exponent);
            }
            // The greatest and the least exponents a decimal read admits, judged as the farthest are.
            assertBroken(bounded, "1e6144", Constraint.MAX, Target.BIG_DECIMAL, Target.DOUBLE);
            assertBroken(bounded, "-9.99e6144", Constraint.MIN, Target.BIG_DECIMAL, Target.DOUBLE);
            assertAdmitted(bounded, "1e-6176", Target.BIG_DECIMAL, Target.DOUBLE);
            assertAdmitted(tenth, "1e6144", Target.BIG_DECIMAL, Target.DOUBLE);
            assertAdmitted(power, "1e6144", Target.BIG_DECIMAL, Target.DOUBLE);
            assertBroken(seven, "1e6144", Constraint.MULTIPLE_OF, Target.BIG_DECIMAL, Target.DOUBLE);
            assertBroken(tenth, "1.5e-6176", Constraint.MULTIPLE_OF, Target.BIG_DECIMAL, Target.DOUBLE);
        });
    }

    /** Each exponent is a small one where 32 bits or 64 of it are kept: 1, 0 and 3. */
    @Test
    void anExponentLongerThanAnIntIsNotWrapped() {
        NumberParser integral = all().allowIntegralDecimals(true).build();
        NumberParser above = all().allowIntegralDecimals(true).exclusiveMin(d("1e-400")).build();
        for (String exponent : List.of("4294967297", "4294967296", "18446744073709551619")) {
            assertPast(integral, "1e" + exponent, Limit.RANGE, Target.LONG);
            assertBroken(integral, "1e" + exponent, Constraint.MAX_LENGTH, Target.BIG_INTEGER);
            assertEquals(Verdict.refused(Reason.DECIMAL, 4),
                    readThrowing(integral, Target.BIG_INTEGER, "1000e-" + exponent));
            assertBroken(above, "1e-" + exponent, Constraint.EXCLUSIVE_MIN, Target.DOUBLE);
        }
    }

    /** A step of 1,000 twos, and one of as many fives as fit: every power of ten up to it counts, and none past it. */
    @Test
    void aStepOfTwosOrFivesIsHeldToThePowerOfTenItNeeds() {
        for (BigInteger step : List.of(BigInteger.TWO.pow(1_000), BigInteger.valueOf(5).pow(400))) {
            int needed = step.testBit(0) ? 400 : 1_000;
            NumberParser parser = all().multipleOf(new BigDecimal(step)).build();
            assertAdmitted(parser, "1e" + needed, Target.BIG_DECIMAL);
            assertBroken(parser, "1e" + (needed - 1), Constraint.MULTIPLE_OF, Target.BIG_DECIMAL);
            assertAdmitted(parser, "1e" + (needed + 1), Target.BIG_DECIMAL);
        }
    }

    // ── build()'s refusals ──────────────────────────────────────────────

    private static void assertRefusedBuild(NumberParser.Builder builder, String message) {
        assertEquals(message, assertThrows(IllegalArgumentException.class, builder::build).getMessage());
    }

    @Test
    void bothFormsOfOneSideAreRefused() {
        assertRefusedBuild(strict().min(d("1")).exclusiveMin(d("0")),
                "min 1 and exclusiveMin 0 are both set, and a lower bound is one or the other");
        assertRefusedBuild(NumberParser.builder(NumberGrammar.JSON).max(d("1")).exclusiveMax(d("2")),
                "max 1 and exclusiveMax 2 are both set, and an upper bound is one or the other");
    }

    @Test
    void boundsLeavingNothingBetweenThemAreRefused() {
        assertRefusedBuild(NumberParser.builder(NumberGrammar.JSON).min(d("2")).max(d("1.5")),
                "min 2 and max 1.5 leave nothing between them: the lower is greater than the upper");
        assertRefusedBuild(NumberParser.builder(NumberGrammar.JSON).exclusiveMin(d("1")).max(d("1.0")),
                "exclusiveMin 1 and max 1.0 leave nothing between them: they are one value, which an exclusive bound "
                        + "excludes");
        assertRefusedBuild(NumberParser.builder(NumberGrammar.JSON).min(d("1")).exclusiveMax(d("1")),
                "min 1 and exclusiveMax 1 leave nothing between them: they are one value, which an exclusive bound "
                        + "excludes");
        assertEquals(1L, NumberParser.builder(NumberGrammar.JSON).min(d("1")).max(d("1.00")).build().parseLong("1"));
    }

    @Test
    void aStepThatIsNotPositiveIsRefused() {
        assertRefusedBuild(NumberParser.builder(NumberGrammar.JSON).multipleOf(d("0")),
                "multipleOf 0 is not greater than zero, and a step is");
        assertRefusedBuild(NumberParser.builder(NumberGrammar.JSON).multipleOf(d("-0.5")),
                "multipleOf -0.5 is not greater than zero, and a step is");
    }

    @Test
    void boundsHoldingNoMultipleAreRefused() {
        assertRefusedBuild(NumberParser.builder(NumberGrammar.JSON).min(d("0.1")).max(d("0.9")).multipleOf(d("1")),
                "min 0.1 and max 0.9 leave no multiple of multipleOf 1 between them");
        assertRefusedBuild(NumberParser.builder(NumberGrammar.JSON).exclusiveMin(d("0")).exclusiveMax(d("1"))
                .multipleOf(d("1")), "exclusiveMin 0 and exclusiveMax 1 leave no multiple of multipleOf 1 between them");
        assertRefusedBuild(NumberParser.builder(NumberGrammar.JSON).min(d("-0.9")).max(d("-0.1"))
                .multipleOf(d("1")), "min -0.9 and max -0.1 leave no multiple of multipleOf 1 between them");
        NumberParser.builder(NumberGrammar.JSON).min(d("1")).max(d("1")).multipleOf(d("1")).build();
        NumberParser.builder(NumberGrammar.JSON).exclusiveMin(d("0")).exclusiveMax(d("1")).multipleOf(d("0.5"))
                .build();
        NumberParser.builder(NumberGrammar.JSON).min(d("-1")).max(d("-0.5")).multipleOf(d("1")).build();
    }

    /** Every option at 1,024 digits and at either end of an exponent, and one past each. */
    @Test
    void anOptionHasAtMost1024DigitsAndAnExponentOf8192() {
        String digits = "9".repeat(1_024);
        List<BiFunction<NumberParser.Builder, BigDecimal, NumberParser.Builder>> options = List.of(
                NumberParser.Builder::min, NumberParser.Builder::exclusiveMin, NumberParser.Builder::max,
                NumberParser.Builder::exclusiveMax, NumberParser.Builder::multipleOf);
        List<String> names = List.of("min", "exclusiveMin", "max", "exclusiveMax", "multipleOf");
        for (int i = 0; i < options.size(); i++) {
            for (String admitted : List.of(digits, digits + "e8192", digits + "e-8192", "1e8192", "1e-8192")) {
                options.get(i).apply(all(), d(admitted)).build();
            }
            for (String refused : List.of(digits + "9", "1e8193", "1e-8193", "1e2147483647", "1e-2147483647")) {
                BigDecimal value = d(refused);
                assertRefusedBuild(options.get(i).apply(all(), value), names.get(i) + " has " + value.precision()
                        + " digits and the exponent " + -value.scale() + ", and an option has at most 1024 and one of "
                        + "-8192 to 8192");
            }
        }
    }

    /** The widest options there are: what build() works out of them is the options' own size, and no time. */
    @Test
    void theWidestOptionsBuildAtOnce() {
        BigDecimal widest = d("9".repeat(1_024) + "e8192");
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
            for (String step : List.of("1", "1e-8192", "1e8192", "7".repeat(1_024) + "e-8192")) {
                NumberParser parser = all().min(widest.negate()).max(widest).multipleOf(d(step)).build();
                assertAdmitted(parser, "0", Target.BIG_DECIMAL);
            }
            NumberParser least = all().min(d("1e-8192")).build();
            // 9e-8193 is below the bound, and its double, 0, is the bound's own.
            assertAdmitted(least, "9e-8193", Target.DOUBLE);
            assertAdmitted(least, "1e-8192", Target.DOUBLE);
        });
    }

    @Test
    void anOptionIsGivenAsAValueAndReadBack() {
        assertThrows(NullPointerException.class, () -> strict().min(null));
        assertThrows(NullPointerException.class, () -> strict().multipleOf(null));
        NumberParser parser = NumberParser.builder(NumberGrammar.JSON).exclusiveMin(d("0")).max(d("1.50"))
                .multipleOf(d("0.25")).build();
        assertEquals(Optional.empty(), parser.min());
        assertEquals(Optional.of(d("0")), parser.exclusiveMin());
        assertEquals(Optional.of(d("1.50")), parser.max());
        assertEquals(Optional.empty(), parser.exclusiveMax());
        assertEquals(Optional.of(d("0.25")), parser.multipleOf());
    }

    // ── The refusal ─────────────────────────────────────────────────────

    @Test
    void aConstraintPassedOnToTheThrowingRefusalThrowsWhatTheWholeTextReadThrows() {
        NumberParser parser = NumberParser.builder(NumberGrammar.JSON).max(d("100")).build();
        String buffer = "[150]";
        NumberParser sentinel = NumberParser.builder(NumberGrammar.JSON).max(d("100"))
                .longRefusal(NumberRefusal.of((text, begin, end, reason, index) -> -1L,
                        NumberRefusal.<Long>throwing()::constraint, NumberRefusal.<Long>throwing()::limit))
                .build();
        NumberConstraintException e = assertThrows(NumberConstraintException.class,
                () -> sentinel.parseLong(buffer, 1, 4));
        assertEquals(Constraint.MAX, e.constraint());
        assertEquals("the value is greater than max", e.getMessage());
        assertEquals("the value is greater than max",
                assertThrows(NumberConstraintException.class, () -> parser.parseLong("150")).getMessage());
        assertEquals(15L, sentinel.parseLong(buffer, 1, 3));
        assertEquals(-1L, sentinel.parseLong(buffer, 0, 3));
    }

    @Test
    void eachConstraintIsWorded() {
        NumberParser parser = NumberParser.builder(NumberGrammar.JSON).exclusiveMin(d("0")).exclusiveMax(d("10"))
                .multipleOf(d("2")).build();
        assertEquals("the value is not greater than exclusiveMin",
                assertThrows(NumberConstraintException.class, () -> parser.parseLong("0")).getMessage());
        assertEquals("the value is not less than exclusiveMax",
                assertThrows(NumberConstraintException.class, () -> parser.parseLong("10")).getMessage());
        assertEquals("the value is not a multiple of multipleOf",
                assertThrows(NumberConstraintException.class, () -> parser.parseLong("3")).getMessage());
        assertEquals("the value is less than min", assertThrows(NumberConstraintException.class,
                () -> NumberParser.builder(NumberGrammar.JSON).min(d("0")).build().parseLong("-1")).getMessage());
    }
}
