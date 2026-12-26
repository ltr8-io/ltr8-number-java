package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberGrammar.Rule;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * What the formats share: the refusals they are given where none is, a read refusal as the refusal of a
 * {@link NumberParser} they read through, and the judging of a text a write is to write, as a read of it would judge
 * it.
 */
final class Formats {

    static final ReadRefusal READ = new ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, NumberFormat format, Reason reason,
                int index) {
            return new NumberSyntaxException(reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, NumberFormat format, Constraint constraint,
                long count, long bound) {
            return new NumberConstraintException(constraint, (int) bound);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, NumberFormat format,
                Constraint constraint) {
            return new NumberConstraintException(constraint, -1);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, NumberFormat format, Limit limit, long bound,
                int index) {
            return new NumberLimitException(limit, bound, index);
        }
    };

    static final WriteRefusal WRITE = new Kinds() {
        @Override
        RuntimeException syntaxOf(NumberFormat format, Reason reason, int index) {
            return new NumberSyntaxException(reason, index);
        }

        @Override
        RuntimeException lengthOf(NumberFormat format, Constraint constraint, long count, long bound) {
            return new NumberConstraintException(constraint, (int) bound);
        }

        @Override
        RuntimeException constraintOf(NumberFormat format, Constraint constraint) {
            return new NumberConstraintException(constraint, -1);
        }

        @Override
        RuntimeException limitOf(NumberFormat format, Limit limit, long bound, int index) {
            return new NumberLimitException(limit, bound, index);
        }
    };

    /**
     * A write refusal of the library's own, which answers alike whatever value it is handed: each of its methods hands
     * the format, the kind and the figures to one of four.
     */
    abstract static class Kinds implements WriteRefusal {

        abstract RuntimeException syntaxOf(NumberFormat format, Reason reason, int index);

        abstract RuntimeException lengthOf(NumberFormat format, Constraint constraint, long count, long bound);

        abstract RuntimeException constraintOf(NumberFormat format, Constraint constraint);

        abstract RuntimeException limitOf(NumberFormat format, Limit limit, long bound, int index);

        @Override
        public RuntimeException syntax(long value, NumberFormat format, Reason reason, int index) {
            return syntaxOf(format, reason, index);
        }

        @Override
        public RuntimeException syntax(double value, NumberFormat format, Reason reason, int index) {
            return syntaxOf(format, reason, index);
        }

        @Override
        public RuntimeException syntax(Number value, NumberFormat format, Reason reason, int index) {
            return syntaxOf(format, reason, index);
        }

        @Override
        public RuntimeException syntax(long first, long second, NumberFormat format, Reason reason, int index) {
            return syntaxOf(format, reason, index);
        }

        @Override
        public RuntimeException syntax(Number first, Number second, NumberFormat format, Reason reason, int index) {
            return syntaxOf(format, reason, index);
        }

        @Override
        public RuntimeException syntax(CharSequence text, NumberFormat format, Reason reason, int index) {
            return syntaxOf(format, reason, index);
        }

        @Override
        public RuntimeException length(long value, NumberFormat format, Constraint constraint, long count, long bound) {
            return lengthOf(format, constraint, count, bound);
        }

        @Override
        public RuntimeException length(double value, NumberFormat format, Constraint constraint, long count, long bound) {
            return lengthOf(format, constraint, count, bound);
        }

        @Override
        public RuntimeException length(Number value, NumberFormat format, Constraint constraint, long count, long bound) {
            return lengthOf(format, constraint, count, bound);
        }

        @Override
        public RuntimeException length(long first, long second, NumberFormat format, Constraint constraint, long count,
                long bound) {
            return lengthOf(format, constraint, count, bound);
        }

        @Override
        public RuntimeException length(Number first, Number second, NumberFormat format, Constraint constraint, long count,
                long bound) {
            return lengthOf(format, constraint, count, bound);
        }

        @Override
        public RuntimeException length(CharSequence text, NumberFormat format, Constraint constraint, long count,
                long bound) {
            return lengthOf(format, constraint, count, bound);
        }

        @Override
        public RuntimeException constraint(long value, NumberFormat format, Constraint constraint) {
            return constraintOf(format, constraint);
        }

        @Override
        public RuntimeException constraint(double value, NumberFormat format, Constraint constraint) {
            return constraintOf(format, constraint);
        }

        @Override
        public RuntimeException constraint(Number value, NumberFormat format, Constraint constraint) {
            return constraintOf(format, constraint);
        }

        @Override
        public RuntimeException constraint(long first, long second, NumberFormat format, Constraint constraint) {
            return constraintOf(format, constraint);
        }

        @Override
        public RuntimeException constraint(Number first, Number second, NumberFormat format, Constraint constraint) {
            return constraintOf(format, constraint);
        }

        @Override
        public RuntimeException constraint(CharSequence text, NumberFormat format, Constraint constraint) {
            return constraintOf(format, constraint);
        }

        @Override
        public RuntimeException limit(double value, NumberFormat format, Limit limit, long bound, int index) {
            return limitOf(format, limit, bound, index);
        }

        @Override
        public RuntimeException limit(Number value, NumberFormat format, Limit limit, long bound, int index) {
            return limitOf(format, limit, bound, index);
        }

        @Override
        public RuntimeException limit(Number first, Number second, NumberFormat format, Limit limit, long bound, int index) {
            return limitOf(format, limit, bound, index);
        }

        @Override
        public RuntimeException limit(CharSequence text, NumberFormat format, Limit limit, long bound, int index) {
            return limitOf(format, limit, bound, index);
        }
    }

    private Formats() {
    }

    /**
     * {@code refusal} as the refusal of a parser {@code format} reads through: it throws what {@code refusal} answers,
     * handed the format, and a length broken through {@link ReadRefusal#length}. The library's own throwing refusal
     * stands for the library's own exceptions, whose messages it words best.
     */
    static <T> NumberRefusal<T> reading(NumberFormat format, ReadRefusal refusal) {
        if (refusal == READ) {
            return NumberRefusal.throwing();
        }
        return new NumberRefusal<>() {
            @Override
            public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw refusal.syntax(text, from, to, format, reason, index);
            }

            @Override
            public T constraint(CharSequence text, int from, int to, Constraint constraint, int bound) {
                throw broken(refusal, format, text, from, to, constraint, bound);
            }

            @Override
            public T limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
                throw refusal.limit(text, from, to, format, limit, bound, index);
            }
        };
    }

    /** What {@code refusal} answers for {@code constraint}, which a parser gives: a length through its own method. */
    private static RuntimeException broken(ReadRefusal refusal, NumberFormat format, CharSequence text, int from,
            int to, Constraint constraint, long bound) {
        return constraint == Constraint.MIN_LENGTH || constraint == Constraint.MAX_LENGTH
                ? refusal.length(text, from, to, format, constraint, codePoints(text, from, to), bound)
                : refusal.constraint(text, from, to, format, constraint);
    }

    /**
     * The fewest code points the text of {@code value} has, for a value too long for its text to be made: its digits,
     * which its bit length bounds below, and its sign. Past 4 bits a digit of a bound, it is past the bound.
     */
    static long fewest(BigInteger value) {
        // A value of b bits is at least 2^(b-1), of at least floor((b - 1) log10 2) + 1 digits; the factor is below it.
        return (long) ((value.bitLength() - 1) * 0.30102999) + 1 + (value.signum() < 0 ? 1 : 0);
    }

    /** As {@link #fewest(BigInteger)}, of a decimal: its digits and its sign. */
    static long fewest(BigDecimal value) {
        return value.precision() + (value.signum() < 0 ? 1 : 0);
    }

    /** A length {@code option} in force: as given, else {@code unset}. */
    static long inForce(Long option, long unset) {
        return option == null ? unset : option;
    }

    /** {@code option} as an accessor answers it: empty where it was not given. */
    static OptionalLong given(Long option) {
        return option == null ? OptionalLong.empty() : OptionalLong.of(option);
    }

    /**
     * {@code option} as a grammar's builder takes it, {@code unset} where it was not given: a figure past an
     * {@code int}'s range is held at the range's end, which the builder refuses as it refuses any figure past its
     * bound.
     */
    static int figure(Long option, int unset) {
        if (option == null) {
            return unset;
        }
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, option));
    }

    /** The code points of {@code [from, to)} of {@code text}. */
    static long codePoints(CharSequence text, int from, int to) {
        return Character.codePointCount(text, from, to);
    }

    /**
     * As {@link #reading}, for a read of an integer narrower than a {@code long}, whose range a text past a
     * {@code long}'s is past too: its limit names the narrower range's end.
     */
    static NumberRefusal<Long> narrowing(NumberFormat format, ReadRefusal refusal, long least, long greatest) {
        NumberRefusal<Long> rest = reading(format, refusal);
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
                throw refusal.limit(text, from, to, format, limit, bound < 0 ? least : greatest, index);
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

    /**
     * What a read refuses a text of {@code codePoints} for, as {@link NumberGrammar#refusal} answers it:
     * {@link NumberGrammar#TOO_SHORT} or {@link NumberGrammar#TOO_LONG} where the grammar's options refuse its length,
     * and {@link NumberScanner#MATCH} where they do not. A write hands what it answers to a {@code refused} of its own.
     */
    static int length(NumberGrammar grammar, long codePoints) {
        if (codePoints < grammar.minLength) {
            return NumberGrammar.TOO_SHORT;
        }
        return codePoints > grammar.maxLength ? NumberGrammar.TOO_LONG : NumberScanner.MATCH;
    }

    /** What a read refuses {@code text} for, as {@link #length(NumberGrammar, long)} answers, its length first. */
    static int asRead(NumberGrammar grammar, String text) {
        int refused = grammar.refusal(Rule.NUMBER, text, 0, text.length());
        if (refused == NumberGrammar.TOO_SHORT || refused == NumberGrammar.TOO_LONG) {
            return length(grammar, text.length());
        }
        return refused;
    }

    /** What a read refuses {@code text}'s length, and its runs of digits, for, as {@link #asRead} answers. */
    static int text(NumberGrammar grammar, NumberText text) {
        int refused = length(grammar, text.length());
        if (refused == NumberScanner.MATCH && !text.withinDigitBounds(grammar)) {
            return asRead(grammar, text.toString());
        }
        return refused;
    }

    /** What a read refuses a special value's text for: a grammar that reads none of its kind refuses it as syntax. */
    static int special(NumberGrammar grammar, String text, boolean read) {
        return read ? length(grammar, text.length()) : asRead(grammar, text);
    }

    /**
     * The exception {@code refusal} answers for {@code refused}, what {@link #length(NumberGrammar, long)} or
     * {@link #asRead} answered of a text of {@code count} code points that a write of {@code value} by {@code format}
     * would write, other than {@link NumberScanner#MATCH}: it is handed the value. Where the text is too long to be
     * made, {@code count} is the fewest code points it would have, which is past the bound. There is one for each shape
     * of value a write hands its refusal.
     */
    static RuntimeException refused(NumberGrammar grammar, WriteRefusal refusal, NumberFormat format, long value,
            int refused, long count) {
        return isSyntax(refused) ? refusal.syntax(value, format, reason(refused, count), index(refused))
                : refusal.length(value, format, length(refused), count, bound(grammar, refused));
    }

    /** As {@link #refused(NumberGrammar, WriteRefusal, NumberFormat, long, int, long)}, of a {@code double}. */
    static RuntimeException refused(NumberGrammar grammar, WriteRefusal refusal, NumberFormat format, double value,
            int refused, long count) {
        return isSyntax(refused) ? refusal.syntax(value, format, reason(refused, count), index(refused))
                : refusal.length(value, format, length(refused), count, bound(grammar, refused));
    }

    /**
     * As {@link #refused(NumberGrammar, WriteRefusal, NumberFormat, long, int, long)}, of a {@code BigInteger} or a
     * {@code BigDecimal}.
     */
    static RuntimeException refused(NumberGrammar grammar, WriteRefusal refusal, NumberFormat format, Number value,
            int refused, long count) {
        return isSyntax(refused) ? refusal.syntax(value, format, reason(refused, count), index(refused))
                : refusal.length(value, format, length(refused), count, bound(grammar, refused));
    }

    /** As {@link #refused(NumberGrammar, WriteRefusal, NumberFormat, long, int, long)}, of two {@code long} parts. */
    static RuntimeException refused(NumberGrammar grammar, WriteRefusal refusal, NumberFormat format, long first,
            long second,
            int refused, long count) {
        return isSyntax(refused) ? refusal.syntax(first, second, format, reason(refused, count), index(refused))
                : refusal.length(first, second, format, length(refused), count, bound(grammar, refused));
    }

    /** As {@link #refused(NumberGrammar, WriteRefusal, NumberFormat, long, int, long)}, of two parts. */
    static RuntimeException refused(NumberGrammar grammar, WriteRefusal refusal, NumberFormat format, Number first,
            Number second,
            int refused, long count) {
        return isSyntax(refused) ? refusal.syntax(first, second, format, reason(refused, count), index(refused))
                : refusal.length(first, second, format, length(refused), count, bound(grammar, refused));
    }

    /** Whether {@code refused}, of a text a write would write, is a syntax refusal and not its length's. */
    private static boolean isSyntax(int refused) {
        return NumberGrammar.isSyntax(refused, 0);
    }

    /** The reason of {@code refused}, a syntax refusal of a text of {@code count} characters. */
    private static Reason reason(int refused, long count) {
        return NumberGrammar.reason(refused, count);
    }

    /** The index of {@code refused}, a syntax refusal, from the start of the text. */
    private static int index(int refused) {
        return NumberGrammar.index(refused, 0);
    }

    /** The constraint of {@code refused}, a refusal of the text's length. */
    private static Constraint length(int refused) {
        return refused == NumberGrammar.TOO_SHORT ? Constraint.MIN_LENGTH : Constraint.MAX_LENGTH;
    }

    /** The bound of {@code refused}, a refusal of the text's length: the option in force it broke. */
    private static long bound(NumberGrammar grammar, int refused) {
        return refused == NumberGrammar.TOO_SHORT ? grammar.minLength : grammar.maxLength;
    }

    /**
     * The exception {@code refusal} answers for what {@link NumberGrammar#refusal} found of {@code [from, to)}: a
     * syntax refusal at an index, or the length bound broken.
     */
    static RuntimeException refuse(NumberGrammar grammar, ReadRefusal refusal, NumberFormat format, CharSequence text,
            int from, int to, int refused) {
        if (NumberGrammar.isSyntax(refused, from)) {
            return refusal.syntax(text, from, to, format, NumberGrammar.reason(refused, to),
                    NumberGrammar.index(refused, from));
        }
        return refusal.length(text, from, to, format, length(refused), codePoints(text, from, to),
                bound(grammar, refused));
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
     * A read's refusal for a {@code String} a write was given, read by the same format: each refusal is handed the
     * text, through the methods of {@link WriteRefusal} that take it, and an index into it.
     */
    static ReadRefusal asWrittenText(WriteRefusal refusal) {
        return new ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, NumberFormat format, Reason reason,
                    int index) {
                return refusal.syntax(text, format, reason, index);
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, NumberFormat format,
                    Constraint constraint, long count, long bound) {
                return refusal.length(text, format, constraint, count, bound);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, NumberFormat format,
                    Constraint constraint) {
                return refusal.constraint(text, format, constraint);
            }

            @Override
            public RuntimeException limit(CharSequence text, int from, int to, NumberFormat format, Limit limit,
                    long bound, int index) {
                return refusal.limit(text, format, limit, bound, index);
            }
        };
    }

    /**
     * What a check throws inside a format, in place of a refusal: one exception, made once, of no stack trace, so that
     * a check allocates nothing for it, refused or not. Nothing holds what was refused.
     */
    static final class Refused extends RuntimeException {

        private Refused() {
            super(null, null, false, false);
        }
    }

    /** The one {@link Refused} of a refusal. */
    static final Refused REFUSED = new Refused();

    /** The one {@link Refused} of a {@code long} read of a text past a {@code long}'s range, which a wider read reads. */
    static final Refused PAST = new Refused();

    /**
     * The refusal of a check's parser: it throws {@link #REFUSED}, or {@link #PAST} for a text past the range of the
     * type read, and so reports the verdict apart from the value, in one scan of the text, with no sentinel value to
     * tell from a value read and nothing allocated.
     */
    @SuppressWarnings("unchecked")
    static <T> NumberRefusal<T> checking() {
        return (NumberRefusal<T>) CHECKING;
    }

    private static final NumberRefusal<Object> CHECKING = new NumberRefusal<>() {
        @Override
        public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
            throw REFUSED;
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, Constraint constraint, int bound) {
            throw REFUSED;
        }

        @Override
        public Object limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
            throw limit == Limit.RANGE ? PAST : REFUSED;
        }
    };

    /** The write refusal of a check of a value: every kind answers {@link #REFUSED}. */
    static final WriteRefusal QUIET = new Kinds() {
        @Override
        RuntimeException syntaxOf(NumberFormat format, Reason reason, int index) {
            return REFUSED;
        }

        @Override
        RuntimeException lengthOf(NumberFormat format, Constraint constraint, long count, long bound) {
            return REFUSED;
        }

        @Override
        RuntimeException constraintOf(NumberFormat format, Constraint constraint) {
            return REFUSED;
        }

        @Override
        RuntimeException limitOf(NumberFormat format, Limit limit, long bound, int index) {
            return REFUSED;
        }
    };

    /**
     * A read's refusal that answers what {@code refusal} answers for the same fault in a text a write of two parts has
     * made, by a read of the whole of it: each refusal is handed the parts, and the index, into that text.
     */
    static ReadRefusal asWritten(WriteRefusal refusal, Number first, Number second) {
        return new ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, NumberFormat format, Reason reason,
                    int index) {
                return refusal.syntax(first, second, format, reason, index);
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, NumberFormat format,
                    Constraint constraint, long count, long bound) {
                return refusal.length(first, second, format, constraint, count, bound);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, NumberFormat format,
                    Constraint constraint) {
                return refusal.constraint(first, second, format, constraint);
            }

            @Override
            public RuntimeException limit(CharSequence text, int from, int to, NumberFormat format, Limit limit,
                    long bound, int index) {
                return refusal.limit(first, second, format, limit, bound, index);
            }
        };
    }

    /** {@link #QUIET} as a read's refusal, for a write that judges the text it made by a read of it. */
    static final ReadRefusal QUIET_READ = asWritten(QUIET, null, null);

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
