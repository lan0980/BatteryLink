package io.lan.batterylink;

import java.io.*;
import java.net.URL;
import java.nio.file.Files;

public class ReleaseChecks {
    interface Attempt {void run() throws Exception;}
    static void check(boolean value){if(!value)throw new AssertionError();}
    static void reject(Attempt x) throws Exception {
        try{x.run();throw new AssertionError("Expected rejection");}
        catch(IllegalArgumentException | SecurityException | IOException expected){}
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
        File tmp=File.createTempFile("check-",".apk",new File("out"));
        try{
            Files.write(tmp.toPath(),new byte[]{97,98,99});r.verify(tmp);
            Files.write(tmp.toPath(),new byte[]{97,98,100});reject(()->r.verify(tmp));
            Files.write(tmp.toPath(),new byte[]{97});reject(()->r.verify(tmp));
        }finally{tmp.delete();}
        System.out.println("PASS version, release, redirects, size, corruption and SHA-256 checks");
        if(args.length==1){
            Release live=Release.latest("0.0");
            check(live!=null && live.version.equals(args[0]));
            File target=new File("out/github-v"+live.version+".apk");
            live.download(target);live.verify(target);
            check(Release.latest(live.version)==null);
            System.out.println("PASS GitHub release, download and current version: v"+live.version+" "+live.hash);
        }
    }
}
