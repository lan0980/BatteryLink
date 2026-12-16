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
        LinearLayout panel=new LinearLayout(a);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(a.dp(20),a.dp(4),a.dp(20),a.dp(10));
        ScrollView scroll=new ScrollView(a);scroll.addView(panel);
        TextView info=a.txt(panel,"",16,0xff006559,true,4);
        TextView last=a.txt(panel,"",14,0xff304e62,false,6);
        Button install=a.button(panel,"确认安装",true,()->install(a));
        Button check=a.button(panel,"立即检查",false,()->{
            if(Updates.start(a,false,()->{})==null)a.toast("正在检查，请稍候");
        });
        a.txt(panel,"自动检查与下载",16,0xff123349,true,20);
        String[] labels={"每天一次","每 30 分钟","关闭自动更新"};
        int[] minutes={Updates.DAILY,30,0};
        RadioGroup options=new RadioGroup(a);
        options.setBackground(Frost.panel(a.dp(16),a.dp(1),0xffeffaf6,0xffe5f2fa));
        options.setPadding(a.dp(8),a.dp(4),a.dp(8),a.dp(4));
        for(int i=0;i<labels.length;i++){
            RadioButton b=new RadioButton(a);
            b.setId(View.generateViewId());b.setText(labels[i]);b.setTextSize(16);b.setTextColor(0xff123349);
            b.setButtonTintList(android.content.res.ColorStateList.valueOf(0xff006559));
            b.setMinHeight(a.dp(48));options.addView(b);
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
        a.txt(panel,"通过 Wi-Fi 或移动数据从 GitHub 下载。校验通过后，由你确认安装。休眠或离线时检查可能延后。",14,0xff304e62,false,10);
        Button notifications=a.button(panel,"开启更新通知",false,()->{
            try{a.startActivity(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE,a.getPackageName()).putExtra(Settings.EXTRA_CHANNEL_ID,"updates"));}
            catch(RuntimeException e){a.settings();}
        });
        a.button(panel,"查看 GitHub 版本说明",false,()->{
            try{a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/"+Release.REPO+"/releases/latest")));}
            catch(RuntimeException e){a.toast("请先安装浏览器");}
        });
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle("版本更新  ·  "+Updates.current(a))
            .setView(scroll).setNegativeButton("关闭",null).create();
        Handler h=new Handler(Looper.getMainLooper());
        Runnable refresh=new Runnable(){
            public void run(){
                boolean working=Updates.busy.get();
                info.setText(working?Updates.progress:p.getString("message","将在联网时自动检查"));
                long when=p.getLong("checked",0);
                last.setText(when==0?"尚未完成检查":"上次成功检查  "+android.text.format.DateFormat.format("MM-dd HH:mm",when));
                install.setVisibility(Updates.ready(a)?View.VISIBLE:View.GONE);
                install.setText("安装 "+Updates.pending(a));install.setEnabled(!working);
                check.setEnabled(!working);
                check.setText(working?"请稍候…":"立即检查");
                NotificationManager nm=a.getSystemService(NotificationManager.class);
                notifications.setVisibility(nm.areNotificationsEnabled() &&
                    nm.getNotificationChannel("updates").getImportance()!=0?View.GONE:View.VISIBLE);
                h.postDelayed(this,500);
            }
        };
        dialog.setOnDismissListener(d->h.removeCallbacks(refresh));
        dialog.show();refresh.run();
    }
    static void install(Main a){
        if(!a.getPackageManager().canRequestPackageInstalls()){
            a.confirm("允许安装应用更新","请在系统设置中允许「电量信使」安装应用，然后返回这里再次点安装。","去设置",()->{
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
                        a.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,UpdateProvider.TYPE)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                    }catch(RuntimeException e){a.toast("无法打开系统安装器，请从 GitHub 下载");}
                });
            }catch(Exception e){
                Updates.clear(a);
                Updates.prefs(a).edit().putString("message","本地安装包校验失败，请重新检查").apply();
            }finally{Updates.progress="";Updates.busy.set(false);}
        },"BatteryLink verify").start();
    }
}
