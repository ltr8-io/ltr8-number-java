package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.number.NumberConstraintException.Constraint;
import java.math.BigInteger;
import java.util.List;
import java.util.function.LongFunction;
import java.util.function.ToLongFunction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * Every format answers the greatest {@code maxLength} its builder takes, by every form: the builder takes it and
 * refuses one more, and a text one code point past it, under a {@code maxLength} at it, is refused {@code MAX_LENGTH}
 * with that figure as {@code bound()}, which no option moves.
 */
class MaxLengthCeilingTest {

    /** A format of each form: how it is built at a {@code maxLength}, its ceiling, and a read of a text. */
    private record Form(String name, LongFunction<Object> build, ToLongFunction<Object> ceiling, Read read,
            String at, String past) {
    }

    @FunctionalInterface
    private interface Read {
        void read(Object format, String text);
    }

    private static List<Form> forms() {
        String digits = "1".repeat(1_024);
        String point = "0." + "1".repeat(1_022);
        String fraction = "1".repeat(1_022) + "/1";
        String complex = "1".repeat(1_023) + "i";
        return List.of(
                new Form("integer", n -> IntegerFormat.builder().maxLength(n).build(),
                        f -> ((IntegerFormat) f).maxLengthCeiling(), (f, t) -> ((IntegerFormat) f).readBigInteger(t),
                        digits, digits + "1"),
                new Form("integer, sized", n -> IntegerFormat.builder().size(IntegerSize.unsigned(3_401)).maxLength(n)
                        .build(), f -> ((IntegerFormat) f).maxLengthCeiling(),
                        (f, t) -> ((IntegerFormat) f).readBigInteger(t), digits, digits + "1"),
                new Form("decimal", n -> DecimalFormat.builder().maxLength(n).build(),
                        f -> ((DecimalFormat) f).maxLengthCeiling(), (f, t) -> ((DecimalFormat) f).readBigDecimal(t),
                        digits, digits + "1"),
                new Form("binary64", n -> FloatFormat.builder().maxLength(n).build(),
                        f -> ((FloatFormat) f).maxLengthCeiling(), (f, t) -> ((FloatFormat) f).readDouble(t), point,
                        point + "1"),
                new Form("binary32", n -> FloatFormat.builder().width(FloatFormat.Width.BINARY32).maxLength(n).build(),
                        f -> ((FloatFormat) f).maxLengthCeiling(), (f, t) -> ((FloatFormat) f).readFloat(t), point,
                        point + "1"),
                new Form("rational", n -> RationalFormat.builder().maxLength(n).build(),
                        f -> ((RationalFormat) f).maxLengthCeiling(), (f, t) -> ((RationalFormat) f).readRational(t),
                        fraction, "1" + fraction),
                new Form("complex, decimal", n -> ComplexFormat.builder().maxLength(n).build(),
                        f -> ((ComplexFormat) f).maxLengthCeiling(), (f, t) -> ((ComplexFormat) f).readComplex(t),
                        complex, "1" + complex),
                new Form("complex, integer", n -> ComplexFormat.builder().component(ComplexFormat.Component.INTEGER)
                        .maxLength(n).build(), f -> ((ComplexFormat) f).maxLengthCeiling(),
                        (f, t) -> ((ComplexFormat) f).readComplex(t), complex, "1" + complex));
    }

    @Test
    void eachFormatAnswersTheCeilingItsBuilderTakesAndATextPastItIsRefusedWithIt() {
        assertEquals(1_024, IntegerFormat.STANDARD.maxLengthCeiling());
        assertEquals(1_024, DecimalFormat.STANDARD.maxLengthCeiling());
        assertEquals(1_024, FloatFormat.STANDARD.maxLengthCeiling());
        assertEquals(1_024, RationalFormat.STANDARD.maxLengthCeiling());
        assertEquals(1_024, ComplexFormat.STANDARD.maxLengthCeiling());
        for (Form form : forms()) {
            long ceiling = form.ceiling().applyAsLong(form.build().apply(128));
            assertEquals(1_024, ceiling, form.name());
            Object widest = form.build().apply(ceiling);
            assertEquals(ceiling, form.ceiling().applyAsLong(widest), form.name());
            assertThrows(IllegalArgumentException.class, () -> form.build().apply(ceiling + 1), form.name());
            assertEquals(List.of(ceiling, ceiling + 1), List.of((long) form.at().length(), (long) form.past().length()),
                    form.name());
            form.read().read(widest, form.at());
            Executable past = () -> form.read().read(widest, form.past());
            NumberConstraintException thrown = assertThrows(NumberConstraintException.class, past, form.name());
            assertEquals(Constraint.MAX_LENGTH, thrown.constraint(), form.name());
            assertEquals(ceiling, thrown.bound(), form.name());
            assertEquals(ceiling + 1, thrown.count(), form.name());
        }
    }

    @Test
    void anIntegerWrittenOutPastTheCeilingIsRefusedWithIt() {
        IntegerFormat widest = IntegerFormat.builder().allowIntegralDecimals(true)
                .maxLength(IntegerFormat.STANDARD.maxLengthCeiling()).build();
        assertEquals(BigInteger.TEN.pow(1_023), widest.readBigInteger("1e1023"));
        NumberConstraintException thrown = assertThrows(NumberConstraintException.class,
                () -> widest.readBigInteger("1e1024"));
        assertEquals(Constraint.MAX_LENGTH, thrown.constraint());
        assertEquals(widest.maxLengthCeiling(), thrown.bound());
        assertEquals(-1, thrown.count());
    }
}
