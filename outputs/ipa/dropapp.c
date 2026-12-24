typedef void *P;
extern int printf(const char*,...); extern int fflush(P); extern unsigned sleep(unsigned);
extern P dlopen(const char*,int), dlsym(P,const char*);
extern double sin(double);
static P (*cls)(const char*),(*sel)(const char*),msg;
#define M(r,o,k,...) ((r(*)(P,P,##__VA_ARGS__))msg)(o,sel(k) ,
#define O(o,k) ((P(*)(P,P))msg)(o,sel(k))
static const char *desc(P o){return o? (const char*)O(O(o,"description"),"UTF8String"):"nil";}
#define ONE(o,k,v) ((P(*)(P,P,P))msg)(o,sel(k),v)
#define STR(x) ONE(cls("NSString"),"stringWithUTF8String:",x)
#define HAS(o,k) ((_Bool(*)(P,P,P))msg)(o,sel("respondsToSelector:"),sel(k))
#define BOOL1(o,k,v) ((_Bool(*)(P,P,P))msg)(o,sel(k),v)
extern int open(const char*,int,...),dprintf(int,const char*,...);
static int fd;
typedef struct {double x,y,w,h;} Rect;
static P win,player,layer;
static P window(P self,P cmd){return win;}
static void connectScene(P self,P cmd,P scene,P session,P options){
 dprintf(fd,"scene connected\n");
 win=ONE(O(cls("UIWindow"),"alloc"),"initWithWindowScene:",scene);
 P vc=O(cls("UIViewController"),"new");
 ONE(win,"setRootViewController:",vc);
 P view=O(vc,"view");
 ONE(view,"setBackgroundColor:",O(cls("UIColor"),"systemIndigoColor"));
 O(win,"makeKeyAndVisible");
 Rect r=((Rect(*)(P,P))msg)(win,sel("bounds"));
 dprintf(fd,"window %.0fx%.0f\n",r.w,r.h);
 P label=O(cls("UILabel"),"new");
 M(void,label,"setFrame:",Rect)r);
 ONE(label,"setText:",STR("TV DROP    /    tvOS  •  READY"));
 ONE(label,"setTextColor:",O(cls("UIColor"),"whiteColor"));
 ONE(label,"setFont:",M(P,cls("UIFont"),"boldSystemFontOfSize:",double)68.0));
 M(void,label,"setTextAlignment:",long)1);
 ONE(view,"addSubview:",label);
 dprintf(fd,"label installed\n");
}
static void active(P self,P cmd,P scene){
 dprintf(fd,"active\n");O(player,"play");
}
static void back(P self,P cmd,P scene){ O(player,"pause");}
static _Bool launched(P o,P k,P app,P opt){dprintf(fd,"launched\n");return 1;}
int main(int argc,char **argv){
 P lib=dlopen("/usr/lib/libobjc.A.dylib",2);
 cls=dlsym(lib,"objc_getClass");sel=dlsym(lib,"sel_registerName");msg=dlsym(lib,"objc_msgSend");
 dlopen("/System/Library/Frameworks/Foundation.framework/Foundation",2);
 P pool=O(cls("NSAutoreleasePool"),"new");
 fd=open("/private/var/tmp/tvdrop-demo.log",1|0x200|8,0644);
 dprintf(fd,"UI entry argc=%d\n",argc);
 P ui=dlopen("/System/Library/Frameworks/UIKit.framework/UIKit",2);
 dlopen("/System/Library/Frameworks/AVFoundation.framework/AVFoundation",2);
 P (*alloc)(P,const char*,unsigned long)=dlsym(lib,"objc_allocateClassPair");
 void (*reg)(P)=dlsym(lib,"objc_registerClassPair");
 _Bool (*add)(P,P,P,const char*)=dlsym(lib,"class_addMethod");
 P (*proto)(const char*)=dlsym(lib,"objc_getProtocol");
 _Bool (*adopt)(P,P)=dlsym(lib,"class_addProtocol");
 P a=alloc(cls("UIResponder"),"SyncDelegate",0),b=alloc(cls("UIResponder"),"SyncScene",0);
 adopt(a,proto("UIApplicationDelegate"));adopt(b,proto("UIWindowSceneDelegate"));
 add(a,sel("application:didFinishLaunchingWithOptions:"),launched,"B@:@@");
 add(b,sel("window"),window,"@@:");
 add(b,sel("scene:willConnectToSession:options:"),connectScene,"v@:@@@");
 add(b,sel("sceneDidBecomeActive:"),active,"v@:@");
 add(b,sel("sceneWillResignActive:"),back,"v@:@");
 reg(a);reg(b);
 int (*start)(int,char**,P,P)=dlsym(ui,"UIApplicationMain");
 dprintf(fd,"UIApplicationMain=%d\n",!!start);
 return start?start(argc,argv,0,STR("SyncDelegate")):2;
}

