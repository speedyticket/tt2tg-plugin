package dev.tt2tg;

import java.io.*;
import java.util.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

// Single VP9 track. BlockAddID 1 carries a second VP9 bitstream (alpha).
final class Webm {
    static byte[] join(byte[]... chunks)throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        for(byte[] b:chunks)out.write(b);
        return out.toByteArray();
    }
    static byte[] number(long x){
        int n=1;
        while(n<8 && (x>>>(8*n))!=0)n++;
        byte[] b=new byte[n];
        for(int i=n-1;i>=0;i--){b[i]=(byte)x;x>>>=8;}
        return b;
    }
    static byte[] tag(int id,byte[]... pieces)throws IOException{
        byte[] b=join(pieces);
        int shift=7;
        while(b.length>=(1L<<shift)-1)shift+=7;
        return join(number(id),number((1L<<shift)|b.length),b);
    }
    static byte[] val(int id,int value)throws IOException{return tag(id,number(value));}
    static byte[] text(int id,String value)throws IOException{return tag(id,value.getBytes(StandardCharsets.US_ASCII));}
    static byte[] mux(int w,int h,int duration,List<byte[]> color,List<byte[]> alpha)throws IOException {
        int count=color.size();
        if(count==0 || alpha.size()!=count || duration>3000 || duration<1 || count*1000>duration*30 ||
            Math.max(w,h)!=512 || Math.min(w,h)<1)throw new IOException();
        byte[] header=tag(0x1a45dfa3,val(0x4286,1),val(0x42f7,1),val(0x42f2,4),val(0x42f3,8),
            text(0x4282,"webm"),val(0x4287,4),val(0x4285,2));
        byte[] info=tag(0x1549a966,val(0x2ad7b1,1000000),text(0x4d80,"TT2TG"),text(0x5741,"TT2TG"),
            tag(0x4489,ByteBuffer.allocate(8).putDouble(duration).array()));
        byte[] tracks=tag(0x1654ae6b,tag(0xae,val(0xd7,1),val(0x73c5,1),val(0x83,1),
            text(0x86,"V_VP9"),tag(0x23e383,number(duration*1000000L/count)),
            tag(0xe0,val(0xb0,w),val(0xba,h),val(0x53c0,1))));
        ByteArrayOutputStream frames=new ByteArrayOutputStream();
        for(int i=0;i<count;i++){
            int t=i*duration/count;
            byte[] block=tag(0xa1,new byte[]{(byte)129,(byte)(t>>8),(byte)t,0},color.get(i));
            byte[] extra=tag(0x75a1,tag(0xa6,val(0xee,1),tag(0xa5,alpha.get(i))));
            int diff=t-(i-1)*duration/count;
            byte[] ref=i==0?new byte[0]:tag(0xfb,new byte[]{(byte)(-diff>>8),(byte)-diff});
            frames.write(tag(0xa0,block,extra,ref,val(0x9b,(i+1)*duration/count-t)));
        }
        return join(header,tag(0x18538067,info,tracks,tag(0x1f43b675,val(0xe7,0),frames.toByteArray())));
    }
}
