package io.lan.batterylink;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.ArrayList;

/** Temporary read grants for the installed base APK or a verified pending update. */
public final class UpdateProvider extends ContentProvider {
    static final String TYPE="application/vnd.android.package-archive";
    static Uri uri(Context c){
        return Uri.parse("content://io.lan.batterylink.updates/"+Updates.prefs(c).getString("hash","")+"/BatteryLink.apk");
    }
    static String name(Context c){return "BatteryLink-"+Updates.current(c)+".apk";}
    static Uri installed(Context c){
        return Uri.parse("content://io.lan.batterylink.updates/installed/"+name(c));
    }
    static File source(Context c,Uri u){
        if(installed(c).equals(u))return new File(c.getApplicationInfo().sourceDir);
        if(Updates.ready(c)&&uri(c).equals(u))return Updates.file(c);
        return null;
    }
    public boolean onCreate(){return true;}
    public String getType(Uri u){return source(getContext(),u)!=null?TYPE:null;}
    public ParcelFileDescriptor openFile(Uri u,String mode) throws FileNotFoundException {
        Context c=getContext();
        File apk=source(c,u);
        if(!"r".equals(mode)||apk==null)throw new FileNotFoundException();
        return ParcelFileDescriptor.open(apk,ParcelFileDescriptor.MODE_READ_ONLY);
    }
    public Cursor query(Uri u,String[] columns,String where,String[] args,String sort){
        File apk=source(getContext(),u);
        if(apk==null)return null;
        if(columns==null)columns=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        ArrayList<String> names=new ArrayList<>();
        ArrayList<Object> values=new ArrayList<>();
        for(String col:columns){
            if(OpenableColumns.DISPLAY_NAME.equals(col)){names.add(col);values.add(u.getLastPathSegment());}
            if(OpenableColumns.SIZE.equals(col)){names.add(col);values.add(apk.length());}
        }
        MatrixCursor result=new MatrixCursor(names.toArray(new String[0]));
        result.addRow(values);
        return result;
    }
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String w,String[] a){throw new UnsupportedOperationException();}
    public int delete(Uri u,String w,String[] a){throw new UnsupportedOperationException();}
}
