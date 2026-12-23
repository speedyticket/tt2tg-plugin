package com.ss.android.ugc.aweme.ttp.plugin;
public abstract class PluginContext {
    public interface Tapped { void tapped(); }
    public abstract void addSettingsRow(String title, String detail, Tapped action);
    public abstract android.app.Activity screen();
    public abstract android.content.SharedPreferences prefs();
}
