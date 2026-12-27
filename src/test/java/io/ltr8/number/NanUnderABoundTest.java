package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;

/**
 * A NaN is neither below a bound nor above one, so where a float format has any bound set, {@code .nan} is refused for
 * what it is, the syntax {@code NAN} at the number's start, by every read, check and write, and compared with no bound
 * (ltr8-io/ltr8-number#85). It is refused after the length and before the bounds; the bounds on digits hold no special
 * value. An infinity is compared as before, and a NaN with no bound is read.
 */
class NanUnderABoundTest {

    private static final List<UnaryOperator<FloatFormat.Builder>> BOUNDS = List.of(b -> b.min(0), b -> b.exclusiveMin(0),
            b -> b.max(10), b -> b.exclusiveMax(10), b -> b.min(-1).max(1), b -> b.max(new BigDecimal("10")),
            b -> b.max(10).refuseOverflow(true), b -> b.max(10).refuseSubnormal(true).refuseNegativeZero(true));

    private static List<FloatFormat> bounded() {
        List<FloatFormat> formats = new ArrayList<>();
        for (FloatFormat.Width width : FloatFormat.Width.values()) {
            for (UnaryOperator<FloatFormat.Builder> bound : BOUNDS) {
                formats.add(bound.apply(FloatFormat.builder().width(width).allowNan(true).allowInfinity(true)).build());
                formats.add(bound.apply(FloatFormat.builder().width(width).allowNan(true)).build());
            }
        }
        return formats;
    }

    private static String refused(Runnable read) {
        NumberSyntaxException e = assertThrows(NumberSyntaxException.class, read::run);
        return e.reason() + " " + e.index();
    }

    @Test
    void everyReadOfANaNUnderABoundRefusesItAsANaNAtTheNumbersStart() {
        for (FloatFormat format : bounded()) {
            String name = format.width() + " " + format.min() + " " + format.exclusiveMin() + " " + format.max() + " "
                    + format.exclusiveMax();
            assertEquals("NAN 0", refused(() -> format.readDouble(".nan")), name);
            assertEquals("NAN 0", refused(() -> format.readFloat(".nan")), name);
            assertEquals("NAN 0", refused(() -> format.readBigDecimal(".nan")), name + ": NAN and not SPECIAL_VALUE");
            assertEquals("NAN 0", refused(() -> format.readString(".nan")), name);
            assertEquals("NAN 1", refused(() -> format.readDouble("[.nan]", 1, 5)), name + ": the range's start");
            assertEquals("NAN 1", refused(() -> format.readFloat("[.nan]", 1, 5)), name);
            assertEquals("NAN 1", refused(() -> format.readBigDecimal("[.nan]", 1, 5)), name);
            assertEquals("NAN 1", refused(() -> format.readString("[.nan]", 1, 5)), name);
            assertTrue(format.tryReadDouble(".nan").isEmpty(), name);
            assertTrue(format.tryReadFloat("[.nan]", 1, 5).isEmpty(), name);
            assertEquals(Optional.empty(), format.tryReadBigDecimal(".nan"), name);
            assertEquals(Optional.empty(), format.tryReadString(".nan"), name);
            assertFalse(format.isValid(".nan"), name);
            assertFalse(format.isValid("[.nan]", 1, 5), name);
        }
    }

    @Test
    void aWriteOfANaNUnderABoundIsRefusedAsANaNAndTheSinkIsUntouched() {
        for (FloatFormat format : bounded()) {
            StringBuilder sink = new StringBuilder("~");
            assertEquals("NAN 0", refused(() -> format.write(sink, Double.NaN)));
            assertEquals("NAN 0", refused(() -> format.write(sink, Float.NaN)));
            assertEquals("NAN 0", refused(() -> format.write(sink, ".nan")));
            assertEquals("~", sink.toString());
            assertFalse(format.isWritable(Double.NaN));
            assertFalse(format.isWritable(Float.NaN));
            assertFalse(format.isWritable(".nan"));
        }
    }

    /** No refusal of a bound is handed a NaN's text, on a read or a write; the syntax refusal is, as {@code NAN} at 0. */
    @Test
    void noBoundRefusalIsHandedANaN() {
        List<String> handed = new ArrayList<>();
        FloatFormat.ReadRefusal reads = new FloatFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, FloatFormat format, Reason reason,
                    int index) {
                handed.add("syntax " + text + " " + reason + " " + index);
                return new IllegalStateException();
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, FloatFormat format,
                    Constraint constraint, long count, long bound) {
                handed.add("length " + text);
                return new IllegalStateException();
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, FloatFormat format,
                    Constraint constraint, double bound) {
                handed.add("bound " + text);
                return new IllegalStateException();
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, FloatFormat format,
                    Constraint constraint) {
                handed.add("constraint " + text);
                return new IllegalStateException();
            }

            @Override
            public RuntimeException limit(CharSequence text, int from, int to, FloatFormat format, Limit limit,
                    long bound) {
                handed.add("limit " + text);
                return new IllegalStateException();
            }
        };
        FloatFormat.WriteRefusal writes = new FloatFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, FloatFormat format, Reason reason, int index) {
                handed.add("syntax " + text + " " + reason + " " + index);
                return new IllegalStateException();
            }

            @Override
            public RuntimeException length(FloatFormat format, Constraint constraint, long count, long bound) {
                handed.add("length");
                return new IllegalStateException();
            }

            @Override
            public RuntimeException bound(CharSequence text, FloatFormat format, Constraint constraint, double bound) {
                handed.add("bound " + text);
                return new IllegalStateException();
            }

            @Override
            public RuntimeException constraint(CharSequence text, FloatFormat format, Constraint constraint) {
                handed.add("constraint " + text);
                return new IllegalStateException();
            }

            @Override
            public RuntimeException unwritable(FloatFormat format, NumberTextException.Reason reason) {
                handed.add("unwritable");
                return new IllegalStateException();
            }
        };
        for (FloatFormat.Width width : FloatFormat.Width.values()) {
            for (UnaryOperator<FloatFormat.Builder> bound : BOUNDS) {
                FloatFormat format = bound.apply(FloatFormat.builder().width(width).allowNan(true).allowInfinity(true)
                        .readRefusal(reads).writeRefusal(writes)).build();
                List<Runnable> calls = List.of(() -> format.readDouble(".nan"), () -> format.readFloat(".nan"),
                        () -> format.readBigDecimal(".nan"), () -> format.readString(".nan"),
                        () -> format.readDouble("[.nan]", 1, 5), () -> format.write(new StringBuilder(), Double.NaN),
                        () -> format.write(new StringBuilder(), Float.NaN),
                        () -> format.write(new StringBuilder(), ".nan"));
                for (Runnable call : calls) {
                    handed.clear();
                    assertThrows(IllegalStateException.class, call::run);
                    assertEquals(1, handed.size(), handed::toString);
                    assertTrue(handed.get(0).equals("syntax .nan NAN 0") || handed.get(0).equals("syntax [.nan] NAN 1"),
                            handed::toString);
                }
            }
        }
    }

    /** The NaN is refused after the length and before the bounds, and the bounds on digits do not move it. */
    @Test
    void theNaNIsRefusedAfterTheLengthAndBeforeAnyBound() {
        for (FloatFormat.Width width : FloatFormat.Width.values()) {
            Function<UnaryOperator<FloatFormat.Builder>, FloatFormat> of = options -> options.apply(
                    FloatFormat.builder().width(width).allowNan(true).allowInfinity(true)).build();
            assertEquals(Constraint.MIN_LENGTH, assertThrows(NumberConstraintException.class,
                    () -> of.apply(b -> b.minLength(5).min(0)).readDouble(".nan")).constraint());
            assertEquals("NAN 0", refused(() -> of.apply(b -> b.maxIntegerDigits(1).max(10)).readDouble(".nan")));
            assertEquals("NAN 0", refused(() -> of.apply(b -> b.refuseOverflow(true).max(10)).readDouble(".nan")));
            assertEquals("NAN 0", refused(() -> of.apply(b -> b.min(0).max(10)).readDouble(".nan")),
                    "not MIN, the first bound judged");
            FloatFormat bounded = of.apply(b -> b.max(10));
            assertEquals(Constraint.MAX, assertThrows(NumberConstraintException.class,
                    () -> bounded.readDouble(".inf")).constraint(), "an infinity is compared");
            assertEquals(Double.NEGATIVE_INFINITY, bounded.readDouble("-.inf"));
            assertEquals("CHARACTER 2", refused(() -> bounded.readDouble("-.nan")), "a bound changes no production");
            assertEquals("CHARACTER 1", refused(() -> bounded.readDouble(".NaN")));
            assertEquals("CHARACTER 4", refused(() -> bounded.readDouble(".nanx")));
            assertTrue(Double.isNaN(of.apply(b -> b).readDouble(".nan")), "with no bound a NaN is read");
            assertTrue(Double.isNaN(of.apply(b -> b.refuseSubnormal(true).refuseNegativeZero(true)).readDouble(".nan")),
                    "an option that is no bound refuses no NaN");
            StringBuilder sink = new StringBuilder();
            of.apply(b -> b).write(sink, Double.NaN);
            assertEquals(".nan", sink.toString());
        }
    }

    /** The other formats read no NaN, bound or not: each refuses {@code .nan} under a bound as it does with none. */
    @Test
    void theOtherFormatsAnswerANaNUnderABoundAsTheyDoWithNone() {
        assertEquals("NAN 0", refused(() -> IntegerFormat.builder().max(10).build().readLong(".nan")));
        assertEquals("NAN 0", refused(() -> DecimalFormat.builder().max(BigDecimal.TEN).build().readBigDecimal(".nan")));
        assertEquals("CHARACTER 0", refused(() -> RationalFormat.builder().max(RationalComplexFormatTest.r(1, 1)).build()
                .readRational(".nan")));
        assertEquals("CHARACTER 0", refused(() -> ComplexFormat.STANDARD.readComplex(".nan")));
    }
}
