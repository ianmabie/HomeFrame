package com.ian.frame.updater;
import android.content.Context;
import android.content.pm.*;
import java.security.MessageDigest;

final class Trust {
    static boolean ready(Context context) {
        try {
            for(String name:new String[]{Release.PACKAGE,"com.ian.frame.updater"}) {
                PackageInfo i=context.getPackageManager().getPackageInfo(name,PackageManager.GET_SIGNATURES);
                if(i.signatures==null || i.signatures.length!=1 || !ApkVerifier.hex(MessageDigest.getInstance("SHA-256").digest(i.signatures[0].toByteArray())).equals(Release.CERT)) return false;
            }
            return true;
        } catch(Exception e) { return false; }
    }
}
