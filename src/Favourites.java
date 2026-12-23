package dev.tt2tg;

import java.util.*;
import java.net.URL;

// 47.9.3 only. Read the same snapshot as BasicFavouriteStickerPageCell.U5.
final class Favourites {
    final String id;
    final List<String> urls, previews;

    Favourites(String id, List<String> urls, List<String> previews) {
        this.id=id; this.urls=urls; this.previews=previews;
    }

    static List<Favourites> read(ClassLoader loader,Report report) throws Exception {
        try{report.cache=new StickerCache(loader);report.count("Кэш TikTok доступен");}
        catch(Exception|LinkageError unavailable){report.count("Кэш TikTok недоступен · "+Report.reason(unavailable));}
        Object repo = loader.loadClass("X.085z").getMethod("LLLLZI").invoke(null);
        if (repo == null) throw new Exception();
        Object flow = loader.loadClass("X.0DNN").getMethod("getFavouriteStickersFlow").invoke(repo);
        Object state = loader.loadClass("X.03i7").getMethod("getValue").invoke(flow);
        Object value = loader.loadClass("X.0E3z").getMethod("LIZ").invoke(state);
        return parse((List<?>)value,report);
    }

    static List<Favourites> parse(List<?> items) throws Exception {return parse(items,new Report());}

    static List<Favourites> parse(List<?> items,Report report) throws Exception {
        Map<String,Favourites> index=new LinkedHashMap<>();
        if (items!=null) for (Object item : items.toArray()) {
            report.count("Строк в потоке");
            if (item==null) continue;
            if(item.getClass().getName().equals("com.ss.android.ugc.aweme.im.common.model.StickerItem"))
                report.count("Модель StickerItem");
            else report.count("Другая модель");
            Object base=item.getClass().getField("stickerBase").get(item);
            if (base==null){report.count("Нет stickerBase");continue;}
            Object key=base.getClass().getField("id").get(base);
            Object image=item.getClass().getMethod("currentImage").invoke(item);
            Object thumb=item.getClass().getMethod("currentThumbnail").invoke(item);
            Object primary=base.getClass().getField("image").get(base);
            if (image==null) image=primary;
            String id=key instanceof Long && (Long)key!=0 ? key.toString() : "";
            if (id.isEmpty() && image!=null) {
                Object uri=image.getClass().getField("uri").get(image);
                if (uri instanceof String && !((String)uri).isEmpty() && !uri.toString().contains("?"))
                    id=Media.hash(uri.toString().getBytes("UTF-8"));
            }
            if(id.isEmpty()){report.count("Нет ID");continue;}
            if(index.containsKey(id)){report.count("Повтор ID");continue;}
            List<String> full=links(image,report,"Оригинал");
            if(full.isEmpty() && primary!=image){
                full=links(primary,report,"Базовое изображение");
            }
            List<String> small=links(thumb,report,"Превью");
            if(small.isEmpty()){
                try {
                    Object fallback=base.getClass().getField("thumbnail").get(base);
                    if(fallback!=thumb)small=links(fallback,report,"Базовое превью");
                }catch(NoSuchFieldException ignored){}
            }
            report.count(full.isEmpty()?"Без ссылки на оригинал":"С оригиналом");
            report.count(small.isEmpty()?"Без ссылки на превью":"С превью");
            index.put(id,new Favourites(id,full,small));
        }
        return new ArrayList<>(index.values());
    }

    private static List<String> links(Object image,Report report,String label) throws Exception {
        List<String> result=new ArrayList<>();
        if(image==null){report.count(label+" · нет объекта");return result;}
        try {
            Object width=image.getClass().getField("width").get(image);
            Object height=image.getClass().getField("height").get(image);
            if(width instanceof Integer && height instanceof Integer)
                report.count(label+" · модель "+width+"×"+height);
        }catch(NoSuchFieldException ignored){}
        Object list=image.getClass().getField("urlList").get(image);
        if(list instanceof List)for(Object item:(List<?>)list){
            if(item instanceof CharSequence || item instanceof URL || item instanceof java.net.URI)
                add(result,item.toString(),report,label);
            else report.count(label+" · нестандартный тип URL");
        }
        try {
            Object uri=image.getClass().getField("uri").get(image);
            if(uri instanceof String){
                if(((String)uri).startsWith("http") || ((String)uri).startsWith("//"))
                    add(result,(String)uri,report,label);
                else report.count(label+" · URI-ключ");
            }
        }catch(NoSuchFieldException ignored){}
        return result;
    }

    private static void add(List<String> result,String raw,Report report,String label){
        String url=normalize(raw);
        if(!safe(url)){report.count(label+" · "+rejection(url));if(!cacheOnly(url))return;}
        if(!raw.equals(url))report.count("Нормализация адреса");
        if(!result.contains(url))result.add(url);
    }

    static String normalize(String value){
        String url=value.trim().replace("\\/","/");
        if(url.startsWith("//"))return "https:"+url;
        if(url.startsWith("http://"))return "https:"+url.substring(5);
        return url;
    }

    static String rejection(String url){
        try {
            URL u=new URL(url);
            if(!u.getProtocol().equals("https"))return "не HTTPS";
            if(u.getPort()!=-1 && u.getPort()!=443)return "порт";
            return "домен вне списка или неверный адрес";
        }catch(Exception e){return "неполный адрес";}
    }

    static boolean cacheOnly(String url){
        try{
            URL u=new URL(url);
            return "https".equals(u.getProtocol()) && u.getUserInfo()==null &&
                !url.contains("\\\\") && !u.getHost().isEmpty();
        }catch(Exception e){return false;}
    }
    static boolean safe(String url) {
        try {
            URL u=new URL(url);
            if (!u.getProtocol().equals("https") || u.getUserInfo()!=null || (u.getPort()!=-1 && u.getPort()!=443) || url.contains("\\")) return false;
            String h=u.getHost().toLowerCase(Locale.ROOT);
            if (!h.matches("[a-z0-9.-]+")) return false;
            for(String suffix:new String[]{".tiktokcdn.com",".tiktokcdn-us.com",".tiktokcdn-eu.com",
                ".tiktokv.com",".tiktokv.eu",".tiktokv.us",".byteintl.com",".tiktok.com",".byteoversea.com",".ibytedtos.com",".muscdn.com",
                ".giphy.com",".tenor.com",".byteimg.com",".tiktokcdn-in.com"})
                if(h.endsWith(suffix)) return true;
        } catch(Exception ignored) {}
        return false;
    }
}
