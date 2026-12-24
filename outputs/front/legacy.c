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
 P screen=O(cls("UIScreen"),"mainScreen");
 Rect bounds=((Rect(*)(P,P))msg)(screen,sel("bounds"));
 win=M(P,O(cls("UIWindow"),"alloc"),"initWithFrame:",Rect)bounds);
 M(void,win,"setWindowLevel:",double)2000.0);
 P vc=O(cls("UIViewController"),"new");
 ONE(win,"setRootViewController:",vc);
 P view=O(vc,"view");
 ONE(view,"setBackgroundColor:",O(cls("UIColor"),"blackColor"));
 O(win,"makeKeyAndVisible");
 Rect r=((Rect(*)(P,P))msg)(win,sel("bounds"));
 dprintf(fd,"window %.0fx%.0f\n",r.w,r.h);
 P url=ONE(cls("NSURL"),"fileURLWithPath:",STR("/Applications/SyncLab.app/sync.mp4"));
 player=O(ONE(cls("AVPlayer"),"playerWithURL:",url),"retain");
 layer=ONE(cls("AVPlayerLayer"),"playerLayerWithPlayer:",player);
 M(void,layer,"setFrame:",Rect)r);
 ONE(O(view,"layer"),"addSublayer:",layer);
 O(player,"play");
 dprintf(fd,"play player=%d layer=%d\n",!!player,!!layer);
}
static void active(P self,P cmd,P scene){
 dprintf(fd,"active\n");O(player,"play");
}
static void back(P self,P cmd,P scene){ O(player,"pause");}
static _Bool launched(P o,P k,P app,P opt){dprintf(fd,"launched\n");connectScene(o,k,0,0,0);return 1;}
int main(int argc,char **argv){
 P lib=dlopen("/usr/lib/libobjc.A.dylib",2);
 cls=dlsym(lib,"objc_getClass");sel=dlsym(lib,"sel_registerName");msg=dlsym(lib,"objc_msgSend");
 dlopen("/System/Library/Frameworks/Foundation.framework/Foundation",2);
 P pool=O(cls("NSAutoreleasePool"),"new");
 if(argc>1&&argv[1][0]=='-'){
  dlopen("/System/Library/Frameworks/CoreServices.framework/CoreServices",2);
  sleep(12);
  P ws=O(cls("LSApplicationWorkspace"),"defaultWorkspace"),ident=STR("dev.idroid.synclab");
  P url=ONE(cls("NSURL"),"fileURLWithPath:",STR("/Applications/SyncLab.app"));
  int installed=HAS(ws,"applicationIsInstalled:")&&BOOL1(ws,"applicationIsInstalled:",ident);
  printf("workspace=%d installed=%d\n",!!ws,installed);fflush(0);
  if(!installed&&HAS(ws,"_LSPrivateRebuildApplicationDatabasesForSystemApps:internal:user:")){
   int r=M(_Bool,ws,"_LSPrivateRebuildApplicationDatabasesForSystemApps:internal:user:",_Bool,_Bool,_Bool)1,0,0);
   printf("scan=%d installed=%d\n",r,BOOL1(ws,"applicationIsInstalled:",ident));fflush(0);sleep(2);}
  if(HAS(ws,"openApplicationWithBundleID:"))printf("open=%d\n",BOOL1(ws,"openApplicationWithBundleID:",ident));
  fflush(0);return 0;
 }
 fd=open("/private/var/tmp/synclab-ui.log",1|0x200|8,0644);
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
 add(a,sel("window"),window,"@@:");add(b,sel("window"),window,"@@:");
 add(b,sel("scene:willConnectToSession:options:"),connectScene,"v@:@@@");
 add(b,sel("sceneDidBecomeActive:"),active,"v@:@");
 add(b,sel("sceneWillResignActive:"),back,"v@:@");
 reg(a);reg(b);
 int (*start)(int,char**,P,P)=dlsym(ui,"UIApplicationMain");
 dprintf(fd,"UIApplicationMain=%d\n",!!start);
 return start?start(argc,argv,0,STR("SyncDelegate")):2;
}
