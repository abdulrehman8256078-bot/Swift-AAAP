package com.swift.aaplay;
import android.app.AlertDialog;
import android.bluetooth.*;
import android.graphics.*;
import android.media.audiofx.Visualizer;
import android.media.session.MediaController;
import java.io.*;
import java.net.*;
import java.util.*;

class Pages {
  final MainActivity a; Visualizer vis; float amp, st[]=new float[3]; long t0,prevT; float prevV; boolean run;
  volatile BluetoothSocket sock; volatile ServerSocket server; volatile boolean wantCodes;
  volatile String obd="Tap CONNECT",codes="",cool="--",volt="--",load="--",thr="--"; volatile int rpm;
  String url=""; long wxAt; final ArrayList<double[]> trail=new ArrayList<>();
  final String[] ICON={"12,3 20,21 12,16 4,21 12,3","9,18 9,5 19,3 19,16;5,18 9,18 9,21 5,21 5,18;15,16 19,16 19,19 15,19 15,16",
    "6,3 10,4 10,9 8,10 14,16 15,14 20,15 21,19 17,21 9,17 4,9 3,6 6,3","4,4 9,4 9,9 4,9 4,4;15,4 20,4 20,9 15,9 15,4;4,15 9,15 9,20 4,20 4,15;15,15 20,15 20,20 15,20 15,15",
    "12,4 18,8 18,16 12,20 6,16 6,8 12,4;12,4 12,20","3,7 21,7;3,17 21,17;8,4 8,10;16,14 16,20","8,20 8,4 15,4 18,7 15,12 8,12"};
  Pages(MainActivity m){a=m;}
  int ac(){return a.ACCENTS[a.sp.getInt("accent",0)];}

  void icon(Canvas c,Paint p,int i,float x,float y){
    p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.5f);p.setColor(ac());
    for(String line:ICON[i].split(";")){Path path=new Path();boolean first=true;
      for(String pt:line.split(" ")){String[] q=pt.split(",");float px=x+Integer.parseInt(q[0])*1.4f,py=y+Integer.parseInt(q[1])*1.4f;
        if(first)path.moveTo(px,py);else path.lineTo(px,py);first=false;} c.drawPath(path,p);}
    p.setStyle(Paint.Style.FILL);p.setStrokeWidth(1);}

  String tile(int m){long min=(android.os.SystemClock.elapsedRealtime()-a.start)/60000;
    return m==0?min+" min":m==1?String.format("%.1f km",a.metres/1000):m==2?""+(int)a.speed:a.sp.getString("wx","--");}

  void radar(Canvas c,Paint p){
    p.setStyle(Paint.Style.STROKE);p.setColor(ac()&0x55ffffff);
    for(int r=22;r<=66;r+=22)c.drawCircle(844,78,r,p);
    if(a.last!=null)for(double[] d:trail){float x=(float)((d[1]-a.last.getLongitude())*40000),y=(float)((a.last.getLatitude()-d[0])*40000);
      if(x*x+y*y<4356)c.drawCircle(844+x,78+y,2,p);}
    p.setStyle(Paint.Style.FILL);}

  void fix(){
    double la=a.last.getLatitude(),lo=a.last.getLongitude(); trail.add(new double[]{la,lo}); if(trail.size()>120)trail.remove(0);
    long now=a.last.getTime(); float v=a.speed;
    if(v<1){run=false;t0=now;}
    else if(!run&&prevV<1&&t0>0){run=true;st=new float[3];}
    if(run)for(int i=0;i<3;i++){int target=i==0?60:i==1?80:100;
      if(st[i]==0&&v>=target&&v>prevV){st[i]=(prevT+(now-prevT)*(target-prevV)/(v-prevV)-t0)/1000f;
        float best=a.sp.getFloat("best"+target,0);if(best==0||st[i]<best)a.sp.edit().putFloat("best"+target,st[i]).apply();}}
    prevV=v;prevT=now;
    if(System.currentTimeMillis()-wxAt>900000){wxAt=System.currentTimeMillis();
      final String u="https://api.open-meteo.com/v1/forecast?current_weather=true&latitude="+la+"&longitude="+lo;
      new Thread(()->{try{Scanner s=new Scanner(new URL(u).openStream()).useDelimiter("\\A");
        double t=new org.json.JSONObject(s.next()).getJSONObject("current_weather").getDouble("temperature");s.close();
        a.sp.edit().putString("wx",Math.round(t)+"°C").apply();}catch(Exception e){wxAt=0;}}).start();}}

  void open(int n){a.page=n;
    if(n==3)try{vis=new Visualizer(0);vis.setCaptureSize(Visualizer.getCaptureSizeRange()[0]);vis.setEnabled(true);}catch(Exception e){vis=null;}
    if(n==4)serve();}
  void close(){a.page=0; if(vis!=null){vis.release();vis=null;}
    try{if(sock!=null)sock.close();}catch(IOException e){} sock=null;
    try{if(server!=null)server.close();}catch(IOException e){} server=null;}

  void gauge(Canvas c,Paint p,float x,float v,float max,String label){
    RectF r=new RectF(x-120,110,x+120,350);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(16);
    p.setColor(0xff222833);c.drawArc(r,135,270,false,p);p.setColor(ac());c.drawArc(r,135,270*Math.min(1,v/max),false,p);
    p.setStrokeWidth(1);a.dash.text(c,""+(int)v,x,245,56,-1);a.dash.text(c,label,x,285,18,ac());}

  void draw(Canvas c){
    Paint p=a.dash.p; a.dash.text(c,"‹ BACK",70,45,22,ac());
    if(a.page==1){gauge(c,p,300,a.speed,180,"KM/H");gauge(c,p,724,run?(prevT-t0)/1000f:0,30,"SECONDS");
      for(int i=0;i<3;i++){int t=i==0?60:i==1?80:100;float b=a.sp.getFloat("best"+t,0);
        a.dash.text(c,"0–"+t+":  "+(st[i]>0?String.format("%.1f s",st[i]):"--"),212+i*300,440,30,-1);
        a.dash.text(c,"Best "+(b>0?String.format("%.1f s",b):"--"),212+i*300,480,20,ac());}
      a.dash.text(c,"Stop fully to arm. Closed roads or track only.",512,560,18,0xff8891a0);}
    else if(a.page==2){gauge(c,p,200,rpm,7000,"RPM");
      String[] s={"Coolant "+cool,"Battery "+volt,"Load "+load,"Throttle "+thr};
      for(int i=0;i<4;i++)a.dash.text(c,s[i],520+(i%2)*300,180+(i/2)*100,28,-1);
      a.dash.text(c,"CONNECT",380,450,28,ac());a.dash.text(c,"READ CODES",700,450,28,ac());
      a.dash.text(c,obd,512,510,20,0xff8891a0);
      String[] l=codes.split("\n");for(int i=0;i<l.length;i++)a.dash.text(c,l[i],512,550+i*26,24,-1);}
    else if(a.page==3){
      byte[] w=new byte[vis==null?0:vis.getCaptureSize()]; float level=a.playing()?.5f:.08f;
      if(vis!=null&&vis.getWaveForm(w)==0){float sum=0;for(byte b:w)sum+=Math.abs((b&255)-128);if(sum>0)level=Math.min(1,sum/w.length/48);}
      amp+=(level-amp)*.2f; double t=System.currentTimeMillis()/300.0;
      p.setStyle(Paint.Style.STROKE);
      for(int n=0;n<3;n++){Path path=new Path();for(int x=0;x<=1024;x+=8){float y=(float)(300+Math.sin(x/(70.0+n*30)+t*(1+n*.3))*amp*150*Math.sin(Math.PI*x/1024));
          if(x==0)path.moveTo(x,y);else path.lineTo(x,y);}
        p.setStrokeWidth(12);p.setColor(ac()&0x33ffffff);c.drawPath(path,p);p.setStrokeWidth(3);p.setColor(ac());c.drawPath(path,p);}
      p.setStrokeWidth(1);p.setStyle(Paint.Style.FILL);
      a.dash.text(c,a.meta("android.media.metadata.TITLE","No music"),512,80,28,-1);
      a.dash.text(c,"⏮",362,540,60,ac());a.dash.text(c,a.playing()?"⏸":"▶",512,540,70,-1);a.dash.text(c,"⏭",662,540,60,ac());}
    else{a.dash.text(c,"Join the same Wi-Fi, then type this on your phone",512,240,28,-1);a.dash.text(c,url,512,330,44,ac());}}

  boolean tap(float x,float y,boolean held){
    if(a.page>0){
      if(x<160&&y<70)close();
      else if(a.page==2&&y>415&&y<480){if(x>540)wantCodes=true;else connect();}
      else if(a.page==3&&y>470)a.media(x<437?0:x>587?2:1);
      return true;}
    if(x<120){int i=(int)((y-85)/70); if(!held||y<85||i>2)return false; a.pick("dock"+i);return true;}
    if(x>128&&x<664){
      if(y<75&&x<235){open(1);return true;}
      if(y<75&&x>555){open(2);return true;}
      if(held&&y>470){String k="tile"+Math.min(2,(int)((x-140)/174));a.sp.edit().putInt(k,(a.sp.getInt(k,(int)((x-140)/174))+1)%4).apply();return true;}}
    MediaController m=a.mc;
    if(x>672&&y>300&&y<475){
      if(y>445&&m!=null&&m.getMetadata()!=null)m.getTransportControls().seekTo((long)(Math.max(0,Math.min(1,(x-700)/288))*m.getMetadata().getLong("android.media.metadata.DURATION")));
      else open(3);
      return true;}
    return false;}

  String ask(String cmd)throws IOException{
    sock.getOutputStream().write((cmd+"\r").getBytes());StringBuilder b=new StringBuilder();int ch;
    while((ch=sock.getInputStream().read())!=-1&&ch!='>')b.append((char)ch);
    if(ch==-1)throw new IOException("closed");return b.toString().trim();}
  int val(String pid,int n)throws IOException{
    String r=ask("01"+pid).replaceAll("\\s","");int i=r.indexOf("41"+pid);
    if(i<0||r.length()<i+4+n*2)return -1;return Integer.parseInt(r.substring(i+4,i+4+n*2),16);}
  static String dtc(String h){int v=Integer.parseInt(h,16);return v==0?"":""+"PCBU".charAt(v>>14)+((v>>12)&3)+String.format("%03X",v&0xfff)+"  ";}
  String readCodes()throws IOException{
    String d=ask("ATDPN");boolean can=Character.digit(d.charAt(d.length()-1),16)>=6;String r=ask("03"),out="";
    if(can){String all="";for(String l:r.split("[\r\n]+")){l=l.replaceAll("^\\s*\\w:|\\s","");if(l.length()>3)all+=l;}
      int i=all.indexOf("43");if(i<0)return r;int n=Integer.parseInt(all.substring(i+2,i+4),16);
      for(int j=i+4;n>0&&j+4<=all.length();j+=4,n--)out+=dtc(all.substring(j,j+4));}
    else{if(!r.contains("43"))return r;
      for(String l:r.split("[\r\n]+")){l=l.replaceAll("\\s","");if(l.startsWith("43"))for(int j=2;j+4<=l.length();j+=4)out+=dtc(l.substring(j,j+4));}}
    return out.isEmpty()?"No stored codes":out;}
  void connect(){
    BluetoothAdapter ad=BluetoothAdapter.getDefaultAdapter();
    if(ad==null||!ad.isEnabled()){obd="Turn Bluetooth on";return;}
    final ArrayList<BluetoothDevice> d=new ArrayList<>(ad.getBondedDevices());String[] n=new String[d.size()];
    for(int i=0;i<n.length;i++)n[i]=d.get(i).getName();
    new AlertDialog.Builder(a).setTitle("Paired ELM327").setItems(n,(x,i)->new Thread(()->{try{
      if(sock!=null)sock.close();obd="Connecting…";
      BluetoothSocket s=d.get(i).createRfcommSocketToServiceRecord(UUID.fromString("00001101-0000-1000-8000-00805F9B34FB"));
      sock=s;s.connect();ask("ATZ");ask("ATE0");ask("ATSP0");
      while(sock==s){int v=val("0C",2);rpm=v<0?0:v/4;v=val("05",1);cool=v<0?"--":(v-40)+"°C";
        v=val("04",1);load=v<0?"--":v*100/255+"%";v=val("11",1);thr=v<0?"--":v*100/255+"%";volt=ask("ATRV");obd="Connected";
        if(wantCodes){wantCodes=false;codes=readCodes();}Thread.sleep(300);}
    }catch(Exception e){obd="Disconnected: "+e.getMessage();}}).start()).show();}

  void serve(){
    String ip="?";try{for(NetworkInterface n:Collections.list(NetworkInterface.getNetworkInterfaces()))
      for(InetAddress i:Collections.list(n.getInetAddresses()))if(!i.isLoopbackAddress()&&i instanceof Inet4Address)ip=i.getHostAddress();}catch(Exception e){}
    final String pin="/"+(1000+new Random().nextInt(9000));url="http://"+ip+":8080"+pin;
    new Thread(()->{try{server=new ServerSocket(8080);ServerSocket sv=server;
      while(!sv.isClosed()){try(Socket s=sv.accept()){s.setSoTimeout(10000);
        DataInputStream in=new DataInputStream(s.getInputStream());String first=in.readLine(),l;int len=0;
        while((l=in.readLine())!=null&&!l.isEmpty())if(l.toLowerCase(Locale.US).startsWith("content-length:"))len=Integer.parseInt(l.substring(15).trim());
        String[] q=first.split(" ");String body="Not found";
        if(q[1].startsWith(pin)&&q[0].equals("GET"))body="<meta charset=utf-8><h2>AAplay upload</h2>"+input("car","Car PNG")+input("welcome","Welcome audio");
        else if(q[0].equals("PUT")&&q[1].startsWith(pin+"/")&&len>0&&len<10000000){
          String kind=q[1].endsWith("car")?"car":"welcome";byte[] data=new byte[len];in.readFully(data);
          File f=a.file(kind);f.getParentFile().mkdirs();try(FileOutputStream o=new FileOutputStream(f)){o.write(data);}
          if(kind.equals("car")){a.sp.edit().putString("car","custom").apply();a.runOnUiThread(a::loadCar);}body="Saved";}
        s.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nConnection: close\r\n\r\n"+body).getBytes("UTF-8"));
      }catch(Exception e){}}}catch(IOException e){url="Upload server failed to start";}}).start();}
  String input(String k,String label){return "<p>"+label+" <input type=file onchange=\"fetch(location.pathname+'/"+k+"',{method:'PUT',body:this.files[0]}).then(r=>r.text()).then(alert)\">";}
}
