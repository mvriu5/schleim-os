package de.schleimos.tv;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.View;
import android.widget.FrameLayout;
import org.json.JSONArray;
import java.io.InputStream;
import java.util.concurrent.*;
import java.util.function.IntConsumer;

/** Canvas viewport with a legacy single-row GL backend. */
final class PosterRow extends FrameLayout {
    private final MediaCache media;
    // At 720p a focused poster occupies 221 pixels. Leave room for filtering
    // while keeping ten full cards and the app banners in the same LRU.
    private final int posterWidth;
    static final int PREVIEW_WIDTH=160;
    private final ArtworkLayer home;
    // Only private decode buffers enter this pool. Published cards can still be on the GPU.
    private final ArrayBlockingQueue<Bitmap> buffers=new ArrayBlockingQueue<>(2);
    private final int budget=(int)Math.max(4L<<20,Math.min(8L<<20,Runtime.getRuntime().maxMemory()/10));
    private volatile boolean constrained;
    private final LruCache<String,Bitmap> frosts=new LruCache<>(24);
    private final java.util.concurrent.atomic.AtomicBoolean anticipating=new java.util.concurrent.atomic.AtomicBoolean();
    void anticipate(String url){
        if(constrained||!decoder.getQueue().isEmpty()||decoder.getActiveCount()>0||
           android.os.SystemClock.uptimeMillis()<pressureUntil||!anticipating.compareAndSet(false,true))return;
        int request=generation;
        decoder.execute(()->{
            try{if(request==generation&&!constrained)media.prefetch(url);}
            finally{anticipating.set(false);}
        });
    }
    private volatile boolean localRow;
    void pressure(boolean high,boolean allowLocalRow){
        localRow=allowLocalRow;
        if(constrained==high)return;
        constrained=high;
        if(session!=0&&gridEnabled())motion(animate);
        if(high){cancelWarm();buffers.clear();grid.trim(false);}
        cache.resize(high?Math.min(budget,4<<20):budget);
    }
    private final IntConsumer ready;
    private final ThreadPoolExecutor decoder=new ThreadPoolExecutor(2,2,5,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(32),new ThreadPoolExecutor.DiscardOldestPolicy());
    private final LruCache<Object,Bitmap> cache=new LruCache<Object,Bitmap>(budget){
        protected int sizeOf(Object key,Bitmap image){return image.getAllocationByteCount();}
    };
    private final java.util.function.Function<String,java.io.InputStream> artwork;
    private JSONArray[] metadata=new JSONArray[0];
    JSONArray metadata(int index){
        int off=index-base;
        return off>=0&&off<metadata.length?metadata[off]:null;
    }
    private boolean sessionLite;
    private volatile int appRequest,filmRequest;
    private int base,session,kind;
    private float dy;
    private volatile long pressureUntil;
    private final PosterGrid grid=new PosterGrid(this);
    private final View selection;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF rect=new RectF();
    private volatile int generation;
    private Runnable pendingWarm,afterFrame;
    private boolean windowPosted;
    private final Runnable commitWindow=()->{
        windowPosted=false;
        Runnable plan=afterFrame;
        afterFrame=null;
        if(plan!=null)plan.run();
    };
    private void cancelWindow(){
        if(windowPosted)removeCallbacks(commitWindow);
        windowPosted=false;
        afterFrame=null;
    }
    boolean afterReadyFrame(int top,Runnable plan){
        if(!grid.showing()||grid.top()!=top||!isShown())return false;
        int end=Math.min(top+10,grid.count());
        for(int i=top;i<end;i++)if(!grid.resident(i,true))return false;
        cancelWindow();
        afterFrame=plan;
        // A queued preview batch must not start for the superseded viewport.
        cancelWarm();
        generation++;
        invalidate();
        return true;
    }
    private void cancelWarm(){
        if(pendingWarm!=null)removeCallbacks(pendingWarm);
        pendingWarm=null;
    }
    private int first,selected,token;
    private long expand,lastSelection;
    private boolean animate;
    boolean expanding(){return expand!=0;}
    void motion(boolean enabled){
        animate=enabled;
        if(!enabled)expand=0;
        if(gridEnabled()&&session!=0){
            grid.bind(kind,grid.count(),enabled&&!constrained);
            invalidate();selection.invalidate();
        }
    }
    void ease(RectF box){
        if(expand==0)return;
        float remaining=Math.min(1,Math.max(0,1-(getDrawingTime()-expand)/100f));
        if(remaining==0){expand=0;return;}
        float inset=(kind==GridNavigation.APPS?.028f:.016f)*remaining*remaining;
        box.inset(box.width()*inset,box.height()*inset);
        selection.postInvalidateOnAnimation();
    }
    private float x,y,w,h,dx;
    private Bitmap[] cards;
    private String mode="web";
    private PosterGL gl;
    private boolean announced;

    PosterRow(Context context,MediaCache media,ArtworkLayer home,java.util.function.Function<String,java.io.InputStream> artwork,IntConsumer ready){
        super(context);
        posterWidth=context.getResources().getDisplayMetrics().widthPixels<=1280?240:320;
        this.media=media;
        this.home=home;
        this.ready=ready;
        this.artwork=artwork;
        // Android can replay the unchanged grid display list on horizontal moves.
        // Only this one enlarged card and the focus outline change.
        selection=new View(context){
            @Override protected void onDraw(Canvas canvas){
                if(!gridEnabled())return;
                Bitmap image=grid.selection(selected);
                if(image==null)return;
                bounds(rect,selected,true);
                ease(rect);
                canvas.drawBitmap(image,null,rect,paint);
            }
        };
        addView(selection,LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT);
        decoder.allowCoreThreadTimeOut(true);
        setWillNotDraw(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }

    boolean enabled(){return !"web".equals(mode);}
    int selectedIndex(){return selected;}
    boolean showing(){return grid.showing();}
    void highlight(boolean show){selection.setVisibility(show?VISIBLE:INVISIBLE);}
    boolean gridEnabled(){return "view".equals(mode);}
    void mode(String next){
        reset();
        mode="gl".equals(next)?"gl":"view".equals(next)?"view":"web";
    }
    void reset(){
        // Keep only the cards that were actually on screen. Revisit priority
        // is the focused row, then the partly visible row. No second cache.
        if(session!=0&&grid.showing()&&kind!=GridNavigation.RELATED&&
           android.os.SystemClock.uptimeMillis()>=pressureUntil){
            int top=grid.top();
            for(int i=top+9;i>=top;i--){
                Bitmap image=grid.retained(i);
                JSONArray card=metadata(i);
                if(image!=null&&card!=null)cache.put(key(kind,sessionLite,image.getWidth()==PREVIEW_WIDTH,card),image);
            }
        }
        cancelWindow();
        expand=lastSelection=0;
        cancelWarm();
        generation++;
        metadata=new JSONArray[0];
        cancelVisible();session=0;
        decoder.getQueue().clear();
        anticipating.set(false);
        grid.clear();
        selection.invalidate();
        cards=null;
        if(gl!=null){removeView(gl);gl=null;}
        invalidate();
    }
    void trim(){trim(true);}
    void trim(boolean critical){
        cancelWarm();
        buffers.clear();
        frosts.evictAll();
        pressureUntil=android.os.SystemClock.uptimeMillis()+(critical?8000:2500);
        if(critical)cache.evictAll();else cache.trimToSize(3*1024*1024);
        grid.trim(critical);invalidate();
    }
    void destroy(){reset();decoder.shutdownNow();trim();}

    void bind(int kind,int index,int count,float x,float y,float w,float h,float dx,float dy,boolean motion){
        animate=motion;
        if(!animate)expand=0;
        this.kind=kind;this.dy=dy;
        this.x=x;this.y=y;this.w=w;this.h=h;this.dx=dx;
        if(gridEnabled()){grid.bind(kind,count,motion&&!constrained);invalidate();}
        select(index);
    }
    void select(int index){
        if(selected!=index){
            long now=android.os.SystemClock.uptimeMillis();
            expand=animate&&!constrained&&grid.showing()&&now-lastSelection>160&&
                grid.top()==GridNavigation.first(kind,index,grid.count())?now:0;
            lastSelection=now;
        }
        selected=index;
        if(gridEnabled()){grid.select(index);selection.invalidate();return;}
        if(cards!=null&&index>=first&&index<first+cards.length)redraw();
    }
    void warm(JSONArray[] data){
        warm(GridNavigation.POSTERS,data,++filmRequest);
    }
    void warmApps(JSONArray[] data){
        warm(GridNavigation.APPS,data,++appRequest);
    }
    private void warm(int type,JSONArray[] data,int ticket){
        final int request=generation;
        boolean apps=type==GridNavigation.APPS;
        if(constrained||session!=0||android.os.SystemClock.uptimeMillis()<pressureUntil)return;
        decoder.execute(()->{
            int limit=apps?10:budget>=(8<<20)?20:15;
            JSONArray[] cards=data;
            for(int i=0;i<Math.min(limit,cards.length);i++){
                if(ticket!=(apps?appRequest:filmRequest))return;
                if(constrained||generation!=request||android.os.SystemClock.uptimeMillis()<pressureUntil)return;
                // 5 full posters, up to 15 previews and 10 app banners fit into
                // the existing 8 MiB LRU. Smaller heaps only warm previews.
                boolean small=budget<(7<<20)||(!apps&&i>=5);
                if(small&&cache.get(key(type,false,false,cards[i]))!=null)continue;
                // The fourth row may use the disk cache, never an extra download.
                if(i>=15)cachedPreview(request,-1,cards[i]);
                else decode(request,type,-1,cards[i],false,small,null);
            }
        });
    }
    // Card fields are scalar values, published once and never mutated.
    private static final class CardKey {
        final JSONArray fields;
        final int flags,hash;
        CardKey(int type,boolean lite,boolean small,JSONArray fields){
            this.fields=fields;
            flags=type*4+(type!=GridNavigation.APPS&&lite?2:0)+(small?1:0);
            int h=flags;
            for(int i=0;i<fields.length();i++)h=31*h+java.util.Objects.hashCode(fields.opt(i));
            hash=h;
        }
        @Override public int hashCode(){return hash;}
        @Override public boolean equals(Object other){
            if(!(other instanceof CardKey))return false;
            CardKey k=(CardKey)other;
            if(flags!=k.flags||fields.length()!=k.fields.length())return false;
            for(int i=0;i<fields.length();i++)
                if(!java.util.Objects.equals(fields.opt(i),k.fields.opt(i)))return false;
            return true;
        }
    }
    private static CardKey key(int type,boolean lite,boolean small,JSONArray card){
        return new CardKey(type,lite,small,card);
    }

    // Only the UI thread edits visibleJobs. A job survives a scroll while
    // the same card remains visible. Speculative batches still expire per window.
    private final java.util.Map<Integer,VisibleJob> visibleJobs=new java.util.HashMap<>();
    private final class VisibleJob implements Runnable {
        final int type,at;
        final JSONArray card;
        final boolean lite;
        volatile boolean cancelled;
        VisibleJob(int type,int at,JSONArray card,boolean lite){
            this.type=type;this.at=at;this.card=card;this.lite=lite;
        }
        public void run(){decode(generation,type,at,card,lite,false,this);}
        void cancel(){cancelled=true;decoder.remove(this);}
    }
    private void cancelVisible(){
        for(VisibleJob job:visibleJobs.values())job.cancel();
        visibleJobs.clear();
    }
    void window(int id,int start,int top,JSONArray[] data,boolean lite,boolean warm,boolean measure){
        cancelWindow();
        JSONArray[] list=data;
        if(list.length>30||top-start>=list.length)return;
        for(int i=0;i<list.length;i++){
            if(list[i]!=null)continue;
            int prior=start+i-base;
            if(session!=id||prior<0||prior>=metadata.length)return;
            list[i]=metadata[prior];
        }
        cancelWarm();
        boolean moving=session==id;
        boolean reverse=moving&&top<first;
        session=id;sessionLite=lite;metadata=list;base=start;first=top;
        int request=++generation;
        if(!moving)cancelVisible();
        if(!decoder.getQueue().isEmpty()){
            for(Runnable task:decoder.getQueue())
                if(!(task instanceof VisibleJob))decoder.remove(task);
        }
        anticipating.set(false);
        grid.begin(id,measure);
        final int type=kind,visible=kind==GridNavigation.RELATED?5:10;
        if(!visibleJobs.isEmpty())visibleJobs.values().removeIf(job->{
            if(job.at>=top&&job.at<top+visible&&job.at-start<list.length&&
               job.card==list[job.at-start]&&job.type==type&&job.lite==lite)return false;
            job.cancel();return true;
        });
        long cooldown=pressureUntil-android.os.SystemClock.uptimeMillis();
        if(constrained||cooldown>0)grid.trim(false);
        else grid.window(start,start+list.length);
        int[] order=GridNavigation.order(start,list.length,top,selected,visible,reverse);
        // One speculative job leaves a worker available for an immediate turn.
        java.util.ArrayList<Runnable> ahead=new java.util.ArrayList<>();
        java.util.ArrayList<Runnable> adjacent=null;
        int nextRow=reverse?top-GridNavigation.COLUMNS:top+visible;
        for(int at:order){
            boolean small=at<top||at>=top+visible;
            if(small&&(!warm||constrained))continue;
            Bitmap original=small?grid.fullSize(at):null;
            if(original!=null){
                // The LRU already owns this bitmap. A separate thumbnail
                // would allocate extra pixels and be replaced on reversal.
                if(cache.get(key(type,lite,false,list[at-start]))==original)continue;
                ahead.add(()->{
                    try{
                        Bitmap thumb=Bitmap.createScaledBitmap(original,PREVIEW_WIDTH,original.getHeight()*PREVIEW_WIDTH/original.getWidth(),true);
                        post(()->{if(generation==request)grid.reduce(at,original,thumb);});
                    }catch(OutOfMemoryError low){cache.evictAll();}
                });
                continue;
            }
            if(grid.resident(at,small)||visibleJobs.containsKey(at))continue;
            JSONArray card=list[at-start];
            Bitmap hit=cache.get(key(type,lite,false,card));
            if(hit!=null){grid.put(at,hit,"");continue;}
            Bitmap preview=cache.get(key(type,lite,true,card));
            if(preview!=null){
                grid.put(at,preview,"");
                if(small)continue;
            }
            if(!small){
                VisibleJob job=new VisibleJob(type,at,card,lite);
                visibleJobs.put(at,job);decoder.execute(job);
                continue;
            }
            Runnable job=()->decode(request,type,at,card,lite,true,null);
            if(moving&&cooldown<=0&&at>=nextRow&&at<nextRow+GridNavigation.COLUMNS){
                if(adjacent==null)adjacent=new java.util.ArrayList<>(GridNavigation.COLUMNS);
                adjacent.add(job);
            }else ahead.add(job);
        }
        // Under transient frame pressure keep only a single adjacent row.
        // Never bypass the memory cooldown, thermal limits or the user's profile.
        if(constrained&&localRow&&warm&&type==GridNavigation.POSTERS&&cooldown<=0){
            int near=reverse&&top>=5?top-5:top+visible;
            java.util.ArrayList<Runnable> local=new java.util.ArrayList<>(5);
            for(int i=near;i<Math.min(near+5,start+list.length);i++){
                if(i<start||grid.resident(i,true))continue;
                int at=i;
                local.add(()->cachedPreview(request,at,list[at-start]));
            }
            if(!local.isEmpty())decoder.execute(()->{
                for(Runnable task:local){
                    if(generation!=request||!localRow||android.os.SystemClock.uptimeMillis()<pressureUntil)return;
                    task.run();
                }
            });
        }
        if(ahead.isEmpty()&&adjacent==null)return;
        Runnable batch=()->{
            for(Runnable task:ahead){
                if(generation!=request||constrained||android.os.SystemClock.uptimeMillis()<pressureUntil)return;
                task.run();
            }
            if(measure)post(()->{if(generation==request)grid.logWindow();});
        };
        // Fill the next row behind visible work. Keep one decoder free even
        // when a download takes longer than the direction-reversal grace time.
        if(adjacent!=null){
            final java.util.ArrayList<Runnable> near=adjacent;
            long deadline=android.os.SystemClock.uptimeMillis()+180;
            decoder.execute(()->{
                for(Runnable task:near){
                    if(generation!=request||constrained||android.os.SystemClock.uptimeMillis()<pressureUntil)return;
                    task.run();
                }
                if(!ahead.isEmpty()&&generation==request)post(()->{
                    if(generation==request)deferWarm(batch,request,Math.max(0,deadline-android.os.SystemClock.uptimeMillis()));
                });
            });
        }
        else if(!moving&&cooldown<=0)decoder.execute(batch);
        else deferWarm(batch,request,Math.max(180,cooldown));
    }
    private void deferWarm(Runnable batch,int request,long delay){
        pendingWarm=()->{
            pendingWarm=null;
            if(generation==request)decoder.execute(batch);
        };
        postDelayed(pendingWarm,delay);
    }
    private void decode(int request,int type,int at,JSONArray item,boolean lite,boolean small,VisibleJob job){
        if(job!=null?job.cancelled:request!=generation||small&&constrained)return;
        CardKey key=key(type,lite,small,item);
        Bitmap image=cache.get(key);
        String label="";
        try{
            if(image==null){
                label=item.optString(1);
                image=type==GridNavigation.APPS?app(item,small):compose(item,small,type==GridNavigation.RELATED);
                if(image!=null&&(at<0||!small)&&(job!=null?!job.cancelled:request==generation)&&
                   (at>=0||!constrained&&android.os.SystemClock.uptimeMillis()>=pressureUntil)){
                    if(!small)cache.remove(key(type,lite,true,item));
                    cache.put(key,image);
                }
            }
        }catch(Exception ignored){/* A missing image must not block other tiles. */}
        catch(OutOfMemoryError low){cache.evictAll();}
        final Bitmap result=image;
        final String title=label;
        if(at>=0&&(job!=null?!job.cancelled:request==generation))post(()->{
            if(job!=null){
                if(!visibleJobs.remove(at,job))return;
            }else if(request!=generation)return;
            grid.put(at,result,title);
        });
    }
    private Bitmap app(JSONArray item,boolean small)throws Exception{
        Bitmap source;
        try(InputStream input=artwork.apply(item.getString(0))){
            source=BitmapFactory.decodeStream(input);
        }
        if(source==null)return null;
        Bitmap out=Bitmap.createBitmap(small?160:320,small?90:180,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(out);
        if(small)c.scale(.5f,.5f);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        Path clip=new Path();clip.addRoundRect(0,0,320,180,29,29,Path.Direction.CW);
        c.clipPath(clip);
        if(item.optBoolean(2))c.drawBitmap(source,null,new Rect(0,0,320,180),p);
        else{
            c.drawColor(0xff45464c);
            c.drawBitmap(source,null,new Rect(112,22,208,118),p);
            TextPaint text=new TextPaint(Paint.ANTI_ALIAS_FLAG);
            text.setColor(Color.WHITE);text.setTextSize(25);text.setTextAlign(Paint.Align.CENTER);
            c.drawText(TextUtils.ellipsize(item.getString(1),text,290,TextUtils.TruncateAt.END).toString(),160,153,text);
        }
        source.recycle();
        out.prepareToDraw();
        return out;
    }
    void refreshSelection(){selection.invalidate();}
    void presented(int id){ready.accept(id);}
    void load(int id,int start,String data,boolean lite){
        if(!enabled())return;
        final int request=++generation;
        cards=null;
        invalidate();
        if(gl!=null)gl.setAlpha(0);
        if(data==null||data.length()>32768)return;
        decoder.execute(()->{
            try{
                JSONArray items=new JSONArray(data);
                if(items.length()<1||items.length()>5)return;
                Bitmap[] result=new Bitmap[items.length()];
                for(int i=0;i<result.length;i++){
                    if(request!=generation)return;
                    JSONArray item=items.getJSONArray(i);
                    String key=lite+item.toString();
                    Bitmap card=cache.get(key);
                    if(card==null){
                        card=compose(item,false,false);
                        if(request!=generation||card==null)return;
                        cache.put(key,card);
                    }
                    result[i]=card;
                }
                post(()->{
                    if(request!=generation)return;
                    first=start;cards=result;token=id;announced=false;
                    redraw();
                });
            }catch(Exception|OutOfMemoryError unavailable){
                // Keep the original web cards visible on missing/invalid artwork or memory pressure.
                trim();
            }
        });
    }

    private void cachedPreview(int request,int at,JSONArray item){
        if(generation!=request)return;
        CardKey key=key(GridNavigation.POSTERS,false,true,item);
        Bitmap found=cache.get(key);
        try{
            if(found==null)found=compose(item,true,false,true);
        }catch(Exception unavailable){return;}
        catch(OutOfMemoryError low){cache.evictAll();return;}
        if(found==null||generation!=request||android.os.SystemClock.uptimeMillis()<pressureUntil)return;
        final Bitmap preview=found;
        if(at<0){if(!constrained)cache.put(key,preview);}
        else post(()->{
            if(generation==request&&localRow&&!grid.resident(at,true)&&android.os.SystemClock.uptimeMillis()>=pressureUntil)
                grid.put(at,preview,"");
        });
    }
    private Bitmap compose(JSONArray item,boolean small,boolean related)throws Exception{
        return compose(item,small,related,false);
    }
    private Bitmap compose(JSONArray item,boolean small,boolean related,boolean localOnly)throws Exception{
        String url=item.getString(0);
        if(!url.startsWith("https://images.justwatch.com/poster/"))return null;
        Bitmap source=home.source(url);
        boolean borrowed=source!=null;
        byte[] local=localOnly&&!borrowed?media.cachedArtwork(url):null;
        if(localOnly&&!borrowed&&local==null)return null;
        if(!borrowed)try(InputStream input=localOnly?new java.io.ByteArrayInputStream(local):media.image(Uri.parse(url))){
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inSampleSize=small&&!url.contains("/s166/")?2:1;
            options.inMutable=true;
            options.inBitmap=input.markSupported()?buffers.poll():null;
            input.mark(524288);
            try{source=BitmapFactory.decodeStream(input,null,options);}
            catch(IllegalArgumentException incompatible){
                if(options.inBitmap==null)throw incompatible;
                options.inBitmap=null;
                input.reset();
                source=BitmapFactory.decodeStream(input,null,options);
            }
        }
        if(source==null)return null;
        int width=small?PREVIEW_WIDTH:posterWidth;
        Bitmap out=Bitmap.createBitmap(width,width*3/2,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(out);
        float scaleFactor=width/320f;
        c.scale(scaleFactor,scaleFactor);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        float s=Math.max(320f/source.getWidth(),480f/source.getHeight());
        float ox=(320-source.getWidth()*s)/2,oy=(480-source.getHeight()*s)/2;
        c.drawBitmap(source,null,new RectF(ox,oy,320-ox,480-oy),p);
        if(!borrowed&&(constrained||source.getAllocationByteCount()>768*1024||
            android.os.SystemClock.uptimeMillis()<pressureUntil||!buffers.offer(source)))source.recycle();
        if(!related){
            p.setShader(new LinearGradient(0,200,0,480,0x0002050c,0xf802050c,Shader.TileMode.CLAMP));
            c.drawRect(0,200,320,480,p);
            p.setShader(null);
            // Frost the actual artwork once on the decoder, never during a focus move.
            if(item.optBoolean(6,false)){
                p.setColor(0xeb060a13);
                c.drawRoundRect(9,337,311,470,19,19,p);
            }else{
                Bitmap sample=frosts.get(url);
                if(sample==null){
                    sample=Bitmap.createBitmap(24,11,Bitmap.Config.ARGB_8888);
                    new Canvas(sample).drawBitmap(out,new Rect((int)(9*scaleFactor),(int)(337*scaleFactor),Math.round(311*scaleFactor),Math.round(470*scaleFactor)),new Rect(0,0,24,11),p);
                    frosts.put(url,sample);
                }
                BitmapShader blur=new BitmapShader(sample,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
                Matrix scale=new Matrix();
                scale.setScale(302f/24,133f/11);
                scale.postTranslate(9,337);
                blur.setLocalMatrix(scale);
                p.setShader(blur);
                c.drawRoundRect(9,337,311,470,19,19,p);
                p.setShader(new LinearGradient(9,337,100,470,0x39ffffff,0x1affffff,Shader.TileMode.CLAMP));
                c.drawRoundRect(9,337,311,470,19,19,p);
                p.setShader(new LinearGradient(9,337,311,470,0x80ffffff,0x20ffffff,Shader.TileMode.CLAMP));
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.5f);
                c.drawRoundRect(9,337,311,470,19,19,p);
                p.setStyle(Paint.Style.FILL);
                p.setShader(null);

            }
            TextPaint text=new TextPaint(Paint.ANTI_ALIAS_FLAG);
            text.setShadowLayer(4,0,1,0x99000000);
            for(int i=0;i<3;i++){
                text.setColor(i==2?0xff94ffde:Color.WHITE);
                text.setTextSize(i==0?29:23);
                text.setFakeBoldText(i==0);
                String label=TextUtils.ellipsize(item.getString(i+1),text,279,TextUtils.TruncateAt.END).toString();
                c.drawText(label,20,379+i*36,text);
            }
            text.setTextAlign(Paint.Align.CENTER);
            text.setTextSize(32);
            for(int i=0;i<2;i++)if(item.getBoolean(4+i)){
                int cx=i==0?279:41;
                p.setColor(0xe0081122);
                c.drawCircle(cx,40,25,p);
                c.drawText(i==0?"★":"✓",cx,51,text);
            }
        }else if(item.optBoolean(5)){
            p.setColor(0xe0081122);
            c.drawCircle(41,40,25,p);
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(Color.WHITE);
            p.setTextSize(32);
            c.drawText("✓",41,51,p);
        }
        // Bake one rounded alpha mask into each reusable card for both backends.
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        Path mask=new Path();
        mask.addRoundRect(0,0,320,480,26,26,Path.Direction.CW);
        mask.toggleInverseFillType();
        c.drawPath(mask,p);
        out.prepareToDraw();
        return out;
    }

    void bounds(RectF box,int i,boolean enlarged){
        float u=getWidth(),left=(x+(kind==GridNavigation.RELATED?i-grid.top():i%5)*dx)*u,top=y*u;
        if(kind==GridNavigation.APPS&&i>=grid.top()+5)top+=dy*u;
        box.set(left,top,left+w*u,top+h*u);
        if(!enlarged){
            float inset=kind==GridNavigation.APPS?.03402f:.02061f;
            box.inset(w*u*inset,h*u*inset);
            if(kind!=GridNavigation.APPS)box.offset(0,u*.001f);
        }
    }
    private void announce(){
        if(!announced&&cards!=null){
            announced=true;
            ready.accept(token);
        }
    }
    private void redraw(){
        if(cards==null)return;
        if(!"gl".equals(mode)){invalidate();return;}
        int top=Math.round(y*getWidth());
        int height=(int)Math.ceil(h*getWidth());
        if(gl==null){
            gl=new PosterGL(getContext(),this::present,this::fallback);
            LayoutParams params=new LayoutParams(LayoutParams.MATCH_PARENT,height);
            params.topMargin=top;
            addView(gl,params);
        }
        RectF[] boxes=new RectF[cards.length];
        for(int i=0;i<boxes.length;i++){
            bounds(boxes[i]=new RectF(),i,first+i==selected);
            boxes[i].offset(0,-top);
        }
        gl.render(cards,boxes,token);
    }
    private void present(int id){
        if(gl!=null&&cards!=null&&token==id){gl.setAlpha(1);announce();}
    }
    private void fallback(PosterGL failed){
        if(gl!=failed)return;
        removeView(gl);gl=null;mode="row";invalidate();
    }
    @Override protected void onDraw(Canvas c){
        if(gridEnabled()){
            grid.draw(c,paint,rect);
            // A ready viewport can survive short reversals without evicting
            // the origin row or starting full-size decodes for intermediate rows.
            if(afterFrame!=null&&!windowPosted){
                windowPosted=true;
                postDelayed(commitWindow,48);
            }
            return;
        }
        if(cards==null||gl!=null)return;
        for(int i=0;i<cards.length;i++){
            bounds(rect,i,first+i==selected);
            c.drawBitmap(cards[i],null,rect,paint);
        }
        announce();
    }
}
