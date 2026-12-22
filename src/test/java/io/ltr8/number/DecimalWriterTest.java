package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import io.ltr8.number.NumberConstraintException.Constraint;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * {@link DecimalWriter} against an oracle of the JDK's own: the value rounded by {@link BigDecimal#setScale} with the
 * matching {@link RoundingMode}, its digits before the point counted from its plain text, and its text built from
 * {@link BigDecimal#toPlainString} by trimming zeros, over generated values, the ties and the carries.
 */
class DecimalWriterTest {

    /** What the writer of these options answers for {@code value}, built apart from the writer. */
    private static String expected(BigDecimal value, Integer max, int min, RoundingMode mode, Integer maxInteger) {
        BigDecimal v = max != null && value.scale() > max ? value.setScale(max, mode) : value;
        String plain = v.abs().toPlainString();
        int point = plain.indexOf('.');
        String whole = point < 0 ? plain : plain.substring(0, point);
        StringBuilder fraction = new StringBuilder(point < 0 ? "" : plain.substring(point + 1));
        while (fraction.length() > min && fraction.charAt(fraction.length() - 1) == '0') {
            fraction.setLength(fraction.length() - 1);
        }
        while (fraction.length() < min) {
            fraction.append('0');
        }
        String integer = whole.replaceFirst("^0+(?=.)", "");
        if (maxInteger != null && !integer.equals("0") && integer.length() > maxInteger) {
            return "refused " + maxInteger;
        }
        boolean zero = v.signum() == 0;
        return (zero || v.signum() > 0 ? "" : "-") + integer + (fraction.isEmpty() ? "" : "." + fraction);
    }

    private static String written(DecimalWriter writer, BigDecimal value) {
        try {
            return writer.write(value);
        } catch (NumberConstraintException e) {
            assertEquals(Constraint.MAX_INTEGER_DIGITS, e.constraint());
            return "refused " + e.bound();
        }
    }

    private static DecimalWriter writer(Integer max, int min, DecimalRounding rounding, Integer maxInteger) {
        DecimalWriter.Builder b = DecimalWriter.builder().minFractionDigits(min).rounding(rounding);
        if (max != null) {
            b.maxFractionDigits(max);
        }
        if (maxInteger != null) {
            b.maxIntegerDigits(maxInteger);
        }
        return b.build();
    }

    private static int checked;

    private static void assertWrites(BigDecimal value, Integer max, int min, DecimalRounding rounding,
            Integer maxInteger) {
        RoundingMode mode = rounding == DecimalRounding.HALF_EVEN ? RoundingMode.HALF_EVEN : RoundingMode.HALF_UP;
        String expected = expected(value, max, min, mode, maxInteger);
        String text = written(writer(max, min, rounding, maxInteger), value);
        assertEquals(expected, text, () -> value + " under " + max + "/" + min + "/" + rounding + "/" + maxInteger);
        if (!text.startsWith("refused")) {
            BigDecimal rounded = max != null && value.scale() > max ? value.setScale(max, mode) : value;
            assertEquals(0, new BigDecimal(text).compareTo(rounded), text);
        }
        checked++;
    }

    /** The values every option setting writes: ties, carries, zeros of every scale, and the sign. */
    private static List<BigDecimal> values() {
        List<BigDecimal> values = new ArrayList<>();
        for (String s : List.of("0", "-0", "0.000", "0E+5", "0E-9", "1", "-1", "1.5", "2.5", "-2.5", "0.5", "-0.5",
                "9.9995", "-9.9995", "99.995", "999999999999.9995", "999999999999.9994", "-999999999999.9996",
                "0.0005", "-0.0005", "-0.0004", "0.0015", "0.0025", "0.0035", "2.0005", "1.2345", "1E+3", "1E+11",
                "1E+12", "-1E+12", "123456789012", "1234567890123", "0.1", "1.50", "100", "1E-1024", "5E-1025",
                "1E+1023", "9.5", "19.5", "0.00049999", "0.00050001", "-1.00050001")) {
            values.add(new BigDecimal(s));
        }
        return values;
    }

    @Test
    void everySettingWritesWhatTheJdkRoundsTo() {
        checked = 0;
        List<Integer> maxes = new ArrayList<>(List.of(0, 1, 2, 3, 4, 10, 1_024));
        maxes.add(null);
        List<Integer> integers = new ArrayList<>(List.of(1, 2, 12, 15, 1_024));
        integers.add(null);
        for (BigDecimal value : values()) {
            for (Integer max : maxes) {
                for (int min : new int[] {0, 1, 3}) {
                    if (max != null && min > max) {
                        continue;
                    }
                    for (DecimalRounding rounding : DecimalRounding.values()) {
                        for (Integer maxInteger : integers) {
                            assertWrites(value, max, min, rounding, maxInteger);
                        }
                    }
                }
            }
        }
        assertEquals(true, checked > 3_000, "" + checked);
    }

    @Test
    void generatedValuesWriteWhatTheJdkRoundsTo() {
        Random random = new Random(9651);
        for (int i = 0; i < 40_000; i++) {
            BigInteger unscaled = new BigInteger(random.nextInt(80), random);
            if (random.nextBoolean()) {
                unscaled = unscaled.negate();
            }
            if (random.nextInt(4) == 0) {
                // A tie at some place: a 5 last.
                unscaled = unscaled.multiply(BigInteger.TEN).add(BigInteger.valueOf(unscaled.signum() < 0 ? -5 : 5));
            }
            BigDecimal value = new BigDecimal(unscaled, random.nextInt(40) - 15);
            Integer max = random.nextInt(5) == 0 ? null : random.nextInt(8);
            int min = random.nextInt((max == null ? 8 : max) + 1);
            Integer maxInteger = random.nextInt(3) == 0 ? null : 1 + random.nextInt(20);
            DecimalRounding rounding = DecimalRounding.values()[random.nextInt(2)];
            assertWrites(value, max, min, rounding, maxInteger);
        }
    }

    /** RFC 9651's Decimal, section 4.1.5, and the hub's examples. */
    @Test
    void rfc9651sDecimal() {
        DecimalWriter rfc = DecimalWriter.builder().maxFractionDigits(3).minFractionDigits(1).maxIntegerDigits(12)
                .build();
        assertEquals("1000.0", rfc.write(new BigDecimal("1E+3")));
        assertEquals("2.0", rfc.write(new BigDecimal("2.0005")));
        assertEquals("2.002", rfc.write(new BigDecimal("2.0015")));
        assertEquals("10.0", rfc.write(new BigDecimal("9.9995")));
        assertEquals("0.0", rfc.write(new BigDecimal("-0.0005")));
        assertEquals("-0.002", rfc.write(new BigDecimal("-0.0015")));
        assertEquals("-0.002", rfc.write(new BigDecimal("-0.0025")));
        assertEquals("0.0", rfc.write(new BigDecimal("-0.000")));
        assertEquals("-1.5", rfc.write(new BigDecimal("-1.50")));
        assertEquals("999999999999.999", rfc.write(new BigDecimal("999999999999.999")));
        assertEquals("999999999999.999", rfc.write(new BigDecimal("999999999999.9994")));
        NumberConstraintException carried = assertThrows(NumberConstraintException.class,
                () -> rfc.write(new BigDecimal("999999999999.9995")));
        assertEquals(Constraint.MAX_INTEGER_DIGITS, carried.constraint());
        assertEquals(12, carried.bound());
        assertThrows(NumberConstraintException.class, () -> rfc.write(new BigDecimal("1E+6144")));
        assertEquals("0.0", rfc.write(new BigDecimal("1E-6176")));
        DecimalWriter away = DecimalWriter.builder().maxFractionDigits(3).rounding(DecimalRounding.HALF_AWAY_FROM_ZERO)
                .build();
        assertEquals("-0.001", away.write(new BigDecimal("-0.0005")));
        assertEquals("0.003", away.write(new BigDecimal("0.0025")));
        assertEquals("1", DecimalWriter.builder().build().write(new BigDecimal("1.000")));
        assertEquals("100", DecimalWriter.builder().build().write(new BigDecimal("1E+2")));
        assertEquals("0.00000001", DecimalWriter.builder().build().write(new BigDecimal("1E-8")));
    }

    private static final DecimalWriter RFC = DecimalWriter.builder().maxFractionDigits(3).minFractionDigits(1)
            .maxIntegerDigits(12).build();
    private static final DecimalWriter RFC_AWAY = DecimalWriter.builder().maxFractionDigits(3).minFractionDigits(1)
            .maxIntegerDigits(12).rounding(DecimalRounding.HALF_AWAY_FROM_ZERO).build();

    /** {@code unscaled} times ten to {@code exponent}. */
    private static BigDecimal of(String unscaled, int exponent) {
        return new BigDecimal(new BigInteger(unscaled), Math.negateExact(exponent));
    }

    /** What each RFC 9651 writer answers, in a time far under a division by ten to the value's scale. */
    private static void assertRfc(String even, String away, BigDecimal value) {
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            assertEquals(even, written(RFC, value), "half_even");
            assertEquals(away, written(RFC_AWAY, value), "half_away_from_zero");
        });
    }

    /**
     * A value of a vast scale is rounded from its precision and its own digits, with no division by ten to the places
     * dropped: below half a unit of the last place it is zero, and at the edge a comparison with half of one.
     */
    @Test
    void aVastScaleCostsTheValuesOwnDigits() {
        assertRfc("0.0", "0.0", of("1", -1_000_000_000));
        assertRfc("0.0", "0.0", of("-1", -1_000_000_000));
        assertRfc("0.0", "0.0", of("0", -1_000_000_000));
        assertRfc("0.0", "0.001", of("5" + "0".repeat(2_000), -2_004));
        assertRfc("0.0", "-0.001", of("-5" + "0".repeat(2_000), -2_004));
        assertRfc("0.001", "0.001", of("5" + "0".repeat(1_999) + "1", -2_004));
        assertRfc("-0.001", "-0.001", of("-5" + "0".repeat(1_999) + "1", -2_004));
        assertRfc("0.0", "0.0", of("4" + "9".repeat(2_000), -2_004));
        assertRfc("0.0", "0.0", of("9".repeat(2_000), -2_004));
        assertRfc("0.001", "0.001", of("9".repeat(2_001), -2_004));
        assertRfc("refused 12", "refused 12", of("1", 1_000_000_000));
        assertRfc("refused 12", "refused 12", of("1", Integer.MAX_VALUE));
        assertRfc("0.0", "0.0", of("1", -Integer.MAX_VALUE));
        assertRfc("0.0", "0.0", new BigDecimal(BigInteger.ONE, Integer.MAX_VALUE));
        assertRfc("0.0", "0.0", new BigDecimal(BigInteger.TEN.pow(5_000).negate(), Integer.MAX_VALUE));
        assertRfc("0.0", "0.0", new BigDecimal(BigInteger.ZERO, Integer.MIN_VALUE));
        assertRfc("refused 12", "refused 12", new BigDecimal(BigInteger.ONE, Integer.MIN_VALUE));
        assertRfc("refused 12", "refused 12", new BigDecimal(BigInteger.TEN.pow(5_000), Integer.MIN_VALUE));
        DecimalWriter none = DecimalWriter.builder().build();
        DecimalWriter widest = DecimalWriter.builder().maxFractionDigits(1_024).build();
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            assertEquals("0", widest.write(new BigDecimal(BigInteger.ONE, Integer.MAX_VALUE)));
            assertEquals("0", DecimalWriter.builder().maxFractionDigits(0).build()
                    .write(new BigDecimal(BigInteger.valueOf(-7), Integer.MAX_VALUE)));
            assertEquals("1", none.write(of("1" + "0".repeat(3_000), -3_000)));
            BigInteger fifteens = BigInteger.TEN.pow(100_000).multiply(BigInteger.valueOf(-15));
            assertEquals("-1.5", none.write(new BigDecimal(fifteens, 100_001)));
            assertEquals("1", none.write(new BigDecimal(BigInteger.TEN.pow(100_000), 100_000)));
            assertEquals("1", none.write(new BigDecimal(BigInteger.TEN.pow(1_000_000), 1_000_000)));
            assertEquals("0." + "0".repeat(99_999) + "1", none.write(of("1", -100_000)));
            assertEquals("1" + "0".repeat(100_000), none.write(of("1", 100_000)));
            assertEquals("-1" + "0".repeat(3_000_000) + ".0", DecimalWriter.builder().minFractionDigits(1).build()
                    .write(of("-1", 3_000_000)));
            assertEquals("0." + "0".repeat(2_999_999) + "1", none.write(of("1", -3_000_000)));
        });
    }

    /** A zero of any exponent has no digit before its point, and no bound refuses it. */
    @Test
    void aZeroOfAnyExponent() {
        DecimalWriter one = DecimalWriter.builder().maxIntegerDigits(1).build();
        assertEquals("0", one.write(of("0", 5)));
        assertEquals("0", one.write(of("0", Integer.MAX_VALUE)));
        assertEquals("0", one.write(of("0", -5)));
        assertEquals("0.00", DecimalWriter.builder().minFractionDigits(2).maxIntegerDigits(1).build()
                .write(of("0", 1_000)));
        assertEquals("0.0", RFC.write(of("0", 12)));
    }

    /**
     * Generated values whose scale runs from below the places kept to far past the value's precision, against the
     * JDK's {@code setScale} where that is cheap, and against zero beyond: every value of more places dropped than
     * digits is below a tenth of a unit of the last place.
     */
    @Test
    void scalesFarPastThePrecisionOnBothSides() {
        Random random = new Random(2026_12_23L);
        for (int i = 0; i < 20_000; i++) {
            BigInteger unscaled = new BigInteger(1 + random.nextInt(120), random).add(BigInteger.ONE);
            if (random.nextBoolean()) {
                unscaled = unscaled.negate();
            }
            int precision = new BigDecimal(unscaled).precision();
            int places = random.nextInt(6);
            int scale = places + precision + random.nextInt(9) - 6;
            Integer maxInteger = random.nextBoolean() ? null : 1 + random.nextInt(40);
            DecimalRounding rounding = DecimalRounding.values()[random.nextInt(2)];
            int min = random.nextInt(places + 1);
            assertWrites(new BigDecimal(unscaled, scale), places, min, rounding, maxInteger);
            assertWrites(new BigDecimal(unscaled, -scale), places, min, rounding, maxInteger);
            int vast = places + precision + 1 + random.nextInt(Integer.MAX_VALUE - places - precision - 1);
            String zero = min == 0 ? "0" : "0." + "0".repeat(min);
            assertEquals(zero, written(writer(places, min, rounding, maxInteger), new BigDecimal(unscaled, vast)));
        }
    }

    /** A double reaches the writer through its shortest text, as the class says. */
    @Test
    void aDoubleThroughItsShortestText() {
        DecimalWriter three = DecimalWriter.builder().maxFractionDigits(3).build();
        assertEquals("0.002", three.write(BigDecimal.valueOf(0.0025)));
        assertEquals("0.003", three.write(new BigDecimal(0.0025)));
    }

    /** Each option's range, the second of an option given twice, and no null. */
    @Test
    void eachOptionsRange() {
        for (int bad : new int[] {Integer.MIN_VALUE, -1, 1_025, Integer.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class, () -> DecimalWriter.builder().maxFractionDigits(bad).build());
            assertThrows(IllegalArgumentException.class, () -> DecimalWriter.builder().minFractionDigits(bad).build());
            assertThrows(IllegalArgumentException.class, () -> DecimalWriter.builder().maxIntegerDigits(bad).build());
        }
        assertThrows(IllegalArgumentException.class, () -> DecimalWriter.builder().maxIntegerDigits(0).build());
        assertThrows(IllegalArgumentException.class,
                () -> DecimalWriter.builder().maxFractionDigits(2).minFractionDigits(3).build());
        assertThrows(IllegalArgumentException.class,
                () -> DecimalWriter.builder().minFractionDigits(3).maxFractionDigits(2).build());
        DecimalWriter.builder().maxFractionDigits(0).minFractionDigits(0).maxIntegerDigits(1).build();
        DecimalWriter.builder().maxFractionDigits(1_024).minFractionDigits(1_024).maxIntegerDigits(1_024).build();
        DecimalWriter.builder().minFractionDigits(1_024).build();
        DecimalWriter.builder().maxIntegerDigits(0).maxIntegerDigits(1).build();
        assertEquals("1.000", DecimalWriter.builder().maxFractionDigits(1).maxFractionDigits(3).minFractionDigits(3)
                .build().write(BigDecimal.ONE));
        assertThrows(NullPointerException.class, () -> DecimalWriter.builder().rounding(null));
        assertThrows(NullPointerException.class, () -> DecimalWriter.builder().build().write(null));
    }
}
