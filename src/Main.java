package dev.tt2tg;
import android.content.Context;
import com.ss.android.ugc.aweme.ttp.plugin.Plugin;

public final class Main extends Plugin {
    volatile boolean active;
    volatile Bot bot;
    private Panel panel;
    @Override public void onStart(Context context) {
        active = true;
        host().addSettingsRow("TT2TG", "Избранные стикеры · 0.2.1", () -> {
            android.app.Activity a = host().screen();
            if (active && a != null) a.runOnUiThread(() -> {
                if (!active || a.isFinishing()) return;
                try {
                    if(panel!=null) panel.close();
                    panel=new Panel(this,a,host().prefs());
                    panel.show();
                } catch(Exception ignored){
                    android.widget.Toast.makeText(a,"Не удалось открыть TT2TG",0).show();
                }
            });
        });
    }
    @Override public void onStop(){
        active=false;bot=null;
        if(panel!=null) panel.a.runOnUiThread(() -> {if(panel!=null) panel.close();});
    }
    void release(Panel p){if(panel==p)panel=null;}
}
