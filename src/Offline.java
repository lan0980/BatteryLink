package io.lan.batterylink;

import android.app.Activity;
import android.content.*;
import android.content.pm.PackageInfo;
import android.net.Uri;
import java.io.*;

final class Offline {
    static final int IMPORT=41,EXPORT=42;
    static Intent shareIntent(Context c){
        Uri apk=UpdateProvider.installed(c);
        Intent send=new Intent(Intent.ACTION_SEND).setType(UpdateProvider.TYPE)
            .putExtra(Intent.EXTRA_STREAM,apk).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri(UpdateProvider.name(c),apk));
        return send;
    }
    static void share(Main a){
        try{a.startActivity(Intent.createChooser(shareIntent(a),"分享当前版本安装包"));}
        catch(RuntimeException e){a.toast("无法打开分享菜单，请先保存安装包再发送");}
    }
    static void choose(Main a,int request){
        boolean save=request==EXPORT;
        Intent intent=new Intent(save?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType(save?UpdateProvider.TYPE:"*/*");
        if(save)intent.putExtra(Intent.EXTRA_TITLE,UpdateProvider.name(a));
        try{a.startActivityForResult(intent,request);}
        catch(RuntimeException e){a.toast("请使用系统文件管理器打开安装包");}
    }
    static void copy(InputStream in,OutputStream out)throws IOException{
        if(in==null||out==null)throw new IOException();
        int total=0,n;byte[] buf=new byte[16384];
        while((n=in.read(buf))!=-1){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            total+=n;
            if(total>Release.LIMIT)throw new SecurityException();
            out.write(buf,0,n);
        }
        if(total==0)throw new IOException();
    }
    static String receive(Context c,Uri source)throws Exception{
        File tmp=new File(c.getFilesDir(),"import.tmp.apk");
        try{
            try(InputStream in=c.getContentResolver().openInputStream(source);
                OutputStream out=new FileOutputStream(tmp)){copy(in,out);}
            Updates.progress="正在核对应用、版本和签名…";
            PackageInfo info=c.getPackageManager().getPackageArchiveInfo(tmp.getPath(),0);
            if(info==null||!c.getPackageName().equals(info.packageName)||info.versionName==null)
                throw new SecurityException();
            if(!Release.newer(info.versionName,Updates.current(c)))return "请选择比本机版本新的安装包";
            if(Updates.ready(c)&&Release.newer(Updates.pending(c),info.versionName))
                return "本机已有更高版本待安装";
            Release r=new Release(info.versionName,Release.sha256(tmp),(int)tmp.length());
            Updates.verify(c,r,tmp);
            Updates.save(c,r,tmp);
            return "已验证离线安装包 "+r.version+"，请确认安装";
        }finally{tmp.delete();}
    }
    static boolean result(Main a,int request,int result,Intent data){
        if(request!=IMPORT&&request!=EXPORT)return false;
        if(result!=Activity.RESULT_OK||data==null||data.getData()==null)return true;
        Uri uri=data.getData();
        if(!"content".equals(uri.getScheme())||UpdateProvider.installed(a).getAuthority().equals(uri.getAuthority())){
            a.toast("请选择系统文件管理器中的文件");return true;
        }
        if(!Updates.busy.compareAndSet(false,true)){a.toast("请等当前更新任务完成后重试");return true;}
        Context c=a.getApplicationContext();
        boolean save=request==EXPORT;
        Updates.progress=save?"正在保存当前版本…":"正在读取离线安装包…";
        new Thread(()->{
            String message;
            try{
                if(save){
                    try(InputStream in=new FileInputStream(c.getApplicationInfo().sourceDir);
                        OutputStream out=c.getContentResolver().openOutputStream(uri,"wt")){copy(in,out);}
                    message="已保存 "+UpdateProvider.name(c);
                }else message=receive(c,uri);
            }catch(Exception ex){
                message=save?"保存失败，请检查空间或更换目录":"无法验证安装包，请确认文件完整且来自同一发布者";
            }
            Updates.prefs(c).edit().putString("message",message).apply();
            Updates.progress="";Updates.busy.set(false);
            String text=message;
            a.runOnUiThread(()->{if(!a.isFinishing()&&!a.isDestroyed())a.toast(text);});
        },"BatteryLink offline").start();
        return true;
    }
}
