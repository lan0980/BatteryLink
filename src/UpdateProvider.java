package io.lan.batterylink;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.ArrayList;

/** Only a temporary read grant for the verified APK is handed to the system installer. */
public final class UpdateProvider extends ContentProvider {
    static final String TYPE="application/vnd.android.package-archive";
    static Uri uri(Context c){
        return Uri.parse("content://io.lan.batterylink.updates/"+Updates.prefs(c).getString("hash","")+"/BatteryLink.apk");
    }
    public boolean onCreate(){return true;}
    public String getType(Uri u){return uri(getContext()).equals(u)?TYPE:null;}
    public ParcelFileDescriptor openFile(Uri u,String mode) throws FileNotFoundException {
        Context c=getContext();
        if(!"r".equals(mode)||!Updates.ready(c)||!uri(c).equals(u))throw new FileNotFoundException();
        return ParcelFileDescriptor.open(Updates.file(c),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    public Cursor query(Uri u,String[] columns,String where,String[] args,String sort){
        if(!uri(getContext()).equals(u))return null;
        if(columns==null)columns=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        ArrayList<String> names=new ArrayList<>();
        ArrayList<Object> values=new ArrayList<>();
        for(String col:columns){
            if(OpenableColumns.DISPLAY_NAME.equals(col)){names.add(col);values.add("BatteryLink.apk");}
            if(OpenableColumns.SIZE.equals(col)){names.add(col);values.add(Updates.file(getContext()).length());}
        }
        MatrixCursor result=new MatrixCursor(names.toArray(new String[0]));
        result.addRow(values);
        return result;
    }
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String w,String[] a){throw new UnsupportedOperationException();}
    public int delete(Uri u,String w,String[] a){throw new UnsupportedOperationException();}
}
