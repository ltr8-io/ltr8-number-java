package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberGrammar.Rule;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * What the three formats share: the refusals they are given where none is, a read refusal as the refusal of a
 * {@link NumberParser} they read through, and the judging of a text a write is to write, as a read of it would judge
 * it.
 */
final class Formats {

    static final ReadRefusal READ = new ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int begin, int end, Reason reason, int index) {
            return new NumberSyntaxException(reason, index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int begin, int end, Constraint constraint, int bound) {
            return new NumberConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException limit(CharSequence text, int begin, int end, Limit limit, long bound, int index) {
            return new NumberLimitException(limit, bound, index);
        }
    };

    static final WriteRefusal WRITE = new WriteRefusal() {
        @Override
        public RuntimeException syntax(Reason reason, int index) {
            return new NumberSyntaxException(reason, index);
        }

        @Override
        public RuntimeException constraint(Constraint constraint, int bound) {
            return new NumberConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException limit(Limit limit, long bound) {
            return new NumberLimitException(limit, bound, -1);
        }
    };

    private Formats() {
    }

    /**
     * {@code refusal} as the refusal of a parser a format reads through: it throws what {@code refusal} answers, and
     * the library's own throwing refusal stands for the library's own exceptions, whose messages it words best.
     */
    static <T> NumberRefusal<T> reading(ReadRefusal refusal) {
        if (refusal == READ) {
            return NumberRefusal.throwing();
        }
        return new NumberRefusal<>() {
            @Override
            public T syntax(CharSequence text, int begin, int end, Reason reason, int index) {
                throw refusal.syntax(text, begin, end, reason, index);
            }

            @Override
            public T constraint(CharSequence text, int begin, int end, Constraint constraint, int bound) {
                throw refusal.constraint(text, begin, end, constraint, bound);
            }

            @Override
            public T limit(CharSequence text, int begin, int end, Limit limit, long bound, int index) {
                throw refusal.limit(text, begin, end, limit, bound, index);
            }
        };
    }

    /**
     * As {@link #reading}, for a read of an integer narrower than a {@code long}, whose range a text past a
     * {@code long}'s is past too: its limit names the narrower range's end.
     */
    static NumberRefusal<Long> narrowing(ReadRefusal refusal, long least, long greatest) {
        NumberRefusal<Long> rest = reading(refusal);
        return new NumberRefusal<>() {
            @Override
            public Long syntax(CharSequence text, int begin, int end, Reason reason, int index) {
                return rest.syntax(text, begin, end, reason, index);
            }

            @Override
            public Long constraint(CharSequence text, int begin, int end, Constraint constraint, int bound) {
                return rest.constraint(text, begin, end, constraint, bound);
            }

            @Override
            public Long limit(CharSequence text, int begin, int end, Limit limit, long bound, int index) {
                throw refusal.limit(text, begin, end, limit, bound < 0 ? least : greatest, index);
            }
        };
    }

    /**
     * The constraints of the step alone, or null where it is unset, once the options are found to admit a value:
     * each within the size a parser's option has, and some value, a multiple of the step where one is set, above the
     * tighter lower bound and below the tighter upper. A lower bound and an exclusive one may both be set, and so may
     * two upper ones: each is judged, and refuses for itself.
     *
     * @throws IllegalArgumentException naming the options, as {@link NumberParser.Builder#build()} does
     */
    static NumberConstraints step(BigDecimal min, BigDecimal exclusiveMin, BigDecimal max, BigDecimal exclusiveMax,
            BigDecimal multipleOf) {
        NumberConstraints.of(min, null, max, null, null);
        NumberConstraints.of(null, exclusiveMin, null, exclusiveMax, null);
        boolean lowerExclusive = exclusiveMin != null && (min == null || exclusiveMin.compareTo(min) >= 0);
        boolean upperExclusive = exclusiveMax != null && (max == null || exclusiveMax.compareTo(max) <= 0);
        NumberConstraints.of(lowerExclusive ? null : min, lowerExclusive ? exclusiveMin : null,
                upperExclusive ? null : max, upperExclusive ? exclusiveMax : null, multipleOf);
        return multipleOf == null ? null : NumberConstraints.of(null, null, null, null, multipleOf);
    }

    /** Refuses a text of {@code codePoints}, as a read refuses its length, where the grammar's options do. */
    static void length(NumberGrammar grammar, WriteRefusal refusal, long codePoints) {
        if (codePoints < grammar.minLength) {
            throw refusal.constraint(Constraint.MIN_LENGTH, grammar.minLength);
        }
        if (codePoints > grammar.maxLength) {
            throw refusal.constraint(Constraint.MAX_LENGTH, grammar.maxLength);
        }
    }

    /** Refuses {@code text} as a read refuses it, its length first: what the grammar answers is the verdict. */
    static void asRead(NumberGrammar grammar, WriteRefusal refusal, String text) {
        int refused = grammar.refusal(Rule.NUMBER, text, 0, text.length());
        if (refused == NumberGrammar.TOO_SHORT || refused == NumberGrammar.TOO_LONG) {
            length(grammar, refusal, text.length());
        } else if (refused != NumberScanner.MATCH) {
            throw refusal.syntax(refused == text.length() ? Reason.END : Reason.CHARACTER, refused);
        }
    }

    /** Refuses {@code text}'s length, and its runs of digits, as a read of it does. */
    static void text(NumberGrammar grammar, WriteRefusal refusal, NumberText text) {
        length(grammar, refusal, text.length());
        if (!text.withinDigitBounds(grammar)) {
            asRead(grammar, refusal, text.toString());
        }
    }

    /** Refuses a special value's text as a read of it does: a grammar that reads none of its kind as syntax. */
    static void special(NumberGrammar grammar, WriteRefusal refusal, String text, boolean read) {
        if (read) {
            length(grammar, refusal, text.length());
        } else {
            asRead(grammar, refusal, text);
        }
    }

    static int length(CharSequence text) {
        return Objects.requireNonNull(text, "text").length();
    }
}
