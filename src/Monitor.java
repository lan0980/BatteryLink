package io.lan.batterylink;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;
import io.lan.batterylink.Wire.Report;

public final class Monitor extends Service {
    static final String WATCH="watch", ALERT="alerts", TEST="test", REFRESH="refresh";
    static volatile boolean running;
    static SharedPreferences prefs(Context c){return Devices.prefs(c);}
    static void channels(Context c) {
        NotificationManager m=c.getSystemService(NotificationManager.class);
        m.createNotificationChannel(new NotificationChannel(WATCH,"后台监测",NotificationManager.IMPORTANCE_LOW));
        m.createNotificationChannel(new NotificationChannel(ALERT,"低电量与测试提醒",NotificationManager.IMPORTANCE_HIGH));
    }
    static Notification note(Context c,boolean alert,String title,String detail) {
        PendingIntent open=PendingIntent.getActivity(c,0,new Intent(c,Main.class)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(c,alert?ALERT:WATCH).setSmallIcon(R.drawable.status)
            .setContentTitle(title).setContentText(detail).setContentIntent(open)
            .setStyle(new Notification.BigTextStyle().bigText(detail))
            .setColor(0xff087369).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setOnlyAlertOnce(!alert).setShowWhen(alert).setAutoCancel(alert).setOngoing(!alert).build();
    }
    static void show(Context c,Report r,String tag,String name,boolean local) {
        String label=local?"本机自检":r.test?"配对测试成功":name+" 电量仅剩 "+r.level+"%";
        String body=local?"加密与解密正常 · 模拟电量 10%，未联网":
            r.test?name+" · 测试成功 · 电量 "+r.level+"%":
            android.text.format.DateFormat.format("HH:mm",r.time)+" 上报 · 请尽快充电";
        int id=local?4:r.test?3:2;
        Context app=c.getApplicationContext();
        NotificationManager manager=app.getSystemService(NotificationManager.class);
        manager.notify(tag,id,note(c,true,label,body));
        new Handler(Looper.getMainLooper()).postDelayed(()->{
            boolean posted=false;
            for(android.service.notification.StatusBarNotification item:manager.getActiveNotifications()){
                if(item.getId()==id && tag.equals(item.getTag())) posted=true;
            }
            String result=posted?"通知已进入通知栏，请确认声音或悬浮提醒":
                "未检测到通知。若未手动清除，请检查系统通知过滤、通知折叠和悬浮通知设置。";
            if(!posted || local)prefs(app).edit().putString("check",result).putBoolean("visible",posted).apply();
            if(local) android.widget.Toast.makeText(app,result,android.widget.Toast.LENGTH_LONG).show();
        },1300);
    }


    private SharedPreferences p;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService streams=Executors.newCachedThreadPool(),
        upload=Executors.newSingleThreadExecutor(),queries=Executors.newFixedThreadPool(3);
    private final Relay relay=new Relay();
    private Wire mine;
    private boolean detailed,registered;
    private Report sent;
    private final List<Peer> peers=new ArrayList<>();
    private long lastReply;
    private long retryAt;
    private int retrySeconds=60;
    private Plan schedule;
    private final BroadcastReceiver changes=new BroadcastReceiver(){
        public void onReceive(Context c,Intent i){
            if(Intent.ACTION_TIMEZONE_CHANGED.equals(i.getAction()) || Intent.ACTION_TIME_CHANGED.equals(i.getAction()))
                p.edit().remove("nextSlot").apply();
            queue(false,false);
        }
    };
    private final Runnable tick=new Runnable(){
        public void run(){scheduledAt=0;queue(false,false);}
    };
    private long scheduledAt;
    private final AlarmManager.OnAlarmListener clockTick=()->tick.run();
    private void scheduleAt(long when){
        main(()->{
            if(when==scheduledAt)return;
            scheduledAt=when;
            ui.removeCallbacks(tick);
            ui.postDelayed(tick,Math.max(1000,when-System.currentTimeMillis()));
            // Handler uses uptime. A non-wakeup wall-clock alarm also handles time spent asleep.
            try{getSystemService(AlarmManager.class).set(AlarmManager.RTC,when,"BatteryLink",clockTick,ui);}
            catch(RuntimeException ignored){}
        });
    }
    private void main(Runnable r){
        ui.post(()->{if(!relay.closed && p.getBoolean("on",false))r.run();});
    }
    private void put(String key,String s){main(()->p.edit().putString(key,s).apply());}
    public IBinder onBind(Intent i){return null;}
    public int onStartCommand(Intent i,int flags,int startId){
        if(p==null){
            p=prefs(this);
            if(!p.getBoolean("on",false) || !Devices.configured(p)){stopSelf();return START_NOT_STICKY;}
            channels(this);
            Notification first=note(this,false,"电量信使","正在连接设备…");
            if(Build.VERSION.SDK_INT>=34)startForeground(1,first,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(1,first);
            running=true;
            if(p.getBoolean("sharing",false)){
                mine=new Wire(p.getString("mine",""));detailed=p.getBoolean("extra",false);
                schedule=Devices.plan(p);
                boolean instant=detailed && p.getBoolean("instant",true);
                try{sent=mine.open(p.getString("lastSent",""));}catch(Exception ignored){}
                p.edit().putString("inbox",instant?"连接中":"定时省电").apply();
                if(instant)streams.execute(()->relay.listen(mine.requests,true,new Relay.Sink(){
                    long last;
                    public void state(boolean up,int delay){put("inbox",up?"可响应刷新":"刷新通道重连中");}
                    public void message(String msg){
                        try{
                            long t=mine.request(msg,last,System.currentTimeMillis());
                            if(t>0){last=t;queue(false,true);}
                        }catch(Exception invalid){}
                    }
                }));
                IntentFilter filter=new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
                filter.addAction(Intent.ACTION_TIME_CHANGED);filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
                registerReceiver(changes,filter);
                registered=true;queue(false,false);
            }
            for(String code:Devices.peers(p)){
                Peer peer=new Peer(code);peers.add(peer);
                p.edit().putString("net"+peer.w.topic,"连接中").remove("ask"+peer.w.topic).apply();
                streams.execute(()->relay.listen(peer.w.topic,false,peer));
            }
            updateNote();
        }
        if(i!=null && TEST.equals(i.getAction()))queue(true,false);
        if(i!=null && REFRESH.equals(i.getAction())){
            String target=i.getStringExtra("target");
            for(Peer peer:peers)if(target==null || target.equals(peer.w.topic))peer.ask();
        }
        return START_STICKY;
    }
    public void onDestroy(){
        running=false;relay.close();
        try{getSystemService(AlarmManager.class).cancel(clockTick);}catch(RuntimeException ignored){}
        if(registered)unregisterReceiver(changes);
        ui.removeCallbacksAndMessages(null);streams.shutdownNow();queries.shutdownNow();upload.shutdownNow();
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
    private void updateNote(){
        String title="电量信使 · "+peers.size()+" 台接收中";
        String line=mine==null?"正在监听低电量提醒":detailed?"本机正在共享详细状态":"本机仅共享电量";
        int low=101;
        for(Peer peer:peers){
            String id=peer.w.topic;
            int n=p.getInt("level"+id,101);
            if(p.getInt("band"+id,0)>0 && n<=20 && n<low){
                low=n;title=Devices.alias(p,id)+" 上报低电量 "+n+"%";
                line=android.text.format.DateFormat.format("MM-dd HH:mm",p.getLong("last"+id,0))+" · "+peers.size()+" 台设备";
            }
        }
        getSystemService(NotificationManager.class).notify(1,note(this,false,title,line));
    }
    // Protect ordinary battery updates from continuous interactive polling.
    private synchronized boolean reserve(){
        return reserve(true,false);
    }
    private synchronized boolean reserve(boolean interactive,boolean urgent){
        long day=System.currentTimeMillis()/86400000;
        boolean today=p.getLong("day",-1)==day;
        int used=today?p.getInt("used",0):0;
        int total=today?p.getInt("totalAttempts",used):0;
        if(interactive && used>=Devices.plan(p).interactive())return false;
        if(total>=(urgent?250:220))return false;
        p.edit().putLong("day",day).putInt("used",used+(interactive?1:0))
            .putInt("totalAttempts",total+1).apply();return true;
    }
    private void queue(boolean test,boolean requested){
        if(mine==null || relay.closed)return;
        try{upload.execute(()->send(test,requested));}catch(RejectedExecutionException stopped){}
    }
    private void send(boolean test,boolean requested){
        if(relay.closed)return;
        long now=System.currentTimeMillis();
        if(requested && lastReply>0 && SystemClock.elapsedRealtime()-lastReply<30000)return;
        Report basic=Devices.sample(this,test,false);
        if(basic==null){put("out","电量暂不可用");scheduleAt(now+60000);return;}
        long next=p.getLong("nextSlot",0);
        boolean due=sent==null || now>=next || next>now+3600000 || (sent.stats!=null)!=detailed;
        boolean low=basic.band()>0 && (sent==null || basic.band()>sent.band());
        boolean event=low || (sent!=null && (sent.powered!=basic.powered || (sent.band()>0 && basic.level>=25)));
        if(!due&&!event&&!requested&&!test){scheduleAt(next);return;}
        if(!test && now<retryAt && retryAt-now<=900000 && !(low && !retryLow)){
            scheduleAt(retryAt);return;
        }
        boolean extra=(test||requested)&&!due&&!event;
        if(!reserve(extra,event)){
            put("out",extra?"互动额度已用完，保留定时上报":"已达本机预算，等待重置");
            scheduleAt(next>now?next:schedule.next(now));return;
        }
        try{
            Report r=detailed?Devices.sample(this,test,true):basic;
            if(r==null)throw new IllegalStateException();
            String msg=mine.seal(r);
            relay.publish(mine.topic,msg,false,mine.label(Devices.model(),msg));
            if(relay.closed)return;
            sent=r;lastReply=SystemClock.elapsedRealtime();retryAt=0;retrySeconds=60;retryLow=false;
            long slot=schedule.next(r.time);
            p.edit().putString("lastSent",msg).putLong("nextSlot",slot).apply();
            scheduleAt(slot);
            put("out",(test?"测试已发出":"已上报")+" · "+android.text.format.DateFormat.format("HH:mm:ss",r.time));
        }catch(Exception e){
            retryAt=System.currentTimeMillis()+retrySeconds*1000L;retrySeconds=Math.min(900,retrySeconds*2);
            retryLow=low;
            put("out",test?"测试失败，请重试":"上报失败，已降低重试频率");
            scheduleAt(retryAt);
        }
    }
    private boolean retryLow;
    private final class Peer implements Relay.Sink {
        final Wire w;
        final String id;
        long lastAsked;
        boolean pending;
        Peer(String code){w=new Wire(code);id=w.topic;}
        public void state(boolean up,int delay){
            put("net"+id,up?"已连接中转":delay+" 秒后重连");
        }
        void ask(){
            long now=SystemClock.elapsedRealtime();
            if(pending || (lastAsked>0 && now-lastAsked<30000))return;
            if(!reserve()){put("ask"+id,"实时预算已用完，等待自动上报");return;}
            lastAsked=now;pending=true;
            p.edit().putString("ask"+id,"正在请求最新状态…").putLong("asked"+id,System.currentTimeMillis()).apply();
            queries.execute(()->{
                if(relay.closed)return;
                try{relay.publish(w.requests,w.query(System.currentTimeMillis()),true);}
                catch(Exception e){put("ask"+id,"刷新失败，请检查网络或额度");}
                finally{main(()->pending=false);}
            });
        }
        public void message(String payload){message(payload,"");}
        public void message(String payload,String title){
            try{
                Report r=w.open(payload);
                String model=w.readLabel(title,payload);
                main(()->receive(r,payload,model));
            }catch(Exception ignored){}
        }
        void receive(Report r,String payload,String model){
            if(!r.fresh(p.getLong("last"+id,0),System.currentTimeMillis()))return;
            if(!model.isEmpty())p.edit().putString("model"+id,model).apply();
            int old=p.getInt("band"+id,0),next=r.nextAlert(old);
            p.edit().putLong("last"+id,r.time).putInt("band"+id,next).putInt("level"+id,r.level)
                .putString("data"+id,payload).remove("ask"+id).apply();
            if(next==0)getSystemService(NotificationManager.class).cancel(id,2);
            String name=Devices.alias(p,id);
            if(next>old)show(Monitor.this,new Report(r.time,r.level,r.powered,false),id,name,false);
            if(r.test)show(Monitor.this,r,id,name,false);
            updateNote();
        }
    }
}
