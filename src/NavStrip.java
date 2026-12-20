package de.schleimos.tv;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import java.io.InputStream;
import org.json.JSONArray;
import org.json.JSONException;

/** Shared navigation icons, labels and moving selection. */
final class NavStrip {
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final ColorFilter dark=new LightingColorFilter(0xff707070,0);
    private final RectF[] cells=new RectF[5];
    private final Rect[] icons=new Rect[5];
    private final String[] labels=new String[5];
    private final float[] textX=new float[5];
    private float measuredWidth,baseline;
    private final RectF box=new RectF(),icon=new RectF(),origin=new RectF();
    private final Path clip=new Path();
    private Bitmap sprite;
    private int size,index;
    private long began,lastMove;
    private boolean motion,contrast;
    private String previous;

    NavStrip(){
        ink.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        for(int i=0;i<5;i++){cells[i]=new RectF();icons[i]=new Rect();}
    }

    int bind(Context context,String data,int selected,boolean glide,boolean highContrast){
        if(data==null||data.length()>2048)return 0;
        if(!data.equals(previous)){
            previous=null;
            measuredWidth=0;
            try{
                JSONArray items=new JSONArray(data);
                size=items.length();
                if(size<4||size>5)return 0;
                for(int i=0;i<size;i++){
                    JSONArray item=items.getJSONArray(i);
                    float x=(float)item.getDouble(0),y=(float)item.getDouble(1);
                    float w=(float)item.getDouble(2),h=(float)item.getDouble(3);
                    int slot=item.getInt(5);
                    if(w<=0||h<=0||slot<0||slot>7)return 0;
                    cells[i].set(x,y,x+w,y+h);
                    labels[i]=item.getString(4);
                    int l=slot%4*64,t=slot/4*64;
                    icons[i].set(l,t,l+64,t+64);
                }
                previous=data;
            }catch(JSONException bad){return 0;}
        }
        if(sprite==null)try(InputStream in=context.getAssets().open("navigation-ice.png")){
            sprite=BitmapFactory.decodeStream(in);
        }catch(java.io.IOException missing){/* Text labels remain usable. */}
        motion=glide;contrast=highContrast;index=selected;began=lastMove=0;
        return selected>=0&&selected<size?size:0;
    }

    void motion(boolean enabled){
        motion=enabled;
        if(!enabled)began=lastMove=0;
    }
    void move(int next){
        long now=SystemClock.uptimeMillis();
        update(now);
        origin.set(box);
        began=motion&&Math.abs(next-index)==1&&now-lastMove>=88?now:0;
        lastMove=now;
        index=next;
    }
    private void update(long now){
        RectF target=cells[index];
        if(began==0||now-began>=75){box.set(target);began=0;return;}
        float p=(now-began+5)/80f;
        float q=(1-p)*(1-p)*(1-p);
        box.set(target.left+(origin.left-target.left)*q,target.top,
            target.right+(origin.right-target.right)*q,target.bottom);
    }
    void idle(Canvas canvas,float width){
        ink.setTextSize(.0132f*width);
        content(canvas,width,false);
    }
    boolean draw(Canvas canvas,float width,boolean pressed){
        update(SystemClock.uptimeMillis());
        box.set(box.left*width,box.top*width,box.right*width,box.bottom*width);
        box.inset(-box.width()*.0125f,-box.height()*.0125f);
        ink.setColor(pressed||contrast?Color.WHITE:0xd9ffffff);
        if(pressed&&motion)box.inset(box.width()*.025f,box.height()*.04f);
        canvas.drawRoundRect(box,box.height()/2,box.height()/2,ink);
        ink.setTextSize(.0132f*width);
        content(canvas,width,false);
        clip.rewind();
        clip.addRoundRect(box,box.height()/2,box.height()/2,Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        content(canvas,width,true);
        canvas.restore();
        return began!=0;
    }
    private void content(Canvas canvas,float width,boolean focused){
        if(width!=measuredWidth){
            measuredWidth=width;
            baseline=-(ink.ascent()+ink.descent())/2;
            for(int i=0;i<size;i++)
                textX[i]=cells[i].centerX()*width-(ink.measureText(labels[i])+.0268f*width)/2;
        }
        for(int i=0;i<size;i++){
            RectF cell=cells[i];
            if(focused&&(box.left>cell.right*width||box.right<cell.left*width))continue;
            float cy=cell.centerY()*width;
            float x=textX[i];
            if(sprite!=null){
                icon.set(x,cy-.0106f*width,x+.0212f*width,cy+.0106f*width);
                ink.setColor(Color.WHITE);
                if(focused)ink.setColorFilter(dark);
                canvas.drawBitmap(sprite,icons[i],icon,ink);
                if(focused)ink.setColorFilter(null);
            }
            ink.setColor(focused?0xff101116:Color.WHITE);
            canvas.drawText(labels[i],x+.0268f*width,cy+baseline,ink);
        }
    }
}
