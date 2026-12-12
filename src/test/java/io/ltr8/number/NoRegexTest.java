package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Main code uses no {@code java.util.regex}. The compiled classes are read and not the sources, since a class names
 * every class and method it uses, whatever its source imports, and a comment names none.
 */
class NoRegexTest {

    /** The {@code String} methods that take a pattern, and so use the package without naming it. */
    private static final Set<String> PATTERN_METHODS = Set.of("matches", "split", "splitWithDelimiters", "replaceAll",
            "replaceFirst");

    @Test
    void mainCodeUsesNoRegex() throws IOException, URISyntaxException {
        Path main = Path.of(NumberGrammar.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        List<Path> classes;
        try (Stream<Path> files = Files.walk(main)) {
            classes = files.filter(f -> f.toString().endsWith(".class")).toList();
        }
        assertTrue(classes.contains(main.resolve("io/ltr8/number/NumberScanner.class")), "no main classes in " + main);
        Map<String, Set<String>> uses = new TreeMap<>();
        for (Path file : classes) {
            try (InputStream in = Files.newInputStream(file)) {
                Set<String> found = regexUses(in);
                if (!found.isEmpty()) {
                    uses.put(main.relativize(file).toString(), found);
                }
            }
        }
        assertEquals(Map.of(), uses);
    }

    /** The reader finds each way of using a pattern, so that its silence over main code says something. */
    @Test
    void aClassThatUsesRegexIsFound() throws IOException {
        assertFalse(regexUses(classFile(NumberScannerEquivalenceTest.class)).isEmpty());
        assertEquals(Set.of("String.split"), regexUses(classFile(Splits.class)));
    }

    private static final class Splits {
        static String[] split(String text) {
            return text.split("[ab]");
        }
    }

    private static InputStream classFile(Class<?> type) {
        return type.getResourceAsStream(type.getName().substring(type.getPackageName().length() + 1) + ".class");
    }

    /** What of the package, and of {@link #PATTERN_METHODS}, the constant pool of the class file {@code in} names. */
    private static Set<String> regexUses(InputStream in) throws IOException {
        DataInputStream data = new DataInputStream(in);
        data.skipNBytes(8);
        int count = data.readUnsignedShort();
        String[] texts = new String[count];
        // An entry's one or two indexes into the pool.
        int[][] refs = new int[count][];
        boolean[] method = new boolean[count];
        for (int i = 1; i < count; i++) {
            int tag = data.readUnsignedByte();
            switch (tag) {
                case 1 -> texts[i] = data.readUTF();
                case 3, 4 -> data.skipNBytes(4);
                case 5, 6 -> {
                    data.skipNBytes(8);
                    // A long or a double takes two entries.
                    i++;
                }
                case 7, 8, 16, 19, 20 -> refs[i] = new int[] {data.readUnsignedShort()};
                case 9, 10, 11, 12, 17, 18 -> {
                    refs[i] = new int[] {data.readUnsignedShort(), data.readUnsignedShort()};
                    method[i] = tag == 10;
                }
                case 15 -> data.skipNBytes(3);
                default -> throw new IOException("constant pool tag " + tag);
            }
        }
        Set<String> found = new TreeSet<>();
        for (int i = 1; i < count; i++) {
            if (texts[i] != null && texts[i].contains("java/util/regex/")) {
                found.add(texts[i]);
            }
            if (method[i]) {
                String owner = texts[refs[refs[i][0]][0]];
                String name = texts[refs[refs[i][1]][0]];
                if (owner.equals("java/lang/String") && PATTERN_METHODS.contains(name)) {
                    found.add("String." + name);
                }
            }
        }
        return found;
    }
}
