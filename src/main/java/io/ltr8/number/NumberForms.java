package io.ltr8.number;

import java.math.BigDecimal;
import java.math.BigInteger;

/**
 * Extracts the exact magnitude a {@link NumberForm} denotes, as {@link BigInteger}/
 * {@link BigDecimal} -- the one canonicalization step every consumer of a recognized number form
 * needs regardless of what host type it eventually binds to (equivalence between representations,
 * {@code 255}/{@code 0xFF}, holds at this exact-intermediate step and nowhere else). Still not a Java
 * numeric type in the narrowed sense ({@code int}/{@code long}/{@code float}/{@code double}) -- that
 * choice stays with each consumer (narrowing to a target class, or a range check against a constraint)
 * -- but unlike {@link NumberForm} itself, this class does combine digit groups into one exact
 * value, since every consumer needs that same value and duplicating the combination logic per consumer was
 * the alternative.
 */
public final class NumberForms {

    private NumberForms() {
    }

    /** {@code form} must be an {@link NumberForm.IntegerForm} or {@link NumberForm.BasedIntegerForm}. */
    public static BigInteger toBigInteger(NumberForm form) {
        java.util.Optional<NumberForm.Sign> sign;
        String digits;
        int radix;
        if (form instanceof NumberForm.IntegerForm f) {
            sign = f.sign();
            digits = f.digits();
            radix = 10;
        } else if (form instanceof NumberForm.BasedIntegerForm f) {
            sign = f.sign();
            digits = f.digits();
            radix = switch (f.radix()) {
                case HEX -> 16;
                case OCTAL -> 8;
                case BINARY -> 2;
            };
        } else {
            throw new IllegalArgumentException("not an integer form: " + form);
        }
        BigInteger value = new BigInteger(digits.replace("_", ""), radix);
        return sign.filter(s -> s == NumberForm.Sign.MINUS).isPresent() ? value.negate() : value;
    }

    /**
     * The exact value of {@code f}, its scale as written, but that a zero's is never below 0. A form does not hold the
     * limit of the grammar that read it, so its value is held to the greatest a grammar has.
     *
     * @throws ArithmeticException where the value has more than 1,024 digits written out with no exponent:
     *         {@code 1e1024}, {@code 1e-1024}
     */
    public static BigDecimal toBigDecimal(NumberForm.FloatForm f) {
        StringBuilder sb = new StringBuilder();
        if (f.sign().filter(s -> s == NumberForm.Sign.MINUS).isPresent()) {
            sb.append('-');
        }
        sb.append(f.integerPart().map(s -> s.replace("_", "")).orElse("0"));
        f.fractionDigits().ifPresent(frac -> sb.append('.').append(frac.replace("_", "")));
        f.exponent().ifPresent(exp -> {
            sb.append('e');
            if (exp.sign().filter(s -> s == NumberForm.Sign.MINUS).isPresent()) {
                sb.append('-');
            }
            sb.append(exp.digits().replace("_", ""));
        });
        int e = NumberParser.exponentAt(sb, 0, sb.length());
        if (NumberParser.writtenOut(sb, 0, e, sb.length()) > NumberGrammar.GREATEST_MAX_LENGTH) {
            throw new ArithmeticException("the value has more than " + NumberGrammar.GREATEST_MAX_LENGTH
                    + " digits when written out");
        }
        return NumberParser.decimal(sb, 0, sb.length());
    }

    /**
     * A {@code float} or {@code double} as the text that reads back to it -- the grammar's own spellings for the
     * three IEEE special values ({@code .nan}, {@code +.inf}, {@code -.inf}), which have no Java
     * counterpart: {@code Double#toString} prints {@code NaN}/{@code Infinity}/{@code -Infinity}, none of
     * which the grammar reads.
     *
     * <p>A {@code Float} and a {@code Double} are written exactly: the text, read to the same type, is the same value,
     * a NaN's bits aside. Any other {@code Number} is first narrowed by {@link Number#doubleValue()}, and nothing says
     * what that lost: the {@code Long} {@code 9007199254740993} is written {@code 9.007199254740992E15}, and a
     * {@link BigDecimal} past the largest {@code double} is written {@code +.inf}. An integer or a {@code BigDecimal}
     * is written exactly by its own {@code toString}.
     *
     * <p>A {@code Float} is formatted via {@link Float#toString()} directly rather than widened to
     * {@code double} first -- widening introduces noise digits {@code Double#toString} would then print
     * correctly for the widened value and wrongly for the original.
     *
     * <p>It is the number grammar's, not any one writer's: every writer of a {@code float} or {@code double}
     * needs the same spelling, and two copies of a three-case table is how they come to disagree.
     */
    public static String floatToken(Number value) {
        if (value instanceof Float f) {
            if (Float.isNaN(f)) {
                return ".nan";
            }
            if (Float.isInfinite(f)) {
                return f > 0 ? "+.inf" : "-.inf";
            }
            return Float.toString(f);
        }
        double d = value.doubleValue();
        if (Double.isNaN(d)) {
            return ".nan";
        }
        if (Double.isInfinite(d)) {
            return d > 0 ? "+.inf" : "-.inf";
        }
        return Double.toString(d);
    }
}
