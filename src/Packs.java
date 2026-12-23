package dev.tt2tg;

import java.util.*;
import org.json.*;

final class Packs {
    static String address(String input,String bot){
        String key=input.trim().replaceFirst("(?i)^(?:https?://)?t[.]me/addstickers/","");
        String suffix="_by_"+bot;
        return key.toLowerCase(Locale.ROOT).endsWith(suffix.toLowerCase(Locale.ROOT))?key:key+suffix;
    }

    static String alternative(String previous,String bot){
        String suffix="_by_"+bot;
        String base=Bot.validName(previous,bot)?previous.substring(0,previous.length()-suffix.length()):"tt";
        base=base.replaceFirst("_[a-fA-F0-9]{8}$","");
        base=base.substring(0,Math.min(base.length(),64-suffix.length()-9)).replaceFirst("_$","");
        String candidate;
        do{
            candidate=base+"_"+UUID.randomUUID().toString().substring(0,8)+suffix;
        }while(previous.equalsIgnoreCase(candidate));
        return candidate;
    }

    // Absence from getStickerSet is not a reservation. Only creation settles availability.
    static JSONObject lookup(Bot client,String name)throws Exception{
        try{
            JSONObject pack=client.get(name);
            if(!name.equalsIgnoreCase(pack.getString("name")))
                throw new Bot.Problem(0,"Telegram вернул другой набор");
            return pack;
        }catch(Bot.Problem e){
            if(e.issue==Bot.Issue.MISSING)return null;
            throw e;
        }
    }

    static JSONObject without(JSONObject sets,String key)throws Exception{
        if(!sets.has(key)||key.isEmpty())throw new Bot.Problem(0,"Сначала выберите набор");
        JSONObject remaining=new JSONObject(sets.toString());
        remaining.remove(key);
        return remaining;
    }

    // Bind the destructive action to the exact pack displayed for confirmation.
    static final class Deletion {
        private final Bot client;
        final String key,title;
        final int count;
        private boolean sent;

        Deletion(Bot client,String key,String username)throws Exception{
            if(!Bot.validName(key,username))throw new Bot.Problem(0,"Проверьте адрес и подключённого бота");
            JSONObject pack=client.get(key);
            History checked=new History(new JSONObject());
            checked.sync(key,pack);
            this.client=client;this.key=key;
            title=pack.getString("title");count=checked.count;
        }
        synchronized void confirm(Bot current,String selected)throws Exception{
            if(sent||client!=current||!key.equals(selected))
                throw new Bot.Problem(0,"Повторно выберите набор и проверьте его адрес");
            sent=true;
            client.deleteSet(key);
        }
    }
}
