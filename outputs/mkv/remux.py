from pathlib import Path as P
import sys,subprocess as sp,re,tempfile,os
sys.path.insert(0,'work/media')
from imageio_ffmpeg import get_ffmpeg_exe
ff=get_ffmpeg_exe()
def run(*args,timeout=120):
 p=sp.run([ff,'-nostdin','-hide_banner','-loglevel','error','-y',*args],capture_output=True,timeout=timeout)
 if p.returncode:raise RuntimeError('FFmpeg failed: '+str(p.returncode))
 return p.stdout
def mux(src,folder,seconds=60):
 cmd=(['-headers','Host: 127.0.0.1:39778\r\n','-f','matroska'] if str(src).startswith('http:') else [])+['-i',str(src),'-t',str(seconds),'-map','0:V:0','-map','0:a:0?','-sn','-dn','-c','copy','-f','hls','-hls_segment_type','fmp4','-hls_time','4','-hls_playlist_type','event','-hls_list_size','0','-hls_flags','temp_file','-hls_segment_filename','frag%04d.m4s','main.m3u8']
 return sp.Popen([ff,'-nostdin','-hide_banner','-loglevel','error','-y','-rw_timeout','20000000','-protocol_whitelist','file,http,tcp,crypto',*cmd],cwd=folder,stderr=sp.DEVNULL,stdout=sp.DEVNULL)
def digest(src):
 return run('-i',str(src),'-map','0:v:0','-map','0:a:0','-c','copy','-f','streamhash','-hash','sha256','-')
def selftest():
 with tempfile.TemporaryDirectory(dir='work') as d:
  folder=P(d).resolve()
  mkv=folder/'test.mkv'
  run('-i','outputs/fhd60/Sync-1080p.mp4','-map','0:v:0','-map','0:a:0','-c','copy',str(mkv))
  p=mux(mkv,folder,61)
  assert p.wait(timeout=60)==0
  pl=folder/'main.m3u8'
  print('segments',len(list(folder.glob('*.m4s'))),'complete','#EXT-X-ENDLIST' in pl.read_text())
  a=digest(mkv);b=digest(pl)
  print('MKV',a.decode(),'HLS',b.decode(),'identical',a==b)
  run('-i',str(pl),'-f','null','-')
  print('decode OK')
  assert a==b
def selected():
 adb=[r'adb','-s','DEVICE_IP:5555']
 assert sp.check_output(adb+['shell','getprop ro.serialno']).strip()==b'DEVICE_SERIAL'
 token=P('work/mkv115.id').read_text().strip()
 assert re.fullmatch('[a-f0-9]{48}',token)
 port=int(sp.check_output(adb+['forward','tcp:0','tcp:39778']))
 try:
  url='http://127.0.0.1:%d/%s.mp4'%(port,token)
  import http.client
  c=http.client.HTTPConnection('127.0.0.1',port,timeout=22)
  c.request('GET','/'+token+'.mp4',headers={'Host':'127.0.0.1:39778','Range':'bytes=0-31'})
  r=c.getresponse();print('selected range HTTP',r.status)
  if r.status==206:print('matroska',r.read(4)==bytes.fromhex('1a45dfa3'))
  c.close()
 finally:sp.run(adb+['forward','--remove','tcp:'+str(port)],check=True)
if __name__=='__main__':
 if 'test' in sys.argv:selftest()
 if 'selected' in sys.argv:selected()

