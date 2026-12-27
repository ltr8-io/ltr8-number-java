package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * A parser is built with a refusal for each type its reads answer, and each read, whole or ranged, refuses through
 * the one of its own type and no other: the sequence, the range, and the reason and index or the constraint, as the
 * exception the default refusal throws carries them.
 */
class BoundRefusalTest {

    private static final NumberGrammar GRAMMAR = NumberGrammar.builder().allowSpecialValues(true).build();

    /** Every call to any of the five refusals, in order, as the refusal's name and what it was given. */
    private final List<String> calls = new ArrayList<>();

    private <T> NumberRefusal<T> recording(String name, T held) {
        return NumberRefusal.of((text, begin, end, reason, index) -> {
            calls.add(name + " " + identity(text) + " " + begin + " " + end + " " + reason + " " + index);
            return held;
        }, (text, begin, end, constraint, bound) -> {
            calls.add(name + " " + identity(text) + " " + begin + " " + end + " " + constraint + " " + bound);
            return held;
        }, (text, begin, end, limit, bound, index) -> {
            calls.add(name + " " + identity(text) + " " + begin + " " + end + " " + limit + " " + bound + " " + index);
            return held;
        });
    }

    private static final String BUFFER = "[12x]";
    private static final String WHOLE = "12x";
    private static final StringBuilder BUILT = new StringBuilder(BUFFER);

    private static String identity(CharSequence text) {
        return text == BUFFER ? "buffer" : text == WHOLE ? "whole" : text == BUILT ? "built" : "another";
    }

    private static final Long LONG = -7L;
    private static final Double DOUBLE = -7.25;
    private static final Float FLOAT = -7.25f;
    private static final BigInteger BIG_INTEGER = BigInteger.valueOf(-7);
    private static final BigDecimal BIG_DECIMAL = new BigDecimal("-7.25");

    private NumberParser.Builder recordingAll() {
        return NumberParser.builder(GRAMMAR).longRefusal(recording("long", LONG))
                .doubleRefusal(recording("double", DOUBLE)).floatRefusal(recording("float", FLOAT))
                .bigIntegerRefusal(recording("bigInteger", BIG_INTEGER))
                .bigDecimalRefusal(recording("bigDecimal", BIG_DECIMAL));
    }

    @Test
    void eachReadRefusesThroughTheRefusalOfItsOwnTypeWholeAndRanged() {
        NumberParser parser = recordingAll().build();
        assertEquals(LONG, parser.parseLong(WHOLE));
        assertEquals(LONG, parser.parseLong(BUFFER, 1, 4));
        assertEquals(LONG, parser.parseLong(BUILT, 1, 4));
        assertEquals(DOUBLE, parser.parseDouble(WHOLE));
        assertEquals(DOUBLE, parser.parseHexFloat(BUFFER, 1, 4));
        assertEquals(FLOAT, parser.parseBinary32(WHOLE));
        assertEquals(FLOAT, parser.parseHexFloat32(BUFFER, 1, 4));
        assertSame(BIG_INTEGER, parser.parseBigInteger(WHOLE));
        assertSame(BIG_DECIMAL, parser.parseBigDecimal(BUFFER, 1, 4));
        assertEquals(List.of(
                "long whole 0 3 CHARACTER 2",
                "long buffer 1 4 CHARACTER 3",
                "long built 1 4 CHARACTER 3",
                "double whole 0 3 CHARACTER 2",
                "double buffer 1 4 CHARACTER 1",
                "float whole 0 3 CHARACTER 2",
                "float buffer 1 4 CHARACTER 1",
                "bigInteger whole 0 3 CHARACTER 2",
                "bigDecimal buffer 1 4 CHARACTER 3"), calls);
    }

    @Test
    void aRefusalOfEachKindIsGivenWhatItsExceptionCarries() {
        NumberParser parser = recordingAll().max(BigDecimal.TEN).refuseOverflow(true).build();
        assertEquals(LONG, parser.parseLong(".nan"));
        assertEquals(LONG, parser.parseLong("1.5"));
        assertEquals(LONG, parser.parseLong("-10000000000000000000"));
        assertEquals(DOUBLE, parser.parseDouble("1e999"));
        assertEquals(FLOAT, parser.parseBinary32("11"));
        assertSame(BIG_INTEGER, parser.parseBigInteger("1" + "0".repeat(200)));
        assertSame(BIG_DECIMAL, parser.parseBigDecimal("1e7000"));
        assertEquals(List.of(
                "long another 0 4 SPECIAL_VALUE 0",
                "long another 0 3 DECIMAL 1",
                "long another 0 21 RANGE -9223372036854775808 0",
                "double another 0 5 REFUSE_OVERFLOW -1",
                "float another 0 2 MAX -1",
                "bigInteger another 0 201 MAX_LENGTH 128",
                "bigDecimal another 0 6 EXPONENT 6144 -1"), calls);
    }

    @Test
    void aReadThatIsNotRefusedCallsNoRefusal() {
        NumberParser parser = recordingAll().build();
        assertEquals(12L, parser.parseLong("[12]", 1, 3));
        assertEquals(12.5, parser.parseDouble("12.5"));
        assertEquals(12.5f, parser.parseBinary32("12.5"));
        assertEquals(1.5, parser.parseHexFloat("0x1.8p0"));
        assertEquals(1.5f, parser.parseHexFloat32("0x1.8p0"));
        assertEquals(BigInteger.valueOf(12), parser.parseBigInteger("12"));
        assertEquals(new BigDecimal("12.5"), parser.parseBigDecimal("12.5"));
        assertEquals(List.of(), calls);
    }

    @Test
    void aRefusalNotGivenThrows() {
        NumberParser parser = NumberParser.builder(GRAMMAR).longRefusal(recording("long", LONG)).build();
        assertEquals(LONG, parser.parseLong(WHOLE));
        NumberSyntaxException e = assertThrows(NumberSyntaxException.class, () -> parser.parseDouble(BUFFER, 1, 4));
        assertEquals(Reason.CHARACTER, e.reason());
        assertEquals(3, e.index());
        assertThrows(NumberSyntaxException.class, () -> parser.parseBinary32(WHOLE));
        assertThrows(NumberSyntaxException.class, () -> parser.parseBigInteger(WHOLE));
        assertThrows(NumberSyntaxException.class, () -> parser.parseBigDecimal(WHOLE));
        assertEquals(List.of("long whole 0 3 CHARACTER 2"), calls);
    }

    /** The read unboxes what its refusal answers, so a null in place of a {@code long} is the caller's error. */
    @Test
    void aPrimitiveReadUnboxesWhatItsRefusalAnswers() {
        NumberParser parser = NumberParser.builder(GRAMMAR).longRefusal(recording("long", null))
                .doubleRefusal(recording("double", null)).floatRefusal(recording("float", null))
                .bigIntegerRefusal(recording("bigInteger", null)).build();
        assertThrows(NullPointerException.class, () -> parser.parseLong(WHOLE));
        assertThrows(NullPointerException.class, () -> parser.parseDouble(WHOLE));
        assertThrows(NullPointerException.class, () -> parser.parseHexFloat32(WHOLE));
        assertNull(parser.parseBigInteger(WHOLE));
    }

    @Test
    void eachRefusalIsRequired() {
        NumberParser.Builder builder = NumberParser.builder(GRAMMAR);
        List<Function<NumberParser.Builder, NumberParser.Builder>> nulls = List.of(
                b -> b.longRefusal(null), b -> b.doubleRefusal(null), b -> b.floatRefusal(null),
                b -> b.bigIntegerRefusal(null), b -> b.bigDecimalRefusal(null));
        for (Function<NumberParser.Builder, NumberParser.Builder> each : nulls) {
            assertEquals("refusal", assertThrows(NullPointerException.class, () -> each.apply(builder)).getMessage());
        }
        assertThrows(NumberSyntaxException.class, () -> builder.build().parseLong(WHOLE));
    }

    /** As every option: a refusal given twice is the second, and a parser built keeps what it was built with. */
    @Test
    void aRefusalGivenTwiceIsTheSecondAndABuiltParserKeepsItsOwn() {
        NumberParser.Builder builder = NumberParser.builder(GRAMMAR).longRefusal(recording("first", LONG));
        NumberParser first = builder.build();
        NumberParser second = builder.longRefusal(recording("second", LONG)).build();
        first.parseLong(WHOLE);
        second.parseLong(WHOLE);
        assertEquals(List.of("first whole 0 3 CHARACTER 2", "second whole 0 3 CHARACTER 2"), calls);
    }

    /** The README's {@code Why}: it keeps why a read was refused until it is cleared, and answers a held value. */
    private static final class Why<T> implements NumberRefusal<T> {
        private final T held;
        Reason reason;
        int index = -1;
        Constraint constraint;
        Limit limit;

        Why(T held) {
            this.held = held;
        }

        void clear() {
            reason = null;
            index = -1;
            constraint = null;
            limit = null;
        }

        boolean refused() {
            return reason != null || constraint != null || limit != null;
        }

        @Override
        public T syntax(CharSequence text, int begin, int end, Reason reason, int index) {
            this.reason = reason;
            this.index = index;
            return held;
        }

        @Override
        public T constraint(CharSequence text, int begin, int end, Constraint constraint, int bound) {
            this.constraint = constraint;
            return held;
        }

        @Override
        public T size(CharSequence text, int begin, int end, IntegerSize size) {
            return constraint(text, begin, end, Constraint.SIZE, (int) size.bits());
        }

        @Override
        public T limit(CharSequence text, int begin, int end, Limit limit, long bound, int index) {
            this.limit = limit;
            this.index = index;
            return held;
        }
    }

    /** What the README's validating read answers: the value, or why it was refused, as {@code Why} kept it. */
    private static String validate(NumberParser validating, Why<Long> why, String text) {
        why.clear();
        long value = validating.parseLong(text);
        String kept = why.reason + " " + why.index + " " + why.constraint + " " + why.limit;
        return why.refused() ? "refused " + kept : "read " + value + " " + kept;
    }

    /**
     * The README's validating parser, reused across reads: what its refusal keeps is cleared before each, so a valid
     * read after a refused one is valid, and each verdict is its own read's.
     */
    @Test
    void aValidatingParserKeepsWhyEachReadWasRefusedAndNoEarlierReads() {
        Why<Long> why = new Why<>(0L);
        NumberParser validating = NumberParser.builder(NumberGrammar.JSON).min(BigDecimal.ZERO).longRefusal(why)
                .build();
        assertEquals("read 12 null -1 null null", validate(validating, why, "12"));
        assertEquals("refused DECIMAL 1 null null", validate(validating, why, "1.5"));
        assertEquals("read 12 null -1 null null", validate(validating, why, "12"));
        assertEquals("refused null -1 MIN null", validate(validating, why, "-1"));
        assertEquals("refused null 0 null RANGE", validate(validating, why, "9223372036854775808"));
        assertEquals("refused CHARACTER 2 null null", validate(validating, why, "12x"));
        assertEquals("read 0 null -1 null null", validate(validating, why, "0"));
    }
}
