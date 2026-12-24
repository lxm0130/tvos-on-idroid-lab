from pathlib import Path as P
import subprocess as sp,sys,time,base64,hashlib,struct,json,shutil
out=P('outputs/ui-gain');out.mkdir(exist_ok=True)
exe=shutil.which("adb") or r'adb'
serial='DEVICE_SERIAL'
def log(s):
 print(s,flush=True)
 with (out/'test.log').open('a',encoding='utf8') as f:print(s,file=f)
def adb(q,data=None):
 r=sp.run([exe,'-s',serial,'shell','-T',q],input=data,capture_output=True,timeout=35)
 log(q+' exit='+str(r.returncode)+' '+r.stdout.decode(errors='replace').strip()[:300]+' '+r.stderr.decode(errors='replace')[:100])
 r.check_returncode();return r.stdout
def run(q,data=None):return adb("run-as dev.idroid.panel sh -c 'cd files/tv && "+q+"'",data)
def sha(b):return hashlib.sha256(b).hexdigest()
d='root/System/Library/Audio/UISounds/'
bk='ui6-original/'
names=['focus_change_app_icon','focus_change_keyboard','focus_change_large','focus_change_small','navigation_pop','navigation_push']
files=[x+'.caf' for x in names]
def load(n):
 b=sp.check_output([exe,'-s',serial,'exec-out','run-as','dev.idroid.panel','cat','files/tv/'+d+n])
 assert b.startswith(b'caff')
 return b
def edit(b):
 rate,fmt,flags,step,frames,ch,bits=struct.unpack_from('>d4sIIIII',b,20)
 assert fmt==b'lpcm' and flags==2 and bits in (16,24) and frames==1 and step==ch*bits//8
 off=8
 while True:
  k,n=struct.unpack_from('>4sq',b,off)
  assert 0<n<=len(b)-off-12
  if k==b'data':break
  off+=12+n
 w=bits//8;beg=off+16;end=off+12+n
 assert (end-beg)%step==0
 vals=[int.from_bytes(b[j:j+w],'little',signed=True) for j in range(beg,end,w)]
 peak=max(map(abs,vals));lim=2**(bits-1)-1
 gain=min(10**(6/20),.94*lim/peak)
 assert gain>1
 new=b[:beg]+b''.join(round(v*gain).to_bytes(w,'little',signed=True) for v in vals)+b[end:]
 assert len(b)==len(new)
 return new,dict(rate=rate,bits=bits,peak=round(peak/lim,5),gain=round(gain,5),original=sha(b),modified=sha(new))
if sys.argv[1]=='check':
 meta={}
 for n in files:
  b=load(n);new,m=edit(b);log(n+' '+str(m));meta[n]=m
 (out/'hashes.json').write_text(json.dumps(meta,indent=2))
if sys.argv[1] in ('install','restore','verify'):
 meta=json.loads((out/'hashes.json').read_text())
 if sys.argv[1]=='install':
  run('mkdir ui6-original')
  for n in files:
   b=load(n);new,m=edit(b);assert m==meta[n]
   run(f'cp -p {d+n} {bk+n}')
   assert run('sha256sum '+bk+n).startswith(sha(b).encode())
   dest=d+n+'.ui6tmp'
   assert run(f'test ! -e {dest} && base64 -d > {dest} && chmod 644 {dest} && sha256sum {dest}',base64.b64encode(new)+b'\n').startswith(sha(new).encode())
  for n in files:run(f'mv {d+n}.ui6tmp {d+n}')
 if sys.argv[1]=='restore':
  for n in files:
   assert sha(load(n))==meta[n]['modified']
   assert run('sha256sum '+bk+n).startswith(meta[n]['original'].encode())
  for n in files:run(f'cp -p {bk+n} {d+n}.backtmp && mv {d+n}.backtmp {d+n}')
 for n in files:
  assert sha(load(n))==meta[n]['original' if sys.argv[1]=='restore' else 'modified']
  log(n+' verified')
 if sys.argv[1]!='verify':
  adb("am force-stop dev.idroid.panel");time.sleep(1);adb("am start -W -n dev.idroid.panel/.MainActivity")
 else:
  run('grep speaker: ikernel.log; grep -al HeadBoard.app /proc/[0-9]*/maps 2>/dev/null')
  adb('cmd media_session volume --stream 3 --get')
