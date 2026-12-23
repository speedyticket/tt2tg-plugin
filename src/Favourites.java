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

    static List<Favourites> read(ClassLoader loader) throws Exception {
        Object repo = loader.loadClass("X.085z").getMethod("LLLLZI").invoke(null);
        if (repo == null) throw new Exception();
        Object flow = loader.loadClass("X.0DNN").getMethod("getFavouriteStickersFlow").invoke(repo);
        Object state = loader.loadClass("X.03i7").getMethod("getValue").invoke(flow);
        Object value = loader.loadClass("X.0E3z").getMethod("LIZ").invoke(state);
        return parse((List<?>)value);
    }

    static List<Favourites> parse(List<?> items) throws Exception {
        Map<String,Favourites> index=new LinkedHashMap<>();
        if (items!=null) for (Object item : items.toArray()) {
            if (item==null) continue;
            Object base=item.getClass().getField("stickerBase").get(item);
            if (base==null) continue;
            Object key=base.getClass().getField("id").get(base);
            Object image=item.getClass().getMethod("currentImage").invoke(item);
            Object thumb=item.getClass().getMethod("currentThumbnail").invoke(item);
            if (image==null) image=base.getClass().getField("image").get(base);
            String id=key instanceof Long && (Long)key!=0 ? key.toString() : "";
            if (id.isEmpty() && image!=null) {
                Object uri=image.getClass().getField("uri").get(image);
                if (uri instanceof String && !((String)uri).isEmpty() && !uri.toString().contains("?"))
                    id=Media.hash(uri.toString().getBytes("UTF-8"));
            }
            if (!id.isEmpty()) index.putIfAbsent(id,new Favourites(id,links(image),links(thumb)));
        }
        return new ArrayList<>(index.values());
    }

    private static List<String> links(Object image) throws Exception {
        List<String> result=new ArrayList<>();
        if (image==null) return result;
        Object list=image.getClass().getField("urlList").get(image);
        if (list instanceof List) for(Object url:(List<?>)list) {
            if (url instanceof String && safe((String)url)) result.add((String)url);
        }
        return result;
    }

    static boolean safe(String url) {
        try {
            URL u=new URL(url);
            if (!u.getProtocol().equals("https") || u.getUserInfo()!=null || u.getPort()!=-1) return false;
            String h=u.getHost().toLowerCase(Locale.ROOT);
            if (!h.matches("[a-z0-9.-]+")) return false;
            for(String suffix:new String[]{".tiktokcdn.com",".tiktokcdn-us.com",".tiktokcdn-eu.com",
                ".tiktokv.com",".tiktok.com",".byteoversea.com",".ibytedtos.com",".muscdn.com",
                ".giphy.com",".tenor.com",".byteimg.com",".tiktokcdn-in.com"})
                if(h.endsWith(suffix)) return true;
        } catch(Exception ignored) {}
        return false;
    }
}
