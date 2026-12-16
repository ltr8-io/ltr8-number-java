package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** A parser's refusals are bound on its builder: no read takes one, and no reader binds them. */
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
}
