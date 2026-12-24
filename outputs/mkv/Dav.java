import java.io.*;
import java.net.*;
import java.util.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;
public class Dav implements Runnable{
 static final String host="127.0.0.1:39778",base="https://dav.example.org",key=UUID.randomUUID().toString();
 static volatile String auth="",film="";
 static String html,stream;
 static volatile Set<String> allowed=new HashSet<String>();
 Socket s;InputStream in;OutputStream out;
 Dav(Socket z){s=z;}
 static String read(InputStream in,int max)throws Exception{
 ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
 while((n=in.read(buf))>0){if(b.size()+n>max)throw new Exception();b.write(buf,0,n);}return b.toString("UTF-8");}
 static String line(InputStream in)throws Exception{StringBuilder b=new StringBuilder();int x;while((x=in.read())>=0&&x!=10){if(x!=13)b.append((char)x);if(b.length()>16384)throw new Exception();}if(x<0)throw new EOFException();return b.toString();}
 static Map<String,String> headers(InputStream i)throws Exception{Map<String,String> h=new TreeMap<String,String>(String.CASE_INSENSITIVE_ORDER);for(int n=0;n<128;n++){String t=line(i);if(t.length()==0)return h;int k=t.indexOf(':');if(k>0)h.put(t.substring(0,k),t.substring(k+1).trim());}throw new Exception();}
 static Process curl(String path,String range,boolean dir,boolean head)throws Exception{
 if(!path.startsWith("/dav/")||path.matches(".*[\\x00-\\x20?#\\\\].*")||path.contains(".."+"/"))throw new Exception();
 ArrayList<String> c=new ArrayList<String>(Arrays.asList("/system/bin/curl","-q","-s","-g","-i","--http1.1","--connect-timeout","12","--max-time",dir?"35":"1800","--config","-","--proto","=https"));
 if(dir)Collections.addAll(c,"-X","PROPFIND","-H","Depth: 1","-H","Content-Type: application/xml","--data-binary","<d:propfind xmlns:d=\"DAV:\"><d:prop><d:resourcetype/></d:prop></d:propfind>");
 else{Collections.addAll(c,"-L","--max-redirs","5","--proto-redir","=https");if(head)c.add("-I");if(range!=null){if(!range.matches("bytes=[0-9]*-[0-9]*"))throw new Exception();Collections.addAll(c,"-H","Range: "+range);}}
 c.add(base+path);Process p=new ProcessBuilder(c).start();
 OutputStream os=p.getOutputStream();os.write(("user = \""+auth.replace("\\","\\\\").replace("\"","\\\"")+"\"\n").getBytes("UTF-8"));os.close();return p;}
 void reply(int code,String msg,boolean page)throws Exception{
 byte[] b=msg.getBytes("UTF-8");out.write(("HTTP/1.1 "+code+" Result\r\nConnection: close\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\nContent-Security-Policy: default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; frame-ancestors 'none'; form-action 'none'\r\nContent-Type: text/"+(page?"html":"plain")+"; charset=utf-8\r\nContent-Length: "+b.length+"\r\n\r\n").getBytes("UTF-8"));out.write(b);}
 void list(String path)throws Exception{
 Process p=curl(path,null,true,false);try{
 InputStream r=new BufferedInputStream(p.getInputStream());String status=line(r);headers(r);
 if(!status.contains(" 207 ")){reply(400,"WebDAV "+status.split(" ")[1]+"，请检查账号、目录和权限",false);return;}
 String xml=read(r,8388608);if(xml.contains("<!DOCTYPE"))throw new Exception();
 DocumentBuilderFactory f=DocumentBuilderFactory.newInstance();f.setNamespaceAware(true);
 Document d=f.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes("UTF-8")));
 NodeList nodes=d.getElementsByTagNameNS("*","response");
 TreeSet<String> rows=new TreeSet<String>();Set<String> found=new HashSet<String>();
 String cur=path;while(cur.length()>=5){found.add(cur);if(cur.equals("/dav/"))break;cur=cur.substring(0,cur.lastIndexOf('/',cur.length()-2)+1);}
 for(int k=0;k<nodes.getLength();k++){
 Element e=(Element)nodes.item(k);Node h=e.getElementsByTagNameNS("*","href").item(0);if(h==null)continue;
 String raw=h.getTextContent().trim();URI u=new URI(raw.replace(" ","%20"));String a=u.getRawPath();if(a==null)continue;
 if(!a.startsWith("/"))a=path+a;
 if(!a.startsWith("/dav/")||a.contains("\n")||a.contains("\r"))continue;
 boolean dir=e.getElementsByTagNameNS("*","collection").getLength()>0||a.endsWith("/");
 if(dir&&!a.endsWith("/"))a+="/";
 if(a.equals(path)||(!dir&&!a.toLowerCase(Locale.US).matches(".*\\.(mp4|m4v|mov|mkv)")))continue;
 found.add(a);rows.add((dir?"D":"F")+a);
 }
 allowed=found;StringBuilder b=new StringBuilder(path);for(String row:rows)b.append('\n').append(row);reply(200,b.toString(),false);
 }finally{p.destroy();}}
 void media(String file,String range,boolean head,boolean probe)throws Exception{
 Process p=curl(file,range,false,head);try{
 InputStream r=new BufferedInputStream(p.getInputStream(),65536);String st;Map<String,String> h;int code;
 do{st=line(r);code=Integer.parseInt(st.split(" ")[1]);h=headers(r);}while(code>=300&&code<400&&h.containsKey("Location"));
 if(probe){if(code==206&&h.containsKey("Content-Range")&&r.read()!=-1){film=file;reply(200,"OK",false);}else reply(400,"分段读取失败 HTTP "+code+"，请换一部影片 或检查 CD2",false);return;}
 if(code!=200&&code!=206){reply(502,"Upstream "+code,false);return;}
 String res="HTTP/1.1 "+code+" "+(code==206?"Partial Content":"OK")+"\r\nConnection: close\r\nContent-Type: application/octet-stream\r\nAccept-Ranges: bytes\r\nCache-Control: no-store\r\n";
 for(String name:new String[]{"Content-Length","Content-Range"})if(h.containsKey(name))res+=name+": "+h.get(name)+"\r\n";
 out.write((res+"\r\n").getBytes("US-ASCII"));if(!head){byte[] buf=new byte[65536];int n;while((n=r.read(buf))>0)out.write(buf,0,n);}
 }finally{p.destroy();}}
 void serve()throws Exception{
 s.setSoTimeout(10000);in=new BufferedInputStream(s.getInputStream());out=s.getOutputStream();
 String[] q=line(in).split(" ");Map<String,String> h=headers(in);if(!host.equals(h.get("Host")))return;
 String op=q[1];
 if(q[0].equals("GET")&&op.equals("/")){reply(200,html,true);return;}
 if(op.equals(stream)&&film.length()>0&&(q[0].equals("GET")||q[0].equals("HEAD"))){media(film,h.get("Range"),q[0].equals("HEAD"),false);return;}
 if(!"POST".equals(q[0])||!key.equals(h.get("X-Session"))||!("http://"+host).equals(h.get("Origin"))){reply(403,"请使用手机上自动打开的页面，勿刷新",false);return;}
 int len=Integer.parseInt(h.get("Content-Length"));if(len<0||len>16384)return;byte[] b=new byte[len];new DataInputStream(in).readFully(b);String val=new String(b,"UTF-8");
 if(op.equals("/exit")){reply(200,"OK",false);s.close();System.exit(0);}
 if(op.equals("/login")){String[] parts=val.split("\n",2);if(parts.length!=2||parts[0].contains(":")||val.contains("\r")||parts[1].contains("\n"))throw new Exception();auth=parts[0]+":"+parts[1];film="";list("/dav/");return;}
 if(!allowed.contains(val)){reply(400,"目录已变化，请重新登录",false);return;}
 if(op.equals("/ls")&&val.endsWith("/"))list(val);
 else if(op.equals("/pick")&&val.toLowerCase(Locale.US).matches(".*\\.(mp4|m4v|mov|mkv)"))media(val,"bytes=0-1",false,true);
 else reply(400,"支持 MKV、MP4、M4V、MOV，请换一部影片",false);
 }
 public void run(){try{serve();}catch(Exception e){try{reply(500,"连接或目录解析失败，请重试",false);}catch(Exception ignore){}}finally{try{s.close();}catch(Exception ignore){}}}
 public static void main(String[] args)throws Exception{
 html=read(new FileInputStream("/data/local/tmp/mkv115.html"),100000);stream="/"+read(new FileInputStream("/data/local/tmp/mkv115.id"),100).trim()+".mp4";
 ServerSocket ss=new ServerSocket(39778,12,InetAddress.getByName("127.0.0.1"));
 new ProcessBuilder("/system/bin/am","start","-a","android.intent.action.VIEW","-p","com.android.chrome","-d","http://"+host+"/#"+key).start().waitFor();
 while(true)new Thread(new Dav(ss.accept())).start();}
}
