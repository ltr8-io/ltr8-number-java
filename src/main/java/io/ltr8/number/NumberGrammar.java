package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigInteger;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * A number grammar: five switches over one ABNF, each off by default, a limit on a text's length, and the entry points
 * that read a text in full against it. From {@link #builder()}, or {@link #JSON}. Immutable, and safe to share between
 * threads.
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
 * <p><b>A text of more than {@value #DEFAULT_MAX_TEXT_LENGTH} characters is refused for its length</b> by every entry
 * point but {@code scan}, unless {@link Builder#maxTextLength} sets another limit or {@link Builder#unlimitedTextLength}
 * takes it away. The limit is this library's own and no standard's. It counts every character of the text, or of the range
 * read, each a code point, and it is judged before any other thing: a text past it is refused with a
 * {@link NumberConstraintException} naming {@link NumberConstraintException.Constraint#MAX_TEXT_LENGTH}, whether or not
 * it is a number, and never with a {@link NumberSyntaxException}. It limits the text and not the value: {@code 1e999} is
 * five characters.
 *
 * <p>Text is read in place, by index, from any {@link CharSequence}, whole or as a range {@code [begin, end)}. It must
 * not change during a call, and nothing retains it after the call returns.
 */
public final class NumberGrammar {

    /** {@link Builder#maxTextLength}'s default. */
    static final int DEFAULT_MAX_TEXT_LENGTH = 128;

    /** What {@link #refusal} answers for a text longer than the limit. */
    static final int TOO_LONG = -2;

    /**
     * RFC 8259 §6's {@code number}, in a text of {@value #DEFAULT_MAX_TEXT_LENGTH} characters or fewer: every switch off
     * and the default limit. {@link #builder()} builds the same grammar under another limit.
     */
    public static final NumberGrammar JSON = builder().build();

    final boolean plusSign;
    final boolean leadingPoint;
    final boolean separators;
    final boolean radixPrefixes;
    final boolean specialValues;
    /** {@link Long#MAX_VALUE} where there is none, which no text and no exponent's digits reach. */
    final long maxTextLength;

    private NumberGrammar(Builder builder) {
        this.plusSign = builder.plusSign;
        this.leadingPoint = builder.leadingPoint;
        this.separators = builder.separators;
        this.radixPrefixes = builder.radixPrefixes;
        this.specialValues = builder.specialValues;
        this.maxTextLength = builder.maxTextLength;
    }

    /** A builder with every switch off and a limit of {@value #DEFAULT_MAX_TEXT_LENGTH} characters. */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * The {@code number} {@code text} is.
     *
     * @throws NumberSyntaxException if it is none, with {@link NumberSyntaxException.Reason#CHARACTER} or
     *         {@link NumberSyntaxException.Reason#END}
     * @throws NumberConstraintException if it is longer than the limit
     */
    public NumberForm parse(CharSequence text) {
        return parse(text, 0, length(text));
    }

    /**
     * The {@code number} {@code [begin, end)} of {@code text} is.
     *
     * @throws NumberSyntaxException if it is none
     * @throws NumberConstraintException if it is longer than the limit
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public NumberForm parse(CharSequence text, int begin, int end) {
        refuseUnless(Rule.NUMBER, text, begin, end);
        return NumberScanner.numberForm(text, begin, end, this);
    }

    /** The {@code number} {@code text} is, or empty where it is none or is longer than the limit. */
    public Optional<NumberForm> tryParse(CharSequence text) {
        return tryParse(text, 0, length(text));
    }

    /** The {@code number} {@code [begin, end)} of {@code text} is, or empty where it is none or is longer than the limit. */
    public Optional<NumberForm> tryParse(CharSequence text, int begin, int end) {
        return refusal(Rule.NUMBER, text, begin, end) == NumberScanner.MATCH
                ? Optional.of(NumberScanner.numberForm(text, begin, end, this)) : Optional.empty();
    }

    /** Whether {@code text} is a {@code number} no longer than the limit. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, length(text));
    }

    /** Whether {@code [begin, end)} of {@code text} is a {@code number} no longer than the limit. */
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
     * <p>The limit on a text's length is not held here: a scan builds nothing, and its time is linear in what it reads.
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
     * @throws NumberConstraintException if it is longer than the limit
     */
    public RationalForm parseRational(CharSequence text) {
        return parseRational(text, 0, length(text));
    }

    /**
     * The {@code rational} {@code [begin, end)} of {@code text} is.
     *
     * @throws NumberSyntaxException if it is none
     * @throws NumberConstraintException if it is longer than the limit
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public RationalForm parseRational(CharSequence text, int begin, int end) {
        refuseUnless(Rule.RATIONAL, text, begin, end);
        return NumberScanner.rationalForm(text, begin, end, this);
    }

    /** The {@code rational} {@code text} is, or empty where it is none or is longer than the limit. */
    public Optional<RationalForm> tryParseRational(CharSequence text) {
        return tryParseRational(text, 0, length(text));
    }

    /**
     * The {@code rational} {@code [begin, end)} of {@code text} is, or empty where it is none or is longer than the limit.
     */
    public Optional<RationalForm> tryParseRational(CharSequence text, int begin, int end) {
        return refusal(Rule.RATIONAL, text, begin, end) == NumberScanner.MATCH
                ? Optional.of(NumberScanner.rationalForm(text, begin, end, this)) : Optional.empty();
    }

    /** Whether {@code text} is a {@code rational} no longer than the limit. */
    public boolean isRational(CharSequence text) {
        return isRational(text, 0, length(text));
    }

    /** Whether {@code [begin, end)} of {@code text} is a {@code rational} no longer than the limit. */
    public boolean isRational(CharSequence text, int begin, int end) {
        return refusal(Rule.RATIONAL, text, begin, end) == NumberScanner.MATCH;
    }

    /**
     * The {@code complex} {@code text} is.
     *
     * @throws NumberSyntaxException if it is none
     * @throws NumberConstraintException if it is longer than the limit
     */
    public ComplexForm parseComplex(CharSequence text) {
        return parseComplex(text, 0, length(text));
    }

    /**
     * The {@code complex} {@code [begin, end)} of {@code text} is.
     *
     * @throws NumberSyntaxException if it is none
     * @throws NumberConstraintException if it is longer than the limit
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public ComplexForm parseComplex(CharSequence text, int begin, int end) {
        refuseUnless(Rule.COMPLEX, text, begin, end);
        return NumberScanner.complexForm(text, begin, end, this);
    }

    /** The {@code complex} {@code text} is, or empty where it is none or is longer than the limit. */
    public Optional<ComplexForm> tryParseComplex(CharSequence text) {
        return tryParseComplex(text, 0, length(text));
    }

    /**
     * The {@code complex} {@code [begin, end)} of {@code text} is, or empty where it is none or is longer than the limit.
     */
    public Optional<ComplexForm> tryParseComplex(CharSequence text, int begin, int end) {
        return refusal(Rule.COMPLEX, text, begin, end) == NumberScanner.MATCH
                ? Optional.of(NumberScanner.complexForm(text, begin, end, this)) : Optional.empty();
    }

    /** Whether {@code text} is a {@code complex} no longer than the limit. */
    public boolean isComplex(CharSequence text) {
        return isComplex(text, 0, length(text));
    }

    /** Whether {@code [begin, end)} of {@code text} is a {@code complex} no longer than the limit. */
    public boolean isComplex(CharSequence text, int begin, int end) {
        return refusal(Rule.COMPLEX, text, begin, end) == NumberScanner.MATCH;
    }

    /** Whether {@code text} is a {@code hex-float} no longer than the limit. */
    public boolean isHexFloat(CharSequence text) {
        return isHexFloat(text, 0, length(text));
    }

    /** Whether {@code [begin, end)} of {@code text} is a {@code hex-float} no longer than the limit. */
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
     * @throws NumberConstraintException if it is longer than the limit
     */
    public double parseHexFloat(CharSequence text) {
        return parseHexFloat(text, 0, length(text), NumberRefusal.throwing());
    }

    /**
     * As {@link #parseHexFloat(CharSequence)}, of {@code [begin, end)} of {@code text}.
     *
     * @throws NumberSyntaxException if it is no {@code hex-float}
     * @throws NumberConstraintException if it is longer than the limit
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public double parseHexFloat(CharSequence text, int begin, int end) {
        return parseHexFloat(text, begin, end, NumberRefusal.throwing());
    }

    /**
     * As {@link #parseHexFloat(CharSequence)}, of {@code [begin, end)} of {@code text}, and otherwise what
     * {@code refusal} answers; its {@code constraint} is called for a text longer than the limit and for nothing else.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public double parseHexFloat(CharSequence text, int begin, int end, NumberRefusal<Double> refusal) {
        Objects.requireNonNull(refusal, "refusal");
        int refused = refusal(Rule.HEX_FLOAT, text, begin, end);
        return refused == NumberScanner.MATCH ? hexFloat(text, begin, end) : refuse(refusal, text, begin, end, refused);
    }

    /**
     * The {@code double} nearest the {@code hex-float} {@code [begin, end)}. The host's reading is laxer than the grammar
     * (a suffix, a space, an upper-case prefix), so it is given only a text the grammar has taken.
     */
    private double hexFloat(CharSequence text, int begin, int end) {
        int s = NumberParser.digitsBegin(text, begin) + 2;
        if (end - s > LongText.LONG) {
            double magnitude = LongText.of(text, s, end, 16).toDouble();
            return text.charAt(begin) == '-' ? -magnitude : magnitude;
        }
        return Double.parseDouble(NumberParser.string(text, begin, end, separators));
    }

    /**
     * The {@code double} the {@code hex-float} {@code text} names, as {@link #parseHexFloat} reads it, or empty where it
     * is none or is longer than the limit.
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
     * @throws NumberConstraintException if it is longer than the limit
     */
    public float parseBinary32(CharSequence text) {
        return parseBinary32(text, 0, length(text), NumberRefusal.throwing());
    }

    /**
     * As {@link #parseBinary32(CharSequence)}, of {@code [begin, end)} of {@code text}.
     *
     * @throws NumberSyntaxException if it is neither a {@code number} nor a {@code hex-float}
     * @throws NumberConstraintException if it is longer than the limit
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public float parseBinary32(CharSequence text, int begin, int end) {
        return parseBinary32(text, begin, end, NumberRefusal.throwing());
    }

    /**
     * As {@link #parseBinary32(CharSequence)}, of {@code [begin, end)} of {@code text}, and otherwise what
     * {@code refusal} answers; its {@code constraint} is called for a text longer than the limit and for nothing else.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public float parseBinary32(CharSequence text, int begin, int end, NumberRefusal<Float> refusal) {
        Objects.requireNonNull(refusal, "refusal");
        int asNumber = refusal(Rule.NUMBER, text, begin, end);
        if (asNumber == TOO_LONG) {
            return refuse(refusal, text, begin, end, TOO_LONG);
        }
        if (asNumber != NumberScanner.MATCH) {
            int asHexFloat = refusal(Rule.HEX_FLOAT, text, begin, end);
            if (asHexFloat != NumberScanner.MATCH) {
                return refuse(refusal, text, begin, end, Math.max(asNumber, asHexFloat));
            }
        }
        boolean negative = text.charAt(begin) == '-';
        int s = NumberParser.digitsBegin(text, begin);
        if (NumberParser.isSpecial(text, s)) {
            return text.charAt(s + 1) == 'n' ? Float.NaN : negative ? Float.NEGATIVE_INFINITY : Float.POSITIVE_INFINITY;
        }
        boolean hexFloat = asNumber != NumberScanner.MATCH;
        int radix = hexFloat ? 16 : NumberParser.radix(text, s, end, this);
        int digits = radix == 10 ? s : s + 2;
        float magnitude;
        if (end - digits > LongText.LONG) {
            magnitude = LongText.of(text, digits, end, radix).toFloat();
        } else if (hexFloat || radix == 10) {
            // Float.parseFloat rounds a decimal or a hexadecimal text once, to the float nearest its exact value.
            return Float.parseFloat(NumberParser.string(text, begin, end, separators));
        } else {
            magnitude = new BigInteger(NumberParser.string(text, digits, end, separators), radix).floatValue();
        }
        return negative ? -magnitude : magnitude;
    }

    private enum Rule { NUMBER, RATIONAL, COMPLEX, HEX_FLOAT }

    private static int length(CharSequence text) {
        return Objects.requireNonNull(text, "text").length();
    }

    /**
     * The index {@code rule} refuses {@code [begin, end)} at, or {@link NumberScanner#MATCH}, or {@link #TOO_LONG}, which
     * is judged before a character is read for the form.
     */
    private int refusal(Rule rule, CharSequence text, int begin, int end) {
        Objects.checkFromToIndex(begin, end, length(text));
        if (isTooLong(text, begin, end)) {
            return TOO_LONG;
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
     * Whether {@code [begin, end)} has more characters than the limit. A character is one {@code char} or two, so its code
     * points are counted only where the number of {@code char}s leaves it open, and no more than twice the limit is read.
     */
    boolean isTooLong(CharSequence text, int begin, int end) {
        long chars = end - begin;
        return chars > maxTextLength
                && (chars > 2 * maxTextLength || Character.codePointCount(text, begin, end) > maxTextLength);
    }

    /** What {@code refusal} answers of {@code [begin, end)}, {@code refused} being {@link #TOO_LONG} or an index. */
    static <T> T refuse(NumberRefusal<T> refusal, CharSequence text, int begin, int end, int refused) {
        if (refused == TOO_LONG) {
            return refusal.constraint(text, begin, end, Constraint.MAX_TEXT_LENGTH);
        }
        return refusal.syntax(text, begin, end, refused == end ? Reason.END : Reason.CHARACTER, refused);
    }

    private void refuseUnless(Rule rule, CharSequence text, int begin, int end) {
        int refused = refusal(rule, text, begin, end);
        if (refused != NumberScanner.MATCH) {
            refuse(NumberRefusal.throwing(), text, begin, end, refused);
        }
    }

    /**
     * The options of a {@link NumberGrammar}: its switches, each off until given, and its limit on a text's length,
     * {@value #DEFAULT_MAX_TEXT_LENGTH} until given. An option given twice is the second.
     */
    public static final class Builder {

        private boolean plusSign;
        private boolean leadingPoint;
        private boolean separators;
        private boolean radixPrefixes;
        private boolean specialValues;
        private long maxTextLength = DEFAULT_MAX_TEXT_LENGTH;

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
         * The most characters a text may have, or a range of one, each a code point: signs, points, separators, prefixes
         * and letters are counted, and both parts of a {@code rational} or a {@code complex}. It is
         * {@value #DEFAULT_MAX_TEXT_LENGTH} until given. {@link NumberGrammar#scan} is not held to it.
         *
         * <p>{@link NumberParser#parseBigInteger} holds it on its value's digits too, where a decimal is read as an
         * integer, since a few characters write many: under the default, {@code 1e127} is read and {@code 1e128} is
         * refused. To limit the size of a value, set the parser's {@code max}.
         */
        public Builder maxTextLength(int characters) {
            maxTextLength = characters;
            return this;
        }

        /**
         * Takes away the limit on a text's length, and on the digits of a {@code BigInteger} read from a decimal. What a
         * text then costs is the caller's to bound: a {@code BigInteger} or {@code BigDecimal} of many digits takes a time
         * that grows with their square, and a decimal read as a {@code BigInteger} writes out every zero its exponent adds.
         */
        public Builder unlimitedTextLength() {
            maxTextLength = Long.MAX_VALUE;
            return this;
        }

        /**
         * The grammar of these options.
         *
         * @throws IllegalArgumentException where {@code maxTextLength} is below 1
         */
        public NumberGrammar build() {
            if (maxTextLength < 1) {
                throw new IllegalArgumentException("maxTextLength " + maxTextLength + " is below 1, and admits no text; "
                        + "unlimitedTextLength() sets no limit");
            }
            return new NumberGrammar(this);
        }
    }
}
