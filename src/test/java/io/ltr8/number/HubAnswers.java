package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * A case of the suite as the reader judges it. Every question asked of the library is told to the case's
 * {@link Judgement} by name, with the answer the case asks of it, and compared there, whole: an {@link Answer} is a
 * value, nothing, or a refusal of a kind, named, with its index, its count, its bound and its signedness, and anything
 * else wrong of it besides, and two answers agree only where every part does. The wrapper, {@link #judgement}, holds
 * the names asked to those the case's shape requires, so that a question left out fails, and counts each case over the
 * suite ({@link #tallies}).
 */
final class HubAnswers {

    /** What a sink holds before a write, which a refused write leaves as it was and an accepted one keeps. */
    static final String BEFORE = "ab";

    /**
     * The kinds of a refusal: a syntax refusal, a constraint refusal, a limit, and a write the format cannot make of a
     * value, {@link NumberTextException}.
     */
    enum Kind { SYNTAX, CONSTRAINT, LIMIT, UNWRITABLE }

    /**
     * One answer: exactly one of a value, nothing ({@code absent}), a refusal of a {@code kind} with its {@code name},
     * and anything raised besides; and {@code besides}, what else is wrong with it, which no expected answer holds. A
     * refusal's {@code index} counts code points of the case's text; {@code count} and {@code bound} are its figures, a
     * length's count and the bound of a length, a run of digits, a size or a limit, each null where it carries none;
     * {@code signed} is a size's signedness, and false of every other refusal.
     */
    record Answer(Object value, boolean absent, Kind kind, String name, Integer index, Long count, Long bound,
                  boolean signed, String raised, String besides) {

        static Answer value(Object value) {
            return new Answer(Objects.requireNonNull(value, "value"), false, null, null, null, null, null, false, null,
                    null);
        }

        static Answer nothing() {
            return new Answer(null, true, null, null, null, null, null, false, null, null);
        }

        static Answer refused(Kind kind, String name, Integer index, Long count, Long bound, boolean signed) {
            return new Answer(null, false, Objects.requireNonNull(kind, "kind"), Objects.requireNonNull(name, "name"),
                    index, count, bound, signed, null, null);
        }

        static Answer raised(Throwable e) {
            return new Answer(null, false, null, null, null, null, null, false, String.valueOf(e), null);
        }

        boolean isValue() {
            return value != null;
        }

        boolean isRefusal() {
            return kind != null;
        }

        /** This answer with {@code wrong} besides, joined to anything already wrong with it. */
        Answer besides(String wrong) {
            return wrong == null ? this : new Answer(value, absent, kind, name, index, count, bound, signed, raised,
                    besides == null ? wrong : besides + "; " + wrong);
        }

        /** This refusal with its index as {@code index}. */
        Answer at(Integer index) {
            return new Answer(value, absent, kind, name, index, count, bound, signed, raised, besides);
        }

        /** This refusal with its count as {@code count}. */
        Answer counted(Long count) {
            return new Answer(value, absent, kind, name, index, count, bound, signed, raised, besides);
        }

        @Override
        public String toString() {
            String said = value != null ? (value instanceof String s ? HubSuite.show(s) : String.valueOf(value))
                    : absent ? "nothing" : raised != null ? "raised " + raised
                    : kind.name().toLowerCase(Locale.ROOT) + " " + name + (index == null ? "" : " at " + index)
                    + (count == null ? "" : " of the count " + count) + (bound == null ? "" : " and the bound " + bound)
                    + (signed ? ", signed" : "");
            return besides == null ? said : said + " (and " + besides + ")";
        }
    }

    /** Thrown by a caller's refusal of the reader, holding what it was handed as an answer, its index in UTF-16 units. */
    static final class Answered extends RuntimeException {
        final Answer answer;

        Answered(Answer answer) {
            super(null, null, false, false);
            this.answer = answer;
        }
    }

    /**
     * What a test of the reader plants in place of the library's answer to the question it names, or the answer as it
     * is; outside those tests, always the answer as it is.
     */
    static final ThreadLocal<BiFunction<String, Answer, Answer>> PLANT = ThreadLocal.withInitial(() -> (n, a) -> a);

    private HubAnswers() {
    }

    // One case's judgement

    /** One case's judgement: what differed, and each question asked, named as it was compared. */
    static final class Judgement {
        final List<String> differences = new ArrayList<>();
        final Set<String> asked = new LinkedHashSet<>();
        final Map<String, Answer> answers = new LinkedHashMap<>();
        final Map<String, Forms.Calls> calls = new LinkedHashMap<>();

        /**
         * Asks the library a question at {@code site}, by {@code call}, and compares its answer, whole, with
         * {@code expected}. Its name is the site and the name of each form {@code call} called through
         * {@link Forms#call}, as it called it, so that a question that calls another form, or another text, is another
         * question; one that calls none is the site alone. A name asked twice is a fault of the reader.
         */
        void ask(String site, Answer expected, Supplier<Answer> call) {
            Forms.Calls made = new Forms.Calls(site);
            Forms.Calls outer = Forms.begin(made);
            Answer answer;
            try {
                answer = call.get();
            } catch (RuntimeException | StackOverflowError e) {
                answer = Answer.raised(e);
            } finally {
                Forms.end(outer);
            }
            String name = made.name();
            if (!asked.add(name)) {
                differences.add("fault of the reader: it asked " + name + " twice");
            }
            answer = PLANT.get().apply(name, answer);
            answers.put(name, answer);
            calls.put(name, made);
            tally("answers compared");
            if (expected.count() != null) {
                tally("counts compared");
            }
            if (!expected.equals(answer)) {
                differences.add(name + ": " + answer + ", expected " + expected);
            }
        }

        /**
         * Asks the library for what the reader needs and compares nothing: the value of a text read again, whose write
         * is the question. Its calls are named as a question's, under {@code site}.
         */
        <T> T oracle(String site, Supplier<T> call) {
            Forms.Calls made = new Forms.Calls(site);
            Forms.Calls outer = Forms.begin(made);
            try {
                return call.get();
            } finally {
                Forms.end(outer);
                asked.add(made.name());
            }
        }

        /** A fault of the reader, or of what it was asked to compare, that is no answer of the library. */
        void fault(String fault) {
            differences.add(fault);
        }
    }

    /** What the wrapper counts over a run of the suite, each by a name. */
    private static final Map<String, Integer> TALLIES = new TreeMap<>();

    /** Counts one of {@code what} over the run. */
    static synchronized void tally(String what) {
        TALLIES.merge(what, 1, Integer::sum);
    }

    /** The tallies so far, and none after. */
    static synchronized Map<String, Integer> tallies() {
        Map<String, Integer> counted = new TreeMap<>(TALLIES);
        TALLIES.clear();
        return counted;
    }

    /** The spellings out of bounds the reader judged as such over a run, by id. */
    private static final Set<String> SPELLINGS = new TreeSet<>();

    /** Tells that the case {@code id} was judged as a spelling out of bounds. */
    static synchronized void spelling(String id) {
        SPELLINGS.add(id);
    }

    /** The spellings out of bounds so far, and none after. */
    static synchronized Set<String> spellings() {
        Set<String> found = new TreeSet<>(SPELLINGS);
        SPELLINGS.clear();
        return found;
    }

    /**
     * A case's judgement and the reader's own faults besides: each name {@code required} holds that the reader did not
     * ask. It counts the case, by its format and shape.
     */
    static Map.Entry<Judgement, List<String>> judgement(Case c, Set<String> required, Consumer<Judgement> judge) {
        tally("judged");
        tally(c.format() + ", " + shape(c));
        Judgement judgement = new Judgement();
        judge.accept(judgement);
        List<String> differences = new ArrayList<>(judgement.differences);
        for (String name : required) {
            if (!judgement.asked.contains(name)) {
                differences.add("fault of the reader: it asked no " + name);
            }
        }
        return Map.entry(judgement, differences);
    }

    /**
     * The shape of a case, as the contract's Judging a case tells its answers apart: the options refused, a value
     * written or refused, a text accepted, or a text refused for a reason, for a length, or for a constraint.
     */
    static String shape(Case c) {
        HubSuite.Refusal refused = c.refused();
        if (refused != null && refused.options()) {
            return "options";
        }
        if (c.value() != null) {
            return refused == null ? "value written" : "value refused";
        }
        if (refused == null) {
            return "accepted";
        }
        return refused.reason() != null ? "refused for a reason" : HubSuite.LENGTHS.contains(refused.constraint())
                ? "refused for a length" : "refused for a constraint";
    }

    // The library's answers

    /** A figure a refusal carries, null where it answers -1 for none. */
    static Long figure(long figure) {
        return figure == -1 ? null : figure;
    }

    /** What a refusal of the library is, as an answer, its index as the library gives it, in UTF-16 units. */
    static Answer refusal(RuntimeException e) {
        return switch (e) {
            case Answered a -> a.answer;
            case NumberSyntaxException s -> Answer.refused(Kind.SYNTAX, s.reason().name(), s.index(), null, null,
                    false);
            case NumberConstraintException k -> Answer.refused(Kind.CONSTRAINT, k.constraint().name(), null,
                    figure(k.count()), figure(k.bound()), k.signed());
            case NumberLimitException l -> Answer.refused(Kind.LIMIT, l.limit().name(), l.index() < 0 ? null
                    : l.index(), null, l.bound(), false);
            case NumberTextException t -> Answer.refused(Kind.UNWRITABLE, t.reason().name(), null, null, null, false);
            default -> Answer.raised(e);
        };
    }

    /**
     * The answer of {@code call}, a read: its value made by {@code made}, or its refusal, with the index converted from
     * UTF-16 units from {@code offset} to code points of {@code text}. An index that is no position of the text is kept
     * as it was given, and named besides.
     */
    static Answer outcome(Supplier<Object> call, Function<Object, Object> made, String text, int offset) {
        Object answer;
        try {
            answer = call.get();
        } catch (RuntimeException e) {
            return inCodePoints(refusal(e), text, offset);
        }
        return answer == null ? Answer.raised(new NullPointerException("the read answered null"))
                : Answer.value(made.apply(answer));
    }

    /** A refusal's index, UTF-16 units into a sequence where {@code text} begins at {@code offset}, as code points. */
    static Answer inCodePoints(Answer answer, String text, int offset) {
        if (answer.index() == null) {
            return answer;
        }
        try {
            return answer.at(Case.codePoints(text, answer.index() - offset));
        } catch (IllegalArgumentException e) {
            return answer.besides("an index at no position of the text, " + answer.index() + " from " + offset);
        }
    }

    /**
     * The answer of {@code call}, a read that answers an optional: nothing where it is empty, and otherwise its value
     * made by {@code made}, or its refusal, where it raises one.
     */
    static Answer quiet(Supplier<Object> call, Function<Object, Object> made, String text, int offset) {
        Answer answer = outcome(() -> Forms.optional(call.get()).map(v -> (Object) v).orElse(ABSENT),
                v -> v == ABSENT ? ABSENT : made.apply(v), text, offset);
        return answer.isValue() && answer.value() == ABSENT ? Answer.nothing() : answer;
    }

    private static final Object ABSENT = new Object();

    /** A boolean the library answers, or what it raised. */
    static Answer check(Supplier<Boolean> call) {
        try {
            return Answer.value(call.get());
        } catch (RuntimeException e) {
            return refusal(e).besides("a check raised");
        }
    }

    /**
     * The answer of a write to a sink that holds {@link #BEFORE}: the text it appended, or its refusal, with what it
     * appended besides. A write of a value names no index, whatever its refusal names (the contract's rule of a write),
     * and a write of {@code text} names its refusal's index into it as code points.
     */
    static Answer write(Consumer<StringBuilder> write, String text) {
        StringBuilder sink = new StringBuilder(BEFORE);
        Answer refused;
        try {
            write.accept(sink);
            return sink.toString().startsWith(BEFORE) ? Answer.value(sink.substring(BEFORE.length()))
                    : Answer.value(sink.toString()).besides("the sink's own text changed");
        } catch (RuntimeException e) {
            refused = refusal(e);
        }
        refused = text == null ? refused.at(null) : inCodePoints(refused, text, 0);
        return sink.toString().equals(BEFORE) ? refused
                : refused.besides("appended " + HubSuite.show(sink.substring(Math.min(BEFORE.length(),
                        sink.length()))));
    }

    // The caller's refusals

    /**
     * A caller's refusal of every format, which answers what it is handed as an {@link Answered}, and names besides a
     * format handed other than {@code format}, the one it was built into. A bound on the value is handed as a value of
     * the format's type: it is named besides where it is not {@code bound}, the case's option of that constraint.
     */
    static final class Answering implements IntegerFormat.ReadRefusal, IntegerFormat.WriteRefusal,
            DecimalFormat.ReadRefusal, DecimalFormat.WriteRefusal, FloatFormat.ReadRefusal, FloatFormat.WriteRefusal,
            RationalFormat.ReadRefusal, RationalFormat.WriteRefusal, ComplexFormat.ReadRefusal,
            ComplexFormat.WriteRefusal {

        /** The format this refusal was built into, set once it is built. */
        Object format;
        /** How often a refusal of this caller was called: a quiet read and a check call none. */
        int called;
        private final Function<Constraint, Object> bound;

        Answering(Function<Constraint, Object> bound) {
            this.bound = bound;
        }

        private RuntimeException answered(Object handed, Answer answer) {
            called++;
            return new Answered(handed == format ? answer : answer.besides("handed another format"));
        }

        private RuntimeException syntaxOf(Object handed, Reason reason, int index) {
            return answered(handed, Answer.refused(Kind.SYNTAX, reason.name(), index, null, null, false));
        }

        private RuntimeException lengthOf(Object handed, Constraint constraint, long count, long figure) {
            return answered(handed, Answer.refused(Kind.CONSTRAINT, constraint.name(), null, figure(count),
                    figure(figure), false));
        }

        private RuntimeException boundOf(Object handed, Constraint constraint, Object value) {
            Object option = bound.apply(constraint);
            Answer answer = Answer.refused(Kind.CONSTRAINT, constraint.name(), null, null, null, false);
            boolean same = option instanceof BigDecimal d && value instanceof BigDecimal v ? d.compareTo(v) == 0
                    : option instanceof BigDecimal d && value instanceof BigInteger v ? d.compareTo(new BigDecimal(v))
                    == 0 : option instanceof BigDecimal d && value instanceof Double v ? d.doubleValue() == v
                    || BigDecimal.valueOf(v).compareTo(d) == 0 : Objects.equals(option, value);
            return answered(handed, same ? answer : answer.besides("handed the bound " + value + " for "
                    + constraint + ", whose option is " + option));
        }

        private RuntimeException sizeOf(Object handed, IntegerSize size) {
            return answered(handed, Answer.refused(Kind.CONSTRAINT, Constraint.SIZE.name(), null, null, size.bits(),
                    size.signed()));
        }

        private RuntimeException limitOf(Object handed, Limit limit, long figure, int index) {
            return answered(handed, Answer.refused(Kind.LIMIT, limit.name(), index < 0 ? null : index, null, figure,
                    false));
        }

        // IntegerFormat

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, IntegerFormat f, Reason reason,
                                       int index) {
            return syntaxOf(f, reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, IntegerFormat f, Constraint constraint,
                                       long count, long figure) {
            return lengthOf(f, constraint, count, figure);
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, IntegerFormat f, Constraint constraint,
                                      BigInteger value) {
            return boundOf(f, constraint, value);
        }

        @Override
        public RuntimeException size(CharSequence text, int from, int to, IntegerFormat f, IntegerSize size) {
            return sizeOf(f, size);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, IntegerFormat f, Limit limit, long figure,
                                      int index) {
            return limitOf(f, limit, figure, index);
        }

        @Override
        public RuntimeException syntax(CharSequence text, IntegerFormat f, Reason reason, int index) {
            return syntaxOf(f, reason, index);
        }

        @Override
        public RuntimeException length(IntegerFormat f, Constraint constraint, long count, long figure) {
            return lengthOf(f, constraint, count, figure);
        }

        @Override
        public RuntimeException bound(CharSequence text, IntegerFormat f, Constraint constraint, BigInteger value) {
            return boundOf(f, constraint, value);
        }

        @Override
        public RuntimeException size(CharSequence text, IntegerFormat f, IntegerSize size) {
            return sizeOf(f, size);
        }

        // DecimalFormat

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DecimalFormat f, Reason reason,
                                       int index) {
            return syntaxOf(f, reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, DecimalFormat f, Constraint constraint,
                                       long count, long figure) {
            return lengthOf(f, constraint, count, figure);
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, DecimalFormat f, Constraint constraint,
                                      BigDecimal value) {
            return boundOf(f, constraint, value);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, DecimalFormat f, Limit limit, long figure,
                                      int index) {
            return limitOf(f, limit, figure, index);
        }

        @Override
        public RuntimeException syntax(CharSequence text, DecimalFormat f, Reason reason, int index) {
            return syntaxOf(f, reason, index);
        }

        @Override
        public RuntimeException length(DecimalFormat f, Constraint constraint, long count, long figure) {
            return lengthOf(f, constraint, count, figure);
        }

        @Override
        public RuntimeException bound(CharSequence text, DecimalFormat f, Constraint constraint, BigDecimal value) {
            return boundOf(f, constraint, value);
        }

        @Override
        public RuntimeException limit(CharSequence text, DecimalFormat f, Limit limit, long figure, int index) {
            return limitOf(f, limit, figure, index);
        }

        // FloatFormat

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, FloatFormat f, Reason reason, int index) {
            return syntaxOf(f, reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, FloatFormat f, Constraint constraint,
                                       long count, long figure) {
            return lengthOf(f, constraint, count, figure);
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, FloatFormat f, Constraint constraint,
                                      double value) {
            return boundOf(f, constraint, value);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, FloatFormat f,
                                           Constraint constraint) {
            return answered(f, Answer.refused(Kind.CONSTRAINT, constraint.name(), null, null, null, false));
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, FloatFormat f, Limit limit, long figure,
                                      int index) {
            return limitOf(f, limit, figure, index);
        }

        @Override
        public RuntimeException syntax(CharSequence text, FloatFormat f, Reason reason, int index) {
            return syntaxOf(f, reason, index);
        }

        @Override
        public RuntimeException length(FloatFormat f, Constraint constraint, long count, long figure) {
            return lengthOf(f, constraint, count, figure);
        }

        @Override
        public RuntimeException bound(CharSequence text, FloatFormat f, Constraint constraint, double value) {
            return boundOf(f, constraint, value);
        }

        @Override
        public RuntimeException constraint(CharSequence text, FloatFormat f, Constraint constraint) {
            return answered(f, Answer.refused(Kind.CONSTRAINT, constraint.name(), null, null, null, false));
        }

        @Override
        public RuntimeException unwritable(FloatFormat f, NumberTextException.Reason reason) {
            return answered(f, Answer.refused(Kind.UNWRITABLE, reason.name(), null, null, null, false));
        }

        // RationalFormat

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, RationalFormat f, Reason reason,
                                       int index) {
            return syntaxOf(f, reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, RationalFormat f, Constraint constraint,
                                       long count, long figure) {
            return lengthOf(f, constraint, count, figure);
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, RationalFormat f, Constraint constraint,
                                      Rational value) {
            return boundOf(f, constraint, value);
        }

        @Override
        public RuntimeException syntax(CharSequence text, RationalFormat f, Reason reason, int index) {
            return syntaxOf(f, reason, index);
        }

        @Override
        public RuntimeException length(RationalFormat f, Constraint constraint, long count, long figure) {
            return lengthOf(f, constraint, count, figure);
        }

        @Override
        public RuntimeException bound(CharSequence text, RationalFormat f, Constraint constraint, Rational value) {
            return boundOf(f, constraint, value);
        }

        // ComplexFormat

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, ComplexFormat f, Reason reason,
                                       int index) {
            return syntaxOf(f, reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, ComplexFormat f, Constraint constraint,
                                       long count, long figure) {
            return lengthOf(f, constraint, count, figure);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, ComplexFormat f, Limit limit, long figure,
                                      int index) {
            return limitOf(f, limit, figure, index);
        }

        @Override
        public RuntimeException syntax(CharSequence text, ComplexFormat f, Reason reason, int index) {
            return syntaxOf(f, reason, index);
        }

        @Override
        public RuntimeException length(ComplexFormat f, Constraint constraint, long count, long figure) {
            return lengthOf(f, constraint, count, figure);
        }

        @Override
        public RuntimeException limit(CharSequence text, ComplexFormat f, Limit limit, long figure, int index) {
            return limitOf(f, limit, figure, index);
        }
    }

    /** {@code value} as {@code T}: what a builder the reader asked made. */
    @SuppressWarnings("unchecked")
    static <T> T cast(Object value) {
        return (T) value;
    }
}
