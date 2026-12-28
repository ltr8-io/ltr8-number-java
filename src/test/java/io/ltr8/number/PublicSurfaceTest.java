package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * The library's public surface: the parser and its refusal are the formats' own, and not public; the grammar, the
 * writer and the refusals' kinds each have what they state.
 */
class PublicSurfaceTest {

    private static Set<String> publicMethods(Class<?> type) {
        return Arrays.stream(type.getDeclaredMethods()).filter(m -> Modifier.isPublic(m.getModifiers()))
                .map(PublicSurfaceTest::signature).collect(Collectors.toSet());
    }

    private static String signature(Method method) {
        return method.getName() + Arrays.stream(method.getParameterTypes()).map(Class::getSimpleName)
                .collect(Collectors.joining(", ", "(", ")"));
    }

    /** The library's public types: the formats, the grammar, the forms, the values and the refusals. */
    private static final List<Class<?>> PUBLIC = List.of(IntegerFormat.class, DecimalFormat.class, FloatFormat.class,
            RationalFormat.class, ComplexFormat.class, RationalValue.class, ComplexValue.class, Rational.class,
            Complex.class, NumberGrammar.class, NumberForms.class, NumberForm.class, RationalForm.class,
            ComplexForm.class, DecimalWriter.class, DecimalRounding.class, NumberParserException.class,
            NumberSyntaxException.class, NumberConstraintException.class, NumberLimitException.class,
            NumberTextException.class, IntegerSize.class);

    /** {@code type} and each type nested in it, at any depth. */
    private static List<Class<?>> nested(Class<?> type) {
        List<Class<?>> all = new java.util.ArrayList<>(List.of(type));
        for (Class<?> inner : type.getDeclaredClasses()) {
            all.addAll(nested(inner));
        }
        return all;
    }

    /**
     * The parser that reads a text straight to a host type, and its refusal, are the formats' own and no caller's: a
     * caller reads through a format. Neither is public, and no public method of the library names either.
     */
    @Test
    void theParserAndItsRefusalAreNotPublicAndNoPublicMethodNamesThem() {
        for (Class<?> hidden : List.of(NumberParser.class, NumberRefusal.class)) {
            assertFalse(Modifier.isPublic(hidden.getModifiers()), hidden::getName);
        }
        Set<Class<?>> named = Set.of(NumberParser.class, NumberParser.Builder.class, NumberRefusal.class,
                NumberRefusal.SyntaxFunction.class, NumberRefusal.ConstraintFunction.class,
                NumberRefusal.LimitFunction.class);
        int methods = 0;
        for (Class<?> type : PUBLIC) {
            assertTrue(Modifier.isPublic(type.getModifiers()), type::getName);
            for (Class<?> each : nested(type)) {
                for (Method method : each.getDeclaredMethods()) {
                    if (Modifier.isPublic(method.getModifiers()) || Modifier.isProtected(method.getModifiers())) {
                        methods++;
                        List<Class<?>> types = new java.util.ArrayList<>(List.of(method.getParameterTypes()));
                        types.add(method.getReturnType());
                        assertEquals(List.of(), types.stream().filter(named::contains).toList(), method::toString);
                    }
                }
            }
        }
        assertTrue(methods > 300, "methods " + methods);
        assertThrows(ClassNotFoundException.class, () -> Class.forName("io.ltr8.number.NumberReader"));
        assertThrows(ClassNotFoundException.class, () -> Class.forName("io.ltr8.number.NumberFormat"));
        assertThrows(ClassNotFoundException.class, () -> Class.forName("io.ltr8.number.ReadRefusal"));
        assertThrows(ClassNotFoundException.class, () -> Class.forName("io.ltr8.number.WriteRefusal"));
    }

    /** No read of the parser takes a refusal: they are bound on its builder. */
    @Test
    void noReadTakesARefusalAndNoReaderBindsOne() {
        for (Class<?> type : List.of(NumberParser.class, NumberGrammar.class, NumberForms.class)) {
            for (Method method : type.getDeclaredMethods()) {
                if (Modifier.isPublic(method.getModifiers())) {
                    assertEquals(List.of(), Arrays.stream(method.getParameterTypes())
                            .filter(NumberRefusal.class::equals).toList(), method::toString);
                }
            }
        }
    }

    @Test
    void theGrammarsBuilderTakesEachSwitchAndTheLengthsAndNothingElse() {
        assertEquals(Set.of("allowPlusSign(boolean)", "allowLeadingPoint(boolean)", "allowSeparators(boolean)",
                "allowRadixPrefixes(boolean)", "allowSpecialValues(boolean)", "allowLeadingZeros(boolean)",
                "refuseExponent(boolean)", "maxIntegerDigits(int)", "maxDecimalIntegerDigits(int)",
                "maxFractionDigits(int)", "minLength(int)", "maxLength(int)", "build()"),
                publicMethods(NumberGrammar.Builder.class));
    }

    @Test
    void theWriterTakesItsFourOptionsAndWritesABigDecimal() {
        assertEquals(Set.of("builder()", "write(BigDecimal)"), publicMethods(DecimalWriter.class));
        assertEquals(Set.of("maxFractionDigits(int)", "minFractionDigits(int)", "rounding(DecimalRounding)",
                "maxIntegerDigits(int)", "build()"), publicMethods(DecimalWriter.Builder.class));
        assertEquals(String.class, assertDoesNotThrow(() -> DecimalWriter.class.getMethod("write", BigDecimal.class))
                .getReturnType());
        assertEquals(List.of("HALF_EVEN", "HALF_AWAY_FROM_ZERO"),
                Arrays.stream(DecimalRounding.values()).map(Enum::name).toList());
        assertEquals(List.of("MIN_LENGTH", "MAX_LENGTH", "REFUSE_OVERFLOW", "MIN", "EXCLUSIVE_MIN", "MAX",
                "EXCLUSIVE_MAX", "MULTIPLE_OF", "MAX_INTEGER_DIGITS", "REFUSE_SUBNORMAL", "REFUSE_NEGATIVE_ZERO", "SIZE"),
                Arrays.stream(NumberConstraintException.Constraint.values()).map(Enum::name).toList());
        assertEquals(List.of("CHARACTER", "END", "DECIMAL", "SPECIAL_VALUE", "NAN", "INFINITY"),
                Arrays.stream(NumberSyntaxException.Reason.values()).map(Enum::name).toList());
    }

    @Test
    void theGrammarReadsEachFormAndHoldsNoAccessorOfItsSwitches() {
        Set<String> expected = new HashSet<>(Set.of("builder()"));
        for (String read : List.of("parse", "tryParse", "isValid", "parseRational", "tryParseRational", "isRational",
                "parseComplex", "tryParseComplex", "isComplex", "isHexFloat")) {
            expected.add(read + "(CharSequence)");
            expected.add(read + "(CharSequence, int, int)");
        }
        expected.add("scan(CharSequence, int, int)");
        assertEquals(expected, publicMethods(NumberGrammar.class));
    }

    /** A part a complex number's text does not write is absent from its form, the imaginary part as the real one. */
    @Test
    void eachPartOfAComplexFormIsOptional() {
        assertEquals(List.of("realSign Optional<NumberForm$Sign>", "realMagnitude Optional<String>",
                "imaginarySign Optional<NumberForm$Sign>", "imaginaryMagnitude Optional<String>"),
                Arrays.stream(ComplexForm.class.getRecordComponents()).map(c -> c.getName() + " "
                        + c.getGenericType().getTypeName().replace("java.util.", "").replace("java.lang.", "")
                                .replace("io.ltr8.number.", "")).toList());
    }

    /**
     * The size of an integer is a record of its bits and its signedness, made by its two factories, and no class of the
     * library's is serializable.
     */
    @Test
    void theSizeIsARecordOfItsBitsAndItsSignedness() {
        assertTrue(IntegerSize.class.isRecord());
        assertEquals(List.of("bits long", "signed boolean"), Arrays.stream(IntegerSize.class.getRecordComponents())
                .map(c -> c.getName() + " " + c.getType().getSimpleName()).toList());
        assertEquals(Set.of("bits()", "signed()", "signed(long)", "unsigned(long)", "equals(Object)", "hashCode()",
                "toString()"), publicMethods(IntegerSize.class));
        assertFalse(java.io.Serializable.class.isAssignableFrom(IntegerSize.class));
        assertEquals(new IntegerSize(8, true), IntegerSize.signed(8));
        assertEquals(new IntegerSize(64, false), IntegerSize.unsigned(64));
    }

    @Test
    void eachRefusalCarriesItsKindsDataAndTheLimitsItsFigure() {
        assertEquals(Set.of("reason()", "index()"), publicMethods(NumberSyntaxException.class));
        assertEquals(Set.of("constraint()", "bound()", "count()", "signed()"),
                publicMethods(NumberConstraintException.class));
        assertEquals(Set.of("limit()", "bound()", "index()"), publicMethods(NumberLimitException.class));
        assertEquals(Set.of(), publicMethods(NumberParserException.class));
        assertEquals(Set.of("reason()"), publicMethods(NumberTextException.class));
        assertEquals(IllegalArgumentException.class, NumberTextException.class.getSuperclass(),
                "a value the form cannot spell is no refusal of a text");
        assertEquals(List.of("WIDTH"), Arrays.stream(NumberTextException.Reason.values()).map(Enum::name).toList());
        assertEquals(List.of("EXPONENT", "RANGE", "WIDTH"),
                Arrays.stream(NumberLimitException.Limit.values()).map(Enum::name).toList());
    }
}
