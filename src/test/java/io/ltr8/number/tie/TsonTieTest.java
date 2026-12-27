package io.ltr8.number.tie;

import static java.lang.invoke.MethodType.methodType;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.Complex;
import io.ltr8.number.ComplexValue;
import io.ltr8.number.ComplexFormat;
import io.ltr8.number.DecimalFormat;
import io.ltr8.number.FloatFormat;
import io.ltr8.number.IntegerFormat;
import io.ltr8.number.NumberConstraintException;
import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException;
import io.ltr8.number.NumberTextException;
import io.ltr8.number.NumberParserException;
import io.ltr8.number.NumberSyntaxException;
import io.ltr8.number.Rational;
import io.ltr8.number.RationalFormat;
import io.ltr8.number.RationalValue;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/**
 * A caller shaped as TSON's tie: a type's facets, as TSON's numeric.tn states them, made into one configured format of
 * the type's family, an {@link IntegerFormat}, a {@link DecimalFormat} or a {@link FloatFormat}, and a field's Java
 * type bound to method handles on it, {@code (CharSequence)T}, {@code (CharSequence,int,int)T} and
 * {@code (StringBuilder,T)void}, each found by its signature alone, the one public method of that shape, with no
 * name made from the type's, no table and no cast. No part of it is the library's. The records copy the shape of TSON's
 * {@code IntegerType}, {@code IntegerSize}, {@code DecimalType} and {@code FloatType}, and nothing of TSON is used.
 *
 * <p>An unsigned read and write of an {@code int} or a {@code long}, {@code readUnsignedInt}, {@code readUnsignedLong}
 * and {@code writeUnsigned}, have the shapes of the signed ones: no signature tells them apart. The tie parts them by
 * one rule of names, the same for every type: a method whose name holds {@code Unsigned} is bound to an unsigned field
 * of the type's own width, and no other is. A caller that binds by shape alone meets two methods of the shape, and
 * refuses it at configuration, as {@link #bySignature} does.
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

    record RationalFacets(Optional<Rational> min, Optional<Rational> exclusiveMin, Optional<Rational> max,
            Optional<Rational> exclusiveMax, Optional<Rational> multipleOf) {
    }

    /** TSON's {@code numeric.complex_component}, its five members. */
    enum ComplexComponent { INTEGER, NUMBER, RATIONAL, FLOAT32, FLOAT64 }

    record ComplexFacets(ComplexComponent component) {
    }

    // ---- the facets made into one configured format

    /** TSON's grammar, as each family's builder takes it: four switches on and its bound of 1,024. */
    static IntegerFormat configure(IntegerFacets facets) {
        return configure(facets, IntegerFormat.WriteRefusal.throwing());
    }

    /** As {@link #configure(IntegerFacets)}, the format's writes refused through {@code writes}. */
    static IntegerFormat configure(IntegerFacets facets, IntegerFormat.WriteRefusal writes) {
        if (facets.members().isPresent()) {
            throw new UnsupportedOperationException("members: no option of the library holds a set");
        }
        IntegerFormat.Builder builder = IntegerFormat.builder().allowPlusSign(true).allowSeparators(true)
                .allowRadixPrefixes(true).maxLength(1_024).writeRefusal(writes);
        // The width is the format's size, refused as itself, and the facets' bounds are the format's bounds.
        facets.size().ifPresent(size -> builder.size(new io.ltr8.number.IntegerSize(size.bits(), size.signed())));
        facets.min().ifPresent(builder::min);
        facets.max().ifPresent(builder::max);
        facets.exclusiveMin().ifPresent(builder::exclusiveMin);
        facets.exclusiveMax().ifPresent(builder::exclusiveMax);
        facets.multipleOf().ifPresent(builder::multipleOf);
        return builder.build();
    }

    static DecimalFormat configure(DecimalFacets facets) {
        if (facets.totalDigits().isPresent() || facets.fractionDigits().isPresent()) {
            // The grammar's maxFractionDigits counts the digits as written, 1.230 three; TSON's counts the value's.
            throw new UnsupportedOperationException("total_digits, fraction_digits: no option counts a value's digits");
        }
        if (facets.members().isPresent()) {
            throw new UnsupportedOperationException("members: no option of the library holds a set");
        }
        DecimalFormat.Builder builder = DecimalFormat.builder().allowPlusSign(true).allowLeadingPoint(true)
                .allowSeparators(true).maxLength(1_024);
        facets.min().ifPresent(builder::min);
        facets.exclusiveMin().ifPresent(builder::exclusiveMin);
        facets.max().ifPresent(builder::max);
        facets.exclusiveMax().ifPresent(builder::exclusiveMax);
        facets.multipleOf().ifPresent(builder::multipleOf);
        return builder.build();
    }

    static FloatFormat configure(FloatFacets facets) {
        // TSON's four facets admit when true; the family's two refusing options are off until given.
        FloatFormat.Builder builder = FloatFormat.builder().width(facets.format() == Format.BINARY32
                ? FloatFormat.Width.BINARY32 : FloatFormat.Width.BINARY64).allowPlusSign(true).allowLeadingPoint(true)
                .allowSeparators(true).allowHexFloats(true).allowNan(facets.allowNan())
                .allowInfinity(facets.allowInfinity()).refuseSubnormal(!facets.allowSubnormal())
                .refuseNegativeZero(!facets.allowNegativeZero()).maxLength(1_024);
        // A bound as written, 0.1, is rounded once to the facets' width by the format: no check is left here.
        facets.min().ifPresent(builder::min);
        facets.exclusiveMin().ifPresent(builder::exclusiveMin);
        facets.max().ifPresent(builder::max);
        facets.exclusiveMax().ifPresent(builder::exclusiveMax);
        return builder.build();
    }

    static RationalFormat configure(RationalFacets facets) {
        // TSON's rational reads a plus sign and separators, as its other numbers do; no point and no exponent.
        RationalFormat.Builder builder = RationalFormat.builder().allowPlusSign(true).allowSeparators(true)
                .maxLength(1_024);
        facets.min().ifPresent(builder::min);
        facets.exclusiveMin().ifPresent(builder::exclusiveMin);
        facets.max().ifPresent(builder::max);
        facets.exclusiveMax().ifPresent(builder::exclusiveMax);
        facets.multipleOf().ifPresent(builder::multipleOf);
        return builder.build();
    }

    static ComplexFormat configure(ComplexFacets facets) {
        ComplexFormat.Component component = switch (facets.component()) {
            case INTEGER -> ComplexFormat.Component.INTEGER;
            case NUMBER -> ComplexFormat.Component.DECIMAL;
            case RATIONAL, FLOAT32, FLOAT64 -> throw new UnsupportedOperationException(facets.component()
                    + ": no component of the library reads it, and Complex holds two decimals");
        };
        return ComplexFormat.builder().allowPlusSign(true).allowLeadingPoint(true).allowSeparators(true)
                .component(component).maxLength(1_024).build();
    }

    // ---- the tie: a Java type to its read and its write, each a method handle bound to the format

    record Tie(MethodHandle read, MethodHandle slice, MethodHandle write) {
    }

    /**
     * The one public method of {@code format}'s class of the signature {@code type}, found by its signature alone and
     * not by a name made from the type's: a read {@code (CharSequence)T} or {@code (CharSequence, int, int)T}, or a
     * write {@code (StringBuilder, T)void}. None, or more than one, is refused here, at configuration.
     */
    private static MethodHandle bySignature(Object format, MethodType type) throws ReflectiveOperationException {
        return bySignature(format, type, false);
    }

    /**
     * As {@link #bySignature(Object, MethodType)}, among the methods whose name holds {@code Unsigned} where
     * {@code unsigned}, and among the others where not.
     */
    private static MethodHandle bySignature(Object format, MethodType type, boolean unsigned)
            throws ReflectiveOperationException {
        return byShape(format, type, m -> m.getName().contains("Unsigned") == unsigned);
    }

    /** The one public method of {@code format}'s class of the signature {@code type} that {@code among} admits. */
    private static MethodHandle byShape(Object format, MethodType type, java.util.function.Predicate<Method> among)
            throws ReflectiveOperationException {
        Method found = null;
        for (Method m : format.getClass().getMethods()) {
            if (!Modifier.isStatic(m.getModifiers()) && m.getReturnType() == type.returnType()
                    && Arrays.equals(m.getParameterTypes(), type.parameterArray()) && among.test(m)) {
                if (found != null) {
                    throw new NoSuchMethodException(type + " is both " + found.getName() + " and " + m.getName());
                }
                found = m;
            }
        }
        if (found == null) {
            throw new NoSuchMethodException(format.getClass().getSimpleName() + " has no " + type);
        }
        return MethodHandles.publicLookup().unreflect(found).bindTo(format);
    }

    /**
     * The read and the write of {@code type} on {@code format}, found by signature alone. A type the format does not
     * read is refused here, at configuration, and not at a read.
     */
    static Tie tie(Object format, Class<?> type) throws ReflectiveOperationException {
        // TSON binds a value to its own type or a wider one, never a narrower: a binary64 is no float.
        if (format instanceof FloatFormat f && f.width() == FloatFormat.Width.BINARY64 && type == float.class) {
            throw new NoSuchMethodException("a binary64 into a float narrows");
        }
        MethodHandle read = bySignature(format, methodType(type, CharSequence.class));
        MethodHandle slice = bySignature(format, methodType(type, CharSequence.class, int.class, int.class));
        MethodHandle write = bySignature(format, methodType(void.class, StringBuilder.class, type));
        return new Tie(read, slice, write);
    }

    /**
     * The unsigned read and write of {@code type}, an {@code int} or a {@code long}, on {@code format}: of an unsigned
     * field of the type's own width, a {@code uint32} into an {@code int} or a {@code uint64} into a {@code long},
     * which holds its value's bits. Each is found by its signature among the methods whose name holds
     * {@code Unsigned}.
     */
    static Tie unsignedTie(IntegerFormat format, Class<?> type) throws ReflectiveOperationException {
        MethodHandle read = bySignature(format, methodType(type, CharSequence.class), true);
        MethodHandle slice = bySignature(format, methodType(type, CharSequence.class, int.class, int.class), true);
        MethodHandle write = bySignature(format, methodType(void.class, StringBuilder.class, type), true);
        return new Tie(read, slice, write);
    }

    // ---- the tie in use

    private static final IntegerSize INT8 = new IntegerSize(8, true);
    private static final IntegerSize INT16 = new IntegerSize(16, true);
    private static final IntegerSize UINT8 = new IntegerSize(8, false);
    private static final IntegerSize INT32 = new IntegerSize(32, true);
    private static final IntegerSize INT64 = new IntegerSize(64, true);
    private static final IntegerFacets INTEGER = new IntegerFacets(Optional.empty(), Optional.empty(), Optional.empty(),
            Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());

    @Test
    void eachHandleIsOfTheExactTypeAndAPrimitiveIsNotBoxed() throws ReflectiveOperationException {
        Object[][] ties = {{int.class, configure(IntegerFacets.of(INT32))},
            {short.class, configure(IntegerFacets.of(UINT8))}, {byte.class, configure(IntegerFacets.of(INT8))},
            {long.class, configure(IntegerFacets.of(INT64))}, {BigInteger.class, configure(INTEGER)},
            {double.class, configure(FloatFacets.of(Format.BINARY64))},
            {float.class, configure(FloatFacets.of(Format.BINARY32))},
            {BigDecimal.class, configure(new DecimalFacets(Optional.empty(), Optional.empty(), Optional.empty(),
                    Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()))}};
        for (Object[] each : ties) {
            Class<?> type = (Class<?>) each[0];
            Tie tie = tie(each[1], type);
            assertEquals(methodType(type, CharSequence.class), tie.read().type());
            assertEquals(methodType(type, CharSequence.class, int.class, int.class), tie.slice().type());
            assertEquals(methodType(void.class, StringBuilder.class, type), tie.write().type());
        }
        assertThrows(NoSuchMethodException.class, () -> tie(configure(INTEGER), double.class),
                "a type the format does not read is refused at configuration");
        assertThrows(NoSuchMethodException.class, () -> tie(configure(FloatFacets.of(Format.BINARY64)), long.class));
    }

    @Test
    void anInt32FieldReadsAndWritesAnInt() throws Throwable {
        Tie tie = tie(configure(IntegerFacets.of(INT32)), int.class);
        int value = (int) tie.read().invokeExact((CharSequence) "+0x7FFF_FFFF");
        assertEquals(Integer.MAX_VALUE, value);
        StringBuilder sink = new StringBuilder();
        tie.write().invokeExact(sink, value);
        assertEquals("2147483647", sink.toString());
        assertEquals(42, (int) tie.slice().invokeExact((CharSequence) "[42]", 1, 3));
        NumberConstraintException outside = assertThrows(NumberConstraintException.class,
                () -> { int unused = (int) tie.read().invokeExact((CharSequence) "2147483648"); });
        assertEquals(List.of(Constraint.SIZE, 32L, true), List.of(outside.constraint(), outside.bound(),
                outside.signed()), "the size is judged before the int's range");
        Tie wider = tie(configure(IntegerFacets.of(INT64)), int.class);
        NumberLimitException past = assertThrows(NumberLimitException.class,
                () -> { int unused = (int) wider.read().invokeExact((CharSequence) "2147483648"); });
        assertEquals(Integer.MAX_VALUE, past.bound(), "the int's range is judged before the bounds");
        IntegerFacets int32Below = new IntegerFacets(Optional.of(INT32), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.of(BigInteger.valueOf(1_000)), Optional.empty(), Optional.empty());
        Tie below = tie(configure(int32Below), int.class);
        assertEquals(Constraint.EXCLUSIVE_MAX, assertThrows(NumberConstraintException.class,
                () -> { int unused = (int) below.read().invokeExact((CharSequence) "1000"); }).constraint());
        assertEquals(NumberSyntaxException.Reason.DECIMAL, assertThrows(NumberSyntaxException.class,
                () -> { int unused = (int) tie.read().invokeExact((CharSequence) "1.5"); }).reason());
    }

    @Test
    void aBoundedInt32RefusesAWriteOutsideItsFacetsAndNamesTheExclusiveBound() throws Throwable {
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
            assertEquals(List.of(Constraint.MIN, Constraint.EXCLUSIVE_MAX, Constraint.MULTIPLE_OF).get(refused[1]),
                    e.constraint());
        }
    }

    @Test
    void anIntegerOfAnyWidthBindsToANarrowerFieldAndIsHeldToItsRangePerValue() throws Throwable {
        Tie uint8 = tie(configure(IntegerFacets.of(UINT8)), short.class);
        assertEquals((short) 255, (short) uint8.read().invokeExact((CharSequence) "0xFF"));
        assertEquals(Constraint.SIZE, assertThrows(NumberConstraintException.class,
                () -> { short unused = (short) uint8.read().invokeExact((CharSequence) "-1"); }).constraint());
        Tie int8 = tie(configure(IntegerFacets.of(INT8)), byte.class);
        byte least = (byte) int8.read().invokeExact((CharSequence) "-128");
        StringBuilder sink = new StringBuilder();
        int8.write().invokeExact(sink, least);
        assertEquals("-128", sink.toString());
        // An int16 bound to a byte field: each value is held to a byte's range, and no cast truncates one.
        Tie int16 = tie(configure(IntegerFacets.of(INT16)), byte.class);
        assertEquals((byte) 100, (byte) int16.read().invokeExact((CharSequence) "100"));
        NumberLimitException past = assertThrows(NumberLimitException.class,
                () -> { byte unused = (byte) int16.read().invokeExact((CharSequence) "300"); });
        assertEquals(NumberLimitException.Limit.RANGE, past.limit());
        assertEquals(Byte.MAX_VALUE, past.bound());
        Tie unbounded = tie(configure(INTEGER), int.class);
        assertEquals(Integer.MIN_VALUE, assertThrows(NumberLimitException.class,
                () -> { int unused = (int) unbounded.read().invokeExact((CharSequence) "-0x8000_0001"); }).bound());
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
        assertThrows(NumberSyntaxException.class,
                () -> { BigDecimal unused = (BigDecimal) tie.read().invokeExact((CharSequence) ".nan"); });
        assertThrows(UnsupportedOperationException.class, () -> configure(new DecimalFacets(Optional.empty(),
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.of(2L), Optional.empty())));
    }

    @Test
    void aFloat64FieldReadsEverySpellingByOneHandle() throws Throwable {
        Tie tie = tie(configure(FloatFacets.of(Format.BINARY64)), double.class);
        assertEquals(0.1, (double) tie.read().invokeExact((CharSequence) ".1"));
        assertEquals(8.0, (double) tie.read().invokeExact((CharSequence) "0x1p3"));
        assertEquals(-1e3, (double) tie.read().invokeExact((CharSequence) "-1_000"));
        assertEquals(Double.NEGATIVE_INFINITY, (double) tie.read().invokeExact((CharSequence) "-.inf"));
        StringBuilder sink = new StringBuilder();
        tie.write().invokeExact(sink, 0.1);
        sink.append(' ');
        tie.write().invokeExact(sink, Double.NaN);
        sink.append(' ');
        tie.write().invokeExact(sink, -0.0);
        assertEquals("0.1 .nan -0", sink.toString());
    }

    @Test
    void allowNanIsApartFromAllowInfinity() throws Throwable {
        FloatFacets finiteOrNan = new FloatFacets(Format.BINARY64, Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty(), true, false, true, true);
        Tie tie = tie(configure(finiteOrNan), double.class);
        assertEquals(Double.NaN, (double) tie.read().invokeExact((CharSequence) ".nan"));
        assertThrows(NumberSyntaxException.class,
                () -> { double unused = (double) tie.read().invokeExact((CharSequence) ".inf"); });
        assertThrows(NumberSyntaxException.class,
                () -> { tie.write().invokeExact(new StringBuilder(), Double.POSITIVE_INFINITY); });
        // A type that admits no infinity reads none from a finite text past the greatest double either.
        assertEquals(Constraint.REFUSE_OVERFLOW, assertThrows(NumberConstraintException.class,
                () -> { double unused = (double) tie.read().invokeExact((CharSequence) "-1e999"); }).constraint());
    }

    @Test
    void aBoundedFloat32FieldReadsAndWritesAFloat() throws Throwable {
        FloatFacets unit = new FloatFacets(Format.BINARY32, Optional.of(BigDecimal.ZERO), Optional.empty(),
                Optional.empty(), Optional.of(new BigDecimal("0.5")), false, false, true, true);
        Tie tie = tie(configure(unit), float.class);
        float value = (float) tie.read().invokeExact((CharSequence) "0.1");
        StringBuilder sink = new StringBuilder();
        tie.write().invokeExact(sink, value);
        assertEquals("0.1", sink.toString());
        assertEquals(Constraint.EXCLUSIVE_MAX, assertThrows(NumberConstraintException.class,
                () -> { tie.write().invokeExact(sink, 0.5f); }).constraint());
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
    }

    /** A diagnostic of the caller's own, which the tie gives each format at configuration. */
    static final class Diagnostic extends RuntimeException {
        Diagnostic(String message) {
            super(message, null, false, false);
        }
    }

    @Test
    void aRefusalThroughAHandleIsTheCallersOwnWhereTheFormatIsGivenOne() throws Throwable {
        Tie plain = tie(configure(IntegerFacets.of(INT64)), long.class);
        assertEquals(methodType(long.class, CharSequence.class), plain.read().type());
        NumberParserException e = assertThrows(NumberParserException.class,
                () -> { long unused = (long) plain.read().invokeExact((CharSequence) "x"); });
        assertEquals(NumberSyntaxException.class, e.getClass());

        IntegerFormat.ReadRefusal reads = new IntegerFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, IntegerFormat format,
                    NumberSyntaxException.Reason reason, int index) {
                return new Diagnostic("number.syntax." + reason + " at " + (index - from));
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, IntegerFormat format,
                    Constraint constraint, long count, long bound) {
                return new Diagnostic("number.length." + constraint + " " + count + " of " + bound);
            }

            @Override
            public RuntimeException bound(CharSequence text, int from, int to, IntegerFormat format,
                    Constraint constraint, BigInteger bound) {
                return new Diagnostic("number.facet." + constraint + " " + bound);
            }

            @Override
            public RuntimeException size(CharSequence text, int from, int to, IntegerFormat format,
                    io.ltr8.number.IntegerSize size) {
                return new Diagnostic("number.size " + size.bits());
            }

            @Override
            public RuntimeException limit(CharSequence text, int from, int to, IntegerFormat format,
                    NumberLimitException.Limit limit, long bound, int index) {
                return new Diagnostic("number.limit." + limit + " " + bound + " at " + index);
            }
        };
        IntegerFormat.WriteRefusal writes = new IntegerFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, IntegerFormat format,
                    NumberSyntaxException.Reason reason, int index) {
                return new Diagnostic("write.syntax." + reason);
            }

            @Override
            public RuntimeException length(IntegerFormat format, Constraint constraint, long count, long bound) {
                return new Diagnostic("write.length." + constraint);
            }

            @Override
            public RuntimeException bound(CharSequence text, IntegerFormat format, Constraint constraint,
                    BigInteger bound) {
                return new Diagnostic("write.facet." + constraint + " " + bound);
            }

            @Override
            public RuntimeException size(CharSequence text, IntegerFormat format, io.ltr8.number.IntegerSize size) {
                return new Diagnostic("write.size " + size.bits());
            }
        };
        IntegerFormat percent = IntegerFormat.builder().min(0).max(100).readRefusal(reads).writeRefusal(writes)
                .build();
        Tie tie = tie(percent, byte.class);
        assertEquals("number.syntax.CHARACTER at 1", assertThrows(Diagnostic.class,
                () -> { byte unused = (byte) tie.slice().invokeExact((CharSequence) "[1x]", 1, 3); }).getMessage());
        assertEquals("number.limit.RANGE 127 at 0", assertThrows(Diagnostic.class,
                () -> { byte unused = (byte) tie.read().invokeExact((CharSequence) "128"); }).getMessage());
        assertEquals("number.limit.RANGE -128 at 2", assertThrows(Diagnostic.class,
                () -> { byte unused = (byte) tie.slice().invokeExact((CharSequence) "[[-129]", 2, 6); }).getMessage());
        assertEquals("number.facet.MAX 100", assertThrows(Diagnostic.class,
                () -> { byte unused = (byte) tie.read().invokeExact((CharSequence) "101"); }).getMessage());
        assertEquals("write.facet.MIN 0", assertThrows(Diagnostic.class,
                () -> { tie.write().invokeExact(new StringBuilder(), (byte) -1); }).getMessage());
    }

    /**
     * A write bound as a handle {@code (StringBuilder, T)void} is refused through the refusal the builder was given,
     * which is handed the text the write would have appended and the bound or the size broken: so a caller words its
     * message from them, and keeps no copy of the facets it configured from.
     */
    @Test
    void aWritesRefusalWordsItsMessageFromTheTextAndTheBoundItIsHanded() throws Throwable {
        IntegerFacets facets = IntegerFacets.of(UINT8);
        IntegerFormat.WriteRefusal writes = new IntegerFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, IntegerFormat format,
                    NumberSyntaxException.Reason reason, int index) {
                return new Diagnostic("write.syntax." + reason);
            }

            @Override
            public RuntimeException length(IntegerFormat format, Constraint constraint, long count, long bound) {
                return new Diagnostic("write.length." + constraint);
            }

            @Override
            public RuntimeException bound(CharSequence text, IntegerFormat format, Constraint constraint,
                    BigInteger bound) {
                return new Diagnostic(constraint == Constraint.MAX ? text + " is above the maximum " + bound
                        : "write.facet." + constraint);
            }

            @Override
            public RuntimeException size(CharSequence text, IntegerFormat format, io.ltr8.number.IntegerSize size) {
                return new Diagnostic(text + " is outside " + (size.signed() ? "int" : "uint") + size.bits());
            }
        };
        IntegerFormat format = configure(facets, writes);
        Tie uint8 = tie(format, short.class);
        assertEquals("300 is outside uint8", assertThrows(Diagnostic.class,
                () -> { uint8.write().invokeExact(new StringBuilder(), (short) 300); }).getMessage());
        assertEquals("-1 is outside uint8", assertThrows(Diagnostic.class,
                () -> { uint8.write().invokeExact(new StringBuilder(), (short) -1); }).getMessage());
        Tie wide = tie(format, BigInteger.class);
        assertEquals("1000000000000000000000 is outside uint8", assertThrows(Diagnostic.class,
                () -> { wide.write().invokeExact(new StringBuilder(), BigInteger.TEN.pow(21)); }).getMessage());
        IntegerFormat percent = configure(new IntegerFacets(Optional.of(UINT8), Optional.empty(), Optional.empty(),
                Optional.of(BigInteger.valueOf(100)), Optional.empty(), Optional.empty(), Optional.empty()), writes);
        assertEquals("101 is above the maximum 100", assertThrows(Diagnostic.class,
                () -> { tie(percent, short.class).write().invokeExact(new StringBuilder(), (short) 101); })
                .getMessage());
    }

    /**
     * A {@code uint64} field bound to a {@code long} reads and writes the value's bits by the unsigned methods, which
     * the tie finds among those whose name holds {@code Unsigned}; by shape alone it meets two methods and refuses the
     * shape, naming both. A {@code uint32} is bound to an {@code int} the same way, and to a {@code long}, which holds
     * its value, by the signed methods.
     */
    @Test
    void anUnsignedFieldOfItsTypesWidthBindsByTheRuleOfNames() throws Throwable {
        IntegerFormat uint64 = configure(IntegerFacets.of(new IntegerSize(64, false)));
        Tie bits = unsignedTie(uint64, long.class);
        assertEquals(methodType(long.class, CharSequence.class), bits.read().type());
        assertEquals(-1L, (long) bits.read().invokeExact((CharSequence) "18_446_744_073_709_551_615"));
        assertEquals(Long.MIN_VALUE, (long) bits.slice().invokeExact((CharSequence) "[0x8000_0000_0000_0000]", 1, 22));
        StringBuilder sink = new StringBuilder();
        bits.write().invokeExact(sink, -1L);
        assertEquals("18446744073709551615", sink.toString());
        // Under the size, -1 is outside it, which is judged before the range; with no size it is past the range.
        assertEquals(Constraint.SIZE, assertThrows(NumberConstraintException.class,
                () -> { long unused = (long) bits.read().invokeExact((CharSequence) "-1"); }).constraint());
        assertEquals(0, assertThrows(NumberLimitException.class,
                () -> IntegerFormat.STANDARD.readUnsignedLong("-1")).bound());
        // The signed read of the same format holds a long's range, which the size does not move.
        Tie signed = tie(uint64, long.class);
        assertEquals(Long.MAX_VALUE, assertThrows(NumberLimitException.class,
                () -> { long unused = (long) signed.read().invokeExact((CharSequence) "18446744073709551615"); })
                .bound());
        NoSuchMethodException two = assertThrows(NoSuchMethodException.class,
                () -> byShape(uint64, methodType(long.class, CharSequence.class), m -> true));
        assertTrue(two.getMessage().contains("readLong") && two.getMessage().contains("readUnsignedLong"),
                two::getMessage);
        IntegerFormat uint32 = configure(IntegerFacets.of(new IntegerSize(32, false)));
        assertEquals(-1, (int) unsignedTie(uint32, int.class).read().invokeExact((CharSequence) "4294967295"));
        assertEquals(4_294_967_295L, (long) tie(uint32, long.class).read().invokeExact((CharSequence) "4294967295"));
        assertThrows(NoSuchMethodException.class, () -> unsignedTie(uint32, short.class),
                "no unsigned read of a short");
    }

    private static Rational r(long numerator, long denominator) {
        return new Rational(BigInteger.valueOf(numerator), BigInteger.valueOf(denominator));
    }

    @Test
    void aRationalFieldReadsAndWritesARationalAsWritten() throws Throwable {
        RationalFacets unit = new RationalFacets(Optional.of(r(0, 1)), Optional.empty(), Optional.empty(),
                Optional.of(r(1, 1)), Optional.of(r(1, 12)));
        Tie tie = tie(configure(unit), Rational.class);
        assertEquals(methodType(Rational.class, CharSequence.class), tie.read().type());
        assertEquals(methodType(void.class, StringBuilder.class, Rational.class), tie.write().type());
        Rational value = (Rational) tie.read().invokeExact((CharSequence) "+2/4");
        assertEquals(BigInteger.valueOf(4), value.denominator());
        StringBuilder sink = new StringBuilder();
        tie.write().invokeExact(sink, value);
        assertEquals("2/4", sink.toString());
        assertEquals(r(1, 3), (Rational) tie.slice().invokeExact((CharSequence) "[1/3]", 1, 4));
        assertEquals(Constraint.EXCLUSIVE_MAX, assertThrows(NumberConstraintException.class,
                () -> { Rational unused = (Rational) tie.read().invokeExact((CharSequence) "12/12"); }).constraint());
        assertEquals(Constraint.MULTIPLE_OF, assertThrows(NumberConstraintException.class,
                () -> { tie.write().invokeExact(new StringBuilder(), r(1, 5)); }).constraint());
    }

    @Test
    void aComplexFieldReadsAndWritesAComplexOfItsComponent() throws Throwable {
        Tie number = tie(configure(new ComplexFacets(ComplexComponent.NUMBER)), Complex.class);
        assertEquals(methodType(Complex.class, CharSequence.class, int.class, int.class), number.slice().type());
        Complex value = (Complex) number.read().invokeExact((CharSequence) "+1_000.50-.25i");
        assertEquals(new Complex(new BigDecimal("1000.50"), new BigDecimal("-0.25")), value);
        StringBuilder sink = new StringBuilder();
        number.write().invokeExact(sink, value);
        assertEquals("1000.50-0.25i", sink.toString());
        assertEquals(value, (Complex) number.read().invokeExact((CharSequence) sink));
        Tie gaussian = tie(configure(new ComplexFacets(ComplexComponent.INTEGER)), Complex.class);
        assertEquals(NumberSyntaxException.Reason.DECIMAL, assertThrows(NumberSyntaxException.class,
                () -> { Complex unused = (Complex) gaussian.read().invokeExact((CharSequence) "1.5+2i"); }).reason());
        for (ComplexComponent other : List.of(ComplexComponent.RATIONAL, ComplexComponent.FLOAT32,
                ComplexComponent.FLOAT64)) {
            assertThrows(UnsupportedOperationException.class, () -> configure(new ComplexFacets(other)));
        }
    }

    // ---- a caller's own type, by a value function given at the read and a write by its accessors

    /** A caller's own fraction of two longs, and one of two BigIntegers: no type of the library. */
    record Fraction(long numerator, long denominator) {
    }

    record Ratio(BigInteger numerator, BigInteger denominator) {
    }

    /** A caller's own Gaussian integer. */
    record Gaussian(long real, long imaginary) {
    }

    private static final RationalValue<Fraction> FRACTION = new RationalValue<>() {
        @Override
        public Fraction of(BigInteger numerator, BigInteger denominator) {
            return new Fraction(numerator.longValueExact(), denominator.longValueExact());
        }

        @Override
        public Fraction of(long numerator, long denominator) {
            return new Fraction(numerator, denominator);
        }
    };

    private static final ComplexValue<Gaussian> GAUSSIAN = new ComplexValue<>() {
        @Override
        public Gaussian of(BigDecimal real, BigDecimal imaginary) {
            return new Gaussian(real.longValueExact(), imaginary.longValueExact());
        }

        @Override
        public Gaussian of(long real, long imaginary) {
            return new Gaussian(real, imaginary);
        }
    };

    /**
     * The read and the write of a caller's record {@code type} on {@code format}: the read with {@code value}, of the
     * format's {@code *Value} type {@code valueType}, inserted at the tie, and the write by parts, the parts taken by
     * the record's accessors. The read is found by the rule that names it, {@code readValue}, and the format's value
     * type, and the write by the types of the record's components.
     */
    static Tie tie(Object format, Class<? extends Record> type, Class<?> valueType, Object value)
            throws ReflectiveOperationException {
        MethodType read = methodType(type, CharSequence.class);
        MethodHandle whole = bySignature(format, methodType(Object.class, CharSequence.class, valueType));
        MethodHandle slice = bySignature(format, methodType(Object.class, CharSequence.class, int.class, int.class,
                valueType));
        RecordComponent[] components = type.getRecordComponents();
        Class<?>[] parts = new Class<?>[components.length];
        MethodHandle[] accessors = new MethodHandle[components.length];
        for (int i = 0; i < components.length; i++) {
            parts[i] = components[i].getType();
            accessors[i] = MethodHandles.lookup().unreflect(components[i].getAccessor());
        }
        // write(StringBuilder, P, Q), each part from the record by its accessor, then the one record to both.
        MethodHandle write = bySignature(format, methodType(void.class, StringBuilder.class, parts));
        write = MethodHandles.filterArguments(write, 1, accessors);
        write = MethodHandles.permuteArguments(write, methodType(void.class, StringBuilder.class, type), 0, 1, 1);
        return new Tie(MethodHandles.insertArguments(whole, 1, value).asType(read),
                MethodHandles.insertArguments(slice, 3, value).asType(read.appendParameterTypes(int.class, int.class)),
                write);
    }

    @Test
    void twoFieldsOfACallersOwnTypesShareOneFormatEachByItsValue() throws Throwable {
        RationalFacets unit = new RationalFacets(Optional.of(r(0, 1)), Optional.empty(), Optional.empty(),
                Optional.of(r(1, 1)), Optional.of(r(1, 12)));
        RationalFormat format = configure(unit);
        Tie fraction = tie(format, Fraction.class, RationalValue.class, FRACTION);
        Tie ratio = tie(format, Ratio.class, RationalValue.class, (RationalValue<Ratio>) Ratio::new);
        assertEquals(methodType(Fraction.class, CharSequence.class), fraction.read().type());
        assertEquals(methodType(Ratio.class, CharSequence.class, int.class, int.class), ratio.slice().type());
        assertEquals(methodType(void.class, StringBuilder.class, Fraction.class), fraction.write().type());
        assertEquals(methodType(void.class, StringBuilder.class, Ratio.class), ratio.write().type());
        assertEquals(new Fraction(2, 4), (Fraction) fraction.read().invokeExact((CharSequence) "+2/4"));
        assertEquals(new Ratio(BigInteger.TWO, BigInteger.valueOf(4)),
                (Ratio) ratio.read().invokeExact((CharSequence) "+2/4"));
        assertEquals(new Fraction(1, 3), (Fraction) fraction.slice().invokeExact((CharSequence) "[1/3]", 1, 4));
        StringBuilder sink = new StringBuilder();
        fraction.write().invokeExact(sink, new Fraction(1, 3));
        sink.append(',');
        ratio.write().invokeExact(sink, new Ratio(BigInteger.TEN.pow(20), BigInteger.TEN.pow(20).shiftLeft(2)));
        assertEquals("1/3,100000000000000000000/400000000000000000000", sink.toString());
        // The refusals are the format's, whichever type is read or written.
        for (Tie tie : List.of(fraction, ratio)) {
            assertEquals(Constraint.EXCLUSIVE_MAX, assertThrows(NumberConstraintException.class,
                    () -> { Object unused = tie.read().invoke((CharSequence) "12/12"); }).constraint());
        }
        assertEquals(Constraint.MULTIPLE_OF, assertThrows(NumberConstraintException.class,
                () -> { fraction.write().invokeExact(new StringBuilder(), new Fraction(1, 5)); }).constraint());
        // A denominator of no fraction is refused as the read refuses its text.
        NumberSyntaxException zero = assertThrows(NumberSyntaxException.class,
                () -> { fraction.write().invokeExact(new StringBuilder(), new Fraction(1, 0)); });
        assertEquals(NumberSyntaxException.Reason.CHARACTER, zero.reason());
        assertEquals(2, zero.index());
    }

    @Test
    void aGaussianIntegerAndAComplexShareOneFormat() throws Throwable {
        ComplexFormat format = configure(new ComplexFacets(ComplexComponent.INTEGER));
        Tie gaussian = tie(format, Gaussian.class, ComplexValue.class, GAUSSIAN);
        Tie complex = tie(format, Complex.class);
        assertEquals(methodType(Gaussian.class, CharSequence.class), gaussian.read().type());
        assertEquals(methodType(void.class, StringBuilder.class, Gaussian.class), gaussian.write().type());
        assertEquals(new Gaussian(3, -4), (Gaussian) gaussian.read().invokeExact((CharSequence) "+3-4i"));
        assertEquals(new Gaussian(0, 1_000), (Gaussian) gaussian.read().invokeExact((CharSequence) "1_000i"));
        assertEquals(new Complex(BigDecimal.valueOf(3), BigDecimal.valueOf(-4)),
                (Complex) complex.read().invokeExact((CharSequence) "+3-4i"));
        StringBuilder sink = new StringBuilder();
        gaussian.write().invokeExact(sink, new Gaussian(Long.MIN_VALUE, 0));
        assertEquals("-9223372036854775808+0i", sink.toString());
        assertEquals(new Gaussian(Long.MIN_VALUE, 0), (Gaussian) gaussian.read().invokeExact((CharSequence) sink));
        assertEquals(NumberSyntaxException.Reason.DECIMAL, assertThrows(NumberSyntaxException.class,
                () -> { Gaussian unused = (Gaussian) gaussian.read().invokeExact((CharSequence) "1.5+2i"); }).reason());
        // A part past a long the format admits, and the caller's type refuses.
        assertThrows(ArithmeticException.class, () -> {
            Gaussian unused = (Gaussian) gaussian.read().invokeExact((CharSequence) "9223372036854775808+1i");
        });
    }

    @Test
    void aStringFieldBindsToEachFormatByTheSameRule() throws Throwable {
        Object[][] formats = {{configure(IntegerFacets.of(INT32)), "+0x1F", "2147483648"},
            {configure(new DecimalFacets(Optional.empty(), Optional.empty(), Optional.of(BigDecimal.TEN),
                    Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty())),
                "+1_000e-3", "10.01"},
            {configure(FloatFacets.of(Format.BINARY32)), "0x1.8p3", "1e"},
            {configure(new RationalFacets(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                    Optional.of(r(1, 2)))), "+1_0/4", "1/3"},
            {configure(new ComplexFacets(ComplexComponent.INTEGER)), "+3-4i", "3.5-4i"}};
        for (Object[] each : formats) {
            Tie tie = tie(each[0], String.class);
            assertEquals(methodType(String.class, CharSequence.class), tie.read().type());
            assertEquals(methodType(String.class, CharSequence.class, int.class, int.class), tie.slice().type());
            assertEquals(methodType(void.class, StringBuilder.class, String.class), tie.write().type());
            String admitted = (String) each[1];
            assertEquals(admitted, (String) tie.read().invokeExact((CharSequence) admitted), "as written");
            assertEquals(admitted, (String) tie.slice().invokeExact((CharSequence) ("[" + admitted + "]"), 1,
                    admitted.length() + 1));
            StringBuilder sink = new StringBuilder();
            tie.write().invokeExact(sink, admitted);
            assertEquals(admitted, sink.toString(), "as given");
            String refused = (String) each[2];
            assertThrows(NumberParserException.class,
                    () -> { String unused = (String) tie.read().invokeExact((CharSequence) refused); }, refused);
            assertThrows(NumberParserException.class,
                    () -> { tie.write().invokeExact(new StringBuilder(), refused); }, refused);
        }
    }

    @Test
    void allFourFloatFacetsPassThroughToTheFormat() throws Throwable {
        FloatFacets strict32 = new FloatFacets(Format.BINARY32, Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), false, false, false, false);
        Tie tie = tie(configure(strict32), float.class);
        Tie wide = tie(configure(new FloatFacets(Format.BINARY64, Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), false, false, false, false)), double.class);
        assertEquals(Constraint.REFUSE_SUBNORMAL, assertThrows(NumberConstraintException.class,
                () -> { float unused = (float) tie.read().invokeExact((CharSequence) "1e-40"); }).constraint());
        assertEquals(1e-40, (double) wide.read().invokeExact((CharSequence) "1e-40"), "a normal double");
        assertEquals(Constraint.REFUSE_SUBNORMAL, assertThrows(NumberConstraintException.class,
                () -> { double unused = (double) wide.read().invokeExact((CharSequence) "4.9e-324"); }).constraint());
        assertEquals(Constraint.REFUSE_NEGATIVE_ZERO, assertThrows(NumberConstraintException.class,
                () -> { float unused = (float) tie.read().invokeExact((CharSequence) "-0.0"); }).constraint());
        StringBuilder sink = new StringBuilder("v=");
        assertEquals(Constraint.REFUSE_NEGATIVE_ZERO, assertThrows(NumberConstraintException.class,
                () -> { tie.write().invokeExact(sink, -0.0f); }).constraint());
        assertEquals("v=", sink.toString());
        assertEquals(0.0f, (float) tie.read().invokeExact((CharSequence) "0.0"));
        assertThrows(NumberSyntaxException.class,
                () -> { float unused = (float) tie.read().invokeExact((CharSequence) ".nan"); });
        assertEquals(0.0f, configure(FloatFacets.of(Format.BINARY32)).readFloat("1e-50"),
                "with every facet true, nothing is refused: an underflow is a zero");
    }

    @Test
    void theWidthIsTsonsAndABoundAsWrittenIsRoundedOnceToIt() throws Throwable {
        FloatFacets below = new FloatFacets(Format.BINARY32, Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.of(new BigDecimal("0.1")), false, false, true, true);
        FloatFormat format = configure(below);
        assertEquals(FloatFormat.Width.BINARY32, format.width());
        Tie floats = tie(format, float.class);
        Tie doubles = tie(format, double.class);
        assertEquals(Constraint.EXCLUSIVE_MAX, assertThrows(NumberConstraintException.class,
                () -> { float unused = (float) floats.read().invokeExact((CharSequence) "0.0999999999"); }).constraint());
        assertEquals(Constraint.EXCLUSIVE_MAX, assertThrows(NumberConstraintException.class,
                () -> { double unused = (double) doubles.read().invokeExact((CharSequence) "0.0999999999"); })
                .constraint());
        java.util.Random random = new java.util.Random(43);
        for (int i = 0; i < 2_000; i++) {
            String text = "0.0" + random.nextInt(900_000_000);
            float f = (float) floats.read().invokeExact((CharSequence) text);
            double d = (double) doubles.read().invokeExact((CharSequence) text);
            assertEquals(Double.doubleToRawLongBits(f), Double.doubleToRawLongBits(d), "one value, two types: " + text);
        }
        StringBuilder sink = new StringBuilder();
        doubles.write().invokeExact(sink, (double) Math.nextDown(0.1f));
        assertEquals("0.099999994", sink.toString());
        assertEquals(NumberTextException.Reason.WIDTH, assertThrows(NumberTextException.class,
                () -> { doubles.write().invokeExact(new StringBuilder(), 0.05); }).reason());
        assertThrows(NoSuchMethodException.class, () -> tie(configure(FloatFacets.of(Format.BINARY64)), float.class),
                "a binary64 is not bound to a float");
        FloatFacets max = new FloatFacets(Format.BINARY32, Optional.empty(), Optional.empty(),
                Optional.of(new BigDecimal("0.1")), Optional.empty(), false, false, true, true);
        assertEquals(0.1f, (float) tie(configure(max), float.class).read().invokeExact((CharSequence) "0.1"));
    }

    /**
     * The check of a host value of {@code type} on {@code format}, found by its signature alone, as the read and the
     * write are: whether a write would write it, so that a value is validated with no text made.
     */
    static MethodHandle check(Object format, Class<?> type) throws ReflectiveOperationException {
        return bySignature(format, methodType(boolean.class, type));
    }

    /**
     * The tie finds each read, write and check by its signature alone, and every host type of every format has exactly
     * one method of each shape: a read {@code (CharSequence)T} and {@code (CharSequence, int, int)T}, a write
     * {@code (StringBuilder, T)void} and a check {@code (T)boolean}, so that no name is made from the type's. A
     * {@code String} is checked by its text, {@code (CharSequence)boolean}, which two methods answer alike,
     * {@code isValid} and {@code isWritable}, and the tie refuses that shape as it refuses any shape of two. The
     * unsigned methods of an {@code int} and a {@code long} are apart, by the rule of names, and each of their shapes is
     * one among them.
     *
     * <p>It is not the only shape two methods share. The try reads share theirs: {@code (CharSequence)OptionalInt} is
     * {@code tryReadByte}, {@code tryReadShort} and {@code tryReadInt}; {@code (CharSequence)OptionalDouble} is
     * {@code tryReadFloat} and {@code tryReadDouble}; and the erased {@code (CharSequence)Optional} is
     * {@code tryReadString} beside the format's own {@code tryRead} of its type, in every format, whole and ranged.
     * That is a limit of binding by signature and no fault of the surface: a caller that binds by signature binds
     * over a wrapper of its own that exposes the methods it means, or binds a check and a try read by name. The test
     * holds each shape of more than one, so that a new one is seen.
     */
    @Test
    void everyHostTypeOfEveryFormatHasExactlyOneMethodOfEachShapeFoundBySignature() throws Exception {
        Object[][] formats = {
            {IntegerFormat.STANDARD, List.of(byte.class, short.class, int.class, long.class, BigInteger.class)},
            {DecimalFormat.STANDARD, List.of(BigDecimal.class)},
            {FloatFormat.STANDARD, List.of(double.class, BigDecimal.class)},
            {FloatFormat.builder().width(FloatFormat.Width.BINARY32).build(),
                List.of(float.class, double.class, BigDecimal.class)},
            {RationalFormat.STANDARD, List.of(Rational.class)},
            {ComplexFormat.STANDARD, List.of(Complex.class)}};
        int found = 0;
        for (Object[] entry : formats) {
            Object format = entry[0];
            @SuppressWarnings("unchecked")
            List<Class<?>> types = (List<Class<?>>) entry[1];
            for (Class<?> type : types) {
                Tie tie = tie(format, type);
                assertEquals(methodType(type, CharSequence.class), tie.read().type());
                assertEquals(methodType(type, CharSequence.class, int.class, int.class), tie.slice().type());
                assertEquals(methodType(void.class, StringBuilder.class, type), tie.write().type());
                assertEquals(methodType(boolean.class, type), check(format, type).type());
                found += 4;
            }
            Tie text = tie(format, String.class);
            assertEquals(methodType(String.class, CharSequence.class), text.read().type());
            assertEquals(methodType(void.class, StringBuilder.class, String.class), text.write().type());
            NoSuchMethodException two = assertThrows(NoSuchMethodException.class,
                    () -> bySignature(format, methodType(boolean.class, CharSequence.class)));
            assertTrue(two.getMessage().contains("isValid") && two.getMessage().contains("isWritable"),
                    two::getMessage);
            for (MethodType shared : List.of(methodType(Optional.class, CharSequence.class),
                    methodType(Optional.class, CharSequence.class, int.class, int.class))) {
                NoSuchMethodException tries = assertThrows(NoSuchMethodException.class,
                        () -> bySignature(format, shared));
                assertTrue(tries.getMessage().contains("tryReadString"), tries::getMessage);
            }
            found += 3;
        }
        assertEquals(4 * 13 + 3 * 6, found);
        for (Class<?> type : List.of(int.class, long.class)) {
            Tie tie = unsignedTie(IntegerFormat.STANDARD, type);
            assertEquals(methodType(type, CharSequence.class), tie.read().type());
            assertEquals(methodType(boolean.class, type),
                    bySignature(IntegerFormat.STANDARD, methodType(boolean.class, type), true).type());
        }
        for (MethodType shared : List.of(methodType(OptionalInt.class, CharSequence.class),
                methodType(OptionalInt.class, CharSequence.class, int.class, int.class))) {
            assertThrows(NoSuchMethodException.class, () -> bySignature(IntegerFormat.STANDARD, shared));
        }
        FloatFormat binary32 = FloatFormat.builder().width(FloatFormat.Width.BINARY32).build();
        for (Object format : List.of(FloatFormat.STANDARD, binary32)) {
            for (MethodType shared : List.of(methodType(OptionalDouble.class, CharSequence.class),
                    methodType(OptionalDouble.class, CharSequence.class, int.class, int.class))) {
                NoSuchMethodException tries = assertThrows(NoSuchMethodException.class,
                        () -> bySignature(format, shared));
                assertTrue(tries.getMessage().contains("tryReadFloat") && tries.getMessage().contains("tryReadDouble"),
                        tries::getMessage);
            }
        }
    }

    @Test
    void aHostValueIsValidatedWithNoTextMade() throws Throwable {
        IntegerFacets percent = new IntegerFacets(Optional.of(INT32), Optional.of(BigInteger.ZERO), Optional.empty(),
                Optional.of(BigInteger.valueOf(100)), Optional.empty(), Optional.empty(), Optional.empty());
        MethodHandle ints = check(configure(percent), int.class);
        assertTrue((boolean) ints.invokeExact(42));
        assertFalse((boolean) ints.invokeExact(101), "above the maximum");
        FloatFacets strict = new FloatFacets(Format.BINARY32, Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), false, false, false, false);
        MethodHandle floats = check(configure(strict), float.class);
        MethodHandle doubles = check(configure(strict), double.class);
        assertFalse((boolean) floats.invokeExact(-0.0f), "a negative zero refused");
        assertFalse((boolean) doubles.invokeExact(0.1), "no float holds the double 0.1");
        assertFalse((boolean) doubles.invokeExact(Double.NaN));
        assertTrue((boolean) floats.invokeExact(0.1f));
        MethodHandle complexes = check(configure(new ComplexFacets(ComplexComponent.INTEGER)), Complex.class);
        assertTrue((boolean) complexes.invokeExact(new Complex(BigDecimal.ONE, BigDecimal.TEN)));
        assertFalse((boolean) complexes.invokeExact(new Complex(new BigDecimal("1.5"), BigDecimal.ONE)),
                "an integer part is read as one");
    }
}
