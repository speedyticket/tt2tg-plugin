package com.ss.android.ugc.aweme.ttp.plugin;
public abstract class Plugin {
    public final PluginContext host(){ throw new UnsupportedOperationException(); }
    public void onStart(android.content.Context c){}
    public void onStop(){}
    public void onActivityPaused(android.app.Activity a){}
}
