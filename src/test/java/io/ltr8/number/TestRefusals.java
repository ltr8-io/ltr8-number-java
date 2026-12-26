package io.ltr8.number;

import io.ltr8.number.NumberConstraintException.Constraint;
import io.ltr8.number.NumberLimitException.Limit;
import io.ltr8.number.NumberSyntaxException.Reason;

/**
 * Refusals for the tests that judge a kind and its figure alone: each hands what it is given to three methods of the
 * shape the refusals had before they were handed the format and the value, a length as a constraint of its bound and
 * any other constraint of -1.
 */
final class TestRefusals {

    private TestRefusals() {
    }

    /** A read's refusal of three methods. */
    abstract static class Reads implements ReadRefusal {

        abstract RuntimeException syntax(CharSequence text, int begin, int end, Reason reason, int index);

        abstract RuntimeException constraint(CharSequence text, int begin, int end, Constraint constraint, int bound);

        abstract RuntimeException limit(CharSequence text, int begin, int end, Limit limit, long bound, int index);

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, NumberFormat format, Reason reason,
                int index) {
            return syntax(text, from, to, reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, NumberFormat format, Constraint constraint,
                long count, long bound) {
            return constraint(text, from, to, constraint, (int) bound);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, NumberFormat format,
                Constraint constraint) {
            return constraint(text, from, to, constraint, -1);
        }

        @Override
        public RuntimeException limit(CharSequence text, int from, int to, NumberFormat format, Limit limit, long bound,
                int index) {
            return limit(text, from, to, limit, bound, index);
        }
    }

    /** A write's refusal of three methods, which are handed no value. */
    abstract static class Writes implements WriteRefusal {

        abstract RuntimeException syntax(Reason reason, int index);

        abstract RuntimeException constraint(Constraint constraint, int bound);

        abstract RuntimeException limit(Limit limit, long bound);

        @Override
        public RuntimeException syntax(long value, NumberFormat format, Reason reason, int index) {
            return syntax(reason, index);
        }

        @Override
        public RuntimeException syntax(double value, NumberFormat format, Reason reason, int index) {
            return syntax(reason, index);
        }

        @Override
        public RuntimeException syntax(Number value, NumberFormat format, Reason reason, int index) {
            return syntax(reason, index);
        }

        @Override
        public RuntimeException syntax(long first, long second, NumberFormat format, Reason reason, int index) {
            return syntax(reason, index);
        }

        @Override
        public RuntimeException syntax(Number first, Number second, NumberFormat format, Reason reason, int index) {
            return syntax(reason, index);
        }

        @Override
        public RuntimeException syntax(CharSequence text, NumberFormat format, Reason reason, int index) {
            return syntax(reason, index);
        }

        @Override
        public RuntimeException length(long value, NumberFormat format, Constraint constraint, long count, long bound) {
            return constraint(constraint, (int) bound);
        }

        @Override
        public RuntimeException length(double value, NumberFormat format, Constraint constraint, long count,
                long bound) {
            return constraint(constraint, (int) bound);
        }

        @Override
        public RuntimeException length(Number value, NumberFormat format, Constraint constraint, long count,
                long bound) {
            return constraint(constraint, (int) bound);
        }

        @Override
        public RuntimeException length(long first, long second, NumberFormat format, Constraint constraint, long count,
                long bound) {
            return constraint(constraint, (int) bound);
        }

        @Override
        public RuntimeException length(Number first, Number second, NumberFormat format, Constraint constraint, long count,
                long bound) {
            return constraint(constraint, (int) bound);
        }

        @Override
        public RuntimeException length(CharSequence text, NumberFormat format, Constraint constraint, long count,
                long bound) {
            return constraint(constraint, (int) bound);
        }

        @Override
        public RuntimeException constraint(long value, NumberFormat format, Constraint constraint) {
            return constraint(constraint, -1);
        }

        @Override
        public RuntimeException constraint(double value, NumberFormat format, Constraint constraint) {
            return constraint(constraint, -1);
        }

        @Override
        public RuntimeException constraint(Number value, NumberFormat format, Constraint constraint) {
            return constraint(constraint, -1);
        }

        @Override
        public RuntimeException constraint(long first, long second, NumberFormat format, Constraint constraint) {
            return constraint(constraint, -1);
        }

        @Override
        public RuntimeException constraint(Number first, Number second, NumberFormat format, Constraint constraint) {
            return constraint(constraint, -1);
        }

        @Override
        public RuntimeException constraint(CharSequence text, NumberFormat format, Constraint constraint) {
            return constraint(constraint, -1);
        }

        @Override
        public RuntimeException limit(double value, NumberFormat format, Limit limit, long bound, int index) {
            return limit(limit, bound);
        }

        @Override
        public RuntimeException limit(Number value, NumberFormat format, Limit limit, long bound, int index) {
            return limit(limit, bound);
        }

        @Override
        public RuntimeException limit(Number first, Number second, NumberFormat format, Limit limit, long bound, int index) {
            return limit(limit, bound);
        }

        @Override
        public RuntimeException limit(CharSequence text, NumberFormat format, Limit limit, long bound, int index) {
            return limit(limit, bound);
        }
    }
}
