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
                if(Thread.currentThread().isInterrupted() || out.size()+n>limit) throw new IOException();
                out.write(buf,0,n);
            }
            return out.toByteArray();
        }
    }

    static byte[] download(List<String> urls) throws IOException {
        for(String url:urls){
            if(Thread.currentThread().isInterrupted()) break;
            if(!Favourites.safe(url)) continue;
            try {
                HttpsURLConnection c=(HttpsURLConnection)new URL(url).openConnection();
                c.setUseCaches(false); c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(8000); c.setReadTimeout(12000);
                try {
                    int status=c.getResponseCode();
                    if(status==429) break;
                    if(status!=200) continue;
                    byte[] data=read(c.getInputStream(),16<<20);
                    if(!type(data).isEmpty()) return data;
                } finally { c.disconnect(); }
            } catch(IOException ignored){}
        }
        throw new IOException();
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

    static boolean moving(byte[] b) {
        String kind=type(b);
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
        } catch(Exception e){resolver.delete(uri,null,null);throw new IOException();}
    }
}
