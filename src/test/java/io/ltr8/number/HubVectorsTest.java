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
 * refusal to carry its figure.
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
            List.of("`RANGE`", "`int64`", "-2^63 to 2^63 - 1"));
    private static final Map<String, Boolean> SYNTAX = Map.of("CHARACTER", true, "END", true);
    /** The reasons of {@code number}, of {@code scan} and of a typed read of a number: a special value's two too. */
    private static final Map<String, Boolean> NUMBER_SYNTAX = Map.of("CHARACTER", true, "END", true, "NAN", true,
            "INFINITY", true);
    private static final Map<String, Boolean> HEX_TYPED = Map.of("CHARACTER", true, "END", true, "DECIMAL", true,
            "SPECIAL_VALUE", true, "RANGE", true);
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
            Map.entry("int64", typed(TYPED, "allow_integral_decimals")),
            Map.entry("integer", typed(TYPED, "allow_integral_decimals")),
            Map.entry("binary64", withRule(typed(TYPED, "refuse_overflow"), "refuse_overflow")),
            Map.entry("binary32", withRule(typed(TYPED, "refuse_overflow"), "refuse_overflow")),
            Map.entry("hex-float", withRule(typed(HEX_TYPED, "refuse_overflow"), "refuse_overflow")),
            Map.entry("hex-float32", withRule(typed(HEX_TYPED, "refuse_overflow"), "refuse_overflow")),
            Map.entry("decimal", withRule(typed(TYPED), "exponent")),
            Map.entry("binary64-text", new Format(Set.of(), Map.of(), Set.of())),
            Map.entry("decimal-text", new Format(WRITER, Map.of(), Set.of("max_integer_digits"))));

    private static final Set<String> TYPED_FORMATS = Set.of("int64", "integer", "binary64", "binary32", "hex-float",
            "hex-float32", "decimal");

    // Text about a range, so that a refusal's index is seen to count from the start of the caller's buffer, and a
    // read is seen to stop at the range's end: neither is a character any number continues with.
    private static final String BEFORE = "x9.";
    private static final String AFTER = "5e";

    private static Format typed(Map<String, Boolean> reasons, String... own) {
        return new Format(union(union(GRAMMAR, BOUNDS), Set.of(own)), reasons, union(BOUNDS, LENGTHS), LIMITS)
                .writingNothing();
    }

    /** {@code format}, whose parser may refuse for {@code rule} too: an option of its own, or none. */
    private static Format withRule(Format format, String rule) {
        return new Format(format.options(), format.reasons(), union(format.constraints(), Set.of(rule)),
                format.limits(), format.whether(), format.writes());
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
     * case of each.
     */
    private static final List<String> BOUND_CAPABILITIES = List.of("digit_bounds", "decimal_writer",
            "exponent_past_int32");

    /** The exponent of a {@code decimal-text} case's value one past an {@code int32}, which a scale holds. */
    private static final String PAST_INT32 = "2147483648";

    private static List<String> marks(Case c) {
        String exponent = c.value() instanceof Map<?, ?> value ? (String) value.get("exponent") : null;
        return marks(c.format(), c::option, exponent);
    }

    /**
     * The hub's capabilities a case marks, of its format, its options and its value's exponent: this port has each, so
     * it declares none and asks every case, {@code exponent_past_int32}'s among them, since a {@code BigDecimal} of
     * scale {@link Integer#MIN_VALUE} holds an exponent of 2,147,483,648.
     */
    private static List<String> marks(String format, Function<String, Object> option, String exponent) {
        List<String> marks = new ArrayList<>(SWITCH_CAPABILITIES.stream().filter(o -> option.apply(o) != null).toList());
        if (!format.endsWith("-text") && DIGIT_BOUNDS.stream().anyMatch(o -> option.apply(o) != null)) {
            marks.add("digit_bounds");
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
    private static final Counts COUNTS = new Counts(26_431, Map.of("octets", 779));

    @TestFactory
    List<DynamicTest> everyCaseOfTheHubsSuiteHolds() {
        return HubSuite.tests("ltr8-number", FORMATS, HubVectorsTest::marks, LACKS, COUNTS, HubVectorsTest::judge);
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

    /** The figure a limit's refusal carries for a case's text: the end of its range the value is past. */
    private static long limitBound(Limit limit, String text) {
        return switch (limit) {
            case RANGE -> text.startsWith("-") ? Long.MIN_VALUE : Long.MAX_VALUE;
            case EXPONENT -> text.toLowerCase(Locale.ROOT).contains("e-") ? -6_176 : 6_144;
            case WIDTH -> 32;
        };
    }

    /** The figure a constraint's refusal carries for a case: its length's, or -1. */
    private static int constraintBound(Case c, Constraint constraint) {
        return switch (constraint) {
            case MIN_LENGTH -> HubSuite.integer(c.option("min_length"));
            case MAX_LENGTH -> c.option("max_length") == null ? 128 : HubSuite.integer(c.option("max_length"));
            case MAX_INTEGER_DIGITS -> HubSuite.integer(c.option("max_integer_digits"));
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
            return refusesOptions ? List.of() : List.of("building the grammar was refused: " + e.getMessage());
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

        Answered(Enum<?> refusal, int index, long bound) {
            super(null, null, false, false);
            this.refusal = refusal;
            this.index = index;
            this.bound = bound;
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
                .refuseOverflow(on(c, "refuse_overflow"));
        bound(c, "min", builder::min);
        bound(c, "exclusive_min", builder::exclusiveMin);
        bound(c, "max", builder::max);
        bound(c, "exclusive_max", builder::exclusiveMax);
        bound(c, "multiple_of", builder::multipleOf);
        NumberParser parser;
        try {
            parser = builder.build();
        } catch (IllegalArgumentException e) {
            if (c.refused() == null || !c.refused().options()) {
                differences.add("building the parser was refused: " + e.getMessage());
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
        for (Read read : reads) {
            judge(c, read, HubVectorsTest::typedValue, differences);
        }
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
                case NumberConstraintException k -> refusal(c, name, k.constraint(), -1, k.bound(), differences);
                case NumberLimitException l ->
                        refusal(c, name, l.limit(), l.index() < 0 ? -1 : l.index() - read.offset(), l.bound(),
                                differences);
            }
            return;
        } catch (Answered a) {
            refusal(c, name, a.refusal, a.index < 0 ? -1 : a.index - read.offset(), a.bound, differences);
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
            case Limit l -> l == limit && bound == limitBound(l, c.input())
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
}
