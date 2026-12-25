package dev.tt2tg;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.provider.MediaStore;
import android.os.Environment;
import java.io.*;
import java.net.*;
import java.util.*;
import java.security.MessageDigest;
import javax.net.ssl.HttpsURLConnection;

final class Media {
    static String hash(byte[] data) throws Exception {
        StringBuilder s=new StringBuilder();
        for(byte b:MessageDigest.getInstance("SHA-256").digest(data))
            s.append(Integer.toHexString((b&255)+256).substring(1));
        return s.toString();
    }

    static byte[] read(InputStream input,int limit) throws IOException {
        try(InputStream in=input; ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[16384];
            for(int n;(n=in.read(buf))!=-1;){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                if(out.size()+n>limit)throw new Report.Failure("Превышен размер файла");
                out.write(buf,0,n);
            }
            return out.toByteArray();
        }
    }

    interface Connect {HttpsURLConnection open(URL url)throws IOException;}
    interface Decode<T> {T apply(byte[] data)throws Exception;}

    static byte[] download(Favourites item,Report report)throws IOException {
        return load(item.urls,report,"Оригинал",b->b);
    }

    static <T> T load(List<String> urls,Report report,String label,Decode<T> decode)throws IOException{
        return load(urls,report,label,decode,StickerEndpoint::open);
    }

    static <T> T load(List<String> urls,Report report,String label,Decode<T> decode,Connect connection)throws IOException{
        String last="Нет подходящих HTTPS-ссылок";
        if(urls.isEmpty())report.count(label+" · "+last);
        for(String url:urls){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            if(!Favourites.safe(url)){last="Недопустимый адрес стикера";report.count(last);continue;}
            if(report.cache!=null){
                try{
                    byte[] cached=report.cache.get(url);
                    if(cached==null)report.count("Кэш · нет записи");
                    else{
                        report.payload(label,0,cached);
                        if(!type(cached).isEmpty()){
                            T value=decode.apply(cached);
                            report.nativeHits.incrementAndGet();report.count(label+" · из кэша");return value;
                        }
                    }
                }catch(Exception|LinkageError e){report.count("Кэш · "+Report.reason(e));}
            }
            try{
                byte[] data=fetch(url,report,label,connection);
                try{return decode.apply(data);}
                catch(Exception e){throw new Report.Failure("Декодер · "+type(data)+" · "+Report.reason(e));}
            }catch(Exception e){
                last=Report.reason(e);report.count(label+" · "+last);
                if(last.equals("HTTP 429") || e instanceof InterruptedIOException && !(e instanceof SocketTimeoutException))break;
            }
        }
        throw new Report.Failure(last);
    }

    private static byte[] fetch(String address,Report report,String label,Connect connection)throws IOException{
        if(System.currentTimeMillis()<report.resumeAt)throw new Report.Failure("Пауза после HTTP 429");
        Set<String> seen=new HashSet<>();
        URL source=StickerEndpoint.parse(address);
        for(int hops=0;hops<=3;hops++){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            URL u=StickerEndpoint.parse(address);
            if(hops>0 && !StickerEndpoint.redirectAllowed(source,u))
                throw new Report.Failure("Недопустимый адрес перенаправления");
            if(!seen.add(address))throw new Report.Failure("Цикл перенаправлений");
            report.count(label+" · попытка HTTPS");report.requests.incrementAndGet();
            HttpsURLConnection c=connection.open(u);
            try {
                c.setUseCaches(false);c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(8000);c.setReadTimeout(12000);
                c.setRequestProperty("Accept","image/webp,image/png,image/*,video/*;q=0.9,*/*;q=0.5");
                int status=c.getResponseCode();
                if(status==429){
                    int seconds=c.getHeaderFieldInt("Retry-After",60);
                    report.resumeAt=System.currentTimeMillis()+1000L*Math.max(1,seconds);
                }
                if(status==301||status==302||status==303||status==307||status==308){
                    report.count(label+" · HTTP "+status);
                    String loc=c.getHeaderField("Location");
                    if(loc==null)throw new Report.Failure("Нет Location");
                    if(loc.indexOf('\\')>=0)throw new Report.Failure("Недопустимый адрес перенаправления");
                    address=new URL(u,loc).toString();continue;
                }
                if(status!=200)throw new Report.Failure("HTTP "+status);
                report.count(label+" · HTTP 200");
                if(c.getContentLength()>16<<20)throw new Report.Failure("Файл больше 16 МиБ");
                byte[] data=read(c.getInputStream(),16<<20);
                report.payload(label,status,data);
                if(type(data).isEmpty())throw new Report.Failure("Формат не распознан");
                return data;
            }finally{c.disconnect();}
        }
        throw new Report.Failure("Лимит перенаправлений");
    }

    static Bitmap tile(byte[] data)throws Exception{
        if(type(data).equals("mp4") || type(data).equals("webm")){
            try(MediaMetadataRetrieverCompat video=new MediaMetadataRetrieverCompat(data)){
                return video.first();
            }
        }
        try{
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(data)),
                (decoder,info,source)->{
                    int max=Math.max(info.getSize().getWidth(),info.getSize().getHeight());
                    decoder.setTargetSampleSize(Math.max(1,(max+223)/224));
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
        }catch(Exception e){return bitmap(data,128);}
    }
    static Bitmap[] frames(byte[] data,int size)throws Exception{
        if(!"webm".equals(type(data)))return new Bitmap[]{tile(data)};
        try(MediaMetadataRetrieverCompat reader=new MediaMetadataRetrieverCompat(data)){
            reader.bind();
            android.media.MediaMetadataRetriever video=reader.video;
            long ms=Long.parseLong(video.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));
            Bitmap[] frames=new Bitmap[(int)Math.max(1,Math.min(16,ms/110))];
            for(int i=0;i<frames.length;i++){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                frames[i]=video.getScaledFrameAtTime(i*ms*1000/frames.length,android.media.MediaMetadataRetriever.OPTION_CLOSEST,size,size);
                if(frames[i]==null)throw new IOException();
            }
            return frames;
        }
    }
    private static final class MediaMetadataRetrieverCompat implements AutoCloseable {
        final android.media.MediaMetadataRetriever video=new android.media.MediaMetadataRetriever();
        final byte[] bytes;
        MediaMetadataRetrieverCompat(byte[] bytes){this.bytes=bytes;}
        void bind()throws Exception{
            video.setDataSource(new android.media.MediaDataSource(){
                public long getSize(){return bytes.length;}
                public void close(){}
                public int readAt(long pos,byte[] buf,int off,int len){
                    if(pos<0||pos>=bytes.length)return -1;
                    int n=Math.min(len,bytes.length-(int)pos);
                    System.arraycopy(bytes,(int)pos,buf,off,n);return n;
                }
            });
        }
        Bitmap first()throws Exception{
            bind();
            Bitmap frame=video.getScaledFrameAtTime(0,android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,320,320);
            if(frame==null)throw new Report.Failure("Нет видеокадра");
            return frame;
        }
        public void close()throws IOException{video.release();}
    }

    static boolean at(byte[] b,int offset,String magic) {
        if(offset<0 || offset>b.length-magic.length()) return false;
        for(int i=0;i<magic.length();i++) if((b[offset+i]&255)!=magic.charAt(i)) return false;
        return true;
    }

    static String type(byte[] b) {
        if(at(b,0,"\211PNG\r\n\032\n")) return "png";
        if(at(b,0,"\377\330\377")) return "jpg";
        if(at(b,0,"GIF89a") || at(b,0,"GIF87a")) return "gif";
        if(at(b,0,"RIFF") && at(b,8,"WEBP")) return "webp";
        if(at(b,0,"\032E\337\243")) return "webm";
        if(at(b,4,"ftyp")) {
            if(at(b,8,"avif") || at(b,8,"avis")) return "avif";
            if(at(b,8,"mp4") || at(b,8,"isom") || at(b,8,"iso2") || at(b,8,"avc1")) return "mp4";
        }
        return "";
    }

    // Skip GIF sub-blocks rather than searching compressed payloads for marker bytes.
    static int gifFrames(byte[] b){
        if(b.length<13)return -1;
        int flags=b[10]&255,frames=0;
        int pos=13+((flags&128)!=0?6<<(flags&7):0);
        while(pos<b.length){
            int marker=b[pos++]&255;
            if(marker==59)return frames;
            if(marker==33)pos++;
            else if(marker==44){
                if(pos+9>b.length)return -1;
                flags=b[pos+8]&255;
                pos+=10+((flags&128)!=0?6<<(flags&7):0);
                frames++;
            }else return -1;
            while(pos<b.length){
                int n=b[pos++]&255;
                if(n==0)break;
                pos+=n;
            }
        }
        return -1;
    }

    static boolean moving(byte[] b) {
        String kind=type(b);
        if(kind.equals("gif"))return gifFrames(b)!=1;
        if(kind.equals("avif"))return at(b,8,"avis");
        boolean png=kind.equals("png");
        if(kind.equals("jpg")) return false;
        if(!png && !kind.equals("webp")) return true;
        int pos=png?8:12;
        while(pos<=b.length-8){
            if(png && at(b,pos+4,"acTL")) return true;
            if(png && at(b,pos+4,"IDAT")) return false;
            if(!png && (at(b,pos,"ANIM") || at(b,pos,"ANMF"))) return true;
            if(!png && at(b,pos,"VP8X") && pos+8<b.length && (b[pos+8]&2)!=0) return true;
            long len=0;
            for(int i=0;i<4;i++) len=(len<<8)+(b[pos+(png?i:7-i)]&255);
            if(len>b.length-pos) return true;
            pos+=png?12+len:8+len+(len&1);
        }
        return png;
    }

    static Bitmap bitmap(byte[] bytes,int edge) throws IOException {
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
        int size=Math.max(opts.outWidth,opts.outHeight);
        if(size<=0 || size>16384) throw new IOException();
        opts.inJustDecodeBounds=false;
        opts.inSampleSize=1;
        while(size/opts.inSampleSize>edge*2) opts.inSampleSize*=2;
        Bitmap b=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
        if(b==null) throw new IOException();
        return b;
    }

    // Compare full decoded static images, never thumbnails or the first frame of a video.
    // Persist only a digest. Never use an animation's first frame as evidence.
    static String pixelHash(byte[] webp)throws Exception{
        if(webp.length<20||!"webp".equals(type(webp))||moving(webp))return "";
        Bitmap image=null;
        try{
            BitmapFactory.Options opts=new BitmapFactory.Options();
            opts.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(webp,0,webp.length,opts);
            int w=opts.outWidth,h=opts.outHeight;
            if(w<=0||h<=0||w>512||h>512)return "";
            image=bitmap(webp,512);
            int[] pixels=new int[w*h];
            image.getPixels(pixels,0,w,0,0,w,h);
            java.nio.ByteBuffer bytes=java.nio.ByteBuffer.allocate(w*h*4);
            bytes.asIntBuffer().put(pixels);
            return w+"x"+h+":"+hash(bytes.array());
        }catch(IOException|RuntimeException e){return "";}
        finally{if(image!=null)image.recycle();}
    }

    static boolean samePixels(byte[] left,byte[] right){
        if(left.length<20||right.length<20||!"webp".equals(type(left))||!"webp".equals(type(right))||
            moving(left)||moving(right))return false;
        Bitmap a=null,b=null;
        try{
            BitmapFactory.Options bounds=new BitmapFactory.Options();
            bounds.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(left,0,left.length,bounds);
            int w=bounds.outWidth,h=bounds.outHeight;
            if(w<=0||h<=0||w>512||h>512)return false;
            BitmapFactory.decodeByteArray(right,0,right.length,bounds);
            if(w!=bounds.outWidth||h!=bounds.outHeight)return false;
            a=bitmap(left,512);b=bitmap(right,512);
            return a.sameAs(b);
        }catch(IOException|RuntimeException e){return false;}
        finally{if(a!=null)a.recycle();if(b!=null)b.recycle();}
    }

    static byte[] sticker(byte[] data) throws IOException {
        if(moving(data)) throw new IOException();
        Bitmap b=bitmap(data,512);
        float scale=512f/Math.max(b.getWidth(),b.getHeight());
        Bitmap scaled=Bitmap.createScaledBitmap(b,Math.max(1,Math.round(scale*b.getWidth())),
            Math.max(1,Math.round(scale*b.getHeight())),true);
        if(scaled!=b) b.recycle();
        try {
            for(int q:new int[]{100,94,85,72}){
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                if(scaled.compress(Bitmap.CompressFormat.WEBP,q,out) && out.size()<=524288) return out.toByteArray();
            }
            throw new IOException();
        } finally {scaled.recycle();}
    }

    static Uri save(Context ctx, String id, byte[] bytes) throws IOException {
        ContentResolver resolver=ctx.getContentResolver();
        String ext=type(bytes);
        if(ext.isEmpty()) throw new IOException();
        ContentValues v=new ContentValues();
        v.put("_display_name","TT2TG-"+id+"-"+UUID.randomUUID().toString().substring(0,8)+"."+ext);
        v.put("mime_type",(ext.equals("webm")||ext.equals("mp4")?"video/":"image/")+(ext.equals("jpg")?"jpeg":ext));
        v.put("relative_path",Environment.DIRECTORY_DOWNLOADS+"/TT2TG");
        v.put("is_pending",1);
        Uri uri=resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);
        if(uri==null) throw new IOException();
        try {
            try(OutputStream out=resolver.openOutputStream(uri)){out.write(bytes);}
            v.clear(); v.put("is_pending",0);
            if(resolver.update(uri,v,null,null)!=1) throw new IOException();
            return uri;
        } catch(Exception e){resolver.delete(uri,null,null);throw new Report.Failure("MediaStore · "+Report.reason(e));}
    }
}
