package dev.tt2tg;

import android.content.SharedPreferences;

final class ClipPolicy {
    static final String[] OPTIONS={"Пропустить","Обрезать до 3 секунд","Ускорить до 3 секунд"};
    private static final String KEY="longClipMode";
    static int read(SharedPreferences prefs){
        int mode=prefs.getInt(KEY,0);
        return mode>=0&&mode<OPTIONS.length?mode:0;
    }
    static void select(SharedPreferences prefs,int mode){
        if(mode<0||mode>=OPTIONS.length)throw new IllegalArgumentException();
        prefs.edit().putInt(KEY,mode).apply();
    }
}
