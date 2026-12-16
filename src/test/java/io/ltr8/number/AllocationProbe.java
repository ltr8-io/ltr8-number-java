package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;

/**
 * The bytes a call allocates on the calling thread, from HotSpot's per-thread counter, which counts every byte the
 * thread's allocator hands out whether or not it outlives the call. The technique of the allocation harness this
 * library was built beside, copied rather than depended on, so that the library's claims travel with it.
 *
 * <p><b>Run in the interpreter</b> ({@code -Xint}, the build's {@code parseAllocation} task), which allocates
 * exactly what the bytecode does, the same on every run. Compiled code only allocates less: C2 removes an object it
 * proves unneeded, at one call site and not another, so a compiled figure moves with what was inlined. Every
 * assertion here therefore holds under the JIT too, against smaller figures. The first calls are not counted: they
 * link the call sites and initialise the classes, once per JVM.
 *
 * <p><b>Beyond the value</b> is a difference: the bytes of the call less the bytes of building the same value
 * directly, by its constructor or factory over fresh copies of the same strings, measured the same way. What is left
 * is what the call allocates and drops.
 *
 * <p>Each figure is a ceiling, and a call fails only by allocating more: a figure guards against a regression, and a
 * JDK that allocates less has made none. A call held to allocate nothing, or nothing beyond the calls it is made of,
 * is held to zero. The figures are of one object layout, which the build's {@code parseAllocation} task sets.
 */
final class AllocationProbe {

    /** Keeps each call's result reachable to the end of the loop, so nothing measured is optimised away. */
    static volatile Object sink;

    /** The same for a {@code long} or {@code double} read, which a boxing {@link #sink} would charge for the box. */
    static volatile long longSink;
    static volatile double doubleSink;
    static volatile float floatSink;

    private static final int WARM_UP = 200;
    private static final int ITERATIONS = 1_000;

    private AllocationProbe() {
    }

    static boolean supported() {
        return ManagementFactory.getThreadMXBean() instanceof ThreadMXBean bean && bean.isThreadAllocatedMemoryEnabled();
    }

    /** Bytes per call of {@code work}, net of the loop's own: an empty run of the same shape is subtracted. */
    static long bytesPerCall(Runnable work) {
        Runnable empty = () -> sink = null;
        for (int i = 0; i < WARM_UP; i++) {
            work.run();
            empty.run();
        }
        long overhead = allocatedBy(empty);
        long measured = allocatedBy(work);
        sink = null;
        return Math.round(Math.max(0, measured - overhead) / (double) ITERATIONS);
    }

    private static long allocatedBy(Runnable work) {
        ThreadMXBean bean = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long before = bean.getCurrentThreadAllocatedBytes();
        for (int i = 0; i < ITERATIONS; i++) {
            work.run();
        }
        return bean.getCurrentThreadAllocatedBytes() - before;
    }

    /** The frames on the calling thread's stack: a thrown refusal's stack trace grows with it. */
    static int stackDepth() {
        return StackWalker.getInstance().walk(frames -> (int) frames.count());
    }

    /**
     * The frames below a thrown refusal's call: the test runner's own stack is under them, and differs with its
     * version, so the frames are made up to this many and the stack trace is the same size on every runner.
     */
    static final int CALLER_DEPTH = 100;

    private static long fromDepth(int depth, java.util.function.LongSupplier measure) {
        int below = stackDepth();
        assertTrue(below < depth, "the runner's stack is " + below + " frames deep, past " + depth);
        return below + 1 == depth ? measure.getAsLong() : fromDepth(depth, measure);
    }

    /** The claims of one test, each measured, printed and asserted as it is made. */
    static final class Ledger {

        /** Prints the heading the rows that follow are read under. */
        Ledger(String title) {
            System.out.printf("%s (JDK %s, %s, %s)%n%-72s %6s %6s %6s%n", title, Runtime.version(),
                    System.getProperty("java.vm.name"), System.getProperty("java.vm.info"), "entry point and input",
                    "total", "built", "beyond");
        }

        /** A successful call that allocates its value and nothing else. */
        void noneBeyond(String entry, Runnable call, Runnable value) {
            long beyond = beyond(entry, call, value);
            assertEquals(0, beyond, entry + " allocated " + beyond + " bytes beyond its value");
        }

        /**
         * A call that allocates exactly what {@code built}, the calls it is made of, does: the claim of a read whose
         * cost is the JDK's, which another JDK changes for both.
         */
        void sameAs(String entry, Runnable call, Runnable built) {
            long beyond = beyond(entry, call, built);
            assertEquals(0, beyond, entry + " allocated " + beyond + " bytes beyond the calls it is made of");
        }

        /** A call that returns no value, or refuses without throwing, and allocates nothing. */
        void none(String entry, Runnable call) {
            long total = total(entry, call);
            assertEquals(0, total, entry + " allocated " + total + " bytes");
        }

        /**
         * A throwing form's refusal, at most {@code ceiling} bytes: the exception, its message and its stack trace,
         * the last growing with the caller's stack, which is {@link AllocationProbe#CALLER_DEPTH} frames deep. The row
         * reports the depth of the frame that calls the entry point, taken on the first call, which is not counted.
         */
        void throwsAtMost(String entry, Class<? extends RuntimeException> refusal, Runnable call, long ceiling) {
            assertThrows(refusal, call::run, entry);
            int[] callerDepth = new int[1];
            Runnable caught = () -> {
                if (callerDepth[0] == 0) {
                    callerDepth[0] = stackDepth() + 1;
                }
                try {
                    call.run();
                } catch (RuntimeException e) {
                    sink = e;
                }
            };
            long total = fromDepth(CALLER_DEPTH, () -> bytesPerCall(caught));
            System.out.printf("%-72s %6d %6s %6d%n", entry + " [caller " + callerDepth[0] + " frames deep]", total,
                    "-", total);
            assertAtMost(ceiling, total, entry + ": bytes");
        }

        private long beyond(String entry, Runnable call, Runnable value) {
            long total = bytesPerCall(call);
            long own = bytesPerCall(value);
            System.out.printf("%-72s %6d %6d %6d%n", entry, total, own, total - own);
            return total - own;
        }

        private long total(String entry, Runnable call) {
            long total = bytesPerCall(call);
            System.out.printf("%-72s %6d %6s %6d%n", entry, total, "-", total);
            return total;
        }

        private static void assertAtMost(long ceiling, long measured, String what) {
            assertTrue(measured <= ceiling, what + ": " + measured + ", more than " + ceiling);
        }
    }
}
