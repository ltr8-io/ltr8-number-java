package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * A write's refusal is handed text and not the value: of a write of a {@code String}, the caller's own, the same
 * reference; of a write of a value, the text the write would have appended had it not refused, laid out by the
 * format's own options and not changed by its bounds; and of a value no text of the format spells, a {@code float}
 * format's limit, none. A length is handed no text, only the count of code points the text would have and the bound
 * in force. A broken bound is handed in its own type, and an index counts into the text handed.
 */
class WriteRefusalHandedTheTextTest {

    /** What a refusal was handed: the kind, the reason or constraint or limit, the figures, and the text or null. */
    record Handed(String kind, Enum<?> which, List<Object> figures, String text) {
    }

    private static Handed handed(String kind, String text, Enum<?> which, Object... figures) {
        return new Handed(kind, which, List.of(figures), text);
    }

    static final class Refused extends RuntimeException {
        Refused() {
            super(null, null, false, false);
        }
    }

    /** A refusal of every format that records what each of its methods is handed. */
    static final class Recording implements
            IntegerFormat.WriteRefusal, DecimalFormat.WriteRefusal, FloatFormat.WriteRefusal,
                    RationalFormat.WriteRefusal, ComplexFormat.WriteRefusal {

        final List<Handed> handed = new ArrayList<>();
        CharSequence text;
        Object format;

        private RuntimeException record(CharSequence text, Object format, String kind, Enum<?> which,
                Object... figures) {
            this.text = text;
            this.format = format;
            handed.add(new Handed(kind, which, List.of(figures), text == null ? null : text.toString()));
            return new Refused();
        }

        @Override
        public RuntimeException syntax(CharSequence text, IntegerFormat format, Reason reason, int index) {
            return record(text, format, "syntax", reason, (long) index);
        }

        @Override
        public RuntimeException length(IntegerFormat format, Constraint constraint, long count, long bound) {
            return record(null, format, "length", constraint, count, bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, IntegerFormat format, Constraint constraint,
                BigInteger bound) {
            return record(text, format, "bound", constraint, bound);
        }

        @Override
        public RuntimeException size(CharSequence text, IntegerFormat format, IntegerSize size) {
            return record(text, format, "size", Constraint.SIZE, size);
        }

        @Override
        public RuntimeException syntax(CharSequence text, DecimalFormat format, Reason reason, int index) {
            return record(text, format, "syntax", reason, (long) index);
        }

        @Override
        public RuntimeException length(DecimalFormat format, Constraint constraint, long count, long bound) {
            return record(null, format, "length", constraint, count, bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, DecimalFormat format, Constraint constraint,
                BigDecimal bound) {
            return record(text, format, "bound", constraint, bound);
        }

        @Override
        public RuntimeException limit(CharSequence text, DecimalFormat format, Limit limit, long bound, int index) {
            return record(text, format, "limit", limit, bound, (long) index);
        }

        @Override
        public RuntimeException syntax(CharSequence text, FloatFormat format, Reason reason, int index) {
            return record(text, format, "syntax", reason, (long) index);
        }

        @Override
        public RuntimeException length(FloatFormat format, Constraint constraint, long count, long bound) {
            return record(null, format, "length", constraint, count, bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, FloatFormat format, Constraint constraint, double bound) {
            return record(text, format, "bound", constraint, bound);
        }

        @Override
        public RuntimeException constraint(CharSequence text, FloatFormat format, Constraint constraint) {
            return record(text, format, "constraint", constraint);
        }

        @Override
        public RuntimeException unwritable(FloatFormat format, NumberTextException.Reason reason) {
            return record(null, format, "unwritable", reason);
        }

        @Override
        public RuntimeException syntax(CharSequence text, RationalFormat format, Reason reason, int index) {
            return record(text, format, "syntax", reason, (long) index);
        }

        @Override
        public RuntimeException length(RationalFormat format, Constraint constraint, long count, long bound) {
            return record(null, format, "length", constraint, count, bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, RationalFormat format, Constraint constraint, Rational bound) {
            return record(text, format, "bound", constraint, bound);
        }

        @Override
        public RuntimeException syntax(CharSequence text, ComplexFormat format, Reason reason, int index) {
            return record(text, format, "syntax", reason, (long) index);
        }

        @Override
        public RuntimeException length(ComplexFormat format, Constraint constraint, long count, long bound) {
            return record(null, format, "length", constraint, count, bound);
        }

        @Override
        public RuntimeException limit(CharSequence text, ComplexFormat format, Limit limit, long bound, int index) {
            return record(text, format, "limit", limit, bound, (long) index);
        }
    }

    /** What {@code refusal} was handed by {@code write} of {@code format}, which it refuses, the sink as it was. */
    static Handed handed(Recording refusal, Object format, StringBuilder sink, Executable write) {
        String before = sink.toString();
        refusal.handed.clear();
        refusal.format = null;
        assertThrows(Refused.class, write);
        assertEquals(before, sink.toString());
        assertEquals(1, refusal.handed.size(), refusal.handed::toString);
        assertSame(format, refusal.format, "the refusal is handed the format that refused");
        return refusal.handed.get(0);
    }

    private static BigInteger big(long value) {
        return BigInteger.valueOf(value);
    }

    @Test
    void anIntegerIsHandedTheDigitsItWouldHaveWritten() {
        Recording refusal = new Recording();
        IntegerFormat format = IntegerFormat.builder().min(0).max(255).writeRefusal(refusal).build();
        StringBuilder sink = new StringBuilder("kept");
        assertEquals(handed("bound", "300", Constraint.MAX, big(255)),
                handed(refusal, format, sink, () -> format.write(sink, (short) 300)));
        assertEquals(handed("bound", "-1", Constraint.MIN, big(0)),
                handed(refusal, format, sink, () -> format.write(sink, (byte) -1)));
        assertEquals(handed("bound", "300", Constraint.MAX, big(255)),
                handed(refusal, format, sink, () -> format.write(sink, 300L)));
        BigInteger wide = BigInteger.ONE.shiftLeft(70);
        assertEquals(handed("bound", wide.toString(), Constraint.MAX, big(255)),
                handed(refusal, format, sink, () -> format.write(sink, wide)));
        String given = "300";
        assertEquals(handed("bound", "300", Constraint.MAX, big(255)),
                handed(refusal, format, sink, () -> format.write(sink, given)));
        assertSame(given, refusal.text, "a write of a String hands the caller's own text");
        IntegerFormat steps = IntegerFormat.builder().multipleOf(5).writeRefusal(refusal).build();
        assertEquals(handed("bound", "7", Constraint.MULTIPLE_OF, big(5)),
                handed(refusal, steps, sink, () -> steps.write(sink, 7)), "the step is handed as the bound");

        IntegerFormat narrow = IntegerFormat.builder().maxLength(2).writeRefusal(refusal).build();
        assertEquals(handed("length", null, Constraint.MAX_LENGTH, 3L, 2L),
                handed(refusal, narrow, sink, () -> narrow.write(sink, 300)));
        assertEquals(handed("length", null, Constraint.MAX_LENGTH, 41L, 2L),
                handed(refusal, narrow, sink, () -> narrow.write(sink, BigInteger.TEN.pow(40))),
                "a value too long to spell is counted and not spelled");
        IntegerFormat digits = IntegerFormat.builder().maxIntegerDigits(2).writeRefusal(refusal).build();
        assertEquals(handed("syntax", "-300", Reason.CHARACTER, 3L),
                handed(refusal, digits, sink, () -> digits.write(sink, -300)), "an index into the text handed");
    }

    @Test
    void aFloatIsHandedTheFewestDigitsOfItsWidth() {
        Recording refusal = new Recording();
        StringBuilder sink = new StringBuilder();
        FloatFormat binary64 = FloatFormat.builder().max(0.05).writeRefusal(refusal).build();
        assertEquals(handed("bound", "0.10000000149011612", Constraint.MAX, 0.05),
                handed(refusal, binary64, sink, () -> binary64.write(sink, 0.1f)));
        assertEquals(handed("bound", "0.1", Constraint.MAX, 0.05),
                handed(refusal, binary64, sink, () -> binary64.write(sink, 0.1)));
        FloatFormat binary32 = FloatFormat.builder().width(FloatFormat.Width.BINARY32).max(new BigDecimal("0.1"))
                .writeRefusal(refusal).build();
        assertEquals(handed("bound", "0.5", Constraint.MAX, (double) 0.1f),
                handed(refusal, binary32, sink, () -> binary32.write(sink, 0.5f)),
                "a binary32 bound as the format judges by it");
        // A double no float holds has no text of a binary32 format, and is handed none.
        assertEquals(handed("unwritable", null, NumberTextException.Reason.WIDTH),
                handed(refusal, binary32, sink, () -> binary32.write(sink, 0.1)));
        FloatFormat refusing = FloatFormat.builder().width(FloatFormat.Width.BINARY32).refuseNegativeZero(true)
                .refuseSubnormal(true).writeRefusal(refusal).build();
        assertEquals(handed("constraint", "-0", Constraint.REFUSE_NEGATIVE_ZERO),
                handed(refusal, refusing, sink, () -> refusing.write(sink, -0.0f)));
        assertEquals(handed("constraint", "1e-40", Constraint.REFUSE_SUBNORMAL),
                handed(refusal, refusing, sink, () -> refusing.write(sink, 1e-40f)));
        FloatFormat plain = FloatFormat.builder().writeRefusal(refusal).build();
        assertEquals(handed("syntax", ".nan", Reason.NAN, 0L),
                handed(refusal, plain, sink, () -> plain.write(sink, Double.NaN)),
                "a special value the format does not admit is spelled as one it does");
        assertEquals(handed("syntax", "-.inf", Reason.INFINITY, 0L),
                handed(refusal, plain, sink, () -> plain.write(sink, Double.NEGATIVE_INFINITY)),
                "refused as a read of that text is, at the number's start, its sign");
        FloatFormat point = FloatFormat.builder().allowLeadingPoint(true).writeRefusal(refusal).build();
        assertEquals(handed("syntax", ".nan", Reason.NAN, 0L),
                handed(refusal, point, sink, () -> point.write(sink, Double.NaN)),
                "a leading point read does not move it");
        FloatFormat infinities = FloatFormat.builder().allowInfinity(true).writeRefusal(refusal).build();
        assertEquals(handed("syntax", ".nan", Reason.NAN, 0L),
                handed(refusal, infinities, sink, () -> infinities.write(sink, Double.NaN)),
                "each kind is judged apart");
        FloatFormat nans = FloatFormat.builder().allowNan(true).writeRefusal(refusal).build();
        assertEquals(handed("syntax", ".inf", Reason.INFINITY, 0L),
                handed(refusal, nans, sink, () -> nans.write(sink, Double.POSITIVE_INFINITY)));
        FloatFormat nan = FloatFormat.builder().allowNan(true).min(0).writeRefusal(refusal).build();
        assertEquals(handed("syntax", ".nan", Reason.NAN, 0L),
                handed(refusal, nan, sink, () -> nan.write(sink, Double.NaN)), "a NaN under a bound is compared with none");
        FloatFormat shortest = FloatFormat.builder().maxLength(3).writeRefusal(refusal).build();
        assertEquals(handed("length", null, Constraint.MAX_LENGTH, 6L, 3L),
                handed(refusal, shortest, sink, () -> shortest.write(sink, 1234.5)));
        assertEquals(handed("length", null, Constraint.MAX_LENGTH, 6L, 3L),
                handed(refusal, shortest, sink, () -> shortest.write(sink, "1234.5")));
        FloatFormat plainly = FloatFormat.builder().refuseExponent(true).max(1).writeRefusal(refusal).build();
        assertEquals(handed("bound", "100000000000000000000000", Constraint.MAX, 1.0),
                handed(refusal, plainly, sink, () -> plainly.write(sink, 1e23)), "laid out by the format's options");
    }

    @Test
    void aDecimalIsHandedTheTextItWouldHaveWritten() {
        Recording refusal = new Recording();
        StringBuilder sink = new StringBuilder();
        DecimalFormat format = DecimalFormat.builder().max(BigDecimal.ONE).writeRefusal(refusal).build();
        assertEquals(handed("bound", "1.50", Constraint.MAX, BigDecimal.ONE),
                handed(refusal, format, sink, () -> format.write(sink, new BigDecimal("1.50"))));
        assertEquals(handed("limit", "1e+7000", Limit.EXPONENT, (long) NumberParser.GREATEST_EXPONENT, -1L),
                handed(refusal, format, sink, () -> format.write(sink, new BigDecimal("1e7000"))));
        assertEquals(handed("limit", "1e7000", Limit.EXPONENT, (long) NumberParser.GREATEST_EXPONENT, -1L),
                handed(refusal, format, sink, () -> format.write(sink, "1e7000")), "a text's limit names no place");
        assertEquals(handed("limit", "1e-7000", Limit.EXPONENT, (long) NumberParser.LEAST_EXPONENT, -1L),
                handed(refusal, format, sink, () -> format.write(sink, new BigDecimal("1e-7000"))));
        assertEquals(-1, assertThrows(NumberLimitException.class,
                () -> DecimalFormat.STANDARD.write(sink, new BigDecimal("1e7000"))).index());
        DecimalFormat plain = DecimalFormat.builder().refuseExponent(true).max(BigDecimal.ONE).writeRefusal(refusal)
                .build();
        assertEquals(handed("bound", "1000", Constraint.MAX, BigDecimal.ONE),
                handed(refusal, plain, sink, () -> plain.write(sink, new BigDecimal("1e3"))),
                "laid out by the format's options");
        DecimalFormat shortest = DecimalFormat.builder().maxLength(3).writeRefusal(refusal).build();
        assertEquals(handed("length", null, Constraint.MAX_LENGTH, 4L, 3L),
                handed(refusal, shortest, sink, () -> shortest.write(sink, new BigDecimal("1.50"))));
        DecimalFormat digits = DecimalFormat.builder().maxFractionDigits(1).writeRefusal(refusal).build();
        assertEquals(handed("syntax", "1.50", Reason.CHARACTER, 3L),
                handed(refusal, digits, sink, () -> digits.write(sink, new BigDecimal("1.50"))));
    }

    @Test
    void aDecimalToAFloatFormatIsHandedTheTextOfTheValueThatHoldsItOrNone() {
        Recording refusal = new Recording();
        StringBuilder sink = new StringBuilder();
        FloatFormat binary64 = FloatFormat.builder().max(1).writeRefusal(refusal).build();
        assertEquals(handed("bound", "1.5", Constraint.MAX, 1.0),
                handed(refusal, binary64, sink, () -> binary64.write(sink, new BigDecimal("1.50"))));
        assertEquals(handed("unwritable", null, NumberTextException.Reason.WIDTH),
                handed(refusal, binary64, sink, () -> binary64.write(sink, new BigDecimal("0.1"))));
        FloatFormat binary32 = FloatFormat.builder().width(FloatFormat.Width.BINARY32).writeRefusal(refusal).build();
        assertEquals(handed("unwritable", null, NumberTextException.Reason.WIDTH),
                handed(refusal, binary32, sink, () -> binary32.write(sink, new BigDecimal(0.1))));
        FloatFormat shortest = FloatFormat.builder().maxLength(3).writeRefusal(refusal).build();
        assertEquals(handed("length", null, Constraint.MAX_LENGTH, 6L, 3L),
                handed(refusal, shortest, sink, () -> shortest.write(sink, new BigDecimal("1234.50"))));
    }

    @Test
    void aFractionIsHandedItsPartsAsTheyWouldBeWritten() {
        Recording refusal = new Recording();
        StringBuilder sink = new StringBuilder();
        Rational one = new Rational(BigInteger.ONE, BigInteger.ONE);
        RationalFormat format = RationalFormat.builder().max(one).writeRefusal(refusal).build();
        assertEquals(handed("bound", "3/2", Constraint.MAX, one),
                handed(refusal, format, sink, () -> format.write(sink, new Rational(big(3), big(2)))));
        assertEquals(handed("bound", "3/2", Constraint.MAX, one),
                handed(refusal, format, sink, () -> format.write(sink, big(3), big(2))));
        assertEquals(handed("bound", "6/4", Constraint.MAX, one),
                handed(refusal, format, sink, () -> format.write(sink, 6L, 4L)), "as written, not reduced");
        BigInteger wide = BigInteger.ONE.shiftLeft(70);
        assertEquals(handed("bound", wide + "/2", Constraint.MAX, one),
                handed(refusal, format, sink, () -> format.write(sink, wide, big(2))));
        // A denominator no fraction has is spelled as the write would write it, and refused where a read stops.
        assertEquals(handed("syntax", "3/0", Reason.CHARACTER, 2L),
                handed(refusal, format, sink, () -> format.write(sink, 3L, 0L)));
        assertEquals(handed("syntax", "1/-2", Reason.CHARACTER, 2L),
                handed(refusal, format, sink, () -> format.write(sink, 1L, -2L)));
        assertEquals(handed("syntax", wide + "/0", Reason.CHARACTER, 23L),
                handed(refusal, format, sink, () -> format.write(sink, wide, BigInteger.ZERO)));
        RationalFormat shortest = RationalFormat.builder().maxLength(2).writeRefusal(refusal).build();
        assertEquals(handed("length", null, Constraint.MAX_LENGTH, 3L, 2L),
                handed(refusal, shortest, sink, () -> shortest.write(sink, 3L, 2L)));
        String given = "3/2";
        assertEquals(handed("bound", "3/2", Constraint.MAX, one),
                handed(refusal, format, sink, () -> format.write(sink, given)));
        assertSame(given, refusal.text);
    }

    @Test
    void aComplexNumberIsHandedTheTextItWouldHaveWritten() {
        Recording refusal = new Recording();
        StringBuilder sink = new StringBuilder();
        ComplexFormat shortest = ComplexFormat.builder().maxLength(4).writeRefusal(refusal).build();
        assertEquals(handed("length", null, Constraint.MAX_LENGTH, 5L, 4L),
                handed(refusal, shortest, sink, () -> shortest.write(sink, 12L, -5L)));
        assertEquals(handed("length", null, Constraint.MAX_LENGTH, 5L, 4L), handed(refusal, shortest, sink,
                () -> shortest.write(sink, new Complex(new BigDecimal("12"), new BigDecimal("-5")))));
        ComplexFormat integers = ComplexFormat.builder().component(ComplexFormat.Component.INTEGER)
                .writeRefusal(refusal).build();
        assertEquals(handed("syntax", "0.5+1i", Reason.DECIMAL, 1L),
                handed(refusal, integers, sink, () -> integers.write(sink, new BigDecimal("0.5"), BigDecimal.ONE)));
        ComplexFormat wide = ComplexFormat.builder().writeRefusal(refusal).build();
        assertEquals(handed("limit", "1e+7000+1i", Limit.EXPONENT, (long) NumberParser.GREATEST_EXPONENT, -1L),
                handed(refusal, wide, sink, () -> wide.write(sink, new BigDecimal("1e7000"), BigDecimal.ONE)));
        assertEquals(handed("limit", "1e7000+1i", Limit.EXPONENT, (long) NumberParser.GREATEST_EXPONENT, -1L),
                handed(refusal, wide, sink, () -> wide.write(sink, "1e7000+1i")), "a text's limit names no place");
        assertEquals(-1, assertThrows(NumberLimitException.class,
                () -> ComplexFormat.STANDARD.write(sink, new BigDecimal("1e7000"), BigDecimal.ONE)).index());
        String given = "12-5i";
        assertEquals(handed("length", null, Constraint.MAX_LENGTH, 5L, 4L),
                handed(refusal, shortest, sink, () -> shortest.write(sink, given)));
        // A real alone, read from 12, is written with its zero, 12+0i, so its length is that text's; a text of a real
        // alone written as given is judged by its own length, and one refused as syntax is handed as it was given.
        Complex alone = ComplexFormat.STANDARD.readComplex("12");
        assertEquals(handed("length", null, Constraint.MAX_LENGTH, 5L, 4L),
                handed(refusal, shortest, sink, () -> shortest.write(sink, alone)));
        assertEquals(handed("length", null, Constraint.MAX_LENGTH, 5L, 4L),
                handed(refusal, shortest, sink, () -> shortest.write(sink, "12345")));
        assertEquals(handed("syntax", "1.5", Reason.DECIMAL, 1L),
                handed(refusal, integers, sink, () -> integers.write(sink, "1.5")));
        assertEquals(handed("syntax", "1.5+0i", Reason.DECIMAL, 1L),
                handed(refusal, integers, sink, () -> integers.write(sink, new BigDecimal("1.5"), BigDecimal.ZERO)));
        assertEquals(handed("limit", "1e+7000+0i", Limit.EXPONENT, (long) NumberParser.GREATEST_EXPONENT, -1L),
                handed(refusal, wide, sink, () -> wide.write(sink, new Complex(new BigDecimal("1e7000"), BigDecimal.ZERO))),
                "a real alone's zero is spelled beside it");
    }

    /** The methods of an interface, each its name and its parameters' simple names, sorted. */
    private static List<String> methods(Class<?> type) {
        List<String> methods = new ArrayList<>();
        for (Method method : type.getDeclaredMethods()) {
            if (Modifier.isStatic(method.getModifiers())) {
                continue;
            }
            StringBuilder each = new StringBuilder(method.getName()).append('(');
            for (Class<?> parameter : method.getParameterTypes()) {
                each.append(each.charAt(each.length() - 1) == '(' ? "" : ", ").append(parameter.getSimpleName());
            }
            methods.add(each.append(')').toString());
        }
        methods.sort(null);
        return methods;
    }

    /**
     * Each format's two refusals, and each method each keeps: one of each kind its reads or its writes reach, a read's
     * handed the text and its range, a write's the text but for a length, each the format of its own type, and a
     * broken bound in its own type.
     */
    @Test
    void eachFormatsRefusalsHaveAMethodForEachKindItsReadsAndWritesReach() {
        String text = "CharSequence, int, int, ";
        Map<Class<?>, List<String>> expected = Map.of(
                IntegerFormat.ReadRefusal.class, List.of(
                        "bound(" + text + "IntegerFormat, Constraint, BigInteger)",
                        "length(" + text + "IntegerFormat, Constraint, long, long)",
                        "limit(" + text + "IntegerFormat, Limit, long, int)",
                        "size(" + text + "IntegerFormat, IntegerSize)",
                        "syntax(" + text + "IntegerFormat, Reason, int)"),
                IntegerFormat.WriteRefusal.class, List.of(
                        "bound(CharSequence, IntegerFormat, Constraint, BigInteger)",
                        "length(IntegerFormat, Constraint, long, long)",
                        "size(CharSequence, IntegerFormat, IntegerSize)",
                        "syntax(CharSequence, IntegerFormat, Reason, int)"),
                DecimalFormat.ReadRefusal.class, List.of(
                        "bound(" + text + "DecimalFormat, Constraint, BigDecimal)",
                        "length(" + text + "DecimalFormat, Constraint, long, long)",
                        "limit(" + text + "DecimalFormat, Limit, long, int)",
                        "syntax(" + text + "DecimalFormat, Reason, int)"),
                DecimalFormat.WriteRefusal.class, List.of(
                        "bound(CharSequence, DecimalFormat, Constraint, BigDecimal)",
                        "length(DecimalFormat, Constraint, long, long)",
                        "limit(CharSequence, DecimalFormat, Limit, long, int)",
                        "syntax(CharSequence, DecimalFormat, Reason, int)"),
                FloatFormat.ReadRefusal.class, List.of(
                        "bound(" + text + "FloatFormat, Constraint, double)",
                        "constraint(" + text + "FloatFormat, Constraint)",
                        "length(" + text + "FloatFormat, Constraint, long, long)",
                        "limit(" + text + "FloatFormat, Limit, long, int)",
                        "syntax(" + text + "FloatFormat, Reason, int)"),
                FloatFormat.WriteRefusal.class, List.of(
                        "bound(CharSequence, FloatFormat, Constraint, double)",
                        "constraint(CharSequence, FloatFormat, Constraint)",
                        "length(FloatFormat, Constraint, long, long)",
                        "syntax(CharSequence, FloatFormat, Reason, int)",
                        "unwritable(FloatFormat, Reason)"),
                RationalFormat.ReadRefusal.class, List.of(
                        "bound(" + text + "RationalFormat, Constraint, Rational)",
                        "length(" + text + "RationalFormat, Constraint, long, long)",
                        "syntax(" + text + "RationalFormat, Reason, int)"),
                RationalFormat.WriteRefusal.class, List.of(
                        "bound(CharSequence, RationalFormat, Constraint, Rational)",
                        "length(RationalFormat, Constraint, long, long)",
                        "syntax(CharSequence, RationalFormat, Reason, int)"),
                ComplexFormat.ReadRefusal.class, List.of(
                        "length(" + text + "ComplexFormat, Constraint, long, long)",
                        "limit(" + text + "ComplexFormat, Limit, long, int)",
                        "syntax(" + text + "ComplexFormat, Reason, int)"),
                ComplexFormat.WriteRefusal.class, List.of(
                        "length(ComplexFormat, Constraint, long, long)",
                        "limit(CharSequence, ComplexFormat, Limit, long, int)",
                        "syntax(CharSequence, ComplexFormat, Reason, int)"));
        expected.forEach((type, methods) -> assertEquals(methods, methods(type), type::getName));
    }

    /**
     * Each bound and the step of every format that has them, set alone, each of a figure of its own: every write that
     * refuses 3, or 1/1, for breaking it hands that constraint and that figure, in the format's type, and no other
     * option's.
     */
    @Test
    void everyWriteOfEveryFormatIsHandedTheFigureOfTheConstraintItBroke() {
        Recording refusal = new Recording();
        StringBuilder sink = new StringBuilder("kept");
        Constraint[] five = {Constraint.MIN, Constraint.EXCLUSIVE_MIN, Constraint.MAX, Constraint.EXCLUSIVE_MAX,
                Constraint.MULTIPLE_OF};
        long[] integers = {10, 11, -10, -11, 7};
        String[] decimals = {"10.5", "11.5", "-10.5", "-11.5", "0.7"};
        String[] floats = {"10.1", "11.1", "-10.1", "-11.1"};
        Rational[] rationals = {RationalComplexFormatTest.r(10, 3), RationalComplexFormatTest.r(11, 3),
                RationalComplexFormatTest.r(-10, 3), RationalComplexFormatTest.r(-11, 3),
                RationalComplexFormatTest.r(7, 2)};
        int held = 0;
        for (int i = 0; i < five.length; i++) {
            Constraint constraint = five[i];
            BigInteger integer = BigInteger.valueOf(integers[i]);
            IntegerFormat.Builder ib = IntegerFormat.builder().writeRefusal(refusal);
            IntegerFormat ints = (switch (constraint) {
                case MIN -> ib.min(integer);
                case EXCLUSIVE_MIN -> ib.exclusiveMin(integer);
                case MAX -> ib.max(integer);
                case EXCLUSIVE_MAX -> ib.exclusiveMax(integer);
                default -> ib.multipleOf(integer);
            }).build();
            for (Executable write : List.<Executable>of(() -> ints.write(sink, (byte) 3),
                    () -> ints.write(sink, (short) 3), () -> ints.write(sink, 3), () -> ints.write(sink, 3L),
                    () -> ints.write(sink, BigInteger.valueOf(3)), () -> ints.write(sink, "3"))) {
                assertEquals(handed("bound", "3", constraint, integer), handed(refusal, ints, sink, write),
                        constraint::name);
                held++;
            }
            BigDecimal decimal = new BigDecimal(decimals[i]);
            DecimalFormat.Builder db = DecimalFormat.builder().writeRefusal(refusal);
            DecimalFormat decs = (switch (constraint) {
                case MIN -> db.min(decimal);
                case EXCLUSIVE_MIN -> db.exclusiveMin(decimal);
                case MAX -> db.max(decimal);
                case EXCLUSIVE_MAX -> db.exclusiveMax(decimal);
                default -> db.multipleOf(decimal);
            }).build();
            for (Executable write : List.<Executable>of(() -> decs.write(sink, BigDecimal.valueOf(3)),
                    () -> decs.write(sink, "3"))) {
                assertEquals(handed("bound", "3", constraint, decimal), handed(refusal, decs, sink, write),
                        constraint::name);
                held++;
            }
            if (i < floats.length) {
                for (FloatFormat.Width width : FloatFormat.Width.values()) {
                    BigDecimal given = new BigDecimal(floats[i]);
                    double rounded = width == FloatFormat.Width.BINARY32 ? given.floatValue() : given.doubleValue();
                    FloatFormat.Builder fb = FloatFormat.builder().width(width).writeRefusal(refusal);
                    FloatFormat flts = (switch (constraint) {
                        case MIN -> fb.min(given);
                        case EXCLUSIVE_MIN -> fb.exclusiveMin(given);
                        case MAX -> fb.max(given);
                        default -> fb.exclusiveMax(given);
                    }).build();
                    for (Executable write : List.<Executable>of(() -> flts.write(sink, 3.0),
                            () -> flts.write(sink, 3.0f), () -> flts.write(sink, BigDecimal.valueOf(3)),
                            () -> flts.write(sink, "3"))) {
                        Handed handed = handed(refusal, flts, sink, write);
                        assertEquals(List.of("bound", constraint, List.of(rounded)),
                                List.of(handed.kind(), handed.which(), handed.figures()),
                                () -> width + " " + constraint);
                        held++;
                    }
                }
            }
            Rational rational = rationals[i];
            RationalFormat.Builder rb = RationalFormat.builder().writeRefusal(refusal);
            RationalFormat rats = (switch (constraint) {
                case MIN -> rb.min(rational);
                case EXCLUSIVE_MIN -> rb.exclusiveMin(rational);
                case MAX -> rb.max(rational);
                case EXCLUSIVE_MAX -> rb.exclusiveMax(rational);
                default -> rb.multipleOf(rational);
            }).build();
            for (Executable write : List.<Executable>of(() -> rats.write(sink, RationalComplexFormatTest.r(1, 1)),
                    () -> rats.write(sink, BigInteger.ONE, BigInteger.ONE), () -> rats.write(sink, 1L, 1L),
                    () -> rats.write(sink, "1/1"))) {
                Handed handed = handed(refusal, rats, sink, write);
                assertEquals(handed("bound", "1/1", constraint, rational), handed, constraint::name);
                Rational figure = (Rational) handed.figures().get(0);
                assertEquals(List.of(rational.numerator(), rational.denominator()),
                        List.of(figure.numerator(), figure.denominator()), constraint::name);
                held++;
            }
        }
        assertEquals(5 * 6 + 5 * 2 + 4 * 2 * 4 + 5 * 4, held);
    }
}
