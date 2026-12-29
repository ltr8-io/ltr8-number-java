package io.ltr8.number;

import io.ltr8.number.HubAnswers.Answer;
import io.ltr8.number.HubAnswers.Answering;
import io.ltr8.number.HubAnswers.Judgement;
import io.ltr8.number.HubAnswers.Kind;
import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import java.math.BigInteger;
import java.nio.CharBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * The writes of {@code int64}, {@code uint64} and {@code integer}, which the README says are written: of the value an
 * accepted case reads, of a {@code value} case, of the value of a text refused for a constraint on the value, read
 * again, and of a text. Each write of a value is asked through every write of the format of the value's host type, the
 * narrower ones where the value fits them, and its check; of the format's own exceptions, of a caller's refusal and,
 * without options, of {@code STANDARD}.
 */
final class IntegerWrites {

    /** The constraints of the three that judge the value: the bounds, the step and a size. */
    static final Set<String> ON_THE_VALUE = Set.of("min", "exclusive_min", "max", "exclusive_max", "multiple_of",
            "size");

    private IntegerWrites() {
    }

    static void ask(Judgement j, Case c, IntegerFormat f, IntegerFormat caller, Answering answering,
                    IntegerFormat standard) {
        if (c.accepted() != null) {
            BigInteger value = new BigInteger((String) c.accepted());
            Spelling spelling = spelling(c);
            if (spelling == null) {
                writes(j, c, "write", f, caller, standard, value, Answer.value(c.written()));
                readBack(j, c, "read back", f, caller, standard);
            } else {
                HubAnswers.spelling(c.id());
                writes(j, c, "write", f, caller, standard, value, spelling.refused());
                Map<String, Object> options = lifted(c, IntegerWrites::spelling);
                if (options != null) {
                    IntegerFormat lifted = HubVectorsTest.integerBuilder(c, options).build();
                    writes(j, c, "lifted write", lifted, null, null, value, Answer.value(c.written()));
                    readBack(j, c, "lifted read back", lifted, null, null);
                } else {
                    HubAnswers.tally("lifted write not asked: written past the ceiling");
                }
            }
        } else if (c.value() != null) {
            BigInteger value = new BigInteger((String) c.value());
            writes(j, c, "write", f, caller, standard, value, c.written() != null ? Answer.value(c.written())
                    : HubVectorsTest.refused(c, false));
        } else if (c.input() != null && onTheValue(c)) {
            again(j, c, f, caller);
        }
        if (c.format().equals("integer") && c.input() != null) {
            text(j, c, f, caller, standard);
        }
    }

    /** Whether the case is refused for a constraint on the value: a bound, the step, a size, or a length of two units. */
    static boolean onTheValue(Case c) {
        HubSuite.Refusal refused = c.refused();
        return refused != null && refused.constraint() != null && (ON_THE_VALUE.contains(refused.constraint())
                || c.format().equals("integer") && refused.constraint().equals("max_length")
                && refused.count() == null);
    }

    /** The case's options read again: those that judge the text, a length of two units the value broke left out. */
    static Map<String, Object> againOptions(Case c) {
        Map<String, Object> options = new TreeMap<>(c.options());
        options.keySet().removeAll(ON_THE_VALUE);
        if (c.refused().constraint().equals("max_length")) {
            options.remove("max_length");
        }
        return options;
    }

    /**
     * Whether the options read again admit a text: a {@code min_length} left above the default {@code max_length},
     * where the case set a greater one that the value broke, admits none.
     */
    static boolean readAgain(Case c) {
        Map<String, Object> options = againOptions(c);
        long least = options.get("min_length") == null ? 0 : HubSuite.longValue(options.get("min_length"));
        long most = options.get("max_length") == null ? HubVectorsTest.DEFAULT_MAX_LENGTH
                : HubSuite.longValue(options.get("max_length"));
        return least <= most;
    }

    /**
     * A spelling out of bounds: the refusal of the write of the value read, and the option whose bound it is where the
     * case sets it, or null where the bound is a default.
     */
    record Spelling(Answer refused, String set) {
    }

    /**
     * The spelling out of bounds of an accepted case, by the contract: {@code written} breaks a bound of the case's
     * own, a length by its code points or a run of digits by its digits, in the read's order; or null where it breaks
     * none.
     */
    static Spelling spelling(Case c) {
        String written = c.written();
        long count = written.codePointCount(0, written.length());
        Object least = c.option("min_length");
        if (least != null && count < HubSuite.longValue(least)) {
            return new Spelling(length(Constraint.MIN_LENGTH, count, HubSuite.longValue(least)), "min_length");
        }
        Object most = c.option("max_length");
        long bound = most == null ? HubVectorsTest.DEFAULT_MAX_LENGTH : HubSuite.longValue(most);
        if (count > bound) {
            return new Spelling(length(Constraint.MAX_LENGTH, count, bound), most == null ? null : "max_length");
        }
        Object digits = c.option("max_integer_digits");
        if (digits != null && written.replace("-", "").length() > HubSuite.longValue(digits)) {
            return new Spelling(Answer.refused(Kind.SYNTAX, "CHARACTER", null, null, null, false),
                    "max_integer_digits");
        }
        return null;
    }

    /**
     * The options of the format that writes a spelling out of bounds (the contract's A spelling out of bounds): the
     * case's, each bound {@code written} breaks lifted, a {@code max_length}, set or by its default, to the ceiling,
     * and any other left out; or null where {@code written} is past the ceiling, and the refused write is all that is
     * asked. {@code rule} is the spelling of the format, asked again of the options lifted so far.
     */
    static Map<String, Object> lifted(Case c, Function<Case, Spelling> rule) {
        String written = c.written();
        if (written.codePointCount(0, written.length()) > HubVectorsTest.MAX_LENGTH_CEILING) {
            return null;
        }
        Map<String, Object> options = new TreeMap<>(c.options() == null ? Map.of() : c.options());
        for (Spelling broken = rule.apply(c); broken != null; broken = rule.apply(ValueWrites.with(c, options))) {
            if (broken.refused().name().equals(Constraint.MAX_LENGTH.name())) {
                options.put("max_length", BigInteger.valueOf(HubVectorsTest.MAX_LENGTH_CEILING));
            } else if (broken.set() == null || options.remove(broken.set()) == null) {
                throw new IllegalStateException("fault of the reader: " + c.id() + " breaks " + broken.refused()
                        + ", which no option lifts");
            }
        }
        return options;
    }

    /** The read of each format, and the view of its value as a case states it, that reads {@code written} back. */
    private static final Map<String, Map.Entry<String, Function<Object, Object>>> READ_BACK = Map.of(
            "int64", Map.entry("IntegerFormat.readLong", Object::toString),
            "uint64", Map.entry("IntegerFormat.readUnsignedLong", v -> Long.toUnsignedString((Long) v)),
            "integer", Map.entry("IntegerFormat.readBigInteger", Object::toString));

    /**
     * Reads {@code written} back through each format that wrote it, held to the value the case's read gave (Judging a
     * case, Accepted).
     */
    private static void readBack(Judgement j, Case c, String site, IntegerFormat f, IntegerFormat caller,
                                 IntegerFormat standard) {
        HubAnswers.tally("written read back: " + c.format());
        Map.Entry<String, Function<Object, Object>> read = READ_BACK.get(c.format());
        HubVectorsTest.readBack(j, c, site, f, read.getKey(), read.getValue(), Answer.value(c.accepted()));
        if (caller != null) {
            HubVectorsTest.readBack(j, c, "caller " + site, caller, read.getKey(), read.getValue(),
                    Answer.value(c.accepted()));
        }
        if (standard != null) {
            HubVectorsTest.readBack(j, c, site, standard, read.getKey(), read.getValue(), Answer.value(c.accepted()));
        }
    }

    /** The name of the read that reads {@code written} back, of the format of {@code c}. */
    static String readBackForm(Case c) {
        return READ_BACK.get(c.format()).getKey() + "(CharSequence) of String";
    }

    private static Answer length(Constraint constraint, long count, long bound) {
        return Answer.refused(Kind.CONSTRAINT, constraint.name(), null, count, bound, false);
    }

    /**
     * The write again of a case refused for a constraint on the value: the text read again with the case's options
     * but those on the value, a length of two units among them where the value broke it, which is left at its default;
     * and the value read, where one is, written through every write of the format of all the case's options, each
     * refused as the rule of a write says: for a length the case sets that the text the write would write breaks, or
     * for the case's constraint, with the count of that text where it is a length. A text refused again asks no write.
     */
    private static void again(Judgement j, Case c, IntegerFormat f, IntegerFormat caller) {
        Map<String, Object> options = againOptions(c);
        IntegerFormat without;
        try {
            without = HubVectorsTest.integerBuilder(c, options).build();
        } catch (IllegalArgumentException e) {
            // A length left out holds its default, which may leave the case's other length no text to admit: a
            // min_length of 200 under the default max_length of 128 makes no format, which reads nothing again.
            HubAnswers.tally("refused again: " + c.refused().constraint());
            return;
        }
        String read = switch (c.format()) {
            case "int64" -> "IntegerFormat.readLong(CharSequence)";
            case "uint64" -> "IntegerFormat.readUnsignedLong(CharSequence)";
            default -> "IntegerFormat.readBigInteger(CharSequence)";
        };
        BigInteger value = j.oracle("again", () -> {
            try {
                Object answer = Forms.call(without, read, c.input());
                return switch (answer) {
                    case Long l when c.format().equals("uint64") -> new BigInteger(Long.toUnsignedString(l));
                    case Long l -> BigInteger.valueOf(l);
                    default -> (BigInteger) answer;
                };
            } catch (NumberParserException e) {
                return null;
            }
        });
        if (value == null) {
            HubAnswers.tally("refused again: " + c.refused().constraint());
            return;
        }
        HubAnswers.tally("written again: " + c.refused().constraint());
        String text = value.toString();
        long count = text.codePointCount(0, text.length());
        Answer expected;
        Object least = c.option("min_length");
        Object most = c.option("max_length");
        long bound = most == null ? HubVectorsTest.DEFAULT_MAX_LENGTH : HubSuite.longValue(most);
        if (least != null && count < HubSuite.longValue(least)) {
            expected = length(Constraint.MIN_LENGTH, count, HubSuite.longValue(least));
        } else if (count > bound) {
            expected = length(Constraint.MAX_LENGTH, count, bound);
        } else {
            expected = HubVectorsTest.refused(c, false);
        }
        writes(j, c, "again", f, caller, null, value, expected);
    }

    /** A host type's write of a value, its check, and the range of values the type holds. */
    record Host(String write, String check, BigInteger least, BigInteger greatest, boolean unsigned) {
        boolean holds(BigInteger value) {
            return value.compareTo(least) >= 0 && value.compareTo(greatest) <= 0;
        }

        Object of(BigInteger value) {
            return switch (write.substring(write.indexOf(", ") + 2, write.length() - 1)) {
                case "long" -> value.longValue();
                case "int" -> value.intValue();
                case "short" -> value.shortValue();
                case "byte" -> value.byteValue();
                default -> value;
            };
        }
    }

    private static BigInteger two(int bits) {
        return BigInteger.ONE.shiftLeft(bits);
    }

    /** The host types each of the three is written of, its own first. */
    static final Map<String, List<Host>> HOSTS = Map.of(
            "int64", List.of(
                    signed("IntegerFormat.write(StringBuilder, long)", "IntegerFormat.isWritable(long)", 64),
                    signed("IntegerFormat.write(StringBuilder, int)", "IntegerFormat.isWritable(int)", 32),
                    signed("IntegerFormat.write(StringBuilder, short)", "IntegerFormat.isWritable(short)", 16),
                    signed("IntegerFormat.write(StringBuilder, byte)", "IntegerFormat.isWritable(byte)", 8)),
            "uint64", List.of(
                    unsigned("IntegerFormat.writeUnsigned(StringBuilder, long)", "IntegerFormat.isWritableUnsigned(long)",
                            64),
                    unsigned("IntegerFormat.writeUnsigned(StringBuilder, int)", "IntegerFormat.isWritableUnsigned(int)",
                            32)),
            "integer", List.of(new Host("IntegerFormat.write(StringBuilder, BigInteger)",
                    "IntegerFormat.isWritable(BigInteger)", null, null, false)));

    private static Host signed(String write, String check, int bits) {
        return new Host(write, check, two(bits - 1).negate(), two(bits - 1).subtract(BigInteger.ONE), false);
    }

    private static Host unsigned(String write, String check, int bits) {
        return new Host(write, check, BigInteger.ZERO, two(bits).subtract(BigInteger.ONE), true);
    }

    /** The host types of {@code format} that hold {@code value}: an {@code integer}'s holds every value. */
    static List<Host> hosts(String format, BigInteger value) {
        return HOSTS.get(format).stream().filter(h -> h.least() == null || h.holds(value)).toList();
    }

    /**
     * Writes {@code value} through every write of {@code f}, {@code caller} and {@code standard} of the case's
     * format, at {@code site}, each held to {@code expected}, and asks each check, held to whether it writes.
     */
    static void writes(Judgement j, Case c, String site, IntegerFormat f, IntegerFormat caller,
                       IntegerFormat standard, BigInteger value, Answer expected) {
        List<Object[]> targets = new ArrayList<>();
        targets.add(new Object[] {"", f});
        if (caller != null) {
            targets.add(new Object[] {"caller ", caller});
        }
        if (standard != null) {
            targets.add(new Object[] {"", standard});
        }
        for (Host host : hosts(c.format(), value)) {
            Object v = host.of(value);
            for (Object[] target : targets) {
                if (site.equals("again")) {
                    // Of a value the library reads, which the required names cannot state: counted here instead.
                    HubAnswers.tally("again writes asked");
                }
                j.ask(target[0] + site, expected, () -> HubAnswers.write(sink -> Forms.call(target[1], host.write(),
                        sink, v), null));
                j.ask(target[0] + site + " check", Answer.value(expected.isValue()), () -> HubAnswers.check(
                        () -> Forms.check(target[1], host.check(), v)));
            }
        }
    }

    /**
     * The write of a text, of every case of {@code integer} with {@code input}, which answers for {@code integer} alone
     * ({@code docs/surface.md}): the input appended as given, or refused as the read refuses it, with its index into
     * the text; and its check, of each host.
     */
    private static void text(Judgement j, Case c, IntegerFormat f, IntegerFormat caller, IntegerFormat standard) {
        Answer expected = c.accepted() != null ? Answer.value(c.input()) : HubVectorsTest.refused(c, true);
        List<Object[]> targets = new ArrayList<>(List.of(new Object[] {"", f}, new Object[] {"caller ", caller}));
        if (standard != null) {
            targets.add(new Object[] {"", standard});
        }
        for (Object[] target : targets) {
            j.ask(target[0] + "text", expected, () -> HubAnswers.write(sink -> Forms.call(target[1],
                    "IntegerFormat.write(StringBuilder, String)", sink, c.input()), c.input()));
            for (CharSequence host : List.of(c.input(), CharBuffer.wrap(c.input()))) {
                j.ask(target[0] + "text check", Answer.value(c.accepted() != null), () -> HubAnswers.check(
                        () -> Forms.check(target[1], "IntegerFormat.isWritable(CharSequence)", host)));
            }
        }
    }
}
