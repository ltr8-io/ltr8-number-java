package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigInteger;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * The size of an integer, of ltr8-io/ltr8-number#84, and the unsigned reads and writes of an {@code int} and a
 * {@code long}: every read, try read, check and write of every host type, at both ends of each size, held to what a
 * {@link BigInteger} says of the value; the figures a refusal is handed; and what makes no format.
 */
class IntegerSizeTest {

    private static final long[] BITS = {1, 7, 8, 16, 31, 32, 33, 63, 64, 65, 3_401};
    private static final BigInteger TWO_TO_64 = BigInteger.ONE.shiftLeft(64);
    private static final BigInteger TWO_TO_32 = BigInteger.ONE.shiftLeft(32);

    private static BigInteger least(IntegerSize size) {
        return size.signed() ? BigInteger.ONE.shiftLeft((int) size.bits() - 1).negate() : BigInteger.ZERO;
    }

    private static BigInteger greatest(IntegerSize size) {
        return (size.signed() ? BigInteger.ONE.shiftLeft((int) size.bits() - 1)
                : BigInteger.ONE.shiftLeft((int) size.bits())).subtract(BigInteger.ONE);
    }

    private static boolean within(BigInteger value, IntegerSize size) {
        return value.compareTo(least(size)) >= 0 && value.compareTo(greatest(size)) <= 0;
    }

    /** Each size's ends and their neighbours, and 0, 1 and -1. */
    private static Set<BigInteger> values(IntegerSize size) {
        Set<BigInteger> values = new LinkedHashSet<>(List.of(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE.negate()));
        for (BigInteger end : List.of(least(size), greatest(size))) {
            values.add(end.subtract(BigInteger.ONE));
            values.add(end);
            values.add(end.add(BigInteger.ONE));
        }
        return values;
    }

    /** {@code value} in decimal and in hexadecimal, as a format of radix prefixes reads them. */
    private static List<String> texts(BigInteger value) {
        return List.of(value.toString(), (value.signum() < 0 ? "-0x" : "0x") + value.abs().toString(16));
    }

    /** What a call answered, as text: its value, which {@code view} makes a {@code BigInteger}, or its refusal. */
    private static String answer(Supplier<?> call, Function<Object, BigInteger> view) {
        try {
            return "value " + view.apply(call.get());
        } catch (NumberConstraintException e) {
            return e.constraint() + " " + e.bound() + (e.constraint() == Constraint.SIZE ? " " + e.signed() : "");
        } catch (NumberLimitException e) {
            return e.limit() + " " + e.bound() + " at " + e.index();
        } catch (NumberSyntaxException e) {
            return e.reason() + " at " + e.index();
        }
    }

    private static String size(IntegerSize size) {
        return "SIZE " + size.bits() + " " + size.signed();
    }

    /**
     * What a read of a type of the range {@code [least, greatest]} answers, its figures {@code leastFigure} and
     * {@code greatestFigure}: the length first, then the size, then the type's range. {@code least} is null for a
     * {@code BigInteger}, which has none.
     */
    private static String expected(String text, BigInteger value, IntegerSize size, BigInteger least,
            BigInteger greatest, long leastFigure, long greatestFigure) {
        if (text.length() > NumberGrammar.GREATEST_MAX_LENGTH) {
            return "MAX_LENGTH " + NumberGrammar.GREATEST_MAX_LENGTH;
        }
        if (!within(value, size)) {
            return size(size);
        }
        if (least != null && value.compareTo(least) < 0) {
            return "RANGE " + leastFigure + " at 0";
        }
        if (least != null && value.compareTo(greatest) > 0) {
            return "RANGE " + greatestFigure + " at 0";
        }
        return "value " + value;
    }

    private static BigInteger integer(Object value) {
        return switch (value) {
            case BigInteger b -> b;
            case Number n -> BigInteger.valueOf(n.longValue());
            default -> throw new AssertionError(value);
        };
    }

    private static BigInteger unsignedLong(Object value) {
        return NumberParser.unsigned((Long) value);
    }

    private static BigInteger unsignedInt(Object value) {
        return BigInteger.valueOf(Integer.toUnsignedLong((Integer) value));
    }

    /** As a try read answers: the value, or the refusal the read it mirrors gives, as no answer. */
    private static String quiet(Optional<?> answer, Function<Object, BigInteger> view) {
        return answer.map(v -> "value " + view.apply(v)).orElse("none");
    }

    private static String quiet(OptionalInt answer, Function<Object, BigInteger> view) {
        return answer.isPresent() ? "value " + view.apply(answer.getAsInt()) : "none";
    }

    private static String quiet(OptionalLong answer, Function<Object, BigInteger> view) {
        return answer.isPresent() ? "value " + view.apply(answer.getAsLong()) : "none";
    }

    private static String quietOf(String expected) {
        return expected.startsWith("value ") ? expected : "none";
    }

    @Test
    void everyReadOfEveryTypeAtTheEndsOfEachSizeIsTheBigIntegersVerdict() {
        int held = 0;
        for (long bits : BITS) {
            for (IntegerSize size : List.of(IntegerSize.signed(bits), IntegerSize.unsigned(bits))) {
                IntegerFormat format = IntegerFormat.builder().allowRadixPrefixes(true).maxLength(1_024).size(size)
                        .build();
                for (BigInteger value : values(size)) {
                    for (String text : texts(value)) {
                        String where = size + " " + text.substring(0, Math.min(text.length(), 40));
                        List<List<String>> reads = new ArrayList<>();
                        String big = expected(text, value, size, null, null, 0, 0);
                        reads.add(List.of(big, answer(() -> format.readBigInteger(text), IntegerSizeTest::integer),
                                quiet(format.tryReadBigInteger(text), IntegerSizeTest::integer)));
                        String wide = expected(text, value, size, BigInteger.valueOf(Long.MIN_VALUE),
                                BigInteger.valueOf(Long.MAX_VALUE), Long.MIN_VALUE, Long.MAX_VALUE);
                        reads.add(List.of(wide, answer(() -> format.readLong(text), IntegerSizeTest::integer),
                                quiet(format.tryReadLong(text), IntegerSizeTest::integer)));
                        String ints = expected(text, value, size, BigInteger.valueOf(Integer.MIN_VALUE),
                                BigInteger.valueOf(Integer.MAX_VALUE), Integer.MIN_VALUE, Integer.MAX_VALUE);
                        reads.add(List.of(ints, answer(() -> format.readInt(text), IntegerSizeTest::integer),
                                quiet(format.tryReadInt(text), IntegerSizeTest::integer)));
                        String shorts = expected(text, value, size, BigInteger.valueOf(Short.MIN_VALUE),
                                BigInteger.valueOf(Short.MAX_VALUE), Short.MIN_VALUE, Short.MAX_VALUE);
                        reads.add(List.of(shorts, answer(() -> format.readShort(text), IntegerSizeTest::integer),
                                quiet(format.tryReadShort(text), IntegerSizeTest::integer)));
                        String bytes = expected(text, value, size, BigInteger.valueOf(Byte.MIN_VALUE),
                                BigInteger.valueOf(Byte.MAX_VALUE), Byte.MIN_VALUE, Byte.MAX_VALUE);
                        reads.add(List.of(bytes, answer(() -> format.readByte(text), IntegerSizeTest::integer),
                                quiet(format.tryReadByte(text), IntegerSizeTest::integer)));
                        String unsignedLongs = expected(text, value, size, BigInteger.ZERO,
                                TWO_TO_64.subtract(BigInteger.ONE), 0, -1);
                        reads.add(List.of(unsignedLongs, answer(() -> format.readUnsignedLong(text),
                                IntegerSizeTest::unsignedLong), quiet(format.tryReadUnsignedLong(text),
                                IntegerSizeTest::unsignedLong)));
                        String unsignedInts = expected(text, value, size, BigInteger.ZERO,
                                TWO_TO_32.subtract(BigInteger.ONE), 0, 4_294_967_295L);
                        reads.add(List.of(unsignedInts, answer(() -> format.readUnsignedInt(text),
                                IntegerSizeTest::unsignedInt), quiet(format.tryReadUnsignedInt(text),
                                IntegerSizeTest::unsignedInt)));
                        for (List<String> read : reads) {
                            assertEquals(read.get(0), read.get(1), where);
                            assertEquals(quietOf(read.get(0)), read.get(2), where);
                            held++;
                        }
                        assertEquals(big.startsWith("value "), format.isValid(text), where);
                        assertEquals(big.startsWith("value "), format.isWritable(text), where);
                        String ranged = "[" + text + "]";
                        assertEquals(wide, answer(() -> format.readLong(ranged, 1, ranged.length() - 1),
                                IntegerSizeTest::integer).replace(" at 1", " at 0"), where);
                        assertEquals(unsignedLongs, answer(() -> format.readUnsignedLong(ranged, 1,
                                ranged.length() - 1), IntegerSizeTest::unsignedLong).replace(" at 1", " at 0"), where);
                    }
                }
            }
        }
        // Eleven sizes, each of two signednesses, seven reads, of at most nine values, each in two spellings.
        assertTrue(held > 11 * 2 * 7 * 2 * 7, "held " + held);
    }

    /** What a write answers: the text appended, or the refusal, and then whether the sink is as it was. */
    private static String written(java.util.function.Consumer<StringBuilder> write) {
        StringBuilder sink = new StringBuilder("kept:");
        String answer = answer(() -> {
            write.accept(sink);
            return null;
        }, v -> null);
        if (answer.startsWith("value ")) {
            assertTrue(sink.toString().startsWith("kept:"), sink::toString);
            return "value " + sink.substring(5);
        }
        assertEquals("kept:", sink.toString(), "a refused write appends nothing");
        return answer;
    }

    private static String expectedWrite(BigInteger value, IntegerSize size) {
        String text = value.toString();
        if (text.length() > NumberGrammar.GREATEST_MAX_LENGTH) {
            return "MAX_LENGTH " + NumberGrammar.GREATEST_MAX_LENGTH;
        }
        return within(value, size) ? "value " + text : size(size);
    }

    @Test
    void everyWriteOfEveryTypeAtTheEndsOfEachSizeIsTheBigIntegersVerdictAndARefusedOneWritesNothing() {
        int held = 0;
        for (long bits : BITS) {
            for (IntegerSize size : List.of(IntegerSize.signed(bits), IntegerSize.unsigned(bits))) {
                IntegerFormat format = IntegerFormat.builder().maxLength(1_024).size(size).build();
                for (BigInteger value : values(size)) {
                    String expected = expectedWrite(value, size);
                    boolean writable = expected.startsWith("value ");
                    String where = size + " " + value.toString().substring(0, Math.min(value.toString().length(), 40));
                    assertEquals(expected, written(sink -> format.write(sink, value)), where);
                    assertEquals(writable, format.isWritable(value), where);
                    assertEquals(expected, written(sink -> format.write(sink, value.toString())), where);
                    held += 2;
                    if (value.bitLength() < Long.SIZE) {
                        long v = value.longValue();
                        assertEquals(expected, written(sink -> format.write(sink, v)), where);
                        assertEquals(writable, format.isWritable(v), where);
                        held++;
                        if (v == (int) v) {
                            assertEquals(expected, written(sink -> format.write(sink, (int) v)), where);
                            assertEquals(writable, format.isWritable((int) v), where);
                            held++;
                        }
                        if (v == (short) v) {
                            assertEquals(expected, written(sink -> format.write(sink, (short) v)), where);
                            assertEquals(writable, format.isWritable((short) v), where);
                            held++;
                        }
                        if (v == (byte) v) {
                            assertEquals(expected, written(sink -> format.write(sink, (byte) v)), where);
                            assertEquals(writable, format.isWritable((byte) v), where);
                            held++;
                        }
                    }
                    if (value.signum() >= 0 && value.compareTo(TWO_TO_64) < 0) {
                        long bitsOf = value.longValue();
                        assertEquals(expected, written(sink -> format.writeUnsigned(sink, bitsOf)), where);
                        assertEquals(writable, format.isWritableUnsigned(bitsOf), where);
                        held++;
                    }
                    if (value.signum() >= 0 && value.compareTo(TWO_TO_32) < 0) {
                        int bitsOf = value.intValue();
                        assertEquals(expected, written(sink -> format.writeUnsigned(sink, bitsOf)), where);
                        assertEquals(writable, format.isWritableUnsigned(bitsOf), where);
                        held++;
                    }
                }
            }
        }
        assertTrue(held > 400, "held " + held);
    }

    @Test
    void anUnsignedLongIsReadAndWrittenAsItsBits() {
        IntegerFormat format = IntegerFormat.builder().allowRadixPrefixes(true).allowIntegralDecimals(true).build();
        assertEquals(-1L, format.readUnsignedLong("18446744073709551615"));
        assertEquals(Long.MIN_VALUE, format.readUnsignedLong("0x8000000000000000"));
        assertEquals(0L, format.readUnsignedLong("-0"));
        assertEquals(0L, format.readUnsignedLong("-0x0"));
        assertEquals("RANGE -1 at 0", answer(() -> format.readUnsignedLong("18446744073709551616"), v -> null));
        assertEquals("RANGE 0 at 0", answer(() -> format.readUnsignedLong("-1"), v -> null));
        assertEquals("RANGE -1 at 0", answer(() -> format.readUnsignedLong("1e20"), v -> null));
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> assertEquals("RANGE -1 at 0",
                answer(() -> format.readUnsignedLong("1e2147483648"), v -> null)));
        assertEquals(-1L, format.readUnsignedLong("1.8446744073709551615e19"));
        assertEquals(-1, format.readUnsignedInt("4294967295"));
        assertEquals("RANGE 4294967295 at 0", answer(() -> format.readUnsignedInt("4294967296"), v -> null));
        assertEquals("RANGE 4294967295 at 0", answer(() -> format.readUnsignedInt("18446744073709551616"), v -> null));
        assertEquals("RANGE 0 at 0", answer(() -> format.readUnsignedInt("-1"), v -> null));
        assertEquals(OptionalLong.of(-1L), format.tryReadUnsignedLong("18446744073709551615"));
        assertEquals(OptionalLong.empty(), format.tryReadUnsignedLong("-1"));
        assertEquals(OptionalInt.of(-1), format.tryReadUnsignedInt("0xffffffff"));
        assertEquals(OptionalInt.empty(), format.tryReadUnsignedInt("0x100000000"));
        // The signed read of the same text holds a long's range, which an unsigned read does not move.
        assertEquals("RANGE 9223372036854775807 at 0",
                answer(() -> format.readLong("18446744073709551615"), v -> null));
        StringBuilder sink = new StringBuilder();
        format.writeUnsigned(sink, -1L);
        sink.append(',');
        format.write(sink, -1L);
        sink.append(',');
        format.writeUnsigned(sink, -1);
        sink.append(',');
        format.writeUnsigned(sink, Long.MIN_VALUE);
        assertEquals("18446744073709551615,-1,4294967295,9223372036854775808", sink.toString());
        IntegerFormat unsigned = IntegerFormat.builder().size(IntegerSize.unsigned(64)).build();
        assertEquals("SIZE 64 false", written(s -> unsigned.write(s, -1L)), "never 18446744073709551615");
        assertEquals("value 18446744073709551615", written(s -> unsigned.writeUnsigned(s, -1L)));
        Random random = new Random(84);
        for (int i = 0; i < 10_000; i++) {
            long bits = random.nextLong();
            sink.setLength(0);
            format.writeUnsigned(sink, bits);
            assertEquals(Long.toUnsignedString(bits), sink.toString());
            assertEquals(bits, format.readUnsignedLong(sink));
            int small = random.nextInt();
            sink.setLength(0);
            format.writeUnsigned(sink, small);
            assertEquals(Integer.toUnsignedString(small), sink.toString());
            assertEquals(small, format.readUnsignedInt(sink));
        }
    }

    /** The bounds and the step judge the unsigned value, past 2^63 too, by a read, a try read and a write alike. */
    @Test
    void theBoundsJudgeAnUnsignedValue() {
        BigInteger twoTo63 = BigInteger.ONE.shiftLeft(63);
        String top = "18446744073709551615";
        String belowTop = "18446744073709551614";
        Object[][] rows = {
            {IntegerFormat.builder().max(TWO_TO_64.subtract(BigInteger.TWO)), top, Constraint.MAX, belowTop},
            {IntegerFormat.builder().exclusiveMax(TWO_TO_64.subtract(BigInteger.ONE)), top, Constraint.EXCLUSIVE_MAX,
                belowTop},
            {IntegerFormat.builder().min(twoTo63.add(BigInteger.ONE)), "9223372036854775808", Constraint.MIN, top},
            {IntegerFormat.builder().exclusiveMin(twoTo63), "9223372036854775808", Constraint.EXCLUSIVE_MIN, top},
            {IntegerFormat.builder().min(5), "4", Constraint.MIN, top},
            {IntegerFormat.builder().max(TWO_TO_64), null, null, top},
            {IntegerFormat.builder().multipleOf(twoTo63), belowTop, Constraint.MULTIPLE_OF, "9223372036854775808"},
            {IntegerFormat.builder().multipleOf(3), belowTop, Constraint.MULTIPLE_OF, top},
            {IntegerFormat.builder().multipleOf(TWO_TO_64.subtract(BigInteger.ONE)), belowTop, Constraint.MULTIPLE_OF,
                top},
            {IntegerFormat.builder().multipleOf(TWO_TO_64), top, Constraint.MULTIPLE_OF, "0"}};
        for (Object[] row : rows) {
            IntegerFormat format = ((IntegerFormat.Builder) row[0]).build();
            String admitted = (String) row[3];
            long bits = Long.parseUnsignedLong(admitted);
            assertEquals(bits, format.readUnsignedLong(admitted), admitted);
            assertEquals(OptionalLong.of(bits), format.tryReadUnsignedLong(admitted));
            assertEquals("value " + admitted, written(s -> format.writeUnsigned(s, bits)));
            assertTrue(format.isWritableUnsigned(bits));
            if (row[1] != null) {
                String refused = (String) row[1];
                long refusedBits = Long.parseUnsignedLong(refused);
                assertEquals(row[2] + " -1", answer(() -> format.readUnsignedLong(refused), v -> null), refused);
                assertEquals(OptionalLong.empty(), format.tryReadUnsignedLong(refused));
                assertEquals(row[2] + " -1", written(s -> format.writeUnsigned(s, refusedBits)), refused);
                assertFalse(format.isWritableUnsigned(refusedBits));
            }
        }
    }

    /** A value past 2^63 that is a bound's own is admitted by an inclusive bound and refused by an exclusive one. */
    @Test
    void anUnsignedValueAtABoundIsJudgedByTheBoundsKind() {
        BigInteger end = BigInteger.ONE.shiftLeft(63).add(BigInteger.valueOf(7));
        String text = end.toString();
        long bits = end.longValue();
        for (IntegerFormat format : List.of(IntegerFormat.builder().min(end).build(),
                IntegerFormat.builder().max(end).build())) {
            assertEquals(bits, format.readUnsignedLong(text));
            assertEquals(OptionalLong.of(bits), format.tryReadUnsignedLong(text));
            assertEquals("value " + text, written(s -> format.writeUnsigned(s, bits)));
            assertTrue(format.isWritableUnsigned(bits));
        }
        assertEquals("EXCLUSIVE_MIN -1", answer(() -> IntegerFormat.builder().exclusiveMin(end).build()
                .readUnsignedLong(text), v -> null));
        assertEquals("EXCLUSIVE_MAX -1", answer(() -> IntegerFormat.builder().exclusiveMax(end).build()
                .readUnsignedLong(text), v -> null));
    }

    /** The hub's order: the length, the form, the bounds on digits, DECIMAL, the size, the range, the bounds. */
    @Test
    void aSizeIsJudgedInTheHubsOrder() {
        IntegerSize int8 = IntegerSize.signed(8);
        IntegerSize uint8 = IntegerSize.unsigned(8);
        assertEquals("MAX_LENGTH 3", answer(() -> IntegerFormat.builder().size(int8).maxLength(3).build()
                .readBigInteger("1000"), v -> null));
        assertEquals("CHARACTER at 3", answer(() -> IntegerFormat.builder().size(int8).maxIntegerDigits(3).build()
                .readLong("1234"), v -> null));
        assertEquals("DECIMAL at 1", answer(() -> IntegerFormat.builder().size(int8).build().readLong("1e3"),
                v -> null));
        IntegerFormat integral = IntegerFormat.builder().size(int8).allowIntegralDecimals(true).build();
        assertEquals("SIZE 8 true", answer(() -> integral.readLong("1e3"), v -> null));
        assertEquals("DECIMAL at 4", answer(() -> integral.readLong("1000.5"), v -> null));
        IntegerFormat int64 = IntegerFormat.builder().size(IntegerSize.signed(64)).allowIntegralDecimals(true).build();
        assertEquals("SIZE 64 true", answer(() -> int64.readBigInteger("1e128"), v -> null));
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            assertEquals("SIZE 64 true", answer(() -> int64.readBigInteger("1e700000000"), v -> null));
            assertEquals("SIZE 64 true", answer(() -> int64.readLong("1e700000000"), v -> null));
        });
        assertEquals("MAX_LENGTH 128", answer(() -> IntegerFormat.builder().size(IntegerSize.unsigned(3_401))
                .allowIntegralDecimals(true).build().readBigInteger("1e200"), v -> null));
        assertEquals("SIZE 32 true", answer(() -> IntegerFormat.builder().size(IntegerSize.signed(32)).build()
                .readLong("9223372036854775808"), v -> null));
        assertEquals("RANGE 9223372036854775807 at 0", answer(() -> IntegerFormat.builder()
                .size(IntegerSize.unsigned(64)).build().readLong("9223372036854775808"), v -> null));
        assertEquals("RANGE 9223372036854775807 at 0", answer(() -> IntegerFormat.builder()
                .size(IntegerSize.signed(128)).build().readLong("9223372036854775808"), v -> null));
        assertEquals("RANGE 2147483647 at 0", answer(() -> IntegerFormat.builder().size(IntegerSize.signed(128))
                .build().readInt("9223372036854775808"), v -> null));
        IntegerFormat signed8 = IntegerFormat.builder().size(int8).build();
        assertEquals("RANGE 0 at 0", answer(() -> signed8.readUnsignedLong("-1"), v -> null));
        assertEquals("SIZE 8 true", answer(() -> signed8.readUnsignedLong("-129"), v -> null));
        IntegerFormat percent = IntegerFormat.builder().size(uint8).max(100).build();
        assertEquals("SIZE 8 false", answer(() -> percent.readInt("300"), v -> null));
        assertEquals("MAX -1", answer(() -> percent.readInt("101"), v -> null));
        assertEquals("SIZE 8 false", written(s -> percent.write(s, 300)));
        assertEquals("MAX -1", written(s -> percent.write(s, 101)));
        assertEquals(1L, IntegerFormat.builder().size(uint8).allowLeadingZeros(true).build()
                .readLong("0000000000000000000000001"), "the value's digits are counted, not those written");
        // Past a long the size is judged from the digits, where leading zeros count for nothing too.
        IntegerFormat zeros = IntegerFormat.builder().size(IntegerSize.unsigned(64)).allowLeadingZeros(true).build();
        assertEquals(-1L, zeros.readUnsignedLong("0000018446744073709551615"));
        assertEquals("SIZE 64 false", answer(() -> zeros.readUnsignedLong("0000018446744073709551616"), v -> null));
        assertEquals("RANGE 9223372036854775807 at 0", answer(() -> IntegerFormat.builder()
                .size(IntegerSize.signed(128)).allowLeadingZeros(true).build()
                .readLong("0000000000170141183460469231731687303715884105727"), v -> null));
        assertEquals(255, IntegerFormat.builder().size(uint8).allowRadixPrefixes(true).build().readInt("0xff"));
        assertEquals("SIZE 8 true", answer(() -> IntegerFormat.builder().size(int8).allowRadixPrefixes(true).build()
                .readInt("0xff"), v -> null));
        for (long bits : List.of(1L, 64L)) {
            assertEquals(0L, IntegerFormat.builder().size(IntegerSize.unsigned(bits)).build().readLong("-0"));
        }
        assertEquals(List.of(-1L, 0L), List.of(IntegerFormat.builder().size(IntegerSize.signed(1)).build()
                .readLong("-1"), IntegerFormat.builder().size(IntegerSize.signed(1)).build().readLong("0")));
    }

    /**
     * A text past a {@code long} is judged against the size from its digits, against the end on its own side: within a
     * size of 128 bits it is past the {@code long}, {@code RANGE}, and outside it {@code SIZE}, of each sign.
     */
    @Test
    void aTextPastALongIsJudgedByTheDigitsOfTheEndOnItsSide() {
        String twoTo64 = "18446744073709551616";
        String twoTo127 = "170141183460469231731687303715884105728";
        String twoTo128 = "340282366920938463463374607431768211456";
        String belowTwoTo127 = "170141183460469231731687303715884105727";
        String belowTwoTo128 = "340282366920938463463374607431768211455";
        IntegerFormat u128 = IntegerFormat.builder().size(IntegerSize.unsigned(128)).build();
        IntegerFormat s128 = IntegerFormat.builder().size(IntegerSize.signed(128)).build();
        String above = "RANGE 9223372036854775807 at 0";
        String below = "RANGE -9223372036854775808 at 0";
        List<List<String>> rows = List.of(
                List.of("u", twoTo64, above), List.of("u", "-" + twoTo64, "SIZE 128 false"),
                List.of("u", belowTwoTo128, above), List.of("u", twoTo128, "SIZE 128 false"),
                List.of("u", "-" + belowTwoTo128, "SIZE 128 false"),
                List.of("s", twoTo64, above), List.of("s", "-" + twoTo64, below),
                List.of("s", belowTwoTo127, above), List.of("s", twoTo127, "SIZE 128 true"),
                List.of("s", "-" + twoTo127, below), List.of("s", "-" + belowTwoTo128.substring(0, 39), "SIZE 128 true"),
                List.of("s", "-170141183460469231731687303715884105729", "SIZE 128 true"));
        for (List<String> row : rows) {
            IntegerFormat format = row.get(0).equals("u") ? u128 : s128;
            assertEquals(row.get(2), answer(() -> format.readLong(row.get(1)), v -> null), row.toString());
            assertEquals(row.get(2).replace("9223372036854775807", "2147483647")
                    .replace("-9223372036854775808", "-2147483648"), answer(() -> format.readInt(row.get(1)), v -> null),
                    row.toString());
        }
        assertEquals("RANGE -1 at 0", answer(() -> u128.readUnsignedLong(twoTo64), v -> null));
        assertEquals("SIZE 128 false", answer(() -> u128.readUnsignedLong(twoTo128), v -> null));
        assertEquals("RANGE 0 at 0", answer(() -> s128.readUnsignedLong("-" + twoTo64), v -> null));
        assertEquals("SIZE 128 true", answer(() -> s128.readUnsignedLong(twoTo127), v -> null));
    }

    /**
     * An integral decimal is judged against the size by its count of integer digits first, and by its value where the
     * count is the end's own: under an unsigned size of 8 bits {@code 2.55e2} is 255, and {@code 2.56e2} is past it.
     */
    @Test
    void anIntegralDecimalOfTheEndsCountOfDigitsIsJudgedByItsValue() {
        IntegerFormat u8 = IntegerFormat.builder().size(IntegerSize.unsigned(8)).allowIntegralDecimals(true).build();
        IntegerFormat s8 = IntegerFormat.builder().size(IntegerSize.signed(8)).allowIntegralDecimals(true).build();
        for (Function<String, Supplier<Object>> read : List.<Function<String, Supplier<Object>>>of(
                t -> () -> u8.readLong(t), t -> () -> u8.readInt(t), t -> () -> u8.readBigInteger(t),
                t -> () -> u8.readUnsignedLong(t), t -> () -> u8.readUnsignedInt(t))) {
            assertEquals("value 255", answer(read.apply("2.55e2"), IntegerSizeTest::integerOrBits));
            assertEquals("value 254", answer(read.apply("2.54e2"), IntegerSizeTest::integerOrBits));
            assertEquals("value 255", answer(read.apply("25500e-2"), IntegerSizeTest::integerOrBits));
            assertEquals("SIZE 8 false", answer(read.apply("2.56e2"), IntegerSizeTest::integerOrBits));
            assertEquals("SIZE 8 false", answer(read.apply("1.000e3"), IntegerSizeTest::integerOrBits));
        }
        for (Function<String, Supplier<Object>> read : List.<Function<String, Supplier<Object>>>of(
                t -> () -> s8.readLong(t), t -> () -> s8.readShort(t), t -> () -> s8.readBigInteger(t))) {
            assertEquals("value -128", answer(read.apply("-1.28e2"), IntegerSizeTest::integer));
            assertEquals("value 127", answer(read.apply("1.27e2"), IntegerSizeTest::integer));
            assertEquals("SIZE 8 true", answer(read.apply("-1.29e2"), IntegerSizeTest::integer));
            assertEquals("SIZE 8 true", answer(read.apply("1.28e2"), IntegerSizeTest::integer));
        }
        assertTrue(u8.isValid("2.55e2"));
        assertFalse(u8.isValid("2.56e2"));
    }

    private static BigInteger integerOrBits(Object value) {
        return value instanceof Integer i ? BigInteger.valueOf(Integer.toUnsignedLong(i))
                : value instanceof Long l ? NumberParser.unsigned(l) : integer(value);
    }

    /** A refusal of the size is handed the size, its bits and its signedness, and the text, as every refusal is. */
    @Test
    void aRefusalOfTheSizeIsHandedTheSizeAndTheText() {
        List<Object> handed = new ArrayList<>();
        RuntimeException marker = new RuntimeException("refused", null, false, false) {
        };
        IntegerFormat.ReadRefusal reads = new TestRefusals.Reads() {
            @Override
            RuntimeException syntax(CharSequence text, int begin, int end, Reason reason, int index) {
                return marker;
            }

            @Override
            RuntimeException constraint(CharSequence text, int begin, int end, Constraint constraint, int bound) {
                return marker;
            }

            @Override
            RuntimeException limit(CharSequence text, int begin, int end, Limit limit, long bound, int index) {
                return marker;
            }

            @Override
            public RuntimeException size(CharSequence text, int from, int to, IntegerFormat format,
                    IntegerSize size) {
                handed.addAll(List.of(text, from, to, format, size));
                return marker;
            }
        };
        IntegerFormat.WriteRefusal writes = new TestRefusals.Writes() {
            @Override
            RuntimeException syntax(Reason reason, int index) {
                return marker;
            }

            @Override
            RuntimeException constraint(Constraint constraint, int bound) {
                return marker;
            }

            @Override
            RuntimeException limit(Limit limit, long bound) {
                return marker;
            }

            @Override
            RuntimeException unwritable(NumberTextException.Reason reason) {
                return marker;
            }

            @Override
            public RuntimeException size(CharSequence text, IntegerFormat format, IntegerSize size) {
                handed.addAll(List.of(text.toString(), format, size));
                return marker;
            }
        };
        IntegerSize uint32 = IntegerSize.unsigned(32);
        IntegerFormat format = IntegerFormat.builder().size(uint32).readRefusal(reads).writeRefusal(writes).build();
        String buffer = "[4294967296]";
        for (Supplier<Object> read : List.<Supplier<Object>>of(() -> format.readLong(buffer, 1, 11),
                () -> format.readInt(buffer, 1, 11), () -> format.readShort(buffer, 1, 11),
                () -> format.readByte(buffer, 1, 11), () -> format.readBigInteger(buffer, 1, 11),
                () -> format.readUnsignedLong(buffer, 1, 11), () -> format.readUnsignedInt(buffer, 1, 11),
                () -> format.readString(buffer, 1, 11))) {
            handed.clear();
            assertSame(marker, assertThrows(RuntimeException.class, read::get));
            assertSame(buffer, handed.get(0), "the very sequence");
            assertEquals(List.of(1, 11, format, uint32), handed.subList(1, 5));
        }
        String given = "-1";
        for (java.util.function.Consumer<StringBuilder> write : List.<java.util.function.Consumer<StringBuilder>>of(
                s -> format.write(s, -1L), s -> format.write(s, -1), s -> format.write(s, (short) -1),
                s -> format.write(s, (byte) -1), s -> format.write(s, BigInteger.ONE.negate()),
                s -> format.write(s, given))) {
            handed.clear();
            StringBuilder sink = new StringBuilder("kept");
            assertSame(marker, assertThrows(RuntimeException.class, () -> write.accept(sink)));
            assertEquals("kept", sink.toString());
            assertEquals(List.of("-1", format, uint32), handed);
        }
        IntegerFormat uint63 = IntegerFormat.builder().size(IntegerSize.unsigned(63)).writeRefusal(writes).build();
        handed.clear();
        assertSame(marker, assertThrows(RuntimeException.class, () -> uint63.writeUnsigned(new StringBuilder(), -1L)));
        assertEquals(List.of("18446744073709551615", uint63, IntegerSize.unsigned(63)), handed);
        assertFalse(uint63.isWritableUnsigned(-1L));
        NumberConstraintException thrown = assertThrows(NumberConstraintException.class,
                () -> IntegerFormat.builder().size(IntegerSize.signed(16)).build().readInt("40000"));
        assertEquals(List.of(Constraint.SIZE, 16L, true), List.of(thrown.constraint(), thrown.bound(),
                thrown.signed()));
        assertEquals("the value is outside the size, signed of 16 bits: -2^15 to 2^15 - 1", thrown.getMessage());
        assertFalse(assertThrows(NumberConstraintException.class, () -> IntegerFormat.builder().max(1).build()
                .readInt("2")).signed(), "a constraint of no size is of no signedness");
    }

    /** A format rebuilt from its accessors is the format it was: it judges every text as the first did. */
    @Test
    void aFormatRebuiltFromItsAccessorsJudgesEveryTextAsTheFirst() {
        IntegerFormat first = IntegerFormat.builder().allowRadixPrefixes(true).allowSeparators(true)
                .allowIntegralDecimals(true).maxLength(64).size(IntegerSize.unsigned(40)).min(3).multipleOf(3)
                .build();
        IntegerFormat.Builder again = IntegerFormat.builder().allowPlusSign(first.allowPlusSign())
                .allowSeparators(first.allowSeparators()).allowRadixPrefixes(first.allowRadixPrefixes())
                .allowLeadingZeros(first.allowLeadingZeros()).allowIntegralDecimals(first.allowIntegralDecimals())
                .minLength(first.minLength()).maxLength(first.maxLength());
        first.maxIntegerDigits().ifPresent(again::maxIntegerDigits);
        first.min().ifPresent(again::min);
        first.exclusiveMin().ifPresent(again::exclusiveMin);
        first.max().ifPresent(again::max);
        first.exclusiveMax().ifPresent(again::exclusiveMax);
        first.multipleOf().ifPresent(again::multipleOf);
        first.size().ifPresent(again::size);
        IntegerFormat second = again.build();
        assertEquals(Optional.of(IntegerSize.unsigned(40)), second.size());
        assertEquals(Optional.empty(), IntegerFormat.STANDARD.size());
        for (String text : List.of("0", "3", "-3", "1_099_511_627_775", "1099511627776", "1099511627774",
                "0xff_ffff_ffff", "0x100_0000_0000", "1.5e1", "3e3", "18446744073709551615", "x", "4")) {
            for (Function<IntegerFormat, Supplier<Object>> read : List.<Function<IntegerFormat, Supplier<Object>>>of(
                    f -> () -> f.readLong(text), f -> () -> f.readInt(text), f -> () -> f.readBigInteger(text),
                    f -> () -> f.readUnsignedLong(text), f -> () -> f.readUnsignedInt(text))) {
                assertEquals(answer(read.apply(first), IntegerSizeTest::integer),
                        answer(read.apply(second), IntegerSizeTest::integer), text);
            }
            assertEquals(first.isValid(text), second.isValid(text), text);
        }
    }

    /** What makes no format, by the hub's rules of ltr8-io/ltr8-number#84, and what makes one. */
    @Test
    void aSizeOutsideItsRangeOrBoundsOutsideTheSizeMakeNoFormat() {
        IntegerSize uint8 = IntegerSize.unsigned(8);
        IntegerSize int8 = IntegerSize.signed(8);
        List<IntegerFormat.Builder> none = List.of(
                IntegerFormat.builder().size(IntegerSize.unsigned(0)),
                IntegerFormat.builder().size(IntegerSize.signed(0)),
                IntegerFormat.builder().size(IntegerSize.signed(-1)),
                IntegerFormat.builder().size(IntegerSize.signed(-64)),
                IntegerFormat.builder().size(IntegerSize.unsigned(3_402)),
                IntegerFormat.builder().size(IntegerSize.signed(3_402)),
                IntegerFormat.builder().size(IntegerSize.signed(Long.MAX_VALUE)),
                IntegerFormat.builder().size(IntegerSize.unsigned(Long.MIN_VALUE)),
                IntegerFormat.builder().size(uint8).min(-1),
                IntegerFormat.builder().size(uint8).exclusiveMin(-1),
                IntegerFormat.builder().size(uint8).max(256),
                IntegerFormat.builder().size(uint8).exclusiveMax(256),
                IntegerFormat.builder().size(int8).min(-129),
                IntegerFormat.builder().size(int8).max(128),
                IntegerFormat.builder().size(int8).exclusiveMax(128),
                IntegerFormat.builder().size(IntegerSize.unsigned(64)).max(TWO_TO_64),
                IntegerFormat.builder().size(uint8).exclusiveMax(0),
                IntegerFormat.builder().size(uint8).exclusiveMin(255),
                IntegerFormat.builder().size(uint8).min(1).multipleOf(256),
                IntegerFormat.builder().size(uint8).min(201).multipleOf(100),
                IntegerFormat.builder().size(int8).max(-1).multipleOf(200),
                IntegerFormat.builder().size(IntegerSize.unsigned(1)).exclusiveMin(0).multipleOf(2),
                IntegerFormat.builder().size(uint8).min(0).exclusiveMin(255));
        for (IntegerFormat.Builder builder : none) {
            assertThrows(IllegalArgumentException.class, builder::build);
        }
        List<IntegerFormat.Builder> some = List.of(
                IntegerFormat.builder().size(uint8).max(255),
                IntegerFormat.builder().size(uint8).min(0).exclusiveMax(255),
                IntegerFormat.builder().size(uint8).min(200).multipleOf(100),
                IntegerFormat.builder().size(uint8).multipleOf(256),
                IntegerFormat.builder().size(int8).multipleOf(1_000),
                IntegerFormat.builder().size(IntegerSize.signed(1)),
                IntegerFormat.builder().size(IntegerSize.signed(3_401)),
                IntegerFormat.builder().size(IntegerSize.unsigned(3_401)).max(greatest(IntegerSize.unsigned(3_401))));
        for (IntegerFormat.Builder builder : some) {
            builder.build();
        }
        assertEquals(0, IntegerFormat.builder().size(uint8).multipleOf(256).build().readInt("0"));
        assertEquals("MULTIPLE_OF -1", answer(() -> IntegerFormat.builder().size(uint8).multipleOf(256).build()
                .readInt("255"), v -> null));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> IntegerFormat.builder().size(uint8)
                .exclusiveMax(256).build()).getMessage().contains("exclusiveMax"));
        assertThrows(NullPointerException.class, () -> IntegerFormat.builder().size(null));
    }

    /**
     * Bounds that leave a fraction and no integer make a format, with a size and without one, as the hub's rule makes a
     * parser of them: every read and write refuses, by the bound the value breaks.
     */
    @Test
    void boundsThatLeaveAFractionAndNoIntegerMakeAFormatThatAdmitsNothing() {
        for (IntegerFormat.Builder builder : List.of(IntegerFormat.builder(),
                IntegerFormat.builder().size(IntegerSize.unsigned(8)))) {
            IntegerFormat format = builder.exclusiveMin(254).exclusiveMax(255).build();
            for (Function<String, Supplier<Object>> read : List.<Function<String, Supplier<Object>>>of(
                    t -> () -> format.readLong(t), t -> () -> format.readInt(t), t -> () -> format.readShort(t),
                    t -> () -> format.readBigInteger(t), t -> () -> format.readUnsignedLong(t),
                    t -> () -> format.readUnsignedInt(t), t -> () -> format.readString(t))) {
                assertEquals("EXCLUSIVE_MIN -1", answer(read.apply("254"), v -> null));
                assertEquals("EXCLUSIVE_MAX -1", answer(read.apply("255"), v -> null));
            }
            assertEquals("EXCLUSIVE_MIN -1", written(s -> format.write(s, 254)));
            assertEquals("EXCLUSIVE_MAX -1", written(s -> format.write(s, 255L)));
            assertEquals("EXCLUSIVE_MAX -1", written(s -> format.writeUnsigned(s, 255L)));
            assertEquals("EXCLUSIVE_MIN -1", written(s -> format.write(s, BigInteger.valueOf(254))));
            for (long value : new long[] {0, 254, 255, 256, -1}) {
                assertFalse(format.isWritable(value));
                assertFalse(format.isWritableUnsigned(value));
                assertFalse(format.isValid(Long.toString(value)));
            }
        }
        assertThrows(IllegalArgumentException.class, () -> IntegerFormat.builder().min(255).max(254).build());
        assertThrows(IllegalArgumentException.class, () -> IntegerFormat.builder().min(254).exclusiveMax(254).build());
    }

    /** The length's edges of the hub: an end's text first passes the default 128 code points at these sizes. */
    @Test
    void theEndsOfASizePassTheDefaultLengthAtTheHubsSizes() {
        assertEquals(List.of(128, 129), List.of(greatest(IntegerSize.unsigned(425)).toString().length(),
                greatest(IntegerSize.unsigned(426)).toString().length()));
        assertEquals(List.of(128, 129), List.of(least(IntegerSize.signed(422)).toString().length(),
                least(IntegerSize.signed(423)).toString().length()));
        assertEquals(List.of(128, 129), List.of(greatest(IntegerSize.signed(426)).toString().length(),
                greatest(IntegerSize.signed(427)).toString().length()));
        IntegerFormat edge = IntegerFormat.builder().size(IntegerSize.unsigned(426)).build();
        String end = greatest(IntegerSize.unsigned(426)).toString();
        assertEquals("MAX_LENGTH 128", answer(() -> edge.readBigInteger(end), v -> null));
        assertEquals(greatest(IntegerSize.unsigned(426)), IntegerFormat.builder().size(IntegerSize.unsigned(426))
                .maxLength(129).build().readBigInteger(end));
    }
}
