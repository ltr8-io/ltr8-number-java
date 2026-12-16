package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
        assertEquals("+.inf", NumberForms.floatToken(Float.POSITIVE_INFINITY));
        assertEquals("-.inf", NumberForms.floatToken(Float.NEGATIVE_INFINITY));
        assertEquals("0.1", NumberForms.floatToken(0.1f));
        assertEquals("3.4028235E38", NumberForms.floatToken(Float.MAX_VALUE));
        assertEquals("-1.4E-45", NumberForms.floatToken(-Float.MIN_VALUE));
        for (float value : List.of(0.1f, Float.MAX_VALUE, -Float.MIN_VALUE)) {
            assertEquals(Float.floatToIntBits(value),
                    Float.floatToIntBits(JSON.parseBinary32(NumberForms.floatToken(value))));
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
