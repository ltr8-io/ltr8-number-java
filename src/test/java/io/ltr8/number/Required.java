package io.ltr8.number;

import io.ltr8.vectors.HubSuite.Case;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The names a case must be asked by, as the reader states them apart from asking them: for each form that answers
 * for the case's format, under each host type, whole and over a range, of each target the reader asks. A name the
 * reader's judge does not ask fails the case as a fault of the reader.
 */
final class Required {

    /** The bounds, whose refusal of a value names no figure a narrower read can be held to. */
    private static final Set<String> BOUNDS = Set.of("min", "exclusive_min", "max", "exclusive_max", "multiple_of");

    private Required() {
    }

    /** A read raising and quiet, and whether the case asks it. */
    private record Pair(String raise, String quiet) {
    }

    /** The reads of a format of each of the suite's formats, and its check, or null where it has none. */
    private record Reads(String format, List<Pair> pairs, String check, boolean byParts) {
    }

    private static final Map<String, Reads> FORMATS = Map.ofEntries(
            Map.entry("int64", new Reads("IntegerFormat", List.of(new Pair("readLong", "tryReadLong"),
                    new Pair("readInt", "tryReadInt"), new Pair("readShort", "tryReadShort"),
                    new Pair("readByte", "tryReadByte")), null, false)),
            Map.entry("uint64", new Reads("IntegerFormat", List.of(new Pair("readUnsignedLong", "tryReadUnsignedLong"),
                    new Pair("readUnsignedInt", "tryReadUnsignedInt")), null, false)),
            Map.entry("integer", new Reads("IntegerFormat", List.of(new Pair("readBigInteger", "tryReadBigInteger"),
                    new Pair("readString", "tryReadString")), "isValid", false)),
            Map.entry("binary64", floats("readDouble", "tryReadDouble")),
            Map.entry("hex-float", floats("readDouble", "tryReadDouble")),
            Map.entry("binary32", floats("readFloat", "tryReadFloat")),
            Map.entry("hex-float32", floats("readFloat", "tryReadFloat")),
            Map.entry("decimal", new Reads("DecimalFormat", List.of(new Pair("readBigDecimal", "tryReadBigDecimal"),
                    new Pair("readString", "tryReadString")), "isValid", false)),
            Map.entry("rational", new Reads("RationalFormat", List.of(new Pair("readRational", "tryReadRational"),
                    new Pair("readString", "tryReadString")), "isValid", true)),
            Map.entry("complex", new Reads("ComplexFormat", List.of(new Pair("readComplex", "tryReadComplex"),
                    new Pair("readString", "tryReadString")), "isValid", true)));

    private static Reads floats(String raise, String quiet) {
        return new Reads("FloatFormat", List.of(new Pair(raise, quiet), new Pair("readBigDecimal",
                "tryReadBigDecimal"), new Pair("readString", "tryReadString")), "isValid", false);
    }

    /** The reads of {@link NumberGrammar} of each format the grammar reads alone, raising, quiet and the check. */
    private static final Map<String, List<String>> GRAMMAR = Map.of(
            "number", List.of("parse", "tryParse", "isValid"),
            "rational", List.of("parseRational", "tryParseRational", "isRational"),
            "complex", List.of("parseComplex", "tryParseComplex", "isComplex"));

    /** The read of {@link NumberParser} of each typed format. */
    private static final Map<String, String> PARSER = Map.of("int64", "parseLong", "uint64", "parseUnsignedLong",
            "integer", "parseBigInteger", "binary64", "parseDouble", "binary32", "parseBinary32", "hex-float",
            "parseHexFloat", "hex-float32", "parseHexFloat32", "decimal", "parseBigDecimal");

    private static final List<String> HOSTS = List.of("String", "CharBuffer");

    static Set<String> of(Case c, Set<String> writing) {
        Set<String> names = new LinkedHashSet<>();
        boolean refused = c.refused() != null && c.refused().options();
        boolean plain = c.options() == null;
        switch (c.format()) {
            case "binary64-text" -> {
                names.add("write: NumberForms.floatToken(Number) of Double");
                return names;
            }
            case "decimal-text" -> {
                names.add("options: DecimalWriter");
                if (!refused) {
                    names.add("write: DecimalWriter.write(BigDecimal)");
                }
                return names;
            }
            default -> {
            }
        }
        if (c.value() == null) {
            if (PARSER.containsKey(c.format())) {
                names.add("options: NumberParser");
                if (!refused) {
                    for (String host : HOSTS) {
                        reads(names, "read", "NumberParser." + PARSER.get(c.format()), host, null);
                        if (c.format().startsWith("hex-float")) {
                            reads(names, "check", "NumberGrammar.isHexFloat", host, null);
                        }
                    }
                }
            } else {
                names.add("options: NumberGrammar");
                if (!refused) {
                    for (String on : plain ? new String[] {null, "JSON"} : new String[] {null}) {
                        for (String host : HOSTS) {
                            if (c.format().equals("scan")) {
                                reads(names, "read", "NumberGrammar.scan", host, on, true);
                            } else {
                                List<String> forms = GRAMMAR.get(c.format());
                                reads(names, "read", "NumberGrammar." + forms.get(0), host, on);
                                reads(names, "quiet", "NumberGrammar." + forms.get(1), host, on);
                                reads(names, "check", "NumberGrammar." + forms.get(2), host, on);
                            }
                        }
                    }
                }
            }
        }
        Reads reads = FORMATS.get(c.format());
        if (reads == null || why(c) != null) {
            return names;
        }
        names.add("options: " + reads.format());
        boolean integer = reads.format().equals("IntegerFormat");
        boolean differs = integer && HubVectorsTest.byBigInteger(c);
        if (refused || differs) {
            return names;
        }
        List<String[]> targets = new ArrayList<>();
        targets.add(new String[] {"", null});
        targets.add(new String[] {"caller ", null});
        if (plain && (!reads.format().equals("FloatFormat") || c.format().equals("binary64"))) {
            targets.add(new String[] {"", "STANDARD"});
        }
        if (c.input() != null) {
            boolean bounded = c.refused() != null && c.refused().constraint() != null
                    && BOUNDS.contains(c.refused().constraint());
            for (String[] target : targets) {
                for (String host : HOSTS) {
                    for (int i = 0; i < reads.pairs().size(); i++) {
                        Pair pair = reads.pairs().get(i);
                        // A narrower integer read is not asked of a value a bound refuses, which the case does not
                        // state.
                        if (integer && i > 0 && !c.format().equals("integer") && bounded) {
                            continue;
                        }
                        reads(names, target[0] + "read", reads.format() + "." + pair.raise(), host, target[1]);
                        reads(names, target[0] + "quiet", reads.format() + "." + pair.quiet(), host, target[1]);
                    }
                    if (reads.check() != null) {
                        reads(names, target[0] + "check", reads.format() + "." + reads.check(), host, target[1]);
                    }
                    if (reads.byParts() && target[1] == null) {
                        String parts = reads.format().equals("RationalFormat") ? "RationalValue" : "ComplexValue";
                        String format = reads.format();
                        names.add(target[0] + "read: " + format + ".readValue(CharSequence, " + parts + ") of " + host);
                        names.add(target[0] + "read: " + format + ".readValue(CharSequence, int, int, " + parts
                                + ") of a range of " + host);
                        names.add(target[0] + "quiet: " + format + ".tryReadValue(CharSequence, " + parts + ") of "
                                + host);
                        names.add(target[0] + "quiet: " + format + ".tryReadValue(CharSequence, int, int, " + parts
                                + ") of a range of " + host);
                    }
                }
            }
        }
        if (integer && writing.contains(c.format())) {
            writes(names, c, targets);
        } else if (writing.contains(c.format())) {
            valueWrites(names, c, targets);
        }
        return names;
    }

    /** Why the case's format is not asked it, the same predicate the judge counts. */
    private static String why(Case c) {
        return switch (FORMATS.get(c.format()).format()) {
            case "IntegerFormat" -> HubVectorsTest.integerWhy(c);
            case "FloatFormat" -> HubVectorsTest.floatWhy(c);
            case "DecimalFormat" -> HubVectorsTest.lacking(c, HubVectorsTest.DECIMAL_OPTIONS, Set.of());
            case "RationalFormat" -> HubVectorsTest.lacking(c, HubVectorsTest.RATIONAL_OPTIONS, DIGIT_BOUNDS);
            default -> HubVectorsTest.lacking(c, HubVectorsTest.COMPLEX_OPTIONS, DIGIT_BOUNDS);
        };
    }

    private static final Set<String> DIGIT_BOUNDS = Set.of("max_integer_digits", "max_decimal_integer_digits",
            "max_fraction_digits");

    private static void reads(Set<String> names, String site, String form, String host, String on) {
        reads(names, site, form, host, on, false);
    }

    /**
     * The two names of a read of {@code form}: whole, and over a range of a larger text; a scan, which takes a range
     * alone, is asked of the whole text from 0 to its end, which is no range.
     */
    private static void reads(Set<String> names, String site, String form, String host, String on, boolean scan) {
        String suffix = on == null ? "" : " on " + on;
        names.add(site + ": " + form + (scan ? "(CharSequence, int, int)" : "(CharSequence)") + " of " + host
                + suffix);
        names.add(site + ": " + form + "(CharSequence, int, int) of a range of " + host + suffix);
    }

    /**
     * The writes of a format of a float, a decimal, a complex or a rational a case asks: of the value stated, of the
     * value read where the README says its reads hold {@code written}, and its read back, with the write of the format
     * of the case's options, each bound {@code written} breaks lifted, and its read back, and the read again of a value
     * refused for a constraint on it.
     */
    private static void valueWrites(Set<String> names, Case c, List<String[]> targets) {
        boolean read = c.accepted() != null && HubVectorsTest.heldWritten.contains(c.format());
        if (c.value() != null || read) {
            IntegerWrites.Spelling spelling = read ? ValueWrites.spelling(c, HubVectorsTest.exactBounds) : null;
            boolean lifted = spelling != null
                    && IntegerWrites.lifted(c, k -> ValueWrites.spelling(k, HubVectorsTest.exactBounds)) != null;
            for (Map.Entry<ValueWrites.Host, Object[]> held : ValueWrites.hosts(c.format(), ValueWrites.value(c))) {
                ValueWrites.Host host = held.getKey();
                for (String[] target : targets) {
                    String suffix = target[1] == null ? "" : " on " + target[1];
                    names.add(target[0] + "write: " + host.write() + suffix);
                    names.add(target[0] + "write check: " + host.check() + suffix);
                }
                if (lifted) {
                    names.add("lifted write: " + host.write());
                    names.add("lifted write check: " + host.check());
                }
            }
            if (read) {
                readBacks(names, spelling == null, lifted, ValueWrites.readBackForm(c), targets);
            }
        } else if (c.input() != null && ValueWrites.onTheValue(c)) {
            names.add("again: " + switch (c.format()) {
                case "binary64" -> "FloatFormat.readDouble";
                case "binary32" -> "FloatFormat.readFloat";
                default -> "DecimalFormat.readBigDecimal";
            } + "(CharSequence) of String");
        }
    }

    /** Whether an accepted case of an integer format is a spelling out of bounds whose lifted write is asked. */
    private static boolean lifted(Case c) {
        return c.accepted() != null && IntegerWrites.spelling(c) != null
                && IntegerWrites.lifted(c, IntegerWrites::spelling) != null;
    }

    /**
     * The read back of {@code written} by {@code form}: of each target where the case's own write writes it, and of
     * the lifted format alone where that writes it.
     */
    private static void readBacks(Set<String> names, boolean written, boolean lifted, String form,
                                  List<String[]> targets) {
        if (written) {
            for (String[] target : targets) {
                names.add(target[0] + "read back: " + form + (target[1] == null ? "" : " on " + target[1]));
            }
        }
        if (lifted) {
            names.add("lifted read back: " + form);
        }
    }

    /** The writes of an integer format a case asks: of the value read or stated, read again, and of a text. */
    private static void writes(Set<String> names, Case c, List<String[]> targets) {
        BigInteger value = c.accepted() != null ? new BigInteger((String) c.accepted())
                : c.value() != null ? new BigInteger((String) c.value()) : null;
        if (value != null) {
            for (IntegerWrites.Host host : IntegerWrites.hosts(c.format(), value)) {
                for (String[] target : targets) {
                    String suffix = target[1] == null ? "" : " on " + target[1];
                    names.add(target[0] + "write: " + host.write() + suffix);
                    names.add(target[0] + "write check: " + host.check() + suffix);
                }
                if (lifted(c)) {
                    names.add("lifted write: " + host.write());
                    names.add("lifted write check: " + host.check());
                }
            }
            if (c.accepted() != null) {
                readBacks(names, IntegerWrites.spelling(c) == null, lifted(c), IntegerWrites.readBackForm(c), targets);
            }
        } else if (c.input() != null && IntegerWrites.onTheValue(c) && IntegerWrites.readAgain(c)) {
            names.add("again: IntegerFormat." + switch (c.format()) {
                case "int64" -> "readLong";
                case "uint64" -> "readUnsignedLong";
                default -> "readBigInteger";
            } + "(CharSequence) of String");
        }
        if (c.format().equals("integer") && c.input() != null) {
            for (String[] target : targets) {
                String suffix = target[1] == null ? "" : " on " + target[1];
                names.add(target[0] + "text: IntegerFormat.write(StringBuilder, String) of String" + suffix);
                for (String host : HOSTS) {
                    names.add(target[0] + "text check: IntegerFormat.isWritable(CharSequence) of " + host + suffix);
                }
            }
        }
    }
}
