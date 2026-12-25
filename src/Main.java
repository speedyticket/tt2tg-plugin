package dev.tt2tg;
import android.content.Context;
import com.ss.android.ugc.aweme.ttp.plugin.Plugin;

public final class Main extends Plugin {
    volatile boolean active;
    volatile Bot bot;
    private Panel panel;
    volatile String lastExport="";
    final Bot.Log telegram=new Bot.Log();
    Library library;
    @Override public void onStart(Context context) {
        active = true;
        host().addSettingsRow("TT2TG", "Избранные стикеры · "+Release.VERSION, this::open);
    }
    private void open(){
        if(!active)return;
        try{
            android.app.Activity a = host().screen();
            if (active && a != null) a.runOnUiThread(() -> {
                if (!active || a.isFinishing() || a.isDestroyed()) return;
                try {
                    if(panel!=null) panel.close();
                    if(library==null)library=new Library(a);
                    panel=new Panel(this,a,host().prefs());
                    panel.show();
                } catch(Exception|LinkageError ignored){
                    if(panel!=null)panel.close();
                    android.widget.Toast.makeText(a,"Не удалось открыть TT2TG",0).show();
                }
            });
        }catch(Exception|LinkageError ignored){/* Host screen is no longer available. */}
    }
    @Override public void onStop(){
        active=false;bot=null;telegram.clear();
        if(library!=null){library.release();library=null;}
        if(panel!=null) panel.a.runOnUiThread(() -> {if(panel!=null) panel.close();});
    }
    void release(Panel p){if(panel==p)panel=null;}
}
