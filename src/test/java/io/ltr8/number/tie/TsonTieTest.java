package io.ltr8.number.tie;

import static java.lang.invoke.MethodType.methodType;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.number.NumberConstraintException;
import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberGrammar;
import io.ltr8.number.NumberParser;
import io.ltr8.number.NumberParserException;
import io.ltr8.number.NumberSyntaxException;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * A caller shaped as TSON's tie: a type's facets, as TSON's numeric.tn states them, made into one configured
 * {@link NumberParser}, and a field's Java type bound to two method handles on it, {@code (CharSequence)T} and
 * {@code (StringBuilder,T)void}, found by name and type and bound to the parser. No part of it is the library's. The
 * records copy the shape of TSON's {@code IntegerType}, {@code IntegerSize}, {@code DecimalType} and {@code FloatType},
 * and nothing of TSON is used.
 */
class TsonTieTest {

    // ---- the facets, as TSON's records hold them

    record IntegerSize(int bits, boolean signed) {
        BigInteger floor() {
            return signed ? BigInteger.ONE.shiftLeft(bits - 1).negate() : BigInteger.ZERO;
        }

        BigInteger ceiling() {
            return signed ? BigInteger.ONE.shiftLeft(bits - 1).subtract(BigInteger.ONE)
                    : BigInteger.ONE.shiftLeft(bits).subtract(BigInteger.ONE);
        }
    }

    record IntegerFacets(Optional<IntegerSize> size, Optional<BigInteger> min, Optional<BigInteger> exclusiveMin,
            Optional<BigInteger> max, Optional<BigInteger> exclusiveMax, Optional<BigInteger> multipleOf,
            Optional<List<BigInteger>> members) {

        static IntegerFacets of(IntegerSize size) {
            return new IntegerFacets(Optional.of(size), Optional.empty(), Optional.empty(), Optional.empty(),
                    Optional.empty(), Optional.empty(), Optional.empty());
        }
    }

    record DecimalFacets(Optional<BigDecimal> min, Optional<BigDecimal> exclusiveMin, Optional<BigDecimal> max,
            Optional<BigDecimal> exclusiveMax, Optional<BigDecimal> multipleOf, Optional<Long> totalDigits,
            Optional<Long> fractionDigits, Optional<List<BigDecimal>> members) {
    }

    enum Format { BINARY32, BINARY64 }

    record FloatFacets(Format format, Optional<BigDecimal> min, Optional<BigDecimal> exclusiveMin,
            Optional<BigDecimal> max, Optional<BigDecimal> exclusiveMax, boolean allowNan, boolean allowInfinity,
            boolean allowSubnormal, boolean allowNegativeZero) {

        static FloatFacets of(Format format) {
            return new FloatFacets(format, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                    true, true, true, true);
        }
    }

    // ---- the facets made into one configured object

    /**
     * TSON's own grammar, five switches on and its bound of 1,024, but each family a grammar of its own: TSON reads
     * an integer of a radix, and a decimal and a float of none, which one grammar of the library cannot say.
     */
    private static NumberGrammar.Builder tsonGrammar() {
        return NumberGrammar.builder().allowPlusSign(true).allowLeadingPoint(true).allowSeparators(true)
                .maxLength(1_024);
    }

    static NumberParser configure(IntegerFacets facets) {
        if (facets.members().isPresent()) {
            throw new UnsupportedOperationException("members: no option of the library holds a set");
        }
        // The builder takes one lower bound and one upper: the width's and the facets' are folded to the tighter,
        // and an exclusive bound on an integer to an inclusive one.
        BigInteger lower = facets.size().map(IntegerSize::floor).orElse(null);
        lower = tighter(lower, facets.min().orElse(null), 1);
        lower = tighter(lower, facets.exclusiveMin().map(m -> m.add(BigInteger.ONE)).orElse(null), 1);
        BigInteger upper = facets.size().map(IntegerSize::ceiling).orElse(null);
        upper = tighter(upper, facets.max().orElse(null), -1);
        upper = tighter(upper, facets.exclusiveMax().map(m -> m.subtract(BigInteger.ONE)).orElse(null), -1);
        NumberParser.Builder builder = NumberParser.builder(tsonGrammar().allowRadixPrefixes(true)
                .allowSpecialValues(true).build());
        if (lower != null) {
            builder.min(new BigDecimal(lower));
        }
        if (upper != null) {
            builder.max(new BigDecimal(upper));
        }
        facets.multipleOf().ifPresent(m -> builder.multipleOf(new BigDecimal(m)));
        return builder.build();
    }

    private static BigInteger tighter(BigInteger held, BigInteger given, int sign) {
        return given == null ? held : held == null || given.compareTo(held) * sign > 0 ? given : held;
    }

    static NumberParser configure(DecimalFacets facets) {
        if (facets.totalDigits().isPresent() || facets.fractionDigits().isPresent()) {
            // The grammar's maxFractionDigits counts the digits as written, 1.230 three; TSON's counts the value's.
            throw new UnsupportedOperationException("total_digits, fraction_digits: no option counts a value's digits");
        }
        if (facets.members().isPresent()) {
            throw new UnsupportedOperationException("members: no option of the library holds a set");
        }
        NumberParser.Builder builder = NumberParser.builder(tsonGrammar().build());
        facets.min().ifPresent(builder::min);
        facets.exclusiveMin().ifPresent(builder::exclusiveMin);
        facets.max().ifPresent(builder::max);
        facets.exclusiveMax().ifPresent(builder::exclusiveMax);
        facets.multipleOf().ifPresent(builder::multipleOf);
        return builder.build();
    }

    static NumberParser configure(FloatFacets facets) {
        if (facets.allowNan() != facets.allowInfinity()) {
            throw new UnsupportedOperationException("allow_nan apart from allow_infinity: one switch allows both");
        }
        if (!facets.allowSubnormal() || !facets.allowNegativeZero()) {
            throw new UnsupportedOperationException("allow_subnormal, allow_negative_zero: no option judges either");
        }
        NumberParser.Builder builder = NumberParser.builder(tsonGrammar().allowSpecialValues(facets.allowNan())
                .build());
        facets.min().ifPresent(builder::min);
        facets.exclusiveMin().ifPresent(builder::exclusiveMin);
        facets.max().ifPresent(builder::max);
        facets.exclusiveMax().ifPresent(builder::exclusiveMax);
        return builder.build();
    }

    // ---- the tie: a Java type to one read and one write, each a method handle bound to the parser

    record Tie(MethodHandle read, MethodHandle write) {
    }

    /**
     * Each type the library reads, to the name of its read. The writes are one name, overloaded by the value's type,
     * and need no table; the reads cannot be overloaded by what they return, and are named apart, not all by their
     * type: a {@code float}'s is {@code parseBinary32}.
     */
    private static final Map<Class<?>, String> READS = Map.of(long.class, "parseLong", double.class, "parseDouble",
            float.class, "parseBinary32", BigInteger.class, "parseBigInteger", BigDecimal.class, "parseBigDecimal");

    /** The narrower integers, each to the range it holds: the library reads them as a {@code long}. */
    private static final Map<Class<?>, long[]> NARROWER = Map.of(int.class,
            new long[] {Integer.MIN_VALUE, Integer.MAX_VALUE}, short.class, new long[] {Short.MIN_VALUE,
                    Short.MAX_VALUE}, byte.class, new long[] {Byte.MIN_VALUE, Byte.MAX_VALUE});

    static Tie tie(NumberParser parser, Class<?> type) throws ReflectiveOperationException {
        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        long[] range = NARROWER.get(type);
        Class<?> held = range == null ? type : long.class;
        String name = READS.get(held);
        if (name == null) {
            throw new IllegalArgumentException(type + " is no type the library reads");
        }
        MethodHandle read = lookup.findVirtual(NumberParser.class, name, methodType(held, CharSequence.class))
                .bindTo(parser);
        MethodHandle write = lookup.findVirtual(NumberParser.class, "write",
                methodType(void.class, StringBuilder.class, held)).bindTo(parser);
        if (range != null) {
            // A cast truncates: it is exact only where the parser's own bounds hold the narrower type's range.
            boolean within = parser.min().filter(m -> m.compareTo(BigDecimal.valueOf(range[0])) >= 0).isPresent()
                    && parser.max().filter(m -> m.compareTo(BigDecimal.valueOf(range[1])) <= 0).isPresent();
            if (!within) {
                throw new IllegalArgumentException("the parser's bounds do not hold " + type + "'s range");
            }
            read = MethodHandles.explicitCastArguments(read, methodType(type, CharSequence.class));
            write = write.asType(methodType(void.class, StringBuilder.class, type));
        }
        return new Tie(read, write);
    }

    // ---- the tie in use

    private static final IntegerSize INT8 = new IntegerSize(8, true);
    private static final IntegerSize INT16 = new IntegerSize(16, true);
    private static final IntegerSize UINT8 = new IntegerSize(8, false);
    private static final IntegerSize INT32 = new IntegerSize(32, true);
    private static final IntegerSize INT64 = new IntegerSize(64, true);

    @Test
    void eachHandleIsOfTheExactTypeAndAPrimitiveIsNotBoxed() throws ReflectiveOperationException {
        Object[][] ties = {{int.class, configure(IntegerFacets.of(INT32))},
            {short.class, configure(IntegerFacets.of(UINT8))}, {byte.class, configure(IntegerFacets.of(INT8))},
            {long.class, configure(IntegerFacets.of(INT64))},
            {BigInteger.class, configure(new IntegerFacets(Optional.empty(), Optional.empty(), Optional.empty(),
                    Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()))},
            {double.class, configure(FloatFacets.of(Format.BINARY64))},
            {float.class, configure(FloatFacets.of(Format.BINARY32))},
            {BigDecimal.class, configure(new DecimalFacets(Optional.empty(), Optional.empty(), Optional.empty(),
                    Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()))}};
        for (Object[] each : ties) {
            Class<?> type = (Class<?>) each[0];
            Tie tie = tie((NumberParser) each[1], type);
            assertEquals(methodType(type, CharSequence.class), tie.read().type());
            assertEquals(methodType(void.class, StringBuilder.class, type), tie.write().type());
        }
    }

    @Test
    void anInt32FieldReadsAndWritesAnInt() throws Throwable {
        Tie tie = tie(configure(IntegerFacets.of(INT32)), int.class);
        int value = (int) tie.read().invokeExact((CharSequence) "+0x7FFF_FFFF");
        assertEquals(Integer.MAX_VALUE, value);
        StringBuilder sink = new StringBuilder();
        tie.write().invokeExact(sink, value);
        assertEquals("2147483647", sink.toString());
        NumberConstraintException past = assertThrows(NumberConstraintException.class,
                () -> { int unused = (int) tie.read().invokeExact((CharSequence) "2147483648"); });
        assertEquals(Constraint.MAX, past.constraint());
        assertEquals(NumberSyntaxException.Reason.DECIMAL, assertThrows(NumberSyntaxException.class,
                () -> { int unused = (int) tie.read().invokeExact((CharSequence) "1.5"); }).reason());
    }

    @Test
    void aBoundedInt32RefusesAWriteOutsideItsFacets() throws Throwable {
        IntegerFacets percent = new IntegerFacets(Optional.of(INT32), Optional.of(BigInteger.ZERO), Optional.empty(),
                Optional.empty(), Optional.of(BigInteger.valueOf(101)), Optional.of(BigInteger.valueOf(5)),
                Optional.empty());
        Tie tie = tie(configure(percent), int.class);
        StringBuilder sink = new StringBuilder();
        tie.write().invokeExact(sink, 95);
        assertEquals("95", sink.toString());
        for (int[] refused : new int[][] {{-5, 0}, {105, 1}, {42, 2}}) {
            NumberConstraintException e = assertThrows(NumberConstraintException.class,
                    () -> { tie.write().invokeExact(new StringBuilder(), refused[0]); });
            assertEquals(List.of(Constraint.MIN, Constraint.MAX, Constraint.MULTIPLE_OF).get(refused[1]),
                    e.constraint());
        }
    }

    @Test
    void aUint8FieldIsAShortAndAnInt8FieldAByte() throws Throwable {
        Tie uint8 = tie(configure(IntegerFacets.of(UINT8)), short.class);
        assertEquals((short) 255, (short) uint8.read().invokeExact((CharSequence) "0xFF"));
        assertEquals(Constraint.MIN, assertThrows(NumberConstraintException.class,
                () -> { short unused = (short) uint8.read().invokeExact((CharSequence) "-1"); }).constraint());
        Tie int8 = tie(configure(IntegerFacets.of(INT8)), byte.class);
        byte least = (byte) int8.read().invokeExact((CharSequence) "-128");
        StringBuilder sink = new StringBuilder();
        int8.write().invokeExact(sink, least);
        assertEquals("-128", sink.toString());
        assertThrows(IllegalArgumentException.class, () -> tie(configure(IntegerFacets.of(INT16)), byte.class));
    }

    @Test
    void anInt64FieldAndAnIntegerOfNoWidth() throws Throwable {
        Tie int64 = tie(configure(IntegerFacets.of(INT64)), long.class);
        assertEquals(Long.MIN_VALUE, (long) int64.read().invokeExact((CharSequence) "-9_223_372_036_854_775_808"));
        StringBuilder sink = new StringBuilder();
        int64.write().invokeExact(sink, Long.MIN_VALUE);
        assertEquals("-9223372036854775808", sink.toString());
        Tie integer = tie(configure(new IntegerFacets(Optional.empty(), Optional.of(BigInteger.ONE), Optional.empty(),
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty())), BigInteger.class);
        BigInteger big = (BigInteger) integer.read().invokeExact((CharSequence) ("0b1" + "0".repeat(100)));
        assertEquals(BigInteger.ONE.shiftLeft(100), big);
        sink.setLength(0);
        integer.write().invokeExact(sink, big);
        assertEquals(BigInteger.ONE.shiftLeft(100).toString(), sink.toString());
        assertThrows(NumberConstraintException.class,
                () -> { integer.write().invokeExact(sink, BigInteger.ZERO); });
    }

    @Test
    void aDecimalFieldKeepsItsScaleBothWays() throws Throwable {
        DecimalFacets price = new DecimalFacets(Optional.of(BigDecimal.ZERO), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.of(new BigDecimal("0.01")), Optional.empty(), Optional.empty(),
                Optional.empty());
        Tie tie = tie(configure(price), BigDecimal.class);
        BigDecimal value = (BigDecimal) tie.read().invokeExact((CharSequence) "19.90");
        assertEquals(new BigDecimal("19.90"), value);
        StringBuilder sink = new StringBuilder();
        tie.write().invokeExact(sink, value);
        assertEquals("19.90", sink.toString());
        assertThrows(NumberConstraintException.class,
                () -> { tie.write().invokeExact(new StringBuilder(), new BigDecimal("19.995")); });
        assertThrows(NumberSyntaxException.class,
                () -> { BigDecimal unused = (BigDecimal) tie.read().invokeExact((CharSequence) "0x10"); });
        assertThrows(UnsupportedOperationException.class, () -> configure(new DecimalFacets(Optional.empty(),
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.of(2L), Optional.empty())));
    }

    @Test
    void aFloat64FieldReadsAndWritesADouble() throws Throwable {
        Tie tie = tie(configure(FloatFacets.of(Format.BINARY64)), double.class);
        double value = (double) tie.read().invokeExact((CharSequence) ".1");
        assertEquals(0.1, value);
        StringBuilder sink = new StringBuilder();
        tie.write().invokeExact(sink, value);
        sink.append(' ');
        tie.write().invokeExact(sink, Double.NaN);
        sink.append(' ');
        tie.write().invokeExact(sink, -0.0);
        assertEquals("0.1 .nan -0", sink.toString());
        // TSON reads a hex float as a float64; the library reads it by another method, which no tie of one
        // method reaches.
        assertThrows(NumberSyntaxException.class,
                () -> { double unused = (double) tie.read().invokeExact((CharSequence) "0x1p3"); });
        assertEquals(8.0, configure(FloatFacets.of(Format.BINARY64)).parseHexFloat("0x1p3"));
    }

    @Test
    void aBoundedFloat32FieldReadsAndWritesAFloat() throws Throwable {
        FloatFacets unit = new FloatFacets(Format.BINARY32, Optional.of(BigDecimal.ZERO), Optional.empty(),
                Optional.of(new BigDecimal("0.1")), Optional.empty(), false, false, true, true);
        Tie tie = tie(configure(unit), float.class);
        float value = (float) tie.read().invokeExact((CharSequence) "0.1");
        StringBuilder sink = new StringBuilder();
        tie.write().invokeExact(sink, value);
        assertEquals("0.1", sink.toString());
        assertThrows(NumberConstraintException.class,
                () -> { tie.write().invokeExact(sink, Math.nextUp(0.1f)); });
        assertThrows(NumberSyntaxException.class, () -> { tie.write().invokeExact(sink, Float.NaN); });
    }

    @Test
    void whatIsReadIsWrittenAndReadBackTheSame() throws Throwable {
        Tie ints = tie(configure(IntegerFacets.of(INT32)), int.class);
        Tie doubles = tie(configure(FloatFacets.of(Format.BINARY64)), double.class);
        Tie floats = tie(configure(FloatFacets.of(Format.BINARY32)), float.class);
        java.util.Random random = new java.util.Random(41);
        for (int i = 0; i < 2_000; i++) {
            int n = random.nextInt();
            StringBuilder sink = new StringBuilder();
            ints.write().invokeExact(sink, n);
            assertEquals(n, (int) ints.read().invokeExact((CharSequence) sink));
            double d = Double.longBitsToDouble(random.nextLong());
            sink.setLength(0);
            doubles.write().invokeExact(sink, d);
            double back = (double) doubles.read().invokeExact((CharSequence) sink);
            assertEquals(Double.doubleToLongBits(d), Double.doubleToLongBits(back));
            float f = Float.intBitsToFloat(random.nextInt());
            sink.setLength(0);
            floats.write().invokeExact(sink, f);
            float fBack = (float) floats.read().invokeExact((CharSequence) sink);
            assertEquals(Float.floatToIntBits(f), Float.floatToIntBits(fBack));
        }
        for (String text : List.of("+1_000", "0x10", "+.5e1", "1e0")) {
            Tie tied = text.startsWith("0x") || text.equals("+1_000") ? ints : doubles;
            StringBuilder sink = new StringBuilder();
            if (tied == ints) {
                int value = (int) ints.read().invokeExact((CharSequence) text);
                ints.write().invokeExact(sink, value);
                assertEquals(value, (int) ints.read().invokeExact((CharSequence) sink));
            } else {
                double value = (double) doubles.read().invokeExact((CharSequence) text);
                doubles.write().invokeExact(sink, value);
                assertEquals(value, (double) doubles.read().invokeExact((CharSequence) sink));
            }
        }
    }

    @Test
    void aRefusalThroughAHandleIsTheLibrarysOwn() throws Throwable {
        MethodType read = methodType(long.class, CharSequence.class);
        Tie tie = tie(configure(IntegerFacets.of(INT64)), long.class);
        assertEquals(read, tie.read().type());
        NumberParserException e = assertThrows(NumberParserException.class,
                () -> { long unused = (long) tie.read().invokeExact((CharSequence) "x"); });
        assertEquals(NumberSyntaxException.class, e.getClass());
    }
}
