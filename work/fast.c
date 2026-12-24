extern long write(int,const void*,unsigned long);
extern int close(int);
static unsigned char clip(int v){return v<0?0:v>65280?255:v>>8;}
static struct {int pts,media;unsigned char data[1920*1080*4];} packet;
typedef void *P;
extern int printf(const char*,...); extern int fflush(P); extern unsigned sleep(unsigned);
extern P dlopen(const char*,int), dlsym(P,const char*);
extern double sin(double);
static P (*cls)(const char*),(*sel)(const char*),msg;
#define M(r,o,k,...) ((r(*)(P,P,##__VA_ARGS__))msg)(o,sel(k) ,
#define O(o,k) ((P(*)(P,P))msg)(o,sel(k))
static const char *desc(P o){return o? (const char*)O(O(o,"description"),"UTF8String"):"nil";}
typedef struct {long long value;int scale;unsigned flags;long long epoch;} Time;
typedef unsigned U;
typedef unsigned long Z;
extern int usleep(unsigned);
#define FN(r,o,k) ((r(*)(P,P))msg)(o,sel(k))
#define ONE(o,k,v) ((P(*)(P,P,P))msg)(o,sel(k),v)
#define STR(x) ONE(cls("NSString"),"stringWithUTF8String:",x)
static double seconds(Time t){return t.scale?(double)t.value/t.scale:-1;}
int main(){
 printf("Sync probe 1080p\n");fflush(0);sleep(12);
 P lib=dlopen("/usr/lib/libobjc.A.dylib",2);
 cls=dlsym(lib,"objc_getClass");sel=dlsym(lib,"sel_registerName");msg=dlsym(lib,"objc_msgSend");
 P av=dlopen("/System/Library/Frameworks/AVFoundation.framework/AVFoundation",2);
 P au=dlopen("/System/Library/Frameworks/AVFAudio.framework/AVFAudio",2);
 P cv=dlopen("/System/Library/Frameworks/CoreVideo.framework/CoreVideo",2);
 P cf=dlopen("/System/Library/Frameworks/CoreFoundation.framework/CoreFoundation",2);
 if(!msg||!av||!cv||!au||!cf){printf("missing framework\n");return 1;}
 P pool=O(cls("NSAutoreleasePool"),"new"),sess=O(cls("AVAudioSession"),"sharedInstance"),err=0;
 P *cat=dlsym(au,"AVAudioSessionCategoryPlayback");
 if(!sess||!cat)return 2;
 int ok=M(_Bool,sess,"setCategory:error:",P,P)(*cat),&err);
 ok=M(_Bool,sess,"setActive:error:",_Bool,P)1,&err);
 printf("session=%d %s route=%s\n",ok,desc(err),desc(O(sess,"currentRoute")));fflush(0);
 P url=ONE(cls("NSURL"),"fileURLWithPath:",STR("/usr/libexec/idroid-sync.mp4"));
 P item=ONE(cls("AVPlayerItem"),"playerItemWithURL:",url);
 P num=M(P,cls("NSNumber"),"numberWithUnsignedInt:",U)'420v');
 P key=*(P*)dlsym(cv,"kCVPixelBufferPixelFormatTypeKey");
 P attrs=M(P,cls("NSDictionary"),"dictionaryWithObject:forKey:",P,P)num,key);
 P output=ONE(O(cls("AVPlayerItemVideoOutput"),"alloc"),"initWithPixelBufferAttributes:",attrs);
 if(!item||!output){printf("no item/output\n");return 3;}
 ONE(item,"addOutput:",output);
 P player=ONE(cls("AVPlayer"),"playerWithPlayerItem:",item);
 if(!player){printf("no player\n");return 4;}
 int (*loop)(P,double,_Bool)=dlsym(cf,"CFRunLoopRunInMode");
 P mode=*(P*)dlsym(cf,"kCFRunLoopDefaultMode");
 double (*now)(void)=dlsym(cf,"CFAbsoluteTimeGetCurrent");
 void (*release)(P)=dlsym(cf,"CFRelease");
 int (*lock)(P,Z)=dlsym(cv,"CVPixelBufferLockBaseAddress"),(*unlock)(P,Z)=dlsym(cv,"CVPixelBufferUnlockBaseAddress");
 Z (*width)(P)=dlsym(cv,"CVPixelBufferGetWidth"),(*height)(P)=dlsym(cv,"CVPixelBufferGetHeight"),(*stride)(P,Z)=dlsym(cv,"CVPixelBufferGetBytesPerRowOfPlane");
 unsigned char *(*base)(P,Z)=dlsym(cv,"CVPixelBufferGetBaseAddressOfPlane");
 U (*fmt)(P)=dlsym(cv,"CVPixelBufferGetPixelFormatType");
 U frames=0,changes=0,prev=0;double begin=now(),next=0,last=-1;

 int (*sock)(int,int,int)=dlsym((P)-2,"socket"),(*conn)(int,P,int)=dlsym((P)-2,"connect");
 unsigned char addr[16]={16,2,154,57,127,0,0,1};
 int fd=sock?sock(2,1,0):-1;
 int result=fd>=0&&conn?conn(fd,addr,16):-1;
 printf("socket=%d connect=%d\n",fd,result);fflush(0);
 if(result)return 5;
 O(player,"play");printf("play requested\n");fflush(0);
 while(now()-begin<72){
  if(loop(mode,.001,0)==1)usleep(1000);
  Time t=FN(Time,player,"currentTime"),pts={0};
  long status=FN(long,item,"status");
  if(now()-begin>=next||status==2){
   printf("wall=%.2f status=%ld position=%.3f rate=%.2f frames=%u changes=%u pts=%.3f error=%s\n",now()-begin,status,seconds(t),FN(float,player,"rate"),frames,changes,last,desc(O(item,"error")));fflush(0);next+=1;
  }
  if(status==2)break;
  if(status!=1)continue;
  if(M(_Bool,output,"hasNewPixelBufferForItemTime:",Time)t)){
   P img=M(P,output,"copyPixelBufferForItemTime:itemTimeForDisplay:",Time,Time*)t,&pts);
   if(img){
    if(!frames)printf("video=%lux%lu fmt=%08x\n",width(img),height(img),fmt(img));
    if(!lock(img,1)){
     unsigned char *b=base(img,0);Z row=stride(img,0);
     if(b&&row>=width(img)&&fmt(img)=='420v'){
      U hash=1;
      for(Z y=0;y<height(img);y+=8)for(Z x=0;x<width(img);x+=8)hash=hash*33+b[y*row+x];
      if(frames&&prev!=hash)changes++;
      prev=hash;frames++;last=seconds(pts);
      if(width(img)==1920&&height(img)==1080){
       unsigned char *uv=base(img,1),*p=packet.data;Z step=stride(img,1);
       packet.pts=last*1000000;packet.media=seconds(t)*1000000;
       for(int y=0;y<1080;y++)for(int x=0;x<1920;x++){
        int Y=298*(b[y*row+x]-16),u=uv[(y/2)*step+(x&~1)]-128,v=uv[(y/2)*step+(x&~1)+1]-128;
        *p++=clip(Y+459*v);*p++=clip(Y-55*u-136*v);*p++=clip(Y+541*u);*p++=255;
       }
       for(Z n=0;n<sizeof(packet);){
        long r=write(fd,((unsigned char*)&packet)+n,sizeof(packet)-n);
        if(r<=0){printf("write fail\n");return 6;}n+=r;
       }
      }
     }
     unlock(img,1);
    }
    release(img);
   }
  }
  if(seconds(t)>=59.99)break;
 }
 O(player,"pause");printf("end pos=%.3f frames=%u changes=%u lastPTS=%.4f info=%s\n",seconds(FN(Time,player,"currentTime")),frames,changes,last,desc(O(item,"errorLog")));fflush(0);return 0;
}



