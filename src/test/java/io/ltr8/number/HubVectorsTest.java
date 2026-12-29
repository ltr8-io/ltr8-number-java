package io.ltr8.number;

import io.ltr8.number.HubAnswers.Answer;
import io.ltr8.number.HubAnswers.Answering;
import io.ltr8.number.HubAnswers.Judgement;
import io.ltr8.number.HubAnswers.Kind;
import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberSyntaxException.Reason;
import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Counts;
import io.ltr8.vectors.HubSuite.Format;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * The hub's conformance suite, every case judged through every public form of the library that answers for its
 * format, and through the package-private {@link NumberParser}, the parser of every option the suite states: each
 * read raising, answering nothing and answering whether, of a {@code String} and of a {@code CharBuffer}, whole and
 * over a range of a larger text; each of a format given a caller's refusal; each of the format's {@code STANDARD}
 * where the case gives no option; each write of a value, of a value refused written again and of a text, into a sink
 * that holds text before it; and each check of a write. Every call goes through {@link Forms#call}, by signature, and
 * every answer is compared whole by {@link HubAnswers.Judgement#ask}. Which formats write is the README's: the formats
 * its table under {@code ## The formats} says are written.
 */
class HubVectorsTest {

    static final String HUB = "ltr8-number";

    private static final Set<String> SWITCHES = Set.of("allow_plus_sign", "allow_leading_point", "allow_separators",
            "allow_radix_prefixes", "allow_special_values", "allow_leading_zeros", "refuse_exponent");
    private static final Set<String> LENGTHS = Set.of("min_length", "max_length");
    /** The grammar's bounds on digits, of ltr8-io/ltr8-number#72. */
    private static final Set<String> DIGIT_BOUNDS = Set.of("max_integer_digits", "max_decimal_integer_digits",
            "max_fraction_digits");
    private static final Set<String> LIMITS = Set.of("max_length");
    private static final Set<String> GRAMMAR = union(union(SWITCHES, LENGTHS), DIGIT_BOUNDS);
    /** The options of {@code decimal-text}'s writer. */
    private static final Set<String> WRITER = Set.of("max_fraction_digits", "min_fraction_digits", "rounding",
            "max_integer_digits");
    private static final Set<String> BOUNDS = Set.of("min", "exclusive_min", "max", "exclusive_max", "multiple_of");
    /** The refusals the hub's README lists as limits, each as this port's limit. */
    private static final Map<String, NumberLimitException.Limit> PORT_LIMITS = Map.of(
            "exponent", NumberLimitException.Limit.EXPONENT, "RANGE", NumberLimitException.Limit.RANGE);
    /** The hub's {@code ## The limits} table as it stands: each refusal, the reads it applies to, and its range. */
    private static final List<List<String>> THE_LIMITS = List.of(
            List.of("`exponent`", "`decimal`", "-6,176 to 6,144"),
            List.of("`RANGE`", "`int64`", "-2^63 to 2^63 - 1"),
            List.of("`RANGE`", "`uint64`", "0 to 2^64 - 1"));
    /** The default {@code max_length}, the README's. */
    static final long DEFAULT_MAX_LENGTH = 128;

    /** The ceiling of {@code max_length}, past which no format is made, as the README's table of ceilings states it. */
    static final long MAX_LENGTH_CEILING = 1_024;
    private static final Map<String, Boolean> SYNTAX = Map.of("CHARACTER", true, "END", true, "NAN", true,
            "INFINITY", true, "SPECIAL_VALUE", true);
    private static final Map<String, Boolean> NUMBER_SYNTAX = Map.of("CHARACTER", true, "END", true, "NAN", true,
            "INFINITY", true);
    private static final Map<String, Boolean> TYPED = Map.of("CHARACTER", true, "END", true, "DECIMAL", true,
            "SPECIAL_VALUE", true, "RANGE", true, "NAN", true, "INFINITY", true);
    private static final Format SYNTACTIC = new Format(GRAMMAR, SYNTAX, LENGTHS, LIMITS).writingNothing();

    /**
     * Every format, as the README lists it; which of them write, and the lengths of two units, are read from the
     * README by {@link #formats(Path)}.
     */
    private static final Map<String, Format> LISTED = Map.ofEntries(
            Map.entry("number", new Format(GRAMMAR, NUMBER_SYNTAX, LENGTHS, LIMITS)),
            Map.entry("scan", new Format(GRAMMAR, NUMBER_SYNTAX, Set.of(), LIMITS)),
            Map.entry("rational", SYNTACTIC),
            Map.entry("complex", SYNTACTIC),
            Map.entry("int64", withRule(typed("allow_integral_decimals"), "size")),
            Map.entry("uint64", withRule(typed("allow_integral_decimals"), "size")),
            Map.entry("integer", withRule(typed("allow_integral_decimals"), "size")),
            Map.entry("binary64", overflowing(typed("refuse_overflow"))),
            Map.entry("binary32", overflowing(typed("refuse_overflow"))),
            Map.entry("hex-float", overflowing(typed("refuse_overflow"))),
            Map.entry("hex-float32", overflowing(typed("refuse_overflow"))),
            Map.entry("decimal", withRule(typed(), "exponent")),
            Map.entry("binary64-text", new Format(Set.of(), Map.of(), Set.of())),
            Map.entry("decimal-text", new Format(WRITER, Map.of(), Set.of("max_integer_digits")).writer(Set.of(),
                    WRITER)));

    private static Format typed(String... own) {
        return new Format(union(union(GRAMMAR, BOUNDS), union(Set.of(own), Set.of("size"))), TYPED,
                union(BOUNDS, LENGTHS), LIMITS);
    }

    private static Format withRule(Format format, String rule) {
        return new Format(format.options(), format.reasons(), union(format.constraints(), Set.of(rule)),
                format.limits(), format.writerReasons(), format.writerOptions(), format.whether(), format.writes(),
                format.twoUnits());
    }

    /**
     * {@code format}, a read of a float, which a case may refuse for {@code refuse_overflow} without setting it: the
     * option is off by default, and a read that reads no infinity overrides that, as of ltr8-io/ltr8-number#89.
     */
    private static Format overflowing(Format format) {
        Format ruled = withRule(format, "refuse_overflow");
        return new Format(ruled.options(), ruled.reasons(), ruled.constraints(),
                union(ruled.limits(), Set.of("refuse_overflow")), ruled.writerReasons(), ruled.writerOptions(),
                ruled.whether(), ruled.writes(), ruled.twoUnits());
    }

    private static Set<String> union(Set<String> one, Set<String> other) {
        Set<String> union = new HashSet<>(one);
        union.addAll(other);
        return Set.copyOf(union);
    }

    /** The README of the suite in {@code cases}. */
    static String readme(Path cases) {
        try {
            return Files.readString(cases.resolve("README.md"), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * The README's headings the reader reads a section under, its own and those {@link HubSuite} reads. Each is there
     * once: a section absent would read as one of no rows, and a second would be read by no one, so either refuses the
     * suite before any case is judged.
     */
    static final List<String> HEADINGS = List.of("## The limits", "### The length of a text", "## Writing",
            "## The formats", "## The constraints no write breaks", "## The bounds of a text's exact value",
            "## The capabilities", "## The writer's reasons", "## The writer's options");

    /** Where {@code heading} is not a line of {@code readme} once, a fault of the suite or of the reader; or null. */
    static String headingFault(String readme, String heading) {
        String line = "\n" + heading + "\n";
        int first = readme.indexOf(line);
        if (first < 0) {
            return "fault of the suite or of the reader: the README has no heading " + heading;
        }
        if (readme.indexOf(line, first + 1) >= 0) {
            return "fault of the suite or of the reader: the README has the heading " + heading + " twice";
        }
        return null;
    }

    /** Refuses a README any of whose {@link #HEADINGS} is absent or there twice. */
    static void headings(String readme) {
        List<String> faults = HEADINGS.stream().map(h -> headingFault(readme, h)).filter(f -> f != null).toList();
        if (!faults.isEmpty()) {
            throw new IllegalStateException(String.join("\n", faults));
        }
    }

    /**
     * A section of {@code readme}, from its heading of {@code level} to the next of that level or above. A heading
     * absent or there twice is refused, as {@link #headings} refuses it.
     */
    static String section(String readme, String level, String title) {
        String fault = headingFault(readme, level + " " + title);
        if (fault != null) {
            throw new IllegalStateException(fault);
        }
        int from = readme.indexOf("\n" + level + " " + title + "\n");
        int to = from + 1;
        while ((to = readme.indexOf("\n#", to + 1)) >= 0) {
            int depth = 0;
            while (readme.charAt(to + 1 + depth) == '#') {
                depth++;
            }
            if (depth <= level.length()) {
                break;
            }
        }
        return to < 0 ? readme.substring(from) : readme.substring(from, to);
    }

    private static final Pattern WRITTEN_ROW = Pattern.compile("(?m)^\\| `([a-z0-9-]+)` \\| ([^|]*?) \\| [^|]* \\|$");

    /**
     * The formats the README's table under {@code ## The formats} says are written: each row whose {@code Asks} ends
     * {@code , and written}. Every accepted case of such a format holds {@code written}, and the reader asks each write
     * of it. A row of no format this reader knows is a fault of the suite.
     */
    static Set<String> writing(String readme) {
        Matcher row = WRITTEN_ROW.matcher(section(readme, "##", "The formats"));
        Set<String> writing = new TreeSet<>();
        while (row.find()) {
            if (row.group(2).endsWith(", and written")) {
                writing.add(row.group(1));
            }
        }
        return writing;
    }

    private static final Pattern VALUES_ALONE = Pattern.compile(
            "`([a-z0-9-]+)`\\s+writes\\s+its\\s+value\\s+as\\s+well,\\s+which\\s+`value`\\s+cases\\s+alone\\s+ask");

    /**
     * The formats written whose accepted reads hold {@code written}: those the table says are written, but those the
     * section's text says write through {@code value} cases alone.
     */
    static Set<String> heldWritten(String readme) {
        Set<String> held = new TreeSet<>(writing(readme));
        Matcher alone = VALUES_ALONE.matcher(section(readme, "##", "The formats"));
        while (alone.find()) {
            held.remove(alone.group(1));
        }
        return held;
    }

    /**
     * The bounds of a text's exact value, by the reader: each option a format judges on the exact value of the text
     * read and not on the value it rounds to, which {@link ValueWrites} judges so and the README's section must name.
     */
    static final Map<String, Set<String>> EXACT_BOUNDS = Map.of("multiple_of",
            java.util.Collections.unmodifiableSortedSet(new TreeSet<>(List.of("binary32", "binary64"))));

    private static final Pattern EXACT_ROW = Pattern.compile("(?m)^\\| `([a-z_]+)` \\| ([^|]*) \\|$");

    /** The README's bounds of a text's exact value: each option, to the formats it is one of. */
    static Map<String, Set<String>> exactBounds(String readme) {
        String table = section(readme, "##", "The bounds of a text's exact value");
        Matcher row = EXACT_ROW.matcher(table);
        Map<String, Set<String>> bounds = new TreeMap<>();
        while (row.find()) {
            Matcher named = Pattern.compile("`([a-z0-9-]+)`").matcher(row.group(2));
            while (named.find()) {
                bounds.computeIfAbsent(row.group(1), k -> new TreeSet<>()).add(named.group(1));
            }
        }
        return bounds;
    }

    /**
     * The constraints no write of a value breaks, by the reader: each a constraint on the text, which a read judges
     * and a write of the value read never breaks, so that the reader writes no case of one again
     * ({@link ValueWrites#ON_THE_VALUE} holds none of them).
     */
    static final Map<String, Set<String>> NO_WRITE_BREAKS = Map.of("refuse_overflow",
            java.util.Collections.unmodifiableSortedSet(new TreeSet<>(List.of("binary32", "binary64"))));

    private static final Pattern NO_WRITE_ROW = Pattern.compile("(?m)^\\| `([a-z_]+)` \\| ([^|]*) \\| [^|]* \\|$");

    /** The README's constraints no write breaks: each, to the formats it is one of. */
    static Map<String, Set<String>> noWriteBreaks(String readme) {
        Matcher row = NO_WRITE_ROW.matcher(section(readme, "##", "The constraints no write breaks"));
        Map<String, Set<String>> constraints = new TreeMap<>();
        while (row.find()) {
            Matcher named = Pattern.compile("`([a-z0-9-]+)`").matcher(row.group(2));
            while (named.find()) {
                constraints.computeIfAbsent(row.group(1), k -> new TreeSet<>()).add(named.group(1));
            }
        }
        return constraints;
    }

    /** The README's rules a write of the suite at hand follows, set for every case judged after. */
    static volatile Set<String> heldWritten = Set.of();
    static volatile Map<String, Set<String>> exactBounds = Map.of();

    /** Sets the rules of the suite in {@code cases}, its partners of a text's exact value among them. */
    static void rules(Path cases) {
        String readme = readme(cases);
        heldWritten = Set.copyOf(heldWritten(readme));
        exactBounds = Map.copyOf(exactBounds(readme));
        ValueWrites.partners(HubSuite.cases(cases, formats(cases)));
    }

    private static final Pattern TWO_UNITS = Pattern.compile("`([a-z0-9-]+)`'s `([a-z_]+)` is a length of two units");

    /** Each format's lengths of two units, as the README's section {@code ### The length of a text} names them. */
    static Map<String, Set<String>> twoUnits(String readme) {
        Matcher named = TWO_UNITS.matcher(section(readme, "###", "The length of a text"));
        Map<String, Set<String>> twoUnits = new TreeMap<>();
        while (named.find()) {
            twoUnits.computeIfAbsent(named.group(1), f -> new TreeSet<>()).add(named.group(2));
        }
        return twoUnits;
    }

    /** The formats of the suite in {@code cases}: those listed, each writing and of two units as its README says. */
    static Map<String, Format> formats(Path cases) {
        String readme = readme(cases);
        Set<String> writing = heldWritten(readme);
        Map<String, Set<String>> twoUnits = twoUnits(readme);
        Map<String, Format> formats = new TreeMap<>();
        LISTED.forEach((name, format) -> {
            Map<String, Long> lengths = new TreeMap<>();
            twoUnits.getOrDefault(name, Set.of()).forEach(l -> lengths.put(l, DEFAULT_MAX_LENGTH));
            formats.put(name, format.writing(writing.contains(name)).twoUnits(lengths));
        });
        return Map.copyOf(formats);
    }

    /** The capability this port lacks, as the hub's {@code docs/differences.md} declares it: it reads characters. */
    static final Set<String> LACKS = Set.of("octets");

    /**
     * The hub's own capabilities, each a switch a case's options give, {@code true} or {@code false}: this port's
     * grammar has both, so it declares neither and gives the switch to the grammar of every case that gives it.
     */
    private static final List<String> SWITCH_CAPABILITIES = List.of("allow_leading_zeros", "refuse_exponent");

    /** The reads that hold no special value, whose cases that give the switch mark {@code special_values_switch}. */
    private static final Set<String> NO_SPECIAL_VALUE = Set.of("rational", "complex", "hex-float", "hex-float32");

    /** The exponent of a {@code decimal-text} case's value one past an {@code int32}, which a scale holds. */
    private static final String PAST_INT32 = "2147483648";

    /**
     * The hub's capabilities a case marks: this port has each, so it declares none and asks every case, a
     * {@code BigDecimal} of scale {@link Integer#MIN_VALUE} holding an exponent of 2,147,483,648, and the reads of
     * {@code rational}, {@code complex} and the hex floats of {@link NumberGrammar} and {@link NumberParser} having the
     * switch for the special values.
     */
    static List<String> marks(Case c) {
        List<String> marks = new ArrayList<>(SWITCH_CAPABILITIES.stream().filter(o -> c.option(o) != null).toList());
        if (!c.format().endsWith("-text") && DIGIT_BOUNDS.stream().anyMatch(o -> c.option(o) != null)) {
            marks.add("digit_bounds");
        }
        if (c.option("size") != null) {
            marks.add("size");
        }
        if (c.format().equals("uint64")) {
            marks.add("uint64");
        }
        if (NO_SPECIAL_VALUE.contains(c.format()) && c.option("allow_special_values") != null) {
            marks.add("special_values_switch");
        }
        if (c.format().equals("rational") && c.value() instanceof Map<?, ?> value) {
            BigInteger numerator = new BigInteger((String) value.get("numerator"));
            BigInteger denominator = new BigInteger((String) value.get("denominator"));
            // Terms not in their lowest: a common factor, or a zero over a denominator other than 1.
            if (numerator.signum() == 0 ? !denominator.equals(BigInteger.ONE)
                    : !numerator.gcd(denominator).equals(BigInteger.ONE)) {
                marks.add("rational_terms");
            }
        }
        if (c.format().equals("decimal-text")) {
            marks.add("decimal_writer");
            if (c.value() instanceof Map<?, ?> value && PAST_INT32.equals(value.get("exponent"))) {
                marks.add("exponent_past_int32");
            }
        }
        return List.copyOf(marks);
    }

    /** What the suite at {@code SUITE_PIN} comes to: the cases asked, and those skipped. It changes with the pin. */
    static final Counts COUNTS = new Counts(30_631 - 779, Map.of("octets", 779));

    /** What the reader counts over the suite at the pin, each by its name ({@link HubAnswers#tallies}). */
    static final Map<String, Integer> TALLIES = Map.ofEntries(
            Map.entry("ComplexFormat asked", 1206),
            Map.entry("ComplexFormat not asked: allow_radix_prefixes", 476),
            Map.entry("ComplexFormat not asked: allow_special_values", 75),
            Map.entry("ComplexFormat not asked: max_decimal_integer_digits", 1),
            Map.entry("ComplexFormat not asked: max_fraction_digits", 1),
            Map.entry("ComplexFormat not asked: max_integer_digits", 1),
            Map.entry("DecimalFormat asked", 860),
            Map.entry("DecimalFormat not asked: allow_radix_prefixes", 457),
            Map.entry("DecimalFormat not asked: allow_special_values", 10),
            Map.entry("DecimalFormat not asked: size", 70),
            Map.entry("FloatFormat asked", 3843),
            Map.entry("FloatFormat not asked: a hex read's text read as a number", 530),
            Map.entry("FloatFormat not asked: allow_radix_prefixes", 740),
            Map.entry("FloatFormat not asked: multiple_of", 404),
            Map.entry("FloatFormat not asked: size", 182),
            Map.entry("IntegerFormat asked", 2962),
            Map.entry("IntegerFormat held to the README's allowed difference", 24),
            Map.entry("IntegerFormat not asked: a bound with a fraction", 121),
            Map.entry("RationalFormat asked", 463),
            Map.entry("RationalFormat not asked: allow_leading_point", 530),
            Map.entry("RationalFormat not asked: allow_radix_prefixes", 4),
            Map.entry("RationalFormat not asked: allow_special_values", 56),
            Map.entry("RationalFormat not asked: max_decimal_integer_digits", 1),
            Map.entry("RationalFormat not asked: max_fraction_digits", 1),
            Map.entry("RationalFormat not asked: max_integer_digits", 1),
            Map.entry("RationalFormat not asked: refuse_exponent", 246),
            Map.entry("again writes asked", 2720),
            Map.entry("answers compared", 793_985),
            Map.entry("binary32, accepted", 515),
            Map.entry("binary32, options", 125),
            Map.entry("binary32, refused for a constraint", 266),
            Map.entry("binary32, refused for a length", 51),
            Map.entry("binary32, refused for a reason", 265),
            Map.entry("binary32, value refused", 28),
            Map.entry("binary32, value written", 50),
            Map.entry("binary64, accepted", 662),
            Map.entry("binary64, options", 170),
            Map.entry("binary64, refused for a constraint", 330),
            Map.entry("binary64, refused for a length", 56),
            Map.entry("binary64, refused for a reason", 317),
            Map.entry("binary64, value refused", 30),
            Map.entry("binary64, value written", 48),
            Map.entry("binary64-text, value written", 3),
            Map.entry("complex, accepted", 492),
            Map.entry("complex, options", 10),
            Map.entry("complex, refused for a length", 49),
            Map.entry("complex, refused for a reason", 1189),
            Map.entry("complex, value refused", 3),
            Map.entry("complex, value written", 17),
            Map.entry("counts compared", 13_222),
            Map.entry("decimal, accepted", 593),
            Map.entry("decimal, options", 71),
            Map.entry("decimal, refused for a constraint", 286),
            Map.entry("decimal, refused for a length", 53),
            Map.entry("decimal, refused for a reason", 325),
            Map.entry("decimal, value refused", 25),
            Map.entry("decimal, value written", 44),
            Map.entry("decimal-text, options", 10),
            Map.entry("decimal-text, value refused", 61),
            Map.entry("decimal-text, value written", 813),
            Map.entry("hex-float, accepted", 434),
            Map.entry("hex-float, options", 109),
            Map.entry("hex-float, refused for a constraint", 253),
            Map.entry("hex-float, refused for a length", 45),
            Map.entry("hex-float, refused for a reason", 568),
            Map.entry("hex-float32, accepted", 429),
            Map.entry("hex-float32, options", 109),
            Map.entry("hex-float32, refused for a constraint", 254),
            Map.entry("hex-float32, refused for a length", 45),
            Map.entry("hex-float32, refused for a reason", 540),
            Map.entry("int64, accepted", 433),
            Map.entry("int64, options", 71),
            Map.entry("int64, refused for a constraint", 222),
            Map.entry("int64, refused for a length", 64),
            Map.entry("int64, refused for a reason", 725),
            Map.entry("int64, value refused", 34),
            Map.entry("int64, value written", 73),
            Map.entry("integer, accepted", 434),
            Map.entry("integer, options", 71),
            Map.entry("integer, refused for a constraint", 225),
            Map.entry("integer, refused for a length", 100),
            Map.entry("integer, refused for a reason", 505),
            Map.entry("integer, value refused", 47),
            Map.entry("integer, value written", 79),
            Map.entry("judged", 29_852),
            Map.entry("lifted write not asked: written past the ceiling", 3),
            Map.entry("number, accepted", 2421),
            Map.entry("number, options", 21),
            Map.entry("number, refused for a length", 114),
            Map.entry("number, refused for a reason", 6520),
            Map.entry("rational, accepted", 221),
            Map.entry("rational, options", 10),
            Map.entry("rational, refused for a length", 47),
            Map.entry("rational, refused for a reason", 1003),
            Map.entry("rational, value refused", 5),
            Map.entry("rational, value written", 16),
            Map.entry("refused again: max_length", 35),
            Map.entry("refused again: size", 78),
            Map.entry("scan, accepted", 4020),
            Map.entry("scan, options", 19),
            Map.entry("scan, refused for a reason", 2137),
            Map.entry("spelling out of bounds asked: binary32, MAX_LENGTH", 1),
            Map.entry("spelling out of bounds asked: binary32, MIN_LENGTH", 5),
            Map.entry("spelling out of bounds asked: binary64, CHARACTER", 1),
            Map.entry("spelling out of bounds asked: binary64, MAX_LENGTH", 1),
            Map.entry("spelling out of bounds asked: binary64, MIN_LENGTH", 5),
            Map.entry("spelling out of bounds asked: complex, MAX_LENGTH", 3),
            Map.entry("spelling out of bounds asked: complex, MIN_LENGTH", 4),
            Map.entry("spelling out of bounds asked: decimal, MAX_LENGTH", 2),
            Map.entry("spelling out of bounds asked: decimal, MIN_LENGTH", 2),
            Map.entry("spelling out of bounds not asked: binary64, allow_radix_prefixes", 3),
            Map.entry("spelling out of bounds not asked: binary64, multiple_of", 4),
            Map.entry("spelling out of bounds not asked: complex, allow_radix_prefixes", 3),
            Map.entry("spelling out of bounds not asked: decimal, allow_radix_prefixes", 17),
            Map.entry("uint64, accepted", 135),
            Map.entry("uint64, options", 30),
            Map.entry("uint64, refused for a constraint", 109),
            Map.entry("uint64, refused for a length", 3),
            Map.entry("uint64, refused for a reason", 120),
            Map.entry("uint64, value refused", 25),
            Map.entry("uint64, value written", 50),
            Map.entry("write asked: binary32", 338),
            Map.entry("write asked: binary64", 422),
            Map.entry("write asked: complex", 336),
            Map.entry("write asked: decimal", 397),
            Map.entry("write asked: rational", 21),
            Map.entry("write not asked: binary32, allow_radix_prefixes", 200),
            Map.entry("write not asked: binary32, multiple_of", 36),
            Map.entry("write not asked: binary32, size", 19),
            Map.entry("write not asked: binary64, allow_radix_prefixes", 240),
            Map.entry("write not asked: binary64, multiple_of", 47),
            Map.entry("write not asked: binary64, size", 31),
            Map.entry("write not asked: complex, allow_radix_prefixes", 176),
            Map.entry("write not asked: decimal, allow_radix_prefixes", 236),
            Map.entry("write not asked: decimal, size", 29),
            Map.entry("write not asked: int64, a bound with a fraction", 10),
            Map.entry("write not asked: integer, a bound with a fraction", 11),
            Map.entry("written again: binary32, exclusive_max", 33),
            Map.entry("written again: binary32, exclusive_min", 39),
            Map.entry("written again: binary32, max", 6),
            Map.entry("written again: binary32, min", 6),
            Map.entry("written again: binary64, exclusive_max", 40),
            Map.entry("written again: binary64, exclusive_min", 42),
            Map.entry("written again: binary64, max", 18),
            Map.entry("written again: binary64, min", 13),
            Map.entry("written again: decimal, exclusive_max", 23),
            Map.entry("written again: decimal, exclusive_min", 26),
            Map.entry("written again: decimal, max", 18),
            Map.entry("written again: decimal, min", 20),
            Map.entry("written again: decimal, multiple_of", 15),
            Map.entry("written again: exclusive_max", 61),
            Map.entry("written again: exclusive_min", 67),
            Map.entry("written again: max", 36),
            Map.entry("written again: max_length", 4),
            Map.entry("written again: min", 55),
            Map.entry("written again: multiple_of", 20),
            Map.entry("written again: size", 205),
            Map.entry("written read back: binary32", 270),
            Map.entry("written read back: binary64", 354),
            Map.entry("written read back: complex", 315),
            Map.entry("written read back: decimal", 328),
            Map.entry("written read back: int64", 415),
            Map.entry("written read back: integer", 413),
            Map.entry("written read back: uint64", 135));

    /** The last tests' names, after the suite's own. */
    static final String README_TEST = "the README's own sections";
    static final String TALLIED = "the tallies of the reader";
    static final String FORMS_TEST = "the forms the reader asks";

    @TestFactory
    List<DynamicTest> everyCaseOfTheHubsSuiteHolds() {
        return tests(HubSuite.casesDirectory(), COUNTS, TALLIES);
    }

    /**
     * The tests of the suite in {@code cases}, which every test of the reader runs through: each file's, the suite's
     * totals, and three of the reader's own, each made inside this entry point: the README's own sections held to the
     * reader, the tallies held to {@code tallies}, and the forms called held to the table both ways.
     */
    static List<DynamicTest> tests(Path cases, Counts counts, Map<String, Integer> tallies) {
        HubAnswers.tallies();
        HubAnswers.spellings();
        Forms.counted();
        String readme = readme(cases);
        headings(readme);
        Map<String, Format> formats = formats(cases);
        Set<String> writing = writing(readme);
        rules(cases);
        List<DynamicTest> tests = new ArrayList<>(HubSuite.tests(cases, HUB, formats, HubVectorsTest::marks, LACKS,
                counts, c -> judge(c, writing)));
        tests.add(DynamicTest.dynamicTest(README_TEST, () -> {
            List<String> faults = readmeFaults(readme, HubAnswers.spellings());
            if (!faults.isEmpty()) {
                fail(String.join("\n", faults));
            }
        }));
        tests.add(DynamicTest.dynamicTest(TALLIED, () -> {
            Map<String, Integer> counted = HubAnswers.tallies();
            System.out.println("the reader's tallies: " + counted);
            assertEquals(new TreeMap<>(tallies), counted);
        }));
        tests.add(DynamicTest.dynamicTest(FORMS_TEST, () -> {
            List<String> faults = new ArrayList<>(Forms.tableFaults());
            faults.addAll(Forms.countFaults(Forms.counted(), writing));
            if (!faults.isEmpty()) {
                fail(String.join("\n", faults));
            }
        }));
        return tests;
    }

    /** How each of the README's lists of the spellings out of bounds opens, in its Writing. */
    static final List<String> SPELLING_LISTS = List.of("**A spelling out of bounds**",
            "The spellings out of bounds of the other formats.");

    private static final Pattern SPELLING_ID = Pattern.compile("`([a-z0-9-]+(\\.[a-z0-9-]+)+)`");

    /**
     * Where the README's own sections and the reader part: its limits, its default length, the spellings out of bounds
     * its Writing names against those the reader judged as such, the formats it says are written, which must be some,
     * and the constraints no write breaks; none where they agree.
     */
    static List<String> readmeFaults(String readme, Set<String> spellings) {
        List<String> faults = new ArrayList<>();
        List<List<String>> rows = section(readme, "##", "The limits").lines()
                .dropWhile(line -> !line.startsWith("| Refusal | Reads |")).skip(2)
                .takeWhile(line -> line.startsWith("|"))
                .map(line -> List.of(line.split("\\|")).subList(1, 5)).map(cells -> List.of(cells.get(0).strip(),
                        cells.get(1).strip(), cells.get(3).strip()))
                .toList();
        if (!rows.equals(THE_LIMITS)) {
            faults.add("fault of the suite or of the reader: the README's limits are " + rows + ", and the reader's "
                    + THE_LIMITS);
        }
        String length = section(readme, "###", "The length of a text");
        if (!length.contains("| `max_length` | a text of at most this length, 1 to 1,024 | " + DEFAULT_MAX_LENGTH
                + " |")) {
            faults.add("fault of the suite or of the reader: the README's default max_length is not the reader's "
                    + DEFAULT_MAX_LENGTH);
        }
        String ceilings = "| " + DEFAULT_MAX_LENGTH + " | " + String.format(Locale.ROOT, "%,d", MAX_LENGTH_CEILING) + " |";
        if (section(readme, "##", "The limits").lines().filter(line -> line.endsWith(ceilings)).count() != 1) {
            faults.add("fault of the suite or of the reader: the README's ceilings of max_length are not the reader's "
                    + DEFAULT_MAX_LENGTH + " and " + MAX_LENGTH_CEILING);
        }
        String writing = section(readme, "##", "Writing");
        Set<String> listed = new TreeSet<>();
        for (String opening : SPELLING_LISTS) {
            int from = writing.indexOf(opening);
            if (from < 0) {
                faults.add("fault of the suite or of the reader: the README's Writing has no list that opens "
                        + opening);
                continue;
            }
            int to = writing.indexOf("\n\n", from);
            Matcher id = SPELLING_ID.matcher(writing.substring(from, to < 0 ? writing.length() : to));
            while (id.find()) {
                listed.add(id.group(1));
            }
        }
        if (!listed.equals(spellings)) {
            faults.add("fault of the suite or of the reader: the README's spellings out of bounds are " + listed
                    + ", and the reader judged " + spellings);
        }
        if (writing(readme).isEmpty()) {
            faults.add("fault of the suite or of the reader: the README's formats name none written");
        }
        if (!noWriteBreaks(readme).equals(NO_WRITE_BREAKS)) {
            faults.add("fault of the suite or of the reader: the README's constraints no write breaks are "
                    + noWriteBreaks(readme) + ", and the reader's " + new TreeMap<>(NO_WRITE_BREAKS));
        }
        if (!exactBounds(readme).equals(EXACT_BOUNDS)) {
            faults.add("fault of the suite or of the reader: the README's bounds of a text's exact value are "
                    + exactBounds(readme) + ", and the reader's " + new TreeMap<>(EXACT_BOUNDS));
        }
        return faults;
    }

    // Judging a case

    /** Text about a range, which every format refuses at its first character, and which no number continues with. */
    static final String BEFORE = "x9.";
    static final String AFTER = "5e";

    /** The hosts of a text the reader asks, by the name a call records of it. */
    static final List<String> HOSTS = List.of("String", "CharBuffer");

    private static CharSequence host(String host, String text) {
        return host.equals("String") ? text : CharBuffer.wrap(text);
    }

    static List<String> judge(Case c, Set<String> writing) {
        return judgement(c, required(c, writing), writing).getValue();
    }

    /** The judgement of {@code c}, held to the names {@code required}, and what differed. */
    static Map.Entry<Judgement, List<String>> judgement(Case c, Set<String> required, Set<String> writing) {
        return HubAnswers.judgement(c, required, j -> ask(j, c, writing));
    }

    private static boolean on(Case c, String option) {
        return Boolean.TRUE.equals(c.option(option));
    }

    private static boolean refusesOptions(Case c) {
        return c.refused() != null && c.refused().options();
    }

    /** What the making of a parser answers: built, or refused. */
    private static Answer built(boolean built) {
        return Answer.value(built ? "built" : "refused");
    }

    /** Asks the making of {@code what} from the case's options, and answers what was made, or null. */
    private static <T> T make(Judgement j, String what, boolean expected, Supplier<T> build) {
        Object[] made = {null};
        j.ask("options: " + what, built(expected), () -> {
            try {
                made[0] = build.get();
                return built(true);
            } catch (IllegalArgumentException e) {
                return built(false);
            }
        });
        return expected ? HubAnswers.<T>cast(made[0]) : null;
    }

    private static void ask(Judgement j, Case c, Set<String> writing) {
        switch (c.format()) {
            case "binary64-text" -> {
                double value = Double.longBitsToDouble(Long.parseUnsignedLong((String) c.value(), 16));
                j.ask("write", Answer.value(c.written()), () -> HubAnswers.outcome(
                        () -> Forms.call(null, "NumberForms.floatToken(Number)", value), v -> v, "", 0));
                return;
            }
            case "decimal-text" -> {
                decimalText(j, c);
                return;
            }
            default -> {
            }
        }
        if (c.value() == null) {
            if (TYPED_FORMATS.contains(c.format())) {
                typedReads(j, c);
            } else {
                grammarReads(j, c);
            }
        }
        otherFormats(j, c, writing);
    }

    /**
     * A case of {@code number}, {@code rational}, {@code complex} or {@code scan}: its grammar made, and each read of
     * it, of the grammar of its options and, without options, of {@link NumberGrammar#JSON}.
     */
    private static void grammarReads(Judgement j, Case c) {
        NumberGrammar.Builder builder = grammar(c);
        NumberGrammar grammar = make(j, "NumberGrammar", !refusesOptions(c), builder::build);
        if (grammar == null || c.input() == null) {
            return;
        }
        List<NumberGrammar> grammars = c.options() == null ? List.of(grammar, NumberGrammar.JSON) : List.of(grammar);
        switch (c.format()) {
            case "number" -> grammarReads(j, c, grammars, "parse", "tryParse", "isValid", HubVectorsTest::form);
            case "rational" -> grammarReads(j, c, grammars, "parseRational", "tryParseRational", "isRational",
                    HubVectorsTest::rational);
            case "complex" -> grammarReads(j, c, grammars, "parseComplex", "tryParseComplex", "isComplex",
                    HubVectorsTest::complex);
            default -> {
                NumberGrammar special = builder.allowSpecialValues(true).build();
                for (NumberGrammar g : grammars) {
                    scans(j, c, g, special);
                }
            }
        }
    }

    /**
     * A case of a typed read: its grammar and its parser made, as one, since a case refusing its options does not say
     * which of them refuses; the parser's read, and of a hex float the grammar's check of its form.
     */
    private static void typedReads(Judgement j, Case c) {
        NumberGrammar[] grammar = {null};
        NumberParser parser = make(j, "NumberParser", !refusesOptions(c), () -> {
            grammar[0] = grammar(c).build();
            return parser(c, grammar[0]);
        });
        if (parser == null || c.input() == null) {
            return;
        }
        for (String host : HOSTS) {
            readOf(j, c, "read", parser, "NumberParser." + PARSER_READ.get(c.format()), host, typedView(c.format()),
                    false);
        }
        if (c.format().startsWith("hex-float")) {
            for (String host : HOSTS) {
                checkOf(j, c, "check", grammar[0], "NumberGrammar.isHexFloat", host, hasItsForm(c));
            }
        }
    }

    /** The case's options given to a grammar's builder, as the suite names them. */
    private static NumberGrammar.Builder grammar(Case c) {
        NumberGrammar.Builder builder = NumberGrammar.builder()
                .allowPlusSign(on(c, "allow_plus_sign")).allowLeadingPoint(on(c, "allow_leading_point"))
                .allowSeparators(on(c, "allow_separators")).allowRadixPrefixes(on(c, "allow_radix_prefixes"))
                .allowSpecialValues(on(c, "allow_special_values")).allowLeadingZeros(on(c, "allow_leading_zeros"))
                .refuseExponent(on(c, "refuse_exponent"));
        figure(c, "min_length", v -> builder.minLength(Math.toIntExact(v)));
        figure(c, "max_length", v -> builder.maxLength(Math.toIntExact(v)));
        figure(c, "max_integer_digits", v -> builder.maxIntegerDigits(Math.toIntExact(v)));
        figure(c, "max_decimal_integer_digits", v -> builder.maxDecimalIntegerDigits(Math.toIntExact(v)));
        figure(c, "max_fraction_digits", v -> builder.maxFractionDigits(Math.toIntExact(v)));
        return builder;
    }

    private static void figure(Case c, String option, Consumer<Long> set) {
        if (c.option(option) != null) {
            set.accept(HubSuite.longValue(c.option(option)));
        }
    }

    static final Set<String> TYPED_FORMATS = Set.of("int64", "uint64", "integer", "binary64", "binary32",
            "hex-float", "hex-float32", "decimal");

    /** The read of {@link NumberParser} of each typed format. */
    static final Map<String, String> PARSER_READ = Map.of("int64", "parseLong", "uint64", "parseUnsignedLong",
            "integer", "parseBigInteger", "binary64", "parseDouble", "binary32", "parseBinary32", "hex-float",
            "parseHexFloat", "hex-float32", "parseHexFloat32", "decimal", "parseBigDecimal");

    /** The width of each read of a float, whose bounds a parser judges as rounded to it. */
    static final Map<String, FloatFormat.Width> FLOAT_WIDTHS = Map.of("binary64", FloatFormat.Width.BINARY64,
            "hex-float", FloatFormat.Width.BINARY64, "binary32", FloatFormat.Width.BINARY32, "hex-float32",
            FloatFormat.Width.BINARY32);

    /** The case's parser, of its grammar and its options. */
    private static NumberParser parser(Case c, NumberGrammar grammar) {
        NumberParser.Builder builder = NumberParser.builder(grammar)
                .allowIntegralDecimals(on(c, "allow_integral_decimals"))
                .refuseOverflow(on(c, "refuse_overflow")).floatWidth(FLOAT_WIDTHS.get(c.format()));
        for (String bound : BOUNDS) {
            if (c.option(bound) != null) {
                BigDecimal value = new BigDecimal((String) c.option(bound));
                switch (bound) {
                    case "min" -> builder.min(value);
                    case "exclusive_min" -> builder.exclusiveMin(value);
                    case "max" -> builder.max(value);
                    case "exclusive_max" -> builder.exclusiveMax(value);
                    default -> builder.multipleOf(value);
                }
            }
        }
        if (c.option("size") != null) {
            builder.size(size(c));
        }
        return builder.build();
    }

    /** The size a case's options give. */
    static IntegerSize size(Case c) {
        Map<?, ?> size = (Map<?, ?>) c.option("size");
        return new IntegerSize(HubSuite.longValue(size.get("bits")), (Boolean) size.get("signed"));
    }

    // Reads

    /** The view of a typed read's value as a case states it. */
    static Function<Object, Object> typedView(String format) {
        return format.equals("uint64") ? v -> Long.toUnsignedString((Long) v) : HubVectorsTest::typedValue;
    }

    /** The text {@code c} is asked as, inside a larger text whose characters a read outside it would take. */
    record Ranged(String buffer, int from, int to) {
        static Ranged of(String text) {
            return new Ranged(BEFORE + text + AFTER, BEFORE.length(), BEFORE.length() + text.length());
        }
    }

    /**
     * Asks a raising read {@code form} of {@code target}, whole and over a range of {@code host}, at {@code site},
     * held to the case's read, its value made by {@code view}. A refusal of a hex float's special value whole is the
     * suite's {@code SPECIAL_VALUE} where {@code named}.
     */
    private static void readOf(Judgement j, Case c, String site, Object target, String form, String host,
                               Function<Object, Object> view, boolean named) {
        readOf(j, c, site, target, form, host, view, named, read(c));
    }

    private static void readOf(Judgement j, Case c, String site, Object target, String form, String host,
                               Function<Object, Object> view, boolean named, Answer expected) {
        String text = c.input();
        Ranged r = Ranged.of(text);
        j.ask(site, expected, () -> renamed(named, HubAnswers.outcome(
                () -> Forms.call(target, form + "(CharSequence)", host(host, text)), view, text, 0)));
        j.ask(site, expected, () -> renamed(named, HubAnswers.outcome(
                () -> Forms.call(target, form + "(CharSequence, int, int)", host(host, r.buffer()), r.from(), r.to()),
                view, text, r.from())));
    }

    /**
     * Asks the raising read {@code form} of {@code target} to read the case's {@code written} back, at {@code site},
     * held to {@code expected}, its value made by {@code view}.
     */
    static void readBack(Judgement j, Case c, String site, Object target, String form, Function<Object, Object> view,
                         Answer expected) {
        String text = c.written();
        j.ask(site, expected, () -> HubAnswers.outcome(() -> Forms.call(target, form + "(CharSequence)", text), view,
                text, 0));
    }

    /** {@link #readOf} of a quiet read, which answers its value or nothing, and calls no refusal. */
    private static void quietOf(Judgement j, Case c, String site, Object target, String form, String host,
                                Function<Object, Object> view, Answer expected) {
        String text = c.input();
        Ranged r = Ranged.of(text);
        Answer quiet = expected.isValue() ? expected : Answer.nothing();
        j.ask(site, quiet, () -> HubAnswers.quiet(
                () -> Forms.call(target, form + "(CharSequence)", host(host, text)), view, text, 0));
        j.ask(site, quiet, () -> HubAnswers.quiet(
                () -> Forms.call(target, form + "(CharSequence, int, int)", host(host, r.buffer()), r.from(), r.to()),
                view, text, r.from()));
    }

    /** {@link #readOf} of a check, which answers whether the text is read. */
    private static void checkOf(Judgement j, Case c, String site, Object target, String form, String host,
                                boolean expected) {
        String text = c.input();
        Ranged r = Ranged.of(text);
        j.ask(site, Answer.value(expected), () -> HubAnswers.check(
                () -> Forms.check(target, form + "(CharSequence)", host(host, text))));
        j.ask(site, Answer.value(expected), () -> HubAnswers.check(
                () -> Forms.check(target, form + "(CharSequence, int, int)", host(host, r.buffer()), r.from(),
                        r.to())));
    }

    private static Answer renamed(boolean named, Answer answer) {
        return named && answer.kind() == Kind.SYNTAX && (answer.name().equals("NAN") || answer.name().equals("INFINITY"))
                ? Answer.refused(Kind.SYNTAX, "SPECIAL_VALUE", answer.index(), null, null, false) : answer;
    }

    private static void grammarReads(Judgement j, Case c, List<NumberGrammar> grammars, String read, String quiet,
                                     String check, Function<Object, Object> view) {
        for (NumberGrammar g : grammars) {
            for (String host : HOSTS) {
                readOf(j, c, "read", g, "NumberGrammar." + read, host, view, false);
                quietOf(j, c, "quiet", g, "NumberGrammar." + quiet, host, view, read(c));
                checkOf(j, c, "check", g, "NumberGrammar." + check, host, c.accepted() != null);
            }
        }
    }

    /** The answer of a read of the case's text: its value, or its refusal. */
    static Answer read(Case c) {
        return c.accepted() != null ? Answer.value(c.accepted()) : refused(c, true);
    }

    /**
     * The answer a refusal of a case asks: a reason, at the case's index where {@code indexed}; a limit the README
     * lists, with its figure; or a constraint named in upper case, as the port names it, with a length's count and the
     * bound the case's options give it, a run's figure or a size's bits and signedness, or none of either.
     */
    static Answer refused(Case c, boolean indexed) {
        HubSuite.Refusal refused = c.refused();
        if (refused.reason() != null) {
            NumberLimitException.Limit limit = PORT_LIMITS.get(refused.reason());
            Integer index = indexed ? refused.index() : null;
            return limit == null ? Answer.refused(Kind.SYNTAX, refused.reason(), index, null, null, false)
                    : Answer.refused(Kind.LIMIT, limit.name(), index, null, limitBound(limit, c), false);
        }
        NumberLimitException.Limit limit = PORT_LIMITS.get(refused.constraint());
        if (limit != null) {
            return Answer.refused(Kind.LIMIT, limit.name(), null, null, limitBound(limit, c), false);
        }
        Constraint constraint = Constraint.valueOf(refused.constraint().toUpperCase(Locale.ROOT));
        return Answer.refused(Kind.CONSTRAINT, constraint.name(), null, refused.count(), constraintBound(c, constraint),
                constraint == Constraint.SIZE && size(c).signed());
    }

    /**
     * The figure a limit's refusal carries for a case's text: the end of its range the value is past, of
     * {@code uint64}'s the upper as its bits, -1.
     */
    static long limitBound(NumberLimitException.Limit limit, Case c) {
        if (c.input() == null) {
            // A value past decimal128's exponent, whose end is the side of its power of ten.
            return decimal(c.value()).scale() < 0 ? 6_144 : -6_176;
        }
        String text = c.input();
        boolean unsigned = c.format().equals("uint64");
        return switch (limit) {
            case RANGE -> text.startsWith("-") ? (unsigned ? 0 : Long.MIN_VALUE) : (unsigned ? -1 : Long.MAX_VALUE);
            case EXPONENT -> text.toLowerCase(Locale.ROOT).contains("e-") ? -6_176 : 6_144;
            case WIDTH -> 32;
        };
    }

    /** The figure a constraint's refusal carries for a case: its length's, a run's or a size's, or none. */
    static Long constraintBound(Case c, Constraint constraint) {
        return switch (constraint) {
            case MIN_LENGTH -> HubSuite.longValue(c.option("min_length"));
            case MAX_LENGTH -> c.option("max_length") == null ? DEFAULT_MAX_LENGTH
                    : HubSuite.longValue(c.option("max_length"));
            case MAX_INTEGER_DIGITS -> HubSuite.longValue(c.option("max_integer_digits"));
            case SIZE -> size(c).bits();
            case REFUSE_OVERFLOW, MIN, EXCLUSIVE_MIN, MAX, EXCLUSIVE_MAX, MULTIPLE_OF, REFUSE_SUBNORMAL,
                    REFUSE_NEGATIVE_ZERO -> null;
        };
    }

    /** Whether the case's text has its format's form and a length admitted, a refusal of its value being neither. */
    private static boolean hasItsForm(Case c) {
        return c.accepted() != null || "RANGE".equals(c.refused().reason())
                || c.refused().constraint() != null && (BOUNDS.contains(c.refused().constraint())
                        || "refuse_overflow".equals(c.refused().constraint()));
    }

    /**
     * A scan answers with an index, or its complement; the reason is the README's, from where it stands, which
     * {@code special}, the case's grammar with the special values allowed, tells for a refusal at the start.
     */
    private static void scans(Judgement j, Case c, NumberGrammar grammar, NumberGrammar special) {
        String text = c.input();
        Ranged r = Ranged.of(text);
        for (String host : HOSTS) {
            j.ask("read", read(c), () -> scanned(text, 0, special, (Integer) Forms.call(grammar,
                    "NumberGrammar.scan(CharSequence, int, int)", host(host, text), 0, text.length())));
            j.ask("read", read(c), () -> scanned(text, r.from(), special, (Integer) Forms.call(grammar,
                    "NumberGrammar.scan(CharSequence, int, int)", host(host, r.buffer()), r.from(), r.to())));
        }
    }

    private static Answer scanned(String text, int offset, NumberGrammar special, int answer) {
        if (answer >= 0) {
            try {
                return Answer.value(Map.of("end", BigInteger.valueOf(Case.codePoints(text, answer - offset))));
            } catch (IllegalArgumentException e) {
                return Answer.value("an end at no position: " + answer);
            }
        }
        int index = ~answer - offset;
        if (index < 0 || index > text.length()) {
            return Answer.value("a refusal at no position: " + ~answer);
        }
        Reason reason = index == text.length() ? Reason.END : Reason.CHARACTER;
        int read = index == 0 ? special.scan(text, 0, text.length()) : -1;
        if (read > 0) {
            int s = text.charAt(0) == '-' || text.charAt(0) == '+' ? 1 : 0;
            if (text.startsWith(".n", s)) {
                reason = Reason.NAN;
            } else if (text.startsWith(".i", s)) {
                reason = Reason.INFINITY;
            }
        }
        return HubAnswers.inCodePoints(Answer.refused(Kind.SYNTAX, reason.name(), index, null, null, false), text, 0);
    }

    // The formats

    /**
     * What the reader asks of the case's format beyond the grammar and the parser: the formats whose builders take its
     * options, each by every read, quiet read and check, of its own options, of a caller's refusal, and of its
     * {@code STANDARD} where the case gives no option; and every write the README says the format has.
     */
    private static void otherFormats(Judgement j, Case c, Set<String> writing) {
        switch (c.format()) {
            case "int64", "uint64", "integer" -> integerFormat(j, c, writing);
            case "binary64", "binary32", "hex-float", "hex-float32" -> floatFormat(j, c, writing);
            case "decimal" -> decimalFormat(j, c, writing);
            case "rational" -> rationalFormat(j, c, writing);
            case "complex" -> complexFormat(j, c, writing);
            default -> {
            }
        }
    }

    /** Why a format is not asked a case, or null where it is; each why counted ({@link #notAsked}). */
    private static void notAsked(String format, String why) {
        HubAnswers.tally(format + " not asked: " + why);
    }

    /**
     * {@link #notAsked} of a case of a format that writes: an accepted case whose {@code written} is a spelling out of
     * bounds is told as one, so that the README's list is held whole, and counted apart, by why it was not asked.
     */
    private static void notAsked(String format, String why, Case c) {
        notAsked(format, why);
        if (c.value() != null) {
            HubAnswers.tally("write not asked: " + c.format() + ", " + why);
        }
        if (c.accepted() == null || c.written() == null || !heldWritten.contains(c.format())) {
            return;
        }
        HubAnswers.tally("write not asked: " + c.format() + ", " + why);
        boolean integer = format.equals("IntegerFormat");
        if (integer ? IntegerWrites.spelling(c) != null : ValueWrites.spelling(c, exactBounds) != null) {
            HubAnswers.spelling(c.id());
            HubAnswers.tally("spelling out of bounds not asked: " + c.format() + ", " + why);
        }
    }

    /**
     * The options of the case a format's builder has no option for, but those it reads as with none: a switch given
     * {@code false}, which the README says is the same as one not given, and {@code asNone} unless the options are
     * refused.
     */
    static String lacking(Case c, Set<String> takes, Set<String> asNone) {
        if (c.options() == null) {
            return null;
        }
        for (String option : new TreeSet<>(c.options().keySet())) {
            if (SWITCHES.contains(option) && Boolean.FALSE.equals(c.option(option))) {
                continue;
            }
            if (!takes.contains(option) && !(asNone.contains(option) && !refusesOptions(c))) {
                return option;
            }
        }
        return null;
    }

    /** The bounds a case gives as decimals, each the option's value. */
    private static BigDecimal decimalBound(Case c, Constraint constraint) {
        Object option = c.option(constraint.name().toLowerCase(Locale.ROOT));
        return option == null ? null : new BigDecimal((String) option);
    }

    /** The answer a caller's refusal is held to: the case's, handed the bound as the option's value. */
    private static Answering answering(Case c) {
        return new Answering(k -> decimalBound(c, k));
    }

    /**
     * The reads of one format of the case: each raising read, by the format's own exceptions, of a caller's refusal
     * and, without options, of {@code STANDARD}; each quiet read, which calls no refusal of a caller; and each check.
     */
    private static void formatReads(Judgement j, Case c, Object format, Object caller, Object standard,
                                    List<Read> reads, String check, boolean named) {
        List<Object[]> targets = new ArrayList<>();
        targets.add(new Object[] {"", format});
        targets.add(new Object[] {"caller ", caller});
        if (standard != null) {
            targets.add(new Object[] {"", standard});
        }
        for (Object[] target : targets) {
            String by = (String) target[0];
            for (String host : HOSTS) {
                for (Read read : reads) {
                    Answer expected = read.expected().apply(c);
                    if (expected == null) {
                        continue;
                    }
                    readOf(j, c, by + "read", target[1], read.raise(), host, read.view(), named, expected);
                    quietOf(j, c, by + "quiet", target[1], read.quiet(), host, read.quietView(), expected);
                }
                if (check != null) {
                    checkOf(j, c, by + "check", target[1], check, host, c.accepted() != null);
                }
            }
        }
    }

    /**
     * A read of a format, raising and quiet, each with its view of the value, and the answer it is held to of a case,
     * or null where it is not asked of it.
     */
    record Read(String raise, Function<Object, Object> view, String quiet, Function<Object, Object> quietView,
                Function<Case, Answer> expected) {
        Read(String raise, String quiet, Function<Object, Object> view) {
            this(raise, view, quiet, view, HubVectorsTest::read);
        }
    }

    /** A read of the case's text that answers the text itself, as read. */
    private static Read readString(String format) {
        return new Read(format + ".readString", v -> v, format + ".tryReadString", v -> v, c -> accepted(c, c.input()));
    }

    private static Answer accepted(Case c, Object value) {
        return c.accepted() != null ? Answer.value(value) : refused(c, true);
    }

    // IntegerFormat

    /** The options an {@link IntegerFormat} has, of a case of an integer read. */
    static final Set<String> INTEGER_OPTIONS = union(union(GRAMMAR, BOUNDS), Set.of("allow_integral_decimals",
            "size"));

    /**
     * A case of {@code int64}, {@code uint64} or {@code integer} asked of an {@link IntegerFormat} of its options,
     * where the format's builder takes each: every one, of a bound that is an integer. The format takes a bound as a
     * {@code BigInteger}, which the README allows ({@code docs/differences.md}): a bound of more than 1,024 digits
     * written out makes no format, and a zero bound of any exponent is the bound 0, so a case of either is held to that
     * in place of its answer.
     */
    private static void integerFormat(Judgement j, Case c, Set<String> writing) {
        String format = c.format();
        String why = integerWhy(c);
        if (why != null) {
            notAsked("IntegerFormat", why, c);
            return;
        }
        boolean differs = byBigInteger(c);
        if (differs) {
            HubAnswers.tally("IntegerFormat held to the README's allowed difference");
        }
        boolean builds = !refusesOptions(c) && !differs || refusesOptions(c) && differs;
        Answering answering = answering(c);
        IntegerFormat f = make(j, "IntegerFormat", builds, () -> integerBuilder(c, c.options()).build());
        if (f == null || differs) {
            return;
        }
        IntegerFormat caller = integerBuilder(c, c.options()).readRefusal(answering).writeRefusal(answering).build();
        answering.format = caller;
        IntegerFormat standard = c.options() == null ? IntegerFormat.STANDARD : null;
        if (c.input() != null) {
            List<Read> reads = switch (format) {
                case "int64" -> List.of(
                        new Read("IntegerFormat.readLong", "IntegerFormat.tryReadLong", Object::toString),
                        narrower("IntegerFormat.readInt", "IntegerFormat.tryReadInt", Integer.MIN_VALUE,
                                Integer.MAX_VALUE, Object::toString),
                        narrower("IntegerFormat.readShort", "IntegerFormat.tryReadShort", Short.MIN_VALUE,
                                Short.MAX_VALUE, Object::toString),
                        narrower("IntegerFormat.readByte", "IntegerFormat.tryReadByte", Byte.MIN_VALUE,
                                Byte.MAX_VALUE, Object::toString));
                case "uint64" -> List.of(
                        new Read("IntegerFormat.readUnsignedLong", "IntegerFormat.tryReadUnsignedLong",
                                v -> Long.toUnsignedString((Long) v)),
                        narrower("IntegerFormat.readUnsignedInt", "IntegerFormat.tryReadUnsignedInt", 0, 0xffff_ffffL,
                                v -> Integer.toUnsignedString((Integer) v)));
                default -> List.of(
                        new Read("IntegerFormat.readBigInteger", "IntegerFormat.tryReadBigInteger", Object::toString),
                        new Read("IntegerFormat.readString", v -> v, "IntegerFormat.tryReadString", v -> v,
                                k -> accepted(k, k.input())));
            };
            formatReads(j, c, f, caller, standard, reads, format.equals("integer") ? "IntegerFormat.isValid" : null,
                    false);
            HubAnswers.tally("IntegerFormat asked");
        }
        if (writing.contains(format)) {
            IntegerWrites.ask(j, c, f, caller, answering, standard);
        }
    }

    /** Why a case of an integer read is not asked of an {@link IntegerFormat}, or null where it is. */
    static String integerWhy(Case c) {
        String why = lacking(c, INTEGER_OPTIONS, Set.of());
        for (String bound : BOUNDS) {
            if (why == null && c.option(bound) != null && !isInteger(new BigDecimal((String) c.option(bound)))) {
                why = "a bound with a fraction";
            }
        }
        return why;
    }

    /** Whether {@code value} is an integer, whatever its scale. */
    static boolean isInteger(BigDecimal value) {
        return value.signum() == 0 || value.stripTrailingZeros().scale() <= 0;
    }

    /**
     * Whether an {@link IntegerFormat} answers the case otherwise than the suite by the rule of
     * {@code docs/differences.md} the README allows: a bound past 1,024 digits written out, which the format refuses,
     * where a case makes a parser of it; or a zero bound of an exponent past 8,192, which the format takes as 0, where
     * the case refuses its options.
     */
    static boolean byBigInteger(Case c) {
        for (String bound : BOUNDS) {
            if (c.option(bound) != null) {
                BigDecimal value = new BigDecimal((String) c.option(bound));
                if (!refusesOptions(c) && value.signum() != 0
                        && (long) value.precision() - value.scale() > NumberConstraints.MOST_DIGITS
                        || refusesOptions(c) && value.signum() == 0 && Math.abs((long) value.scale()) > 8_192) {
                    return true;
                }
            }
        }
        return false;
    }

    /** An {@link IntegerFormat}'s builder of {@code options}, each as the suite names it. */
    static IntegerFormat.Builder integerBuilder(Case c, Map<String, Object> options) {
        Map<String, Object> o = options == null ? Map.of() : options;
        IntegerFormat.Builder builder = IntegerFormat.builder()
                .allowPlusSign(Boolean.TRUE.equals(o.get("allow_plus_sign")))
                .allowLeadingPoint(Boolean.TRUE.equals(o.get("allow_leading_point")))
                .allowSeparators(Boolean.TRUE.equals(o.get("allow_separators")))
                .allowRadixPrefixes(Boolean.TRUE.equals(o.get("allow_radix_prefixes")))
                .allowSpecialValues(Boolean.TRUE.equals(o.get("allow_special_values")))
                .allowLeadingZeros(Boolean.TRUE.equals(o.get("allow_leading_zeros")))
                .refuseExponent(Boolean.TRUE.equals(o.get("refuse_exponent")))
                .allowIntegralDecimals(Boolean.TRUE.equals(o.get("allow_integral_decimals")));
        if (o.get("min_length") != null) {
            builder.minLength(HubSuite.longValue(o.get("min_length")));
        }
        if (o.get("max_length") != null) {
            builder.maxLength(HubSuite.longValue(o.get("max_length")));
        }
        if (o.get("max_integer_digits") != null) {
            builder.maxIntegerDigits(HubSuite.longValue(o.get("max_integer_digits")));
        }
        if (o.get("max_decimal_integer_digits") != null) {
            builder.maxDecimalIntegerDigits(HubSuite.longValue(o.get("max_decimal_integer_digits")));
        }
        if (o.get("max_fraction_digits") != null) {
            builder.maxFractionDigits(HubSuite.longValue(o.get("max_fraction_digits")));
        }
        for (String bound : BOUNDS) {
            if (o.get(bound) != null) {
                BigInteger value = new BigDecimal((String) o.get(bound)).toBigInteger();
                switch (bound) {
                    case "min" -> builder.min(value);
                    case "exclusive_min" -> builder.exclusiveMin(value);
                    case "max" -> builder.max(value);
                    case "exclusive_max" -> builder.exclusiveMax(value);
                    default -> builder.multipleOf(value);
                }
            }
        }
        if (o.get("size") != null) {
            Map<?, ?> size = (Map<?, ?>) o.get("size");
            builder.size(new IntegerSize(HubSuite.longValue(size.get("bits")), (Boolean) size.get("signed")));
        }
        return builder;
    }

    /**
     * A read of an {@code int64}'s case narrower than a {@code long}, or of a {@code uint64}'s narrower than its
     * unsigned {@code long}, held to the case: a value accepted within the type's range is answered, and one past it is
     * the limit {@code RANGE} of the end it is past, at the number's start; a value past the case's own type is past
     * the narrower one on the same side; any other refusal is the case's but a bound's, which judges a value the case
     * does not state, and is not asked here: {@code HostTypeEdgeTest} holds it.
     */
    private static Read narrower(String raise, String quiet, long least, long greatest, Function<Object, Object> view) {
        Function<Case, Answer> expected = c -> {
            if (c.accepted() != null) {
                BigInteger value = new BigInteger((String) c.accepted());
                return value.compareTo(BigInteger.valueOf(least)) < 0 ? range(least)
                        : value.compareTo(BigInteger.valueOf(greatest)) > 0 ? range(greatest) : Answer.value(c.accepted());
            }
            if ("RANGE".equals(c.refused().reason())) {
                long figure = limitBound(NumberLimitException.Limit.RANGE, c);
                return range(c.format().equals("int64") ? figure < 0 ? least : greatest
                        : figure == 0 ? least : greatest);
            }
            return c.refused().constraint() != null && BOUNDS.contains(c.refused().constraint()) ? null
                    : refused(c, true);
        };
        return new Read(raise, view, quiet, view, expected);
    }

    private static Answer range(long end) {
        return Answer.refused(Kind.LIMIT, "RANGE", 0, null, end, false);
    }

    // FloatFormat

    /** The options a {@link FloatFormat} has, of a case of a read of a float, each as the suite names it. */
    static final Set<String> FLOAT_OPTIONS = Set.of("allow_plus_sign", "allow_leading_point",
            "allow_separators", "allow_special_values", "allow_leading_zeros", "refuse_exponent", "refuse_overflow",
            "min_length", "max_length", "max_integer_digits", "max_decimal_integer_digits", "max_fraction_digits", "min",
            "exclusive_min", "max", "exclusive_max");

    /** Why a case of a read of a float is not asked of a {@link FloatFormat}, or null where it is. */
    static String floatWhy(Case c) {
        boolean hex = c.format().startsWith("hex-float");
        String why = c.option("multiple_of") != null ? "multiple_of" : c.option("size") != null ? "size"
                : !hex && on(c, "allow_radix_prefixes") ? "allow_radix_prefixes" : null;
        if (why == null && hex && !refusesOptions(c) && !c.input().matches("[+-]?0x.*")
                && NumberScanner.special(c.input(), 0, c.input().length(), grammar(c).allowSpecialValues(true).build())
                != c.input().length()) {
            why = "a hex read's text read as a number";
        }
        return why == null ? lacking(c, union(FLOAT_OPTIONS, Set.of("allow_radix_prefixes")), Set.of()) : why;
    }

    /**
     * A case of a read of a float asked of a {@link FloatFormat} of its options and width. {@code binary64} and
     * {@code binary32} are a format that reads no hex float, whose {@code allowNan} and {@code allowInfinity} are both
     * the case's {@code allow_special_values}. {@code hex-float} and {@code hex-float32} are one that reads hex floats
     * and no special value, as the suite's read holds none: its {@code allow_radix_prefixes} changes nothing, and its
     * {@code allow_special_values} changes only the reason a special value whole is refused for, which the format
     * gives as {@code NAN} or {@code INFINITY} and the suite names {@code SPECIAL_VALUE} with the switch. So the format
     * is asked a text that opens with {@code 0x} after a sign, which it reads as a hex float, and a special value whole;
     * not a text it would read as a decimal number. It has no step and no size, and reads no radix prefix.
     */
    private static void floatFormat(Judgement j, Case c, Set<String> writing) {
        boolean hex = c.format().startsWith("hex-float");
        String why = floatWhy(c);
        if (why != null) {
            notAsked("FloatFormat", why, c);
            return;
        }
        boolean switched = on(c, "allow_special_values");
        Supplier<FloatFormat.Builder> builder = () -> floatBuilder(c);
        FloatFormat f = make(j, "FloatFormat", !refusesOptions(c), () -> builder.get().build());
        HubAnswers.tally("FloatFormat asked");
        if (f == null) {
            return;
        }
        Answering answering = new Answering(k -> {
            BigDecimal bound = decimalBound(c, k);
            return bound == null ? null : BigDecimal.valueOf(rounded(c, bound));
        });
        FloatFormat caller = builder.get().readRefusal(answering).writeRefusal(answering).build();
        answering.format = caller;
        boolean single = FLOAT_WIDTHS.get(c.format()) == FloatFormat.Width.BINARY32;
        FloatFormat standard = c.options() == null && c.format().equals("binary64") ? FloatFormat.STANDARD : null;
        String read = single ? "FloatFormat.readFloat" : "FloatFormat.readDouble";
        String quiet = single ? "FloatFormat.tryReadFloat" : "FloatFormat.tryReadDouble";
        Function<Object, Object> quietView = single ? v -> typedValue((float) (double) (Double) v)
                : HubVectorsTest::typedValue;
        if (c.input() != null) {
            formatReads(j, c, f, caller, standard, List.of(
                    new Read(read, HubVectorsTest::typedValue, quiet, quietView, HubVectorsTest::read),
                    new Read("FloatFormat.readBigDecimal", v -> floatBits(single, (BigDecimal) v),
                            "FloatFormat.tryReadBigDecimal", v -> floatBits(single, (BigDecimal) v),
                            k -> asDecimal(k, single)),
                    readString("FloatFormat")), "FloatFormat.isValid", hex && switched);
        }
        if (writing.contains(c.format())) {
            ValueWrites.ask(j, c, new ValueWrites.Formats(f, caller, standard, k -> floatBuilder(k).build()), heldWritten,
                    exactBounds);
        }
    }

    /** A {@link FloatFormat}'s builder of the case's options, of its width, each option as the suite names it. */
    static FloatFormat.Builder floatBuilder(Case c) {
        boolean hex = c.format().startsWith("hex-float");
        boolean switched = on(c, "allow_special_values");
        FloatFormat.Builder b = FloatFormat.builder()
                .width(FLOAT_WIDTHS.get(c.format())).allowHexFloats(hex)
                .allowPlusSign(on(c, "allow_plus_sign")).allowLeadingPoint(on(c, "allow_leading_point"))
                .allowSeparators(on(c, "allow_separators")).allowLeadingZeros(on(c, "allow_leading_zeros"))
                .refuseExponent(on(c, "refuse_exponent")).refuseOverflow(on(c, "refuse_overflow"))
                .allowNan(switched && !hex).allowInfinity(switched && !hex);
        figure(c, "min_length", b::minLength);
        figure(c, "max_length", b::maxLength);
        figure(c, "max_integer_digits", b::maxIntegerDigits);
        figure(c, "max_decimal_integer_digits", b::maxDecimalIntegerDigits);
        figure(c, "max_fraction_digits", b::maxFractionDigits);
        for (Constraint k : List.of(Constraint.MIN, Constraint.EXCLUSIVE_MIN, Constraint.MAX,
                Constraint.EXCLUSIVE_MAX)) {
            BigDecimal value = decimalBound(c, k);
            if (value != null) {
                switch (k) {
                    case MIN -> b.min(value);
                    case EXCLUSIVE_MIN -> b.exclusiveMin(value);
                    case MAX -> b.max(value);
                    default -> b.exclusiveMax(value);
                }
            }
        }
        return b;
    }

    /** A bound of a read of a float as the format rounds it, to the case's width. */
    private static double rounded(Case c, BigDecimal bound) {
        return FLOAT_WIDTHS.get(c.format()) == FloatFormat.Width.BINARY32 ? bound.floatValue() : bound.doubleValue();
    }

    /** A float read as a {@code BigDecimal}, as the bits of the float of the width it holds. */
    private static Object floatBits(boolean single, BigDecimal value) {
        return single ? typedValue(value.floatValue()) : typedValue(value.doubleValue());
    }

    /**
     * The answer of {@code readBigDecimal} of a case of a read of a float: the float read, which holds no NaN, no
     * infinity and no negative zero: a special value is refused {@code SPECIAL_VALUE} at the number's start, and a
     * negative zero is zero.
     */
    private static Answer asDecimal(Case c, boolean single) {
        if (c.accepted() == null) {
            return refused(c, true);
        }
        String bits = (String) c.accepted();
        double value = single ? Float.intBitsToFloat(Integer.parseUnsignedInt(bits, 16))
                : Double.longBitsToDouble(Long.parseUnsignedLong(bits, 16));
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return Answer.refused(Kind.SYNTAX, "SPECIAL_VALUE", 0, null, null, false);
        }
        return Answer.value(single ? typedValue((float) value == 0 ? 0f : (float) value)
                : typedValue(value == 0 ? 0d : value));
    }

    // DecimalFormat

    /** The options a {@link DecimalFormat} has, of a case of {@code decimal}. */
    static final Set<String> DECIMAL_OPTIONS = union(union(LENGTHS, DIGIT_BOUNDS), union(BOUNDS, Set.of(
            "allow_plus_sign", "allow_leading_point", "allow_separators", "allow_leading_zeros", "refuse_exponent")));

    private static void decimalFormat(Judgement j, Case c, Set<String> writing) {
        String why = lacking(c, DECIMAL_OPTIONS, Set.of());
        if (why != null) {
            notAsked("DecimalFormat", why, c);
            return;
        }
        Supplier<DecimalFormat.Builder> builder = () -> decimalBuilder(c);
        DecimalFormat f = make(j, "DecimalFormat", !refusesOptions(c), () -> builder.get().build());
        HubAnswers.tally("DecimalFormat asked");
        if (f == null) {
            return;
        }
        Answering answering = answering(c);
        DecimalFormat caller = builder.get().readRefusal(answering).writeRefusal(answering).build();
        answering.format = caller;
        DecimalFormat standard = c.options() == null ? DecimalFormat.STANDARD : null;
        if (c.input() != null) {
            formatReads(j, c, f, caller, standard, List.of(new Read("DecimalFormat.readBigDecimal",
                    "DecimalFormat.tryReadBigDecimal", HubVectorsTest::typedValue), readString("DecimalFormat")),
                    "DecimalFormat.isValid", false);
        }
        if (writing.contains(c.format())) {
            ValueWrites.ask(j, c, new ValueWrites.Formats(f, caller, standard, k -> decimalBuilder(k).build()), heldWritten,
                    exactBounds);
        }
    }

    /** A {@link DecimalFormat}'s builder of the case's options. */
    static DecimalFormat.Builder decimalBuilder(Case c) {
        DecimalFormat.Builder b = DecimalFormat.builder()
                .allowPlusSign(on(c, "allow_plus_sign")).allowLeadingPoint(on(c, "allow_leading_point"))
                .allowSeparators(on(c, "allow_separators")).allowLeadingZeros(on(c, "allow_leading_zeros"))
                .refuseExponent(on(c, "refuse_exponent"));
        figure(c, "min_length", b::minLength);
        figure(c, "max_length", b::maxLength);
        figure(c, "max_integer_digits", b::maxIntegerDigits);
        figure(c, "max_decimal_integer_digits", b::maxDecimalIntegerDigits);
        figure(c, "max_fraction_digits", b::maxFractionDigits);
        for (Constraint k : List.of(Constraint.MIN, Constraint.EXCLUSIVE_MIN, Constraint.MAX,
                Constraint.EXCLUSIVE_MAX, Constraint.MULTIPLE_OF)) {
            BigDecimal value = decimalBound(c, k);
            if (value != null) {
                switch (k) {
                    case MIN -> b.min(value);
                    case EXCLUSIVE_MIN -> b.exclusiveMin(value);
                    case MAX -> b.max(value);
                    case EXCLUSIVE_MAX -> b.exclusiveMax(value);
                    default -> b.multipleOf(value);
                }
            }
        }
        return b;
    }

    // RationalFormat and ComplexFormat

    /** The options a {@link RationalFormat} has, of a case of {@code rational}. */
    static final Set<String> RATIONAL_OPTIONS = union(LENGTHS, Set.of("allow_plus_sign", "allow_separators",
            "allow_leading_zeros"));

    /**
     * A case of {@code rational} asked of a {@link RationalFormat} of its options, where its builder takes each, the
     * bounds on digits apart, which {@code rational} reads as with none (the README, The options), and which the
     * format is made without, where they make a grammar. The value read is a fraction, which is equal to the case's
     * terms; read by parts, it is the terms as read, the sign the numerator's.
     */
    private static void rationalFormat(Judgement j, Case c, Set<String> writing) {
        String why = lacking(c, RATIONAL_OPTIONS, DIGIT_BOUNDS);
        if (why != null) {
            notAsked("RationalFormat", why, c);
            return;
        }
        Supplier<RationalFormat.Builder> builder = () -> rationalBuilder(c);
        RationalFormat f = make(j, "RationalFormat", !refusesOptions(c), () -> builder.get().build());
        HubAnswers.tally("RationalFormat asked");
        if (f == null) {
            return;
        }
        Answering answering = answering(c);
        RationalFormat caller = builder.get().readRefusal(answering).writeRefusal(answering).build();
        answering.format = caller;
        RationalValue<List<BigInteger>> parts = (numerator, denominator) -> List.of(numerator, denominator);
        RationalFormat standard = c.options() == null ? RationalFormat.STANDARD : null;
        if (c.input() != null) {
            formatReads(j, c, f, caller, standard, List.of(
                    new Read("RationalFormat.readRational", v -> v, "RationalFormat.tryReadRational", v -> v,
                            k -> accepted(k, k.accepted() == null ? null : fraction(k.accepted()))),
                    readString("RationalFormat")), "RationalFormat.isValid", false);
            valueReads(j, c, f, caller, "RationalFormat", parts, k -> accepted(k, k.accepted() == null ? null
                    : terms(k.accepted())));
        }
        if (writing.contains(c.format())) {
            ValueWrites.ask(j, c, new ValueWrites.Formats(f, caller, standard, k -> rationalBuilder(k).build()), heldWritten,
                    exactBounds);
        }
    }

    /** The options a {@link ComplexFormat} has, of a case of {@code complex}. */
    static final Set<String> COMPLEX_OPTIONS = union(LENGTHS, Set.of("allow_plus_sign", "allow_leading_point",
            "allow_separators", "allow_leading_zeros", "refuse_exponent"));

    /**
     * A case of {@code complex} asked of a {@link ComplexFormat} of its options and of decimal parts, where its builder
     * takes each, the bounds on digits apart, as of {@code rational}. The value read is the two parts, each a decimal
     * of its digits as written and its sign, a part the text does not hold being zero.
     */
    private static void complexFormat(Judgement j, Case c, Set<String> writing) {
        String why = lacking(c, COMPLEX_OPTIONS, DIGIT_BOUNDS);
        if (why != null) {
            notAsked("ComplexFormat", why, c);
            return;
        }
        Supplier<ComplexFormat.Builder> builder = () -> complexBuilder(c);
        ComplexFormat f = make(j, "ComplexFormat", !refusesOptions(c), () -> builder.get().build());
        HubAnswers.tally("ComplexFormat asked");
        if (f == null) {
            return;
        }
        Answering answering = answering(c);
        ComplexFormat caller = builder.get().readRefusal(answering).writeRefusal(answering).build();
        answering.format = caller;
        ComplexValue<List<BigDecimal>> parts = (real, imaginary) -> List.of(real, imaginary);
        ComplexFormat standard = c.options() == null ? ComplexFormat.STANDARD : null;
        if (c.input() != null) {
            formatReads(j, c, f, caller, standard, List.of(
                    new Read("ComplexFormat.readComplex", v -> v, "ComplexFormat.tryReadComplex", v -> v,
                            k -> accepted(k, k.accepted() == null ? null : complexValue(k.accepted()))),
                    readString("ComplexFormat")), "ComplexFormat.isValid", false);
            valueReads(j, c, f, caller, "ComplexFormat", parts, k -> accepted(k, k.accepted() == null ? null
                    : complexParts(k.accepted())));
        }
        if (writing.contains(c.format())) {
            ValueWrites.ask(j, c, new ValueWrites.Formats(f, caller, standard, k -> complexBuilder(k).build()), heldWritten,
                    exactBounds);
        }
    }

    /** A {@link RationalFormat}'s builder of the case's options. */
    static RationalFormat.Builder rationalBuilder(Case c) {
        RationalFormat.Builder b = RationalFormat.builder().allowPlusSign(on(c, "allow_plus_sign"))
                .allowSeparators(on(c, "allow_separators")).allowLeadingZeros(on(c, "allow_leading_zeros"));
        figure(c, "min_length", b::minLength);
        figure(c, "max_length", b::maxLength);
        return b;
    }

    /** A {@link ComplexFormat}'s builder of the case's options. */
    static ComplexFormat.Builder complexBuilder(Case c) {
        ComplexFormat.Builder b = ComplexFormat.builder().component(ComplexFormat.Component.DECIMAL)
                .allowPlusSign(on(c, "allow_plus_sign")).allowLeadingPoint(on(c, "allow_leading_point"))
                .allowSeparators(on(c, "allow_separators")).allowLeadingZeros(on(c, "allow_leading_zeros"))
                .refuseExponent(on(c, "refuse_exponent"));
        figure(c, "min_length", b::minLength);
        figure(c, "max_length", b::maxLength);
        return b;
    }

    /** The reads by parts, {@code readValue} and {@code tryReadValue}, of a format given {@code parts}. */
    private static void valueReads(Judgement j, Case c, Object format, Object caller, String name, Object parts,
                                   Function<Case, Answer> expected) {
        String text = c.input();
        Ranged r = Ranged.of(text);
        Answer answer = expected.apply(c);
        Answer quiet = answer.isValue() ? answer : Answer.nothing();
        for (Object[] target : new Object[][] {{"", format}, {"caller ", caller}}) {
            for (String host : HOSTS) {
                j.ask(target[0] + "read", answer, () -> HubAnswers.outcome(() -> Forms.call(target[1],
                        name + ".readValue(CharSequence, " + parts(name) + ")", host(host, text), parts), v -> v,
                        text, 0));
                j.ask(target[0] + "read", answer, () -> HubAnswers.outcome(() -> Forms.call(target[1],
                        name + ".readValue(CharSequence, int, int, " + parts(name) + ")", host(host, r.buffer()),
                        r.from(), r.to(), parts), v -> v, text, r.from()));
                j.ask(target[0] + "quiet", quiet, () -> HubAnswers.quiet(() -> Forms.call(target[1],
                        name + ".tryReadValue(CharSequence, " + parts(name) + ")", host(host, text), parts), v -> v,
                        text, 0));
                j.ask(target[0] + "quiet", quiet, () -> HubAnswers.quiet(() -> Forms.call(target[1],
                        name + ".tryReadValue(CharSequence, int, int, " + parts(name) + ")", host(host, r.buffer()),
                        r.from(), r.to(), parts), v -> v, text, r.from()));
            }
        }
    }

    private static String parts(String format) {
        return format.equals("RationalFormat") ? "RationalValue" : "ComplexValue";
    }

    /** A digit string of a case's value as an integer, its separators dropped. */
    private static BigInteger integer(Object digits) {
        return new BigInteger(((String) digits).replace("_", ""));
    }

    /** A case's rational value, its terms and its sign, as the two terms, the sign the numerator's. */
    static List<BigInteger> terms(Object value) {
        Map<?, ?> v = (Map<?, ?>) value;
        BigInteger numerator = integer(v.get("numerator"));
        return List.of("-".equals(v.get("sign")) ? numerator.negate() : numerator, integer(v.get("denominator")));
    }

    /** A case's rational value as a {@link Rational}, which is equal to any of the same value. */
    static Object fraction(Object value) {
        List<BigInteger> terms = terms(value);
        return terms.get(1).signum() == 0 ? "no fraction: a denominator of 0" : new Rational(terms.get(0),
                terms.get(1));
    }

    /** A part of a case's complex value as a decimal, its separators dropped, its sign given, and zero where absent. */
    private static BigDecimal part(Map<?, ?> value, String magnitude, String sign) {
        Object digits = value.get(magnitude);
        if (digits == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal part = new BigDecimal(((String) digits).replace("_", ""));
        // A zero keeps no power of ten above 0 (the README, Values), so 0e3 is 0.
        if (part.signum() == 0 && part.scale() < 0) {
            part = part.setScale(0);
        }
        return "-".equals(value.get(sign)) ? part.negate() : part;
    }

    static List<BigDecimal> complexParts(Object value) {
        Map<?, ?> v = (Map<?, ?>) value;
        return List.of(part(v, "real", "real_sign"), part(v, "imaginary", "imaginary_sign"));
    }

    static Object complexValue(Object value) {
        List<BigDecimal> parts = complexParts(value);
        return new Complex(parts.get(0), parts.get(1));
    }

    // decimal-text

    /**
     * A case of {@code decimal-text}: the writer of its options, its value written, or refused for
     * {@code max_integer_digits} with the figure of that option; and a text written is read back by
     * {@link NumberGrammar#JSON}'s rules to the value rounded.
     */
    private static void decimalText(Judgement j, Case c) {
        DecimalWriter.Builder builder = DecimalWriter.builder();
        figure(c, "max_fraction_digits", v -> builder.maxFractionDigits(Math.toIntExact(v)));
        figure(c, "min_fraction_digits", v -> builder.minFractionDigits(Math.toIntExact(v)));
        figure(c, "max_integer_digits", v -> builder.maxIntegerDigits(Math.toIntExact(v)));
        if (c.option("rounding") != null) {
            builder.rounding(DecimalRounding.valueOf(((String) c.option("rounding")).toUpperCase(Locale.ROOT)));
        }
        DecimalWriter writer = make(j, "DecimalWriter", !refusesOptions(c), builder::build);
        if (writer == null) {
            return;
        }
        BigDecimal decimal = decimal(c.value());
        Answer expected = c.written() != null ? Answer.value(c.written()) : refused(c, false);
        j.ask("write", expected, () -> HubAnswers.outcome(() -> Forms.call(writer, "DecimalWriter.write(BigDecimal)",
                decimal), v -> v, "", 0));
        if (c.written() == null || Math.abs((long) decimal.scale()) > 100_000
                || c.written().length() > NumberGrammar.GREATEST_MAX_LENGTH) {
            return;
        }
        // The text reads back, a number of RFC 8259 with no switch, to the number written once rounded. The JDK's
        // setScale divides by ten to the places dropped, so a value of a vast scale is not read back here.
        Integer places = c.option("max_fraction_digits") == null ? null : HubSuite.integer(c.option(
                "max_fraction_digits"));
        BigDecimal rounded = places == null || decimal.scale() <= places ? decimal : decimal.setScale(places,
                "half_away_from_zero".equals(c.option("rounding")) ? RoundingMode.HALF_UP : RoundingMode.HALF_EVEN);
        NumberForm form = NumberGrammar.builder().maxLength(NumberGrammar.GREATEST_MAX_LENGTH).build()
                .parse(c.written());
        BigDecimal read = form instanceof NumberForm.FloatForm ff ? NumberForms.toBigDecimal(ff)
                : new BigDecimal(NumberForms.toBigInteger(form));
        if (read.compareTo(rounded) != 0) {
            j.fault("write wrote " + HubSuite.show(c.written()) + ", which reads back to another number");
        }
    }

    /** A case's decimal value, {@code unscaled} and {@code exponent}, as a {@code BigDecimal}. */
    static BigDecimal decimal(Object value) {
        Map<?, ?> v = (Map<?, ?>) value;
        // An exponent of -2,147,483,647 to 2,147,483,648, the hub's, is a scale an int holds.
        return new BigDecimal(new BigInteger((String) v.get("unscaled")),
                Math.toIntExact(-Long.parseLong((String) v.get("exponent"))));
    }

    // Values as a case holds them

    static Object form(Object read) {
        Map<String, Object> form = new HashMap<>();
        switch ((NumberForm) read) {
            case NumberForm.IntegerForm f -> {
                sign(form, "sign", f.sign());
                form.put("kind", "integer");
                form.put("digits", f.digits());
                form.put("value", NumberForms.toBigInteger(f).toString());
            }
            case NumberForm.BasedIntegerForm f -> {
                sign(form, "sign", f.sign());
                form.put("kind", "based-integer");
                form.put("radix", BigInteger.valueOf(switch (f.radix()) {
                    case HEX -> 16;
                    case OCTAL -> 8;
                    case BINARY -> 2;
                }));
                form.put("digits", f.digits());
                form.put("value", NumberForms.toBigInteger(f).toString());
            }
            case NumberForm.FloatForm f -> {
                sign(form, "sign", f.sign());
                form.put("kind", "float");
                f.integerPart().ifPresent(v -> form.put("integer", v));
                f.fractionDigits().ifPresent(v -> form.put("fraction", v));
                f.exponent().ifPresent(e -> {
                    form.put("exponent", e.digits());
                    sign(form, "exponent_sign", e.sign());
                });
                // The form's own digits and places: its value keeps no power of ten of a zero, and has a bound.
                String fraction = f.fractionDigits().orElse("");
                BigInteger unscaled = new BigInteger((f.integerPart().orElse("") + fraction).replace("_", ""));
                form.put("unscaled", (f.sign().equals(Optional.of(NumberForm.Sign.MINUS)) ? unscaled.negate()
                        : unscaled).toString());
                BigInteger exponent = f.exponent().map(e -> new BigInteger(e.digits().replace("_", "")))
                        .orElse(BigInteger.ZERO);
                boolean shrinks = f.exponent().flatMap(NumberForm.ExponentPart::sign)
                        .equals(Optional.of(NumberForm.Sign.MINUS));
                form.put("scale", BigInteger.valueOf(fraction.replace("_", "").length())
                        .add(shrinks ? exponent : exponent.negate()));
            }
            case NumberForm.SpecialValueForm f -> {
                sign(form, "sign", f.sign());
                form.put("kind", "special-value");
                form.put("special", f.kind().name().toLowerCase(Locale.ROOT));
            }
        }
        return form;
    }

    static Object rational(Object read) {
        RationalForm r = (RationalForm) read;
        Map<String, Object> form = new HashMap<>();
        sign(form, "sign", r.sign());
        form.put("numerator", r.numerator());
        form.put("denominator", r.denominator());
        return form;
    }

    static Object complex(Object read) {
        ComplexForm z = (ComplexForm) read;
        Map<String, Object> form = new HashMap<>();
        sign(form, "real_sign", z.realSign());
        z.realMagnitude().ifPresent(v -> form.put("real", v));
        sign(form, "imaginary_sign", z.imaginarySign());
        z.imaginaryMagnitude().ifPresent(v -> form.put("imaginary", v));
        return form;
    }

    private static void sign(Map<String, Object> form, String key, Optional<NumberForm.Sign> sign) {
        sign.ifPresent(s -> form.put(key, s == NumberForm.Sign.PLUS ? "+" : "-"));
    }

    static Object typedValue(Object read) {
        return switch (read) {
            case Double d -> String.format("%016x", Double.doubleToRawLongBits(d));
            case Float f -> String.format("%08x", Float.floatToRawIntBits(f));
            case BigDecimal d -> Map.of("exponent", String.valueOf(-(long) d.scale()),
                    "unscaled", d.unscaledValue().toString());
            default -> read.toString();
        };
    }

    // The names a case is asked by

    /**
     * The names every case of {@code c}'s shape must be asked by: of each form that answers for its format, under
     * each host, whole and over a range, of each target, as {@link #ask} asks them. It is the reader's statement of
     * what it asks, apart from the asking, so that a question left out of {@link #ask} fails the case by name.
     */
    static Set<String> required(Case c, Set<String> writing) {
        return Required.of(c, writing);
    }

}
