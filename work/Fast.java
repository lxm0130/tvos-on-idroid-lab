import java.io.*;
import java.net.*;
import java.nio.*;
import java.lang.reflect.*;
public class Fast {
 static Class c(String n)throws Exception{return Class.forName("android."+n);}
 static Method m(Object o,String n,Class... args)throws Exception{return o.getClass().getMethod(n,args);}
 public static void main(String[] args)throws Exception{
 c("os.Looper").getMethod("prepareMainLooper").invoke(null);
 Class i=Integer.TYPE,f=Float.TYPE,sc=c("view.SurfaceControl");
 Object b=c("view.SurfaceControl$Builder").newInstance();
 m(b,"setName",String.class).invoke(b,"tvOS-sync");
 m(b,"setBufferSize",i,i).invoke(b,1920,1080);
 Object layer=m(b,"build").invoke(b);
 Object t=c("view.SurfaceControl$Transaction").newInstance();
 m(t,"setLayerStack",sc,i).invoke(t,layer,12);
 m(t,"setLayer",sc,i).invoke(t,layer,999999);
 m(t,"setMatrix",sc,f,f,f,f).invoke(t,layer,2848f/1920,0f,0f,1600f/1080);
 m(t,"show",sc).invoke(t,layer);
 Object s=c("view.Surface").newInstance();
 m(s,"copyFrom",sc).invoke(s,layer);
 Class config=c("graphics.Bitmap$Config"),bitmap=c("graphics.Bitmap");
 Object pic=bitmap.getMethod("createBitmap",i,i,config).invoke(null,1920,1080,config.getField("ARGB_8888").get(null));
 Method lock=m(s,"lockCanvas",c("graphics.Rect")),post=m(s,"unlockCanvasAndPost",c("graphics.Canvas")),copy=m(pic,"copyPixelsFromBuffer",Buffer.class);
 Method draw=c("graphics.Canvas").getMethod("drawBitmap",bitmap,f,f,c("graphics.Paint"));
 ServerSocket ss=new ServerSocket(39481,1,InetAddress.getByName("127.0.0.1"));
 ss.setSoTimeout(40000);
 System.out.println("ready");
 if(args.length>0)return;
 Socket a=ss.accept(); ss.close();a.setSoTimeout(4000);
 DataInputStream in=new DataInputStream(new BufferedInputStream(a.getInputStream()));
 byte[] data=new byte[1920*1080*4]; ByteBuffer buf=ByteBuffer.wrap(data);
 for(int n=0;n<3700;n++){
 int pts;
 try{pts=Integer.reverseBytes(in.readInt());}catch(EOFException e){break;}
 int media=Integer.reverseBytes(in.readInt());
 long start=System.nanoTime();
 in.readFully(data);buf.rewind();copy.invoke(pic,buf);
 Object canvas=lock.invoke(s,new Object[]{null});
 draw.invoke(canvas,pic,0f,0f,null);post.invoke(s,canvas);
 if(n==0)m(t,"apply").invoke(t);
 long end=System.nanoTime();
 System.out.println(n+" "+pts+" "+media+" "+(end/1000)+" "+((end-start)/1000));
 }
 Thread.sleep(250);
 }
}


