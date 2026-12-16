package io.lan.batterylink;
import android.app.ActivityManager;
import android.content.*;
import android.os.*;
import java.util.*;
import io.lan.batterylink.Wire.Report;
import io.lan.batterylink.Wire.Stats;

final class Devices {
    static SharedPreferences prefs(Context c){
        SharedPreferences p=c.getSharedPreferences("link",Context.MODE_PRIVATE);
        if(!p.contains("schema")){
            SharedPreferences.Editor e=p.edit().putInt("schema",2);
            String code=p.getString("code","");
            if(!code.isEmpty()){
                if(p.getBoolean("sender",true)){
                    e.putString("mine",code).putBoolean("sharing",true);
                }else{
                    String id=new Wire(code).topic;
                    e.putString("peers",code).putString("name"+id,"")
                        .putInt("band"+id,p.getInt("band",0)).putLong("last"+id,p.getLong("time",0));
                    if(p.contains("level") && p.getLong("time",0)>0)try{
                        e.putString("data"+id,new Wire(code).seal(new Report(p.getLong("time",0),
                            p.getInt("level",0),p.getBoolean("power",false),false)));
                    }catch(Exception ignored){}
                }
            }
            e.remove("code").remove("sender").remove("level").remove("band").remove("power").remove("time").apply();
        }
        return p;
    }
    static List<String> peers(SharedPreferences p){
        String codes=p.getString("peers","");
        return codes.isEmpty()?new ArrayList<>():new ArrayList<>(Arrays.asList(codes.split(",")));
    }
    static boolean configured(SharedPreferences p){
        return p.getBoolean("sharing",false) || !peers(p).isEmpty();
    }
    static String custom(SharedPreferences p,String id){
        String name=p.getString("name"+id,"");
        return !p.getBoolean("manual"+id,false)&&name.matches("设备 [0-9]+")?"":name;
    }
    static String alias(SharedPreferences p,String id){
        String name=custom(p,id);
        if(!name.isEmpty())return name;
        return p.getString("model"+id,"等待设备型号");
    }
    static Plan plan(SharedPreferences p){
        return new Plan(p.getInt("dayStart",420),p.getInt("nightStart",1380),
            p.getInt("dayStep",15),p.getInt("nightStep",60));
    }
    static String model(){return Wire.model(Build.BRAND,Build.MODEL);}
    static Report sample(Context c,boolean test,boolean details){
        Intent b=c.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if(b==null)return null;
        int level=b.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),scale=b.getIntExtra(BatteryManager.EXTRA_SCALE,0);
        if(level<0 || level>scale || scale<=0)return null;
        Stats s=null;
        if(details){
            int temp=b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,-999);
            if(temp< -600 || temp>1500)temp=-999;
            int thermal=-1;
            if(Build.VERSION.SDK_INT>=29)try{
                int t=c.getSystemService(PowerManager.class).getCurrentThermalStatus();
                if(t>=0 && t<=6)thermal=t;
            }catch(RuntimeException ignored){}
            long ram=0,total=0,free=0,disk=0;
            try{
                ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();
                c.getSystemService(ActivityManager.class).getMemoryInfo(m);
                total=Math.max(0,m.totalMem);ram=Math.max(0,Math.min(m.availMem,total));
            }catch(RuntimeException ignored){}
            try{
                StatFs d=new StatFs(Environment.getDataDirectory().getAbsolutePath());
                disk=Math.max(0,d.getTotalBytes());free=Math.max(0,Math.min(d.getAvailableBytes(),disk));
            }catch(RuntimeException ignored){}
            s=new Stats(SystemClock.elapsedRealtime(),ram,total,free,disk,temp,thermal);
        }
        return new Report(System.currentTimeMillis(),level*100/scale,
            b.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0,test,s);
    }
}
