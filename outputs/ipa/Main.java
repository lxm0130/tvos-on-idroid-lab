// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lab.tvdrop;
import android.app.*;import android.content.*;import android.graphics.*;import android.os.Bundle;import android.view.*;import android.widget.*;
import java.io.*;import java.util.*;import java.util.zip.*;import java.nio.*;import java.nio.file.Files;
public class Main extends Activity {
 File stage,job,result;TextView status;Button pick,install;String id;boolean busy;
 int dp(int n){return(int)(n*getResources().getDisplayMetrics().density);}
 TextView line(LinearLayout l,String text,int size,int color){TextView t=new TextView(this);t.setText(text);t.setTextColor(color);t.setTextSize(size);t.setPadding(0,dp(10),0,dp(12));l.addView(t);return t;}
 Button button(LinearLayout l,String text){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextColor(0xff102032);b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff65e2c1));l.addView(b,-1,dp(64));return b;}
 public void onCreate(Bundle saved){
 super.onCreate(saved);File root=getFilesDir();stage=new File(root,"stage");job=new File(root,"job.ipa");result=new File(root,"result");
 ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xff101928);LinearLayout l=new LinearLayout(this);l.setOrientation(1);scroll.addView(l);l.setPadding(dp(24),dp(58),dp(24),dp(50));setContentView(scroll);
 line(l,"TV DROP   /   01",15,0xff65e2c1);line(l,"安装到 tvOS",31,Color.WHITE);line(l,"选择已获授权的 Apple TV 应用包。仅支持已签名、未加密的 ARM64 版本。不覆盖已有应用。",16,0xffb7c8dc);
 pick=button(l,"选择 IPA 文件");status=line(l,"待选择  ·  只读取你指定的文件",16,0xffd9edff);
 install=button(l,"确认安装");install.setVisibility(8);
 line(l,"无线 ADB 辅助模式\n安装时请保持电脑助手在线。确认后会传送应用包到电脑并重启 iDroid。",14,0xff96aac6);
 pick.setOnClickListener(v->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),42));
 install.setOnClickListener(v->{if(job.exists()||!stage.isFile())return;result.delete();if(stage.renameTo(job)){install.setVisibility(8);waitJob();}else status.setText("无法提交，请重新选择");});
 if(job.exists())waitJob();else if(result.exists())showResult();
 }
 void showResult(){try{status.setText(new String(Files.readAllBytes(result.toPath()),"UTF-8"));}catch(Exception e){status.setText("结果读取失败");}}
 void waitJob(){if(isDestroyed())return;pick.setEnabled(!job.exists());if(!job.exists()){showResult();return;}status.setText("等待电脑助手或 tvOS 返回结果…");status.postDelayed(this::waitJob,1500);}
 protected void onActivityResult(int r,int code,Intent data){super.onActivityResult(r,code,data);if(r!=42||code!=RESULT_OK||data==null||data.getData()==null)return;
 pick.setEnabled(false);install.setVisibility(8);status.setText("正在检查安装包…");
 new Thread(()->{try(InputStream in=getContentResolver().openInputStream(data.getData())){
 try(OutputStream out=new FileOutputStream(stage)){copy(in,out,536870912);}
 String info=inspect(stage);runOnUiThread(()->{status.setText(info);install.setVisibility(0);pick.setEnabled(true);});
 }catch(Exception e){stage.delete();runOnUiThread(()->{status.setText("无法安装 · "+e.getMessage());pick.setEnabled(true);});}}).start();}
 static void copy(InputStream in,OutputStream out,int max)throws Exception{byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1){if((max-=n)<0)throw new IOException("文件超出限制");out.write(buf,0,n);}}
 static void check(boolean b,String s)throws IOException{if(!b)throw new IOException(s);}
 static String inspect(File file)throws Exception{
 try(ZipFile z=new ZipFile(file)){String root=null;Enumeration<? extends ZipEntry> entries=z.entries();
 while(entries.hasMoreElements()){String p=entries.nextElement().getName();if(p.matches("Payload/[^/]+[.]app/Info[.]plist")){check(root==null,"包含多个应用");root=p.substring(0,p.length()-10);}}
 check(root!=null,"没有标准 Payload 应用目录");ByteArrayOutputStream out=new ByteArrayOutputStream();copy(z.getInputStream(z.getEntry(root+"Info.plist")),out,2097152);
 Map<String,String> m=IpaPayload.read(out.toByteArray());check(m!=null,"Info.plist 无效");String id=m.get("CFBundleIdentifier"),exe=m.get("CFBundleExecutable");
 check(id!=null&&id.matches("[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+")&&!id.toLowerCase(Locale.ROOT).startsWith("com.apple."),"无效或保留的标识符");
 check(exe!=null&&!exe.contains("/")&&z.getEntry(root+exe)!=null,"缺少可执行文件");
 DataInputStream in=new DataInputStream(z.getInputStream(z.getEntry(root+exe)));byte[] h=new byte[32];in.readFully(h);ByteBuffer b=ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
 check(b.getInt(0)==0xfeedfacf&&b.getInt(4)==0x100000c,"需要单架构 ARM64 包");int count=b.getInt(16),size=b.getInt(20);
 check(size>=8&&size<=4194304&&count>0&&count<=size/8,"程序头无效");byte[] cmds=new byte[size];in.readFully(cmds);b=ByteBuffer.wrap(cmds).order(ByteOrder.LITTLE_ENDIAN);
 int platform=0,pos=0;boolean signed=false;
 for(int i=0;i<count;i++){int cmd=b.getInt(pos),n=b.getInt(pos+4);check(n>=8&&n<=size-pos,"程序头不完整");
 if(cmd==50)platform=b.getInt(pos+8);if(cmd==47)platform=3;if(cmd==29)signed=true;
 if(cmd==44||cmd==33)check(b.getInt(pos+16)==0,"App Store 加密应用不受支持");pos+=n;}
 check(platform==3,"不是 Apple TV 真机版本");check(signed,"缺少代码签名");
 return id+"\n版本 "+m.get("CFBundleShortVersionString")+"   ·   tvOS / ARM64\n初检通过，电脑端将复核包结构。";
 }}
}
