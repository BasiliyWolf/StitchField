package ru.stitchfield.app;

import android.graphics.Bitmap;
import org.json.*;
import java.util.*;

final class Pattern {
    static final String SYMBOLS = "●■▲◆✚✖○□△◇＋×123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    String id, name;
    int w,h;
    int[] colors, cells; String[] labels;
    BitSet done = new BitSet();
    Pattern(String name,int w,int h,int[] colors,int[] cells) {
        this.id=UUID.randomUUID().toString(); this.name=name; this.w=w; this.h=h;
        this.colors=colors; this.cells=cells; this.labels=new String[colors.length]; Arrays.fill(labels,"");
    }
    int active(){int n=0;for(int c:cells)if(c>=0)n++;return n;}
    int completed(){return done.cardinality();}
    String symbol(int i){return i<SYMBOLS.length()?SYMBOLS.substring(i,i+1):String.valueOf(i+1);}
    int count(int i, boolean completed){int n=0;for(int k=0;k<cells.length;k++)if(cells[k]==i&&(!completed||done.get(k)))n++;return n;}
    JSONObject json() throws JSONException {
        JSONObject o=new JSONObject();
        o.put("format","stitchfield-1");o.put("id",id);o.put("name",name);o.put("width",w);o.put("height",h);
        JSONArray a=new JSONArray(), b=new JSONArray(), d=new JSONArray();
        for(int c:colors)a.put(String.format(Locale.ROOT,"#%06X",c&0xffffff));
        for(int c:cells)b.put(c);
        for(int k=done.nextSetBit(0);k>=0;k=done.nextSetBit(k+1))d.put(k);
        JSONArray names=new JSONArray(); for(String label:labels)names.put(label); o.put("labels",names); o.put("colors",a);o.put("cells",b);o.put("done",d);return o;
    }
    static Pattern parse(JSONObject o) throws JSONException {
        if(!"stitchfield-1".equals(o.optString("format")))throw new JSONException("Неизвестный формат схемы");
        int w=o.getInt("width"),h=o.getInt("height");
        if(w<1||h<1||w>1000||h>1000)throw new JSONException("Допустимый размер от 1 до 1000 клеток");
        JSONArray a=o.getJSONArray("colors"), b=o.getJSONArray("cells");
        if(a.length()<1||a.length()>256||b.length()!=w*h)throw new JSONException("Некорректная палитра или сетка");
        int[] cols=new int[a.length()],cells=new int[b.length()];
        for(int i=0;i<cols.length;i++) {
            String s=a.getString(i);
            if(!s.matches("#[0-9a-fA-F]{6}"))throw new JSONException("Некорректный цвет");
            cols[i]=(int)(0xff000000L|Long.parseLong(s.substring(1),16));
        }
        for(int i=0;i<cells.length;i++){cells[i]=b.getInt(i);if(cells[i]<-1||cells[i]>=cols.length)throw new JSONException("Некорректный индекс цвета");}
        Pattern p=new Pattern(o.optString("name","Схема"),w,h,cols,cells);
        JSONArray names=o.optJSONArray("labels"); if(names!=null)for(int i=0;i<Math.min(names.length(),cols.length);i++)p.labels[i]=names.optString(i,""); String id=o.optString("id");if(id.matches("[a-zA-Z0-9-]{1,64}"))p.id=id;
        JSONArray d=o.optJSONArray("done");
        if(d!=null)for(int i=0;i<d.length();i++){int j=d.getInt(i);if(j>=0&&j<cells.length&&cells[j]>=0)p.done.set(j);}
        return p;
    }
    static Pattern demo() {
        int w=58,h=46;
        int[] c={0xff27534d,0xff4f8373,0xff9db5a0,0xffb36a46,0xffd69d59,0xffe3c28b,0xff644136};
        int[] rows=new int[w*h];Arrays.fill(rows,-1);
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            double dx=(x-28.5)/21,dy=(y-22.5)/17;
            if(dx*dx+dy*dy<0.96 && dx*dx+dy*dy>0.78)rows[y*w+x]=1;
            if(y>=23&&y<38&&Math.abs(x-29+(y-23)/5)<1.4)rows[y*w+x]=0;
            for(int k=0;k<4;k++){
                double xx=x-(k%2==0?22:35),yy=y-(17+k*4);
                if((xx*xx)/16+(yy*yy)/6<1)rows[y*w+x]=k%2==0?2:1;
            }
            for(int k=0;k<6;k++){
                double ang=k*Math.PI/3,xx=x-(29+7*Math.cos(ang)),yy=y-(17+7*Math.sin(ang));
                if(xx*xx+yy*yy<20)rows[y*w+x]=(xx*xx+yy*yy<6)?5:4;
            }
            if((x-29)*(x-29)+(y-17)*(y-17)<16)rows[y*w+x]=3;
            if((x-29)*(x-29)+(y-17)*(y-17)<4)rows[y*w+x]=6;
        }
        return new Pattern("Лесной цветок",w,h,c,rows);
    }
    static Pattern fromBitmap(String name,Bitmap image,int max){
        double ratio=Math.min(1.0,max/(double)Math.max(image.getWidth(),image.getHeight()));
        int w=Math.max(1,(int)Math.round(image.getWidth()*ratio)),h=Math.max(1,(int)Math.round(image.getHeight()*ratio));
        Bitmap b=Bitmap.createScaledBitmap(image,w,h,true);
        int[] palette={0xff171a1b,0xff514840,0xff88786c,0xffc8b9ac,0xfff7f1e7,0xffa32035,0xffdb674f,0xfff0a09d,0xfff1ca77,0xffcc9137,0xff9a6538,0xff3f5137,0xff567955,0xff8da976,0xffbfd3a7,0xff24515e,0xff4e8499,0xff9ac4d5,0xff3c3d73,0xff7863a6,0xffb39bd1,0xff8b415f,0xffb36b87,0xffe2b2c2};
        int[] cells=new int[w*h];
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int p=b.getPixel(x,y),best=-1;long dist=Long.MAX_VALUE;
            if((p>>>24)>=96)for(int i=0;i<palette.length;i++){
                int q=palette[i],r=((p>>16)&255)-((q>>16)&255),g=((p>>8)&255)-((q>>8)&255),bl=(p&255)-(q&255);
                long n=2L*r*r+4L*g*g+3L*bl*bl;if(n<dist){dist=n;best=i;}
            }
            cells[y*w+x]=best;
        }
        if(b!=image)b.recycle();
        return new Pattern(name,w,h,palette,cells);
    }
}
