package io.ltr8.number;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.CharBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Every public method of the library's formats, its grammar, its writer and its parser, by its signature, and the one
 * way the reader calls those it asks: {@link #call}, by the signature it records. The method is looked up by that
 * signature among the class's public methods and invoked, so the name a question records and the method it calls are
 * one thing: a question that calls another form records the other's name, and its case's required names fall short.
 *
 * <p>The name of a call is its signature, then the type of the text it was handed, a range of it where the range is
 * not the whole sequence, and the constant it was called on where that is one, {@code STANDARD} or {@code JSON}:
 * {@code IntegerFormat.readLong(CharSequence, int, int) of a range of CharBuffer on STANDARD}. That a range begins
 * after the sequence's start and ends before its end is proven by a plant of {@link RangePlant}, which calls it from 0
 * or to the end and must fail. A question's name is its site and the names of the calls it made, in order, each once.
 *
 * <p>The table is held both ways to {@link Class#getMethods()} of each class it holds: each public method is a form
 * the reader asks, one it asks where the hub's README says its format writes, or one set aside, with why, and no
 * other is any of them. {@link NumberParser} is package-private: it is the parser of every option the suite states,
 * whose reads the formats' builders give a part of, and the reader asks it every case of a typed read.
 */
final class Forms {

    /** The classes whose public methods the table holds. */
    static final List<Class<?>> CLASSES = List.of(IntegerFormat.class, DecimalFormat.class, FloatFormat.class,
            RationalFormat.class, ComplexFormat.class, NumberGrammar.class, NumberForms.class, DecimalWriter.class,
            NumberParser.class);

    /** Each public method the reader asks of a case of its format, whatever the README says of writing. */
    static final Set<String> ASKED = Set.of(
            "IntegerFormat.readLong(CharSequence)", "IntegerFormat.readLong(CharSequence, int, int)",
            "IntegerFormat.tryReadLong(CharSequence)", "IntegerFormat.tryReadLong(CharSequence, int, int)",
            "IntegerFormat.readInt(CharSequence)", "IntegerFormat.readInt(CharSequence, int, int)",
            "IntegerFormat.tryReadInt(CharSequence)", "IntegerFormat.tryReadInt(CharSequence, int, int)",
            "IntegerFormat.readShort(CharSequence)", "IntegerFormat.readShort(CharSequence, int, int)",
            "IntegerFormat.tryReadShort(CharSequence)", "IntegerFormat.tryReadShort(CharSequence, int, int)",
            "IntegerFormat.readByte(CharSequence)", "IntegerFormat.readByte(CharSequence, int, int)",
            "IntegerFormat.tryReadByte(CharSequence)", "IntegerFormat.tryReadByte(CharSequence, int, int)",
            "IntegerFormat.readUnsignedLong(CharSequence)", "IntegerFormat.readUnsignedLong(CharSequence, int, int)",
            "IntegerFormat.tryReadUnsignedLong(CharSequence)",
            "IntegerFormat.tryReadUnsignedLong(CharSequence, int, int)",
            "IntegerFormat.readUnsignedInt(CharSequence)", "IntegerFormat.readUnsignedInt(CharSequence, int, int)",
            "IntegerFormat.tryReadUnsignedInt(CharSequence)",
            "IntegerFormat.tryReadUnsignedInt(CharSequence, int, int)",
            "IntegerFormat.readBigInteger(CharSequence)", "IntegerFormat.readBigInteger(CharSequence, int, int)",
            "IntegerFormat.tryReadBigInteger(CharSequence)", "IntegerFormat.tryReadBigInteger(CharSequence, int, int)",
            "IntegerFormat.readString(CharSequence)", "IntegerFormat.readString(CharSequence, int, int)",
            "IntegerFormat.tryReadString(CharSequence)", "IntegerFormat.tryReadString(CharSequence, int, int)",
            "IntegerFormat.isValid(CharSequence)", "IntegerFormat.isValid(CharSequence, int, int)",
            "DecimalFormat.readBigDecimal(CharSequence)", "DecimalFormat.readBigDecimal(CharSequence, int, int)",
            "DecimalFormat.tryReadBigDecimal(CharSequence)", "DecimalFormat.tryReadBigDecimal(CharSequence, int, int)",
            "DecimalFormat.readString(CharSequence)", "DecimalFormat.readString(CharSequence, int, int)",
            "DecimalFormat.tryReadString(CharSequence)", "DecimalFormat.tryReadString(CharSequence, int, int)",
            "DecimalFormat.isValid(CharSequence)", "DecimalFormat.isValid(CharSequence, int, int)",
            "FloatFormat.readDouble(CharSequence)", "FloatFormat.readDouble(CharSequence, int, int)",
            "FloatFormat.tryReadDouble(CharSequence)", "FloatFormat.tryReadDouble(CharSequence, int, int)",
            "FloatFormat.readFloat(CharSequence)", "FloatFormat.readFloat(CharSequence, int, int)",
            "FloatFormat.tryReadFloat(CharSequence)", "FloatFormat.tryReadFloat(CharSequence, int, int)",
            "FloatFormat.readBigDecimal(CharSequence)", "FloatFormat.readBigDecimal(CharSequence, int, int)",
            "FloatFormat.tryReadBigDecimal(CharSequence)", "FloatFormat.tryReadBigDecimal(CharSequence, int, int)",
            "FloatFormat.readString(CharSequence)", "FloatFormat.readString(CharSequence, int, int)",
            "FloatFormat.tryReadString(CharSequence)", "FloatFormat.tryReadString(CharSequence, int, int)",
            "FloatFormat.isValid(CharSequence)", "FloatFormat.isValid(CharSequence, int, int)",
            "RationalFormat.readRational(CharSequence)", "RationalFormat.readRational(CharSequence, int, int)",
            "RationalFormat.tryReadRational(CharSequence)", "RationalFormat.tryReadRational(CharSequence, int, int)",
            "RationalFormat.readValue(CharSequence, RationalValue)",
            "RationalFormat.readValue(CharSequence, int, int, RationalValue)",
            "RationalFormat.tryReadValue(CharSequence, RationalValue)",
            "RationalFormat.tryReadValue(CharSequence, int, int, RationalValue)",
            "RationalFormat.readString(CharSequence)", "RationalFormat.readString(CharSequence, int, int)",
            "RationalFormat.tryReadString(CharSequence)", "RationalFormat.tryReadString(CharSequence, int, int)",
            "RationalFormat.isValid(CharSequence)", "RationalFormat.isValid(CharSequence, int, int)",
            "ComplexFormat.readComplex(CharSequence)", "ComplexFormat.readComplex(CharSequence, int, int)",
            "ComplexFormat.tryReadComplex(CharSequence)", "ComplexFormat.tryReadComplex(CharSequence, int, int)",
            "ComplexFormat.readValue(CharSequence, ComplexValue)",
            "ComplexFormat.readValue(CharSequence, int, int, ComplexValue)",
            "ComplexFormat.tryReadValue(CharSequence, ComplexValue)",
            "ComplexFormat.tryReadValue(CharSequence, int, int, ComplexValue)",
            "ComplexFormat.readString(CharSequence)", "ComplexFormat.readString(CharSequence, int, int)",
            "ComplexFormat.tryReadString(CharSequence)", "ComplexFormat.tryReadString(CharSequence, int, int)",
            "ComplexFormat.isValid(CharSequence)", "ComplexFormat.isValid(CharSequence, int, int)",
            "NumberGrammar.parse(CharSequence)", "NumberGrammar.parse(CharSequence, int, int)",
            "NumberGrammar.tryParse(CharSequence)", "NumberGrammar.tryParse(CharSequence, int, int)",
            "NumberGrammar.isValid(CharSequence)", "NumberGrammar.isValid(CharSequence, int, int)",
            "NumberGrammar.parseRational(CharSequence)", "NumberGrammar.parseRational(CharSequence, int, int)",
            "NumberGrammar.tryParseRational(CharSequence)", "NumberGrammar.tryParseRational(CharSequence, int, int)",
            "NumberGrammar.isRational(CharSequence)", "NumberGrammar.isRational(CharSequence, int, int)",
            "NumberGrammar.parseComplex(CharSequence)", "NumberGrammar.parseComplex(CharSequence, int, int)",
            "NumberGrammar.tryParseComplex(CharSequence)", "NumberGrammar.tryParseComplex(CharSequence, int, int)",
            "NumberGrammar.isComplex(CharSequence)", "NumberGrammar.isComplex(CharSequence, int, int)",
            "NumberGrammar.isHexFloat(CharSequence)", "NumberGrammar.isHexFloat(CharSequence, int, int)",
            "NumberGrammar.scan(CharSequence, int, int)",
            "NumberForms.floatToken(Number)", "DecimalWriter.write(BigDecimal)",
            "NumberParser.parseLong(CharSequence)", "NumberParser.parseLong(CharSequence, int, int)",
            "NumberParser.parseUnsignedLong(CharSequence)", "NumberParser.parseUnsignedLong(CharSequence, int, int)",
            "NumberParser.parseBigInteger(CharSequence)", "NumberParser.parseBigInteger(CharSequence, int, int)",
            "NumberParser.parseBigDecimal(CharSequence)", "NumberParser.parseBigDecimal(CharSequence, int, int)",
            "NumberParser.parseDouble(CharSequence)", "NumberParser.parseDouble(CharSequence, int, int)",
            "NumberParser.parseBinary32(CharSequence)", "NumberParser.parseBinary32(CharSequence, int, int)",
            "NumberParser.parseHexFloat(CharSequence)", "NumberParser.parseHexFloat(CharSequence, int, int)",
            "NumberParser.parseHexFloat32(CharSequence)", "NumberParser.parseHexFloat32(CharSequence, int, int)");

    /**
     * Each public method that writes, or checks a write, by the formats of the suite it writes: the reader asks it
     * where the hub's README says one of them writes, every case of it, and asks no case of it otherwise. Which of the
     * suite's formats a method writes is this port's surface, the hub's {@code docs/surface.md}'s Java column; whether
     * the format writes is the README's.
     */
    static final Map<String, Set<String>> WRITES = Map.ofEntries(
            Map.entry("IntegerFormat.write(StringBuilder, long)", Set.of("int64")),
            Map.entry("IntegerFormat.write(StringBuilder, int)", Set.of("int64")),
            Map.entry("IntegerFormat.write(StringBuilder, short)", Set.of("int64")),
            Map.entry("IntegerFormat.write(StringBuilder, byte)", Set.of("int64")),
            Map.entry("IntegerFormat.isWritable(long)", Set.of("int64")),
            Map.entry("IntegerFormat.isWritable(int)", Set.of("int64")),
            Map.entry("IntegerFormat.isWritable(short)", Set.of("int64")),
            Map.entry("IntegerFormat.isWritable(byte)", Set.of("int64")),
            Map.entry("IntegerFormat.writeUnsigned(StringBuilder, long)", Set.of("uint64")),
            Map.entry("IntegerFormat.writeUnsigned(StringBuilder, int)", Set.of("uint64")),
            Map.entry("IntegerFormat.isWritableUnsigned(long)", Set.of("uint64")),
            Map.entry("IntegerFormat.isWritableUnsigned(int)", Set.of("uint64")),
            Map.entry("IntegerFormat.write(StringBuilder, BigInteger)", Set.of("integer")),
            Map.entry("IntegerFormat.isWritable(BigInteger)", Set.of("integer")),
            Map.entry("IntegerFormat.write(StringBuilder, String)", Set.of("integer")),
            Map.entry("IntegerFormat.isWritable(CharSequence)", Set.of("integer")),
            Map.entry("DecimalFormat.write(StringBuilder, BigDecimal)", Set.of("decimal")),
            Map.entry("DecimalFormat.isWritable(BigDecimal)", Set.of("decimal")),
            Map.entry("FloatFormat.write(StringBuilder, double)", Set.of("binary64")),
            Map.entry("FloatFormat.isWritable(double)", Set.of("binary64")),
            Map.entry("FloatFormat.write(StringBuilder, float)", Set.of("binary32")),
            Map.entry("FloatFormat.isWritable(float)", Set.of("binary32")),
            Map.entry("RationalFormat.write(StringBuilder, Rational)", Set.of("rational")),
            Map.entry("RationalFormat.write(StringBuilder, BigInteger, BigInteger)", Set.of("rational")),
            Map.entry("RationalFormat.write(StringBuilder, long, long)", Set.of("rational")),
            Map.entry("RationalFormat.isWritable(Rational)", Set.of("rational")),
            Map.entry("RationalFormat.isWritable(BigInteger, BigInteger)", Set.of("rational")),
            Map.entry("RationalFormat.isWritable(long, long)", Set.of("rational")),
            Map.entry("ComplexFormat.write(StringBuilder, Complex)", Set.of("complex")),
            Map.entry("ComplexFormat.write(StringBuilder, BigDecimal, BigDecimal)", Set.of("complex")),
            Map.entry("ComplexFormat.write(StringBuilder, long, long)", Set.of("complex")),
            Map.entry("ComplexFormat.isWritable(Complex)", Set.of("complex")),
            Map.entry("ComplexFormat.isWritable(BigDecimal, BigDecimal)", Set.of("complex")),
            Map.entry("ComplexFormat.isWritable(long, long)", Set.of("complex")),
            Map.entry("FloatFormat.write(StringBuilder, BigDecimal)", Set.of("binary64", "binary32")),
            Map.entry("FloatFormat.isWritable(BigDecimal)", Set.of("binary64", "binary32")));

    /** Each public method the reader asks no case of, by its signature, with why. */
    static final Map<String, String> SET_ASIDE = setAside();

    /** Every public method of {@link #CLASSES}, declared there, by its signature. */
    static final Map<String, Method> METHODS = methods();

    private static Map<String, String> setAside() {
        Map<String, String> aside = new TreeMap<>();
        for (Method m : methods().values()) {
            if (m.getParameterCount() == 0) {
                aside.put(signature(m), m.getName().equals("builder") ? "makes each format the reader asks, by the"
                        + " case's options" : "an accessor of an option, which no case asks;"
                        + " FormatCheckAndOptionsTest and the builders' own tests hold it");
            }
        }
        aside.put("NumberParser.builder(NumberGrammar)", "makes the parser the reader asks, by the case's options");
        String conversion = "a conversion of a form to an exact value, which no case states (the README, The exact"
                + " value of a form); NumberGrammarTest and DecimalExponentTest hold it";
        aside.put("NumberForms.toBigDecimal(FloatForm)", conversion);
        aside.put("NumberForms.toBigInteger(NumberForm)", conversion);
        String text = "a write of a text, which the hub's docs/surface.md does not say answers for its format;"
                + " FormatTextAndCheckTest and RationalComplexFormatTest hold it";
        for (String format : List.of("DecimalFormat", "FloatFormat", "RationalFormat", "ComplexFormat")) {
            aside.put(format + ".write(StringBuilder, String)", text);
            aside.put(format + ".isWritable(CharSequence)", text);
        }
        return Map.copyOf(aside);
    }

    private static Map<String, Method> methods() {
        Map<String, Method> methods = new TreeMap<>();
        for (Class<?> c : CLASSES) {
            for (Method m : c.getMethods()) {
                if (m.getDeclaringClass() == c && !m.isSynthetic() && !m.isBridge()) {
                    methods.put(signature(m), m);
                }
            }
        }
        return Map.copyOf(methods);
    }

    /** A method's signature as the table holds it: its class, its name and its parameters' types, each simple. */
    static String signature(Method m) {
        return m.getDeclaringClass().getSimpleName() + "." + m.getName() + "(" + Arrays.stream(m.getParameterTypes())
                .map(Class::getSimpleName).collect(Collectors.joining(", ")) + ")";
    }

    /**
     * Where the table and the classes' public methods part, both ways, and where a method is held under a name not its
     * own; none where they agree.
     */
    static List<String> tableFaults() {
        Map<String, String> aside = SET_ASIDE;
        String planted = TABLE_PLANT.get();
        if (planted != null) {
            aside = new TreeMap<>(SET_ASIDE);
            aside.put(planted, "planted");
        }
        List<String> faults = tableFaults(ASKED, WRITES.keySet(), aside, METHODS.keySet());
        faults.addAll(methodFaults(METHODS));
        return faults;
    }

    /**
     * A form a test of the reader plants as set aside besides, so that the table holds it twice; outside those
     * tests, none.
     */
    static final ThreadLocal<String> TABLE_PLANT = new ThreadLocal<>();

    /**
     * Where {@code methods} holds a method under a name other than its own signature, so that a call of that name would
     * call another form; none where each is its own.
     */
    static List<String> methodFaults(Map<String, Method> methods) {
        List<String> faults = new ArrayList<>();
        methods.forEach((name, method) -> {
            if (!signature(method).equals(name)) {
                faults.add("fault of the reader: " + name + " calls " + signature(method));
            }
        });
        return faults;
    }

    /** Where {@code asked}, {@code writes} and {@code aside} part from {@code methods}, both ways, or overlap. */
    static List<String> tableFaults(Set<String> asked, Set<String> writes, Map<String, String> aside,
                                    Set<String> methods) {
        List<String> faults = new ArrayList<>();
        Map<String, Integer> held = new TreeMap<>();
        for (Set<String> part : List.of(asked, writes, aside.keySet())) {
            part.forEach(s -> held.merge(s, 1, Integer::sum));
        }
        held.forEach((s, n) -> {
            if (n > 1) {
                faults.add(s + " is held in more than one part of the table");
            }
            if (!methods.contains(s)) {
                faults.add(s + " is in the table and no public method of " + CLASSES.stream()
                        .map(Class::getSimpleName).toList());
            }
        });
        for (String s : new TreeSet<>(methods)) {
            if (!held.containsKey(s)) {
                faults.add(s + " is a public method the table neither asks nor sets aside");
            }
        }
        return faults;
    }

    // Calling

    /**
     * The calls of the question being asked: the name of each, in order, once, and what each threw, the class of its
     * exception or null where it threw none.
     */
    static final class Calls {
        final String site;
        final Set<String> names = new LinkedHashSet<>();
        final Map<String, Class<?>> thrown = new LinkedHashMap<>();

        Calls(String site) {
            this.site = site;
        }

        /** The question's name: its site, and the name of each call it made. */
        String name() {
            return names.isEmpty() ? site : site + ": " + String.join(" then ", names);
        }
    }

    private static final ThreadLocal<Calls> CALLS = new ThreadLocal<>();

    /** Starts the calls of a question, and answers those of the question it was asked within. */
    static Calls begin(Calls calls) {
        Calls outer = CALLS.get();
        CALLS.set(calls);
        return outer;
    }

    static void end(Calls outer) {
        if (outer == null) {
            CALLS.remove();
        } else {
            CALLS.set(outer);
        }
    }

    /**
     * A range planted wrong: each call named {@code name} at {@code site} is made with its range from 0, or to its
     * sequence's length, in place of the range the reader gave. A reader whose range is all of the sequence on that
     * side answers the same, and a test that needs the plant to fail sees it.
     */
    record RangePlant(String site, String name, boolean fromZero) {
    }

    static final ThreadLocal<RangePlant> RANGE_PLANT = new ThreadLocal<>();

    /** How often each form was called, by signature, since {@link #counted()} last answered. */
    private static final Map<String, Integer> COUNTED = new TreeMap<>();

    static synchronized Map<String, Integer> counted() {
        Map<String, Integer> counted = new TreeMap<>(COUNTED);
        COUNTED.clear();
        return counted;
    }

    private static synchronized void count(String form) {
        COUNTED.merge(form, 1, Integer::sum);
    }

    /**
     * Where the forms called over a run and those the table asks part, both ways, the formats {@code writing} being
     * those the README says write; none where they agree.
     */
    static List<String> countFaults(Map<String, Integer> counted, Set<String> writing) {
        Set<String> asked = new TreeSet<>(ASKED);
        WRITES.forEach((form, formats) -> {
            if (formats.stream().anyMatch(writing::contains)) {
                asked.add(form);
            }
        });
        List<String> faults = new ArrayList<>();
        for (String form : asked) {
            if (!counted.containsKey(form)) {
                faults.add("fault of the reader: the table asks " + form + ", and no case called it");
            }
        }
        for (String form : counted.keySet()) {
            if (!asked.contains(form)) {
                faults.add("fault of the reader: a case called " + form + ", which the table does not ask"
                        + (WRITES.containsKey(form) ? " of a suite whose README says none of " + new TreeSet<>(
                        WRITES.get(form)) + " writes" : ""));
            }
        }
        return faults;
    }

    /**
     * Calls {@code form}, a signature of the table, on {@code target}, or statically where it is null, with
     * {@code args}, and tells its name to the question being asked. What the method throws is thrown as it is, but the
     * library's own refusal at a site of a caller's refusal, which is named besides: a format given a caller's refusal
     * throws the caller's, and the two would otherwise answer alike.
     */
    static Object call(Object target, String form, Object... args) {
        Calls calls = CALLS.get();
        if (calls == null) {
            throw new IllegalStateException("fault of the reader: " + form + " called outside a question");
        }
        Method method = METHODS.get(form);
        if (method == null || !ASKED.contains(form) && !WRITES.containsKey(form)) {
            throw new IllegalStateException("fault of the reader: " + form + " is no form the table asks");
        }
        if ((target == null) != Modifier.isStatic(method.getModifiers())) {
            throw new IllegalStateException("fault of the reader: " + form + " called on " + target);
        }
        String name = name(form, target, method, args);
        Object[] given = planted(calls.site, name, method, args);
        calls.names.add(name);
        count(form);
        try {
            Object answer = method.invoke(target, given);
            calls.thrown.put(name, null);
            return answer;
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            calls.thrown.put(name, cause.getClass());
            if (calls.site.startsWith("caller ") && (cause instanceof NumberParserException
                    || cause instanceof NumberTextException)) {
                throw new HubAnswers.Answered(HubAnswers.refusal((RuntimeException) cause)
                        .besides("the library's own refusal, from a format given a caller's"));
            }
            if (cause instanceof RuntimeException r) {
                throw r;
            }
            if (cause instanceof Error r) {
                throw r;
            }
            throw new IllegalStateException(cause);
        } catch (IllegalAccessException | IllegalArgumentException e) {
            throw new IllegalStateException("fault of the reader: " + form + " could not be called with "
                    + Arrays.toString(args), e);
        }
    }

    /** {@link #call} of a form that answers a boolean. */
    static boolean check(Object target, String form, Object... args) {
        return (Boolean) call(target, form, args);
    }

    /** The parameter where the text is, or -1: the first of a {@code CharSequence} or a {@code String}. */
    static int text(Method method) {
        Class<?>[] types = method.getParameterTypes();
        for (int i = 0; i < types.length; i++) {
            if (types[i] == CharSequence.class || types[i] == String.class) {
                return i;
            }
        }
        return -1;
    }

    /** Whether the text at {@code at} is followed by a range, {@code from} and {@code to}. */
    static boolean ranged(Method method, int at) {
        Class<?>[] types = method.getParameterTypes();
        return at >= 0 && at + 2 < types.length && types[at + 1] == int.class && types[at + 2] == int.class;
    }

    /** The name of a call of {@code form} on {@code target} with {@code args}. */
    static String name(String form, Object target, Method method, Object[] args) {
        StringBuilder name = new StringBuilder(form);
        int at = text(method);
        if (at >= 0 && at < args.length && args[at] instanceof CharSequence text) {
            name.append(" of ");
            if (ranged(method, at) && (!Integer.valueOf(0).equals(args[at + 1])
                    || !Integer.valueOf(text.length()).equals(args[at + 2]))) {
                name.append("a range of ");
            }
            name.append(host(text));
        } else if (at < 0 && method.getParameterCount() == 1 && args.length == 1 && args[0] != null
                && method.getParameterTypes()[0] == Number.class) {
            name.append(" of ").append(args[0].getClass().getSimpleName());
        }
        String on = target == IntegerFormat.STANDARD || target == DecimalFormat.STANDARD
                || target == FloatFormat.STANDARD || target == RationalFormat.STANDARD
                || target == ComplexFormat.STANDARD ? "STANDARD" : target == NumberGrammar.JSON ? "JSON" : null;
        if (on != null) {
            name.append(" on ").append(on);
        }
        return name.toString();
    }

    /** The type of a text as a name records it: a {@code CharBuffer} as such, whatever its class. */
    static String host(CharSequence text) {
        return text instanceof CharBuffer ? "CharBuffer" : text.getClass().getSimpleName();
    }

    /** The name of a call of {@code form} of a whole text of {@code host}. */
    static String of(String form, String host) {
        return form + " of " + host;
    }

    /** The name of a call of {@code form} of a range of a text of {@code host}. */
    static String range(String form, String host) {
        return form + " of a range of " + host;
    }

    private static Object[] planted(String site, String name, Method method, Object[] args) {
        RangePlant plant = RANGE_PLANT.get();
        if (plant == null || !plant.site().equals(site) || !plant.name().equals(name)) {
            return args;
        }
        int at = text(method);
        if (!ranged(method, at)) {
            throw new IllegalStateException("a range planted in " + name + ", which takes none");
        }
        Object[] given = args.clone();
        if (plant.fromZero()) {
            given[at + 1] = 0;
        } else {
            given[at + 2] = ((CharSequence) args[at]).length();
        }
        return given;
    }

    /** {@code value} as an {@code Optional}, whatever optional of the JDK's it is. */
    static Optional<?> optional(Object value) {
        return switch (value) {
            case Optional<?> o -> o;
            case java.util.OptionalLong o -> o.isPresent() ? Optional.of(o.getAsLong()) : Optional.empty();
            case java.util.OptionalInt o -> o.isPresent() ? Optional.of(o.getAsInt()) : Optional.empty();
            case java.util.OptionalDouble o -> o.isPresent() ? Optional.of(o.getAsDouble()) : Optional.empty();
            default -> throw new IllegalStateException("fault of the reader: " + value + " is no optional");
        };
    }

    private Forms() {
    }
}
