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
typedef struct {double x,y,w,h;} Rect;
#define RESP(o,s) ((_Bool(*)(P,P,P))msg)(o,sel("respondsToSelector:"),sel(s))
static P context,layer;
static void show(P player){
 P ca=dlopen("/System/Library/Frameworks/QuartzCore.framework/QuartzCore",2);
 P cc=cls("CAContext"),dc=cls("CADisplay");
 P disp=RESP(dc,"mainDisplay")?O(dc,"mainDisplay"):0;
 U did=RESP(disp,"displayId")?FN(U,disp,"displayId"):1;
 Rect rect={0,0,1920,1080};
 if(RESP(disp,"bounds"))rect=FN(Rect,disp,"bounds");
 printf("display id=%u w=%.0f h=%.0f remote=%d\n",did,rect.w,rect.h,RESP(cc,"remoteContextWithOptions:"));fflush(0);
 P opts=O(cls("NSMutableDictionary"),"dictionary");
 P *dk=dlsym(ca,"kCAContextDisplayId"),*ik=dlsym(ca,"kCAContextIgnoresHitTest");
 P number=M(P,cls("NSNumber"),"numberWithUnsignedInt:",U)did);
 P yes=M(P,cls("NSNumber"),"numberWithBool:",_Bool)1);
 if(dk)M(void,opts,"setObject:forKey:",P,P)number,*dk);
 if(ik)M(void,opts,"setObject:forKey:",P,P)yes,*ik);
 P *da=dlsym(ca,"kCAContextDisplayable");
 if(da)M(void,opts,"setObject:forKey:",P,P)yes,*da);
 printf("opts=%s\n",desc(opts));fflush(0);
 
 if(!context&&RESP(cc,"contextWithOptions:"))context=ONE(cc,"contextWithOptions:",opts);
 layer=O(cls("CALayer"),"layer");
 printf("context=%d layer=%d level=%d displayKey=%d\n",!!context,!!layer,RESP(context,"setLevel:"),!!dk);fflush(0);
 if(!context && RESP(cc,"remoteContextWithOptions:"))context=ONE(cc,"remoteContextWithOptions:",opts);
 if(!context||!layer)return;
 if(rect.w<1||rect.h<1)rect=(Rect){0,0,1920,1080};
 if(RESP(context,"setLevel:"))M(void,context,"setLevel:",float)100000.f);
 P root=O(cls("CALayer"),"layer");
 M(void,root,"setFrame:",Rect)rect);
 M(void,layer,"setFrame:",Rect)rect);
 ONE(root,"addSublayer:",layer);
 P cg=dlopen("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics",2);
 P (*make)(double,double,double,double)=dlsym(cg,"CGColorCreateGenericRGB");
 if(make)ONE(root,"setBackgroundColor:",make(.15,.2,.32,1.));
 ONE(context,"setLayer:",root);
 if(RESP(context,"setHidden:"))M(void,context,"setHidden:",_Bool)0);
 printf("context desc=%s layer=%s\n",desc(context),desc(layer));fflush(0);
 O(cls("CATransaction"),"flush");
}

int main(){
 printf("Sync probe 720p\n");fflush(0);sleep(12);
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
 P (*surface)(P)=dlsym(cv,"CVPixelBufferGetIOSurface");
 extern int open(const char*,int,...),close(int);extern long write(int,const void*,unsigned long);
 U frames=0,changes=0,prev=0;double begin=now(),next=0,last=-1;
 show(player);O(player,"play");printf("play requested\n");fflush(0);
 while(now()-begin<16){
  O(cls("CATransaction"),"flush");if(loop(mode,.003,0)==1)usleep(3000);
  Time t=FN(Time,player,"currentTime"),pts={0};
  long status=FN(long,item,"status");
  if(now()-begin>=next||status==2){
   printf("layerReady=%d ",!!layer);printf("wall=%.2f status=%ld position=%.3f rate=%.2f frames=%u changes=%u pts=%.3f error=%s\n",now()-begin,status,seconds(t),FN(float,player,"rate"),frames,changes,last,desc(O(item,"error")));fflush(0);next+=1;
  }
  if(status==2)break;
  if(status!=1)continue;
  if(M(_Bool,output,"hasNewPixelBufferForItemTime:",Time)t)){
   P img=M(P,output,"copyPixelBufferForItemTime:itemTimeForDisplay:",Time,Time*)t,&pts);
   if(img){
    if(!frames)printf("video=%lux%lu fmt=%08x\n",width(img),height(img),fmt(img));
    if(surface&&surface(img)&&layer){
    O(cls("CATransaction"),"begin");
    M(void,cls("CATransaction"),"setDisableActions:",_Bool)1);
    ONE(layer,"setContents:",surface(img));
    O(cls("CATransaction"),"commit");O(cls("CATransaction"),"flush");}
    if(!lock(img,1)){
     unsigned char *b=base(img,0);Z row=stride(img,0);
     if(b&&row>=width(img)&&fmt(img)=='420v'){
      U hash=1;
      for(Z y=0;y<height(img);y+=8)for(Z x=0;x<width(img);x+=8)hash=hash*33+b[y*row+x];
      if(frames&&prev!=hash)changes++;
      prev=hash;frames++;last=seconds(pts);
      if(frames==42||frames==132){
       int fd=open(frames==42?"/private/var/tmp/sync42.yuv":"/private/var/tmp/sync132.yuv",1|0x200|0x800,0600);
       if(fd>=0){for(int plane=0;plane<2;plane++){
        unsigned char *data=base(img,plane);Z pitch=stride(img,plane);
        if(data&&pitch>=width(img))for(Z y=0;y<(height(img)>>plane);y++)write(fd,data+y*pitch,width(img));}
        close(fd);printf("sample %u %.3f hash=%08x\n",frames,last,hash);}
      }
     }
     unlock(img,1);
    }
    release(img);
   }
  }
  if(seconds(t)>=7.99)break;
 }
 O(player,"pause");printf("end pos=%.3f frames=%u changes=%u lastPTS=%.4f info=%s\n",seconds(FN(Time,player,"currentTime")),frames,changes,last,desc(O(item,"errorLog")));fflush(0);return 0;
}

