package ru.stitchfield.app;

import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import java.io.*;
import java.util.*;

final class OxsReader {
    static String attr(XmlPullParser p,String name){return p.getAttributeValue(null,name);}
    static int integer(XmlPullParser p,String name)throws IOException{
        try{return Integer.parseInt(attr(p,name));}catch(Exception e){throw new IOException("Некорректное поле OXS: "+name);}
    }
    static Pattern read(InputStream in,String fallback)throws Exception{
        XmlPullParser p=Xml.newPullParser();
        p.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
        p.setInput(in,null);
        Map<Integer,Integer> index=new LinkedHashMap<>();
        ArrayList<Integer> palette=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();
        int w=0,h=0,unsupported=0;int[] cells=null;String title=fallback;BitSet done=new BitSet();boolean root=false;
        for(int type=p.getEventType();type!=XmlPullParser.END_DOCUMENT;type=p.next()){
            if(type!=XmlPullParser.START_TAG)continue;
            String tag=p.getName();
            if("chart".equals(tag)){root=true;}
            else if("properties".equals(tag)){
                if(cells!=null)throw new IOException("Повторный блок properties");
                w=integer(p,"chartwidth");h=integer(p,"chartheight");
                if(w<1||h<1||w>1000||h>1000)throw new IOException("Размер OXS вне диапазона 1–1000");
                cells=new int[w*h];Arrays.fill(cells,-1);
                String name=attr(p,"charttitle");if(name!=null&&!name.trim().isEmpty())title=name;
            }else if("palette_item".equals(tag)){
                int id=integer(p,"index");if(id==0)continue;
                String rgb=attr(p,"color");if(rgb==null)throw new IOException("Нет RGB в палитре");
                if(rgb.startsWith("#"))rgb=rgb.substring(1);
                if(!rgb.matches("[0-9a-fA-F]{6}")||palette.size()>=256||id<1||index.containsKey(id))throw new IOException("Некорректная палитра OXS");
                index.put(id,palette.size());palette.add((int)(0xff000000L|Long.parseLong(rgb,16)));
                String code=attr(p,"number"),name=attr(p,"name");
                labels.add((code==null?"":code)+(name==null?"":" "+name));
            }else if("stitch".equals(tag)){
                if(cells==null)throw new IOException("Нет размеров OXS");
                int x=integer(p,"x"),y=integer(p,"y"),id=integer(p,"palindex");
                if(x<0||y<0||x>=w||y>=h)throw new IOException("Координаты стежка вне схемы");
                if(id==0)continue;Integer color=index.get(id);if(color==null)throw new IOException("Стежок с неизвестным цветом");
                int k=y*w+x;
                if(cells[k]!=-1)throw new IOException("Многослойная схема пока не поддерживается");
                cells[k]=color;if("true".equalsIgnoreCase(attr(p,"marked")))done.set(k);
            }else if("partstitch".equals(tag)||"backstitch".equals(tag)||"ornament".equals(tag)||"knot".equals(tag)||"bead".equals(tag)||"blend".equals(tag)){
                unsupported++;
            }
        }
        if(!root||cells==null||palette.isEmpty())throw new IOException("Не удалось прочитать OXS");
        if(unsupported>0)throw new IOException("В схеме есть специальные стежки или смешанные нити ("+unsupported+"). Импорт отменён, чтобы не потерять данные.");
        int[] colors=new int[palette.size()];for(int i=0;i<colors.length;i++)colors[i]=palette.get(i);
        Pattern pattern=new Pattern(title,w,h,colors,cells);pattern.labels=labels.toArray(new String[0]);pattern.done=done;return pattern;
    }
}
