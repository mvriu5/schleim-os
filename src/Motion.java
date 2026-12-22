package de.schleimos.tv;

/** One motion language for every surface. Durations are milliseconds, never frame counts.
 * Quality 0 is full, 1 optimized, 2 short, 3 immediate. All setters run on the UI thread. */
final class Motion {
    static final int FOCUS=0, SCROLL=1, DIALOG=2, PAGE=3, HERO=4, SCENE=5;
    private static final int[][] MS={
        {110,110,72,0},{120,110,72,0},{150,140,90,0},{190,180,110,0},{230,220,140,0},{280,260,160,0}};
    // Strong start, calm landing. No overshoot anywhere.
    static final android.animation.TimeInterpolator OUT=Motion::ease;
    static final String[] STYLES={"adaptive","smooth","fast","off"};
    private static volatile int level;
    private static volatile long busyUntil;
    private static boolean system=true;

    static float ease(float t){
        if(t<=0)return 0;
        if(t>=1)return 1;
        float r=1-t;
        return 1-r*r*r;
    }
    static float progress(long now,long start,int duration){
        return duration<=0?1:Math.max(0,Math.min(1,(now-start)/(float)duration));
    }
    /** The user's style takes precedence over load. A hot device still overrides it. */
    static int quality(String style,boolean enabled,int load,int thermal){
        if(!enabled||"off".equals(style))return 3;
        int wanted="smooth".equals(style)?Math.min(load,1):"fast".equals(style)?Math.max(load,2):load;
        return Math.max(0,Math.min(3,Math.max(wanted,thermal)));
    }
    static void level(int quality){level=quality;}
    static int level(){return system?level:3;}
    /** Android's own "animations off" setting always wins. */
    static void system(boolean animations){system=animations;}
    static boolean on(){return level()<3;}
    static int ms(int kind){return MS[kind][level()];}
    /** Lets the frame monitor judge moving frames more strictly than single updates. */
    static int start(int kind,long now){
        int duration=ms(kind);
        if(duration>0)busyUntil=Math.max(busyUntil,now+duration);
        return duration;
    }
    static boolean active(long now){return now<busyUntil;}
    static void stop(){busyUntil=0;}
}
