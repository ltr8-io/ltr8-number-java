package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

/**
 * A float format reads a {@code BigDecimal}, the exact decimal of the value of its width a text rounds to, and writes
 * one that a value of its width holds exactly, by that value and not its scale; NaN and the infinities, which no
 * {@code BigDecimal} holds, are refused as the syntax {@code SPECIAL_VALUE} at the number's start, where the format
 * reads them, and as {@code NAN} or {@code INFINITY} at the number's start where it does not, as for any read.
 */
class FloatFormatDecimalTest {

    private static final FloatFormat BINARY64 = FloatFormat.STANDARD;
    private static final FloatFormat BINARY32 = FloatFormat.builder().width(FloatFormat.Width.BINARY32).build();

    private static String written(FloatFormat format, BigDecimal value) {
        StringBuilder sink = new StringBuilder();
        format.write(sink, value);
        return sink.toString();
    }

    @Test
    void aReadAnswersTheExactDecimalOfTheValueOfItsWidth() {
        assertEquals(new BigDecimal(0.1), BINARY64.readBigDecimal("0.1"));
        assertEquals("0.1000000000000000055511151231257827021181583404541015625",
                BINARY64.readBigDecimal("0.1").toPlainString());
        assertEquals(new BigDecimal((double) 0.1f), BINARY32.readBigDecimal("0.1"));
        assertEquals(new BigDecimal("100"), BINARY64.readBigDecimal("1e2"), "an integral value of scale 0");
        assertEquals(BigDecimal.ZERO, BINARY64.readBigDecimal("-0.0"), "no BigDecimal is a negative zero");
        assertEquals(new BigDecimal("0.5"), BINARY64.readBigDecimal("[0.50]", 1, 5));
        assertEquals(Optional.of(new BigDecimal("0.5")), BINARY64.tryReadBigDecimal("0.50"));
        assertEquals(Optional.empty(), BINARY64.tryReadBigDecimal("x"));
        FloatFormat bounded = FloatFormat.builder().max(1).build();
        assertEquals(Constraint.MAX, assertThrows(NumberConstraintException.class,
                () -> bounded.readBigDecimal("1.5")).constraint());
        assertEquals(Optional.empty(), bounded.tryReadBigDecimal("1.5"));
    }

    @Test
    void aReadRefusesNanAndTheInfinitiesWhichNoDecimalHolds() {
        FloatFormat specials = FloatFormat.builder().allowNan(true).allowInfinity(true).build();
        for (String text : new String[] {".nan", ".inf", "-.inf"}) {
            String ranged = "[" + text + "]";
            NumberSyntaxException e = assertThrows(NumberSyntaxException.class,
                    () -> specials.readBigDecimal(ranged, 1, ranged.length() - 1), text);
            assertEquals(Reason.SPECIAL_VALUE, e.reason(), text);
            assertEquals(1, e.index(), "the number's start, from the text's start: " + text);
            assertEquals(Optional.empty(), specials.tryReadBigDecimal(text), text);
        }
        assertTrue(specials.isValid(".nan"), "the format reads it, as a double");
        // A format that does not read the value refuses it as it does for any read.
        assertEquals(FormatWriteTest.refusal(assertThrows(NumberParserException.class,
                () -> specials.readDouble("+.infinity"))), FormatWriteTest.refusal(assertThrows(
                NumberParserException.class, () -> specials.readBigDecimal("+.infinity"))));
        for (FloatFormat refusing : new FloatFormat[] {FloatFormat.STANDARD,
                FloatFormat.builder().allowInfinity(true).build()}) {
            assertEquals(FormatWriteTest.refusal(assertThrows(NumberParserException.class,
                    () -> refusing.readDouble("[.nan]", 1, 5))), FormatWriteTest.refusal(assertThrows(
                    NumberParserException.class, () -> refusing.readBigDecimal("[.nan]", 1, 5))));
        }
        assertEquals(Reason.INFINITY, assertThrows(NumberSyntaxException.class,
                () -> FloatFormat.STANDARD.readBigDecimal(".inf")).reason());
    }

    /** What {@code format}'s {@code readBigDecimal} of {@code text}, read as a range from 1, answers. */
    private static String decimal(FloatFormat format, String text) {
        String ranged = "[" + text + "]";
        try {
            String read = "read " + format.readBigDecimal(ranged, 1, ranged.length() - 1);
            assertTrue(format.tryReadBigDecimal(text).isPresent(), text);
            return read;
        } catch (NumberParserException e) {
            assertEquals(Optional.empty(), format.tryReadBigDecimal(text), text);
            return FormatWriteTest.refusal(e);
        }
    }

    /**
     * A finite text whose value at the width is an infinity, where {@code allowInfinity} is on and
     * {@code refuseOverflow} off, is read by the format as that infinity, and no {@code BigDecimal} holds it:
     * {@code SPECIAL_VALUE} at the number's start, as a special value's text the format reads. Without
     * {@code allowInfinity} it is refused {@code REFUSE_OVERFLOW}, as a format that reads no infinity answers none. A
     * special value the format does not read is {@code NAN} or {@code INFINITY} at the number's start, as for any read.
     */
    @Test
    void aValueAtTheWidthThatNoDecimalHoldsIsASpecialValueWhateverItsText() {
        String[] texts = {"1e999", "-1e999", ".nan", ".inf", "-.inf"};
        Object[][] cases = {
            {FloatFormat.STANDARD, "constraint REFUSE_OVERFLOW -1", "constraint REFUSE_OVERFLOW -1", "syntax NAN 1",
                "syntax INFINITY 1", "syntax INFINITY 1"},
            {FloatFormat.builder().allowNan(true).build(), "constraint REFUSE_OVERFLOW -1",
                "constraint REFUSE_OVERFLOW -1", "syntax SPECIAL_VALUE 1", "syntax INFINITY 1", "syntax INFINITY 1"},
            {FloatFormat.builder().allowInfinity(true).build(), "syntax SPECIAL_VALUE 1", "syntax SPECIAL_VALUE 1",
                "syntax NAN 1", "syntax SPECIAL_VALUE 1", "syntax SPECIAL_VALUE 1"},
            {FloatFormat.builder().allowNan(true).allowInfinity(true).build(), "syntax SPECIAL_VALUE 1",
                "syntax SPECIAL_VALUE 1", "syntax SPECIAL_VALUE 1", "syntax SPECIAL_VALUE 1",
                "syntax SPECIAL_VALUE 1"},
            {FloatFormat.builder().refuseOverflow(true).build(), "constraint REFUSE_OVERFLOW -1",
                "constraint REFUSE_OVERFLOW -1", "syntax NAN 1", "syntax INFINITY 1", "syntax INFINITY 1"},
            {FloatFormat.builder().allowNan(true).allowInfinity(true).refuseOverflow(true).build(),
                "constraint REFUSE_OVERFLOW -1", "constraint REFUSE_OVERFLOW -1", "syntax SPECIAL_VALUE 1",
                "syntax SPECIAL_VALUE 1", "syntax SPECIAL_VALUE 1"}};
        for (Object[] each : cases) {
            FloatFormat format = (FloatFormat) each[0];
            for (int i = 0; i < texts.length; i++) {
                assertEquals(each[i + 1], decimal(format, texts[i]), texts[i]);
            }
        }
        // Under binary32 the width's range ends sooner: 1e39 is an infinity of it.
        assertEquals("constraint REFUSE_OVERFLOW -1", decimal(BINARY32, "1e39"));
        assertEquals("syntax SPECIAL_VALUE 1", decimal(FloatFormat.builder().width(FloatFormat.Width.BINARY32)
                .allowInfinity(true).build(), "1e39"));
        assertTrue(decimal(BINARY64, "1e39").startsWith("read "));
        // The check is of the format's own type, which holds the infinity where the format reads one.
        assertFalse(FloatFormat.STANDARD.isValid("1e999"));
        assertTrue(FloatFormat.builder().allowInfinity(true).build().isValid("1e999"));
    }

    @Test
    void aWriteWritesADecimalItsWidthHoldsAsThatValueIsWritten() {
        assertEquals("0.5", written(BINARY64, new BigDecimal("0.50")), "by its value, not its scale");
        assertEquals("0.1", written(BINARY64, new BigDecimal(0.1)));
        assertEquals("0", written(BINARY64, new BigDecimal("0.000")));
        assertEquals("1e+21", written(BINARY64, new BigDecimal("1e21")));
        assertEquals("0.1", written(BINARY32, new BigDecimal((double) 0.1f)));
        assertEquals("16777216", written(BINARY32, new BigDecimal("16777216")));
        assertEquals(NumberTextException.Reason.WIDTH, assertThrows(NumberTextException.class,
                () -> written(BINARY32, new BigDecimal("16777217"))).reason(), "past a float's 24 bits");
        for (String refused : new String[] {"0.1", "1e400", "-1e400", "1e-400", "1.00000000000000000001"}) {
            NumberTextException e = assertThrows(NumberTextException.class,
                    () -> written(BINARY64, new BigDecimal(refused)), refused);
            assertEquals(NumberTextException.Reason.WIDTH, e.reason());
            assertFalse(BINARY64.isWritable(new BigDecimal(refused)), refused);
        }
        assertEquals(NumberTextException.Reason.WIDTH, assertThrows(NumberTextException.class,
                () -> written(BINARY32, new BigDecimal(0.1))).reason());
        StringBuilder sink = new StringBuilder("x");
        assertThrows(NumberTextException.class, () -> BINARY64.write(sink, new BigDecimal("0.1")));
        assertEquals("x", sink.toString(), "a refused write appends nothing");
        assertThrows(NullPointerException.class, () -> BINARY64.write(new StringBuilder(), (BigDecimal) null));
        assertThrows(NullPointerException.class, () -> BINARY64.isWritable((BigDecimal) null));
    }

    @Test
    void aDecimalReadIsWrittenBackToTheSameValueAndADecimalWrittenIsReadBack() {
        SplittableRandom random = new SplittableRandom(99);
        for (int i = 0; i < 20_000; i++) {
            double d = Double.longBitsToDouble(random.nextLong());
            float f = Float.intBitsToFloat(random.nextInt());
            for (FloatFormat format : new FloatFormat[] {BINARY64, BINARY32}) {
                double value = format == BINARY32 ? f : d;
                if (!Double.isFinite(value)) {
                    continue;
                }
                BigDecimal exact = new BigDecimal(value);
                assertTrue(format.isWritable(exact), () -> exact.toString());
                String text = written(format, exact);
                assertEquals(0, format.readBigDecimal(text).compareTo(exact), text);
                assertEquals(exact, format.readBigDecimal(text), "the read's own scale: " + text);
                assertEquals(Double.doubleToRawLongBits(value == 0 ? 0.0 : value),
                        Double.doubleToRawLongBits(format.readDouble(text)), text);
            }
        }
    }
}
