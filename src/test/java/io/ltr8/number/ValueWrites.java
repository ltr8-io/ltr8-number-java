package io.ltr8.number;

import io.ltr8.number.HubAnswers.Answer;
import io.ltr8.number.HubAnswers.Judgement;
import io.ltr8.number.HubAnswers.Kind;
import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * The writes of {@code binary64}, {@code binary32}, {@code decimal}, {@code complex} and {@code rational}, where the
 * README says the format writes: of the value an accepted case reads, where the README says its reads hold
 * {@code written}; of a {@code value} case; and of the value of a text refused for a constraint on the value, read
 * again. Each is asked through every write of the format of a type that holds the value, its check, of the format's
 * own exceptions, of a caller's refusal and, without options, of {@code STANDARD}.
 */
final class ValueWrites {

    /** The constraints on the value of each format, whose refusal is read again and written (the README, Writing). */
    static final Map<String, Set<String>> ON_THE_VALUE = Map.of(
            "binary64", Set.of("min", "exclusive_min", "max", "exclusive_max"),
            "binary32", Set.of("min", "exclusive_min", "max", "exclusive_max"),
            "decimal", Set.of("min", "exclusive_min", "max", "exclusive_max", "multiple_of"));

    /** The formats whose written text has runs of digits the three bounds judge (The bounds of a run of digits). */
    static final Set<String> RUNS = Set.of("binary64", "binary32", "decimal");

    private ValueWrites() {
    }

    /**
     * A write of a value of a type, its check, and the arguments after the sink that the type gives the value, or null
     * where the type holds none of it.
     */
    record Host(String write, String check, Function<Object, Object[]> of) {
    }

    private static Object[] of(Object... args) {
        return args;
    }

    private static Object[] exact(double value) {
        // A BigDecimal holds no special value and no negative zero, whose writes are the double's alone.
        return Double.isFinite(value) && Double.doubleToRawLongBits(value) != Double.doubleToRawLongBits(-0.0)
                ? of(new BigDecimal(value)) : null;
    }

    private static Object[] longs(BigDecimal real, BigDecimal imaginary) {
        return real.scale() == 0 && imaginary.scale() == 0 && real.unscaledValue().bitLength() < 64
                && imaginary.unscaledValue().bitLength() < 64 ? of(real.longValueExact(), imaginary.longValueExact())
                : null;
    }

    /** The hosts of each format, as the hub's {@code docs/surface.md} names them, the format's own type first. */
    @SuppressWarnings("unchecked")
    static final Map<String, List<Host>> HOSTS = Map.of(
            "binary64", List.of(
                    new Host("FloatFormat.write(StringBuilder, double)", "FloatFormat.isWritable(double)", v -> of(v)),
                    new Host("FloatFormat.write(StringBuilder, BigDecimal)", "FloatFormat.isWritable(BigDecimal)",
                            v -> exact((Double) v))),
            "binary32", List.of(
                    new Host("FloatFormat.write(StringBuilder, float)", "FloatFormat.isWritable(float)", v -> of(v)),
                    new Host("FloatFormat.write(StringBuilder, BigDecimal)", "FloatFormat.isWritable(BigDecimal)",
                            v -> exact((Float) v))),
            "decimal", List.of(new Host("DecimalFormat.write(StringBuilder, BigDecimal)",
                    "DecimalFormat.isWritable(BigDecimal)", v -> of(v))),
            "complex", List.of(
                    new Host("ComplexFormat.write(StringBuilder, Complex)", "ComplexFormat.isWritable(Complex)",
                            v -> of(new Complex(((List<BigDecimal>) v).get(0), ((List<BigDecimal>) v).get(1)))),
                    new Host("ComplexFormat.write(StringBuilder, BigDecimal, BigDecimal)",
                            "ComplexFormat.isWritable(BigDecimal, BigDecimal)",
                            v -> of(((List<BigDecimal>) v).get(0), ((List<BigDecimal>) v).get(1))),
                    new Host("ComplexFormat.write(StringBuilder, long, long)", "ComplexFormat.isWritable(long, long)",
                            v -> longs(((List<BigDecimal>) v).get(0), ((List<BigDecimal>) v).get(1)))),
            "rational", List.of(
                    new Host("RationalFormat.write(StringBuilder, Rational)", "RationalFormat.isWritable(Rational)",
                            v -> of(new Rational(((List<BigInteger>) v).get(0), ((List<BigInteger>) v).get(1)))),
                    new Host("RationalFormat.write(StringBuilder, BigInteger, BigInteger)",
                            "RationalFormat.isWritable(BigInteger, BigInteger)",
                            v -> of(((List<BigInteger>) v).get(0), ((List<BigInteger>) v).get(1))),
                    new Host("RationalFormat.write(StringBuilder, long, long)", "RationalFormat.isWritable(long, long)",
                            v -> ((List<BigInteger>) v).stream().allMatch(t -> t.bitLength() < 64)
                                    ? of(((List<BigInteger>) v).get(0).longValueExact(),
                                    ((List<BigInteger>) v).get(1).longValueExact()) : null)));

    /** The hosts of {@code format} that hold {@code value}, each with its arguments. */
    static List<Map.Entry<Host, Object[]>> hosts(String format, Object value) {
        List<Map.Entry<Host, Object[]>> held = new ArrayList<>();
        for (Host host : HOSTS.get(format)) {
            Object[] args = host.of().apply(value);
            if (args != null) {
                held.add(Map.entry(host, args));
            }
        }
        return held;
    }

    /** The value of a case, a {@code value}'s or an accepted read's, as the reader's writes take it. */
    static Object value(Case c) {
        Object v = c.value() != null ? c.value() : c.accepted();
        return switch (c.format()) {
            case "binary64" -> Double.longBitsToDouble(Long.parseUnsignedLong((String) v, 16));
            case "binary32" -> Float.intBitsToFloat(Integer.parseUnsignedInt((String) v, 16));
            case "decimal" -> HubVectorsTest.decimal(v);
            case "complex" -> c.value() != null ? List.of(HubVectorsTest.decimal(((Map<?, ?>) v).get("real")),
                    HubVectorsTest.decimal(((Map<?, ?>) v).get("imaginary"))) : HubVectorsTest.complexParts(v);
            default -> List.of(new BigInteger((String) ((Map<?, ?>) v).get("numerator")),
                    new BigInteger((String) ((Map<?, ?>) v).get("denominator")));
        };
    }

    /**
     * The judgement of a write: the case's {@code f}, {@code caller} and {@code standard}, and {@code make}, which
     * makes a format of another case's options, of the case's own format, for a write with an option left out.
     */
    record Formats(Object f, Object caller, Object standard, Function<Case, Object> make) {
    }

    static void ask(Judgement j, Case c, Formats formats, Set<String> heldWritten, Map<String, Set<String>> exact) {
        if (c.value() != null || c.accepted() != null && heldWritten.contains(c.format())) {
            HubAnswers.tally("write asked: " + c.format());
        }
        if (c.value() != null) {
            writes(j, c, "write", formats, value(c), c.written() != null ? Answer.value(c.written())
                    : HubVectorsTest.refused(c, false));
        } else if (c.accepted() != null && heldWritten.contains(c.format())) {
            Object value = value(c);
            IntegerWrites.Spelling spelling = spelling(c, exact);
            if (spelling == null) {
                writes(j, c, "write", formats, value, Answer.value(c.written()));
                readBack(j, c, "read back", formats);
            } else {
                HubAnswers.spelling(c.id());
                HubAnswers.tally("spelling out of bounds asked: " + c.format() + ", " + spelling.refused().name());
                writes(j, c, "write", formats, value, spelling.refused());
                Map<String, Object> options = IntegerWrites.lifted(c, k -> spelling(k, exact));
                if (options != null) {
                    Formats lifted = new Formats(formats.make().apply(with(c, options)), null, null, formats.make());
                    writes(j, c, "lifted write", lifted, value, Answer.value(c.written()));
                    readBack(j, c, "lifted read back", lifted);
                } else {
                    HubAnswers.tally("lifted write not asked: written past the ceiling");
                }
            }
        } else if (c.input() != null && onTheValue(c)) {
            again(j, c, formats);
        }
    }

    static Case with(Case c, Map<String, Object> options) {
        return new Case(c.id(), c.format(), options, c.input(), c.octets(), c.value(), c.refused(), c.accepted(),
                c.written());
    }

    /** Whether the case is refused for a constraint on its format's value. */
    static boolean onTheValue(Case c) {
        HubSuite.Refusal refused = c.refused();
        return refused != null && refused.constraint() != null
                && ON_THE_VALUE.getOrDefault(c.format(), Set.of()).contains(refused.constraint());
    }

    /**
     * Where {@code text}, written, breaks a bound of the case that a read of it would judge before the bounds of the
     * value: a length, by its code points, then a run of digits; the refusal, and the option, or null.
     */
    static IntegerWrites.Spelling rule(Case c, String text) {
        long count = text.codePointCount(0, text.length());
        Object least = c.option("min_length");
        if (least != null && count < HubSuite.longValue(least)) {
            return new IntegerWrites.Spelling(length(Constraint.MIN_LENGTH, count, HubSuite.longValue(least)),
                    "min_length");
        }
        Object most = c.option("max_length");
        long bound = most == null ? HubVectorsTest.DEFAULT_MAX_LENGTH : HubSuite.longValue(most);
        if (count > bound) {
            return new IntegerWrites.Spelling(length(Constraint.MAX_LENGTH, count, bound),
                    most == null ? null : "max_length");
        }
        String run = RUNS.contains(c.format()) ? run(c, text) : null;
        return run == null ? null : new IntegerWrites.Spelling(Answer.refused(Kind.SYNTAX, "CHARACTER", null, null,
                null, false), run);
    }

    private static Answer length(Constraint constraint, long count, long bound) {
        return Answer.refused(Kind.CONSTRAINT, constraint.name(), null, count, bound, false);
    }

    /**
     * The bound on a run of digits that {@code text} breaks, as the README's The bounds on digits counts them: the
     * integer digits under {@code max_decimal_integer_digits} where the text has a point or an exponent and it is set,
     * and under {@code max_integer_digits} otherwise; then the digits after the point; or null. A special value has
     * none.
     */
    static String run(Case c, String text) {
        String t = text.startsWith("-") ? text.substring(1) : text;
        if (t.startsWith(".")) {
            return null;
        }
        int e = t.indexOf('e');
        String mantissa = e < 0 ? t : t.substring(0, e);
        int point = mantissa.indexOf('.');
        String whole = point < 0 ? mantissa : mantissa.substring(0, point);
        String fraction = point < 0 ? "" : mantissa.substring(point + 1);
        boolean decimal = point >= 0 || e >= 0;
        String bound = decimal && c.option("max_decimal_integer_digits") != null ? "max_decimal_integer_digits"
                : "max_integer_digits";
        if (c.option(bound) != null && whole.length() > HubSuite.longValue(c.option(bound))) {
            return bound;
        }
        if (c.option("max_fraction_digits") != null
                && fraction.length() > HubSuite.longValue(c.option("max_fraction_digits"))) {
            return "max_fraction_digits";
        }
        return null;
    }

    /**
     * The spelling out of bounds of an accepted case, by the contract: {@code written} breaks a length or a run of
     * digits of the case's own, in the read's order; or else a bound of a text's exact value the case sets, where the
     * suite holds a case of the same format and options whose {@code input} is {@code written}, refused for that bound
     * alone ({@link #partner}); or null where it breaks none.
     */
    static IntegerWrites.Spelling spelling(Case c, Map<String, Set<String>> exact) {
        IntegerWrites.Spelling ruled = rule(c, c.written());
        if (ruled != null) {
            return ruled;
        }
        for (Map.Entry<String, Set<String>> bound : new TreeMap<>(exact).entrySet()) {
            if (bound.getValue().contains(c.format()) && c.option(bound.getKey()) != null
                    && partner(c, bound.getKey()) != null) {
                return new IntegerWrites.Spelling(Answer.refused(Kind.CONSTRAINT,
                        bound.getKey().toUpperCase(Locale.ROOT), null, null, null, false), bound.getKey());
            }
        }
        return null;
    }

    /** The suite's cases refused for a bound alone, by {@link #key}, to the case: the partners a reader looks for. */
    private static volatile Map<String, Case> partners = Map.of();

    static void partners(List<Case> cases) {
        Map<String, Case> found = new TreeMap<>();
        for (Case c : cases) {
            if (c.input() != null && c.refused() != null && c.refused().constraint() != null) {
                found.putIfAbsent(key(c.format(), c.options(), c.input(), c.refused().constraint()), c);
            }
        }
        partners = Map.copyOf(found);
    }

    private static String key(String format, Map<String, Object> options, String text, String constraint) {
        return format + "\u0000" + new TreeMap<>(options == null ? Map.of() : options) + "\u0000" + text + "\u0000"
                + constraint;
    }

    /**
     * The case of the same format and options as {@code c} whose {@code input} is {@code c}'s {@code written}, refused
     * for {@code bound} alone, or null: never {@code c} itself, whose {@code written} may be its {@code input}.
     */
    static Case partner(Case c, String bound) {
        Case found = partners.get(key(c.format(), c.options(), c.written(), bound));
        return found == null || found.id().equals(c.id()) ? null : found;
    }

    /**
     * The write again of a case refused for a constraint on the value: the text read again with the case's options
     * but those on the value, and the value read, where one is, written through every write of the format of all the
     * case's options, refused for a length or a run the text that write gives breaks, or else for the case's
     * constraint. A text refused again asks no write.
     */
    private static void again(Judgement j, Case c, Formats formats) {
        Map<String, Object> options = new TreeMap<>(c.options());
        options.keySet().removeAll(ON_THE_VALUE.get(c.format()));
        Object without = formats.make().apply(with(c, options));
        String read = switch (c.format()) {
            case "binary64" -> "FloatFormat.readDouble(CharSequence)";
            case "binary32" -> "FloatFormat.readFloat(CharSequence)";
            default -> "DecimalFormat.readBigDecimal(CharSequence)";
        };
        Object value = j.oracle("again", () -> {
            try {
                return Forms.call(without, read, c.input());
            } catch (NumberParserException e) {
                return null;
            }
        });
        if (value == null) {
            HubAnswers.tally("refused again: " + c.format() + ", " + c.refused().constraint());
            return;
        }
        HubAnswers.tally("written again: " + c.format() + ", " + c.refused().constraint());
        IntegerWrites.Spelling ruled = rule(c, text(c, value));
        writes(j, c, "again", formats, value, ruled != null ? ruled.refused() : HubVectorsTest.refused(c, false));
    }

    /** The text a format writes of {@code value} by the README's Writing: a float's, or a decimal's. */
    static String text(Case c, Object value) {
        boolean plain = Boolean.TRUE.equals(c.option("refuse_exponent"));
        return switch (value) {
            case Double d -> floatText(d, Double.toString(d), plain, s -> Double.parseDouble(s) == d);
            case Float f -> floatText(f, Float.toString(f), plain, s -> Float.parseFloat(s) == f);
            case BigDecimal d -> decimalText(d, plain);
            default -> throw new IllegalStateException("no text of " + value);
        };
    }

    /** A decimal's text: the General Decimal Arithmetic's scientific string, lower case, or plain under the switch. */
    static String decimalText(BigDecimal value, boolean plain) {
        if (value.signum() == 0 && value.scale() < 0) {
            return "0";
        }
        return plain ? value.toPlainString() : value.toString().toLowerCase(Locale.ROOT);
    }

    /**
     * A float's text in ECMAScript's layout, from the JDK's shortest digits, {@code shown}: the JDK gives two digits
     * where one reads back but a second is nearer the float, and ECMAScript the one, so a pair is cut to one where one
     * reads back, by {@code reads}.
     */
    static String floatText(double value, String shown, boolean plain, java.util.function.Predicate<String> reads) {
        if (Double.isNaN(value)) {
            return ".nan";
        }
        if (Double.isInfinite(value)) {
            return value > 0 ? ".inf" : "-.inf";
        }
        if (value == 0) {
            return 1 / value < 0 ? "-0" : "0";
        }
        boolean negative = shown.startsWith("-");
        String s = negative ? shown.substring(1) : shown;
        int e = s.indexOf('E');
        String mantissa = e < 0 ? s : s.substring(0, e);
        int exponent = e < 0 ? 0 : Integer.parseInt(s.substring(e + 1));
        int point = mantissa.indexOf('.');
        String digits = mantissa.replace(".", "");
        int n = (point < 0 ? mantissa.length() : point) + exponent;
        while (digits.startsWith("0")) {
            digits = digits.substring(1);
            n--;
        }
        while (digits.endsWith("0")) {
            digits = digits.substring(0, digits.length() - 1);
        }
        if (digits.length() == 2) {
            BigDecimal exact = new BigDecimal(value).abs();
            String best = null;
            BigDecimal nearest = null;
            for (int d : new int[] {digits.charAt(0) - '0', digits.charAt(0) - '0' + 1}) {
                String one = d == 10 ? "1" : String.valueOf(d);
                int at = d == 10 ? n + 1 : n;
                String text = (negative ? "-" : "") + "0." + one + "e" + at;
                if (reads.test(text)) {
                    BigDecimal off = new BigDecimal("0." + one + "e" + at).subtract(exact).abs();
                    if (nearest == null || off.compareTo(nearest) < 0) {
                        best = one;
                        nearest = off;
                        n = at;
                    }
                }
            }
            if (best != null) {
                digits = best;
            }
        }
        int k = digits.length();
        String text;
        if (plain || k <= n && n <= 21) {
            text = n >= k ? digits + "0".repeat(n - k) : n > 0 ? digits.substring(0, n) + "." + digits.substring(n)
                    : "0." + "0".repeat(-n) + digits;
        } else if (0 < n && n <= 21) {
            text = digits.substring(0, n) + "." + digits.substring(n);
        } else if (-6 < n && n <= 0) {
            text = "0." + "0".repeat(-n) + digits;
        } else {
            text = digits.charAt(0) + (k > 1 ? "." + digits.substring(1) : "") + "e" + (n - 1 >= 0 ? "+" : "-")
                    + Math.abs(n - 1);
        }
        return (negative ? "-" : "") + text;
    }

    /** The read of each format that reads {@code written} back, and the view of its value as a case states it. */
    private static final Map<String, Map.Entry<String, Function<Object, Object>>> READ_BACK = Map.of(
            "binary64", Map.entry("FloatFormat.readDouble", HubVectorsTest::typedValue),
            "binary32", Map.entry("FloatFormat.readFloat", HubVectorsTest::typedValue),
            "decimal", Map.entry("DecimalFormat.readBigDecimal", HubVectorsTest::typedValue),
            "complex", Map.entry("ComplexFormat.readComplex", v -> v));

    /**
     * Reads {@code written} back through each format that wrote it, held to the value the case's read gave (Judging a
     * case, Accepted): a complex's as its two parts, whose signs a zero does not keep.
     */
    private static void readBack(Judgement j, Case c, String site, Formats formats) {
        HubAnswers.tally("written read back: " + c.format());
        Map.Entry<String, Function<Object, Object>> read = READ_BACK.get(c.format());
        Answer expected = Answer.value(c.format().equals("complex") ? HubVectorsTest.complexValue(c.accepted())
                : c.accepted());
        HubVectorsTest.readBack(j, c, site, formats.f(), read.getKey(), read.getValue(), expected);
        if (formats.caller() != null) {
            HubVectorsTest.readBack(j, c, "caller " + site, formats.caller(), read.getKey(), read.getValue(), expected);
        }
        if (formats.standard() != null) {
            HubVectorsTest.readBack(j, c, site, formats.standard(), read.getKey(), read.getValue(), expected);
        }
    }

    /** The name of the read that reads {@code written} back, of the format of {@code c}. */
    static String readBackForm(Case c) {
        return READ_BACK.get(c.format()).getKey() + "(CharSequence) of String";
    }

    /**
     * Writes {@code value} through every write of the formats of a type that holds it, at {@code site}, each held to
     * {@code expected}, and asks each check, held to whether it writes.
     */
    static void writes(Judgement j, Case c, String site, Formats formats, Object value, Answer expected) {
        List<Object[]> targets = new ArrayList<>();
        targets.add(new Object[] {"", formats.f()});
        if (formats.caller() != null) {
            targets.add(new Object[] {"caller ", formats.caller()});
        }
        if (formats.standard() != null) {
            targets.add(new Object[] {"", formats.standard()});
        }
        for (Map.Entry<Host, Object[]> held : hosts(c.format(), value)) {
            Host host = held.getKey();
            Object[] args = held.getValue();
            for (Object[] target : targets) {
                if (site.equals("again")) {
                    HubAnswers.tally("again writes asked");
                }
                Object[] withSink = new Object[args.length + 1];
                System.arraycopy(args, 0, withSink, 1, args.length);
                j.ask(target[0] + site, expected, () -> HubAnswers.write(sink -> {
                    withSink[0] = sink;
                    Forms.call(target[1], host.write(), withSink);
                }, null));
                j.ask(target[0] + site + " check", Answer.value(expected.isValue()), () -> HubAnswers.check(
                        () -> Forms.check(target[1], host.check(), args)));
            }
        }
    }
}
