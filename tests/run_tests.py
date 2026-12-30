#!/usr/bin/env python3
"""Differential tests: assemble ARM/Thumb snippets (clang integrated as,
armv5te), lift to C, compile on host, run, assert regs/flags/memory."""
import os, shutil, struct, subprocess, sys
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "translator"))
from lift import lift_program

HERE = os.path.dirname(os.path.abspath(__file__))
BASE = 0x10000
# name, thumb, asm, setup{reg:val/cpsr}, expect{reg:val/cpsr_nzcv}, mem{addr:word}, mem_expect
C = []
def case(name, asm, setup=None, expect=None, thumb=False, mem=None, memx=None):
    C.append((name, thumb, asm, setup or {}, expect or {}, mem or {}, memx or {}))

NZCV = lambda n,z,c,v: (n<<31)|(z<<30)|(c<<29)|(v<<28)
# data processing / shifter / flags
case("add_imm", "mov r0,#40\nadd r0,r0,#2\nswi 0", expect={0:42})
case("sub_borrow", "mov r0,#3\nmov r1,#5\nsubs r2,r0,r1\nswi 0",
     expect={2:0xfffffffe, "nzcv":NZCV(1,0,0,0)})
case("add_overflow", "ldr r0,=0x7fffffff\nadds r0,r0,#1\nswi 0",
     expect={0:0x80000000, "nzcv":NZCV(1,0,0,1)})
case("adc_carry", "mov r0,#0xffffffff\nadds r0,r0,#1\nmov r1,#0\nadc r1,r1,#0\nswi 0",
     expect={0:0,1:1})
case("sbc", "mov r0,#10\nmov r1,#3\ncmp r0,r1\nsbc r2,r0,r1\nswi 0", expect={2:7})
case("rsb", "mov r0,#3\nrsb r1,r0,#10\nswi 0", expect={1:7})
case("rsc", "mov r0,#3\nmov r1,#10\ncmp r1,r0\nrsc r2,r0,r1\nswi 0", expect={2:7})
case("cmn", "mov r0,#0xffffffff\ncmn r0,#1\nswi 0", expect={"nzcv":NZCV(0,1,1,0)})
case("tst_teq", "mov r0,#0xf0\ntst r0,#0x0f\nteq r0,#0xf0\nswi 0", expect={"nzcv":NZCV(0,1,0,0)})
case("logic_ops", "mov r0,#0xff\nand r1,r0,#0x3c\neor r2,r0,#0x0f\norr r3,r1,#0x80\nbic r4,r0,#0x0f\nmvn r5,r1\nswi 0",
     expect={1:0x3c,2:0xf0,3:0xbc,4:0xf0,5:0xffffffc3})
case("shift_lsl_imm_carry", "mov r0,#0x80000000\nmovs r1,r0,lsl #1\nswi 0",
     expect={1:0,"nzcv":NZCV(0,1,1,0)})
case("shift_lsr32", "mov r0,#0x80000000\nmovs r1,r0,lsr #32\nswi 0",
     expect={1:0,"nzcv":NZCV(0,1,1,0)})
case("shift_asr32", "mov r0,#0x80000000\nmovs r1,r0,asr #32\nswi 0",
     expect={1:0xffffffff,"nzcv":NZCV(1,0,1,0)})
case("shift_ror_rrx", "mov r0,#3\ncmp r0,#0\nmovs r1,r0,rrx\nswi 0",
     expect={1:0x80000001,"nzcv":NZCV(1,0,1,0)})
case("shift_reg_33", "mov r0,#0xffffffff\nmov r2,#33\nmovs r1,r0,lsl r2\nswi 0",
     expect={1:0,"nzcv":NZCV(0,1,0,0)})
case("shift_reg_0_keepc", "mov r0,#5\ncmp r0,#0\nmov r2,#0\nmovs r1,r0,lsl r2\nswi 0",
     expect={1:5,"nzcv":NZCV(0,0,1,0)})
case("imm_rotated", "mov r0,#0xff000000\nmovs r1,#0x80000000\nswi 0",
     expect={0:0xff000000,1:0x80000000,"nzcv":NZCV(1,0,1,0)})
case("cond_exec", "mov r0,#1\ncmp r0,#1\nmoveq r1,#11\nmovne r1,#22\naddgt r2,r0,#5\nswi 0",
     expect={1:11,2:0})
case("cond_hi_ls", "mov r0,#5\ncmp r0,#3\nmovhi r1,#1\nmovls r2,#2\nmovcs r3,#3\nmovcc r4,#4\nswi 0",
     expect={1:1,2:0,3:3,4:0})
# multiply
case("mul_mla", "mov r0,#6\nmov r1,#7\nmul r2,r0,r1\nmov r3,#1\nmla r4,r0,r1,r3\nswi 0",
     expect={2:42,4:43})
case("umull", "ldr r0,=0xffffffff\nmov r1,#2\numull r2,r3,r0,r1\nswi 0",
     expect={2:0xfffffffe,3:1})
case("smull_smlal", "mov r0,#-3\nmov r1,#4\nsmull r2,r3,r0,r1\nmov r4,#1\nmov r5,#0\nsmlal r4,r5,r0,r1\nswi 0",
     expect={2:0xfffffff4,3:0xffffffff,4:0xfffffff5,5:0xffffffff})
case("clz", "mov r0,#0x00f00000\nclz r1,r0\nmov r2,#0\nclz r3,r2\nswi 0", expect={1:8,3:32})
# load/store
case("ldr_str_imm", "ldr r1,=0x20000\nmov r0,#42\nstr r0,[r1,#8]\nldr r2,[r1,#8]\nswi 0",
     expect={2:42}, memx={0x20008:42})
case("ldr_str_post_pre_wb", "ldr r1,=0x20000\nmov r0,#7\nstr r0,[r1],#4\nstr r0,[r1,#4]!\nldr r2,[r1],#4\nswi 0",
     expect={1:0x2000c,2:7}, memx={0x20000:7,0x20008:7})
case("ldrb_strb", "ldr r1,=0x20000\nldr r0,=0xdeadbeef\nstr r0,[r1]\nldrb r2,[r1,#1]\nmov r3,#0x55\nstrb r3,[r1,#2]\nldr r4,[r1]\nswi 0",
     expect={2:0xbe,4:0xde55beef})
case("half_signed", "ldr r1,=0x20000\nldr r0,=0x8001ff7f\nstr r0,[r1]\nldrh r2,[r1]\nldrsh r3,[r1]\nldrsb r4,[r1,#3]\nstrh r2,[r1,#4]\nldrh r5,[r1,#4]\nswi 0",
     expect={2:0xff7f,3:0xffffff7f,4:0xffffff80,5:0xff7f})
case("ldr_unaligned", "ldr r1,=0x20000\nldr r0,=0x11223344\nstr r0,[r1]\nldr r2,[r1,#1]\nswi 0",
     expect={2:0x44112233})
case("ldr_reg_offset_shift", "ldr r1,=0x20000\nmov r0,#99\nstr r0,[r1,#16]\nmov r3,#4\nldr r2,[r1,r3,lsl #2]\nswi 0",
     expect={2:99})
case("literal_pool", "ldr r0,=0x12345678\nb done\n.word 0xdeadbeef\ndone: swi 0",
     expect={0:0x12345678})
case("swp_swpb", "ldr r1,=0x20000\nmov r0,#11\nstr r0,[r1]\nmov r2,#22\nswp r3,r2,[r1]\nldr r4,[r1]\nmov r5,#0x77\nswpb r6,r5,[r1]\nldrb r7,[r1]\nswi 0",
     expect={3:11,4:22,6:0x16,7:0x77})
# LDM/STM
case("stm_ldm_ia", "ldr sp,=0x20100\nmov r0,#1\nmov r1,#2\nmov r2,#3\nstmia sp!,{r0-r2}\nsub sp,sp,#12\nmov r0,#0\nmov r1,#0\nmov r2,#0\nldmia sp!,{r0-r2}\nswi 0",
     expect={0:1,1:2,2:3,13:0x2010c})
case("stm_ldm_db_pushpop", "ldr sp,=0x20100\nmov r0,#9\nmov r1,#8\nstmdb sp!,{r0,r1,lr}\nmov r0,#0\nmov r1,#0\nldmia sp!,{r0,r1,lr}\nswi 0",
     setup={14:0x9999}, expect={0:9,1:8,14:0x9999,13:0x20100})
case("ldm_da_ib", "ldr r4,=0x20010\nmov r0,#5\nmov r1,#6\nstmib r4,{r0,r1}\nldmda r4,{r2,r3}\nswi 0",
     expect={2:0,3:0}, memx={0x20014:5,0x20018:6})
# branches / calls
case("bl_bx_return", "bl sub\nmov r1,r0\nswi 0\nsub: mov r0,#42\nbx lr", expect={0:42,1:42})
case("bx_thumb_switch", "adr r0,th+1\nbx r0\nswi 0\n.thumb\nth: movs r1,#7\nswi 0\n.arm",
     expect={"pc":BASE+12,"t":1})
case("mov_pc_lr", "bl sub\nmov r1,#3\nswi 0\nsub: mov r0,#4\nmov pc,lr", expect={0:4,1:3})
case("ldr_pc_table", "b skip\ntarget: mov r2,#5\nswi 0\nskip: ldr r1,=0x20000\nadr r0,target\nstr r0,[r1]\nldr pc,[r1]", expect={2:5})
# MRS/MSR + banking
case("mrs_msr_flags", "mov r0,#0\nmsr cpsr_f,#0xa0000000\nmrs r1,cpsr\nswi 0",
     expect={1:0xa0000013})
case("msr_mode_bank", "ldr sp,=0x20100\nmov r0,#0xd2\nmsr cpsr_c,r0\nldr sp,=0x20200\nmov r0,#0xd3\nmsr cpsr_c,r0\nswi 0",
     expect={13:0x20100})
# Thumb
case("th_dp", "movs r0,#40\nadds r0,#2\nsubs r0,#1\ncmp r0,#41\nswi 0", thumb=True, expect={0:41})
case("th_shift_alu", "movs r0,#1\nlsls r0,r0,#5\nmovs r1,#3\nmuls r0,r1\nnegs r2,r0\nands r0,r1\norrs r0,r1\neors r0,r1\nmvns r3,r1\nswi 0",
     thumb=True, expect={0:0,2:0xffffffa0,3:0xfffffffc})
case("th_adc_sbc_ror", "movs r0,#0xff\nmovs r1,#1\nadds r0,r1\nmovs r2,#0\nadcs r2,r1\nmovs r3,#0x81\nmovs r4,#1\nrors r3,r4\nswi 0",
     thumb=True, expect={0:0x100,2:1,3:0x80000040})
case("th_ls_imm", "ldr r1,=0x20000\nmovs r0,#42\nstr r0,[r1,#8]\nldr r2,[r1,#8]\nstrb r0,[r1,#1]\nldrb r3,[r1,#1]\nstrh r0,[r1,#4]\nldrh r4,[r1,#4]\nswi 0",
     thumb=True, expect={2:42,3:42,4:42})
case("th_ls_reg_sign", "ldr r1,=0x20000\nldr r0,=0x8001ff7f\nstr r0,[r1]\nmovs r5,#0\nldrsh r2,[r1,r5]\nldrsb r3,[r1,r5]\nldrh r4,[r1,r5]\nswi 0",
     thumb=True, expect={2:0xffffff7f,3:0x7f,4:0xff7f})
case("th_push_pop_bl", "ldr r0,=0x20100\nmov sp,r0\nmovs r0,#5\npush {r0,lr}\nbl sub\npop {r1,pc}\nsub: movs r0,#9\nbx lr",
     thumb=True, setup={14:0x9999}, expect={0:9,1:5,"pc":0x9998})
case("th_cond_branch", "movs r0,#1\ncmp r0,#1\nbeq yes\nmovs r1,#2\nb done\nyes: movs r1,#3\ndone: swi 0",
     thumb=True, expect={1:3})
case("th_adr_sprel", "adr r0,lab\nldr r1,=0x20100\nmov sp,r1\nmovs r1,#7\nstr r1,[sp,#4]\nldr r2,[sp,#4]\nadd r3,sp,#8\nswi 0\nlab: .word 0",
     thumb=True, expect={2:7,3:0x20108})
case("th_ldm_stm", "ldr r4,=0x20000\nmovs r0,#1\nmovs r1,#2\nstmia r4!,{r0,r1}\nldr r4,=0x20000\nmovs r0,#0\nmovs r1,#0\nldmia r4!,{r0,r1}\nswi 0",
     thumb=True, expect={0:1,1:2,4:0x20008})
case("th_hi_reg", "movs r0,#3\nmov r8,r0\nadd r8,r0\nmov r1,r8\ncmp r8,r1\nswi 0",
     thumb=True, expect={1:6,8:6})


case("ldrd_strd", "ldr r4,=0x20000\nmov r0,#11\nmov r1,#22\nstrd r0,[r4]\nmov r0,#0\nmov r1,#0\nldrd r0,[r4]\nswi 0",
     expect={0:11,1:22})
case("subs_pc_lr_spsr", "bl sub\nmov r1,#3\nswi 0\nsub: msr spsr_f,#0x80000000\nmovs pc,lr",
     expect={1:3,"nzcv":NZCV(1,0,0,0)})
case("blx_imm_thumb", "blx th\nmov r1,r0\nswi 0\n.thumb\nth: movs r0,#7\nbx lr\n.arm",
     expect={"t":1})
case("coproc_trap", "mrc p15,0,r0,c1,c0,0\nswi 0", expect={"exit":6})
case("undefined_trap", ".word 0xe7f000f0\nswi 0", expect={"exit":5})
case("ldm_empty", "ldr r4,=0x20000\nldr r0,=0x9999\nstr r0,[r4]\n.word 0xe8b40000\nmov r1,#9\nswi 0",
     expect={1:0,"pc":0x9998})

def assemble(asm, thumb):
    src = (".thumb\n" if thumb else ".arm\n") + ".global _start\n_start:\n" + asm + "\n"
    open("/tmp/z230t.s", "w").write(src)
    tgt = "armv5te-none-eabi"
    r=subprocess.run(["clang", f"--target={tgt}", "-c", "/tmp/z230t.s", "-o", "/tmp/z230t.o"],
                   capture_output=True, text=True)
    if r.returncode: raise RuntimeError(asm+"\n"+r.stderr)
    subprocess.run(["ld.lld", "-Ttext=0x10000", "/tmp/z230t.o", "-o", "/tmp/z230t.elf"], check=True)
    subprocess.run([shutil.which("llvm-objcopy") or "/usr/lib/llvm-23/bin/llvm-objcopy", "-O", "binary", "-j", ".text", "/tmp/z230t.elf", "/tmp/z230t.bin"],
                   check=True)
    return open("/tmp/z230t.bin", "rb").read()

def main():
    codes={}
    gen, harness = ['#include "guest.h"', "#include <stdio.h>", "#include <string.h>"], []
    # table required by runtime; direct calls used, table points at first case
    for name, thumb, asm, setup, expect, mem, memx in C:
        data = assemble(asm, thumb)
        gen.append(lift_program(data, BASE, thumb, f"case_{name}", entries=[BASE+4] if name=="ldr_pc_table" else ()))
        codes[name]=data
    gen.append(f"const GuestBlock z230_blocks[]={{{{{BASE}u,0,case_{C[0][0]}}}}};")
    gen.append("const size_t z230_block_count=1;")
    harness += ['#include "guest.h"',"#include <stdio.h>","#include <string.h>"]
    for name,*_ in C: harness.append(f"void case_{name}(GuestState*);")
    harness.append("static uint8_t mem[0x20000]; static int fails,total;")
    harness.append("static void chk(const char*n,const char*w,uint32_t got,uint32_t want){"
                   "total++;if(got!=want){fails++;printf(\"FAIL %s %s got=%08x want=%08x\\n\",n,w,got,want);}}")
    harness.append("int main(){")
    for name, thumb, asm, setup, expect, mem, memx in C:
        arr=",".join(str(b) for b in codes[name])
        harness.append("{GuestState s={0};memset(mem,0,sizeof mem);"
                       f"{{static const uint8_t code[]={{{arr}}};memcpy(mem,code,sizeof code);}}"
                       "s.mem=mem;"
                       "s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;")
        for r, v in setup.items(): harness.append(f"s.r[{r}]={v}u;")
        for a, v in mem.items():
            harness.append(f"{{uint32_t v={v}u;memcpy(mem+({a}u-0x10000),&v,4);}}")
        harness.append(f'printf("run {name}\\n");fflush(stdout);case_{name}(&s);')
        for k, v in expect.items():
            if k == "nzcv":
                harness.append(f'chk("{name}","nzcv",s.cpsr&0xf0000000u,{v}u);')
            elif k == "pc":
                harness.append(f'chk("{name}","pc",s.r[15],{v}u);')
            elif k == "exit":
                harness.append(f'chk("{name}","exit",s.exit_reason,{v}u);')
            elif k == "t":
                harness.append(f'chk("{name}","t",(s.cpsr>>5)&1,{v}u);')
            else:
                harness.append(f'chk("{name}","r{k}",s.r[{k}],{v & 0xffffffff}u);')
        for a, v in memx.items():
            harness.append(f"{{uint32_t v;memcpy(&v,mem+({a}u-0x10000),4);"
                           f'chk("{name}","mem{a:x}",v,{v}u);}}')
        harness.append("}")
    harness.append('printf("%d/%d checks passed\\n",total-fails,total);return fails!=0;}')
    open(os.path.join(HERE, "generated_cases.c"), "w").write("\n".join(gen))
    open(os.path.join(HERE, "harness.c"), "w").write("\n".join(harness))
    subprocess.run(["gcc", "-O1", "-Wall", "-Wextra", "-Wno-unused-label",
                    "-I", os.path.join(HERE, "..", "runtime"),
                    os.path.join(HERE, "..", "runtime", "runtime.c"),
                    os.path.join(HERE, "generated_cases.c"),
                    os.path.join(HERE, "harness.c"),
                    "-o", os.path.join(HERE, "test_cases")], check=True)
    r = subprocess.run([os.path.join(HERE, "test_cases")], capture_output=True, text=True, timeout=10)
    print(r.stdout, r.stderr, sep="")
    print(f"{len(C)} cases")
    return r.returncode

if __name__ == "__main__":
    sys.exit(main())
