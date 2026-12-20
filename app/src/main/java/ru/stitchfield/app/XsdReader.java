package ru.stitchfield.app;
import java.io.*;import java.nio.charset.Charset;import java.util.*;
/** Bounded reader for Pattern Maker XSD charts. */
final class XsdReader {
 static final int MAX=16*1024*1024;
 static final class R {final byte[] b;int p;R(byte[] b){this.b=b;}void need(int n)throws IOException{if(n<0||p+n>b.length)throw new IOException("XSD truncated at "+p);}int u8()throws IOException{need(1);return b[p++]&255;}int u16()throws IOException{need(2);int v=(b[p]&255)|((b[p+1]&255)<<8);p+=2;return v;}long u32()throws IOException{need(4);long v=le32(b,p);p+=4;return v;}void skip(int n)throws IOException{need(n);p+=n;}String text(int n)throws IOException{need(n);int s=p,e=s;p+=n;while(e<s+n&&b[e]!=0)e++;return new String(b,s,e-s,Charset.forName("windows-1251")).trim();}}
 static Pattern read(InputStream input,String filename)throws Exception{
  byte[] data=MainActivity.read(input,MAX);R r=new R(data);if(r.u16()!=0x0510)throw new IOException("Это не файл Pattern Maker XSD");
  r.skip(4);int a=r.u16(),b=r.u16(),c=r.u16(),d=r.u16();String version=b+"."+a+"."+d+"."+c;
  if(!version.matches("4\\.(6|8)\\.4\\.(0|3|12)"))throw new IOException("Версия XSD "+version+" пока не поддерживается");
  r.skip(727);int w=r.u16(),h=r.u16();long total=(long)w*h;if(w<1||h<1||total>1_000_000)throw new IOException("Некорректный размер XSD: "+w+" × "+h);
  r.u32();r.u16();r.u16();r.u16();r.skip(4);if(r.u16()!=0x1600)throw new IOException("Некорректная палитра XSD");int n=r.u16();if(n<1||n>240)throw new IOException("Некорректная палитра XSD");
  int[] colors=new int[n];String[] labels=new String[n];
  for(int i=0;i<n;i++){r.skip(2);int brand=r.u8();String number=r.text(11),name=r.text(41);int red=r.u8(),green=r.u8(),blue=r.u8();colors[i]=0xff000000|(red<<16)|(green<<8)|blue;r.skip(1);int blends=r.u16();StringBuilder blend=new StringBuilder();for(int j=0;j<4;j++){r.u8();String id=r.text(11);if(j<blends){if(blend.length()>0)blend.append('+');blend.append(id);}}r.skip(14);labels[i]=(brand==0?"DMC ":brand==1?"Anchor ":"")+(blend.length()>0?blend:number)+" "+name;}
  int afterPalette=r.p;String title="";int expected=-1;try{r.skip(n*2+n*18+n*16+240*117+n*12+380+56);r.text(41);r.skip(68);title=r.text(41);r.text(41);r.text(41);r.text(201);r.text(2049);r.skip(6);r.text(41);r.skip(206+52+32+16412+512);expected=r.p;}catch(IOException ignored){}
  int[] cells=expected<0?null:decodeGrid(data,expected,(int)total,n);
  if(cells==null)for(int off=afterPalette;off+20<data.length&&cells==null;off++){long count=le32(data,off+16);if(count>=1&&count<=total*2L)cells=decodeGrid(data,off,(int)total,n);}
  if(cells==null)throw new IOException("Не найден блок стежков XSD "+version);
  String clean=filename.replaceFirst("(?i)\\.xsd$","");Pattern out=new Pattern(title.isEmpty()?clean:title,w,h,colors,cells);for(int i=0;i<labels.length;i++)labels[i]+=" · XSD "+version;out.labels=labels;readProgress(data,out);return out;
 }
 static long le32(byte[] b,int p){return (b[p]&255L)|((b[p+1]&255L)<<8)|((b[p+2]&255L)<<16)|((b[p+3]&255L)<<24);}
 static void readProgress(byte[] data,Pattern out){for(int p=data.length-8;p>=0;p--)if(data[p]=='S'&&data[p+1]=='F'&&data[p+2]=='D'&&data[p+3]=='P'){int n=(int)le32(data,p+4);if(n>=0&&p+8+n==data.length){out.done=BitSet.valueOf(Arrays.copyOfRange(data,p+8,data.length));return;}}}
 static int[] decodeGrid(byte[] data,int offset,int total,int palette){try{R r=new R(data);r.p=offset;long[] seed={r.u32(),r.u32(),r.u32(),r.u32()};int key=(int)(((seed[0]&255)<<24)|(((seed[1]>>>8)&255)<<16)|(((seed[2]>>>16)&255)<<8)|(seed[3]&255));int[] shifts=new int[16];for(int i=0;i<16;i++)shifts[i]=(int)((seed[i>>2]>>>(i%4))%32);int random=(int)seed[0],seq=0,written=0,unknown=0;int[] cells=new int[total];Arrays.fill(cells,-1);
  while(written<total){long count=r.u32();if(count<1||count>total*2L)return null;for(int i=0;i<count&&written<total;i++){int value=((int)r.u32())^key^random,shift=shifts[seq++%16];key=Integer.rotateLeft(key,shift);random+=(int)seed[1];int repeat=1;if((value&0x40000000)!=0){repeat=((value&0x3fffffff)>>>16);if(repeat<1||++i>=count)return null;value=((int)r.u32())^key^random;shift=shifts[seq++%16];key=Integer.rotateLeft(key,shift);random+=(int)seed[1];}int kind=value>>>24,index=(value>>>16)&255,cell=kind==0&&index<palette?index:-1;if(kind!=0&&kind!=15&&(kind&0x80)==0)unknown+=repeat;if(written+repeat>total||unknown>Math.max(64,total/8))return null;Arrays.fill(cells,written,written+repeat,cell);written+=repeat;}}return cells;}catch(Exception ignored){return null;}}
}
