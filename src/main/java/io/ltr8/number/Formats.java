package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberGrammar.Rule;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Objects;
import java.util.Optional;

/**
 * What the formats share: the refusals they are given where none is, a read refusal as the refusal of a
 * {@link NumberParser} they read through, and the judging of a text a write is to write, as a read of it would judge
 * it.
 */
final class Formats {

    static final ReadRefusal READ = new ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, Reason reason, int index) {
            return new NumberSyntaxException(reason, index);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint, int bound) {
            return new NumberConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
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
            public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw refusal.syntax(text, from, to, reason, index);
            }

            @Override
            public T constraint(CharSequence text, int from, int to, Constraint constraint, int bound) {
                throw refusal.constraint(text, from, to, constraint, bound);
            }

            @Override
            public T limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
                throw refusal.limit(text, from, to, limit, bound, index);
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
            public Long syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return rest.syntax(text, from, to, reason, index);
            }

            @Override
            public Long constraint(CharSequence text, int from, int to, Constraint constraint, int bound) {
                return rest.constraint(text, from, to, constraint, bound);
            }

            @Override
            public Long limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
                throw refusal.limit(text, from, to, limit, bound < 0 ? least : greatest, index);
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

    /**
     * The exception {@code refusal} answers for what {@link NumberGrammar#refusal} found of {@code [from, to)}: a
     * syntax refusal at an index, or the length bound broken.
     */
    static RuntimeException refuse(NumberGrammar grammar, ReadRefusal refusal, CharSequence text, int from, int to,
            int refused) {
        if (refused >= from) {
            return refusal.syntax(text, from, to, refused == to ? Reason.END : Reason.CHARACTER, refused);
        }
        return refused == NumberGrammar.TOO_SHORT
                ? refusal.constraint(text, from, to, Constraint.MIN_LENGTH, grammar.minLength)
                : refusal.constraint(text, from, to, Constraint.MAX_LENGTH, grammar.maxLength);
    }

    /**
     * The integer of the decimal digits {@code [from, to)}, which a grammar has read, separators skipped: of a
     * {@code long} where 18 digits or fewer, so that only the {@link BigInteger} is made; negated where
     * {@code negative}.
     */
    static BigInteger integer(CharSequence text, int from, int to, boolean negative) {
        if (to - from <= 18) {
            long value = 0;
            for (int i = from; i < to; i++) {
                char c = NumberScanner.charAt(text, i);
                if (c != '_') {
                    value = value * 10 + (c - '0');
                }
            }
            return BigInteger.valueOf(negative ? -value : value);
        }
        StringBuilder digits = new StringBuilder(to - from + 1);
        if (negative) {
            digits.append('-');
        }
        for (int i = from; i < to; i++) {
            char c = NumberScanner.charAt(text, i);
            if (c != '_') {
                digits.append(c);
            }
        }
        return new BigInteger(digits.toString());
    }

    /**
     * The negated value of the decimal digits {@code [from, to)}, which a grammar has read, separators skipped, or 1
     * where it is past a {@code long}'s: negated, so that {@link Long#MIN_VALUE}'s magnitude is held too.
     */
    static long negatedDigits(CharSequence text, int from, int to) {
        long value = 0;
        for (int i = from; i < to; i++) {
            char c = NumberScanner.charAt(text, i);
            if (c != '_') {
                int digit = c - '0';
                if (value < (Long.MIN_VALUE + digit) / 10) {
                    return 1;
                }
                value = value * 10 - digit;
            }
        }
        return value;
    }

    /** The characters of {@code value}'s text, its sign included. */
    static int characters(long value) {
        int characters = value < 0 ? 2 : 1;
        for (long rest = value / 10; rest != 0; rest /= 10) {
            characters++;
        }
        return characters;
    }

    /** Whether {@code option} has more digits than an option may: {@value NumberConstraints#MOST_DIGITS}. */
    static boolean tooWide(BigInteger option) {
        // 10^1024 needs 3,402 bits: a value of fewer has 1,024 digits or fewer.
        return option.bitLength() > 3_401 && option.abs().toString().length() > NumberConstraints.MOST_DIGITS;
    }

    /** The floor of {@code a} / {@code b}, {@code b} greater than zero. */
    static BigInteger quotientFloor(Rational a, Rational b) {
        BigInteger[] qr = a.numerator().multiply(b.denominator()).divideAndRemainder(
                a.denominator().multiply(b.numerator()));
        return qr[1].signum() < 0 ? qr[0].subtract(BigInteger.ONE) : qr[0];
    }

    static int length(CharSequence text) {
        return Objects.requireNonNull(text, "text").length();
    }

    /** What a format's private read answers, where it is given no refusal, for a text its read would refuse. */
    static final Object FAULT = new Object();

    /**
     * A refusal that answers {@code value} for every fault, and throws nothing: the refusal of a parser that a check
     * and a try read go through, so that a text refused makes no exception.
     */
    static <T> NumberRefusal<T> answering(T value) {
        return new NumberRefusal<>() {
            @Override
            public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return value;
            }

            @Override
            public T constraint(CharSequence text, int from, int to, Constraint constraint, int bound) {
                return value;
            }

            @Override
            public T limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
                return value;
            }
        };
    }

    /**
     * As {@link #asWritten}, of a {@code String} a write was given: each refusal is handed the text, through the
     * methods of {@link WriteRefusal} that take it.
     */
    static ReadRefusal asWrittenText(WriteRefusal refusal) {
        return new ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return refusal.syntax(text, reason, index - from);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint,
                    int bound) {
                return refusal.constraint(text, constraint, bound);
            }

            @Override
            public RuntimeException limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
                return refusal.limit(text, limit, bound);
            }
        };
    }

    /**
     * What a check of a value with no text throws inside a format, in place of a refusal: one made for each kind, of
     * no stack trace, which holds the answer the check gives, so that a check allocates nothing, refused or not.
     */
    static final class Violation extends RuntimeException {

        final Optional<Enum<?>> kind;

        private Violation(Enum<?> kind) {
            super(null, null, false, false);
            this.kind = Optional.of(kind);
        }

        private static Violation[] each(Enum<?>[] kinds) {
            Violation[] each = new Violation[kinds.length];
            for (int i = 0; i < kinds.length; i++) {
                each[i] = new Violation(kinds[i]);
            }
            return each;
        }
    }

    private static final Violation[] REASONS = Violation.each(Reason.values());
    private static final Violation[] CONSTRAINTS = Violation.each(Constraint.values());
    private static final Violation[] LIMITS = Violation.each(Limit.values());

    /** The write refusal of a check of a value: each kind answers its {@link Violation}. */
    static final WriteRefusal QUIET = new WriteRefusal() {
        @Override
        public RuntimeException syntax(Reason reason, int index) {
            return REASONS[reason.ordinal()];
        }

        @Override
        public RuntimeException constraint(Constraint constraint, int bound) {
            return CONSTRAINTS[constraint.ordinal()];
        }

        @Override
        public RuntimeException limit(Limit limit, long bound) {
            return LIMITS[limit.ordinal()];
        }
    };

    /** {@link #QUIET} as a read's refusal, for a write that judges the text it made by a read of it. */
    static final ReadRefusal QUIET_READ = asWritten(QUIET);

    /**
     * A read's refusal that answers what {@code refusal} answers for the same fault in a text to be written: the
     * judging of a {@code String} a write is given, by the same read, and of a text a write has made. The index counts
     * from the start of the text.
     */
    static ReadRefusal asWritten(WriteRefusal refusal) {
        return new ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return refusal.syntax(reason, index - from);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint,
                    int bound) {
                return refusal.constraint(constraint, bound);
            }

            @Override
            public RuntimeException limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
                return refusal.limit(limit, bound);
            }
        };
    }

    /** The text {@code [from, to)} of {@code text}, as written: {@code text} itself where it is a whole String. */
    static String string(CharSequence text, int from, int to) {
        return text.subSequence(from, to).toString();
    }

    /** A fraction's value that builds nothing, for a read of a fraction's text for its verdict alone. */
    static final RationalValue<Object> NO_FRACTION = new RationalValue<>() {
        @Override
        public Object of(BigInteger numerator, BigInteger denominator) {
            return null;
        }

        @Override
        public Object of(long numerator, long denominator) {
            return null;
        }
    };

    /** A complex number's value that builds nothing. */
    static final ComplexValue<Object> NO_COMPLEX = new ComplexValue<>() {
        @Override
        public Object of(BigDecimal real, BigDecimal imaginary) {
            return null;
        }

        @Override
        public Object of(long real, long imaginary) {
            return null;
        }
    };
}
