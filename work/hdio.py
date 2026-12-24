from pathlib import Path as P
import subprocess as sp,sys,time,base64,hashlib,plistlib
out=P('outputs/hdmi');out.mkdir(exist_ok=True)
def log(s):
 print(s,flush=True)
 with (out/'diag.txt').open('a',encoding='utf8') as f:print(s,file=f)
def adb(q,data=None):
 r=sp.run([r'adb','-s','DEVICE_SERIAL','shell','-T',q],input=data,capture_output=True,timeout=35)
 log(q+' exit='+str(r.returncode)+' '+r.stdout.decode(errors='replace').strip()[:5000]+' '+r.stderr.decode(errors='replace')[:100])
 r.check_returncode();return r.stdout
def run(q,data=None):return adb("run-as dev.idroid.panel sh -c 'cd files/tv && "+q+"'",data)
def push(p,b,m=644):
 h=hashlib.sha256(b).hexdigest()
 assert run(f'test ! -e {p} && base64 -d > {p} && chmod {m} {p} && sha256sum {p}',base64.b64encode(b)+b'\n').startswith(h.encode())
def boot():
 adb("am force-stop dev.idroid.panel");time.sleep(1);adb("am start -W -n dev.idroid.panel/.MainActivity")
c='root/System/Library/xpc/launchd.plist'
t='root/usr/libexec/idroidToneCheck'
l='root/private/var/tmp/idroidToneCheck.log'
a='ikernel.args'
d='root/Library/Audio/Plug-Ins/HAL/iDroidAudio.driver/iDroidAudio'
driver=(out/'iDroidAudio.driver/iDroidAudio').read_bytes()
orig=hashlib.sha256(P('outputs/tv3/iDroidAudio.driver/iDroidAudio').read_bytes()).hexdigest().encode()
if sys.argv[1]=='start':
 assert run('sha256sum '+d).startswith(orig)
 run('test ! -e audio48.bak && test ! -e audio44.tmp')
 b=P('work/tone').read_bytes()
 old=sp.check_output([r'adb','-s','DEVICE_SERIAL','exec-out','run-as','dev.idroid.panel','cat','files/tv/'+c])
 cache=plistlib.loads(old)
 key='/System/Library/LaunchDaemons/dev.idroid.tonecheck.plist'
 assert key not in cache['LaunchDaemons']
 cache['LaunchDaemons'][key]=dict(Label='dev.idroid.tonecheck',UserName='mobile',RunAtLoad=True,POSIXSpawnType='Interactive',ProgramArguments=[t[4:]],StandardOutPath=l[4:],StandardErrorPath=l[4:])
 new=plistlib.dumps(cache,fmt=plistlib.FMT_BINARY,sort_keys=False)
 assert plistlib.loads(new)==cache
 run(f'test ! -e {l} && test ! -e {a} && test ! -e {c}.diagbak && test ! -e {t}')
 assert run('sha256sum '+c).startswith(hashlib.sha256(old).hexdigest().encode())
 P('work/origlaunch').write_bytes(old)
 push('audio44.tmp',driver,755)
 push(t,b,755)
 push(c+'.diag',new)
 push(a,b'--only\naudiomxd\n--log\ntrap,path\n--guest-env\nOS_ACTIVITY_DT_MODE=1\n')
 run(f'cp -p {d} audio48.bak && mv audio44.tmp {d}')
 run(f'cp -p {c} {c}.diagbak && mv {c}.diag {c}')
 boot()
if sys.argv[1]=='read':
 run(f'cat {l}; ls -lh ikernel.log; grep -ia -e IO.started -e IO.stopped -e format.refused -e /dev/idroid-audio -e speaker: ikernel.log | cut -c1-200 | tail -10')
 adb('logcat --pid=$(pidof dev.idroid.panel) -d -s iDroidAudio:D | grep focus | tail -4')
if sys.argv[1]=='normal':
 assert run('sha256sum audio48.bak').startswith(orig)
 assert run('sha256sum '+d).startswith(hashlib.sha256(driver).hexdigest().encode())

 h=hashlib.sha256(P('work/origlaunch').read_bytes()).hexdigest().encode()
 assert run('sha256sum '+c+'.diagbak').startswith(h)
 run(f'mv {c}.diagbak {c} && rm {a} {t}; rm -f {l}')
 assert run('sha256sum '+c).startswith(h)
 boot()

if sys.argv[1]=='ports':
 run('grep -ia -e hdmi -e pspk -e IO.started -e IO.stopped -e out.of.range.stream -e HALDeviceManager ikernel.log | grep -iv -e Modification -e /System/ | cut -c1-240 | head -26')
if sys.argv[1]=='menu':
 assert b'dev.idroid.panel.MainActivity' in adb('dumpsys window | grep mCurrentFocus')
 adb('input keyevent 22; sleep 0.45; input keyevent 21; sleep 0.4; input keyevent 22; sleep 0.45; input keyevent 21')
 adb('logcat --pid=$(pidof dev.idroid.panel) -d -s iDroidAudio:D | grep focus | tail -10')
 adb('dumpsys media.audio_flinger | grep -w $(pidof dev.idroid.panel) | head -5')
if sys.argv[1]=='final':
 run('grep -a speaker: ikernel.log; grep -al HeadBoard.app /proc/[0-9]*/maps 2>/dev/null')
