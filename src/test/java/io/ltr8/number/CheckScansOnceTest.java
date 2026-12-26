package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

/**
 * A check and a try read scan a text once: a refused text, a zero and a value alike are judged by one read, whose
 * refusal reports the verdict apart from the value. Held by counting the characters a check reads against those the
 * format's read of the same text reads. An integer past a {@code long} is scanned a second time, by the read that builds it.
 */
class CheckScansOnceTest {

    /** A text that counts each character read of it. */
    private static final class Counted implements CharSequence {

        private final String text;
        int reads;

        Counted(String text) {
            this.text = text;
        }

        @Override
        public int length() {
            return text.length();
        }

        @Override
        public char charAt(int index) {
            reads++;
            return text.charAt(index);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            return text.subSequence(start, end);
        }

        @Override
        public String toString() {
            return text;
        }
    }

    /** The characters {@code read} reads of {@code text}, refused or not. */
    private static int reads(String text, ToIntFunction<CharSequence> read) {
        Counted counted = new Counted(text);
        try {
            read.applyAsInt(counted);
        } catch (NumberParserException refused) {
            // A refused text is counted as one read.
        }
        return counted.reads;
    }

    private static int checks(String text, Predicate<CharSequence> check) {
        return reads(text, t -> check.test(t) ? 1 : 0);
    }

    private static final List<String> INTEGERS = List.of("0", "-0", "1", "42", "-9223372036854775808", "x", "1x", "",
            "01", "+1", "1.0", "12345678901234567");
    private static final List<String> FLOATS = List.of("0", "-0", "0.0", "-0.0", "1", "0.1", "1e5", "x", "1x", "",
            ".nan", ".inf", "1e400", "0x1p3");

    @Test
    void anIntegerFormatsCheckAndTryReadsScanATextOnce() {
        IntegerFormat format = IntegerFormat.STANDARD;
        for (String text : INTEGERS) {
            int once = reads(text, t -> (int) format.readLong(t));
            assertEquals(once, checks(text, format::isValid), "isValid " + text);
            assertEquals(once, checks(text, t -> format.tryReadLong(t).isPresent()), "tryReadLong " + text);
            assertEquals(once, checks(text, t -> format.tryReadInt(t).isPresent()), "tryReadInt " + text);
            assertEquals(once, checks(text, t -> format.tryReadByte(t).isPresent()), "tryReadByte " + text);
        }
        String past = "92233720368547758080";
        int twice = reads(past, t -> (int) format.readLong(t)) + reads(past, t -> format.readBigInteger(t).signum());
        assertEquals(twice, checks(past, format::isValid),
                "past a long, a second scan builds the BigInteger");
    }

    @Test
    void aFloatFormatsCheckAndTryReadsScanATextOnce() {
        FloatFormat format = FloatFormat.builder().allowNan(true).allowInfinity(true).allowHexFloats(true).build();
        for (String text : FLOATS) {
            int once = reads(text, t -> (int) format.readDouble(t));
            assertEquals(once, checks(text, format::isValid), "isValid " + text);
            assertEquals(once, checks(text, t -> format.tryReadDouble(t).isPresent()), "tryReadDouble " + text);
        }
    }
}
