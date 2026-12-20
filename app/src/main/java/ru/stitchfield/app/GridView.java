package ru.stitchfield.app;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.*;

final class GridView extends View {
    final Pattern pattern;
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    final ScaleGestureDetector zoom;
    final ArrayDeque<BitSet> history=new ArrayDeque<>();
    float cell=18,ox=24,oy=24,lastX,lastY;
    int mode=0, filter=-1, display=0; // 0 move, 1 mark, 2 erase
    final Bitmap overview;
    final String[] symbols;
    final boolean dark;
    boolean initialized=false, moved=false, multi=false, editing=false, centerLines=false;
    Runnable onEdit;
    static final int TILE=8;
    final HashMap<Integer,int[]> index=new HashMap<>();
    int tileColumns;
    void indexElements(){
        tileColumns=(pattern.w+TILE-1)/TILE;
        HashMap<Integer,ArrayList<Integer>> building=new HashMap<>();
        for(int i=0;i<pattern.elements.size();i++){
            Pattern.Element e=pattern.elements.get(i);
            int l=Math.max(0,(int)Math.floor(Math.min(e.x,e.x2)-1)/TILE),r=Math.min(tileColumns-1,(int)Math.ceil(Math.max(e.x,e.x2)+1)/TILE);
            int rows=(pattern.h+TILE-1)/TILE;
            int t=Math.max(0,(int)Math.floor(Math.min(e.y,e.y2)-1)/TILE),b=Math.min(rows-1,(int)Math.ceil(Math.max(e.y,e.y2)+1)/TILE);
            for(int yy=t;yy<=b;yy++)for(int xx=l;xx<=r;xx++)building.computeIfAbsent(yy*tileColumns+xx,k->new ArrayList<>()).add(i);
        }
        for(Map.Entry<Integer,ArrayList<Integer>> entry:building.entrySet()){
            ArrayList<Integer> src=entry.getValue();int[] values=new int[src.size()];for(int i=0;i<values.length;i++)values[i]=src.get(i);index.put(entry.getKey(),values);
        }
    }
    BitSet visibleElements(int x0,int y0,int x1,int y1){
        BitSet visible=new BitSet(pattern.elements.size());
        int tx0=Math.max(0,x0/TILE),ty0=Math.max(0,y0/TILE),tx1=Math.min(tileColumns-1,x1/TILE),ty1=Math.min((pattern.h-1)/TILE,y1/TILE);
        for(int ty=ty0;ty<=ty1;ty++)for(int tx=tx0;tx<=tx1;tx++){
            int[] values=index.get(ty*tileColumns+tx);if(values!=null)for(int value:values)visible.set(value);
        }
        return visible;
    }
    GridView(Context c,Pattern p,Runnable onEdit) {
        super(c);pattern=p;this.onEdit=onEdit;int tm=c.getSharedPreferences("ui",Context.MODE_PRIVATE).getInt("theme",0);boolean sd=(c.getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;dark=tm==2||(tm==0&&sd);centerLines=c.getSharedPreferences("ui",Context.MODE_PRIVATE).getBoolean("center_lines",false);indexElements();setBackgroundColor(dark?0xff111815:0xffeee9dd);setLayerType(View.LAYER_TYPE_HARDWARE,null);
        symbols=new String[p.colors.length];for(int i=0;i<symbols.length;i++)symbols[i]=p.symbol(i);
        overview=Bitmap.createBitmap(p.w,p.h,Bitmap.Config.ARGB_8888);int[] px=new int[p.cells.length];
        for(int i=0;i<px.length;i++)px[i]=p.cells[i]<0?(dark?0xff1b2421:0xfffffdf7):p.colors[p.cells[i]];overview.setPixels(px,0,p.w,0,0,p.w,p.h);
        if(!p.elements.isEmpty()){Canvas oc=new Canvas(overview);Paint op=new Paint();for(Pattern.Element e:p.elements){op.setColor(p.colors[e.color]);op.setStrokeWidth(.35f);if(e.line())oc.drawLine(e.x,e.y,e.x2,e.y2,op);else oc.drawRect(e.x,e.y,e.x+e.size(),e.y+e.size(),op);}}
        zoom=new ScaleGestureDetector(c,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector d){
                float prev=cell;cell=Math.max(3,Math.min(140,cell*d.getScaleFactor()));
                float s=cell/prev;ox=d.getFocusX()-(d.getFocusX()-ox)*s;oy=d.getFocusY()-(d.getFocusY()-oy)*s;
                invalidate();return true;
            }
        });
    }
    float fitCell(){return Math.max(3,Math.min((getWidth()-36f)/pattern.w,(getHeight()-36f)/pattern.h));}
    void fit(){cell=fitCell();ox=(getWidth()-cell*pattern.w)/2;oy=(getHeight()-cell*pattern.h)/2;invalidate();}
    void magnify(float s){float old=cell;cell=Math.max(3,Math.min(140,cell*s));float c=cell/old;ox=getWidth()/2f-(getWidth()/2f-ox)*c;oy=getHeight()/2f-(getHeight()/2f-oy)*c;invalidate();}
    @Override protected void onSizeChanged(int w,int h,int ow,int oh){if(!initialized){initialized=true;fit();}}
    void snapshot(){history.push((BitSet)pattern.done.clone());while(history.size()>50)history.removeLast();}
    void undo(){if(history.isEmpty())return;pattern.done=history.pop();onEdit.run();invalidate();}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        int x0=Math.max(0,(int)Math.floor(-ox/cell)),y0=Math.max(0,(int)Math.floor(-oy/cell));
        int x1=Math.min(pattern.w,(int)Math.ceil((getWidth()-ox)/cell)),y1=Math.min(pattern.h,(int)Math.ceil((getHeight()-oy)/cell));
        paint.setStyle(Paint.Style.FILL);paint.setColor(dark?0xff1b2421:0xfffffdf7);
        c.drawRect(ox,oy,ox+pattern.w*cell,oy+pattern.h*cell,paint);
        if(cell<5){
            paint.setFilterBitmap(false);c.drawBitmap(overview,null,new RectF(ox,oy,ox+pattern.w*cell,oy+pattern.h*cell),paint);
            return;
        }
        for(int y=y0;y<y1;y++)for(int x=x0;x<x1;x++){
            int k=y*pattern.w+x,i=pattern.cells[k];if(i<0)continue;
            float l=ox+x*cell,t=oy+y*cell,r=l+cell,b=t+cell;
            boolean done=pattern.done.get(k),muted=filter>=0&&i!=filter;
            int color=pattern.colors[i];
            paint.setColor(done?(dark?0xff31413b:0xffe0e3dc):muted?(dark?0xff202b27:0xfff4f1e9):display==1?(dark?0xff17201d:0xfffcfaf4):color);
            c.drawRect(l,t,r,b,paint);
            if(cell>=12&&!muted){
                paint.setColor(done?0xff6c8b7d:display==1?0xff252d29:contrast(color));
                paint.setTextSize(cell*.57f);paint.setTextAlign(Paint.Align.CENTER);
                c.drawText(done?"✓":symbols[i],(l+r)/2,(t+b)/2-(paint.ascent()+paint.descent())/2,paint);
            }
        }
        if(!pattern.elements.isEmpty()){
            BitSet visible=visibleElements(x0,y0,x1,y1);
            for(int pass=0;pass<2;pass++){
                for(int i=visible.nextSetBit(0);i>=0;i=visible.nextSetBit(i+1)){
                    Pattern.Element e=pattern.elements.get(i);
                    if(e.line()!=(pass==1))continue;
                    if(Math.max(e.x,e.x2)+1<x0||Math.min(e.x,e.x2)>x1||Math.max(e.y,e.y2)+1<y0||Math.min(e.y,e.y2)>y1)continue;
                    boolean complete=pattern.done.get(pattern.cells.length+i),muted=filter>=0&&e.color!=filter;
                    if(e.line()&&(muted||complete))paint.setColor(complete?0xffaebbb0:0x44727b71);
                    else paint.setColor(complete?0xffd7ddd2:muted?0xffe8e4d9:pattern.colors[e.color]);
                    float l=ox+e.x*cell,t=oy+e.y*cell,sz=e.size()*cell,r=l+sz,b=t+sz;
                    paint.setStrokeWidth(Math.max(1,cell*(e.line()?.14f:.2f)));paint.setStrokeCap(Paint.Cap.ROUND);
                    if(e.line()){
                        c.drawLine(l,t,ox+e.x2*cell,oy+e.y2*cell,paint);
                    }else if(e.type.equals("full_cross")&&display==0){
                        c.drawRect(l,t,r,b,paint);
                        if(cell>=12&&!muted){
                            paint.setColor(complete?0xff587a68:contrast(pattern.colors[e.color]));paint.setTextSize(cell*.55f);paint.setTextAlign(Paint.Align.CENTER);
                            c.drawText(complete?"✓":symbols[e.color],(l+r)/2,(t+b)/2-(paint.ascent()+paint.descent())/2,paint);
                        }
                    }else{
                        if(display==1&&!complete&&!muted){paint.setColor(0xff263d36);}
                        float inset=sz*.12f;
                        if(e.type.equals("half_cross_right"))c.drawLine(l+inset,b-inset,r-inset,t+inset,paint);
                        else if(e.type.equals("half_cross_left"))c.drawLine(l+inset,t+inset,r-inset,b-inset,paint);
                        else if(e.type.equals("french")||e.type.equals("bead"))c.drawCircle((l+r)/2,(t+b)/2,sz*.25f,paint);
                        else{c.drawLine(l+inset,t+inset,r-inset,b-inset,paint);c.drawLine(l+inset,b-inset,r-inset,t+inset,paint);}
                    }
                }
            }
        }
        if(cell>=5){
            paint.setStrokeWidth(1);
            for(int x=x0;x<=x1;x++){paint.setColor(x%10==0?0xff8e938a:0x446a7268);float px=ox+x*cell;c.drawLine(px,oy+y0*cell,px,oy+y1*cell,paint);}
            for(int y=y0;y<=y1;y++){paint.setColor(y%10==0?0xff8e938a:0x446a7268);float py=oy+y*cell;c.drawLine(ox+x0*cell,py,ox+x1*cell,py,paint);}
            if(centerLines){
                paint.setColor(0xffe53935);paint.setStrokeWidth(Math.max(2,cell*.08f));
                float cx=ox+pattern.w*cell/2f,cy=oy+pattern.h*cell/2f;
                c.drawLine(cx,oy+y0*cell,cx,oy+y1*cell,paint);c.drawLine(ox+x0*cell,cy,ox+x1*cell,cy,paint);
            }
        }
    }
    static int contrast(int color){return ((color>>16&255)*299+(color>>8&255)*587+(color&255)*114)>140000?0xff242b27:0xfffaf7ee;}
    void editAt(float xx,float yy){
        int x=(int)Math.floor((xx-ox)/cell),y=(int)Math.floor((yy-oy)/cell);
        if(x<0||y<0||x>=pattern.w||y>=pattern.h)return;
        if(!pattern.elements.isEmpty()){
            float tx=(xx-ox)/cell,ty=(yy-oy)/cell;
            int[] choices=index.get((y/TILE)*tileColumns+(x/TILE));if(choices==null)return;
            int best=-1;float distance=.8f;boolean value=mode==1;
            for(int n:choices){
                Pattern.Element e=pattern.elements.get(n);int k=pattern.cells.length+n;
                if((filter>=0&&e.color!=filter)||pattern.done.get(k)==value)continue;
                float ds=e.distance(tx,ty);if(ds<distance){distance=ds;best=k;}
            }
            if(best>=0){if(!editing){snapshot();editing=true;}pattern.done.set(best,value);invalidate();}return;
        }
        int k=y*pattern.w+x,i=pattern.cells[k];
        if(i<0||(filter>=0&&filter!=i))return;
        boolean value=mode==1;
        if(pattern.done.get(k)==value)return;
        if(!editing){snapshot();editing=true;}
        pattern.done.set(k,value);invalidate();
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        zoom.onTouchEvent(e);int a=e.getActionMasked();
        switch(a){
            case MotionEvent.ACTION_DOWN:
                lastX=e.getX();lastY=e.getY();moved=multi=editing=false;return true;
            case MotionEvent.ACTION_POINTER_DOWN: multi=true;return true;
            case MotionEvent.ACTION_MOVE:
                if(multi||zoom.isInProgress())return true;
                float x=e.getX(),y=e.getY();
                if(mode==0){ox+=x-lastX;oy+=y-lastY;invalidate();}
                else if(Math.abs(x-lastX)+Math.abs(y-lastY)>3){
                    float dx=x-lastX,dy=y-lastY;int n=Math.max(1,(int)Math.ceil(Math.hypot(dx,dy)/(Math.max(1,cell*.4))));
                    for(int k=0;k<=n;k++)editAt(lastX+dx*k/n,lastY+dy*k/n);
                }
                moved=true;lastX=x;lastY=y;return true;
            case MotionEvent.ACTION_UP:
                if(!multi&&mode!=0&&!moved)editAt(e.getX(),e.getY());
                if(editing)onEdit.run();performClick();return true;
            case MotionEvent.ACTION_CANCEL:if(editing)onEdit.run();return true;
            default:return true;
        }
    }
    @Override public boolean performClick(){super.performClick();return true;}
}
