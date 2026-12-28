package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberSyntaxException.Reason;
import io.ltr8.unicode.units.CodePoints;
import java.util.Objects;
import java.util.Optional;

/**
 * A number grammar: seven switches over one ABNF, each off by default, three bounds on the digits of a run, each
 * unset by default, two options on a text's length, and the entry points that read a text in full against it. From
 * {@link #builder()}, or {@link #JSON}. Immutable, and safe to share between threads.
 *
 * <pre>
 * number          = special-value / based-integer / float / integer
 * lead-sign       = "+" / "-"                         ; "+" only with allowPlusSign
 * sign            = "+" / "-"
 * sep             = "_"                               ; only with allowSeparators
 * digits          = DIGIT *( [sep] DIGIT )
 * decimal-natural = "0" / ( nonzero-digit *( [sep] DIGIT ) )
 *                 / digits                            ; only with allowLeadingZeros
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
 * exponent        = ( "e" / "E" ) [sign] digits       ; never with refuseExponent
 * special-value   = [lead-sign] infinity / ".nan"     ; only with allowSpecialValues, and
 *                                                     ; refused NAN or INFINITY without it
 * infinity        = ".inf" / ".infinity"
 *
 * rational        = [lead-sign] decimal-natural "/" denominator
 * denominator     = nonzero-digit *( [sep] DIGIT )
 *                 / *( "0" [sep] ) nonzero-digit *( [sep] DIGIT )
 *                                                     ; only with allowLeadingZeros
 * hex-float       = [lead-sign] "0x" hex-digits [ "." hex-digits ] hex-exponent
 *                 / [lead-sign] "0x" "." hex-digits hex-exponent
 * hex-exponent    = ( "p" / "P" ) [sign] digits
 * complex         = [lead-sign] magnitude sign magnitude imag-unit
 *                 / [lead-sign] magnitude imag-unit
 *                 / [lead-sign] magnitude             ; a real alone
 * magnitude       = decimal-natural [ "." digits ] [ exponent ]
 *                 / "." digits [ exponent ]           ; only with allowLeadingPoint
 * imag-unit       = "i" / "j"
 *
 * DIGIT = %x30-39    ODIGIT = %x30-37    BDIGIT = "0" / "1"    HEXDIG = DIGIT / %x41-46 / %x61-66
 * </pre>
 *
 * <p>A quoted string matches its exact characters, not case-insensitively as RFC 5234 has it: the radix prefixes and
 * the special values are lowercase only, and {@code e}/{@code E} and {@code p}/{@code P} are each written out. With
 * every switch off, {@code number} is RFC 8259 §6's. Six switches each admit a construct RFC 8259 refuses, and
 * {@link Builder#refuseExponent} refuses one it admits: a text a switch refuses is a syntax refusal with the
 * grammar's own reason and index, {@code CHARACTER} where the grammar stops before the end and {@code END} at it.
 *
 * <p><b>A special value the switches leave out is refused for what it is.</b> Where {@code allowSpecialValues} is
 * off, a {@code number} that the grammar with it on, every other option as it is, would read whole as a special value
 * is refused {@link Reason#NAN} for {@code .nan} and {@link Reason#INFINITY} for {@code .inf} or {@code .infinity},
 * signed or not, at the number's first character, its sign where it has one, and not at a character in it: so is a
 * format's read of it. {@code .nan} and {@code -.inf} are each refused at 0, under
 * {@code allowLeadingPoint} too. A text that only begins like one or goes on past it ({@code .nanx}), one the switch
 * would refuse too ({@code -.nan}, and {@code +.inf} without {@code allowPlusSign}), and one of another case
 * ({@code .NaN}) are refused as any other text. A length the options refuse is refused first.
 *
 * <p>A {@code rational}, a {@code complex} and a {@code hex-float} hold no special value under any switch, and name one
 * as {@code number} does. A text that is, whole, a special value that {@code number} would read with
 * {@code allowSpecialValues} on, every other option as it is, is refused {@code NAN} or {@code INFINITY} where the
 * switch is off, and {@link Reason#SPECIAL_VALUE} where it is on, at the same index: so {@code .nan} is {@code NAN} at
 * 0 to {@link #parseComplex}, and {@code SPECIAL_VALUE} at 0 with the switch. A special value as a part,
 * {@code .inf+1i}, {@code 1+.nani} or {@code .inf/2}, is no special value whole, and is refused as any other text.
 *
 * <p><b>The bounds on digits</b> change no production. {@link Builder#maxIntegerDigits},
 * {@link Builder#maxDecimalIntegerDigits} and {@link Builder#maxFractionDigits} each count the {@code DIGIT}s of one
 * run of a {@code number} as written, leading and trailing zeros among them, and no separator, sign, prefix or digit
 * of an exponent. A text past a bound is refused as the grammar refuses any other, {@code CHARACTER} at the first
 * character the bound does not let the number go on with, and no new reason: under a {@code maxIntegerDigits} of 3,
 * {@code 1234} is refused at 3. {@link #scan} refuses there too, and does not end before it: a scan never ends between
 * two digits a bound parts, at a separator after the last digit a bound admits, or before a point or an exponent's
 * letter a decimal's bound refuses. The bounds hold {@code number}, every read of a format of it and
 * {@code scan}, and no {@code rational}, {@code complex}, {@code hex-float}, based integer or special value.
 *
 * <p>{@code parse}, {@code tryParse} and {@code isValid} read {@code number}; the {@code Rational}, {@code Complex}
 * and {@code HexFloat} entry points each read their own production. {@code number} matches no {@code rational} and no
 * {@code hex-float}; every integer and decimal it reads, with no bound on digits, is a {@code complex} too, a real
 * alone, and no other {@code complex} is a {@code number}. Every entry
 * point but {@link #scan} reads the whole text or range: a text that stops short of the end is no match, which is what
 * makes {@code 3e} no number rather than a broken float. A {@code parse} refuses with the first character no text of
 * the production continues with, or the end where the text stops short ({@link NumberSyntaxException}). A
 * {@code hex-float} has no form here: {@link FloatFormat} reads its value, with
 * {@link FloatFormat.Builder#allowHexFloats}.
 *
 * <p><b>A text of more than {@value #DEFAULT_MAX_LENGTH} code points is refused for its length</b> by every entry point
 * but {@code scan}, unless {@link Builder#maxLength} sets another bound, of {@value #GREATEST_MAX_LENGTH} at most. The
 * bound is this library's own and no standard's. It is of the whole text, or of the range alone, and a lone surrogate
 * counts one: a text past it is refused with a {@link NumberConstraintException} naming
 * {@link NumberConstraintException.Constraint#MAX_LENGTH}, whether or not it is a number, and never with a
 * {@link NumberSyntaxException}. {@link Builder#minLength} refuses a text in the same way, where a caller sets it. Each
 * bounds the text: {@code 1e999} is five code points. A bound of n reads at most 2n UTF-16 units of a text to judge it,
 * and none of a longer one. A {@code BigInteger} read of an {@link IntegerFormat} holds the second on the integer's
 * digits too.
 *
 * <p>Text is read in place, by index, from any {@link CharSequence}, whole or as a range {@code [begin, end)}. It must
 * not change during a call, and nothing retains it after the call returns.
 */
public final class NumberGrammar {

    /** {@link Builder#maxLength}'s default. */
    static final int DEFAULT_MAX_LENGTH = 128;

    /** The greatest {@link Builder#maxLength}. */
    static final int GREATEST_MAX_LENGTH = 1_024;

    /**
     * What a text is refused for where it is no index: its length, by {@code minLength} or {@code maxLength}, or the
     * digits of the integer it is read as, by {@code maxLength}.
     */
    static final int TOO_SHORT = -2;
    static final int TOO_LONG = -3;
    static final int TOO_MANY_DIGITS = -4;

    /**
     * What a text is refused for where it is, whole, a special value the grammar does not read, at the range's start
     * ({@link Reason#NAN}, {@link Reason#INFINITY}), or one it reads, to a production that holds none
     * ({@link Reason#SPECIAL_VALUE}): every reader of a refusal maps it by {@link #reason} and {@link #index}.
     */
    static final int NAN_REFUSED = -5;
    static final int INFINITY_REFUSED = -6;
    static final int SPECIAL_VALUE_REFUSED = -7;

    /**
     * RFC 8259 §6's {@code number}, in a text of {@value #DEFAULT_MAX_LENGTH} code points or fewer: every switch off
     * and the default bound. {@link #builder()} builds the same grammar under another bound.
     */
    public static final NumberGrammar JSON = builder().build();

    final boolean plusSign;
    final boolean leadingPoint;
    final boolean separators;
    final boolean radixPrefixes;
    /** Whether either special value is read: {@link #nan} or {@link #infinity}. */
    final boolean specialValues;
    /** Whether {@code .nan} is read, and whether an infinity is: one switch sets both but in a {@link FloatFormat}. */
    final boolean nan;
    final boolean infinity;
    final boolean leadingZeros;
    final boolean exponentRefused;
    final int minLength;
    /** The most code points of a text, and the most digits of an integer read from a decimal. */
    final int maxLength;
    /** Whether any bound on digits is set. */
    final boolean digitBounds;
    /** A {@link #numberPath} of a grammar with neither radix prefixes nor a bound on digits. */
    static final int PLAIN = 0;
    /** A {@link #numberPath} of a grammar with radix prefixes and no bound on digits. */
    static final int PREFIXED = 1;
    /** A {@link #numberPath} of a grammar with a bound on digits, with radix prefixes or without. */
    static final int BOUNDED = 2;
    /**
     * How {@link NumberScanner#number} reads past a number's sign, one field for the two things it asks of every
     * number: {@link #PLAIN}, {@link #PREFIXED} or {@link #BOUNDED}.
     */
    final int numberPath;
    /** The most digits of an integer's {@code decimal-natural}, or {@link Integer#MAX_VALUE} where none is set. */
    final int integerDigits;
    /**
     * The most digits of a decimal's {@code decimal-natural}, a number with a point or an exponent:
     * {@code maxDecimalIntegerDigits}, or {@code maxIntegerDigits} where it is unset, or {@link Integer#MAX_VALUE}. It
     * is never above {@link #integerDigits}, so a run of no more characters than this passes neither.
     */
    final int decimalIntegerDigits;
    /** The most digits after a decimal's point, or {@link Integer#MAX_VALUE} where none is set. */
    final int fractionDigits;

    private NumberGrammar(Builder builder) {
        this.plusSign = builder.plusSign;
        this.leadingPoint = builder.leadingPoint;
        this.separators = builder.separators;
        this.radixPrefixes = builder.radixPrefixes;
        this.nan = builder.nan;
        this.infinity = builder.infinity;
        this.specialValues = nan || infinity;
        this.leadingZeros = builder.leadingZeros;
        this.exponentRefused = builder.exponentRefused;
        this.minLength = builder.minLength;
        this.maxLength = builder.maxLength;
        this.digitBounds = builder.integerDigits != null || builder.decimalIntegerDigits != null
                || builder.fractionDigits != null;
        this.numberPath = this.digitBounds ? BOUNDED : this.radixPrefixes ? PREFIXED : PLAIN;
        this.integerDigits = builder.integerDigits == null ? Integer.MAX_VALUE : builder.integerDigits;
        this.decimalIntegerDigits = builder.decimalIntegerDigits != null ? builder.decimalIntegerDigits
                : this.integerDigits;
        this.fractionDigits = builder.fractionDigits == null ? Integer.MAX_VALUE : builder.fractionDigits;
    }

    /** A builder with every switch off and a bound of {@value #DEFAULT_MAX_LENGTH} code points. */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * The {@code number} {@code text} is.
     *
     * @throws NumberSyntaxException if it is none, with {@link NumberSyntaxException.Reason#CHARACTER} or
     *         {@link NumberSyntaxException.Reason#END}, or {@link NumberSyntaxException.Reason#NAN} or
     *         {@link NumberSyntaxException.Reason#INFINITY} at 0 for a special value the grammar does not read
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
     * Where the {@code number} that opens {@code [begin, end)} of {@code text} ends, for a tokenizer reading one out of
     * a larger text: the index after it, whose character, or the end, continues no {@code number}; or {@code ~index},
     * the bitwise complement, where the text stops being a {@code number} first, at the first character no
     * {@code number} continues with, {@code end} included. The read commits as {@link #parse} does, so {@code 1.x} is
     * refused at {@code x}, not read as {@code 1}.
     *
     * <p>A special value the grammar does not read is refused at {@code begin} wherever a scan that read it would end
     * after it: {@code .nan,} and {@code .nanx} are each {@code ~0}, and {@code -.inf,} is {@code ~0} under
     * {@code allowLeadingPoint} too. That is the refusal {@link #parse} gives {@link NumberSyntaxException.Reason#NAN}
     * or {@link NumberSyntaxException.Reason#INFINITY}. The answer is an index, and holds no reason: whether a
     * refusal at {@code begin} is of a special value or of a character, a caller tells by the text there.
     * {@code .infi} is refused at 0 for its character, since a scan that read special values would refuse it too.
     *
     * <p>No option on a text's length is held here: a scan builds nothing, and its time is linear in what it reads.
     * So it tells whether a text refused for its length has a {@code number}'s form.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public int scan(CharSequence text, int begin, int end) {
        Objects.checkFromToIndex(begin, end, length(text));
        int result = NumberScanner.number(text, begin, end, this);
        return result < 0 && NumberScanner.special(text, begin, end, this) >= 0 ? ~begin : result;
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

    /** Whether {@code text} is a {@code hex-float} of a length the options admit, whatever its value. */
    public boolean isHexFloat(CharSequence text) {
        return isHexFloat(text, 0, length(text));
    }

    /** Whether {@code [begin, end)} of {@code text} is a {@code hex-float} of a length the options admit. */
    public boolean isHexFloat(CharSequence text, int begin, int end) {
        return refusal(Rule.HEX_FLOAT, text, begin, end) == NumberScanner.MATCH;
    }

    enum Rule { NUMBER, RATIONAL, COMPLEX, HEX_FLOAT }

    private static int length(CharSequence text) {
        return Objects.requireNonNull(text, "text").length();
    }

    /**
     * The index {@code rule} refuses {@code [begin, end)} at, or {@link #TOO_SHORT} or {@link #TOO_LONG}, or
     * {@link #NAN_REFUSED}, {@link #INFINITY_REFUSED} or {@link #SPECIAL_VALUE_REFUSED}, or {@link NumberScanner#MATCH}.
     */
    int refusal(Rule rule, CharSequence text, int begin, int end) {
        Objects.checkFromToIndex(begin, end, length(text));
        int length = lengthRefusal(text, begin, end);
        if (length != NumberScanner.MATCH) {
            return length;
        }
        int result = switch (rule) {
            case NUMBER -> NumberScanner.number(text, begin, end, this);
            case RATIONAL -> NumberScanner.rational(text, begin, end, this);
            case COMPLEX -> NumberScanner.complex(text, begin, end, this);
            case HEX_FLOAT -> NumberScanner.hexFloat(text, begin, end, this);
        };
        if (result < 0 && NumberScanner.special(text, begin, end, this) == end) {
            boolean nan = NumberScanner.isNan(text, begin);
            // Only a production that holds no special value refuses one the switches read.
            return (nan ? this.nan : infinity) ? SPECIAL_VALUE_REFUSED : nan ? NAN_REFUSED : INFINITY_REFUSED;
        }
        return NumberScanner.refusal(result, end);
    }

    /**
     * Whether {@code refused}, what {@link #refusal} answers of a range from {@code begin} other than a match, is a
     * syntax refusal, and not one of the text's length.
     */
    static boolean isSyntax(int refused, int begin) {
        return refused >= begin || isSpecial(refused);
    }

    private static boolean isSpecial(int refused) {
        return refused == NAN_REFUSED || refused == INFINITY_REFUSED || refused == SPECIAL_VALUE_REFUSED;
    }

    /** The reason of {@code refused}, a syntax refusal of {@link #refusal} of a range that ends at {@code end}. */
    static Reason reason(int refused, long end) {
        return switch (refused) {
            case NAN_REFUSED -> Reason.NAN;
            case INFINITY_REFUSED -> Reason.INFINITY;
            case SPECIAL_VALUE_REFUSED -> Reason.SPECIAL_VALUE;
            default -> refused == end ? Reason.END : Reason.CHARACTER;
        };
    }

    /** The index of {@code refused}, a syntax refusal of {@link #refusal} of a range from {@code begin}. */
    static int index(int refused, int begin) {
        return isSpecial(refused) ? begin : refused;
    }

    /** {@link #TOO_SHORT} or {@link #TOO_LONG} where an option refuses the length, else {@link NumberScanner#MATCH}. */
    private int lengthRefusal(CharSequence text, int begin, int end) {
        return CodePoints.isShorterThan(text, begin, end, minLength) ? TOO_SHORT
                : CodePoints.isLongerThan(text, begin, end, maxLength) ? TOO_LONG : NumberScanner.MATCH;
    }

    /**
     * What {@code refusal} answers of {@code [begin, end)}, {@code refused} being an index, or what it is refused for
     * where it is none. The one that throws is answered here, where its message can say which of the text and the
     * integer written out {@code maxLength} refused.
     */
    <T> T refuse(NumberRefusal<T> refusal, CharSequence text, int begin, int end, int refused) {
        if (isSyntax(refused, begin)) {
            return refusal.syntax(text, begin, end, reason(refused, end), index(refused, begin));
        }
        Constraint broken = refused == TOO_SHORT ? Constraint.MIN_LENGTH : Constraint.MAX_LENGTH;
        int bound = refused == TOO_SHORT ? minLength : maxLength;
        if (!(refusal instanceof ThrowingRefusal)) {
            return refusal.constraint(text, begin, end, broken, bound);
        }
        // The digits of an integer written out have no count: the text, within the bound, did not break it.
        long count = refused == TOO_MANY_DIGITS ? -1 : CodePoints.length(text, begin, end);
        throw new NumberConstraintException(broken, count, bound, switch (refused) {
            case TOO_SHORT -> "the text is shorter than minLength, " + minLength + " code points";
            case TOO_LONG -> "the text is longer than maxLength, " + maxLength + " code points";
            default -> "the integer has more digits than maxLength, " + maxLength + ", when written out";
        });
    }

    private void refuseUnless(Rule rule, CharSequence text, int begin, int end) {
        int refused = refusal(rule, text, begin, end);
        if (refused != NumberScanner.MATCH) {
            refuse(NumberRefusal.throwing(), text, begin, end, refused);
        }
    }

    /**
     * The options of a {@link NumberGrammar}: its switches, each off until given, its bounds on digits, each unset
     * until given, and its options on a text's length, of which {@code maxLength} alone has a default. An option given
     * twice is the second.
     */
    public static final class Builder {

        private boolean plusSign;
        private boolean leadingPoint;
        private boolean separators;
        private boolean radixPrefixes;
        private boolean nan;
        private boolean infinity;
        private boolean leadingZeros;
        private boolean exponentRefused;
        private int minLength;
        private int maxLength = DEFAULT_MAX_LENGTH;
        private Integer integerDigits;
        private Integer decimalIntegerDigits;
        private Integer fractionDigits;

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
            nan = allow;
            infinity = allow;
            return this;
        }

        /** As {@link #allowSpecialValues}, of {@code .nan} and of the infinities apart. */
        Builder specialValues(boolean allowNan, boolean allowInfinity) {
            nan = allowNan;
            infinity = allowInfinity;
            return this;
        }

        /**
         * Whether a run of decimal digits may open with a zero that other digits follow: {@code 042}, {@code 00},
         * {@code -007.50}, {@code 01/002}. It is read in decimal, never as octal, so {@code 042} is 42. It reaches an
         * integer, a float's integer part, a complex number's magnitudes, and both parts of a rational, whose
         * denominator is still no zero: {@code 1/02} is read, and {@code 1/00} is refused at the denominator's first
         * zero, as without the switch. A based integer's digits and a hex float's take leading zeros without it. A
         * radix prefix is {@code 0x}, {@code 0o} or {@code 0b} alone at the number's start, so with
         * {@link #allowRadixPrefixes} {@code 00x1F} is refused at the {@code x}. A form keeps the zeros as written,
         * and a value read is the number's: {@code 042} is the {@code long} 42, which the JDK writes {@code 42}.
         */
        public Builder allowLeadingZeros(boolean allow) {
            leadingZeros = allow;
            return this;
        }

        /**
         * Whether a decimal's exponent is refused: {@code 1e5}, {@code 1.5E-3} and the exponent of a complex
         * number's magnitude. A {@link NumberGrammar#scan} ends before the {@code e} or {@code E}, and every other
         * read refuses the text there, with {@link NumberSyntaxException.Reason#CHARACTER}. A hex float's {@code p}
         * exponent is no decimal's, and is read as without it.
         */
        public Builder refuseExponent(boolean refuse) {
            exponentRefused = refuse;
            return this;
        }

        /**
         * The fewest code points a text may have: none is refused for being short until it is given. It counts as
         * {@link #maxLength} does, and 0 admits every length. One above {@value #DEFAULT_MAX_LENGTH} is above
         * {@code maxLength}'s default, so a caller that sets it sets {@code maxLength} too.
         */
        public Builder minLength(int codePoints) {
            minLength = codePoints;
            return this;
        }

        /**
         * The most code points a text may have, or the range where one is read: signs, points, separators, prefixes and
         * letters, and both parts of a {@code rational} or a {@code complex}. A character past ASCII is one, a
         * surrogate pair one, and a lone surrogate one. The bound is 1 to {@value #GREATEST_MAX_LENGTH}, and
         * {@value #DEFAULT_MAX_LENGTH} until it is given. {@link NumberGrammar#scan} is not held to it.
         *
         * <p>An {@link IntegerFormat}'s read of a {@code BigInteger} holds it on its value's digits too, where a
         * decimal is read as an integer, since a short text writes many: under the default, {@code 1e127} is read and
         * {@code 1e128} is refused. To bound the size of a value, set the format's {@code max}.
         */
        public Builder maxLength(int codePoints) {
            maxLength = codePoints;
            return this;
        }

        /**
         * The most digits of the {@code decimal-natural} of a {@code number}: the digits before the point, or all of a
         * number with no point and no exponent. It holds a decimal's too, a number with a point or an exponent, unless
         * {@link #maxDecimalIntegerDigits} is given. Leading zeros are counted, so with {@link #allowLeadingZeros}
         * {@code 0000000000000001} has 16. 1 to {@value #GREATEST_MAX_LENGTH}, and unset until it is given; RFC 9651's
         * Integer has 15. Under 3, {@code 1234} is refused {@code CHARACTER} at 3, and with {@link #allowSeparators}
         * {@code 123_4} at the separator, 3, and {@code 1_234} at 4.
         */
        public Builder maxIntegerDigits(int digits) {
            integerDigits = digits;
            return this;
        }

        /**
         * The most digits of the {@code decimal-natural} of a decimal, a {@code number} with a point or an exponent,
         * in place of {@link #maxIntegerDigits}, which it may not be above. 1 to {@value #GREATEST_MAX_LENGTH}, and
         * unset until it is given; RFC 9651's Decimal has 12. A point, or an exponent's {@code e} or {@code E}, after
         * more digits is refused {@code CHARACTER} at itself: under 2, {@code 123.5} and {@code 123e5} are each refused
         * at 3, and {@code 1234} is read where {@code maxIntegerDigits} admits it.
         */
        public Builder maxDecimalIntegerDigits(int digits) {
            decimalIntegerDigits = digits;
            return this;
        }

        /**
         * The most digits after a decimal's point, trailing zeros counted: {@code 1.2340} has four. It holds a
         * fraction opened by its point too, {@code .5} under {@link #allowLeadingPoint}. 1 to
         * {@value #GREATEST_MAX_LENGTH}, and unset until it is given; RFC 9651's Decimal has 3. Under 3,
         * {@code 1.1234} is refused {@code CHARACTER} at 5.
         */
        public Builder maxFractionDigits(int digits) {
            fractionDigits = digits;
            return this;
        }

        /**
         * The grammar of these options.
         *
         * @throws IllegalArgumentException naming the options, where {@code minLength} is negative, {@code maxLength} is
         *         below 1 or above {@value #GREATEST_MAX_LENGTH}, or {@code minLength} is above {@code maxLength}, its
         *         default where none is given; where a bound on digits is given outside 1 to
         *         {@value #GREATEST_MAX_LENGTH}; or where {@code maxDecimalIntegerDigits} is above
         *         {@code maxIntegerDigits}, both given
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
            digitBound("maxIntegerDigits", integerDigits);
            digitBound("maxDecimalIntegerDigits", decimalIntegerDigits);
            digitBound("maxFractionDigits", fractionDigits);
            if (integerDigits != null && decimalIntegerDigits != null && decimalIntegerDigits > integerDigits) {
                throw new IllegalArgumentException("maxDecimalIntegerDigits " + decimalIntegerDigits
                        + " is above maxIntegerDigits " + integerDigits + ", which it narrows");
            }
            return new NumberGrammar(this);
        }

        private static void digitBound(String name, Integer digits) {
            if (digits != null && (digits < 1 || digits > GREATEST_MAX_LENGTH)) {
                throw new IllegalArgumentException(name + " is " + digits + ", and it is 1 to " + GREATEST_MAX_LENGTH);
            }
        }
    }
}
