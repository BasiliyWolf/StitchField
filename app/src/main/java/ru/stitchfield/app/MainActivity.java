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
    static int BG,INK,GREEN,SOFT,WHITE,MUTED;
    boolean dark;
    static final int OPEN=10,EXPORT=11,SCAN_FOLDER=12,SAGA_KEY=13,EXPORT_LOG=14,EXPORT_OXS=15,EXPORT_XSD=16;
    File pendingLog;
    Uri pendingSaga;String pendingExportFormat;
    final ArrayList<Pattern> patterns=new ArrayList<>();
    final ArrayList<View> libraryCards=new ArrayList<>();
    Pattern current; GridView grid; LinearLayout root,palette; HorizontalScrollView paletteBar; TextView progress;
    int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle b){int tm=getSharedPreferences("ui",MODE_PRIVATE).getInt("theme",0);boolean sd=(getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;setTheme(tm==2||(tm==0&&sd)?R.style.AppThemeDark:R.style.AppTheme);super.onCreate(b);applyThemeColors();load();if(patterns.isEmpty()){Pattern demo=Pattern.demo();patterns.add(demo);save(demo);}library();if(Intent.ACTION_VIEW.equals(getIntent().getAction())&&getIntent().getData()!=null)handler.post(()->openExternal(getIntent().getData()));}
    void applyThemeColors(){
        int mode=getSharedPreferences("ui",MODE_PRIVATE).getInt("theme",0);
        boolean systemDark=(getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;
        dark=mode==2||(mode==0&&systemDark);
        BG=dark?0xff111815:0xfff7f4ec;INK=dark?0xffe5eee9:0xff183c33;GREEN=dark?0xff73d5bf:0xff146b5b;
        SOFT=dark?0xff27332f:0xffe5eee9;WHITE=dark?0xff1b2421:0xfffffdf8;MUTED=dark?0xffa8b8b1:0xff697a73;
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }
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
    ImageButton iconButton(int icon,String description,Runnable action){
        ImageButton b=new ImageButton(this);b.setImageResource(icon);b.setColorFilter(INK);b.setContentDescription(description);b.setBackground(bg(SOFT,14));b.setPadding(dp(12),dp(12),dp(12),dp(12));b.setOnClickListener(v->action.run());return b;
    }
    void pad(LinearLayout l,int x,int y){l.setPadding(dp(x),dp(y),dp(x),dp(y));}
    void base(){root=col();root.setBackgroundColor(BG);setContentView(root);}
    void gap(LinearLayout l,int height){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(height)));}
    void library(){
        if(current!=null)save(current);current=null;grid=null;base();
        libraryCards.clear();
        LinearLayout head=col();pad(head,20,15);
        LinearLayout titles=col();titles.addView(text("StitchField",30,INK,true));titles.addView(text("Мои схемы",16,MUTED,false));head.addView(titles);gap(head,12);
        EditText search=new EditText(this);search.setSingleLine(true);search.setHint("Найти вышивку");search.setTextSize(15);search.setTextColor(INK);search.setHintTextColor(MUTED);search.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_search,0,0,0);search.setCompoundDrawablePadding(dp(10));search.setPadding(dp(14),0,dp(14),0);search.setBackground(bg(WHITE,14));head.addView(search,new LinearLayout.LayoutParams(-1,dp(48)));gap(head,10);
        root.addView(head);
        ScrollView scroll=new ScrollView(this);LinearLayout items=col();pad(items,16,6);scroll.addView(items);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        for(Pattern p:patterns){
            LinearLayout card=row();pad(card,12,12);card.setBackground(bg(WHITE,16));
            ImageView im=new ImageView(this);im.setImageBitmap(preview(p));im.setScaleType(ImageView.ScaleType.FIT_CENTER);im.setBackground(bg(SOFT,10));card.addView(im,new LinearLayout.LayoutParams(dp(90),dp(90)));
            LinearLayout desc=col();desc.setPadding(dp(14),0,0,0);
            desc.addView(text(p.name,17,INK,true));gap(desc,5);desc.addView(text(p.w+" × "+p.h+" клеток",13,MUTED,false));gap(desc,8);
            desc.addView(text(percent(p)+"%  •  "+p.completed()+" / "+p.active(),13,GREEN,true));
            ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);bar.setProgress(percent(p));desc.addView(bar);
            card.addView(desc,new LinearLayout.LayoutParams(0,-2,1));ImageButton remove=iconButton(R.drawable.ic_delete,"Удалить "+p.name,()->delete(p));remove.setBackgroundColor(Color.TRANSPARENT);remove.setColorFilter(MUTED);card.addView(remove,new LinearLayout.LayoutParams(dp(44),dp(44)));card.setOnClickListener(v->editor(p));
            card.setTag(p.name.toLowerCase(Locale.ROOT));libraryCards.add(card);
            card.setOnLongClickListener(v->{new AlertDialog.Builder(this).setTitle(p.name).setItems(new String[]{"Переименовать","Удалить"},(d,i)->{if(i==0)rename(p);else delete(p);}).show();return true;});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);items.addView(card,lp);
        }
        search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int b,int c){}public void onTextChanged(CharSequence s,int a,int b,int c){String q=s.toString().trim().toLowerCase(Locale.ROOT);for(View v:libraryCards)v.setVisibility(q.isEmpty()||String.valueOf(v.getTag()).contains(q)?View.VISIBLE:View.GONE);}public void afterTextChanged(android.text.Editable e){}});
        LinearLayout nav=row();nav.setBackground(bg(WHITE,18));nav.setPadding(dp(8),dp(6),dp(8),dp(6));
        nav.addView(navItem(R.drawable.ic_library,"Схемы",true,this::library),new LinearLayout.LayoutParams(0,dp(58),1));
        nav.addView(navItem(R.drawable.ic_add,"Импорт",false,this::showImportMenu),new LinearLayout.LayoutParams(0,dp(58),1));
        nav.addView(navItem(R.drawable.ic_settings,"Настройки",false,this::settings),new LinearLayout.LayoutParams(0,dp(58),1));root.addView(nav);
    }
    void showImportMenu(){
        new AlertDialog.Builder(this).setTitle("Добавить схему").setItems(new String[]{"Выбрать файл","Автопоиск в папке"},(d,which)->{if(which==0)pick();else pickScanFolder();}).setNegativeButton("Отмена",null).show();
    }
    View navItem(int icon,String label,boolean active,Runnable action){
        LinearLayout box=col();box.setGravity(Gravity.CENTER);ImageView image=new ImageView(this);image.setImageResource(icon);image.setColorFilter(active?GREEN:MUTED);box.addView(image,new LinearLayout.LayoutParams(dp(24),dp(24)));TextView caption=text(label,12,active?GREEN:MUTED,active);caption.setGravity(Gravity.CENTER);box.addView(caption);box.setContentDescription(label);box.setOnClickListener(v->action.run());return box;
    }
    void settings(){
        base();LinearLayout head=row();pad(head,14,12);head.addView(chip("‹",false,this::library));TextView title=text("Настройки",24,INK,true);title.setPadding(dp(12),0,0,0);head.addView(title);root.addView(head);
        ScrollView scroll=new ScrollView(this);LinearLayout body=col();pad(body,20,12);scroll.addView(body);
        body.addView(text("Внешний вид",14,GREEN,true));gap(body,8);
        Switch centers=new Switch(this);centers.setText("Красные центровочные линии");centers.setTextColor(INK);centers.setTextSize(15);centers.setPadding(dp(14),dp(10),dp(14),dp(10));centers.setBackground(bg(WHITE,12));centers.setChecked(getSharedPreferences("ui",MODE_PRIVATE).getBoolean("center_lines",false));centers.setOnCheckedChangeListener((v,on)->getSharedPreferences("ui",MODE_PRIVATE).edit().putBoolean("center_lines",on).apply());body.addView(centers,new LinearLayout.LayoutParams(-1,-2));gap(body,10);
        TextView resetPanel=chip("Сбросить положение панели режимов",false,()->{getSharedPreferences("ui",MODE_PRIVATE).edit().remove("tool_x").remove("tool_y").apply();toast("Положение панели сброшено");});body.addView(resetPanel,new LinearLayout.LayoutParams(-1,-2));gap(body,10);
        TextView assoc=chip("Ассоциации файлов",false,this::associationSettings);assoc.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_library,0,0,0);assoc.setCompoundDrawablePadding(dp(8));body.addView(assoc,new LinearLayout.LayoutParams(-1,-2));gap(body,10);
        TextView formats=text("Открывать через StitchField: SAGA, XSD, OXS, StitchField JSON и PDF",14,MUTED,false);formats.setPadding(dp(8),0,dp(8),0);body.addView(formats);gap(body,18);
        TextView theme=chip("Тема оформления",false,this::chooseTheme);theme.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_theme,0,0,0);theme.setCompoundDrawablePadding(dp(8));body.addView(theme,new LinearLayout.LayoutParams(-1,-2));gap(body,18);
        body.addView(text("О приложении",14,GREEN,true));gap(body,8);LinearLayout info=col();pad(info,14,14);info.setBackground(bg(WHITE,12));info.addView(text("StitchField 0.7.3",16,INK,true));info.addView(text("Android 11+\nАвтор: BasiliyWolf",14,MUTED,false));gap(info,8);info.addView(chip("GitHub проекта",false,()->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/BasiliyWolf/StitchField")))));body.addView(info,new LinearLayout.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    }
    void chooseTheme(){
        int selected=getSharedPreferences("ui",MODE_PRIVATE).getInt("theme",0);
        new AlertDialog.Builder(this).setTitle("Тема оформления").setSingleChoiceItems(new String[]{"Системная","Светлая","Тёмная"},selected,(d,which)->{
            getSharedPreferences("ui",MODE_PRIVATE).edit().putInt("theme",which).apply();d.dismiss();recreate();
        }).setNegativeButton("Отмена",null).show();
    }
    void associationSettings(){
        try{Intent i=new Intent("android.settings.APP_OPEN_BY_DEFAULT_SETTINGS",Uri.parse("package:"+getPackageName()));startActivity(i);}
        catch(Exception e){startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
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
        head.addView(iconButton(R.drawable.ic_back,"Назад",this::library),new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout caption=col();caption.setPadding(dp(10),0,dp(6),0);
        TextView title=text(p.name,17,INK,true);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);caption.addView(title);
        progress=text("",12,GREEN,true);caption.addView(progress);setProgress();head.addView(caption,new LinearLayout.LayoutParams(0,-2,1));
        ImageButton full=iconButton(R.drawable.ic_fullscreen,"Полный экран",()->{});head.addView(full,new LinearLayout.LayoutParams(dp(48),dp(48)));
        head.addView(iconButton(R.drawable.ic_more,"Меню",this::workspaceActions),new LinearLayout.LayoutParams(dp(48),dp(48)));root.addView(head);

        grid=new GridView(this,p,()->{setProgress();scheduleSave();});grid.mode=1;
        root.addView(grid,new LinearLayout.LayoutParams(-1,0,1));

        LinearLayout controls=row();pad(controls,8,4);
        controls.addView(chip("−",false,()->grid.magnify(.8f)));
        controls.addView(chip("＋",false,()->grid.magnify(1.25f)));
        controls.addView(chip("⛶  Вписать",false,grid::fit));
        TextView display=chip("◉  Цвет",false,()->{});display.setOnClickListener(v->{grid.display=1-grid.display;display.setText(grid.display==0?"◉  Цвет":"✣  Знаки");grid.invalidate();});controls.addView(display,new LinearLayout.LayoutParams(0,-2,1));
        controls.addView(iconButton(R.drawable.ic_undo,"Отменить",grid::undo),new LinearLayout.LayoutParams(dp(48),dp(48)));root.addView(controls);

        paletteBar=new HorizontalScrollView(this);paletteBar.setHorizontalScrollBarEnabled(false);paletteBar.setBackgroundColor(WHITE);
        palette=row();pad(palette,8,7);paletteBar.addView(palette);root.addView(paletteBar);
        LinearLayout modes=row();modes.setElevation(dp(12));modes.setBackground(bg(WHITE,22));pad(modes,4,4);
        TextView moveMode=chip("✋",false,()->{}),sewMode=chip("＋ Шить",false,()->{}),eraseMode=chip("− Стереть",false,()->{});moveMode.setTag(0);sewMode.setTag(1);eraseMode.setTag(2);modes.addView(moveMode);modes.addView(sewMode);modes.addView(eraseMode);
        android.content.SharedPreferences ui=getSharedPreferences("ui",MODE_PRIVATE);FrameLayout.LayoutParams floating=new FrameLayout.LayoutParams(-2,dp(56));floating.leftMargin=ui.getInt("tool_x",dp(16));floating.topMargin=ui.getInt("tool_y",dp(110));screen.addView(modes,floating);
        final Runnable[] showMode=new Runnable[1];showMode[0]=()->{TextView[] buttons={moveMode,sewMode,eraseMode};for(int i=0;i<buttons.length;i++){boolean active=grid.mode==i;buttons[i].setBackground(bg(active?GREEN:SOFT,16));buttons[i].setTextColor(active?WHITE:INK);}};showMode[0].run();
        final float[] drag=new float[5];View.OnTouchListener modeTouch=(v,e)->{if(e.getAction()==MotionEvent.ACTION_DOWN){drag[0]=e.getRawX();drag[1]=e.getRawY();drag[2]=modes.getX();drag[3]=modes.getY();drag[4]=0;return true;}if(e.getAction()==MotionEvent.ACTION_MOVE){float dx=e.getRawX()-drag[0],dy=e.getRawY()-drag[1];if(Math.abs(dx)+Math.abs(dy)>dp(5))drag[4]=1;modes.setX(Math.max(0,Math.min(screen.getWidth()-modes.getWidth(),drag[2]+dx)));modes.setY(Math.max(0,Math.min(screen.getHeight()-modes.getHeight(),drag[3]+dy)));return true;}if(e.getAction()==MotionEvent.ACTION_UP){if(drag[4]==0&&v.getTag() instanceof Integer){grid.mode=(Integer)v.getTag();showMode[0].run();}ui.edit().putInt("tool_x",(int)modes.getX()).putInt("tool_y",(int)modes.getY()).apply();return true;}return false;};
        modes.setOnTouchListener(modeTouch);moveMode.setOnTouchListener(modeTouch);sewMode.setOnTouchListener(modeTouch);eraseMode.setOnTouchListener(modeTouch);
        TextView paletteToggle=chip("🎨 Цвета",true,()->paletteBar.setVisibility(paletteBar.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));paletteToggle.setVisibility(View.GONE);FrameLayout.LayoutParams paletteFloat=new FrameLayout.LayoutParams(-2,dp(52),Gravity.END|Gravity.BOTTOM);paletteFloat.setMargins(dp(12),dp(12),dp(12),dp(18));screen.addView(paletteToggle,paletteFloat);
        TextView exitFull=chip("⛶ Выйти",false,()->{});exitFull.setVisibility(View.GONE);exitFull.setElevation(dp(12));FrameLayout.LayoutParams exitFloat=new FrameLayout.LayoutParams(-2,dp(48),Gravity.END|Gravity.TOP);exitFloat.setMargins(dp(12),dp(12),dp(12),dp(12));screen.addView(exitFull,exitFloat);
        final boolean[] fullscreen={false};full.setOnClickListener(v->{fullscreen[0]=!fullscreen[0];head.setVisibility(fullscreen[0]?View.GONE:View.VISIBLE);controls.setVisibility(fullscreen[0]?View.GONE:View.VISIBLE);paletteBar.setVisibility(fullscreen[0]?View.GONE:View.VISIBLE);paletteToggle.setVisibility(fullscreen[0]?View.VISIBLE:View.GONE);exitFull.setVisibility(fullscreen[0]?View.VISIBLE:View.GONE);getWindow().getDecorView().setSystemUiVisibility(fullscreen[0]?(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY):(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));});exitFull.setOnClickListener(v->full.performClick());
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
    void workspaceActions(){
        ArrayList<String> items=new ArrayList<>();items.add("Экспорт проекта с прогрессом");if("pdf".equals(current.sourceFormat))items.add("Сохранить PDF-схему как XSD или OXS");items.add("Сбросить прогресс");
        new AlertDialog.Builder(this).setTitle(current.name).setItems(items.toArray(new String[0]),(d,i)->{String choice=items.get(i);if(choice.startsWith("Экспорт"))export();else if(choice.startsWith("Сохранить"))choosePatternExport();else new AlertDialog.Builder(this).setTitle("Сбросить все отметки?").setPositiveButton("Сбросить",(a,b)->{grid.snapshot();current.done.clear();grid.invalidate();setProgress();scheduleSave();}).setNegativeButton("Отмена",null).show();}).show();
    }
    void choosePatternExport(){new AlertDialog.Builder(this).setTitle("Формат схемы").setItems(new String[]{"XSD — Pattern Maker","OXS — открытый формат"},(d,i)->{pendingExportFormat=i==0?"xsd":"oxs";Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.setType("application/octet-stream");intent.addCategory(Intent.CATEGORY_OPENABLE);intent.putExtra(Intent.EXTRA_TITLE,current.name+"."+pendingExportFormat);startActivityForResult(intent,i==0?EXPORT_XSD:EXPORT_OXS);}).setNegativeButton("Отмена",null).show();}
    void writePatternExport(Uri uri,boolean xsd){try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("Файл недоступен");if(xsd)PatternExporter.xsd(current,out);else PatternExporter.oxs(current,out);toast("Схема и прогресс сохранены");}catch(Exception e){reportError("Ошибка сохранения "+(xsd?"XSD":"OXS"),e);}}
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
        ProgressDialog dialog=ProgressDialog.show(this,"Импорт SAGA","Чтение оригинальной схемы…",true,false);
        new Thread(()->{try{
            byte[] key="i0dLlD2bl3432rMboA6YbTOYiKWtc31n00RWpTlqTYwxMKRU".getBytes(StandardCharsets.US_ASCII);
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
        return n.endsWith(".saga")||n.endsWith(".oxs")||n.endsWith(".oxs.xml")||n.endsWith(".xsd")||n.endsWith(".json")||n.endsWith(".stitchfield")||n.endsWith(".pdf");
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
        ProgressDialog dialog=ProgressDialog.show(this,"Автопоиск","Поиск и добавление схем…",true,false);
        new Thread(()->{
            ArrayList<Uri> uris=new ArrayList<>();ArrayList<String> names=new ArrayList<>();String error=null;
            try{collectDocuments(tree,DocumentsContract.getTreeDocumentId(tree),0,uris,names);}catch(Exception e){error=e.getMessage();}
            ArrayList<Pattern> imported=new ArrayList<>();int failed=0;
            if(error==null)for(int i=0;i<uris.size();i++)try{
                Uri uri=uris.get(i);String n=names.get(i),lower=n.toLowerCase(Locale.ROOT);
                if(lower.endsWith(".saga")){
                    byte[] key="i0dLlD2bl3432rMboA6YbTOYiKWtc31n00RWpTlqTYwxMKRU".getBytes(StandardCharsets.US_ASCII);
                    try(InputStream in=getContentResolver().openInputStream(uri)){imported.addAll(SagaReader.read(in,n,key));}
                }else if(lower.endsWith(".oxs")||lower.endsWith(".oxs.xml")){
                    try(InputStream in=getContentResolver().openInputStream(uri)){imported.add(OxsReader.read(in,n));}
                }else if(lower.endsWith(".xsd")){
                    try(InputStream in=getContentResolver().openInputStream(uri)){imported.add(XsdReader.read(in,n));}
                }else if(lower.endsWith(".pdf")){
                    try(InputStream in=getContentResolver().openInputStream(uri)){imported.add(PdfPatternReader.read(this,in,n));}
                }else{
                    try(InputStream in=getContentResolver().openInputStream(uri)){Pattern p=Pattern.parse(new JSONObject(new String(read(in,24*1024*1024),StandardCharsets.UTF_8)));p.id=UUID.randomUUID().toString();imported.add(p);}
                }
            }catch(Exception ignored){failed++;}
            final String failure=error;
            final int errors=failed;
            runOnUiThread(()->{
                dialog.dismiss();
                if(failure!=null){toast("Ошибка поиска: "+failure);return;}
                if(uris.isEmpty()){toast("Поддерживаемые схемы не найдены");return;}
                for(Pattern p:imported){patterns.add(p);save(p);}
                library();toast("Добавлено схем: "+imported.size()+(errors>0?" · ошибок: "+errors:""));
            });
        }).start();
    }
    void openExternal(Uri uri){
        String n=name(uri),lower=n.toLowerCase(Locale.ROOT);
        if(lower.endsWith(".saga")){importSaga(uri);return;}
        if(lower.endsWith(".pdf")){importPdf(uri,n);return;}
        Intent data=new Intent().setData(uri);onActivityResult(OPEN,RESULT_OK,data);
    }
    void importPdf(Uri uri,String filename){
        ProgressDialog dialog=ProgressDialog.show(this,"Импорт PDF","Распознавание сетки и символов…",true,false);
        new Thread(()->{try{
            Pattern p;try(InputStream in=getContentResolver().openInputStream(uri)){p=PdfPatternReader.read(this,in,filename);}
            runOnUiThread(()->{dialog.dismiss();p.sourceFormat="pdf";patterns.add(p);save(p);editor(p);});
        }catch(Exception e){runOnUiThread(()->{dialog.dismiss();reportError("Ошибка распознавания PDF",e);});}}).start();
    }
    void reportError(String title,Throwable error){
        try{
            File dir=new File(getFilesDir(),"logs");dir.mkdirs();pendingLog=new File(dir,"stitchfield-"+System.currentTimeMillis()+".log");
            try(PrintWriter w=new PrintWriter(new OutputStreamWriter(new FileOutputStream(pendingLog),StandardCharsets.UTF_8))){
                w.println("StitchField 0.7.3");w.println("Android "+android.os.Build.VERSION.RELEASE+" (API "+android.os.Build.VERSION.SDK_INT+")");
                w.println("Device: "+android.os.Build.MANUFACTURER+" "+android.os.Build.MODEL);w.println();error.printStackTrace(w);
            }
        }catch(Exception ignored){pendingLog=null;}
        new AlertDialog.Builder(this).setTitle(title).setMessage(error.getMessage()==null?error.getClass().getSimpleName():error.getMessage())
            .setPositiveButton("Сохранить LOG",(d,w)->saveLog()).setNegativeButton("Закрыть",null).show();
    }
    void saveLog(){
        if(pendingLog==null){toast("LOG создать не удалось");return;}
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("text/plain");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,pendingLog.getName());startActivityForResult(i,EXPORT_LOG);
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
        if(request==EXPORT_LOG&&pendingLog!=null){
            try(InputStream in=new FileInputStream(pendingLog);OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("Файл недоступен");byte[] b=new byte[8192];for(int n;(n=in.read(b))>0;)out.write(b,0,n);toast("LOG сохранён");}
            catch(Exception e){toast("Ошибка сохранения LOG: "+e.getMessage());}return;
        }
        if((request==EXPORT_XSD||request==EXPORT_OXS)&&current!=null){writePatternExport(uri,request==EXPORT_XSD);return;}
        if(request==EXPORT&&current!=null){try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("Файл недоступен");out.write(current.json().toString().getBytes(StandardCharsets.UTF_8));toast("Проект сохранён");}catch(Exception e){toast("Ошибка экспорта: "+e.getMessage());}return;}
        if(request!=OPEN)return;
        String n=name(uri),lower=n.toLowerCase(Locale.ROOT);
        if(lower.endsWith(".saga")){importSaga(uri);return;}
        if(lower.endsWith(".pdf")){importPdf(uri,n);return;}
        if(lower.endsWith(".pat")){toast("Импорт PAT ещё не реализован");return;}
        try{
            Pattern p;
            if(lower.endsWith(".oxs")||lower.endsWith(".oxs.xml")){ try(InputStream in=getContentResolver().openInputStream(uri)){p=OxsReader.read(in,n);} }else if(lower.endsWith(".xsd")){try(InputStream in=getContentResolver().openInputStream(uri)){p=XsdReader.read(in,n);}}else if(lower.endsWith(".json")||lower.endsWith(".stitchfield")){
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
        }catch(Exception e){reportError("Ошибка импорта "+n,e);}
    }
    @Override protected void onPause(){super.onPause();if(current!=null)save(current);}
    @Override public void onBackPressed(){if(current!=null)library();else super.onBackPressed();}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
}


