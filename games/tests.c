#define _POSIX_C_SOURCE 200809L
#define _DEFAULT_SOURCE
#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif
#include "games.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <assert.h>
#include <math.h>
#include <sys/stat.h>
#include <zlib.h>
static int fails=0;
#define CHECK(c) do{if(!(c)){printf("FAIL %s:%d %s\n",__FILE__,__LINE__,#c);fails++;}}while(0)

static void test_input(void){
  ZgInput in;zg_input_init(&in);ZgKeyEvent e;
  /* chord: LEFT + FIRE + '5' held simultaneously */
  zg_input_push(&in,ZG_LEFT,0,1,0);
  zg_input_push(&in,ZG_FIRE,0,1,10);
  zg_input_push(&in,ZG_KEY_NONE,'5',1,20);
  zg_input_push(&in,ZG_LEFT,0,1,30); /* duplicate ignored */
  uint32_t s=zg_input_key_states(&in);
  CHECK(s&ZG_STATE_LEFT);CHECK(s&ZG_STATE_FIRE);
  CHECK(zg_input_is_down(&in,ZG_LEFT,0)&&zg_input_is_down(&in,ZG_KEY_NONE,'5'));
  int n=0;while(zg_input_poll(&in,&e))n++;CHECK(n==3);
  /* repeat: after 500ms delay, every 100ms */
  zg_input_tick(&in,499);CHECK(!zg_input_poll(&in,&e));
  zg_input_tick(&in,500);
  int reps=0;while(zg_input_poll(&in,&e)){CHECK(e.repeat);reps++;}
  CHECK(reps==1); /* only LEFT (down t=0) reached 500ms delay */
  zg_input_tick(&in,620);
  reps=0;while(zg_input_poll(&in,&e))reps++;CHECK(reps>=2);
  zg_input_push(&in,ZG_LEFT,0,0,700);
  zg_input_push(&in,ZG_FIRE,0,0,700);
  zg_input_push(&in,ZG_KEY_NONE,'5',0,700);
  CHECK(zg_input_key_states(&in)==0);
  /* GAME_A-D + keycodes */
  zg_input_push(&in,ZG_KEY_NONE,'1',1,800);
  CHECK(zg_input_key_states(&in)&ZG_STATE_GAME_A);
  ZgKeyEvent k={ZG_FIRE,0,1,0,0};CHECK(zg_midp_keycode(&k)==-5);
  k.key=ZG_UP;CHECK(zg_midp_keycode(&k)=='2');
  printf("input ok\n");
}
static void test_fb(void){
  ZgFb fb;CHECK(zg_fb_init(&fb,Z230_LCD_W,Z230_LCD_H)==0);
  zg_fb_clear(&fb,zg_rgb565(0,0,0));
  zg_fb_fill_rect(&fb,10,10,20,30,zg_rgb565(255,0,0));
  CHECK(zg_fb_get(&fb,15,15)==zg_rgb565(255,0,0));
  CHECK(zg_fb_get(&fb,5,5)==0);
  uint16_t spr[4]={zg_rgb565(0,255,0),0xF81F,0xF81F,zg_rgb565(0,0,255)};
  zg_fb_blit565(&fb,174,218,2,2,spr,2,1,0xF81F); /* clipped corner */
  CHECK(zg_fb_get(&fb,174,218)==zg_rgb565(0,255,0));
  CHECK(zg_fb_get(&fb,175,219)==zg_rgb565(0,0,255));
  uint8_t rgb[3]={255,255,255};
  zg_fb_blit888(&fb,0,0,1,1,rgb,3);
  CHECK(zg_fb_get(&fb,0,0)==0xFFFF);
  ZgRect r=zg_fb_flush(&fb);CHECK(r.w==176&&r.h==220);
  r=zg_fb_flush(&fb);CHECK(r.w==0); /* nothing dirty */
  zg_fb_pixel(&fb,50,60,0xFFFF);
  r=zg_fb_flush(&fb);CHECK(r.x==50&&r.y==60&&r.w==1&&r.h==1);
  /* present: 720x1280 dst, integer scale 4 -> 704x880 centered */
  int scale; ZgRect sr=zg_fb_scale_rect(176,220,720,1280,&scale);
  CHECK(scale==4&&sr.w==704&&sr.h==880&&sr.x==8&&sr.y==200);
  uint32_t *dst=malloc(720*1280*4);
  ZgRect pr=zg_fb_present_argb(&fb,dst,720,1280,720,0xff101010);
  CHECK(pr.w==704&&pr.h==880);
  CHECK(dst[0]==0xff101010); /* letterbox */
  /* pixel (50,60) white at dst (8+50*4, 200+60*4) */
  CHECK(dst[(200+240)*720+8+200]==0xffffffff);
  free(dst);zg_fb_free(&fb);
  ZgFb outer;CHECK(zg_fb_init(&outer,96,96)==0);zg_fb_free(&outer);
  printf("fb ok\n");
}
static void test_audio(void){
  ZgMixer m;zg_mixer_init(&m,44100);
  static int16_t pcm[4410]; /* 100ms 440Hz mono */
  for(int i=0;i<4410;i++)pcm[i]=(int16_t)(sin(i*2*M_PI*440/44100)*20000);
  CHECK(zg_mixer_play_pcm(&m,0,pcm,4410,1,44100,0,100,0)==0);
  CHECK(zg_mixer_play_tone(&m,1,880,100,50,0)==0);
  int16_t out[4410*2];
  zg_mixer_mix(&m,out,4410);
  int peak=0;for(int i=0;i<8820;i++)if(abs(out[i])>peak)peak=abs(out[i]);
  CHECK(peak>15000&&peak<=32767);
  CHECK(!zg_mixer_channel_playing(&m,0)); /* finished, no loop */
  /* loop + pan hard left + clipping with 2 loud channels */
  static int16_t loud[1000];for(int i=0;i<1000;i++)loud[i]=30000;
  zg_mixer_play_pcm(&m,0,loud,1000,1,44100,1,100,-100);
  zg_mixer_play_pcm(&m,1,loud,1000,1,44100,1,100,-100);
  zg_mixer_mix(&m,out,2000); /* wraps loop */
  CHECK(out[0]==32767);      /* clipped sum */
  CHECK(out[1]==0);          /* hard left: right silent */
  CHECK(zg_mixer_channel_playing(&m,0));
  /* silent profile: output zero but position advances */
  zg_mixer_set_master(&m,100,1);
  zg_mixer_mix(&m,out,100);CHECK(out[0]==0&&out[1]==0);
  zg_mixer_set_master(&m,100,0);
  /* resample 22050 -> 44100 */
  zg_mixer_play_pcm(&m,2,loud,1000,1,22050,0,100,0);
  zg_mixer_mix(&m,out,1000);
  CHECK(zg_mixer_channel_playing(&m,2)); /* only half consumed */
  zg_mixer_mix(&m,out,1000);
  CHECK(!zg_mixer_channel_playing(&m,2));
  /* WAV parse + convert (8-bit) */
  uint8_t wav[44+4]={0};memcpy(wav,"RIFF",4);memcpy(wav+8,"WAVEfmt ",8);
  wav[16]=16;wav[20]=1;wav[22]=1;wav[24]=0x44;wav[25]=0xac; /* 44100 */
  wav[34]=8;memcpy(wav+36,"data",4);wav[40]=4;
  wav[44]=128;wav[45]=255;wav[46]=0;wav[47]=192;
  ZgWav w;CHECK(zg_wav_parse(wav,sizeof wav,&w)==0);
  CHECK(w.frames==4&&w.sample_rate==44100);
  int16_t *conv=NULL;CHECK(zg_wav_to_pcm16(&w,&conv)==4);
  CHECK(conv[0]==0&&conv[1]==32512&&conv[2]==-32768);
  free(conv);
  printf("audio ok\n");
}
static void test_rms(const char *base){
  char rms[512],games[512];
  CHECK(zg_storage_init(base,rms,sizeof rms,games,sizeof games)==0);
  struct stat st;CHECK(stat(rms,&st)==0);CHECK(stat(games,&st)==0);
  ZgRms *r=zg_rms_open(base,"TestGame","scores",1);CHECK(r!=NULL);
  int id1=zg_rms_add(r,(uint8_t*)"hello",5);
  int id2=zg_rms_add(r,(uint8_t*)"world!",6);
  CHECK(id1==1&&id2==2);CHECK(zg_rms_count(r)==2);
  CHECK(zg_rms_size(r)==11);
  uint8_t *out;size_t len;
  CHECK(zg_rms_get(r,id1,&out,&len)==0&&len==5&&!memcmp(out,"hello",5));
  free(out);
  CHECK(zg_rms_set(r,id1,(uint8_t*)"HELLO!!",7)==0);
  CHECK(zg_rms_delete_record(r,id2)==0);
  int id3=zg_rms_add(r,(uint8_t*)"x",1);
  CHECK(id3==3); /* IDs never reused */
  zg_rms_close(r);
  /* persistence across reopen */
  r=zg_rms_open(base,"TestGame","scores",0);CHECK(r!=NULL);
  CHECK(zg_rms_count(r)==2);
  int ids[8];CHECK(zg_rms_ids(r,ids,8)==2&&ids[0]==1&&ids[1]==3);
  CHECK(zg_rms_get(r,1,&out,&len)==0&&len==7&&!memcmp(out,"HELLO!!",7));
  free(out);zg_rms_close(r);
  char **names;int n=zg_rms_list_stores(base,"TestGame",&names);
  CHECK(n==1&&!strcmp(names[0],"scores"));zg_free_names(names,n);
  CHECK(zg_rms_open(base,"../evil","x",1)==NULL); /* path traversal */
  CHECK(zg_rms_delete_store(base,"TestGame","scores")==0);
  CHECK(zg_rms_open(base,"TestGame","scores",0)==NULL);
  printf("rms ok\n");
}
/* write a JAR (zip) with deflated MANIFEST.MF */
static void write_jar(const char *path,const char *manifest){
  uLong clen=compressBound(strlen(manifest));
  uint8_t *comp=malloc(clen);
  z_stream zs={0};zs.next_in=(Bytef*)manifest;zs.avail_in=strlen(manifest);
  zs.next_out=comp;zs.avail_out=clen;
  deflateInit2(&zs,6,Z_DEFLATED,-15,8,Z_DEFAULT_STRATEGY);
  deflate(&zs,Z_FINISH);clen=zs.total_out;deflateEnd(&zs);
  const char *name="META-INF/MANIFEST.MF";int nlen=strlen(name);
  uint32_t crc=crc32(0,(Bytef*)manifest,strlen(manifest));
  FILE *f=fopen(path,"wb");
  uint8_t lh[30]={0};lh[0]='P';lh[1]='K';lh[2]=3;lh[3]=4;lh[4]=20;
  lh[8]=8;memcpy(lh+14,&crc,4);
  uint32_t cs=clen,us=strlen(manifest);
  memcpy(lh+18,&cs,4);memcpy(lh+22,&us,4);lh[26]=nlen;
  fwrite(lh,1,30,f);fwrite(name,1,nlen,f);fwrite(comp,1,clen,f);
  long cd=ftell(f);
  uint8_t ch[46]={0};ch[0]='P';ch[1]='K';ch[2]=1;ch[3]=2;ch[4]=20;ch[6]=20;
  ch[10]=8;memcpy(ch+16,&crc,4);memcpy(ch+20,&cs,4);memcpy(ch+24,&us,4);
  ch[28]=nlen;fwrite(ch,1,46,f);fwrite(name,1,nlen,f);
  long cd_size=ftell(f)-cd;
  uint8_t eo[22]={0};eo[0]='P';eo[1]='K';eo[2]=5;eo[3]=6;eo[8]=1;eo[10]=1;
  uint32_t cds=cd_size,cdo=cd;memcpy(eo+12,&cds,4);memcpy(eo+16,&cdo,4);
  fwrite(eo,1,22,f);fclose(f);free(comp);
}
static void test_scan(const char *base){
  char dir[512];snprintf(dir,sizeof dir,"%s/sdcard/Games",base);
  char p[640];
  snprintf(p,sizeof p,"%s/racer.jar",dir);
  write_jar(p,"Manifest-Version: 1.0\r\nMIDlet-Name: Turbo Racer\r\n"
    "MIDlet-Vendor: Acme\r\nMIDlet-Version: 1.2\r\n"
    "MIDlet-1: Turbo Racer, /icon.png, com.acme.Racer\r\n"
    "MicroEdition-Profile: MIDP-2.0\r\n"
    "MicroEdition-Configuration: CLDC-1.1\r\n");
  snprintf(p,sizeof p,"%s/racer.jad",dir);
  FILE *f=fopen(p,"w");
  fputs("MIDlet-Name: Turbo Racer\nMIDlet-Jar-URL: racer.jar\n",f);fclose(f);
  snprintf(p,sizeof p,"%s/lonely.jad",dir);
  f=fopen(p,"w");fputs("MIDlet-Name: Lonely\nMIDlet-1: Lonely,,Lonely\n",f);
  fclose(f);
  ZgMidletInfo *list;int n=zg_scan_games(dir,&list);
  CHECK(n==2);
  /* sorted by name: Lonely, Turbo Racer */
  CHECK(!strcmp(list[1].name,"Turbo Racer"));
  CHECK(!strcmp(list[1].vendor,"Acme"));
  CHECK(!strcmp(list[1].midlet_class,"com.acme.Racer"));
  CHECK(!strcmp(list[1].profile,"MIDP-2.0"));
  CHECK(list[1].has_manifest&&!list[1].jad_only&&!list[1].oversize);
  CHECK(list[1].jad_path[0]!=0);
  CHECK(list[0].jad_only&&!strcmp(list[0].name,"Lonely"));
  zg_free_midlets(list,n);
  printf("scan ok\n");
}
int main(void){
  char base[]="/tmp/z230cl-games-test-XXXXXX";
  CHECK(mkdtemp(base)!=NULL);
  test_input();test_fb();test_audio();test_rms(base);test_scan(base);
  printf(fails?"%d FAILURES\n":"ALL TESTS PASS\n",fails);
  return fails?1:0;
}
