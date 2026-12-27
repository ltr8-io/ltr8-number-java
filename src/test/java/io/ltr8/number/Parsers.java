package io.ltr8.number;

/** A parser's options again, so that a test binds its own refusals to the options another test's parser has. */
final class Parsers {

    private Parsers() {
    }

    static NumberParser.Builder builderOf(NumberParser parser) {
        NumberParser.Builder builder = NumberParser.builder(parser.grammar())
                .allowIntegralDecimals(parser.allowIntegralDecimals())
                .refuseOverflow(parser.refuseOverflow());
        parser.min().ifPresent(builder::min);
        parser.exclusiveMin().ifPresent(builder::exclusiveMin);
        parser.max().ifPresent(builder::max);
        parser.exclusiveMax().ifPresent(builder::exclusiveMax);
        parser.multipleOf().ifPresent(builder::multipleOf);
        parser.size().ifPresent(builder::size);
        return builder;
    }
}
