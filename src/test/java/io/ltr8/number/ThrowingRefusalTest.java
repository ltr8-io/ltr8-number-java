package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.number.NumberConstraintException.Constraint;
import org.junit.jupiter.api.Test;

/**
 * The throwing refusal's count of a length, called directly, since no read of the library hands it a
 * {@code MAX_LENGTH} of a text within the bound yet: such a refusal is of an integer written out, and holds no count.
 */
class ThrowingRefusalTest {

    private static NumberConstraintException refused(String text, int begin, int end, Constraint constraint,
                                                     int bound) {
        return assertThrows(NumberConstraintException.class,
                () -> ThrowingRefusal.INSTANCE.constraint(text, begin, end, constraint, bound));
    }

    @Test
    void aMaxLengthOfATextWithinTheBoundHoldsNoCount() {
        NumberConstraintException within = refused("x12345", 1, 6, Constraint.MAX_LENGTH, 5);
        assertEquals(-1, within.count());
        assertEquals(5, within.bound());
        assertEquals(-1, refused("123", 0, 3, Constraint.MAX_LENGTH, 4).count());
    }

    @Test
    void aLengthPastTheBoundOrAMinLengthHoldsTheCount() {
        assertEquals(6, refused("1234567", 1, 7, Constraint.MAX_LENGTH, 5).count());
        assertEquals(2, refused("12", 0, 2, Constraint.MIN_LENGTH, 3).count());
        assertEquals(2, refused("\uD83D\uDE00\uD83D\uDE00", 0, 4, Constraint.MAX_LENGTH, 1).count(),
                "in code points");
        assertEquals(2, refused("12", 0, 2, Constraint.MIN_LENGTH, 2).count(),
                "a MIN_LENGTH at its bound is counted all the same");
    }

    @Test
    void anyOtherConstraintHoldsNoCount() {
        assertEquals(-1, refused("12", 0, 2, Constraint.MAX, 1).count());
    }
}
