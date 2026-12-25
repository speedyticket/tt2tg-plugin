package com.ss.android.ugc.aweme.ttp.plugin;
public abstract class Plugin {
    public static final int API=3;
    private PluginContext context;
    public final void attach(PluginContext context){this.context=context;}
    public final PluginContext host(){return context;}
    public void onStart(android.content.Context c){}
    public void onStop(){}
    public void onActivityPaused(android.app.Activity a){}
}
