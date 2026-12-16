package io.lan.batterylink;
import java.io.*;
import java.net.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

final class Relay {
    private final Set<HttpsURLConnection> active=ConcurrentHashMap.newKeySet();
    volatile boolean closed;
    interface Sink {
        void state(boolean connected,int delay);
        void message(String payload);
        default void message(String payload,String title){message(payload);}
    }
    private HttpsURLConnection connect(String path) throws IOException {
        HttpsURLConnection h=(HttpsURLConnection)new URL("https://ntfy.sh/"+path).openConnection();
        h.setConnectTimeout(12000); h.setReadTimeout(path.contains("/")?95000:15000);
        h.setInstanceFollowRedirects(false); h.setUseCaches(false);
        h.setRequestProperty("Accept-Encoding","identity");
        h.setRequestProperty("User-Agent","BatteryLink/2.2");
        active.add(h);
        if(closed){active.remove(h);throw new InterruptedIOException();}
        return h;
    }
    void close(){
        closed=true;
        new Thread(()->{for(HttpsURLConnection h:active)h.disconnect();},"Disconnect").start();
    }
    private static String line(InputStream in)throws IOException{
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        while(buf.size()<16384){
            int ch=in.read();
            if(ch<0 && buf.size()==0) throw new EOFException();
            if(ch<0 || ch==10)return buf.toString("UTF-8");
            buf.write(ch);
        }
        throw new IOException("oversized event");
    }
    void publish(String topic,String payload,boolean query)throws Exception{
        publish(topic,payload,query,null);
    }
    void publish(String topic,String payload,boolean query,String title)throws Exception{
        HttpsURLConnection h=connect(topic);
        try{
            byte[] raw=payload.getBytes(StandardCharsets.US_ASCII);
            h.setRequestMethod("POST");h.setDoOutput(true);
            h.setRequestProperty("Content-Type","text/plain; charset=utf-8");
            if(query)h.setRequestProperty("X-Cache","no");
            if(title!=null)h.setRequestProperty("X-Title",title);
            h.setFixedLengthStreamingMode(raw.length);
            try(OutputStream out=h.getOutputStream()){out.write(raw);}
            if(h.getResponseCode()!=200)throw new IOException("HTTP "+h.getResponseCode());
            try(InputStream in=new BufferedInputStream(h.getInputStream())){
                if(!topic.equals(new JSONObject(line(in)).optString("topic")))throw new IOException();
            }
        }finally{active.remove(h);h.disconnect();}
    }
    void listen(String topic,boolean query,Sink sink){
        int delay=5;
        while(!closed){
            HttpsURLConnection h=null;
            try{
                h=connect(topic+(query?"/json":"/json?since=latest"));
                if(h.getResponseCode()!=200)throw new IOException();
                try(InputStream in=new BufferedInputStream(h.getInputStream())){
                    boolean ready=false;
                    while(!closed){
                        String raw=line(in);if(raw.isEmpty())continue;
                        JSONObject event=new JSONObject(raw);
                        if(!topic.equals(event.optString("topic")))continue;
                        switch(event.optString("event")){
                            case "open": ready=true;sink.state(true,0);break;
                            case "keepalive": delay=5;break;
                            case "message": if(ready)sink.message(event.optString("message"),event.optString("title")); break;
                        }
                    }
                }
            }catch(Exception e){
                if(!closed)sink.state(false,delay);
            }finally{if(h!=null){active.remove(h);h.disconnect();}}
            if(closed)return;
            try{Thread.sleep(delay*1000L);}catch(InterruptedException stop){return;}
            delay=Math.min(delay*2,120);
        }
    }
}
