package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberGrammar.Rule;
import java.math.BigInteger;
import java.util.Objects;

/**
 * Reads a {@code rational}'s text to a {@link Rational}, its numerator and denominator as written, and writes one
 * back, under one set of options: from {@link #builder()}. Nothing is reduced or rounded, either way. Immutable, and
 * as safe to share between threads as the refusals it is built with; safe where it is given none.
 *
 * <p>{@link #readRational} reads {@code rational = [lead-sign] decimal-natural "/" denominator}, and what the
 * builder's switches add: a {@code +}, separators, and leading zeros, which reach the denominator too, a denominator
 * of zero still refused. A text of a length the options refuse is refused first, then one that is no
 * {@code rational}, as the grammar refuses it, and then a value the bounds or the step refuse. An integer with no
 * denominator is no {@code rational}, and is refused. A read gives the fraction as written: {@code 2/4} is
 * {@code 2/4}, which {@link Rational#equals} has equal to {@code 1/2}.
 *
 * <p>{@link #write} appends the numerator, a {@code -} before a negative one, a {@code /} and the denominator, as the
 * value holds them, so that a read gives back the same fields. It refuses where the read would refuse that text,
 * through the format's {@link WriteRefusal}, and the sink is then as it was: a text of a length the options refuse,
 * and a value the bounds or the step refuse. No other refusal can arise, since every {@link Rational} has a positive
 * denominator and a text of it is a {@code rational}.
 *
 * <p>The bounds and the step are {@link Rational}s, and are judged exactly, by cross-multiplication: a value is a
 * multiple of the step where the value divided by it is an integer.
 */
public final class RationalFormat {

    private final NumberGrammar grammar;
    private final Rational min;
    private final Rational exclusiveMin;
    private final Rational max;
    private final Rational exclusiveMax;
    private final Rational multipleOf;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;

    private RationalFormat(Builder builder, NumberGrammar grammar) {
        this.grammar = grammar;
        this.min = builder.min;
        this.exclusiveMin = builder.exclusiveMin;
        this.max = builder.max;
        this.exclusiveMax = builder.exclusiveMax;
        this.multipleOf = builder.multipleOf;
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
    }

    /** A builder of the hub's {@code rational}, every switch off, no bound and no step, and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    /** As {@link #readRational(CharSequence, int, int)}, of the whole of {@code text}. */
    public Rational readRational(CharSequence text) {
        return readRational(text, 0, Formats.length(text));
    }

    /**
     * The {@link Rational} {@code [begin, end)} of {@code text} names, its numerator and denominator as written.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link NumberParserException}, where the text is refused or its value is outside the bounds or the step
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public Rational readRational(CharSequence text, int begin, int end) {
        int refused = grammar.refusal(Rule.RATIONAL, text, begin, end);
        if (refused != NumberScanner.MATCH) {
            throw Formats.refuse(grammar, readRefusal, text, begin, end, refused);
        }
        boolean negative = NumberScanner.charAt(text, begin) == '-';
        int s = negative || NumberScanner.charAt(text, begin) == '+' ? begin + 1 : begin;
        int slash = s;
        while (NumberScanner.charAt(text, slash) != '/') {
            slash++;
        }
        Rational value = new Rational(Formats.integer(text, s, slash, negative),
                Formats.integer(text, slash + 1, end, false));
        Constraint broken = judge(value);
        if (broken != null) {
            throw readRefusal.constraint(text, begin, end, broken, -1);
        }
        return value;
    }

    /**
     * Appends {@code value}'s numerator, a {@code /} and its denominator to {@code sink}, which {@link #readRational}
     * reads back to the same numerator and denominator.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link NumberParserException}, where the read would refuse the text or the value
     * @throws NullPointerException if {@code sink} or {@code value} is null
     */
    public void write(StringBuilder sink, Rational value) {
        Objects.requireNonNull(sink, "sink");
        BigInteger numerator = value.numerator();
        BigInteger denominator = value.denominator();
        // Past 4 bits a digit of the bound, either part alone has more digits than the bound.
        if (numerator.bitLength() > 4L * grammar.maxLength || denominator.bitLength() > 4L * grammar.maxLength) {
            Formats.length(grammar, writeRefusal, Long.MAX_VALUE);
        }
        boolean small = numerator.bitLength() < Long.SIZE && denominator.bitLength() < Long.SIZE;
        long length = small ? digits(numerator.longValue()) + 1 + digits(denominator.longValue())
                : numerator.toString().length() + 1 + denominator.toString().length();
        Formats.length(grammar, writeRefusal, length);
        Constraint broken = judge(value);
        if (broken != null) {
            throw writeRefusal.constraint(broken, -1);
        }
        if (small) {
            sink.append(numerator.longValue()).append('/').append(denominator.longValue());
        } else {
            sink.append(numerator).append('/').append(denominator);
        }
    }

    /** The characters of {@code value}'s text, its sign included. */
    private static int digits(long value) {
        int digits = value < 0 ? 2 : 1;
        for (long rest = value / 10; rest != 0; rest /= 10) {
            digits++;
        }
        return digits;
    }

    private Constraint judge(Rational value) {
        if (min != null && value.compareTo(min) < 0) {
            return Constraint.MIN;
        }
        if (exclusiveMin != null && value.compareTo(exclusiveMin) <= 0) {
            return Constraint.EXCLUSIVE_MIN;
        }
        if (max != null && value.compareTo(max) > 0) {
            return Constraint.MAX;
        }
        if (exclusiveMax != null && value.compareTo(exclusiveMax) >= 0) {
            return Constraint.EXCLUSIVE_MAX;
        }
        return multipleOf != null && !isMultiple(value, multipleOf) ? Constraint.MULTIPLE_OF : null;
    }

    /** Whether {@code value} / {@code step} is an integer: a/b over c/d is a·d over b·c, both denominators positive. */
    private static boolean isMultiple(Rational value, Rational step) {
        BigInteger dividend = value.numerator().multiply(step.denominator());
        BigInteger divisor = value.denominator().multiply(step.numerator());
        return dividend.remainder(divisor).signum() == 0;
    }

    /**
     * The options of a {@link RationalFormat}, each off or unset until given, and its refusals, each the library's
     * until given; an option given twice is the second. {@code min} and {@code exclusiveMin} may both be set, and so
     * may {@code max} and {@code exclusiveMax}: each is judged, and a value that breaks one is refused for that one.
     */
    public static final class Builder {

        private boolean plusSign;
        private boolean separators;
        private boolean leadingZeros;
        private int minLength;
        private int maxLength = NumberGrammar.DEFAULT_MAX_LENGTH;
        private Rational min;
        private Rational exclusiveMin;
        private Rational max;
        private Rational exclusiveMax;
        private Rational multipleOf;
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /** As {@link NumberGrammar.Builder#allowPlusSign}. */
        public Builder allowPlusSign(boolean allow) {
            plusSign = allow;
            return this;
        }

        /** As {@link NumberGrammar.Builder#allowSeparators}, in the numerator and the denominator. */
        public Builder allowSeparators(boolean allow) {
            separators = allow;
            return this;
        }

        /**
         * As {@link NumberGrammar.Builder#allowLeadingZeros}, in the numerator and the denominator; a denominator of
         * zeros alone is still refused.
         */
        public Builder allowLeadingZeros(boolean allow) {
            leadingZeros = allow;
            return this;
        }

        /** As {@link NumberGrammar.Builder#minLength}. */
        public Builder minLength(int codePoints) {
            minLength = codePoints;
            return this;
        }

        /** As {@link NumberGrammar.Builder#maxLength}, 128 until given. */
        public Builder maxLength(int codePoints) {
            maxLength = codePoints;
            return this;
        }

        /** The least value admitted. */
        public Builder min(Rational min) {
            this.min = Objects.requireNonNull(min, "min");
            return this;
        }

        /** The value every value admitted is greater than. */
        public Builder exclusiveMin(Rational exclusiveMin) {
            this.exclusiveMin = Objects.requireNonNull(exclusiveMin, "exclusiveMin");
            return this;
        }

        /** The greatest value admitted. */
        public Builder max(Rational max) {
            this.max = Objects.requireNonNull(max, "max");
            return this;
        }

        /** The value every value admitted is less than. */
        public Builder exclusiveMax(Rational exclusiveMax) {
            this.exclusiveMax = Objects.requireNonNull(exclusiveMax, "exclusiveMax");
            return this;
        }

        /** Admits only an integer multiple of {@code multipleOf}, which is greater than zero. */
        public Builder multipleOf(Rational multipleOf) {
            this.multipleOf = Objects.requireNonNull(multipleOf, "multipleOf");
            return this;
        }

        /** What a read throws in place of a value it refuses. */
        public Builder readRefusal(ReadRefusal refusal) {
            readRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /** What a write throws in place of a value it refuses. */
        public Builder writeRefusal(WriteRefusal refusal) {
            writeRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /**
         * The format of these options and refusals.
         *
         * @throws IllegalArgumentException naming the options, where a grammar of them would not be built
         *         ({@link NumberGrammar.Builder#build()}), where a part of a bound or the step has more than 1,024
         *         digits, where {@code multipleOf} is not greater than zero, or where the options admit no value
         */
        public RationalFormat build() {
            NumberGrammar grammar = NumberGrammar.builder().allowPlusSign(plusSign).allowSeparators(separators)
                    .allowLeadingZeros(leadingZeros).minLength(minLength).maxLength(maxLength).build();
            for (Rational option : new Rational[] {min, exclusiveMin, max, exclusiveMax, multipleOf}) {
                if (option != null && (Formats.tooWide(option.numerator()) || Formats.tooWide(option.denominator()))) {
                    throw new IllegalArgumentException(option + " has a part of more than "
                            + NumberConstraints.MOST_DIGITS + " digits, and an option has at most that many");
                }
            }
            if (multipleOf != null && multipleOf.numerator().signum() <= 0) {
                throw new IllegalArgumentException("multipleOf " + multipleOf + " is not greater than zero, and a step "
                        + "is");
            }
            boolean lowerExclusive = exclusiveMin != null && (min == null || exclusiveMin.compareTo(min) >= 0);
            boolean upperExclusive = exclusiveMax != null && (max == null || exclusiveMax.compareTo(max) <= 0);
            Rational lower = lowerExclusive ? exclusiveMin : min;
            Rational upper = upperExclusive ? exclusiveMax : max;
            if (lower != null && upper != null) {
                int sign = lower.compareTo(upper);
                if (sign > 0 || sign == 0 && (lowerExclusive || upperExclusive)) {
                    throw new IllegalArgumentException("the bounds " + lower + " and " + upper
                            + " leave no value between them");
                }
                if (multipleOf != null) {
                    // The multiples k·step within the bounds: k from the least above lower to the greatest below upper.
                    BigInteger first = Formats.quotientFloor(lower, multipleOf).add(BigInteger.ONE);
                    if (!lowerExclusive && isMultiple(lower, multipleOf)) {
                        first = first.subtract(BigInteger.ONE);
                    }
                    BigInteger last = Formats.quotientFloor(upper, multipleOf);
                    if (upperExclusive && isMultiple(upper, multipleOf)) {
                        last = last.subtract(BigInteger.ONE);
                    }
                    if (first.compareTo(last) > 0) {
                        throw new IllegalArgumentException("the bounds " + lower + " and " + upper
                                + " leave no multiple of multipleOf " + multipleOf + " between them");
                    }
                }
            }
            return new RationalFormat(this, grammar);
        }
    }
}
