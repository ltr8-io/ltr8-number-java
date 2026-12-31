package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.NumberConstraintException.Constraint;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * The writes of the three formats, against an oracle built apart from them: the text a write gives for a value, and
 * the verdict a read of that text by the same format gives. A write appends that text where the read gives the value
 * back, and otherwise refuses with the read's own kind, reason, index, constraint, bound and limit, leaving the sink as
 * it was.
 */
class FormatWriteTest {

    private static final long SEED = 0x5EED_0F_7E27L;

    // ---- the oracle of a value's text, built without NumberText

    /** The text a write gives for {@code value}, from the JDK and ECMAScript's rule alone. */
    static String expectedText(Object value, boolean exponentRefused) {
        return switch (value) {
            case Byte b -> Byte.toString(b);
            case Short h -> Short.toString(h);
            case Integer i -> Integer.toString(i);
            case Long l -> Long.toString(l);
            case BigInteger i -> i.toString();
            case BigDecimal d -> decimalText(d, exponentRefused);
            case Double d -> binaryText(d, true, exponentRefused);
            case Float f -> binaryText(f, false, exponentRefused);
            default -> throw new AssertionError(value);
        };
    }

    private static String decimalText(BigDecimal value, boolean exponentRefused) {
        BigDecimal v = value.signum() == 0 ? BigDecimal.valueOf(0, Math.max(0, Math.min(value.scale(), 6_176))) : value;
        return exponentRefused ? v.toPlainString() : v.toString().replace('E', 'e');
    }

    /**
     * A binary float's text: the fewest digits of which a decimal reads back to it, found by trying the decimals on
     * each side of its exact value at one digit, then two, and so on; the nearer of two that read back, the even at a
     * tie; and laid out as ECMAScript's Number::toString lays out its digits, but that a negative zero keeps its sign.
     */
    private static String binaryText(double value, boolean binary64, boolean exponentRefused) {
        if (Double.isNaN(value)) {
            return ".nan";
        }
        if (Double.isInfinite(value)) {
            return value > 0 ? ".inf" : "-.inf";
        }
        boolean negative = Double.doubleToRawLongBits(value) < 0;
        if (value == 0) {
            return negative ? "-0" : "0";
        }
        BigDecimal exact = new BigDecimal(Math.abs(value));
        BigDecimal chosen = null;
        for (int k = 1; chosen == null; k++) {
            BigDecimal down = exact.round(new MathContext(k, RoundingMode.FLOOR));
            BigDecimal up = exact.round(new MathContext(k, RoundingMode.CEILING));
            boolean downReads = readsBack(down, Math.abs(value), binary64);
            boolean upReads = readsBack(up, Math.abs(value), binary64);
            if (downReads && upReads && down.compareTo(up) != 0) {
                int side = exact.subtract(down).compareTo(up.subtract(exact));
                chosen = side < 0 ? down : side > 0 ? up
                        : down.unscaledValue().testBit(0) ? up : down;
            } else if (downReads) {
                chosen = down;
            } else if (upReads) {
                chosen = up;
            }
        }
        BigDecimal stripped = chosen.stripTrailingZeros();
        String digits = stripped.unscaledValue().toString();
        int k = digits.length();
        int n = k - stripped.scale();
        String text;
        if (!exponentRefused && (n <= -6 || n > 21)) {
            text = digits.charAt(0) + (k > 1 ? "." + digits.substring(1) : "") + "e" + (n - 1 >= 0 ? "+" : "-")
                    + Math.abs(n - 1);
        } else if (k <= n) {
            text = digits + "0".repeat(n - k);
        } else if (n > 0) {
            text = digits.substring(0, n) + "." + digits.substring(n);
        } else {
            text = "0." + "0".repeat(-n) + digits;
        }
        return (negative ? "-" : "") + text;
    }

    private static boolean readsBack(BigDecimal decimal, double magnitude, boolean binary64) {
        String text = decimal.toString();
        return binary64 ? Double.parseDouble(text) == magnitude : Float.parseFloat(text) == (float) magnitude;
    }

    // ---- what a write and a read answer, as one string each

    /** A format under test, and whether its exponent is refused, which the oracle's layout turns on. */
    record Format(String name, Object format, boolean exponentRefused) {

        static Format of(String name, IntegerFormat format) {
            return new Format(name, format, false);
        }

        static Format of(String name, DecimalFormat format, boolean exponentRefused) {
            return new Format(name, format, exponentRefused);
        }

        static Format of(String name, FloatFormat format, boolean exponentRefused) {
            return new Format(name, format, exponentRefused);
        }

        /** Whether the format reads and writes the type of {@code value}. */
        boolean takes(Object value) {
            return switch (format) {
                case IntegerFormat i -> value instanceof Byte || value instanceof Short || value instanceof Integer
                        || value instanceof Long || value instanceof BigInteger;
                case DecimalFormat d -> value instanceof BigDecimal;
                case FloatFormat f -> value instanceof Double || value instanceof Float;
                default -> throw new AssertionError(format);
            };
        }
    }

    static String refusal(NumberParserException e) {
        return switch (e) {
            case NumberSyntaxException s -> "syntax " + s.reason() + " " + s.index();
            case NumberConstraintException c -> "constraint " + c.constraint() + " " + c.bound();
            case NumberLimitException l -> "limit " + l.limit() + " " + l.bound() + " " + l.index();
        };
    }

    /** Appends {@code value} by the write of its type. */
    static void write(Object format, StringBuilder sink, Object value) {
        switch (format) {
            case IntegerFormat i -> {
                switch (value) {
                    case Byte b -> i.write(sink, (byte) b);
                    case Short h -> i.write(sink, (short) h);
                    case Integer n -> i.write(sink, (int) n);
                    case Long l -> i.write(sink, (long) l);
                    case BigInteger b -> i.write(sink, b);
                    default -> throw new AssertionError(value);
                }
            }
            case DecimalFormat d -> d.write(sink, (BigDecimal) value);
            case FloatFormat f -> {
                switch (value) {
                    case Double d -> f.write(sink, (double) d);
                    case Float g -> f.write(sink, (float) g);
                    default -> throw new AssertionError(value);
                }
            }
            default -> throw new AssertionError(format);
        }
    }

    /** The text {@code format} writes for {@code value}, or its refusal, the sink holding something before. */
    static String written(Object format, Object value) {
        StringBuilder sink = new StringBuilder("~");
        try {
            write(format, sink, value);
            return "text " + sink.substring(1);
        } catch (NumberParserException e) {
            assertEquals("~", sink.toString(), "a refused write leaves the sink as it was");
            return refusal(e);
        } catch (NumberTextException e) {
            assertEquals("~", sink.toString(), "a refused write leaves the sink as it was");
            return "unwritable " + e.reason();
        }
    }

    /** What {@code format}'s read of {@code value}'s type answers of {@code text}. */
    static String read(Object format, Object value, String text) {
        try {
            Object answer = switch (format) {
                case IntegerFormat i -> switch (value) {
                    case Byte b -> i.readByte(text);
                    case Short h -> i.readShort(text);
                    case Integer n -> i.readInt(text);
                    case Long l -> i.readLong(text);
                    case BigInteger b -> i.readBigInteger(text);
                    default -> throw new AssertionError(value);
                };
                case DecimalFormat d -> d.readBigDecimal(text);
                case FloatFormat f -> value instanceof Float ? (Object) f.readFloat(text) : (Object) f.readDouble(text);
                default -> throw new AssertionError(format);
            };
            assertEquals(value.getClass(), answer.getClass());
            return "value " + key(answer);
        } catch (NumberParserException e) {
            return refusal(e);
        }
    }

    /** A value as equality of its type has it: a float by its bits, a decimal by its digits and its scale. */
    private static String key(Object value) {
        return switch (value) {
            case Double d -> Long.toHexString(Double.doubleToLongBits(d));
            case Float f -> Integer.toHexString(Float.floatToIntBits(f));
            case BigDecimal d -> d.unscaledValue() + "e" + -d.scale();
            default -> value.toString();
        };
    }

    /** The value a read of the written text gives back: a decimal of the scale its text can say. */
    private static Object readBack(Object value, boolean exponentRefused) {
        if (value instanceof BigDecimal d) {
            if (d.signum() == 0) {
                return BigDecimal.valueOf(0, Math.max(0, Math.min(d.scale(), 6_176)));
            }
            return exponentRefused && d.scale() < 0 ? d.setScale(0) : d;
        }
        return value;
    }

    /**
     * The value a float format's write writes for {@code value}: a value of the format's width, a {@code float} under
     * binary64 widened and a {@code double} under binary32 narrowed, which the caller has seen a {@code float} holds.
     */
    private static Object ofWidth(Object format, Object value) {
        if (format instanceof FloatFormat f) {
            boolean b32 = f.width() == FloatFormat.Width.BINARY32;
            if (b32 && value instanceof Double d) {
                return (float) (double) d;
            }
            if (!b32 && value instanceof Float g) {
                return (double) (float) g;
            }
        }
        return value;
    }

    /** Whether {@code format} is of binary32 and {@code value} a {@code double} no {@code float} holds exactly. */
    static boolean wider(Object format, Object value) {
        return format instanceof FloatFormat f && f.width() == FloatFormat.Width.BINARY32 && value instanceof Double d
                && !d.isNaN() && (double) (float) (double) d != d;
    }

    /** The write of {@code value} answers what a read of its text answers: the text, or the read's own refusal. */
    private static void assertAgrees(Format format, Object value) {
        if (wider(format.format(), value)) {
            assertEquals("unwritable WIDTH", written(format.format(), value), format.name() + ": " + value);
            return;
        }
        String text = expectedText(ofWidth(format.format(), value), format.exponentRefused());
        String read = read(format.format(), value, text);
        String written = written(format.format(), value);
        String what = format.name() + ": " + value.getClass().getSimpleName() + " " + key(value) + " as " + text;
        if (read.startsWith("value ")) {
            assertEquals("value " + key(readBack(value, format.exponentRefused())), read, what);
            assertEquals("text " + text, written, what);
        } else {
            assertEquals(read, written, what);
        }
    }

    // ---- the values and the formats

    static List<Object> values() {
        Random random = new Random(SEED);
        List<Object> values = new ArrayList<>();
        for (long l : new long[] {0, 1, -1, 7, -7, 9, 10, 99, 100, 101, 999, 1000, 1234, -1234, 12345, 255,
                Long.MAX_VALUE, Long.MIN_VALUE, Long.MAX_VALUE - 1, Long.MIN_VALUE + 1, 1L << 53, (1L << 53) + 1}) {
            values.add(l);
        }
        for (int i = 0; i < 300; i++) {
            values.add(random.nextLong() >> random.nextInt(64));
        }
        for (int i : new int[] {0, -1, 99, 1000, -1234, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
            values.add(i);
        }
        for (int i = 0; i < 100; i++) {
            values.add(random.nextInt() >> random.nextInt(32));
            values.add((short) random.nextInt());
            values.add((byte) random.nextInt());
        }
        for (short h : new short[] {0, -1, 999, Short.MAX_VALUE, Short.MIN_VALUE}) {
            values.add(h);
        }
        for (byte b : new byte[] {0, -1, 99, Byte.MAX_VALUE, Byte.MIN_VALUE}) {
            values.add(b);
        }
        for (double d : new double[] {0.0, -0.0, 1.0, -1.0, 0.1, 0.2, 0.3, 0.25, 1.5, 2.5, 100, 1000, 1e20, 1e21,
                1e22, 1e23, 1e-6, 1e-7, 1.5e-6, 123e-20, 1.0 / 3, 2.0 / 3, Math.PI, 99.99, 0.1 + 0.2, 1e300, 1e-300,
                Double.MAX_VALUE, Double.MIN_VALUE, Double.MIN_NORMAL, Math.nextDown(Double.MIN_NORMAL),
                2 * Double.MIN_VALUE, 3 * Double.MIN_VALUE, 1000 * Double.MIN_VALUE, Math.nextUp(0.1),
                Math.nextDown(0.1), Math.nextUp(100.0), 9007199254740992.0, 9007199254740994.0, 1.2345678901234568e20,
                Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            values.add(d);
        }
        for (int i = 0; i < 400; i++) {
            double d = Double.longBitsToDouble(random.nextLong());
            values.add(Double.isNaN(d) ? random.nextGaussian() : d);
            values.add(Math.round(random.nextGaussian() * 1e6) / 100.0);
        }
        for (float f : new float[] {0f, -0f, 1f, 0.1f, 0.2f, 0.3f, 1.5f, 1e10f, 1e20f, 1e21f, 1e22f, 1e-7f,
                16777216f, 16777217f, Float.MAX_VALUE, Float.MIN_VALUE, Float.MIN_NORMAL, 2 * Float.MIN_VALUE,
                7 * Float.MIN_VALUE, Math.nextUp(0.1f), Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY}) {
            values.add(f);
        }
        for (int i = 0; i < 400; i++) {
            float f = Float.intBitsToFloat(random.nextInt());
            values.add(Float.isNaN(f) ? (float) random.nextGaussian() : f);
        }
        for (String i : new String[] {"0", "1", "-1", "9223372036854775808", "-9223372036854775809",
                "1" + "0".repeat(127), "9".repeat(128), "1" + "0".repeat(128), "-" + "9".repeat(1_024),
                "1" + "0".repeat(1_024), "1" + "0".repeat(5_000)}) {
            values.add(new BigInteger(i));
        }
        for (int i = 0; i < 100; i++) {
            values.add(new BigInteger(1 + random.nextInt(400), random).multiply(BigInteger.valueOf(
                    random.nextBoolean() ? 1 : -1)));
        }
        for (String d : new String[] {"0", "0.0", "0.00", "-0.0", "0E+3", "0E-7", "0E-6176", "0E-7000", "1", "-1",
                "1.50", "19.90", "1E+3", "1.23E+4", "100", "1E-6", "1E-7", "1.23E-7", "0.000001", "0.0000001",
                "1E+6144", "1E+6145", "1E-6176", "1E-6177", "9.99E+6144", "123456789.123456789", "1E+127",
                "1E+1000", "1" + "0".repeat(1_100)}) {
            values.add(new BigDecimal(d));
        }
        for (int i = 0; i < 400; i++) {
            BigInteger unscaled = new BigInteger(1 + random.nextInt(100), random);
            values.add(new BigDecimal(random.nextBoolean() ? unscaled : unscaled.negate(), random.nextInt(61) - 30));
        }
        return values;
    }

    static List<Format> formats() {
        List<Format> formats = new ArrayList<>();
        formats.add(Format.of("integer", IntegerFormat.builder().build()));
        formats.add(Format.of("integer, every switch", IntegerFormat.builder().allowPlusSign(true)
                .allowSeparators(true).allowRadixPrefixes(true).allowLeadingZeros(true).allowIntegralDecimals(true)
                .build()));
        formats.add(Format.of("integer, maxLength 6", IntegerFormat.builder().maxLength(6).build()));
        formats.add(Format.of("integer, minLength 4", IntegerFormat.builder().minLength(4).build()));
        formats.add(Format.of("integer, maxLength 1024", IntegerFormat.builder().maxLength(1_024).build()));
        formats.add(Format.of("integer, maxIntegerDigits 4", IntegerFormat.builder().maxIntegerDigits(4).build()));
        formats.add(Format.of("integer, maxIntegerDigits 15", IntegerFormat.builder().maxIntegerDigits(15).build()));
        formats.add(Format.of("integer, 0 to 100", IntegerFormat.builder().min(0).max(100).build()));
        formats.add(Format.of("integer, -1 to 100 exclusive", IntegerFormat.builder().exclusiveMin(-1)
                .exclusiveMax(100).build()));
        formats.add(Format.of("integer, min and exclusiveMax", IntegerFormat.builder().min(-50).exclusiveMax(500)
                .build()));
        formats.add(Format.of("integer, exclusiveMin and max", IntegerFormat.builder().exclusiveMin(-20).max(1_000)
                .build()));
        formats.add(Format.of("integer, multipleOf 3", IntegerFormat.builder().multipleOf(3).min(-1000).build()));
        formats.add(Format.of("integer, vast bounds", IntegerFormat.builder().min(BigInteger.TEN.pow(400).negate())
                .max(BigInteger.TEN.pow(400)).multipleOf(BigInteger.TEN.pow(30)).build()));
        formats.add(Format.of("integer, a long's own bounds", IntegerFormat.builder().min(Long.MIN_VALUE)
                .max(Long.MAX_VALUE).multipleOf(Long.MAX_VALUE).build()));

        formats.add(Format.of("decimal", DecimalFormat.builder().build(), false));
        formats.add(Format.of("decimal, no exponent", DecimalFormat.builder().refuseExponent(true).build(), true));
        formats.add(Format.of("decimal, widest", DecimalFormat.builder().refuseExponent(true).maxLength(1_024)
                .build(), true));
        formats.add(Format.of("decimal, maxLength 6", DecimalFormat.builder().maxLength(6).build(), false));
        formats.add(Format.of("decimal, minLength 4", DecimalFormat.builder().minLength(4).build(), false));
        formats.add(Format.of("decimal, digits", DecimalFormat.builder().maxIntegerDigits(4)
                .maxDecimalIntegerDigits(2).maxFractionDigits(3).build(), false));
        formats.add(Format.of("decimal, maxIntegerDigits 15", DecimalFormat.builder().maxIntegerDigits(15)
                .refuseExponent(true).build(), true));
        formats.add(Format.of("decimal, maxFractionDigits 10", DecimalFormat.builder().maxFractionDigits(10)
                .maxLength(30).build(), false));
        formats.add(Format.of("decimal, every switch", DecimalFormat.builder().allowPlusSign(true)
                .allowLeadingPoint(true).allowSeparators(true).allowLeadingZeros(true).build(), false));
        formats.add(Format.of("decimal, 0 to 100", DecimalFormat.builder().min(BigDecimal.ZERO)
                .max(new BigDecimal(100)).build(), false));
        formats.add(Format.of("decimal, -1 to 0.1 exclusive", DecimalFormat.builder()
                .exclusiveMin(BigDecimal.ONE.negate()).exclusiveMax(new BigDecimal("0.1")).build(), false));
        formats.add(Format.of("decimal, min and exclusiveMax", DecimalFormat.builder().min(BigDecimal.ONE.negate())
                .exclusiveMax(new BigDecimal("9.5")).build(), false));
        formats.add(Format.of("decimal, exclusiveMin and max", DecimalFormat.builder()
                .exclusiveMin(new BigDecimal("-0.5")).max(BigDecimal.TEN).build(), false));
        formats.add(Format.of("decimal, multipleOf 0.25", DecimalFormat.builder().multipleOf(new BigDecimal("0.25"))
                .build(), false));
        formats.add(Format.of("decimal, multipleOf 3", DecimalFormat.builder().multipleOf(BigDecimal.valueOf(3))
                .min(BigDecimal.valueOf(-1000)).build(), false));
        formats.add(Format.of("decimal, vast bounds", DecimalFormat.builder().max(new BigDecimal("1e400"))
                .min(new BigDecimal("-1e-400")).build(), false));
        formats.add(Format.of("decimal, a step of 1e-5", DecimalFormat.builder().refuseExponent(true)
                .min(new BigDecimal("1e-5")).multipleOf(new BigDecimal("1e-5")).build(), true));

        formats.add(Format.of("float", FloatFormat.builder().build(), false));
        formats.add(Format.of("float, special values", FloatFormat.builder().allowNan(true).allowInfinity(true)
                .build(), false));
        formats.add(Format.of("float, NaN alone", FloatFormat.builder().allowNan(true).build(), false));
        formats.add(Format.of("float, infinities alone", FloatFormat.builder().allowInfinity(true).build(), false));
        formats.add(Format.of("float, no exponent", FloatFormat.builder().refuseExponent(true).allowNan(true)
                .allowInfinity(true).build(), true));
        formats.add(Format.of("float, widest", FloatFormat.builder().refuseExponent(true).maxLength(1_024).build(),
                true));
        formats.add(Format.of("float, maxLength 6", FloatFormat.builder().maxLength(6).build(), false));
        formats.add(Format.of("float, minLength 4", FloatFormat.builder().minLength(4).allowNan(true)
                .allowInfinity(true).build(), false));
        formats.add(Format.of("float, digits", FloatFormat.builder().maxIntegerDigits(4).maxDecimalIntegerDigits(2)
                .maxFractionDigits(3).build(), false));
        formats.add(Format.of("float, maxIntegerDigits 15", FloatFormat.builder().maxIntegerDigits(15)
                .refuseExponent(true).build(), true));
        formats.add(Format.of("float, maxFractionDigits 10", FloatFormat.builder().maxFractionDigits(10)
                .maxLength(30).build(), false));
        formats.add(Format.of("float, every switch", FloatFormat.builder().allowPlusSign(true).allowLeadingPoint(true)
                .allowSeparators(true).allowLeadingZeros(true).allowNan(true).allowInfinity(true).allowHexFloats(true)
                .build(), false));
        formats.add(Format.of("float, 0 to 100", FloatFormat.builder().allowNan(true).allowInfinity(true).min(0)
                .max(100).build(), false));
        formats.add(Format.of("float, -1 to 0.1 exclusive", FloatFormat.builder().allowNan(true).allowInfinity(true)
                .exclusiveMin(-1).exclusiveMax(0.1).build(), false));
        formats.add(Format.of("float, min and exclusiveMax", FloatFormat.builder().min(-1).exclusiveMax(9.5).build(),
                false));
        formats.add(Format.of("float, exclusiveMin and max", FloatFormat.builder().exclusiveMin(-0.5).max(10).build(),
                false));
        formats.add(Format.of("float, refuseOverflow", FloatFormat.builder().refuseOverflow(true).build(), false));
        formats.add(Format.of("float, refuseSubnormal", FloatFormat.builder().refuseSubnormal(true).build(), false));
        formats.add(Format.of("float, refuseNegativeZero", FloatFormat.builder().refuseNegativeZero(true).build(),
                false));
        formats.add(Format.of("float, both refused, hex floats and bounds", FloatFormat.builder().refuseSubnormal(true)
                .refuseNegativeZero(true).allowHexFloats(true).allowNan(true).allowInfinity(true).min(-1e300)
                .exclusiveMax(1e300).build(), false));
        formats.add(Format.of("float, both refused, no exponent", FloatFormat.builder().refuseSubnormal(true)
                .refuseNegativeZero(true).refuseExponent(true).maxLength(1_024).build(), true));
        FloatFormat.Width b32 = FloatFormat.Width.BINARY32;
        formats.add(Format.of("float32", FloatFormat.builder().width(b32).build(), false));
        formats.add(Format.of("float32, special values", FloatFormat.builder().width(b32).allowNan(true)
                .allowInfinity(true).build(), false));
        formats.add(Format.of("float32, widest", FloatFormat.builder().width(b32).refuseExponent(true).maxLength(1_024)
                .build(), true));
        formats.add(Format.of("float32, refuseOverflow, both refused", FloatFormat.builder().width(b32)
                .refuseOverflow(true).refuseSubnormal(true).refuseNegativeZero(true).allowHexFloats(true).build(),
                false));
        formats.add(Format.of("float32, bounds no float holds", FloatFormat.builder().width(b32).allowNan(true)
                .allowInfinity(true).min(new BigDecimal("-0.1")).exclusiveMax(new BigDecimal("1e30")).build(), false));
        formats.add(Format.of("float32, exclusive bounds no float holds", FloatFormat.builder().width(b32)
                .exclusiveMin(new BigDecimal("-1e-40")).max(new BigDecimal("123.456")).build(), false));
        formats.add(Format.of("float64, bounds no double holds", FloatFormat.builder().allowNan(true)
                .allowInfinity(true).min(new BigDecimal("-0.1")).exclusiveMax(new BigDecimal("1e300")).build(), false));
        formats.add(Format.of("float64, an exclusive bound no double holds", FloatFormat.builder().allowNan(true)
                .allowInfinity(true).exclusiveMin(new BigDecimal("-0.30000000000000000001")).build(), false));
        return formats;
    }

    @Test
    void everyWriteAnswersWhatAReadOfItsTextAnswers() {
        List<Object> values = values();
        for (Format format : formats()) {
            for (Object value : values) {
                if (format.takes(value)) {
                    assertAgrees(format, value);
                }
            }
        }
    }

    // ---- the text written, case by case

    private static final IntegerFormat INTEGER = IntegerFormat.builder().build();
    private static final DecimalFormat DECIMAL = DecimalFormat.builder().build();
    private static final FloatFormat FLOAT = FloatFormat.builder().build();
    private static final FloatFormat FLOAT32 = FloatFormat.builder().width(FloatFormat.Width.BINARY32).build();
    private static final FloatFormat SPECIALS = FloatFormat.builder().allowNan(true).allowInfinity(true).build();
    private static final DecimalFormat DECIMAL_NO_EXPONENT = DecimalFormat.builder().refuseExponent(true).build();
    private static final FloatFormat FLOAT_NO_EXPONENT = FloatFormat.builder().refuseExponent(true).build();

    @Test
    void aDoubleIsWrittenAsECMAScriptWritesItsDigits() {
        Object[][] cases = {{0.1, "0.1"}, {0.3, "0.3"}, {0.1 + 0.2, "0.30000000000000004"}, {1.0, "1"}, {100.0, "100"},
            {1e20, "100000000000000000000"}, {1e21, "1e+21"}, {1e23, "1e+23"}, {1e-6, "0.000001"}, {1e-7, "1e-7"},
            {1.5e-6, "0.0000015"}, {123e-20, "1.23e-18"}, {1.0 / 3, "0.3333333333333333"},
            {9007199254740992.0, "9007199254740992"}, {1.2345678901234568e20, "123456789012345680000"},
            {Double.MAX_VALUE, "1.7976931348623157e+308"}, {Double.MIN_NORMAL, "2.2250738585072014e-308"},
            {Double.MIN_VALUE, "5e-324"}, {-2.5, "-2.5"}, {-0.0, "-0"}, {0.0, "0"}};
        for (Object[] c : cases) {
            assertEquals("text " + c[1], written(FLOAT, c[0]), c[1].toString());
        }
    }

    @Test
    void aFloatIsWrittenInTheDigitsThatReadBackAsAFloat() {
        Object[][] cases = {{0.1f, "0.1"}, {1.5f, "1.5"}, {16777216f, "16777216"}, {1e10f, "10000000000"},
            {1e21f, "1e+21"}, {Float.MAX_VALUE, "3.4028235e+38"}, {Float.MIN_VALUE, "1e-45"},
            {Float.MIN_NORMAL, "1.1754944e-38"}, {-0f, "-0"}};
        for (Object[] c : cases) {
            assertEquals("text " + c[1], written(FLOAT32, c[0]), c[1].toString());
            assertEquals("text " + c[1], written(FLOAT32, (double) (float) c[0]), "a double a float holds");
        }
        assertEquals("text 0.10000000149011612", written(FLOAT, 0.1f), "under binary64, the double it widens to");
        assertEquals("unwritable WIDTH", written(FLOAT32, 0.1), "no float holds the double 0.1");
        assertEquals("unwritable WIDTH", written(FLOAT32, 1e300));
        assertEquals("unwritable WIDTH", written(FLOAT32, Double.MIN_VALUE));
    }

    @Test
    void theJdksTwoDigitsAreWrittenAsOneWhereOneReadsBack() {
        assertEquals("4.9E-324", Double.toString(Double.MIN_VALUE));
        assertEquals("text 5e-324", written(FLOAT, Double.MIN_VALUE));
        assertEquals("1.4E-45", Float.toString(Float.MIN_VALUE));
        assertEquals("text 1e-45", written(FLOAT32, Float.MIN_VALUE));
    }

    @Test
    void anIntegerOfEachWidthIsWrittenAsItsDigits() {
        assertEquals("text -128", written(INTEGER, Byte.MIN_VALUE));
        assertEquals("text 32767", written(INTEGER, Short.MAX_VALUE));
        assertEquals("text -2147483648", written(INTEGER, Integer.MIN_VALUE));
        assertEquals("text 9223372036854775807", written(INTEGER, Long.MAX_VALUE));
        assertEquals("text -9223372036854775809", written(INTEGER, new BigInteger("-9223372036854775809")));
        IntegerFormat radix = IntegerFormat.builder().allowRadixPrefixes(true).allowSeparators(true).build();
        assertEquals("text 255", written(radix, 255), "a prefix is read, and none is written");
    }

    @Test
    void aDecimalIsWrittenWithItsScale() {
        Object[][] cases = {{"1.50", "1.50"}, {"19.90", "19.90"}, {"1E+3", "1e+3"}, {"1.23E+4", "1.23e+4"},
            {"1000", "1000"}, {"0.000001", "0.000001"}, {"1E-7", "1e-7"}, {"1.23E-7", "1.23e-7"}, {"-0.50", "-0.50"},
            {"0.00", "0.00"}, {"0E+3", "0"}, {"0E-7", "0e-7"}, {"0E-7000", "0e-6176"}};
        for (Object[] c : cases) {
            BigDecimal value = new BigDecimal(c[0].toString());
            assertEquals("text " + c[1], written(DECIMAL, value), c[0].toString());
            BigDecimal back = DECIMAL.readBigDecimal(c[1].toString());
            assertEquals(0, back.compareTo(value));
        }
        assertEquals(2, DECIMAL.readBigDecimal("1.50").scale());
        assertEquals(-3, DECIMAL.readBigDecimal("1e+3").scale());
    }

    /**
     * A zero's scale is held to 0 to 6,176 by a read, and a write writes a zero of the scale a read gives it, so a zero
     * of a negative scale or of a scale past 6,176 is written of another scale than it has: of a decimal and of each
     * part of a complex number.
     */
    @Test
    void aZeroIsWrittenOfTheScaleAReadGivesIt() {
        DecimalFormat plain = DecimalFormat.builder().refuseExponent(true).build();
        String[][] cases = {{"0E+17", "0", "0"}, {"0E+3", "0", "0"}, {"0.000", "0.000", "0.000"},
            {"0E-6176", "0e-6176", null}, {"0E-7000", "0e-6176", null}};
        for (String[] c : cases) {
            BigDecimal zero = new BigDecimal(c[0]);
            StringBuilder sink = new StringBuilder();
            DecimalFormat.STANDARD.write(sink, zero);
            assertEquals(c[1], sink.toString(), c[0]);
            assertEquals(Math.max(0, Math.min(6176, zero.scale())),
                    DecimalFormat.STANDARD.readBigDecimal(c[1]).scale());
            StringBuilder complex = new StringBuilder();
            ComplexFormat.STANDARD.write(complex, new Complex(zero, zero));
            assertEquals(c[1] + "+" + c[1] + "i", complex.toString(), c[0]);
            if (c[2] == null) {
                NumberConstraintException refused = assertThrows(NumberConstraintException.class,
                        () -> plain.write(new StringBuilder(), zero), c[0]);
                assertEquals(Constraint.MAX_LENGTH, refused.constraint(), c[0]);
            } else {
                StringBuilder written = new StringBuilder();
                plain.write(written, zero);
                assertEquals(c[2], written.toString(), c[0]);
            }
        }
    }

    /** For NaN the same value is NaN: one of any sign or payload is written .nan, and reads back as Double.NaN. */
    @Test
    void aNanOfAnySignOrPayloadIsWrittenAsNanAndReadBackAsTheCanonicalNan() {
        FloatFormat nans = FloatFormat.builder().allowNan(true).build();
        FloatFormat narrow = FloatFormat.builder().width(FloatFormat.Width.BINARY32).allowNan(true).build();
        for (long bits : new long[] {0x7ff8000000000000L, 0xfff8000000000000L, 0x7ff0000000000001L,
                0xfff0000000000123L}) {
            double nan = Double.longBitsToDouble(bits);
            StringBuilder sink = new StringBuilder();
            nans.write(sink, nan);
            narrow.write(sink.append(' '), nan);
            narrow.write(sink.append(' '), Float.intBitsToFloat(0xffc00001));
            assertEquals(".nan .nan .nan", sink.toString(), Long.toHexString(bits));
        }
        assertEquals(Double.doubleToRawLongBits(Double.NaN), Double.doubleToRawLongBits(nans.readDouble(".nan")));
        assertEquals(Float.floatToRawIntBits(Float.NaN), Float.floatToRawIntBits(narrow.readFloat(".nan")));
    }

    /**
     * A bound of -0.0 is answered as given by the rounded accessor, and as 0.0 by the decimal one, which holds no
     * negative zero; it judges as a bound of 0.0 does.
     */
    @Test
    void aBoundOfNegativeZeroIsAnsweredAsZeroByItsDecimalAndJudgesAsZero() {
        FloatFormat exclusive = FloatFormat.builder().exclusiveMin(-0.0).build();
        assertEquals(java.util.Optional.of(new BigDecimal("0.0")), exclusive.exclusiveMin());
        assertEquals(Double.doubleToRawLongBits(-0.0),
                Double.doubleToRawLongBits(exclusive.roundedExclusiveMin().getAsDouble()));
        FloatFormat positive = FloatFormat.builder().exclusiveMin(0.0).build();
        for (String text : new String[] {"0", "-0", "1e-300", "-1e-300"}) {
            assertEquals(positive.isValid(text), exclusive.isValid(text), text);
        }
        assertFalse(exclusive.isValid("0"));
        assertTrue(exclusive.isValid("1e-300"));
        FloatFormat inclusive = FloatFormat.builder().min(-0.0).build();
        assertEquals(java.util.Optional.of(new BigDecimal("0.0")), inclusive.min());
        assertTrue(inclusive.isValid("0") && inclusive.isValid("-0"));
    }

    @Test
    void aFormatThatRefusesAnExponentHasEveryValueWrittenPlain() {
        assertEquals("text 1000000000000000000000", written(FLOAT_NO_EXPONENT, 1e21));
        assertEquals("text 0.0000001", written(FLOAT_NO_EXPONENT, 1e-7));
        assertEquals("text 1000", written(DECIMAL_NO_EXPONENT, new BigDecimal("1E+3")));
        assertEquals(0, DECIMAL_NO_EXPONENT.readBigDecimal("1000").scale());
        assertEquals("constraint MAX_LENGTH 128", written(FLOAT_NO_EXPONENT, 1e300));
        assertEquals("constraint MAX_LENGTH 128", written(FLOAT_NO_EXPONENT, Double.MIN_VALUE));
        assertEquals("constraint MAX_LENGTH 128", written(DECIMAL_NO_EXPONENT, new BigDecimal("1E+1000")));
    }

    @Test
    void aSpecialValueIsWrittenWhereTheFormatAllowsItAndRefusedAsItsTextIsWhereItDoesNot() {
        assertEquals("text .nan", written(SPECIALS, Double.NaN));
        assertEquals("text .inf", written(SPECIALS, Double.POSITIVE_INFINITY));
        assertEquals("text -.inf", written(SPECIALS, Float.NEGATIVE_INFINITY));
        assertEquals("syntax NAN 0", written(FLOAT, Double.NaN));
        assertEquals("syntax INFINITY 0", written(FLOAT, Double.NEGATIVE_INFINITY), "at the sign");
        FloatFormat bounded = FloatFormat.builder().allowNan(true).allowInfinity(true).max(10).build();
        assertEquals("syntax NAN 0", written(bounded, Double.NaN), "a NaN under a bound is refused as a NaN");
        assertEquals("constraint MAX -1", written(bounded, Double.POSITIVE_INFINITY));
        assertEquals("text -.inf", written(bounded, Double.NEGATIVE_INFINITY));
    }

    /** A format of no special value refuses one for what it is, as the grammar with the switch off does. */
    @Test
    void aFormatOfNoSpecialValueRefusesOneForWhatItIs() {
        for (Runnable read : List.<Runnable>of(() -> IntegerFormat.builder().build().readLong(".nan"),
                () -> DecimalFormat.builder().build().readBigDecimal("[.nan]", 1, 5),
                () -> FloatFormat.builder().allowLeadingPoint(true).build().readFloat(".nan"))) {
            NumberSyntaxException e = assertThrows(NumberSyntaxException.class, read::run);
            assertEquals(NumberSyntaxException.Reason.NAN, e.reason());
        }
        NumberSyntaxException e = assertThrows(NumberSyntaxException.class,
                () -> IntegerFormat.builder().build().readInt("x-.inf", 1, 6));
        assertEquals(NumberSyntaxException.Reason.INFINITY, e.reason());
        assertEquals(1, e.index());
    }

    @Test
    void nanAndTheInfinitiesAreAllowedApart() {
        FloatFormat nan = FloatFormat.builder().allowNan(true).build();
        FloatFormat infinity = FloatFormat.builder().allowInfinity(true).build();
        assertTrue(Double.isNaN(nan.readDouble(".nan")));
        assertEquals("text .nan", written(nan, Double.NaN));
        assertEquals("syntax INFINITY 0", read(nan, 1.0, ".inf"));
        assertEquals("syntax INFINITY 0", read(nan, 1.0, "-.infinity"));
        assertEquals("syntax INFINITY 0", written(nan, Double.POSITIVE_INFINITY));
        assertEquals("syntax INFINITY 0", written(nan, Double.NEGATIVE_INFINITY));
        assertEquals("syntax CHARACTER 0", read(nan, 1.0, "+.inf"), "no switch allows the plus sign");
        assertEquals("syntax CHARACTER 1", read(nan, 1.0, ".infx"), "no special value goes on past its end");
        assertEquals(Double.NEGATIVE_INFINITY, infinity.readDouble("-.infinity"));
        assertEquals(Float.POSITIVE_INFINITY, infinity.readFloat(".inf"));
        assertEquals("text -.inf", written(infinity, Double.NEGATIVE_INFINITY));
        assertEquals("syntax NAN 0", read(infinity, 1.0, ".nan"));
        assertEquals("syntax NAN 0", written(infinity, Float.NaN));
        assertEquals("syntax CHARACTER 1", read(infinity, 1.0, ".NaN"), "a special value is lower case");
        // Where one is allowed, the point opens a special value, and what follows it is refused, as with both allowed.
        assertEquals("syntax CHARACTER 1", read(SPECIALS, 1.0, ".x"));
        assertEquals("syntax NAN 0", read(FLOAT, 1.0, ".nan"), "where neither is, it is refused for what it is");
        assertEquals("syntax CHARACTER 0", read(FLOAT, 1.0, ".nanx"), "and a text past one at its point");
    }

    @Test
    void oneReadTakesEverySpellingOfAFloat() {
        FloatFormat every = FloatFormat.builder().allowHexFloats(true).allowNan(true).allowInfinity(true)
                .allowSeparators(true).build();
        assertEquals(12.0, every.readDouble("0x1.8p3"));
        assertEquals(-12.0, every.readDouble("-0x1.8p3"));
        assertEquals(12.0f, every.readFloat("0x1.8p3"));
        FloatFormat every32 = FloatFormat.builder().width(FloatFormat.Width.BINARY32).allowHexFloats(true).build();
        assertEquals(0x1.fffffep127f, every32.readFloat("0x1.fffffep127"), "a binary32 hex float is read as one");
        assertEquals("value " + Integer.toHexString(Float.floatToIntBits(0x1.000004p0f)), read(every32, 1.0f,
                "0x1.000003p0"), "rounded once to a float, ties to even");
        assertEquals(1234.5, every.readDouble("1_234.5"));
        assertEquals(Double.POSITIVE_INFINITY, every.readDouble(".inf"));
        assertEquals(0x1.fffffffffffffp1023, every.readDouble("0x1.fffffffffffffp1023"));
        assertEquals(12.0, every.readDouble("[0x1.8p3]", 1, 8));
        assertEquals(read(every, 1.0, "0x1.8"), "syntax END 5", "a hex float's p exponent is required");
        assertEquals("syntax CHARACTER 1", read(FLOAT, 1.0, "0x1.8p3"), "no hex float where none is allowed");
        FloatFormat noExponent = FloatFormat.builder().allowHexFloats(true).refuseExponent(true).build();
        assertEquals(12.0, noExponent.readDouble("0x1.8p3"), "a p is no decimal's exponent");
        assertEquals("syntax CHARACTER 1", read(noExponent, 1.0, "1e3"));
        FloatFormat overflow = FloatFormat.builder().allowHexFloats(true).refuseOverflow(true).build();
        assertEquals("constraint REFUSE_OVERFLOW -1", read(overflow, 1.0, "0x1p1024"));
        assertEquals("limit WIDTH 32 0", read(overflow, 1.0f, "0x1p128"), "under binary64, a double no float holds");
        FloatFormat overflow32 = FloatFormat.builder().width(FloatFormat.Width.BINARY32).allowHexFloats(true)
                .refuseOverflow(true).build();
        assertEquals("constraint REFUSE_OVERFLOW -1", read(overflow32, 1.0f, "0x1p128"));
        assertEquals("constraint REFUSE_OVERFLOW -1", read(overflow32, 1.0, "1e39"), "the double read overflows too");
        assertEquals("constraint REFUSE_OVERFLOW -1", read(overflow, 1.0, "1e309"));
    }

    @Test
    void aNarrowerIntegerReadIsHeldToItsOwnTypesRange() {
        assertEquals((byte) 127, INTEGER.readByte("127"));
        assertEquals("limit RANGE 127 0", read(INTEGER, (byte) 0, "128"));
        assertEquals("limit RANGE -128 0", read(INTEGER, (byte) 0, "-129"));
        assertEquals("limit RANGE 32767 0", read(INTEGER, (short) 0, "32768"));
        assertEquals("limit RANGE -2147483648 0", read(INTEGER, 0, "-2147483649"));
        assertEquals("limit RANGE 2147483647 0", read(INTEGER, 0, "99999999999999999999"),
                "past a long's range is past an int's");
        assertEquals("limit RANGE -128 0", read(INTEGER, (byte) 0, "-99999999999999999999"));
        assertEquals("limit RANGE 9223372036854775807 0", read(INTEGER, 0L, "9223372036854775808"));
        assertEquals("syntax DECIMAL 1", read(INTEGER, (byte) 0, "1.5"));
        NumberLimitException e = assertThrows(NumberLimitException.class, () -> INTEGER.readShort("[40000]", 1, 6));
        assertEquals(1, e.index());
        assertEquals(Short.MAX_VALUE, e.bound());
        assertEquals("a value at index 1 past 32767, the end of the range a short holds", e.getMessage());
        IntegerFormat bounded = IntegerFormat.builder().max(1_000).build();
        assertEquals("limit RANGE 127 0", read(bounded, (byte) 0, "500"), "the range before the bounds");
        assertEquals("constraint MAX -1", read(bounded, (short) 0, "1001"));
        IntegerFormat integral = IntegerFormat.builder().allowIntegralDecimals(true).build();
        assertEquals((byte) 100, integral.readByte("1e2"));
        assertEquals("limit RANGE 127 0", read(integral, (byte) 0, "1e3"));
    }

    @Test
    void exclusiveBoundsAreKeptApartFromInclusiveOnes() {
        IntegerFormat integers = IntegerFormat.builder().min(0).exclusiveMax(50).build();
        assertEquals("constraint MIN -1", read(integers, 0, "-1"));
        assertEquals("constraint EXCLUSIVE_MAX -1", read(integers, 0, "50"));
        assertEquals("text 49", written(integers, 49L));
        IntegerFormat above = IntegerFormat.builder().exclusiveMin(5).max(100).build();
        assertEquals("constraint EXCLUSIVE_MIN -1", read(above, 0, "5"));
        assertEquals("constraint MAX -1", written(above, 101));
        DecimalFormat decimals = DecimalFormat.builder().exclusiveMin(BigDecimal.ZERO).max(BigDecimal.ONE).build();
        assertEquals("constraint EXCLUSIVE_MIN -1", read(decimals, BigDecimal.ONE, "0.0"));
        assertEquals("text 1.0", written(decimals, new BigDecimal("1.0")));
        FloatFormat floats = FloatFormat.builder().exclusiveMin(0).exclusiveMax(1).build();
        assertEquals("constraint EXCLUSIVE_MIN -1", read(floats, 1.0, "0"));
        assertEquals("constraint EXCLUSIVE_MIN -1", written(floats, -0.0), "a negative zero is zero");
        assertEquals("constraint EXCLUSIVE_MAX -1", written(floats, 1.0f));
        // Bounds that leave a fraction and no integer make a format, as the hub's rule makes a parser of them, which
        // refuses every value by the bound it breaks.
        IntegerFormat fraction = IntegerFormat.builder().exclusiveMin(1).exclusiveMax(2).build();
        assertEquals(Constraint.EXCLUSIVE_MIN, assertThrows(NumberConstraintException.class,
                () -> fraction.readInt("1")).constraint());
        assertEquals(Constraint.EXCLUSIVE_MAX, assertThrows(NumberConstraintException.class,
                () -> fraction.readInt("2")).constraint());
        assertThrows(IllegalArgumentException.class, () -> IntegerFormat.builder().min(5).exclusiveMax(5).build());
        assertThrows(IllegalArgumentException.class, () -> DecimalFormat.builder().exclusiveMin(BigDecimal.ONE)
                .max(BigDecimal.ONE).build());
        assertThrows(IllegalArgumentException.class, () -> FloatFormat.builder().min(1).exclusiveMax(1).build());
        // A side's bound is one or the other: the suite makes no parser of both, and no format is made of them.
        // Each names its two bounds' values, in each format alike.
        String lower = " are both set, and a lower bound is one or the other";
        String upper = " are both set, and an upper bound is one or the other";
        java.util.Map<String, Runnable> pairs = new java.util.LinkedHashMap<>();
        pairs.put("min 0 and exclusiveMin 5" + lower, () -> IntegerFormat.builder().min(0).exclusiveMin(5).build());
        pairs.put("max 100 and exclusiveMax 50" + upper, () -> IntegerFormat.builder().max(100).exclusiveMax(50).build());
        pairs.put("min 0 and exclusiveMin 1" + lower, () -> DecimalFormat.builder().min(BigDecimal.ZERO)
                .exclusiveMin(BigDecimal.ONE).build());
        pairs.put("max 10 and exclusiveMax 1" + upper, () -> DecimalFormat.builder().max(BigDecimal.TEN)
                .exclusiveMax(BigDecimal.ONE).build());
        pairs.put("min 0.0 and exclusiveMin 1.0" + lower, () -> FloatFormat.builder().min(0).exclusiveMin(1).build());
        pairs.put("max 10 and exclusiveMax 1.0" + upper, () -> FloatFormat.builder().max(new BigDecimal("10"))
                .exclusiveMax(1).build());
        pairs.forEach((message, both) -> assertEquals(message, assertThrows(IllegalArgumentException.class,
                both::run).getMessage()));
        // A bound no decimal holds is refused at build(), as every option is, and not when given.
        for (double special : new double[] {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            for (java.util.function.UnaryOperator<FloatFormat.Builder> bound : List.<java.util.function.UnaryOperator<
                    FloatFormat.Builder>>of(b -> b.min(special), b -> b.exclusiveMin(special), b -> b.max(special),
                    b -> b.exclusiveMax(special))) {
                FloatFormat.Builder given = bound.apply(FloatFormat.builder());
                IllegalArgumentException refused = assertThrows(IllegalArgumentException.class, given::build);
                assertTrue(refused.getMessage().endsWith(" is " + special + ", which no decimal holds: allowInfinity "
                        + "and allowNan admit or refuse the special values"), refused::getMessage);
            }
        }
        assertThrows(IllegalArgumentException.class, () -> IntegerFormat.builder().multipleOf(0).build());
        assertThrows(IllegalArgumentException.class, () -> IntegerFormat.builder().min(1).max(2).multipleOf(5)
                .build());
    }

    @Test
    void eachBoundRefusesAWriteAsItRefusesTheTextARead() {
        IntegerFormat integerDigits = IntegerFormat.builder().maxIntegerDigits(3).build();
        assertEquals("text 999", written(integerDigits, 999L));
        assertEquals("syntax CHARACTER 3", written(integerDigits, 1234L));
        assertEquals("syntax CHARACTER 4", written(integerDigits, (short) -1234));
        assertEquals("syntax CHARACTER 3", written(integerDigits, new BigInteger("1000")));
        FloatFormat floatDigits = FloatFormat.builder().maxIntegerDigits(3).maxFractionDigits(3).build();
        assertEquals("syntax CHARACTER 5", written(floatDigits, 0.1234));
        DecimalFormat decimalDigits = DecimalFormat.builder().maxIntegerDigits(3).maxFractionDigits(3).build();
        assertEquals("syntax CHARACTER 5", written(decimalDigits, new BigDecimal("1.2340")));
        IntegerFormat lengths = IntegerFormat.builder().minLength(3).maxLength(4).build();
        assertEquals("constraint MIN_LENGTH 3", written(lengths, (byte) 7));
        assertEquals("constraint MAX_LENGTH 4", written(lengths, 12345));
        assertEquals("text -123", written(lengths, -123L));
        IntegerFormat integers = IntegerFormat.builder().min(0).exclusiveMax(100).multipleOf(5).build();
        assertEquals("constraint MIN -1", written(integers, -1L));
        assertEquals("constraint EXCLUSIVE_MAX -1", written(integers, new BigInteger("100")));
        assertEquals("constraint MULTIPLE_OF -1", written(integers, 7));
        assertEquals("text 95", written(integers, (byte) 95));
        DecimalFormat decimals = DecimalFormat.builder().min(BigDecimal.ZERO).exclusiveMax(new BigDecimal("0.1"))
                .multipleOf(new BigDecimal("0.01")).build();
        assertEquals("constraint EXCLUSIVE_MAX -1", written(decimals, new BigDecimal("0.10")));
        assertEquals("constraint MULTIPLE_OF -1", written(decimals, new BigDecimal("0.015")));
        assertEquals("text 0.09", written(decimals, new BigDecimal("0.09")));
        assertEquals("limit EXPONENT 6144 -1", written(DECIMAL, new BigDecimal("1E+6145")));
        assertEquals("limit EXPONENT -6176 -1", written(DECIMAL, new BigDecimal("1E-6177")));
    }

    @Test
    void aFloatIsJudgedAsTheValueOfItsType() {
        FloatFormat max = FloatFormat.builder().max(0.1).build();
        assertTrue(new BigDecimal(0.1).compareTo(new BigDecimal("0.1")) > 0);
        assertEquals("text 0.1", written(max, 0.1));
        assertEquals("constraint MAX -1", written(max, Math.nextUp(0.1)));
        assertEquals("value " + Long.toHexString(Double.doubleToLongBits(0.1)), read(max, 1.0,
                "0.10000000000000000555"), "a text above 0.1 that reads as the double 0.1 is within it");
        assertEquals("constraint MAX -1", written(max, 0.1f), "under binary64 the float 0.1 is above the double 0.1");
        // Under binary32 the bound is rounded to a float too, so the float nearest 0.1 is within a max of 0.1.
        FloatFormat.Builder b32 = FloatFormat.builder().width(FloatFormat.Width.BINARY32);
        FloatFormat max32 = b32.max(new BigDecimal("0.1")).build();
        assertEquals("value " + Integer.toHexString(Float.floatToIntBits(0.1f)), read(max32, 1.0f, "0.1"));
        assertEquals("value " + Long.toHexString(Double.doubleToLongBits(0.1f)), read(max32, 1.0, "0.1"));
        assertEquals("text 0.1", written(max32, 0.1f));
        assertEquals("constraint MAX -1", written(max32, Math.nextUp(0.1f)));
        assertEquals("text 0.1", written(FloatFormat.builder().width(FloatFormat.Width.BINARY32).max(0.1).build(),
                0.1f), "a double bound is rounded to the float nearest it");
        FloatFormat below = FloatFormat.builder().width(FloatFormat.Width.BINARY32)
                .exclusiveMax(new BigDecimal("0.1")).build();
        assertEquals("constraint EXCLUSIVE_MAX -1", read(below, 1.0f, "0.0999999999"),
                "a text below 0.1 that rounds to the float nearest 0.1 is not below it");
        assertEquals("constraint EXCLUSIVE_MAX -1", read(below, 1.0, "0.0999999999"));
        assertFalse(below.isValid("0.0999999999"));
        assertEquals("value " + Integer.toHexString(Float.floatToIntBits(Math.nextDown(0.1f))), read(below, 1.0f,
                "0.099999994"));
    }

    @Test
    void aBoundIsRoundedOnceToTheWidthStraightFromItsDecimal() {
        // 1 + 2^-24 + 2^-60: above the midpoint of 1 and the next float, and nearer the midpoint than any other double.
        BigDecimal above = BigDecimal.ONE.add(BigDecimal.ONE.divide(BigDecimal.valueOf(2).pow(24)))
                .add(BigDecimal.ONE.divide(BigDecimal.valueOf(2).pow(60)));
        assertEquals(1.0f, (float) above.doubleValue(), "through a double, the tie goes to the even float, 1");
        assertEquals(Math.nextUp(1.0f), above.floatValue(), "straight to a float, it is the next one up");
        FloatFormat max = FloatFormat.builder().width(FloatFormat.Width.BINARY32).max(above).build();
        assertEquals("text 1.0000001", written(max, Math.nextUp(1.0f)));
        assertEquals("value " + Integer.toHexString(Float.floatToIntBits(Math.nextUp(1.0f))), read(max, 1.0f,
                "1.0000001"));
        FloatFormat max64 = FloatFormat.builder().max(above).build();
        assertEquals("constraint MAX -1", written(max64, (double) Math.nextUp(1.0f)), "binary64 holds its own nearest");
        assertEquals("text 1.0000000596046448", written(max64, 1 + 0x1p-24));
        assertEquals("text 1", written(max64, 1.0));
    }

    @Test
    void theBuilderRefusesBoundsThatLeaveNoValueOfTheWidth() {
        FloatFormat.Width b32 = FloatFormat.Width.BINARY32;
        IllegalArgumentException far = assertThrows(IllegalArgumentException.class,
                () -> FloatFormat.builder().width(b32).max(new BigDecimal("1e39")).build());
        assertEquals("max rounds to an infinity, past the greatest finite binary32", far.getMessage());
        assertThrows(IllegalArgumentException.class, () -> FloatFormat.builder().width(b32).min(1e39).build());
        assertThrows(IllegalArgumentException.class,
                () -> FloatFormat.builder().exclusiveMax(new BigDecimal("1e309")).build());
        assertThrows(IllegalArgumentException.class,
                () -> FloatFormat.builder().width(b32).max(Double.POSITIVE_INFINITY).build());
        FloatFormat.builder().max(new BigDecimal("1e39")).build();
        // 0.1 and 0.10000000001 are one float, so nothing is between two exclusive bounds at it.
        assertThrows(IllegalArgumentException.class, () -> FloatFormat.builder().width(b32)
                .exclusiveMin(new BigDecimal("0.1")).exclusiveMax(new BigDecimal("0.10000000001")).build());
        FloatFormat.builder().exclusiveMin(new BigDecimal("0.1")).exclusiveMax(new BigDecimal("0.10000000001")).build();
        float f = 0.1f;
        assertThrows(IllegalArgumentException.class, () -> FloatFormat.builder().width(b32).exclusiveMin(f)
                .exclusiveMax(Math.nextUp(f)).build(), "adjacent floats leave none between them");
        FloatFormat one = FloatFormat.builder().width(b32).exclusiveMin(f).exclusiveMax(Math.nextUp(Math.nextUp(f)))
                .build();
        assertEquals("value " + Integer.toHexString(Float.floatToIntBits(Math.nextUp(f))), read(one, 1.0f,
                "0.10000001"));
        FloatFormat.builder().width(b32).min(f).max(new BigDecimal("0.1")).build();
        assertThrows(IllegalArgumentException.class, () -> FloatFormat.builder().width(b32).min(f)
                .exclusiveMax(new BigDecimal("0.1")).build());
        assertThrows(IllegalArgumentException.class,
                () -> FloatFormat.builder().exclusiveMin(Double.POSITIVE_INFINITY).build());
        assertThrows(NullPointerException.class, () -> FloatFormat.builder().width(null));
        assertEquals(FloatFormat.Width.BINARY64, FloatFormat.builder().build().width());
    }

    @Test
    void aBinary64FormatsFloatReadAnswersOnlyAValueAFloatHolds() {
        assertEquals("limit WIDTH 32 0", read(FLOAT, 1.0f, "0.1"));
        assertEquals("value " + Integer.toHexString(Float.floatToIntBits(0.5f)), read(FLOAT, 1.0f, "0.5"));
        assertEquals("value " + Integer.toHexString(Float.floatToIntBits(0.1f)), read(FLOAT, 1.0f,
                "0.10000000149011612"));
        assertEquals("limit WIDTH 32 1", refusal(assertThrows(NumberLimitException.class,
                () -> FLOAT.readFloat("[0.1]", 1, 4))));
        FloatFormat max = FloatFormat.builder().max(0).build();
        assertEquals("limit WIDTH 32 0", read(max, 1.0f, "0.1"), "the width before the bounds");
        assertEquals("constraint MAX -1", read(max, 1.0f, "0.5"));
        assertEquals(java.util.OptionalDouble.empty(), FLOAT.tryReadFloat("0.1"));
        assertEquals(java.util.OptionalDouble.of(0.5), FLOAT.tryReadFloat("0.5"));
        assertTrue(FLOAT.isValid("0.1"), "the check is the double's");
    }

    @Test
    void nothingIsRoundedToFitABound() {
        DecimalFormat places = DecimalFormat.builder().maxFractionDigits(3).build();
        assertEquals("syntax CHARACTER 5", written(places, new BigDecimal("1.23456789")));
        assertEquals("text 1.235", written(places, new BigDecimal("1.235")));
        assertEquals("syntax CHARACTER 5", written(FloatFormat.builder().maxFractionDigits(3).build(), 1.23456789));
        DecimalFormat integers = DecimalFormat.builder().multipleOf(BigDecimal.ONE).build();
        assertEquals("constraint MULTIPLE_OF -1", written(integers, new BigDecimal("2.5")));
        assertEquals("text 2.0", written(integers, new BigDecimal("2.0")));
    }

    @Test
    void aValueOfMoreDigitsThanTheBoundIsRefusedBeforeItsTextIsMade() {
        BigInteger vast = BigInteger.TEN.pow(1_000_000);
        long started = System.nanoTime();
        assertEquals("constraint MAX_LENGTH 128", written(INTEGER, vast));
        assertEquals("constraint MAX_LENGTH 128", written(DECIMAL, new BigDecimal(vast)));
        assertTrue(System.nanoTime() - started < 1_000_000_000L, "no million digits written out");
        assertEquals("constraint MAX_LENGTH 128", written(INTEGER, BigInteger.TEN.pow(128)));
        assertEquals("text 1" + "0".repeat(127), written(INTEGER, BigInteger.TEN.pow(127)));
    }

    @Test
    void aRefusedWriteHoldsNothingOfTheValue() {
        IntegerFormat integers = IntegerFormat.builder().max(10).build();
        DecimalFormat decimals = DecimalFormat.builder().maxFractionDigits(2).max(BigDecimal.TEN).build();
        FloatFormat floats = FloatFormat.builder().maxFractionDigits(2).max(10).build();
        for (Object[] c : new Object[][] {{integers, 987654321L}, {floats, 31415.9265},
                {decimals, new BigDecimal("27182.818")}, {integers, new BigInteger("4242424242")}, {floats, 271.82f},
                {integers, 31415}, {integers, (short) 27182}}) {
            NumberParserException e = assertThrows(NumberParserException.class,
                    () -> write(c[0], new StringBuilder(), c[1]));
            String digits = c[1].toString().replace("-", "").replace(".", "");
            for (int i = 0; i + 3 <= digits.length(); i++) {
                assertFalse(e.getMessage().contains(digits.substring(i, i + 3)), e.getMessage());
            }
            assertEquals(null, e.getCause());
        }
    }

    @Test
    void aWriteAppendsToWhatTheSinkHolds() {
        StringBuilder sink = new StringBuilder("[");
        INTEGER.write(sink, 1);
        sink.append(',');
        FLOAT.write(sink, 2.5);
        sink.append(',');
        DECIMAL.write(sink, new BigDecimal("3.50"));
        assertEquals("[1,2.5,3.50", sink.toString());
        assertThrows(NullPointerException.class, () -> INTEGER.write(null, 1L));
        assertThrows(NullPointerException.class, () -> FLOAT.write(null, 1.0));
        assertThrows(NullPointerException.class, () -> DECIMAL.write(sink, (BigDecimal) null));
        assertThrows(NullPointerException.class, () -> INTEGER.write(sink, (BigInteger) null));
    }

    // ---- refusals the caller owns

    /** A caller's refusal: its own exception, of its own wording, and nothing of the library's. */
    static final class Refused extends RuntimeException {
        Refused(String what) {
            super(what, null, false, false);
        }
    }

    static final TestRefusals.Reads READ = new TestRefusals.Reads() {
        @Override
        RuntimeException syntax(CharSequence text, int begin, int end, NumberSyntaxException.Reason reason,
                                       int index) {
            return new Refused("read syntax " + reason + " " + index + " of [" + begin + ", " + end + ")");
        }

        @Override
        RuntimeException constraint(CharSequence text, int begin, int end, Constraint constraint, int bound) {
            return new Refused("read constraint " + constraint + " " + bound + " of [" + begin + ", " + end + ")");
        }

        @Override
        RuntimeException limit(CharSequence text, int begin, int end, NumberLimitException.Limit limit,
                                      long bound, int index) {
            return new Refused("read limit " + limit + " " + bound + " " + index + " of [" + begin + ", " + end
                    + ")");
        }
    };

    static final TestRefusals.Writes WRITE = new TestRefusals.Writes() {
        @Override
        public RuntimeException syntax(NumberSyntaxException.Reason reason, int index) {
            return new Refused("write syntax " + reason + " " + index);
        }

        @Override
        RuntimeException constraint(Constraint constraint, int bound) {
            return new Refused("write constraint " + constraint + " " + bound);
        }

        @Override
        public RuntimeException limit(NumberLimitException.Limit limit, long bound) {
            return new Refused("write limit " + limit + " " + bound);
        }

        @Override
        RuntimeException unwritable(NumberTextException.Reason reason) {
            return new Refused("write unwritable " + reason);
        }
    };

    private static String refused(Runnable call) {
        return assertThrows(Refused.class, call::run).getMessage();
    }

    @Test
    void aRefusalBoundAtConfigurationIsWhatAReadAndAWriteThrow() {
        IntegerFormat integers = IntegerFormat.builder().maxLength(6).max(1_000).readRefusal(READ)
                .writeRefusal(WRITE).build();
        assertEquals("read syntax CHARACTER 2 of [1, 4)", refused(() -> integers.readInt("[1x2]", 1, 4)));
        assertEquals("read constraint MAX_LENGTH 6 of [0, 7)", refused(() -> integers.readLong("1234567")));
        assertEquals("read constraint MAX -1 of [0, 4)", refused(() -> integers.readShort("1001")));
        assertEquals("read limit RANGE 127 0 of [0, 3)", refused(() -> integers.readByte("128")));
        assertEquals("read limit RANGE 32767 0 of [0, 6)", refused(() -> integers.readShort("999999")),
                "a range before a bound");
        assertEquals("read constraint MAX -1 of [0, 4)", refused(() -> integers.readBigInteger("1001")));
        assertEquals("write constraint MAX_LENGTH 6", refused(() -> integers.write(new StringBuilder(), 1234567)));
        assertEquals("write constraint MAX -1", refused(() -> integers.write(new StringBuilder(), (short) 1001)));
        IntegerFormat longs = IntegerFormat.builder().maxLength(32).readRefusal(READ).build();
        assertEquals("read limit RANGE 9223372036854775807 0 of [0, 19)",
                refused(() -> longs.readLong("9223372036854775808")));
        assertEquals("read limit RANGE -2147483648 0 of [0, 20)", refused(() -> longs.readInt("-9223372036854775809")));

        DecimalFormat decimals = DecimalFormat.builder().maxFractionDigits(2).readRefusal(READ).writeRefusal(WRITE)
                .build();
        assertEquals("read syntax CHARACTER 4 of [0, 5)", refused(() -> decimals.readBigDecimal("1.234")));
        assertEquals("read limit EXPONENT 6144 -1 of [0, 7)", refused(() -> decimals.readBigDecimal("1e+6145")));
        assertEquals("write syntax CHARACTER 4", refused(() -> decimals.write(new StringBuilder(),
                new BigDecimal("1.234"))));
        assertEquals("write limit EXPONENT 6144", refused(() -> decimals.write(new StringBuilder(),
                new BigDecimal("1E+6145"))));

        FloatFormat floats = FloatFormat.builder().allowHexFloats(true).refuseOverflow(true).min(0)
                .readRefusal(READ).writeRefusal(WRITE).build();
        assertEquals("read syntax END 4 of [0, 4)", refused(() -> floats.readDouble("0x1.")));
        assertEquals("read constraint REFUSE_OVERFLOW -1 of [0, 5)", refused(() -> floats.readFloat("1e309")));
        assertEquals("read constraint MIN -1 of [0, 2)", refused(() -> floats.readDouble("-1")));
        assertEquals("write syntax NAN 0", refused(() -> floats.write(new StringBuilder(), Double.NaN)));
        assertEquals("read syntax INFINITY 2 of [2, 7)", refused(() -> floats.readDouble("[[-.inf]", 2, 7)),
                "a special value of a range is refused at its first character, counted from the text's start");
        assertEquals("read syntax NAN 1 of [1, 5)", refused(() -> floats.readFloat("[.nan]", 1, 5)));
        assertEquals("write constraint MIN -1", refused(() -> floats.write(new StringBuilder(), -1f)));
    }

    @Test
    void theLibrarysRefusalIsWhatAFormatGivenNoneThrows() {
        assertEquals(NumberSyntaxException.class, IntegerFormat.ReadRefusal.throwing().syntax("x", 0, 1, INTEGER,
                NumberSyntaxException.Reason.CHARACTER, 0).getClass());
        assertEquals(NumberTextException.Reason.WIDTH, ((NumberTextException) FloatFormat.WriteRefusal.throwing()
                .unwritable(FloatFormat.STANDARD, NumberTextException.Reason.WIDTH)).reason());
        assertEquals("limit RANGE 127 3", refusal((NumberParserException) IntegerFormat.ReadRefusal.throwing()
                .limit("[[[128", 3, 6, INTEGER, NumberLimitException.Limit.RANGE, 127, 3)), "a range names its start");
        assertEquals("limit EXPONENT 6144 -1", refusal((NumberParserException) DecimalFormat.ReadRefusal.throwing()
                .limit("1e9999", 0, 6, DecimalFormat.STANDARD, NumberLimitException.Limit.EXPONENT, 6144, -1)));
        assertEquals("limit RANGE 127 4", refusal((NumberParserException) IntegerFormat.ReadRefusal.throwing()
                .limit("[[[128", 3, 6, INTEGER, NumberLimitException.Limit.RANGE, 127, 4)), "the index handed is kept");
        assertEquals("limit WIDTH 32 3", refusal((NumberParserException) FloatFormat.ReadRefusal.throwing()
                .limit("[[[0.1", 3, 6, FLOAT, NumberLimitException.Limit.WIDTH, 32, 3)), "a width names its start");
        IntegerFormat four = IntegerFormat.builder().maxLength(4).build();
        assertEquals("constraint MAX_LENGTH 4", refusal((NumberParserException) IntegerFormat.WriteRefusal.throwing()
                .length(four, Constraint.MAX_LENGTH, 5, 4)), "the bound is the format's");
        assertEquals("constraint MAX_LENGTH 128", refusal((NumberParserException) IntegerFormat.WriteRefusal
                .throwing().length(INTEGER, Constraint.MAX_LENGTH, 129, 128)), "the default in force");
        IntegerFormat given = IntegerFormat.builder().readRefusal(IntegerFormat.ReadRefusal.throwing())
                .writeRefusal(IntegerFormat.WriteRefusal.throwing()).build();
        assertEquals(read(INTEGER, 0, "1x"), read(given, 0, "1x"));
        assertThrows(NullPointerException.class, () -> IntegerFormat.builder().readRefusal(null));
        assertThrows(NullPointerException.class, () -> FloatFormat.builder().writeRefusal(null));
    }

    // ---- the surface

    /** Each public method {@code type} declares, as its return type, its name and its parameter types. */
    static Set<String> surface(Class<?> type) {
        return Arrays.stream(type.getDeclaredMethods()).filter(m -> Modifier.isPublic(m.getModifiers()))
                .map(m -> m.getReturnType().getSimpleName() + " " + m.getName() + Arrays.stream(m.getParameterTypes())
                        .map(Class::getSimpleName).collect(Collectors.joining(", ", "(", ")")))
                .collect(Collectors.toSet());
    }

    /** A check of each type named, as {@code boolean isWritable(type)}. */
    static Set<String> checksOfValues(String... types) {
        return Arrays.stream(types).map(type -> "boolean isWritable(" + type + ")").collect(Collectors.toSet());
    }

    /**
     * The public methods of {@code format} but its readers of an option, each a method of no parameter that is not
     * {@code builder()}, which {@link #readsEachOption} holds, and the checks of values {@code expected} names, each
     * held here and taken away.
     */
    static Set<String> operations(Class<?> format, Set<String> expected) {
        Set<String> all = surface(format);
        assertTrue(all.containsAll(expected), () -> format.getSimpleName() + " lacks " + expected);
        return all.stream().filter(m -> !m.endsWith("()") || m.equals("Builder builder()"))
                .filter(m -> !expected.contains(m)).collect(Collectors.toSet());
    }

    /**
     * A format reads each option its builder takes, by the option's name with no parameter, and reads nothing else
     * but the ceiling of its {@code maxLength}: the refusals are not read.
     */
    static void readsEachOption(Class<?> format) {
        Set<String> options = Arrays.stream(format.getDeclaredClasses()).filter(c -> c.getSimpleName().equals("Builder"))
                .flatMap(c -> Arrays.stream(c.getDeclaredMethods())).filter(m -> Modifier.isPublic(m.getModifiers()))
                .map(Method::getName).filter(n -> !n.equals("build") && !n.endsWith("Refusal"))
                .collect(Collectors.toSet());
        Set<String> readers = Arrays.stream(format.getDeclaredMethods()).filter(m -> Modifier.isPublic(m.getModifiers()))
                .filter(m -> !Modifier.isStatic(m.getModifiers()) && m.getParameterCount() == 0).map(Method::getName)
                .collect(Collectors.toCollection(java.util.HashSet::new));
        // A float format reads each bound as it was given and as it is rounded to the width.
        readers.removeIf(n -> n.startsWith("rounded") && options.contains(Character.toLowerCase(n.charAt(7))
                + n.substring(8)));
        assertTrue(readers.remove("maxLengthCeiling"), format.getSimpleName());
        assertEquals(options, readers, format.getSimpleName());
    }

    /**
     * What every format has beside its family's reads and writes: the read and the write of a {@code String}, the
     * check, and a try read of {@code String} and of each type {@code tries} names, as its answer and its name.
     */
    static Set<String> checks(String... tries) {
        Set<String> checks = new java.util.HashSet<>(Set.of("String readString(CharSequence)",
                "String readString(CharSequence, int, int)", "void write(StringBuilder, String)",
                "boolean isValid(CharSequence)", "boolean isValid(CharSequence, int, int)",
                "boolean isWritable(CharSequence)",
                "Optional tryReadString(CharSequence)", "Optional tryReadString(CharSequence, int, int)"));
        for (String each : tries) {
            String[] answerAndName = each.split(" ");
            checks.add(answerAndName[0] + " tryRead" + answerAndName[1] + "(CharSequence)");
            checks.add(answerAndName[0] + " tryRead" + answerAndName[1] + "(CharSequence, int, int)");
        }
        return checks;
    }

    /** The read of each type, named {@code read} and the type's name, whole and of a range. */
    private static Set<String> reads(String... types) {
        Set<String> reads = new java.util.HashSet<>();
        for (String type : types) {
            String name = "read" + Character.toUpperCase(type.charAt(0)) + type.substring(1);
            reads.add(type + " " + name + "(CharSequence)");
            reads.add(type + " " + name + "(CharSequence, int, int)");
        }
        return reads;
    }

    private static Set<String> union(Set<String> a, Set<String> b) {
        Set<String> all = new java.util.HashSet<>(a);
        all.addAll(b);
        return all;
    }

    /**
     * The unsigned reads and writes of an {@code int} and a {@code long}, of ltr8-io/ltr8-number#84: each read and its
     * try read named {@code readUnsigned} and {@code tryReadUnsigned} and the type's name, the writes
     * {@code writeUnsigned}, and their checks {@code isWritableUnsigned}.
     */
    private static final Set<String> UNSIGNED = Set.of("int readUnsignedInt(CharSequence)",
            "int readUnsignedInt(CharSequence, int, int)", "long readUnsignedLong(CharSequence)",
            "long readUnsignedLong(CharSequence, int, int)", "OptionalInt tryReadUnsignedInt(CharSequence)",
            "OptionalInt tryReadUnsignedInt(CharSequence, int, int)", "OptionalLong tryReadUnsignedLong(CharSequence)",
            "OptionalLong tryReadUnsignedLong(CharSequence, int, int)", "void writeUnsigned(StringBuilder, int)",
            "void writeUnsigned(StringBuilder, long)", "boolean isWritableUnsigned(int)",
            "boolean isWritableUnsigned(long)");

    @Test
    void eachFormatReadsAndWritesItsFamilysTypesByOneRule() {
        assertEquals(union(union(union(union(reads("byte", "short", "int", "long", "BigInteger"),
                Set.of("void write(StringBuilder, byte)", "void write(StringBuilder, short)",
                        "void write(StringBuilder, int)", "void write(StringBuilder, long)",
                        "void write(StringBuilder, BigInteger)")), Set.of("Builder builder()")),
                checks("OptionalInt Byte", "OptionalInt Short", "OptionalInt Int", "OptionalLong Long",
                        "Optional BigInteger")), UNSIGNED), operations(IntegerFormat.class, checksOfValues("byte",
                "short", "int", "long", "BigInteger")));
        assertEquals(union(union(reads("BigDecimal"), Set.of("void write(StringBuilder, BigDecimal)",
                "Builder builder()")), checks("Optional BigDecimal")), operations(DecimalFormat.class,
                checksOfValues("BigDecimal")));
        // A float format reads and writes a BigDecimal too: the exact decimal of a value of its width.
        assertEquals(union(union(reads("float", "double", "BigDecimal"), Set.of("void write(StringBuilder, float)",
                "void write(StringBuilder, double)", "void write(StringBuilder, BigDecimal)", "Builder builder()")),
                checks("OptionalDouble Float", "OptionalDouble Double", "Optional BigDecimal")),
                operations(FloatFormat.class, checksOfValues("float", "double", "BigDecimal")));
        for (Class<?> format : List.of(IntegerFormat.class, DecimalFormat.class, FloatFormat.class,
                RationalFormat.class, ComplexFormat.class)) {
            readsEachOption(format);
        }
        for (Class<?> type : List.of(IntegerFormat.class, DecimalFormat.class, FloatFormat.class)) {
            assertTrue(Modifier.isFinal(type.getModifiers()));
            for (Method m : type.getDeclaredMethods()) {
                assertEquals(List.of(), Arrays.stream(m.getExceptionTypes()).toList(), m.toString());
            }
        }
    }

    /**
     * The public instance methods of {@code format} of the parameters {@code parameters} and the answer {@code type},
     * among the unsigned ones, whose name holds {@code Unsigned}, where {@code unsigned}, and among the rest where not.
     */
    private static long ofShape(boolean unsigned, Class<?> format, Class<?> type, Class<?>... parameters) {
        return Arrays.stream(format.getMethods()).filter(m -> !Modifier.isStatic(m.getModifiers()))
                .filter(m -> m.getName().contains("Unsigned") == unsigned)
                .filter(m -> m.getReturnType() == type && Arrays.equals(m.getParameterTypes(), parameters)).count();
    }

    private static long ofShape(Class<?> format, Class<?> type, Class<?>... parameters) {
        return ofShape(false, format, type, parameters);
    }

    /**
     * Each host type a format reads and writes has exactly one read and one write of each plain shape, so that a caller
     * binds them by signature alone: {@code (CharSequence)T}, {@code (CharSequence, int, int)T} and
     * {@code (StringBuilder, T)void}. No other type is read in the plain shape, the check's {@code boolean} apart. The
     * unsigned reads and writes of an {@code int} and a {@code long} have the shapes of the signed ones, which no
     * signature parts: they are apart by the rule of names, and of the methods whose name holds {@code Unsigned}, each
     * shape is one.
     */
    @Test
    void eachHostTypeHasOneReadAndOneWriteOfEachPlainShape() {
        for (Class<?> type : List.of(int.class, long.class)) {
            assertEquals(1, ofShape(true, IntegerFormat.class, type, CharSequence.class), type::getName);
            assertEquals(1, ofShape(true, IntegerFormat.class, type, CharSequence.class, int.class, int.class),
                    type::getName);
            assertEquals(1, ofShape(true, IntegerFormat.class, void.class, StringBuilder.class, type), type::getName);
            assertEquals(1, ofShape(true, IntegerFormat.class, boolean.class, type), type::getName);
        }
        java.util.Map<Class<?>, List<Class<?>>> hosts = java.util.Map.of(
                IntegerFormat.class, List.of(byte.class, short.class, int.class, long.class, BigInteger.class,
                        String.class),
                DecimalFormat.class, List.of(BigDecimal.class, String.class),
                FloatFormat.class, List.of(float.class, double.class, BigDecimal.class, String.class),
                RationalFormat.class, List.of(Rational.class, String.class),
                ComplexFormat.class, List.of(Complex.class, String.class));
        hosts.forEach((format, types) -> {
            for (Class<?> type : types) {
                String name = format.getSimpleName() + " " + type.getSimpleName();
                assertEquals(1, ofShape(format, type, CharSequence.class), name);
                assertEquals(1, ofShape(format, type, CharSequence.class, int.class, int.class), name);
                assertEquals(1, ofShape(format, void.class, StringBuilder.class, type), name);
            }
            Set<Class<?>> read = Arrays.stream(format.getMethods()).filter(m -> !Modifier.isStatic(m.getModifiers()))
                    .filter(m -> !m.getName().contains("Unsigned"))
                    .filter(m -> Arrays.equals(m.getParameterTypes(), new Class<?>[] {CharSequence.class}))
                    .map(Method::getReturnType).filter(t -> t != boolean.class && !t.getSimpleName().startsWith("Optional"))
                    .collect(Collectors.toSet());
            assertEquals(Set.copyOf(types), read, format.getSimpleName());
        });
    }

    @Test
    void eachBuilderHasOnlyItsFamilysSwitches() {
        Set<String> shared = Set.of("Builder allowPlusSign(boolean)", "Builder allowSeparators(boolean)",
                "Builder allowRadixPrefixes(boolean)", "Builder allowLeadingZeros(boolean)",
                "Builder maxIntegerDigits(long)", "Builder minLength(long)", "Builder maxLength(long)",
                "Builder readRefusal(ReadRefusal)", "Builder writeRefusal(WriteRefusal)");
        Set<String> fractions = Set.of("Builder allowLeadingPoint(boolean)", "Builder refuseExponent(boolean)",
                "Builder maxDecimalIntegerDigits(long)", "Builder maxFractionDigits(long)");
        Set<String> integerBounds = new java.util.HashSet<>();
        for (String bound : List.of("min", "exclusiveMin", "max", "exclusiveMax", "multipleOf")) {
            integerBounds.add("Builder " + bound + "(long)");
            integerBounds.add("Builder " + bound + "(BigInteger)");
        }
        // An integer format takes every switch and bound of the grammar, as the hub's integer formats do.
        assertEquals(union(union(union(shared, fractions), integerBounds), Set.of("Builder allowSpecialValues(boolean)",
                "Builder allowIntegralDecimals(boolean)", "Builder size(IntegerSize)", "IntegerFormat build()")),
                surface(IntegerFormat.Builder.class));
        assertEquals(union(union(shared, fractions), Set.of("Builder min(BigDecimal)",
                "Builder exclusiveMin(BigDecimal)", "Builder max(BigDecimal)", "Builder exclusiveMax(BigDecimal)",
                "Builder multipleOf(BigDecimal)", "DecimalFormat build()")), surface(DecimalFormat.Builder.class));
        assertEquals(union(union(shared, fractions), Set.of("Builder allowNan(boolean)",
                "Builder allowInfinity(boolean)", "Builder allowHexFloats(boolean)", "Builder refuseOverflow(boolean)",
                "Builder refuseSubnormal(boolean)", "Builder refuseNegativeZero(boolean)",
                "Builder min(double)", "Builder exclusiveMin(double)", "Builder max(double)",
                "Builder exclusiveMax(double)", "Builder min(BigDecimal)", "Builder exclusiveMin(BigDecimal)",
                "Builder max(BigDecimal)", "Builder exclusiveMax(BigDecimal)", "Builder width(Width)",
                "FloatFormat build()")), surface(FloatFormat.Builder.class));
    }

    @Test
    void theParserWritesNothing() {
        assertEquals(Set.of(), surface(NumberParser.class).stream().filter(m -> m.contains(" write"))
                .collect(Collectors.toSet()));
    }

    @Test
    void theWriterOfPlacesIsUnchanged() {
        DecimalWriter rfc9651 = DecimalWriter.builder().maxFractionDigits(3).minFractionDigits(1)
                .rounding(DecimalRounding.HALF_EVEN).maxIntegerDigits(12).build();
        assertEquals("2.0", rfc9651.write(new BigDecimal("2.0005")));
        assertEquals("constraint MAX_INTEGER_DIGITS 12", refusal(assertThrows(NumberConstraintException.class,
                () -> rfc9651.write(new BigDecimal("1E+12")))));
        assertEquals(Constraint.MAX_INTEGER_DIGITS, Constraint.valueOf("MAX_INTEGER_DIGITS"));
    }
}
