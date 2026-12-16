package io.lan.batterylink;

import java.io.*;
import java.net.*;
import java.nio.file.Files;

public class ReleaseChecks {
    interface Attempt {void run() throws Exception;}
    static void check(boolean value){if(!value)throw new AssertionError();}
    static void reject(Attempt x) throws Exception {
        try{x.run();throw new AssertionError("Expected rejection");}
        catch(IllegalArgumentException | SecurityException | IOException expected){}
    }
    // Run only in the offline test process. The live check uses the platform HTTPS handler.
    static void outages(String sample,File target) throws Exception {
        String direct=Release.DOWNLOAD+"v2.3/BatteryLink.apk";
        String asset=Release.ASSETS+"3012345678";
        int[] hits=new int[4];
        URL.setURLStreamHandlerFactory(protocol->!"https".equals(protocol)?null:new URLStreamHandler(){
            protected URLConnection openConnection(URL url){
                String address=url.toString();
                return new HttpURLConnection(url){
                    public void connect(){}
                    public void disconnect(){}
                    public boolean usingProxy(){return false;}
                    public int getResponseCode(){
                        if(Release.API.equals(address)){hits[0]++;return 403;}
                        if(Release.FALLBACK.equals(address))hits[1]++;
                        else if(direct.equals(address))hits[2]++;
                        else if(asset.equals(address)){
                            check("application/octet-stream".equals(getRequestProperty("Accept")));
                            hits[3]++;
                        }else throw new AssertionError(address);
                        return 200;
                    }
                    public InputStream getInputStream() throws IOException {
                        String body=Release.FALLBACK.equals(address)?sample:direct.equals(address)?"a":"abc";
                        return new ByteArrayInputStream(body.getBytes("UTF-8"));
                    }
                };
            }
        });
        Release fallback=Release.latest("2.2");
        check(fallback.version.equals("2.3")&&fallback.assetId==0);
        reject(()->fallback.download(target));
        Release api=Release.parse(sample.replace("\"size\":3","\"id\":3012345678,\"size\":3"),"2.2");
        int[] retries={0};
        api.download(target,()->retries[0]++);
        api.verify(target);
        check(hits[0]==1&&hits[1]==1&&hits[2]==2&&hits[3]==1&&retries[0]==1);
        System.out.println("PASS rate limit, fallback manifest, truncated APK and GitHub asset retry");
    }
    public static void main(String[] args) throws Exception {
        check(Release.newer("2.10","2.9"));
        check(Release.newer("2.3.1","2.3"));
        check(!Release.newer("2.3","2.3.0"));
        check(!Release.newer("2.2","2.3"));
        reject(()->Release.newer("2.4-beta","2.3"));
        check(Release.trusted(new URL(Release.API)));
        check(Release.trusted(new URL("https://release-assets.githubusercontent.com/example")));
        check(!Release.trusted(new URL("http://github.com/")));
        check(!Release.trusted(new URL("https://github.com.example.org/")));
        check(!Release.trusted(new URL("https://example.com@github.com/")));
        String sha="ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
        String sample="{\"tag_name\":\"v2.3\",\"draft\":false,\"prerelease\":false,\"assets\":["+
            "{\"name\":\"BatteryLink.apk\",\"state\":\"uploaded\",\"size\":3,\"digest\":\"sha256:"+sha+
            "\",\"browser_download_url\":\""+Release.DOWNLOAD+"v2.3/BatteryLink.apk\"}]}";
        check(Release.parse(sample,"2.3")==null);
        reject(()->Release.parse(sample.replace("false","true"),"2.2"));
        reject(()->Release.parse(sample.replace(sha,"bad"),"2.2"));
        reject(()->Release.parse(sample.replace("lan0980","other"),"2.2"));
        reject(()->Release.parse(sample.replace(":3,",":99999999,"),"2.2"));
        reject(()->Release.parse(sample.replace("BatteryLink.apk","other.apk"),"2.2"));
        Release r=Release.parse(sample,"2.2");
        check(r.assetId==0);
        check(Release.parse(sample.replace("\"size\":3","\"id\":3012345678,\"size\":3"),"2.2").assetId==3012345678L);
        check(Release.trusted(new URL(Release.FALLBACK)));
        check(Release.trusted(new URL(Release.ASSETS+"3012345678")));
        File tmp=File.createTempFile("check-",".apk",new File("out"));
        try{
            Files.write(tmp.toPath(),new byte[]{97,98,99});r.verify(tmp);
            Files.write(tmp.toPath(),new byte[]{97,98,100});reject(()->r.verify(tmp));
            Files.write(tmp.toPath(),new byte[]{97});reject(()->r.verify(tmp));
            if(args.length==0)outages(sample,tmp);
        }finally{tmp.delete();}
        System.out.println("PASS version, release, redirects, size, corruption and SHA-256 checks");
        if(args.length==1){
            Release live=Release.latest("0.0");
            check(live!=null && live.version.equals(args[0]));
            File target=new File("out/github-v"+live.version+".apk");
            live.download(target);live.verify(target);
            Release fallback=Release.read(Release.FALLBACK,"0.0");
            check(fallback.version.equals(live.version)&&fallback.hash.equals(live.hash));
            fallback.verify(target);
            check(Release.latest(live.version)==null);
            System.out.println("PASS GitHub release, download and current version: v"+live.version+" "+live.hash);
        }
    }
}
