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
 old=prop(1,'dOut','glob');report("before");
 unsigned char can=0;int w=writable?writable(1,&output,&can):-1;
 printf("settable status=%08x value=%d\n",w,can);
 if(speaker&&speaker!=old&&set&&!w&&can&&old){
  r=set(1,&output,0,0,4,&speaker);changed=!r;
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
