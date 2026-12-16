package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * A caller catches one type, {@link NumberParserException}, and switches over its three kinds with no
 * {@code default}: this class compiles only while the base permits exactly those, and a kind added is a change it sees.
 */
class NumberParserExceptionTest {

    private static final NumberParser PARSER = NumberParser.builder(NumberGrammar.JSON).max(BigDecimal.TEN).build();

    /** The README's catch: what the receiver of each kind must do. */
    private static String remedy(NumberParserException e) {
        return switch (e) {
            case NumberSyntaxException syntax -> "change the text: " + syntax.reason() + " at " + syntax.index();
            case NumberConstraintException constraint -> "move the option: " + constraint.constraint() + " "
                    + constraint.bound();
            case NumberLimitException limit -> "store it another way: " + limit.limit() + " past " + limit.bound();
        };
    }

    private static String caught(Runnable read) {
        return remedy(assertThrows(NumberParserException.class, read::run));
    }

    @Test
    void eachKindIsCaughtAsTheBaseAndToldApartWithNoDefault() {
        assertEquals("change the text: CHARACTER at 1", caught(() -> PARSER.parseLong("1x")));
        assertEquals("move the option: MAX -1", caught(() -> PARSER.parseLong("11")));
        assertEquals("move the option: MAX_LENGTH 128", caught(() -> PARSER.parseLong("1".repeat(129))));
        assertEquals("store it another way: RANGE past 9223372036854775807",
                caught(() -> PARSER.parseLong("9223372036854775808")));
        assertEquals("store it another way: EXPONENT past -6176", caught(() -> PARSER.parseBigDecimal("1e-6177")));
        assertEquals("move the option: MIN_LENGTH 2",
                caught(() -> NumberGrammar.builder().minLength(2).build().parse("1")));
    }

    @Test
    void theBaseIsSealedOverTheThreeKindsAndAddsNothingOfItsOwn() {
        Class<NumberParserException> base = NumberParserException.class;
        assertTrue(base.isSealed());
        assertTrue(Modifier.isAbstract(base.getModifiers()));
        assertEquals(IllegalArgumentException.class, base.getSuperclass());
        assertEquals(Set.of(NumberSyntaxException.class, NumberConstraintException.class, NumberLimitException.class),
                Set.of(base.getPermittedSubclasses()));
        assertEquals(List.of(), Arrays.stream(base.getDeclaredMethods())
                .filter(m -> !Modifier.isPrivate(m.getModifiers())).toList());
        for (Class<?> kind : base.getPermittedSubclasses()) {
            assertTrue(Modifier.isFinal(kind.getModifiers()), kind::toString);
            assertEquals(base, kind.getSuperclass(), kind::toString);
        }
        for (Class<?> each : List.of(base, NumberSyntaxException.class, NumberConstraintException.class,
                NumberLimitException.class)) {
            for (Constructor<?> constructor : each.getDeclaredConstructors()) {
                int modifiers = constructor.getModifiers();
                assertTrue(!Modifier.isPublic(modifiers) && !Modifier.isProtected(modifiers),
                        constructor::toString);
            }
        }
    }
}
