package dev.lardex.z230cl.java;

/**
 * Emulated 2 MB Java heap budget. ART cannot cap a process heap at 2 MB, so
 * this is accounting, not enforcement: the DEX converter instruments
 * allocations (new/newarray/anewarray/multianewarray + string/array copies)
 * to charge here; exceeding the budget raises OutOfMemoryError in the MIDlet
 * thread to reproduce Z230 behaviour. Charges are approximate (object header
 * + fields, 4-byte alignment) and freed only on explicit GC accounting hooks,
 * so treat it as a compatibility knob, default ON with the Z230 limit.
 */
public final class HeapBudget {
    private final long limit;
    private long used, peak;
    public HeapBudget(long limitBytes) { this.limit = limitBytes; }

    public synchronized void charge(long bytes) {
        used += bytes;
        if (used > peak) peak = used;
        if (used > limit) throw new OutOfMemoryError(
                "Z230 Java heap budget exceeded: " + used + " > " + limit);
    }
    public synchronized void release(long bytes) { used = Math.max(0, used - bytes); }
    public synchronized long used() { return used; }
    public synchronized long peak() { return peak; }
    public long limit() { return limit; }
}
