package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.FloatFormat.Width;
import io.ltr8.number.NumberConstraintException.Constraint;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;

/**
 * A bound or a step past a host type, judged against a value of that type: at the edges of an {@code int} and a
 * {@code long}, and of a {@code float} and a {@code double}, every read, quiet read, check and write of a format gives
 * the one verdict, and that verdict is the value's, worked out apart from the format in exact arithmetic.
 */
class HostTypeEdgeTest {

    private static final BigInteger TWO_TO_63 = BigInteger.ONE.shiftLeft(63);
    private static final BigInteger TWO_TO_64 = BigInteger.ONE.shiftLeft(64);
    private static final BigInteger LEAST_LONG = BigInteger.valueOf(Long.MIN_VALUE);
    private static final BigInteger GREATEST_LONG = BigInteger.valueOf(Long.MAX_VALUE);

    /** The figures at and about the edges of an {@code int} and a {@code long}, and either side of zero. */
    private static final List<BigInteger> EDGES = edges();

    private static List<BigInteger> edges() {
        List<BigInteger> edges = new ArrayList<>();
        for (BigInteger edge : new BigInteger[] {BigInteger.ZERO, BigInteger.ONE, BigInteger.TWO,
                BigInteger.valueOf(Integer.MIN_VALUE), BigInteger.valueOf(Integer.MAX_VALUE), LEAST_LONG,
                GREATEST_LONG, TWO_TO_63, TWO_TO_64, TWO_TO_63.shiftLeft(1).subtract(BigInteger.ONE)}) {
            for (int delta = -1; delta <= 1; delta++) {
                BigInteger figure = edge.add(BigInteger.valueOf(delta));
                for (BigInteger signed : new BigInteger[] {figure, figure.negate()}) {
                    if (!edges.contains(signed)) {
                        edges.add(signed);
                    }
                }
            }
        }
        return List.copyOf(edges);
    }

    private static boolean fitsLong(BigInteger value) {
        return value.bitLength() < Long.SIZE;
    }

    private static boolean fitsInt(BigInteger value) {
        return value.bitLength() < Integer.SIZE;
    }

    /** Whether {@code operation} completes, by the format's own refusal, which throws. */
    private static boolean admits(Runnable operation) {
        try {
            operation.run();
            return true;
        } catch (NumberParserException refused) {
            return false;
        }
    }

    /** Asserts that every verdict is {@code expected}, naming the first that is not. */
    private static void agree(String what, boolean expected, Map<String, BooleanSupplier> verdicts) {
        for (Map.Entry<String, BooleanSupplier> verdict : verdicts.entrySet()) {
            assertEquals(expected, verdict.getValue().getAsBoolean(), () -> what + ": " + verdict.getKey());
        }
    }

    // ---- the integer

    /** Whether {@code value} keeps the integer option {@code constraint} of {@code figure}. */
    private static boolean keeps(Constraint constraint, BigInteger figure, BigInteger value) {
        int sign = value.compareTo(figure);
        return switch (constraint) {
            case MIN -> sign >= 0;
            case EXCLUSIVE_MIN -> sign > 0;
            case MAX -> sign <= 0;
            case EXCLUSIVE_MAX -> sign < 0;
            default -> value.remainder(figure).signum() == 0;
        };
    }

    private static IntegerFormat.Builder integerOption(IntegerFormat.Builder builder, Constraint constraint,
            BigInteger figure) {
        return switch (constraint) {
            case MIN -> builder.min(figure);
            case EXCLUSIVE_MIN -> builder.exclusiveMin(figure);
            case MAX -> builder.max(figure);
            case EXCLUSIVE_MAX -> builder.exclusiveMax(figure);
            default -> builder.multipleOf(figure);
        };
    }

    private static final Constraint[] BOUNDS_AND_STEP = {Constraint.MIN, Constraint.EXCLUSIVE_MIN, Constraint.MAX,
            Constraint.EXCLUSIVE_MAX, Constraint.MULTIPLE_OF};

    /** Every verdict an integer format gives a value, by every read, quiet read, check and write of it. */
    private static Map<String, BooleanSupplier> verdicts(IntegerFormat format, BigInteger value) {
        String text = value.toString();
        Map<String, BooleanSupplier> verdicts = new LinkedHashMap<>();
        verdicts.put("readBigInteger", () -> admits(() -> format.readBigInteger(text)));
        verdicts.put("tryReadBigInteger", () -> format.tryReadBigInteger(text).isPresent());
        verdicts.put("readString", () -> admits(() -> format.readString(text)));
        verdicts.put("tryReadString", () -> format.tryReadString(text).isPresent());
        verdicts.put("isValid", () -> format.isValid(text));
        verdicts.put("isWritable(CharSequence)", () -> format.isWritable((CharSequence) text));
        verdicts.put("write(String)", () -> admits(() -> format.write(new StringBuilder(), text)));
        verdicts.put("isWritable(BigInteger)", () -> format.isWritable(value));
        verdicts.put("write(BigInteger)", () -> admits(() -> format.write(new StringBuilder(), value)));
        if (fitsLong(value)) {
            long held = value.longValue();
            verdicts.put("readLong", () -> admits(() -> format.readLong(text)));
            verdicts.put("tryReadLong", () -> format.tryReadLong(text).isPresent());
            verdicts.put("isWritable(long)", () -> format.isWritable(held));
            verdicts.put("write(long)", () -> admits(() -> format.write(new StringBuilder(), held)));
        }
        if (fitsInt(value)) {
            int held = value.intValue();
            verdicts.put("readInt", () -> admits(() -> format.readInt(text)));
            verdicts.put("tryReadInt", () -> format.tryReadInt(text).isPresent());
            verdicts.put("isWritable(int)", () -> format.isWritable(held));
            verdicts.put("write(int)", () -> admits(() -> format.write(new StringBuilder(), held)));
        }
        return verdicts;
    }

    @Test
    void aStepOfTwoToThe63rdAdmitsTheLeastLongByEveryReadCheckAndWrite() {
        for (boolean integralDecimals : new boolean[] {false, true}) {
            IntegerFormat format = IntegerFormat.builder().allowIntegralDecimals(integralDecimals)
                    .multipleOf(TWO_TO_63).build();
            String text = "-9223372036854775808";
            assertEquals(Long.MIN_VALUE, format.readLong(text));
            assertEquals(LEAST_LONG, format.readBigInteger(text));
            assertEquals(Long.MIN_VALUE, format.tryReadLong(text).getAsLong());
            assertEquals(text, format.readString(text));
            assertTrue(format.isValid(text));
            assertTrue(format.isWritable(Long.MIN_VALUE));
            assertTrue(format.isWritable(LEAST_LONG));
            StringBuilder sink = new StringBuilder();
            format.write(sink, Long.MIN_VALUE);
            format.write(sink.append(' '), LEAST_LONG);
            format.write(sink.append(' '), text);
            assertEquals(text + " " + text + " " + text, sink.toString());
            agree("2^63 divides -2^63", true, verdicts(format, LEAST_LONG));
            // and no other long but zero
            for (long other : new long[] {Long.MIN_VALUE + 1, Long.MAX_VALUE, -1, 1}) {
                agree("2^63 does not divide " + other, false, verdicts(format, BigInteger.valueOf(other)));
            }
            agree("2^63 divides 0", true, verdicts(format, BigInteger.ZERO));
            agree("2^63 divides 2^63", true, verdicts(format, TWO_TO_63));
            agree("2^63 divides -2^64", true, verdicts(format, TWO_TO_64.negate()));
        }
    }

    @Test
    void eachIntegerBoundAndStepAtTheEdgesOfALongIsJudgedAsTheValueIsByEveryReadCheckAndWrite() {
        int judged = 0;
        for (boolean integralDecimals : new boolean[] {false, true}) {
            for (Constraint constraint : BOUNDS_AND_STEP) {
                for (BigInteger figure : EDGES) {
                    if (constraint == Constraint.MULTIPLE_OF && figure.signum() <= 0) {
                        continue;
                    }
                    IntegerFormat format = integerOption(IntegerFormat.builder()
                            .allowIntegralDecimals(integralDecimals), constraint, figure).build();
                    for (BigInteger value : EDGES) {
                        agree(constraint + " " + figure + " of " + value, keeps(constraint, figure, value),
                                verdicts(format, value));
                        judged++;
                    }
                }
            }
        }
        assertEquals(2 * (4 * EDGES.size() + EDGES.stream().filter(e -> e.signum() > 0).count()) * EDGES.size(),
                judged);
    }

    @Test
    void aStepNoLongHoldsIsRefusedWhereItIsNotGreaterThanZero() {
        for (BigInteger step : new BigInteger[] {BigInteger.ZERO, TWO_TO_63.negate(), TWO_TO_64.negate()}) {
            assertThrows(IllegalArgumentException.class, () -> IntegerFormat.builder().multipleOf(step).build());
        }
    }

    // ---- the decimal

    @Test
    void eachDecimalBoundAndStepAtTheEdgesOfALongIsJudgedAsTheValueIsByEveryReadCheckAndWrite() {
        List<BigDecimal> figures = new ArrayList<>();
        for (BigInteger edge : EDGES) {
            figures.add(new BigDecimal(edge));
        }
        figures.add(new BigDecimal("0.5"));
        figures.add(new BigDecimal("-9223372036854775808.5"));
        figures.add(new BigDecimal("9223372036854775807.5"));
        for (Constraint constraint : BOUNDS_AND_STEP) {
            for (BigDecimal figure : figures) {
                if (constraint == Constraint.MULTIPLE_OF && figure.signum() <= 0) {
                    continue;
                }
                DecimalFormat.Builder builder = DecimalFormat.builder();
                DecimalFormat format = (switch (constraint) {
                    case MIN -> builder.min(figure);
                    case EXCLUSIVE_MIN -> builder.exclusiveMin(figure);
                    case MAX -> builder.max(figure);
                    case EXCLUSIVE_MAX -> builder.exclusiveMax(figure);
                    default -> builder.multipleOf(figure);
                }).build();
                for (BigDecimal value : figures) {
                    int sign = value.compareTo(figure);
                    boolean keeps = switch (constraint) {
                        case MIN -> sign >= 0;
                        case EXCLUSIVE_MIN -> sign > 0;
                        case MAX -> sign <= 0;
                        case EXCLUSIVE_MAX -> sign < 0;
                        default -> value.remainder(figure).signum() == 0;
                    };
                    String text = value.toPlainString();
                    Map<String, BooleanSupplier> verdicts = new LinkedHashMap<>();
                    verdicts.put("readBigDecimal", () -> admits(() -> format.readBigDecimal(text)));
                    verdicts.put("tryReadBigDecimal", () -> format.tryReadBigDecimal(text).isPresent());
                    verdicts.put("readString", () -> admits(() -> format.readString(text)));
                    verdicts.put("tryReadString", () -> format.tryReadString(text).isPresent());
                    verdicts.put("isValid", () -> format.isValid(text));
                    verdicts.put("isWritable(CharSequence)", () -> format.isWritable((CharSequence) text));
                    verdicts.put("write(String)", () -> admits(() -> format.write(new StringBuilder(), text)));
                    verdicts.put("isWritable(BigDecimal)", () -> format.isWritable(value));
                    verdicts.put("write(BigDecimal)", () -> admits(() -> format.write(new StringBuilder(), value)));
                    agree(constraint + " " + figure + " of " + value, keeps, verdicts);
                }
            }
        }
    }

    // ---- the rational

    /** The parts at the edges of a {@code long}, a numerator's and a denominator's. */
    private static final BigInteger[] NUMERATORS = {LEAST_LONG, LEAST_LONG.add(BigInteger.ONE),
            LEAST_LONG.subtract(BigInteger.ONE), GREATEST_LONG, TWO_TO_63, TWO_TO_64, TWO_TO_64.negate(),
            BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE.negate(), BigInteger.valueOf(Integer.MIN_VALUE)};

    private static final BigInteger[] DENOMINATORS = {BigInteger.ONE, BigInteger.TWO, BigInteger.valueOf(3),
            GREATEST_LONG, TWO_TO_63, TWO_TO_64};

    @Test
    void eachRationalBoundAndStepAtTheEdgesOfALongIsJudgedAsTheValueIsByEveryReadCheckAndWrite() {
        List<Rational> rationals = new ArrayList<>();
        for (BigInteger numerator : NUMERATORS) {
            for (BigInteger denominator : DENOMINATORS) {
                rationals.add(new Rational(numerator, denominator));
            }
        }
        for (Constraint constraint : BOUNDS_AND_STEP) {
            for (Rational figure : rationals) {
                if (constraint == Constraint.MULTIPLE_OF && figure.numerator().signum() <= 0) {
                    continue;
                }
                RationalFormat.Builder builder = RationalFormat.builder();
                RationalFormat format = (switch (constraint) {
                    case MIN -> builder.min(figure);
                    case EXCLUSIVE_MIN -> builder.exclusiveMin(figure);
                    case MAX -> builder.max(figure);
                    case EXCLUSIVE_MAX -> builder.exclusiveMax(figure);
                    default -> builder.multipleOf(figure);
                }).build();
                for (Rational value : rationals) {
                    int sign = value.compareTo(figure);
                    boolean keeps = switch (constraint) {
                        case MIN -> sign >= 0;
                        case EXCLUSIVE_MIN -> sign > 0;
                        case MAX -> sign <= 0;
                        case EXCLUSIVE_MAX -> sign < 0;
                        // a/b is a multiple of c/d where a·d is a multiple of b·c
                        default -> value.numerator().multiply(figure.denominator())
                                .remainder(value.denominator().multiply(figure.numerator())).signum() == 0;
                    };
                    agree(constraint + " " + figure + " of " + value, keeps, verdicts(format, value));
                }
            }
        }
    }

    private static Map<String, BooleanSupplier> verdicts(RationalFormat format, Rational value) {
        String text = value.numerator() + "/" + value.denominator();
        BigInteger numerator = value.numerator();
        BigInteger denominator = value.denominator();
        Map<String, BooleanSupplier> verdicts = new LinkedHashMap<>();
        verdicts.put("readRational", () -> admits(() -> format.readRational(text)));
        verdicts.put("tryReadRational", () -> format.tryReadRational(text).isPresent());
        verdicts.put("readValue", () -> admits(() -> format.readValue(text, RationalValue.rational())));
        verdicts.put("tryReadValue", () -> format.tryReadValue(text, RationalValue.rational()).isPresent());
        verdicts.put("readString", () -> admits(() -> format.readString(text)));
        verdicts.put("tryReadString", () -> format.tryReadString(text).isPresent());
        verdicts.put("isValid", () -> format.isValid(text));
        verdicts.put("isWritable(CharSequence)", () -> format.isWritable((CharSequence) text));
        verdicts.put("write(String)", () -> admits(() -> format.write(new StringBuilder(), text)));
        verdicts.put("isWritable(Rational)", () -> format.isWritable(value));
        verdicts.put("write(Rational)", () -> admits(() -> format.write(new StringBuilder(), value)));
        verdicts.put("isWritable(BigInteger, BigInteger)", () -> format.isWritable(numerator, denominator));
        verdicts.put("write(BigInteger, BigInteger)",
                () -> admits(() -> format.write(new StringBuilder(), numerator, denominator)));
        if (fitsLong(numerator) && fitsLong(denominator)) {
            long n = numerator.longValue();
            long d = denominator.longValue();
            verdicts.put("isWritable(long, long)", () -> format.isWritable(n, d));
            verdicts.put("write(long, long)", () -> admits(() -> format.write(new StringBuilder(), n, d)));
        }
        return verdicts;
    }

    // ---- the float

    /**
     * Each float bound at the edges of a {@code float}, a {@code double} and a {@code long}, given as a decimal, is
     * rounded once to the width, and a value read is judged against it as a value of the width.
     */
    @Test
    void eachFloatBoundAtTheEdgesOfItsWidthIsJudgedAsTheRoundedValueIsByEveryReadCheckAndWrite() {
        List<BigDecimal> figures = new ArrayList<>();
        for (double edge : new double[] {Float.MAX_VALUE, Float.MIN_VALUE, Float.MIN_NORMAL, Double.MAX_VALUE,
                Double.MIN_VALUE, Double.MIN_NORMAL, 0.1, 1}) {
            figures.add(new BigDecimal(edge));
            figures.add(new BigDecimal(edge).negate());
        }
        for (BigInteger edge : new BigInteger[] {LEAST_LONG, GREATEST_LONG, TWO_TO_63, TWO_TO_64,
                LEAST_LONG.subtract(BigInteger.ONE)}) {
            figures.add(new BigDecimal(edge));
        }
        figures.add(BigDecimal.ZERO);
        Constraint[] bounds = {Constraint.MIN, Constraint.EXCLUSIVE_MIN, Constraint.MAX, Constraint.EXCLUSIVE_MAX};
        for (Width width : Width.values()) {
            boolean b32 = width == Width.BINARY32;
            for (Constraint constraint : bounds) {
                for (BigDecimal figure : figures) {
                    double rounded = b32 ? figure.floatValue() : figure.doubleValue();
                    // The exact text of the greatest double has 309 digits, past the default maxLength. A text past
                    // the width is an infinity where the format reads one, and is refused before the bounds otherwise.
                    FloatFormat.Builder builder = FloatFormat.builder().width(width).maxLength(1024)
                            .allowInfinity(true);
                    switch (constraint) {
                        case MIN -> builder.min(figure);
                        case EXCLUSIVE_MIN -> builder.exclusiveMin(figure);
                        case MAX -> builder.max(figure);
                        default -> builder.exclusiveMax(figure);
                    }
                    if (Double.isInfinite(rounded)) {
                        assertThrows(IllegalArgumentException.class, builder::build, () -> figure + " " + width);
                        continue;
                    }
                    FloatFormat format = builder.build();
                    for (BigDecimal valueGiven : figures) {
                        double value = b32 ? valueGiven.floatValue() : valueGiven.doubleValue();
                        String text = valueGiven.toString();
                        // A text past the width reads as an infinity, and is judged as one.
                        boolean keeps = switch (constraint) {
                            case MIN -> value >= rounded;
                            case EXCLUSIVE_MIN -> value > rounded;
                            case MAX -> value <= rounded;
                            default -> value < rounded;
                        };
                        Map<String, BooleanSupplier> verdicts = new LinkedHashMap<>();
                        verdicts.put("readDouble", () -> admits(() -> format.readDouble(text)));
                        verdicts.put("tryReadDouble", () -> format.tryReadDouble(text).isPresent());
                        verdicts.put("readString", () -> admits(() -> format.readString(text)));
                        verdicts.put("tryReadString", () -> format.tryReadString(text).isPresent());
                        verdicts.put("isValid", () -> format.isValid(text));
                        verdicts.put("isWritable(CharSequence)", () -> format.isWritable((CharSequence) text));
                        verdicts.put("write(String)", () -> admits(() -> format.write(new StringBuilder(), text)));
                        if (Double.isFinite(value)) {
                            verdicts.put("isWritable(double)", () -> format.isWritable(value));
                            verdicts.put("write(double)", () -> admits(() -> format.write(new StringBuilder(), value)));
                        }
                        if (b32) {
                            verdicts.put("readFloat", () -> admits(() -> format.readFloat(text)));
                            verdicts.put("tryReadFloat", () -> format.tryReadFloat(text).isPresent());
                            if (Float.isFinite((float) value)) {
                                verdicts.put("isWritable(float)", () -> format.isWritable((float) value));
                                verdicts.put("write(float)",
                                        () -> admits(() -> format.write(new StringBuilder(), (float) value)));
                            }
                        }
                        agree(width + " " + constraint + " " + figure + " of " + text, keeps, verdicts);
                    }
                }
            }
        }
        assertFalse(figures.isEmpty());
    }
}
