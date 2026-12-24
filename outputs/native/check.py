"""Read-only tvOS preflight. No extraction, registration or modifications."""
from pathlib import Path
import plistlib,sys,zipfile,re,struct
p=Path(sys.argv[1])
if p.is_dir():
 info=plistlib.loads((p/'Info.plist').read_bytes())
 name=info['CFBundleExecutable']
 assert Path(name).name==name
 raw=(p/name).read_bytes()
else:
 with zipfile.ZipFile(p) as z:
  paths=[n for n in z.namelist() if re.fullmatch('Payload/[^/]+[.]app/Info[.]plist',n)]
  if len(paths)!=1:sys.exit('Expected one main app')
  info=plistlib.loads(z.read(paths[0]))
  raw=z.read(paths[0][:-10]+info['CFBundleExecutable'])
print('bundle',info.get('CFBundleIdentifier'),'platforms',info.get('CFBundleSupportedPlatforms'),'device',info.get('UIDeviceFamily'))
if raw[:4]==bytes.fromhex('cafebabe'):
 count=struct.unpack_from('>I',raw,4)[0]
 for j in range(count):
  cpu,sub,off,size,align=struct.unpack_from('>5I',raw,8+20*j)
  if cpu==0x100000c:raw=raw[off:off+size];break
if raw[:8]!=bytes.fromhex('cffaedfe0c000001'):sys.exit('Not a supported ARM64 executable')
pos=32;plat=None;encrypted=False
for _ in range(struct.unpack_from('<I',raw,16)[0]):
 cmd,n=struct.unpack_from('<II',raw,pos)
 if n<8 or pos+n>len(raw):sys.exit('Malformed header')
 if cmd==0x32:plat=struct.unpack_from('<I',raw,pos+8)[0]
 if cmd==0x2f:plat=3
 if cmd in (0x21,0x2c):encrypted|=bool(struct.unpack_from('<I',raw,pos+16)[0])
 pos+=n
print('arm64 platform',plat,'encrypted',encrypted)
if plat!=3 or encrypted or 'AppleTVOS' not in info.get('CFBundleSupportedPlatforms',[]):sys.exit('Not a candidate for current tvOS test')
print('Candidate only; launch and purchase support not tested')
