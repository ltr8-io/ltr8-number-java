package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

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
 * A parser's refusals are bound on its builder: no read takes one, and no reader binds them. A refusal answers each
 * kind, syntax, constraint and limit, by a method of its own, with the figure where the kind has one.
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
        assertThrows(ClassNotFoundException.class, () -> Class.forName("io.ltr8.number.NumberReader"));
    }

    @Test
    void theParserIsNotGenericAndEachReadAnswersItsOwnType() {
        assertEquals(0, NumberParser.class.getTypeParameters().length);
        Set<String> reads = Arrays.stream(NumberParser.class.getDeclaredMethods())
                .filter(m -> Modifier.isPublic(m.getModifiers()) && m.getName().startsWith("parse"))
                .map(m -> m.getReturnType().getSimpleName() + " " + signature(m)).collect(Collectors.toSet());
        Set<String> expected = new HashSet<>();
        for (String[] each : new String[][] {{"long", "parseLong"}, {"double", "parseDouble"},
                {"float", "parseBinary32"}, {"double", "parseHexFloat"}, {"float", "parseHexFloat32"},
                {"BigInteger", "parseBigInteger"}, {"BigDecimal", "parseBigDecimal"}}) {
            expected.add(each[0] + " " + each[1] + "(CharSequence)");
            expected.add(each[0] + " " + each[1] + "(CharSequence, int, int)");
        }
        assertEquals(expected, reads);
    }

    @Test
    void theBuilderTakesARefusalForEachTypeAReadAnswers() {
        Set<String> refusals = Arrays.stream(NumberParser.Builder.class.getDeclaredMethods())
                .filter(m -> Modifier.isPublic(m.getModifiers())
                        && Arrays.asList(m.getParameterTypes()).contains(NumberRefusal.class))
                .map(m -> m.getName() + " " + m.getGenericParameterTypes()[0].getTypeName()
                        .replace("io.ltr8.number.", "").replace("java.lang.", "").replace("java.math.", ""))
                .collect(Collectors.toSet());
        assertEquals(Set.of("longRefusal NumberRefusal<Long>", "doubleRefusal NumberRefusal<Double>",
                "floatRefusal NumberRefusal<Float>", "bigIntegerRefusal NumberRefusal<BigInteger>",
                "bigDecimalRefusal NumberRefusal<BigDecimal>"), refusals);
        assertEquals(Set.of("allowIntegralDecimals(boolean)", "refuseOverflow(boolean)", "min(BigDecimal)",
                "exclusiveMin(BigDecimal)", "max(BigDecimal)", "exclusiveMax(BigDecimal)", "multipleOf(BigDecimal)",
                "longRefusal(NumberRefusal)", "doubleRefusal(NumberRefusal)", "floatRefusal(NumberRefusal)",
                "bigIntegerRefusal(NumberRefusal)", "bigDecimalRefusal(NumberRefusal)", "build()"),
                publicMethods(NumberParser.Builder.class));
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
                "EXCLUSIVE_MAX", "MULTIPLE_OF", "MAX_INTEGER_DIGITS", "REFUSE_SUBNORMAL", "REFUSE_NEGATIVE_ZERO"),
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

    @Test
    void theRefusalAnswersEachKindByAMethodOfItsOwn() {
        assertEquals(Set.of("syntax(CharSequence, int, int, Reason, int)",
                "constraint(CharSequence, int, int, Constraint, int)",
                "limit(CharSequence, int, int, Limit, long, int)",
                "of(SyntaxFunction, ConstraintFunction, LimitFunction)", "throwing()"),
                publicMethods(NumberRefusal.class));
        assertEquals(Set.of("syntax(CharSequence, int, int, Reason, int)"),
                publicMethods(NumberRefusal.SyntaxFunction.class));
        assertEquals(Set.of("constraint(CharSequence, int, int, Constraint, int)"),
                publicMethods(NumberRefusal.ConstraintFunction.class));
        assertEquals(Set.of("limit(CharSequence, int, int, Limit, long, int)"),
                publicMethods(NumberRefusal.LimitFunction.class));
    }

    @Test
    void eachRefusalCarriesItsKindsDataAndTheLimitsItsFigure() {
        assertEquals(Set.of("reason()", "index()"), publicMethods(NumberSyntaxException.class));
        assertEquals(Set.of("constraint()", "bound()"), publicMethods(NumberConstraintException.class));
        assertEquals(Set.of("limit()", "bound()", "index()"), publicMethods(NumberLimitException.class));
        assertEquals(Set.of(), publicMethods(NumberParserException.class));
        assertEquals(List.of("EXPONENT", "RANGE", "WIDTH"),
                Arrays.stream(NumberLimitException.Limit.values()).map(Enum::name).toList());
    }
}
