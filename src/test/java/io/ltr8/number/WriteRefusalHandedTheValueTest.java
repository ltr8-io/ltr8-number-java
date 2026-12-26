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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * A write's refusal is handed what the write was asked to write, beside the kind and its figure: a {@code long} for
 * an integer of a primitive type, widened, a {@code double} for a {@code double} or a {@code float}, widened, the
 * {@code BigInteger} or {@code BigDecimal} itself, the two parts of a write by parts, or those a {@link Rational} or a
 * {@link Complex} holds, and the text of a {@code String}. A refusal that overrides none of these methods is answered
 * by its three methods without the value.
 */
class WriteRefusalHandedTheValueTest {

    /** What a refusal was handed: the shape of the value, the value or its parts, the kind and its figure. */
    private record Handed(String shape, List<Object> values, Enum<?> kind, long figure) {
    }

    private static final class Refused extends RuntimeException {
        Refused() {
            super(null, null, false, false);
        }
    }

    /** A refusal that records what each of its methods is handed. */
    private static final class Recording implements WriteRefusal {

        final List<Handed> handed = new ArrayList<>();

        private RuntimeException record(String shape, Enum<?> kind, long figure, Object... values) {
            handed.add(new Handed(shape, List.of(values), kind, figure));
            return new Refused();
        }

        @Override
        public RuntimeException syntax(Reason reason, int index) {
            return record("none", reason, index);
        }

        @Override
        public RuntimeException constraint(Constraint constraint, int bound) {
            return record("none", constraint, bound);
        }

        @Override
        public RuntimeException limit(Limit limit, long bound) {
            return record("none", limit, bound);
        }

        @Override
        public RuntimeException syntax(long value, Reason reason, int index) {
            return record("long", reason, index, value);
        }

        @Override
        public RuntimeException syntax(double value, Reason reason, int index) {
            return record("double", reason, index, value);
        }

        @Override
        public RuntimeException syntax(Number value, Reason reason, int index) {
            return record("Number", reason, index, value);
        }

        @Override
        public RuntimeException syntax(long first, long second, Reason reason, int index) {
            return record("long, long", reason, index, first, second);
        }

        @Override
        public RuntimeException syntax(Number first, Number second, Reason reason, int index) {
            return record("Number, Number", reason, index, first, second);
        }

        @Override
        public RuntimeException syntax(CharSequence text, Reason reason, int index) {
            return record("text", reason, index, text);
        }

        @Override
        public RuntimeException constraint(long value, Constraint constraint, int bound) {
            return record("long", constraint, bound, value);
        }

        @Override
        public RuntimeException constraint(double value, Constraint constraint, int bound) {
            return record("double", constraint, bound, value);
        }

        @Override
        public RuntimeException constraint(Number value, Constraint constraint, int bound) {
            return record("Number", constraint, bound, value);
        }

        @Override
        public RuntimeException constraint(long first, long second, Constraint constraint, int bound) {
            return record("long, long", constraint, bound, first, second);
        }

        @Override
        public RuntimeException constraint(Number first, Number second, Constraint constraint, int bound) {
            return record("Number, Number", constraint, bound, first, second);
        }

        @Override
        public RuntimeException constraint(CharSequence text, Constraint constraint, int bound) {
            return record("text", constraint, bound, text);
        }

        @Override
        public RuntimeException limit(double value, Limit limit, long bound) {
            return record("double", limit, bound, value);
        }

        @Override
        public RuntimeException limit(Number value, Limit limit, long bound) {
            return record("Number", limit, bound, value);
        }

        @Override
        public RuntimeException limit(Number first, Number second, Limit limit, long bound) {
            return record("Number, Number", limit, bound, first, second);
        }

        @Override
        public RuntimeException limit(CharSequence text, Limit limit, long bound) {
            return record("text", limit, bound, text);
        }
    }

    /** What {@code refusal} was handed by {@code write}, which it refuses, the sink left as it was. */
    private static Handed handed(Recording refusal, StringBuilder sink, Executable write) {
        String before = sink.toString();
        refusal.handed.clear();
        assertThrows(Refused.class, write);
        assertEquals(before, sink.toString());
        assertEquals(1, refusal.handed.size(), refusal.handed::toString);
        return refusal.handed.get(0);
    }

    private static void assertHanded(String shape, List<Object> values, Enum<?> kind, long figure, Handed handed) {
        assertEquals(new Handed(shape, values, kind, figure), handed);
    }

    @Test
    void anIntegerOfAPrimitiveTypeIsHandedAsALongAndAnObjectAsItWasGiven() {
        Recording refusal = new Recording();
        IntegerFormat format = IntegerFormat.builder().min(0).max(255).writeRefusal(refusal).build();
        StringBuilder sink = new StringBuilder("kept");
        assertHanded("long", List.of(300L), Constraint.MAX, -1, handed(refusal, sink,
                () -> format.write(sink, (short) 300)));
        assertHanded("long", List.of(-1L), Constraint.MIN, -1, handed(refusal, sink,
                () -> format.write(sink, (byte) -1)));
        assertHanded("long", List.of(300L), Constraint.MAX, -1, handed(refusal, sink, () -> format.write(sink, 300)));
        assertHanded("long", List.of(300L), Constraint.MAX, -1, handed(refusal, sink, () -> format.write(sink, 300L)));
        BigInteger small = BigInteger.valueOf(300);
        BigInteger wide = BigInteger.ONE.shiftLeft(70);
        for (BigInteger value : List.of(small, wide)) {
            Handed handed = handed(refusal, sink, () -> format.write(sink, value));
            assertHanded("Number", List.of(value), Constraint.MAX, -1, handed);
            assertSame(value, handed.values().get(0));
        }
        assertHanded("text", List.of("300"), Constraint.MAX, -1, handed(refusal, sink,
                () -> format.write(sink, "300")));

        IntegerFormat narrow = IntegerFormat.builder().maxLength(2).maxIntegerDigits(2).writeRefusal(refusal).build();
        assertHanded("long", List.of(300L), Constraint.MAX_LENGTH, 2, handed(refusal, sink,
                () -> narrow.write(sink, 300)));
        BigInteger huge = BigInteger.TEN.pow(40);
        Handed handed = handed(refusal, sink, () -> narrow.write(sink, huge));
        assertHanded("Number", List.of(huge), Constraint.MAX_LENGTH, 2, handed);
        assertSame(huge, handed.values().get(0));
        IntegerFormat digits = IntegerFormat.builder().maxIntegerDigits(2).writeRefusal(refusal).build();
        assertHanded("long", List.of(-300L), Reason.CHARACTER, 3, handed(refusal, sink,
                () -> digits.write(sink, -300)));
    }

    @Test
    void aFloatIsHandedTheDoubleItWidensToAndADoubleItself() {
        Recording refusal = new Recording();
        StringBuilder sink = new StringBuilder();
        FloatFormat binary64 = FloatFormat.builder().max(0.05).writeRefusal(refusal).build();
        assertHanded("double", List.of((double) 0.1f), Constraint.MAX, -1, handed(refusal, sink,
                () -> binary64.write(sink, 0.1f)));
        assertHanded("double", List.of(0.1), Constraint.MAX, -1, handed(refusal, sink,
                () -> binary64.write(sink, 0.1)));
        FloatFormat binary32 = FloatFormat.builder().width(FloatFormat.Width.BINARY32).writeRefusal(refusal).build();
        // A double no float holds is handed as it was given, and not as the float nearest it.
        assertHanded("double", List.of(0.1), Limit.WIDTH, 32, handed(refusal, sink,
                () -> binary32.write(sink, 0.1)));
        FloatFormat negativeZero = FloatFormat.builder().width(FloatFormat.Width.BINARY32).refuseNegativeZero(true)
                .writeRefusal(refusal).build();
        assertHanded("double", List.of(-0.0), Constraint.REFUSE_NEGATIVE_ZERO, -1, handed(refusal, sink,
                () -> negativeZero.write(sink, -0.0f)));
        FloatFormat plain = FloatFormat.builder().writeRefusal(refusal).build();
        assertHanded("double", List.of(Double.NaN), Reason.CHARACTER, 0, handed(refusal, sink,
                () -> plain.write(sink, Double.NaN)));
        FloatFormat shortest = FloatFormat.builder().maxLength(3).writeRefusal(refusal).build();
        assertHanded("double", List.of(1234.5), Constraint.MAX_LENGTH, 3, handed(refusal, sink,
                () -> shortest.write(sink, 1234.5)));
        assertHanded("text", List.of("1234.5"), Constraint.MAX_LENGTH, 3, handed(refusal, sink,
                () -> shortest.write(sink, "1234.5")));
    }

    @Test
    void aDecimalIsHandedAsItWasGiven() {
        Recording refusal = new Recording();
        StringBuilder sink = new StringBuilder();
        DecimalFormat format = DecimalFormat.builder().max(BigDecimal.ONE).writeRefusal(refusal).build();
        BigDecimal above = new BigDecimal("1.50");
        Handed handed = handed(refusal, sink, () -> format.write(sink, above));
        assertHanded("Number", List.of(above), Constraint.MAX, -1, handed);
        assertSame(above, handed.values().get(0));
        BigDecimal past = new BigDecimal("1e7000");
        handed = handed(refusal, sink, () -> format.write(sink, past));
        assertHanded("Number", List.of(past), Limit.EXPONENT, NumberParser.GREATEST_EXPONENT, handed);
        DecimalFormat shortest = DecimalFormat.builder().maxLength(3).writeRefusal(refusal).build();
        assertHanded("Number", List.of(above), Constraint.MAX_LENGTH, 3, handed(refusal, sink,
                () -> shortest.write(sink, above)));
    }

    @Test
    void aFractionIsHandedItsTwoPartsAsTheyWereGiven() {
        Recording refusal = new Recording();
        StringBuilder sink = new StringBuilder();
        RationalFormat format = RationalFormat.builder().max(new Rational(BigInteger.ONE, BigInteger.ONE))
                .writeRefusal(refusal).build();
        Rational above = new Rational(BigInteger.valueOf(3), BigInteger.valueOf(2));
        Handed handed = handed(refusal, sink, () -> format.write(sink, above));
        assertHanded("Number, Number", List.of(above.numerator(), above.denominator()), Constraint.MAX, -1, handed);
        assertSame(above.numerator(), handed.values().get(0));
        assertSame(above.denominator(), handed.values().get(1));
        BigInteger three = BigInteger.valueOf(3);
        BigInteger two = BigInteger.valueOf(2);
        // Parts a long holds are judged as longs, and handed as the BigIntegers given.
        handed = handed(refusal, sink, () -> format.write(sink, three, two));
        assertSame(three, handed.values().get(0));
        assertSame(two, handed.values().get(1));
        BigInteger wide = BigInteger.ONE.shiftLeft(70);
        handed = handed(refusal, sink, () -> format.write(sink, wide, two));
        assertHanded("Number, Number", List.of(wide, two), Constraint.MAX, -1, handed);
        assertHanded("long, long", List.of(3L, 2L), Constraint.MAX, -1, handed(refusal, sink,
                () -> format.write(sink, 3L, 2L)));
        assertHanded("long, long", List.of(3L, 0L), Reason.CHARACTER, 2, handed(refusal, sink,
                () -> format.write(sink, 3L, 0L)));
        assertHanded("Number, Number", List.of(wide, BigInteger.ZERO), Reason.CHARACTER, 23, handed(refusal, sink,
                () -> format.write(sink, wide, BigInteger.ZERO)));
        RationalFormat shortest = RationalFormat.builder().maxLength(2).writeRefusal(refusal).build();
        assertHanded("long, long", List.of(3L, 2L), Constraint.MAX_LENGTH, 2, handed(refusal, sink,
                () -> shortest.write(sink, 3L, 2L)));
        assertHanded("Number, Number", List.of(three, two), Constraint.MAX_LENGTH, 2, handed(refusal, sink,
                () -> shortest.write(sink, three, two)));
        assertHanded("text", List.of("3/2"), Constraint.MAX, -1, handed(refusal, sink,
                () -> format.write(sink, "3/2")));
    }

    @Test
    void aComplexNumberIsHandedItsTwoPartsAsTheyWereGiven() {
        Recording refusal = new Recording();
        StringBuilder sink = new StringBuilder();
        ComplexFormat shortest = ComplexFormat.builder().maxLength(4).writeRefusal(refusal).build();
        assertHanded("long, long", List.of(12L, -5L), Constraint.MAX_LENGTH, 4, handed(refusal, sink,
                () -> shortest.write(sink, 12L, -5L)));
        Complex value = new Complex(new BigDecimal("12"), new BigDecimal("-5"));
        Handed handed = handed(refusal, sink, () -> shortest.write(sink, value));
        assertHanded("Number, Number", List.of(value.real(), value.imaginary()), Constraint.MAX_LENGTH, 4, handed);
        assertSame(value.real(), handed.values().get(0));
        assertSame(value.imaginary(), handed.values().get(1));
        // A part the component refuses is judged by a read of the text, whose refusal is handed the parts too.
        ComplexFormat integers = ComplexFormat.builder().component(ComplexFormat.Component.INTEGER)
                .writeRefusal(refusal).build();
        BigDecimal half = new BigDecimal("0.5");
        handed = handed(refusal, sink, () -> integers.write(sink, half, BigDecimal.ONE));
        assertEquals("Number, Number", handed.shape());
        assertSame(half, handed.values().get(0));
        assertSame(BigDecimal.ONE, handed.values().get(1));
        assertEquals(Reason.DECIMAL, handed.kind());
        assertHanded("text", List.of("12-5i"), Constraint.MAX_LENGTH, 4, handed(refusal, sink,
                () -> shortest.write(sink, "12-5i")));
    }

    /**
     * The methods of {@link WriteRefusal}: the three without the value, and one for each kind and each shape of value
     * that can reach it, the value first. No limit refuses an integer of a primitive type or two {@code long} parts.
     */
    @Test
    void theMethodsAreTheThreeKindsByEachShapeThatReachesThem() {
        List<String> methods = new ArrayList<>();
        for (java.lang.reflect.Method method : WriteRefusal.class.getDeclaredMethods()) {
            if (java.lang.reflect.Modifier.isStatic(method.getModifiers())) {
                continue;
            }
            StringBuilder each = new StringBuilder(method.getName()).append('(');
            for (Class<?> parameter : method.getParameterTypes()) {
                each.append(each.charAt(each.length() - 1) == '(' ? "" : ", ").append(parameter.getSimpleName());
            }
            methods.add(each.append(')').toString());
        }
        methods.sort(null);
        assertEquals(List.of("constraint(CharSequence, Constraint, int)", "constraint(Constraint, int)",
                "constraint(Number, Constraint, int)", "constraint(Number, Number, Constraint, int)",
                "constraint(double, Constraint, int)", "constraint(long, Constraint, int)",
                "constraint(long, long, Constraint, int)", "limit(CharSequence, Limit, long)", "limit(Limit, long)",
                "limit(Number, Limit, long)", "limit(Number, Number, Limit, long)", "limit(double, Limit, long)",
                "syntax(CharSequence, Reason, int)", "syntax(Number, Number, Reason, int)",
                "syntax(Number, Reason, int)", "syntax(Reason, int)", "syntax(double, Reason, int)",
                "syntax(long, Reason, int)", "syntax(long, long, Reason, int)"), methods);
    }

    /** A refusal that overrides only the three methods without the value is answered by them, as before. */
    @Test
    void aRefusalOfTheThreeMethodsAloneIsAnsweredByThem() {
        List<String> said = new ArrayList<>();
        WriteRefusal plain = new WriteRefusal() {
            @Override
            public RuntimeException syntax(Reason reason, int index) {
                said.add(reason + " " + index);
                return new Refused();
            }

            @Override
            public RuntimeException constraint(Constraint constraint, int bound) {
                said.add(constraint + " " + bound);
                return new Refused();
            }

            @Override
            public RuntimeException limit(Limit limit, long bound) {
                said.add(limit + " " + bound);
                return new Refused();
            }
        };
        StringBuilder sink = new StringBuilder();
        IntegerFormat integers = IntegerFormat.builder().max(255).writeRefusal(plain).build();
        assertThrows(Refused.class, () -> integers.write(sink, 300));
        assertThrows(Refused.class, () -> integers.write(sink, BigInteger.valueOf(300)));
        assertThrows(Refused.class, () -> integers.write(sink, "300"));
        FloatFormat binary32 = FloatFormat.builder().width(FloatFormat.Width.BINARY32).writeRefusal(plain).build();
        assertThrows(Refused.class, () -> binary32.write(sink, 0.1));
        RationalFormat fractions = RationalFormat.builder().writeRefusal(plain).build();
        assertThrows(Refused.class, () -> fractions.write(sink, 3L, 0L));
        ComplexFormat complexes = ComplexFormat.builder().maxLength(4).writeRefusal(plain).build();
        assertThrows(Refused.class, () -> complexes.write(sink, BigDecimal.TEN, BigDecimal.TEN));
        assertEquals(List.of("MAX -1", "MAX -1", "MAX -1", "WIDTH 32", "CHARACTER 2", "MAX_LENGTH 4"), said);
        assertEquals("", sink.toString());
    }
}
