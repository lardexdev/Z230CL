#pragma once
#include <stdint.h>
#include <stddef.h>
/* Guest state. r[15] is next-PC bookkeeping maintained by generated code;
   operand reads of PC use architecturally correct addr+8 (ARM) / addr+4 (Thumb). */
typedef struct GuestState {
  uint32_t r[16];
  uint32_t cpsr;
  uint64_t cycles;
  uint32_t exit_reason; /*0 run,1 SWI/HLE stop,2 read fault,3 write fault,
                          4 dispatch miss,5 undefined,6 coproc,7 BXJ/Java*/
  uint8_t *mem; size_t mem_size; uint32_t mem_base;
  /* SPSR per mode slot: 0=usr/sys,1=fiq,2=irq,3=svc,4=abt,5=und */
  uint32_t spsr[6];
  uint32_t bank_sp[6], bank_lr[6]; /* inactive modes' r13/r14 */
  uint32_t hle_arg;                /* last SWI/coproc/BXJ encoding or imm */
} GuestState;
typedef void (*GuestBlockFn)(GuestState*);
typedef struct GuestBlock { uint32_t pc; uint8_t thumb; GuestBlockFn fn; } GuestBlock;
extern const GuestBlock z230_blocks[]; extern const size_t z230_block_count;
GuestBlockFn z230_dispatch(uint32_t pc, int thumb);
/* Run dispatcher loop from pc until exit_reason or no block. Returns exit_reason. */
uint32_t z230_run(GuestState *s, uint32_t pc, int thumb);

uint8_t  z230_read8 (GuestState*, uint32_t addr);
uint16_t z230_read16(GuestState*, uint32_t addr);
uint32_t z230_read32(GuestState*, uint32_t addr);
void z230_write8 (GuestState*, uint32_t addr, uint8_t v);
void z230_write16(GuestState*, uint32_t addr, uint16_t v);
void z230_write32(GuestState*, uint32_t addr, uint32_t v);

void z230_hle_swi(GuestState*, uint32_t imm);
void z230_hle_coproc(GuestState*, uint32_t encoding);
void z230_hle_bxj(GuestState*, uint32_t target);
/* CPSR write with mode banking of SP/LR. mask = byte fields to update. */
void z230_set_cpsr(GuestState*, uint32_t value, uint32_t mask);
uint32_t z230_get_spsr(GuestState*);
void z230_set_spsr(GuestState*, uint32_t value, uint32_t mask);
int z230_mode_slot(uint32_t cpsr);
