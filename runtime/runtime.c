#include "guest.h"
#include <string.h>

GuestBlockFn z230_dispatch(uint32_t pc, int thumb) {
  pc &= ~1u;
  /* binary search: table must be sorted by (pc,thumb) */
  size_t lo = 0, hi = z230_block_count;
  while (lo < hi) {
    size_t mid = (lo + hi) / 2;
    const GuestBlock *b = &z230_blocks[mid];
    if (b->pc < pc || (b->pc == pc && b->thumb < !!thumb)) lo = mid + 1;
    else if (b->pc > pc || (b->pc == pc && b->thumb > !!thumb)) hi = mid;
    else return b->fn;
  }
  return 0;
}
uint32_t z230_run(GuestState *s, uint32_t pc, int thumb) {
  for (;;) {
    GuestBlockFn f = z230_dispatch(pc, thumb);
    if (!f) { s->exit_reason = 4; s->r[15] = pc; return 4; }
    f(s);
    if (s->exit_reason) return s->exit_reason;
    pc = s->r[15]; thumb = (s->cpsr >> 5) & 1;
  }
}
static int in_range(GuestState *s, uint32_t a, uint32_t n) {
  return a >= s->mem_base && (uint64_t)(a - s->mem_base) + n <= s->mem_size;
}
uint8_t z230_read8(GuestState *s, uint32_t a) {
  if (!in_range(s, a, 1)) { s->exit_reason = 2; return 0; }
  return s->mem[a - s->mem_base];
}
uint16_t z230_read16(GuestState *s, uint32_t a) {
  if (!in_range(s, a & ~1u, 2)) { s->exit_reason = 2; return 0; }
  uint16_t v; memcpy(&v, s->mem + ((a & ~1u) - s->mem_base), 2); return v;
}
uint32_t z230_read32(GuestState *s, uint32_t a) {
  if (!in_range(s, a & ~3u, 4)) { s->exit_reason = 2; return 0; }
  uint32_t v; memcpy(&v, s->mem + ((a & ~3u) - s->mem_base), 4); return v;
}
void z230_write8(GuestState *s, uint32_t a, uint8_t v) {
  if (!in_range(s, a, 1)) { s->exit_reason = 3; return; }
  s->mem[a - s->mem_base] = v;
}
void z230_write16(GuestState *s, uint32_t a, uint16_t v) {
  if (!in_range(s, a & ~1u, 2)) { s->exit_reason = 3; return; }
  memcpy(s->mem + ((a & ~1u) - s->mem_base), &v, 2);
}
void z230_write32(GuestState *s, uint32_t a, uint32_t v) {
  if (!in_range(s, a & ~3u, 4)) { s->exit_reason = 3; return; }
  memcpy(s->mem + ((a & ~3u) - s->mem_base), &v, 4);
}
void z230_hle_swi(GuestState *s, uint32_t imm) { s->hle_arg = imm; s->exit_reason = 1; }
void z230_hle_coproc(GuestState *s, uint32_t enc) { s->hle_arg = enc; s->exit_reason = 6; }
void z230_hle_bxj(GuestState *s, uint32_t t) { s->hle_arg = t; s->exit_reason = 7; }

int z230_mode_slot(uint32_t cpsr) {
  switch (cpsr & 0x1fu) {
    case 0x11: return 1; /* FIQ */
    case 0x12: return 2; /* IRQ */
    case 0x13: return 3; /* SVC */
    case 0x17: return 4; /* ABT */
    case 0x1b: return 5; /* UND */
    default:   return 0; /* USR/SYS/other */
  }
}
void z230_set_cpsr(GuestState *s, uint32_t value, uint32_t mask) {
  uint32_t old = s->cpsr;
  uint32_t nw = (old & ~mask) | (value & mask);
  int os = z230_mode_slot(old), ns = z230_mode_slot(nw);
  if (os != ns) {
    s->bank_sp[os] = s->r[13]; s->bank_lr[os] = s->r[14];
    s->r[13] = s->bank_sp[ns]; s->r[14] = s->bank_lr[ns];
  }
  s->cpsr = nw;
}
uint32_t z230_get_spsr(GuestState *s) {
  int slot = z230_mode_slot(s->cpsr);
  return slot ? s->spsr[slot] : s->cpsr; /* usr: unpredictable, return CPSR */
}
void z230_set_spsr(GuestState *s, uint32_t value, uint32_t mask) {
  int slot = z230_mode_slot(s->cpsr);
  if (slot) s->spsr[slot] = (s->spsr[slot] & ~mask) | (value & mask);
}
