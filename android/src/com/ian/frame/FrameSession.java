package com.ian.frame;

/** Transient navigation and monotonic deadlines survive Activity recreation, never device credentials. */
final class FrameSession {
    String tab = "Photos", photo = "", week = "dinner-week", category = "All", query = "", recipe = "";
    int page, previewIndex, recipePage;
    final java.util.Map<String,String> weeklyPages = new java.util.LinkedHashMap<>();
    boolean previews, controls;
    long recipeLastInput = -1;
    long hideAt = Long.MAX_VALUE, lastTouch, wakeUntil;
    String[] encode() {
        String[] base = new String[]{tab, photo, week, category, query, recipe, ""+page, ""+previewIndex,
            ""+recipePage, ""+previews, ""+controls, ""+hideAt, ""+lastTouch, ""+wakeUntil};
        String[] result=java.util.Arrays.copyOf(base,16+weeklyPages.size()*2);result[14]="session.v2";result[15]=""+recipeLastInput;int i=16;
        for(java.util.Map.Entry<String,String> entry:weeklyPages.entrySet()){result[i++]=entry.getKey();result[i++]=entry.getValue();}
        return result;
    }
    static FrameSession decode(String[] values) {
        if (values == null) return null;
        boolean legacy = values.length == 14;
        boolean weekly = values.length >= 15 && values.length <= 143 && values.length % 2 == 1 && "weekly.v1".equals(values[14]);
        boolean current = values.length >= 16 && values.length <= 144 && values.length % 2 == 0 && "session.v2".equals(values[14]);
        if (!legacy && !weekly && !current) return null;
        try {
            FrameSession s = new FrameSession();
            s.tab=values[0]; s.photo=values[1]; s.week=values[2]; s.category=values[3]; s.query=values[4]; s.recipe=values[5];
            s.page=Integer.parseInt(values[6]); s.previewIndex=Integer.parseInt(values[7]); s.recipePage=Integer.parseInt(values[8]);
            s.previews=Boolean.parseBoolean(values[9]); s.controls=Boolean.parseBoolean(values[10]);
            s.hideAt=Long.parseLong(values[11]); s.lastTouch=Long.parseLong(values[12]); s.wakeUntil=Long.parseLong(values[13]);
            if (current) s.recipeLastInput=Long.parseLong(values[15]);
            for(int i=current?16:15;i+1<values.length;i+=2)if(values[i]!=null&&values[i+1]!=null)s.weeklyPages.put(values[i],values[i+1]);
            return s;
        } catch (RuntimeException e) { return null; }
    }
}
