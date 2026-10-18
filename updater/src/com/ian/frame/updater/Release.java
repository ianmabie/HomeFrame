package com.ian.frame.updater;

import org.json.*;
import java.util.*;

public final class Release {
    public static final String PACKAGE="com.ian.frame";
    public static final String CERT="6de5177b13e1778b915c3a43860f86b643165b7f50ca453761d6d2af91e70f9e";
    public static final int MAX_BYTES=32*1024*1024;
    public final int version, size;
    public final String hash;
    public Release(int version, int size, String hash) {
        if(version<5 || size<=0 || size>MAX_BYTES || hash==null || !hash.matches("[0-9a-f]{64}")) throw new IllegalArgumentException("Release rejected");
        this.version=version; this.size=size; this.hash=hash;
    }
    public static Release parse(String text) throws Exception {
        if(text.length()>2048) throw new IllegalArgumentException("Manifest limit");
        JSONTokener input=new JSONTokener(text);
        JSONObject o=new JSONObject(input);
        // Android's JSONObject constructor does not consume/check trailing input.
        // more(), unlike nextClean()==0, also rejects an embedded NUL suffix.
        while(input.more()) {
            char c=input.next();
            if(c!=' ' && c!='\t' && c!='\r' && c!='\n') throw new IllegalArgumentException("Trailing manifest input");
        }
        Set<String> keys=new HashSet<>(); Iterator<String> it=o.keys(); while(it.hasNext()) keys.add(it.next());
        if(!keys.equals(new HashSet<>(Arrays.asList("schema","package","version","size","sha256","certificate")))
            || !Release.PACKAGE.equals(o.get("package")) || !Release.CERT.equals(o.get("certificate"))
            || integer(o.get("schema"))!=1) throw new IllegalArgumentException("Manifest rejected");
        Object h=o.get("sha256"); if(!(h instanceof String)) throw new IllegalArgumentException("Hash rejected");
        return new Release(integer(o.get("version")), integer(o.get("size")), (String)h);
    }
    public boolean sameAs(Release other) {
        return other!=null && version==other.version && size==other.size && hash.equals(other.hash);
    }
    private static int integer(Object n) {
        if(!(n instanceof Integer || n instanceof Long) || ((Number)n).longValue()>Integer.MAX_VALUE || ((Number)n).longValue()<0)
            throw new IllegalArgumentException("Integer required");
        return ((Number)n).intValue();
    }
}
