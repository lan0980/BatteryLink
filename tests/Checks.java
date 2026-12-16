package io.lan.batterylink;
import io.lan.batterylink.Wire.Report;
import java.util.Locale;
public class Checks {
    static int count;
    static void check(boolean ok) {count++; if(!ok)throw new AssertionError("check "+count);}
    static Report reading(int n,boolean powered){return new Report(20000000L,n,powered,false);}
    static void rejects(Wire w,String x)throws Exception{
        try{w.open(x);throw new AssertionError("message accepted");}catch(java.security.GeneralSecurityException|IllegalArgumentException expected){count++;}
    }
    public static void main(String[] args)throws Exception{
        String code=Wire.generate();Wire out=new Wire(code),in=new Wire(Wire.format(code).toLowerCase(Locale.ROOT));
        check(out.topic.length()<=64 && out.topic.matches("[a-z0-9_]+") && in.topic.equals(out.topic));
        try{Wire.normalize(code.substring(0,21)+(code.endsWith("0")?"1":"0"));throw new AssertionError();}
        catch(IllegalArgumentException expected){count++;}
        for(int n=0;n<=100;n++){
            for(boolean plug:new boolean[]{false,true}){
                Report r=reading(n,plug);
                String msg=out.seal(r);Report got=in.open(msg);
                check(!msg.equals(out.seal(r)) && got.time==r.time&&got.powered==plug&&got.level==n&&!got.test);
                check(got.band()==(plug||n>20?0:n<=10?2:1));
            }
        }
        String msg=out.seal(reading(20,false));
        rejects(new Wire(Wire.generate()),msg);
        rejects(in,(msg.startsWith("A")?"B":"A")+msg.substring(1));rejects(in,"garbage");
        int band=0,total=0;
        for(int n:new int[]{25,21,20,20,19,21,20,11,10,9,11,10,1}){
            int next=reading(n,false).nextAlert(band);
            if(next>band)total++;
            band=next;
        }
        check(total==2);check(reading(7,true).nextAlert(2)==0);
        check(reading(7,false).nextAlert(0)==2);
        check(reading(25,false).nextAlert(2)==0);
        Report low=reading(20,false);
        check("小米 8".equals(Wire.model("Xiaomi","MI 8")));
        String title=out.label("小米 8",msg);
        check(!title.contains("小米")&&"小米 8".equals(in.readLabel(title,msg)));
        check(in.readLabel(title,out.seal(low)).isEmpty());
        check(new Wire(Wire.generate()).readLabel(title,msg).isEmpty());
        check(in.readLabel("unsafe",msg).isEmpty());
        check(!low.fresh(low.time,low.time));check(!low.fresh(0,low.time+4500001));check(low.fresh(0,low.time));
        check(!low.fresh(0,low.time-310000));
        check(in.open(out.seal(new Report(1,98,true,true))).test);
        Wire.Stats stats=new Wire.Stats(3456789L,3234311333L,6434311333L,75000000000L,125000000000L,291,1);
        Wire third=new Wire(code);
        Wire different=new Wire(Wire.generate());
        check(!out.topic.equals(out.requests) && !out.requests.equals(different.requests));
        check(out.requests.length()<=64 && out.requests.matches("[A-Za-z0-9_-]+"));
        long now=System.currentTimeMillis();
        String query=in.query(now);
        check(out.request(query,0,now)==now);
        check(out.request(query,now,now)==0);
        check(out.request(query,0,now+61000)==0);
        check(out.request(query,0,now-31000)==0);
        rejects(out,query);
        try{different.request(query,0,now);throw new AssertionError();}
        catch(java.security.GeneralSecurityException expected){count++;}
        for(int n=0;n<=100;n++){
            Report detail=new Report(now+n,n,n%2==0,n%3==0,stats);
            String payload=out.seal(detail);
            rejects(different,payload);
            for(Wire viewer:new Wire[]{in,third}){
                Report got=viewer.open(payload);
                check(got.time==detail.time && got.level==n && got.powered==detail.powered && got.test==detail.test);
                check(got.stats.uptime==stats.uptime && got.stats.ram==stats.ram && got.stats.totalRam==stats.totalRam);
                check(got.stats.space==stats.space && got.stats.totalSpace==stats.totalSpace);
                check(got.stats.temp==291 && got.stats.thermal==1);
            }
        }
        Wire.Stats missing=new Wire.Stats(0,0,0,0,0,-999,-1);
        Report offline=in.open(out.seal(new Report(now,88,true,false,missing)));
        check(offline.stats.thermal==-1 && offline.stats.temp==-999);
        check(in.open(out.seal(low)).stats==null);
        System.out.println("PASS "+count+" offline checks");
    }
}
