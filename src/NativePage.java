package de.schleimos.tv;

import android.content.Context;
import android.graphics.*;
import android.text.*;
import android.view.View;
import android.widget.FrameLayout;

import java.io.InputStream;
import java.util.concurrent.*;
import org.json.*;

/** Native TV pages. Launcher owns selection and input.
 * Coordinates use the same 1280-wide design surface as the launcher. */
final class NativePage extends FrameLayout {
    private static final String[] SKIES={"sky.webp","violet.webp","ember.webp","aurora.webp","ocean.webp"};
    private static final int WHITE=0xffffffff,INK=0xff101116;
    private static final Typeface MEDIUM=Typeface.create("sans-serif-medium",0);
    private static final Typeface LIGHT=Typeface.create("sans-serif-light",0);
    private static final int[] STARS={141,38,282,74,410,21,499,131,589,62,691,97,794,29,1178,147};
    private static final String[] KEY_ACTIONS={"123 / ABC","Leertaste","Ergebnisse"};
    private static final int[] TAB_WIDTHS={125,73,82,85,113,99,168,53,98,138};
    private static final int MARGIN=70, ROW_FONT=20, CAPTION_FONT=17;
    private final TextPaint p=new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Rect source=new Rect();
    private final RectF target=new RectF();
    private final android.util.SparseArray<Shader> rims=new android.util.SparseArray<>();
    private final StaticLayout[] layouts=new StaticLayout[40];
    private final String[] layoutText=new String[layouts.length];
    private final int[] layoutLines=new int[layouts.length];
    private int layoutCursor;
    private final LightingColorFilter dark=new LightingColorFilter(0xff747474,0);
    private final DetailLayer art;
    private final NavStrip bar=new NavStrip();
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final RectF screen=new RectF(0,0,1280,720);
    private Bitmap sky,icons;
    private int skyIndex=-1,epoch;
    private JSONObject model;
    private boolean contrast,active;
    private String extra="",slide="";
    private Canvas c;

    // Android retains the static page display list between overlay frames.
    final View overlay;
    private int keyRow,keyColumn;
    void keyFocus(int row,int column){
        keyRow=row;keyColumn=column;
        overlay.invalidate();
    }
    /** A recorded surface. It keeps its own model, so a leaving page never changes its content. */
    private class Surface extends View {
        JSONObject shown;
        boolean moving;
        Surface(){
            super(NativePage.this.getContext());
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override public boolean hasOverlappingRendering(){return false;}
        void paint(){}
        @Override protected void onDraw(Canvas canvas){
            if(shown==null)return;
            JSONObject keep=model;
            model=shown;
            c=canvas;c.save();c.scale(getWidth()/1280f,getHeight()/720f);
            paint();
            c.restore();c=null;
            model=keep;
        }
        void still(){
            animate().cancel();
            moving=false;
            setTranslationX(0);setTranslationY(0);setScaleX(1);setScaleY(1);setAlpha(1);
            if(getLayerType()!=LAYER_TYPE_NONE)setLayerType(LAYER_TYPE_NONE,null);
        }
        // An empty recording releases the pictures. Hidden views would keep them.
        void drop(){still();shown=null;setAlpha(0);invalidate();}
        void go(float alpha,float x,float y,int ms,Runnable end){
            moving=true;
            animate().alpha(alpha).translationX(x).translationY(y).setDuration(ms)
                .setInterpolator(Motion.OUT).withEndAction(()->{moving=false;end.run();}).start();
        }
    }
    /** Pictures and shades below the text. Fades as one texture, only while it is changing. */
    private final class Ground extends Surface {
        String look="",picture="";
        @Override void paint(){ground();}
        @Override void drop(){super.drop();look=picture="";}
    }
    private final class Sheet extends Surface {
        boolean first;
        @Override void paint(){
            if(first){
                first=false;
                NavigationMetrics.presented(model.optString("mode"));
            }
            content();
        }
    }
    /** Dims the untouched page below. Used by the quick menu and the title dialogs. */
    private final class Dialog extends Surface {
        @Override void paint(){
            if(model.has("sheet"))sheet(model.optInt("x"));else panel();
        }
    }
    private final Ground[] grounds={new Ground(),new Ground()};
    private final Sheet[] sheets={new Sheet(),new Sheet()};
    final Dialog dialog=new Dialog();
    final View shade;
    // Index of the current surface, and of the ground drawn above the other one.
    private int ground,sheet,upper;
    /** Tells the layers below whether anything of them can be seen. */
    java.util.function.Consumer<Boolean> covered=hidden->{};
    /** The scene that is already on screen, until the title page has its own larger picture. */
    java.util.function.Function<String,Bitmap> scene=url->null;

    @Override protected int getChildDrawingOrder(int count,int i){
        return i<2?i==0?1-upper:upper:2+(i==2?1-sheet:sheet);
    }
    private static boolean opaque(JSONObject m){
        String mode=m.optString("mode");
        return !mode.equals("home")&&!mode.equals("shelf")&&(!mode.equals("search")||m.has("keys"));
    }
    private static boolean sky(JSONObject m){
        String mode=m.optString("mode");
        return m.has("keys")||mode.equals("apps")||mode.equals("saver")||mode.equals("panel");
    }
    // Everything the background depends on. An unchanged look is never recorded again.
    private String look(JSONObject m){
        String mode=m.optString("mode");
        if(sky(m))return (m.has("keys")?"keys":mode)+m.optInt("scene")+m.optString("light")+m.optBoolean("stars");
        if(mode.equals("details"))return "details"+m.optBoolean("related")+m.optString("art");
        return mode;
    }
    private void refresh(){grounds[ground].invalidate();sheets[sheet].invalidate();dialog.invalidate();}
    private void swapGround(JSONObject next,String look,int ms){
        Ground old=grounds[ground],fresh=grounds[1-ground];
        // The full-screen dissolve is the first effect to go. Text and poster still move.
        if(Motion.level()>0)ms=0;
        boolean solid=opaque(next),wasSolid=old.shown!=null&&opaque(old.shown);
        float from=fresh.moving||fresh.shown!=null?fresh.getAlpha():0;
        old.animate().cancel();fresh.animate().cancel();
        ground=1-ground;
        fresh.shown=next;fresh.look=look;fresh.picture="";
        fresh.invalidate();
        if(ms<=0||old.shown==null){
            fresh.still();old.drop();upper=ground;invalidate();
            covered.accept(solid);
            return;
        }
        covered.accept(false);
        if(solid){
            upper=ground;
            fresh.setAlpha(Math.max(from,.12f));
            fresh.setLayerType(LAYER_TYPE_HARDWARE,null);
            fresh.go(1,0,0,ms,()->{fresh.still();old.drop();covered.accept(true);});
        }else if(wasSolid){
            upper=1-ground;
            fresh.still();
            old.setLayerType(LAYER_TYPE_HARDWARE,null);
            old.go(0,0,0,ms,old::drop);
        }else{
            upper=ground;
            fresh.setAlpha(from);
            fresh.go(1,0,0,ms,fresh::still);
            old.go(0,0,0,ms,old::drop);
        }
        invalidate();
    }
    private void swapSheet(JSONObject next,int kind,int ms){
        Sheet old=sheets[sheet],fresh=sheets[1-sheet];
        // Turning back picks the leaving page up where it is.
        boolean back=fresh.moving&&fresh.shown!=null;
        old.animate().cancel();fresh.animate().cancel();
        sheet=1-sheet;
        fresh.shown=next;
        fresh.invalidate();
        invalidate();
        if(ms<=0||old.shown==null){fresh.still();old.drop();return;}
        float unit=getWidth()/1280f,x=Transition.x(kind)*unit,y=Transition.y(kind)*unit;
        if(!back){fresh.setAlpha(.3f);fresh.setTranslationX(x);fresh.setTranslationY(y);}
        fresh.go(1,0,0,ms,fresh::still);
        // The old text leaves faster. Two readable layers would only blur each other.
        old.go(0,-x,-y,ms*3/5,old::drop);
    }
    /** Finishes every movement at once, for a pause or while measuring. */
    void settle(){
        for(Ground g:grounds)if(g==grounds[ground])g.still();else g.drop();
        for(Sheet s:sheets)if(s==sheets[sheet])s.still();else s.drop();
        if(closing!=null){dialog.animate().cancel();shade.animate().cancel();closing.run();}
        else if(dialog.shown!=null){dialog.still();shade.animate().cancel();shade.setAlpha(1);}
        overlay.animate().cancel();overlay.setAlpha(1);overlay.setTranslationX(0);overlay.setTranslationY(0);
        if(model!=null)covered.accept(opaque(model));
    }
    private Runnable closing;
    boolean dialogOpen(){return dialog.shown!=null&&closing==null;}
    /** Null closes it. The page below stays bound, so focus is exactly where it was. */
    void dialog(JSONObject next){
        if(next==null){
            if(dialog.shown==null||closing!=null)return;
            int ms=Motion.start(Motion.DIALOG,android.os.SystemClock.uptimeMillis());
            closing=()->{closing=null;dialog.drop();dialog.setVisibility(INVISIBLE);shade.setVisibility(INVISIBLE);};
            if(ms==0){closing.run();return;}
            shade.animate().alpha(0).setDuration(ms).start();
            dialog.go(0,0,10*getWidth()/1280f,ms,()->{if(closing!=null)closing.run();});
            return;
        }
        boolean entering=dialog.shown==null||closing!=null;
        dialog.shown=next;
        dialog.invalidate();
        if(!entering)return;
        boolean back=closing!=null;
        closing=null;
        dialog.animate().cancel();shade.animate().cancel();
        dialog.setVisibility(VISIBLE);shade.setVisibility(VISIBLE);
        int ms=Motion.start(Motion.DIALOG,android.os.SystemClock.uptimeMillis());
        if(ms==0){dialog.still();shade.setAlpha(1);return;}
        if(!back){dialog.setAlpha(.3f);dialog.setTranslationY(14*getWidth()/1280f);shade.setAlpha(.3f);}
        shade.animate().alpha(1).setDuration(ms).start();
        dialog.go(1,0,0,ms,dialog::still);
    }
    private boolean destroyed,loadingSettings;
    void loadIcons(GridFocus focus){
        worker.execute(()->{
            Bitmap controls=asset("control-ice.png"),navigation=asset("navigation-ice.png");
            post(()->{
                if(destroyed)return;
                icons=controls;bar.sprite(navigation);focus.navigationIcons(navigation);
                refresh();
            });
        });
    }
    private void loadSettings(){
        if(settingsIcons!=null||loadingSettings)return;
        loadingSettings=true;
        worker.execute(()->{
            Bitmap sheet=asset("settings-ice.png");
            post(()->{
                if(destroyed)return;
                loadingSettings=false;settingsIcons=sheet;
                if(model!=null&&model.optBoolean("grid"))refresh();
            });
        });
    }
    NativePage(Context context,DetailLayer art){
        super(context);
        this.art=art;
        setChildrenDrawingOrderEnabled(true);
        for(Ground g:grounds)addView(g);
        for(Sheet s:sheets)addView(s);
        shade=new View(context);
        shade.setBackgroundColor(0x9e02040b);
        shade.setVisibility(INVISIBLE);dialog.setVisibility(INVISIBLE);
        overlay=new View(context){
            @Override protected void onDraw(Canvas canvas){
                if(model==null)return;
                c=canvas;c.save();c.scale(getWidth()/1280f,getHeight()/720f);
                if(model.has("keys"))drawKey(keyRow,keyColumn,true);
                else if("saver".equals(model.optString("mode")))saver();
                c.restore();c=null;
            }
        };
        overlay.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        overlay.setVisibility(INVISIBLE);
        setVisibility(INVISIBLE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }
    private Bitmap asset(String file){
        try(InputStream in=getContext().getAssets().open(file)){
            BitmapFactory.Options o=new BitmapFactory.Options();
            // Drawn, never edited. One GPU copy is enough.
            if(android.os.Build.VERSION.SDK_INT>=26)o.inPreferredConfig=Bitmap.Config.HARDWARE;
            Bitmap b=BitmapFactory.decodeStream(in,null,o);
            if(b!=null)b.prepareToDraw();
            return b;
        }catch(Exception|OutOfMemoryError unavailable){return null;}
    }
    void sky(int i){
        if(i<0||i>=SKIES.length||i==skyIndex)return;
        skyIndex=i;
        worker.execute(()->{
            Bitmap bitmap=asset(SKIES[i]);
            post(()->{if(i==skyIndex){sky=bitmap;grounds[ground].invalidate();}});
        });
    }
    void trim(){
        java.util.Arrays.fill(layouts,null);
        java.util.Arrays.fill(layoutText,null);
        rims.clear();buddy=null;
        if(!active||!sky(model)){skyIndex=-1;sky=null;}
    }
    void destroy(){destroyed=true;skyIndex=-1;worker.shutdownNow();}
    private final float[] actionEdges=new float[6],tabEdges=new float[TAB_WIDTHS.length];
    private int actionCount;
    int actionAt(float x){for(int i=0;i<actionCount;i++)if(x<=actionEdges[i])return i;return -1;}
    int tabAt(float x){
        if(x<tabEdges[0]-TAB_WIDTHS[0])return -1;
        for(int i=0;i<tabEdges.length;i++)if(x<=tabEdges[i])return i;
        return -1;
    }
    boolean overflow(String text){
        font(ROW_FONT,Typeface.DEFAULT,0xfff3f4f6);p.setLetterSpacing(-.013f);
        return wrap(text,653,4,1.22f).getLineCount()>3;
    }
    int copyLimit(String text){
        font(ROW_FONT,Typeface.DEFAULT,WHITE);
        return Math.max(0,wrap(text,630,1000,1.26f).getHeight()-346);
    }
    void slide(String url){
        if(!active||model.optBoolean("apps")||model.optBoolean("related"))return;
        slide=url;
        refreshImage();
    }
    /** A decoded picture has arrived. It dissolves over whatever stood in for it. */
    void pictureReady(){
        if(model==null||!"details".equals(model.optString("mode")))return;
        Ground front=grounds[ground];
        if(front.shown==null||front.picture.equals(pictureName()))return;
        // During the page change the new picture simply joins the running fade.
        if(front.moving||!active){front.invalidate();return;}
        String look=front.look;
        swapGround(model,look,Motion.start(Motion.SCENE,android.os.SystemClock.uptimeMillis()));
    }
    private String pictureName(){
        boolean related=model.optBoolean("related");
        if(art.extra(extra,!related&&!slide.isEmpty())!=null)return "x"+extra;
        return art.current(model.optString("art"))!=null?"a"+model.optString("art"):"";
    }
    private void auxiliary(String url){
        if(url.equals(extra))return;
        extra=url;
        art.auxiliary(url);
    }
    private void refreshImage(){
        String url=model.optString("art");
        if(model.optBoolean("related"))auxiliary(url.isEmpty()?model.optString("poster"):url);
        else if(!slide.isEmpty())auxiliary(slide);
        else auxiliary(url.isEmpty()||model.optBoolean("failed")?model.optString("poster"):"");
    }
    void display(JSONObject next,boolean high,int kind){
        String mode=next.optString("mode");
        boolean entering=model==null||!model.optString("mode").equals(mode);
        dialog(next.has("sheet")?next:null);
        if(!entering&&mode.equals("apps")&&next.optBoolean("nav")==model.optBoolean("nav")&&
            next.optString("time").equals(model.optString("time"))&&next.optString("date").equals(model.optString("date"))&&
            next.optInt("scene")==model.optInt("scene")&&next.optString("empty").equals(model.optString("empty"))&&
            next.optBoolean("stars")==model.optBoolean("stars")&&contrast==high&&kind==Transition.NONE)return;
        if(!entering&&mode.equals("shelf")&&next.optInt("tab")!=6&&next.optInt("tab")==model.optInt("tab")&&
           next.optBoolean("active")==model.optBoolean("active")&&next.optString("empty").equals(model.optString("empty"))&&contrast==high&&kind==Transition.NONE)return;
        if(entering||!next.optString("art").equals(model.optString("art")))slide="";
        if(!next.has("url")){matrix=null;pairing="";}
        if(entering&&mode.equals("saver"))orbitStart=android.os.SystemClock.uptimeMillis();
        model=next;
        contrast=high;
        active=true;
        if(!mode.equals("shelf")&&!mode.equals("details"))sky(model.optInt("scene",0));
        if(model.has("bar"))bar.bind(model.optString("bar"),0,false,high);
        if(model.optBoolean("grid"))loadSettings();
        boolean dynamic=mode.equals("saver")||model.has("keys");
        overlay.setVisibility(dynamic?VISIBLE:INVISIBLE);
        if(dynamic)keyFocus(model.optInt("ky"),model.optInt("kx"));
        if(mode.equals("details"))refreshImage();else auxiliary("");
        setVisibility(VISIBLE);
        int ms=kind==Transition.NONE?0:Motion.start(Motion.PAGE,android.os.SystemClock.uptimeMillis());
        String look=look(next);
        if(!look.equals(grounds[ground].look))swapGround(next,look,ms);
        else grounds[ground].shown=next;
        if(kind!=Transition.NONE||sheets[sheet].shown==null)swapSheet(next,kind,ms);
        else{sheets[sheet].shown=next;sheets[sheet].invalidate();}
        sheets[sheet].first|=entering;
        if(dynamic&&kind!=Transition.NONE&&ms>0){
            // The selected key is a separate layer and travels with its keyboard.
            float unit=getWidth()/1280f;
            overlay.animate().cancel();
            overlay.setAlpha(.3f);
            overlay.setTranslationY(Transition.y(kind)*unit);
            overlay.animate().alpha(1).translationY(0).setDuration(ms).setInterpolator(Motion.OUT).start();
        }
    }
    private void ground(){
        String mode=model.optString("mode");
        if(sky(model)){
            skyBackground();
            c.drawColor(model.has("keys")?0x70050914:mode.equals("saver")?0x55050915:mode.equals("panel")?0x79040a14:0);
        }else if(mode.equals("home")){
            c.save();c.clipRect(0,0,1280,487);
            gradient(homeSide);
            gradient(homeBottom);
            c.restore();
        }else if(mode.equals("details")){
            c.drawColor(0xff0b0c11);
            background(model.optBoolean("related"));
        }else{
            gradient(shelfSide);
            gradient(shelfBottom);
        }
    }
    private void content(){
        switch(model.optString("mode")){
            case "home":home();break;
            case "search":if(model.has("keys"))keyboard();else shelf(true);break;
            case "shelf":shelf(false);break;
            case "apps":apps();break;
            case "saver":break;
            case "details":
                if(model.optBoolean("related"))related();else details();
                break;
            default:panel();
        }
    }
    private void fill(int color){p.setColor(color);p.setStyle(Paint.Style.FILL);}
    private final Shader homeSide=fade(295,0,1010,0,0xff101117,0xc111141c,0x40161924,0x00262e3e);
    private final Shader homeBottom=fade(0,0,0,487,0x90070911,0,0,0x610a0b10,0xff090a0f);
    private final Shader shelfSide=fade(474,0,1190,0,0xff101117,0xf9171920,0x50181620,0x10121620);
    private final Shader shelfBottom=fade(0,96,0,435,0x19262d40,0xff0b0c11);
    private final Shader relatedSide=fade(0,0,1130,0,0xff101117,0xff171920,0x15121620);
    private final Shader relatedBottom=fade(0,135,0,435,0x00101117,0xff0b0c11);
    private final Shader detailBottom=fade(0,280,0,720,0x00090a0f,0x6e0d0f16,0xd9090a0f);
    private final Shader detailSide=fade(128,0,986,0,0xff0b0c10,0xc90b0d12,0x63101218,0x00101218);
    private final android.util.SparseArray<Shader> veils=new android.util.SparseArray<>();
    private static Shader fade(float x,float y,float a,float b,int... colors){
        return new LinearGradient(x,y,a,b,colors,null,Shader.TileMode.CLAMP);
    }
    private void gradient(Shader shader){
        fill(WHITE);
        p.setShader(shader);
        c.drawRect(screen,p);
        p.setShader(null);
    }
    private void glass(float x,float y,float w,float h,float r,boolean selected){
        fill(selected?(contrast?WHITE:0xd9ffffff):(contrast?0xe5060a13:0x20ffffff));
        c.drawRoundRect(x,y,x+w,y+h,r,r,p);
        if(!selected){
            int height=Math.round(h);
            Shader rim=rims.get(height);
            if(rim==null){
                rim=new LinearGradient(0,0,0,height,new int[]{0x66ffffff,0x24ffffff,0x38ffffff},
                    null,Shader.TileMode.CLAMP);
                rims.put(height,rim);
            }
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.3f);p.setColor(WHITE);
            p.setShader(rim);
            c.save();c.translate(x,y);
            c.drawRoundRect(0,0,w,h,r,r,p);
            c.restore();p.setShader(null);
            p.setStyle(Paint.Style.FILL);
        }
    }
    private void font(float size,Typeface face,int color){
        fill(color);p.setTypeface(face);p.setTextSize(size);p.setLetterSpacing(-.025f);
    }
    private void line(String s,float x,float cy,float width){
        if(width<=0)return;
        String t=TextUtils.ellipsize(s,p,width,TextUtils.TruncateAt.END).toString();
        c.drawText(t,x,cy-(p.ascent()+p.descent())/2,p);
    }
    private StaticLayout wrap(String s,int width,int lines,float spacing){
        return wrap(s,width,lines,spacing,Layout.Alignment.ALIGN_NORMAL);
    }
    private StaticLayout wrap(String s,int width,int lines,float spacing,Layout.Alignment alignment){
        // A bounded ring keeps text shaping off the focus path without retaining a catalog.
        for(int i=0;i<layouts.length;i++){
            StaticLayout cached=layouts[i];
            if(cached==null||layoutLines[i]!=lines||cached.getWidth()!=width||cached.getAlignment()!=alignment||
               cached.getSpacingMultiplier()!=spacing)continue;
            TextPaint old=cached.getPaint();
            if(old.getTextSize()==p.getTextSize()&&old.getLetterSpacing()==p.getLetterSpacing()&&
               old.getColor()==p.getColor()&&old.getTypeface()==p.getTypeface()&&
               s.equals(layoutText[i]))return cached;
        }
        StaticLayout layout=makeLayout(s,width,lines,spacing,alignment);
        if(s.length()<=4096){
            layouts[layoutCursor]=layout;
            layoutText[layoutCursor]=s;
            layoutLines[layoutCursor]=lines;
            layoutCursor=(layoutCursor+1)%layouts.length;
        }
        return layout;
    }
    private StaticLayout makeLayout(String s,int width,int lines,float spacing,Layout.Alignment alignment){
        return StaticLayout.Builder.obtain(s,0,s.length(),new TextPaint(p),width)
            .setAlignment(alignment)
            .setIncludePad(false).setMaxLines(lines).setLineSpacing(0,spacing)
            .setEllipsize(TextUtils.TruncateAt.END).build();
    }
    private StaticLayout heading(String title,int width,float size,float spacing,float letterSpacing){
        font(size,Typeface.DEFAULT_BOLD,WHITE);p.setLetterSpacing(letterSpacing);
        StaticLayout layout=wrap(title,width,2,spacing);
        if(layout.getEllipsisCount(layout.getLineCount()-1)==0)return layout;
        p.setTextSize(39);
        return wrap(title,width,2,spacing);
    }
    private void draw(StaticLayout layout,float x,float y){
        c.save();c.translate(x,y);layout.draw(c);c.restore();
    }
    private void icon(String glyph,float x,float y,float size,boolean selected){
        if(icons==null)return;
        int n,angle=0;
        switch(glyph){
            case "search":n=17;break;case "info":n=0;break;case "add":n=1;break;case "check":n=2;break;
            case "play":n=3;break;case "clip":n=4;break;case "star":n=5;break;
            case "eye":n=6;break;case "up":n=7;break;case "down":n=7;angle=180;break;
            case "arrow":n=7;angle=90;break;case "back":n=8;break;default:return;
        }
        int a=n%5*64,b=n/5*64;
        c.save();c.translate(x,y);c.rotate(angle);
        fill(WHITE);
        if(selected)p.setColorFilter(dark);
        float h=size/2;
        source.set(a,b,a+64,b+64);target.set(-h,-h,h,h);
        c.drawBitmap(icons,source,target,p);
        p.setColorFilter(null);c.restore();
    }
    private void skyBackground(){
        fill(WHITE);
        if(sky!=null)c.drawBitmap(sky,null,screen,p);else c.drawColor(0xff0a1426);
        String theme=model.optString("light");
        int veil="night".equals(theme)?0x68020921:"dawn".equals(theme)?0x3b3153aa:"dusk".equals(theme)?0x46103864:0x2112698d;
        Shader tint=veils.get(veil);
        if(tint==null){tint=fade(507,-92,773,812,veil,0,0,0xff071625);veils.put(veil,tint);}
        gradient(tint);
        if(model.optBoolean("stars")){
            fill(0x90ffffff);
            for(int i=0;i<STARS.length;i+=2)c.drawCircle(STARS[i],STARS[i+1],1.2f,p);
        }
    }
    private void header(){
        JSONArray cells=model.optJSONArray("bar");
        if(cells!=null&&cells.length()>=4){
            float left=(float)cells.optJSONArray(0).optDouble(0)*1280-5;
            fill(0x380b0c11);c.drawRoundRect(left,32,1210,87,28,28,p);
            glass(left,32,1210-left,55,28,false);
            if(!model.optBoolean("nav"))bar.idle(c,1280);
        }
    }
    private void apps(){
        header();
        font(111,LIGHT,WHITE);p.setLetterSpacing(-.056f);
        c.drawText(model.optString("time"),65,224,p);
        font(24,Typeface.DEFAULT,0xffe3f0ff);line(model.optString("date"),70,260,850);
        glass(50,354,1180,299,33,false);
        font(20,Typeface.DEFAULT,WHITE);
        line(model.optString("empty"),70,400,1100);
    }
    private void home(){
        header();
        JSONObject first=model.optJSONObject("item");
        if(first==null){
            font(42,Typeface.DEFAULT_BOLD,WHITE);
            line(model.optBoolean("failed")?"Katalog nicht erreichbar":"SchleimOS",70,234,1000);
            if(model.optBoolean("failed")){font(21,MEDIUM,WHITE);line("OK zum Wiederholen oder ↑ für deine Apps.",70,298,880);}
            return;
        }
        String title=first.optString("title");
        StaticLayout heading=heading(title,615,title.length()>19?50:62,.92f,-.057f);
        font(18.7f,Typeface.DEFAULT,0xffe4e9f2);
        StaticLayout summary=wrap(first.optString("synopsis"),547,3,1.15f);
        float y=262-(heading.getHeight()+summary.getHeight()+104)/2f;
        draw(heading,70,y);y+=heading.getHeight()+23;
        String provider=model.optString("provider");
        font(16,MEDIUM,WHITE);
        float left=70;
        if(!provider.isEmpty()){
            float w=Math.min(168,p.measureText(provider)+22);
            glass(left,y-14,w,28,8,false);
            font(16,MEDIUM,WHITE);line(provider,left+10,y,w-18);left+=w+11;
        }
        font(16,MEDIUM,WHITE);
        String score=first.optDouble("rating",0)>0?String.format(java.util.Locale.GERMAN,"IMDb %.1f",first.optDouble("rating")):"";
        JSONArray genres=first.optJSONArray("genres");
        String meta=first.optString("type")+"   "+Launcher.join(first.optString("year"),first.optInt("duration")>0?first.optInt("duration")+" Min.":"",
            genres==null?"":genres.optString(0),genres==null?"":genres.optString(1)).replace("   ·   ","  ·  ");
        float width=Math.min(p.measureText(meta)+2,680-left-(score.isEmpty()?0:82));
        line(meta,left,y,width);
        if(!score.isEmpty()){
            float x=left+width+10;
            glass(x,y-11,70,22,6,false);font(13.7f,MEDIUM,WHITE);line(score,x+6,y,60);
        }
        y+=27;draw(summary,70,y);y+=summary.getHeight()+25;
        for(int i=0;i<2;i++){
            boolean on=!model.optBoolean("nav")&&model.optInt("hero")==i;
            boolean saved=model.optBoolean("saved");
            float x=70+i*157;
            glass(x-(on?4:0),y-25,i==0?146:161,50,27,on);
            icon(i==0?"info":saved?"check":"add",x+33,y,26,on);
            font(18.2f,MEDIUM,on?INK:WHITE);
            line(i==0?"Details":saved?"Gemerkt":"Merkliste",x+54,y,104);
        }
        font(27,Typeface.DEFAULT_BOLD,WHITE);line("Entdecken",70,456,600);
    }
    private void shelf(boolean search){
        if(search){
            JSONArray meta=model.optJSONArray("meta");
            if(meta!=null){
                font(40,Typeface.DEFAULT_BOLD,WHITE);line(meta.optString(1),73,64,1135);
                font(17,MEDIUM,WHITE);line(meta.optString(7),73,112,1135);
            }
        }else{
            int total=0;
            for(int width:TAB_WIDTHS)total+=width;
            float x=640-total/2f;
            glass(x-4,33,total+8,55,28,false);
            int tab=model.optInt("tab");
            for(int i=0;i<TAB_WIDTHS.length;i++){
                float w=TAB_WIDTHS[i];
                boolean selected=tab==i&&!model.optBoolean("active");
                if(tab==i)glass(x,38,w,45,24,selected);
                if(i==7)icon("search",x+w/2,60,24,selected);
                else{
                    font(18,MEDIUM,selected?INK:WHITE);
                    String text=Launcher.TABS[i];
                    line(text,x+Math.max(6,(w-p.measureText(text))/2),60,w-12);
                }
                tabEdges[i]=x+=w;
            }
            if(tab==6){
                font(31,Typeface.DEFAULT_BOLD,WHITE);line("Meine Dienste",70,139,1120);
                for(int i=0;i<15;i++){
                    boolean on=model.optBoolean("active")&&model.optInt("index")==i;
                    boolean enabled=Launcher.find(model.optJSONArray("services"),Launcher.CODES[i])>=0;
                    float left=70+i%5*231,top=211+i/5*125;
                    glass(left,top,212,105,19,on);
                    font(19,MEDIUM,on?INK:WHITE);line(Launcher.SERVICES[i],left+13,top+42,185);
                    font(16,MEDIUM,on?INK:0xff94ffde);line(enabled?"✓ Ausgewählt":"Hinzufügen",left+13,top+74,185);
                }
            }
        }
        String empty=model.optString("empty");
        if(!empty.isEmpty()){
            font(24,MEDIUM,WHITE);
            StaticLayout message=wrap(empty,1060,3,1.15f,Layout.Alignment.ALIGN_CENTER);
            draw(message,110,352-message.getHeight()/2f);
        }
        if(!model.has("services"))return;
        String help="OK   Auswählen          ↑   Kategorien";
        font(14,MEDIUM,WHITE);
        float w=p.measureText(help);
        glass(620-w/2,662,w+40,33,17,false);
        fill(WHITE);line(help,640-w/2,679,w+3);
    }
    private void keyboard(){
        String query=model.optString("query");
        float top=query.isEmpty()?273:113;
        glass(225,top-77,830,65,33,false);
        icon("search",262,top-45,25,false);
        font(29,MEDIUM,WHITE);line(query.isEmpty()?"Filme und Serien suchen":query,296,top-45,730);
        glass(225,top,830,240,30,false);
        for(int j=0;j<4;j++){
            String row=model.optJSONArray("keys").optString(j);
            for(int i=0;i<row.length();i++)drawKey(j,i,false);
        }
        if(!query.isEmpty()&&model.optInt("count")==0){
            font(23,MEDIUM,WHITE);
            line(query.length()<2?"Mindestens zwei Zeichen eingeben":"Keine Treffer",420,top+296,660);
        }
    }
    private void drawKey(int j,int i,boolean on){
        String row=model.optJSONArray("keys").optString(j);
        if(i<0||i>=row.length())return;
        float w=830f/row.length(),x=225+i*w,y=(model.optString("query").isEmpty()?273:113)+60*j;
        if(on)glass(x+4,y+4,w-8,52,25,true);
        String label=j==3?KEY_ACTIONS[i]:row.substring(i,i+1);
        font(22,MEDIUM,on?INK:WHITE);line(label,x+(w-p.measureText(label))/2,y+30,w);
    }
    private static final float[][] ROUTE={
        {0,65,54,8,21},{18,73,17,7,54},{37.2f,39,8,28,63},{55.2f,8,16,57,56},
        {74.4f,10,55,59,20},{97.2f,36,63,35,10},{120,65,54,8,21}
    };
    private android.graphics.drawable.Drawable buddy;
    private long orbitStart;
    private boolean awake,orbitMotion;
    void orbit(boolean foreground,boolean motion){
        awake=foreground;orbitMotion=motion;
        if(model!=null&&"saver".equals(model.optString("mode")))overlay.invalidate();
    }
    private void saver(){
        boolean moving=awake&&orbitMotion&&isShown()&&hasWindowFocus();
        double elapsed=(android.os.SystemClock.uptimeMillis()-orbitStart)/1000.0;
        float t=moving?(float)(elapsed%120):System.currentTimeMillis()/60000%2==0?0:55.2f;
        int i=1;
        while(ROUTE[i][0]<t)i++;
        float[] a=ROUTE[i-1],b=ROUTE[i];
        float f=.5f-.5f*(float)Math.cos(Math.PI*(t-a[0])/(b[0]-a[0]));
        float x=(a[3]+(b[3]-a[3])*f)*12.8f,y=(a[4]+(b[4]-a[4])*f)*7.2f;
        font(112,LIGHT,WHITE);line(model.optString("time"),x,y+69,460);
        font(24,MEDIUM,WHITE);line(model.optString("date"),x+6,y+157,470);
        if(model.optBoolean("mascot")){
            if(buddy==null){
                int id=getResources().getIdentifier("orbit_buddy","drawable",getContext().getPackageName());
                buddy=getContext().getDrawable(id);
                buddy.setBounds(0,0,243,203);
            }
            float hover=moving?(float)Math.cos(2*Math.PI*elapsed/11):0;
            c.save();
            c.translate((a[1]+(b[1]-a[1])*f)*12.8f,(a[2]+(b[2]-a[2])*f)*7.2f+9*hover);
            c.rotate(-.5f-12.5f*hover,121.5f,101.5f);
            buddy.draw(c);c.restore();
        }
        if(moving)overlay.postInvalidateDelayed(84);
    }
    private Bitmap settingsIcons;
    private String pairing="";
    private boolean[][] matrix;
    private void panel(){
        JSONArray rows=model.optJSONArray("rows");
        int selected=model.optInt("selected");
        String title=model.optString("heading");
        if(model.optBoolean("grid")){
            glass(MARGIN,35,1280-2*MARGIN,75,38,selected<0);
            icon("search",113,72,29,selected<0);
            font(26,MEDIUM,selected<0?INK:WHITE);line(title,149,72,990);
            for(int i=0;i<rows.length();i++){
                JSONObject row=rows.optJSONObject(i);
                float x=MARGIN+i%5*230,y=126+i/5*166;
                int id=row.optInt("id"),a=id%5*162,b=id/5*162;
                boolean on=i==selected;
                glass(x,y,218,154,26,on);
                if(settingsIcons!=null){
                    fill(WHITE);
                    source.set(a,b,a+162,b+162);target.set(x+70,y+8,x+148,y+86);
                    c.drawBitmap(settingsIcons,source,target,p);
                }
                font(18,MEDIUM,on?INK:WHITE);
                StaticLayout text=wrap(row.optString("label"),204,2,1.04f,Layout.Alignment.ALIGN_CENTER);
                draw(text,x+7,y+112-text.getHeight()/2f);
            }
            return;
        }
        boolean small=model.optBoolean("quick");
        float w=small?550:598,x=small?(1280-w)/2:1280-MARGIN-w;
        if(small){fill(0xd8101626);c.drawRoundRect(x,35,x+w,684,38,38,p);}
        glass(x,35,w,649,38,false);
        font(32,Typeface.DEFAULT_BOLD,WHITE);
        if(p.measureText(title)>w-68){
            p.setTextSize(25);
            StaticLayout heading=wrap(title,(int)w-68,2,1.04f);
            draw(heading,x+34,81-heading.getHeight()/2f);
        }else line(title,x+34,81,w-68);
        int start=Math.max(0,selected-7);
        for(int i=start;i<Math.min(start+8,rows.length());i++){
            JSONObject row=rows.optJSONObject(i);boolean on=i==selected;
            float y=126+(i-start)*60;
            if(on)glass(x+18,y,w-36,55,28,true);
            String value=row.optString("value");
            font(18,MEDIUM,on?INK:0xff94ffde);
            float width=Math.min(220,p.measureText(value));
            line(value,x+w-37-width,y+28,width+2);
            font(ROW_FONT,MEDIUM,on?INK:WHITE);
            String label=row.optString("label");
            if(p.measureText(label)>w-84-width){
                p.setTextSize(CAPTION_FONT);
                StaticLayout copy=wrap(label,(int)(w-84-width),2,1.04f);
                draw(copy,x+36,y+28-copy.getHeight()/2f);
            }else line(label,x+36,y+28,w-84-width);
        }
        font(CAPTION_FONT,Typeface.DEFAULT,WHITE);
        draw(wrap(model.optString("hint"),(int)w-68,3,1.13f),x+34,612);
        if(!small){
            font(26,MEDIUM,WHITE);
            String url=model.optString("url");
            if(!url.equals(pairing)){pairing=url;matrix=new PairCode().encode(url);}
            // A panel can contain a pairing PIN or backup code. Never retain it in the layout cache.
            draw(makeLayout(model.optString("description"),485,matrix==null?12:7,1.2f,
                Layout.Alignment.ALIGN_NORMAL),MARGIN,matrix==null?187:405);
            if(matrix!=null){
                fill(WHITE);c.drawRect(115,63,412,360,p);fill(Color.BLACK);
                for(int j=0;j<25;j++)for(int i=0;i<25;i++)if(matrix[j][i])
                    c.drawRect(151+9*i,99+9*j,160+9*i,108+9*j,p);
            }
        }
    }
    private void background(boolean related){
        Bitmap b=art.extra(extra,!related&&!slide.isEmpty());
        if(b==null&&!related){
            b=art.current(model.optString("art"));
            if(b==null&&art.failed(model.optString("art")))auxiliary(model.optString("poster"));
        }
        grounds[ground].picture=pictureName();
        if(b==null)b=scene.apply(model.optString("art"));
        // The travelling poster already shows it on the title page.
        if(b!=null&&!related&&b.getHeight()>b.getWidth())b=null;
        if(b!=null){
            float w=related?806:1152,h=related?435:720;
            float scale=Math.max(w/b.getWidth(),h/b.getHeight());
            float bw=b.getWidth()*scale,bh=b.getHeight()*scale;
            float x=1280-w+(w-bw)/2,y=(h-bh)*(related?.30f:.25f);
            fill(WHITE);
            c.save();c.clipRect(1280-w,0,1280,h);
            if(b.getHeight()>b.getWidth())target.set(896,42,1165,446);
            else target.set(x,y,x+bw,y+bh);
            c.drawBitmap(b,null,target,p);
            c.restore();
        }
        if(related){
            gradient(relatedSide);
            gradient(relatedBottom);
        }else{
            c.drawColor(0x21668ad0);
            gradient(detailBottom);
            gradient(detailSide);
        }
    }
    private void details(){
        int row=model.optInt("y"),index=model.optInt("x");
        glass(70,40,53,47,24,row==0);
        icon("back",97,63,23,row==0);
        String title=model.optString("title"),summary=model.optString("summary");
        font(ROW_FONT,Typeface.DEFAULT,0xfff3f4f6);p.setLetterSpacing(-.013f);
        StaticLayout copy=wrap(summary,653,3,1.22f);
        float bottom=385;
        if(!summary.isEmpty()){
            bottom-=copy.getHeight();
            draw(copy,70,bottom);
            bottom-=13;
        }
        StaticLayout heading=heading(title,755,title.length()>35?50:64,.91f,-.047f);
        bottom-=heading.getHeight();
        draw(heading,68,bottom);
        float y=bottom-22,x=70;
        String type=model.optString("type"),facts=model.optString("facts"),score=model.optString("score");
        if(!type.isEmpty()){
            font(16,MEDIUM,WHITE);
            float w=p.measureText(type)+20;
            glass(x,y-13,w,26,9,false);
            fill(WHITE);
            line(type,x+10,y,w-18);x+=w+14;
        }
        font(18.3f,MEDIUM,WHITE);p.setLetterSpacing(-.012f);
        line(facts,x,y,499);x+=Math.min(499,p.measureText(facts))+17;
        if(!score.isEmpty()){
            icon("star",x+9,y,18,false);font(18.3f,MEDIUM,WHITE);
            line(score,x+23,y,230);x+=p.measureText(score)+37;
        }
        if(model.optBoolean("seen"))icon("check",x+11,y,18,false);
        JSONArray actions=model.optJSONArray("actions");
        if(actions==null)return;
        float pad=actions.length()>=6?16:21;
        x=70;
        actionCount=actions.length();
        for(int i=0;i<actions.length();i++){
            JSONArray action=actions.optJSONArray(i);
            String label=action.optString(1);
            boolean on=row==1&&index==i;
            font(19.6f,MEDIUM,WHITE);
            float w=Math.min(i==0?346:307,p.measureText(label)+2*pad+32);
            float d=on?w*.0205f:0;
            glass(x-d,on?409:412,w+2*d,on?57:55,30,on);
            icon(action.optString(0),x+pad+11,439,22,on);
            font(19.6f,MEDIUM,on?INK:i==actions.length()-1&&model.optBoolean("seen")?0xff94ffde:WHITE);
            line(label,x+pad+31,439,w-pad-34);
            x+=w+12;actionEdges[i]=x-6;
        }
        font(25,Typeface.DEFAULT_BOLD,WHITE);
        line("Anbieter in Deutschland",70,520,900);
        JSONArray offers=model.optJSONArray("offers");
        int count=offers.length();
        glass(60,550,count==0?1160:count*287.36f+10,104,26,false);
        if(count==0){
            font(20,Typeface.DEFAULT,WHITE);
            line("Für diesen Titel ist aktuell kein Angebot gelistet.",86,602,1100);
        }
        int selected=row==2?index-model.optInt("start"):-1;
        for(int i=0;i<count;i++){
            JSONArray offer=offers.optJSONArray(i);
            x=70+i*287.36f;
            boolean on=i==selected;
            if(on)glass(x-3,559,284,86,17,true);
            if(i>0&&!on&&i-1!=selected){
                fill(0x30ffffff);c.drawRect(x-6,578,x-5,626,p);
            }
            font(21.4f,Typeface.DEFAULT_BOLD,on?INK:WHITE);
            line(offer.optString(0),x+17,589,216);
            font(16.4f,Typeface.DEFAULT,on?0xff393b42:0xfff3f4f6);
            line(offer.optString(1),x+17,617,216);
            icon(offer.optString(2),x+251,602,20,on);
        }
        font(20,MEDIUM,0xffe4e6ed);
        line("Ähnliche Titel",70,684,200);
        icon("down",70+p.measureText("Ähnliche Titel")+17,684,22,false);
    }
    private void sheet(int index){
        String text=model.optString("copy");
        font(ROW_FONT,Typeface.DEFAULT,WHITE);
        StaticLayout copy=wrap(text,630,1000,1.26f);
        float height=Math.min(346,copy.getHeight());
        float h=text.isEmpty()?201:height+201,y=(720-h)/2;
        fill(0xe3262830);c.drawRoundRect(288,y,992,y+h,27,27,p);
        glass(288,y,704,h,27,false);
        font(28,Typeface.DEFAULT_BOLD,WHITE);
        String title=model.optString("sheet");
        if(p.measureText(title)>630){
            p.setTextSize(23);
            StaticLayout heading=wrap(title,630,2,1.04f);
            draw(heading,325,y+43-heading.getHeight()/2f);
        }else line(title,325,y+48,630);
        if(!text.isEmpty()){
            c.save();c.clipRect(325,y+85,957,y+85+height);
            float offset=Math.min(copy.getHeight()-height,(float)model.optDouble("scroll",0)*1280);
            draw(copy,325,y+85-offset);c.restore();
            glass(325,y+h-88,166,55,28,true);
            font(20,MEDIUM,INK);line("Schließen",365,y+h-61,120);
        }else{
            for(int i=0;i<5;i++){
                float x=325+i*84;
                glass(x,y+90,72,72,21,index==i);
                icon("star",x+36,y+126,38,index==i);
                if(index==5||i>index){fill(0x89262830);c.drawRoundRect(x,y+90,x+72,y+162,21,21,p);}
            }
            if(model.optBoolean("remove")){
                glass(747,y+99,145,54,27,index==5);
                font(20,MEDIUM,index==5?INK:WHITE);line("Entfernen",774,y+126,115);
            }
        }
    }
    private void related(){
        icon("up",81,52,22,false);
        font(20,MEDIUM,WHITE);
        line("Ähnlich wie „"+model.optString("title")+"“",101,52,1080);
        JSONArray cards=model.optJSONArray("cards");
        if(cards==null){
            String message=model.optString("message");
            line(message,640-p.measureText(message)/2,322,1100);
            if(model.optBoolean("retry")){
                glass(512,364,256,55,27,true);font(20,MEDIUM,INK);
                line("Erneut versuchen",560,392,200);
            }
            return;
        }
        font(47,Typeface.DEFAULT_BOLD,WHITE);line(model.optString("name"),70,140,1139);
        font(18.4f,Typeface.DEFAULT,WHITE);line(model.optString("facts"),70,186,1139);
        draw(wrap(model.optString("summary"),704,2,1.22f),70,213);
        for(int i=0;i<cards.length();i++){
            JSONArray card=cards.optJSONArray(i);
            float x=70+i*231.68f;
            font(19,Typeface.DEFAULT_BOLD,WHITE);line(card.optString(0),x,647,212);
            font(15.6f,Typeface.DEFAULT,0xffc5c6cf);line(card.optString(1),x,672,212);
        }
    }
}
