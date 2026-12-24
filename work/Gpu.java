import java.io.*;
import java.net.*;
import java.nio.*;
import java.lang.reflect.*;
public class Gpu {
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
 Class ec=c("opengl.EGLConfig");
 Object display=g("eglGetDisplay",0);
 int[] v=new int[3];
 g("eglInitialize",display,v,0,v,1);
 Object configs=Array.newInstance(ec,1);
 g("eglChooseConfig",display,new int[]{12324,8,12323,8,12322,8,12321,8,12339,4,12352,64,12344},0,configs,0,1,v,0);
 Object cfg=Array.get(configs,0);
 Object ctx=g("eglCreateContext",display,cfg,c("opengl.EGL14").getField("EGL_NO_CONTEXT").get(null),new int[]{12440,3,12344},0);
 Object surf=g("eglCreateWindowSurface",display,cfg,s,new int[]{12344},0);
 if(!Boolean.TRUE.equals(g("eglMakeCurrent",display,surf,surf,ctx)))throw new Exception("EGL "+g("eglGetError"));
 System.out.println(g("glGetString",7937)+" "+g("glGetString",7938));
 Object prog=g("glCreateProgram");
 shader(prog,35633,"#version 310 es\nout vec2 uv;void main(){vec2 p=vec2((gl_VertexID<<1)&2,gl_VertexID&2);uv=vec2(p.x,1.-p.y);gl_Position=vec4(p*2.-1.,0.,1.);}");
 shader(prog,35632,"#version 310 es\nprecision highp float;precision highp int;in vec2 uv;layout(std430,binding=0) readonly buffer Video{uint data[];};out vec4 col;float getByte(int i){return float((data[i>>2]>>uint(8*(i&3)))&255u)/255.;}void main(){ivec2 p=clamp(ivec2(uv*vec2(1920.,1080.)),ivec2(0),ivec2(1919,1079));int i=2073600+(p.y/2)*1920+(p.x&~1);float y=1.16438*(getByte(p.y*1920+p.x)-16./255.);vec2 c=vec2(getByte(i),getByte(i+1))-128./255.;col=vec4(y+1.596*c.y,y-.392*c.x-.813*c.y,y+2.017*c.x,1.);}");
 g("glLinkProgram",prog);g("glUseProgram",prog);
 g("glViewport",0,0,1920,1080);
 int[] pb=new int[3];g("glGenBuffers",3,pb,0);
 int target=37074,len=3110400;
 for(int k:pb){g("glBindBuffer",target,k);g("glBufferData",target,len,null,35040);}
 check();
 java.nio.channels.ServerSocketChannel server=java.nio.channels.ServerSocketChannel.open();
 server.socket().bind(new InetSocketAddress("127.0.0.1",39481));
 ByteBuffer h=ByteBuffer.allocateDirect(8).order(ByteOrder.LITTLE_ENDIAN);
 java.nio.channels.SocketChannel a=null;
 System.out.println("ready");
 for(int n=-1;n<3700;n++){
 int pts=0,media=0;
 if(n>=0){
 h.clear();if(!read(a,h))break;pts=h.getInt(0);media=h.getInt(4);
 }
 long start=System.nanoTime();
 g("glBindBuffer",target,pb[(n+3)%3]);
 ByteBuffer buf=(ByteBuffer)g("glMapBufferRange",target,0,len,10);
 if(buf==null||!buf.isDirect())throw new Exception("mapping");
 if(n>=0&&!read(a,buf))break;
 if(!Boolean.TRUE.equals(g("glUnmapBuffer",target)))throw new Exception("unmap");
 g("glBindBufferBase",target,0,pb[(n+3)%3]);
 g("glDrawArrays",4,0,3);check();
 if(n<0){
 g("glFinish");System.out.println("SSBO x3 verified");
 if(args.length>0)return;
 a=server.accept();server.close();continue;
 }
 if(!Boolean.TRUE.equals(g("eglSwapBuffers",display,surf)))throw new Exception("swap");
 if(n==0)m(t,"apply").invoke(t);
 long end=System.nanoTime();
 System.out.println(n+" "+pts+" "+media+" "+(end/1000)+" "+((end-start)/1000));
 }
 Thread.sleep(250);
 }
 static boolean read(java.nio.channels.SocketChannel a,ByteBuffer b)throws Exception{while(b.hasRemaining())if(a.read(b)<0)return false;return true;}
 static void check()throws Exception{int e=(Integer)g("glGetError");if(e!=0)throw new Exception("GL "+e);}
 static void shader(Object p,int type,String src)throws Exception{
 Object sh=g("glCreateShader",type);g("glShaderSource",sh,src);g("glCompileShader",sh);System.out.println(g("glGetShaderInfoLog",sh));g("glAttachShader",p,sh);
 }
 static java.util.HashMap<String,Method> cache=new java.util.HashMap<String,Method>();
 static Object g(String name,Object... a)throws Exception{
 Method mm=cache.get(name);
 if(mm==null){
 Class owner=c(name.startsWith("egl")?"opengl.EGL14":"opengl.GLES31");
 outer:for(Method method:owner.getMethods()){
 if(!method.getName().equals(name))continue;
 Class[] ts=method.getParameterTypes();if(ts.length!=a.length)continue;
 for(int j=0;j<a.length;j++)if(a[j]!=null&&!ts[j].isInstance(a[j])&&!(ts[j]==Integer.TYPE&&a[j] instanceof Integer))continue outer;
 mm=method;cache.put(name,mm);break;
 }
 if(mm==null)throw new Exception(name);
 }
 return mm.invoke(null,a);
 }
}

