package io.lan.batterylink;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.*;
import android.os.Build;
import java.io.*;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

final class Updates {
    static final String OPEN="io.lan.batterylink.UPDATE";
    static final int ID=2301, DAILY=1440;
    static final AtomicBoolean busy=new AtomicBoolean();
    static volatile String progress="";
    private static volatile String version;
    static SharedPreferences prefs(Context c){
        return c.getSharedPreferences("updates",Context.MODE_PRIVATE);
    }
    static String current(Context c){
        try {
            if(version==null)version=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;
            return version;
        }catch(PackageManager.NameNotFoundException e){throw new IllegalStateException(e);}
    }
    static String pending(Context c){return prefs(c).getString("version","");}
    static File file(Context c){return new File(c.getFilesDir(),"BatteryLink.apk");}
    static boolean ready(Context c){return !pending(c).isEmpty() && file(c).isFile();}
    static int interval(Context c){return prefs(c).getInt("minutes",DAILY);}
    static boolean schedule(Context c,int minutes){
        try{
            JobScheduler scheduler=c.getSystemService(JobScheduler.class);
            JobInfo old=scheduler.getPendingJob(ID);
            if(minutes==0)scheduler.cancel(ID);
            else if(old==null||old.getIntervalMillis()!=minutes*60000L){
                JobInfo job=new JobInfo.Builder(ID,new ComponentName(c,UpdateJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(minutes*60000L).setPersisted(true).build();
                if(scheduler.schedule(job)!=JobScheduler.RESULT_SUCCESS)return false;
            }
            prefs(c).edit().putInt("minutes",minutes).apply();
            return true;
        }catch(RuntimeException e){return false;}
    }
    static void initialize(Context c,boolean replaced){
        SharedPreferences p=prefs(c);
        String installed=current(c),old=p.getString("installed","");
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("updates","版本更新",NotificationManager.IMPORTANCE_DEFAULT));
        if(!installed.equals(old)){
            p.edit().putString("installed",installed).apply();
            clear(c);
            if(replaced || !old.isEmpty()){
                p.edit().putString("message","已成功更新至 "+installed).apply();
                notifyUser(c,"已更新至 "+installed,"电量信使已完成安装，点此查看版本信息。");
            }
        }
        if(!schedule(c,interval(c)))p.edit().putString("message","系统未能安排自动检查，请重新设置频率").apply();
    }
    static void notifyUser(Context c,String title,String message){
        Intent i=new Intent(c,Main.class).setAction(OPEN).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi=PendingIntent.getActivity(c,ID,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(c,"updates").setSmallIcon(R.drawable.status)
            .setContentTitle(title).setContentText(message).setContentIntent(pi)
            .setAutoCancel(true).setColor(0xff006559).build();
        try{c.getSystemService(NotificationManager.class).notify(ID,n);}catch(SecurityException ignored){}
    }
    static void clear(Context c){
        prefs(c).edit().remove("version").remove("size").remove("hash").apply();
        file(c).delete();
        c.getSystemService(NotificationManager.class).cancel(ID);
    }
    static Signature[] signers(PackageInfo info){
        return Build.VERSION.SDK_INT>=28 ? info.signingInfo.getApkContentsSigners() : info.signatures;
    }
    static void verify(Context c,Release release,File apk) throws Exception {
        release.verify(apk);
        PackageManager pm=c.getPackageManager();
        int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
        PackageInfo found=pm.getPackageArchiveInfo(apk.getPath(),flags);
        PackageInfo own=pm.getPackageInfo(c.getPackageName(),flags);
        if(found==null || !own.packageName.equals(found.packageName) ||
           !release.version.equals(found.versionName)||!Release.newer(found.versionName,own.versionName)||
           (Build.VERSION.SDK_INT>=28 ? found.getLongVersionCode()<=own.getLongVersionCode() :
             found.versionCode<=own.versionCode))throw new SecurityException();
        if(Build.VERSION.SDK_INT>=28&&found.signingInfo==null)throw new SecurityException();
        Signature[] actual=signers(found), expected=signers(own);
        if(expected==null||expected.length!=1||!Arrays.equals(actual,expected))throw new SecurityException();
    }
    static void verifyPending(Context c) throws Exception {
        SharedPreferences p=prefs(c);
        verify(c,new Release(pending(c),p.getString("hash",""),p.getInt("size",0)),file(c));
    }
    static void save(Context c,Release r,File tmp)throws IOException{
        if(!tmp.renameTo(file(c)))throw new IOException();
        prefs(c).edit().putString("version",r.version).putInt("size",r.size).putString("hash",r.hash).apply();
        notifyUser(c,"电量信使 "+r.version+" 已就绪","签名和文件校验通过，点此确认安装。");
    }
    static final class UpdateFailure extends IOException{
        UpdateFailure(String message){super(message);}
    }
    static String check(Context c,boolean automatic) throws Exception {
        progress="正在连接 GitHub…";
        Release r;
        try{r=Release.latest(current(c));}
        catch(IOException|org.json.JSONException e){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            throw new UpdateFailure("无法从 GitHub 获取版本。请稍后重试，或从另一部手机接收安装包。");
        }
        if(Thread.currentThread().isInterrupted() || (automatic && interval(c)==0))throw new InterruptedIOException();
        SharedPreferences p=prefs(c);
        if(ready(c)&&(r==null||!Release.newer(r.version,pending(c)))){
            try{verifyPending(c);return "新版已就绪，等待你确认安装";}
            catch(Exception invalid){clear(c);}
        }
        if(r==null)return "已是最新正式版";
        if(c.getFilesDir().getUsableSpace()<r.size+1024L*1024)throw new UpdateFailure("存储空间不足，请清理空间后重试");
        progress="正在下载 "+r.version+" · "+((r.size+1023)/1024)+" KB";
        File tmp=new File(c.getFilesDir(),"download.tmp.apk");
        try {
            try{r.download(tmp,()->progress="正在改用 GitHub 备用下载地址…");}
            catch(IOException e){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                throw new UpdateFailure("发现 "+r.version+"，下载未完成。可切换网络重试，或从另一部手机接收安装包。");
            }
            progress="正在核对文件和签名…";
            verify(c,r,tmp);
            if(Thread.currentThread().isInterrupted() || (automatic && interval(c)==0))throw new InterruptedIOException();
            save(c,r,tmp);
            return "新版已下载，等待你确认安装";
        } finally {tmp.delete();}
    }
    static Thread start(Context context,boolean automatic,Runnable done){
        Context c=context.getApplicationContext();
        if(!busy.compareAndSet(false,true))return null;
        progress="正在检查版本…";
        Thread task=new Thread(()->{
            try{
                String message=check(c,automatic);
                prefs(c).edit().putString("message",message).putLong("checked",System.currentTimeMillis()).apply();
            }catch(Exception e){
                String reason=e instanceof UpdateFailure?e.getMessage():
                    e instanceof SecurityException?"版本或签名校验失败，已阻止安装":
                    "检查或下载未完成，请检查网络和可用空间后重试";
                prefs(c).edit().putString("message",reason).apply();
            }finally{progress="";busy.set(false);done.run();}
        },"BatteryLink update");
        task.start();
        return task;
    }
}
