typedef struct {U channels,bytes;void *data;} Buf;
typedef struct {U n;Buf b[1];} List;
typedef struct {double rate;U format,flags,bpp,fpp,bpf,ch,bits,res;} Format;
static _Atomic U calls,frames,errors;
static float wave[96000];
static int render(U d,P now,P in,P ti,List *out,P to,P ctx){
 calls++;
 if(!out||!out->n||out->n>8){errors++;return 0;}
 U pos=frames,n=0;
 for(U i=0;i<out->n;i++){
  Buf *b=&out->b[i];
  if(!b->data||!b->channels||b->channels>8){errors++;continue;}
  n=b->bytes/(4*b->channels);
  float *f=b->data;
  for(U j=0;j<n;j++){
   float x=pos+j<96000?wave[pos+j]:0;
   for(U k=0;k<b->channels;k++)*f++=x;
  }
 }
 frames+=n;return 0;
}
int main(){
 printf("HAL direct PCM 440Hz\n");fflush(0);sleep(12);
 P lib=dlopen("/usr/lib/libobjc.A.dylib",2);
 cls=dlsym(lib,"objc_getClass");sel=dlsym(lib,"sel_registerName");msg=dlsym(lib,"objc_msgSend");
 dlopen("/System/Library/Frameworks/Foundation.framework/Foundation",2);
 P pool=O(cls("NSAutoreleasePool"),"new");
 P ca=dlopen("/System/Library/Frameworks/CoreAudio.framework/CoreAudio",2);
 get=dlsym(ca,"AudioObjectGetPropertyData");
 int (*create)(U,__typeof__(&render),P,P*)=dlsym(ca,"AudioDeviceCreateIOProcID");
 int (*start)(U,P)=dlsym(ca,"AudioDeviceStart"),(*stop)(U,P)=dlsym(ca,"AudioDeviceStop"),(*destroy)(U,P)=dlsym(ca,"AudioDeviceDestroyIOProcID");
 printf("get/create/start/stop/destroy=%d%d%d%d%d\n",!!get,!!create,!!start,!!stop,!!destroy);fflush(0);
 if(!get||!create||!start||!stop||!destroy)return 1;
 U d=prop(1,'dOut','glob'),n=sizeof(P);P uid=0;
 int r=get(d,&(Addr){'uid ','glob',0},0,0,&n,&uid);
 if(r||!uid||__builtin_strcmp(desc(uid),"Speaker")){printf("not Speaker: %u %x\n",d,r);return 2;}
 speaker=d;report("Speaker");
 U streams[32];n=sizeof streams;
 r=get(d,&(Addr){'stm#','outp',0},0,0,&n,streams);
 if(r||n<4)return 3;
 Format f={0};n=sizeof f;
 r=get(streams[0],&(Addr){'sfmt','glob',0},0,0,&n,&f);
 printf("stream=%u status=%x rate=%.1f fmt=%x flags=%x bits=%u channels=%u\n",streams[0],r,f.rate,f.format,f.flags,f.bits,f.ch);fflush(0);
 if(r||f.rate!=48000||f.format!='lpcm'||!(f.flags&1)||f.bits!=32||f.ch!=2)return 4;
 for(U i=0;i<96000;i++)wave[i]=0.035*sin(6.28318530718*440*i/48000)*(i<960?i/960.:i>95040?(96000-i)/960.:1.);
 P id=0;r=create(d,render,0,&id);printf("create=%08x id=%d\n",r,!!id);fflush(0);
 if(r||!id)return 5;
 r=start(d,id);printf("start=%08x\n",r);fflush(0);
 if(!r){sleep(1);report("during");sleep(2);printf("stop=%08x\n",stop(d,id));}
 printf("callbacks=%u frames=%u errors=%u destroy=%08x\n",calls,frames,errors,destroy(d,id));report("end");return 0;}
