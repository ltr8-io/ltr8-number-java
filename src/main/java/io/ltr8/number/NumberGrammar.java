package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigInteger;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * A number grammar: five switches over one ABNF, each off by default, three options on a text's length, and the entry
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
 * <p><b>A text of more than {@value #DEFAULT_MAX_LENGTH} characters is refused for its length</b> by every entry point but
 * {@code scan}, unless {@link Builder#maxLength} sets another limit or {@link Builder#unlimitedLength} takes it away. The
 * limit is this library's own and no standard's. It is of the text's {@link CharSequence#length() length}, or of the
 * range's, and is judged before a character is read: a text past it is refused with a {@link NumberConstraintException}
 * naming {@link NumberConstraintException.Constraint#MAX_LENGTH}, whether or not it is a number, and never with a
 * {@link NumberSyntaxException}. {@link Builder#minLength} and {@link Builder#length} refuse a text in the same way, where
 * a caller sets them. Each limits the text and not the value: {@code 1e999} is five characters.
 *
 * <p>Text is read in place, by index, from any {@link CharSequence}, whole or as a range {@code [begin, end)}. It must
 * not change during a call, and nothing retains it after the call returns.
 */
public final class NumberGrammar {

    /** {@link Builder#maxLength}'s default. */
    static final int DEFAULT_MAX_LENGTH = 128;

    /** What {@link #refusal} answers for a text whose length an option refuses. */
    static final int LENGTH = -2;

    /**
     * RFC 8259 §6's {@code number}, in a text of {@value #DEFAULT_MAX_LENGTH} characters or fewer: every switch off
     * and the default limit. {@link #builder()} builds the same grammar under another limit.
     */
    public static final NumberGrammar JSON = builder().build();

    final boolean plusSign;
    final boolean leadingPoint;
    final boolean separators;
    final boolean radixPrefixes;
    final boolean specialValues;
    /** The most digits of an integer read from a decimal: {@link Long#MAX_VALUE}, which none reaches, for no limit. */
    final long maxDigits;
    private final int minLength;
    /** {@link Long#MAX_VALUE} where no {@code maxLength} is held on the text. */
    private final long maxLength;
    /** The shortest length the three options admit together, and how many more characters the longest has. */
    private final int shortest;
    private final int spread;

    private NumberGrammar(Builder builder) {
        this.plusSign = builder.plusSign;
        this.leadingPoint = builder.leadingPoint;
        this.separators = builder.separators;
        this.radixPrefixes = builder.radixPrefixes;
        this.specialValues = builder.specialValues;
        this.minLength = builder.minLength == null ? 0 : builder.minLength;
        long given = builder.unlimited ? Long.MAX_VALUE : builder.maxLength == null ? 0 : builder.maxLength;
        if (builder.length == null) {
            this.maxLength = given == 0 ? DEFAULT_MAX_LENGTH : given;
            this.maxDigits = maxLength;
            this.shortest = minLength;
            this.spread = (int) Math.min(maxLength, Integer.MAX_VALUE) - minLength;
        } else {
            this.maxLength = given == 0 ? Long.MAX_VALUE : given;
            this.maxDigits = given == 0 ? Math.max(DEFAULT_MAX_LENGTH, builder.length) : given;
            this.shortest = builder.length;
            this.spread = 0;
        }
    }

    /** A builder with every switch off and a limit of {@value #DEFAULT_MAX_LENGTH} characters. */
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
        if (asNumber == LENGTH) {
            return refuse(refusal, text, begin, end, LENGTH);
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
     * The index {@code rule} refuses {@code [begin, end)} at, or {@link NumberScanner#MATCH}, or {@link #LENGTH}, which
     * is judged before a character is read for the form.
     */
    private int refusal(Rule rule, CharSequence text, int begin, int end) {
        Objects.checkFromToIndex(begin, end, length(text));
        if (refusesLength(begin, end)) {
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
     * Whether an option refuses the length of {@code [begin, end)}, no character of which is read to tell. A length below
     * the shortest is, unsigned, above every spread, so the two ends are one comparison: every read makes it.
     */
    boolean refusesLength(int begin, int end) {
        return Integer.compareUnsigned(end - begin - shortest, spread) > 0;
    }

    /** What {@code refusal} answers of {@code [begin, end)}, {@code refused} being {@link #LENGTH} or an index. */
    <T> T refuse(NumberRefusal<T> refusal, CharSequence text, int begin, int end, int refused) {
        if (refused == LENGTH) {
            int length = end - begin;
            return refusal.constraint(text, begin, end, length < minLength ? Constraint.MIN_LENGTH
                    : length > maxLength ? Constraint.MAX_LENGTH : Constraint.LENGTH);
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
     * The options of a {@link NumberGrammar}: its switches, each off until given, and its options on a
     * text's length, of which {@code maxLength} alone has a default. An option given twice is the second.
     */
    public static final class Builder {

        private boolean plusSign;
        private boolean leadingPoint;
        private boolean separators;
        private boolean radixPrefixes;
        private boolean specialValues;
        private Integer minLength;
        private Integer maxLength;
        private Integer length;
        private boolean unlimited;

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
         * The fewest characters a text may have: none is refused for being short until it is given. It counts as
         * {@link #maxLength} does, and 0 admits every length. One above {@value #DEFAULT_MAX_LENGTH} is above
         * {@code maxLength}'s default, so a caller that sets it sets {@code maxLength} too.
         */
        public Builder minLength(int characters) {
            minLength = characters;
            return this;
        }

        /**
         * The most characters a text may have: the {@link CharSequence#length() length} of the text, or {@code end - begin}
         * where a range is read. Signs, points, separators, prefixes and letters are counted, and both parts of a
         * {@code rational} or a {@code complex}. Until it is given it is {@value #DEFAULT_MAX_LENGTH}, and where a
         * {@link #length} is given in its place, none. {@link NumberGrammar#scan} is not held to it.
         *
         * <p>{@link NumberParser#parseBigInteger} holds it on its value's digits too, where a decimal is read as an
         * integer, since a few characters write many: under the default, {@code 1e127} is read and {@code 1e128} is
         * refused. Where a {@link #length} is given and no {@code maxLength}, those digits are held to
         * {@value #DEFAULT_MAX_LENGTH} or to the {@code length}, whichever is more. To limit the size of a value, set the
         * parser's {@code max}.
         */
        public Builder maxLength(int characters) {
            maxLength = characters;
            unlimited = false;
            return this;
        }

        /**
         * Takes away {@link #maxLength}, and with it the limit on the digits of a {@code BigInteger} read from a decimal.
         * What a text then costs is the caller's to bound: a {@code BigInteger} or {@code BigDecimal} of many digits takes
         * a time that grows with their square, and a decimal read as a {@code BigInteger} writes out every zero its
         * exponent adds.
         */
        public Builder unlimitedLength() {
            maxLength = null;
            unlimited = true;
            return this;
        }

        /**
         * The exact number of characters a text has, counted as {@link #maxLength} counts them. It replaces
         * {@code maxLength}'s default: a text of any other length is refused for this option.
         */
        public Builder length(int characters) {
            length = characters;
            return this;
        }

        /**
         * The grammar of these options.
         *
         * @throws IllegalArgumentException naming the options, where they admit no number: {@code minLength} is negative,
         *         {@code maxLength} or {@code length} is below 1, {@code minLength} is above {@code maxLength}, its
         *         default among them where no {@code length} is given, or {@code length} is below {@code minLength} or
         *         above a {@code maxLength} given
         */
        public NumberGrammar build() {
            if (minLength != null && minLength < 0) {
                throw new IllegalArgumentException("minLength is " + minLength + ", and no length is negative");
            }
            admitsANumber("maxLength", maxLength);
            inOrder("minLength", minLength, "maxLength", maxLength);
            admitsANumber("length", length);
            inOrder("minLength", minLength, "length", length);
            inOrder("length", length, "maxLength", maxLength);
            if (maxLength == null && !unlimited && length == null) {
                inOrder("minLength", minLength, "the default maxLength", DEFAULT_MAX_LENGTH);
            }
            return new NumberGrammar(this);
        }

        private static void admitsANumber(String option, Integer value) {
            if (value != null && value < 1) {
                throw new IllegalArgumentException(option + " is " + value + ", and no number has fewer characters than 1");
            }
        }

        private static void inOrder(String lesser, Integer least, String greater, Integer most) {
            if (least != null && most != null && least > most) {
                throw new IllegalArgumentException(lesser + " " + least + " is above " + greater + " " + most
                        + ", so the grammar would admit nothing");
            }
        }
    }
}
