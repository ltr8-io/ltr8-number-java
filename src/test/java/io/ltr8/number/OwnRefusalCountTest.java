package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.number.NumberConstraintException.Constraint;
import java.math.BigDecimal;
import java.math.BigInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * The library's own length refusal holds the count, in code points, beside its bound: of the text read, or of the
 * text a write would have written. It is -1, none, of any other constraint, and of a {@code MAX_LENGTH} where the text
 * is within the bound and an integer written out broke it.
 */
class OwnRefusalCountTest {

    /** A character past the Basic Multilingual Plane: one code point of two units. */
    private static final String WIDE = "\uD83D\uDE00";

    private static NumberConstraintException refused(Executable call) {
        return assertThrows(NumberConstraintException.class, call);
    }

    private static void held(NumberConstraintException refused, Constraint constraint, long count, long bound) {
        assertEquals(constraint, refused.constraint());
        assertEquals(count, refused.count(), "the count");
        assertEquals(bound, refused.bound(), "the bound");
    }

    @Test
    void aReadRefusedForItsLengthHoldsTheTextsCount() {
        IntegerFormat integers = IntegerFormat.builder().build();
        held(refused(() -> integers.readBigInteger("1".repeat(129))), Constraint.MAX_LENGTH, 129, 128);
        held(refused(() -> integers.readLong("1".repeat(200))), Constraint.MAX_LENGTH, 200, 128);
        String framed = "[" + "2".repeat(130) + "]";
        held(refused(() -> integers.readBigInteger(framed, 1, framed.length() - 1)), Constraint.MAX_LENGTH, 130, 128);
        IntegerFormat least = IntegerFormat.builder().minLength(3).build();
        // Two units and one code point: counted one.
        held(refused(() -> least.readLong(WIDE)), Constraint.MIN_LENGTH, 1, 3);
        held(refused(() -> least.readLong("12")), Constraint.MIN_LENGTH, 2, 3);
        IntegerFormat narrow = IntegerFormat.builder().maxLength(3).build();
        held(refused(() -> narrow.readInt("1" + WIDE + WIDE + WIDE)), Constraint.MAX_LENGTH, 4, 3);

        held(refused(() -> DecimalFormat.builder().maxLength(4).build().readBigDecimal("1.2345")),
                Constraint.MAX_LENGTH, 6, 4);
        held(refused(() -> FloatFormat.builder().maxLength(2).build().readDouble("1.5")), Constraint.MAX_LENGTH, 3, 2);
        held(refused(() -> RationalFormat.builder().minLength(4).build().readRational("1/2")),
                Constraint.MIN_LENGTH, 3, 4);
        held(refused(() -> ComplexFormat.builder().maxLength(3).build().readComplex("1+2i")),
                Constraint.MAX_LENGTH, 4, 3);
        held(refused(() -> NumberGrammar.JSON.parse("9".repeat(129))), Constraint.MAX_LENGTH, 129, 128);
    }

    @Test
    void anIntegerWrittenOutPastTheBoundHoldsNoCount() {
        IntegerFormat integral = IntegerFormat.builder().allowIntegralDecimals(true).build();
        held(refused(() -> integral.readBigInteger("1e128")), Constraint.MAX_LENGTH, -1, 128);
        held(refused(() -> integral.readString("-1e128")), Constraint.MAX_LENGTH, -1, 128);
        // A text past the bound is counted, whatever its value.
        held(refused(() -> integral.readBigInteger("1".repeat(129) + "e5")), Constraint.MAX_LENGTH, 131, 128);
        IntegerFormat nine = IntegerFormat.builder().allowIntegralDecimals(true).maxLength(9).build();
        held(refused(() -> nine.readBigInteger("1e9")), Constraint.MAX_LENGTH, -1, 9);
        held(refused(() -> nine.readBigInteger("1e9999999")), Constraint.MAX_LENGTH, -1, 9);
        held(refused(() -> nine.readBigInteger("1e99999999")), Constraint.MAX_LENGTH, 10, 9);
    }

    @Test
    void aWriteRefusedForItsLengthHoldsTheCountOfTheTextItWouldHaveWritten() {
        StringBuilder sink = new StringBuilder("kept");
        held(refused(() -> IntegerFormat.builder().maxLength(5).build().write(sink, -12345)),
                Constraint.MAX_LENGTH, 6, 5);
        held(refused(() -> IntegerFormat.builder().build().write(sink, BigInteger.TEN.pow(155))),
                Constraint.MAX_LENGTH, 156, 128);
        held(refused(() -> IntegerFormat.builder().minLength(3).build().write(sink, 7)), Constraint.MIN_LENGTH, 1, 3);
        held(refused(() -> IntegerFormat.builder().maxLength(19).build().writeUnsigned(sink, -1L)),
                Constraint.MAX_LENGTH, 20, 19);
        held(refused(() -> IntegerFormat.builder().maxLength(2).build().write(sink, "123")),
                Constraint.MAX_LENGTH, 3, 2);
        held(refused(() -> DecimalFormat.builder().maxLength(3).build().write(sink, new BigDecimal("-1.50"))),
                Constraint.MAX_LENGTH, 5, 3);
        held(refused(() -> FloatFormat.builder().maxLength(2).build().write(sink, 0.25)), Constraint.MAX_LENGTH, 4, 2);
        held(refused(() -> RationalFormat.builder().maxLength(2).build().write(sink, 1, 3)),
                Constraint.MAX_LENGTH, 3, 2);
        held(refused(() -> ComplexFormat.builder().maxLength(3).build().write(sink, 1, -2)),
                Constraint.MAX_LENGTH, 4, 3);
        assertEquals("kept", sink.toString(), "a refused write appends nothing");
    }

    @Test
    void everyOtherConstraintHoldsNoCount() {
        held(refused(() -> IntegerFormat.builder().min(0).build().readLong("-1")), Constraint.MIN, -1, -1);
        held(refused(() -> IntegerFormat.builder().multipleOf(2).build().write(new StringBuilder(), 3)),
                Constraint.MULTIPLE_OF, -1, -1);
        NumberConstraintException size = refused(() -> IntegerFormat.builder().size(IntegerSize.signed(8)).build()
                .readLong("128"));
        held(size, Constraint.SIZE, -1, 8);
        held(refused(() -> FloatFormat.builder().build().readDouble("1e999")), Constraint.REFUSE_OVERFLOW, -1, -1);
        held(refused(() -> DecimalWriter.builder().maxIntegerDigits(1).build().write(new BigDecimal("10"))),
                Constraint.MAX_INTEGER_DIGITS, -1, 1);
    }
}
