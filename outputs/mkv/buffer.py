from remux import *
import http.client,time
adb=[r'adb','-s','DEVICE_IP:5555']
assert sp.check_output(adb+['shell','getprop ro.serialno']).strip()==b'DEVICE_SERIAL'
port=int(sp.check_output(adb+['forward','tcp:0','tcp:39778']))
path=P('work/mkvpart.bin')
try:
 start=time.time()
 for trial in range(3):
  n=path.stat().st_size if path.exists() else 0
  if n>=32*1024*1024 or time.time()-start>125:break
  c=http.client.HTTPConnection('127.0.0.1',port,timeout=40)
  try:
   c.request('GET','/'+P('work/mkv115.id').read_text().strip()+'.mp4',headers={'Host':'127.0.0.1:39778','Range':'bytes=%d-33554431'%n})
   r=c.getresponse()
   print('status',r.status,'first',time.time()-start,flush=True)
   if r.status!=206 or not r.getheader('Content-Range','').startswith('bytes %d-'%n):break
   with path.open('ab') as f:
    while time.time()-start<125:
     buf=r.read(65536)
     if not buf:break
     f.write(buf);f.flush();n+=len(buf)
     if n%524288==0:print(n,round(time.time()-start,1),flush=True)
  except Exception as e:print(type(e).__name__,flush=True)
  finally:c.close()
finally:sp.run(adb+['forward','--remove','tcp:'+str(port)])
