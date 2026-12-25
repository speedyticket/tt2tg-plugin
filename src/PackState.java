package dev.tt2tg;

import android.content.SharedPreferences;
import org.json.*;

// The storage namespace belongs to the Telegram bot and owner, never the TikTok build.
final class PackState {
    final long owner;
    final String scope,active,serialized;
    final JSONObject packs;

    PackState(SharedPreferences prefs){
        owner=prefs.getLong("owner",0);
        scope="sets."+prefs.getLong("bot",0)+"."+owner;
        String raw=prefs.getString(scope,"{}");
        JSONObject parsed;
        try{parsed=new JSONObject(raw);}
        catch(JSONException invalid){
            // Preserve an unreadable journal. Never overwrite it with an empty set list.
            parsed=new JSONObject();raw=null;
        }
        serialized=raw;packs=parsed;
        String last=prefs.getString(scope+".last","");
        active=packs.optJSONObject(last)==null?"":last;
    }
}
