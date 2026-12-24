typedef void *P;
extern int printf(const char*,...); extern int fflush(P); extern unsigned sleep(unsigned);
extern P dlopen(const char*,int), dlsym(P,const char*);
extern double sin(double);
static P (*cls)(const char*),(*sel)(const char*),msg;
#define M(r,o,k,...) ((r(*)(P,P,##__VA_ARGS__))msg)(o,sel(k) ,
#define O(o,k) ((P(*)(P,P))msg)(o,sel(k))
static const char *desc(P o){return o? (const char*)O(O(o,"description"),"UTF8String"):"nil";}
static unsigned char wav[44+96000*2]="RIFF    WAVEfmt \x10\0\0\0\1\0\1\0\x80\xbb\0\0\0\x77\1\0\2\0\x10\0data";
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
static void probe(){
 P ca=dlopen("/System/Library/Frameworks/CoreAudio.framework/CoreAudio",2);
 if(!ca){printf("CoreAudio unavailable\n");return;}
 get=dlsym(ca,"AudioObjectGetPropertyData");
 set=dlsym(ca,"AudioObjectSetPropertyData");
 writable=dlsym(ca,"AudioObjectIsPropertySettable");
 printf("HAL API get=%d set=%d writable=%d\n",!!get,!!set,!!writable);fflush(0);
 if(!get)return;
 U list[128]={0},n=sizeof list;int r=get(1,&(Addr){'dev#','glob',0},0,0,&n,list);
 printf("devices status=%08x bytes=%u\n",r,n);
 if(!r)for(U i=0;i<n/4&&i<128;i++){
  U d=list[i],sz=sizeof(P),streams[64],len=sizeof streams;P uid=0;
  int e=get(d,&(Addr){'uid ','glob',0},0,0,&sz,&uid);
  int st=get(d,&(Addr){'stm#','outp',0},0,0,&len,streams);
  const char *name=e?"?":desc(uid);
  printf("id=%u uid=%.72s uidStatus=%x outStreams=%d st=%x eligible=%u\n",d,name,e,st?-1:(int)len/4,st,prop(d,'dflt','outp'));fflush(0);
  if(name&&!__builtin_strcmp(name,"Speaker"))speaker=d;
 }
 old=prop(1,'dOut','glob');
 P u=0;U size=sizeof u,ss[32],len=sizeof ss;
 int e=get(old,&(Addr){'uid ','glob',0},0,0,&size,&u);
 const char *nm=e?"?":desc(u);
 int se=get(old,&(Addr){'stm#','outp',0},0,0,&len,ss);
 printf("default id=%u uid=%s status=%x streams=%d streamStatus=%x alive=%u\n",old,nm,e,se?-1:(int)len/4,se,prop(old,'livn','glob'));
 if(nm&&!__builtin_strcmp(nm,"Speaker"))speaker=old;
 report("before");
 unsigned char can=0;int w=writable?writable(1,&output,&can):-1;
 printf("settable status=%08x value=%d\n",w,can);
 if(speaker&&set&&!w&&can&&old){
  r=set(1,&output,0,0,4,&speaker);changed=!r&&old!=speaker;
  printf("set Speaker status=%08x\n",r);sleep(1);
 }else printf("no write: already selected or no safe writable default\n");
 report("after");
}
static void restore(){
 if(changed&&prop(1,'dOut','glob')==speaker){
  printf("restore status=%08x\n",set(1,&output,0,0,4,&old));sleep(1);
 }
 report("end");
}

int main(){
printf("tv-tone started\n");fflush(0);sleep(14);
P lib=dlopen("/usr/lib/libobjc.A.dylib",2);
cls=dlsym(lib,"objc_getClass");sel=dlsym(lib,"sel_registerName");msg=dlsym(lib,"objc_msgSend");
P av=dlopen("/System/Library/Frameworks/AVFAudio.framework/AVFAudio",2);
if(!msg||!av){printf("framework missing\n");return 2;}
P pool=O(cls("NSAutoreleasePool"),"new"),s=O(cls("AVAudioSession"),"sharedInstance"),err=0;
P *cat=dlsym(av,"AVAudioSessionCategoryPlayback");
if(!s||!cat)return 3;
int ok=M(_Bool,s,"setCategory:error:",P,P)(*cat),&err);
printf("category=%d %s\n",ok,desc(err));err=0;
ok=M(_Bool,s,"setActive:error:",_Bool,P)1,&err);
printf("active=%d %s route=%s\n",ok,desc(err),desc(O(s,"currentRoute")));fflush(0);
probe();
*(unsigned*)(wav+4)=sizeof(wav)-8;*(unsigned*)(wav+40)=sizeof(wav)-44;
for(int i=0;i<96000;i++)((short*)(wav+44))[i]=1200*sin(6.28318530718*440*i/48000)*(i<960?i/960.:i>95040?(96000-i)/960.:1.);
P data=M(P,cls("NSData"),"dataWithBytes:length:",P,unsigned long)wav,sizeof(wav));
err=0;P player=M(P,O(cls("AVAudioPlayer"),"alloc"),"initWithData:error:",P,P)data,&err);
printf("player=%d %s\n",!!player,desc(err));fflush(0);
ok=(( _Bool(*)(P,P))msg)(player,sel("play"));sleep(1);
report("playing");printf("play=%d playing=%d time=%.3f route=%s\n",ok,((_Bool(*)(P,P))msg)(player,sel("isPlaying")),((double(*)(P,P))msg)(player,sel("currentTime")),desc(O(s,"currentRoute")));fflush(0);sleep(2);restore();return 0;}

