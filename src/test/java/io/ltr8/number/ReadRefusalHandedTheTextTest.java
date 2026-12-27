package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.CharBuffer;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/**
 * A read's refusal is handed the very sequence the read was given, the same reference, with the range, so that a
 * caller may know its call by it; then the format that refused, of its own type, so a caller's refusal reads the
 * options back from it; then the bound broken, in its own type. Every index counts from the start of the text, and
 * not from the start of the range; a length is handed the range's count of code points and the bound in force.
 */
class ReadRefusalHandedTheTextTest {

    /** What a read's refusal was handed, beside the text and the format. */
    private record Handed(String kind, Enum<?> which, List<Object> figures) {
    }

    private static Handed handed(String kind, Enum<?> which, Object... figures) {
        return new Handed(kind, which, List.of(figures));
    }

    private static final class Refused extends RuntimeException {
        Refused() {
            super(null, null, false, false);
        }
    }

    /** A refusal of every format that records what it is handed. */
    private static final class Recording implements
            IntegerFormat.ReadRefusal, DecimalFormat.ReadRefusal, FloatFormat.ReadRefusal, RationalFormat.ReadRefusal,
                    ComplexFormat.ReadRefusal {

        CharSequence text;
        List<Integer> range;
        Object format;
        Handed handed;

        private RuntimeException record(CharSequence text, int from, int to, Object format, String kind,
                Enum<?> which, Object... figures) {
            this.text = text;
            this.range = List.of(from, to);
            this.format = format;
            this.handed = new Handed(kind, which, List.of(figures));
            return new Refused();
        }

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, IntegerFormat format, Reason reason,
                int index) {
            return record(text, from, to, format, "syntax", reason, (long) index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, IntegerFormat format, Constraint constraint,
                long count, long bound) {
            return record(text, from, to, format, "length", constraint, count, bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, IntegerFormat format, Constraint constraint,
                BigInteger bound) {
            return record(text, from, to, format, "bound", constraint, bound);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, IntegerFormat format, Limit limit,
                long bound) {
            return record(text, from, to, format, "limit", limit, bound);
        }

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DecimalFormat format, Reason reason,
                int index) {
            return record(text, from, to, format, "syntax", reason, (long) index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, DecimalFormat format, Constraint constraint,
                long count, long bound) {
            return record(text, from, to, format, "length", constraint, count, bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, DecimalFormat format, Constraint constraint,
                BigDecimal bound) {
            return record(text, from, to, format, "bound", constraint, bound);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, DecimalFormat format, Limit limit,
                long bound) {
            return record(text, from, to, format, "limit", limit, bound);
        }

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, FloatFormat format, Reason reason,
                int index) {
            return record(text, from, to, format, "syntax", reason, (long) index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, FloatFormat format, Constraint constraint,
                long count, long bound) {
            return record(text, from, to, format, "length", constraint, count, bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, FloatFormat format, Constraint constraint,
                double bound) {
            return record(text, from, to, format, "bound", constraint, bound);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, FloatFormat format,
                Constraint constraint) {
            return record(text, from, to, format, "constraint", constraint);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, FloatFormat format, Limit limit,
                long bound) {
            return record(text, from, to, format, "limit", limit, bound);
        }

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, RationalFormat format, Reason reason,
                int index) {
            return record(text, from, to, format, "syntax", reason, (long) index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, RationalFormat format,
                Constraint constraint,
                long count, long bound) {
            return record(text, from, to, format, "length", constraint, count, bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, RationalFormat format, Constraint constraint,
                Rational bound) {
            return record(text, from, to, format, "bound", constraint, bound);
        }

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, ComplexFormat format, Reason reason,
                int index) {
            return record(text, from, to, format, "syntax", reason, (long) index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, ComplexFormat format, Constraint constraint,
                long count, long bound) {
            return record(text, from, to, format, "length", constraint, count, bound);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, ComplexFormat format, Limit limit,
                long bound) {
            return record(text, from, to, format, "limit", limit, bound);
        }
    }

    /**
     * What {@code read} of {@code text}, {@code [from, to)} of it, hands {@code refusal}, which {@code format} was
     * given: the same sequence, the range, and the format.
     */
    private static Handed handed(Recording refusal, Object format, CharSequence text, int from, int to,
            Consumer<CharSequence> read) {
        refusal.text = null;
        refusal.format = null;
        refusal.handed = null;
        assertThrows(Refused.class, () -> read.accept(text));
        assertSame(text, refusal.text, "the refusal is handed the very sequence the read was given");
        assertEquals(List.of(from, to), refusal.range, "and the range read");
        assertSame(format, refusal.format, "the refusal is handed the format that refused");
        return refusal.handed;
    }

    /** As {@link #handed(Recording, Object, CharSequence, int, int, Consumer)}, of the whole of {@code text}. */
    private static Handed whole(Recording refusal, Object format, CharSequence text, Consumer<CharSequence> read) {
        return handed(refusal, format, text, 0, text.length(), read);
    }

    @Test
    void anIntegerFormatsRefusalIsHandedTheTextTheFormatAndTheBound() {
        Recording refusal = new Recording();
        IntegerFormat format = IntegerFormat.builder().min(0).max(100).multipleOf(5).maxLength(4).readRefusal(refusal)
                .build();
        assertEquals(handed("syntax", Reason.CHARACTER, 2L),
                handed(refusal, format, "[1x]", 1, 3, t -> format.readLong(t, 1, 3)));
        assertEquals(handed("length", Constraint.MAX_LENGTH, 5L, 4L),
                handed(refusal, format, "[12345]", 1, 6, t -> format.readLong(t, 1, 6)));
        assertEquals(handed("bound", Constraint.MAX, BigInteger.valueOf(100)),
                handed(refusal, format, "[105]", 1, 4, t -> format.readInt(t, 1, 4)));
        assertEquals(handed("bound", Constraint.MIN, BigInteger.ZERO),
                whole(refusal, format, "-5", format::readBigInteger));
        assertEquals(handed("bound", Constraint.MULTIPLE_OF, BigInteger.valueOf(5)),
                whole(refusal, format, "7", format::readString), "the step is handed as the bound");
        IntegerFormat wide = IntegerFormat.builder().readRefusal(refusal).build();
        assertEquals(handed("limit", Limit.RANGE, 127L),
                handed(refusal, wide, "[128]", 1, 4, t -> wide.readByte(t, 1, 4)));
        // A length counts code points: a character past the Basic Multilingual Plane is one, of two units.
        assertEquals(handed("length", Constraint.MAX_LENGTH, 5L, 4L),
                handed(refusal, format, "[1234\uD835\uDFD9]", 1, 7, t -> format.readLong(t, 1, 7)));
        assertEquals(handed("length", Constraint.MAX_LENGTH, 129L, 128L),
                whole(refusal, wide, "1".repeat(129), wide::readString), "the default bound in force");
        assertEquals(handed("syntax", Reason.CHARACTER, 3L),
                handed(refusal, wide, "[12-]", 1, 4, t -> wide.readBigInteger(t, 1, 4)));
        // A sequence of any kind is handed as it is, and not as a String made of it.
        assertEquals(handed("syntax", Reason.CHARACTER, 1L),
                whole(refusal, wide, CharBuffer.wrap("1x"), wide::readLong));
        assertEquals(handed("syntax", Reason.CHARACTER, 1L),
                whole(refusal, wide, new StringBuilder("1x"), wide::readString));
    }

    @Test
    void eachOtherFormatsRefusalIsHandedTheTextTheFormatAndTheBound() {
        Recording refusal = new Recording();
        DecimalFormat decimals = DecimalFormat.builder().minLength(3).max(new BigDecimal("9.5")).readRefusal(refusal)
                .build();
        assertEquals(handed("syntax", Reason.CHARACTER, 3L),
                handed(refusal, decimals, "[1.x]", 1, 4, t -> decimals.readBigDecimal(t, 1, 4)));
        assertEquals(handed("length", Constraint.MIN_LENGTH, 2L, 3L),
                handed(refusal, decimals, "[.5]", 1, 3, t -> decimals.readBigDecimal(t, 1, 3)));
        assertEquals(handed("bound", Constraint.MAX, new BigDecimal("9.5")),
                whole(refusal, decimals, "9.75", decimals::readString));
        assertEquals(handed("limit", Limit.EXPONENT, 6144L),
                handed(refusal, decimals, "[1e9999]", 1, 7, t -> decimals.readBigDecimal(t, 1, 7)));
        FloatFormat floats = FloatFormat.builder().width(FloatFormat.Width.BINARY32).max(new BigDecimal("0.1"))
                .refuseNegativeZero(true).readRefusal(refusal).build();
        assertEquals(handed("bound", Constraint.MAX, (double) 0.1f),
                handed(refusal, floats, "[1.5]", 1, 4, t -> floats.readDouble(t, 1, 4)),
                "a float's bound as the format judges by it, rounded to its width");
        assertEquals(handed("constraint", Constraint.REFUSE_NEGATIVE_ZERO),
                whole(refusal, floats, "-0", floats::readFloat));
        assertEquals(handed("syntax", Reason.CHARACTER, 2L),
                handed(refusal, floats, "[1x]", 1, 3, t -> floats.readDouble(t, 1, 3)));
        FloatFormat binary64 = FloatFormat.builder().readRefusal(refusal).build();
        assertEquals(handed("limit", Limit.WIDTH, 32L),
                handed(refusal, binary64, "[0.1]", 1, 4, t -> binary64.readFloat(t, 1, 4)),
                "no float holds the double 0.1");
        Rational half = RationalComplexFormatTest.r(1, 2);
        RationalFormat rationals = RationalFormat.builder().max(half).readRefusal(refusal).build();
        assertEquals(handed("bound", Constraint.MAX, half),
                handed(refusal, rationals, "[2/3]", 1, 4, t -> rationals.readRational(t, 1, 4)));
        assertEquals(handed("bound", Constraint.MAX, half),
                whole(refusal, rationals, "2/3", t -> rationals.readValue(t, Formats.NO_FRACTION)));
        assertEquals(handed("syntax", Reason.CHARACTER, 3L),
                handed(refusal, rationals, "[1/0]", 1, 4, t -> rationals.readRational(t, 1, 4)));
        ComplexFormat complexes = ComplexFormat.builder().maxLength(3).readRefusal(refusal).build();
        assertEquals(handed("length", Constraint.MAX_LENGTH, 4L, 3L),
                handed(refusal, complexes, "[3+4i]", 1, 5, t -> complexes.readComplex(t, 1, 5)));
        ComplexFormat wide = ComplexFormat.builder().readRefusal(refusal).build();
        assertEquals(handed("syntax", Reason.CHARACTER, 3L),
                handed(refusal, wide, "[3+xi]", 1, 5, t -> wide.readComplex(t, 1, 5)));
        assertEquals(handed("limit", Limit.EXPONENT, 6144L), whole(refusal, wide, "1e9999+1i", wide::readComplex));
        ComplexFormat integers = ComplexFormat.builder().component(ComplexFormat.Component.INTEGER)
                .readRefusal(refusal).build();
        assertEquals(handed("syntax", Reason.DECIMAL, 1L), whole(refusal, integers, "1.5+2i", integers::readString));
        // A real part alone is refused as the part of a complex number with a unit is.
        assertEquals(handed("limit", Limit.EXPONENT, 6144L), whole(refusal, wide, "1e9999", wide::readComplex));
        assertEquals(handed("syntax", Reason.END, 3L),
                handed(refusal, wide, "[1.]", 1, 3, t -> wide.readComplex(t, 1, 3)));
        assertEquals(handed("length", Constraint.MAX_LENGTH, 4L, 3L),
                handed(refusal, complexes, "[1234]", 1, 5, t -> complexes.readComplex(t, 1, 5)));
        assertEquals(handed("syntax", Reason.DECIMAL, 2L),
                handed(refusal, integers, "[1.5]", 1, 4, t -> integers.readComplex(t, 1, 4)));
        // A special value the format reads none of is refused for its kind at the number's start, its sign.
        FloatFormat none = FloatFormat.builder().readRefusal(refusal).build();
        assertEquals(handed("syntax", Reason.INFINITY, 1L),
                handed(refusal, none, "[-.inf]", 1, 6, t -> none.readDouble(t, 1, 6)));
        assertEquals(handed("syntax", Reason.NAN, 1L),
                handed(refusal, none, "[.nan]", 1, 5, t -> none.readDouble(t, 1, 5)));
    }
}
