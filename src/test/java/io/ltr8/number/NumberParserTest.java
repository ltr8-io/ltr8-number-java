package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Each typed read against the value {@link NumberForms} reads the same text's form to, narrowed exactly: equal where
 * the target holds it, and refused, for the reason and at the index stated, where it does not. Over every grammar and
 * both settings of the two options, fuzzed, and at the boundaries by hand. {@link FloatReadsTest} has the reads of a
 * {@code hex-float}, which has no form.
 */
class NumberParserTest {

    enum Target { LONG, DOUBLE, FLOAT, BIG_INTEGER, BIG_DECIMAL }

    /**
     * A read's answer: its value, or the reason, limit or constraint it was refused for, with the index, -1 where
     * there is none, and the bound, -1 where there is none.
     */
    record Outcome(Object value, Enum<?> refusal, int index, long bound) {

        static final Outcome OVERFLOW = new Outcome(null, Constraint.REFUSE_OVERFLOW, -1, -1);

        static Outcome of(Object value) {
            return new Outcome(value, null, -1, -1);
        }

        static Outcome refused(Reason reason, int index) {
            return new Outcome(null, reason, index, -1);
        }

        /** Past a {@code long}'s range, on the side of {@code negative}. */
        static Outcome range(boolean negative) {
            return new Outcome(null, Limit.RANGE, 0, negative ? Long.MIN_VALUE : Long.MAX_VALUE);
        }
    }

    private static final NumberParser ALL_ON = NumberParser.builder(TestGrammars.ALL_ON).build();
    /** Both options on, which no read asks both of. */
    private static final NumberParser INTEGRAL = NumberParser.builder(TestGrammars.ALL_ON)
            .allowIntegralDecimals(true).refuseOverflow(true).build();
    private static final NumberParser JSON = NumberParser.builder(NumberGrammar.JSON).build();

    /** The answer a refusal function records, in place of an exception. */
    private static final class Recorder<T> implements NumberRefusal<T> {

        private final T sentinel;
        Enum<?> refusal;
        int index;
        long bound;
        CharSequence text;
        int begin;
        int end;

        Recorder(T sentinel) {
            this.sentinel = sentinel;
        }

        @Override
        public T syntax(CharSequence text, int begin, int end, Reason reason, int index) {
            return record(text, begin, end, reason, index, -1);
        }

        @Override
        public T constraint(CharSequence text, int begin, int end, Constraint constraint, int bound) {
            return record(text, begin, end, constraint, -1, bound);
        }

        @Override
        public T size(CharSequence text, int begin, int end, IntegerSize size) {
            return constraint(text, begin, end, Constraint.SIZE, (int) size.bits());
        }

        @Override
        public T limit(CharSequence text, int begin, int end, Limit limit, long bound, int index) {
            return record(text, begin, end, limit, index, bound);
        }

        private T record(CharSequence text, int begin, int end, Enum<?> refusal, int index, long bound) {
            this.text = text;
            this.begin = begin;
            this.end = end;
            this.refusal = refusal;
            this.index = index;
            this.bound = bound;
            return sentinel;
        }
    }

    private static final Long LONG_SENTINEL = Long.MIN_VALUE + 7;
    private static final Double DOUBLE_SENTINEL = -7.25;
    private static final Float FLOAT_SENTINEL = -7.25f;

    /** {@code target}'s read of {@code [begin, end)}, through a refusal function that records and does not throw. */
    static Outcome read(NumberParser parser, Target target, CharSequence text, int begin, int end) {
        Object value;
        Recorder<?> recorder;
        switch (target) {
            case LONG -> {
                Recorder<Long> r = new Recorder<>(LONG_SENTINEL);
                value = Parsers.builderOf(parser).longRefusal(r).build().parseLong(text, begin, end);
                recorder = r;
            }
            case DOUBLE -> {
                Recorder<Double> r = new Recorder<>(DOUBLE_SENTINEL);
                value = Parsers.builderOf(parser).doubleRefusal(r).build().parseDouble(text, begin, end);
                recorder = r;
            }
            case FLOAT -> {
                Recorder<Float> r = new Recorder<>(FLOAT_SENTINEL);
                value = Parsers.builderOf(parser).floatRefusal(r).build().parseBinary32(text, begin, end);
                recorder = r;
            }
            case BIG_INTEGER -> {
                Recorder<BigInteger> r = new Recorder<>(null);
                value = Parsers.builderOf(parser).bigIntegerRefusal(r).build().parseBigInteger(text, begin, end);
                recorder = r;
            }
            default -> {
                Recorder<BigDecimal> r = new Recorder<>(null);
                value = Parsers.builderOf(parser).bigDecimalRefusal(r).build().parseBigDecimal(text, begin, end);
                recorder = r;
            }
        }
        if (recorder.refusal == null) {
            return Outcome.of(value);
        }
        assertSame(text, recorder.text);
        assertEquals(begin, recorder.begin);
        assertEquals(end, recorder.end);
        return new Outcome(null, recorder.refusal, recorder.index < 0 ? -1 : recorder.index - begin, recorder.bound);
    }

    /** {@code target}'s whole-text read, which throws. */
    static Outcome readThrowing(NumberParser parser, Target target, String text) {
        try {
            return Outcome.of(switch (target) {
                case LONG -> parser.parseLong(text);
                case DOUBLE -> parser.parseDouble(text);
                case FLOAT -> parser.parseBinary32(text);
                case BIG_INTEGER -> parser.parseBigInteger(text);
                case BIG_DECIMAL -> parser.parseBigDecimal(text);
            });
        } catch (NumberParserException e) {
            return switch (e) {
                case NumberSyntaxException syntax -> Outcome.refused(syntax.reason(), syntax.index());
                case NumberConstraintException constraint ->
                        new Outcome(null, constraint.constraint(), -1, constraint.bound());
                case NumberLimitException limit -> new Outcome(null, limit.limit(), limit.index(), limit.bound());
            };
        }
    }

    // ── The oracle ──────────────────────────────────────────────────────

    /**
     * What {@code target}'s read of {@code text} must answer, from its form; empty for a {@code BigInteger} or a
     * {@code BigDecimal} of more than {@link #MOST_DIGITS} digits, which is refused for them: {@link LengthBoundTest}
     * holds that.
     */
    static Optional<Outcome> expected(NumberParser parser, Target target, String text) {
        Optional<NumberForm> form = parser.grammar().tryParse(text);
        if (form.isEmpty()) {
            NumberSyntaxException e = assertThrows(NumberSyntaxException.class, () -> parser.grammar().parse(text));
            return Optional.of(Outcome.refused(e.reason(), e.index()));
        }
        boolean negative = text.startsWith("-");
        return switch (form.get()) {
            case NumberForm.SpecialValueForm special -> {
                double value = special.kind() == NumberForm.SpecialValueForm.Kind.NAN ? Double.NaN
                        : negative ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;
                yield Optional.of(target == Target.DOUBLE ? Outcome.of(value)
                        : target == Target.FLOAT ? Outcome.of((float) value) : Outcome.refused(Reason.SPECIAL_VALUE, 0));
            }
            case NumberForm.IntegerForm f ->
                    Optional.of(integer(parser, NumberForms.toBigInteger(f), target, negative));
            case NumberForm.BasedIntegerForm f ->
                    Optional.of(integer(parser, NumberForms.toBigInteger(f), target, negative));
            case NumberForm.FloatForm f -> decimal(parser, f, target, text, negative);
        };
    }

    /** The bound of the grammars of {@link TestGrammars}, on a text and on the digits of its value. */
    private static final int MOST_DIGITS = 1_024;

    /** The value {@code f} writes, by the JDK's reading of it; empty where its scale is beyond an {@code int}. */
    static Optional<BigDecimal> exactly(NumberForm.FloatForm f) {
        String text = (f.sign().equals(Optional.of(NumberForm.Sign.MINUS)) ? "-" : "") + f.integerPart().orElse("0")
                + f.fractionDigits().map(digits -> "." + digits).orElse("") + f.exponent().map(e -> "e"
                        + (e.sign().equals(Optional.of(NumberForm.Sign.MINUS)) ? "-" : "") + e.digits()).orElse("");
        try {
            return Optional.of(new BigDecimal(text.replace("_", "")));
        } catch (NumberFormatException scaleBeyondAnInt) {
            return Optional.empty();
        }
    }

    /** {@code value} as a {@code BigDecimal} read answers it; empty where it has more than {@code most} digits. */
    static Optional<BigDecimal> asRead(BigDecimal value, int most) {
        if (value.signum() == 0 && value.scale() < 0) {
            return Optional.of(BigDecimal.ZERO);
        }
        if (Math.abs((long) value.scale()) > 2L * most) {
            return Optional.empty();
        }
        return value.abs().toPlainString().replace(".", "").replaceFirst("^0+(?=.{" + (value.scale() > 0
                ? value.scale() + 1 : 1) + "})", "").length() > most ? Optional.empty() : Optional.of(value);
    }

    private static Optional<Outcome> decimal(NumberParser parser, NumberForm.FloatForm f, Target target, String text,
            boolean negative) {
        int marker = firstOf(text, ".eE");
        BigDecimal value = exactly(f).orElse(null);
        if (value == null) {
            boolean zero = f.integerPart().orElse("0").replaceAll("[0_]", "").isEmpty()
                    && f.fractionDigits().orElse("0").replaceAll("[0_]", "").isEmpty();
            boolean shrinks = f.exponent().orElseThrow().sign().equals(Optional.of(NumberForm.Sign.MINUS));
            if (!zero && (target == Target.BIG_DECIMAL
                    || target == Target.BIG_INTEGER && parser.allowIntegralDecimals() && !shrinks)) {
                return Optional.empty();
            }
            if (target == Target.BIG_DECIMAL) {
                return shrinks ? Optional.empty() : Optional.of(Outcome.of(BigDecimal.ZERO));
            }
            return Optional.of(switch (target) {
                case DOUBLE -> dbl(parser, zero || shrinks ? 0 : Double.POSITIVE_INFINITY, negative);
                case FLOAT -> flt(parser, zero || shrinks ? 0 : Float.POSITIVE_INFINITY, negative);
                default -> !parser.allowIntegralDecimals() ? Outcome.refused(Reason.DECIMAL, marker)
                        : zero ? integer(parser, BigInteger.ZERO, target, negative)
                        : shrinks ? Outcome.refused(Reason.DECIMAL, marker) : Outcome.range(negative);
            });
        }
        if (target == Target.BIG_DECIMAL) {
            return asRead(value, MOST_DIGITS).map(Outcome::of);
        }
        if (target == Target.DOUBLE) {
            return Optional.of(dbl(parser, value.abs().doubleValue(), negative));
        }
        if (target == Target.FLOAT) {
            return Optional.of(flt(parser, value.abs().floatValue(), negative));
        }
        if (!parser.allowIntegralDecimals()
                || value.signum() != 0 && value.stripTrailingZeros().scale() > 0) {
            return Optional.of(Outcome.refused(Reason.DECIMAL, marker));
        }
        if (value.signum() != 0 && value.precision() - value.scale() > MOST_DIGITS) {
            return target == Target.LONG ? Optional.of(Outcome.range(negative)) : Optional.empty();
        }
        return Optional.of(integer(parser, value.toBigIntegerExact(), target, negative));
    }

    private static Outcome integer(NumberParser parser, BigInteger value, Target target, boolean negative) {
        return switch (target) {
            case LONG -> value.bitLength() < Long.SIZE ? Outcome.of(value.longValue())
                    : Outcome.range(value.signum() < 0);
            case BIG_INTEGER -> Outcome.of(value);
            case BIG_DECIMAL -> Outcome.of(new BigDecimal(value));
            case DOUBLE -> dbl(parser, new BigDecimal(value).abs().doubleValue(), negative);
            case FLOAT -> flt(parser, new BigDecimal(value).abs().floatValue(), negative);
        };
    }

    /**
     * A {@code double} keeps the sign written on a zero, which the exact value has lost. A finite text that rounds to an
     * infinity is refused where the option is on, or where the grammar reads no {@code .inf}: a read that reads no
     * infinity answers none.
     */
    private static Outcome dbl(NumberParser parser, double magnitude, boolean negative) {
        return Double.isInfinite(magnitude) && overflowRefused(parser) ? Outcome.OVERFLOW
                : Outcome.of(negative ? -magnitude : magnitude);
    }

    private static Outcome flt(NumberParser parser, float magnitude, boolean negative) {
        return Float.isInfinite(magnitude) && overflowRefused(parser) ? Outcome.OVERFLOW
                : Outcome.of(negative ? -magnitude : magnitude);
    }

    private static boolean overflowRefused(NumberParser parser) {
        return parser.refuseOverflow() || !parser.grammar().infinity;
    }

    private static int firstOf(String text, String characters) {
        for (int i = 0; i < text.length(); i++) {
            if (characters.indexOf(text.charAt(i)) >= 0) {
                return i;
            }
        }
        return -1;
    }

    static void assertReads(NumberParser parser, String text) {
        for (Target target : Target.values()) {
            Optional<Outcome> expected = expected(parser, target, text);
            if (expected.isEmpty()) {
                continue;
            }
            String context = target + " \"" + text + "\" under " + TestGrammars.describe(parser.grammar())
                    + ", integral decimals " + parser.allowIntegralDecimals() + ", overflow refused "
                    + parser.refuseOverflow();
            for (Placements at : Placements.of(text)) {
                if (at.measuresIndex()) {
                    assertEquals(expected.get(), read(parser, target, at.sequence(), at.begin(), at.end()),
                            () -> context + " over a " + at.name());
                }
            }
        }
    }

    // ── Fuzzed, over every grammar ──────────────────────────────────────

    /** Texts near a number, and texts that are numbers with every kind of value, a long's edges among them. */
    static List<String> fuzzed(int count) {
        Random random = new Random(20261210L);
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            texts.add(NumberFragments.fuzz(random));
            texts.add(numeral(random));
        }
        return texts;
    }

    private static String numeral(Random random) {
        StringBuilder text = new StringBuilder();
        switch (random.nextInt(3)) {
            case 0 -> text.append('-');
            case 1 -> text.append('+');
            default -> {
            }
        }
        if (random.nextInt(6) == 0) {
            String[] prefixes = {"0x", "0o", "0b"};
            String[] alphabets = {"0123456789abcdefABCDEF", "01234567", "01"};
            int which = random.nextInt(3);
            text.append(prefixes[which]);
            appendDigits(text, random, alphabets[which], 1 + random.nextInt(which == 2 ? 70 : 24));
            return text.toString();
        }
        int integerDigits = random.nextInt(4) == 0 ? 0 : 1 + random.nextInt(random.nextBoolean() ? 21 : 400);
        if (integerDigits > 0) {
            text.append((char) ('1' + random.nextInt(9)));
            appendDigits(text, random, "0123456789", integerDigits - 1);
        }
        if (integerDigits == 0 || random.nextInt(3) == 0) {
            text.append('.');
            appendDigits(text, random, "0123456789", 1 + random.nextInt(25));
        }
        if (random.nextInt(3) == 0) {
            text.append(random.nextBoolean() ? 'e' : 'E').append(random.nextBoolean() ? "-" : "");
            text.append(1 + random.nextInt(random.nextInt(8) == 0 ? 400 : 30));
        }
        return text.toString();
    }

    private static void appendDigits(StringBuilder text, Random random, String alphabet, int count) {
        for (int i = 0; i < count; i++) {
            if (i > 0 && random.nextInt(12) == 0) {
                text.append('_');
            }
            text.append(alphabet.charAt(random.nextInt(alphabet.length())));
        }
    }

    @Test
    void everyReadAgreesWithTheFormsValueUnderEveryGrammar() {
        List<String> texts = fuzzed(2_000);
        for (NumberGrammar grammar : TestGrammars.all()) {
            NumberParser strict = NumberParser.builder(grammar).build();
            NumberParser integral = NumberParser.builder(grammar).allowIntegralDecimals(true).refuseOverflow(true)
                    .build();
            for (String text : texts) {
                assertReads(strict, text);
                assertReads(integral, text);
            }
        }
    }

    /** With every switch on, so that most of a long run of texts are numbers. */
    @Test
    void everyReadAgreesWithTheFormsValueOverManyNumbers() {
        for (String text : fuzzed(40_000)) {
            assertReads(ALL_ON, text);
            assertReads(INTEGRAL, text);
        }
    }

    // ── Against the JDK's own reads ─────────────────────────────────────

    @Test
    void aLongReadsAsLongParseLongReadsIt() {
        Random random = new Random(20261210L);
        for (int i = 0; i < 100_000; i++) {
            long value = switch (i % 3) {
                case 0 -> random.nextLong();
                case 1 -> random.nextInt();
                default -> random.nextLong() >> random.nextInt(64);
            };
            String text = Long.toString(value);
            assertEquals(Long.parseLong(text), JSON.parseLong(text), text);
            assertEquals(BigInteger.valueOf(value), JSON.parseBigInteger(text), text);
            assertEquals(new BigDecimal(text), JSON.parseBigDecimal(text), text);
        }
    }

    @Test
    void aDoubleReadsAsDoubleParseDoubleReadsIt() {
        Random random = new Random(20261210L);
        for (int i = 0; i < 100_000; i++) {
            double value = i % 2 == 0 ? Double.longBitsToDouble(random.nextLong()) : random.nextGaussian() * 1e6;
            if (!Double.isFinite(value)) {
                continue;
            }
            String text = Double.toString(value);
            assertEquals(Double.doubleToRawLongBits(value), Double.doubleToRawLongBits(JSON.parseDouble(text)), text);
            assertEquals(new BigDecimal(text), ALL_ON.parseBigDecimal(text), text);
        }
    }

    // ── The boundaries, by hand ─────────────────────────────────────────

    @Test
    void aLongReadRefusesWhatALongDoesNotHold() {
        assertEquals(Long.MAX_VALUE, ALL_ON.parseLong("9223372036854775807"));
        assertEquals(Long.MIN_VALUE, ALL_ON.parseLong("-9223372036854775808"));
        assertRange(ALL_ON, "9223372036854775808");
        assertRange(ALL_ON, "-9223372036854775809");
        assertRange(ALL_ON, "100000000000000000000000000000");
        assertEquals(Long.MAX_VALUE, ALL_ON.parseLong("+9_223_372_036_854_775_807"));
        assertEquals(0L, ALL_ON.parseLong("-0"));
    }

    @Test
    void aRadixAndSeparatorsReadToTheirValue() {
        assertEquals(255L, ALL_ON.parseLong("0xFF"));
        assertEquals(255L, ALL_ON.parseLong("0xf_f"));
        assertEquals(15L, ALL_ON.parseLong("0o17"));
        assertEquals(-5L, ALL_ON.parseLong("-0b101"));
        assertEquals(1_000_000L, ALL_ON.parseLong("1_000_000"));
        assertEquals(Long.MAX_VALUE, ALL_ON.parseLong("0x7fff_ffff_ffff_ffff"));
        assertEquals(Long.MIN_VALUE, ALL_ON.parseLong("-0x8000000000000000"));
        assertRange(ALL_ON, "0x8000000000000000");
        assertRange(ALL_ON, "-0x8000000000000001");
        assertRange(ALL_ON, "0xFFFFFFFFFFFFFFFFe");
        assertEquals(Long.MAX_VALUE, ALL_ON.parseLong("0b" + "1".repeat(63)));
        assertRange(ALL_ON, "0b1" + "0".repeat(63));
        assertEquals(Long.MAX_VALUE, ALL_ON.parseLong("0o777777777777777777777"));
        assertRange(ALL_ON, "0o1000000000000000000000");
        assertEquals(new BigInteger("ffffffffffffffffff", 16), ALL_ON.parseBigInteger("0xFFFF_FFFF_FFFF_FFFF_FF"));
        assertEquals(new BigDecimal("255"), ALL_ON.parseBigDecimal("0xFF"));
        assertEquals(1.8446744073709552E19, ALL_ON.parseDouble("0xFFFFFFFFFFFFFFFF"));
        assertEquals(255.0, ALL_ON.parseDouble("0xFF"));
        assertEquals(-0.0, ALL_ON.parseDouble("-0x0"));
        assertEquals(1000.5, ALL_ON.parseDouble("1_000.5"));
    }

    @Test
    void aDoubleReadAnswersTheNearest() {
        assertEquals(1e308, ALL_ON.parseDouble("1e308"));
        assertEquals(Double.POSITIVE_INFINITY, ALL_ON.parseDouble("1e309"));
        assertEquals(Double.NEGATIVE_INFINITY, ALL_ON.parseDouble("-1e309"));
        assertEquals(Double.MAX_VALUE, ALL_ON.parseDouble("1.7976931348623157e308"));
        assertEquals(Double.MAX_VALUE, ALL_ON.parseDouble("1.7976931348623158e308"));
        assertEquals(Double.POSITIVE_INFINITY, ALL_ON.parseDouble("1.7976931348623159e308"));
        assertEquals(Double.POSITIVE_INFINITY, ALL_ON.parseDouble("1" + "0".repeat(400)));
        assertEquals(Double.MIN_VALUE, ALL_ON.parseDouble("4.9e-324"));
        assertEquals(0.0, ALL_ON.parseDouble("2e-324"));
        assertEquals(-0.0, ALL_ON.parseDouble("-2e-324"));
        assertEquals(0.0, ALL_ON.parseDouble("1e-99999999999"));
        assertEquals(2.2250738585072014E-308, ALL_ON.parseDouble("2.2250738585072014e-308"));
        assertEquals(-0.0, ALL_ON.parseDouble("-0"));
        assertEquals(-0.0, ALL_ON.parseDouble("-0.0"));
        assertEquals(0.0, ALL_ON.parseDouble("0"));
        assertEquals(0.0, ALL_ON.parseDouble("0." + "0".repeat(399) + "1"));
        assertEquals(1e-300, ALL_ON.parseDouble("0." + "0".repeat(299) + "1"));
        assertEquals(Double.NaN, ALL_ON.parseDouble(".nan"));
        assertEquals(Double.POSITIVE_INFINITY, ALL_ON.parseDouble("+.inf"));
        assertEquals(Double.NEGATIVE_INFINITY, ALL_ON.parseDouble("-.infinity"));
    }

    @Test
    void aSpecialValueIsRefusedByATargetWithNone() {
        for (Target target : List.of(Target.LONG, Target.BIG_INTEGER, Target.BIG_DECIMAL)) {
            assertRefused(ALL_ON, target, ".nan", Reason.SPECIAL_VALUE, 0);
            assertRefused(ALL_ON, target, "-.inf", Reason.SPECIAL_VALUE, 0);
        }
        for (Target target : Target.values()) {
            assertRefused(JSON, target, ".nan", Reason.NAN, 0);
            assertRefused(JSON, target, "-.infinity", Reason.INFINITY, 0);
        }
    }

    /**
     * A special value the grammar does not read is refused for what it is by every typed read, at its first character,
     * its sign where it has one, and under {@code allowLeadingPoint} too, which reads {@code .5}; no case of the hub
     * reads one so to a typed read.
     */
    @Test
    void aSpecialValueTheGrammarLeavesOutIsRefusedForWhatItIsByEveryTypedRead() {
        NumberParser point = NumberParser.builder(NumberGrammar.builder().allowLeadingPoint(true).build()).build();
        NumberParser plus = NumberParser.builder(NumberGrammar.builder().allowPlusSign(true).build()).build();
        NumberParser overflow = NumberParser.builder(NumberGrammar.JSON).refuseOverflow(true)
                .max(BigDecimal.ONE).build();
        for (Target target : Target.values()) {
            assertRefused(point, target, ".inf", Reason.INFINITY, 0);
            assertRefused(point, target, "-.inf", Reason.INFINITY, 0);
            assertRefused(point, target, ".nan", Reason.NAN, 0);
            assertRefused(point, target, "-.infinity", Reason.INFINITY, 0);
            assertRefused(point, target, ".nanx", Reason.CHARACTER, 1);
            assertRefused(point, target, "-.nan", Reason.CHARACTER, 2);
            assertRefused(JSON, target, "-.infinity", Reason.INFINITY, 0);
            assertRefused(JSON, target, "+.infinity", Reason.CHARACTER, 0);
            assertRefused(plus, target, "+.infinity", Reason.INFINITY, 0);
            assertRefused(JSON, target, ".Inf", Reason.CHARACTER, 0);
            assertRefused(JSON, target, ".infinit", Reason.CHARACTER, 0);
            assertRefused(overflow, target, "-.inf", Reason.INFINITY, 0);
        }
        assertEquals(0.5, point.parseDouble(".5"));
    }

    /**
     * A special value read from a range is refused at the range's first character, counted from the start of the
     * caller's text, as every refusal of a range is.
     */
    @Test
    void aSpecialValueOfARangeIsRefusedAtTheRangesStart() {
        String text = "[[-.inf]";
        NumberSyntaxException e = assertThrows(NumberSyntaxException.class, () -> JSON.parseLong(text, 2, 7));
        assertEquals(Reason.INFINITY, e.reason());
        assertEquals(2, e.index());
        e = assertThrows(NumberSyntaxException.class, () -> JSON.parseDouble("x.nan", 1, 5));
        assertEquals(Reason.NAN, e.reason());
        assertEquals(1, e.index());
        e = assertThrows(NumberSyntaxException.class, () -> JSON.parseBinary32(new StringBuilder("12.inf"), 2, 6));
        assertEquals(Reason.INFINITY, e.reason());
        assertEquals(2, e.index());
        e = assertThrows(NumberSyntaxException.class, () -> NumberGrammar.JSON.parse(text, 2, 7));
        assertEquals(Reason.INFINITY, e.reason());
        assertEquals(2, e.index());
        assertEquals(~2, NumberGrammar.JSON.scan(text, 2, 8));
        assertEquals(~2, NumberGrammar.JSON.scan("[[.nan,", 2, 7));
        assertEquals(~2, NumberGrammar.JSON.scan("[[.infi", 2, 7), "refused for its character, at the same index");
        Long refused = NumberParser.builder(NumberGrammar.JSON).longRefusal(NumberRefusal.of(
                (t, b, end, reason, index) -> reason == Reason.INFINITY && b == 2 ? (long) index : -1L,
                (t, b, end, constraint, bound) -> -1L, (t, b, end, limit, bound, index) -> -1L)).build()
                .parseLong(text, 2, 7);
        assertEquals(2L, refused, "a refusal bound on the builder is given the index into the caller's text");
    }

    /** The length is judged first, and the two reasons before a constraint of the value. */
    @Test
    void aSpecialValuesReasonFollowsTheLengthAndPrecedesTheValuesConstraints() {
        NumberParser least = NumberParser.builder(NumberGrammar.builder().minLength(5).build()).build();
        NumberConstraintException e = assertThrows(NumberConstraintException.class, () -> least.parseDouble(".nan"));
        assertEquals(Constraint.MIN_LENGTH, e.constraint());
        assertEquals(~0, NumberGrammar.builder().maxLength(4).build().scan(".infinity", 0, 9), "a scan holds no length");
    }

    @Test
    void aDecimalIsNoIntegerUnlessAllowedAndIntegral() {
        for (Target target : List.of(Target.LONG, Target.BIG_INTEGER)) {
            assertRefused(ALL_ON, target, "1.0", Reason.DECIMAL, 1);
            assertRefused(ALL_ON, target, "1e3", Reason.DECIMAL, 1);
            assertRefused(ALL_ON, target, "-.5", Reason.DECIMAL, 1);
            assertRefused(INTEGRAL, target, "1.5", Reason.DECIMAL, 1);
            assertRefused(INTEGRAL, target, "1e-1", Reason.DECIMAL, 1);
            assertRefused(INTEGRAL, target, "1e-99999999999", Reason.DECIMAL, 1);
            assertRefused(INTEGRAL, target, "1.000_000_1e6", Reason.DECIMAL, 1);
        }
        assertEquals(1L, INTEGRAL.parseLong("1.0"));
        assertEquals(1000L, INTEGRAL.parseLong("1e3"));
        assertEquals(1L, INTEGRAL.parseLong("100e-2"));
        assertEquals(0L, INTEGRAL.parseLong("-0.0e-99999999999"));
        assertEquals(1_000_000_1L, INTEGRAL.parseLong("1.000_000_1e7"));
        assertEquals(Long.MIN_VALUE, INTEGRAL.parseLong("-9.223372036854775808e18"));
        assertRange(INTEGRAL, "9.223372036854775808e18");
        assertRange(INTEGRAL, "1e19");
        assertRange(INTEGRAL, "-1e19");
        assertRange(INTEGRAL, "1e99999999999");
        assertEquals(BigInteger.TEN.pow(40), INTEGRAL.parseBigInteger("1e40"));
        assertEquals(BigInteger.TEN.pow(40).negate(), INTEGRAL.parseBigInteger("-0.0001e44"));
    }

    @Test
    void aBigDecimalKeepsItsScaleButAZerosIsNeverBelowZero() {
        assertEquals(new BigDecimal("1.50"), ALL_ON.parseBigDecimal("1.50"));
        assertEquals(new BigDecimal("1E+3"), ALL_ON.parseBigDecimal("1e3"));
        assertEquals(new BigDecimal("0.5"), ALL_ON.parseBigDecimal(".5"));
        assertEquals(new BigDecimal("0.00"), ALL_ON.parseBigDecimal("0.00"));
        assertEquals(new BigDecimal("0.0"), ALL_ON.parseBigDecimal("-0.00e1"));
        assertEquals(new BigDecimal("0.0000"), ALL_ON.parseBigDecimal("0.0e-3"));
        for (String zero : List.of("0.00e2", "0.00e3", "0e3", "-0e9999999999", ".0_0e2147483649")) {
            assertEquals(BigDecimal.ZERO, ALL_ON.parseBigDecimal(zero), zero);
        }
        assertEquals(new BigDecimal("123456789012345678901234567890"),
                ALL_ON.parseBigDecimal("123_456_789_012_345_678_901_234_567_890"));
    }

    @Test
    void aTextNoNumberIsRefusedWhereTheGrammarRefusesIt() {
        assertRefused(JSON, Target.LONG, "", Reason.END, 0);
        assertRefused(JSON, Target.LONG, "-", Reason.END, 1);
        assertRefused(JSON, Target.DOUBLE, "1e+", Reason.END, 3);
        assertRefused(JSON, Target.LONG, "+1", Reason.CHARACTER, 0);
        assertRefused(JSON, Target.LONG, "01", Reason.CHARACTER, 1);
        assertRefused(JSON, Target.LONG, "1_000", Reason.CHARACTER, 1);
        assertRefused(ALL_ON, Target.LONG, "1__0", Reason.CHARACTER, 2);
        assertRefused(ALL_ON, Target.LONG, "1ex", Reason.CHARACTER, 2);
        assertRefused(ALL_ON, Target.LONG, "0x", Reason.END, 2);
        assertRefused(ALL_ON, Target.DOUBLE, ".infinit", Reason.END, 8);
        assertRefused(ALL_ON, Target.DOUBLE, "+.nan", Reason.CHARACTER, 2);
    }

    /** The refusal function receives the caller's sequence and range, and its index is into that sequence. */
    @Test
    void aRefusalIsAnsweredByTheCallersFunctionInTheCallersCoordinates() {
        String buffer = "[12, 1.5, 9223372036854775808]";
        Recorder<Long> recorder = new Recorder<>(LONG_SENTINEL);
        NumberParser recording = NumberParser.builder(TestGrammars.ALL_ON).longRefusal(recorder).build();
        assertEquals(12L, recording.parseLong(buffer, 1, 3));
        assertEquals(LONG_SENTINEL, recording.parseLong(buffer, 5, 8));
        assertEquals(Reason.DECIMAL, recorder.refusal);
        assertEquals(6, recorder.index);
        assertSame(buffer, recorder.text);
        assertEquals(5, recorder.begin);
        assertEquals(8, recorder.end);
        assertEquals(LONG_SENTINEL, recording.parseLong(buffer, 10, 29));
        assertEquals(Limit.RANGE, recorder.refusal);
        assertEquals(10, recorder.index);
        assertEquals(Long.MAX_VALUE, recorder.bound);
        NumberSyntaxException e = assertThrows(NumberSyntaxException.class,
                () -> ALL_ON.parseLong(buffer, 5, 8));
        assertEquals(Reason.DECIMAL, e.reason());
        assertEquals(6, e.index());
        assertEquals("a decimal, written so at index 6, where an integer is read", e.getMessage());
        assertThrows(IndexOutOfBoundsException.class, () -> recording.parseLong(buffer, 5, 40));
    }

    private static void assertRefused(NumberParser parser, Target target, String text, Reason reason, int index) {
        assertAnswers(parser, target, text, Outcome.refused(reason, index));
    }

    /** {@code text} is past a {@code long}'s range, on its sign's side, through both the raising and the bound read. */
    private static void assertRange(NumberParser parser, String text) {
        assertAnswers(parser, Target.LONG, text, Outcome.range(text.startsWith("-")));
    }

    private static void assertAnswers(NumberParser parser, Target target, String text, Outcome expected) {
        assertEquals(expected, readThrowing(parser, target, text), () -> target + " " + text);
        assertEquals(expected, read(parser, target, text, 0, text.length()), () -> target + " " + text);
    }
}
