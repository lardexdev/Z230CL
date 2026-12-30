#include "guest.h"
static void block_00001000(GuestState*s){
s->r[15]=4096u;
/* 00001000: mov r0, #0x28 */ s->r[15]=4100u; s->cycles++;
s->r[0]=40u;
/* 00001004: add r0, r0, #2 */ s->r[15]=4104u; s->cycles++;
{uint32_t a=s->r[0],b=2u,r=a+b; s->r[0]=r;
}
/* 00001008: str r0, [r1] */ s->r[15]=4108u; s->cycles++;
z230_write32(s,(s->r[1]+0u),s->r[0]);
/* 0000100c: bx lr */ s->r[15]=4112u; s->cycles++;
{uint32_t t=s->r[14]; GuestBlockFn f=z230_dispatch(t,t&1); if(f){f(s);return;} s->exit_reason=4; s->r[15]=t; return;}
}
const GuestBlock z230_blocks[]={{4096u,0,block_00001000}};
const size_t z230_block_count=1;
