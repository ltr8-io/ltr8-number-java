package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * A read's refusal is handed the format that refused, after the text and its range, so a caller's refusal reads the
 * options back from it. Every index counts from the start of the text, and not from the start of the range; a length
 * is handed the range's count of code points and the bound in force.
 */
class ReadRefusalHandedTheFormatTest {

    /** What a read's refusal was handed, beside the format. */
    private record Handed(String kind, Enum<?> which, List<Long> figures) {
    }

    private static final class Refused extends RuntimeException {
        Refused() {
            super(null, null, false, false);
        }
    }

    /** A refusal that records what it is handed, and the format. */
    private static final class Recording implements ReadRefusal {

        NumberFormat format;
        Handed handed;

        private RuntimeException record(NumberFormat format, String kind, Enum<?> which, Long... figures) {
            this.format = format;
            this.handed = new Handed(kind, which, List.of(figures));
            return new Refused();
        }

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, NumberFormat format, Reason reason,
                int index) {
            return record(format, "syntax", reason, (long) index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, NumberFormat format, Constraint constraint,
                long count, long bound) {
            return record(format, "length", constraint, count, bound);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, NumberFormat format,
                Constraint constraint) {
            return record(format, "constraint", constraint);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, NumberFormat format, Limit limit,
                long bound, int index) {
            return record(format, "limit", limit, bound, (long) index);
        }
    }

    /** What {@code read} hands {@code refusal}, which the format {@code format} was given. */
    private static Handed handed(Recording refusal, NumberFormat format, Runnable read) {
        refusal.format = null;
        refusal.handed = null;
        assertThrows(Refused.class, read::run);
        assertSame(format, refusal.format, "the refusal is handed the format that refused");
        return refusal.handed;
    }

    @Test
    void anIntegerFormatsRefusalIsHandedTheFormatAndIndicesFromTheTextsStart() {
        Recording refusal = new Recording();
        IntegerFormat format = IntegerFormat.builder().min(0).max(100).maxLength(4).readRefusal(refusal).build();
        assertEquals(new Handed("syntax", Reason.CHARACTER, List.of(2L)),
                handed(refusal, format, () -> format.readLong("[1x]", 1, 3)));
        assertEquals(new Handed("length", Constraint.MAX_LENGTH, List.of(5L, 4L)),
                handed(refusal, format, () -> format.readLong("[12345]", 1, 6)));
        assertEquals(new Handed("constraint", Constraint.MAX, List.of()),
                handed(refusal, format, () -> format.readLong("[101]", 1, 4)));
        IntegerFormat wide = IntegerFormat.builder().readRefusal(refusal).build();
        assertEquals(new Handed("limit", Limit.RANGE, List.of(127L, 1L)),
                handed(refusal, wide, () -> wide.readByte("[128]", 1, 4)));
        // A length counts code points: a character past the Basic Multilingual Plane is one, of two units.
        assertEquals(new Handed("length", Constraint.MAX_LENGTH, List.of(5L, 4L)),
                handed(refusal, format, () -> format.readLong("[1234\uD835\uDFD9]", 1, 7)));
        assertEquals(new Handed("length", Constraint.MAX_LENGTH, List.of(129L, 128L)),
                handed(refusal, wide, () -> wide.readString("1".repeat(129))), "the default bound in force");
        assertEquals(new Handed("syntax", Reason.CHARACTER, List.of(3L)),
                handed(refusal, wide, () -> wide.readBigInteger("[12-]", 1, 4)));
    }

    @Test
    void eachOtherFormatsRefusalIsHandedTheFormatAndIndicesFromTheTextsStart() {
        Recording refusal = new Recording();
        DecimalFormat decimals = DecimalFormat.builder().minLength(3).readRefusal(refusal).build();
        assertEquals(new Handed("syntax", Reason.CHARACTER, List.of(3L)),
                handed(refusal, decimals, () -> decimals.readBigDecimal("[1.x]", 1, 4)));
        assertEquals(new Handed("length", Constraint.MIN_LENGTH, List.of(2L, 3L)),
                handed(refusal, decimals, () -> decimals.readBigDecimal("[.5]", 1, 3)));
        assertEquals("limit", handed(refusal, decimals, () -> decimals.readBigDecimal("[1e9999]", 1, 7)).kind());
        FloatFormat floats = FloatFormat.builder().max(1).readRefusal(refusal).build();
        assertEquals(new Handed("constraint", Constraint.MAX, List.of()),
                handed(refusal, floats, () -> floats.readDouble("[1.5]", 1, 4)));
        assertEquals(new Handed("syntax", Reason.CHARACTER, List.of(2L)),
                handed(refusal, floats, () -> floats.readDouble("[1x]", 1, 3)));
        FloatFormat binary64 = FloatFormat.builder().readRefusal(refusal).build();
        assertEquals(new Handed("limit", Limit.WIDTH, List.of(32L, 1L)),
                handed(refusal, binary64, () -> binary64.readFloat("[0.1]", 1, 4)), "no float holds the double 0.1");
        RationalFormat rationals = RationalFormat.builder().max(RationalComplexFormatTest.r(1, 2)).readRefusal(refusal)
                .build();
        assertEquals(new Handed("constraint", Constraint.MAX, List.of()),
                handed(refusal, rationals, () -> rationals.readRational("[2/3]", 1, 4)));
        assertEquals(new Handed("syntax", Reason.CHARACTER, List.of(3L)),
                handed(refusal, rationals, () -> rationals.readRational("[1/0]", 1, 4)));
        ComplexFormat complexes = ComplexFormat.builder().maxLength(3).readRefusal(refusal).build();
        assertEquals(new Handed("length", Constraint.MAX_LENGTH, List.of(4L, 3L)),
                handed(refusal, complexes, () -> complexes.readComplex("[3+4i]", 1, 5)));
        ComplexFormat wide = ComplexFormat.builder().readRefusal(refusal).build();
        assertEquals(new Handed("syntax", Reason.CHARACTER, List.of(3L)),
                handed(refusal, wide, () -> wide.readComplex("[3+xi]", 1, 5)));
        Function<String, Handed> exponent = text -> handed(refusal, wide, () -> wide.readComplex(text));
        assertEquals(Limit.EXPONENT, exponent.apply("1e9999+1i").which());
        // A real part alone is refused as the part of a complex number with a unit is, the format handed.
        assertEquals(Limit.EXPONENT, exponent.apply("1e9999").which());
        assertEquals(new Handed("syntax", Reason.END, List.of(3L)),
                handed(refusal, wide, () -> wide.readComplex("[1.]", 1, 3)));
        assertEquals(new Handed("length", Constraint.MAX_LENGTH, List.of(4L, 3L)),
                handed(refusal, complexes, () -> complexes.readComplex("[1234]", 1, 5)));
        ComplexFormat integers = ComplexFormat.builder().component(ComplexFormat.Component.INTEGER)
                .readRefusal(refusal).build();
        assertEquals(new Handed("syntax", Reason.DECIMAL, List.of(2L)),
                handed(refusal, integers, () -> integers.readComplex("[1.5]", 1, 4)));
        FloatFormat none = FloatFormat.builder().readRefusal(refusal).build();
        assertEquals(new Handed("syntax", Reason.INFINITY, List.of(1L)),
                handed(refusal, none, () -> none.readDouble("[-.inf]", 1, 6)), "at the number's start, its sign");
        assertEquals(new Handed("syntax", Reason.NAN, List.of(1L)),
                handed(refusal, none, () -> none.readDouble("[.nan]", 1, 5)));
    }
}
