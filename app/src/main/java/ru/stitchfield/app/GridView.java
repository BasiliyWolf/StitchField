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
    boolean initialized=false, moved=false, multi=false, editing=false;
    Runnable onEdit;
    GridView(Context c,Pattern p,Runnable onEdit) {
        super(c);pattern=p;this.onEdit=onEdit;setBackgroundColor(0xffeee9dd);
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
        paint.setStyle(Paint.Style.FILL);paint.setColor(0xfffffdf7);
        c.drawRect(ox,oy,ox+pattern.w*cell,oy+pattern.h*cell,paint);
        for(int y=y0;y<y1;y++)for(int x=x0;x<x1;x++){
            int k=y*pattern.w+x,i=pattern.cells[k];if(i<0)continue;
            float l=ox+x*cell,t=oy+y*cell,r=l+cell,b=t+cell;
            boolean done=pattern.done.get(k),muted=filter>=0&&i!=filter;
            int color=pattern.colors[i];
            paint.setColor(done?0xffe0e3dc:muted?0xfff4f1e9:display==1?0xfffcfaf4:color);
            c.drawRect(l,t,r,b,paint);
            if(cell>=12&&!muted){
                paint.setColor(done?0xff6c8b7d:display==1?0xff252d29:contrast(color));
                paint.setTextSize(cell*.57f);paint.setTextAlign(Paint.Align.CENTER);
                c.drawText(done?"✓":pattern.symbol(i),(l+r)/2,(t+b)/2-(paint.ascent()+paint.descent())/2,paint);
            }
        }
        if(cell>=5){
            paint.setStrokeWidth(1);
            for(int x=x0;x<=x1;x++){paint.setColor(x%10==0?0xff8e938a:0x446a7268);float px=ox+x*cell;c.drawLine(px,oy+y0*cell,px,oy+y1*cell,paint);}
            for(int y=y0;y<=y1;y++){paint.setColor(y%10==0?0xff8e938a:0x446a7268);float py=oy+y*cell;c.drawLine(ox+x0*cell,py,ox+x1*cell,py,paint);}
        }
    }
    static int contrast(int color){return ((color>>16&255)*299+(color>>8&255)*587+(color&255)*114)>140000?0xff242b27:0xfffaf7ee;}
    void editAt(float xx,float yy){
        int x=(int)Math.floor((xx-ox)/cell),y=(int)Math.floor((yy-oy)/cell);
        if(x<0||y<0||x>=pattern.w||y>=pattern.h)return;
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
