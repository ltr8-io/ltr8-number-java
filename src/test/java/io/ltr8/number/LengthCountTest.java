package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.NumberConstraintException.Constraint;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * The count a length's refusal is handed: of a write, the code points of the text it would have written, exactly, made
 * or not; of a read, the text's code points, and none, -1, where the text is within {@code maxLength} and an integer
 * read with {@code allowIntegralDecimals} has more digits than it written out (the owner's ruling, 2026-12-28).
 */
class LengthCountTest {

    /** What a refusal was last handed: its method's name, and a length's count and bound. */
    private static final class Handed {
        String method;
        long count;
        long bound;
    }

    /**
     * A refusal of {@code type} that records a length's count and bound: a proxy, so that one recorder serves every
     * format's read and write refusals, whose other methods record their name alone.
     */
    private static <T> T recording(Class<T> type, Handed handed) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            handed.method = method.getName();
            if (method.getName().equals("length")) {
                handed.count = (Long) args[args.length - 2];
                handed.bound = (Long) args[args.length - 1];
            }
            return new IllegalStateException(method.getName());
        }));
    }

    /** The count {@code write} hands its length refusal, or the text's own length where it writes. */
    private static long written(Handed handed, Function<StringBuilder, Object> write) {
        StringBuilder sink = new StringBuilder();
        handed.method = null;
        try {
            write.apply(sink);
        } catch (IllegalStateException refused) {
            assertEquals("length", handed.method, "the write is refused for its length alone");
            return handed.count;
        }
        return sink.length();
    }

    private static IntegerFormat integers(long maxLength, Handed handed) {
        return IntegerFormat.builder().maxLength(maxLength).allowIntegralDecimals(true)
                .readRefusal(recording(IntegerFormat.ReadRefusal.class, handed))
                .writeRefusal(recording(IntegerFormat.WriteRefusal.class, handed)).build();
    }

    /** 10^k, its neighbours either side, and each negated. */
    private static List<BigInteger> nearPowers(int fromK, int toK) {
        List<BigInteger> values = new ArrayList<>();
        for (int k = fromK; k <= toK; k++) {
            BigInteger power = BigInteger.TEN.pow(k);
            for (BigInteger v : new BigInteger[] {power.subtract(BigInteger.ONE), power, power.add(BigInteger.ONE)}) {
                values.add(v);
                values.add(v.negate());
            }
        }
        return values;
    }

    @Test
    void aRefusedWriteOfABigIntegerIsHandedItsTextsCount() {
        Handed handed = new Handed();
        IntegerFormat json = integers(128, handed);
        BigInteger e155 = BigInteger.TEN.pow(155);
        BigInteger e200 = BigInteger.TEN.pow(200);
        for (BigInteger v : new BigInteger[] {e155, e155.subtract(BigInteger.ONE), e200, e200.negate()}) {
            assertEquals(v.toString().length(), written(handed, sink -> {
                json.write(sink, v);
                return null;
            }), "the count of " + v.bitLength() + " bits");
            assertEquals(128, handed.bound);
        }
        IntegerFormat wide = integers(1_024, handed);
        BigInteger e1240 = BigInteger.TEN.pow(1_240);
        assertEquals(1_241, written(handed, sink -> {
            wide.write(sink, e1240);
            return null;
        }));
        assertEquals(1_024, handed.bound);
    }

    @Test
    void aWriteNearAPowerOfTenIsCountedExactlyUnderEitherLength() {
        Handed handed = new Handed();
        // Under 100 every value here is past 4 bits a digit of the bound, whose text is not made; under 128 it is made.
        for (long maxLength : new long[] {100, 128}) {
            IntegerFormat format = integers(maxLength, handed);
            for (BigInteger v : nearPowers(127, 130)) {
                long count = written(handed, sink -> {
                    format.write(sink, v);
                    return null;
                });
                assertEquals(v.toString().length(), count, v.signum() + " near 10^" + (v.abs().toString().length() - 1)
                        + " under " + maxLength);
            }
        }
    }

    @Test
    void theCountOfABigIntegerIsItsTextsLength() {
        for (BigInteger v : nearPowers(1, 1_500)) {
            assertEquals(v.toString().length(), Formats.characters(v), "near 10^" + (v.abs().toString().length() - 1));
        }
        Random random = new Random(20261228);
        for (int bits = 1; bits <= 4_000; bits++) {
            for (int i = 0; i < 4; i++) {
                BigInteger v = new BigInteger(bits, random).setBit(bits - 1);
                v = i % 2 == 0 ? v : v.negate();
                assertEquals(v.toString().length(), Formats.characters(v), bits + " bits");
            }
        }
        // Of b bits, the least and the greatest.
        for (int bits = 1; bits <= 4_000; bits++) {
            BigInteger least = BigInteger.ONE.shiftLeft(bits - 1);
            BigInteger greatest = BigInteger.ONE.shiftLeft(bits).subtract(BigInteger.ONE);
            assertEquals(least.toString().length(), Formats.characters(least), bits + " bits, least");
            assertEquals(greatest.toString().length(), Formats.characters(greatest), bits + " bits, greatest");
        }
        assertEquals(1, Formats.characters(BigInteger.ZERO));
    }

    @Test
    void aRefusedWriteOfADecimalIsHandedItsTextsCount() {
        Handed handed = new Handed();
        // Under 100 every value here is of more digits than the bound, whose text is not made; under 128 some are not.
        for (long maxLength : new long[] {100, 128}) {
            DecimalFormat exponents = DecimalFormat.builder().maxLength(maxLength)
                    .writeRefusal(recording(DecimalFormat.WriteRefusal.class, handed)).build();
            DecimalFormat plain = DecimalFormat.builder().maxLength(maxLength).refuseExponent(true)
                    .writeRefusal(recording(DecimalFormat.WriteRefusal.class, handed)).build();
            for (BigInteger unscaled : nearPowers(127, 130)) {
                for (int scale : new int[] {0, 1, 5, 128, 129, 140, -1, -5}) {
                    BigDecimal v = new BigDecimal(unscaled, scale);
                    assertEquals(v.toString().length(), written(handed, sink -> {
                        exponents.write(sink, v);
                        return null;
                    }), v.precision() + " digits, scale " + scale);
                    assertEquals(v.toPlainString().length(), written(handed, sink -> {
                        plain.write(sink, v);
                        return null;
                    }), v.precision() + " digits, scale " + scale + ", with no exponent");
                }
            }
        }
    }

    @Test
    void aRefusedWriteOfARationalIsHandedItsTextsCount() {
        Handed handed = new Handed();
        // Under 100 every part here is past 4 bits a digit of the bound, whose text is not made; under 128 it is made.
        for (long maxLength : new long[] {100, 128}) {
            RationalFormat format = RationalFormat.builder().maxLength(maxLength)
                    .writeRefusal(recording(RationalFormat.WriteRefusal.class, handed)).build();
            List<BigInteger> parts = nearPowers(127, 130);
            for (BigInteger numerator : parts) {
                for (BigInteger denominator : parts) {
                    if (denominator.signum() < 0) {
                        continue;
                    }
                    assertEquals((numerator + "/" + denominator).length(), written(handed, sink -> {
                        format.write(sink, numerator, denominator);
                        return null;
                    }), numerator + "/" + denominator);
                }
            }
        }
    }

    @Test
    void aRefusedWriteOfAComplexNumberIsHandedItsTextsCount() {
        Handed handed = new Handed();
        for (long maxLength : new long[] {100, 128}) {
            ComplexFormat format = ComplexFormat.builder().maxLength(maxLength)
                    .writeRefusal(recording(ComplexFormat.WriteRefusal.class, handed)).build();
            ComplexFormat plain = ComplexFormat.builder().maxLength(maxLength).refuseExponent(true)
                    .writeRefusal(recording(ComplexFormat.WriteRefusal.class, handed)).build();
            for (BigInteger unscaled : nearPowers(127, 130)) {
                for (int scale : new int[] {0, 1, 129, -3}) {
                    BigDecimal real = new BigDecimal(unscaled, scale);
                    BigDecimal imaginary = new BigDecimal(unscaled.negate(), -scale);
                    assertEquals(complex(real, imaginary, BigDecimal::toString), written(handed, sink -> {
                        format.write(sink, real, imaginary);
                        return null;
                    }), real + " and " + imaginary);
                    assertEquals(complex(real, imaginary, BigDecimal::toPlainString), written(handed, sink -> {
                        plain.write(sink, real, imaginary);
                        return null;
                    }), real + " and " + imaginary + ", with no exponent");
                }
            }
        }
    }

    private static long complex(BigDecimal real, BigDecimal imaginary, Function<BigDecimal, String> text) {
        return text.apply(real).length() + 1 + text.apply(imaginary.abs()).length() + 1;
    }

    @Test
    void aTextWithinTheBoundWhoseIntegerWrittenOutIsPastItHandsNoCount() {
        // Under 128 and under 9: the greatest power read, the least refused, a text of digits past the bound, and a
        // text past the bound whose value is past it too.
        for (long maxLength : new long[] {128, 9}) {
            int bound = (int) maxLength;
            String greatest = "1e" + (bound - 1);
            String least = "1e" + bound;
            String digits = "1".repeat(bound + 1);
            String both = digits + "e5";
            Handed handed = new Handed();
            IntegerFormat format = integers(maxLength, handed);
            IntegerFormat own = IntegerFormat.builder().maxLength(maxLength).allowIntegralDecimals(true).build();

            assertEquals(BigInteger.TEN.pow(bound - 1), format.readBigInteger(greatest));
            assertTrue(format.tryReadBigInteger(greatest).isPresent());
            assertTrue(format.isValid(greatest));

            for (String text : new String[] {least, "-" + least, digits, both}) {
                long count = text.length() > bound ? text.length() : -1;
                String what = text.length() + " code points under " + bound;
                assertEquals(count, read(handed, () -> format.readBigInteger(text)), what);
                assertEquals(bound, handed.bound);
                assertEquals(count, read(handed, () -> format.readString(text)), what + ", as text");
                assertEquals(count, written(handed, sink -> {
                    format.write(sink, text);
                    return null;
                }), what + ", written as given");
                assertTrue(format.tryReadBigInteger(text).isEmpty(), what);
                assertTrue(format.tryReadString(text).isEmpty(), what);
                assertFalse(format.isValid(text), what);
                NumberConstraintException refused =
                        assertThrows(NumberConstraintException.class, () -> own.readBigInteger(text));
                assertEquals(Constraint.MAX_LENGTH, refused.constraint(), what);
                assertEquals(bound, refused.bound(), what);
            }
        }
    }

    @Test
    void aTextOfExactlyTheBoundIsWithinIt() {
        for (long maxLength : new long[] {128, 9}) {
            int bound = (int) maxLength;
            // Of the bound's code points, and one past it, each an integer of more digits than the bound written out.
            String at = "1e" + "9".repeat(bound - 2);
            String past = "1e" + "9".repeat(bound - 1);
            Handed handed = new Handed();
            IntegerFormat format = integers(maxLength, handed);
            for (String text : new String[] {at, past}) {
                long count = text.equals(at) ? -1 : bound + 1;
                String what = text.length() + " code points under " + bound;
                String framed = "[" + text + "]";
                assertEquals(count, read(handed, () -> format.readBigInteger(text)), what);
                assertEquals(count, read(handed, () -> format.readBigInteger(framed, 1, framed.length() - 1)),
                        what + ", of a range");
                assertEquals(count, read(handed, () -> format.readString(text)), what + ", as text");
                assertEquals(count, written(handed, sink -> {
                    format.write(sink, text);
                    return null;
                }), what + ", written as given");
                assertEquals(bound, handed.bound, what);
            }
        }
    }

    @Test
    void anIntegerComponentsPartIsCountedPlain() {
        Handed handed = new Handed();
        ComplexFormat format = ComplexFormat.builder().component(ComplexFormat.Component.INTEGER)
                .writeRefusal(recording(ComplexFormat.WriteRefusal.class, handed)).build();
        // Of 130 digits and a negative scale, written with its zeros: 133 digits, and +1i.
        BigDecimal real = new BigDecimal(BigInteger.TEN.pow(129).add(BigInteger.ONE), -3);
        assertEquals(136, written(handed, sink -> {
            format.write(sink, real, BigDecimal.ONE);
            return null;
        }));
        assertEquals(128, handed.bound);
        assertEquals(136, real.toPlainString().length() + "+1i".length(), "the text written plain");
    }

    @Test
    void theBoundsOfABitLengthHoldTheirMargin() {
        // 325,147 times log10 2 is 97,879 and 1.6e-7: the least bit length where the upper bound without its margin
        // miscounts.
        BigInteger power = BigInteger.TEN.pow(97_879);
        BigInteger[] values = {power, power.subtract(BigInteger.ONE), BigInteger.ONE.shiftLeft(325_147)
                .subtract(BigInteger.ONE), BigInteger.ONE.shiftLeft(325_146)};
        long[] counts = {97_880, 97_879, 97_880, 97_879};
        for (int i = 0; i < values.length; i++) {
            assertEquals(counts[i], values[i].toString().length());
            assertEquals(counts[i], Formats.characters(values[i]), values[i].bitLength() + " bits");
        }
        // 4,481,281 times log10 2 is 1,349,000 less 9.2e-7: the least where the lower bound without its margin
        // miscounts. Its text is held by the powers of ten either side, which cost less than the text.
        BigInteger least = BigInteger.ONE.shiftLeft(4_481_281);
        BigInteger below = BigInteger.TEN.pow(1_348_999);
        assertTrue(least.compareTo(below) >= 0);
        assertTrue(least.compareTo(below.multiply(BigInteger.TEN)) < 0);
        assertEquals(1_349_000, Formats.characters(least), "4,481,282 bits");
    }

    /** The count {@code read} hands its length refusal. */
    private static long read(Handed handed, Runnable read) {
        handed.method = null;
        assertThrows(IllegalStateException.class, read::run);
        assertEquals("length", handed.method, "the read is refused for its length");
        return handed.count;
    }
}
