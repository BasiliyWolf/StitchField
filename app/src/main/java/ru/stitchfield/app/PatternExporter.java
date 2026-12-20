package ru.stitchfield.app;
import android.util.Xml;import org.xmlpull.v1.XmlSerializer;import java.io.*;import java.nio.charset.Charset;
final class PatternExporter {
 static void oxs(Pattern p,OutputStream out)throws Exception{
  XmlSerializer x=Xml.newSerializer();x.setOutput(out,"UTF-8");x.startDocument("UTF-8",true);x.startTag(null,"chart");
  x.startTag(null,"properties");a(x,"chartwidth",p.w);a(x,"chartheight",p.h);a(x,"charttitle",p.name);x.endTag(null,"properties");
  x.startTag(null,"palette");for(int i=0;i<p.colors.length;i++){x.startTag(null,"palette_item");a(x,"index",i+1);a(x,"color",String.format("#%06X",p.colors[i]&0xffffff));a(x,"number",p.labels[i]);a(x,"name",p.labels[i]);x.endTag(null,"palette_item");}x.endTag(null,"palette");
  x.startTag(null,"fullstitches");for(int k=0;k<p.cells.length;k++)if(p.cells[k]>=0){x.startTag(null,"stitch");a(x,"x",k%p.w);a(x,"y",k/p.w);a(x,"palindex",p.cells[k]+1);if(p.done.get(k))a(x,"marked","true");x.endTag(null,"stitch");}x.endTag(null,"fullstitches");
  x.endTag(null,"chart");x.endDocument();x.flush();
 }
 static void a(XmlSerializer x,String n,Object v)throws IOException{x.attribute(null,n,String.valueOf(v));}
 static void xsd(Pattern p,OutputStream output)throws Exception{
  DataOutputStream o=new DataOutputStream(new BufferedOutputStream(output));u16(o,0x0510);zero(o,4);u16(o,8);u16(o,4);u16(o,12);u16(o,4);zero(o,727);u16(o,p.w);u16(o,p.h);u32(o,0);u16(o,0);u16(o,14);u16(o,14);zero(o,4);u16(o,0x1600);u16(o,p.colors.length);
  for(int i=0;i<p.colors.length;i++){u16(o,0);o.writeByte(0);fixed(o,String.valueOf(i+1),11);fixed(o,p.labels[i],41);int c=p.colors[i];o.writeByte(c>>16);o.writeByte(c>>8);o.writeByte(c);o.writeByte(0);u16(o,0);for(int j=0;j<4;j++){o.writeByte(0);fixed(o,"",11);}zero(o,14);}
  zero(o,p.colors.length*2+p.colors.length*18+p.colors.length*16+240*117+p.colors.length*12+380+56);fixed(o,"StitchField",41);zero(o,68);fixed(o,p.name,41);fixed(o,"",41);fixed(o,"",41);fixed(o,"",201);fixed(o,"",2049);zero(o,6);fixed(o,"",41);zero(o,206+52+32+16412+512);
  long[] seed={0x13579bdfL,0x2468ace1L,0x10203040L,0x55667788L};for(long s:seed)u32(o,s);int key=(int)(((seed[0]&255)<<24)|(((seed[1]>>>8)&255)<<16)|(((seed[2]>>>16)&255)<<8)|(seed[3]&255));int[] shifts=new int[16];for(int i=0;i<16;i++)shifts[i]=(int)((seed[i>>2]>>>(i%4))%32);int random=(int)seed[0],seq=0;u32(o,p.cells.length);
  for(int cell:p.cells){int value=cell>=0?cell<<16:0x0f000000;u32(o,value^key^random);key=Integer.rotateLeft(key,shifts[seq++%16]);random+=(int)seed[1];}
  byte[] progress=p.done.toByteArray();o.writeBytes("SFDP");u32(o,progress.length);o.write(progress);o.flush();
 }
 static void fixed(DataOutputStream o,String s,int n)throws IOException{byte[] b=(s==null?"":s).getBytes(Charset.forName("windows-1251"));int used=Math.min(b.length,n-1);o.write(b,0,used);zero(o,n-used);}
 static void zero(DataOutputStream o,int n)throws IOException{for(int i=0;i<n;i++)o.writeByte(0);}static void u16(DataOutputStream o,int v)throws IOException{o.writeByte(v);o.writeByte(v>>>8);}static void u32(DataOutputStream o,long v)throws IOException{o.writeByte((int)v);o.writeByte((int)(v>>>8));o.writeByte((int)(v>>>16));o.writeByte((int)(v>>>24));}
}
