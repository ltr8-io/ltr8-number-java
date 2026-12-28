package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigInteger;
import java.util.OptionalLong;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * The grammar's switches and bounds an integer format takes as the hub's integer formats do: {@code allowLeadingPoint},
 * {@code allowSpecialValues}, {@code refuseExponent}, {@code maxDecimalIntegerDigits} and {@code maxFractionDigits}.
 * Each is off or unset until given, changes what the grammar reads, and so refuses as syntax with a reason and an
 * index; none changes a write, whose text is RFC 8259's {@code int}.
 */
class IntegerFormatGrammarOptionsTest {

    private static IntegerFormat format(UnaryOperator<IntegerFormat.Builder> options) {
        return options.apply(IntegerFormat.builder()).build();
    }

    private static void syntax(Reason reason, int index, Executable read) {
        NumberSyntaxException refused = assertThrows(NumberSyntaxException.class, read);
        assertEquals(reason, refused.reason(), "the reason");
        assertEquals(index, refused.index(), "the index");
    }

    @Test
    void eachIsOffOrUnsetUntilGiven() {
        IntegerFormat unset = IntegerFormat.builder().build();
        assertFalse(unset.allowLeadingPoint());
        assertFalse(unset.allowSpecialValues());
        assertFalse(unset.refuseExponent());
        assertEquals(OptionalLong.empty(), unset.maxDecimalIntegerDigits());
        assertEquals(OptionalLong.empty(), unset.maxFractionDigits());
        IntegerFormat set = format(b -> b.allowLeadingPoint(true).allowSpecialValues(true).refuseExponent(true)
                .maxIntegerDigits(9).maxDecimalIntegerDigits(3).maxFractionDigits(2));
        assertTrue(set.allowLeadingPoint());
        assertTrue(set.allowSpecialValues());
        assertTrue(set.refuseExponent());
        assertEquals(OptionalLong.of(3), set.maxDecimalIntegerDigits());
        assertEquals(OptionalLong.of(2), set.maxFractionDigits());
        IntegerFormat off = format(b -> b.allowLeadingPoint(false).allowSpecialValues(false).refuseExponent(false));
        syntax(Reason.CHARACTER, 0, () -> off.readLong(".5"));
        syntax(Reason.NAN, 0, () -> off.readLong(".nan"));
        assertEquals(BigInteger.valueOf(1000), format(b -> b.allowIntegralDecimals(true).refuseExponent(false))
                .readBigInteger("1e3"));
    }

    @Test
    void aLeadingPointIsReadAsADecimal() {
        syntax(Reason.CHARACTER, 0, () -> IntegerFormat.builder().build().readLong(".5"));
        IntegerFormat point = format(b -> b.allowLeadingPoint(true));
        syntax(Reason.DECIMAL, 0, () -> point.readLong(".5"));
        syntax(Reason.DECIMAL, 0, () -> point.readBigInteger(".5e1"));
        IntegerFormat integral = format(b -> b.allowLeadingPoint(true).allowIntegralDecimals(true));
        assertEquals(5, integral.readLong(".5e1"));
        assertEquals(BigInteger.valueOf(5), integral.readBigInteger(".5e1"));
        syntax(Reason.DECIMAL, 0, () -> integral.readLong(".5"));
        String framed = "9.5e1x";
        assertEquals(5, integral.readLong(framed, 1, 5), "a range of a larger text");
    }

    @Test
    void aSpecialValueIsRefusedForWhatItIs() {
        IntegerFormat none = IntegerFormat.builder().build();
        syntax(Reason.NAN, 0, () -> none.readLong(".nan"));
        syntax(Reason.INFINITY, 0, () -> none.readBigInteger("-.inf"));
        IntegerFormat special = format(b -> b.allowSpecialValues(true));
        for (String text : new String[] {".nan", ".inf", "-.inf", ".infinity"}) {
            syntax(Reason.SPECIAL_VALUE, 0, () -> special.readLong(text));
            syntax(Reason.SPECIAL_VALUE, 0, () -> special.readBigInteger(text));
            syntax(Reason.SPECIAL_VALUE, 0, () -> special.readInt(text));
            assertFalse(special.isValid(text));
        }
        syntax(Reason.SPECIAL_VALUE, 2, () -> special.readLong("x .nan", 2, 6));
        assertEquals(42, special.readLong("42"));
    }

    @Test
    void anExponentIsRefusedAtItsE() {
        IntegerFormat integral = format(b -> b.allowIntegralDecimals(true));
        assertEquals(BigInteger.valueOf(1000), integral.readBigInteger("1e3"));
        IntegerFormat refused = format(b -> b.allowIntegralDecimals(true).refuseExponent(true));
        syntax(Reason.CHARACTER, 1, () -> refused.readBigInteger("1e3"));
        syntax(Reason.CHARACTER, 1, () -> refused.readLong("1E+3"));
        syntax(Reason.CHARACTER, 1, () -> format(b -> b.refuseExponent(true)).readLong("1e3"));
        assertEquals(12, refused.readLong("12.0"));
    }

    @Test
    void aDecimalsDigitsAreBounded() {
        IntegerFormat integer = format(b -> b.allowIntegralDecimals(true).maxDecimalIntegerDigits(1));
        // The run of two is an integer's until the point makes it a decimal's: refused there.
        syntax(Reason.CHARACTER, 2, () -> integer.readBigInteger("12.0"));
        assertEquals(12, integer.readLong("12"), "an integer has no point, and is no decimal");
        assertEquals(1, integer.readLong("1.0"));
        IntegerFormat fraction = format(b -> b.allowIntegralDecimals(true).maxFractionDigits(1));
        syntax(Reason.CHARACTER, 3, () -> fraction.readBigInteger("1.00"));
        assertEquals(1, fraction.readLong("1.0"));
        // Without integral decimals the bound is judged first, as the grammar's.
        syntax(Reason.CHARACTER, 3, () -> format(b -> b.maxFractionDigits(1)).readLong("1.00"));
        syntax(Reason.DECIMAL, 1, () -> format(b -> b.maxFractionDigits(1)).readLong("1.0"));
        assertThrows(IllegalArgumentException.class, () -> format(b -> b.maxIntegerDigits(1)
                .maxDecimalIntegerDigits(2)), "a bound above the one it narrows makes no grammar");
        assertThrows(IllegalArgumentException.class, () -> format(b -> b.maxFractionDigits(0)));
        assertThrows(IllegalArgumentException.class, () -> format(b -> b.maxDecimalIntegerDigits(1_025)));
    }

    @Test
    void noneChangesAWrite() {
        IntegerFormat all = format(b -> b.allowLeadingPoint(true).allowSpecialValues(true).refuseExponent(true)
                .maxDecimalIntegerDigits(1).maxFractionDigits(1).allowIntegralDecimals(true));
        StringBuilder sink = new StringBuilder();
        all.write(sink, 1000);
        all.write(sink.append(' '), BigInteger.valueOf(-123456789));
        all.writeUnsigned(sink.append(' '), -1L);
        assertEquals("1000 -123456789 18446744073709551615", sink.toString());
        assertTrue(all.isWritable(123456789L));
    }
}
