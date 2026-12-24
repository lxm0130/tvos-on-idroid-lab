/* One-shot diagnostic HAL factory for iDroid tvOS. Does not register a permanent device. */
extern int open(const char*,int,...),close(int),usleep(unsigned),dprintf(int,const char*,...);
extern long write(int,const void*,unsigned long);
extern double sin(double);
extern unsigned long long mach_absolute_time(void);
extern int mach_timebase_info(unsigned*),mach_wait_until(unsigned long long);
static int once;
__attribute__((visibility("default"))) void *IDroidAudio_Create(void *a,void *b){
 if(__atomic_exchange_n(&once,1,__ATOMIC_RELAXED))return 0;
 int log=open("/private/var/tmp/bridge440.log",1|0x200|0x800,0600);
 if(log<0)return 0;
 int fd=open("/dev/idroid-audio",1);
 unsigned spec[]={0x55414449,48000,2,32},tb[2]={1,1};
 long head=fd<0?-1:write(fd,spec,sizeof spec);
 dprintf(log,"audio fd=%d header=%ld\n",fd,head);
 if(head==16){
  usleep(850000);
  mach_timebase_info(tb);
  unsigned long long start=mach_absolute_time();
  unsigned good=0,fail=0;float stereo[960];
  for(unsigned block=0;block<220;block++){
   for(unsigned i=0;i<480;i++){
    unsigned j=block*480+i;
    double amp=j>=96000?0:j<960?j/960.:j>=95040?(96000-j)/960.:1.;
    stereo[2*i]=stereo[2*i+1]=0.035*amp*sin(6.283185307179586*440*j/48000);
   }
   if(write(fd,stereo,sizeof stereo)==sizeof stereo)good++;else fail++;
   mach_wait_until(start+10000000ULL*(block+1)*tb[1]/tb[0]);
  }
  dprintf(log,"440Hz 2s + 0.2s silence, blocks=%u failed=%u bytes=%u\n",good,fail,good*3840);
 }
 if(fd>=0)close(fd);
 close(log);return 0;
}
