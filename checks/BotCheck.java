package dev.tt2tg;

import java.net.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;
import java.security.cert.Certificate;
import org.json.*;

final class BotCheck {
    static class Exchange extends HttpsURLConnection {
        final ByteArrayOutputStream body=new ByteArrayOutputStream();
        int status=200;
        String reply;
        Exchange(String reply)throws Exception{super(new URL("https://example.invalid/"));this.reply=reply;}
        public void disconnect(){}
        public void connect(){}
        public boolean usingProxy(){return false;}
        public String getCipherSuite(){return "";}
        public Certificate[] getLocalCertificates(){return null;}
        public Certificate[] getServerCertificates(){return null;}
        public int getResponseCode()throws IOException{
            if("GET".equals(getRequestMethod()))return 302;
            assert "POST".equals(getRequestMethod()) && !getInstanceFollowRedirects();
            assert fixedContentLength==body.size();
            if(status==-1)throw new UnknownHostException("private_value");
            if(status==-2)throw new javax.net.ssl.SSLHandshakeException("private_value");
            if(status==-3)throw new SocketTimeoutException("private_value");
            return status;
        }
        public InputStream getInputStream(){return new ByteArrayInputStream(reply.getBytes(StandardCharsets.UTF_8));}
        public InputStream getErrorStream(){return getInputStream();}
        public OutputStream getOutputStream(){return body;}
    }
    static void run()throws Exception{
        Bot.Log log=new Bot.Log();
        Queue<Exchange> exchanges=new ArrayDeque<>();
        String sample="123456"+":"+Bot.randomCode();
        Bot client=new Bot("\u200Bbot"+sample+"\r\n",log){
            HttpsURLConnection open(String method){return exchanges.remove();}
        };
        for(String suffix:new String[]{"bot","app","ai","agent","game"}){
            String name="tt2tg_"+suffix;
            Exchange first=new Exchange(Bot.args("ok",true,"result",Bot.args("id",123456,"is_bot",true,"username",name)).toString());
            exchanges.add(new Exchange(""));
            exchanges.add(first);
            exchanges.add(new Exchange("{\"ok\":true,\"result\":{\"url\":\"\"}}"));
            exchanges.add(new Exchange("{\"ok\":true,\"result\":[]}"));
            assert client.check(true).getString("username").equals(name);
            assert first.body.toString("UTF-8").equals("{}") && first.getRequestProperty("Content-Type").startsWith("application/json");
            assert Bot.start(name,"code").equals("https://t.me/"+name+"?start=code");
            assert Bot.validName("set_by_"+name,name);
        }
        Exchange file=new Exchange("{\"ok\":true,\"result\":{\"file_id\":\"x\"}}");
        exchanges.add(file);client.upload(123,new byte[]{1,2});
        assert file.getRequestProperty("Content-Type").startsWith("multipart/form-data; boundary=");
        assert file.body.toString("UTF-8").contains("name=\"sticker\"");
        List<String> paths=new ArrayList<>();
        Bot downloads=new Bot(sample,log){
            HttpsURLConnection open(String method){assert method.equals("getFile");return exchanges.remove();}
            HttpsURLConnection openFile(String path){paths.add(path);return exchanges.remove();}
        };
        for(String path:new String[]{"../private.webp","https://example.invalid/x","a/private?token=x","/x.webp","a/%2e%2e"}){
            exchanges.add(new Exchange(Bot.args("ok",true,"result",Bot.args("file_unique_id","one","file_path",path)).toString()));
            try{downloads.stickerHash("ref","one");throw new AssertionError();}
            catch(Bot.Problem expected){}
        }
        assert paths.isEmpty();
        for(int code:new int[]{200,302,404}){
            String path="stickers/file_77.webp";
            exchanges.add(new Exchange(Bot.args("ok",true,"result",Bot.args("file_unique_id","one","file_path",path,
                "file_size",ExportCheck.IMAGE.length)).toString()));
            exchanges.add(new Exchange(""){
                public int getResponseCode(){assert !getInstanceFollowRedirects()&&!getUseCaches();return code;}
                public InputStream getInputStream(){assert code==200;return new ByteArrayInputStream(ExportCheck.IMAGE);}
            });
            try{assert downloads.stickerHash("ref","one").equals(Media.hash(ExportCheck.IMAGE));assert code==200;}
            catch(Bot.Problem e){assert e.code==code&&code!=200;}
        }
        assert paths.size()==3&&!log.summary().contains("file_77")&&!log.summary().contains(sample);
        for(int code:new int[]{-1,-2,-3,401,409,502,200,429}){
            Exchange bad=new Exchange(code==200?"<html>private_value":Bot.args("ok",false,"description","private_value","error_code",code).toString());
            bad.status=code;exchanges.add(bad);
            try{client.info("getMe");throw new AssertionError();}
            catch(Bot.Problem e){assert !e.getMessage().contains("private_value");}
        }
        String report=log.summary();
        assert !report.contains(sample) && !report.contains("private_value");
        for(String label:new String[]{"JSONException","UnknownHostException","SSLHandshakeException","SocketTimeoutException","API 401","API 429"})
            assert report.contains(label):label;
        System.out.println("OK: JSON POST, multipart, five username endings, redacted errors");
    }
}
