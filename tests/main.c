#include "guest.h"
#include <stdio.h>
#include <string.h>
int main(){GuestState s={0};uint8_t mem[256]={0};s.mem=mem;s.mem_size=sizeof mem;s.mem_base=0x2000;s.r[1]=0x2000;s.r[14]=0x9999;
GuestBlockFn f=z230_dispatch(0x1000,0);if(!f)return 2;f(&s);
uint32_t v;memcpy(&v,mem,4);printf("r0=%u mem=%u pc=%x exit=%u\n",s.r[0],v,s.r[15],s.exit_reason);
return !(s.r[0]==42&&v==42);}
