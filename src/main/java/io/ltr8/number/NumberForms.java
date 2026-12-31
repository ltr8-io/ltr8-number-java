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

    /**
     * {@code form} must be an {@link NumberForm.IntegerForm} or {@link NumberForm.BasedIntegerForm}. A form built by
     * hand is not checked, and one whose digits no grammar reads may throw the JDK's own exception, a
     * {@code NumberFormatException} or a {@code NullPointerException}.
     */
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
     * The exact value of {@code f}, its scale as written, but that a zero's is from 0 to 6,176. A form does not hold
     * the bound of the grammar that read it, so its digits are held to the most a grammar's text has, and its exponent
     * to the range a {@link DecimalFormat} read holds it to. A form built by hand is not checked, and one whose strings
     * no grammar reads may throw the JDK's own exception, a {@code NumberFormatException}, a
     * {@code NullPointerException} or an {@code IndexOutOfBoundsException}, or answer a value for a form no text
     * has.
     *
     * @throws NumberLimitException where the value is not zero and the power of ten of its leading digit is outside
     *         decimal128's, -6,176 to 6,144: {@code 1e6145}, {@code 1e-6177}. Its {@link NumberLimitException#limit()}
     *         is {@link NumberLimitException.Limit#EXPONENT}, its {@link NumberLimitException#bound()} the end passed,
     *         -6,176 or 6,144, and its {@link NumberLimitException#index()} -1, as a read's is
     * @throws ArithmeticException where the form holds more than 1,024 digits, its leading zeros among them and its
     *         separators not, which no grammar's text does
     */
    public static BigDecimal toBigDecimal(NumberForm.FloatForm f) {
        StringBuilder sb = new StringBuilder();
        boolean negative = f.sign().filter(s -> s == NumberForm.Sign.MINUS).isPresent();
        if (negative) {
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
        int digits = e - (negative ? 1 : 0) - (f.fractionDigits().isPresent() ? 1 : 0) - (f.integerPart().isEmpty() ? 1 : 0);
        if (digits > NumberGrammar.GREATEST_MAX_LENGTH) {
            throw new ArithmeticException("the form has more than " + NumberGrammar.GREATEST_MAX_LENGTH + " digits");
        }
        int past = NumberParser.decimal128EndPast(sb, 0, e, sb.length());
        if (past != 0) {
            throw new NumberLimitException(NumberLimitException.Limit.EXPONENT, past, -1);
        }
        return NumberParser.decimal(sb, 0, sb.length());
    }

    /**
     * A {@code float} or {@code double} as the text that reads back to it -- the grammar's own spellings for the
     * three IEEE special values ({@code .nan}, {@code .inf}, {@code -.inf}), which have no Java
     * counterpart: {@code Double#toString} prints {@code NaN}/{@code Infinity}/{@code -Infinity}, none of
     * which the grammar reads.
     *
     * <p>A {@code Float} and a {@code Double} are written exactly: the text, read to the same type, is the same value,
     * a NaN's bits aside. Any other {@code Number} is first narrowed by {@link Number#doubleValue()}, and nothing says
     * what that lost: the {@code Long} {@code 9007199254740993} is written {@code 9.007199254740992E15}, and a
     * {@link BigDecimal} past the largest {@code double} is written {@code .inf}. An integer or a {@code BigDecimal}
     * is written exactly by its own {@code toString}.
     *
     * <p>So every {@code Number} that is, or narrows to, the positive infinity is written {@code .inf}, and every one
     * that is or narrows to the negative infinity {@code -.inf}. The special values are written as {@link FloatFormat}
     * writes them, and each is read back by a grammar with
     * {@code allowSpecialValues} and no other switch.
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
                return f > 0 ? ".inf" : "-.inf";
            }
            return Float.toString(f);
        }
        double d = value.doubleValue();
        if (Double.isNaN(d)) {
            return ".nan";
        }
        if (Double.isInfinite(d)) {
            return d > 0 ? ".inf" : "-.inf";
        }
        return Double.toString(d);
    }
}
