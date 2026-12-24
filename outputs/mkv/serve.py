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
 port=int(ad('forward','tcp:0','tcp:39778'))
 rev=False;p=None
 try:
  p=mux('http://127.0.0.1:%d/%s.mp4'%(port,token),folder)
  for i in range(150):
   if (folder/'main.m3u8').exists():break
   if p.poll()!=None:raise RuntimeError('MKV stream copy failed')
   time.sleep(.5)
  assert (folder/'main.m3u8').exists()
  ad('reverse','--no-rebind','tcp:39779','tcp:%d'%server.server_port);rev=True
  print('HLS ready',flush=True)
  for i in range(150):
   if p.poll() not in (None,0):raise RuntimeError('remux incomplete')
   if p.poll()==0 and i<2:print('segments',len(list(folder.glob('*.m4s'))),flush=True)
   time.sleep(1)
 finally:
  if p and p.poll()==None:p.terminate();p.wait()
  server.shutdown()
  ad('forward','--remove','tcp:'+str(port))
  if rev:ad('reverse','--remove','tcp:39779')

