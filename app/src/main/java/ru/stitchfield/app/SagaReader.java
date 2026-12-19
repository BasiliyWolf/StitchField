package ru.stitchfield.app;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import javax.crypto.Cipher;
import javax.crypto.spec.*;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

final class SagaReader {
    static final int LIMIT=32*1024*1024;
    static byte[] readKey(InputStream input) throws Exception {
        // Compatibility profile for the user-provided, locally selected legacy APK.
        // The repository contains no original key, fonts, APK or chart content.
        try(ZipInputStream z=new ZipInputStream(input)){
            for(ZipEntry e;(e=z.getNextEntry())!=null;){
                if(!e.getName().equals("lib/x86_64/libmain.so"))continue;
                MessageDigest md=MessageDigest.getInstance("SHA-256");
                byte[] key=new byte[48],buf=new byte[16384];long offset=0;int n;
                while((n=z.read(buf))!=-1){
                    if(offset+n>80*1024*1024L)throw new IOException("Слишком большой файл APK");
                    md.update(buf,0,n);
                    for(int i=0;i<48;i++){
                        long pos=i<32?0x1d9b71L+i*8+7:0x1d9c79L+(i-32)*5+4;
                        if(pos>=offset&&pos<offset+n)key[i]=buf[(int)(pos-offset)];
                    }
                    offset+=n;
                }
                byte[] hash=md.digest();StringBuilder hex=new StringBuilder();for(byte v:hash)hex.append(String.format(Locale.ROOT,"%02x",v&255));
                if(!hex.toString().equals("da9c48c0d5d18531e60d01f069ed18a08eca7b743146d7b4013b32670e92fa28"))throw new IOException("Версия исходного APK не поддерживается. Нужна версия 4.0.9.1 из предоставленного примера.");
                return key;
            }
        }
        throw new IOException("Совместимый модуль в APK не найден");
    }
    static byte[] readEntry(InputStream in,int max)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[16384];int n;
        while((n=in.read(b))!=-1){if(out.size()+n>max)throw new IOException("Слишком большой блок SAGA");out.write(b,0,n);}return out.toByteArray();
    }
    static byte[] decode(byte[] enc,byte[] key)throws Exception{
        if(key.length!=48)throw new IOException("Нет ключа совместимости");
        Cipher c=Cipher.getInstance("AES/CBC/PKCS5Padding");
        c.init(Cipher.DECRYPT_MODE,new SecretKeySpec(key,0,32,"AES"),new IvParameterSpec(key,32,16));
        return c.doFinal(Base64.getMimeDecoder().decode(enc));
    }
    static void xml(byte[] data,DefaultHandler handler)throws Exception{
        String s=new String(data,StandardCharsets.UTF_8).replace("\uFEFF","").replaceAll("<\\?xml[^?]*\\?>","").trim();
        if(s.contains("<!DOCTYPE")||s.contains("<!ENTITY"))throw new IOException("Недопустимый XML");
        SAXParserFactory f=SAXParserFactory.newInstance();f.setNamespaceAware(false);
        f.setFeature("http://xml.org/sax/features/external-general-entities",false);
        f.setFeature("http://xml.org/sax/features/external-parameter-entities",false);
        f.newSAXParser().parse(new ByteArrayInputStream(("<wrapper>"+s+"</wrapper>").getBytes(StandardCharsets.UTF_8)),handler);
    }
    static String a(Attributes a,String k){String s=a.getValue(k);return s==null?"":s;}
    static final class Meta extends DefaultHandler{
        final LinkedHashMap<String,Integer> ids=new LinkedHashMap<>();
        final ArrayList<Integer> colors=new ArrayList<>();final ArrayList<String> labels=new ArrayList<>();
        final ArrayList<String> hoops=new ArrayList<>();
        String title="",author="",uid=null;final ArrayList<Integer> blend=new ArrayList<>();final ArrayList<String> names=new ArrayList<>();
        boolean protectedFile=false;boolean hasSpecial=false;
        @Override public void startElement(String uri,String local,String tag,Attributes a)throws SAXException{
            try{
                if(tag.equals("hoops"))protectedFile=!a(a,"is_protected").equals("0");
                if(tag.equals("hoop")){
                    String n=a(a,"file").replace(".xml",".xpub");if(!n.matches("hoop_[0-9]+\\.xpub"))throw new IOException("Недопустимый файл пялец");
                    hoops.add(n);
                }
                if(tag.equals("license")){title=a(a,"chart_name");author=a(a,"copyright_designer_name");}
                if(tag.equals("special_stitch")||tag.equals("special_stitch_info")&&a.getLength()>0)hasSpecial=true;
                if(tag.equals("color")&&a.getValue("ColorUID")!=null){uid=a(a,"ColorUID");blend.clear();names.clear();}
                if(tag.equals("concrete_color")&&uid!=null){
                    String rgb=a(a,"RGB");if(!rgb.matches("[0-9A-Fa-f]{6}"))throw new IOException("Некорректный цвет SAGA");
                    blend.add(Integer.parseInt(rgb,16));names.add((a(a,"ColorPalette")+" "+a(a,"ColorId")+" "+a(a,"Name")).trim());
                }
            }catch(Exception ex){throw new SAXException(ex);}
        }
        @Override public void endElement(String uri,String local,String tag)throws SAXException{
            if(tag.equals("color")&&uid!=null){
                if(blend.isEmpty()||ids.size()>=256||ids.containsKey(uid))throw new SAXException("Некорректная палитра SAGA");
                int red=0,g=0,b=0;for(int c:blend){red+=c>>16&255;g+=c>>8&255;b+=c&255;}int n=blend.size();
                ids.put(uid,colors.size());colors.add(0xff000000|((red/n)<<16)|((g/n)<<8)|(b/n));labels.add(String.join(" + ",names));uid=null;
            }
        }
    }
    static final class Hoop extends DefaultHandler{
        final Meta m;int w,h;String lineColor="";
        final ArrayList<Pattern.Element> elements=new ArrayList<>();
        Hoop(Meta m){this.m=m;}
        float coordinate(Attributes a,String k)throws IOException{
            try{float v=Float.parseFloat(a(a,k));if(!Float.isFinite(v)||v<0||v>1000)throw new IOException("Координата вне схемы");return v;}catch(NumberFormatException e){throw new IOException("Некорректная координата");}
        }
        void add(String type,float x,float y,float x2,float y2,String uid)throws IOException{
            Integer c=m.ids.get(uid);if(c==null||w==0||h==0||x>w+1||x2>w+1||y>h+1||y2>h+1||elements.size()>=500000)throw new IOException("Некорректный стежок SAGA");
            elements.add(new Pattern.Element(type,x,y,x2,y2,c));
        }
        @Override public void startElement(String uri,String local,String tag,Attributes a)throws SAXException{
            try{
                if(tag.equals("Properties")){
                    w=Integer.parseInt(a(a,"size_x"));h=Integer.parseInt(a(a,"size_y"));
                    if(w<1||h<1||w>1000||h>1000)throw new IOException("Размер SAGA вне диапазона");
                }else if(tag.equals("Lines"))lineColor=a(a,"ColorUID");
                else if(tag.equals("line")){
                    String type=a(a,"type");if(!type.equals("back")&&!type.equals("straight"))throw new IOException("Неподдерживаемая линия: "+type);
                    add("line:"+type,coordinate(a,"start_x"),coordinate(a,"start_y"),coordinate(a,"end_x"),coordinate(a,"end_y"),lineColor);
                }else if(tag.equals("block")){
                    String type=a(a,"type");
                    if(!Arrays.asList("full_cross","half_cross_right","half_cross_left","pinch","three_quarters","quarter","french","bead").contains(type))
                        throw new IOException("Неподдерживаемый тип стежка: "+type);
                    float x=coordinate(a,"x"),y=coordinate(a,"y");add(type,x,y,x,y,a(a,"ColorUID"));
                }else if(!Arrays.asList("wrapper","blocks","Properties","Lines").contains(tag)){
                    throw new IOException("Неподдерживаемый блок схемы: "+tag);
                }
            }catch(Exception ex){throw new SAXException(ex);}
        }
    }
    static List<Pattern> read(InputStream input,String fallback,byte[] key)throws Exception{
        Map<String,byte[]> decoded=new HashMap<>();int total=0;
        try(ZipInputStream z=new ZipInputStream(input)){
            for(ZipEntry e;(e=z.getNextEntry())!=null;){
                String n=e.getName();
                if(n.equals("hoops.xpub")||n.matches("hoop_[0-9]+\\.xpub")){
                    if(decoded.containsKey(n))throw new IOException("Повторный блок SAGA");
                    byte[] d=decode(readEntry(z,LIMIT),key);total+=d.length;if(total>64*1024*1024)throw new IOException("Слишком большая схема SAGA");decoded.put(n,d);
                }
                z.closeEntry();
            }
        }
        if(!decoded.containsKey("hoops.xpub"))throw new IOException("Нет метаданных SAGA");
        Meta m=new Meta();xml(decoded.get("hoops.xpub"),m);
        if(m.protectedFile)throw new IOException("Защищённая схема: импорт не поддерживается");
        if(m.hasSpecial)throw new IOException("Нестандартные стежки пока не поддерживаются");
        if(m.ids.isEmpty()||m.hoops.isEmpty())throw new IOException("Пустая схема SAGA");
        int[] colors=new int[m.colors.size()];for(int i=0;i<colors.length;i++)colors[i]=m.colors.get(i);
        ArrayList<Pattern> result=new ArrayList<>();
        for(String n:m.hoops){
            if(!decoded.containsKey(n))throw new IOException("Отсутствует часть схемы");
            Hoop h=new Hoop(m);xml(decoded.get(n),h);if(h.elements.isEmpty())continue;
            int[] empty=new int[h.w*h.h];Arrays.fill(empty,-1);
            Pattern p=new Pattern(m.title.isEmpty()?fallback:m.title,h.w,h.h,colors,empty);
            p.labels=m.labels.toArray(new String[0]);p.elements.addAll(h.elements);result.add(p);
        }
        if(result.isEmpty())throw new IOException("Нет стежков в SAGA");
        if(result.size()>1)for(int i=0;i<result.size();i++)result.get(i).name+=" ("+(i+1)+")";
        return result;
    }
}
