#include "guest.h"
#include <stdio.h>
#include <string.h>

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

void case_add_imm(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=40u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=2u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=a+b;cf=((uint64_t)a+b)>0xffffffffu;vf=((a^r)&(b^r))>>31;
 s->r[0]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65548u; return;
}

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

void case_sub_borrow(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=3u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=5u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=s->r[1]; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=a-b;cf=(a>=b);vf=((a^b)&(a^r))>>31;
 zr_nzcv(s,r,cf,vf);
 s->r[2]=r;}
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65552u; return;
}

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

void case_add_overflow(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=2147483648u; int shc=1;
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=~b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=1u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=a+b;cf=((uint64_t)a+b)>0xffffffffu;vf=((a^r)&(b^r))>>31;
 zr_nzcv(s,r,cf,vf);
 s->r[0]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65548u; return;
}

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

void case_adc_carry(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=0u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=~b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=1u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=a+b;cf=((uint64_t)a+b)>0xffffffffu;vf=((a^r)&(b^r))>>31;
 zr_nzcv(s,r,cf,vf);
 s->r[0]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=0u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {uint32_t a=s->r[1]; int cin=(s->cpsr>>29)&1;
 uint32_t b=0u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 {uint64_t t=(uint64_t)a+b+cin;r=(uint32_t)t;cf=t>0xffffffffu;vf=((a^r)&(b^r))>>31;}
 s->r[1]=r;}
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65556u; return;
}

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

void case_sbc(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=10u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=3u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=s->r[1]; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=a-b;cf=(a>=b);vf=((a^b)&(a^r))>>31;
 zr_nzcv(s,r,cf,vf);
 }
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=s->r[1]; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 {uint64_t t=(uint64_t)a-b-(1-cin);r=(uint32_t)t;cf=!(t>>63);vf=((a^b)&(a^r))>>31;}
 s->r[2]=r;}
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65556u; return;
}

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

void case_rsb(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=3u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=10u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b-a;cf=(b>=a);vf=((b^a)&(b^r))>>31;
 s->r[1]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65548u; return;
}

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

void case_rsc(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=3u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=10u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {uint32_t a=s->r[1]; int cin=(s->cpsr>>29)&1;
 uint32_t b=s->r[0]; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=a-b;cf=(a>=b);vf=((a^b)&(a^r))>>31;
 zr_nzcv(s,r,cf,vf);
 }
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=s->r[1]; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 {uint64_t t=(uint64_t)b-a-(1-cin);r=(uint32_t)t;cf=!(t>>63);vf=((b^a)&(b^r))>>31;}
 s->r[2]=r;}
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65556u; return;
}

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

void case_cmn(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=0u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=~b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=1u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=a+b;cf=((uint64_t)a+b)>0xffffffffu;vf=((a^r)&(b^r))>>31;
 zr_nzcv(s,r,cf,vf);
 }
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65548u; return;
}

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

void case_tst_teq(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=240u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=15u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=a&b;
 zr_nzcv(s,r,cf,vf);
 }
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=240u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=a^b;
 zr_nzcv(s,r,cf,vf);
 }
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65552u; return;
}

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

void case_logic_ops(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=255u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=60u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=a&b;
 s->r[1]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=15u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=a^b;
 s->r[2]=r;}
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {uint32_t a=s->r[1]; int cin=(s->cpsr>>29)&1;
 uint32_t b=128u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=a|b;
 s->r[3]=r;}
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=15u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=a&~b;
 s->r[4]=r;}
 goto L_00010014;
L_00010014: s->r[15]=65560u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=s->r[1]; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=~b;
 s->r[5]=r;}
 goto L_00010018;
L_00010018: s->r[15]=65564u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65564u; return;
}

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

void case_shift_lsl_imm_carry(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=2147483648u; int shc=1;
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=s->r[0]<<1; int shc=(s->r[0]>>31)&1;
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 zr_nzcv(s,r,cf,vf);
 s->r[1]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65548u; return;
}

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

void case_shift_lsr32(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=2147483648u; int shc=1;
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=0; int shc=s->r[0]>>31;
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 zr_nzcv(s,r,cf,vf);
 s->r[1]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65548u; return;
}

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

void case_shift_asr32(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=2147483648u; int shc=1;
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=(int32_t)s->r[0]<0?0xffffffffu:0; int shc=s->r[0]>>31;
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 zr_nzcv(s,r,cf,vf);
 s->r[1]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65548u; return;
}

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

void case_shift_ror_rrx(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=3u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=0u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=a-b;cf=(a>=b);vf=((a^b)&(a^r))>>31;
 zr_nzcv(s,r,cf,vf);
 }
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=(((s->cpsr>>29)&1)<<31)|(s->r[0]>>1); int shc=s->r[0]&1;
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 zr_nzcv(s,r,cf,vf);
 s->r[1]=r;}
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65552u; return;
}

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

void case_shift_reg_33(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=0u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=~b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=33u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[2]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t rm=s->r[0], amt=s->r[2]&0xffu, b; int shc;
 if(!amt){b=rm;shc=((s->cpsr>>29)&1);}else if(amt<32){b=rm<<amt;shc=(rm>>(32-amt))&1;}else if(amt==32){b=0;shc=rm&1;}else{b=0;shc=0;}
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 zr_nzcv(s,r,cf,vf);
 s->r[1]=r;}
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65552u; return;
}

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

void case_shift_reg_0_keepc(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=5u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=0u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=a-b;cf=(a>=b);vf=((a^b)&(a^r))>>31;
 zr_nzcv(s,r,cf,vf);
 }
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=0u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[2]=r;}
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t rm=s->r[0], amt=s->r[2]&0xffu, b; int shc;
 if(!amt){b=rm;shc=((s->cpsr>>29)&1);}else if(amt<32){b=rm<<amt;shc=(rm>>(32-amt))&1;}else if(amt==32){b=0;shc=rm&1;}else{b=0;shc=0;}
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 zr_nzcv(s,r,cf,vf);
 s->r[1]=r;}
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65556u; return;
}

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

void case_imm_rotated(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=4278190080u; int shc=1;
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=2147483648u; int shc=1;
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 zr_nzcv(s,r,cf,vf);
 s->r[1]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65548u; return;
}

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

void case_cond_exec(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=1u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=1u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=a-b;cf=(a>=b);vf=((a^b)&(a^r))>>31;
 zr_nzcv(s,r,cf,vf);
 }
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 if(((s->cpsr>>30)&1)){
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=11u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 }
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 if(!((s->cpsr>>30)&1)){
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=22u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 }
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 if((!((s->cpsr>>30)&1)&&((s->cpsr>>31)&1)==((s->cpsr>>28)&1))){
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=5u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=a+b;cf=((uint64_t)a+b)>0xffffffffu;vf=((a^r)&(b^r))>>31;
 s->r[2]=r;}
 }
 goto L_00010014;
L_00010014: s->r[15]=65560u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65560u; return;
}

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

void case_cond_hi_ls(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=5u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=3u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=a-b;cf=(a>=b);vf=((a^b)&(a^r))>>31;
 zr_nzcv(s,r,cf,vf);
 }
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 if((((s->cpsr>>29)&1)&&!((s->cpsr>>30)&1))){
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=1u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 }
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 if((!((s->cpsr>>29)&1)||((s->cpsr>>30)&1))){
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=2u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[2]=r;}
 }
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 if(((s->cpsr>>29)&1)){
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=3u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[3]=r;}
 }
 goto L_00010014;
L_00010014: s->r[15]=65560u; s->cycles++;
 if(!((s->cpsr>>29)&1)){
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=4u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[4]=r;}
 }
 goto L_00010018;
L_00010018: s->r[15]=65564u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65564u; return;
}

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

void case_mul_mla(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=6u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=7u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {uint32_t r=s->r[0]*s->r[1];s->r[2]=r;
 }
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=1u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[3]=r;}
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 {uint32_t r=s->r[0]*s->r[1]+s->r[3];s->r[4]=r;
 }
 goto L_00010014;
L_00010014: s->r[15]=65560u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65560u; return;
}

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

void case_umull(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=0u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=~b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=2u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {uint64_t r=(uint64_t)s->r[0]*s->r[1];s->r[2]=(uint32_t)r;s->r[3]=(uint32_t)(r>>32);
 }
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65552u; return;
}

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

void case_smull_smlal(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=2u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=~b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=4u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {uint64_t r=(uint64_t)((int64_t)(int32_t)s->r[0]*(int32_t)s->r[1]);s->r[2]=(uint32_t)r;s->r[3]=(uint32_t)(r>>32);
 }
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=1u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[4]=r;}
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=0u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[5]=r;}
 goto L_00010014;
L_00010014: s->r[15]=65560u; s->cycles++;
 {uint64_t r=(uint64_t)((int64_t)(int32_t)s->r[0]*(int32_t)s->r[1])+(((uint64_t)s->r[5]<<32)|s->r[4]);s->r[4]=(uint32_t)r;s->r[5]=(uint32_t)(r>>32);
 }
 goto L_00010018;
L_00010018: s->r[15]=65564u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65564u; return;
}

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

void case_clz(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=15728640u; int shc=0;
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 s->r[1]=zr_clz(s->r[0]);
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=0u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[2]=r;}
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 s->r[3]=zr_clz(s->r[2]);
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65556u; return;
}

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

void case_ldr_str_imm(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=131072u; int shc=0;
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=42u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {
 uint32_t base=s->r[1], off=8u;
 uint32_t addr=base+off;
 z230_write32(s,addr,s->r[0]);
 if(s->exit_reason)return;}
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {
 uint32_t base=s->r[1], off=8u;
 uint32_t addr=base+off;
 uint32_t v=zr_ror(z230_read32(s,addr),(addr&3)*8);
 if(s->exit_reason)return;
 s->r[2]=v;}
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65556u; return;
}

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

void case_ldr_str_post_pre_wb(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=131072u; int shc=0;
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=7u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {
 uint32_t base=s->r[1], off=4u;
 uint32_t addr=base+off;
 uint32_t ea=base; base=addr; addr=ea;
 s->r[1]=base;
 z230_write32(s,addr,s->r[0]);
 if(s->exit_reason)return;}
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {
 uint32_t base=s->r[1], off=4u;
 uint32_t addr=base+off;
 s->r[1]=addr;
 z230_write32(s,addr,s->r[0]);
 if(s->exit_reason)return;}
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 {
 uint32_t base=s->r[1], off=4u;
 uint32_t addr=base+off;
 uint32_t ea=base; base=addr; addr=ea;
 s->r[1]=base;
 uint32_t v=zr_ror(z230_read32(s,addr),(addr&3)*8);
 if(s->exit_reason)return;
 s->r[2]=v;}
 goto L_00010014;
L_00010014: s->r[15]=65560u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65560u; return;
}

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

void case_ldrb_strb(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=131072u; int shc=0;
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {
 uint32_t base=65548u, off=20u;
 uint32_t addr=base+off;
 uint32_t v=zr_ror(z230_read32(s,addr),(addr&3)*8);
 if(s->exit_reason)return;
 s->r[0]=v;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {
 uint32_t base=s->r[1], off=0u;
 uint32_t addr=base+off;
 z230_write32(s,addr,s->r[0]);
 if(s->exit_reason)return;}
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {
 uint32_t base=s->r[1], off=1u;
 uint32_t addr=base+off;
 uint32_t v=z230_read8(s,addr);
 if(s->exit_reason)return;
 s->r[2]=v;}
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=85u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[3]=r;}
 goto L_00010014;
L_00010014: s->r[15]=65560u; s->cycles++;
 {
 uint32_t base=s->r[1], off=2u;
 uint32_t addr=base+off;
 z230_write8(s,addr,(uint8_t)s->r[3]);
 if(s->exit_reason)return;}
 goto L_00010018;
L_00010018: s->r[15]=65564u; s->cycles++;
 {
 uint32_t base=s->r[1], off=0u;
 uint32_t addr=base+off;
 uint32_t v=zr_ror(z230_read32(s,addr),(addr&3)*8);
 if(s->exit_reason)return;
 s->r[4]=v;}
 goto L_0001001c;
L_0001001c: s->r[15]=65568u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65568u; return;
}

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

void case_half_signed(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=131072u; int shc=0;
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {
 uint32_t base=65548u, off=24u;
 uint32_t addr=base+off;
 uint32_t v=zr_ror(z230_read32(s,addr),(addr&3)*8);
 if(s->exit_reason)return;
 s->r[0]=v;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {
 uint32_t base=s->r[1], off=0u;
 uint32_t addr=base+off;
 z230_write32(s,addr,s->r[0]);
 if(s->exit_reason)return;}
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {
 uint32_t base=s->r[1], off=0u;
 uint32_t addr=base+off;
 uint32_t v=z230_read16(s,addr);
 if(s->exit_reason)return;
 s->r[2]=v;}
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 {
 uint32_t base=s->r[1], off=0u;
 uint32_t addr=base+off;
 uint32_t v=(uint32_t)(int32_t)(int16_t)z230_read16(s,addr);
 if(s->exit_reason)return;
 s->r[3]=v;}
 goto L_00010014;
L_00010014: s->r[15]=65560u; s->cycles++;
 {
 uint32_t base=s->r[1], off=3u;
 uint32_t addr=base+off;
 uint32_t v=(uint32_t)(int32_t)(int8_t)z230_read8(s,addr);
 if(s->exit_reason)return;
 s->r[4]=v;}
 goto L_00010018;
L_00010018: s->r[15]=65564u; s->cycles++;
 {
 uint32_t base=s->r[1], off=4u;
 uint32_t addr=base+off;
 z230_write16(s,addr,(uint16_t)s->r[2]);
 if(s->exit_reason)return;}
 goto L_0001001c;
L_0001001c: s->r[15]=65568u; s->cycles++;
 {
 uint32_t base=s->r[1], off=4u;
 uint32_t addr=base+off;
 uint32_t v=z230_read16(s,addr);
 if(s->exit_reason)return;
 s->r[5]=v;}
 goto L_00010020;
L_00010020: s->r[15]=65572u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65572u; return;
}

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

void case_ldr_unaligned(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=131072u; int shc=0;
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {
 uint32_t base=65548u, off=8u;
 uint32_t addr=base+off;
 uint32_t v=zr_ror(z230_read32(s,addr),(addr&3)*8);
 if(s->exit_reason)return;
 s->r[0]=v;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {
 uint32_t base=s->r[1], off=0u;
 uint32_t addr=base+off;
 z230_write32(s,addr,s->r[0]);
 if(s->exit_reason)return;}
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {
 uint32_t base=s->r[1], off=1u;
 uint32_t addr=base+off;
 uint32_t v=zr_ror(z230_read32(s,addr),(addr&3)*8);
 if(s->exit_reason)return;
 s->r[2]=v;}
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65556u; return;
}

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

void case_ldr_reg_offset_shift(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=131072u; int shc=0;
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=99u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {
 uint32_t base=s->r[1], off=16u;
 uint32_t addr=base+off;
 z230_write32(s,addr,s->r[0]);
 if(s->exit_reason)return;}
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=4u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[3]=r;}
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 {
 uint32_t b=s->r[3]<<2; int shc=(s->r[3]>>30)&1;
 uint32_t base=s->r[1], off=b;
 uint32_t addr=base+off;
 uint32_t v=zr_ror(z230_read32(s,addr),(addr&3)*8);
 if(s->exit_reason)return;
 s->r[2]=v;}
 goto L_00010014;
L_00010014: s->r[15]=65560u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65560u; return;
}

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

void case_literal_pool(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {
 uint32_t base=65544u, off=8u;
 uint32_t addr=base+off;
 uint32_t v=zr_ror(z230_read32(s,addr),(addr&3)*8);
 if(s->exit_reason)return;
 s->r[0]=v;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 s->cpsr=(s->cpsr&~0x20u)|(0u);
 s->r[15]=65548u;
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65552u; return;
}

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

void case_swp_swpb(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=131072u; int shc=0;
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=11u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {
 uint32_t base=s->r[1], off=0u;
 uint32_t addr=base+off;
 z230_write32(s,addr,s->r[0]);
 if(s->exit_reason)return;}
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=22u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[2]=r;}
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 {uint32_t addr=s->r[1];uint32_t v=zr_ror(z230_read32(s,addr),(addr&3)*8);z230_write32(s,addr,s->r[2]);s->r[3]=v;}
 goto L_00010014;
L_00010014: s->r[15]=65560u; s->cycles++;
 {
 uint32_t base=s->r[1], off=0u;
 uint32_t addr=base+off;
 uint32_t v=zr_ror(z230_read32(s,addr),(addr&3)*8);
 if(s->exit_reason)return;
 s->r[4]=v;}
 goto L_00010018;
L_00010018: s->r[15]=65564u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=119u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[5]=r;}
 goto L_0001001c;
L_0001001c: s->r[15]=65568u; s->cycles++;
 {uint32_t addr=s->r[1];uint32_t v=z230_read8(s,addr);z230_write8(s,addr,(uint8_t)s->r[5]);s->r[6]=v;}
 goto L_00010020;
L_00010020: s->r[15]=65572u; s->cycles++;
 {
 uint32_t base=s->r[1], off=0u;
 uint32_t addr=base+off;
 uint32_t v=z230_read8(s,addr);
 if(s->exit_reason)return;
 s->r[7]=v;}
 goto L_00010024;
L_00010024: s->r[15]=65576u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65576u; return;
}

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

void case_stm_ldm_ia(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {
 uint32_t base=65544u, off=36u;
 uint32_t addr=base+off;
 uint32_t v=zr_ror(z230_read32(s,addr),(addr&3)*8);
 if(s->exit_reason)return;
 s->r[13]=v;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=1u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=2u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=3u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[2]=r;}
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 {uint32_t base=s->r[13]; uint32_t addr=base+0u;
 s->r[13]=base+12u;
 z230_write32(s,addr+0u,s->r[0]);
 z230_write32(s,addr+4u,s->r[1]);
 z230_write32(s,addr+8u,s->r[2]);
 if(s->exit_reason)return;
 }
 goto L_00010014;
L_00010014: s->r[15]=65560u; s->cycles++;
 {uint32_t a=s->r[13]; int cin=(s->cpsr>>29)&1;
 uint32_t b=12u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=a-b;cf=(a>=b);vf=((a^b)&(a^r))>>31;
 s->r[13]=r;}
 goto L_00010018;
L_00010018: s->r[15]=65564u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=0u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_0001001c;
L_0001001c: s->r[15]=65568u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=0u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_00010020;
L_00010020: s->r[15]=65572u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=0u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[2]=r;}
 goto L_00010024;
L_00010024: s->r[15]=65576u; s->cycles++;
 {uint32_t base=s->r[13]; uint32_t addr=base+0u;
 s->r[13]=base+12u;
 s->r[0]=z230_read32(s,addr+0u);
 s->r[1]=z230_read32(s,addr+4u);
 s->r[2]=z230_read32(s,addr+8u);
 if(s->exit_reason)return;
 }
 goto L_00010028;
L_00010028: s->r[15]=65580u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65580u; return;
}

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

void case_stm_ldm_db_pushpop(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {
 uint32_t base=65544u, off=24u;
 uint32_t addr=base+off;
 uint32_t v=zr_ror(z230_read32(s,addr),(addr&3)*8);
 if(s->exit_reason)return;
 s->r[13]=v;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=9u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=8u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {uint32_t base=s->r[13]; uint32_t addr=base-12u;
 s->r[13]=base-12u;
 z230_write32(s,addr+0u,s->r[0]);
 z230_write32(s,addr+4u,s->r[1]);
 z230_write32(s,addr+8u,s->r[14]);
 if(s->exit_reason)return;
 }
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=0u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010014;
L_00010014: s->r[15]=65560u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=0u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_00010018;
L_00010018: s->r[15]=65564u; s->cycles++;
 {uint32_t base=s->r[13]; uint32_t addr=base+0u;
 s->r[13]=base+12u;
 s->r[0]=z230_read32(s,addr+0u);
 s->r[1]=z230_read32(s,addr+4u);
 s->r[14]=z230_read32(s,addr+8u);
 if(s->exit_reason)return;
 }
 goto L_0001001c;
L_0001001c: s->r[15]=65568u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65568u; return;
}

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

void case_ldm_da_ib(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {
 uint32_t base=65544u, off=16u;
 uint32_t addr=base+off;
 uint32_t v=zr_ror(z230_read32(s,addr),(addr&3)*8);
 if(s->exit_reason)return;
 s->r[4]=v;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=5u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=6u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {uint32_t base=s->r[4]; uint32_t addr=base+4u;
 z230_write32(s,addr+0u,s->r[0]);
 z230_write32(s,addr+4u,s->r[1]);
 if(s->exit_reason)return;
 }
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 {uint32_t base=s->r[4]; uint32_t addr=base-4u;
 s->r[2]=z230_read32(s,addr+0u);
 s->r[3]=z230_read32(s,addr+4u);
 if(s->exit_reason)return;
 }
 goto L_00010014;
L_00010014: s->r[15]=65560u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65560u; return;
}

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

void case_bl_bx_return(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 s->r[14]=65540u;
 s->cpsr=(s->cpsr&~0x20u)|(0u);
 s->r[15]=65548u;
 goto L_0001000c;
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=s->r[0]; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=42u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 {uint32_t bt=s->r[14]; int th=bt&1; bt&=~1u;
  s->cpsr=(s->cpsr&~0x20u)|(th?0x20u:0u); s->r[15]=bt;
 if(th==0) switch(bt){
 case 65536u: goto L_00010000;
 case 65540u: goto L_00010004;
 case 65544u: goto L_00010008;
 case 65548u: goto L_0001000c;
 case 65552u: goto L_00010010;
 default: break;}
  return;}
}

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

void case_bx_thumb_switch(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=65544u; int cin=(s->cpsr>>29)&1;
 uint32_t b=5u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=a+b;cf=((uint64_t)a+b)>0xffffffffu;vf=((a^r)&(b^r))>>31;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t bt=s->r[0]; int th=bt&1; bt&=~1u;
  s->cpsr=(s->cpsr&~0x20u)|(th?0x20u:0u); s->r[15]=bt;
 if(th==0) switch(bt){
 case 65536u: goto L_00010000;
 case 65540u: goto L_00010004;
 default: break;}
  return;}
}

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

void case_mov_pc_lr(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 s->r[14]=65540u;
 s->cpsr=(s->cpsr&~0x20u)|(0u);
 s->r[15]=65548u;
 goto L_0001000c;
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=3u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=4u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=s->r[14]; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 uint32_t t=r;
 {uint32_t bt=t; int th=bt&1; bt&=~1u;
  s->cpsr=(s->cpsr&~0x20u)|(th?0x20u:0u); s->r[15]=bt;
 if(th==0) switch(bt){
 case 65536u: goto L_00010000;
 case 65540u: goto L_00010004;
 case 65544u: goto L_00010008;
 case 65548u: goto L_0001000c;
 case 65552u: goto L_00010010;
 default: break;}
  return;}
 }
}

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

void case_ldr_pc_table(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 s->cpsr=(s->cpsr&~0x20u)|(0u);
 s->r[15]=65548u;
 goto L_0001000c;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=5u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[2]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=131072u; int shc=0;
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 {uint32_t a=65560u; int cin=(s->cpsr>>29)&1;
 uint32_t b=20u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=a-b;cf=(a>=b);vf=((a^b)&(a^r))>>31;
 s->r[0]=r;}
 goto L_00010014;
L_00010014: s->r[15]=65560u; s->cycles++;
 {
 uint32_t base=s->r[1], off=0u;
 uint32_t addr=base+off;
 z230_write32(s,addr,s->r[0]);
 if(s->exit_reason)return;}
 goto L_00010018;
L_00010018: s->r[15]=65564u; s->cycles++;
 {
 uint32_t base=s->r[1], off=0u;
 uint32_t addr=base+off;
 uint32_t v=zr_ror(z230_read32(s,addr),(addr&3)*8);
 if(s->exit_reason)return;
 uint32_t t=v;
 {uint32_t bt=t; int th=bt&1; bt&=~1u;
  s->cpsr=(s->cpsr&~0x20u)|(th?0x20u:0u); s->r[15]=bt;
 if(th==0) switch(bt){
 case 65536u: goto L_00010000;
 case 65540u: goto L_00010004;
 case 65544u: goto L_00010008;
 case 65548u: goto L_0001000c;
 case 65552u: goto L_00010010;
 case 65556u: goto L_00010014;
 case 65560u: goto L_00010018;
 default: break;}
  return;}
 }
}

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

void case_mrs_msr_flags(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=0u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 z230_set_cpsr(s,2684354560u,4278190080u);
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 s->r[1]=s->cpsr;
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65552u; return;
}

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

void case_msr_mode_bank(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {
 uint32_t base=65544u, off=20u;
 uint32_t addr=base+off;
 uint32_t v=zr_ror(z230_read32(s,addr),(addr&3)*8);
 if(s->exit_reason)return;
 s->r[13]=v;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=210u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 z230_set_cpsr(s,s->r[0],255u);
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {
 uint32_t base=65556u, off=12u;
 uint32_t addr=base+off;
 uint32_t v=zr_ror(z230_read32(s,addr),(addr&3)*8);
 if(s->exit_reason)return;
 s->r[13]=v;}
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=211u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010014;
L_00010014: s->r[15]=65560u; s->cycles++;
 z230_set_cpsr(s,s->r[0],255u);
 goto L_00010018;
L_00010018: s->r[15]=65564u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65564u; return;
}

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

void case_th_dp(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65538u; s->cycles++;
 s->r[0]=40u;zr_nz(s,40u);
 goto L_00010002;
L_00010002: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0],b=2u,r=a+b;zr_nzcv(s,r,((uint64_t)a+b)>0xffffffffu,((a^r)&(b^r))>>31);
 s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65542u; s->cycles++;
 {uint32_t a=s->r[0],b=1u,r=a-b;zr_nzcv(s,r,a>=b,((a^b)&(a^r))>>31);
 s->r[0]=r;}
 goto L_00010006;
L_00010006: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0],b=41u,r=a-b;zr_nzcv(s,r,a>=b,((a^b)&(a^r))>>31);
 }
 goto L_00010008;
L_00010008: s->r[15]=65546u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65546u; return;
}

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

void case_th_shift_alu(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65538u; s->cycles++;
 s->r[0]=1u;zr_nz(s,1u);
 goto L_00010002;
L_00010002: s->r[15]=65540u; s->cycles++;
 {uint32_t rm=s->r[0],r=rm<<5;int cf=5?((rm>>27)&1):((s->cpsr>>29)&1);zr_nz(s,r);s->cpsr=(s->cpsr&~0x20000000u)|((uint32_t)cf<<29);s->r[0]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65542u; s->cycles++;
 s->r[1]=3u;zr_nz(s,3u);
 goto L_00010006;
L_00010006: s->r[15]=65544u; s->cycles++;
 {uint32_t r=s->r[0]*s->r[1];zr_nz(s,r);s->r[0]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65546u; s->cycles++;
 {uint32_t b=s->r[0],r=0-b;zr_nzcv(s,r,b==0,((0^b)&(0^r))>>31);s->r[2]=r;}
 goto L_0001000a;
L_0001000a: s->r[15]=65548u; s->cycles++;
 {uint32_t r=s->r[0]&s->r[1];zr_nz(s,r);s->r[0]=r;}
 goto L_0001000c;
L_0001000c: s->r[15]=65550u; s->cycles++;
 {uint32_t r=s->r[0]|s->r[1];zr_nz(s,r);s->r[0]=r;}
 goto L_0001000e;
L_0001000e: s->r[15]=65552u; s->cycles++;
 {uint32_t r=s->r[0]^s->r[1];zr_nz(s,r);s->r[0]=r;}
 goto L_00010010;
L_00010010: s->r[15]=65554u; s->cycles++;
 {uint32_t r=~s->r[1];zr_nz(s,r);s->r[3]=r;}
 goto L_00010012;
L_00010012: s->r[15]=65556u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65556u; return;
}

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

void case_th_adc_sbc_ror(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65538u; s->cycles++;
 s->r[0]=255u;zr_nz(s,255u);
 goto L_00010002;
L_00010002: s->r[15]=65540u; s->cycles++;
 s->r[1]=1u;zr_nz(s,1u);
 goto L_00010004;
L_00010004: s->r[15]=65542u; s->cycles++;
 {uint32_t a=s->r[0],b=s->r[1],r=a+b;zr_nzcv(s,r,((uint64_t)a+b)>0xffffffffu,((a^r)&(b^r))>>31);
 s->r[0]=r;}
 goto L_00010006;
L_00010006: s->r[15]=65544u; s->cycles++;
 s->r[2]=0u;zr_nz(s,0u);
 goto L_00010008;
L_00010008: s->r[15]=65546u; s->cycles++;
 {uint32_t a=s->r[2],b=s->r[1];uint64_t t=(uint64_t)a+b+((s->cpsr>>29)&1);uint32_t r=(uint32_t)t;zr_nzcv(s,r,t>0xffffffffu,((a^r)&(b^r))>>31);s->r[2]=r;}
 goto L_0001000a;
L_0001000a: s->r[15]=65548u; s->cycles++;
 s->r[3]=129u;zr_nz(s,129u);
 goto L_0001000c;
L_0001000c: s->r[15]=65550u; s->cycles++;
 s->r[4]=1u;zr_nz(s,1u);
 goto L_0001000e;
L_0001000e: s->r[15]=65552u; s->cycles++;
 {uint32_t amt=s->r[4]&0xff,rmv=s->r[3],r;int cf;if(!amt){r=rmv;cf=((s->cpsr>>29)&1);}else{r=zr_ror(rmv,amt&31);cf=r>>31;}zr_nz(s,r);s->cpsr=(s->cpsr&~0x20000000u)|((uint32_t)cf<<29);s->r[3]=r;}
 goto L_00010010;
L_00010010: s->r[15]=65554u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65554u; return;
}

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

void case_th_ls_imm(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65538u; s->cycles++;
 s->r[1]=z230_read32(s,65556u);if(s->exit_reason)return;
 goto L_00010002;
L_00010002: s->r[15]=65540u; s->cycles++;
 s->r[0]=42u;zr_nz(s,42u);
 goto L_00010004;
L_00010004: s->r[15]=65542u; s->cycles++;
 z230_write32(s,(s->r[1]+8u),s->r[0]);
 if(s->exit_reason)return;
 goto L_00010006;
L_00010006: s->r[15]=65544u; s->cycles++;
 s->r[2]=zr_ror(z230_read32(s,(s->r[1]+8u)),((s->r[1]+8u)&3)*8);
 if(s->exit_reason)return;
 goto L_00010008;
L_00010008: s->r[15]=65546u; s->cycles++;
 z230_write8(s,(s->r[1]+1u),(uint8_t)s->r[0]);
 if(s->exit_reason)return;
 goto L_0001000a;
L_0001000a: s->r[15]=65548u; s->cycles++;
 s->r[3]=z230_read8(s,(s->r[1]+1u));
 if(s->exit_reason)return;
 goto L_0001000c;
L_0001000c: s->r[15]=65550u; s->cycles++;
 z230_write16(s,(s->r[1]+4u),(uint16_t)s->r[0]);
 if(s->exit_reason)return;
 goto L_0001000e;
L_0001000e: s->r[15]=65552u; s->cycles++;
 s->r[4]=z230_read16(s,(s->r[1]+4u));
 if(s->exit_reason)return;
 goto L_00010010;
L_00010010: s->r[15]=65554u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65554u; return;
}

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

void case_th_ls_reg_sign(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65538u; s->cycles++;
 s->r[1]=z230_read32(s,65552u);if(s->exit_reason)return;
 goto L_00010002;
L_00010002: s->r[15]=65540u; s->cycles++;
 s->r[0]=z230_read32(s,65556u);if(s->exit_reason)return;
 goto L_00010004;
L_00010004: s->r[15]=65542u; s->cycles++;
 z230_write32(s,(s->r[1]+0u),s->r[0]);
 if(s->exit_reason)return;
 goto L_00010006;
L_00010006: s->r[15]=65544u; s->cycles++;
 s->r[5]=0u;zr_nz(s,0u);
 goto L_00010008;
L_00010008: s->r[15]=65546u; s->cycles++;
 s->r[2]=(uint32_t)(int32_t)(int16_t)z230_read16(s,(s->r[1]+s->r[5]));
 if(s->exit_reason)return;
 goto L_0001000a;
L_0001000a: s->r[15]=65548u; s->cycles++;
 s->r[3]=(uint32_t)(int32_t)(int8_t)z230_read8(s,(s->r[1]+s->r[5]));
 if(s->exit_reason)return;
 goto L_0001000c;
L_0001000c: s->r[15]=65550u; s->cycles++;
 s->r[4]=z230_read16(s,(s->r[1]+s->r[5]));
 if(s->exit_reason)return;
 goto L_0001000e;
L_0001000e: s->r[15]=65552u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65552u; return;
}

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

void case_th_push_pop_bl(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65538u; s->cycles++;
 s->r[0]=z230_read32(s,65556u);if(s->exit_reason)return;
 goto L_00010002;
L_00010002: s->r[15]=65540u; s->cycles++;
 s->r[13]=s->r[0];
 goto L_00010004;
L_00010004: s->r[15]=65542u; s->cycles++;
 s->r[0]=5u;zr_nz(s,5u);
 goto L_00010006;
L_00010006: s->r[15]=65544u; s->cycles++;
 {uint32_t addr=s->r[13]-8u;s->r[13]=addr;
 z230_write32(s,addr+0u,s->r[0]);
 z230_write32(s,addr+4u,s->r[14]);
 if(s->exit_reason)return;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 s->r[14]=65549u;
 s->cpsr=(s->cpsr&~0x20u)|(32u);
 s->r[15]=65550u;
 goto L_0001000e;
L_0001000c: s->r[15]=65550u; s->cycles++;
 {uint32_t addr=s->r[13];s->r[13]=addr+8u;
 s->r[1]=z230_read32(s,addr+0u);
 uint32_t pcv=z230_read32(s,addr+4u);
 if(s->exit_reason)return;
 uint32_t t=pcv;
 {uint32_t bt=t; int th=bt&1; bt&=~1u;
  s->cpsr=(s->cpsr&~0x20u)|(th?0x20u:0u); s->r[15]=bt;
 if(th==1) switch(bt){
 case 65536u: goto L_00010000;
 case 65538u: goto L_00010002;
 case 65540u: goto L_00010004;
 case 65542u: goto L_00010006;
 case 65544u: goto L_00010008;
 case 65548u: goto L_0001000c;
 case 65550u: goto L_0001000e;
 case 65552u: goto L_00010010;
 default: break;}
  return;}
 }
L_0001000e: s->r[15]=65552u; s->cycles++;
 s->r[0]=9u;zr_nz(s,9u);
 goto L_00010010;
L_00010010: s->r[15]=65554u; s->cycles++;
 {uint32_t bt=s->r[14]; int th=bt&1; bt&=~1u;
  s->cpsr=(s->cpsr&~0x20u)|(th?0x20u:0u); s->r[15]=bt;
 if(th==1) switch(bt){
 case 65536u: goto L_00010000;
 case 65538u: goto L_00010002;
 case 65540u: goto L_00010004;
 case 65542u: goto L_00010006;
 case 65544u: goto L_00010008;
 case 65548u: goto L_0001000c;
 case 65550u: goto L_0001000e;
 case 65552u: goto L_00010010;
 default: break;}
  return;}
}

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

void case_th_cond_branch(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65538u; s->cycles++;
 s->r[0]=1u;zr_nz(s,1u);
 goto L_00010002;
L_00010002: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0],b=1u,r=a-b;zr_nzcv(s,r,a>=b,((a^b)&(a^r))>>31);
 }
 goto L_00010004;
L_00010004: s->r[15]=65542u; s->cycles++;
 if(((s->cpsr>>30)&1)){
 s->cpsr=(s->cpsr&~0x20u)|(32u);
 s->r[15]=65546u;
 goto L_0001000a;
 }
 goto L_00010006;
L_00010006: s->r[15]=65544u; s->cycles++;
 s->r[1]=2u;zr_nz(s,2u);
 goto L_00010008;
L_00010008: s->r[15]=65546u; s->cycles++;
 s->cpsr=(s->cpsr&~0x20u)|(32u);
 s->r[15]=65548u;
 goto L_0001000c;
L_0001000a: s->r[15]=65548u; s->cycles++;
 s->r[1]=3u;zr_nz(s,3u);
 goto L_0001000c;
L_0001000c: s->r[15]=65550u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65550u; return;
}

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

void case_th_adr_sprel(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65538u; s->cycles++;
 s->r[0]=65552u;
 goto L_00010002;
L_00010002: s->r[15]=65540u; s->cycles++;
 s->r[1]=z230_read32(s,65556u);if(s->exit_reason)return;
 goto L_00010004;
L_00010004: s->r[15]=65542u; s->cycles++;
 s->r[13]=s->r[1];
 goto L_00010006;
L_00010006: s->r[15]=65544u; s->cycles++;
 s->r[1]=7u;zr_nz(s,7u);
 goto L_00010008;
L_00010008: s->r[15]=65546u; s->cycles++;
 z230_write32(s,(s->r[13]+4u),s->r[1]);
 if(s->exit_reason)return;
 goto L_0001000a;
L_0001000a: s->r[15]=65548u; s->cycles++;
 s->r[2]=zr_ror(z230_read32(s,(s->r[13]+4u)),((s->r[13]+4u)&3)*8);
 if(s->exit_reason)return;
 goto L_0001000c;
L_0001000c: s->r[15]=65550u; s->cycles++;
 s->r[3]=s->r[13]+8u;
 goto L_0001000e;
L_0001000e: s->r[15]=65552u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65552u; return;
}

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

void case_th_ldm_stm(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65538u; s->cycles++;
 s->r[4]=z230_read32(s,65556u);if(s->exit_reason)return;
 goto L_00010002;
L_00010002: s->r[15]=65540u; s->cycles++;
 s->r[0]=1u;zr_nz(s,1u);
 goto L_00010004;
L_00010004: s->r[15]=65542u; s->cycles++;
 s->r[1]=2u;zr_nz(s,2u);
 goto L_00010006;
L_00010006: s->r[15]=65544u; s->cycles++;
 {uint32_t addr=s->r[4];
 s->r[4]=addr+8u;
 z230_write32(s,addr+0u,s->r[0]);
 z230_write32(s,addr+4u,s->r[1]);
 if(s->exit_reason)return;}
 goto L_00010008;
L_00010008: s->r[15]=65546u; s->cycles++;
 s->r[4]=z230_read32(s,65556u);if(s->exit_reason)return;
 goto L_0001000a;
L_0001000a: s->r[15]=65548u; s->cycles++;
 s->r[0]=0u;zr_nz(s,0u);
 goto L_0001000c;
L_0001000c: s->r[15]=65550u; s->cycles++;
 s->r[1]=0u;zr_nz(s,0u);
 goto L_0001000e;
L_0001000e: s->r[15]=65552u; s->cycles++;
 {uint32_t addr=s->r[4];
 s->r[4]=addr+8u;
 s->r[0]=z230_read32(s,addr+0u);
 s->r[1]=z230_read32(s,addr+4u);
 if(s->exit_reason)return;}
 goto L_00010010;
L_00010010: s->r[15]=65554u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65554u; return;
}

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

void case_th_hi_reg(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65538u; s->cycles++;
 s->r[0]=3u;zr_nz(s,3u);
 goto L_00010002;
L_00010002: s->r[15]=65540u; s->cycles++;
 s->r[8]=s->r[0];
 goto L_00010004;
L_00010004: s->r[15]=65542u; s->cycles++;
 s->r[8]+=s->r[0];
 goto L_00010006;
L_00010006: s->r[15]=65544u; s->cycles++;
 s->r[1]=s->r[8];
 goto L_00010008;
L_00010008: s->r[15]=65546u; s->cycles++;
 {uint32_t a=s->r[8],b=s->r[1],r=a-b;zr_nzcv(s,r,a>=b,((a^b)&(a^r))>>31);
 }
 goto L_0001000a;
L_0001000a: s->r[15]=65548u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65548u; return;
}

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

void case_ldrd_strd(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=131072u; int shc=0;
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[4]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=11u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=22u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {
 uint32_t base=s->r[4], off=0u;
 uint32_t addr=base+off;
 z230_write32(s,addr,s->r[0]);z230_write32(s,addr+4,s->r[1]);
 if(s->exit_reason)return;}
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=0u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[0]=r;}
 goto L_00010014;
L_00010014: s->r[15]=65560u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=0u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_00010018;
L_00010018: s->r[15]=65564u; s->cycles++;
 {
 uint32_t base=s->r[4], off=0u;
 uint32_t addr=base+off;
 s->r[0]=z230_read32(s,addr);s->r[1]=z230_read32(s,addr+4);
 if(s->exit_reason)return;}
 goto L_0001001c;
L_0001001c: s->r[15]=65568u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65568u; return;
}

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

void case_subs_pc_lr_spsr(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 s->r[14]=65540u;
 s->cpsr=(s->cpsr&~0x20u)|(0u);
 s->r[15]=65548u;
 goto L_0001000c;
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=3u; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[1]=r;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 z230_set_spsr(s,2147483648u,4278190080u);
 goto L_00010010;
L_00010010: s->r[15]=65556u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=s->r[14]; int shc=((s->cpsr>>29)&1);
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 z230_set_cpsr(s,z230_get_spsr(s),0xffffffffu);
 uint32_t t=r;
 {uint32_t bt=t; int th=bt&1; bt&=~1u;
  s->cpsr=(s->cpsr&~0x20u)|(th?0x20u:0u); s->r[15]=bt;
 if(th==0) switch(bt){
 case 65536u: goto L_00010000;
 case 65540u: goto L_00010004;
 case 65544u: goto L_00010008;
 case 65548u: goto L_0001000c;
 case 65552u: goto L_00010010;
 default: break;}
  return;}
 }
}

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

void case_blx_imm_thumb(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 s->r[14]=65540u;
 s->cpsr=(s->cpsr&~0x20u)|(32u);
 s->r[15]=65548u;
 return;
}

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

void case_coproc_trap(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 z230_hle_coproc(s,3994095376u);if(s->exit_reason)return;
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 z230_hle_swi(s,0u);if(s->exit_reason)return;
 s->r[15]=65544u; return;
}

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

void case_undefined_trap(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 s->exit_reason=5;s->hle_arg=3891265776u;return;
}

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

void case_ldm_empty(GuestState*s){
 s->r[15]=65536u; goto L_00010000;
L_00010000: s->r[15]=65540u; s->cycles++;
 {uint32_t a=s->r[0]; int cin=(s->cpsr>>29)&1;
 uint32_t b=131072u; int shc=0;
 uint32_t r; int cf=shc, vf=(s->cpsr>>28)&1;(void)a;(void)cin;(void)cf;(void)vf;
 r=b;
 s->r[4]=r;}
 goto L_00010004;
L_00010004: s->r[15]=65544u; s->cycles++;
 {
 uint32_t base=65548u, off=12u;
 uint32_t addr=base+off;
 uint32_t v=zr_ror(z230_read32(s,addr),(addr&3)*8);
 if(s->exit_reason)return;
 s->r[0]=v;}
 goto L_00010008;
L_00010008: s->r[15]=65548u; s->cycles++;
 {
 uint32_t base=s->r[4], off=0u;
 uint32_t addr=base+off;
 z230_write32(s,addr,s->r[0]);
 if(s->exit_reason)return;}
 goto L_0001000c;
L_0001000c: s->r[15]=65552u; s->cycles++;
 {uint32_t base=s->r[4]; uint32_t addr=base+0u;
 s->r[4]=base+4u;
 uint32_t pcv=z230_read32(s,addr+0u);
 if(s->exit_reason)return;
 uint32_t t=pcv;
 {uint32_t bt=t; int th=bt&1; bt&=~1u;
  s->cpsr=(s->cpsr&~0x20u)|(th?0x20u:0u); s->r[15]=bt;
 if(th==0) switch(bt){
 case 65536u: goto L_00010000;
 case 65540u: goto L_00010004;
 case 65544u: goto L_00010008;
 case 65548u: goto L_0001000c;
 default: break;}
  return;}
 }
}
const GuestBlock z230_blocks[]={{65536u,0,case_add_imm}};
const size_t z230_block_count=1;