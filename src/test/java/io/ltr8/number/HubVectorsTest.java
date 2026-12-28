package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Counts;
import io.ltr8.vectors.HubSuite.Format;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.nio.CharBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The hub's conformance suite ({@code ltr8-number/conformance/cases/}), every case judged through each entry point of
 * {@link NumberGrammar}, {@link NumberParser} and {@link NumberForms#floatToken}: whole, as a {@code String} and as a
 * {@code CharBuffer}, and over a range of a larger text, raising and answering quietly. A refusal the hub's README
 * lists under {@code ## The limits} is held to be this port's {@link NumberLimitException}, and every limit and length
 * refusal to carry its figure. A case of a float read is given to the parser with its width
 * ({@link NumberParser.Builder#floatWidth}), so that its bounds are judged at build as they round, as the suite's
 * parser judges them; the cases of the integer reads are asked of an {@link IntegerFormat} too, and those of the float reads
 * of a {@link FloatFormat}, each where its builder takes the case's options.
 */
class HubVectorsTest {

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
    /** The refusals the hub's README lists as limits, each as this port's {@link Limit}. */
    private static final Map<String, Limit> PORT_LIMITS = Map.of("exponent", Limit.EXPONENT, "RANGE", Limit.RANGE);
    /** The hub's {@code ## The limits} table as it stands: each refusal, the reads it applies to, and its range. */
    private static final List<List<String>> THE_LIMITS = List.of(
            List.of("`exponent`", "`decimal`", "-6,176 to 6,144"),
            List.of("`RANGE`", "`int64`", "-2^63 to 2^63 - 1"),
            List.of("`RANGE`", "`uint64`", "0 to 2^64 - 1"));
    /**
     * The reasons of {@code rational} and {@code complex}: a special value whole is named, as of ltr8-io/ltr8-number#90,
     * though neither holds one.
     */
    private static final Map<String, Boolean> SYNTAX = Map.of("CHARACTER", true, "END", true, "NAN", true,
            "INFINITY", true, "SPECIAL_VALUE", true);
    /** The reasons of {@code number}, of {@code scan} and of a typed read of a number: a special value's two too. */
    private static final Map<String, Boolean> NUMBER_SYNTAX = Map.of("CHARACTER", true, "END", true, "NAN", true,
            "INFINITY", true);
    private static final Map<String, Boolean> HEX_TYPED = Map.of("CHARACTER", true, "END", true, "DECIMAL", true,
            "SPECIAL_VALUE", true, "RANGE", true, "NAN", true, "INFINITY", true);
    private static final Map<String, Boolean> TYPED = Map.of("CHARACTER", true, "END", true, "DECIMAL", true,
            "SPECIAL_VALUE", true, "RANGE", true, "NAN", true, "INFINITY", true);
    private static final Format SYNTACTIC = new Format(GRAMMAR, SYNTAX, LENGTHS, LIMITS).writingNothing();
    /**
     * Every format that reads a text is refused for its length, {@code scan} apart, which takes the options and is held to
     * none.
     */
    private static final Map<String, Format> FORMATS = Map.ofEntries(
            Map.entry("number", new Format(GRAMMAR, NUMBER_SYNTAX, LENGTHS, LIMITS).writingNothing()),
            Map.entry("scan", new Format(GRAMMAR, NUMBER_SYNTAX, Set.of(), LIMITS).writingNothing()),
            Map.entry("rational", SYNTACTIC),
            Map.entry("complex", SYNTACTIC),
            Map.entry("int64", withRule(typed(TYPED, "allow_integral_decimals"), "size")),
            Map.entry("uint64", withRule(typed(TYPED, "allow_integral_decimals"), "size")),
            Map.entry("integer", withRule(typed(TYPED, "allow_integral_decimals"), "size")),
            Map.entry("binary64", overflowing(typed(TYPED, "refuse_overflow"))),
            Map.entry("binary32", overflowing(typed(TYPED, "refuse_overflow"))),
            Map.entry("hex-float", overflowing(typed(HEX_TYPED, "refuse_overflow"))),
            Map.entry("hex-float32", overflowing(typed(HEX_TYPED, "refuse_overflow"))),
            Map.entry("decimal", withRule(typed(TYPED), "exponent")),
            Map.entry("binary64-text", new Format(Set.of(), Map.of(), Set.of())),
            Map.entry("decimal-text", new Format(WRITER, Map.of(), Set.of("max_integer_digits"))));

    private static final Set<String> TYPED_FORMATS = Set.of("int64", "uint64", "integer", "binary64", "binary32",
            "hex-float", "hex-float32", "decimal");

    // Text about a range, so that a refusal's index is seen to count from the start of the caller's buffer, and a
    // read is seen to stop at the range's end: neither is a character any number continues with.
    private static final String BEFORE = "x9.";
    private static final String AFTER = "5e";

    /** A typed read's format: every one takes the size of ltr8-io/ltr8-number#84, and the integer reads judge it. */
    private static Format typed(Map<String, Boolean> reasons, String... own) {
        return new Format(union(union(GRAMMAR, BOUNDS), union(Set.of(own), Set.of("size"))), reasons,
                union(BOUNDS, LENGTHS), LIMITS).writingNothing();
    }

    /** {@code format}, whose parser may refuse for {@code rule} too: an option of its own, or none. */
    private static Format withRule(Format format, String rule) {
        return new Format(format.options(), format.reasons(), union(format.constraints(), Set.of(rule)),
                format.limits(), format.whether(), format.writes());
    }

    /**
     * {@code format}, a read of a float, which a case may refuse for {@code refuse_overflow} without setting it: the
     * option is off by default, and a read that reads no infinity overrides that, as of ltr8-io/ltr8-number#89.
     */
    private static Format overflowing(Format format) {
        Format ruled = withRule(format, "refuse_overflow");
        return new Format(ruled.options(), ruled.reasons(), ruled.constraints(),
                union(ruled.limits(), Set.of("refuse_overflow")), ruled.whether(), ruled.writes());
    }

    private static Set<String> union(Set<String> one, Set<String> other) {
        Set<String> union = new HashSet<>(one);
        union.addAll(other);
        return Set.copyOf(union);
    }

    /** The capability this port lacks, as the hub's {@code docs/differences.md} declares it: it reads characters. */
    private static final Set<String> LACKS = Set.of("octets");

    /**
     * The hub's own capabilities, each a switch a case's options give, {@code true} or {@code false}: this port's
     * grammar has both, so it declares neither and gives the switch to the grammar of every case that gives it, as the
     * case gives it.
     */
    private static final List<String> SWITCH_CAPABILITIES = List.of("allow_leading_zeros", "refuse_exponent");

    /**
     * The hub's capabilities of ltr8-io/ltr8-number#72: {@code digit_bounds}, which a case of a format that reads a text
     * marks where its options give a bound on digits, whatever the figure, and {@code decimal_writer}, which every case
     * of {@code decimal-text} marks. This port has the bounds and the writer, so it declares neither and asks every
     * case of each. So too {@code special_values_switch}, of ltr8-io/ltr8-number#90: this reader asks {@code rational}
     * and {@code complex} of {@link NumberGrammar}, and the hex floats of {@link NumberParser}, each of a grammar of the
     * switch, so it declares nothing and gives the switch as the case gives it.
     */
    private static final List<String> BOUND_CAPABILITIES = List.of("digit_bounds", "decimal_writer",
            "exponent_past_int32", "size", "uint64", "special_values_switch");

    /** The reads that hold no special value, whose cases that give the switch mark {@code special_values_switch}. */
    private static final Set<String> NO_SPECIAL_VALUE = Set.of("rational", "complex", "hex-float", "hex-float32");

    /** The exponent of a {@code decimal-text} case's value one past an {@code int32}, which a scale holds. */
    private static final String PAST_INT32 = "2147483648";

    private static List<String> marks(Case c) {
        String exponent = c.value() instanceof Map<?, ?> value ? (String) value.get("exponent") : null;
        return marks(c.format(), c::option, exponent);
    }

    /**
     * The hub's capabilities a case marks, of its format, its options and its value's exponent: this port has each, so
     * it declares none and asks every case, {@code exponent_past_int32}'s among them, since a {@code BigDecimal} of
     * scale {@link Integer#MIN_VALUE} holds an exponent of 2,147,483,648. A case whose options give {@code size} marks
     * that capability, and every case of {@code uint64} marks {@code uint64}, of ltr8-io/ltr8-number#84.
     */
    private static List<String> marks(String format, Function<String, Object> option, String exponent) {
        List<String> marks = new ArrayList<>(SWITCH_CAPABILITIES.stream().filter(o -> option.apply(o) != null).toList());
        if (!format.endsWith("-text") && DIGIT_BOUNDS.stream().anyMatch(o -> option.apply(o) != null)) {
            marks.add("digit_bounds");
        }
        if (option.apply("size") != null) {
            marks.add("size");
        }
        if (format.equals("uint64")) {
            marks.add("uint64");
        }
        if (NO_SPECIAL_VALUE.contains(format) && option.apply("allow_special_values") != null) {
            marks.add("special_values_switch");
        }
        if (format.equals("decimal-text")) {
            marks.add("decimal_writer");
            if (PAST_INT32.equals(exponent)) {
                marks.add("exponent_past_int32");
            }
        }
        return List.copyOf(marks);
    }

    /** What the suite at {@code SUITE_PIN} comes to: the cases asked, and those skipped. It changes with the pin. */
    private static final Counts COUNTS = new Counts(29_246, Map.of("octets", 779));

    /**
     * The cases of {@code int64}, {@code uint64} and {@code integer} asked of an {@link IntegerFormat} too, whose
     * options its builder takes ({@link #formatReads}); of them, those that refuse their options, asked of the builder;
     * and those it parts on by its own rule, which the README states: it takes a bound as an integer, of 1,024 digits
     * at most and of no exponent, where a parser takes {@code 1e8192} as a coefficient and an exponent, and refuses
     * {@code 0e8193}.
     */
    private static final int FORMAT_ASKED = 1_705;
    private static final int FORMAT_REFUSED = 120;
    private static final int FORMAT_PARTS = 24;
    private static int asked;
    private static int refusedOptions;
    private static int parts;

    @TestFactory
    List<DynamicTest> everyCaseOfTheHubsSuiteHolds() {
        List<DynamicTest> tests = new ArrayList<>(HubSuite.tests("ltr8-number", FORMATS, HubVectorsTest::marks, LACKS,
                COUNTS, HubVectorsTest::judge));
        tests.add(DynamicTest.dynamicTest("the float cases asked of FloatFormat", () -> {
            System.out.println("FloatFormat: " + floatAsked + " cases asked, " + floatRefused + " of them refusing their"
                    + " options; not asked " + floatNotAsked);
            assertEquals(List.of(FLOAT_ASKED, FLOAT_REFUSED, FLOAT_NOT_ASKED),
                    List.of(floatAsked, floatRefused, floatNotAsked));
        }));
        tests.add(DynamicTest.dynamicTest("the integer cases asked of IntegerFormat", () -> {
            System.out.println("IntegerFormat: " + asked + " cases asked, " + refusedOptions + " of them refusing their"
                    + " options, " + parts + " on which it parts by its own rule");
            assertEquals(List.of(FORMAT_ASKED, FORMAT_REFUSED, FORMAT_PARTS), List.of(asked, refusedOptions, parts));
        }));
        return tests;
    }

    /**
     * The hub's table of its capabilities counts as many cases of each switch as the cases give it, so that a case of
     * a switch this reader did not give its grammar would be seen.
     */
    @Test
    void theSwitchesCapabilitiesAreTheHubsAndAreAsked() throws IOException {
        Map<String, Integer> table = new HashMap<>();
        Files.readString(Path.of(".suite", "cases", "README.md")).lines()
                .dropWhile(line -> !line.equals("## The capabilities")).skip(1)
                .takeWhile(line -> !line.startsWith("## "))
                .filter(line -> line.startsWith("| `")).map(line -> line.split("\\|"))
                .forEach(cells -> table.put(cells[1].strip().replace("`", ""),
                        Integer.parseInt(cells[2].strip().replace(",", ""))));
        Map<String, Integer> set = new HashMap<>();
        try (var files = Files.list(Path.of(".suite", "cases"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".json")).toList()) {
                for (String line : Files.readAllLines(file)) {
                    for (String option : SWITCH_CAPABILITIES) {
                        if (line.contains("\"" + option + "\": true") || line.contains("\"" + option + "\": false")) {
                            set.merge(option, 1, Integer::sum);
                        }
                    }
                }
            }
        }
        for (String option : SWITCH_CAPABILITIES) {
            assertEquals(table.get(option), set.get(option), option);
        }
    }

    /**
     * The hub's table counts as many cases of {@code digit_bounds} and {@code decimal_writer} as this reader marks, so
     * that a case of either it did not mark, and would ask of nothing, would be seen.
     */
    @Test
    void theBoundsCapabilitiesAreTheHubsAndAreAsked() throws IOException {
        Map<String, Integer> table = new HashMap<>();
        Files.readString(Path.of(".suite", "cases", "README.md")).lines()
                .dropWhile(line -> !line.equals("## The capabilities")).skip(1)
                .takeWhile(line -> !line.startsWith("## "))
                .filter(line -> line.startsWith("| `")).map(line -> line.split("\\|"))
                .forEach(cells -> table.put(cells[1].strip().replace("`", ""),
                        Integer.parseInt(cells[2].strip().replace(",", ""))));
        Map<String, Integer> marked = new HashMap<>();
        try (var files = Files.list(Path.of(".suite", "cases"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".json")).toList()) {
                // One case a line, its format first after its id.
                for (String line : Files.readAllLines(file)) {
                    int at = line.indexOf("\"format\": \"");
                    if (at >= 0) {
                        String format = line.substring(at + 11, line.indexOf('"', at + 11));
                        int e = line.indexOf("\"exponent\": \"");
                        String exponent = e < 0 ? null : line.substring(e + 13, line.indexOf('"', e + 13));
                        for (String mark : marks(format, o -> line.contains("\"" + o + "\": ") ? o : null, exponent)) {
                            marked.merge(mark, 1, Integer::sum);
                        }
                    }
                }
            }
        }
        for (String capability : BOUND_CAPABILITIES) {
            assertEquals(table.get(capability), marked.get(capability), capability);
        }
    }

    /** The limits this port maps are the hub's list, so a limit the hub adds or moves is seen here. */
    @Test
    void theLimitsAreTheHubsList() throws IOException {
        List<List<String>> rows = Files.readString(Path.of(".suite", "cases", "README.md")).lines()
                .dropWhile(line -> !line.equals("## The limits"))
                .dropWhile(line -> !line.startsWith("| Refusal | Reads |")).skip(2)
                .takeWhile(line -> line.startsWith("|"))
                .map(line -> List.of(line.split("\\|")).subList(1, 5)).map(cells -> List.of(cells.get(0).strip(),
                        cells.get(1).strip(), cells.get(3).strip()))
                .toList();
        assertEquals(THE_LIMITS, rows);
        assertEquals(PORT_LIMITS.keySet(), Set.copyOf(rows.stream().map(row -> row.get(0).replace("`", "")).toList()));
    }

    /**
     * The figure a limit's refusal carries for a case's text: the end of its range the value is past, of
     * {@code uint64}'s the upper as its bits, -1.
     */
    private static long limitBound(Limit limit, Case c) {
        String text = c.input();
        boolean unsigned = c.format().equals("uint64");
        return switch (limit) {
            case RANGE -> text.startsWith("-") ? (unsigned ? 0 : Long.MIN_VALUE) : (unsigned ? -1 : Long.MAX_VALUE);
            case EXPONENT -> text.toLowerCase(Locale.ROOT).contains("e-") ? -6_176 : 6_144;
            case WIDTH -> 32;
        };
    }

    /** The figure a constraint's refusal carries for a case: its length's, or -1. */
    private static long constraintBound(Case c, Constraint constraint) {
        return switch (constraint) {
            case MIN_LENGTH -> HubSuite.integer(c.option("min_length"));
            case MAX_LENGTH -> c.option("max_length") == null ? 128 : HubSuite.integer(c.option("max_length"));
            case MAX_INTEGER_DIGITS -> HubSuite.integer(c.option("max_integer_digits"));
            case SIZE -> size(c).bits();
            case REFUSE_OVERFLOW, MIN, EXCLUSIVE_MIN, MAX, EXCLUSIVE_MAX, MULTIPLE_OF, REFUSE_SUBNORMAL,
                    REFUSE_NEGATIVE_ZERO -> -1;
        };
    }

    private static List<String> judge(Case c) {
        List<String> differences = new ArrayList<>();
        if (c.format().equals("binary64-text")) {
            double value = Double.longBitsToDouble(Long.parseUnsignedLong((String) c.value(), 16));
            String written = NumberForms.floatToken(value);
            if (!written.equals(c.written())) {
                differences.add(HubSuite.differs("floatToken", c.written(), written));
            }
            return differences;
        }
        if (c.format().equals("decimal-text")) {
            return write(c);
        }
        NumberGrammar.Builder builder = NumberGrammar.builder()
                .allowPlusSign(on(c, "allow_plus_sign"))
                .allowLeadingPoint(on(c, "allow_leading_point"))
                .allowSeparators(on(c, "allow_separators"))
                .allowRadixPrefixes(on(c, "allow_radix_prefixes"))
                .allowSpecialValues(on(c, "allow_special_values"))
                .allowLeadingZeros(on(c, "allow_leading_zeros"))
                .refuseExponent(on(c, "refuse_exponent"));
        length(c, "min_length", builder::minLength);
        length(c, "max_length", builder::maxLength);
        length(c, "max_integer_digits", builder::maxIntegerDigits);
        length(c, "max_decimal_integer_digits", builder::maxDecimalIntegerDigits);
        length(c, "max_fraction_digits", builder::maxFractionDigits);
        boolean refusesOptions = c.refused() != null && c.refused().options();
        NumberGrammar grammar;
        try {
            grammar = builder.build();
        } catch (IllegalArgumentException e) {
            if (!refusesOptions) {
                return List.of("building the grammar was refused: " + e.getMessage());
            }
            if (FLOAT_WIDTHS.containsKey(c.format())) {
                floatFormatReads(c, null, "", "", 0, 0, differences);
            }
            return differences;
        }
        if (refusesOptions && !TYPED_FORMATS.contains(c.format())) {
            return List.of("the grammar was built, and the case refuses its options");
        }
        // A case refusing a parser's options holds no text; it is judged before any read.
        String text = c.input() == null ? "" : c.input();
        String buffer = BEFORE + text + AFTER;
        int from = BEFORE.length();
        int to = from + text.length();
        switch (c.format()) {
            case "number" -> grammarReads(c, differences, HubVectorsTest::form, List.of(
                    new Read("parse(String)", () -> grammar.parse(text), 0),
                    new Read("parse(CharBuffer)", () -> grammar.parse(CharBuffer.wrap(text)), 0),
                    new Read("parse(String, from, to)", () -> grammar.parse(buffer, from, to), from)),
                    List.of(grammar.tryParse(text), grammar.tryParse(buffer, from, to)),
                    List.of(grammar.isValid(text), grammar.isValid(buffer, from, to)));
            case "rational" -> grammarReads(c, differences, HubVectorsTest::rational, List.of(
                    new Read("parseRational(String)", () -> grammar.parseRational(text), 0),
                    new Read("parseRational(CharBuffer)", () -> grammar.parseRational(CharBuffer.wrap(text)), 0),
                    new Read("parseRational(String, from, to)", () -> grammar.parseRational(buffer, from, to),
                            from)),
                    List.of(grammar.tryParseRational(text), grammar.tryParseRational(buffer, from, to)),
                    List.of(grammar.isRational(text), grammar.isRational(buffer, from, to)));
            case "complex" -> grammarReads(c, differences, HubVectorsTest::complex, List.of(
                    new Read("parseComplex(String)", () -> grammar.parseComplex(text), 0),
                    new Read("parseComplex(CharBuffer)", () -> grammar.parseComplex(CharBuffer.wrap(text)), 0),
                    new Read("parseComplex(String, from, to)", () -> grammar.parseComplex(buffer, from, to), from)),
                    List.of(grammar.tryParseComplex(text), grammar.tryParseComplex(buffer, from, to)),
                    List.of(grammar.isComplex(text), grammar.isComplex(buffer, from, to)));
            case "scan" -> {
                NumberGrammar special = builder.allowSpecialValues(true).build();
                scan(c, "scan(String)", grammar.scan(text, 0, text.length()), 0, special, differences);
                scan(c, "scan(CharBuffer, from, to)", grammar.scan(CharBuffer.wrap(buffer), from, to), from, special,
                        differences);
            }
            default -> {
                typedReads(c, grammar, text, buffer, from, to, differences);
                if (FLOAT_WIDTHS.containsKey(c.format())) {
                    floatFormatReads(c, builder.allowSpecialValues(true).build(), text, buffer, from, to, differences);
                }
                if (c.format().startsWith("hex-float") && !refusesOptions) {
                    for (boolean answered : List.of(grammar.isHexFloat(text),
                            grammar.isHexFloat(CharBuffer.wrap(text)), grammar.isHexFloat(buffer, from, to))) {
                        same("isHexFloat", answered, hasItsForm(c), differences);
                    }
                }
            }
        }
        return differences;
    }

    /**
     * A case of {@code decimal-text}: the writer of its options, its value written, or refused for
     * {@code max_integer_digits} with the figure of that option; and a text written is read back by
     * {@link NumberGrammar#JSON}'s rules to the value rounded.
     */
    private static List<String> write(Case c) {
        DecimalWriter.Builder builder = DecimalWriter.builder();
        if (c.option("max_fraction_digits") != null) {
            builder.maxFractionDigits(HubSuite.integer(c.option("max_fraction_digits")));
        }
        if (c.option("min_fraction_digits") != null) {
            builder.minFractionDigits(HubSuite.integer(c.option("min_fraction_digits")));
        }
        if (c.option("max_integer_digits") != null) {
            builder.maxIntegerDigits(HubSuite.integer(c.option("max_integer_digits")));
        }
        if (c.option("rounding") != null) {
            builder.rounding(DecimalRounding.valueOf(((String) c.option("rounding")).toUpperCase(Locale.ROOT)));
        }
        boolean refusesOptions = c.refused() != null && c.refused().options();
        DecimalWriter writer;
        try {
            writer = builder.build();
        } catch (IllegalArgumentException e) {
            return refusesOptions ? List.of() : List.of("building the writer was refused: " + e.getMessage());
        }
        if (refusesOptions) {
            return List.of("the writer was built, and the case refuses its options");
        }
        Map<?, ?> value = (Map<?, ?>) c.value();
        BigDecimal decimal = new BigDecimal(new BigInteger((String) value.get("unscaled")),
                // An exponent of -2,147,483,647 to 2,147,483,648, the hub's, is a scale an int holds.
                Math.toIntExact(-Long.parseLong((String) value.get("exponent"))));
        String written;
        try {
            written = writer.write(decimal);
        } catch (NumberConstraintException e) {
            List<String> differences = new ArrayList<>();
            refusal(c, "write", e.constraint(), -1, e.bound(), differences);
            return differences;
        }
        if (c.written() == null) {
            return List.of("write wrote " + HubSuite.show(written) + ", expected " + answer(c));
        }
        if (!written.equals(c.written())) {
            return List.of(HubSuite.differs("write", c.written(), written));
        }
        // The text reads back, a number of RFC 8259 with no switch, to the number written once rounded. The JDK's
        // setScale divides by ten to the places dropped, so a value of a vast scale is not read back here.
        if (Math.abs((long) decimal.scale()) > 100_000) {
            return List.of();
        }
        Integer places = c.option("max_fraction_digits") == null ? null : HubSuite.integer(c.option("max_fraction_digits"));
        BigDecimal rounded = places == null || decimal.scale() <= places ? decimal : decimal.setScale(places,
                "half_away_from_zero".equals(c.option("rounding")) ? RoundingMode.HALF_UP : RoundingMode.HALF_EVEN);
        NumberGrammar reader = NumberGrammar.builder().maxLength(NumberGrammar.GREATEST_MAX_LENGTH).build();
        if (written.length() <= NumberGrammar.GREATEST_MAX_LENGTH) {
            NumberForm form = reader.parse(written);
            BigDecimal read = form instanceof NumberForm.FloatForm f ? NumberForms.toBigDecimal(f)
                    : new BigDecimal(NumberForms.toBigInteger(form));
            if (read.compareTo(rounded) != 0) {
                return List.of("write wrote " + HubSuite.show(written) + ", which reads back to another number");
            }
        }
        return List.of();
    }

    private static boolean on(Case c, String option) {
        return Boolean.TRUE.equals(c.option(option));
    }

    /** Whether the case's text has its format's form and a length admitted, a refusal of its value being none of either. */
    private static boolean hasItsForm(Case c) {
        return c.accepted() != null || "RANGE".equals(c.refused().reason())
                || c.refused().constraint() != null && (BOUNDS.contains(c.refused().constraint())
                        || "refuse_overflow".equals(c.refused().constraint()));
    }

    /** One raising entry point, whose index counts from {@code offset}. */
    private record Read(String name, Supplier<Object> call, int offset) {
    }

    /** What a {@link NumberRefusal} answered, thrown so that one read stands for every type. */
    private static final class Answered extends RuntimeException {
        final Enum<?> refusal;
        final int index;
        final long bound;
        /** A size's signedness, and false for any other refusal. */
        final boolean signed;

        Answered(Enum<?> refusal, int index, long bound) {
            this(refusal, index, bound, false);
        }

        Answered(Enum<?> refusal, int index, long bound, boolean signed) {
            super(null, null, false, false);
            this.refusal = refusal;
            this.index = index;
            this.bound = bound;
            this.signed = signed;
        }
    }

    private static <T> NumberRefusal<T> recorder() {
        return new NumberRefusal<>() {
            @Override
            public T syntax(CharSequence text, int begin, int end, Reason reason, int index) {
                throw new Answered(reason, index, -1);
            }

            @Override
            public T constraint(CharSequence text, int begin, int end, Constraint constraint, int bound) {
                throw new Answered(constraint, -1, bound);
            }

            @Override
            public T size(CharSequence text, int begin, int end, IntegerSize size) {
                throw new Answered(Constraint.SIZE, -1, size.bits(), size.signed());
            }

            @Override
            public T limit(CharSequence text, int begin, int end, Limit limit, long bound, int index) {
                throw new Answered(limit, index, bound);
            }
        };
    }

    private static void grammarReads(Case c, List<String> differences, Function<Object, Object> view,
                                     List<Read> reads, List<Optional<?>> quiet, List<Boolean> valid) {
        for (Read read : reads) {
            judge(c, read, view, differences);
        }
        boolean accepts = c.accepted() != null;
        for (Optional<?> answer : quiet) {
            if (answer.isPresent() != accepts) {
                differences.add("a quiet read " + (accepts ? "refused" : "accepted") + ", expected " + answer(c));
            } else if (accepts && !Objects.equals(view.apply(answer.get()), c.accepted())) {
                differences.add(HubSuite.differs("a quiet read", c.accepted(), view.apply(answer.get())));
            }
        }
        for (boolean answered : valid) {
            same("a validity check", answered, accepts, differences);
        }
    }

    private static void typedReads(Case c, NumberGrammar grammar, String text, String buffer, int from, int to,
                                   List<String> differences) {
        NumberParser.Builder builder = NumberParser.builder(grammar)
                .allowIntegralDecimals(on(c, "allow_integral_decimals"))
                .refuseOverflow(on(c, "refuse_overflow")).floatWidth(FLOAT_WIDTHS.get(c.format()));
        bound(c, "min", builder::min);
        bound(c, "exclusive_min", builder::exclusiveMin);
        bound(c, "max", builder::max);
        bound(c, "exclusive_max", builder::exclusiveMax);
        bound(c, "multiple_of", builder::multipleOf);
        if (c.option("size") != null) {
            builder.size(size(c));
        }
        NumberParser parser;
        try {
            parser = builder.build();
        } catch (IllegalArgumentException e) {
            if (c.refused() == null || !c.refused().options()) {
                differences.add("building the parser was refused: " + e.getMessage());
            } else if (INTEGER_FORMATS.contains(c.format())) {
                formatReads(c, text, buffer, from, to, v -> v, differences);
            }
            return;
        }
        if (c.refused() != null && c.refused().options()) {
            differences.add("the parser was built, and the case refuses its options");
            return;
        }
        NumberParser refusing = builder.longRefusal(recorder()).doubleRefusal(recorder()).floatRefusal(recorder())
                .bigIntegerRefusal(recorder()).bigDecimalRefusal(recorder()).build();
        List<Read> reads = switch (c.format()) {
            case "int64" -> List.of(
                    new Read("parseLong(String)", () -> parser.parseLong(text), 0),
                    new Read("parseLong(CharBuffer)", () -> parser.parseLong(CharBuffer.wrap(text)), 0),
                    new Read("parseLong(String, from, to)",
                            () -> parser.parseLong(buffer, from, to), from),
                    new Read("parseLong(String), bound refusal", () -> refusing.parseLong(text), 0),
                    new Read("parseLong(String, from, to), bound refusal",
                            () -> refusing.parseLong(buffer, from, to), from));
            case "uint64" -> List.of(
                    new Read("parseUnsignedLong(String)", () -> parser.parseUnsignedLong(text), 0),
                    new Read("parseUnsignedLong(CharBuffer)", () -> parser.parseUnsignedLong(CharBuffer.wrap(text)),
                            0),
                    new Read("parseUnsignedLong(String, from, to)",
                            () -> parser.parseUnsignedLong(buffer, from, to), from),
                    new Read("parseUnsignedLong(String), bound refusal", () -> refusing.parseUnsignedLong(text), 0),
                    new Read("parseUnsignedLong(String, from, to), bound refusal",
                            () -> refusing.parseUnsignedLong(buffer, from, to), from));
            case "binary64" -> List.of(
                    new Read("parseDouble(String)", () -> parser.parseDouble(text), 0),
                    new Read("parseDouble(CharBuffer)", () -> parser.parseDouble(CharBuffer.wrap(text)), 0),
                    new Read("parseDouble(String, from, to)",
                            () -> parser.parseDouble(buffer, from, to), from),
                    new Read("parseDouble(String), bound refusal", () -> refusing.parseDouble(text), 0),
                    new Read("parseDouble(String, from, to), bound refusal",
                            () -> refusing.parseDouble(buffer, from, to), from));
            case "binary32" -> List.of(
                    new Read("parseBinary32(String)", () -> parser.parseBinary32(text), 0),
                    new Read("parseBinary32(CharBuffer)", () -> parser.parseBinary32(CharBuffer.wrap(text)), 0),
                    new Read("parseBinary32(String, from, to)",
                            () -> parser.parseBinary32(buffer, from, to), from),
                    new Read("parseBinary32(String), bound refusal", () -> refusing.parseBinary32(text), 0),
                    new Read("parseBinary32(String, from, to), bound refusal",
                            () -> refusing.parseBinary32(buffer, from, to), from));
            case "hex-float" -> List.of(
                    new Read("parseHexFloat(String)", () -> parser.parseHexFloat(text), 0),
                    new Read("parseHexFloat(CharBuffer)", () -> parser.parseHexFloat(CharBuffer.wrap(text)), 0),
                    new Read("parseHexFloat(String, from, to)",
                            () -> parser.parseHexFloat(buffer, from, to), from),
                    new Read("parseHexFloat(String), bound refusal", () -> refusing.parseHexFloat(text), 0),
                    new Read("parseHexFloat(String, from, to), bound refusal",
                            () -> refusing.parseHexFloat(buffer, from, to), from));
            case "hex-float32" -> List.of(
                    new Read("parseHexFloat32(String)", () -> parser.parseHexFloat32(text), 0),
                    new Read("parseHexFloat32(CharBuffer)", () -> parser.parseHexFloat32(CharBuffer.wrap(text)), 0),
                    new Read("parseHexFloat32(String, from, to)",
                            () -> parser.parseHexFloat32(buffer, from, to), from),
                    new Read("parseHexFloat32(String), bound refusal", () -> refusing.parseHexFloat32(text), 0),
                    new Read("parseHexFloat32(String, from, to), bound refusal",
                            () -> refusing.parseHexFloat32(buffer, from, to), from));
            case "integer" -> List.of(
                    new Read("parseBigInteger(String)", () -> parser.parseBigInteger(text), 0),
                    new Read("parseBigInteger(CharBuffer)", () -> parser.parseBigInteger(CharBuffer.wrap(text)), 0),
                    new Read("parseBigInteger(String, from, to)",
                            () -> parser.parseBigInteger(buffer, from, to), from),
                    new Read("parseBigInteger(String), bound refusal", () -> refusing.parseBigInteger(text), 0),
                    new Read("parseBigInteger(String, from, to), bound refusal",
                            () -> refusing.parseBigInteger(buffer, from, to), from));
            default -> List.of(
                    new Read("parseBigDecimal(String)", () -> parser.parseBigDecimal(text), 0),
                    new Read("parseBigDecimal(CharBuffer)", () -> parser.parseBigDecimal(CharBuffer.wrap(text)), 0),
                    new Read("parseBigDecimal(String, from, to)",
                            () -> parser.parseBigDecimal(buffer, from, to), from),
                    new Read("parseBigDecimal(String), bound refusal", () -> refusing.parseBigDecimal(text), 0),
                    new Read("parseBigDecimal(String, from, to), bound refusal",
                            () -> refusing.parseBigDecimal(buffer, from, to), from));
        };
        Function<Object, Object> view = c.format().equals("uint64") ? v -> Long.toUnsignedString((Long) v)
                : HubVectorsTest::typedValue;
        for (Read read : reads) {
            judge(c, read, view, differences);
        }
        if (INTEGER_FORMATS.contains(c.format())) {
            formatReads(c, text, buffer, from, to, view, differences);
        }
    }

    /** The width of each read of a float, whose bounds a parser judges as rounded to it. */
    private static final Map<String, FloatFormat.Width> FLOAT_WIDTHS = Map.of("binary64", FloatFormat.Width.BINARY64,
            "hex-float", FloatFormat.Width.BINARY64, "binary32", FloatFormat.Width.BINARY32, "hex-float32",
            FloatFormat.Width.BINARY32);

    /** The options a {@link FloatFormat} has, of a case of a read of a float, each as the suite names it. */
    private static final Set<String> FLOAT_FORMAT_OPTIONS = Set.of("allow_plus_sign", "allow_leading_point",
            "allow_separators", "allow_special_values", "allow_leading_zeros", "refuse_exponent", "refuse_overflow",
            "min_length", "max_length", "max_integer_digits", "max_decimal_integer_digits", "max_fraction_digits", "min",
            "exclusive_min", "max", "exclusive_max");

    /**
     * The float cases asked of a {@link FloatFormat}; of them, those that refuse their options, asked of its builder;
     * and those not asked of it, by why: a step, a size and a read of a radix prefix, which the format has no option for,
     * and a text of {@code hex-float} or {@code hex-float32} that the format reads as a decimal number, since it opens
     * with no {@code 0x} and is no special value whole.
     */
    private static final int FLOAT_ASKED = 3_694;
    private static final int FLOAT_REFUSED = 367;
    private static final Map<String, Integer> FLOAT_NOT_ASKED = Map.of("multiple_of", 381, "size", 178,
            "allow_radix_prefixes", 740, "a hex read's text read as a number", 530);
    private static int floatAsked;
    private static int floatRefused;
    private static final Map<String, Integer> floatNotAsked = new java.util.TreeMap<>();

    /**
     * A case of {@code binary64}, {@code binary32}, {@code hex-float} or {@code hex-float32} asked of a
     * {@link FloatFormat} of its options and width. {@code binary64} and {@code binary32} are a format that reads no hex
     * float, whose {@code allowNan} and {@code allowInfinity} are both the case's {@code allow_special_values}.
     * {@code hex-float} and {@code hex-float32} are one that reads hex floats and no special value, as the suite's
     * read holds none: its {@code allow_radix_prefixes} changes nothing, and its {@code allow_special_values} changes
     * only the reason a special value whole is refused for. So the format is asked a text that opens with {@code 0x}
     * after a sign, which it reads as a hex float, and a special value whole, which it refuses as {@code NAN} or
     * {@code INFINITY} at its start, as the suite's read without the switch does; with the switch the suite names that
     * refusal {@code SPECIAL_VALUE}, the same text refused at the same index by a read that holds no special value, and
     * the format's answer is held to it so. A case that refuses its options is asked of the builder, which must refuse to
     * build, and any other of the format's reads, whole and ranged, its try read, its check and {@code readString}.
     */
    private static void floatFormatReads(Case c, NumberGrammar special, String text, String buffer, int from, int to,
                                         List<String> differences) {
        Map<String, Object> options = c.options() == null ? Map.of() : c.options();
        boolean hex = c.format().startsWith("hex-float");
        boolean refusesOptions = c.refused() != null && c.refused().options();
        String why = options.containsKey("multiple_of") ? "multiple_of" : options.containsKey("size") ? "size"
                : !hex && on(c, "allow_radix_prefixes") ? "allow_radix_prefixes" : null;
        if (why == null && hex && !refusesOptions && !text.matches("[+-]?0x.*")
                && NumberScanner.special(text, 0, text.length(), special) != text.length()) {
            why = "a hex read's text read as a number";
        }
        if (why != null) {
            floatNotAsked.merge(why, 1, Integer::sum);
            return;
        }
        for (String option : options.keySet()) {
            if (!FLOAT_FORMAT_OPTIONS.contains(option) && !option.equals("allow_radix_prefixes")) {
                differences.add("FloatFormat has no option " + option);
                return;
            }
        }
        boolean switched = on(c, "allow_special_values");
        FloatFormat.Builder builder = FloatFormat.builder()
                .width(FLOAT_WIDTHS.get(c.format())).allowHexFloats(hex)
                .allowPlusSign(on(c, "allow_plus_sign")).allowLeadingPoint(on(c, "allow_leading_point"))
                .allowSeparators(on(c, "allow_separators")).allowLeadingZeros(on(c, "allow_leading_zeros"))
                .refuseExponent(on(c, "refuse_exponent")).refuseOverflow(on(c, "refuse_overflow"))
                .allowNan(switched && !hex).allowInfinity(switched && !hex);
        if (c.option("min_length") != null) {
            builder.minLength(HubSuite.longValue(c.option("min_length")));
        }
        if (c.option("max_length") != null) {
            builder.maxLength(HubSuite.longValue(c.option("max_length")));
        }
        if (c.option("max_integer_digits") != null) {
            builder.maxIntegerDigits(HubSuite.longValue(c.option("max_integer_digits")));
        }
        if (c.option("max_decimal_integer_digits") != null) {
            builder.maxDecimalIntegerDigits(HubSuite.longValue(c.option("max_decimal_integer_digits")));
        }
        if (c.option("max_fraction_digits") != null) {
            builder.maxFractionDigits(HubSuite.longValue(c.option("max_fraction_digits")));
        }
        for (String bound : List.of("min", "exclusive_min", "max", "exclusive_max")) {
            if (c.option(bound) != null) {
                BigDecimal value = new BigDecimal((String) c.option(bound));
                switch (bound) {
                    case "min" -> builder.min(value);
                    case "exclusive_min" -> builder.exclusiveMin(value);
                    case "max" -> builder.max(value);
                    default -> builder.exclusiveMax(value);
                }
            }
        }
        floatAsked++;
        FloatFormat format;
        try {
            format = builder.build();
        } catch (IllegalArgumentException e) {
            if (!refusesOptions) {
                differences.add("building the FloatFormat was refused: " + e.getMessage());
            }
            floatRefused++;
            return;
        }
        if (refusesOptions) {
            differences.add("the FloatFormat was built, and the case refuses its options");
            return;
        }
        boolean named = hex && switched;
        boolean single = FLOAT_WIDTHS.get(c.format()) == FloatFormat.Width.BINARY32;
        List<Read> reads = single
                ? List.of(new Read("FloatFormat.readFloat", named(named, () -> format.readFloat(text)), 0),
                        new Read("FloatFormat.readFloat ranged", named(named, () -> format.readFloat(buffer, from, to)),
                                from))
                : List.of(new Read("FloatFormat.readDouble", named(named, () -> format.readDouble(text)), 0),
                        new Read("FloatFormat.readDouble ranged",
                                named(named, () -> format.readDouble(buffer, from, to)), from));
        for (Read read : reads) {
            judge(c, read, HubVectorsTest::typedValue, differences);
        }
        java.util.OptionalDouble quiet = single ? format.tryReadFloat(buffer, from, to)
                : format.tryReadDouble(buffer, from, to);
        boolean accepts = c.accepted() != null;
        if (quiet.isPresent() != accepts) {
            differences.add("FloatFormat's try read " + (quiet.isPresent() ? "accepted" : "refused") + ", expected "
                    + answer(c));
        } else if (accepts) {
            Object value = single ? (Object) (float) quiet.getAsDouble() : (Object) quiet.getAsDouble();
            same("FloatFormat's try read", typedValue(value), c.accepted(), differences);
        }
        same("FloatFormat.isValid", format.isValid(buffer, from, to), accepts, differences);
        if (accepts) {
            same("FloatFormat.readString", format.readString(buffer, from, to), text, differences);
        }
    }

    /**
     * {@code read}, whose refusal of a special value whole, {@code NAN} or {@code INFINITY}, is the suite's
     * {@code SPECIAL_VALUE} where {@code named}: of a hex read the case gives {@code allow_special_values}.
     */
    private static Supplier<Object> named(boolean named, Supplier<Object> read) {
        return () -> {
            try {
                return read.get();
            } catch (NumberSyntaxException e) {
                if (named && (e.reason() == Reason.NAN || e.reason() == Reason.INFINITY)) {
                    throw new Answered(Reason.SPECIAL_VALUE, e.index(), -1);
                }
                throw e;
            }
        };
    }

    /** The formats of the suite an {@link IntegerFormat} reads too. */
    private static final Set<String> INTEGER_FORMATS = Set.of("int64", "uint64", "integer");

    /** The size a case's options give. */
    private static IntegerSize size(Case c) {
        Map<?, ?> size = (Map<?, ?>) c.option("size");
        return new IntegerSize(HubSuite.longValue(size.get("bits")), (Boolean) size.get("signed"));
    }

    /** The options an {@link IntegerFormat} has, of a case of an integer read. */
    private static final Set<String> FORMAT_OPTIONS = Set.of("allow_plus_sign", "allow_separators",
            "allow_radix_prefixes", "allow_leading_zeros", "allow_integral_decimals", "min_length", "max_length",
            "max_integer_digits", "min", "exclusive_min", "max", "exclusive_max", "multiple_of", "size");

    /**
     * A case of {@code int64}, {@code uint64} or {@code integer} asked of an {@link IntegerFormat} of its options, where
     * the format's builder takes every one of them: each bound an integer. A case that refuses its options is asked of
     * the builder, which must refuse to build. Any other is asked of the format's read of the case's type, whole and
     * ranged, and its try read, which answer as the parser does; of {@code isValid} and {@code readString}, of an
     * {@code integer}'s case, which judge a text as {@code readBigInteger} does; of the narrower reads by the value's
     * range ({@link #narrower}); and of the write and its check of a value accepted, whose text reads back to it
     * ({@link #writes}). A case the format answers otherwise than the parser by its own rule, which the README states,
     * is counted apart: a bound past 1,024 digits, which the format takes as a {@code BigInteger} and refuses, where the
     * parser takes {@code 1e8192} as a coefficient and an exponent; and a zero bound of an exponent past 8,192, which
     * the parser refuses and a {@code BigInteger} cannot be given.
     */
    private static void formatReads(Case c, String text, String buffer, int from, int to, Function<Object, Object> view,
                                    List<String> differences) {
        Map<String, Object> options = c.options() == null ? Map.of() : c.options();
        if (!FORMAT_OPTIONS.containsAll(options.keySet())) {
            return;
        }
        boolean refusesOptions = c.refused() != null && c.refused().options();
        IntegerFormat.Builder builder = IntegerFormat.builder().allowPlusSign(on(c, "allow_plus_sign"))
                .allowSeparators(on(c, "allow_separators")).allowRadixPrefixes(on(c, "allow_radix_prefixes"))
                .allowLeadingZeros(on(c, "allow_leading_zeros")).allowIntegralDecimals(on(c, "allow_integral_decimals"));
        if (c.option("min_length") != null) {
            builder.minLength(HubSuite.longValue(c.option("min_length")));
        }
        if (c.option("max_length") != null) {
            builder.maxLength(HubSuite.longValue(c.option("max_length")));
        }
        if (c.option("max_integer_digits") != null) {
            builder.maxIntegerDigits(HubSuite.longValue(c.option("max_integer_digits")));
        }
        for (String bound : BOUNDS) {
            if (c.option(bound) != null) {
                BigDecimal value = new BigDecimal((String) c.option(bound));
                BigInteger integer;
                try {
                    integer = value.toBigIntegerExact();
                } catch (ArithmeticException e) {
                    return;
                }
                // Past 1,024 digits the format refuses the bound, which a parser of a case that admits it takes; and
                // a zero of an exponent past 8,192, which a parser refuses, is a BigInteger of no exponent.
                if (!refusesOptions && integer.signum() != 0
                        && (long) value.precision() - value.scale() > NumberConstraints.MOST_DIGITS
                        || refusesOptions && integer.signum() == 0 && Math.abs(value.scale()) > 8_192) {
                    parts++;
                    return;
                }
                switch (bound) {
                    case "min" -> builder.min(integer);
                    case "exclusive_min" -> builder.exclusiveMin(integer);
                    case "max" -> builder.max(integer);
                    case "exclusive_max" -> builder.exclusiveMax(integer);
                    default -> builder.multipleOf(integer);
                }
            }
        }
        if (c.option("size") != null) {
            builder.size(size(c));
        }
        IntegerFormat format;
        try {
            format = builder.build();
        } catch (IllegalArgumentException e) {
            if (!refusesOptions) {
                differences.add("building the IntegerFormat was refused: " + e.getMessage());
            }
            asked++;
            refusedOptions++;
            return;
        }
        if (refusesOptions) {
            differences.add("the IntegerFormat was built, and the case refuses its options");
            return;
        }
        asked++;
        IntegerFormat f = format;
        List<Read> reads = switch (c.format()) {
            case "int64" -> List.of(new Read("IntegerFormat.readLong", () -> f.readLong(text), 0),
                    new Read("IntegerFormat.readLong ranged", () -> f.readLong(buffer, from, to), from));
            case "uint64" -> List.of(new Read("IntegerFormat.readUnsignedLong", () -> f.readUnsignedLong(text), 0),
                    new Read("IntegerFormat.readUnsignedLong ranged", () -> f.readUnsignedLong(buffer, from, to),
                            from));
            default -> List.of(new Read("IntegerFormat.readBigInteger", () -> f.readBigInteger(text), 0),
                    new Read("IntegerFormat.readBigInteger ranged", () -> f.readBigInteger(buffer, from, to), from));
        };
        for (Read read : reads) {
            judge(c, read, view, differences);
        }
        Optional<?> quiet = switch (c.format()) {
            case "int64" -> box(f.tryReadLong(buffer, from, to));
            case "uint64" -> box(f.tryReadUnsignedLong(buffer, from, to));
            default -> f.tryReadBigInteger(buffer, from, to);
        };
        if (quiet.isPresent() != (c.accepted() != null)) {
            differences.add("IntegerFormat's try read " + (quiet.isPresent() ? "accepted" : "refused") + ", expected "
                    + answer(c));
        } else if (quiet.isPresent() && !Objects.equals(view.apply(quiet.get()), c.accepted())) {
            differences.add(HubSuite.differs("IntegerFormat's try read", c.accepted(), view.apply(quiet.get())));
        }
        if (c.format().equals("integer")) {
            same("IntegerFormat.isValid", f.isValid(buffer, from, to), c.accepted() != null, differences);
            if (c.accepted() != null) {
                same("IntegerFormat.readString", f.readString(buffer, from, to), text, differences);
            } else {
                judge(c, new Read("IntegerFormat.readString ranged", () -> f.readString(buffer, from, to), from), view,
                        differences);
            }
        }
        narrower(c, f, buffer, from, to, differences);
        writes(c, f, differences);
    }

    /** The bounds, whose refusal of a value names no figure the narrower reads can be held to. */
    private static final Set<String> VALUE_BOUNDS = Set.of("min", "exclusive_min", "max", "exclusive_max",
            "multiple_of");

    /**
     * The reads of an {@code int64}'s case narrower than a {@code long}, {@code readInt}, {@code readShort} and
     * {@code readByte}, and of a {@code uint64}'s, {@code readUnsignedInt}, each of the range: a value accepted within
     * the type's range is answered, and one past it is the limit {@code RANGE} of the end it is past, at the number's
     * start; a value past a {@code long} or an unsigned {@code long} is past the narrower type on the same side; and any
     * other refusal is the case's, but a bound's, which judges a value the case does not state and is held by
     * {@code HostTypeEdgeTest} instead.
     */
    private static void narrower(Case c, IntegerFormat f, String buffer, int from, int to, List<String> differences) {
        if (c.format().equals("integer") || c.refused() != null && c.refused().constraint() != null
                && VALUE_BOUNDS.contains(c.refused().constraint())) {
            return;
        }
        record Type(String name, Supplier<Object> read, long least, long greatest, Function<Object, BigInteger> value) {
        }
        List<Type> types = c.format().equals("int64") ? List.of(
                new Type("readInt", () -> f.readInt(buffer, from, to), Integer.MIN_VALUE, Integer.MAX_VALUE,
                        v -> BigInteger.valueOf(((Number) v).longValue())),
                new Type("readShort", () -> f.readShort(buffer, from, to), Short.MIN_VALUE, Short.MAX_VALUE,
                        v -> BigInteger.valueOf(((Number) v).longValue())),
                new Type("readByte", () -> f.readByte(buffer, from, to), Byte.MIN_VALUE, Byte.MAX_VALUE,
                        v -> BigInteger.valueOf(((Number) v).longValue())))
                : List.of(new Type("readUnsignedInt", () -> f.readUnsignedInt(buffer, from, to), 0, 0xffff_ffffL,
                        v -> BigInteger.valueOf(Integer.toUnsignedLong((Integer) v))));
        for (Type type : types) {
            String name = "IntegerFormat." + type.name() + " ranged";
            Long past = null;
            if (c.accepted() != null) {
                BigInteger value = new BigInteger((String) c.accepted());
                if (value.compareTo(BigInteger.valueOf(type.least())) < 0) {
                    past = type.least();
                } else if (value.compareTo(BigInteger.valueOf(type.greatest())) > 0) {
                    past = type.greatest();
                }
            } else if (c.refused().constraint() != null && PORT_LIMITS.get(c.refused().constraint()) == Limit.RANGE
                    || c.refused().reason() != null && PORT_LIMITS.get(c.refused().reason()) == Limit.RANGE) {
                long figure = limitBound(Limit.RANGE, c);
                boolean below = c.format().equals("int64") ? figure < 0 : figure == 0;
                past = below ? type.least() : type.greatest();
            } else {
                judge(c, new Read(name, type.read(), from), v -> v, differences);
                continue;
            }
            String expected = past == null ? "value " + c.accepted() : "RANGE " + past + " at 0";
            String actual;
            try {
                actual = "value " + type.value().apply(type.read().get());
            } catch (NumberLimitException e) {
                actual = e.limit() + " " + e.bound() + " at " + (e.index() - from);
            } catch (NumberParserException e) {
                actual = e.toString();
            }
            same(name, actual, expected, differences);
        }
    }

    /**
     * The write of a value a case accepts, of the case's type, and its check: where the write writes, the check is
     * true and the text reads back to the value; where it refuses, the check is false and the refusal is a bound on the
     * text's length or on its run of digits, the README's exceptions to the write rule, which {@code WriteRuleHoldsTest}
     * holds to exactly their cases.
     */
    private static void writes(Case c, IntegerFormat f, List<String> differences) {
        if (c.accepted() == null) {
            return;
        }
        BigInteger value = new BigInteger((String) c.accepted());
        StringBuilder sink = new StringBuilder();
        boolean writable;
        Supplier<BigInteger> back;
        try {
            switch (c.format()) {
                case "int64" -> f.write(sink, value.longValueExact());
                case "uint64" -> f.writeUnsigned(sink, value.longValue());
                default -> f.write(sink, value);
            }
        } catch (NumberConstraintException e) {
            if (e.constraint() != Constraint.MIN_LENGTH && e.constraint() != Constraint.MAX_LENGTH) {
                differences.add("IntegerFormat's write refused " + e.constraint());
            }
            sink = null;
        } catch (NumberSyntaxException e) {
            if (e.reason() != Reason.CHARACTER) {
                differences.add("IntegerFormat's write refused " + e.reason());
            }
            sink = null;
        }
        writable = switch (c.format()) {
            case "int64" -> f.isWritable(value.longValueExact());
            case "uint64" -> f.isWritableUnsigned(value.longValue());
            default -> f.isWritable(value);
        };
        same("IntegerFormat's check of a write", writable, sink != null, differences);
        if (sink != null) {
            String written = sink.toString();
            back = switch (c.format()) {
                case "int64" -> () -> BigInteger.valueOf(f.readLong(written));
                case "uint64" -> () -> NumberParser.unsigned(f.readUnsignedLong(written));
                default -> () -> f.readBigInteger(written);
            };
            same("IntegerFormat's write read back", back.get(), value, differences);
        }
    }

    private static Optional<Long> box(java.util.OptionalLong value) {
        return value.isPresent() ? Optional.of(value.getAsLong()) : Optional.empty();
    }

    private static void length(Case c, String option, IntFunction<NumberGrammar.Builder> set) {
        if (c.option(option) != null) {
            set.apply(HubSuite.integer(c.option(option)));
        }
    }

    private static void bound(Case c, String option, Function<BigDecimal, NumberParser.Builder> set) {
        if (c.option(option) != null) {
            set.apply(new BigDecimal((String) c.option(option)));
        }
    }

    private static void judge(Case c, Read read, Function<Object, Object> view, List<String> differences) {
        String name = read.name();
        Object value;
        try {
            value = read.call().get();
        } catch (NumberParserException e) {
            switch (e) {
                case NumberSyntaxException s -> refusal(c, name, s.reason(), s.index() - read.offset(), differences);
                case NumberConstraintException k -> {
                    refusal(c, name, k.constraint(), -1, k.bound(), differences);
                    signedness(c, name, k.constraint(), k.signed(), differences);
                }
                case NumberLimitException l ->
                        refusal(c, name, l.limit(), l.index() < 0 ? -1 : l.index() - read.offset(), l.bound(),
                                differences);
            }
            return;
        } catch (Answered a) {
            refusal(c, name, a.refusal, a.index < 0 ? -1 : a.index - read.offset(), a.bound, differences);
            if (a.refusal instanceof Constraint k) {
                signedness(c, name, k, a.signed, differences);
            }
            return;
        } catch (RuntimeException e) {
            differences.add(name + " raised " + e + ", expected " + answer(c));
            return;
        }
        Object answered = view.apply(value);
        if (c.accepted() == null) {
            differences.add(name + " accepted " + HubSuite.describe(answered) + ", expected " + answer(c));
        } else if (!Objects.equals(answered, c.accepted())) {
            differences.add(HubSuite.differs(name + " read", c.accepted(), answered));
        }
    }

    /** A refusal for a size carries its signedness, the case's; any other constraint's is false. */
    private static void signedness(Case c, String name, Constraint constraint, boolean signed,
                                   List<String> differences) {
        boolean expected = constraint == Constraint.SIZE && size(c).signed();
        if (signed != expected) {
            differences.add(name + " refused " + constraint + " of signed " + signed + ", expected " + expected);
        }
    }

    private static void refusal(Case c, String name, Reason reason, int index, List<String> differences) {
        refusal(c, name, reason, index, -1, differences);
    }

    /**
     * {@code refused}, a {@link Reason}, {@link Constraint} or {@link Limit}, with its index or -1 and its figure or -1,
     * against the case: a refusal the hub lists as a limit is this port's limit, with the figure of its end, and a
     * length's carries its option's figure.
     */
    private static void refusal(Case c, String name, Enum<?> refused, int index, long bound,
                                List<String> differences) {
        HubSuite.Refusal expected = c.refused();
        String actual = (refused instanceof Constraint ? "the constraint " + refused.name() : refused.name())
                + (index < 0 ? "" : " at " + Case.codePoints(c.input(), index))
                + (refused instanceof Limit || bound >= 0 ? ", bound " + bound : "");
        if (expected == null) {
            differences.add(name + " refused " + actual + ", expected " + answer(c));
            return;
        }
        String named = expected.reason() != null ? expected.reason() : expected.constraint();
        Limit limit = named == null ? null : PORT_LIMITS.get(named);
        boolean same = switch (refused) {
            case Reason r -> limit == null && r.name().equals(expected.reason())
                    && Objects.equals(Case.codePoints(c.input(), index), expected.index());
            case Constraint k -> limit == null && expected.constraint() != null
                    && k.name().equals(expected.constraint().toUpperCase(Locale.ROOT)) && bound == constraintBound(c, k);
            case Limit l -> l == limit && bound == limitBound(l, c)
                    && (expected.index() == null ? index < 0
                    : Objects.equals(Case.codePoints(c.input(), index), expected.index()));
            default -> false;
        };
        if (!same) {
            differences.add(name + " refused " + actual + ", expected " + answer(c));
        }
    }

    /**
     * A scan answers with an index, or its complement; the reason is the README's, from where it stands, which
     * {@code special}, the case's grammar with the special values allowed, tells for a refusal at the start: one of a
     * special value where a scan of {@code special} ends after one there, and otherwise of a character. The answer holds
     * no reason of its own.
     */
    private static void scan(Case c, String name, int answer, int offset, NumberGrammar special,
                             List<String> differences) {
        String text = c.input();
        if (answer >= 0) {
            Map<String, Object> end = Map.of("end", BigInteger.valueOf(Case.codePoints(text, answer - offset)));
            if (c.accepted() == null) {
                differences.add(name + " ended at " + end.get("end") + ", expected " + answer(c));
            } else if (!end.equals(c.accepted())) {
                differences.add(HubSuite.differs(name, c.accepted(), end));
            }
            return;
        }
        int index = ~answer - offset;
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
        refusal(c, name, reason, index, differences);
    }

    private static Object form(Object read) {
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

    private static Object rational(Object read) {
        RationalForm r = (RationalForm) read;
        Map<String, Object> form = new HashMap<>();
        sign(form, "sign", r.sign());
        form.put("numerator", r.numerator());
        form.put("denominator", r.denominator());
        return form;
    }

    private static Object complex(Object read) {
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

    private static Object typedValue(Object read) {
        return switch (read) {
            case Double d -> String.format("%016x", Double.doubleToLongBits(d));
            case Float f -> String.format("%08x", Float.floatToIntBits(f));
            case BigDecimal d -> Map.of("exponent", String.valueOf(-(long) d.scale()),
                    "unscaled", d.unscaledValue().toString());
            default -> read.toString();
        };
    }

    private static String answer(Case c) {
        return c.accepted() != null ? "the value " + HubSuite.describe(c.accepted()) : HubSuite.expected(c.refused());
    }

    private static void same(String name, boolean answered, boolean expected, List<String> differences) {
        if (answered != expected) {
            differences.add(name + " answered " + answered);
        }
    }

    private static void same(String name, Object answered, Object expected, List<String> differences) {
        if (!Objects.equals(answered, expected)) {
            differences.add(HubSuite.differs(name, expected, answered));
        }
    }
}
