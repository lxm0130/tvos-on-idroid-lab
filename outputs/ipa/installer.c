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
 P ws=O(cls("LSApplicationWorkspace"),"defaultWorkspace");
 P src=STR("/usr/libexec/TVDropInbox/Package.app"),fm=O(cls("NSFileManager"),"defaultManager");
 P info=ONE(cls("NSDictionary"),"dictionaryWithContentsOfFile:",ONE(src,"stringByAppendingPathComponent:",STR("Info.plist")));
 P id=ONE(info,"objectForKey:",STR("CFBundleIdentifier"));
 if(!id||!ws||BOOL1(O(id,"lowercaseString"),"hasPrefix:",STR("com.apple.")))return 2;
 if(!BOOL1(ONE(info,"objectForKey:",STR("CFBundleSupportedPlatforms")),"containsObject:",STR("AppleTVOS")))return 2;
 int installed=BOOL1(ws,"applicationIsInstalled:",id);
 int allow_overwrite=BOOL1(fm,"fileExistsAtPath:",STR("/usr/libexec/TVDropInbox/.overwrite"));
 printf("before installed=%d overwrite=%d\n",installed,allow_overwrite);fflush(0);
 if(installed&&!allow_overwrite){printf("EXISTS\n");fflush(0);return 5;}
 P dir=container("MCMAppContainer",id);if(!dir)return 3;
 P data=container("MCMAppDataContainer",id);if(!data)return 4;
 P dst=ONE(dir,"stringByAppendingPathComponent:",STR("Package.app")),err=0;
 P oldbak=ONE(dir,"stringByAppendingPathComponent:",STR("Package.app.tvdropold"));
 int had_existing=BOOL1(fm,"fileExistsAtPath:",dst);
 if(had_existing&&!allow_overwrite){printf("OCCUPIED\n");fflush(0);return 5;}
 if(had_existing&&allow_overwrite){
  if(BOOL1(fm,"fileExistsAtPath:",oldbak))M(_Bool,fm,"removeItemAtPath:error:",P,P)oldbak,&err);
  err=0;
  int moved=M(_Bool,fm,"moveItemAtPath:toPath:error:",P,P,P*)dst,oldbak,&err);
  printf("backup_old=%d err=%s\n",moved,desc(err));fflush(0);
  if(!moved)return 5;
 }
 {
 err=0;
 int copied=M(_Bool,fm,"copyItemAtPath:toPath:error:",P,P,P*)src,dst,&err);
 printf("copy=%d err=%s\n",copied,desc(err));fflush(0);
 if(!copied){
  if(had_existing&&allow_overwrite)M(_Bool,fm,"moveItemAtPath:toPath:error:",P,P,P*)oldbak,dst,&err);
  return 6;
 }
 }
 int r=M(_Bool,ws,"_LSPrivateRebuildApplicationDatabasesForSystemApps:internal:user:",_Bool,_Bool,_Bool)1,0,0);
 printf("rebuild=%d\n",r);fflush(0);sleep(3);
 P proxy=ONE(cls("LSApplicationProxy"),"applicationProxyForIdentifier:",id);
 P actual=O(O(proxy,"bundleURL"),"path");
 printf("after installed=%d path=%s type=%s\n",BOOL1(ws,"applicationIsInstalled:",id),desc(actual),desc(O(proxy,"applicationType")));fflush(0);
 if(!BOOL1(ws,"applicationIsInstalled:",id)||!BOOL1(O(actual,"stringByStandardizingPath"),"isEqual:",O(dst,"stringByStandardizingPath"))){
  if(had_existing&&allow_overwrite){
   M(_Bool,fm,"removeItemAtPath:error:",P,P)dst,&err);
   int restored=M(_Bool,fm,"moveItemAtPath:toPath:error:",P,P,P*)oldbak,dst,&err);
   printf("rollback_old=%d\n",restored);fflush(0);
  }else if(!BOOL1(ws,"applicationIsInstalled:",id)){
   int rolled=M(_Bool,fm,"removeItemAtPath:error:",P,P)dst,&err);
   printf("unregistered rollback=%d\n",rolled);fflush(0);
  }
  return 7;
 }
 if(had_existing&&allow_overwrite&&BOOL1(fm,"fileExistsAtPath:",oldbak)){
  M(_Bool,fm,"removeItemAtPath:error:",P,P)oldbak,&err);
 }
 printf("REGISTERED %s\n",desc(id));fflush(0);return 0;
}
