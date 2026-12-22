package io.ltr8.number;

import java.util.ArrayList;
import java.util.List;

/**
 * Grammars the library does not name, which the tests' oracles read. Each has the greatest bound on a text's length
 * there is, as no oracle has one: {@link LengthBoundTest} holds the bound.
 */
final class TestGrammars {

    static final NumberGrammar ALL_ON = NumberGrammar.builder()
            .allowPlusSign(true)
            .allowLeadingPoint(true)
            .allowSeparators(true)
            .allowRadixPrefixes(true)
            .allowSpecialValues(true)
            .maxLength(1_024)
            .build();

    /** {@link NumberGrammar#JSON} but for its bound. */
    static final NumberGrammar JSON = NumberGrammar.builder().maxLength(1_024).build();

    private TestGrammars() {
    }

    /**
     * The 32 grammars of the five switches released first, grammar {@code g} having switch {@code b} on where bit
     * {@code b} of {@code g} is set, and leading zeros and the exponent as {@link NumberGrammar#JSON} has them.
     */
    static List<NumberGrammar> all() {
        List<NumberGrammar> all = new ArrayList<>();
        for (int g = 0; g < 32; g++) {
            all.add(NumberGrammar.builder()
                    .allowPlusSign((g & 1) != 0)
                    .allowLeadingPoint((g & 2) != 0)
                    .allowSeparators((g & 4) != 0)
                    .allowRadixPrefixes((g & 8) != 0)
                    .allowSpecialValues((g & 16) != 0)
                    .maxLength(1_024)
                    .build());
        }
        return all;
    }

    /**
     * The 128 grammars of the seven switches, as {@link #all} orders them and with bit 5 for
     * {@code allowLeadingZeros} and bit 6 for {@code refuseExponent}.
     */
    static List<NumberGrammar> allSeven() {
        List<NumberGrammar> all = new ArrayList<>();
        for (int g = 0; g < 128; g++) {
            all.add(NumberGrammar.builder()
                    .allowPlusSign((g & 1) != 0)
                    .allowLeadingPoint((g & 2) != 0)
                    .allowSeparators((g & 4) != 0)
                    .allowRadixPrefixes((g & 8) != 0)
                    .allowSpecialValues((g & 16) != 0)
                    .allowLeadingZeros((g & 32) != 0)
                    .refuseExponent((g & 64) != 0)
                    .maxLength(1_024)
                    .build());
        }
        return all;
    }

    /** The switches {@code grammar} has on, for a failure's message. */
    static String describe(NumberGrammar grammar) {
        return "[" + (grammar.plusSign ? " plusSign" : "") + (grammar.leadingPoint ? " leadingPoint" : "")
                + (grammar.separators ? " separators" : "") + (grammar.radixPrefixes ? " radixPrefixes" : "")
                + (grammar.specialValues ? " specialValues" : "") + (grammar.leadingZeros ? " leadingZeros" : "")
                + (grammar.exponentRefused ? " exponentRefused" : "") + " ]";
    }
}
