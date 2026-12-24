from remux import *
import http.server,threading,time
adb=[r'adb','-s','DEVICE_IP:5555']
def ad(*args):return sp.check_output(adb+list(args),timeout=15).strip()
assert ad('shell','getprop ro.serialno')==b'DEVICE_SERIAL'
assert b'mLayerStack=12' in ad('shell','dumpsys display | grep mLayerStack=')
key=P('work/hls.id').read_text().strip()
token=P('work/mkv115.id').read_text().strip()
class Player(http.server.BaseHTTPRequestHandler):
 def log_message(self,*args):pass
 def do_GET(self):
  if not re.fullmatch('/'+key+'/(main.m3u8|init.mp4|frag[0-9]+.m4s)',self.path):return self.send_error(404)
  name=self.path.split('/')[-1]
  fp=folder/name
  if not fp.exists():return self.send_error(404)
  data=fp.read_bytes()
  self.send_response(200)
  self.send_header('Content-Type','application/vnd.apple.mpegurl' if name.endswith('m3u8') else 'video/mp4')
  self.send_header('Content-Length',str(len(data)))
  self.send_header('Cache-Control','no-store')
  self.end_headers()
  if self.command!='HEAD':self.wfile.write(data)
  print('served',name,len(data),flush=True)
 do_HEAD=do_GET
with tempfile.TemporaryDirectory(dir='work') as d:
 folder=P(d).resolve()
 server=http.server.ThreadingHTTPServer(('127.0.0.1',0),Player)
 threading.Thread(target=server.serve_forever,daemon=True).start()
 mode=sys.argv[1]
 cmd=[ff,'-hide_banner','-loglevel','error','-nostdin','-f','matroska','-i',str(P('work/movie6070.bin').resolve()),'-map','0:v:0','-map','0:a:0','-map_metadata','-1','-sn','-t','60']
 cmd+=['-c:v','copy','-tag:v','hvc1'] if mode=='copy' else ['-pix_fmt','yuv420p','-c:v','libx264','-preset','veryfast','-crf','18','-g','48']
 cmd+=['-c:a','aac','-b:a','224k','-f','hls','-hls_segment_type','fmp4','-hls_time','3','-hls_playlist_type','vod','-hls_list_size','0','-hls_segment_filename','frag%04d.m4s','main.m3u8']
 x=sp.run(cmd,cwd=folder,capture_output=True,timeout=90)
 if not (folder/'main.m3u8').exists():print('failed',x.returncode,x.stderr[-180:]);sys.exit(1)
 print('durations',[r for r in (folder/'main.m3u8').read_text().splitlines() if 'EXTINF' in r],flush=True)
 ad('reverse','--no-rebind','tcp:39779','tcp:%d'%server.server_port)
 try:
  for n in range(150):
   if P('work/stopmovie').exists():break
   time.sleep(1)
 finally:
  server.shutdown()
  ad('reverse','--remove','tcp:39779')

