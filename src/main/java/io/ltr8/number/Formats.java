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
 * What the formats share: a format's refusal as the library calls it, the library's own refusal, a refusal as the
 * refusal of a {@link NumberParser} a format reads through, and the judging of a text a write is to write, as a read of
 * it would judge it.
 */
final class Formats {

    /**
     * A format's refusal, of a read or of a write, bound to the format, as the parsers and the formats' own judging
     * call it: each format makes one of its own {@code ReadRefusal} and one of its {@code WriteRefusal}, which hand
     * each call on with the format, and a value's bound with its constraint. On a write the text is what the write was
     * given or would have appended, from 0; a write's length is handed none of it, and may be handed null.
     */
    interface Refusals {

        RuntimeException syntax(CharSequence text, int from, int to, Reason reason, int index);

        RuntimeException length(CharSequence text, int from, int to, Constraint constraint, long count, long bound);

        /** A constraint on the value: a bound or the step, which the format hands with its figure, or another. */
        RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint);

        RuntimeException limit(CharSequence text, int from, int to, Limit limit, long bound, int index);

        /**
         * A value outside {@code size}, the constraint {@link Constraint#SIZE}, of an integer format alone: the
         * library's own is its {@link NumberConstraintException} of the size's figure, and an integer format's refusal
         * hands it on with the format.
         */
        default RuntimeException size(CharSequence text, int from, int to, IntegerSize size) {
            return new NumberConstraintException(size);
        }

        /**
         * A value no text of the format spells, for {@code reason}, handed nothing of the value: of a float format's
         * writes alone. The library's own is its {@link NumberTextException}; a float format's write refusal hands it
         * on with the format.
         */
        default RuntimeException unwritable(NumberTextException.Reason reason) {
            return new NumberTextException(reason);
        }

        /**
         * Whether the refusal reads the text of a value it is handed: the library's own refusals read none, so that a
         * write spells no value for them, and a check none.
         */
        default boolean spells() {
            return true;
        }
    }

    /** The library's own exceptions, which hold nothing of the text: the refusal of a format given none. */
    static final Refusals THROWING = new Refusals() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, Reason reason, int index) {
            return new NumberSyntaxException(reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, Constraint constraint, long count,
                long bound) {
            return new NumberConstraintException(constraint, count, bound);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint) {
            return new NumberConstraintException(constraint, -1);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
            return new NumberLimitException(limit, bound, index);
        }

        @Override
        public boolean spells() {
            return false;
        }
    };

    private Formats() {
    }

    /**
     * {@code refusal} as the refusal of a parser a format reads through: it throws what {@code refusal} answers, and a
     * length broken through {@link Refusals#length}, of the range's code points. The library's own refusal stands for
     * the parser's own exceptions, whose messages it words best.
     */
    static <T> NumberRefusal<T> reading(Refusals refusal) {
        if (refusal == THROWING) {
            return NumberRefusal.throwing();
        }
        return new NumberRefusal<>() {
            @Override
            public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
                throw refusal.syntax(text, from, to, reason, index);
            }

            @Override
            public T constraint(CharSequence text, int from, int to, Constraint constraint, int bound) {
                if (constraint != Constraint.MIN_LENGTH && constraint != Constraint.MAX_LENGTH) {
                    throw refusal.constraint(text, from, to, constraint);
                }
                // A grammar refuses a text past maxLength before it reads it, so a MAX_LENGTH of a text within the
                // bound is of the integer's digits written out, which hand no count, by the owner's ruling.
                long count = codePoints(text, from, to);
                throw refusal.length(text, from, to, constraint,
                        constraint == Constraint.MAX_LENGTH && count <= bound ? -1 : count, bound);
            }

            @Override
            public T size(CharSequence text, int from, int to, IntegerSize size) {
                throw refusal.size(text, from, to, size);
            }

            @Override
            public T limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
                throw refusal.limit(text, from, to, limit, bound, index);
            }
        };
    }

    /** log10 2, by which a value's bits bound its digits. */
    private static final double LOG10_2 = Math.log10(2);
    /** Past the error of the doubles that bound a value's log10: 1e-7 at most, of a bit length of 2^31. */
    private static final double NEAR = 1e-6;

    /**
     * The code points of {@code value}'s text, its {@code toString()}, without the text: its digits and its sign. A
     * value too long for its text to be made is counted so, exactly.
     */
    static long characters(BigInteger value) {
        return digits(value.abs()) + (value.signum() < 0 ? 1 : 0);
    }

    /**
     * The decimal digits of {@code magnitude}, not negative. Of b bits it is from 2^(b-1) to 2^b, which bound its
     * digits; they settle them unless a power of ten, 10^k, lies between, and then its top 63 bits do, unless it lies
     * within about two parts in a million of 10^k, which a comparison settles.
     */
    static long digits(BigInteger magnitude) {
        int bits = magnitude.bitLength();
        if (bits < Long.SIZE) {
            return characters(magnitude.longValue());
        }
        long fewest = (long) Math.floor((bits - 1) * LOG10_2 - NEAR);
        long k = (long) Math.floor(bits * LOG10_2 + NEAR);
        if (fewest == k) {
            return k + 1;
        }
        int shift = bits - 63;
        double log = Math.log10(magnitude.shiftRight(shift).longValue()) + shift * LOG10_2;
        if (log < k - NEAR) {
            return k;
        }
        if (log > k + NEAR) {
            return k + 1;
        }
        return magnitude.compareTo(BigInteger.TEN.pow(Math.toIntExact(k))) >= 0 ? k + 1 : k;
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
    static NumberRefusal<Long> narrowing(Refusals refusal, long least, long greatest) {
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
            public Long size(CharSequence text, int from, int to, IntegerSize size) {
                return rest.size(text, from, to, size);
            }

            @Override
            public Long limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
                throw refusal.limit(text, from, to, limit, bound < 0 ? least : greatest, index);
            }
        };
    }

    /**
     * As {@link #narrowing}, for an unsigned read narrower than a {@code long}'s 64 bits: a text below 0 is past its
     * lower end, 0, and one past an unsigned {@code long}'s upper end, whose figure is -1, past {@code greatest}.
     */
    static NumberRefusal<Long> narrowingUnsigned(Refusals refusal, long greatest) {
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
            public Long size(CharSequence text, int from, int to, IntegerSize size) {
                return rest.size(text, from, to, size);
            }

            @Override
            public Long limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
                throw refusal.limit(text, from, to, limit, bound == 0 ? 0 : greatest, index);
            }
        };
    }

    /**
     * The constraints of the step alone, or null where it is unset, once the options are found to admit a value:
     * each within the size a parser's option has, no lower bound and exclusive one both set, nor two upper ones, and
     * some value, a multiple of the step where one is set, between the bounds.
     *
     * @throws IllegalArgumentException naming the options, as {@link NumberParser.Builder#build()} does
     */
    static NumberConstraints step(BigDecimal min, BigDecimal exclusiveMin, BigDecimal max, BigDecimal exclusiveMax,
            BigDecimal multipleOf) {
        NumberConstraints.of(min, exclusiveMin, max, exclusiveMax, multipleOf);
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
     * {@link #asRead} answered of a text of {@code count} code points that a write would append, other than
     * {@link NumberScanner#MATCH}: a syntax refusal is handed {@code text}, that text, and a length none of it. Where
     * the text is too long to be made, {@code count} is still its code points, exactly, and {@code text} is null.
     */
    static RuntimeException refused(NumberGrammar grammar, Refusals refusal, CharSequence text, int refused,
            long count) {
        if (NumberGrammar.isSyntax(refused, 0)) {
            return refusal.syntax(text, 0, text.length(), NumberGrammar.reason(refused, count),
                    NumberGrammar.index(refused, 0));
        }
        return refusal.length(null, 0, 0, length(refused), count, bound(grammar, refused));
    }

    /** As {@link #refused(NumberGrammar, Refusals, CharSequence, int, long)}, of a text made, spelled for syntax. */
    static RuntimeException refused(NumberGrammar grammar, Refusals refusal, NumberText text, int refused) {
        return refused(grammar, refusal, NumberGrammar.isSyntax(refused, 0) ? spelled(refusal, text) : null, refused,
                text.length());
    }

    /** The text of {@code text} as {@code refusal} is handed it: spelled where it reads it, and empty where not. */
    static CharSequence spelled(Refusals refusal, NumberText text) {
        return refusal.spells() ? text.toString() : "";
    }

    /** As {@link #spelled(Refusals, NumberText)}, of a {@code long}'s digits. */
    static CharSequence spelled(Refusals refusal, long value) {
        return refusal.spells() ? Long.toString(value) : "";
    }

    /** The exception {@code refusal} answers for a write of {@code text} whose value breaks {@code constraint}. */
    static RuntimeException constraint(Refusals refusal, CharSequence text, Constraint constraint) {
        return refusal.constraint(text, 0, text.length(), constraint);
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
     * syntax refusal at an index, or the length bound broken, of the range's code points.
     */
    static RuntimeException refuse(NumberGrammar grammar, Refusals refusal, CharSequence text, int from, int to,
            int refused) {
        if (NumberGrammar.isSyntax(refused, from)) {
            return refusal.syntax(text, from, to, NumberGrammar.reason(refused, to), NumberGrammar.index(refused, from));
        }
        return refusal.length(text, from, to, length(refused), codePoints(text, from, to), bound(grammar, refused));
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
            public T size(CharSequence text, int from, int to, IntegerSize size) {
                return value;
            }

            @Override
            public T limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
                return value;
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
        public Object size(CharSequence text, int from, int to, IntegerSize size) {
            throw REFUSED;
        }

        @Override
        public Object limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
            throw limit == Limit.RANGE ? PAST : REFUSED;
        }
    };

    /** The refusal of a check of a value: every kind answers {@link #REFUSED}, and no text is spelled for it. */
    static final Refusals QUIET = new Refusals() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, Reason reason, int index) {
            return REFUSED;
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, Constraint constraint, long count,
                long bound) {
            return REFUSED;
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint) {
            return REFUSED;
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, Limit limit, long bound, int index) {
            return REFUSED;
        }

        @Override
        public RuntimeException size(CharSequence text, int from, int to, IntegerSize size) {
            return REFUSED;
        }

        @Override
        public RuntimeException unwritable(NumberTextException.Reason reason) {
            return REFUSED;
        }

        @Override
        public boolean spells() {
            return false;
        }
    };

    /** The text {@code [from, to)} of {@code text}, as written: {@code text} itself where it is a whole String. */
    static String string(CharSequence text, int from, int to) {
        return text.subSequence(from, to).toString();
    }

    /**
     * What {@link #NO_FRACTION} and {@link #NO_COMPLEX} answer: no value, and no null, since a read holds every value
     * function's answer to that.
     */
    static final Object ADMITTED = new Object();

    /** A fraction's value that builds nothing, for a read of a fraction's text for its verdict alone. */
    static final RationalValue<Object> NO_FRACTION = new RationalValue<>() {
        @Override
        public Object of(BigInteger numerator, BigInteger denominator) {
            return ADMITTED;
        }

        @Override
        public Object of(long numerator, long denominator) {
            return ADMITTED;
        }
    };

    /** A complex number's value that builds nothing. */
    static final ComplexValue<Object> NO_COMPLEX = new ComplexValue<>() {
        @Override
        public Object of(BigDecimal real, BigDecimal imaginary) {
            return ADMITTED;
        }

        @Override
        public Object of(long real, long imaginary) {
            return ADMITTED;
        }
    };
}
