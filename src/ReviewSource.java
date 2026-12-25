package dev.tt2tg;

import org.json.JSONObject;

// The disk cache may be evicted at any time. It is not part of the transfer journal.
final class ReviewSource {
    static String path(String scope,String hash)throws Exception{
        return Media.hash((scope+"|"+hash).getBytes("UTF-8"))+".sent";
    }
    static void remember(JSONObject op,String scope,String key,byte[] bytes,LocalFiles files)throws Exception{
        if(scope.isEmpty())return;
        op.put("sourceScope",scope).put("cacheKey",key);
        files.write(path(scope,op.getString("sentHash")),bytes);
    }
    static boolean allowed(JSONObject op,String scope){
        return !scope.isEmpty()&&scope.equals(op.optString("sourceScope",scope));
    }
    static boolean matches(byte[] bytes,String digest)throws Exception{
        return bytes!=null&&Media.hash(bytes).equals(digest);
    }
    static byte[] saved(JSONObject op,String scope,LocalFiles files)throws Exception{
        if(!allowed(op,scope)||!op.has("sourceScope")||!op.has("sentHash"))return null;
        String hash=op.getString("sentHash");
        byte[] bytes=files.read(path(scope,hash));
        return matches(bytes,hash)?bytes:null;
    }
    static String key(JSONObject op,String scope){
        String key=op.optString("cacheKey");
        return allowed(op,scope)&&op.has("sourceScope")&&key.matches("[0-9a-f]{64}")?key:"";
    }
}
