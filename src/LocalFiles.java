package dev.tt2tg;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.CRC32;
import java.nio.file.*;

final class LocalFiles {
    final File root;
    final long budget;
    private static final long TTL=14L*86400000;
    private final Map<String,FutureTask<byte[]>> active=new ConcurrentHashMap<>();
    private final LinkedHashMap<File,Long> lru=new LinkedHashMap<>();
    private boolean indexed;
    private long size,generation;

    LocalFiles(File root,long budget){this.root=root;this.budget=budget;}
    private void index(){
        if(indexed)return;
        root.mkdirs();
        File[] entries=root.listFiles();
        if(entries==null)return;
        Arrays.sort(entries,Comparator.comparingLong(File::lastModified));
        for(File f:entries){
            if(!f.isFile())continue;
            if(f.getName().endsWith(".part") || expired(f)){f.delete();continue;}
            long n=f.length();lru.put(f,n);size+=n;
        }
        indexed=true;trim();
    }
    private boolean expired(File f){return System.currentTimeMillis()-f.lastModified()>TTL;}
    private void drop(File f){
        if(!f.delete() && f.exists())return;
        Long n=lru.remove(f);if(n!=null)size-=n;
    }
    private void trim(){
        if(size<=budget)return;
        for(File f:new ArrayList<>(lru.keySet())){
            if(size<=budget)break;
            drop(f);
        }
    }
    synchronized long used(){index();return size;}
    synchronized void clear(){
        index();generation++;
        for(File f:new ArrayList<>(lru.keySet()))drop(f);
    }
    synchronized void remove(String key){index();drop(new File(root,key));}
    synchronized byte[] read(String key){
        index();File f=new File(root,key);
        if(!lru.containsKey(f))return null;
        if(expired(f)){drop(f);return null;}
        try(DataInputStream in=new DataInputStream(new FileInputStream(f))){
            long expected=in.readLong();
            long length=f.length()-8;
            if(length<1||length>(16<<20))throw new IOException();
            byte[] data=new byte[(int)length];in.readFully(data);
            CRC32 crc=new CRC32();crc.update(data);
            if(data.length==0 || crc.getValue()!=expected)throw new IOException();
            f.setLastModified(System.currentTimeMillis());
            lru.put(f,lru.remove(f));return data;
        }catch(IOException e){drop(f);return null;}
    }
    synchronized void write(String key,byte[] data)throws IOException{
        index();if(data.length+8>budget)return;
        File tmp=File.createTempFile("new",".part",root);
        try{
            CRC32 crc=new CRC32();crc.update(data);
            try(DataOutputStream out=new DataOutputStream(new FileOutputStream(tmp))){
                out.writeLong(crc.getValue());out.write(data);
            }
            File target=new File(root,key);
            Files.move(tmp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            Long old=lru.remove(target);if(old!=null)size-=old;
            long n=target.length();size+=n;lru.put(target,n);trim();
        }finally{tmp.delete();}
    }
    byte[] original(String key,Report report,Callable<byte[]> fetch)throws Exception{
        FutureTask<byte[]> task=new FutureTask<>(()->{
            long stamp;
            synchronized(this){stamp=generation;}
            byte[] data=read(key);
            if(data!=null&&!Media.type(data).isEmpty()){report.disk.incrementAndGet();return data;}
            data=fetch.call();
            try{synchronized(this){if(generation==stamp)write(key,data);}}
            catch(IOException e){report.count("Кэш · ошибка записи");}
            return data;
        });
        FutureTask<byte[]> running=active.putIfAbsent(key,task);
        if(running==null){running=task;task.run();}
        else report.count("Объединено запросов");
        try{return running.get();}
        catch(ExecutionException e){
            Throwable cause=e.getCause();
            if(cause instanceof Exception)throw (Exception)cause;
            throw new IOException();
        }finally{if(running==task)active.remove(key,task);}
    }
}
