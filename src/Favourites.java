package dev.tt2tg;

import java.util.*;

final class Favourites {
    final String id;
    String key;
    String revision="";
    final List<String> urls, previews;

    Favourites(String id, List<String> urls, List<String> previews) {
        this.id=id;this.key=id; this.urls=urls; this.previews=previews;
    }

    static String normalize(String value){
        String url=value.trim().replace("\\/","/");
        if(url.startsWith("//"))return "https:"+url;
        if(url.startsWith("http://"))return "https:"+url.substring(5);
        return url;
    }

    static boolean safe(String url){
        try{StickerEndpoint.parse(url);return true;}
        catch(Report.Failure e){return false;}
    }
}
