# ARMv5TEJ -> C AOT lifter (no Unicorn)
`lift.py file base [arm|thumb] [name]` emits C + sorted dispatcher table entry.
API: `lift_program(data, base, thumb, name, entries=[...])` — CFG discovery
from entry+extra entries; literal pools not decoded unless reached.
Internal branches = goto; external/indirect = return to `z230_run` dispatcher
(guest call depth does not consume host stack). SWI/coproc/BXJ -> HLE hooks.

Done: ARM DP all 16 opcodes (imm/reg/RRX shifter, carry, NZCV, conditions,
MOVS pc SPSR restore), MUL/MLA/UMULL/UMLAL/SMULL/SMLAL, CLZ, LDR/STR/B/T,
LDRH/STRH/LDRSB/LDRSH/LDRD/STRD, LDM/STM all modes+S-bit+empty list+user
SP/LR, SWP/SWPB, MRS/MSR CPSR/SPSR with SP/LR banking, B/BL/BLX/BX,
Thumb formats 1-19 incl BL/BLX pair, push/pop, hi-reg.
Missing (explicit trap exit 5/6/7, never mis-lifted): DSP QADD/SMLAxy family,
PLD, coprocessor execution (HLE), Jazelle bytecode (BXJ->HLE), ARMv6+ media.
Known limits: cross-state (ARM<->Thumb) targets return to dispatcher and need
a block entry in the other state; indirect targets inside a lifted region
resolve via switch, outside via dispatcher table; SWI fallthrough is not
CFG-discovered (literal-pool safety) — code after SWI needs its own entry if
the HLE handler resumes; FIQ r8-r12 banking not modelled (SP/LR/SPSR are).
Tests: `python3 tests/run_tests.py` (clang armv5te assembler -> lift -> gcc host).
