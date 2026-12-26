package fr.azzura.courbespilote;
import android.content.Context;
import android.net.wifi.WifiManager;
import com.getcapacitor.*;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.*;
import java.net.*;

@CapacitorPlugin(name="NmeaNet")
public class NmeaNetPlugin extends Plugin {
  private volatile int gen=0;
  private volatile Closeable sock;
  private WifiManager.MulticastLock lock;

  @PluginMethod public void start(PluginCall call){
    close();
    final int g=++gen;
    final String proto=call.getString("proto","udp"), host=call.getString("host","");
    final int port=call.getInt("port",10110);
    WifiManager wm=(WifiManager)getContext().getApplicationContext().getSystemService(Context.WIFI_SERVICE);
    lock=wm.createMulticastLock("nmea"); lock.acquire();
    new Thread(()->{
      byte[] buf=new byte[4096];
      try{
        if(proto.equals("tcp")){
          Socket s=new Socket(); sock=s;
          s.connect(new InetSocketAddress(host,port),5000);
          if(g!=gen){s.close();return;}
          notifyListeners("state",new JSObject());
          InputStream in=s.getInputStream(); int n;
          while(g==gen&&(n=in.read(buf))>0) send(new String(buf,0,n,"ISO-8859-1"),false);
          if(g==gen) throw new IOException("connexion fermee");
        }else{
          DatagramSocket s=new DatagramSocket(null); sock=s;
          s.setReuseAddress(true); s.setBroadcast(true); s.bind(new InetSocketAddress(port));
          if(g!=gen){s.close();return;}
          notifyListeners("state",new JSObject());
          while(g==gen){
            DatagramPacket p=new DatagramPacket(buf,buf.length); s.receive(p);
            send(new String(buf,0,p.getLength(),"ISO-8859-1"),true);
          }
        }
      }catch(Exception e){
        if(g==gen){ JSObject o=new JSObject(); o.put("message",String.valueOf(e.getMessage())); notifyListeners("error",o); }
      }
    }).start();
    call.resolve();
  }
  private void send(String t,boolean whole){ JSObject o=new JSObject(); o.put("text",t); o.put("whole",whole); notifyListeners("data",o); }
  private void close(){
    gen++;
    try{ if(sock!=null) sock.close(); }catch(Exception e){}
    if(lock!=null&&lock.isHeld()) lock.release();
  }
  @PluginMethod public void stop(PluginCall call){ close(); call.resolve(); }
  @Override protected void handleOnDestroy(){ close(); }
}
