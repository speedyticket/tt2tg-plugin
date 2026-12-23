package dev.tt2tg;

import android.net.Uri;
import java.lang.reflect.*;

// 47.9.3 Fresco encoded disk cache. No directory enumeration or network fetch.
// Use the same encoded key factory as X.05Mv.LJIILLIIL, not the bitmap key.
final class StickerCache {
    private final Object pipeline,factory;
    private final Object[] stores;
    private final Method request,key,contains,read,size,copy,close;

    StickerCache(ClassLoader loader)throws Exception{
        Class<?> pipe=loader.loadClass("X.05Mv");
        Class<?> req=loader.loadClass("com.facebook.imagepipeline.request.ImageRequest");
        Class<?> cache=loader.loadClass("X.05Ui");
        Class<?> id=loader.loadClass("X.07Mm");
        Class<?> bytes=loader.loadClass("X.09na");
        pipeline=loader.loadClass("X.05jG").getMethod("LIZ").invoke(null);
        factory=pipe.getField("LJIIJJI").get(pipeline);
        stores=new Object[]{pipe.getField("LJIIIIZZ").get(pipeline),pipe.getField("LJIIIZ").get(pipeline)};
        request=req.getMethod("LIZ",Uri.class);
        key=loader.loadClass("X.05G4").getMethod("LIZJ",req,Object.class);
        contains=cache.getMethod("LJFF",id);
        read=cache.getMethod("LJIIIIZZ",id);
        size=bytes.getMethod("size");
        copy=bytes.getMethod("read",int.class,byte[].class,int.class,int.class);
        close=bytes.getMethod("close");
    }

    byte[] get(String address)throws Exception{
        Object req=request.invoke(null,Uri.parse(address));
        Object id=key.invoke(factory,req,null);
        if(id==null)return null;
        for(Object store:stores){
            if(store==null || !Boolean.TRUE.equals(contains.invoke(store,id)))continue;
            Object buffer=read.invoke(store,id);
            if(buffer==null)continue;
            try{
                int length=(Integer)size.invoke(buffer);
                if(length<=0 || length>(16<<20))continue;
                byte[] result=new byte[length];
                if((Integer)copy.invoke(buffer,0,result,0,length)==length)return result;
            }finally{close.invoke(buffer);}
        }
        return null;
    }
}
