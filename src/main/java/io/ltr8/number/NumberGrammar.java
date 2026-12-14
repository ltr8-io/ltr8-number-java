package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigInteger;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * A number grammar: five switches over one ABNF, each off by default, two options on a text's length, and the entry
 * points that read a text in full against it. From {@link #builder()}, or {@link #JSON}. Immutable, and safe to share
 * between threads.
 *
 * <pre>
 * number          = special-value / based-integer / float / integer
 * lead-sign       = "+" / "-"                         ; "+" only with allowPlusSign
 * sign            = "+" / "-"
 * sep             = "_"                               ; only with allowSeparators
 * digits          = DIGIT *( [sep] DIGIT )
 * decimal-natural = "0" / ( nonzero-digit *( [sep] DIGIT ) )
 * nonzero-digit   = %x31-39
 * integer         = [lead-sign] decimal-natural
 * based-integer   = [lead-sign] ( "0x" hex-digits / "0o" octal-digits / "0b" binary-digits )
 *                                                     ; only with allowRadixPrefixes
 * hex-digits      = HEXDIG *( [sep] HEXDIG )
 * octal-digits    = ODIGIT *( [sep] ODIGIT )
 * binary-digits   = BDIGIT *( [sep] BDIGIT )
 * float           = [lead-sign] decimal-float
 * decimal-float   = decimal-natural "." digits [ exponent ]
 *                 / "." digits [ exponent ]           ; only with allowLeadingPoint
 *                 / decimal-natural exponent
 * exponent        = ( "e" / "E" ) [sign] digits
 * special-value   = [lead-sign] infinity / ".nan"     ; only with allowSpecialValues
 * infinity        = ".inf" / ".infinity"
 *
 * rational        = [lead-sign] decimal-natural "/" denominator
 * denominator     = nonzero-digit *( [sep] DIGIT )
 * hex-float       = [lead-sign] "0x" hex-digits [ "." hex-digits ] hex-exponent
 *                 / [lead-sign] "0x" "." hex-digits hex-exponent
 * hex-exponent    = ( "p" / "P" ) [sign] digits
 * complex         = [lead-sign] magnitude sign magnitude imag-unit
 *                 / [lead-sign] magnitude imag-unit
 * magnitude       = decimal-natural [ "." digits ] [ exponent ]
 *                 / "." digits [ exponent ]           ; only with allowLeadingPoint
 * imag-unit       = "i" / "j"
 *
 * DIGIT = %x30-39    ODIGIT = %x30-37    BDIGIT = "0" / "1"    HEXDIG = DIGIT / %x41-46 / %x61-66
 * </pre>
 *
 * <p>A quoted string matches its exact characters, not case-insensitively as RFC 5234 has it: the radix prefixes and
 * the special values are lowercase only, and {@code e}/{@code E} and {@code p}/{@code P} are each written out. With
 * every switch off, {@code number} is RFC 8259 §6's.
 *
 * <p>{@code parse}, {@code tryParse} and {@code isValid} read {@code number}; the {@code Rational}, {@code Complex}
 * and {@code HexFloat} entry points each read their own production, which {@code number} never matches, and
 * {@code parseBinary32} reads {@code number / hex-float}. Every entry
 * point but {@link #scan} reads the whole text or range: a text that stops short of the end is no match, which is what
 * makes {@code 3e} no number rather than a broken float. A {@code parse} refuses with the first character no text of
 * the production continues with, or the end where the text stops short ({@link NumberSyntaxException}).
 *
 * <p><b>A text of more than {@value #DEFAULT_MAX_LENGTH} UTF-8 bytes is refused for its length</b> by every entry point
 * but {@code scan}, unless {@link Builder#maxLength} sets another limit, of {@value #GREATEST_MAX_LENGTH} at most. The limit
 * is this library's own and no standard's. It is of the whole text, or of the range alone, and a lone surrogate, which has
 * no UTF-8, counts three: a text past it is refused with a {@link NumberConstraintException}
 * naming {@link NumberConstraintException.Constraint#MAX_LENGTH}, whether or not it is a number, and never with a
 * {@link NumberSyntaxException}. {@link Builder#minLength} refuses a text in the same way, where a caller sets it. Each
 * limits the text and not the value: {@code 1e999} is five bytes.
 *
 * <p>Text is read in place, by index, from any {@link CharSequence}, whole or as a range {@code [begin, end)}. It must
 * not change during a call, and nothing retains it after the call returns.
 */
public final class NumberGrammar {

    /** {@link Builder#maxLength}'s default. */
    static final int DEFAULT_MAX_LENGTH = 128;

    /** The greatest {@link Builder#maxLength}. */
    static final int GREATEST_MAX_LENGTH = 1_024;

    /** What {@link #refusal} answers for a text whose length an option refuses. */
    static final int LENGTH = -2;

    /**
     * RFC 8259 §6's {@code number}, in a text of {@value #DEFAULT_MAX_LENGTH} bytes or fewer: every switch off
     * and the default limit. {@link #builder()} builds the same grammar under another limit.
     */
    public static final NumberGrammar JSON = builder().build();

    final boolean plusSign;
    final boolean leadingPoint;
    final boolean separators;
    final boolean radixPrefixes;
    final boolean specialValues;
    private final int minLength;
    /** The most UTF-8 bytes of a text, and the most digits of an integer read from a decimal. */
    final int maxLength;

    private NumberGrammar(Builder builder) {
        this.plusSign = builder.plusSign;
        this.leadingPoint = builder.leadingPoint;
        this.separators = builder.separators;
        this.radixPrefixes = builder.radixPrefixes;
        this.specialValues = builder.specialValues;
        this.minLength = builder.minLength;
        this.maxLength = builder.maxLength;
    }

    /** A builder with every switch off and a limit of {@value #DEFAULT_MAX_LENGTH} bytes. */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * The {@code number} {@code text} is.
     *
     * @throws NumberSyntaxException if it is none, with {@link NumberSyntaxException.Reason#CHARACTER} or
     *         {@link NumberSyntaxException.Reason#END}
     * @throws NumberConstraintException if an option refuses its length
     */
    public NumberForm parse(CharSequence text) {
        return parse(text, 0, length(text));
    }

    /**
     * The {@code number} {@code [begin, end)} of {@code text} is.
     *
     * @throws NumberSyntaxException if it is none
     * @throws NumberConstraintException if an option refuses its length
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public NumberForm parse(CharSequence text, int begin, int end) {
        refuseUnless(Rule.NUMBER, text, begin, end);
        return NumberScanner.numberForm(text, begin, end, this);
    }

    /** The {@code number} {@code text} is, or empty where it is none or its length is refused. */
    public Optional<NumberForm> tryParse(CharSequence text) {
        return tryParse(text, 0, length(text));
    }

    /** The {@code number} {@code [begin, end)} of {@code text} is, or empty where it is none or its length is refused. */
    public Optional<NumberForm> tryParse(CharSequence text, int begin, int end) {
        return refusal(Rule.NUMBER, text, begin, end) == NumberScanner.MATCH
                ? Optional.of(NumberScanner.numberForm(text, begin, end, this)) : Optional.empty();
    }

    /** Whether {@code text} is a {@code number} of a length the options admit. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, length(text));
    }

    /** Whether {@code [begin, end)} of {@code text} is a {@code number} of a length the options admit. */
    public boolean isValid(CharSequence text, int begin, int end) {
        return refusal(Rule.NUMBER, text, begin, end) == NumberScanner.MATCH;
    }

    /**
     * Where the {@code number} that opens {@code [begin, end)} of {@code text} ends, for a tokenizer reading one out of a
     * larger text: the index after it, whose character, or the end, continues no {@code number}; or {@code ~index},
     * the bitwise complement, where the text stops being a {@code number} first, at the first character no
     * {@code number} continues with, {@code end} included. The read commits as {@link #parse} does, so {@code 1.x} is
     * refused at {@code x}, not read as {@code 1}.
     *
     * <p>No option on a text's length is held here: a scan builds nothing, and its time is linear in what it reads.
     * So it tells whether a text refused for its length has a {@code number}'s form.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public int scan(CharSequence text, int begin, int end) {
        Objects.checkFromToIndex(begin, end, length(text));
        return NumberScanner.number(text, begin, end, this);
    }

    /**
     * The {@code rational} {@code text} is.
     *
     * @throws NumberSyntaxException if it is none
     * @throws NumberConstraintException if an option refuses its length
     */
    public RationalForm parseRational(CharSequence text) {
        return parseRational(text, 0, length(text));
    }

    /**
     * The {@code rational} {@code [begin, end)} of {@code text} is.
     *
     * @throws NumberSyntaxException if it is none
     * @throws NumberConstraintException if an option refuses its length
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public RationalForm parseRational(CharSequence text, int begin, int end) {
        refuseUnless(Rule.RATIONAL, text, begin, end);
        return NumberScanner.rationalForm(text, begin, end, this);
    }

    /** The {@code rational} {@code text} is, or empty where it is none or its length is refused. */
    public Optional<RationalForm> tryParseRational(CharSequence text) {
        return tryParseRational(text, 0, length(text));
    }

    /**
     * The {@code rational} {@code [begin, end)} of {@code text} is, or empty where it is none or its length is refused.
     */
    public Optional<RationalForm> tryParseRational(CharSequence text, int begin, int end) {
        return refusal(Rule.RATIONAL, text, begin, end) == NumberScanner.MATCH
                ? Optional.of(NumberScanner.rationalForm(text, begin, end, this)) : Optional.empty();
    }

    /** Whether {@code text} is a {@code rational} of a length the options admit. */
    public boolean isRational(CharSequence text) {
        return isRational(text, 0, length(text));
    }

    /** Whether {@code [begin, end)} of {@code text} is a {@code rational} of a length the options admit. */
    public boolean isRational(CharSequence text, int begin, int end) {
        return refusal(Rule.RATIONAL, text, begin, end) == NumberScanner.MATCH;
    }

    /**
     * The {@code complex} {@code text} is.
     *
     * @throws NumberSyntaxException if it is none
     * @throws NumberConstraintException if an option refuses its length
     */
    public ComplexForm parseComplex(CharSequence text) {
        return parseComplex(text, 0, length(text));
    }

    /**
     * The {@code complex} {@code [begin, end)} of {@code text} is.
     *
     * @throws NumberSyntaxException if it is none
     * @throws NumberConstraintException if an option refuses its length
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public ComplexForm parseComplex(CharSequence text, int begin, int end) {
        refuseUnless(Rule.COMPLEX, text, begin, end);
        return NumberScanner.complexForm(text, begin, end, this);
    }

    /** The {@code complex} {@code text} is, or empty where it is none or its length is refused. */
    public Optional<ComplexForm> tryParseComplex(CharSequence text) {
        return tryParseComplex(text, 0, length(text));
    }

    /**
     * The {@code complex} {@code [begin, end)} of {@code text} is, or empty where it is none or its length is refused.
     */
    public Optional<ComplexForm> tryParseComplex(CharSequence text, int begin, int end) {
        return refusal(Rule.COMPLEX, text, begin, end) == NumberScanner.MATCH
                ? Optional.of(NumberScanner.complexForm(text, begin, end, this)) : Optional.empty();
    }

    /** Whether {@code text} is a {@code complex} of a length the options admit. */
    public boolean isComplex(CharSequence text) {
        return isComplex(text, 0, length(text));
    }

    /** Whether {@code [begin, end)} of {@code text} is a {@code complex} of a length the options admit. */
    public boolean isComplex(CharSequence text, int begin, int end) {
        return refusal(Rule.COMPLEX, text, begin, end) == NumberScanner.MATCH;
    }

    /** Whether {@code text} is a {@code hex-float} of a length the options admit. */
    public boolean isHexFloat(CharSequence text) {
        return isHexFloat(text, 0, length(text));
    }

    /** Whether {@code [begin, end)} of {@code text} is a {@code hex-float} of a length the options admit. */
    public boolean isHexFloat(CharSequence text, int begin, int end) {
        return refusal(Rule.HEX_FLOAT, text, begin, end) == NumberScanner.MATCH;
    }

    /**
     * The {@code double} nearest the value the {@code hex-float} {@code text} names, rounded once. A value past the
     * largest finite {@code double} is an infinity and one below the smallest is a zero, each of the text's sign: a
     * {@code hex-float} is never refused for its range.
     *
     * @throws NumberSyntaxException if it is none, with {@link NumberSyntaxException.Reason#CHARACTER} or
     *         {@link NumberSyntaxException.Reason#END}
     * @throws NumberConstraintException if an option refuses its length
     */
    public double parseHexFloat(CharSequence text) {
        return parseHexFloat(text, 0, length(text), NumberRefusal.throwing());
    }

    /**
     * As {@link #parseHexFloat(CharSequence)}, of {@code [begin, end)} of {@code text}.
     *
     * @throws NumberSyntaxException if it is no {@code hex-float}
     * @throws NumberConstraintException if an option refuses its length
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public double parseHexFloat(CharSequence text, int begin, int end) {
        return parseHexFloat(text, begin, end, NumberRefusal.throwing());
    }

    /**
     * As {@link #parseHexFloat(CharSequence)}, of {@code [begin, end)} of {@code text}, and otherwise what
     * {@code refusal} answers; its {@code constraint} is called for a text whose length an option refuses and for
     * nothing else.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public double parseHexFloat(CharSequence text, int begin, int end, NumberRefusal<Double> refusal) {
        Objects.requireNonNull(refusal, "refusal");
        int refused = refusal(Rule.HEX_FLOAT, text, begin, end);
        return refused == NumberScanner.MATCH ? hexFloat(text, begin, end)
                : refuse(refusal, text, begin, end, refused);
    }

    /**
     * The {@code double} nearest the {@code hex-float} {@code [begin, end)}. The host's reading is laxer than the grammar
     * (a suffix, a space, an upper-case prefix), so it is given only a text the grammar has taken.
     */
    private double hexFloat(CharSequence text, int begin, int end) {
        return Double.parseDouble(NumberParser.string(text, begin, end, separators));
    }

    /**
     * The {@code double} the {@code hex-float} {@code text} names, as {@link #parseHexFloat} reads it, or empty where it
     * is none or its length is refused.
     */
    public OptionalDouble tryParseHexFloat(CharSequence text) {
        return tryParseHexFloat(text, 0, length(text));
    }

    /** As {@link #tryParseHexFloat(CharSequence)}, of {@code [begin, end)} of {@code text}. */
    public OptionalDouble tryParseHexFloat(CharSequence text, int begin, int end) {
        return refusal(Rule.HEX_FLOAT, text, begin, end) == NumberScanner.MATCH
                ? OptionalDouble.of(hexFloat(text, begin, end)) : OptionalDouble.empty();
    }

    /**
     * The {@code float} nearest the value {@code text} names, a {@code number} or a {@code hex-float}, rounded once
     * from that exact value and never through a {@code double}. A special value reads as what it says, a minus sign
     * is kept on a zero, a value past the largest finite {@code float} is an infinity and one below the smallest is a
     * zero, each of the text's sign.
     *
     * @throws NumberSyntaxException if it is neither, at the end of the longer prefix either production begins with
     * @throws NumberConstraintException if an option refuses its length
     */
    public float parseBinary32(CharSequence text) {
        return parseBinary32(text, 0, length(text), NumberRefusal.throwing());
    }

    /**
     * As {@link #parseBinary32(CharSequence)}, of {@code [begin, end)} of {@code text}.
     *
     * @throws NumberSyntaxException if it is neither a {@code number} nor a {@code hex-float}
     * @throws NumberConstraintException if an option refuses its length
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public float parseBinary32(CharSequence text, int begin, int end) {
        return parseBinary32(text, begin, end, NumberRefusal.throwing());
    }

    /**
     * As {@link #parseBinary32(CharSequence)}, of {@code [begin, end)} of {@code text}, and otherwise what
     * {@code refusal} answers; its {@code constraint} is called for a text whose length an option refuses and for
     * nothing else.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public float parseBinary32(CharSequence text, int begin, int end, NumberRefusal<Float> refusal) {
        Objects.requireNonNull(refusal, "refusal");
        int asNumber = refusal(Rule.NUMBER, text, begin, end);
        if (asNumber != NumberScanner.MATCH) {
            int asHexFloat = refusal(Rule.HEX_FLOAT, text, begin, end);
            if (asHexFloat != NumberScanner.MATCH) {
                return refuse(refusal, text, begin, end, Math.max(asNumber, asHexFloat));
            }
        }
        boolean negative = NumberScanner.charAt(text, begin) == '-';
        int s = NumberParser.digitsBegin(text, begin);
        if (NumberParser.isSpecial(text, s)) {
            return NumberScanner.charAt(text, s + 1) == 'n' ? Float.NaN
                    : negative ? Float.NEGATIVE_INFINITY : Float.POSITIVE_INFINITY;
        }
        int radix = asNumber == NumberScanner.MATCH ? NumberParser.radix(text, s, end, this) : 10;
        if (radix == 10) {
            // Float.parseFloat rounds a decimal or a hexadecimal text once, to the float nearest its exact value.
            return Float.parseFloat(NumberParser.string(text, begin, end, separators));
        }
        float magnitude = new BigInteger(NumberParser.string(text, s + 2, end, separators), radix).floatValue();
        return negative ? -magnitude : magnitude;
    }

    private enum Rule { NUMBER, RATIONAL, COMPLEX, HEX_FLOAT }

    private static int length(CharSequence text) {
        return Objects.requireNonNull(text, "text").length();
    }

    /**
     * The index {@code rule} refuses {@code [begin, end)} at, or {@link NumberScanner#MATCH}, or {@link #LENGTH}. An
     * index may be in a text whose length an option refuses, which {@link #refuse} tells.
     */
    private int refusal(Rule rule, CharSequence text, int begin, int end) {
        Objects.checkFromToIndex(begin, end, length(text));
        if (refusesLength(text, begin, end)) {
            return LENGTH;
        }
        int result = switch (rule) {
            case NUMBER -> NumberScanner.number(text, begin, end, this);
            case RATIONAL -> NumberScanner.rational(text, begin, end, this);
            case COMPLEX -> NumberScanner.complex(text, begin, end, this);
            case HEX_FLOAT -> NumberScanner.hexFloat(text, begin, end, this);
        };
        return NumberScanner.refusal(result, end);
    }

    /**
     * Whether an option refuses the length of {@code [begin, end)}, as far as a read has to know before its scan. A text
     * has no fewer bytes than characters, and a number, all ASCII, has as many: so one the grammar takes is judged by its
     * characters alone, and one it refuses is counted by {@link #refuse}. A length below {@code minLength} is a
     * negative difference, which unsigned is above every other, so the two options are one comparison: every read makes it.
     */
    boolean refusesLength(CharSequence text, int begin, int end) {
        return Integer.compareUnsigned(end - begin - minLength, maxLength - minLength) > 0
                && brokenLength(text, begin, end) != null;
    }

    /** The option the length of {@code [begin, end)} breaks, or null. */
    private Constraint brokenLength(CharSequence text, int begin, int end) {
        int bytes = bytes(text, begin, end);
        return bytes < minLength ? Constraint.MIN_LENGTH : bytes > maxLength ? Constraint.MAX_LENGTH : null;
    }

    /**
     * How many UTF-8 bytes {@code [begin, end)} has, a surrogate with no other half in the range counting three;
     * or, where they are more than {@code maxLength}, a figure above it, with no character read that is not needed to tell.
     */
    private int bytes(CharSequence text, int begin, int end) {
        int bytes = end - begin;
        for (int i = begin; i < end && bytes <= maxLength; i++) {
            char c = NumberScanner.charAt(text, i);
            if (c >= 0x800) {
                bytes += 2;
                if (Character.isHighSurrogate(c) && i + 1 < end
                        && Character.isLowSurrogate(NumberScanner.charAt(text, i + 1))) {
                    i++;
                }
            } else if (c >= 0x80) {
                bytes++;
            }
        }
        return bytes;
    }

    /**
     * What {@code refusal} answers of {@code [begin, end)}, {@code refused} being {@link #LENGTH} or an index: its length
     * comes first, whatever the scan has found.
     */
    <T> T refuse(NumberRefusal<T> refusal, CharSequence text, int begin, int end, int refused) {
        Constraint broken = brokenLength(text, begin, end);
        return broken != null ? refuseLength(refusal, text, begin, end, broken)
                : refusal.syntax(text, begin, end, refused == end ? Reason.END : Reason.CHARACTER, refused);
    }

    /**
     * What {@code refusal} answers of {@code [begin, end)}, whose length breaks {@code broken}, or the digits of whose
     * integer do where its own length breaks nothing. A caller's refusal is not given the limit, so the one that throws
     * is answered here, where its message can state it.
     */
    <T> T refuseLength(NumberRefusal<T> refusal, CharSequence text, int begin, int end, Constraint broken) {
        if (!(refusal instanceof ThrowingRefusal)) {
            return refusal.constraint(text, begin, end, broken);
        }
        throw new NumberConstraintException(broken, brokenLength(text, begin, end) == null
                ? "is an integer of more digits than maxLength, " + maxLength
                : broken == Constraint.MIN_LENGTH ? "is shorter than minLength, " + minLength + " UTF-8 bytes"
                        : "is longer than maxLength, " + maxLength + " UTF-8 bytes", text, begin, end);
    }

    private void refuseUnless(Rule rule, CharSequence text, int begin, int end) {
        int refused = refusal(rule, text, begin, end);
        if (refused != NumberScanner.MATCH) {
            refuse(NumberRefusal.throwing(), text, begin, end, refused);
        }
    }

    /**
     * The options of a {@link NumberGrammar}: its switches, each off until given, and its options on a
     * text's length, of which {@code maxLength} alone has a default. An option given twice is the second.
     */
    public static final class Builder {

        private boolean plusSign;
        private boolean leadingPoint;
        private boolean separators;
        private boolean radixPrefixes;
        private boolean specialValues;
        private int minLength;
        private int maxLength = DEFAULT_MAX_LENGTH;

        private Builder() {
        }

        /** Whether a number may open with {@code +}; an exponent's sign and a complex number's middle one may anyway. */
        public Builder allowPlusSign(boolean allow) {
            plusSign = allow;
            return this;
        }

        /** Whether a decimal fraction may open with its point, {@code .5}, in a float or a complex magnitude. */
        public Builder allowLeadingPoint(boolean allow) {
            leadingPoint = allow;
            return this;
        }

        /** Whether a single {@code _} may stand between two digits of any digit run. */
        public Builder allowSeparators(boolean allow) {
            separators = allow;
            return this;
        }

        /** Whether an integer may be written {@code 0x}, {@code 0o} or {@code 0b} and its digits in that radix. */
        public Builder allowRadixPrefixes(boolean allow) {
            radixPrefixes = allow;
            return this;
        }

        /** Whether {@code .nan}, {@code .inf} and {@code .infinity} are numbers, an infinity signed or not. */
        public Builder allowSpecialValues(boolean allow) {
            specialValues = allow;
            return this;
        }

        /**
         * The fewest UTF-8 bytes a text may have: none is refused for being short until it is given. It counts as
         * {@link #maxLength} does, and 0 admits every length. One above {@value #DEFAULT_MAX_LENGTH} is above
         * {@code maxLength}'s default, so a caller that sets it sets {@code maxLength} too.
         */
        public Builder minLength(int bytes) {
            minLength = bytes;
            return this;
        }

        /**
         * The most UTF-8 bytes a text may have, or the range where one is read. Every number is ASCII, so its bytes
         * are its characters: signs, points, separators, prefixes and letters, and both parts of a {@code rational} or a
         * {@code complex}. A character past ASCII is two to four, and a lone surrogate three. The limit is 1 to
         * {@value #GREATEST_MAX_LENGTH}, and {@value #DEFAULT_MAX_LENGTH} until it is given. {@link NumberGrammar#scan} is
         * not held to it.
         *
         * <p>{@link NumberParser#parseBigInteger} holds it on its value's digits too, where a decimal is read as an
         * integer, since a short text writes many: under the default, {@code 1e127} is read and {@code 1e128} is
         * refused. To limit the size of a value, set the parser's {@code max}.
         */
        public Builder maxLength(int bytes) {
            maxLength = bytes;
            return this;
        }

        /**
         * The grammar of these options.
         *
         * @throws IllegalArgumentException naming the options, where {@code minLength} is negative, {@code maxLength} is
         *         below 1 or above {@value #GREATEST_MAX_LENGTH}, or {@code minLength} is above {@code maxLength}, its
         *         default where none is given
         */
        public NumberGrammar build() {
            if (minLength < 0) {
                throw new IllegalArgumentException("minLength is " + minLength + ", and no length is negative");
            }
            if (maxLength < 1 || maxLength > GREATEST_MAX_LENGTH) {
                throw new IllegalArgumentException("maxLength is " + maxLength + ", and it is 1 to "
                        + GREATEST_MAX_LENGTH);
            }
            if (minLength > maxLength) {
                throw new IllegalArgumentException("minLength " + minLength + " is above maxLength " + maxLength
                        + ", so the grammar would admit nothing");
            }
            return new NumberGrammar(this);
        }
    }
}
