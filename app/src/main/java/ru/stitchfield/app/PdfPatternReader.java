package ru.stitchfield.app;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.text.PDFTextStripper;
import com.tom_roush.pdfbox.text.TextPosition;
import com.tom_roush.pdfbox.rendering.PDFRenderer;
import android.graphics.Bitmap;
import java.io.*;
import java.util.*;
import java.util.regex.*;

/** Imports vector, symbol-based cross-stitch charts. Scanned/image-only PDFs are rejected. */
final class PdfPatternReader {
    static final int[] PALETTE={0xff1f2937,0xff9f1239,0xffb45309,0xff15803d,0xff0369a1,0xff6d28d9,0xffbe123c,0xff4d7c0f,0xff0f766e,0xff4338ca,0xffa16207,0xff7e22ce,0xff374151,0xffdc2626,0xffca8a04,0xff16a34a,0xff0891b2,0xff2563eb,0xff9333ea,0xffdb2777,0xff57534e,0xffea580c,0xff65a30d,0xff059669,0xff0284c7,0xff4f46e5,0xffc026d3,0xffe11d48};
    static final class G {String s;float x,y;G(String s,float x,float y){this.s=s;this.x=x;this.y=y;}}
    static final class Page {final ArrayList<G> glyphs=new ArrayList<>();}
    static final class Block {int w,h;String[] cells;ArrayList<ArrayList<G>> rows;float step;Block(int w,int h,String[] c,ArrayList<ArrayList<G>> r,float s){this.w=w;this.h=h;cells=c;rows=r;step=s;}}
    static final class ColorStat {
        final HashMap<Integer,Integer> bins=new HashMap<>();
        void add(int c){int r=(c>>16)&255,g=(c>>8)&255,b=c&255,max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b));if(max>247&&min>247||max<18||max-min<10)return;int q=((r>>3)<<10)|((g>>3)<<5)|(b>>3);bins.put(q,bins.getOrDefault(q,0)+1);}
        int color(int fallback){int best=-1,count=0;for(Map.Entry<Integer,Integer> e:bins.entrySet())if(e.getValue()>count){best=e.getKey();count=e.getValue();}if(best<0)return fallback;int r=((best>>10)&31)*255/31,g=((best>>5)&31)*255/31,b=(best&31)*255/31;return 0xff000000|(r<<16)|(g<<8)|b;}
    }
    static final class Collector extends PDFTextStripper {
        final ArrayList<Page> pages=new ArrayList<>();Page page;
        Collector() throws IOException {setSortByPosition(true);}
        @Override protected void startPage(PDPage p){page=new Page();pages.add(page);}
        @Override protected void writeString(String text,List<TextPosition> ps) throws IOException {
            for(TextPosition p:ps){String s=p.getUnicode();if(s!=null)for(int i=0;i<s.length();i++){String c=s.substring(i,i+1);if(!Character.isWhitespace(c.charAt(0)))page.glyphs.add(new G(c,p.getXDirAdj(),p.getYDirAdj()));}}
            super.writeString(text,ps);
        }
    }
    static Pattern read(android.content.Context context,InputStream input,String filename)throws Exception{
        PDFBoxResourceLoader.init(context.getApplicationContext());
        Collector c=new Collector();String all;ArrayList<Block> blocks=new ArrayList<>();HashMap<String,ColorStat> sampled=new HashMap<>();
        try(PDDocument doc=PDDocument.load(input)){
            if(doc.isEncrypted())throw new IOException("Password-protected PDF");all=c.getText(doc);PDFRenderer renderer=new PDFRenderer(doc);
            for(int i=0;i<c.pages.size();i++){Block b=block(c.pages.get(i));if(b!=null){blocks.add(b);Bitmap image=renderer.renderImageWithDPI(i,96);sampleColors(b,image,sampled);image.recycle();}}
        }
        int targetW=0,targetH=0;Matcher size=java.util.regex.Pattern.compile("(?i)(\\d{2,4})\\s*[xX\\u00D7\\u0445]\\s*(\\d{2,4})").matcher(all);
        while(size.find()){int w=Integer.parseInt(size.group(1)),h=Integer.parseInt(size.group(2));if(w>=10&&h>=10&&w<=1000&&h<=1000){targetW=w;targetH=h;break;}}
        if(blocks.isEmpty())throw new IOException("No vector chart grid found; scanned PDFs are not supported yet");
        if(targetW<1){targetW=0;for(Block b:blocks)targetW=Math.max(targetW,b.w);targetH=blocks.stream().mapToInt(b->b.h).sum();}
        if(targetW>1000||targetH>1000)throw new IOException("Pattern is larger than 1000 x 1000");
        String[] merged=new String[targetW*targetH];int ox=0,oy=0,rowH=0;
        for(Block b:blocks){if(ox>0&&ox+b.w>targetW){ox=0;oy+=rowH;rowH=0;}if(oy>=targetH)break;for(int y=0;y<b.h&&oy+y<targetH;y++)for(int x=0;x<b.w&&ox+x<targetW;x++){String s=b.cells[y*b.w+x];if(s!=null)merged[(oy+y)*targetW+ox+x]=s;}ox+=b.w;rowH=Math.max(rowH,b.h);}
        LinkedHashMap<String,Integer> symbols=new LinkedHashMap<>();for(String s:merged)if(s!=null&&!symbols.containsKey(s))symbols.put(s,symbols.size());
        if(symbols.size()<2||symbols.size()>256)throw new IOException("Invalid symbol count: "+symbols.size());
        int[] colors=new int[symbols.size()],cells=new int[merged.length];Arrays.fill(cells,-1);String[] labels=new String[symbols.size()];
        for(Map.Entry<String,Integer> e:symbols.entrySet()){int i=e.getValue();ColorStat stat=sampled.get(e.getKey());colors[i]=stat==null?PALETTE[i%PALETTE.length]:stat.color(PALETTE[i%PALETTE.length]);labels[i]="PDF symbol "+e.getKey();}
        for(int i=0;i<merged.length;i++)if(merged[i]!=null)cells[i]=symbols.get(merged[i]);
        String name=filename.replaceFirst("(?i)\\.pdf$","");Pattern out=new Pattern(name,targetW,targetH,colors,cells);out.labels=labels;return out;
    }
    static Block block(Page page){
        TreeMap<Integer,ArrayList<G>> rows=new TreeMap<>();for(G g:page.glyphs){if(g.s.length()!=1||Character.isDigit(g.s.charAt(0)))continue;int key=Math.round(g.y*2);rows.computeIfAbsent(key,k->new ArrayList<>()).add(g);}
        ArrayList<ArrayList<G>> good=new ArrayList<>();for(ArrayList<G> r:rows.values()){r.sort(Comparator.comparingDouble(a->a.x));if(r.size()>=15)good.add(r);}if(good.size()<10)return null;
        int typical=(int)Math.round(good.stream().mapToInt(List::size).average().orElse(0));if(typical<15)return null;
        ArrayList<ArrayList<G>> chart=new ArrayList<>();for(ArrayList<G> r:good)if(r.size()>=typical*.65&&r.size()<=typical*1.35)chart.add(r);if(chart.size()<10)return null;
        ArrayList<Float> diffs=new ArrayList<>();for(ArrayList<G> r:chart)for(int i=1;i<r.size();i++){float d=r.get(i).x-r.get(i-1).x;if(d>1&&d<30)diffs.add(d);}if(diffs.isEmpty())return null;Collections.sort(diffs);float step=diffs.get(diffs.size()/2);
        float minX=Float.MAX_VALUE;for(ArrayList<G> r:chart)minX=Math.min(minX,r.get(0).x);int w=0;for(ArrayList<G> r:chart)for(G g:r)w=Math.max(w,Math.round((g.x-minX)/step)+1);if(w<15||w>250)return null;
        ArrayList<Float> ydiffs=new ArrayList<>();for(int i=1;i<chart.size();i++){float d=chart.get(i).get(0).y-chart.get(i-1).get(0).y;if(d>1&&d<30)ydiffs.add(d);}Collections.sort(ydiffs);float ystep=ydiffs.isEmpty()?step:ydiffs.get(ydiffs.size()/2);
        float minY=Float.MAX_VALUE,maxY=-Float.MAX_VALUE;for(ArrayList<G> row:chart){float y=row.get(0).y;minY=Math.min(minY,y);maxY=Math.max(maxY,y);}int h=Math.round((maxY-minY)/ystep)+1;if(h<10||h>300)return null;
        String[] cells=new String[w*h];for(ArrayList<G> row:chart){int y=Math.round((row.get(0).y-minY)/ystep);for(G g:row){int x=Math.round((g.x-minX)/step);if(x>=0&&x<w&&y>=0&&y<h)cells[y*w+x]=g.s;}}return new Block(w,h,cells,chart,step);
    }
    static void sampleColors(Block block,Bitmap image,HashMap<String,ColorStat> out){
        float scale=image.getWidth()/595f;ArrayList<Float> gaps=new ArrayList<>();for(int i=1;i<block.rows.size();i++){float d=block.rows.get(i).get(0).y-block.rows.get(i-1).get(0).y;if(d>1&&d<30)gaps.add(d);}Collections.sort(gaps);float sy=gaps.isEmpty()?block.step:gaps.get(gaps.size()/2);
        float[] offsets={-.34f,.34f};
        for(ArrayList<G> row:block.rows)for(G g:row){ColorStat stat=out.computeIfAbsent(g.s,k->new ColorStat());float cx=g.x+block.step*.25f,cy=g.y-sy*.35f;for(float dx:offsets)for(float dy:offsets){int x=Math.max(0,Math.min(image.getWidth()-1,Math.round((cx+dx*block.step)*scale))),y=Math.max(0,Math.min(image.getHeight()-1,Math.round((cy+dy*sy)*scale)));stat.add(image.getPixel(x,y));}}
    }
}


