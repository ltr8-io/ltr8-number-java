package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import io.ltr8.number.HubAnswers.Answer;
import io.ltr8.number.HubAnswers.Answered;
import io.ltr8.number.HubAnswers.Answering;
import io.ltr8.number.HubAnswers.Judgement;
import io.ltr8.number.HubAnswers.Kind;
import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberSyntaxException.Reason;
import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Refusal;
import java.io.IOException;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;
import org.opentest4j.AssertionFailedError;

/**
 * The suite's reader, judged by wrong answers and wrong cases planted in it. The suite passing shows a right library
 * agrees with the reader; this shows the reader sees a wrong one, question by question, which no tally of the reader's
 * own can, since a comparison turned off still counts. Each test judges real cases of the suite at the pin: of each
 * format and shape, each spelling out of bounds and each value read again.
 *
 * <ul>
 *   <li>Each question asked of a case is given, alone, every kind of wrong answer in place of the library's: another
 *       verdict, kind, reason or constraint, index, count, bound, signedness, value read, text written or check, and a
 *       sink appended to. Each fails the case, naming that question.</li>
 *   <li>Each part of a case the reader builds an expected answer from is planted wrong: every question whose answer
 *       rests on it fails, so that no expected answer is built from the library or from nothing.</li>
 *   <li>A question a case's shape requires and the reader left unasked, one asked twice, a caller's refusal handed the
 *       wrong things, the library's refusal from a format given a caller's, a range read from 0 or to the end, a tally,
 *       a form outside the table and the README's own sections each fail, the last three through the entry point
 *       every test of the suite runs by.</li>
 * </ul>
 */
class HubRunnerTest {

    private static final Path CASES = HubSuite.casesDirectory();
    private static final Set<String> WRITING = HubVectorsTest.writing(HubVectorsTest.readme(CASES));

    static {
        HubVectorsTest.rules(CASES);
    }

    @AfterEach
    void plantNothing() {
        // A run of a planted suite sets its rules; every other test judges the suite at the pin.
        HubVectorsTest.rules(CASES);
        HubAnswers.PLANT.remove();
        Forms.RANGE_PLANT.remove();
        HubAnswers.tallies();
        HubAnswers.spellings();
        Forms.counted();
    }

    /** The suite's cases at the pin, every one, as the reader reads them. */
    private static List<Case> all() {
        return HubSuite.cases(CASES, HubVectorsTest.formats(CASES));
    }

    private static List<Case> samples;

    /**
     * Real cases of the suite to plant in: the first of each format and shape, with options and without; of each
     * format, the first refused for each reason and each constraint; every spelling out of bounds; the first read again
     * of each constraint; and the first of each format beyond ASCII.
     */
    static synchronized List<Case> samples() {
        if (samples == null) {
            Map<String, Case> chosen = new LinkedHashMap<>();
            for (Case c : all()) {
                // A case of an option its format lacks asks nothing, and has nothing to plant.
                if (c.octets() != null || required(c).isEmpty()) {
                    continue;
                }
                String shape = HubAnswers.shape(c);
                chosen.putIfAbsent(c.format() + ", " + shape + (c.options() == null ? "" : ", under options"), c);
                Refusal r = c.refused();
                if (r != null && !r.options()) {
                    chosen.putIfAbsent(c.format() + ", " + (r.reason() != null ? r.reason() : r.constraint()
                            + (r.count() == null ? "" : ", counted")) + (c.value() == null ? "" : ", of a value"), c);
                }
                boolean integer = IntegerWrites.HOSTS.containsKey(c.format());
                if (HubVectorsTest.heldWritten.contains(c.format()) && c.accepted() != null && c.written() != null
                        && spelling(c) != null) {
                    chosen.putIfAbsent("spelling " + c.id(), c);
                }
                if (WRITING.contains(c.format()) && c.input() != null
                        && (integer ? IntegerWrites.onTheValue(c) : ValueWrites.onTheValue(c))) {
                    chosen.putIfAbsent(c.format() + ", again of " + r.constraint(), c);
                }
                if (c.input() != null && !c.input().chars().allMatch(ch -> ch < 0x80)) {
                    chosen.putIfAbsent(c.format() + ", beyond ASCII, " + shape, c);
                }
            }
            samples = List.copyOf(chosen.values());
        }
        return samples;
    }

    private static Set<String> required(Case c) {
        return HubVectorsTest.required(c, WRITING);
    }

    private static List<String> judge(Case c) {
        return HubVectorsTest.judge(c, WRITING);
    }

    /** The names a case is asked, and the answer the library gave each. */
    private static Map<String, Answer> answers(Case c) {
        Map<String, Answer> answers = new LinkedHashMap<>();
        HubAnswers.PLANT.set((name, answer) -> {
            answers.put(name, answer);
            return answer;
        });
        List<String> differences = judge(c);
        HubAnswers.PLANT.remove();
        assertEquals(List.of(), differences, c.id());
        return answers;
    }

    private static List<String> judgedWith(Case c, BiFunction<String, Answer, Answer> plant) {
        HubAnswers.PLANT.set(plant);
        try {
            return judge(c);
        } finally {
            HubAnswers.PLANT.remove();
        }
    }

    /** Every kind of wrong answer to put in place of {@code a}, each named for what it changes. */
    static Map<String, Answer> wrong(Answer a) {
        Map<String, Answer> wrong = new LinkedHashMap<>();
        Answer syntax = Answer.refused(Kind.SYNTAX, "CHARACTER", 0, null, null, false);
        if (a.isValue()) {
            wrong.put(a.value() instanceof Boolean ? "the check" : a.value() instanceof String ? "the text"
                    : "the value read", Answer.value(another(a.value())));
            wrong.put("the verdict", syntax);
            wrong.put("nothing", Answer.nothing());
        } else if (a.isRefusal()) {
            Kind other = a.kind() == Kind.CONSTRAINT ? Kind.SYNTAX : Kind.CONSTRAINT;
            wrong.put("the kind", new Answer(null, false, other, a.name(), a.index(), a.count(), a.bound(),
                    a.signed(), null, null));
            wrong.put("the name", Answer.refused(a.kind(), a.name() + "_PLANTED", a.index(), a.count(), a.bound(),
                    a.signed()));
            wrong.put("the index", a.at(a.index() == null ? 0 : a.index() + 1));
            wrong.put("the count", a.counted(a.count() == null ? 1L : a.count() + 1));
            wrong.put("the bound", Answer.refused(a.kind(), a.name(), a.index(), a.count(),
                    a.bound() == null ? 1L : a.bound() + 1, a.signed()));
            wrong.put("the signedness", Answer.refused(a.kind(), a.name(), a.index(), a.count(), a.bound(),
                    !a.signed()));
            wrong.put("the verdict", Answer.value("1"));
            wrong.put("nothing", Answer.nothing());
        } else {
            wrong.put("the verdict", Answer.value("1"));
            wrong.put("a refusal", syntax);
        }
        wrong.put("a sink appended to", a.besides("a planted sink appended to"));
        return wrong;
    }

    /** Another value than {@code value}, of its kind where the reader builds an expected answer from it. */
    @SuppressWarnings("unchecked")
    static Object another(Object value) {
        return switch (value) {
            case Boolean b -> !b;
            case String s when s.matches("-?[0-9]+") -> new BigInteger(s).add(BigInteger.ONE).toString();
            case String s when s.matches("[0-9a-f]{8}|[0-9a-f]{16}") -> s.substring(0, s.length() - 1)
                    + (s.endsWith("0") ? "1" : "0");
            case String s -> s + "x";
            case BigInteger i -> i.add(BigInteger.ONE);
            case Map<?, ?> m -> {
                Map<String, Object> more = new TreeMap<>((Map<String, Object>) m);
                for (Map.Entry<String, Object> entry : more.entrySet()) {
                    if (entry.getValue() instanceof BigInteger || entry.getValue() instanceof String s
                            && s.matches("-?[0-9]+")) {
                        entry.setValue(another(entry.getValue()));
                        yield more;
                    }
                }
                more.put("planted", "x");
                yield more;
            }
            case List<?> l -> {
                List<Object> more = new ArrayList<>(l);
                more.add("planted");
                yield more;
            }
            default -> List.of("planted", value);
        };
    }

    /**
     * Whether {@code name} is a write of a value read again, which the required names cannot state, since the value
     * is the library's read of the case's text; the tally {@code again writes asked} holds how many over the suite.
     */
    private static boolean writtenAgain(String name) {
        return name.matches("(caller )?again( check)?: (Integer|Float|Decimal)Format\\.(write|isWritable).*");
    }

    /** Whether {@code differences} hold one of the question {@code name}, or its being left unasked. */
    private static boolean names(List<String> differences, String name) {
        return differences.stream().anyMatch(d -> d.startsWith(name + ": ")
                || d.equals("fault of the reader: it asked no " + name));
    }

    @TestFactory
    Stream<DynamicTest> everyQuestionOfACaseSeesEveryWrongAnswer() {
        return samples().stream().map(c -> dynamicTest(c.id(), () -> {
            Map<String, Answer> answers = answers(c);
            // A read again is the reader's means to a write, compared with nothing, and no answer to plant.
            Set<String> compared = new TreeSet<>(required(c));
            compared.removeIf(n -> n.matches("again: (Integer|Float|Decimal)Format\\.read.*"));
            assertEquals(Set.of(), new TreeSet<>(answers.keySet()).stream().filter(n -> !compared.contains(n)
                    && !writtenAgain(n)).collect(java.util.stream.Collectors.toSet()), c.id());
            assertTrue(answers.keySet().containsAll(compared), c.id());
            for (Map.Entry<String, Answer> asked : answers.entrySet()) {
                for (Map.Entry<String, Answer> planted : wrong(asked.getValue()).entrySet()) {
                    List<String> differences = judgedWith(c, (name, answer) -> name.equals(asked.getKey())
                            ? planted.getValue() : answer);
                    assertTrue(names(differences, asked.getKey()), c.id() + ": " + asked.getKey() + " given "
                            + planted.getKey() + " wrong, " + planted.getValue() + ", passed: " + differences);
                }
            }
        }));
    }

    // Wrong cases: each expected answer is built from the case

    private static Case with(Case c, Object accepted, Refusal refused, String written) {
        return new Case(c.id(), c.format(), c.options(), c.input(), c.octets(), c.value(), refused, accepted, written);
    }

    private static Refusal refusal(Refusal r, String reason, Integer index, String constraint, Long count) {
        return new Refusal(reason, index, constraint, r.options(), count);
    }

    private static final Predicate<String> READS = n -> n.matches("(caller )?read: .*");
    private static final Predicate<String> QUIET = n -> n.matches("(caller )?quiet: .*")
            && !n.contains("ReadString(");
    private static final Predicate<String> VALUE_WRITES = n -> n.matches("(caller )?(write|again|lifted write): .*");
    private static final Predicate<String> READ_BACK = n -> n.matches("(caller |lifted )?read back: .*");
    private static final Predicate<String> TEXT_WRITES = n -> n.matches("(caller )?text: .*");
    private static final Set<String> NARROWER = Set.of("readInt", "readShort", "readByte", "readUnsignedInt",
            "tryReadInt", "tryReadShort", "tryReadByte", "tryReadUnsignedInt");

    private static boolean narrower(String name) {
        return NARROWER.stream().anyMatch(n -> name.contains("IntegerFormat." + n + "("));
    }

    /**
     * Each part of each sample planted wrong, with the questions whose expected answer rests on it. A case of options
     * refused states nothing else, and its one question is planted wrong above.
     */
    static Map<String, Map.Entry<Case, Predicate<String>>> wrongCases(Case c) {
        Map<String, Map.Entry<Case, Predicate<String>>> wrong = new LinkedHashMap<>();
        Refusal r = c.refused();
        if (r != null && r.options()) {
            return wrong;
        }
        if (c.value() != null) {
            if (c.written() != null) {
                wrong.put("written", Map.entry(with(c, null, null, respelled(c.written())), VALUE_WRITES));
            } else if (r.reason() != null) {
                wrong.put("reason", Map.entry(with(c, null, refusal(r, r.reason() + "_PLANTED", null, null, null),
                        null), VALUE_WRITES));
            } else if (r.count() != null) {
                wrong.put("count", Map.entry(with(c, null, refusal(r, null, null, r.constraint(), r.count() + 1),
                        null), VALUE_WRITES));
            } else {
                wrong.put("constraint", Map.entry(with(c, null, refusal(r, null, null, r.constraint().equals("max")
                        ? "min" : "max", null), null), VALUE_WRITES));
            }
        } else if (r == null) {
            boolean special = c.format().contains("float") || c.format().startsWith("binary");
            wrong.put("accepted", Map.entry(with(c, another(c.accepted()), null, c.written()),
                    READS.or(QUIET).or(READ_BACK).and(n -> !n.contains(".readString(") && !(special
                            && n.contains("BigDecimal(")))));
            IntegerWrites.Spelling spelled = c.written() == null ? null : spelling(c);
            // A spelling out of bounds past the ceiling is refused whatever it spells, and asks nothing of it; and
            // a case not asked of the format, for an option it lacks, asks no write.
            boolean asked = required(c).stream().anyMatch(VALUE_WRITES);
            if (c.written() != null && asked && (spelled == null
                    || IntegerWrites.lifted(c, HubRunnerTest::spelling) != null)) {
                // Of the same length, so that a spelling out of bounds stays one, refused with the same count. A float's
                // text respelled in its last digit may read back to the same float, so its read back rests on accepted.
                wrong.put("written", Map.entry(with(c, c.accepted(), null, respelled(c.written())),
                        VALUE_WRITES.or(READ_BACK.and(n -> !n.contains("FloatFormat.")))
                                .and(n -> spelled == null || n.startsWith("lifted"))));
            }
        } else if (r.reason() != null) {
            wrong.put("reason", Map.entry(with(c, null, refusal(r, r.reason() + "_PLANTED", r.index(), null, null),
                    null), READS.or(TEXT_WRITES)));
            wrong.put("index", Map.entry(with(c, null, refusal(r, r.reason(), r.index() == null ? 0 : r.index() + 1,
                    null, null), null), READS.or(TEXT_WRITES).and(n -> !narrower(n))));
        } else {
            boolean onTheValue = IntegerWrites.ON_THE_VALUE.contains(r.constraint());
            Predicate<String> rests = READS.or(TEXT_WRITES);
            if (onTheValue) {
                rests = rests.and(n -> !narrower(n) || r.constraint().equals("size"));
            }
            // Another constraint of the same kind, so that the case keeps its shape and its questions.
            String other = onTheValue ? r.constraint().equals("max") ? "min" : "max"
                    : r.constraint().equals("exponent") ? "max_length" : r.constraint().equals("refuse_overflow")
                    ? "refuse_negative_zero" : "refuse_overflow";
            Long count = other.equals("max_length") ? Long.valueOf(1) : r.count();
            wrong.put("constraint", Map.entry(with(c, null, refusal(r, null, null, other, count), null), rests));
            if (r.count() != null) {
                wrong.put("count", Map.entry(with(c, null, refusal(r, null, null, r.constraint(), r.count() + 1),
                        null), READS.or(TEXT_WRITES)));
            }
        }
        return wrong;
    }

    /** The spelling out of bounds of an accepted case, of an integer's format or another's, or null. */
    private static IntegerWrites.Spelling spelling(Case c) {
        return IntegerWrites.HOSTS.containsKey(c.format()) ? IntegerWrites.spelling(c)
                : ValueWrites.spelling(c, HubVectorsTest.exactBounds);
    }

    /** {@code text} with its last character another, of the same length. */
    private static String respelled(String text) {
        return text.isEmpty() ? "x" : text.substring(0, text.length() - 1) + (text.endsWith("7") ? "8" : "7");
    }

    @TestFactory
    Stream<DynamicTest> everyExpectedAnswerRestsOnTheCase() {
        return samples().stream().map(c -> dynamicTest(c.id(), () -> {
            Map<String, Answer> answers = answers(c);
            Map<String, Map.Entry<Case, Predicate<String>>> wrong = wrongCases(c);
            assertEquals(HubAnswers.shape(c).equals("options"), wrong.isEmpty(), c.id());
            for (Map.Entry<String, Map.Entry<Case, Predicate<String>>> planted : wrong.entrySet()) {
                Case w = planted.getValue().getKey();
                // Held to the sample's own names, so that a question the plant leaves unasked fails by name.
                List<String> differences = HubVectorsTest.judgement(w, required(c), WRITING).getValue();
                assertFalse(differences.isEmpty(), c.id() + " with its " + planted.getKey() + " wrong passed");
                Set<String> rest = new TreeSet<>();
                for (String name : answers.keySet()) {
                    // A value read again whose canonical text breaks a length the case sets is refused for that.
                    Answer answer = answers.get(name);
                    boolean length = name.startsWith("again") || name.startsWith("caller again")
                            ? answer.isRefusal() && !answer.name().equalsIgnoreCase(c.refused().constraint()) : false;
                    // A narrower read of a value past its type is refused for the type's end, whatever the value.
                    boolean past = planted.getKey().equals("accepted") && narrower(name)
                            && (answer.isRefusal() || answer.absent());
                    if (planted.getValue().getValue().test(name) && !length && !past && !names(differences, name)) {
                        rest.add(name);
                    }
                }
                assertEquals(Set.of(), rest, c.id() + " with its " + planted.getKey() + " wrong: these passed");
            }
        }));
    }

    // The judgement, the wrapper and a caller's refusals

    @Test
    void aQuestionLeftUnaskedOrAskedTwiceIsAFaultOfTheReader() {
        Case c = samples().getFirst();
        List<String> required = List.copyOf(required(c));
        assertFalse(required.isEmpty());
        Set<String> all = Set.copyOf(required);
        assertEquals(List.of(), HubAnswers.judgement(c, all, j -> required.forEach(n -> j.ask(n, Answer.value("a"),
                () -> Answer.value("a")))).getValue());
        List<String> unasked = HubAnswers.judgement(c, all, j -> required.subList(1, required.size())
                .forEach(n -> j.ask(n, Answer.value("a"), () -> Answer.value("a")))).getValue();
        assertEquals(List.of("fault of the reader: it asked no " + required.getFirst()), unasked);
        List<String> twice = HubAnswers.judgement(c, Set.of("q"), j -> {
            j.ask("q", Answer.value("a"), () -> Answer.value("a"));
            j.ask("q", Answer.value("a"), () -> Answer.value("a"));
        }).getValue();
        assertEquals(List.of("fault of the reader: it asked q twice"), twice);
    }

    /** Every format and shape requires its questions: none requires none, and each names those of its kind. */
    @Test
    void everyShapeRequiresItsQuestions() {
        Map<String, Integer> least = new TreeMap<>();
        for (Case c : samples()) {
            Set<String> names = required(c);
            least.merge(c.format() + ", " + HubAnswers.shape(c), names.size(), Math::min);
            if (c.format().equals("int64") && c.accepted() != null && c.options() == null
                    && new BigInteger((String) c.accepted()).bitLength() < 8) {
                assertTrue(names.containsAll(List.of(
                        "read: IntegerFormat.readLong(CharSequence) of String",
                        "read: IntegerFormat.readByte(CharSequence, int, int) of a range of CharBuffer",
                        "caller quiet: IntegerFormat.tryReadShort(CharSequence) of CharBuffer",
                        "read: IntegerFormat.readInt(CharSequence) of String on STANDARD",
                        "write: IntegerFormat.write(StringBuilder, long)",
                        "caller write: IntegerFormat.write(StringBuilder, byte)",
                        "write check: IntegerFormat.isWritable(short) on STANDARD",
                        "options: IntegerFormat", "options: NumberParser",
                        "read: NumberParser.parseLong(CharSequence, int, int) of a range of String")), c.id());
            }
            if (c.format().equals("integer") && c.input() != null && !HubAnswers.shape(c).equals("options")) {
                assertTrue(names.containsAll(List.of(
                        "text: IntegerFormat.write(StringBuilder, String) of String",
                        "caller text: IntegerFormat.write(StringBuilder, String) of String",
                        "text check: IntegerFormat.isWritable(CharSequence) of CharBuffer")), c.id());
            }
            if (c.value() != null && WRITING.contains(c.format())) {
                assertTrue(names.stream().anyMatch(n -> n.startsWith("caller write: ")), c.id());
            }
        }
        least.forEach((shape, n) -> assertTrue(n >= 1, shape));
    }

    /**
     * A value read again whose canonical text breaks a length the case sets is refused for that length when it is
     * written again, with the count of that text, before the case's own constraint. {@code 007}, of 3 code points,
     * read under a {@code min_length} of 3 and refused for {@code max} 5, is 7 read again, written {@code 7}, of 1.
     */
    @Test
    void aValueReadAgainIsRefusedForALengthTheCaseSetsBeforeItsConstraint() {
        Map<String, Object> options = Map.of("min_length", BigInteger.valueOf(3), "max", "5",
                "allow_leading_zeros", true);
        Case c = new Case("planted.again.1", "int64", options, "007", null, null,
                new Refusal(null, null, "max", false), null, null);
        Map<String, Answer> answers = answers(c);
        assertEquals(Answer.refused(Kind.CONSTRAINT, "MIN_LENGTH", null, 1L, 3L, false),
                answers.get("again: IntegerFormat.write(StringBuilder, long)"));
        assertEquals(Answer.value(false), answers.get("again check: IntegerFormat.isWritable(byte)"));
        assertEquals(Answer.refused(Kind.CONSTRAINT, "MIN_LENGTH", null, 1L, 3L, false),
                answers.get("caller again: IntegerFormat.write(StringBuilder, int)"));
        Case within = new Case("planted.again.2", "int64", options, "700", null, null,
                new Refusal(null, null, "max", false), null, null);
        assertEquals(Answer.refused(Kind.CONSTRAINT, "MAX", null, null, null, false),
                answers(within).get("again: IntegerFormat.write(StringBuilder, short)"));
    }

    /**
     * The read again of a float and of a decimal is held to a length its canonical text breaks, as an integer's is:
     * {@code 007} under a {@code min_length} of 3, refused for {@code max} 5, is 7 read again, written {@code 7}, of 1.
     */
    @Test
    void aFloatOrADecimalReadAgainIsRefusedForALengthTheCaseSetsBeforeItsConstraint() {
        Map<String, Object> options = Map.of("min_length", BigInteger.valueOf(3), "max", "5",
                "allow_leading_zeros", true);
        Map<String, String> writes = Map.of("binary64", "FloatFormat.write(StringBuilder, double)", "binary32",
                "FloatFormat.write(StringBuilder, float)", "decimal", "DecimalFormat.write(StringBuilder, BigDecimal)");
        writes.forEach((format, write) -> {
            Case c = new Case("planted.again." + format, format, options, "007", null, null,
                    new Refusal(null, null, "max", false), null, null);
            assertEquals(Answer.refused(Kind.CONSTRAINT, "MIN_LENGTH", null, 1L, 3L, false),
                    answers(c).get("again: " + write), format);
            assertEquals(Answer.refused(Kind.CONSTRAINT, "MIN_LENGTH", null, 1L, 3L, false),
                    answers(c).get("caller again: " + write), format);
            Case within = new Case("planted.again.within." + format, format, options, "700", null, null,
                    new Refusal(null, null, "max", false), null, null);
            assertEquals(Answer.refused(Kind.CONSTRAINT, "MAX", null, null, null, false),
                    answers(within).get("again: " + write), format);
        });
    }

    /**
     * The run of digits a text breaks, as the README's The bounds on digits counts them: the integer digits of a text
     * with a point or an exponent under {@code max_decimal_integer_digits}, else under {@code max_integer_digits}, and
     * the digits after the point.
     */
    @Test
    void aRunOfDigitsIsJudgedByTheTextsPointAndExponent() {
        Case c = new Case("planted.run", "decimal", Map.of("max_integer_digits", BigInteger.valueOf(5),
                "max_decimal_integer_digits", BigInteger.ONE, "max_fraction_digits", BigInteger.ONE), null, null, null,
                null, null, null);
        assertEquals("max_decimal_integer_digits", ValueWrites.run(c, "12e3"));
        assertEquals("max_decimal_integer_digits", ValueWrites.run(c, "-12.5"));
        assertNull(ValueWrites.run(c, "12345"));
        assertEquals("max_integer_digits", ValueWrites.run(c, "123456"));
        assertEquals("max_fraction_digits", ValueWrites.run(c, "1.25"));
        assertNull(ValueWrites.run(c, "1.2e-7"));
    }

    /** A quiet read or a check that raises a refusal answers that refusal, and never nothing or false. */
    @Test
    void aQuietReadOrACheckThatRaisesARefusalIsNoQuietAnswer() {
        NumberSyntaxException refusal = assertThrows(NumberSyntaxException.class,
                () -> IntegerFormat.STANDARD.readLong("x"));
        Answer refused = Answer.refused(Kind.SYNTAX, "CHARACTER", 0, null, null, false);
        assertEquals(refused, HubAnswers.quiet(() -> {
            throw refusal;
        }, v -> v, "x", 0));
        assertEquals(refused.besides("a check raised"), HubAnswers.check(() -> {
            throw refusal;
        }));
    }

    /** A range planted reads from 0, or to the end, of the sequence, and nothing else of the call changes. */
    @Test
    void aRangePlantedReadsFromZeroOrToTheEnd() {
        String form = "IntegerFormat.readLong(CharSequence, int, int)";
        for (boolean fromZero : new boolean[] {true, false}) {
            Forms.RANGE_PLANT.set(new Forms.RangePlant("q", form + " of a range of String on STANDARD", fromZero));
            try {
                Judgement j = HubAnswers.judgement(samples().getFirst(), Set.of(), k -> k.ask("q", Answer.nothing(),
                        () -> HubAnswers.outcome(() -> Forms.call(IntegerFormat.STANDARD, form, "x23y", 1, 3), v -> v,
                                "x23y", 0))).getKey();
                assertEquals(Answer.refused(Kind.SYNTAX, "CHARACTER", fromZero ? 0 : 3, null, null, false),
                        j.answers.values().iterator().next(), fromZero ? "from 0" : "to the end");
            } finally {
                Forms.RANGE_PLANT.remove();
            }
        }
    }

    /** A question whose call raises anything else is answered so, and agrees with no value, nothing or refusal. */
    @Test
    void aCallThatRaisesIsAnAnswerOfItsOwn() {
        for (Answer expected : List.of(Answer.nothing(), Answer.value("1"),
                Answer.refused(Kind.SYNTAX, "CHARACTER", null, null, null, false))) {
            List<String> differences = HubAnswers.judgement(samples().getFirst(), Set.of("q"), j -> j.ask("q",
                    expected, () -> {
                        throw new IllegalStateException("planted");
                    })).getValue();
            assertTrue(names(differences, "q"), expected + ": " + differences);
        }
        Answer raised = HubAnswers.refusal(new IllegalStateException("planted"));
        assertNotNull(raised.raised());
        assertFalse(raised.absent() || raised.isValue() || raised.isRefusal(), String.valueOf(raised));
    }

    /** A refused write leaves the sink as it was; one that appends first, or changes the sink's own text, is seen. */
    @Test
    void aWriteThatAppendsBeforeItRefusesOrChangesTheSinkIsSeen() {
        NumberConstraintException length = new NumberConstraintException(Constraint.MAX_LENGTH, 3, 2);
        Answer refused = HubAnswers.write(s -> {
            s.append("12");
            throw length;
        }, null);
        assertEquals(Kind.CONSTRAINT, refused.kind());
        assertNotNull(refused.besides());
        assertEquals(Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", null, 3L, 2L, false), HubAnswers.write(s -> {
            throw length;
        }, null));
        assertNotNull(HubAnswers.write(s -> s.setLength(0), null).besides(), "the sink's own text cleared");
        assertNotNull(HubAnswers.write(s -> s.setCharAt(0, 'x'), null).besides(), "the sink's own text changed");
        assertEquals(Answer.value("12"), HubAnswers.write(s -> s.append("12"), null));
        // A write of a value names no index, and a write of a text its index into the text.
        NumberSyntaxException character = new NumberSyntaxException(Reason.CHARACTER, 1);
        assertNull(HubAnswers.write(s -> {
            throw character;
        }, null).index());
        assertEquals(1, HubAnswers.write(s -> {
            throw character;
        }, "1x").index());
    }

    @Test
    void anIndexInsideACharacterOrPastTheTextIsSeen() {
        String text = "\uD83D\uDE00a";
        Answer refused = Answer.refused(Kind.SYNTAX, "CHARACTER", 1, null, null, false);
        assertNotNull(HubAnswers.inCodePoints(refused, text, 0).besides(), "an index inside a pair");
        assertNotNull(HubAnswers.inCodePoints(refused.at(4), text, 0).besides(), "an index past the text");
        assertEquals(refused.at(1), HubAnswers.inCodePoints(refused.at(2), text, 0));
        assertEquals(refused.at(1), HubAnswers.inCodePoints(refused.at(5), text, 3));
    }

    /** Each refusal of the library is taken as what it carries: a count or a bound of -1 as none. */
    @Test
    void eachRefusalIsTakenAsWhatItCarries() {
        assertEquals(Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", null, null, 128L, false), HubAnswers.refusal(
                new NumberConstraintException(Constraint.MAX_LENGTH, -1, 128)));
        assertEquals(Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", null, 129L, 128L, false), HubAnswers.refusal(
                new NumberConstraintException(Constraint.MAX_LENGTH, 129, 128)));
        assertEquals(Answer.refused(Kind.LIMIT, "RANGE", 0, null, Long.MAX_VALUE, false), HubAnswers.refusal(
                new NumberLimitException(NumberLimitException.Limit.RANGE, Long.MAX_VALUE, 0)));
        assertEquals(Kind.UNWRITABLE, HubAnswers.refusal(new NumberTextException(
                NumberTextException.Reason.values()[0])).kind());
    }

    /**
     * A format given a caller's refusal throws the caller's, which {@code assertThrows} sees, and calls none from a
     * quiet read or a check; over the samples, every call of a caller's read or write of a refused case threw the
     * caller's, and every quiet read and check none.
     */
    @Test
    void aCallersRefusalIsTheOneTheFormThrows() {
        Answering answering = new Answering(k -> null);
        IntegerFormat caller = IntegerFormat.builder().maxLength(2).readRefusal(answering).writeRefusal(answering)
                .build();
        answering.format = caller;
        Answered read = assertThrows(Answered.class, () -> caller.readLong("x"));
        assertEquals(Answer.refused(Kind.SYNTAX, "CHARACTER", 0, null, null, false), read.answer);
        Answered written = assertThrows(Answered.class, () -> caller.write(new StringBuilder(), 123L));
        assertEquals(Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", null, 3L, 2L, false), written.answer);
        assertEquals(2, answering.called, "each refusal was the caller's, called once");
        int called = answering.called;
        assertTrue(caller.tryReadLong("x").isEmpty());
        assertTrue(caller.tryReadBigInteger("123").isEmpty());
        assertFalse(caller.isValid("x"));
        assertFalse(caller.isWritable(123L));
        assertEquals(called, answering.called, "a quiet read or a check called a caller's refusal");

        int callers = 0;
        for (Case c : samples()) {
            String shape = HubAnswers.shape(c);
            if (!shape.startsWith("refused") && !shape.equals("value refused")) {
                continue;
            }
            Judgement j = HubVectorsTest.judgement(c, required(c), WRITING).getKey();
            for (Map.Entry<String, Forms.Calls> asked : j.calls.entrySet()) {
                Forms.Calls calls = asked.getValue();
                boolean quiet = calls.site.endsWith("quiet") || calls.site.endsWith("check");
                for (Map.Entry<String, Class<?>> thrown : calls.thrown.entrySet()) {
                    if (quiet) {
                        assertNull(thrown.getValue(), c.id() + ": " + asked.getKey());
                    } else if (calls.site.startsWith("caller ") && j.answers.get(asked.getKey()).isRefusal()) {
                        assertEquals(Answered.class, thrown.getValue(), c.id() + ": " + asked.getKey());
                        callers++;
                    }
                }
            }
        }
        assertTrue(callers >= 500, "the caller's questions of refused cases: " + callers);
    }

    /** The library's own refusal at a caller's site is named besides, and at a site of the library's is not. */
    @Test
    void theLibrarysOwnRefusalFromAFormGivenACallersIsSeen() {
        Answer expected = Answer.refused(Kind.SYNTAX, "CHARACTER", 0, null, null, false);
        IntegerFormat own = IntegerFormat.builder().build();
        for (String site : List.of("read", "caller read")) {
            List<String> differences = HubAnswers.judgement(samples().getFirst(), Set.of(), j -> j.ask(site, expected,
                    () -> HubAnswers.outcome(() -> Forms.call(own, "IntegerFormat.readLong(CharSequence)", "x"),
                            v -> v, "x", 0))).getValue();
            assertEquals(site.equals("read"), differences.isEmpty(), site + ": " + differences);
        }
    }

    @Test
    void aCallersRefusalHandedAnotherFormatOrBoundSaysSo() {
        Answering answering = new Answering(k -> k == Constraint.MAX ? new BigDecimal("5") : null);
        IntegerFormat format = IntegerFormat.builder().readRefusal(answering).build();
        answering.format = format;
        IntegerFormat other = IntegerFormat.builder().build();
        Answered right = (Answered) answering.syntax("x", 0, 1, format, Reason.CHARACTER, 0);
        assertNull(right.answer.besides());
        assertNotNull(((Answered) answering.syntax("x", 0, 1, other, Reason.CHARACTER, 0)).answer.besides(),
                "another format");
        assertNull(((Answered) answering.bound("6", 0, 1, format, Constraint.MAX, BigInteger.valueOf(5))).answer
                .besides());
        assertNotNull(((Answered) answering.bound("6", 0, 1, format, Constraint.MAX, BigInteger.valueOf(6))).answer
                .besides(), "another bound");
        assertNotNull(((Answered) answering.length(other, Constraint.MAX_LENGTH, 3, 2)).answer.besides(),
                "a write's length handed another format");
        Answered length = (Answered) answering.length(format, Constraint.MAX_LENGTH, -1, 2);
        assertNull(length.answer.count(), "a count of -1 is none");
    }

    // The entry point: the tallies, the forms and the README, planted through it

    /** Runs every test {@link HubVectorsTest#tests} makes, in order, and answers the failure of each by name. */
    private static Map<String, String> run(Path cases, Map<String, Integer> tallies, Runnable beforeLast)
            throws Throwable {
        List<DynamicTest> tests = HubVectorsTest.tests(cases, HubVectorsTest.COUNTS, tallies);
        Map<String, String> failed = new LinkedHashMap<>();
        for (int i = 0; i < tests.size(); i++) {
            if (i == tests.size() - 1) {
                beforeLast.run();
            }
            try {
                tests.get(i).getExecutable().execute();
            } catch (AssertionFailedError e) {
                failed.put(tests.get(i).getDisplayName(), e.getMessage());
            }
        }
        return failed;
    }

    @Test
    void theEntryPointPassesTheSuiteAtThePin() throws Throwable {
        assertEquals(Map.of(), run(CASES, HubVectorsTest.TALLIES, () -> {
        }));
    }

    /** A form the table holds twice fails the forms' last test, which the entry point makes. */
    @Test
    void aTableOfFormsPlantedWrongFailsThroughTheEntryPoint() throws Throwable {
        Map<String, String> failed;
        try {
            failed = run(CASES, HubVectorsTest.TALLIES, () -> Forms.TABLE_PLANT.set(
                    "IntegerFormat.readLong(CharSequence)"));
        } finally {
            Forms.TABLE_PLANT.remove();
        }
        assertEquals(Set.of(HubVectorsTest.FORMS_TEST), failed.keySet());
        assertTrue(failed.get(HubVectorsTest.FORMS_TEST).contains("IntegerFormat.readLong(CharSequence) is held in"
                + " more than one part of the table"), failed.toString());
    }

    @Test
    void aTallyThatDiffersFromTheFigureFailsThroughTheEntryPoint() throws Throwable {
        Map<String, Integer> figures = new TreeMap<>(HubVectorsTest.TALLIES);
        figures.merge("written again: min", 1, Integer::sum);
        Map<String, String> failed = run(CASES, figures, () -> {
        });
        assertEquals(Set.of(HubVectorsTest.TALLIED), failed.keySet());
        assertTrue(failed.get(HubVectorsTest.TALLIED).contains("written again: min=56"), failed.toString());
    }

    /**
     * The forms' last test fails where a write of a format the README says writes nothing was called over the run, and
     * names it: the README planted with {@code rational} written no longer, whose cases of a write are {@code value}
     * cases alone, so that the suite's own tests hold, and its tallies alone part.
     */
    @Test
    void aWriteOfAFormatTheReadmeSaysNoneOfIsAFaultThroughTheEntryPoint(@TempDir Path dir) throws Throwable {
        Path cases = copy(dir, r -> r.replace("| `rational` | the text is a `rational`, and written |",
                "| `rational` | the text is a `rational` |"));
        Map<String, String> failed = run(cases, HubVectorsTest.TALLIES, () -> HubAnswers.judgement(
                samples().getFirst(), Set.of(), j -> j.ask("q", Answer.value("1/2"), () -> HubAnswers.write(sink ->
                        Forms.call(RationalFormat.STANDARD, "RationalFormat.write(StringBuilder, long, long)", sink,
                                1L, 2L), null))));
        assertEquals(Set.of(HubVectorsTest.TALLIED, HubVectorsTest.FORMS_TEST), failed.keySet());
        assertTrue(failed.get(HubVectorsTest.FORMS_TEST).contains("a case called RationalFormat.write(StringBuilder,"
                + " long, long), which the table does not ask of a suite whose README says none of [rational]"
                + " writes"), failed.toString());
    }

    /**
     * The partner of a bound of a text's exact value is a case of the same format and options whose {@code input} is
     * the accepted case's {@code written}, refused for that bound: not the case itself, whose {@code written} is its
     * {@code input}, nor a case of another format, of other options, or refused for another bound. Found, the write of
     * the value read is refused for that bound, with no count; with none, it writes {@code written}.
     */
    @Test
    void aSpellingOfATextsExactValueHasAPartnerOfItsFormatAndOptionsAlone() {
        Map<String, Object> options = Map.of("multiple_of", "0.1");
        Map<String, Set<String>> exact = Map.of("multiple_of", Set.of("binary64"));
        Case accepted = new Case("a", "binary64", options, "0.3", null, null, null, "3fd3333333333333", "0.3");
        Refusal step = new Refusal(null, null, "multiple_of", false);
        List<Case> none = List.of(accepted,
                new Case("other-format", "binary32", options, "0.3", null, null, step, null, null),
                new Case("other-options", "binary64", Map.of("multiple_of", "0.2"), "0.3", null, null, step, null,
                        null),
                new Case("other-bound", "binary64", options, "0.3", null, null,
                        new Refusal(null, null, "max", false), null, null));
        ValueWrites.partners(none);
        assertNull(ValueWrites.partner(accepted, "multiple_of"));
        assertNull(ValueWrites.spelling(accepted, exact));
        // The case refused for its own text is never its own partner, though it is keyed as one would be.
        Case itself = new Case("a", "binary64", options, "0.3", null, null, step, null, null);
        ValueWrites.partners(List.of(itself));
        assertNull(ValueWrites.partner(accepted, "multiple_of"));
        Case partner = new Case("p", "binary64", Map.of("multiple_of", "0.1"), "0.3", null, null, step, null, null);
        ValueWrites.partners(List.of(partner));
        assertEquals("p", ValueWrites.partner(accepted, "multiple_of").id());
        IntegerWrites.Spelling found = ValueWrites.spelling(accepted, exact);
        assertEquals(Answer.refused(Kind.CONSTRAINT, "MULTIPLE_OF", null, null, null, false),
                found.refused());
        assertEquals("multiple_of", found.set());
        assertNull(ValueWrites.spelling(accepted, Map.of("multiple_of", Set.of("binary32"))));
    }

    /** A float's text is ECMAScript's layout of the shortest digits, at each of its five layouts and its ends. */
    @Test
    void aFloatsTextIsTheEcmascriptLayout() {
        Map<Object, String> texts = new LinkedHashMap<>();
        texts.put(1e21, "1e+21");
        texts.put(1e20, "100000000000000000000");
        texts.put(123.456, "123.456");
        texts.put(0.000001, "0.000001");
        texts.put(1e-7, "1e-7");
        texts.put(-0.0, "-0");
        texts.put(0.0, "0");
        texts.put(Double.NaN, ".nan");
        texts.put(Double.NEGATIVE_INFINITY, "-.inf");
        texts.put(Double.MIN_VALUE, "5e-324");
        texts.put(Double.MAX_VALUE, "1.7976931348623157e+308");
        texts.put(2e23, "2e+23");
        texts.put(1.0f, "1");
        texts.put(Float.MIN_VALUE, "1e-45");
        texts.put(0.1f, "0.1");
        Case none = new Case("n", "binary64", Map.of(), null, null, null, null, null, null);
        texts.forEach((value, text) -> assertEquals(text, ValueWrites.text(none, value), String.valueOf(value)));
        Case plain = new Case("p", "binary64", Map.of("refuse_exponent", true), null, null, null, null, null, null);
        assertEquals("1000000000000000000000", ValueWrites.text(plain, 1e21));
        assertEquals("0.0000001", ValueWrites.text(plain, 1e-7));
        assertEquals("1000", ValueWrites.text(plain, new BigDecimal("1e3")));
        assertEquals("1e+3", ValueWrites.text(none, new BigDecimal("1e3")));
        assertEquals("0", ValueWrites.text(none, new BigDecimal("0e3")));
    }

    /** A copy of the suite at the pin in {@code dir}, its README as {@code readme} makes it of the pin's. */
    private static Path copy(Path dir, java.util.function.UnaryOperator<String> readme) throws IOException {
        Files.createDirectories(dir);
        try (Stream<Path> files = Files.list(CASES)) {
            for (Path file : files.toList()) {
                Files.copy(file, dir.resolve(file.getFileName()));
            }
        }
        Path at = dir.resolve("README.md");
        String text = Files.readString(at, StandardCharsets.UTF_8);
        String planted = readme.apply(text);
        assertFalse(planted.equals(text), "the plant changed nothing");
        Files.writeString(at, planted, StandardCharsets.UTF_8);
        return dir;
    }

    @Test
    void aSpellingDroppedFromTheReadmeFailsThroughTheEntryPoint(@TempDir Path dir) throws Throwable {
        Map<String, String> failed = run(copy(dir, r -> r.replace("`choice-length-limit.higher.19`, ", "")),
                HubVectorsTest.TALLIES, () -> {
                });
        assertEquals(Set.of(HubVectorsTest.README_TEST), failed.keySet());
        assertTrue(failed.get(HubVectorsTest.README_TEST).contains("spellings out of bounds"), failed.toString());
    }

    /**
     * The README's constraints no write breaks are the reader's, and a row of them dropped fails through the entry
     * point; and the reader writes none of them again.
     */
    @Test
    void aConstraintNoWriteBreaksDroppedFromTheReadmeFailsThroughTheEntryPoint(@TempDir Path dir) throws Throwable {
        HubVectorsTest.NO_WRITE_BREAKS.forEach((constraint, formats) -> formats.forEach(f -> assertFalse(
                ValueWrites.ON_THE_VALUE.getOrDefault(f, Set.of()).contains(constraint), f + ", " + constraint)));
        Map<String, String> failed = run(copy(dir, r -> r.lines().filter(line -> !line.startsWith(
                "| `refuse_overflow` | `binary64`, `binary32` | a finite float's")).collect(
                java.util.stream.Collectors.joining("\n", "", "\n"))), HubVectorsTest.TALLIES, () -> {
                });
        assertEquals(Set.of(HubVectorsTest.README_TEST), failed.keySet());
        assertTrue(failed.get(HubVectorsTest.README_TEST).contains("the README's constraints no write breaks are {},"
                + " and the reader's {refuse_overflow=[binary32, binary64]}"), failed.toString());
    }

    /**
     * Each heading the reader reads a section under, absent from the README or there twice with its section, refuses
     * the suite through the entry point before a case is judged; a section read twice would be read by no one.
     */
    @Test
    void aHeadingTheReaderReadsAbsentOrTwiceRefusesTheSuiteThroughTheEntryPoint(@TempDir Path dir) throws Throwable {
        String pin = HubVectorsTest.readme(CASES);
        int planted = 0;
        for (String heading : HubVectorsTest.HEADINGS) {
            String line = "\n" + heading + "\n";
            assertNull(HubVectorsTest.headingFault(pin, heading), heading);
            int space = heading.indexOf(' ');
            String section = HubVectorsTest.section(pin, heading.substring(0, space), heading.substring(space + 1));
            Path twice = copy(dir.resolve("twice-" + planted), r -> r + section);
            Path absent = copy(dir.resolve("absent-" + planted++), r -> r.replace(line, "\n"));
            IllegalStateException doubled = assertThrows(IllegalStateException.class,
                    () -> run(twice, HubVectorsTest.TALLIES, () -> {
                    }), heading);
            // A section doubled doubles the headings within it, each refused.
            assertTrue(List.of(doubled.getMessage().split("\n")).contains("fault of the suite or of the reader: the"
                    + " README has the heading " + heading + " twice"), doubled.getMessage());
            IllegalStateException missing = assertThrows(IllegalStateException.class,
                    () -> run(absent, HubVectorsTest.TALLIES, () -> {
                    }), heading);
            assertEquals("fault of the suite or of the reader: the README has no heading " + heading,
                    missing.getMessage());
            assertThrows(IllegalStateException.class, () -> HubVectorsTest.section(Files.readString(twice.resolve(
                    "README.md"), StandardCharsets.UTF_8), heading.substring(0, space), heading.substring(space + 1)));
        }
        assertEquals(9, planted);
    }

    /** A row added to the README's constraints no write breaks fails through the entry point, as a row dropped does. */
    @Test
    void aConstraintNoWriteBreaksAddedToTheReadmeFailsThroughTheEntryPoint(@TempDir Path dir) throws Throwable {
        String row = "| `refuse_overflow` | `binary64`, `binary32` | a finite float's";
        Map<String, String> failed = run(copy(dir, r -> r.replace("\n" + row, "\n| `max` | `binary64` | planted |\n"
                + row)), HubVectorsTest.TALLIES, () -> {
                });
        assertEquals(Set.of(HubVectorsTest.README_TEST), failed.keySet());
        assertTrue(failed.get(HubVectorsTest.README_TEST).contains("the README's constraints no write breaks are"
                + " {max=[binary64], refuse_overflow=[binary32, binary64]}, and the reader's"
                + " {refuse_overflow=[binary32, binary64]}"), failed.toString());
    }

    /**
     * The README's bounds of a text's exact value are the reader's: a row added, a format dropped from a row, or the
     * row removed, fails through the entry point.
     */
    @Test
    void aBoundOfATextsExactValueAddedOrDroppedInTheReadmeFailsThroughTheEntryPoint(@TempDir Path dir)
            throws Throwable {
        String row = "| `multiple_of` | `binary64`, `binary32` |\n";
        Map<String, String> added = run(copy(dir.resolve("added"), r -> r.replace(row, row
                + "| `max` | `binary64` |\n")), HubVectorsTest.TALLIES, () -> {
                });
        assertTrue(added.containsKey(HubVectorsTest.README_TEST), added.toString());
        assertTrue(added.get(HubVectorsTest.README_TEST).contains("the README's bounds of a text's exact value are"
                + " {max=[binary64], multiple_of=[binary32, binary64]}, and the reader's"
                + " {multiple_of=[binary32, binary64]}"), added.toString());
        Map<String, String> dropped = run(copy(dir.resolve("dropped"), r -> r.replace(row,
                "| `multiple_of` | `binary64` |\n")), HubVectorsTest.TALLIES, () -> {
                });
        assertTrue(dropped.containsKey(HubVectorsTest.README_TEST), dropped.toString());
        assertTrue(dropped.get(HubVectorsTest.README_TEST).contains("the README's bounds of a text's exact value are"
                + " {multiple_of=[binary64]}, and the reader's {multiple_of=[binary32, binary64]}"), dropped.toString());
        // The row removed fails the spellings list too, but must fail this comparison of its own.
        Map<String, String> removed = run(copy(dir.resolve("removed"), r -> r.replace(row, "")),
                HubVectorsTest.TALLIES, () -> {
                });
        assertTrue(removed.containsKey(HubVectorsTest.README_TEST), removed.toString());
        assertTrue(removed.get(HubVectorsTest.README_TEST).contains("the README's bounds of a text's exact value are"
                + " {}, and the reader's {multiple_of=[binary32, binary64]}"), removed.toString());
    }

    @Test
    void aLimitOrTheDefaultLengthMovedInTheReadmeFailsThroughTheEntryPoint(@TempDir Path dir) throws Throwable {
        Map<String, String> failed = run(copy(dir, r -> r.replace("| `RANGE` | `int64` |", "| `RANGE` | `int32` |")
                .replace("1 to 1,024 | 128 |", "1 to 1,024 | 129 |")), HubVectorsTest.TALLIES, () -> {
                });
        assertTrue(failed.containsKey(HubVectorsTest.README_TEST), failed.toString());
        String message = failed.get(HubVectorsTest.README_TEST);
        assertTrue(message.contains("the README's limits are") && message.contains("default max_length"), message);
    }

    /** A format the README says is written no longer, or a length of two units no longer, fails the suite. */
    @Test
    void theReadmesWrittenFormatsAndLengthsAreReadFromIt(@TempDir Path dir) throws Throwable {
        Path cases = copy(dir.resolve("a"), r -> r.replaceFirst("(?m)^(\\| `int64` \\| [^|]*?), and written \\|",
                "$1 |"));
        Map<String, String> failed = run(cases, HubVectorsTest.TALLIES, () -> {
        });
        assertTrue(failed.keySet().stream().anyMatch(n -> n.endsWith(".json")), failed.toString());
        Path units = copy(dir.resolve("b"), r -> r.replace("`integer`'s `max_length` is a length of two units",
                "`integer`'s `max_length` is a length"));
        Map<String, String> twoUnits = run(units, HubVectorsTest.TALLIES, () -> {
        });
        assertTrue(twoUnits.values().stream().anyMatch(m -> m.contains("holds no count")), twoUnits.toString());
    }

    @Test
    void theReadmesWritersSectionsAndVersionAreHeldThroughTheEntryPoint(@TempDir Path dir) throws Throwable {
        Map<String, String> writers = run(copy(dir.resolve("a"), r -> r.replace(
                "| `rounding` | `decimal-text` |", "| `rounding` | `decimal-text`, `integer` |")),
                HubVectorsTest.TALLIES, () -> {
                });
        assertTrue(writers.values().stream().anyMatch(m -> m.contains("writer's options of integer")),
                writers.toString());
        Map<String, String> reasons = run(copy(dir.resolve("c"), r -> r.replace(
                "No format of this library has a writer's reason.\n", "| Reason | Of |\n|---|---|\n"
                        + "| `PLANTED` | `integer` |\n")), HubVectorsTest.TALLIES, () -> {
                });
        assertTrue(reasons.values().stream().anyMatch(m -> m.contains("writer's reasons of integer are [PLANTED]")),
                reasons.toString());
        Map<String, String> version = run(copy(dir.resolve("b"), r -> r.replace("written to version 3 of",
                "written to version 4 of")), HubVectorsTest.TALLIES, () -> {
                });
        assertTrue(version.values().stream().anyMatch(m -> m.contains("written to version 4")), version.toString());
    }

    // The forms: the name a question records is the method it calls, of the text and the range it was handed

    @Test
    void theTableOfFormsIsEveryPublicMethodBothWays() {
        assertEquals(List.of(), Forms.tableFaults());
        assertEquals(Forms.METHODS.size(), Forms.ASKED.size() + Forms.WRITES.size() + Forms.SET_ASIDE.size());
        Set<String> asked = new TreeSet<>(Forms.ASKED);
        asked.remove("IntegerFormat.readLong(CharSequence)");
        assertEquals(1, Forms.tableFaults(asked, Forms.WRITES.keySet(), Forms.SET_ASIDE, Forms.METHODS.keySet())
                .size(), "a public method the table does not hold");
        asked.add("IntegerFormat.readLong(CharSequence)");
        asked.add("IntegerFormat.readLong(String)");
        assertEquals(1, Forms.tableFaults(asked, Forms.WRITES.keySet(), Forms.SET_ASIDE, Forms.METHODS.keySet())
                .size(), "a form that is no public method");
        asked.remove("IntegerFormat.readLong(String)");
        asked.add("IntegerFormat.write(StringBuilder, long)");
        assertEquals(1, Forms.tableFaults(asked, Forms.WRITES.keySet(), Forms.SET_ASIDE, Forms.METHODS.keySet())
                .size(), "a form both asked and a write");
        Forms.METHODS.forEach((name, method) -> assertEquals(name, Forms.signature(method), "the method of " + name));
        assertEquals(List.of(), Forms.methodFaults(Forms.METHODS));
        Map<String, Method> swapped = new TreeMap<>(Forms.METHODS);
        swapped.put("IntegerFormat.isWritable(CharSequence)", Forms.METHODS.get("IntegerFormat.isValid(CharSequence)"));
        assertEquals(List.of("fault of the reader: IntegerFormat.isWritable(CharSequence) calls"
                + " IntegerFormat.isValid(CharSequence)"), Forms.methodFaults(swapped));
    }

    @Test
    void aFormCalledOutsideTheTableOrOutsideAQuestionIsAFaultOfTheReader() {
        assertThrows(IllegalStateException.class, () -> Forms.call(IntegerFormat.STANDARD,
                "IntegerFormat.readLong(CharSequence)", "1"), "outside a question");
        List<String> differences = HubAnswers.judgement(samples().getFirst(), Set.of(), j -> j.ask("q",
                Answer.value("1"), () -> Answer.value(Forms.call(IntegerFormat.STANDARD,
                        "IntegerFormat.maxLength()")))).getValue();
        assertTrue(differences.getFirst().contains("is no form the table asks"), String.valueOf(differences));
        List<String> statically = HubAnswers.judgement(samples().getFirst(), Set.of(), j -> j.ask("q",
                Answer.value("1"), () -> Answer.value(Forms.call(null, "IntegerFormat.readLong(CharSequence)", "1"))))
                .getValue();
        assertTrue(statically.getFirst().contains("called on null"), String.valueOf(statically));
        Map<String, Integer> every = new TreeMap<>();
        Forms.ASKED.forEach(f -> every.put(f, 1));
        Forms.WRITES.forEach((f, formats) -> {
            if (formats.stream().anyMatch(WRITING::contains)) {
                every.put(f, 1);
            }
        });
        assertEquals(List.of(), Forms.countFaults(every, WRITING));
        Map<String, Integer> fewer = new TreeMap<>(every);
        fewer.remove("IntegerFormat.writeUnsigned(StringBuilder, long)");
        assertEquals(List.of("fault of the reader: the table asks IntegerFormat.writeUnsigned(StringBuilder, long),"
                + " and no case called it"), Forms.countFaults(fewer, WRITING));
        Set<String> butInteger = new TreeSet<>(WRITING);
        butInteger.remove("integer");
        assertEquals(4, Forms.countFaults(every, butInteger).size(), "the four writes of integer, which the formats"
                + " written do not hold");
    }

    /**
     * A question's name is what it called: a form, whole or ranged, of a type of text, of all of a sequence or a range
     * of it, of the format's {@code STANDARD} or another; and a case's required names are the names its questions
     * record, so that a form swapped records another name, and the case falls short.
     */
    @Test
    void aQuestionsNameIsTheFormItCalledOfTheTextItWasHanded() {
        String text = "12";
        String buffer = "x" + text + "y";
        IntegerFormat f = IntegerFormat.builder().build();
        String quiet = "IntegerFormat.tryReadBigInteger(CharSequence)";
        String ranged = "IntegerFormat.tryReadBigInteger(CharSequence, int, int)";
        List<Map.Entry<String, Runnable>> calls = new ArrayList<>();
        calls.add(Map.entry("quiet: " + quiet + " of StringBuilder", () -> Forms.call(f, quiet,
                new StringBuilder(text))));
        calls.add(Map.entry("quiet: " + quiet + " of CharBuffer", () -> Forms.call(f, quiet,
                CharBuffer.wrap(text))));
        calls.add(Map.entry("quiet: " + ranged + " of String", () -> Forms.call(f, ranged, text, 0, 2)));
        calls.add(Map.entry("quiet: " + ranged + " of a range of String", () -> Forms.call(f, ranged, buffer, 1,
                3)));
        calls.add(Map.entry("quiet: " + ranged + " of a range of String", () -> Forms.call(f, ranged, text, 0, 1)));
        calls.add(Map.entry("quiet: " + quiet + " of String on STANDARD", () -> Forms.call(IntegerFormat.STANDARD,
                quiet, text)));
        calls.add(Map.entry("quiet: IntegerFormat.write(StringBuilder, long)", () -> Forms.call(f,
                "IntegerFormat.write(StringBuilder, long)", new StringBuilder(), 1L)));
        calls.add(Map.entry("quiet: NumberForms.floatToken(Number) of Double", () -> Forms.call(null,
                "NumberForms.floatToken(Number)", 1.0)));
        calls.add(Map.entry("quiet", () -> f.tryReadBigInteger(text)));
        for (Map.Entry<String, Runnable> call : calls) {
            Judgement j = new Judgement();
            j.ask("quiet", Answer.value("a"), () -> {
                call.getValue().run();
                return Answer.value("a");
            });
            assertEquals(Set.of(call.getKey()), j.asked, call.getKey());
        }
        for (Case c : samples()) {
            Judgement j = HubVectorsTest.judgement(c, required(c), WRITING).getKey();
            Set<String> asked = new TreeSet<>(j.asked);
            asked.removeIf(HubRunnerTest::writtenAgain);
            assertEquals(new TreeSet<>(required(c)), asked, c.id());
        }
    }

    /** The text about a range is text that a read from 0, or to the sequence's end, would read. */
    @Test
    void theTextAboutEachRangeIsNotEmpty() {
        assertFalse(HubVectorsTest.BEFORE.isEmpty());
        assertFalse(HubVectorsTest.AFTER.isEmpty());
        assertFalse(HubAnswers.BEFORE.isEmpty());
    }

    /**
     * Each question of a range, of every case's required names, is planted with its range from 0, and then with its
     * range to the sequence's end, alone: each plant fails its question in some case of the formats that ask it, the
     * first to fail ending the search. So no ranged question is asked of all of a sequence, or of a range that begins
     * at its start, or one that ends at its end, whatever its name.
     */
    @Test
    void everyRangedQuestionIsAskedOfARangeWithTextOnBothSides() {
        Map<String, Set<String>> ranged = new TreeMap<>();
        Map<String, List<Case>> byFormat = new LinkedHashMap<>();
        for (Case c : all()) {
            if (c.octets() != null) {
                continue;
            }
            byFormat.computeIfAbsent(c.format(), k -> new ArrayList<>()).add(c);
            for (String name : required(c)) {
                int colon = name.indexOf(": ");
                for (String call : colon < 0 ? new String[0] : name.substring(colon + 2).split(" then ")) {
                    if (call.contains(" of a range of ")) {
                        ranged.computeIfAbsent(name.substring(0, colon) + "\u0000" + call, k -> new TreeSet<>())
                                .add(c.format());
                    }
                }
            }
        }
        assertTrue(ranged.size() >= 100, "the ranged questions: " + ranged.size());
        List<String> passed = new ArrayList<>();
        for (Map.Entry<String, Set<String>> question : ranged.entrySet()) {
            String site = question.getKey().substring(0, question.getKey().indexOf('\u0000'));
            String call = question.getKey().substring(question.getKey().indexOf('\u0000') + 1);
            for (boolean fromZero : List.of(true, false)) {
                Forms.RANGE_PLANT.set(new Forms.RangePlant(site, call, fromZero));
                try {
                    boolean failed = question.getValue().stream().flatMap(format -> byFormat.get(format).stream())
                            .anyMatch(c -> judge(c).stream().anyMatch(d -> d.startsWith(site + ": ")
                                    && d.contains(call)));
                    if (!failed) {
                        passed.add(site + ": " + call + (fromZero ? ", from 0" : ", to the end"));
                    }
                } finally {
                    Forms.RANGE_PLANT.remove();
                }
            }
        }
        assertEquals(List.of(), passed, "a range planted wrong that no case saw");
    }

    /** What the wrong answers are, each a kind the brief's reader's own tests name. */
    @Test
    void theWrongAnswersAreEveryKind() {
        Set<String> kinds = new TreeSet<>();
        for (Answer a : List.of(Answer.value(true), Answer.value("1"), Answer.value(Map.of("end", BigInteger.ONE)),
                Answer.nothing(), Answer.refused(Kind.SYNTAX, "CHARACTER", 0, null, null, false),
                Answer.refused(Kind.CONSTRAINT, "SIZE", null, null, 8L, true))) {
            kinds.addAll(wrong(a).keySet());
        }
        assertEquals(new TreeSet<>(List.of("a refusal", "a sink appended to", "nothing", "the bound", "the check",
                "the count", "the index", "the kind", "the name", "the signedness", "the text", "the value read",
                "the verdict")), kinds);
    }
}
