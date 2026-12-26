package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
 * A write's refusal is handed what the write was asked to write, first, then the format, then the kind and its
 * figures: a {@code long} for an integer of a primitive type, widened, a {@code double} for a {@code double} or a
 * {@code float}, widened, the {@code BigInteger} or {@code BigDecimal} itself, the two parts of a write by parts, or
 * those a {@link Rational} or a {@link Complex} holds, and the text of a {@code String}. A length is handed the count
 * of code points the text would have, and the bound in force.
 */
class WriteRefusalHandedTheValueTest {

    /** What a refusal was handed: the shape of the value, the value or its parts, the kind and its figure. */
    private record Handed(String shape, List<Object> values, Enum<?> kind, List<Long> figures) {
    }

    private static final class Refused extends RuntimeException {
        Refused() {
            super(null, null, false, false);
        }
    }

    /** A refusal that records what each of its methods is handed, and that it is handed the format. */
    private static final class Recording implements WriteRefusal {

        final List<Handed> handed = new ArrayList<>();
        NumberFormat format;

        private RuntimeException record(String shape, NumberFormat format, Enum<?> kind, List<Long> figures,
                Object... values) {
            this.format = format;
            handed.add(new Handed(shape, List.of(values), kind, figures));
            return new Refused();
        }

        @Override
        public RuntimeException syntax(long value, NumberFormat format, Reason reason, int index) {
            return record("long", format, reason, List.of((long) index), value);
        }

        @Override
        public RuntimeException syntax(double value, NumberFormat format, Reason reason, int index) {
            return record("double", format, reason, List.of((long) index), value);
        }

        @Override
        public RuntimeException syntax(Number value, NumberFormat format, Reason reason, int index) {
            return record("Number", format, reason, List.of((long) index), value);
        }

        @Override
        public RuntimeException syntax(long first, long second, NumberFormat format, Reason reason, int index) {
            return record("long, long", format, reason, List.of((long) index), first, second);
        }

        @Override
        public RuntimeException syntax(Number first, Number second, NumberFormat format, Reason reason, int index) {
            return record("Number, Number", format, reason, List.of((long) index), first, second);
        }

        @Override
        public RuntimeException syntax(CharSequence text, NumberFormat format, Reason reason, int index) {
            return record("text", format, reason, List.of((long) index), text.toString());
        }

        @Override
        public RuntimeException length(long value, NumberFormat format, Constraint constraint, long count, long bound) {
            return record("long", format, constraint, List.of(count, bound), value);
        }

        @Override
        public RuntimeException length(double value, NumberFormat format,
                Constraint constraint, long count, long bound) {
            return record("double", format, constraint, List.of(count, bound), value);
        }

        @Override
        public RuntimeException length(Number value, NumberFormat format,
                Constraint constraint, long count, long bound) {
            return record("Number", format, constraint, List.of(count, bound), value);
        }

        @Override
        public RuntimeException length(long first, long second, NumberFormat format,
                Constraint constraint, long count, long bound) {
            return record("long, long", format, constraint, List.of(count, bound), first, second);
        }

        @Override
        public RuntimeException length(Number first, Number second, NumberFormat format,
                Constraint constraint, long count, long bound) {
            return record("Number, Number", format, constraint, List.of(count, bound), first, second);
        }

        @Override
        public RuntimeException length(CharSequence text, NumberFormat format,
                Constraint constraint, long count, long bound) {
            return record("text", format, constraint, List.of(count, bound), text.toString());
        }

        @Override
        public RuntimeException constraint(long value, NumberFormat format, Constraint constraint) {
            return record("long", format, constraint, List.of(), value);
        }

        @Override
        public RuntimeException constraint(double value, NumberFormat format, Constraint constraint) {
            return record("double", format, constraint, List.of(), value);
        }

        @Override
        public RuntimeException constraint(Number value, NumberFormat format, Constraint constraint) {
            return record("Number", format, constraint, List.of(), value);
        }

        @Override
        public RuntimeException constraint(long first, long second, NumberFormat format, Constraint constraint) {
            return record("long, long", format, constraint, List.of(), first, second);
        }

        @Override
        public RuntimeException constraint(Number first, Number second, NumberFormat format, Constraint constraint) {
            return record("Number, Number", format, constraint, List.of(), first, second);
        }

        @Override
        public RuntimeException constraint(CharSequence text, NumberFormat format, Constraint constraint) {
            return record("text", format, constraint, List.of(), text.toString());
        }

        @Override
        public RuntimeException limit(double value, NumberFormat format, Limit limit, long bound, int index) {
            return record("double", format, limit, List.of(bound, (long) index), value);
        }

        @Override
        public RuntimeException limit(Number value, NumberFormat format, Limit limit, long bound, int index) {
            return record("Number", format, limit, List.of(bound, (long) index), value);
        }

        @Override
        public RuntimeException limit(Number first, Number second, NumberFormat format,
                Limit limit, long bound, int index) {
            return record("Number, Number", format, limit, List.of(bound, (long) index), first, second);
        }

        @Override
        public RuntimeException limit(CharSequence text, NumberFormat format, Limit limit, long bound, int index) {
            return record("text", format, limit, List.of(bound, (long) index), text.toString());
        }
    }

    /** What {@code refusal} was handed by {@code write}, which it refuses, the sink left as it was. */
    private static Handed handed(Recording refusal, StringBuilder sink, Executable write) {
        String before = sink.toString();
        refusal.handed.clear();
        assertThrows(Refused.class, write);
        assertEquals(before, sink.toString());
        assertEquals(1, refusal.handed.size(), refusal.handed::toString);
        assertNotNull(refusal.format, "the refusal is handed the format");
        return refusal.handed.get(0);
    }

    private static void assertHanded(String shape, List<Object> values, Enum<?> kind, List<Long> figures,
            Handed handed) {
        assertEquals(new Handed(shape, values, kind, figures), handed);
    }

    @Test
    void anIntegerOfAPrimitiveTypeIsHandedAsALongAndAnObjectAsItWasGiven() {
        Recording refusal = new Recording();
        IntegerFormat format = IntegerFormat.builder().min(0).max(255).writeRefusal(refusal).build();
        StringBuilder sink = new StringBuilder("kept");
        assertHanded("long", List.of(300L), Constraint.MAX, List.of(), handed(refusal, sink,
                () -> format.write(sink, (short) 300)));
        assertHanded("long", List.of(-1L), Constraint.MIN, List.of(), handed(refusal, sink,
                () -> format.write(sink, (byte) -1)));
        assertHanded("long", List.of(300L), Constraint.MAX, List.of(), handed(refusal, sink, () -> format.write(sink, 300)));
        assertHanded("long", List.of(300L), Constraint.MAX, List.of(), handed(refusal, sink,
                () -> format.write(sink, 300L)));
        BigInteger small = BigInteger.valueOf(300);
        BigInteger wide = BigInteger.ONE.shiftLeft(70);
        for (BigInteger value : List.of(small, wide)) {
            Handed handed = handed(refusal, sink, () -> format.write(sink, value));
            assertHanded("Number", List.of(value), Constraint.MAX, List.of(), handed);
            assertSame(value, handed.values().get(0));
        }
        assertHanded("text", List.of("300"), Constraint.MAX, List.of(), handed(refusal, sink,
                () -> format.write(sink, "300")));
        assertSame(format, refusal.format);

        IntegerFormat narrow = IntegerFormat.builder().maxLength(2).maxIntegerDigits(2).writeRefusal(refusal).build();
        assertHanded("long", List.of(300L), Constraint.MAX_LENGTH, List.of(3L, 2L), handed(refusal, sink,
                () -> narrow.write(sink, 300)));
        BigInteger huge = BigInteger.TEN.pow(40);
        Handed handed = handed(refusal, sink, () -> narrow.write(sink, huge));
        assertHanded("Number", List.of(huge), Constraint.MAX_LENGTH, List.of(40L, 2L), handed);
        assertSame(huge, handed.values().get(0));
        IntegerFormat digits = IntegerFormat.builder().maxIntegerDigits(2).writeRefusal(refusal).build();
        assertHanded("long", List.of(-300L), Reason.CHARACTER, List.of(3L), handed(refusal, sink,
                () -> digits.write(sink, -300)));
    }

    @Test
    void aFloatIsHandedTheDoubleItWidensToAndADoubleItself() {
        Recording refusal = new Recording();
        StringBuilder sink = new StringBuilder();
        FloatFormat binary64 = FloatFormat.builder().max(0.05).writeRefusal(refusal).build();
        assertHanded("double", List.of((double) 0.1f), Constraint.MAX, List.of(), handed(refusal, sink,
                () -> binary64.write(sink, 0.1f)));
        assertHanded("double", List.of(0.1), Constraint.MAX, List.of(), handed(refusal, sink,
                () -> binary64.write(sink, 0.1)));
        FloatFormat binary32 = FloatFormat.builder().width(FloatFormat.Width.BINARY32).writeRefusal(refusal).build();
        // A double no float holds is handed as it was given, and not as the float nearest it.
        assertHanded("double", List.of(0.1), Limit.WIDTH, List.of(32L, 0L), handed(refusal, sink,
                () -> binary32.write(sink, 0.1)));
        FloatFormat negativeZero = FloatFormat.builder().width(FloatFormat.Width.BINARY32).refuseNegativeZero(true)
                .writeRefusal(refusal).build();
        assertHanded("double", List.of(-0.0), Constraint.REFUSE_NEGATIVE_ZERO, List.of(), handed(refusal, sink,
                () -> negativeZero.write(sink, -0.0f)));
        FloatFormat plain = FloatFormat.builder().writeRefusal(refusal).build();
        assertHanded("double", List.of(Double.NaN), Reason.NAN, List.of(0L), handed(refusal, sink,
                () -> plain.write(sink, Double.NaN)));
        FloatFormat shortest = FloatFormat.builder().maxLength(3).writeRefusal(refusal).build();
        assertHanded("double", List.of(1234.5), Constraint.MAX_LENGTH, List.of(6L, 3L), handed(refusal, sink,
                () -> shortest.write(sink, 1234.5)));
        assertHanded("text", List.of("1234.5"), Constraint.MAX_LENGTH, List.of(6L, 3L), handed(refusal, sink,
                () -> shortest.write(sink, "1234.5")));
    }

    @Test
    void aDecimalIsHandedAsItWasGiven() {
        Recording refusal = new Recording();
        StringBuilder sink = new StringBuilder();
        DecimalFormat format = DecimalFormat.builder().max(BigDecimal.ONE).writeRefusal(refusal).build();
        BigDecimal above = new BigDecimal("1.50");
        Handed handed = handed(refusal, sink, () -> format.write(sink, above));
        assertHanded("Number", List.of(above), Constraint.MAX, List.of(), handed);
        assertSame(above, handed.values().get(0));
        BigDecimal past = new BigDecimal("1e7000");
        handed = handed(refusal, sink, () -> format.write(sink, past));
        assertHanded("Number", List.of(past), Limit.EXPONENT, List.of((long) NumberParser.GREATEST_EXPONENT, -1L), handed);
        DecimalFormat shortest = DecimalFormat.builder().maxLength(3).writeRefusal(refusal).build();
        assertHanded("Number", List.of(above), Constraint.MAX_LENGTH, List.of(4L, 3L), handed(refusal, sink,
                () -> shortest.write(sink, above)));
    }

    @Test
    void aDecimalToAFloatFormatIsHandedAsItWasGivenAndNotAsTheFloatThatHoldsIt() {
        Recording refusal = new Recording();
        StringBuilder sink = new StringBuilder();
        FloatFormat binary64 = FloatFormat.builder().max(1).writeRefusal(refusal).build();
        BigDecimal above = new BigDecimal("1.50");
        Handed handed = handed(refusal, sink, () -> binary64.write(sink, above));
        assertHanded("Number", List.of(above), Constraint.MAX, List.of(), handed);
        assertSame(above, handed.values().get(0));
        BigDecimal tenth = new BigDecimal("0.1");
        assertHanded("Number", List.of(tenth), Limit.WIDTH, List.of(64L, 0L), handed(refusal, sink,
                () -> binary64.write(sink, tenth)));
        FloatFormat binary32 = FloatFormat.builder().width(FloatFormat.Width.BINARY32).writeRefusal(refusal).build();
        BigDecimal doubleTenth = new BigDecimal(0.1);
        assertHanded("Number", List.of(doubleTenth), Limit.WIDTH, List.of(32L, 0L), handed(refusal, sink,
                () -> binary32.write(sink, doubleTenth)));
        FloatFormat shortest = FloatFormat.builder().maxLength(3).writeRefusal(refusal).build();
        BigDecimal wide = new BigDecimal("1234.50");
        assertHanded("Number", List.of(wide), Constraint.MAX_LENGTH, List.of(6L, 3L), handed(refusal, sink,
                () -> shortest.write(sink, wide)));
    }

    @Test
    void aFractionIsHandedItsTwoPartsAsTheyWereGiven() {
        Recording refusal = new Recording();
        StringBuilder sink = new StringBuilder();
        RationalFormat format = RationalFormat.builder().max(new Rational(BigInteger.ONE, BigInteger.ONE))
                .writeRefusal(refusal).build();
        Rational above = new Rational(BigInteger.valueOf(3), BigInteger.valueOf(2));
        Handed handed = handed(refusal, sink, () -> format.write(sink, above));
        assertHanded("Number, Number", List.of(above.numerator(), above.denominator()), Constraint.MAX, List.of(), handed);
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
        assertHanded("Number, Number", List.of(wide, two), Constraint.MAX, List.of(), handed);
        assertHanded("long, long", List.of(3L, 2L), Constraint.MAX, List.of(), handed(refusal, sink,
                () -> format.write(sink, 3L, 2L)));
        assertHanded("long, long", List.of(3L, 0L), Reason.CHARACTER, List.of(2L), handed(refusal, sink,
                () -> format.write(sink, 3L, 0L)));
        assertHanded("Number, Number", List.of(wide, BigInteger.ZERO), Reason.CHARACTER, List.of(23L), handed(refusal, sink,
                () -> format.write(sink, wide, BigInteger.ZERO)));
        RationalFormat shortest = RationalFormat.builder().maxLength(2).writeRefusal(refusal).build();
        assertHanded("long, long", List.of(3L, 2L), Constraint.MAX_LENGTH, List.of(3L, 2L), handed(refusal, sink,
                () -> shortest.write(sink, 3L, 2L)));
        assertHanded("Number, Number", List.of(three, two), Constraint.MAX_LENGTH, List.of(3L, 2L), handed(refusal, sink,
                () -> shortest.write(sink, three, two)));
        assertHanded("text", List.of("3/2"), Constraint.MAX, List.of(), handed(refusal, sink,
                () -> format.write(sink, "3/2")));
    }

    @Test
    void aComplexNumberIsHandedItsTwoPartsAsTheyWereGiven() {
        Recording refusal = new Recording();
        StringBuilder sink = new StringBuilder();
        ComplexFormat shortest = ComplexFormat.builder().maxLength(4).writeRefusal(refusal).build();
        assertHanded("long, long", List.of(12L, -5L), Constraint.MAX_LENGTH, List.of(5L, 4L), handed(refusal, sink,
                () -> shortest.write(sink, 12L, -5L)));
        Complex value = new Complex(new BigDecimal("12"), new BigDecimal("-5"));
        Handed handed = handed(refusal, sink, () -> shortest.write(sink, value));
        assertHanded("Number, Number", List.of(value.real(), value.imaginary()), Constraint.MAX_LENGTH,
                List.of(5L, 4L), handed);
        assertSame(value.real(), handed.values().get(0));
        assertSame(value.imaginary(), handed.values().get(1));
        // A part the component refuses is judged by a read of the text, whose refusal is handed the parts too.
        ComplexFormat integers = ComplexFormat.builder().component(ComplexFormat.Component.INTEGER)
                .writeRefusal(refusal).build();
        BigDecimal half = new BigDecimal("0.5");
        handed = handed(refusal, sink, () -> integers.write(sink, half, BigDecimal.ONE));
        assertEquals("Number, Number", handed.shape());
        assertSame(half, handed.values().get(0));
        assertSame(integers, refusal.format, "the format that refused, through the read of the text");
        assertSame(BigDecimal.ONE, handed.values().get(1));
        assertEquals(Reason.DECIMAL, handed.kind());
        assertHanded("text", List.of("12-5i"), Constraint.MAX_LENGTH, List.of(5L, 4L), handed(refusal, sink,
                () -> shortest.write(sink, "12-5i")));
        // A real alone, read from 12, is written with its zero, 12+0i, and refused with its parts and that count; a text
        // of a real alone written as given is judged by its own length.
        Complex alone = ComplexFormat.STANDARD.readComplex("12");
        handed = handed(refusal, sink, () -> shortest.write(sink, alone));
        assertHanded("Number, Number", List.of(alone.real(), alone.imaginary()), Constraint.MAX_LENGTH,
                List.of(5L, 4L), handed);
        assertHanded("text", List.of("12345"), Constraint.MAX_LENGTH, List.of(5L, 4L), handed(refusal, sink,
                () -> shortest.write(sink, "12345")));
    }

    /**
     * The methods of {@link WriteRefusal}: one for each kind and each shape of value that can reach it, the value first
     * and the format after it. No limit refuses an integer of a primitive type or two {@code long} parts.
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
        assertEquals(List.of("constraint(CharSequence, NumberFormat, Constraint)",
                "constraint(Number, Number, NumberFormat, Constraint)",
                "constraint(Number, NumberFormat, Constraint)", "constraint(double, NumberFormat, Constraint)",
                "constraint(long, NumberFormat, Constraint)", "constraint(long, long, NumberFormat, Constraint)",
                "length(CharSequence, NumberFormat, Constraint, long, long)",
                "length(Number, Number, NumberFormat, Constraint, long, long)",
                "length(Number, NumberFormat, Constraint, long, long)",
                "length(double, NumberFormat, Constraint, long, long)",
                "length(long, NumberFormat, Constraint, long, long)",
                "length(long, long, NumberFormat, Constraint, long, long)",
                "limit(CharSequence, NumberFormat, Limit, long, int)",
                "limit(Number, Number, NumberFormat, Limit, long, int)",
                "limit(Number, NumberFormat, Limit, long, int)", "limit(double, NumberFormat, Limit, long, int)",
                "syntax(CharSequence, NumberFormat, Reason, int)",
                "syntax(Number, Number, NumberFormat, Reason, int)", "syntax(Number, NumberFormat, Reason, int)",
                "syntax(double, NumberFormat, Reason, int)", "syntax(long, NumberFormat, Reason, int)",
                "syntax(long, long, NumberFormat, Reason, int)"), methods);
    }
}
