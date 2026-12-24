from remux import *
adb=[r'adb','-s','DEVICE_IP:5555']
assert sp.check_output(adb+['shell','getprop ro.serialno']).strip()==b'DEVICE_SERIAL'
port=int(sp.check_output(adb+['forward','tcp:0','tcp:39778']))
try:
 url='http://127.0.0.1:%d/%s.mp4'%(port,P('work/mkv115.id').read_text().strip())
 from chunks import fetch,time
 start=time.time()
 raw=fetch(port,P('work/mkv115.id').read_text().strip(),0,65536)
 print(len(raw),time.time()-start)
 r=sp.run([ff,'-hide_banner','-f','matroska','-i','pipe:0'],input=raw,capture_output=True,timeout=10)
 for l in r.stderr.decode(errors='replace').splitlines():
  if re.search('Stream #.*(Audio|Video):',l):print(l[:185])
  if 'Error' in l:print(l.split('Error')[-1][:60].split('http')[0])
finally:sp.run(adb+['forward','--remove','tcp:'+str(port)])


