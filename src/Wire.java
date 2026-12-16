package io.lan.batterylink;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

final class Wire {
    private static final String ABC="0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    private static final SecureRandom RNG=new SecureRandom();
    private static final byte[] AAD="BatteryLink/v1".getBytes(StandardCharsets.US_ASCII);
    final String topic,requests;
    private static final byte[] QUERY="BatteryLink/query/v2".getBytes(StandardCharsets.US_ASCII);
    private final SecretKeySpec key;
    private static byte[] hash(String domain, String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(
                ("BatteryLink/v1/"+domain+"/"+text).getBytes(StandardCharsets.US_ASCII));
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
    static String generate() {
        StringBuilder s=new StringBuilder();
        for(int i=0;i<20;i++) s.append(ABC.charAt(RNG.nextInt(32)));
        return checksum(s.toString());
    }
    private static String checksum(String s) {
        byte[] h=hash("check",s);
        return s+ABC.charAt(h[0]&31)+ABC.charAt(h[1]&31);
    }
    static String normalize(String input) {
        String s=input.toUpperCase(Locale.ROOT).replaceAll("[\\s-]","")
            .replace('O','0').replace('I','1').replace('L','1');
        if(s.length()!=22 || !s.matches("["+ABC+"]+") || !checksum(s.substring(0,20)).equals(s))
            throw new IllegalArgumentException("配对码有误，请核对全部 22 位");
        return s;
    }
    static String format(String s) {
        return s.substring(0,4)+"-"+s.substring(4,8)+"-"+s.substring(8,12)+"-"+s.substring(12,16)+"-"+s.substring(16);
    }
    Wire(String input) {
        String s=normalize(input);
        key=new SecretKeySpec(hash("key",s),"AES");
        StringBuilder b=new StringBuilder("bl1_");
        for(byte x:hash("topic",s)) b.append(String.format(Locale.ROOT,"%02x",x&255));
        topic=b.substring(0,52);
        requests="bq2_"+Base64.getUrlEncoder().withoutPadding().encodeToString(hash("requests",s));
    }
    static final class Stats {
        final long uptime,ram,totalRam,space,totalSpace;
        final int temp,thermal;
        Stats(long uptime,long ram,long totalRam,long space,long totalSpace,int temp,int thermal){
            if(uptime<0 || ram<0 || totalRam<ram || space<0 || totalSpace<space ||
                thermal < -1 || thermal>6 || (temp!=-999 && (temp < -600 || temp>1500)))
                throw new IllegalArgumentException();
            this.uptime=uptime; this.ram=ram; this.totalRam=totalRam;
            this.space=space; this.totalSpace=totalSpace; this.temp=temp; this.thermal=thermal;
        }
    }
    static final class Report {
        final long time;
        final int level;
        final boolean powered,test;
        final Stats stats;
        Report(long t,int n,boolean charging,boolean demo) {
            this(t,n,charging,demo,null);
        }
        Report(long t,int n,boolean charging,boolean demo,Stats stats) {
            this.stats=stats;
            if(n<0 || n>100 || t<=0) throw new IllegalArgumentException();
            time=t; level=n; powered=charging; test=demo;
        }
        int band(){return powered || level>20 ? 0 : level<=10 ? 2 : 1;}
        boolean fresh(long last,long now) {
            return time>last && time<=now+300000 && time>=now-4500000;
        }
        int nextAlert(int previous) {
            if(powered || level>=25) return 0;
            return Math.max(previous,band());
        }
    }
    String seal(Report r) throws Exception {
        Stats s=r.stats;
        ByteBuffer b=ByteBuffer.allocate(s==null?10:54).putLong(r.time).put((byte)r.level)
            .put((byte)((r.powered?1:0)|(r.test?2:0)));
        if(s!=null)b.put((byte)2).putLong(s.uptime).putLong(s.ram).putLong(s.totalRam)
            .putLong(s.space).putLong(s.totalSpace).putShort((short)s.temp).put((byte)s.thermal);
        return encrypt(b.array(),AAD);
    }
    String label(String model,String message)throws Exception{
        return encrypt(model.getBytes(StandardCharsets.UTF_8),("BL22/model/"+message).getBytes(StandardCharsets.US_ASCII));
    }
    String readLabel(String title,String message){
        if(title==null||title.length()<39||title.length()>256)return "";
        try{
            return clean(new String(decrypt(title,("BL22/model/"+message).getBytes(StandardCharsets.US_ASCII)),StandardCharsets.UTF_8));
        }catch(Exception invalid){return "";}
    }
    static String clean(String s){
        String name=s.replaceAll("[\\p{C}]"," ").trim().replaceAll("\\s+"," ");
        return name.length()>48?name.substring(0,48):name;
    }
    static String model(String brand,String raw){
        String model=clean(raw);
        if(model.equalsIgnoreCase("MI 8"))return "小米 8";
        if(model.isEmpty()||model.equalsIgnoreCase("unknown"))return "Android 手机";
        if(brand.equalsIgnoreCase("xiaomi") && model.toUpperCase(Locale.ROOT).startsWith("MI "))return "小米 "+model.substring(3);
        if(brand.isEmpty() || model.toLowerCase(Locale.ROOT).startsWith(brand.toLowerCase(Locale.ROOT)))return model;
        return clean((brand.equalsIgnoreCase("xiaomi")?"小米":brand)+" "+model);
    }
    String query(long now) throws Exception {
        return encrypt(ByteBuffer.allocate(8).putLong(now).array(),QUERY);
    }
    long request(String msg,long last,long now) throws Exception {
        if(msg.length()!=48) return 0;
        long t=ByteBuffer.wrap(decrypt(msg,QUERY)).getLong();
        return t>last && t>=now-60000 && t<=now+30000?t:0;
    }
    private String encrypt(byte[] plain,byte[] aad) throws Exception {
        byte[] iv=new byte[12]; RNG.nextBytes(iv);
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE,key,new GCMParameterSpec(128,iv)); c.updateAAD(aad);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(
            ByteBuffer.allocate(28+plain.length).put(iv).put(c.doFinal(plain)).array());
    }
    private byte[] decrypt(String msg,byte[] aad) throws Exception {
        byte[] raw=Base64.getUrlDecoder().decode(msg);
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,Arrays.copyOf(raw,12))); c.updateAAD(aad);
        return c.doFinal(raw,12,raw.length-12);
    }
    Report open(String msg) throws Exception {
        if(msg.length()!=51 && msg.length()!=110) throw new IllegalArgumentException();
        ByteBuffer b=ByteBuffer.wrap(decrypt(msg,AAD));
        long time=b.getLong(); int n=b.get(),flags=b.get();
        if(flags<0 || flags>3) throw new IllegalArgumentException();
        Stats s=null;
        if(b.hasRemaining()){
            if(b.get()!=2) throw new IllegalArgumentException();
            s=new Stats(b.getLong(),b.getLong(),b.getLong(),b.getLong(),b.getLong(),b.getShort(),b.get());
        }
        return new Report(time,n,(flags&1)!=0,(flags&2)!=0,s);
    }
}
