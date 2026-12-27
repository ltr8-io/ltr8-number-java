package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.number.NumberConstraintException.Constraint;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * The write rule, from the read's side: a value a format's own read answers is a value its write writes, and the
 * write's text reads back to it. Every text of the hub's suite, and texts generated here, is read by formats of many
 * options; each value read is checked by {@code isWritable} and written, and the text written is read back. The rule's
 * one exception is a bound on the text's length, which judges the text: a write chooses one spelling, which may be
 * shorter than {@code minLength} or longer than {@code maxLength}, or than the default 128, though the text read was
 * within them. Two more are found here and held to exactly their case ({@link Unmet}); any other is a fault.
 */
class WriteRuleHoldsTest {

    private static final String INPUT = "\"input\": \"";

    /** Every {@code input} of the suite's cases, unescaped, and texts generated beside them. */
    static List<String> texts() throws IOException {
        Set<String> texts = new LinkedHashSet<>();
        try (var files = Files.list(Path.of(".suite", "cases"))) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                String json = Files.readString(file);
                for (int at = json.indexOf(INPUT); at >= 0; at = json.indexOf(INPUT, at)) {
                    int end = at += INPUT.length();
                    while (json.charAt(end) != '"') {
                        end += json.charAt(end) == '\\' ? 2 : 1;
                    }
                    texts.add(unescape(json.substring(at, end)));
                    at = end;
                }
            }
        }
        SplittableRandom random = new SplittableRandom(10);
        for (int i = 0; i < 4_000; i++) {
            texts.add(Long.toString(random.nextLong() >> random.nextInt(64)));
            texts.add(Double.toString(Double.longBitsToDouble(random.nextLong())));
            texts.add(Float.toString(Float.intBitsToFloat(random.nextInt())));
            texts.add(BigDecimal.valueOf(random.nextLong() >> random.nextInt(64), random.nextInt(-30, 30)).toString());
            texts.add(BigDecimal.valueOf(random.nextLong() >> random.nextInt(64), random.nextInt(-30, 30))
                    .toPlainString());
            texts.add((random.nextLong() >> random.nextInt(64)) + "/" + (1 + (random.nextLong() >>> random.nextInt(1, 64))));
            texts.add(random.nextInt(-999, 999) + "." + random.nextInt(0, 99) + (random.nextBoolean() ? "+" : "-")
                    + random.nextInt(0, 999) + "e" + random.nextInt(-9, 9) + "i");
        }
        return new ArrayList<>(texts);
    }

    private static String unescape(String json) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c != '\\') {
                out.append(c);
                continue;
            }
            char e = json.charAt(++i);
            switch (e) {
                case 'u' -> {
                    out.append((char) Integer.parseInt(json.substring(i + 1, i + 5), 16));
                    i += 4;
                }
                case 'n' -> out.append('\n');
                case 't' -> out.append('\t');
                case 'r' -> out.append('\r');
                case 'b' -> out.append('\b');
                case 'f' -> out.append('\f');
                default -> out.append(e);
            }
        }
        return out.toString();
    }

    /** One read of a format, its write of the value read, and the read of the text written, compared. */
    private record Pair(String name, boolean digitBound, Function<String, Optional<?>> read,
            Function<Object, String> write, Function<Object, Boolean> isWritable, Function<String, Object> readBack,
            Function<Object, Object> same) {
    }

    private static String writing(java.util.function.BiConsumer<StringBuilder, Object> write, Object value) {
        StringBuilder sink = new StringBuilder();
        write.accept(sink, value);
        return sink.toString();
    }

    private static List<Pair> integers(String name, IntegerFormat f, boolean digitBound) {
        return List.of(
                new Pair(name + " BigInteger", digitBound, t -> f.tryReadBigInteger(t),
                        v -> writing((s, x) -> f.write(s, (BigInteger) x), v), v -> f.isWritable((BigInteger) v),
                        f::readBigInteger, v -> v),
                new Pair(name + " long", digitBound, t -> boxed(f.tryReadLong(t)),
                        v -> writing((s, x) -> f.write(s, (long) x), v), v -> f.isWritable((long) v), f::readLong,
                        v -> v),
                new Pair(name + " int", digitBound, t -> boxed(f.tryReadInt(t)),
                        v -> writing((s, x) -> f.write(s, (int) x), v), v -> f.isWritable((int) v), f::readInt, v -> v));
    }

    private static List<Pair> decimals(String name, DecimalFormat f, boolean digitBound) {
        return List.of(new Pair(name + " BigDecimal", digitBound, t -> f.tryReadBigDecimal(t),
                v -> writing((s, x) -> f.write(s, (BigDecimal) x), v), v -> f.isWritable((BigDecimal) v),
                f::readBigDecimal, v -> v));
    }

    private static List<Pair> floats(String name, FloatFormat f, boolean digitBound) {
        Function<Object, Object> bits = v -> Double.doubleToLongBits((double) v);
        return List.of(
                new Pair(name + " double", digitBound, t -> boxed(f.tryReadDouble(t)),
                        v -> writing((s, x) -> f.write(s, (double) x), v), v -> f.isWritable((double) v),
                        f::readDouble, bits),
                new Pair(name + " float", digitBound, t -> boxed(f.tryReadFloat(t)).map(d -> (float) (double) d),
                        v -> writing((s, x) -> f.write(s, (float) x), v), v -> f.isWritable((float) v), f::readFloat,
                        v -> Float.floatToIntBits((float) v)),
                new Pair(name + " BigDecimal", digitBound, t -> f.tryReadBigDecimal(t),
                        v -> writing((s, x) -> f.write(s, (BigDecimal) x), v), v -> f.isWritable((BigDecimal) v),
                        f::readBigDecimal, v -> v));
    }

    private static List<Pair> rationals(String name, RationalFormat f, boolean digitBound) {
        return List.of(new Pair(name + " Rational", digitBound, t -> f.tryReadRational(t),
                v -> writing((s, x) -> f.write(s, (Rational) x), v), v -> f.isWritable((Rational) v),
                f::readRational, v -> v));
    }

    private static List<Pair> complexes(String name, ComplexFormat f, boolean digitBound) {
        return List.of(new Pair(name + " Complex", digitBound, t -> f.tryReadComplex(t),
                v -> writing((s, x) -> f.write(s, (Complex) x), v), v -> f.isWritable((Complex) v),
                f::readComplex, v -> v));
    }

    private static Optional<Object> boxed(java.util.OptionalLong o) {
        return o.isPresent() ? Optional.of(o.getAsLong()) : Optional.empty();
    }

    private static Optional<Object> boxed(java.util.OptionalInt o) {
        return o.isPresent() ? Optional.of(o.getAsInt()) : Optional.empty();
    }

    private static Optional<Object> boxed(java.util.OptionalDouble o) {
        return o.isPresent() ? Optional.of(o.getAsDouble()) : Optional.empty();
    }

    static List<Pair> pairs() {
        List<Pair> pairs = new ArrayList<>();
        pairs.addAll(integers("integer standard", IntegerFormat.STANDARD, false));
        pairs.addAll(integers("integer lenient", IntegerFormat.builder().allowPlusSign(true).allowSeparators(true)
                .allowRadixPrefixes(true).allowLeadingZeros(true).allowIntegralDecimals(true).build(), false));
        pairs.addAll(integers("integer bounded", IntegerFormat.builder().allowPlusSign(true).min(-1_000).max(1_000)
                .multipleOf(3).build(), false));
        pairs.addAll(integers("integer digits", IntegerFormat.builder().allowLeadingZeros(true).allowRadixPrefixes(true)
                .allowIntegralDecimals(true).maxIntegerDigits(4).build(), true));
        pairs.addAll(integers("integer lengths", IntegerFormat.builder().allowPlusSign(true).allowLeadingZeros(true)
                .allowSeparators(true).minLength(3).maxLength(6).build(), false));
        pairs.addAll(decimals("decimal standard", DecimalFormat.STANDARD, false));
        pairs.addAll(decimals("decimal lenient", DecimalFormat.builder().allowPlusSign(true).allowLeadingPoint(true)
                .allowSeparators(true).allowLeadingZeros(true).build(), false));
        pairs.addAll(decimals("decimal plain", DecimalFormat.builder().refuseExponent(true).build(), false));
        pairs.addAll(decimals("decimal bounded", DecimalFormat.builder().min(new BigDecimal("-10"))
                .exclusiveMax(new BigDecimal("10")).multipleOf(new BigDecimal("0.25")).build(), false));
        pairs.addAll(decimals("decimal digits", DecimalFormat.builder().allowLeadingPoint(true).maxIntegerDigits(3)
                .maxDecimalIntegerDigits(2).maxFractionDigits(4).build(), true));
        pairs.addAll(decimals("decimal lengths", DecimalFormat.builder().allowLeadingZeros(true).minLength(3)
                .maxLength(6).build(), false));
        pairs.addAll(floats("float standard", FloatFormat.STANDARD, false));
        FloatFormat.Builder lenient = FloatFormat.builder().allowPlusSign(true).allowLeadingPoint(true)
                .allowSeparators(true).allowLeadingZeros(true).allowNan(true).allowInfinity(true).allowHexFloats(true);
        pairs.addAll(floats("float lenient", lenient.build(), false));
        pairs.addAll(floats("binary32 lenient", lenient.width(FloatFormat.Width.BINARY32).build(), false));
        pairs.addAll(floats("float plain", FloatFormat.builder().refuseExponent(true).build(), false));
        pairs.addAll(floats("float refusing", FloatFormat.builder().refuseOverflow(true).refuseSubnormal(true)
                .refuseNegativeZero(true).min(-1e6).exclusiveMax(1e6).build(), false));
        pairs.addAll(floats("float digits", FloatFormat.builder().allowLeadingPoint(true).maxIntegerDigits(6)
                .maxDecimalIntegerDigits(4).maxFractionDigits(6).build(), true));
        pairs.addAll(floats("float lengths", FloatFormat.builder().allowLeadingZeros(true).minLength(3).maxLength(8)
                .build(), false));
        pairs.addAll(rationals("rational standard", RationalFormat.STANDARD, false));
        pairs.addAll(rationals("rational lenient", RationalFormat.builder().allowPlusSign(true).allowSeparators(true)
                .allowLeadingZeros(true).build(), false));
        pairs.addAll(rationals("rational bounded", RationalFormat.builder().min(RationalComplexFormatTest.r(-1, 1))
                .max(RationalComplexFormatTest.r(1, 1)).build(), false));
        pairs.addAll(rationals("rational lengths", RationalFormat.builder().minLength(3).maxLength(6).build(), false));
        pairs.addAll(complexes("complex standard", ComplexFormat.STANDARD, false));
        pairs.addAll(complexes("complex lenient", ComplexFormat.builder().allowPlusSign(true).allowLeadingPoint(true)
                .allowSeparators(true).allowLeadingZeros(true).build(), false));
        pairs.addAll(complexes("complex integer", ComplexFormat.builder().component(ComplexFormat.Component.INTEGER)
                .build(), false));
        pairs.addAll(complexes("complex plain", ComplexFormat.builder().refuseExponent(true).build(), false));
        pairs.addAll(complexes("complex lengths", ComplexFormat.builder().minLength(5).maxLength(8).build(), false));
        return pairs;
    }

    /**
     * Where the write rule is not met, by kind. {@code LENGTH} is the rule's one exception. {@code DIGITS} and
     * {@code INFINITY} are this library's counter-examples, reported and not fixed here: a bound on the digits of a
     * run judges the spelling a write chooses as a length bound does, and a finite text past the width's range reads
     * as an infinity that a format allowing none refuses to write.
     */
    enum Unmet { LENGTH, DIGITS, INFINITY }

    @Test
    void aValueTheReadAnswersIsWrittenAndReadBackButWhereABoundOnTheSpellingJudgesIt() throws IOException {
        List<String> texts = texts();
        Map<String, Integer> faults = new TreeMap<>();
        Map<Unmet, Integer> unmet = new TreeMap<>();
        List<String> examples = new ArrayList<>();
        int read = 0;
        for (Pair pair : pairs()) {
            for (String text : texts) {
                Optional<?> value = pair.read().apply(text);
                if (value.isEmpty()) {
                    continue;
                }
                read++;
                Object v = value.get();
                boolean writable = pair.isWritable().apply(v);
                String written;
                try {
                    written = pair.write().apply(v);
                } catch (NumberParserException refused) {
                    Unmet kind = unmet(pair, v, refused);
                    if (writable) {
                        record(faults, examples, pair, text, "isWritable true but the write refused " + refused);
                    } else if (kind != null) {
                        unmet.merge(kind, 1, Integer::sum);
                    } else {
                        record(faults, examples, pair, text, "refused " + refused.getClass().getSimpleName() + " "
                                + refused.getMessage());
                    }
                    continue;
                }
                if (!writable) {
                    record(faults, examples, pair, text, "isWritable false but the write wrote " + written);
                }
                Object back = pair.readBack().apply(written);
                if (!pair.same().apply(back).equals(pair.same().apply(v))) {
                    record(faults, examples, pair, text, "wrote " + written + " which reads " + back + ", not " + v);
                }
            }
        }
        System.out.println("write rule: " + read + " values read and written, unmet by kind " + unmet);
        assertTrue(read > 50_000, "values read: " + read);
        assertEquals(Map.of(), faults, () -> String.join("\n", examples));
        assertEquals(Set.of(Unmet.values()), unmet.keySet(), "each kind is met by the suite's texts: " + unmet);
    }

    @Test
    void eachKindUnmetIsOfTheSpellingAWriteChoosesOrOfAnInfinityReadFromAFiniteText() {
        StringBuilder sink = new StringBuilder();
        IntegerFormat leastThree = IntegerFormat.builder().allowLeadingZeros(true).minLength(3).build();
        assertEquals(Constraint.MIN_LENGTH, assertThrows(NumberConstraintException.class,
                () -> leastThree.write(sink, leastThree.readInt("007"))).constraint(), "7 is shorter than 007");
        IntegerFormat hex = IntegerFormat.builder().allowRadixPrefixes(true).build();
        BigInteger wide = hex.readBigInteger("0x" + "f".repeat(120));
        assertEquals(Constraint.MAX_LENGTH, assertThrows(NumberConstraintException.class,
                () -> hex.write(sink, wide)).constraint(), "145 decimal digits past the default 128");
        FloatFormat sixDigits = FloatFormat.builder().maxIntegerDigits(6).build();
        assertEquals(1e19, sixDigits.readDouble("1e19"));
        assertEquals(NumberSyntaxException.Reason.CHARACTER, assertThrows(NumberSyntaxException.class,
                () -> sixDigits.write(sink, 1e19)).reason(), "written plain, 20 integer digits");
        assertEquals(Double.POSITIVE_INFINITY, FloatFormat.STANDARD.readDouble("1e999"));
        assertEquals(NumberSyntaxException.Reason.CHARACTER, assertThrows(NumberSyntaxException.class,
                () -> FloatFormat.STANDARD.write(sink, Double.POSITIVE_INFINITY)).reason(), "no infinity is allowed");
        assertEquals("", sink.toString());
        assertEquals("007", leastThree.readString("007"), "readString and write(String) go both ways");
        leastThree.write(sink, "007");
        assertEquals("007", sink.toString());
    }

    /** The kind of {@code refused}, a write of {@code value} the read answered, or null for a fault. */
    private static Unmet unmet(Pair pair, Object value, NumberParserException refused) {
        if (refused instanceof NumberConstraintException c
                && (c.constraint() == Constraint.MIN_LENGTH || c.constraint() == Constraint.MAX_LENGTH)) {
            return Unmet.LENGTH;
        }
        if (refused instanceof NumberSyntaxException s && s.reason() == NumberSyntaxException.Reason.CHARACTER) {
            if (value instanceof Double d && d.isInfinite() || value instanceof Float f && f.isInfinite()) {
                return Unmet.INFINITY;
            }
            if (pair.digitBound()) {
                return Unmet.DIGITS;
            }
        }
        return null;
    }

    private static void record(Map<String, Integer> faults, List<String> examples, Pair pair, String text,
            String what) {
        String key = pair.name() + ": " + what.replaceAll("[-0-9.e+]+", "#").replaceAll("#+", "#");
        if (faults.merge(key, 1, Integer::sum) == 1 && examples.size() < 60) {
            examples.add(pair.name() + " " + text + ": " + what);
        }
    }
}
