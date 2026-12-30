package dev.lardex.z230cl.java;

/**
 * Guest BXJ / Jazelle boundary for the ARMv5TEJ -> AArch64 lifter.
 *
 * Decision: implement the architecturally defined "trivial" Jazelle
 * implementation only. CP14 JIDR/JMCR/JOSCR read as zero, writes ignored;
 * BXJ Rm behaves as a plain branch to Rm (the software-fallback handler the
 * guest JVM itself supplies) with CPSR.J kept clear. AArch64 has no BXJ and
 * the real Jazelle DBX register/stack ABI is undocumented and licence-gated,
 * so hardware bytecode execution is neither possible nor needed: MIDlets run
 * in the separate host runtime, not in the translated Samsung JVM.
 * Every BXJ hit is logged with guest PC so we learn whether the Samsung JVM
 * is ever reached; if it is, its own software interpreter path is what runs
 * (translated), and its native calls land in the REX/Samsung HLE shim.
 */
public final class BxjTrap {
    public enum Action { BRANCH_TO_FALLBACK, LOG_AND_BRANCH }

    private BxjTrap() {}

    /** Lifter emits this check; Rm value is the fallback handler guest address. */
    public static Action onBxj(int guestPc, int rmValue, HostBridge host) {
        host.log("BXJ", String.format("guest PC=%08x fallback=%08x (trivial Jazelle)", guestPc, rmValue));
        return Action.LOG_AND_BRANCH;
    }

    /** CP14 Jazelle registers: read-as-zero. */
    public static int readCp14Jazelle(int crn, int crm, int opc2) { return 0; }
    /** Writes ignored. */
    public static void writeCp14Jazelle(int crn, int crm, int opc2, int value) { }
}
