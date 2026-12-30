#include "guest.h"
#include <stdio.h>
#include <string.h>
void case_add_imm(GuestState*);
void case_sub_borrow(GuestState*);
void case_add_overflow(GuestState*);
void case_adc_carry(GuestState*);
void case_sbc(GuestState*);
void case_rsb(GuestState*);
void case_rsc(GuestState*);
void case_cmn(GuestState*);
void case_tst_teq(GuestState*);
void case_logic_ops(GuestState*);
void case_shift_lsl_imm_carry(GuestState*);
void case_shift_lsr32(GuestState*);
void case_shift_asr32(GuestState*);
void case_shift_ror_rrx(GuestState*);
void case_shift_reg_33(GuestState*);
void case_shift_reg_0_keepc(GuestState*);
void case_imm_rotated(GuestState*);
void case_cond_exec(GuestState*);
void case_cond_hi_ls(GuestState*);
void case_mul_mla(GuestState*);
void case_umull(GuestState*);
void case_smull_smlal(GuestState*);
void case_clz(GuestState*);
void case_ldr_str_imm(GuestState*);
void case_ldr_str_post_pre_wb(GuestState*);
void case_ldrb_strb(GuestState*);
void case_half_signed(GuestState*);
void case_ldr_unaligned(GuestState*);
void case_ldr_reg_offset_shift(GuestState*);
void case_literal_pool(GuestState*);
void case_swp_swpb(GuestState*);
void case_stm_ldm_ia(GuestState*);
void case_stm_ldm_db_pushpop(GuestState*);
void case_ldm_da_ib(GuestState*);
void case_bl_bx_return(GuestState*);
void case_bx_thumb_switch(GuestState*);
void case_mov_pc_lr(GuestState*);
void case_ldr_pc_table(GuestState*);
void case_mrs_msr_flags(GuestState*);
void case_msr_mode_bank(GuestState*);
void case_th_dp(GuestState*);
void case_th_shift_alu(GuestState*);
void case_th_adc_sbc_ror(GuestState*);
void case_th_ls_imm(GuestState*);
void case_th_ls_reg_sign(GuestState*);
void case_th_push_pop_bl(GuestState*);
void case_th_cond_branch(GuestState*);
void case_th_adr_sprel(GuestState*);
void case_th_ldm_stm(GuestState*);
void case_th_hi_reg(GuestState*);
void case_ldrd_strd(GuestState*);
void case_subs_pc_lr_spsr(GuestState*);
void case_blx_imm_thumb(GuestState*);
void case_coproc_trap(GuestState*);
void case_undefined_trap(GuestState*);
void case_ldm_empty(GuestState*);
static uint8_t mem[0x20000]; static int fails,total;
static void chk(const char*n,const char*w,uint32_t got,uint32_t want){total++;if(got!=want){fails++;printf("FAIL %s %s got=%08x want=%08x\n",n,w,got,want);}}
int main(){
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={40,0,160,227,2,0,128,226,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run add_imm\n");fflush(stdout);case_add_imm(&s);
chk("add_imm","r0",s.r[0],42u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={3,0,160,227,5,16,160,227,1,32,80,224,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run sub_borrow\n");fflush(stdout);case_sub_borrow(&s);
chk("sub_borrow","r2",s.r[2],4294967294u);
chk("sub_borrow","nzcv",s.cpsr&0xf0000000u,2147483648u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={2,1,224,227,1,0,144,226,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run add_overflow\n");fflush(stdout);case_add_overflow(&s);
chk("add_overflow","r0",s.r[0],2147483648u);
chk("add_overflow","nzcv",s.cpsr&0xf0000000u,2415919104u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={0,0,224,227,1,0,144,226,0,16,160,227,0,16,161,226,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run adc_carry\n");fflush(stdout);case_adc_carry(&s);
chk("adc_carry","r0",s.r[0],0u);
chk("adc_carry","r1",s.r[1],1u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={10,0,160,227,3,16,160,227,1,0,80,225,1,32,192,224,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run sbc\n");fflush(stdout);case_sbc(&s);
chk("sbc","r2",s.r[2],7u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={3,0,160,227,10,16,96,226,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run rsb\n");fflush(stdout);case_rsb(&s);
chk("rsb","r1",s.r[1],7u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={3,0,160,227,10,16,160,227,0,0,81,225,1,32,224,224,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run rsc\n");fflush(stdout);case_rsc(&s);
chk("rsc","r2",s.r[2],7u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={0,0,224,227,1,0,112,227,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run cmn\n");fflush(stdout);case_cmn(&s);
chk("cmn","nzcv",s.cpsr&0xf0000000u,1610612736u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={240,0,160,227,15,0,16,227,240,0,48,227,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run tst_teq\n");fflush(stdout);case_tst_teq(&s);
chk("tst_teq","nzcv",s.cpsr&0xf0000000u,1073741824u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={255,0,160,227,60,16,0,226,15,32,32,226,128,48,129,227,15,64,192,227,1,80,224,225,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run logic_ops\n");fflush(stdout);case_logic_ops(&s);
chk("logic_ops","r1",s.r[1],60u);
chk("logic_ops","r2",s.r[2],240u);
chk("logic_ops","r3",s.r[3],188u);
chk("logic_ops","r4",s.r[4],240u);
chk("logic_ops","r5",s.r[5],4294967235u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={2,1,160,227,128,16,176,225,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run shift_lsl_imm_carry\n");fflush(stdout);case_shift_lsl_imm_carry(&s);
chk("shift_lsl_imm_carry","r1",s.r[1],0u);
chk("shift_lsl_imm_carry","nzcv",s.cpsr&0xf0000000u,1610612736u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={2,1,160,227,32,16,176,225,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run shift_lsr32\n");fflush(stdout);case_shift_lsr32(&s);
chk("shift_lsr32","r1",s.r[1],0u);
chk("shift_lsr32","nzcv",s.cpsr&0xf0000000u,1610612736u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={2,1,160,227,64,16,176,225,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run shift_asr32\n");fflush(stdout);case_shift_asr32(&s);
chk("shift_asr32","r1",s.r[1],4294967295u);
chk("shift_asr32","nzcv",s.cpsr&0xf0000000u,2684354560u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={3,0,160,227,0,0,80,227,96,16,176,225,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run shift_ror_rrx\n");fflush(stdout);case_shift_ror_rrx(&s);
chk("shift_ror_rrx","r1",s.r[1],2147483649u);
chk("shift_ror_rrx","nzcv",s.cpsr&0xf0000000u,2684354560u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={0,0,224,227,33,32,160,227,16,18,176,225,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run shift_reg_33\n");fflush(stdout);case_shift_reg_33(&s);
chk("shift_reg_33","r1",s.r[1],0u);
chk("shift_reg_33","nzcv",s.cpsr&0xf0000000u,1073741824u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={5,0,160,227,0,0,80,227,0,32,160,227,16,18,176,225,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run shift_reg_0_keepc\n");fflush(stdout);case_shift_reg_0_keepc(&s);
chk("shift_reg_0_keepc","r1",s.r[1],5u);
chk("shift_reg_0_keepc","nzcv",s.cpsr&0xf0000000u,536870912u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={255,4,160,227,2,17,176,227,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run imm_rotated\n");fflush(stdout);case_imm_rotated(&s);
chk("imm_rotated","r0",s.r[0],4278190080u);
chk("imm_rotated","r1",s.r[1],2147483648u);
chk("imm_rotated","nzcv",s.cpsr&0xf0000000u,2684354560u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={1,0,160,227,1,0,80,227,11,16,160,3,22,16,160,19,5,32,128,194,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run cond_exec\n");fflush(stdout);case_cond_exec(&s);
chk("cond_exec","r1",s.r[1],11u);
chk("cond_exec","r2",s.r[2],0u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={5,0,160,227,3,0,80,227,1,16,160,131,2,32,160,147,3,48,160,35,4,64,160,51,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run cond_hi_ls\n");fflush(stdout);case_cond_hi_ls(&s);
chk("cond_hi_ls","r1",s.r[1],1u);
chk("cond_hi_ls","r2",s.r[2],0u);
chk("cond_hi_ls","r3",s.r[3],3u);
chk("cond_hi_ls","r4",s.r[4],0u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={6,0,160,227,7,16,160,227,144,1,2,224,1,48,160,227,144,49,36,224,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run mul_mla\n");fflush(stdout);case_mul_mla(&s);
chk("mul_mla","r2",s.r[2],42u);
chk("mul_mla","r4",s.r[4],43u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={0,0,224,227,2,16,160,227,144,33,131,224,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run umull\n");fflush(stdout);case_umull(&s);
chk("umull","r2",s.r[2],4294967294u);
chk("umull","r3",s.r[3],1u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={2,0,224,227,4,16,160,227,144,33,195,224,1,64,160,227,0,80,160,227,144,65,229,224,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run smull_smlal\n");fflush(stdout);case_smull_smlal(&s);
chk("smull_smlal","r2",s.r[2],4294967284u);
chk("smull_smlal","r3",s.r[3],4294967295u);
chk("smull_smlal","r4",s.r[4],4294967285u);
chk("smull_smlal","r5",s.r[5],4294967295u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={15,6,160,227,16,31,111,225,0,32,160,227,18,63,111,225,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run clz\n");fflush(stdout);case_clz(&s);
chk("clz","r1",s.r[1],8u);
chk("clz","r3",s.r[3],32u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={2,24,160,227,42,0,160,227,8,0,129,229,8,32,145,229,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run ldr_str_imm\n");fflush(stdout);case_ldr_str_imm(&s);
chk("ldr_str_imm","r2",s.r[2],42u);
{uint32_t v;memcpy(&v,mem+(131080u-0x10000),4);chk("ldr_str_imm","mem20008",v,42u);}
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={2,24,160,227,7,0,160,227,4,0,129,228,4,0,161,229,4,32,145,228,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run ldr_str_post_pre_wb\n");fflush(stdout);case_ldr_str_post_pre_wb(&s);
chk("ldr_str_post_pre_wb","r1",s.r[1],131084u);
chk("ldr_str_post_pre_wb","r2",s.r[2],7u);
{uint32_t v;memcpy(&v,mem+(131072u-0x10000),4);chk("ldr_str_post_pre_wb","mem20000",v,7u);}
{uint32_t v;memcpy(&v,mem+(131080u-0x10000),4);chk("ldr_str_post_pre_wb","mem20008",v,7u);}
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={2,24,160,227,20,0,159,229,0,0,129,229,1,32,209,229,85,48,160,227,2,48,193,229,0,64,145,229,0,0,0,239,239,190,173,222};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run ldrb_strb\n");fflush(stdout);case_ldrb_strb(&s);
chk("ldrb_strb","r2",s.r[2],190u);
chk("ldrb_strb","r4",s.r[4],3730161391u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={2,24,160,227,24,0,159,229,0,0,129,229,176,32,209,225,240,48,209,225,211,64,209,225,180,32,193,225,180,80,209,225,0,0,0,239,127,255,1,128};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run half_signed\n");fflush(stdout);case_half_signed(&s);
chk("half_signed","r2",s.r[2],65407u);
chk("half_signed","r3",s.r[3],4294967167u);
chk("half_signed","r4",s.r[4],4294967168u);
chk("half_signed","r5",s.r[5],65407u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={2,24,160,227,8,0,159,229,0,0,129,229,1,32,145,229,0,0,0,239,68,51,34,17};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run ldr_unaligned\n");fflush(stdout);case_ldr_unaligned(&s);
chk("ldr_unaligned","r2",s.r[2],1141973555u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={2,24,160,227,99,0,160,227,16,0,129,229,4,48,160,227,3,33,145,231,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run ldr_reg_offset_shift\n");fflush(stdout);case_ldr_reg_offset_shift(&s);
chk("ldr_reg_offset_shift","r2",s.r[2],99u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={8,0,159,229,0,0,0,234,239,190,173,222,0,0,0,239,120,86,52,18};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run literal_pool\n");fflush(stdout);case_literal_pool(&s);
chk("literal_pool","r0",s.r[0],305419896u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={2,24,160,227,11,0,160,227,0,0,129,229,22,32,160,227,146,48,1,225,0,64,145,229,119,80,160,227,149,96,65,225,0,112,209,229,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run swp_swpb\n");fflush(stdout);case_swp_swpb(&s);
chk("swp_swpb","r3",s.r[3],11u);
chk("swp_swpb","r4",s.r[4],22u);
chk("swp_swpb","r6",s.r[6],22u);
chk("swp_swpb","r7",s.r[7],119u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={36,208,159,229,1,0,160,227,2,16,160,227,3,32,160,227,7,0,173,232,12,208,77,226,0,0,160,227,0,16,160,227,0,32,160,227,7,0,189,232,0,0,0,239,0,1,2,0};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run stm_ldm_ia\n");fflush(stdout);case_stm_ldm_ia(&s);
chk("stm_ldm_ia","r0",s.r[0],1u);
chk("stm_ldm_ia","r1",s.r[1],2u);
chk("stm_ldm_ia","r2",s.r[2],3u);
chk("stm_ldm_ia","r13",s.r[13],131340u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={24,208,159,229,9,0,160,227,8,16,160,227,3,64,45,233,0,0,160,227,0,16,160,227,3,64,189,232,0,0,0,239,0,1,2,0};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
s.r[14]=39321u;
printf("run stm_ldm_db_pushpop\n");fflush(stdout);case_stm_ldm_db_pushpop(&s);
chk("stm_ldm_db_pushpop","r0",s.r[0],9u);
chk("stm_ldm_db_pushpop","r1",s.r[1],8u);
chk("stm_ldm_db_pushpop","r14",s.r[14],39321u);
chk("stm_ldm_db_pushpop","r13",s.r[13],131328u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={16,64,159,229,5,0,160,227,6,16,160,227,3,0,132,233,12,0,20,232,0,0,0,239,16,0,2,0};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run ldm_da_ib\n");fflush(stdout);case_ldm_da_ib(&s);
chk("ldm_da_ib","r2",s.r[2],0u);
chk("ldm_da_ib","r3",s.r[3],0u);
{uint32_t v;memcpy(&v,mem+(131092u-0x10000),4);chk("ldm_da_ib","mem20014",v,5u);}
{uint32_t v;memcpy(&v,mem+(131096u-0x10000),4);chk("ldm_da_ib","mem20018",v,6u);}
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={1,0,0,235,0,16,160,225,0,0,0,239,42,0,160,227,30,255,47,225};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run bl_bx_return\n");fflush(stdout);case_bl_bx_return(&s);
chk("bl_bx_return","r0",s.r[0],42u);
chk("bl_bx_return","r1",s.r[1],42u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={5,0,143,226,16,255,47,225,0,0,0,239,7,33,0,223};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run bx_thumb_switch\n");fflush(stdout);case_bx_thumb_switch(&s);
chk("bx_thumb_switch","pc",s.r[15],65548u);
chk("bx_thumb_switch","t",(s.cpsr>>5)&1,1u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={1,0,0,235,3,16,160,227,0,0,0,239,4,0,160,227,14,240,160,225};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run mov_pc_lr\n");fflush(stdout);case_mov_pc_lr(&s);
chk("mov_pc_lr","r0",s.r[0],4u);
chk("mov_pc_lr","r1",s.r[1],3u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={1,0,0,234,5,32,160,227,0,0,0,239,2,24,160,227,20,0,79,226,0,0,129,229,0,240,145,229};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run ldr_pc_table\n");fflush(stdout);case_ldr_pc_table(&s);
chk("ldr_pc_table","r2",s.r[2],5u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={0,0,160,227,10,242,40,227,0,16,15,225,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run mrs_msr_flags\n");fflush(stdout);case_mrs_msr_flags(&s);
chk("mrs_msr_flags","r1",s.r[1],2684354579u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={20,208,159,229,210,0,160,227,0,240,33,225,12,208,159,229,211,0,160,227,0,240,33,225,0,0,0,239,0,1,2,0,0,2,2,0};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run msr_mode_bank\n");fflush(stdout);case_msr_mode_bank(&s);
chk("msr_mode_bank","r13",s.r[13],131328u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={40,32,2,48,1,56,41,40,0,223};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run th_dp\n");fflush(stdout);case_th_dp(&s);
chk("th_dp","r0",s.r[0],41u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={1,32,64,1,3,33,72,67,66,66,8,64,8,67,72,64,203,67,0,223};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run th_shift_alu\n");fflush(stdout);case_th_shift_alu(&s);
chk("th_shift_alu","r0",s.r[0],0u);
chk("th_shift_alu","r2",s.r[2],4294967200u);
chk("th_shift_alu","r3",s.r[3],4294967292u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={255,32,1,33,64,24,0,34,74,65,129,35,1,36,227,65,0,223};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run th_adc_sbc_ror\n");fflush(stdout);case_th_adc_sbc_ror(&s);
chk("th_adc_sbc_ror","r0",s.r[0],256u);
chk("th_adc_sbc_ror","r2",s.r[2],1u);
chk("th_adc_sbc_ror","r3",s.r[3],2147483712u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={4,73,42,32,136,96,138,104,72,112,75,120,136,128,140,136,0,223,0,0,0,0,2,0};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run th_ls_imm\n");fflush(stdout);case_th_ls_imm(&s);
chk("th_ls_imm","r2",s.r[2],42u);
chk("th_ls_imm","r3",s.r[3],42u);
chk("th_ls_imm","r4",s.r[4],42u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={3,73,4,72,8,96,0,37,74,95,75,87,76,91,0,223,0,0,2,0,127,255,1,128};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run th_ls_reg_sign\n");fflush(stdout);case_th_ls_reg_sign(&s);
chk("th_ls_reg_sign","r2",s.r[2],4294967167u);
chk("th_ls_reg_sign","r3",s.r[3],127u);
chk("th_ls_reg_sign","r4",s.r[4],65407u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={4,72,133,70,5,32,1,181,0,240,1,248,2,189,9,32,112,71,0,0,0,1,2,0};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
s.r[14]=39321u;
printf("run th_push_pop_bl\n");fflush(stdout);case_th_push_pop_bl(&s);
chk("th_push_pop_bl","r0",s.r[0],9u);
chk("th_push_pop_bl","r1",s.r[1],5u);
chk("th_push_pop_bl","pc",s.r[15],39320u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={1,32,1,40,1,208,2,33,0,224,3,33,0,223};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run th_cond_branch\n");fflush(stdout);case_th_cond_branch(&s);
chk("th_cond_branch","r1",s.r[1],3u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={3,160,4,73,141,70,7,33,1,145,1,154,2,171,0,223,0,0,0,0,0,1,2,0};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run th_adr_sprel\n");fflush(stdout);case_th_adr_sprel(&s);
chk("th_adr_sprel","r2",s.r[2],7u);
chk("th_adr_sprel","r3",s.r[3],131336u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={4,76,1,32,2,33,3,196,2,76,0,32,0,33,3,204,0,223,0,0,0,0,2,0};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run th_ldm_stm\n");fflush(stdout);case_th_ldm_stm(&s);
chk("th_ldm_stm","r0",s.r[0],1u);
chk("th_ldm_stm","r1",s.r[1],2u);
chk("th_ldm_stm","r4",s.r[4],131080u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={3,32,128,70,128,68,65,70,136,69,0,223};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run th_hi_reg\n");fflush(stdout);case_th_hi_reg(&s);
chk("th_hi_reg","r1",s.r[1],6u);
chk("th_hi_reg","r8",s.r[8],6u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={2,72,160,227,11,0,160,227,22,16,160,227,240,0,196,225,0,0,160,227,0,16,160,227,208,0,196,225,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run ldrd_strd\n");fflush(stdout);case_ldrd_strd(&s);
chk("ldrd_strd","r0",s.r[0],11u);
chk("ldrd_strd","r1",s.r[1],22u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={1,0,0,235,3,16,160,227,0,0,0,239,2,241,104,227,14,240,176,225};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run subs_pc_lr_spsr\n");fflush(stdout);case_subs_pc_lr_spsr(&s);
chk("subs_pc_lr_spsr","r1",s.r[1],3u);
chk("subs_pc_lr_spsr","nzcv",s.cpsr&0xf0000000u,2147483648u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={1,0,0,250,0,16,160,225,0,0,0,239,7,32,112,71};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run blx_imm_thumb\n");fflush(stdout);case_blx_imm_thumb(&s);
chk("blx_imm_thumb","t",(s.cpsr>>5)&1,1u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={16,15,17,238,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run coproc_trap\n");fflush(stdout);case_coproc_trap(&s);
chk("coproc_trap","exit",s.exit_reason,6u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={240,0,240,231,0,0,0,239};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run undefined_trap\n");fflush(stdout);case_undefined_trap(&s);
chk("undefined_trap","exit",s.exit_reason,5u);
}
{GuestState s={0};memset(mem,0,sizeof mem);{static const uint8_t code[]={2,72,160,227,12,0,159,229,0,0,132,229,0,0,180,232,9,16,160,227,0,0,0,239,153,153,0,0};memcpy(mem,code,sizeof code);}s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x10000;s.cpsr=0x13;
printf("run ldm_empty\n");fflush(stdout);case_ldm_empty(&s);
chk("ldm_empty","r1",s.r[1],0u);
chk("ldm_empty","pc",s.r[15],39320u);
}
printf("%d/%d checks passed\n",total-fails,total);return fails!=0;}