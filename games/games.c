#define _POSIX_C_SOURCE 200809L
#define _DEFAULT_SOURCE
#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif
#include "games.h"
#include <stdlib.h>
#include <string.h>
#include <stdio.h>
#include <ctype.h>
#include <strings.h>
#include <math.h>
#include <dirent.h>
#include <sys/stat.h>
#include <unistd.h>
#include <zlib.h>

/* ================= input ================= */
void zg_input_init(ZgInput *in){memset(in,0,sizeof *in);
  in->repeat_delay_ms=500;in->repeat_rate_ms=100;}
static void qpush(ZgInput *in,ZgKeyEvent e){
  if(in->count>=ZG_INPUT_QUEUE){in->dropped++;return;}
  in->q[in->tail]=e;in->tail=(in->tail+1)%ZG_INPUT_QUEUE;in->count++;}
int zg_input_ascii_for(ZgKey k){
  switch(k){case ZG_UP:return '2';case ZG_DOWN:return '8';
    case ZG_LEFT:return '4';case ZG_RIGHT:return '6';default:return 0;}}
void zg_input_push(ZgInput *in,ZgKey key,int ascii,int down,uint64_t t){
  if(ascii<0||ascii>=128)ascii=0;
  if(key<0||key>=ZG_KEY_COUNT)key=ZG_KEY_NONE;
  if(down){
    if(key!=ZG_KEY_NONE&&in->key_down[key])return;
    if(ascii&&in->ascii_down[ascii])return;
    if(key!=ZG_KEY_NONE){in->key_down[key]=1;in->down_since[key]=t;
      in->last_repeat[key]=t;}
    if(ascii){in->ascii_down[ascii]=1;in->ascii_since[ascii]=t;
      in->ascii_last_repeat[ascii]=t;}
  }else{
    if(key!=ZG_KEY_NONE)in->key_down[key]=0;
    if(ascii)in->ascii_down[ascii]=0;
  }
  ZgKeyEvent e={key,ascii,(uint8_t)!!down,0,t};qpush(in,e);
}
static int repeatable(ZgKey k){return k==ZG_UP||k==ZG_DOWN||k==ZG_LEFT||
  k==ZG_RIGHT||k==ZG_FIRE||k==ZG_CLEAR;}
void zg_input_tick(ZgInput *in,uint64_t t){
  for(int k=1;k<ZG_KEY_COUNT;k++){
    if(!in->key_down[k]||!repeatable((ZgKey)k))continue;
    if(t-in->down_since[k]>=(uint64_t)in->repeat_delay_ms &&
       t-in->last_repeat[k]>=(uint64_t)in->repeat_rate_ms){
      in->last_repeat[k]=t;
      ZgKeyEvent e={(ZgKey)k,0,1,1,t};qpush(in,e);}}
  for(int a=0;a<128;a++){
    if(!in->ascii_down[a])continue;
    if(t-in->ascii_since[a]>=(uint64_t)in->repeat_delay_ms &&
       t-in->ascii_last_repeat[a]>=(uint64_t)in->repeat_rate_ms){
      in->ascii_last_repeat[a]=t;
      ZgKeyEvent e={ZG_KEY_NONE,a,1,1,t};qpush(in,e);}}
}
int zg_input_poll(ZgInput *in,ZgKeyEvent *ev){
  if(!in->count)return 0;*ev=in->q[in->head];
  in->head=(in->head+1)%ZG_INPUT_QUEUE;in->count--;return 1;}
uint32_t zg_input_key_states(const ZgInput *in){
  uint32_t s=0;
  if(in->key_down[ZG_UP]||in->ascii_down['2'])s|=ZG_STATE_UP;
  if(in->key_down[ZG_DOWN]||in->ascii_down['8'])s|=ZG_STATE_DOWN;
  if(in->key_down[ZG_LEFT]||in->ascii_down['4'])s|=ZG_STATE_LEFT;
  if(in->key_down[ZG_RIGHT]||in->ascii_down['6'])s|=ZG_STATE_RIGHT;
  if(in->key_down[ZG_FIRE]||in->ascii_down['5'])s|=ZG_STATE_FIRE;
  if(in->ascii_down['1'])s|=ZG_STATE_GAME_A;
  if(in->ascii_down['3'])s|=ZG_STATE_GAME_B;
  if(in->ascii_down['7'])s|=ZG_STATE_GAME_C;
  if(in->ascii_down['9'])s|=ZG_STATE_GAME_D;
  return s;}
int zg_input_is_down(const ZgInput *in,ZgKey key,int ascii){
  if(ascii>0&&ascii<128&&in->ascii_down[ascii])return 1;
  if(key>0&&key<ZG_KEY_COUNT&&in->key_down[key])return 1;return 0;}
int zg_midp_keycode(const ZgKeyEvent *e){
  if(e->ascii)return e->ascii;
  switch(e->key){case ZG_FIRE:return -5;case ZG_SOFT_LEFT:return -6;
    case ZG_SOFT_RIGHT:return -7;case ZG_CLEAR:return -8;
    case ZG_UP:return '2';case ZG_DOWN:return '8';
    case ZG_LEFT:return '4';case ZG_RIGHT:return '6';default:return 0;}}

/* ================= framebuffer ================= */
int zg_fb_init(ZgFb *fb,int w,int h){
  memset(fb,0,sizeof *fb);fb->w=w;fb->h=h;
  fb->back=calloc((size_t)w*h,2);fb->front=calloc((size_t)w*h,2);
  if(!fb->back||!fb->front){zg_fb_free(fb);return -1;}return 0;}
void zg_fb_free(ZgFb *fb){free(fb->back);free(fb->front);
  fb->back=fb->front=NULL;}
static void mark_dirty(ZgFb *fb,int x,int y,int w,int h){
  if(w<=0||h<=0)return;
  if(x<0){w+=x;x=0;} if(y<0){h+=y;y=0;}
  if(x+w>fb->w)w=fb->w-x; if(y+h>fb->h)h=fb->h-y;
  if(w<=0||h<=0)return;
  if(!fb->has_dirty){fb->dirty=(ZgRect){x,y,w,h};fb->has_dirty=1;return;}
  int x2=fb->dirty.x+fb->dirty.w,y2=fb->dirty.y+fb->dirty.h;
  if(x<fb->dirty.x)fb->dirty.x=x; if(y<fb->dirty.y)fb->dirty.y=y;
  if(x+w>x2)x2=x+w; if(y+h>y2)y2=y+h;
  fb->dirty.w=x2-fb->dirty.x;fb->dirty.h=y2-fb->dirty.y;}
void zg_fb_clear(ZgFb *fb,uint16_t c){
  for(int i=0;i<fb->w*fb->h;i++)fb->back[i]=c;
  mark_dirty(fb,0,0,fb->w,fb->h);}
void zg_fb_pixel(ZgFb *fb,int x,int y,uint16_t c){
  if(x<0||y<0||x>=fb->w||y>=fb->h)return;
  fb->back[y*fb->w+x]=c;mark_dirty(fb,x,y,1,1);}
uint16_t zg_fb_get(const ZgFb *fb,int x,int y){
  if(x<0||y<0||x>=fb->w||y>=fb->h)return 0;return fb->back[y*fb->w+x];}
void zg_fb_fill_rect(ZgFb *fb,int x,int y,int w,int h,uint16_t c){
  int x0=x<0?0:x,y0=y<0?0:y,x1=x+w>fb->w?fb->w:x+w,y1=y+h>fb->h?fb->h:y+h;
  for(int j=y0;j<y1;j++)for(int i=x0;i<x1;i++)fb->back[j*fb->w+i]=c;
  mark_dirty(fb,x,y,w,h);}
void zg_fb_blit565(ZgFb *fb,int dx,int dy,int w,int h,const uint16_t *src,
                   int stride,int transparent,uint16_t key){
  for(int j=0;j<h;j++){int y=dy+j;if(y<0||y>=fb->h)continue;
    for(int i=0;i<w;i++){int x=dx+i;if(x<0||x>=fb->w)continue;
      uint16_t c=src[j*stride+i];
      if(transparent&&c==key)continue;
      fb->back[y*fb->w+x]=c;}}
  mark_dirty(fb,dx,dy,w,h);}
void zg_fb_blit888(ZgFb *fb,int dx,int dy,int w,int h,const uint8_t *src,
                   int stride){
  for(int j=0;j<h;j++){int y=dy+j;if(y<0||y>=fb->h)continue;
    for(int i=0;i<w;i++){int x=dx+i;if(x<0||x>=fb->w)continue;
      const uint8_t *p=src+j*stride+i*3;
      fb->back[y*fb->w+x]=zg_rgb565(p[0],p[1],p[2]);}}
  mark_dirty(fb,dx,dy,w,h);}
ZgRect zg_fb_flush(ZgFb *fb){
  if(!fb->has_dirty)return (ZgRect){0,0,0,0};
  ZgRect r=fb->dirty;
  for(int j=r.y;j<r.y+r.h;j++)
    memcpy(&fb->front[j*fb->w+r.x],&fb->back[j*fb->w+r.x],(size_t)r.w*2);
  fb->has_dirty=0;fb->frames_flushed++;return r;}
ZgRect zg_fb_scale_rect(int sw,int sh,int dw,int dh,int *scale_out){
  int s=dw/sw; if(dh/sh<s)s=dh/sh; if(s<1)s=1;
  if(scale_out)*scale_out=s;
  int w=sw*s,h=sh*s; if(w>dw)w=dw; if(h>dh)h=dh;
  return (ZgRect){(dw-w)/2,(dh-h)/2,w,h};}
ZgRect zg_fb_present_argb(const ZgFb *fb,uint32_t *dst,int dw,int dh,
                          int stride,uint32_t bg){
  for(int j=0;j<dh;j++)for(int i=0;i<dw;i++)dst[j*stride+i]=bg;
  int s; ZgRect r=zg_fb_scale_rect(fb->w,fb->h,dw,dh,&s);
  for(int j=0;j<r.h;j++){int sy=j/s; if(sy>=fb->h)sy=fb->h-1;
    for(int i=0;i<r.w;i++){int sx=i/s; if(sx>=fb->w)sx=fb->w-1;
      uint16_t c=fb->front[sy*fb->w+sx];
      int R=((c>>11)&31)*255/31,G=((c>>5)&63)*255/63,B=(c&31)*255/31;
      dst[(r.y+j)*stride+r.x+i]=0xff000000u|(R<<16)|(G<<8)|B;}}
  return r;}

/* ================= audio mixer ================= */
void zg_mixer_init(ZgMixer *m,int out_rate){
  memset(m,0,sizeof *m);m->out_rate=out_rate>0?out_rate:44100;
  m->master_vol=100;}
int zg_mixer_play_pcm(ZgMixer *m,int ch,const int16_t *pcm,size_t frames,
                      int channels,int rate,int loop,int vol,int pan){
  if(ch<0||ch>=ZG_AUDIO_CHANNELS||!pcm||!frames||
     (channels!=1&&channels!=2)||rate<=0)return -1;
  ZgChannel *c=&m->ch[ch];memset(c,0,sizeof *c);
  c->pcm=pcm;c->frames=frames;c->channels=channels;c->sample_rate=rate;
  c->loop=!!loop;c->playing=1;c->vol=vol<0?0:vol>100?100:vol;
  c->pan=pan<-100?-100:pan>100?100:pan;return 0;}
int zg_mixer_play_tone(ZgMixer *m,int ch,int hz,int dur_ms,int vol,int square){
  if(ch<0||ch>=ZG_AUDIO_CHANNELS||hz<=0||dur_ms<=0)return -1;
  ZgChannel *c=&m->ch[ch];memset(c,0,sizeof *c);
  c->playing=1;c->tone_hz=hz;c->tone_square=!!square;
  c->tone_left_frames=(uint64_t)m->out_rate*dur_ms/1000;
  c->vol=vol<0?0:vol>100?100:vol;return 0;}
void zg_mixer_stop(ZgMixer *m,int ch){
  if(ch>=0&&ch<ZG_AUDIO_CHANNELS)m->ch[ch].playing=0;}
void zg_mixer_set_master(ZgMixer *m,int vol,int silent){
  m->master_vol=vol<0?0:vol>100?100:vol;m->silent=!!silent;}
int zg_mixer_channel_playing(const ZgMixer *m,int ch){
  return ch>=0&&ch<ZG_AUDIO_CHANNELS&&m->ch[ch].playing;}
static int16_t clip16(int32_t v){return v>32767?32767:v<-32768?-32768:(int16_t)v;}
void zg_mixer_mix(ZgMixer *m,int16_t *out,size_t frames){
  for(size_t i=0;i<frames*2;i++)out[i]=0;
  if(m->silent||m->master_vol==0){
    /* still advance positions so timing/lifecycle stay real */
  }
  for(int ci=0;ci<ZG_AUDIO_CHANNELS;ci++){
    ZgChannel *c=&m->ch[ci]; if(!c->playing)continue;
    double gain=(m->silent?0:m->master_vol/100.0)*(c->vol/100.0);
    double gl=gain*(c->pan>0?(100-c->pan)/100.0:1.0);
    double gr=gain*(c->pan<0?(100+c->pan)/100.0:1.0);
    for(size_t i=0;i<frames;i++){
      double l=0,r=0;
      if(c->pcm){
        if(c->pos>=(double)c->frames){
          if(c->loop)c->pos=0; else {c->playing=0;break;}}
        size_t p=(size_t)c->pos; double frac=c->pos-p;
        size_t p2=p+1<c->frames?p+1:(c->loop?0:p);
        if(c->channels==1){
          double v=c->pcm[p]*(1-frac)+c->pcm[p2]*frac; l=r=v;
        }else{
          l=c->pcm[p*2]*(1-frac)+c->pcm[p2*2]*frac;
          r=c->pcm[p*2+1]*(1-frac)+c->pcm[p2*2+1]*frac;}
        c->pos+=(double)c->sample_rate/m->out_rate;
      }else if(c->tone_hz){
        if(!c->tone_left_frames){c->playing=0;break;}
        c->tone_left_frames--;
        double ph=c->tone_phase;
        double v=c->tone_square?(ph<0.5?0.6:-0.6):sin(ph*2*M_PI)*0.8;
        /* 5ms fade-out to avoid click */
        double fade=c->tone_left_frames< (uint64_t)m->out_rate/200 ?
          c->tone_left_frames/((double)m->out_rate/200):1.0;
        l=r=v*32767*fade;
        c->tone_phase+= (double)c->tone_hz/m->out_rate;
        if(c->tone_phase>=1)c->tone_phase-=floor(c->tone_phase);
      }else{c->playing=0;break;}
      out[i*2]=clip16(out[i*2]+(int32_t)(l*gl));
      out[i*2+1]=clip16(out[i*2+1]+(int32_t)(r*gr));
    }
    if(c->playing&&c->pcm&&!c->loop&&c->pos>=(double)c->frames)c->playing=0;
    if(c->playing&&c->tone_hz&&!c->tone_left_frames)c->playing=0;
  }}
static uint32_t rd32(const uint8_t*p){return p[0]|p[1]<<8|p[2]<<16|((uint32_t)p[3]<<24);}
static uint16_t rd16(const uint8_t*p){return p[0]|p[1]<<8;}
int zg_wav_parse(const uint8_t *buf,size_t len,ZgWav *o){
  if(len<44||memcmp(buf,"RIFF",4)||memcmp(buf+8,"WAVE",4))return -1;
  memset(o,0,sizeof *o); size_t off=12; int fmt=0;
  while(off+8<=len){
    uint32_t sz=rd32(buf+off+4);
    if(off+8+sz>len)sz=(uint32_t)(len-off-8);
    if(!memcmp(buf+off,"fmt ",4)&&sz>=16){
      if(rd16(buf+off+8)!=1)return -1; /* PCM only */
      o->channels=rd16(buf+off+10);o->sample_rate=rd32(buf+off+12);
      o->bits=rd16(buf+off+22);fmt=1;
    }else if(!memcmp(buf+off,"data",4)){
      o->data=buf+off+8;o->data_bytes=sz;}
    off+=8+sz+(sz&1);}
  if(!fmt||!o->data||(o->bits!=8&&o->bits!=16)||o->channels<1)return -1;
  o->frames=o->data_bytes/(o->channels*(o->bits/8));return 0;}
long zg_wav_to_pcm16(const ZgWav *w,int16_t **out){
  size_t n=w->frames*w->channels;
  *out=malloc(n*2); if(!*out)return -1;
  for(size_t i=0;i<n;i++)
    (*out)[i]=w->bits==16?(int16_t)rd16(w->data+i*2)
                         :(int16_t)(((int)w->data[i]-128)<<8);
  return (long)w->frames;}

/* ================= storage / RMS ================= */
static int mkdirs(const char *path){
  char tmp[1200];snprintf(tmp,sizeof tmp,"%s",path);
  for(char *p=tmp+1;*p;p++)if(*p=='/'){*p=0;mkdir(tmp,0777);*p='/';}
  if(mkdir(tmp,0777)&&access(tmp,F_OK))return -1;return 0;}
int zg_storage_init(const char *base,char *rms_root,size_t rc,
                    char *games_dir,size_t gc){
  char p[1200];
  const char *subs[]={"efs/java/rms","efs/java/midlets","sdcard/Games"};
  for(int i=0;i<3;i++){snprintf(p,sizeof p,"%s/%s",base,subs[i]);
    if(mkdirs(p))return -1;}
  if(rms_root)snprintf(rms_root,rc,"%s/efs/java/rms",base);
  if(games_dir)snprintf(games_dir,gc,"%s/sdcard/Games",base);
  return 0;}
static int safe_name(const char *s){
  if(!s||!*s||!strcmp(s,".")||!strcmp(s,".."))return 0;
  for(const char *p=s;*p;p++)if(*p=='/'||*p=='\\'||(unsigned char)*p<32)return 0;
  return 1;}
typedef struct {int id;uint8_t *data;size_t len;} RmsRec;
struct ZgRms{char path[1200];int next_id;RmsRec *recs;int count,cap;};
/* file: "ZGRMS1\0\0" u32 next_id u32 count; per rec u32 id u32 len data */
static int rms_save(ZgRms *r){
  char tmp[1240];snprintf(tmp,sizeof tmp,"%s.tmp",r->path);
  FILE *f=fopen(tmp,"wb");if(!f)return -1;
  uint8_t hdr[16]={0};memcpy(hdr,"ZGRMS1",6);
  hdr[8]=r->next_id;hdr[9]=r->next_id>>8;hdr[10]=r->next_id>>16;hdr[11]=r->next_id>>24;
  hdr[12]=r->count;hdr[13]=r->count>>8;hdr[14]=r->count>>16;hdr[15]=r->count>>24;
  fwrite(hdr,1,16,f);
  for(int i=0;i<r->count;i++){
    uint8_t h[8];uint32_t id=r->recs[i].id,len=r->recs[i].len;
    memcpy(h,&id,4);memcpy(h+4,&len,4);fwrite(h,1,8,f);
    if(len)fwrite(r->recs[i].data,1,len,f);}
  if(fclose(f))return -1;
  return rename(tmp,r->path)?-1:0;}
static int rms_load(ZgRms *r){
  FILE *f=fopen(r->path,"rb");if(!f)return -1;
  uint8_t hdr[16];
  if(fread(hdr,1,16,f)!=16||memcmp(hdr,"ZGRMS1",6)){fclose(f);return -1;}
  r->next_id=rd32(hdr+8);int count=rd32(hdr+12);
  for(int i=0;i<count;i++){uint8_t h[8];
    if(fread(h,1,8,f)!=8){fclose(f);return -1;}
    int id=rd32(h);uint32_t len=rd32(h+4);
    if(r->count>=r->cap){r->cap=r->cap?r->cap*2:16;
      r->recs=realloc(r->recs,r->cap*sizeof(RmsRec));}
    RmsRec *rec=&r->recs[r->count++];
    rec->id=id;rec->len=len;rec->data=malloc(len?len:1);
    if(len&&fread(rec->data,1,len,f)!=len){fclose(f);return -1;}}
  fclose(f);return 0;}
static void rms_path(char *out,size_t cap,const char *base,
                     const char *midlet,const char *store){
  snprintf(out,cap,"%s/efs/java/rms/%s/%s.rms",base,midlet,store);}
ZgRms *zg_rms_open(const char *base,const char *midlet,const char *store,
                   int create){
  if(!safe_name(midlet)||!safe_name(store))return NULL;
  if(zg_storage_init(base,NULL,0,NULL,0))return NULL;
  char dir[1200];snprintf(dir,sizeof dir,"%s/efs/java/rms/%s",base,midlet);
  if(mkdirs(dir))return NULL;
  ZgRms *r=calloc(1,sizeof *r);r->next_id=1;
  rms_path(r->path,sizeof r->path,base,midlet,store);
  if(access(r->path,F_OK)){
    if(!create){free(r);return NULL;}
    if(rms_save(r)){free(r);return NULL;}
  }else if(rms_load(r)){zg_rms_close(r);return NULL;}
  return r;}
void zg_rms_close(ZgRms *r){if(!r)return;
  for(int i=0;i<r->count;i++)free(r->recs[i].data);
  free(r->recs);free(r);}
int zg_rms_add(ZgRms *r,const uint8_t *data,size_t len){
  if(r->count>=r->cap){r->cap=r->cap?r->cap*2:16;
    r->recs=realloc(r->recs,r->cap*sizeof(RmsRec));if(!r->recs)return -1;}
  RmsRec *rec=&r->recs[r->count];
  rec->id=r->next_id;rec->len=len;rec->data=malloc(len?len:1);
  if(len)memcpy(rec->data,data,len);
  r->count++;r->next_id++;
  if(rms_save(r))return -1;return rec->id;}
static RmsRec *rms_find(ZgRms *r,int id){
  for(int i=0;i<r->count;i++)if(r->recs[i].id==id)return &r->recs[i];
  return NULL;}
int zg_rms_get(ZgRms *r,int id,uint8_t **out,size_t *len){
  RmsRec *rec=rms_find(r,id);if(!rec)return -1;
  *out=malloc(rec->len?rec->len:1);
  if(rec->len)memcpy(*out,rec->data,rec->len);
  *len=rec->len;return 0;}
int zg_rms_set(ZgRms *r,int id,const uint8_t *data,size_t len){
  RmsRec *rec=rms_find(r,id);if(!rec)return -1;
  free(rec->data);rec->data=malloc(len?len:1);rec->len=len;
  if(len)memcpy(rec->data,data,len);return rms_save(r);}
int zg_rms_delete_record(ZgRms *r,int id){
  for(int i=0;i<r->count;i++)if(r->recs[i].id==id){
    free(r->recs[i].data);
    memmove(&r->recs[i],&r->recs[i+1],(r->count-i-1)*sizeof(RmsRec));
    r->count--;return rms_save(r);}
  return -1;}
int zg_rms_count(const ZgRms *r){return r->count;}
int zg_rms_ids(const ZgRms *r,int *ids,int max){
  int n=r->count<max?r->count:max;
  for(int i=0;i<n;i++)ids[i]=r->recs[i].id;return r->count;}
size_t zg_rms_size(const ZgRms *r){size_t s=0;
  for(int i=0;i<r->count;i++)s+=r->recs[i].len;return s;}
int zg_rms_delete_store(const char *base,const char *midlet,const char *store){
  if(!safe_name(midlet)||!safe_name(store))return -1;
  char p[1200];rms_path(p,sizeof p,base,midlet,store);
  return unlink(p)?-1:0;}
int zg_rms_list_stores(const char *base,const char *midlet,char ***out){
  *out=NULL;if(!safe_name(midlet))return -1;
  char dir[1200];snprintf(dir,sizeof dir,"%s/efs/java/rms/%s",base,midlet);
  DIR *d=opendir(dir);if(!d)return 0;
  int n=0,cap=0;char **names=NULL;struct dirent *e;
  while((e=readdir(d))){
    size_t l=strlen(e->d_name);
    if(l>4&&!strcmp(e->d_name+l-4,".rms")){
      if(n>=cap){cap=cap?cap*2:8;names=realloc(names,cap*sizeof(char*));}
      names[n]=strndup(e->d_name,l-4);n++;}}
  closedir(d);*out=names;return n;}
void zg_free_names(char **names,int n){
  for(int i=0;i<n;i++)free(names[i]);free(names);}

/* ================= JAR/JAD scanner ================= */
static void trim(char *s){char *e=s+strlen(s);
  while(e>s&&(e[-1]=='\r'||e[-1]=='\n'||e[-1]==' '||e[-1]=='\t'))*--e=0;
  while(*s==' '||*s=='\t')memmove(s,s+1,strlen(s));}
static void set_field(char *dst,size_t cap,const char *val){
  snprintf(dst,cap,"%s",val);trim(dst);}
static void parse_props(char *text,ZgMidletInfo *info){
  /* unfold manifest continuation lines (leading space) */
  char *unfold=malloc(strlen(text)+1);size_t u=0;
  for(size_t i=0;text[i];i++){
    if(text[i]=='\n'&&text[i+1]==' '){i++;continue;}
    if(text[i]=='\r'&&text[i+1]=='\n'&&text[i+2]==' '){i+=2;continue;}
    unfold[u++]=text[i];}
  unfold[u]=0;
  char *save=NULL;
  for(char *line=strtok_r(unfold,"\r\n",&save);line;
      line=strtok_r(NULL,"\r\n",&save)){
    char *colon=strchr(line,':');if(!colon)continue;
    *colon=0;char *key=line,*val=colon+1;trim(key);trim(val);
    if(!strcasecmp(key,"MIDlet-Name"))set_field(info->name,sizeof info->name,val);
    else if(!strcasecmp(key,"MIDlet-Vendor"))set_field(info->vendor,sizeof info->vendor,val);
    else if(!strcasecmp(key,"MIDlet-Version"))set_field(info->version,sizeof info->version,val);
    else if(!strcasecmp(key,"MicroEdition-Profile"))set_field(info->profile,sizeof info->profile,val);
    else if(!strcasecmp(key,"MicroEdition-Configuration"))set_field(info->configuration,sizeof info->configuration,val);
    else if(!strcasecmp(key,"MIDlet-1")){
      /* name, icon, class */
      char *c1=strchr(val,',');
      if(c1){char *c2=strchr(c1+1,',');
        if(c2)set_field(info->midlet_class,sizeof info->midlet_class,c2+1);
        if(!info->name[0]){*c1=0;set_field(info->name,sizeof info->name,val);}}}}
  free(unfold);}
int zg_jad_parse(const char *path,ZgMidletInfo *info){
  FILE *f=fopen(path,"rb");if(!f)return -1;
  fseek(f,0,SEEK_END);long n=ftell(f);fseek(f,0,SEEK_SET);
  if(n<0||n>1048576){fclose(f);return -1;}
  char *buf=malloc(n+1);
  if(fread(buf,1,n,f)!=(size_t)n){fclose(f);free(buf);return -1;}
  fclose(f);buf[n]=0;parse_props(buf,info);free(buf);return 0;}
/* ZIP: find MANIFEST.MF via central directory, inflate if needed */
int zg_jar_manifest(const char *path,ZgMidletInfo *info){
  FILE *f=fopen(path,"rb");if(!f)return -1;
  fseek(f,0,SEEK_END);long size=ftell(f);
  info->jar_size=size;info->oversize=size>Z230_MIDP_MAX_JAR;
  if(size<22){fclose(f);return -1;}
  long tail=size>65557?65557:size;
  uint8_t *buf=malloc(tail);fseek(f,size-tail,SEEK_SET);
  if(fread(buf,1,tail,f)!=(size_t)tail){fclose(f);free(buf);return -1;}
  long eocd=-1;
  for(long i=tail-22;i>=0;i--)
    if(rd32(buf+i)==0x06054b50){eocd=i;break;}
  if(eocd<0){fclose(f);free(buf);return -1;}
  int entries=rd16(buf+eocd+10);uint32_t cd_off=rd32(buf+eocd+16);
  free(buf);
  int found=-1;
  for(int i=0;i<entries;i++){
    uint8_t h[46];fseek(f,cd_off,SEEK_SET);
    if(fread(h,1,46,f)!=46||rd32(h)!=0x02014b50)break;
    int method=rd16(h+10);uint32_t csize=rd32(h+20),usize=rd32(h+24);
    int nlen=rd16(h+28),elen=rd16(h+30),clen=rd16(h+32);
    uint32_t lho=rd32(h+42);
    char *name=malloc(nlen+1);
    if(fread(name,1,nlen,f)!=(size_t)nlen){free(name);break;}
    name[nlen]=0;cd_off+=46+nlen+elen+clen;
    int is_manifest=!strcasecmp(name,"META-INF/MANIFEST.MF")||
                    !strcasecmp(name,"MANIFEST.MF");
    free(name);
    if(!is_manifest)continue;
    uint8_t lh[30];fseek(f,lho,SEEK_SET);
    if(fread(lh,1,30,f)!=30||rd32(lh)!=0x04034b50)break;
    long data_off=lho+30+rd16(lh+26)+rd16(lh+28);
    if(usize>1048576)break;
    uint8_t *cdata=malloc(csize?csize:1);
    fseek(f,data_off,SEEK_SET);
    if(fread(cdata,1,csize,f)!=csize){free(cdata);break;}
    char *text=malloc(usize+1);
    if(method==0){memcpy(text,cdata,usize);}
    else if(method==8){
      z_stream zs={0};zs.next_in=cdata;zs.avail_in=csize;
      zs.next_out=(Bytef*)text;zs.avail_out=usize;
      if(inflateInit2(&zs,-15)!=Z_OK){free(cdata);free(text);break;}
      int rc=inflate(&zs,Z_FINISH);inflateEnd(&zs);
      if(rc!=Z_STREAM_END&&rc!=Z_OK){free(cdata);free(text);break;}
    }else{free(cdata);free(text);break;}
    text[usize]=0;parse_props(text,info);
    info->has_manifest=1;found=0;
    free(cdata);free(text);break;}
  fclose(f);return found;}
static int has_ext(const char *n,const char *ext){
  size_t l=strlen(n),e=strlen(ext);
  return l>e&&!strcasecmp(n+l-e,ext);}
static int cmp_info(const void *a,const void *b){
  return strcmp(((const ZgMidletInfo*)a)->name,
                ((const ZgMidletInfo*)b)->name);}
int zg_scan_games(const char *dir,ZgMidletInfo **out){
  *out=NULL;DIR *d=opendir(dir);if(!d)return -1;
  ZgMidletInfo *list=NULL;int n=0,cap=0;struct dirent *e;
  /* collect basenames first */
  char **bases=NULL;int nb=0,cb=0;
  while((e=readdir(d))){
    if(!has_ext(e->d_name,".jar")&&!has_ext(e->d_name,".jad"))continue;
    char base[512];snprintf(base,sizeof base,"%s",e->d_name);
    base[strlen(base)-4]=0;
    int dup=0;for(int i=0;i<nb;i++)if(!strcasecmp(bases[i],base))dup=1;
    if(!dup){if(nb>=cb){cb=cb?cb*2:16;bases=realloc(bases,cb*sizeof(char*));}
      bases[nb++]=strdup(base);}}
  closedir(d);
  for(int i=0;i<nb;i++){
    if(n>=cap){cap=cap?cap*2:16;
      list=realloc(list,cap*sizeof(ZgMidletInfo));}
    ZgMidletInfo *info=&list[n];memset(info,0,sizeof *info);
    info->jar_size=-1;
    char jar[1200],jad[1200];
    snprintf(jar,sizeof jar,"%s/%s.jar",dir,bases[i]);
    snprintf(jad,sizeof jad,"%s/%s.jad",dir,bases[i]);
    int has_jar=!access(jar,F_OK),has_jad=!access(jad,F_OK);
    if(has_jar){snprintf(info->path,sizeof info->path,"%s",jar);
      zg_jar_manifest(jar,info);}
    if(has_jad){snprintf(info->jad_path,sizeof info->jad_path,"%s",jad);
      if(!has_jar)snprintf(info->path,sizeof info->path,"%s",jad);
      zg_jad_parse(jad,info);}
    info->jad_only=!has_jar;
    if(!info->name[0])snprintf(info->name,sizeof info->name,"%s",bases[i]);
    n++;}
  for(int i=0;i<nb;i++)free(bases[i]);free(bases);
  qsort(list,n,sizeof(ZgMidletInfo),cmp_info);
  *out=list;return n;}
void zg_free_midlets(ZgMidletInfo *list,int n){(void)n;free(list);}
