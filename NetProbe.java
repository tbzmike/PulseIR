package za.co.tbzmike.irnetprobe;
import android.app.Instrumentation;
import android.app.Activity;
import android.os.Bundle;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import java.net.*;
import java.io.*;
import org.json.JSONObject;

/** Generic connectivity probe for testing the public GitHub release endpoint. */
public final class NetProbe extends Instrumentation {
 @Override public void onCreate(Bundle args){super.onCreate(args);start();}
 @Override public void onStart(){
  Bundle out=new Bundle();
  HttpURLConnection c=null;
  try {
   ConnectivityManager cm=(ConnectivityManager)getTargetContext().getSystemService("connectivity");
   Network net=cm.getActiveNetwork();
   NetworkCapabilities caps=net==null?null:cm.getNetworkCapabilities(net);
   out.putString("capabilities",String.valueOf(caps));
   out.putString("device_time",new java.util.Date().toString());
   InetAddress[] dns=InetAddress.getAllByName("api.github.com");
   out.putString("dns",java.util.Arrays.toString(dns));
   c=(HttpURLConnection)new URL("https://api.github.com/repos/tbzmike/PulseIR/releases/latest").openConnection();
   c.setInstanceFollowRedirects(false);
   c.setConnectTimeout(10000);c.setReadTimeout(12000);
   c.setRequestProperty("User-Agent","TebzaIR-Android-network-test");c.setRequestProperty("Accept","application/vnd.github+json");
   int code=c.getResponseCode();
   out.putString("http_code",String.valueOf(code));
   out.putString("ratelimit_remaining",String.valueOf(c.getHeaderField("X-RateLimit-Remaining")));
   out.putString("retry_after",String.valueOf(c.getHeaderField("Retry-After")));
   if(code==200){
    try(InputStream in=c.getInputStream();ByteArrayOutputStream data=new ByteArrayOutputStream()){
     byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){if(data.size()+n>2097152)throw new IOException("Metadata exceeds cap");data.write(buf,0,n);}
     JSONObject json=new JSONObject(data.toString("UTF-8"));
     out.putString("tag_name",json.optString("tag_name",""));
     if("v1.2.10".equals(json.optString("tag_name")))out.putString("ready","yes");
    }
   }
  } catch(Exception e){
   out.putString("exception",e.toString());
   if(e.getCause()!=null)out.putString("cause",e.getCause().toString());
  } finally{if(c!=null)c.disconnect();finish(Activity.RESULT_OK,out);}
 }
}
