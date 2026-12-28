package io.ltr8.number;

/**
 * {@link NumberRefusal#throwing()}, by which the library's exceptions' constructors stay out of the public surface: a
 * caller wanting them passes this refusal.
 */
final class ThrowingRefusal implements NumberRefusal<Object> {

    static final ThrowingRefusal INSTANCE = new ThrowingRefusal();

    private ThrowingRefusal() {
    }

    @Override
    public Object syntax(CharSequence text, int begin, int end, NumberSyntaxException.Reason reason, int index) {
        throw new NumberSyntaxException(reason, index);
    }

    @Override
    public Object constraint(CharSequence text, int begin, int end, NumberConstraintException.Constraint constraint,
                             int bound) {
        if (constraint != NumberConstraintException.Constraint.MIN_LENGTH
                && constraint != NumberConstraintException.Constraint.MAX_LENGTH) {
            throw new NumberConstraintException(constraint, bound);
        }
        // As a format's reading refusal counts: a MAX_LENGTH of a text within the bound is of an integer written out.
        // No read hands this refusal one today, and the branch is kept so that none is counted wrong once one does:
        // as soon as a narrowing refusal (Formats.narrowing, narrowingUnsigned) wraps a read that refuses the digits
        // written out. ThrowingRefusalTest holds it.
        long count = Formats.codePoints(text, begin, end);
        throw new NumberConstraintException(constraint,
                constraint == NumberConstraintException.Constraint.MAX_LENGTH && count <= bound ? -1 : count, bound);
    }

    @Override
    public Object size(CharSequence text, int begin, int end, IntegerSize size) {
        throw new NumberConstraintException(size);
    }

    @Override
    public Object limit(CharSequence text, int begin, int end, NumberLimitException.Limit limit, long bound,
                        int index) {
        throw new NumberLimitException(limit, bound, index);
    }
}
