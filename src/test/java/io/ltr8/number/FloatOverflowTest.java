package io.ltr8.number;

import static io.ltr8.number.FormatWriteTest.refusal;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

/**
 * A {@link FloatFormat}'s answer to a finite text that rounds to an infinity, of ltr8-io/ltr8-number#89, and to a special
 * value, beside {@link FloatFormat.Builder#allowHexFloats}: a format reads an infinity only where
 * {@link FloatFormat.Builder#allowInfinity} admits one, and a hex float the same, since the format's one read takes a
 * hex float beside a {@code number}. So it is a read that holds the special values it admits, and none other: the
 * suite's {@code binary64} and {@code binary32} with {@code allow_special_values} where it admits both, and without it
 * where it admits neither. The suite's {@code hex-float} and {@code hex-float32}, which read none, are
 * {@link NumberParser}'s.
 */
class FloatOverflowTest {

    private static final List<String> TEXTS = List.of(".nan", ".inf", "-.inf", ".infinity", "1e999", "-1e999",
            "0x1p1024", "-0x1.fffffffffffff8p1023", "0x1.fffffffffffff7ffp1023", "0x.inf", "0x1p.inf", "+.inf");

    /** What a format of these switches, with hex floats, answers of {@code text}, by the rule and not by the code. */
    private static String expected(String text, boolean nan, boolean infinity, boolean refuse) {
        return switch (text) {
            case ".nan" -> nan ? "value NaN" : "syntax NAN 0";
            case ".inf", ".infinity" -> infinity ? "value Infinity" : "syntax INFINITY 0";
            case "-.inf" -> infinity ? "value -Infinity" : "syntax INFINITY 0";
            case "1e999", "0x1p1024" -> infinity && !refuse ? "value Infinity" : "constraint REFUSE_OVERFLOW -1";
            case "-1e999", "-0x1.fffffffffffff8p1023" -> infinity && !refuse ? "value -Infinity"
                    : "constraint REFUSE_OVERFLOW -1";
            case "0x1.fffffffffffff7ffp1023" -> "value " + Double.MAX_VALUE;
            case "0x.inf" -> "syntax CHARACTER 3";
            case "0x1p.inf" -> "syntax CHARACTER 4";
            case "+.inf" -> "syntax CHARACTER 0";
            default -> throw new AssertionError(text);
        };
    }

    private static String read(FloatFormat format, String text) {
        String ranged = "[" + text + "]";
        try {
            double value = format.readDouble(ranged, 1, ranged.length() - 1);
            assertEquals(OptionalDouble.of(value), format.tryReadDouble(text), text);
            assertEquals(true, format.isValid(text), text);
            assertEquals(text, format.readString(text), text);
            return "value " + value;
        } catch (NumberSyntaxException e) {
            assertEquals(OptionalDouble.empty(), format.tryReadDouble(text), text);
            assertEquals(false, format.isValid(text), text);
            return "syntax " + e.reason() + " " + (e.index() - 1);
        } catch (NumberParserException e) {
            assertEquals(OptionalDouble.empty(), format.tryReadDouble(text), text);
            assertEquals(false, format.isValid(text), text);
            return refusal(e);
        }
    }

    @Test
    void aFormatReadsAnInfinityOnlyWhereItAdmitsOneAndAHexFloatTheSame() {
        for (boolean nan : new boolean[] {false, true}) {
            for (boolean infinity : new boolean[] {false, true}) {
                for (boolean refuse : new boolean[] {false, true}) {
                    FloatFormat format = FloatFormat.builder().allowHexFloats(true).allowNan(nan)
                            .allowInfinity(infinity).refuseOverflow(refuse).build();
                    for (String text : TEXTS) {
                        assertEquals(expected(text, nan, infinity, refuse), read(format, text),
                                () -> text + " nan " + nan + " infinity " + infinity + " refuse " + refuse);
                    }
                }
            }
        }
    }

    /** A binary32's range ends sooner, for a decimal and a hex float alike, and the same rule holds there. */
    @Test
    void aBinary32IsHeldToItsOwnRange() {
        for (boolean infinity : new boolean[] {false, true}) {
            FloatFormat format = FloatFormat.builder().width(FloatFormat.Width.BINARY32).allowHexFloats(true)
                    .allowInfinity(infinity).build();
            String over = infinity ? "value Infinity" : "constraint REFUSE_OVERFLOW -1";
            assertEquals(over, read(format, "1e39"));
            assertEquals(over, read(format, "0x1.ffffffp127"));
            assertEquals("value " + (double) Float.MAX_VALUE, read(format, "0x1.fffffefffp127"));
            assertEquals("value " + (double) Float.MAX_VALUE, read(format, "3.4028235e38"));
        }
    }

    /** The length, the form, the overflow, then the bounds: a {@code max} is reached only where an infinity is read. */
    @Test
    void anOverflowIsJudgedAfterTheFormAndBeforeTheBounds() {
        FloatFormat.Builder bounded = FloatFormat.builder().allowHexFloats(true).max(10);
        assertEquals("constraint REFUSE_OVERFLOW -1", read(bounded.build(), "1e999"));
        assertEquals("constraint REFUSE_OVERFLOW -1", read(bounded.build(), "0x1p1100"));
        assertEquals("constraint REFUSE_OVERFLOW -1", read(bounded.build(), "-1e999"));
        FloatFormat infinite = bounded.allowInfinity(true).build();
        assertEquals("constraint MAX -1", read(infinite, "1e999"));
        assertEquals("constraint MAX -1", read(infinite, "0x1p1100"));
        assertEquals("value -Infinity", read(infinite, "-1e999"), "a max holds one side alone");
        FloatFormat refusing = bounded.refuseOverflow(true).build();
        assertEquals("constraint REFUSE_OVERFLOW -1", read(refusing, "1e999"));
        assertEquals("constraint REFUSE_OVERFLOW -1", read(refusing, "-0x1p1100"));
        assertEquals("constraint MAX_LENGTH 4", read(FloatFormat.builder().maxLength(4).build(), "1e999"));
        assertEquals("syntax CHARACTER 4", read(FloatFormat.builder().build(), "1e99x"));
    }
}
