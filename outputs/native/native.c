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

static void probe(P ws,const char* id){
 P bundle=STR(id),pc=cls("LSApplicationProxy");
 P proxy=HAS(pc,"applicationProxyForIdentifier:")?ONE(pc,"applicationProxyForIdentifier:",bundle):0;
 P url=HAS(proxy,"bundleURL")?O(proxy,"bundleURL"):0;
 printf("%s installed=%d proxy=%d path=%s type=%s\n",id,HAS(ws,"applicationIsInstalled:")?BOOL1(ws,"applicationIsInstalled:",bundle):-1,!!proxy,desc(url),HAS(proxy,"applicationType")?desc(O(proxy,"applicationType")):"unknown");fflush(0);
}
int main(){
 P lib=dlopen("/usr/lib/libobjc.A.dylib",2);
 cls=dlsym(lib,"objc_getClass");sel=dlsym(lib,"sel_registerName");msg=dlsym(lib,"objc_msgSend");
 dlopen("/System/Library/Frameworks/Foundation.framework/Foundation",2);
 P pool=O(cls("NSAutoreleasePool"),"new");
 dlopen("/System/Library/Frameworks/CoreServices.framework/CoreServices",2);
 sleep(14);
 P ws=O(cls("LSApplicationWorkspace"),"defaultWorkspace");
 printf("workspace=%d openAPI=%d\n",!!ws,HAS(ws,"openApplicationWithBundleID:"));
 probe(ws,"com.apple.TVSettings");probe(ws,"com.apple.TVAppStore");probe(ws,"dev.idroid.synclab");
 P apps=HAS(ws,"allInstalledApplications")?O(ws,"allInstalledApplications"):0;
 printf("visible total=%lu\n",((unsigned long(*)(P,P))msg)(apps,sel("count")));fflush(0);
 if(HAS(ws,"openApplicationWithBundleID:")){
 int ok=BOOL1(ws,"openApplicationWithBundleID:",STR("com.apple.TVAppStore"));
 printf("store open request=%d\n",ok);fflush(0);
 if(!ok){sleep(2);printf("settings open request=%d\n",BOOL1(ws,"openApplicationWithBundleID:",STR("com.apple.TVSettings")));fflush(0);}
 }
 return 0;
}
