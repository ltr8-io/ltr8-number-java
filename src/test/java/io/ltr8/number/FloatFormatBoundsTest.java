package io.ltr8.number;

import static io.ltr8.number.FormatWriteTest.refusal;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * A {@link FloatFormat}'s bounds at build, as the hub's README states them in A float's bound and The options: each
 * side one bound or none, each bound within the size of a bound, each rounded once to the width, and two bounds ordered
 * as they round; and the overflow judged before them.
 */
class FloatFormatBoundsTest {

    private static String built(Supplier<FloatFormat> build) {
        try {
            build.get();
            return "built";
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
    }

    private static String read(FloatFormat format, String text) {
        try {
            Object value = format.width() == FloatFormat.Width.BINARY32 ? (Object) format.readFloat(text)
                    : (Object) format.readDouble(text);
            return "value " + value;
        } catch (NumberParserException e) {
            return refusal(e);
        }
    }

    @Test
    void aSidesTwoBoundsAreRefused() {
        // Each bound is named as it was given, a double or a decimal, as the other formats name theirs.
        assertEquals("min 0.0 and exclusiveMin -1.0 are both set, and a lower bound is one or the other",
                built(() -> FloatFormat.builder().min(0).exclusiveMin(-1).build()));
        assertEquals("max 10 and exclusiveMax 11.0 are both set, and an upper bound is one or the other",
                built(() -> FloatFormat.builder().max(new BigDecimal("10")).exclusiveMax(11).build()));
        assertEquals("min 1E-400 and exclusiveMin 0.5 are both set, and a lower bound is one or the other",
                built(() -> FloatFormat.builder().min(new BigDecimal("1e-400")).exclusiveMin(new BigDecimal("0.5"))
                        .build()));
        assertEquals("built", built(() -> FloatFormat.builder().min(0).exclusiveMax(1).build()));
        assertEquals("built", built(() -> FloatFormat.builder().exclusiveMin(0).max(1).build()));
    }

    /** The size of a bound is judged on the decimal given, before it is rounded, so a zero of a vast exponent is refused. */
    @Test
    void aBoundPastTheSizeOfABoundIsRefused() {
        String size = " digits and the exponent %s, and an option has at most 1024 and one of -8192 to 8192";
        for (String bound : List.of("0e8193", "0e-8193", "-1e-8193", "-1.0e-8192")) {
            BigDecimal decimal = new BigDecimal(bound);
            String figures = decimal.precision() + size.formatted(-(long) decimal.scale());
            assertEquals("min has " + figures, built(() -> FloatFormat.builder().min(decimal).build()), bound);
            assertEquals("exclusiveMin has " + figures, built(() -> FloatFormat.builder().exclusiveMin(decimal).build()),
                    bound);
            assertEquals("max has " + figures, built(() -> FloatFormat.builder().max(decimal).build()), bound);
            assertEquals("exclusiveMax has " + figures, built(() -> FloatFormat.builder().exclusiveMax(decimal).build()),
                    bound);
        }
        BigDecimal wide = new BigDecimal("1." + "0".repeat(1_024));
        assertEquals("max has 1025" + size.formatted(-1_024), built(() -> FloatFormat.builder().max(wide).build()));
        for (String bound : List.of("0e8192", "0e-8192", "1e-8192", "-1e-8192", "1." + "0".repeat(1_023))) {
            assertEquals("built", built(() -> FloatFormat.builder().max(new BigDecimal(bound)).build()), bound);
        }
        // 1e-8192 rounds to a zero, which the zero read is, and which is not below itself.
        assertEquals("value 0.0", read(FloatFormat.builder().max(new BigDecimal("1e-8192")).build(), "1e-400"));
        assertEquals("constraint EXCLUSIVE_MAX -1", read(FloatFormat.builder().exclusiveMax(new BigDecimal("1e-8192"))
                .build(), "0"));
    }

    @Test
    void aBoundThatRoundsToAnInfinityIsRefused() {
        assertEquals("max rounds to an infinity, past the greatest finite binary64",
                built(() -> FloatFormat.builder().max(new BigDecimal("1e8192")).build()));
        assertEquals("exclusiveMin rounds to an infinity, past the greatest finite binary32",
                built(() -> FloatFormat.builder().width(FloatFormat.Width.BINARY32)
                        .exclusiveMin(new BigDecimal("-3.4028236e38")).build()));
        assertEquals("built", built(() -> FloatFormat.builder().width(FloatFormat.Width.BINARY32)
                .exclusiveMin(new BigDecimal("-3.4028235677973366e38")).build()));
    }

    /**
     * A bound is rounded to binary32 once, from its decimal: {@code 1.000000059604644775390625000001} is just past the
     * point halfway from 1 to the {@code float} above, so it rounds to that {@code float}, where through a {@code double}
     * it would be the halfway point itself, which goes to the even one, 1. Each side is held, inclusive and exclusive.
     */
    @Test
    void aBinary32BoundIsRoundedOnceOnEitherSide() {
        BigDecimal past = new BigDecimal("1.000000059604644775390625000001");
        FloatFormat.Builder b32 = FloatFormat.builder().width(FloatFormat.Width.BINARY32);
        assertEquals("constraint MIN -1", read(b32.min(past).build(), "1"));
        assertEquals("value 1.0000001", read(FloatFormat.builder().width(FloatFormat.Width.BINARY32).min(past).build(),
                "1.0000001"));
        FloatFormat above = FloatFormat.builder().width(FloatFormat.Width.BINARY32).exclusiveMin(past).build();
        assertEquals("constraint EXCLUSIVE_MIN -1", read(above, "1.0000001"));
        assertEquals("value 1.0000002", read(above, "1.0000002"));
        assertEquals("value 1.0000001", read(FloatFormat.builder().width(FloatFormat.Width.BINARY32).max(past).build(),
                "1.0000001"));
        assertEquals("value 1.0", read(FloatFormat.builder().width(FloatFormat.Width.BINARY32).exclusiveMax(past)
                .build(), "1"));
        assertEquals("constraint EXCLUSIVE_MAX -1", read(FloatFormat.builder().width(FloatFormat.Width.BINARY32)
                .exclusiveMax(past).build(), "1.0000001"));
    }

    /** Point 5 of A float's bound: {@code min} above {@code max} that round to one float make a format that reads it. */
    @Test
    void twoBoundsAreOrderedAsTheyRound() {
        BigDecimal above = new BigDecimal("1.00000000000000000002");
        BigDecimal below = new BigDecimal("1.00000000000000000001");
        for (FloatFormat.Width width : FloatFormat.Width.values()) {
            FloatFormat one = FloatFormat.builder().width(width).min(above).max(below).build();
            assertEquals("value 1.0", read(one, "1"), width.toString());
            assertEquals("value 1.0", read(one, "1.00000000000000000003"), width.toString());
            assertEquals("constraint MAX -1", read(one, "1.1"), width.toString());
            assertEquals("constraint MIN -1", read(one, "0.9"), width.toString());
        }
        assertEquals("the bounds leave no value of binary64 between them, once rounded to it",
                built(() -> FloatFormat.builder().min(new BigDecimal("1.0000000000000003")).max(new BigDecimal(
                        "1.0000000000000001")).build()));
        assertEquals("built", built(() -> FloatFormat.builder().width(FloatFormat.Width.BINARY32)
                .min(new BigDecimal("1.0000000000000003")).max(new BigDecimal("1.0000000000000001")).build()));
    }

    /**
     * Point 4 of A float's bound: the overflow comes before the bounds, so a text past the greatest float is refused as the
     * overflow under an {@code exclusiveMin} of the greatest finite float, where no infinity is read, and read as the
     * infinity, which is beyond it, where one is.
     */
    @Test
    void theOverflowComesBeforeAnExclusiveMinAtTheGreatestFloat() {
        for (FloatFormat.Width width : FloatFormat.Width.values()) {
            boolean b32 = width == FloatFormat.Width.BINARY32;
            BigDecimal greatest = new BigDecimal(b32 ? Float.MAX_VALUE : Double.MAX_VALUE);
            String infinity = "value " + (b32 ? Float.POSITIVE_INFINITY : Double.POSITIVE_INFINITY);
            String overflow = "constraint REFUSE_OVERFLOW -1";
            String hex = b32 ? "0x1p128" : "0x1p1024";
            FloatFormat.Builder above = FloatFormat.builder().width(width).allowHexFloats(true).exclusiveMin(greatest);
            FloatFormat finite = above.build();
            assertEquals(overflow, read(finite, "1e999"), width.toString());
            assertEquals(overflow, read(finite, hex), width.toString());
            assertEquals("constraint EXCLUSIVE_MIN -1", read(finite, b32 ? "3.4028235e38" : "1.7976931348623157e308"),
                    width.toString());
            FloatFormat infinite = above.allowInfinity(true).build();
            assertEquals(infinity, read(infinite, "1e999"), width.toString());
            assertEquals(infinity, read(infinite, hex), width.toString());
            assertEquals(infinity, read(infinite, ".inf"), width.toString());
            assertEquals(overflow, read(above.refuseOverflow(true).build(), "1e999"), width.toString());
            FloatFormat below = FloatFormat.builder().width(width).allowHexFloats(true).exclusiveMax(greatest.negate())
                    .build();
            assertEquals(overflow, read(below, "-1e999"), width.toString());
            assertEquals(overflow, read(below, "-" + hex), width.toString());
        }
    }
}
