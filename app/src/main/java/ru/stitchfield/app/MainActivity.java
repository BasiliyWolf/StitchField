package ru.stitchfield.app;

import android.app.*;
import android.os.Bundle;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.provider.DocumentsContract;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class MainActivity extends Activity {
    static final int BG=0xfff6f1e8,INK=0xff243c35,GREEN=0xff2a665b,SOFT=0xffe5ece3,WHITE=0xfffffdf8,MUTED=0xff68776d;
    static final int OPEN=10,EXPORT=11,SCAN_FOLDER=12,SAGA_KEY=13;
    Uri pendingSaga;
    final ArrayList<Pattern> patterns=new ArrayList<>();
    Pattern current; GridView grid; LinearLayout root,palette; TextView progress;
    int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle b){super.onCreate(b);load();if(patterns.isEmpty()){Pattern demo=Pattern.demo();patterns.add(demo);save(demo);}library();}
    File storage(){File f=new File(getFilesDir(),"patterns");f.mkdirs();return f;}
    void load(){
        File[] files=storage().listFiles((d,n)->n.endsWith(".json"));
        if(files==null)return;
        for(File f:files)try(InputStream is=new FileInputStream(f)){patterns.add(Pattern.parse(new JSONObject(new String(read(is,24*1024*1024),StandardCharsets.UTF_8))));}catch(Exception ignored){}
        patterns.sort(Comparator.comparing(p->p.name.toLowerCase(Locale.ROOT)));
    }
    void save(Pattern p){
        File dst=new File(storage(),p.id+".json"),tmp=new File(storage(),p.id+".tmp");
        try(FileOutputStream out=new FileOutputStream(tmp)){out.write(p.json().toString().getBytes(StandardCharsets.UTF_8));out.getFD().sync();}
        catch(Exception e){toast("Не удалось сохранить прогресс: "+e.getMessage());return;}
        if(!tmp.renameTo(dst))toast("Не удалось обновить файл");
    }
    static byte[] read(InputStream in,int max) throws IOException {
        if(in==null)throw new IOException("Файл не найден");
        ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
        while((n=in.read(buf))!=-1){if(b.size()+n>max)throw new IOException("Файл слишком большой");b.write(buf,0,n);}return b.toByteArray();
    }
    GradientDrawable bg(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);l.setOrientation(LinearLayout.HORIZONTAL);return l;}
    TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(null,Typeface.BOLD);return t;}
    TextView chip(String s,boolean active,Runnable onClick){
        TextView t=text(s,13,active?WHITE:INK,true);t.setGravity(Gravity.CENTER);
        t.setBackground(bg(active?GREEN:SOFT,10));t.setPadding(dp(12),dp(9),dp(12),dp(9));
        t.setMinHeight(dp(42));t.setOnClickListener(v->onClick.run());return t;
    }
    void pad(LinearLayout l,int x,int y){l.setPadding(dp(x),dp(y),dp(x),dp(y));}
    void base(){root=col();root.setBackgroundColor(BG);setContentView(root);}
    void gap(LinearLayout l,int height){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(height)));}
    void library(){
        if(current!=null)save(current);current=null;grid=null;base();
        LinearLayout head=col();pad(head,20,15);head.addView(text("StitchField",30,INK,true));head.addView(text("Мои схемы",16,MUTED,false));gap(head,14);
        head.addView(chip("＋  Импортировать схему",true,this::pick));root.addView(head);
        LinearLayout scanBar=row();pad(scanBar,20,0);scanBar.addView(chip("⌕  Автопоиск схем",false,this::pickScanFolder),new LinearLayout.LayoutParams(-1,-2));root.addView(scanBar);
        ScrollView scroll=new ScrollView(this);LinearLayout items=col();pad(items,16,6);scroll.addView(items);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        for(Pattern p:patterns){
            LinearLayout card=row();pad(card,12,12);card.setBackground(bg(WHITE,16));
            ImageView im=new ImageView(this);im.setImageBitmap(preview(p));im.setScaleType(ImageView.ScaleType.FIT_CENTER);im.setBackground(bg(SOFT,10));card.addView(im,new LinearLayout.LayoutParams(dp(90),dp(90)));
            LinearLayout desc=col();desc.setPadding(dp(14),0,0,0);
            desc.addView(text(p.name,17,INK,true));gap(desc,5);desc.addView(text(p.w+" × "+p.h+" клеток",13,MUTED,false));gap(desc,8);
            desc.addView(text(percent(p)+"%  •  "+p.completed()+" / "+p.active(),13,GREEN,true));
            ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);bar.setProgress(percent(p));desc.addView(bar);
            card.addView(desc,new LinearLayout.LayoutParams(0,-2,1));card.setOnClickListener(v->editor(p));
            card.setOnLongClickListener(v->{new AlertDialog.Builder(this).setTitle(p.name).setItems(new String[]{"Переименовать","Удалить"},(d,i)->{if(i==0)rename(p);else delete(p);}).show();return true;});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);items.addView(card,lp);
        }
        TextView foot=text("Нажмите на схему, чтобы продолжить вышивку",12,MUTED,false);foot.setGravity(Gravity.CENTER);foot.setPadding(dp(12),dp(8),dp(12),dp(12));root.addView(foot);
    }
    Bitmap preview(Pattern p){
        Bitmap b=Bitmap.createBitmap(p.w,p.h,Bitmap.Config.ARGB_8888);int[] pixels=new int[p.cells.length];
        for(int i=0;i<pixels.length;i++)pixels[i]=p.cells[i]<0?WHITE:p.colors[p.cells[i]];
        b.setPixels(pixels,0,p.w,0,0,p.w,p.h);
        if(!p.elements.isEmpty()){
            Canvas c=new Canvas(b);Paint paint=new Paint();
            for(Pattern.Element e:p.elements){paint.setColor(p.colors[e.color]);paint.setStrokeWidth(.6f);if(e.line())c.drawLine(e.x,e.y,e.x2,e.y2,paint);else c.drawRect(e.x,e.y,e.x+e.size(),e.y+e.size(),paint);}
        }
        return b;
    }
    int percent(Pattern p){int n=p.active();return n==0?0:(int)(p.completed()*100L/n);}
    void rename(Pattern p){
        EditText e=new EditText(this);e.setSingleLine(true);e.setText(p.name);new AlertDialog.Builder(this).setTitle("Название схемы").setView(e).setPositiveButton("Сохранить",(d,w)->{String s=e.getText().toString().trim();if(!s.isEmpty()){p.name=s;save(p);library();}}).setNegativeButton("Отмена",null).show();
    }
    void delete(Pattern p){new AlertDialog.Builder(this).setTitle("Удалить схему?").setMessage("Будут удалены схема и её прогресс.").setPositiveButton("Удалить",(d,w)->{if(new File(storage(),p.id+".json").delete()){patterns.remove(p);library();}else toast("Не удалось удалить схему");}).setNegativeButton("Отмена",null).show();}
    void setProgress(){if(current!=null&&progress!=null)progress.setText(percent(current)+"%  ·  "+current.completed()+" / "+current.active()+" стежков");}
    void editor(Pattern p){
        current=p;
        FrameLayout screen=new FrameLayout(this);screen.setBackgroundColor(BG);setContentView(screen);
        root=col();root.setBackgroundColor(BG);screen.addView(root,new FrameLayout.LayoutParams(-1,-1));

        LinearLayout head=row();pad(head,10,8);
        head.addView(chip("‹",false,this::library));
        LinearLayout caption=col();caption.setPadding(dp(10),0,dp(6),0);
        TextView title=text(p.name,17,INK,true);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);caption.addView(title);
        progress=text("",12,GREEN,true);caption.addView(progress);setProgress();head.addView(caption,new LinearLayout.LayoutParams(0,-2,1));
        TextView pan=chip("✋",false,()->{});head.addView(pan);
        head.addView(chip("⋯",false,this::actions));root.addView(head);

        grid=new GridView(this,p,()->{setProgress();scheduleSave();});grid.mode=1;
        root.addView(grid,new LinearLayout.LayoutParams(-1,0,1));

        LinearLayout controls=row();pad(controls,8,4);
        controls.addView(chip("−",false,()->grid.magnify(.8f)));
        controls.addView(chip("＋",false,()->grid.magnify(1.25f)));
        controls.addView(chip("Вписать",false,grid::fit));
        TextView display=chip("Цвет",false,()->{});display.setOnClickListener(v->{grid.display=1-grid.display;display.setText(grid.display==0?"Цвет":"Знаки");grid.invalidate();});controls.addView(display,new LinearLayout.LayoutParams(0,-2,1));
        controls.addView(chip("↶",false,grid::undo));root.addView(controls);

        HorizontalScrollView hs=new HorizontalScrollView(this);hs.setHorizontalScrollBarEnabled(false);hs.setBackgroundColor(WHITE);
        palette=row();pad(palette,8,7);hs.addView(palette);root.addView(hs);

        TextView stitch=chip("✚  Вышивать",true,()->{});stitch.setTextSize(15);stitch.setElevation(dp(10));stitch.setPadding(dp(18),dp(13),dp(18),dp(13));
        FrameLayout.LayoutParams floating=new FrameLayout.LayoutParams(-2,-2,Gravity.END|Gravity.BOTTOM);floating.setMargins(dp(14),dp(14),dp(14),dp(116));screen.addView(stitch,floating);
        stitch.setOnClickListener(v->{
            if(grid.mode==1){grid.mode=2;stitch.setText("−  Снять");stitch.setBackground(bg(0xffa74d49,18));}
            else{grid.mode=1;stitch.setText("✚  Вышивать");stitch.setBackground(bg(GREEN,18));}
        });
        pan.setOnClickListener(v->{grid.mode=0;stitch.setText("✚  Вышивать");stitch.setBackground(bg(SOFT,18));stitch.setTextColor(INK);});
        stitch.setOnLongClickListener(v->{grid.mode=1;stitch.setText("✚  Вышивать");stitch.setBackground(bg(GREEN,18));stitch.setTextColor(WHITE);return true;});
        refreshPalette();
    }
    void refreshPalette(){
        palette.removeAllViews();palette.addView(chip("Все",grid.filter<0,()->{grid.filter=-1;grid.invalidate();refreshPalette();}));
        Pattern p=current;
        for(int i=0;i<p.colors.length;i++){
            if(p.count(i,false)==0)continue;
            final int idx=i;TextView s=text(p.symbol(i)+"\n"+(p.count(i,false)-p.count(i,true)),13,GridView.contrast(p.colors[i]),true);
            s.setGravity(Gravity.CENTER);GradientDrawable g=bg(p.colors[i],10);g.setStroke(dp(grid.filter==i?3:1),grid.filter==i?GREEN:0x307a7d70);s.setBackground(g);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(55),dp(50));lp.setMargins(dp(5),0,0,0);palette.addView(s,lp);
            s.setOnClickListener(v->{grid.filter=grid.filter==idx?-1:idx;grid.invalidate();refreshPalette();}); s.setOnLongClickListener(v->{new AlertDialog.Builder(this).setTitle(p.symbol(idx)+"  "+p.labels[idx]).setMessage(String.format(Locale.ROOT,"#%06X  ·  %d / %d",p.colors[idx]&0xffffff,p.count(idx,true),p.count(idx,false))).setPositiveButton("OK",null).show();return true;});
        }
    }
    final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
    Runnable pending;
    void scheduleSave(){
        if(pending!=null)handler.removeCallbacks(pending);
        Pattern p=current;
        pending=()->{save(p);if(current==p&&palette!=null)refreshPalette();pending=null;};
        handler.postDelayed(pending,350);
    }
    void actions(){new AlertDialog.Builder(this).setTitle(current.name).setItems(new String[]{"Экспорт проекта с прогрессом","Сбросить прогресс"},(d,i)->{if(i==0)export();else new AlertDialog.Builder(this).setTitle("Сбросить все отметки?").setPositiveButton("Сбросить",(a,b)->{grid.snapshot();current.done.clear();grid.invalidate();setProgress();scheduleSave();}).setNegativeButton("Отмена",null).show();}).show();}
    void importSaga(Uri uri){
        File keyFile=new File(getFilesDir(),"saga-local.key");
        if(!keyFile.isFile()){
            pendingSaga=uri;
            new AlertDialog.Builder(this).setTitle("Поддержка SAGA").setMessage("Один раз выберите saga-compatibility.key. Он останется только внутри приложения.")
                .setPositiveButton("Выбрать ключ",(d,w)->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,SAGA_KEY);})
                .setNegativeButton("Отмена",null).show();return;
        }
        ProgressDialog dialog=ProgressDialog.show(this,"Импорт SAGA","Чтение оригинальной схемы…",true,false);
        new Thread(()->{try{
            byte[] key;try(InputStream in=new FileInputStream(keyFile)){key=read(in,48);}
            List<Pattern> loaded;try(InputStream in=getContentResolver().openInputStream(uri)){loaded=SagaReader.read(in,name(uri),key);}
            runOnUiThread(()->{dialog.dismiss();for(Pattern p:loaded){patterns.add(p);save(p);}editor(loaded.get(0));});
        }catch(Exception e){runOnUiThread(()->{dialog.dismiss();toast("Ошибка SAGA: "+e.getMessage());});}}).start();
    }
    void pickScanFolder(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        startActivityForResult(i,SCAN_FOLDER);
    }
    boolean supportedName(String name){
        String n=name.toLowerCase(Locale.ROOT);
        return n.endsWith(".saga")||n.endsWith(".oxs")||n.endsWith(".json")||n.endsWith(".stitchfield");
    }
    void collectDocuments(Uri tree,String parent,int depth,ArrayList<Uri> uris,ArrayList<String> names)throws Exception{
        if(depth>16||uris.size()>=500)return;
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,parent);
        String[] columns={DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE};
        try(Cursor cursor=getContentResolver().query(children,columns,null,null,null)){
            if(cursor==null)return;
            while(cursor.moveToNext()&&uris.size()<500){
                String id=cursor.getString(0),title=cursor.getString(1),type=cursor.getString(2);
                if(DocumentsContract.Document.MIME_TYPE_DIR.equals(type))collectDocuments(tree,id,depth+1,uris,names);
                else if(title!=null&&supportedName(title)){uris.add(DocumentsContract.buildDocumentUriUsingTree(tree,id));names.add(title);}
            }
        }
    }
    void scanFolder(Uri tree){
        ProgressDialog dialog=ProgressDialog.show(this,"Автопоиск","Поиск поддерживаемых схем…",true,false);
        new Thread(()->{
            ArrayList<Uri> uris=new ArrayList<>();ArrayList<String> names=new ArrayList<>();String error=null;
            try{collectDocuments(tree,DocumentsContract.getTreeDocumentId(tree),0,uris,names);}catch(Exception e){error=e.getMessage();}
            final String failure=error;
            runOnUiThread(()->{
                dialog.dismiss();
                if(failure!=null){toast("Ошибка поиска: "+failure);return;}
                if(uris.isEmpty()){toast("Поддерживаемые схемы не найдены");return;}
                new AlertDialog.Builder(this).setTitle("Найдено схем: "+uris.size()).setItems(names.toArray(new String[0]),(d,which)->{
                    Intent selected=new Intent().setData(uris.get(which));onActivityResult(OPEN,RESULT_OK,selected);
                }).setNegativeButton("Закрыть",null).show();
            });
        }).start();
    }
    void importPdf(Uri uri,String filename){
        ProgressDialog dialog=ProgressDialog.show(this,"Импорт PDF","Распознавание сетки и символов…",true,false);
        new Thread(()->{try{
            Pattern p;try(InputStream in=getContentResolver().openInputStream(uri)){p=PdfPatternReader.read(this,in,filename);}
            runOnUiThread(()->{dialog.dismiss();patterns.add(p);save(p);editor(p);});
        }catch(Exception e){runOnUiThread(()->{dialog.dismiss();toast("Ошибка PDF: "+e.getMessage());});}}).start();
    }
    void pick(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,OPEN);}
    String name(Uri u){try(Cursor c=getContentResolver().query(u,null,null,null,null)){if(c!=null&&c.moveToFirst()){int i=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(i>=0)return c.getString(i);}}catch(Exception ignored){}return "Схема";}
    void export(){Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/json");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,current.name+".stitchfield.json");startActivityForResult(i,EXPORT);}
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri uri=data.getData();
        if(request==SAGA_KEY){
            try(InputStream in=getContentResolver().openInputStream(uri);FileOutputStream out=new FileOutputStream(new File(getFilesDir(),"saga-local.key"))){
                byte[] key=read(in,48);if(key.length!=48)throw new IOException("Некорректная длина ключа");out.write(key);out.getFD().sync();
                Uri original=pendingSaga;pendingSaga=null;if(original!=null)importSaga(original);
            }catch(Exception e){toast("Ошибка ключа: "+e.getMessage());}
            return;
        }
        if(request==SCAN_FOLDER){
            try{getContentResolver().takePersistableUriPermission(uri,data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
            scanFolder(uri);return;
        }
        if(request==EXPORT&&current!=null){try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("Файл недоступен");out.write(current.json().toString().getBytes(StandardCharsets.UTF_8));toast("Проект сохранён");}catch(Exception e){toast("Ошибка экспорта: "+e.getMessage());}return;}
        if(request!=OPEN)return;
        String n=name(uri),lower=n.toLowerCase(Locale.ROOT);
        if(lower.endsWith(".saga")){importSaga(uri);return;}
        if(lower.endsWith(".pdf")){importPdf(uri,n);return;}
        if(lower.endsWith(".xsd")||lower.endsWith(".pat")){toast("Импорт этого формата ещё не реализован");return;}
        try{
            Pattern p;
            if(lower.endsWith(".oxs")){ try(InputStream in=getContentResolver().openInputStream(uri)){p=OxsReader.read(in,n);} }else if(lower.endsWith(".json")||lower.endsWith(".stitchfield")){
                try(InputStream in=getContentResolver().openInputStream(uri)){p=Pattern.parse(new JSONObject(new String(read(in,24*1024*1024),StandardCharsets.UTF_8)));}
                p.id=UUID.randomUUID().toString();
            }else{
                BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
                try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,o);}
                if(o.outWidth<1||o.outHeight<1)throw new IOException("Выберите JSON StitchField или изображение");
                o.inJustDecodeBounds=false;o.inSampleSize=1;
                while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>1000)o.inSampleSize*=2;
                Bitmap b;try(InputStream in=getContentResolver().openInputStream(uri)){b=BitmapFactory.decodeStream(in,null,o);}
                if(b==null)throw new IOException("Не удалось открыть изображение");
                p=Pattern.fromBitmap(n.replaceFirst("\\.[^.]+$",""),b,120);b.recycle();
            }
            patterns.add(p);save(p);editor(p);
        }catch(Exception e){toast("Ошибка импорта: "+e.getMessage());}
    }
    @Override protected void onPause(){super.onPause();if(current!=null)save(current);}
    @Override public void onBackPressed(){if(current!=null)library();else super.onBackPressed();}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
}

