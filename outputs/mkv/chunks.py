import http.client,time
def fetch(port,token,start,size):
 c=http.client.HTTPConnection('127.0.0.1',port,timeout=35)
 try:
  c.request('GET','/'+token+'.mp4',headers={'Host':'127.0.0.1:39778','Range':'bytes=%d-%d'%(start,start+size-1)})
  r=c.getresponse()
  if r.status!=206:raise IOError('HTTP '+str(r.status))
  if not r.getheader('Content-Range','').startswith('bytes %d-'%start):raise IOError('range mismatch')
  return r.read(size)
 finally:c.close()
