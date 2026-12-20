package ru.stitchfield.app;

import java.io.*;
import java.nio.charset.Charset;
import java.util.*;

/** Bounded reader for Pattern Maker 4.8.4.12 binary XSD charts. */
final class XsdReader {
    static final int MAX=16*1024*1024;
    static final class R {
        final byte[] b;int p;R(byte[] b){this.b=b;}
        void need(int n)throws IOException{if(n<0||p+n>b.length)throw new IOException("XSD truncated at "+p);}
        int u8()throws IOException{need(1);return b[p++]&255;}
        int u16()throws IOException{need(2);int v=(b[p]&255)|((b[p+1]&255)<<8);p+=2;return v;}
        long u32()throws IOException{need(4);long v=(b[p]&255L)|((b[p+1]&255L)<<8)|((b[p+2]&255L)<<16)|((b[p+3]&255L)<<24);p+=4;return v;}
        void skip(int n)throws IOException{need(n);p+=n;}
        String text(int n)throws IOException{need(n);int s=p,e=s;p+=n;while(e<s+n&&b[e]!=0)e++;return new String(b,s,e-s,Charset.forName("windows-1251")).trim();}
    }
    static Pattern read(InputStream input,String filename)throws Exception{
        byte[] data=MainActivity.read(input,MAX);R r=new R(data);
        if(r.u16()!=0x0510)throw new IOException("Это не схема Pattern Maker XSD");
        r.skip(4);int a=r.u16(),b=r.u16(),c=r.u16(),d=r.u16();
        String version=b+"."+a+"."+d+"."+c;if(!"4.8.4.12".equals(version)&&!"4.6.4.3".equals(version))throw new IOException("Версия XSD "+version+" пока не поддерживается");
        r.skip(727);int w=r.u16(),h=r.u16();long total=(long)w*h;if(w<1||h<1||total>1_000_000)throw new IOException("Некорректный размер XSD: "+w+" × "+h);
        long small=r.u32();r.u16();int spiX=r.u16(),spiY=r.u16();r.skip(4);
        if(r.u16()!=0x1600)throw new IOException("Неизвестная палитра XSD");
        int n=r.u16();if(n<1||n>240)throw new IOException("Некорректная палитра XSD");
        int[] colors=new int[n];String[] labels=new String[n];
        for(int i=0;i<n;i++){
            r.skip(2);int brand=r.u8();String number=r.text(11),name=r.text(41);int red=r.u8(),green=r.u8(),blue=r.u8();colors[i]=0xff000000|(red<<16)|(green<<8)|blue;r.skip(1);
            int blends=r.u16();StringBuilder blend=new StringBuilder();for(int j=0;j<4;j++){int bb=r.u8();String id=r.text(11);if(j<blends){if(blend.length()>0)blend.append('+');blend.append(id);}}
            r.skip(4+4+2+2+2);labels[i]=(brand==0?"DMC ":brand==1?"Anchor ":"")+" "+(blend.length()>0?blend:number)+" "+name;
        }
        r.skip(n*2+n*18+n*16+240*117+n*12+380+56);
        r.text(41);r.skip(3+65);String title=r.text(41);r.text(41);r.text(41);r.text(201);r.text(2049);r.skip(6);r.text(41);r.skip(206+52+32+16412+512);
        long[] seed={r.u32(),r.u32(),r.u32(),r.u32()};int key=(int)(((seed[0]&255)<<24)|(((seed[1]>>>8)&255)<<16)|(((seed[2]>>>16)&255)<<8)|(seed[3]&255));
        int[] shifts=new int[16];for(int i=0;i<16;i++)shifts[i]=(int)((seed[i>>2]>>>(i%4))%32);
        int random=(int)seed[0],seq=0,written=0;int[] cells=new int[(int)total];Arrays.fill(cells,-1);
        while(written<cells.length){
            long count=r.u32();if(count<1||count>cells.length*2L)throw new IOException("Повреждённый блок XSD");
            for(int i=0;i<count&&written<cells.length;i++){
                int raw=(int)r.u32(),value=raw^key^random,shift=shifts[seq++%16];key=Integer.rotateLeft(key,shift);random+=(int)seed[1];int repeat=1;
                if((value&0x40000000)!=0){repeat=((value&0x3fffffff)>>>16);if(repeat<1||++i>=count)throw new IOException("Повреждённое сжатие XSD");raw=(int)r.u32();value=raw^key^random;shift=shifts[seq++%16];key=Integer.rotateLeft(key,shift);random+=(int)seed[1];}
                int kind=value>>>24,index=(value>>>16)&255,cell=kind==0&&index<n?index:-1;if(written+repeat>cells.length)throw new IOException("Блок XSD выходит за размер схемы");Arrays.fill(cells,written,written+repeat,cell);written+=repeat;
            }
        }
        String clean=filename.replaceFirst("(?i)\\.xsd$","");Pattern p=new Pattern(title.isEmpty()?clean:title,w,h,colors,cells);for(int i=0;i<labels.length;i++)labels[i]=labels[i]+" · XSD "+version;p.labels=labels;return p;
    }
}

