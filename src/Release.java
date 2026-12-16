package io.lan.batterylink;

import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.Locale;
import org.json.*;

final class Release {
    static final String REPO="lan0980/BatteryLink";
    static final String API="https://api.github.com/repos/"+REPO+"/releases/latest";
    static final String DOWNLOAD="https://github.com/"+REPO+"/releases/download/";
    static final int LIMIT=32*1024*1024;
    final String version,hash;
    final int size;
    Release(String version,String hash,int size){
        this.version=version; this.hash=hash; this.size=size;
    }
    static boolean newer(String candidate,String installed){
        String pattern="[0-9]{1,8}(\\.[0-9]{1,8}){1,2}";
        if(!candidate.matches(pattern)||!installed.matches(pattern))throw new IllegalArgumentException();
        String[] a=candidate.split("\\."),b=installed.split("\\.");
        for(int i=0;i<3;i++){
            int x=i<a.length?Integer.parseInt(a[i]):0;
            int y=i<b.length?Integer.parseInt(b[i]):0;
            if(x!=y)return x>y;
        }
        return false;
    }
    static Release parse(String json,String installed) throws Exception {
        JSONObject root=new JSONObject(json);
        if(root.getBoolean("draft")||root.getBoolean("prerelease"))throw new IOException();
        String tag=root.getString("tag_name");
        if(!tag.startsWith("v"))throw new IOException();
        if(!newer(tag.substring(1),installed))return null;
        JSONArray assets=root.getJSONArray("assets");
        for(int i=0;i<assets.length();i++){
            JSONObject item=assets.getJSONObject(i);
            if(!"BatteryLink.apk".equals(item.getString("name")))continue;
            String hash=item.getString("digest");
            long size=item.getLong("size");
            if(!"uploaded".equals(item.getString("state"))||size<=0||size>LIMIT||
               !hash.matches("sha256:[a-f0-9]{64}")||
               !(DOWNLOAD+tag+"/BatteryLink.apk").equals(item.getString("browser_download_url")))
                throw new SecurityException();
            return new Release(tag.substring(1),hash.substring(7),(int)size);
        }
        throw new IOException();
    }
    static Release latest(String installed) throws Exception {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        fetch(API,bytes,512*1024);
        return parse(bytes.toString("UTF-8"),installed);
    }
    static boolean trusted(URL url) {
        String host=url.getHost();
        return "https".equals(url.getProtocol()) && url.getUserInfo()==null &&
            (url.getPort()==-1||url.getPort()==443) &&
            ("api.github.com".equals(host)||"github.com".equals(host)||
             "release-assets.githubusercontent.com".equals(host)||"objects.githubusercontent.com".equals(host));
    }
    static void fetch(String address,OutputStream out,int limit) throws IOException {
        URL url=new URL(address);
        for(int hop=0;hop<5;hop++){
            if(!trusted(url))throw new SecurityException();
            HttpURLConnection conn=(HttpURLConnection)url.openConnection();
            try {
                conn.setInstanceFollowRedirects(false);
                conn.setUseCaches(false);
                conn.setConnectTimeout(15000);conn.setReadTimeout(20000);
                conn.setRequestProperty("User-Agent","BatteryLink-Android");
                conn.setRequestProperty("Accept-Encoding","identity");
                int code=conn.getResponseCode();
                if(code==301||code==302||code==303||code==307||code==308){
                    String location=conn.getHeaderField("Location");
                    if(location==null)throw new IOException();
                    url=new URL(url,location);
                    continue;
                }
                if(code!=200||conn.getContentLengthLong()>limit)throw new IOException();
                try(InputStream in=conn.getInputStream()){
                    byte[] buf=new byte[16384];
                    int n;
                    while((n=in.read(buf))!=-1){
                        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                        if((limit-=n)<0)throw new SecurityException();
                        out.write(buf,0,n);
                    }
                }
                return;
            } finally {conn.disconnect();}
        }
        throw new IOException();
    }
    void download(File file) throws IOException {
        try(OutputStream out=new FileOutputStream(file)){
            fetch(DOWNLOAD+"v"+version+"/BatteryLink.apk",out,size);
        }
    }
    static String digest(byte[] data){
        StringBuilder b=new StringBuilder();
        for(byte v:data)b.append(String.format(Locale.ROOT,"%02x",v&255));
        return b.toString();
    }
    void verify(File file) throws Exception {
        if(size<=0||size>LIMIT||file.length()!=size)throw new SecurityException();
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(file)){
            byte[] buf=new byte[16384];
            int n;
            while((n=in.read(buf))!=-1)md.update(buf,0,n);
        }
        if(!hash.equals(digest(md.digest())))throw new SecurityException();
    }
}
