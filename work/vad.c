typedef void *P;
extern int printf(const char*,...); extern int fflush(P); extern unsigned sleep(unsigned);
extern P dlopen(const char*,int), dlsym(P,const char*);
extern double sin(double);
static P (*cls)(const char*),(*sel)(const char*),msg;
#define M(r,o,k,...) ((r(*)(P,P,##__VA_ARGS__))msg)(o,sel(k) ,
#define O(o,k) ((P(*)(P,P))msg)(o,sel(k))
static const char *desc(P o){return o? (const char*)O(O(o,"description"),"UTF8String"):"nil";}
typedef unsigned U;
typedef struct {U selector,scope,element;} Addr;
static int (*get)(U,Addr*,U,P,U*,P),(*set)(U,Addr*,U,P,U,P),(*writable)(U,Addr*,unsigned char*);
static U speaker,old; static int changed;
static Addr output={'dOut','glob',0};
static U prop(U d,U key,U scope){
 U x=0,n=4;int r=get(d,&(Addr){key,scope,0},0,0,&n,&x);
 if(r)printf(" property %08x status=%08x ",key,r);
 return x;
}
static void report(const char* label){
 if(!get)return;
 printf("%s default=%u system=%u speaker=%u running=%u\n",label,prop(1,'dOut','glob'),prop(1,'sOut','glob'),speaker,speaker?prop(speaker,'goin','glob'):0);
 fflush(0);
}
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
typedef struct {U type,sub,manufacturer,flags,mask;} Component;
static int provide(P ctx,U *flags,P ts,U bus,U count,List *out){return render(0,0,0,0,out,0,0);}
static void unitTest(U d,Format f,U subtype){
 P at=dlopen("/System/Library/Frameworks/AudioToolbox.framework/AudioToolbox",2);
 P (*find)(P,Component*)=dlsym(at,"AudioComponentFindNext");
 int (*make)(P,P*)=dlsym(at,"AudioComponentInstanceNew");
 int (*config)(P,U,U,U,P,U)=dlsym(at,"AudioUnitSetProperty");
 int (*query)(P,U,U,U,P,U*)=dlsym(at,"AudioUnitGetProperty");
 int (*init)(P)=dlsym(at,"AudioUnitInitialize"),(*begin)(P)=dlsym(at,"AudioOutputUnitStart"),(*halt)(P)=dlsym(at,"AudioOutputUnitStop"),(*dispose)(P)=dlsym(at,"AudioComponentInstanceDispose");
 if(!find||!make||!config||!query||!init||!begin||!halt||!dispose){printf("missing AU API\n");return;}
 P comp=find(0,&(Component){'auou',subtype,'appl',0,0}),unit=0;
 printf("AU %08x available=%d\n",subtype,!!comp);fflush(0);
 if(!comp)return;
 int status=make(comp,&unit);printf("new=%08x\n",status);if(status)return;
 U dev=0,size=4;
 int setstatus=config(unit,2000,0,0,&d,4);
 status=query(unit,2000,0,0,&dev,&size);
 printf("setDevice=%08x getDevice=%08x actual=%u requested=%u\n",setstatus,status,dev,d);fflush(0);
 if(!status&&dev!=d){dispose(unit);return;}
 struct {__typeof__(&provide) fn;P ctx;} cb={provide,0};
 status=config(unit,8,1,0,&f,sizeof f);printf("format=%08x\n",status);
 if(!status){status=config(unit,23,1,0,&cb,sizeof cb);printf("callback=%08x\n",status);}
 if(!status){status=init(unit);printf("init=%08x\n",status);}
 if(!status){status=begin(unit);printf("start=%08x\n",status);fflush(0);}
 if(!status){
 sleep(1);report("during AU");sleep(2);printf("stop=%08x\n",halt(unit));
 printf("callbacks=%u frames=%u errors=%u\n",calls,frames,errors);
 }
 printf("dispose=%08x\n",dispose(unit));fflush(0);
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
 if(r||!id){
 U list[32],len=sizeof list;
 if(!get(1,&(Addr){'dev#','glob',0},0,0,&len,list))
 for(U i=0;i<len/4&&i<32;i++){
 P test=0;int rc=create(list[i],render,0,&test);
 printf("control device=%u create=%08x\n",list[i],rc);
 if(!rc&&test){
 U z=sizeof(P);P name=0;U os[32],sz=sizeof os;Format vf={0};U fs=sizeof vf;
 if(!get(list[i],&(Addr){'uid ','glob',0},0,0,&z,&name)&&name&&!__builtin_strcmp(desc(name),"VirtualAudioDevice_Default")&&
 !get(list[i],&(Addr){'stm#','outp',0},0,0,&sz,os)&&sz>=4&&!get(os[0],&(Addr){'sfmt','glob',0},0,0,&fs,&vf)){
 printf("VAD rate=%.1f flags=%x bits=%u channels=%u\n",vf.rate,vf.flags,vf.bits,vf.ch);fflush(0);
 for(U i=0;i<96000;i++)wave[i]=i>=88200?0:0.035*sin(6.28318530718*440*i/44100)*(i<882?i/882.:i>87318?(88200-i)/882.:1.); if(vf.rate==44100&&vf.format=='lpcm'&&(vf.flags&1)&&vf.bits==32&&vf.ch==2){
 int rr=start(list[i],test);printf("VAD start=%08x\n",rr);fflush(0);
 if(!rr){sleep(1);report("VAD playback");sleep(2);printf("VAD stop=%08x\n",stop(list[i],test));}
 printf("VAD callbacks=%u frames=%u errors=%u\n",calls,frames,errors);fflush(0);
 }}
 destroy(list[i],test);
 }
 }
 return 0;}
 r=start(d,id);printf("start=%08x\n",r);fflush(0);
 if(!r){sleep(1);report("during");sleep(2);printf("stop=%08x\n",stop(d,id));}
 printf("callbacks=%u frames=%u errors=%u destroy=%08x\n",calls,frames,errors,destroy(d,id));report("end");return 0;}

