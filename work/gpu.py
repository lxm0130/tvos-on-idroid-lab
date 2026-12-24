from pathlib import Path as P
import subprocess as sp,sys,time,base64,hashlib,plistlib
out=P('outputs/gpu');out.mkdir(exist_ok=True)
exe=r'adb'
serial='DEVICE_IP:5555'
def log(s):
 print(s,flush=True)
 with (out/'bridge.log').open('a',encoding='utf8') as f:print(s,file=f)
def adb(q,data=None):
 r=sp.run([r'adb','-s','DEVICE_IP:5555','shell','-T',q],input=data,capture_output=True,timeout=35)
 log(q+' exit='+str(r.returncode)+' '+r.stdout.decode(errors='replace').strip()[:12000]+' '+r.stderr.decode(errors='replace')[:100])
 r.check_returncode();return r.stdout
def run(q,data=None):return adb("run-as dev.idroid.panel sh -c 'cd files/tv && "+q+"'",data)
def push(p,b,m=644):
 h=hashlib.sha256(b).hexdigest()
 assert run(f'test ! -e {p} && base64 -d > {p} && chmod {m} {p} && sha256sum {p}',base64.b64encode(b)+b'\n').startswith(h.encode())
def boot():
 adb("am force-stop dev.idroid.panel");time.sleep(1);adb("am start -W -n dev.idroid.panel/.MainActivity")
c='root/System/Library/xpc/launchd.plist'
t='root/usr/libexec/idroidVideoCheck'
l='root/private/var/tmp/idroidVideoCheck.log'
a='ikernel.args'
v='root/usr/libexec/idroid-sync.mp4'
assert adb("getprop ro.serialno").strip()==b'DEVICE_SERIAL'
if sys.argv[1]=='start':
 run("test ! -e root/private/var/tmp/sync42.yuv && test ! -e root/private/var/tmp/sync132.yuv")
 b=P('work/gpubin').read_bytes()
 old=sp.check_output([r'adb','-s','DEVICE_IP:5555','exec-out','run-as','dev.idroid.panel','cat','files/tv/'+c])
 cache=plistlib.loads(old)
 key='/System/Library/LaunchDaemons/dev.idroid.videocheck.plist'
 assert key not in cache['LaunchDaemons']
 cache['LaunchDaemons'][key]=dict(Label='dev.idroid.videocheck',UserName='mobile',RunAtLoad=True,POSIXSpawnType='Interactive',ProgramArguments=[t[4:]],StandardOutPath=l[4:],StandardErrorPath=l[4:])
 new=plistlib.dumps(cache,fmt=plistlib.FMT_BINARY,sort_keys=False)
 assert plistlib.loads(new)==cache
 run(f'test ! -e {l} && test ! -e {a} && test ! -e {c}.diagbak && test ! -e {t}')
 assert run('sha256sum '+c).startswith(hashlib.sha256(old).hexdigest().encode())
 P('work/gpulaunch').write_bytes(old)
 push(v,P('outputs/fhd60/Sync-1080p.mp4').read_bytes())
 push(t,b,755)
 push(c+'.diag',new)
 push(a,b'--only\nidroidVideoCheck\n--log\nmissing\n--guest-env\nOS_ACTIVITY_DT_MODE=1\n')
 run(f'cp -p {c} {c}.diagbak && mv {c}.diag {c}')
 boot()
if sys.argv[1]=='read':
 run(f'cat {l}; ls -lh ikernel.log; grep -ia -e idroidVideoCheck -e decoder -e speaker: -e VideoToolbox ikernel.log | cut -c1-200 | tail -10')
 adb('logcat --pid=$(pidof dev.idroid.panel) -d -s iDroidAudio:D | grep focus | tail -4')
if sys.argv[1]=='restore':
 h=hashlib.sha256(P('work/gpulaunch').read_bytes()).hexdigest().encode()
 assert run('sha256sum '+c+'.diagbak').startswith(h)
 run(f'mv {c}.diagbak {c} && rm {a} {t} {v}; rm -f {l} root/private/var/tmp/sync42.yuv root/private/var/tmp/sync132.yuv')
 assert run('sha256sum '+c).startswith(h)
 boot()
if sys.argv[1]=='repeat':
 assert run('sha256sum '+c+'.diagbak').startswith(hashlib.sha256(P('work/gpulaunch').read_bytes()).hexdigest().encode())
 push(t+'.new',P('work/gpubin').read_bytes(),755)
 run(f'mv {t}.new {t}; rm -f {l}')
 boot()
if sys.argv[1]=='move':
 push(v,P('outputs/fhd60/Sync-1080p.mp4').read_bytes())
 push(t+'.new',P('work/gpubin').read_bytes(),755)
 run(f'mv {t}.new {t}; rm -f {l}')
 boot()
if sys.argv[1]=='final':
 run('grep speaker: ikernel.log; grep -al HeadBoard.app /proc/[0-9]*/maps 2>/dev/null')

if sys.argv[1]=='screen':
 import threading
 def snap(j):
  if b'dev.idroid.panel.MainActivity' in adb('dumpsys window | grep mCurrentFocus'):
   data=sp.check_output([exe,'-s',serial,'exec-out','screencap','-p','-d','0000000000000000000'])
   P('work/exshot%d.png'%j).write_bytes(data)
 for i in range(40):
  r=sp.run([exe,'-s',serial,'exec-out','run-as','dev.idroid.panel','cat','files/tv/'+l],capture_output=True).stdout
  if b'play requested' in r:break
  time.sleep(.35)
 if b'play requested' in r:
  time.sleep(1.5)
  snap(1)
  adb('dumpsys media.audio_flinger | grep -w $(pidof dev.idroid.panel) | head -3')
  time.sleep(1)
  snap(2)

if sys.argv[1]=='samples':
 for n in [42,132]:
  data=sp.check_output([exe,'-s',serial,'exec-out','run-as','dev.idroid.panel','cat',f'files/tv/root/private/var/tmp/sync{n}.yuv'])
  log(f'frame {n} bytes={len(data)}')
  if len(data)==1382400:P(f'work/{n}.yuv').write_bytes(data)


