package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;
import java.math.BigDecimal;
import java.math.BigInteger;

/**
 * Refusals for the tests that judge a kind and its figure alone: each is the refusal of all five formats, and hands
 * what it is given to three methods of the shape the refusals had before they were handed the format and the text, a
 * length as a constraint of its bound, a size as one of its bits, and any other constraint of -1.
 */
final class TestRefusals {

    private TestRefusals() {
    }

    /** A read's refusal of three methods, for every format. */
    abstract static class Reads implements
            IntegerFormat.ReadRefusal, DecimalFormat.ReadRefusal, FloatFormat.ReadRefusal, RationalFormat.ReadRefusal,
                    ComplexFormat.ReadRefusal {

        abstract RuntimeException syntax(CharSequence text, int begin, int end, Reason reason, int index);

        abstract RuntimeException constraint(CharSequence text, int begin, int end, Constraint constraint, int bound);

        abstract RuntimeException limit(CharSequence text, int begin, int end, Limit limit, long bound, int index);

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, IntegerFormat format, Reason reason,
                int index) {
            return syntax(text, from, to, reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, IntegerFormat format, Constraint constraint,
                long count, long bound) {
            return constraint(text, from, to, constraint, (int) bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, IntegerFormat format, Constraint constraint,
                BigInteger bound) {
            return constraint(text, from, to, constraint, -1);
        }

        @Override
        public RuntimeException size(CharSequence text, int from, int to, IntegerFormat format, IntegerSize size) {
            return constraint(text, from, to, Constraint.SIZE, (int) size.bits());
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, IntegerFormat format, Limit limit,
                long bound) {
            return limit(text, from, to, limit, bound, Formats.limitIndex(limit, from));
        }

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, DecimalFormat format, Reason reason,
                int index) {
            return syntax(text, from, to, reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, DecimalFormat format, Constraint constraint,
                long count, long bound) {
            return constraint(text, from, to, constraint, (int) bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, DecimalFormat format, Constraint constraint,
                BigDecimal bound) {
            return constraint(text, from, to, constraint, -1);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, DecimalFormat format, Limit limit,
                long bound) {
            return limit(text, from, to, limit, bound, Formats.limitIndex(limit, from));
        }

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, FloatFormat format, Reason reason,
                int index) {
            return syntax(text, from, to, reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, FloatFormat format, Constraint constraint,
                long count, long bound) {
            return constraint(text, from, to, constraint, (int) bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, FloatFormat format, Constraint constraint,
                double bound) {
            return constraint(text, from, to, constraint, -1);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, FloatFormat format,
                Constraint constraint) {
            return constraint(text, from, to, constraint, -1);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, FloatFormat format, Limit limit,
                long bound) {
            return limit(text, from, to, limit, bound, Formats.limitIndex(limit, from));
        }

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, RationalFormat format, Reason reason,
                int index) {
            return syntax(text, from, to, reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, RationalFormat format,
                Constraint constraint,
                long count, long bound) {
            return constraint(text, from, to, constraint, (int) bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, int from, int to, RationalFormat format, Constraint constraint,
                Rational bound) {
            return constraint(text, from, to, constraint, -1);
        }

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, ComplexFormat format, Reason reason,
                int index) {
            return syntax(text, from, to, reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, ComplexFormat format, Constraint constraint,
                long count, long bound) {
            return constraint(text, from, to, constraint, (int) bound);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, ComplexFormat format, Limit limit,
                long bound) {
            return limit(text, from, to, limit, bound, Formats.limitIndex(limit, from));
        }
    }

    /** A write's refusal of three methods, which are handed no text, for every format. */
    abstract static class Writes implements
            IntegerFormat.WriteRefusal, DecimalFormat.WriteRefusal, FloatFormat.WriteRefusal,
                    RationalFormat.WriteRefusal, ComplexFormat.WriteRefusal {

        abstract RuntimeException syntax(Reason reason, int index);

        abstract RuntimeException constraint(Constraint constraint, int bound);

        abstract RuntimeException limit(Limit limit, long bound);

        abstract RuntimeException unwritable(NumberTextException.Reason reason);

        /** Called with the text a method of a kind that takes one is handed, before it answers. */
        void handed(CharSequence text) {
        }

        @Override
        public RuntimeException syntax(CharSequence text, IntegerFormat format, Reason reason, int index) {
            handed(text);
            return syntax(reason, index);
        }

        @Override
        public RuntimeException length(IntegerFormat format, Constraint constraint, long count, long bound) {
            return constraint(constraint, (int) bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, IntegerFormat format, Constraint constraint,
                BigInteger bound) {
            handed(text);
            return constraint(constraint, -1);
        }

        @Override
        public RuntimeException size(CharSequence text, IntegerFormat format, IntegerSize size) {
            handed(text);
            return constraint(Constraint.SIZE, (int) size.bits());
        }

        @Override
        public RuntimeException syntax(CharSequence text, DecimalFormat format, Reason reason, int index) {
            handed(text);
            return syntax(reason, index);
        }

        @Override
        public RuntimeException length(DecimalFormat format, Constraint constraint, long count, long bound) {
            return constraint(constraint, (int) bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, DecimalFormat format, Constraint constraint,
                BigDecimal bound) {
            handed(text);
            return constraint(constraint, -1);
        }

        @Override
        public RuntimeException limit(CharSequence text, DecimalFormat format, Limit limit, long bound) {
            handed(text);
            return limit(limit, bound);
        }

        @Override
        public RuntimeException syntax(CharSequence text, FloatFormat format, Reason reason, int index) {
            handed(text);
            return syntax(reason, index);
        }

        @Override
        public RuntimeException length(FloatFormat format, Constraint constraint, long count, long bound) {
            return constraint(constraint, (int) bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, FloatFormat format, Constraint constraint, double bound) {
            handed(text);
            return constraint(constraint, -1);
        }

        @Override
        public RuntimeException constraint(CharSequence text, FloatFormat format, Constraint constraint) {
            handed(text);
            return constraint(constraint, -1);
        }

        @Override
        public RuntimeException unwritable(FloatFormat format, NumberTextException.Reason reason) {
            return unwritable(reason);
        }

        @Override
        public RuntimeException syntax(CharSequence text, RationalFormat format, Reason reason, int index) {
            handed(text);
            return syntax(reason, index);
        }

        @Override
        public RuntimeException length(RationalFormat format, Constraint constraint, long count, long bound) {
            return constraint(constraint, (int) bound);
        }

        @Override
        public RuntimeException bound(CharSequence text, RationalFormat format, Constraint constraint, Rational bound) {
            handed(text);
            return constraint(constraint, -1);
        }

        @Override
        public RuntimeException syntax(CharSequence text, ComplexFormat format, Reason reason, int index) {
            handed(text);
            return syntax(reason, index);
        }

        @Override
        public RuntimeException length(ComplexFormat format, Constraint constraint, long count, long bound) {
            return constraint(constraint, (int) bound);
        }

        @Override
        public RuntimeException limit(CharSequence text, ComplexFormat format, Limit limit, long bound) {
            handed(text);
            return limit(limit, bound);
        }
    }
}
