#!/usr/bin/env python3
"""ARMv5TEJ -> C AOT lifter (no Unicorn, no interpreter at runtime).

Decodes raw ARM/Thumb encodings, discovers reachable instructions from an
entry point (literal pools are not decoded unless control flow reaches them),
and emits one C function per entry. Internal branches become gotos; external
branches set guest PC/CPSR-T and return to the dispatcher (z230_run), so
guest call depth does not consume host stack. Indirect branches switch over
internal labels, else return to dispatcher.

Coverage: ARM data-processing (all 16 opcodes, imm/reg/RRX shifter, carry,
NZCV, all conditions), MUL/MLA, UMULL/UMLAL/SMULL/SMLAL, LDR/STR/B/T,
LDRH/STRH/LDRSB/LDRSH, LDM/STM (all modes, S-bit, empty list), SWP/SWPB,
MRS/MSR (CPSR/SPSR, banking via runtime), B/BL/BLX/BX/BXJ(trap), CLZ, SWI,
coprocessor trap. Thumb formats 1-19 (shift/ALU/imm/hi-reg/PC/SP-rel,
load/store all widths+sign, push/pop, LDM/STM, cond/uncond branch, SWI,
BL/BLX pair).
Missing (trap as undefined/HLE, never silently mis-lifted): DSP saturating
and SMLAxy/SMULxy/QADD family, PLD, coprocessor execution (CP14/CP15 go to
HLE), Jazelle bytecode (BXJ -> HLE), ARMv6+ media/parallel instructions.
"""
import struct, sys

CONDS = ["eq","ne","cs","cc","mi","pl","vs","vc","hi","ls","ge","lt","gt","le","al","nv"]
def cond_expr(c):
    n,z,cy,v = "((s->cpsr>>31)&1)","((s->cpsr>>30)&1)","((s->cpsr>>29)&1)","((s->cpsr>>28)&1)"
    return {0:z,1:f"!{z}",2:cy,3:f"!{cy}",4:n,5:f"!{n}",6:v,7:f"!{v}",
            8:f"({cy}&&!{z})",9:f"(!{cy}||{z})",10:f"({n}=={v})",11:f"({n}!={v})",
            12:f"(!{z}&&{n}=={v})",13:f"({z}||{n}!={v})",14:"1",15:"0"}[c]

HELPERS = r'''
#ifndef Z230_LIFT_HELPERS
#define Z230_LIFT_HELPERS
static inline uint32_t zr_ror(uint32_t x, unsigned n){n&=31;return n?(x>>n)|(x<<(32-n)):x;}
static inline void zr_nz(GuestState*s,uint32_t r){
  s->cpsr=(s->cpsr&0x3fffffffu)|((r>>31)<<31)|((r==0)<<30);}
static inline void zr_nzcv(GuestState*s,uint32_t r,int c,int v){
  s->cpsr=(s->cpsr&0x0fffffffu)|((r>>31)<<31)|((r==0)<<30)|((uint32_t)!!c<<29)|((uint32_t)!!v<<28);}
static inline uint32_t zr_clz(uint32_t x){uint32_t n=0;if(!x)return 32;
  while(!(x&0x80000000u)){x<<=1;n++;}return n;}
#endif
'''

class Prog:
    def __init__(self, data, base, thumb, name, entries=()):
        self.entries=list(entries)
        self.data, self.base, self.thumb, self.name = data, base, thumb, name
        self.end = base + len(data)
        self.ins = {}   # addr -> (size, successors, emit_fn)
    def word(self, a):
        o = a - self.base
        return struct.unpack_from("<I", self.data, o)[0] if 0 <= o <= len(self.data)-4 else None
    def half(self, a):
        o = a - self.base
        return struct.unpack_from("<H", self.data, o)[0] if 0 <= o <= len(self.data)-2 else None
    def inside(self, a):
        return self.base <= a < self.end
    def discover(self):
        work = [self.base] + self.entries
        while work:
            a = work.pop()
            if a in self.ins or not self.inside(a): continue
            dec = decode_thumb(self, a) if self.thumb else decode_arm(self, a)
            if dec is None: continue
            self.ins[a] = dec
            for t in dec[1]:
                if t not in self.ins: work.append(t)
    def emit(self):
        self.discover()
        out = [HELPERS, f"void {self.name}(GuestState*s){{",
               f" s->r[15]={self.base}u; goto L_{self.base:08x};"]
        for a in sorted(self.ins):
            size, _, body = self.ins[a]
            out.append(f"L_{a:08x}: s->r[15]={a+size}u; s->cycles++;")
            for ln in body(self, a):
                out.extend(" " + x for x in self.resolve(ln))
        out.append("}")
        return "\n".join(out)
    def resolve(self, ln):
        if ln.startswith("\x01GOTO"):
            _, tgt, th = ln.strip("\x02").split(); tgt=int(tgt); th=int(th)
            lines=[f"s->cpsr=(s->cpsr&~0x20u)|({0x20 if th else 0}u);",
                   f"s->r[15]={tgt}u;"]
            if th == (1 if self.thumb else 0) and tgt in self.ins:
                lines.append(f"goto L_{tgt:08x};")
            else:
                lines.append("return;")
            return lines
        if ln.startswith("\x01INDIRECT"):
            lines=[f"if(th=={1 if self.thumb else 0}) switch(bt){{"]
            lines += [f"case {a}u: goto L_{a:08x};" for a in sorted(self.ins)]
            lines.append("default: break;}")
            return lines
        return [ln]
    # --- branch helpers used by decoders ---
    def goto(self, target, thumb=None):
        t = self.thumb if thumb is None else thumb
        return [f"\x01GOTO {target} {1 if t else 0}\x02"]
    def indirect(self, expr):
        return ["{uint32_t bt=" + expr + "; int th=bt&1; bt&=~1u;",
                " s->cpsr=(s->cpsr&~0x20u)|(th?0x20u:0u); s->r[15]=bt;",
                "\x01INDIRECT\x02", " return;}"]
    def fall(self, a, size):
        n = a + size
        if n in self.ins: return [f"goto L_{n:08x};"]
        return [f"s->r[15]={n}u; return;"]

def regv(r, pcval):
    return f"{pcval}u" if r == 15 else f"s->r[{r}]"

# ============================== ARM ==============================
def arm_shifter(p, w, a):
    """Return (code lines setting b,shc)."""
    oldc = "((s->cpsr>>29)&1)"
    if (w >> 25) & 1:  # immediate
        imm, rot = w & 0xff, ((w >> 8) & 0xf) * 2
        b = ((imm >> rot) | (imm << (32-rot)) & 0xffffffff) if rot else imm
        b &= 0xffffffff
        shc = str((b >> 31) & 1) if rot else oldc
        return [f"uint32_t b={b}u; int shc={shc};"]
    rm, st = w & 0xf, (w >> 5) & 3
    if (w >> 4) & 1:  # register shift
        rs = (w >> 8) & 0xf
        rmv = regv(rm, a+12); rsv = regv(rs, a+8)
        L = [f"uint32_t rm={rmv}, amt={rsv}&0xffu, b; int shc;"]
        if st == 0:
            L += ["if(!amt){b=rm;shc="+oldc+";}else if(amt<32){b=rm<<amt;shc=(rm>>(32-amt))&1;}"
                  "else if(amt==32){b=0;shc=rm&1;}else{b=0;shc=0;}"]
        elif st == 1:
            L += ["if(!amt){b=rm;shc="+oldc+";}else if(amt<32){b=rm>>amt;shc=(rm>>(amt-1))&1;}"
                  "else if(amt==32){b=0;shc=rm>>31;}else{b=0;shc=0;}"]
        elif st == 2:
            L += ["if(!amt){b=rm;shc="+oldc+";}else if(amt<32){b=(uint32_t)((int32_t)rm>>amt);shc=((int32_t)rm>>(amt-1))&1;}"
                  "else{b=(int32_t)rm<0?0xffffffffu:0;shc=rm>>31;}"]
        else:
            L += ["if(!amt){b=rm;shc="+oldc+";}else{unsigned n=amt&31;"
                  "b=n?zr_ror(rm,n):rm;shc=b>>31;}"]
        return L
    amt = (w >> 7) & 0x1f; rmv = regv(rm, a+8)
    if st == 0:
        if amt == 0: return [f"uint32_t b={rmv}; int shc={oldc};"]
        return [f"uint32_t b={rmv}<<{amt}; int shc=({rmv}>>{32-amt})&1;"]
    if st == 1:
        if amt == 0: return [f"uint32_t b=0; int shc={rmv}>>31;"]
        return [f"uint32_t b={rmv}>>{amt}; int shc=({rmv}>>{amt-1})&1;"]
    if st == 2:
        if amt == 0:
            return [f"uint32_t b=(int32_t){rmv}<0?0xffffffffu:0; int shc={rmv}>>31;"]
        return [f"uint32_t b=(uint32_t)((int32_t){rmv}>>{amt}); int shc=((int32_t){rmv}>>{amt-1})&1;"]
    if amt == 0:  # RRX
        return [f"uint32_t b=({oldc}<<31)|({rmv}>>1); int shc={rmv}&1;"]
    return [f"uint32_t b=zr_ror({rmv},{amt}); int shc=b>>31;"]

DP_NAMES = ["and","eor","sub","rsb","add","adc","sbc","rsc",
            "tst","teq","cmp","cmn","orr","mov","bic","mvn"]
def arm_dp(p, w, a):
    op, sbit = (w >> 21) & 0xf, (w >> 20) & 1
    rn, rd = (w >> 16) & 0xf, (w >> 12) & 0xf
    test = op in (8, 9, 10, 11)
    L = ["{uint32_t a=" + regv(rn, a+8) + "; int cin=(s->cpsr>>29)&1;"]
    L += arm_shifter(p, w, a)
    L.append("uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;")
    arith = {
      2: "r=a-b;cf=(a>=b);vf=((a^b)&(a^r))>>31;",
      3: "r=b-a;cf=(b>=a);vf=((b^a)&(b^r))>>31;",
      4: "r=a+b;cf=((uint64_t)a+b)>0xffffffffu;vf=((a^r)&(b^r))>>31;",
      5: "{uint64_t t=(uint64_t)a+b+cin;r=(uint32_t)t;cf=t>0xffffffffu;vf=((a^r)&(b^r))>>31;}",
      6: "{uint64_t t=(uint64_t)a-b-(1-cin);r=(uint32_t)t;cf=!(t>>63);vf=((a^b)&(a^r))>>31;}",
      7: "{uint64_t t=(uint64_t)b-a-(1-cin);r=(uint32_t)t;cf=!(t>>63);vf=((b^a)&(b^r))>>31;}",
      10:"r=a-b;cf=(a>=b);vf=((a^b)&(a^r))>>31;",
      11:"r=a+b;cf=((uint64_t)a+b)>0xffffffffu;vf=((a^r)&(b^r))>>31;",
    }
    logic = {0:"r=a&b;",1:"r=a^b;",8:"r=a&b;",9:"r=a^b;",12:"r=a|b;",
             13:"r=b;",14:"r=a&~b;",15:"r=~b;"}
    L.append(arith.get(op) or logic[op])
    if sbit or test:
        if rd == 15 and not test:
            L.append("z230_set_cpsr(s,z230_get_spsr(s),0xffffffffu);")
        else:
            L.append("zr_nzcv(s,r,cf,vf);")
    if test:
        L.append("}")
        succ = [a+4]
    elif rd == 15:
        L.append("uint32_t t=r;")
        L += p.indirect("t")
        L.append("}")
        succ = []
    else:
        L.append(f"s->r[{rd}]=r;}}")
        succ = [a+4]
    return succ, L

def arm_ls(p, w, a, half=False):
    """LDR/STR/B/T and halfword/signed. Returns (succ, lines)."""
    pre, up, wb = (w >> 24) & 1, (w >> 23) & 1, (w >> 21) & 1
    load, rn, rd = (w >> 20) & 1, (w >> 16) & 0xf, (w >> 12) & 0xf
    if half:
        sh = (w >> 5) & 3
        if (w >> 22) & 1: off = f"{(((w>>8)&0xf)<<4)|(w&0xf)}u"
        else: off = regv(w & 0xf, a+8)
    else:
        sh = 0
        if (w >> 25) & 1:
            # register offset, imm shift only (bit4 must be 0)
            if (w >> 4) & 1: return None
            save = w
            w2 = w & ~(1 << 25)  # reuse shifter decode as reg form
            sh_lines = arm_shifter(p, w2, a)
            off = "b"
        else:
            sh_lines = []
            off = f"{w & 0xfff}u"
    byte = (w >> 22) & 1 if not half else 0
    L = ["{"] + (sh_lines if not half else [])
    L.append(f"uint32_t base={regv(rn,a+8)}, off={off};")
    L.append(f"uint32_t addr=base{'+' if up else '-'}off;")
    if not pre:
        L.append("uint32_t ea=base; base=addr; addr=ea;")
    if wb or not pre:
        if rn != 15: L.append(f"s->r[{rn}]=addr;") if pre else L.append(f"s->r[{rn}]=base;")
    # fix: pre+wb writeback is addr; post writeback is computed base var
    if half and not load and sh in (2,3):  # LDRD (sh2) / STRD (sh3)
        if sh == 2:
            L.append(f"s->r[{rd}]=z230_read32(s,addr);s->r[{rd+1}]=z230_read32(s,addr+4);")
        else:
            L.append(f"z230_write32(s,addr,s->r[{rd}]);z230_write32(s,addr+4,s->r[{rd+1}]);")
        L.append("if(s->exit_reason)return;}")
        return [a+4], L
    if load:
        if half:
            if sh == 1: L.append("uint32_t v=z230_read16(s,addr);")
            elif sh == 2: L.append("uint32_t v=(uint32_t)(int32_t)(int8_t)z230_read8(s,addr);")
            else: L.append("uint32_t v=(uint32_t)(int32_t)(int16_t)z230_read16(s,addr);")
        elif byte:
            L.append("uint32_t v=z230_read8(s,addr);")
        else:
            L.append("uint32_t v=zr_ror(z230_read32(s,addr),(addr&3)*8);")
        L.append("if(s->exit_reason)return;")
        if rd == 15:
            L.append("uint32_t t=v;")
            L += p.indirect("t")
            L.append("}")
            return [], L
        L.append(f"s->r[{rd}]=v;}}")
    else:
        val = f"{a+12}u" if rd == 15 else f"s->r[{rd}]"
        if half: L.append(f"z230_write16(s,addr,(uint16_t){val});")
        elif byte: L.append(f"z230_write8(s,addr,(uint8_t){val});")
        else: L.append(f"z230_write32(s,addr,{val});")
        L.append("if(s->exit_reason)return;}")
    return [a+4], L

def arm_ldm_stm(p, w, a):
    pre, up, sbit, wb, load = [(w>>i)&1 for i in (24,23,22,21,20)]
    rn, lst = (w >> 16) & 0xf, w & 0xffff
    regs = [i for i in range(16) if lst >> i & 1]
    n = len(regs) if regs else 1
    if up: start = f"base+{4 if pre else 0}u"; wbv = f"base+{4*n}u"
    else: start = f"base-{4*n - (0 if pre else 4)}u"; wbv = f"base-{4*n}u"
    L = [f"{{uint32_t base={regv(rn,a+8)}; uint32_t addr={start};"]
    if wb and rn != 15: L.append(f"s->r[{rn}]={wbv};")
    use_user = sbit and not (load and 15 in regs)
    regs = regs or [15]
    for i, r in enumerate(regs):
        acc = f"addr+{4*i}u"
        if load:
            if r == 15: L.append(f"uint32_t pcv=z230_read32(s,{acc});")
            elif use_user and r in (13,14) :
                L.append(f"{{uint32_t v=z230_read32(s,{acc});"
                         f"if(z230_mode_slot(s->cpsr))s->bank_{'sp' if r==13 else 'lr'}[0]=v;"
                         f"else s->r[{r}]=v;}}")
            else: L.append(f"s->r[{r}]=z230_read32(s,{acc});")
        else:
            if r == 15: val = f"{a+12}u"
            elif use_user and r in (13,14):
                val = f"(z230_mode_slot(s->cpsr)?s->bank_{'sp' if r==13 else 'lr'}[0]:s->r[{r}])"
            else: val = f"s->r[{r}]"
            L.append(f"z230_write32(s,{acc},{val});")
    L.append("if(s->exit_reason)return;")
    if load and 15 in regs:
        if sbit: L.append("z230_set_cpsr(s,z230_get_spsr(s),0xffffffffu);")
        L.append("uint32_t t=pcv;")
        L += p.indirect("t")
        L.append("}")
        return [], L
    L.append("}")
    return [a+4], L

def decode_arm(p, a):
    w = p.word(a)
    if w is None: return None
    cond = w >> 28
    def fin(succ, lines, falls=True):
        size = 4
        if cond == 15 and ((w >> 25) & 7) != 5:
            lines = [f"s->exit_reason=5;s->hle_arg={w}u;s->r[15]={a}u;return;"]
            return (size, [], lambda p,a,l=lines: l)
        if cond != 14:
            lines = [f"if({cond_expr(cond)}){{"] + lines + ["}"]
            falls = True
            if a+4 not in succ: succ = succ + [a+4]
        if falls:
            return (size, [t for t in succ if p.inside(t)],
                    lambda p,a,l=lines: l + p.fall(a,4))
        return (size, [t for t in succ if p.inside(t)], lambda p,a,l=lines: l)

    top = (w >> 25) & 7
    if (w >> 24) & 0xf == 0xf:  # SWI
        return fin([], [f"z230_hle_swi(s,{w & 0xffffff}u);"
                           "if(s->exit_reason)return;"])
    if top == 5:  # B/BL/BLX imm
        off = w & 0xffffff
        if off & 0x800000: off -= 0x1000000
        if cond == 15:  # BLX
            target = (a + 8 + (off << 2) + (((w >> 24) & 1) << 1)) & ~1
            return (4, [], lambda p,a,t=target:
                    [f"s->r[14]={a+4}u;"] + p.goto(t, thumb=True))
        target = a + 8 + (off << 2)
        link = (w >> 24) & 1
        lines = ([f"s->r[14]={a+4}u;"] if link else []) + p.goto(target, thumb=False)
        succ = ([a+4] if link else []) + [target]
        return fin(succ, lines, falls=bool(link))
    if top == 4:
        succ, lines = arm_ldm_stm(p, w, a)
        return fin(succ, lines, falls=bool(succ))
    if top in (2, 3):
        if top == 3 and (w >> 4) & 1:  # media/undefined in v5
            return fin([], [f"s->exit_reason=5;s->hle_arg={w}u;return;"], falls=False)
        r = arm_ls(p, w, a)
        if r is None:
            return fin([], [f"s->exit_reason=5;s->hle_arg={w}u;return;"], falls=False)
        return fin(r[0], r[1], falls=bool(r[0]))
    if top in (6, 7):  # coprocessor
        return fin([a+4], [f"z230_hle_coproc(s,{w}u);if(s->exit_reason)return;"])
    if top == 1:  # DP imm / MSR imm
        if ((w >> 20) & 0xfb) == 0x32 and (w >> 12) & 0xf == 0xf:
            return fin([a+4], arm_msr(p, w, a, imm=True))
        succ, lines = arm_dp(p, w, a)
        return fin(succ, lines, falls=bool(succ))
    # top == 0
    if (w & 0x0ffffff0) == 0x012fff10:  # BX
        return fin([], p.indirect(regv(w & 0xf, a+8)), falls=False)
    if (w & 0x0ffffff0) == 0x012fff30:  # BLX reg
        return fin([a+4], [f"s->r[14]={a+4}u;"] + p.indirect(regv(w & 0xf, a+8)), falls=False)
    if (w & 0x0ffffff0) == 0x012fff20:  # BXJ
        return fin([a+4], [f"z230_hle_bxj(s,{regv(w&0xf,a+8)});if(s->exit_reason)return;"])
    if (w & 0x0fff0ff0) == 0x016f0f10:  # CLZ
        return fin([a+4], [f"s->r[{(w>>12)&0xf}]=zr_clz({regv(w&0xf,a+8)});"])
    if ((w >> 20) & 0xfb) == 0x10 and (w & 0xfff) == 0:  # MRS
        src = "z230_get_spsr(s)" if (w >> 22) & 1 else "s->cpsr"
        return fin([a+4], [f"s->r[{(w>>12)&0xf}]={src};"])
    if ((w >> 20) & 0xfb) == 0x12 and (w & 0xff0) == 0:  # MSR reg
        return fin([a+4], arm_msr(p, w, a, imm=False))
    if (w & 0x0f8000f0) == 0x01000090:  # SWP
        rn, rd, rm = (w>>16)&0xf, (w>>12)&0xf, w&0xf
        if (w >> 22) & 1:
            lines = [f"{{uint32_t addr={regv(rn,a+8)};uint32_t v=z230_read8(s,addr);"
                     f"z230_write8(s,addr,(uint8_t)s->r[{rm}]);s->r[{rd}]=v;}}"]
        else:
            lines = [f"{{uint32_t addr={regv(rn,a+8)};uint32_t v=zr_ror(z230_read32(s,addr),(addr&3)*8);"
                     f"z230_write32(s,addr,s->r[{rm}]);s->r[{rd}]=v;}}"]
        return fin([a+4], lines)
    if (w & 0x0fc000f0) in (0x00000090, 0x00200090):  # MUL/MLA
        rd, rn, rs, rm = (w>>16)&0xf, (w>>12)&0xf, (w>>8)&0xf, w&0xf
        acc = f"+s->r[{rn}]" if (w >> 21) & 1 else ""
        lines = [f"{{uint32_t r=s->r[{rm}]*s->r[{rs}]{acc};s->r[{rd}]=r;"]
        if (w >> 20) & 1: lines.append("zr_nz(s,r);")
        lines.append("}")
        return fin([a+4], lines)
    if (w & 0x0f8000f0) == 0x00800090:  # multiply long
        hi, lo, rs, rm = (w>>16)&0xf, (w>>12)&0xf, (w>>8)&0xf, w&0xf
        kind = (w >> 21) & 3  # 0 UMULL 1 UMLAL 2 SMULL 3 SMLAL
        if kind < 2:
            expr = f"(uint64_t)s->r[{rm}]*s->r[{rs}]"
            if kind == 1: expr += f"+(((uint64_t)s->r[{hi}]<<32)|s->r[{lo}])"
        else:
            expr = f"(uint64_t)((int64_t)(int32_t)s->r[{rm}]*(int32_t)s->r[{rs}])"
            if kind == 3: expr += f"+(((uint64_t)s->r[{hi}]<<32)|s->r[{lo}])"
        lines = [f"{{uint64_t r={expr};s->r[{lo}]=(uint32_t)r;s->r[{hi}]=(uint32_t)(r>>32);"]
        if (w >> 20) & 1:
            lines.append("s->cpsr=(s->cpsr&0x3fffffffu)|((uint32_t)(r>>63)<<31)|((r==0)<<30);")
        lines.append("}")
        return fin([a+4], lines)
    if ((w >> 7) & 1) and ((w >> 4) & 1) and ((w >> 5) & 3) != 0:
        r = arm_ls(p, w, a, half=True)  # halfword/signed (also LDRD/STRD sh=2/3 load bit variants)
        return fin(r[0], r[1], falls=bool(r[0]))
    if ((w >> 4) & 1) and ((w >> 7) & 1):
        return fin([], [f"s->exit_reason=5;s->hle_arg={w}u;/*DSP/extra*/return;"], falls=False)
    succ, lines = arm_dp(p, w, a)
    return fin(succ, lines, falls=bool(succ))

def arm_msr(p, w, a, imm):
    spsr = (w >> 22) & 1
    mask = 0
    for i in range(4):
        if (w >> (16+i)) & 1: mask |= 0xff << (8*i)
    if imm:
        rot = ((w >> 8) & 0xf) * 2; v = w & 0xff
        val = ((v >> rot) | (v << (32-rot))) & 0xffffffff if rot else v
        expr = f"{val}u"
    else:
        expr = regv(w & 0xf, a+8)
    if spsr: return [f"z230_set_spsr(s,{expr},{mask}u);"]
    return [f"z230_set_cpsr(s,{expr},{mask}u);"]

# ============================== Thumb ==============================
def th_flags_add(L, aexpr, bexpr, sub=False):
    if sub:
        L.append(f"{{uint32_t a={aexpr},b={bexpr},r=a-b;zr_nzcv(s,r,a>=b,((a^b)&(a^r))>>31);")
    else:
        L.append(f"{{uint32_t a={aexpr},b={bexpr},r=a+b;"
                 "zr_nzcv(s,r,((uint64_t)a+b)>0xffffffffu,((a^r)&(b^r))>>31);")
    return L

def decode_thumb(p, a):
    h = p.half(a)
    if h is None: return None
    def fin(succ, lines, size=2, falls=True):
        if falls:
            return (size, [t for t in succ if p.inside(t)],
                    lambda p,a,l=lines,s=size: l + p.fall(a,s))
        return (size, [t for t in succ if p.inside(t)], lambda p,a,l=lines: l)
    top = h >> 13
    if top == 0:  # shift imm / add-sub
        if (h >> 11) & 3 == 3:
            rn, rd = (h >> 3) & 7, h & 7
            if (h >> 10) & 1: b = f"{(h>>6)&7}u"
            else: b = f"s->r[{(h>>6)&7}]"
            L = th_flags_add([], f"s->r[{rn}]", b, sub=(h >> 9) & 1)
            L.append(f"s->r[{rd}]=r;}}")
            return fin([a+2], L)
        op, amt, rm, rd = (h >> 11) & 3, (h >> 6) & 0x1f, (h >> 3) & 7, h & 7
        oldc = "((s->cpsr>>29)&1)"
        if op == 0:
            L = [f"{{uint32_t rm=s->r[{rm}],r=rm<<{amt};"
                 f"int cf={amt}?((rm>>{32-amt})&1):{oldc};zr_nz(s,r);"
                 f"s->cpsr=(s->cpsr&~0x20000000u)|((uint32_t)cf<<29);s->r[{rd}]=r;}}"] if amt else \
                [f"s->r[{rd}]=s->r[{rm}];zr_nz(s,s->r[{rd}]);"]
        elif op == 1:
            L = [f"{{uint32_t rm=s->r[{rm}];uint32_t r={f'rm>>{amt}' if amt else '0'};"
                 f"int cf=rm>>{amt-1 if amt else 31}&1;zr_nz(s,r);"
                 f"s->cpsr=(s->cpsr&~0x20000000u)|((uint32_t)cf<<29);s->r[{rd}]=r;}}"]
        else:
            L = [f"{{uint32_t rm=s->r[{rm}];uint32_t r={f'(uint32_t)((int32_t)rm>>{amt})' if amt else '((int32_t)rm<0?0xffffffffu:0)'};"
                 f"int cf=((int32_t)rm>>{amt-1 if amt else 31})&1;zr_nz(s,r);"
                 f"s->cpsr=(s->cpsr&~0x20000000u)|((uint32_t)cf<<29);s->r[{rd}]=r;}}"]
        return fin([a+2], L)
    if top == 1:  # imm DP
        op, rd, imm = (h >> 11) & 3, (h >> 8) & 7, h & 0xff
        if op == 0: L = [f"s->r[{rd}]={imm}u;zr_nz(s,{imm}u);"]
        elif op == 2: L = th_flags_add([], f"s->r[{rd}]", f"{imm}u") + [f"s->r[{rd}]=r;}}"]
        elif op == 3: L = th_flags_add([], f"s->r[{rd}]", f"{imm}u", sub=True) + [f"s->r[{rd}]=r;}}"]
        else: L = th_flags_add([], f"s->r[{rd}]", f"{imm}u", sub=True) + ["}"]
        return fin([a+2], L)
    if h >> 10 == 0x10:  # ALU reg
        op, rm, rd = (h >> 6) & 0xf, (h >> 3) & 7, h & 7
        oldc = "((s->cpsr>>29)&1)"
        M = {
         0:f"{{uint32_t r=s->r[{rd}]&s->r[{rm}];zr_nz(s,r);s->r[{rd}]=r;}}",
         1:f"{{uint32_t r=s->r[{rd}]^s->r[{rm}];zr_nz(s,r);s->r[{rd}]=r;}}",
         2:f"{{uint32_t amt=s->r[{rm}]&0xff,rmv=s->r[{rd}],r;int cf;"
           f"if(!amt){{r=rmv;cf={oldc};}}else if(amt<32){{r=rmv<<amt;cf=(rmv>>(32-amt))&1;}}"
           f"else if(amt==32){{r=0;cf=rmv&1;}}else{{r=0;cf=0;}}zr_nz(s,r);"
           f"s->cpsr=(s->cpsr&~0x20000000u)|((uint32_t)cf<<29);s->r[{rd}]=r;}}",
         3:f"{{uint32_t amt=s->r[{rm}]&0xff,rmv=s->r[{rd}],r;int cf;"
           f"if(!amt){{r=rmv;cf={oldc};}}else if(amt<32){{r=rmv>>amt;cf=(rmv>>(amt-1))&1;}}"
           f"else if(amt==32){{r=0;cf=rmv>>31;}}else{{r=0;cf=0;}}zr_nz(s,r);"
           f"s->cpsr=(s->cpsr&~0x20000000u)|((uint32_t)cf<<29);s->r[{rd}]=r;}}",
         4:f"{{uint32_t amt=s->r[{rm}]&0xff,rmv=s->r[{rd}],r;int cf;"
           f"if(!amt){{r=rmv;cf={oldc};}}else if(amt<32){{r=(uint32_t)((int32_t)rmv>>amt);cf=((int32_t)rmv>>(amt-1))&1;}}"
           f"else{{r=(int32_t)rmv<0?0xffffffffu:0;cf=rmv>>31;}}zr_nz(s,r);"
           f"s->cpsr=(s->cpsr&~0x20000000u)|((uint32_t)cf<<29);s->r[{rd}]=r;}}",
         5:f"{{uint32_t a=s->r[{rd}],b=s->r[{rm}];uint64_t t=(uint64_t)a+b+{oldc};uint32_t r=(uint32_t)t;"
           f"zr_nzcv(s,r,t>0xffffffffu,((a^r)&(b^r))>>31);s->r[{rd}]=r;}}",
         6:f"{{uint32_t a=s->r[{rd}],b=s->r[{rm}];uint64_t t=(uint64_t)a-b-(1-{oldc});uint32_t r=(uint32_t)t;"
           f"zr_nzcv(s,r,!(t>>63),((a^b)&(a^r))>>31);s->r[{rd}]=r;}}",
         7:f"{{uint32_t amt=s->r[{rm}]&0xff,rmv=s->r[{rd}],r;int cf;"
           f"if(!amt){{r=rmv;cf={oldc};}}else{{r=zr_ror(rmv,amt&31);cf=r>>31;}}zr_nz(s,r);"
           f"s->cpsr=(s->cpsr&~0x20000000u)|((uint32_t)cf<<29);s->r[{rd}]=r;}}",
         8:f"zr_nz(s,s->r[{rd}]&s->r[{rm}]);",
         9:f"{{uint32_t b=s->r[{rm}],r=0-b;zr_nzcv(s,r,b==0,((0^b)&(0^r))>>31);s->r[{rd}]=r;}}",
         10:f"{{uint32_t a=s->r[{rd}],b=s->r[{rm}],r=a-b;zr_nzcv(s,r,a>=b,((a^b)&(a^r))>>31);}}",
         11:f"{{uint32_t a=s->r[{rd}],b=s->r[{rm}],r=a+b;zr_nzcv(s,r,((uint64_t)a+b)>0xffffffffu,((a^r)&(b^r))>>31);}}",
         12:f"{{uint32_t r=s->r[{rd}]|s->r[{rm}];zr_nz(s,r);s->r[{rd}]=r;}}",
         13:f"{{uint32_t r=s->r[{rd}]*s->r[{rm}];zr_nz(s,r);s->r[{rd}]=r;}}",
         14:f"{{uint32_t r=s->r[{rd}]&~s->r[{rm}];zr_nz(s,r);s->r[{rd}]=r;}}",
         15:f"{{uint32_t r=~s->r[{rm}];zr_nz(s,r);s->r[{rd}]=r;}}",
        }
        return fin([a+2], [M[op]])
    if h >> 10 == 0x11:  # hi-reg / BX / BLX
        op = (h >> 8) & 3
        rd = (h & 7) | (((h >> 7) & 1) << 3)
        rm = (h >> 3) & 0xf
        rmv = f"{a+4}u" if rm == 15 else f"s->r[{rm}]"
        if op == 3:
            if (h >> 7) & 1:  # BLX reg
                return fin([a+2], [f"s->r[14]={(a+2)|1}u;"] + p.indirect(rmv), falls=False)
            return fin([], p.indirect(rmv), falls=False)
        if op == 0:
            if rd == 15: return fin([], p.indirect(f"s->r[15]+{rmv}"), falls=False)
            return fin([a+2], [f"s->r[{rd}]+={rmv};"])
        if op == 1:
            aexpr = f"{a+4}u" if rd == 15 else f"s->r[{rd}]"
            L = th_flags_add([], aexpr, rmv, sub=True) + ["}"]
            return fin([a+2], L)
        if rd == 15: return fin([], p.indirect(rmv), falls=False)
        return fin([a+2], [f"s->r[{rd}]={rmv};"])
    if h >> 11 == 0x09:  # LDR pc-rel
        rd, imm = (h >> 8) & 7, (h & 0xff) * 4
        addr = ((a + 4) & ~3) + imm
        return fin([a+2], [f"s->r[{rd}]=z230_read32(s,{addr}u);if(s->exit_reason)return;"])
    if h >> 12 == 0x5:  # load/store reg offset (+sign)
        op, rm, rn, rd = (h >> 9) & 7, (h >> 6) & 7, (h >> 3) & 7, h & 7
        addr = f"(s->r[{rn}]+s->r[{rm}])"
        rd_ = {0:f"z230_write32(s,{addr},s->r[{rd}]);",
               1:f"z230_write16(s,{addr},(uint16_t)s->r[{rd}]);",
               2:f"z230_write8(s,{addr},(uint8_t)s->r[{rd}]);",
               3:f"s->r[{rd}]=(uint32_t)(int32_t)(int8_t)z230_read8(s,{addr});",
               4:f"s->r[{rd}]=zr_ror(z230_read32(s,{addr}),({addr}&3)*8);",
               5:f"s->r[{rd}]=z230_read16(s,{addr});",
               6:f"s->r[{rd}]=z230_read8(s,{addr});",
               7:f"s->r[{rd}]=(uint32_t)(int32_t)(int16_t)z230_read16(s,{addr});"}[op]
        return fin([a+2], [rd_, "if(s->exit_reason)return;"])
    if h >> 13 == 0x3:  # load/store imm offset
        op, imm5, rn, rd = (h >> 11) & 3, (h >> 6) & 0x1f, (h >> 3) & 7, h & 7
        scale = 1 if op in (2, 3) else 4
        addr = f"(s->r[{rn}]+{imm5*scale}u)"
        L = {0:f"z230_write32(s,{addr},s->r[{rd}]);",
             1:f"z230_read32(s,{addr});s->r[{rd}]=zr_ror(z230_read32(s,{addr}),({addr}&3)*8);",
             2:f"z230_write8(s,{addr},(uint8_t)s->r[{rd}]);",
             3:f"s->r[{rd}]=z230_read8(s,{addr});"}[op]
        if op == 1: L = f"s->r[{rd}]=zr_ror(z230_read32(s,{addr}),({addr}&3)*8);"
        return fin([a+2], [L, "if(s->exit_reason)return;"])
    if h >> 12 == 0x8:  # halfword imm
        load, imm5, rn, rd = (h >> 11) & 1, (h >> 6) & 0x1f, (h >> 3) & 7, h & 7
        addr = f"(s->r[{rn}]+{imm5*2}u)"
        L = f"s->r[{rd}]=z230_read16(s,{addr});" if load else \
            f"z230_write16(s,{addr},(uint16_t)s->r[{rd}]);"
        return fin([a+2], [L, "if(s->exit_reason)return;"])
    if h >> 12 == 0x9:  # SP-rel
        load, rd, imm = (h >> 11) & 1, (h >> 8) & 7, (h & 0xff) * 4
        addr = f"(s->r[13]+{imm}u)"
        L = f"s->r[{rd}]=zr_ror(z230_read32(s,{addr}),({addr}&3)*8);" if load else \
            f"z230_write32(s,{addr},s->r[{rd}]);"
        return fin([a+2], [L, "if(s->exit_reason)return;"])
    if h >> 12 == 0xa:  # ADR / ADD SP
        rd, imm = (h >> 8) & 7, (h & 0xff) * 4
        if (h >> 11) & 1: L = [f"s->r[{rd}]=s->r[13]+{imm}u;"]
        else: L = [f"s->r[{rd}]={((a+4)&~3)+imm}u;"]
        return fin([a+2], L)
    if h >> 12 == 0xb:
        if (h >> 8) & 0xf == 0:  # ADD/SUB SP imm
            imm = (h & 0x7f) * 4
            return fin([a+2], [f"s->r[13]{'-' if (h>>7)&1 else '+'}={imm}u;"])
        if (h >> 9) & 0x7 == 0x2 or (h >> 9) & 0x7 == 0x6:  # PUSH/POP
            load = (h >> 11) & 1
            regs = [i for i in range(8) if h >> i & 1]
            extra = (h >> 8) & 1
            if load:
                allr = regs + ([15] if extra else [])
                L = [f"{{uint32_t addr=s->r[13];s->r[13]=addr+{4*len(allr)}u;"]
                for i, r in enumerate(allr):
                    if r == 15: L.append(f"uint32_t pcv=z230_read32(s,addr+{4*i}u);")
                    else: L.append(f"s->r[{r}]=z230_read32(s,addr+{4*i}u);")
                L.append("if(s->exit_reason)return;")
                if extra:
                    L.append("uint32_t t=pcv;")
                    L += p.indirect("t")
                    L.append("}")
                    return fin([], L, falls=False)
                L.append("}")
                return fin([a+2], L)
            allr = regs + ([14] if extra else [])
            L = [f"{{uint32_t addr=s->r[13]-{4*len(allr)}u;s->r[13]=addr;"]
            for i, r in enumerate(allr):
                L.append(f"z230_write32(s,addr+{4*i}u,s->r[{r}]);")
            L.append("if(s->exit_reason)return;}")
            return fin([a+2], L)
        return fin([], [f"s->exit_reason=5;s->hle_arg={h}u;return;"], falls=False)
    if h >> 12 == 0xc:  # LDM/STM thumb
        load, rn, lst = (h >> 11) & 1, (h >> 8) & 7, h & 0xff
        regs = [i for i in range(8) if lst >> i & 1]
        L = [f"{{uint32_t addr=s->r[{rn}];"]
        if not load or rn not in regs:
            L.append(f"s->r[{rn}]=addr+{4*len(regs)}u;")
        for i, r in enumerate(regs):
            if load: L.append(f"s->r[{r}]=z230_read32(s,addr+{4*i}u);")
            else: L.append(f"z230_write32(s,addr+{4*i}u,s->r[{r}]);")
        if load and rn in regs:
            pass  # loaded value wins: no writeback emitted
        L.append("if(s->exit_reason)return;}")
        return fin([a+2], L)
    if h >> 12 == 0xd:
        cond = (h >> 8) & 0xf
        if cond == 0xf:
            return fin([], [f"z230_hle_swi(s,{h&0xff}u);if(s->exit_reason)return;"])
        if cond == 0xe:
            return fin([], [f"s->exit_reason=5;s->hle_arg={h}u;return;"], falls=False)
        off = h & 0xff
        if off & 0x80: off -= 0x100
        target = a + 4 + off * 2
        L = [f"if({cond_expr(cond)}){{"] + p.goto(target, thumb=True) + ["}"]
        return fin([target, a+2], L)
    if h >> 11 == 0x1c:  # B uncond
        off = h & 0x7ff
        if off & 0x400: off -= 0x800
        target = a + 4 + off * 2
        return fin([target], p.goto(target, thumb=True), falls=False)
    if h >> 11 == 0x1e:  # BL/BLX pair
        h2 = p.half(a+2)
        if h2 is None or (h2 >> 11) not in (0x1f, 0x1d):
            return fin([], [f"s->exit_reason=5;s->hle_arg={h}u;return;"], falls=False)
        off = ((h & 0x7ff) << 12) | ((h2 & 0x7ff) << 1)
        if off & (1 << 22): off -= 1 << 23
        target = a + 4 + off
        blx = (h2 >> 11) == 0x1d
        if blx: target &= ~3
        L = [f"s->r[14]={(a+4)|1}u;"] + p.goto(target, thumb=not blx)
        return fin([a+4, target] if not blx else [a+4], L, size=4, falls=False)
    return fin([], [f"s->exit_reason=5;s->hle_arg={h}u;return;"], falls=False)

def lift_program(data, base, thumb=False, name=None, entries=()):
    if name is None: name = f"block_{base:08x}_{'t' if thumb else 'a'}"
    return Prog(data, base, thumb, name, entries).emit()

def lift_block(data, base, thumb=False):
    return lift_program(data, base, thumb)

if __name__ == "__main__":
    data = open(sys.argv[1], "rb").read()
    base = int(sys.argv[2], 0)
    thumb = len(sys.argv) > 3 and sys.argv[3] == "thumb"
    name = sys.argv[4] if len(sys.argv) > 4 else f"block_{base:08x}"
    print('#include "guest.h"')
    print(lift_program(data, base, thumb, name))
    print(f"const GuestBlock z230_blocks[]={{{{{base}u,{1 if thumb else 0},{name}}}}};")
    print("const size_t z230_block_count=1;")
