import subprocess as sp,sys,time
from pathlib import Path as P
a=[r'adb','-s','DEVICE_IP:5555']
assert sp.check_output(a+['shell','getprop ro.serialno']).strip()==b'DEVICE_SERIAL'
def run(mode):sp.run([sys.executable,'work/fast.py',mode],check=True)
run(sys.argv[1])
out=P('outputs/fhd60')
with (out/'timing.txt').open('wb') as f:
 p=sp.Popen(a+['shell','CLASSPATH=/data/local/tmp/tvbridge6060.dex app_process /system/bin Fast'],stdout=f,stderr=sp.STDOUT)
 for n in range(70):
  time.sleep(.4)
  if p.poll()!=None:break
  if (out/'timing.txt').stat().st_size>250:
   for k in range(2):
    sp.run(a+['shell','dumpsys media.audio_flinger | grep -w $(pidof dev.idroid.panel) | head -3; dumpsys audio | grep -i "AUDIO_DEVICE_OUT_AUX_DIGITAL" | head -2; dumpsys SurfaceFlinger --list | grep tvOS-sync'])
    (out/('dp%d.png'%k)).write_bytes(sp.check_output(a+['exec-out','screencap','-p','-d','0000000000000000000']))
    time.sleep(.65)
   break

 print('receiver',p.wait(timeout=85))

