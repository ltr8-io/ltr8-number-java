package io.ltr8.number;

/**
 * A refusal of a read or of a write, of one of three kinds, each told by what its receiver must do: a
 * {@link NumberSyntaxException} where the text is no number the read takes, and the text must change; a
 * {@link NumberConstraintException} where an option refuses the text's length or the value, and the caller may move
 * the option; and a
 * {@link NumberLimitException} where the value is past what the read's target holds, and no option moves it, so the
 * value must be stored another way. A caller catches this one type and switches over it with no {@code default},
 * which the compiler checks covers the three, or catches the {@code IllegalArgumentException} it extends.
 *
 * <p>A new kind, a new permitted subclass, is a change a caller sees: it breaks a switch that has no {@code default}.
 * Refusals are not meant to be serialized; no serialized form is kept between versions.
 */
public sealed abstract class NumberParserException extends IllegalArgumentException
        permits NumberSyntaxException, NumberConstraintException, NumberLimitException {

    NumberParserException(String message) {
        super(message);
    }
}
