package de.schleimos.tv;

import android.graphics.*;
import android.os.SystemClock;
import android.util.SparseArray;

/** UI-thread viewport. Absolute catalogue indices survive a row change. */
final class PosterGrid {
    private static final int COLS=5;
    private static final class Tile {
        final Bitmap image;
        final String title;
        Tile(Bitmap image,String title){this.image=image;this.title=title;}
    }
    private final PosterRow owner;
    private final SparseArray<Tile> tiles=new SparseArray<>(30);
    private final Paint fallback=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shade=new Paint();
    private int id,count,top,width,kind,visible=10;
    private boolean active,motion,measure;
    private long started,slide,lastMove;
    private float distance,duration=96f;
    // A travelling poster leaves its place in the grid empty until it lands.
    private int hidden=-1;
    void hide(int index){if(hidden!=index){hidden=index;owner.repaint();owner.refreshSelection();}}
    // Unselected cards step back slightly. Part of the recorded picture, not an extra layer.
    private boolean dim=true;
    void dim(boolean value){if(dim!=value){dim=value;owner.repaint();}}
    /** The next frame is the first one after another app was in front. */
    void returned(){
        if(!active)return;
        started=SystemClock.uptimeMillis();
        owner.repaint();
    }
    boolean ready(){
        if(id==0||count==0)return false;
        for(int i=top;i<Math.min(count,top+COLS);i++)if(!resident(i,true))return false;
        return true;
    }

    PosterGrid(PosterRow owner){this.owner=owner;}
    void clear(){
        tiles.clear();
        active=false;id=top=0;slide=started=lastMove=0;hidden=-1;
    }
    int top(){return top;}
    int count(){return count;}
    boolean showing(){return active;}
    void bind(int type,int size,boolean animate){
        if(kind!=type)width=0;
        kind=type;
        visible=kind==GridNavigation.RELATED?5:10;
        count=size;motion=animate&&(type==GridNavigation.POSTERS||type==GridNavigation.SEARCH);
        if(!motion)slide=0;
    }
    void begin(int token,boolean log){
        measure=log;
        if(token==id)return;
        tiles.clear();id=token;active=false;slide=0;
        started=SystemClock.uptimeMillis();
        owner.repaint();
    }
    Bitmap selection(int index){
        if(!active||slide!=0||index==hidden||index<top||index>=top+visible)return null;
        Tile tile=tiles.get(index);
        return tile==null?null:tile.image;
    }
    private void retain(int start,int end){
        for(int i=tiles.size()-1;i>=0;i--){
            int key=tiles.keyAt(i);
            if(key<start||key>=end)tiles.removeAt(i);
        }
    }
    void trim(boolean critical){
        if(critical){retain(top,top+10);slide=0;owner.refreshSelection();}
        else retain(top-5,top+15);
    }
    boolean resident(int index,boolean small){
        Tile tile=tiles.get(index);
        return tile!=null&&tile.image!=null&&(small||tile.image.getWidth()>PosterRow.PREVIEW_WIDTH);
    }
    Bitmap fullSize(int index){
        Tile tile=tiles.get(index);
        return tile!=null&&tile.image!=null&&tile.image.getWidth()>PosterRow.PREVIEW_WIDTH?tile.image:null;
    }
    Bitmap retained(int index){
        Tile tile=tiles.get(index);
        return tile==null?null:tile.image;
    }
    void reduce(int index,Bitmap original,Bitmap smaller){
        if(index>=top&&index<top+visible||fullSize(index)!=original)return;
        tiles.put(index,new Tile(smaller,tiles.get(index).title));
    }
    void window(int start,int end){
        // A held D-pad can move two rows ahead of the last published window.
        // Keep the inverse move available too, even across a direction flip.
        int reserve=kind==GridNavigation.RELATED?0:10;
        retain(Math.min(top-reserve,start),Math.max(top+visible+reserve,end));
    }
    private boolean complete(int start){
        for(int i=start;i<Math.min(count,start+visible);i++)if(tiles.get(i)==null)return false;
        return count>start;
    }
    private float offset(long now){
        if(slide==0)return 0;
        float remaining=Math.max(0,1-(now-slide)/duration);
        if(remaining==0)slide=0;
        return distance*remaining*remaining*(3-2*remaining);
    }
    void select(int selected){
        int next=GridNavigation.first(kind,selected,count);
        long now=SystemClock.uptimeMillis();
        if(next!=top){
            long interval=now-lastMove;
            lastMove=now;
            int delta=(next-top)/COLS;
            // Start reversals at the current pixel offset. Shorten repeated
            // scrolls to finish before the next key, without queuing motion.
            float previous=offset(now);
            boolean glide=active&&motion&&Math.abs(delta)==1&&
                interval>=55&&complete(next)&&complete(top);
            distance=Math.max(-1.25f,Math.min(1.25f,delta+previous));
            int longest=Motion.ms(Motion.SCROLL);
            duration=Math.min(longest,Math.max(40f,interval-16f));
            slide=glide&&longest>0?now:0;
            if(slide!=0)Motion.start(Motion.SCROLL,now);
            top=next;started=now;
            owner.repaint();
        }
    }
    void put(int index,Bitmap image,String label){
        Tile old=tiles.get(index);
        if(old!=null&&(old.image==image||image==null))return;
        tiles.put(index,new Tile(image,label));
        if(index>=top&&index<top+visible){
            if(active&&index==owner.selectedIndex()&&slide==0)owner.refreshSelection();
            owner.repaint();
        }
    }
    void draw(Canvas canvas,Paint paint,RectF box){
        if(id==0)return;
        // Never block the first usable row on the slowest network request.
        if(!active&&tiles.get(owner.selectedIndex())==null&&(kind==GridNavigation.APPS||tiles.get(top)==null))return;
        int w=owner.getWidth();
        if(w<=0)return;
        boolean search=kind==GridNavigation.SEARCH;
        boolean vertical=search||kind==GridNavigation.POSTERS;
        if(width!=w||shade.getShader()==null){
            width=w;
            shade.setShader(new LinearGradient(0,(search?.47f:.4525f)*w,0,.517f*w,0x00030813,0xff030813,Shader.TileMode.CLAMP));
        }
        long now=SystemClock.uptimeMillis();
        boolean moving=slide!=0;
        float shift=offset(now);
        canvas.save();
        float clipTop=(search?.10f:.1505f)*w,clipBottom=.517f*w;
        if(vertical)canvas.clipRect(0,clipTop,w,clipBottom);
        int start=shift>0?Math.max(0,top-5):top;
        int end=Math.min(count,top+visible+(shift<0?5:0));
        int images=0;
        boolean shaded=dim&&vertical;
        for(int i=start;i<end;i++){
            if(i==hidden){if(i>=top&&i<top+visible&&resident(i,true))images++;continue;}
            owner.bounds(box,i,false);
            if(vertical){
                box.offset(0,(GridNavigation.relativeRow(i,top)+shift)*.266f*w);
                if(!measure&&box.bottom<=clipTop)continue;
                if(!measure&&box.top>=clipBottom)break;
            }
            Tile tile=tiles.get(i);
            if(tile!=null&&tile.image!=null){
                paint.setAlpha(shaded?226:255);
                canvas.drawBitmap(tile.image,null,box,paint);
                if(i>=top&&i<top+visible)images++;
            }else{
                fallback.setColor(0xff303135);
                canvas.drawRoundRect(box,.013f*w,.013f*w,fallback);
                if(tile!=null){
                    canvas.save();
                    canvas.clipRect(box);
                    fallback.setColor(Color.WHITE);fallback.setTextSize(.015f*w);
                    canvas.drawText(tile.title,box.left+.007f*w,box.centerY(),fallback);
                    canvas.restore();
                }
            }
        }
        paint.setAlpha(255);
        if(vertical)canvas.drawRect(0,.4525f*w,w,.517f*w,shade);
        canvas.restore();
        if(measure)NavigationMetrics.grid(kind,top,images,Math.min(visible,count-top));
        if(!active){active=true;owner.presented(id);owner.refreshSelection();}
        else if(moving&&slide==0)owner.refreshSelection();
        if(slide!=0)owner.nextFrame();
        if(measure&&started!=0&&slide==0&&complete(top)){
            android.util.Log.i("SchleimGrid","kind="+kind+" top="+top+" images="+images+"/"+Math.min(visible,count-top)
                +" settled_ms="+(now-started));
            started=0;
        }
    }
    void logWindow(){
        if(!measure)return;
        int bytes=0,small=0;
        for(int i=0;i<tiles.size();i++){
            Bitmap b=tiles.valueAt(i).image;
            if(b!=null){bytes+=b.getAllocationByteCount();if(b.getWidth()==PosterRow.PREVIEW_WIDTH)small++;}
        }
        android.util.Log.i("SchleimGrid","tiles="+tiles.size()+" small="+small+" window_kib="+bytes/1024);
    }
}
