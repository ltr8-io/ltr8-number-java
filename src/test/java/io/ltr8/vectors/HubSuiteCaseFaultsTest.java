package io.ltr8.vectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The reader's faults of a case, judged by planted files: what it must find before any port is asked the case. */
class HubSuiteCaseFaultsTest {

    /** A format with a length of one unit, {@code min_length}, and of two, {@code max_length} of the default 4. */
    private static final Map<String, HubSuite.Format> FORMATS = Map.of("integer",
            new HubSuite.Format(Set.of("min_length", "max_length", "max"), Map.of("CHARACTER", true),
                    Set.of("min_length", "max_length", "max"), Set.of("max_length"), Set.of(), Set.of(), false, true,
                    Map.of("max_length", 4L)));

    private static List<String> faults(Path dir, String refused) throws IOException {
        return caseFaults(dir, "\"input\": \"123\", \"refused\": " + refused);
    }

    /** The faults of a file of one case, of the keys after its id and format. */
    private static List<String> caseFaults(Path dir, String keys) throws IOException {
        Path file = dir.resolve("fam.json");
        Files.writeString(file, "{\"family\": \"fam\", \"about\": \"A test.\", \"cases\": [\n"
                + "{\"id\": \"fam.1\", \"format\": \"integer\", " + keys + "}\n"
                + "]}\n", StandardCharsets.US_ASCII);
        return HubSuite.read(file, FORMATS, c -> List.of(), new HashMap<>()).faults();
    }

    /** A count beside a refusal for a length alone, and always there but of a length of two units. */
    @Test
    void aCountIsHeldToItsPlace(@TempDir Path dir) throws IOException {
        String least = "\"options\": {\"min_length\": 4}, \"input\": \"123\", \"refused\": ";
        assertEquals(List.of(), caseFaults(dir, least + "{\"constraint\": \"min_length\", \"count\": 3}"));
        assertEquals(1, caseFaults(dir, least + "{\"constraint\": \"min_length\"}").size(), "a length with no count");
        String max = "\"options\": {\"max\": \"9\"}, \"input\": \"123\", \"refused\": ";
        assertEquals(List.of(), caseFaults(dir, max + "{\"constraint\": \"max\"}"));
        assertEquals(1, caseFaults(dir, max + "{\"constraint\": \"max\", \"count\": 3}").size(),
                "a count beside a bound on the value");
    }

    /**
     * A length of two units holds the text's count where the text breaks the bound, set or the default, and no count
     * where the text is within it, the value written out having broken it; a value's refusal always holds a count.
     */
    @Test
    void aLengthOfTwoUnitsHoldsTheTextsCountWhereTheTextBreaksIt(@TempDir Path dir) throws IOException {
        String set = "\"options\": {\"max_length\": 2}, \"input\": \"123\", \"refused\": ";
        assertEquals(List.of(), caseFaults(dir, set + "{\"constraint\": \"max_length\", \"count\": 3}"));
        List<String> none = caseFaults(dir, set + "{\"constraint\": \"max_length\"}");
        assertTrue(none.size() == 1 && none.get(0).contains("breaks the bound 2 of max_length, a length of two units,"
                + " and its refusal holds no count"), none.toString());
        List<String> other = caseFaults(dir, set + "{\"constraint\": \"max_length\", \"count\": 4}");
        assertTrue(other.size() == 1 && other.get(0).contains("holds the count 4"), other.toString());
        assertEquals(List.of(), faults(dir, "{\"constraint\": \"max_length\"}"));
        List<String> within = faults(dir, "{\"constraint\": \"max_length\", \"count\": 3}");
        assertTrue(within.size() == 1 && within.get(0).contains("is within the bound 4 of max_length"),
                within.toString());
        assertEquals(List.of(), caseFaults(dir, "\"input\": \"12345\", \"refused\": {\"constraint\": \"max_length\","
                + " \"count\": 5}"));
        assertEquals(1, caseFaults(dir, "\"input\": \"12345\", \"refused\": {\"constraint\": \"max_length\"}").size(),
                "a text past the default with no count");
        String value = "\"options\": {\"max_length\": 2}, \"value\": \"123\", \"refused\": ";
        assertEquals(List.of(), caseFaults(dir, value + "{\"constraint\": \"max_length\", \"count\": 3}"));
        assertEquals(1, caseFaults(dir, value + "{\"constraint\": \"max_length\"}").size(),
                "a value's refusal with no count");
    }

    /** An index counts the text's code points and its end is its length: an index past it is the case's fault. */
    @Test
    void anIndexPastTheEndOfItsTextIsAFaultOfTheCase(@TempDir Path dir) throws IOException {
        assertEquals(List.of(), faults(dir, "{\"reason\": \"CHARACTER\", \"index\": 3}"));
        List<String> past = faults(dir, "{\"reason\": \"CHARACTER\", \"index\": 4}");
        assertTrue(past.size() == 1 && past.get(0).contains("past the end of its text"), past.toString());
    }
}
