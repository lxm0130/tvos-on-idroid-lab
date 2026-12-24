# SPDX-License-Identifier: GPL-3.0-or-later
from pathlib import Path as P
import base64,sys,os,subprocess as sp,plistlib,zipfile,re,struct,tarfile,tempfile,hashlib,time,io
here=P(__file__).resolve().parent
adb=[os.getenv('TV_ADB',r'adb'),'-s',os.environ.get('TV_ADDR','')]
conf='root/System/Library/xpc/launchd.plist'
box='root/usr/libexec/TVDropInbox'
tool='root/usr/libexec/TVDropInstall'
log='root/private/var/tmp/TVDropInstall.log'
bak=conf+'.tvdropbak'
key='/System/Library/LaunchDaemons/dev.lab.tvdrop.plist'
def need(ok,msg):
 if not ok:raise ValueError(msg)
def sha(b):return hashlib.sha256(b).hexdigest()
def cmd(q,b=None,strict=True):
 r=sp.run(adb+['shell','-T',q],input=b,capture_output=True,timeout=240)
 if strict and r.returncode:raise RuntimeError(q[:120]+' '+r.stderr.decode(errors='replace')[:160])
 return r.stdout.replace(b"\r\n",b"\n")
def tv(q,b=None,strict=True):return cmd("run-as dev.idroid.panel sh -c 'cd files/tv && "+q+"'",b,strict)
def ui(q,b=None):return cmd("run-as dev.lab.tvdrop sh -c 'cd files && "+q+"'",b)
def binary(f):
 h=f.read(32);need(h[:8]==bytes.fromhex('cffaedfe0c000001'),'需要单架构 ARM64')
 n,size=struct.unpack_from('<II',h,16);need(0<n<=size//8 and size<=4194304,'Mach-O 头无效')
 b=f.read(size);pos=0;plat=0;sig=False
 for _ in range(n):
  c,l=struct.unpack_from('<II',b,pos);need(8<=l<=len(b)-pos,'无效加载命令')
  if c==50:plat=struct.unpack_from('<I',b,pos+8)[0]
  if c==47:plat=3
  if c==29:sig=True
  if c in (33,44):need(not struct.unpack_from('<I',b,pos+16)[0],'不支持加密应用')
  pos+=l
 need(plat==3 and sig,'需要含代码签名的 tvOS 真机应用')
def prepare(raw):
 with zipfile.ZipFile(io.BytesIO(raw)) as z:
  names=z.namelist();need(len(names)<20000 and len(names)==len(set(names)),'条目过多或重复')
  roots=[p[:-10] for p in names if re.fullmatch('Payload/[^/]+[.]app/Info.plist',p)]
  need(len(roots)==1,'需要一个主应用');root=roots[0]
  need(z.getinfo(root+'Info.plist').file_size<=2097152,'元数据过大')
  info=plistlib.loads(z.read(root+'Info.plist'));ident=info['CFBundleIdentifier'];exe=info['CFBundleExecutable']
  need(re.fullmatch(r'[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)+',ident) and not ident.lower().startswith('com.apple.'),'保留或无效 ID')
  need(info['CFBundlePackageType']=='APPL' and 'AppleTVOS' in info['CFBundleSupportedPlatforms'] and 3 in info['UIDeviceFamily'],'不是 Apple TV 应用')
  need('/' not in exe and '\\' not in exe and exe not in ('.','..',''),'无效程序名')
  with z.open(root+exe) as f:binary(f)
  total=0;out=io.BytesIO()
  with tarfile.open(fileobj=out,mode='w',format=tarfile.USTAR_FORMAT) as t:
   for item in z.infolist():
    if not item.filename.startswith(root) or item.is_dir():continue
    name=item.filename[len(root):];mode=item.external_attr>>16
    need(not any(x in ('','.','..') for x in name.split('/')) and '\\' not in name and not re.search(r'[\x00-\x1f]',name),'非法路径')
    need(mode&0o170000 in (0,0o100000) and not item.flag_bits&1,'不接受链接或加密 ZIP')
    need(not name.startswith(('PlugIns/','Watch/')),'暂不支持扩展')
    total+=item.file_size;need(total<=536870912,'解压超过 512 MiB')
    tinfo=tarfile.TarInfo('Package.app/'+name);tinfo.size=item.file_size
    with z.open(item) as f:
     start=f.read(4)
     if name!=exe and start in (bytes.fromhex('cffaedfe'),bytes.fromhex('cafebabe')):
      with z.open(item) as child:binary(child)
    tinfo.mode=0o755 if name==exe or start==bytes.fromhex('cffaedfe') else 0o644
    with z.open(item) as f:t.addfile(tinfo,f)
  return ident,out.getvalue()
def boot():
 cmd('am force-stop dev.idroid.panel');time.sleep(1);cmd('am start -W -n dev.idroid.panel/.MainActivity')
def put(path,b,mode=644):
 r=tv(f'test ! -e {path} && base64 -d > {path} && chmod {mode} {path} && sha256sum {path}',base64.b64encode(b)+b'\n')
 need(r.startswith(sha(b).encode()),'传输校验失败')
def restore():
 old=base64.b64decode(tv('base64 '+bak));new=base64.b64decode(tv('base64 '+conf))
 orig=plistlib.loads(old);cur=plistlib.loads(new)
 if new!=old:
  need(cur['LaunchDaemons'].pop(key)['ProgramArguments']==[tool[4:]] and cur==orig,'配置有其他更改，停止自动恢复')
 cmd('am force-stop dev.idroid.panel')
 tv(f'mv {bak} {conf} && rm -f {tool} {log} {conf}.tvdrop && rm -rf {box}')
 need(tv('sha256sum '+conf).startswith(sha(old).encode()),'恢复验证失败')
 print('restored',sha(old),flush=True);boot()
def deploy(ident,tar):
 old=base64.b64decode(tv('base64 '+conf));p=plistlib.loads(old)
 need(tv('sha256sum '+conf).startswith(sha(old).encode()),'配置读取错误');print('original',sha(old),flush=True)
 need(key not in p['LaunchDaemons'],'任务已存在')
 p['LaunchDaemons'][key]=dict(Label='dev.lab.tvdrop',UserName='mobile',RunAtLoad=True,POSIXSpawnType='Interactive',ProgramArguments=[tool[4:]],StandardOutPath=log[4:],StandardErrorPath=log[4:])
 new=plistlib.dumps(p,fmt=plistlib.FMT_BINARY,sort_keys=False)
 tv(f'test ! -e {box} && test ! -e {tool} && test ! -e {log} && test ! -e {bak} && test ! -e {conf}.tvdrop && test ! -e ikernel.args && cp -p {conf} {bak}')
 try:
  tv(f'mkdir {box} && cd {box} && base64 -d | tar -xf -',base64.b64encode(tar)+b'\n')
  put(tool,(here/'TVDropInstall').read_bytes(),755);put(conf+'.tvdrop',new)
  tv(f'mv {conf}.tvdrop {conf}');boot()
  for i in range(45):
   time.sleep(1);r=tv('cat '+log,strict=False).decode(errors='replace')
   if any(t in r for t in ('REGISTERED ','EXISTS','OCCUPIED','rollback=')):break
  print(r,flush=True)
  if 'REGISTERED '+ident+'\n' in r:return '已注册 '+ident+'，请在 tvOS 主屏幕打开。'
  if 'EXISTS' in r or 'OCCUPIED' in r:return '已有同名应用，未覆盖。'
  return '未确认注册，请检查电脑端记录。'
 finally:restore()
def main():
 if len(sys.argv)>1 and sys.argv[1]=='check':
  print(prepare(P(sys.argv[2]).read_bytes())[0]);return
 need(cmd('getprop ro.serialno').strip()==os.environ['TV_SERIAL'].encode(),'设备不匹配')
 if 'restore' in sys.argv:restore();return
 for i in range(300):
  if ui('if test -f job.ipa; then echo yes; fi').strip()==b'yes':break
  time.sleep(2)
 else:raise TimeoutError('等待选择超时')
 raw=base64.b64decode(ui('base64 job.ipa'));need(len(raw)<=536870912 and ui('sha256sum job.ipa').startswith(sha(raw).encode()),'传输校验失败')
 print('ipa',sha(raw),flush=True)
 try:
  ident,tar=prepare(raw);print('install',ident,flush=True);msg=deploy(ident,tar)
 except (KeyError,ValueError,zipfile.BadZipFile,struct.error) as e:msg='已停止：'+str(e)[:120]
 print(msg,flush=True)
 ui('cat > result.new && mv result.new result && rm job.ipa',msg.encode())
if __name__=='__main__':main()
