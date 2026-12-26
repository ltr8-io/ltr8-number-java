package io.ltr8.number;

import static io.ltr8.number.FormatWriteTest.WRITE;
import static io.ltr8.number.FormatWriteTest.refusal;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.NumberConstraintException.Constraint;
import java.util.OptionalDouble;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * {@link FloatFormat.Builder#refuseSubnormal} and {@link FloatFormat.Builder#refuseNegativeZero}: off until given, and
 * then each judged on the value as its type holds it, after the bounds, by a read and by a write alike.
 */
class FloatRefusalsTest {

    private static final FloatFormat PLAIN = FloatFormat.builder().allowHexFloats(true).build();
    private static final FloatFormat SUBNORMAL = FloatFormat.builder().allowHexFloats(true).refuseSubnormal(true)
            .build();
    private static final FloatFormat NEGATIVE_ZERO = FloatFormat.builder().allowHexFloats(true)
            .refuseNegativeZero(true).build();

    private static String answer(Supplier<Object> read) {
        try {
            Object value = read.get();
            return "value " + (value instanceof Float f ? "float " + Float.floatToRawIntBits(f)
                    : "double " + Double.doubleToRawLongBits((Double) value));
        } catch (NumberParserException e) {
            return refusal(e);
        }
    }

    private static String written(java.util.function.Consumer<StringBuilder> write) {
        StringBuilder sink = new StringBuilder("~");
        try {
            write.accept(sink);
            return "text " + sink.substring(1);
        } catch (NumberParserException e) {
            assertEquals("~", sink.toString());
            return refusal(e);
        }
    }

    @Test
    void aDefaultFormatReadsAndWritesASubnormalAndANegativeZeroAsBefore() {
        assertEquals(Double.MIN_VALUE, PLAIN.readDouble("4.9e-324"));
        assertEquals(Float.MIN_VALUE, PLAIN.readFloat("1e-45"));
        assertEquals(Double.doubleToRawLongBits(-0.0), Double.doubleToRawLongBits(PLAIN.readDouble("-0")));
        assertEquals("text 5e-324", written(sink -> PLAIN.write(sink, Double.MIN_VALUE)));
        assertEquals("text -0", written(sink -> PLAIN.write(sink, -0.0)));
        assertEquals("text -0", written(sink -> PLAIN.write(sink, -0.0f)));
    }

    @Test
    void aSubnormalIsJudgedAsItsTypeHoldsIt() {
        String refused = "constraint REFUSE_SUBNORMAL -1";
        assertEquals(refused, answer(() -> SUBNORMAL.readFloat("1e-40")));
        assertEquals(answer(() -> 1e-40), answer(() -> SUBNORMAL.readDouble("1e-40")), "a double holds it normal");
        assertEquals(refused, answer(() -> SUBNORMAL.readDouble("1e-310")));
        assertEquals(refused, answer(() -> SUBNORMAL.readDouble("4.9e-324")));
        assertEquals(refused, answer(() -> SUBNORMAL.readDouble("-0x1p-1074")), "a hex float is judged the same");
        assertEquals(refused, answer(() -> SUBNORMAL.readDouble("2.2250738585072009e-308")), "just below the least");
        assertEquals(answer(() -> Double.MIN_NORMAL), answer(() -> SUBNORMAL.readDouble("2.2250738585072014e-308")));
        assertEquals(answer(() -> Float.MIN_NORMAL), answer(() -> SUBNORMAL.readFloat("1.17549435e-38")));
        assertEquals(answer(() -> 0.0), answer(() -> SUBNORMAL.readDouble("1e-400")), "an underflow is a zero");
        assertEquals(answer(() -> -0.0), answer(() -> SUBNORMAL.readDouble("-1e-400")));
        assertEquals(refused, written(sink -> SUBNORMAL.write(sink, Double.MIN_VALUE)));
        assertEquals(refused, written(sink -> SUBNORMAL.write(sink, 1e-40f)));
        assertEquals("text 1e-40", written(sink -> SUBNORMAL.write(sink, 1e-40)));
    }

    @Test
    void aNegativeZeroIsJudgedOnTheValue() {
        String refused = "constraint REFUSE_NEGATIVE_ZERO -1";
        for (String text : new String[] {"-0", "-0.0", "-0e5", "-1e-999", "-0x0p0", "-0x1p-1080"}) {
            assertEquals(refused, answer(() -> NEGATIVE_ZERO.readDouble(text)), text);
            assertEquals(refused, answer(() -> NEGATIVE_ZERO.readFloat(text)), text);
        }
        assertEquals(refused, answer(() -> NEGATIVE_ZERO.readFloat("-1e-50")), "a float rounds it to -0");
        assertEquals(answer(() -> -1e-50), answer(() -> NEGATIVE_ZERO.readDouble("-1e-50")));
        assertEquals(answer(() -> 0.0), answer(() -> NEGATIVE_ZERO.readDouble("0")));
        assertEquals(answer(() -> 0.0), answer(() -> NEGATIVE_ZERO.readDouble("0x0p0")));
        assertEquals(refused, written(sink -> NEGATIVE_ZERO.write(sink, -0.0)));
        assertEquals(refused, written(sink -> NEGATIVE_ZERO.write(sink, -0.0f)));
        assertEquals("text 0", written(sink -> NEGATIVE_ZERO.write(sink, 0.0)));
        FloatFormat callers = FloatFormat.builder().refuseNegativeZero(true).writeRefusal(WRITE).build();
        assertEquals("write constraint REFUSE_NEGATIVE_ZERO -1", assertThrows(FormatWriteTest.Refused.class,
                () -> callers.write(new StringBuilder(), -0.0)).getMessage());
    }

    @Test
    void theBoundsAreJudgedFirstAndTheGrammarAndOverflowBeforeThem() {
        FloatFormat both = FloatFormat.builder().refuseSubnormal(true).refuseNegativeZero(true).refuseOverflow(true)
                .min(1).allowInfinity(true).build();
        assertEquals("constraint MIN -1", answer(() -> both.readDouble("1e-310")));
        assertEquals("constraint MIN -1", answer(() -> both.readDouble("-0")));
        FloatFormat above = FloatFormat.builder().refuseSubnormal(true).refuseNegativeZero(true).exclusiveMin(0)
                .build();
        assertEquals("constraint EXCLUSIVE_MIN -1", answer(() -> above.readDouble("-0")));
        assertEquals("constraint REFUSE_SUBNORMAL -1", answer(() -> above.readDouble("1e-310")));
        assertEquals("constraint REFUSE_OVERFLOW -1", answer(() -> both.readDouble("1e400")));
        assertEquals(answer(() -> Double.NEGATIVE_INFINITY), answer(() -> FloatFormat.builder().refuseSubnormal(true)
                .refuseNegativeZero(true).allowInfinity(true).build().readDouble("-.inf")), "no special value is either");
    }

    @Test
    void theStringReadTheCheckAndTheTryReadsFollow() {
        assertTrue(SUBNORMAL.isValid("1e-40"), "the double's verdict");
        assertEquals(OptionalDouble.empty(), SUBNORMAL.tryReadFloat("1e-40"));
        assertEquals(OptionalDouble.of(1e-40), SUBNORMAL.tryReadDouble("1e-40"));
        assertFalse(SUBNORMAL.isValid("1e-310"));
        assertFalse(NEGATIVE_ZERO.isValid("-0"));
        assertEquals(Constraint.REFUSE_NEGATIVE_ZERO, assertThrows(NumberConstraintException.class,
                () -> NEGATIVE_ZERO.readString("-0.0")).constraint());
        assertEquals(Constraint.REFUSE_NEGATIVE_ZERO, assertThrows(NumberConstraintException.class,
                () -> NEGATIVE_ZERO.write(new StringBuilder(), "-0")).constraint());
        assertEquals("1e-40", SUBNORMAL.readString("1e-40"));
    }
}
