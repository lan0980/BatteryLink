package io.lan.batterylink;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.View;
import android.widget.*;

final class UpdateDialog {
    static void show(Main a){
        SharedPreferences p=Updates.prefs(a);
        LinearLayout panel=Glass.body(a);
        LinearLayout summary=a.box(panel,0,0,14,false);
        summary.setBackground(Glass.tint(a,false));
        a.txt(summary,"当前版本  "+Updates.current(a),14,Glass.MUTED,false,0);
        TextView info=a.txt(summary,"",17,Glass.TEAL,true,5);
        TextView last=a.txt(summary,"",14,Glass.MUTED,false,6);
        Button install=a.button(panel,"确认安装",true,()->install(a));
        Button check=a.button(panel,"立即检查",!Updates.ready(a),()->{
            if(Updates.start(a,false,()->{})==null)a.toast("正在检查，请稍候");
        });
        LinearLayout offline=a.box(panel,0,16,12,false);
        offline.setBackground(Glass.tint(a,true));
        a.txt(offline,"离线更新",17,Glass.INK,true,0);
        a.txt(offline,"连不上 GitHub 时，请用已升级的手机分享 APK。这里只分享应用，不包含配对码和设备数据。",14,Glass.MUTED,false,6);
        Button receive=a.button(offline,"选择收到的安装包",false,()->Offline.choose(a,Offline.IMPORT));
        a.button(offline,"分享本机 "+Updates.current(a)+" 安装包",false,()->Offline.share(a));
        Button export=a.button(offline,"保存本机安装包到文件",false,()->Offline.choose(a,Offline.EXPORT));
        a.txt(panel,"自动检查与下载",16,Glass.INK,true,20);
        String[] labels={"每天一次","每 30 分钟","关闭自动更新"};
        int[] minutes={Updates.DAILY,30,0};
        RadioGroup options=new RadioGroup(a);
        options.setBackground(Glass.surface(a));
        options.setPadding(a.dp(8),a.dp(4),a.dp(8),a.dp(4));
        for(int i=0;i<labels.length;i++){
            RadioButton b=new RadioButton(a);
            b.setId(View.generateViewId());b.setText(labels[i]);Glass.choice(b);options.addView(b,-1,-2);
            if(minutes[i]==Updates.interval(a))options.check(b.getId());
        }
        options.setOnCheckedChangeListener((g,id)->{
            int index=g.indexOfChild(g.findViewById(id));
            if(index<0)return;
            if(Updates.schedule(a,minutes[index]))a.toast("已保存 · "+labels[index]);
            else{
                a.toast("系统未能保存设置，请稍后重试");
                for(int i=0;i<minutes.length;i++)if(minutes[i]==Updates.interval(a))g.check(g.getChildAt(i).getId());
            }
        });
        a.add(panel,options,4);
        a.txt(panel,"通过 Wi-Fi 或移动数据从 GitHub 下载。校验通过后，由你确认安装。休眠或离线时检查可能延后。",14,Glass.MUTED,false,10);
        Button notifications=a.button(panel,"开启更新通知",false,()->{
            try{a.startActivity(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE,a.getPackageName()).putExtra(Settings.EXTRA_CHANNEL_ID,"updates"));}
            catch(RuntimeException e){a.settings();}
        });
        a.button(panel,"查看 GitHub 版本说明",false,()->{
            try{a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/"+Release.REPO+"/releases/latest")));}
            catch(RuntimeException e){a.toast("请先安装浏览器");}
        });
        AlertDialog dialog=Glass.dialog(a,Symbol.DOWNLOAD,"版本更新",panel).setNegativeButton("关闭",null).create();
        Handler h=new Handler(Looper.getMainLooper());
        Runnable refresh=new Runnable(){
            public void run(){
                boolean working=Updates.busy.get();
                info.setText(working?Updates.progress:p.getString("message","将在联网时自动检查"));
                long when=p.getLong("checked",0);
                last.setText(when==0?"尚未完成检查":"上次成功检查  "+android.text.format.DateFormat.format("MM-dd HH:mm",when));
                boolean ready=Updates.ready(a);
                install.setVisibility(ready?View.VISIBLE:View.GONE);
                if(!Boolean.valueOf(ready).equals(check.getTag())){
                    check.setTag(ready);Glass.action(check,!ready,false);
                }
                install.setText("安装 "+Updates.pending(a));install.setEnabled(!working);
                check.setEnabled(!working);receive.setEnabled(!working);export.setEnabled(!working);
                check.setText(working?"请稍候…":"立即检查");
                NotificationManager nm=a.getSystemService(NotificationManager.class);
                notifications.setVisibility(nm.areNotificationsEnabled() &&
                    nm.getNotificationChannel("updates").getImportance()!=0?View.GONE:View.VISIBLE);
                h.postDelayed(this,500);
            }
        };
        dialog.setOnDismissListener(d->h.removeCallbacks(refresh));
        Glass.show(dialog);refresh.run();
    }
    static void install(Main a){
        if(!a.getPackageManager().canRequestPackageInstalls()){
            a.confirm(Symbol.DOWNLOAD,"允许安装应用更新","请在系统设置中允许「电量信使」安装应用，然后返回这里再次点安装。","去设置",()->{
                try{a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:"+a.getPackageName())));}
                catch(RuntimeException e){a.settings();}
            });
            return;
        }
        if(!Updates.busy.compareAndSet(false,true))return;
        Updates.progress="正在复核签名…";
        new Thread(()->{
            try{
                Updates.verifyPending(a);
                Uri uri=UpdateProvider.uri(a);
                a.runOnUiThread(()->{
                    if(a.isFinishing()||a.isDestroyed()||!a.resumed)return;
                    try{
                        Intent install=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,UpdateProvider.TYPE)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        install.setClipData(ClipData.newRawUri("BatteryLink.apk",uri));a.startActivity(install);
                    }catch(RuntimeException e){a.toast("无法打开系统安装器，请用文件管理器打开收到的 APK");}
                });
            }catch(Exception e){
                Updates.clear(a);
                Updates.prefs(a).edit().putString("message","本地安装包校验失败，请重新检查").apply();
            }finally{Updates.progress="";Updates.busy.set(false);}
        },"BatteryLink verify").start();
    }
}
