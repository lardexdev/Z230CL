#pragma once
#include <stdint.h>
/*
 * Lifter contract for guest BXJ (ARMv5TEJ Jazelle) and CP14 Jazelle regs.
 * Trivial implementation only: BXJ Rm == BX Rm (branch to the guest JVM's
 * own software fallback handler, CPSR.J stays 0); JIDR/JMCR/JOSCR RAZ/WI.
 * No bytecode is executed by the CL; MIDlets run in the separate host
 * MIDlet runtime (see ../README.md). Log every hit with guest PC.
 */
struct GuestState; /* defined by CL runtime */
void z230_bxj_trap(struct GuestState *s, uint32_t guest_pc, uint32_t rm_value);
uint32_t z230_cp14_jazelle_read(uint32_t crn, uint32_t crm, uint32_t opc2); /* returns 0 */
void z230_cp14_jazelle_write(uint32_t crn, uint32_t crm, uint32_t opc2, uint32_t v); /* ignored */
