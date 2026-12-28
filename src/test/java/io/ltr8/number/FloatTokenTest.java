package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * {@link NumberForms#floatToken} of a {@code Float} and of a finite {@code Double}; {@code HubVectorsTest} holds a
 * {@code Double}'s special values. Each finite value is one the other type's {@code toString} writes otherwise, so
 * neither branch passes for the other.
 */
class FloatTokenTest {

    private static final NumberParser JSON = NumberParser.builder(NumberGrammar.JSON).build();

    @Test
    void aFloatIsWrittenAsTheTextThatReadsBackToIt() {
        assertEquals(".nan", NumberForms.floatToken(Float.NaN));
        assertEquals(".inf", NumberForms.floatToken(Float.POSITIVE_INFINITY));
        assertEquals("-.inf", NumberForms.floatToken(Float.NEGATIVE_INFINITY));
        assertEquals("0.1", NumberForms.floatToken(0.1f));
        assertEquals("3.4028235E38", NumberForms.floatToken(Float.MAX_VALUE));
        assertEquals("-1.4E-45", NumberForms.floatToken(-Float.MIN_VALUE));
        for (float value : List.of(0.1f, Float.MAX_VALUE, -Float.MIN_VALUE)) {
            assertEquals(Float.floatToIntBits(value),
                    Float.floatToIntBits(JSON.parseBinary32(NumberForms.floatToken(value))));
        }
    }

    /**
     * The helper and {@link FloatFormat}'s write give one text of NaN and of each infinity, of a {@code Float} and a
     * {@code Double}, and a format that admits both special values and no plus sign reads each back; every other
     * {@code Number} that narrows to an infinity, a {@code BigDecimal}, a {@code BigInteger} or one of a caller's own
     * kind, is written the same (ltr8-io/ltr8-number#95).
     */
    @Test
    void theSpecialValuesAreWrittenAsAFormatWritesThemAndReadBack() {
        FloatFormat binary64 = FloatFormat.builder().allowNan(true).allowInfinity(true).build();
        FloatFormat binary32 = FloatFormat.builder().width(FloatFormat.Width.BINARY32).allowNan(true)
                .allowInfinity(true).build();
        for (double value : new double[] {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            StringBuilder wide = new StringBuilder();
            binary64.write(wide, value);
            StringBuilder narrow = new StringBuilder();
            binary32.write(narrow, (float) value);
            String token = NumberForms.floatToken(value);
            assertEquals(wide.toString(), token, "a Double " + value);
            assertEquals(narrow.toString(), NumberForms.floatToken((float) value), "a Float " + value);
            assertEquals(Double.doubleToLongBits(value), Double.doubleToLongBits(binary64.readDouble(token)), token);
            assertEquals(Float.floatToIntBits((float) value), Float.floatToIntBits(binary32.readFloat(token)), token);
        }
        assertEquals(List.of(".nan", ".inf", "-.inf"), List.of(NumberForms.floatToken(Double.NaN),
                NumberForms.floatToken(Double.POSITIVE_INFINITY), NumberForms.floatToken(Double.NEGATIVE_INFINITY)));
        BigInteger past = BigInteger.TWO.pow(1_024);
        Number own = new Number() {
            @Override
            public int intValue() {
                return Integer.MAX_VALUE;
            }

            @Override
            public long longValue() {
                return Long.MAX_VALUE;
            }

            @Override
            public float floatValue() {
                return Float.POSITIVE_INFINITY;
            }

            @Override
            public double doubleValue() {
                return Double.POSITIVE_INFINITY;
            }
        };
        for (Number positive : List.<Number>of(new BigDecimal("1e400"), past, own)) {
            assertEquals(".inf", NumberForms.floatToken(positive), positive.getClass().getSimpleName());
            assertEquals(Double.POSITIVE_INFINITY, binary64.readDouble(NumberForms.floatToken(positive)));
        }
        for (Number negative : List.<Number>of(new BigDecimal("-1e400"), past.negate())) {
            assertEquals("-.inf", NumberForms.floatToken(negative), negative.getClass().getSimpleName());
        }
    }

    @Test
    void aFiniteDoubleIsWrittenAsTheTextThatReadsBackToIt() {
        assertEquals("0.30000000000000004", NumberForms.floatToken(0.1 + 0.2));
        assertEquals("1.0E300", NumberForms.floatToken(1e300));
        assertEquals("-4.9E-324", NumberForms.floatToken(-Double.MIN_VALUE));
        for (double value : List.of(0.1 + 0.2, 1e300, -Double.MIN_VALUE)) {
            assertEquals(Double.doubleToLongBits(value),
                    Double.doubleToLongBits(JSON.parseDouble(NumberForms.floatToken(value))));
        }
    }
}
