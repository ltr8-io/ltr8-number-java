package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.ReadRefusalHandedTheTextTest.Handed;
import io.ltr8.number.ReadRefusalHandedTheTextTest.Recording;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * Of every constraint, what the library's exception answers and what a format's refusal is handed agree: a
 * constraint's {@code bound()} is the figure of the option broken where that figure is a whole number, a length, a
 * writer's digits or a size's bits, and -1 where the option is a bound in the value's own type or a switch, whose hook
 * is handed the option itself or nothing. {@code count()} is a length's alone. No message holds a figure read from the
 * text: a count, or the value.
 */
class ConstraintFigureTest {

    /** A refused read: the constraint, the exception's bound, count and signedness, the hook's, and what no message says. */
    private record Probe(Constraint constraint, long bound, long count, boolean signed, Handed hook,
            Executable throwing, Function<Recording, Handed> recorded, List<String> unsaid) {
    }

    private static Handed hook(String kind, Constraint constraint, Object... figures) {
        return new Handed(kind, constraint, List.of(figures));
    }

    private static Probe read(Constraint constraint, long bound, long count, Handed hook,
            Function<Recording, Object> format, String text, Function<Object, Consumer<CharSequence>> read,
            String... unsaid) {
        return new Probe(constraint, bound, count, false, hook,
                () -> read.apply(format.apply(null)).accept(text),
                refusal -> {
                    Object built = format.apply(refusal);
                    return ReadRefusalHandedTheTextTest.whole(refusal, built, text, read.apply(built));
                }, List.of(unsaid));
    }

    private static IntegerFormat integers(IntegerFormat.Builder builder, Recording refusal) {
        return (refusal == null ? builder : builder.readRefusal(refusal)).build();
    }

    private static Function<Object, Consumer<CharSequence>> longs() {
        return format -> ((IntegerFormat) format)::readLong;
    }

    private static List<Probe> probes() {
        BigInteger hundred = BigInteger.valueOf(100);
        String long333 = "7".repeat(333);
        return List.of(
                read(Constraint.MIN_LENGTH, 20, 13, hook("length", Constraint.MIN_LENGTH, 13L, 20L),
                        r -> integers(IntegerFormat.builder().minLength(20), r), "4444444444444", longs(), "13"),
                read(Constraint.MAX_LENGTH, 200, 333, hook("length", Constraint.MAX_LENGTH, 333L, 200L),
                        r -> integers(IntegerFormat.builder().maxLength(200), r), long333, longs(), "333"),
                // An integer written out past maxLength, whose text is within it, has no count.
                read(Constraint.MAX_LENGTH, 128, -1, hook("length", Constraint.MAX_LENGTH, -1L, 128L),
                        r -> integers(IntegerFormat.builder().allowIntegralDecimals(true), r), "7e333",
                        format -> ((IntegerFormat) format)::readBigInteger, "333", "7e3"),
                read(Constraint.REFUSE_OVERFLOW, -1, -1, hook("constraint", Constraint.REFUSE_OVERFLOW),
                        r -> r == null ? FloatFormat.STANDARD : FloatFormat.builder().readRefusal(r).build(), "9e999",
                        format -> ((FloatFormat) format)::readDouble, "999"),
                read(Constraint.MIN, -1, -1, hook("bound", Constraint.MIN, hundred),
                        r -> integers(IntegerFormat.builder().min(100), r), "77", longs(), "77"),
                read(Constraint.EXCLUSIVE_MIN, -1, -1, hook("bound", Constraint.EXCLUSIVE_MIN, hundred),
                        r -> integers(IntegerFormat.builder().exclusiveMin(100), r), "77", longs(), "77"),
                read(Constraint.MAX, -1, -1, hook("bound", Constraint.MAX, hundred),
                        r -> integers(IntegerFormat.builder().max(100), r), "777", longs(), "777"),
                read(Constraint.EXCLUSIVE_MAX, -1, -1, hook("bound", Constraint.EXCLUSIVE_MAX, hundred),
                        r -> integers(IntegerFormat.builder().exclusiveMax(100), r), "777", longs(), "777"),
                read(Constraint.MULTIPLE_OF, -1, -1, hook("bound", Constraint.MULTIPLE_OF, hundred),
                        r -> integers(IntegerFormat.builder().multipleOf(100), r), "777", longs(), "777"),
                read(Constraint.MAX, -1, -1, hook("bound", Constraint.MAX, new BigDecimal("1.5")),
                        r -> (r == null ? DecimalFormat.builder() : DecimalFormat.builder().readRefusal(r))
                                .max(new BigDecimal("1.5")).build(), "7.75",
                        format -> ((DecimalFormat) format)::readBigDecimal, "7.75"),
                read(Constraint.MAX, -1, -1, hook("bound", Constraint.MAX, 1.5),
                        r -> (r == null ? FloatFormat.builder() : FloatFormat.builder().readRefusal(r)).max(1.5)
                                .build(), "7.75", format -> ((FloatFormat) format)::readDouble, "7.75"),
                read(Constraint.MAX, -1, -1, hook("bound", Constraint.MAX, new Rational(BigInteger.ONE, BigInteger.TWO)),
                        r -> (r == null ? RationalFormat.builder() : RationalFormat.builder().readRefusal(r))
                                .max(new Rational(BigInteger.ONE, BigInteger.TWO)).build(), "7/3",
                        format -> ((RationalFormat) format)::readRational, "7/3"),
                read(Constraint.REFUSE_SUBNORMAL, -1, -1, hook("constraint", Constraint.REFUSE_SUBNORMAL),
                        r -> (r == null ? FloatFormat.builder() : FloatFormat.builder().readRefusal(r))
                                .refuseSubnormal(true).build(), "7e-322",
                        format -> ((FloatFormat) format)::readDouble, "322"),
                read(Constraint.REFUSE_NEGATIVE_ZERO, -1, -1, hook("constraint", Constraint.REFUSE_NEGATIVE_ZERO),
                        r -> (r == null ? FloatFormat.builder() : FloatFormat.builder().readRefusal(r))
                                .refuseNegativeZero(true).build(), "-0.0",
                        format -> ((FloatFormat) format)::readDouble, "-0"),
                read(Constraint.SIZE, 8, -1, hook("size", Constraint.SIZE, IntegerSize.unsigned(8)),
                        r -> integers(IntegerFormat.builder().size(IntegerSize.unsigned(8)), r), "7777", longs(),
                        "7777"),
                new Probe(Constraint.SIZE, 16, -1, true, hook("size", Constraint.SIZE, IntegerSize.signed(16)),
                        () -> IntegerFormat.builder().size(IntegerSize.signed(16)).build().readLong("-77777"),
                        refusal -> {
                            IntegerFormat format = integers(IntegerFormat.builder().size(IntegerSize.signed(16)),
                                    refusal);
                            return ReadRefusalHandedTheTextTest.whole(refusal, format, "-77777", format::readLong);
                        }, List.of("77777")));
    }

    @Test
    void eachConstraintsBoundIsTheOptionsWholeFigureAndItsHookIsHandedTheSame() {
        Set<Constraint> seen = EnumSet.noneOf(Constraint.class);
        for (Probe probe : probes()) {
            String name = probe.constraint().name();
            NumberConstraintException thrown = assertThrows(NumberConstraintException.class, probe.throwing(), name);
            assertEquals(probe.constraint(), thrown.constraint(), name);
            assertEquals(probe.bound(), thrown.bound(), name);
            assertEquals(probe.count(), thrown.count(), name);
            assertEquals(probe.signed(), thrown.signed(), name);
            Handed handed = probe.recorded().apply(new Recording());
            assertEquals(probe.hook(), handed, name);
            // The figure the hook is handed that is a whole number is the one bound() answers.
            List<Object> figures = handed.figures();
            switch (handed.kind()) {
                case "length" -> assertEquals(List.of(thrown.count(), thrown.bound()), figures, name);
                case "size" -> assertEquals(((IntegerSize) figures.get(0)).bits(), thrown.bound(), name);
                default -> assertEquals(-1, thrown.bound(), name);
            }
            for (String unsaid : probe.unsaid()) {
                assertFalse(thrown.getMessage().contains(unsaid), () -> name + ": " + thrown.getMessage());
            }
            assertNull(thrown.getCause(), name);
            seen.add(probe.constraint());
        }
        // A writer's MAX_INTEGER_DIGITS has no hook: aWritersDigitsAreItsBound has it.
        assertEquals(EnumSet.complementOf(EnumSet.of(Constraint.MAX_INTEGER_DIGITS)), seen);
    }

    @Test
    void aWritersDigitsAreItsBound() {
        DecimalWriter writer = DecimalWriter.builder().maxIntegerDigits(12).build();
        NumberConstraintException thrown = assertThrows(NumberConstraintException.class,
                () -> writer.write(new BigDecimal("77777777777777.5")));
        assertEquals(Constraint.MAX_INTEGER_DIGITS, thrown.constraint());
        assertEquals(12, thrown.bound());
        assertEquals(-1, thrown.count());
        assertFalse(thrown.getMessage().contains("14"), thrown.getMessage());
    }

    @Test
    void aWritesLengthIsHandedTheCountAndTheBoundTheExceptionAnswers() {
        WriteRefusalHandedTheTextTest.Recording refusal = new WriteRefusalHandedTheTextTest.Recording();
        IntegerFormat narrow = IntegerFormat.builder().maxLength(4).writeRefusal(refusal).build();
        StringBuilder sink = new StringBuilder();
        WriteRefusalHandedTheTextTest.Handed handed = WriteRefusalHandedTheTextTest.handed(refusal, narrow, sink,
                () -> narrow.write(sink, 7777777));
        NumberConstraintException thrown = assertThrows(NumberConstraintException.class,
                () -> IntegerFormat.builder().maxLength(4).build().write(sink, 7777777));
        assertEquals(List.of(thrown.count(), thrown.bound()), handed.figures());
        assertEquals(List.of(7L, 4L), handed.figures());
        assertFalse(thrown.getMessage().contains("7"), thrown.getMessage());
    }
}
