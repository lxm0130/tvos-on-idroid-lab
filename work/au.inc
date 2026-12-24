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
