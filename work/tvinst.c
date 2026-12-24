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

static P container(const char *name,P id){
 P c=cls(name),err=0;_Bool existed=0;
 if(!HAS(c,"containerWithIdentifier:createIfNecessary:existed:error:")){printf("%s unavailable\n",name);fflush(0);return 0;}
 P obj=M(P,c,"containerWithIdentifier:createIfNecessary:existed:error:",P,_Bool,_Bool*,P*)id,1,&existed,&err);
 P path=O(O(obj,"url"),"path");
 printf("%s existed=%d path=%s err=%s\n",name,existed,desc(path),desc(err));fflush(0);
 return path;
}
int main(){
 P lib=dlopen("/usr/lib/libobjc.A.dylib",2);
 cls=dlsym(lib,"objc_getClass");sel=dlsym(lib,"sel_registerName");msg=dlsym(lib,"objc_msgSend");
 dlopen("/System/Library/Frameworks/Foundation.framework/Foundation",2);
 dlopen("/System/Library/Frameworks/CoreServices.framework/CoreServices",2);
 dlopen("/System/Library/PrivateFrameworks/MobileContainerManager.framework/MobileContainerManager",2);
 P pool=O(cls("NSAutoreleasePool"),"new");
 sleep(16);
 P ws=O(cls("LSApplicationWorkspace"),"defaultWorkspace"),id=STR("dev.idroid.synclab3");
 P src=STR("/usr/libexec/TVInbox/SyncLab.app"),fm=O(cls("NSFileManager"),"defaultManager");
 P info=ONE(cls("NSDictionary"),"dictionaryWithContentsOfFile:",ONE(src,"stringByAppendingPathComponent:",STR("Info.plist")));
 if(!BOOL1(ONE(info,"objectForKey:",STR("CFBundleIdentifier")),"isEqual:",id)||!ws)return 2;
 int installed=BOOL1(ws,"applicationIsInstalled:",id);
 printf("before installed=%d\n",installed);fflush(0);
 P dir=container("MCMAppContainer",id);if(!dir)return 3;
 P data=container("MCMAppDataContainer",id);if(!data)return 4;
 P dst=ONE(dir,"stringByAppendingPathComponent:",STR("SyncLab.app")),err=0;
 if(!BOOL1(fm,"fileExistsAtPath:",dst)){
 if(installed)return 5;
 int copied=M(_Bool,fm,"copyItemAtPath:toPath:error:",P,P,P*)src,dst,&err);
 printf("copy=%d err=%s\n",copied,desc(err));fflush(0);if(!copied)return 6;
 }
 if(!installed){
 int r=M(_Bool,ws,"_LSPrivateRebuildApplicationDatabasesForSystemApps:internal:user:",_Bool,_Bool,_Bool)1,0,0);
 printf("rebuild=%d\n",r);fflush(0);sleep(3);
 }
 P proxy=ONE(cls("LSApplicationProxy"),"applicationProxyForIdentifier:",id);
 P actual=O(O(proxy,"bundleURL"),"path");
 printf("after installed=%d path=%s type=%s\n",BOOL1(ws,"applicationIsInstalled:",id),desc(actual),desc(O(proxy,"applicationType")));fflush(0);
 if(!BOOL1(ws,"applicationIsInstalled:",id)||!BOOL1(O(actual,"lastPathComponent"),"isEqual:",STR("SyncLab.app")))return 7;
 sleep(12);
 printf("open=%d\n",BOOL1(ws,"openApplicationWithBundleID:",id));fflush(0);return 0;
}
