package com.magazinelibrary.app;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;

/** Test-only control endpoint; the actual DocumentsProvider retains SAF permission checks. */
public final class StorageFixtureControl extends ContentProvider {
    static final Uri URI=Uri.parse("content://com.magazinelibrary.app.test.storage.control");
    public boolean onCreate(){return true;}
    @Override public Bundle call(String method,String arg,Bundle extras){
        int uid=Binder.getCallingUid();try{int main=getContext().getPackageManager().getApplicationInfo("com.magazinelibrary.app",0).uid;if(uid!=main&&uid!=2000&&uid!=0&&uid!=android.os.Process.myUid())throw new SecurityException("Fixture caller required");}catch(android.content.pm.PackageManager.NameNotFoundException e){throw new SecurityException(e);}
        long token=Binder.clearCallingIdentity();try{return getContext().getContentResolver().call(SlowStorageProvider.BASE,method,arg,extras);}finally{Binder.restoreCallingIdentity(token);}
    }
    public Cursor query(Uri u,String[] p,String s,String[] a,String o){throw new UnsupportedOperationException();}
    public String getType(Uri u){throw new UnsupportedOperationException();}
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
