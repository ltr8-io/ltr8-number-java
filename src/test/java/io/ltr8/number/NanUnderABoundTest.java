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

    /**
     * The rule moves no option: {@code allowNan()} and {@code allowInfinity()} answer what was given, a bound set or
     * not, and each bound answers what was given, alone and with the others.
     */
    @Test
    void theOptionsAreAnsweredAsGivenWhereABoundIsSet() {
        BigDecimal zero = BigDecimal.ZERO;
        BigDecimal ten = BigDecimal.TEN;
        for (FloatFormat.Width width : FloatFormat.Width.values()) {
            for (boolean nan : new boolean[] {false, true}) {
                for (boolean infinity : new boolean[] {false, true}) {
                    UnaryOperator<FloatFormat.Builder> base = b -> b.width(width).allowNan(nan).allowInfinity(infinity);
                    List<FloatFormat> formats = List.of(base.apply(FloatFormat.builder()).min(0).build(),
                            base.apply(FloatFormat.builder()).exclusiveMin(zero).build(),
                            base.apply(FloatFormat.builder()).max(10).build(),
                            base.apply(FloatFormat.builder()).exclusiveMax(ten).build(),
                            base.apply(FloatFormat.builder()).min(-1).exclusiveMin(-2).max(10).exclusiveMax(11).build(),
                            base.apply(FloatFormat.builder()).build());
                    String name = width + " allowNan " + nan + " allowInfinity " + infinity;
                    for (FloatFormat format : formats) {
                        assertEquals(nan, format.allowNan(), name);
                        assertEquals(infinity, format.allowInfinity(), name);
                    }
                    assertEquals(Optional.of(new BigDecimal("0.0")), formats.get(0).min(), name);
                    assertEquals(Optional.empty(), formats.get(0).exclusiveMin(), name);
                    assertEquals(Optional.empty(), formats.get(0).max(), name);
                    assertEquals(Optional.empty(), formats.get(0).exclusiveMax(), name);
                    assertEquals(Optional.of(zero), formats.get(1).exclusiveMin(), name);
                    assertEquals(Optional.empty(), formats.get(1).min(), name);
                    assertEquals(Optional.of(new BigDecimal("10.0")), formats.get(2).max(), name);
                    assertEquals(Optional.of(ten), formats.get(3).exclusiveMax(), name);
                    FloatFormat all = formats.get(4);
                    assertEquals(Optional.of(new BigDecimal("-1.0")), all.min(), name);
                    assertEquals(Optional.of(new BigDecimal("-2.0")), all.exclusiveMin(), name);
                    assertEquals(Optional.of(new BigDecimal("10.0")), all.max(), name);
                    assertEquals(Optional.of(new BigDecimal("11.0")), all.exclusiveMax(), name);
                    FloatFormat none = formats.get(5);
                    assertEquals(Optional.empty(), none.min(), name);
                    assertEquals(Optional.empty(), none.exclusiveMin(), name);
                    assertEquals(Optional.empty(), none.max(), name);
                    assertEquals(Optional.empty(), none.exclusiveMax(), name);
                }
            }
        }
    }

    /**
     * {@code refuseSubnormal} and {@code refuseNegativeZero} are no bounds: a format with only those reads, checks and
     * writes NaN where {@code allowNan} admits it, and refuses it as {@code NAN} where it does not, as with neither.
     */
    @Test
    void theSubnormalAndNegativeZeroRefusalsAreNoBounds() {
        List<UnaryOperator<FloatFormat.Builder>> options = List.of(b -> b.refuseSubnormal(true),
                b -> b.refuseNegativeZero(true), b -> b.refuseSubnormal(true).refuseNegativeZero(true));
        for (FloatFormat.Width width : FloatFormat.Width.values()) {
            for (UnaryOperator<FloatFormat.Builder> option : options) {
                for (boolean infinity : new boolean[] {false, true}) {
                    FloatFormat format = option.apply(FloatFormat.builder().width(width).allowNan(true)
                            .allowInfinity(infinity)).build();
                    String name = width + " " + format.refuseSubnormal() + " " + format.refuseNegativeZero() + " "
                            + infinity;
                    assertTrue(Double.isNaN(format.readDouble(".nan")), name);
                    assertTrue(Float.isNaN(format.readFloat(".nan")), name);
                    assertEquals(".nan", format.readString(".nan"), name);
                    assertTrue(format.isValid(".nan"), name);
                    assertTrue(Double.isNaN(format.tryReadDouble("[.nan]", 1, 5).orElseThrow()), name);
                    assertEquals("SPECIAL_VALUE 0", refused(() -> format.readBigDecimal(".nan")),
                            name + ": a NaN read, which no decimal holds");
                    assertTrue(format.isWritable(Double.NaN), name);
                    assertTrue(format.isWritable(Float.NaN), name);
                    StringBuilder sink = new StringBuilder();
                    format.write(sink, Double.NaN);
                    format.write(sink, Float.NaN);
                    format.write(sink, ".nan");
                    assertEquals(".nan.nan.nan", sink.toString(), name);
                    FloatFormat noNan = option.apply(FloatFormat.builder().width(width).allowInfinity(infinity))
                            .build();
                    assertEquals("NAN 0", refused(() -> noNan.readDouble(".nan")), name);
                    assertEquals("NAN 0", refused(() -> noNan.write(new StringBuilder(), Double.NaN)), name);
                }
            }
        }
    }

    /**
     * A bound is judged at {@code build()}, so a NaN or an infinite {@code double} given and then given again, before
     * {@code build()}, is not refused: the format is of the second, and its NaN rule is the rule of any bound.
     */
    @Test
    void aBoundNoDecimalHoldsGivenAgainBeforeBuildIsNotRefused() {
        for (FloatFormat.Width width : FloatFormat.Width.values()) {
            for (double special : new double[] {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
                FloatFormat max = FloatFormat.builder().width(width).allowNan(true).max(special).max(2).build();
                assertEquals(Optional.of(new BigDecimal("2.0")), max.max());
                assertEquals(Constraint.MAX, assertThrows(NumberConstraintException.class, () -> max.readDouble("3"))
                        .constraint());
                assertEquals("NAN 0", refused(() -> max.readDouble(".nan")));
                FloatFormat min = FloatFormat.builder().width(width).min(special).min(BigDecimal.ONE).build();
                assertEquals(Optional.of(BigDecimal.ONE), min.min());
                FloatFormat exclusiveMin = FloatFormat.builder().width(width).exclusiveMin(special).exclusiveMin(0)
                        .build();
                assertEquals(Optional.of(new BigDecimal("0.0")), exclusiveMin.exclusiveMin());
                FloatFormat exclusiveMax = FloatFormat.builder().width(width).exclusiveMax(special).exclusiveMax(9)
                        .build();
                assertEquals(Optional.of(new BigDecimal("9.0")), exclusiveMax.exclusiveMax());
                assertThrows(IllegalArgumentException.class,
                        () -> FloatFormat.builder().width(width).max(2).max(special).build(), "the second is judged");
            }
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
