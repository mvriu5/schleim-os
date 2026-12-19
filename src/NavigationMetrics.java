package de.schleimos.tv;

import android.os.SystemClock;
import android.util.Log;
import android.view.Window;
import java.lang.ref.WeakReference;

/** Opt-in instrumentation. Only fixed view names and timings, never title or query data. */
final class NavigationMetrics {
    private static WeakReference<Window> owner=new WeakReference<>(null);
    private static boolean measuring;
    private static long input;
    private static int lastKind,lastTop,lastImages;

    static void start(Window window,boolean measure,long startedAt){
        owner=new WeakReference<>(window);
        enabled(measure);
        if(measure)Log.i("SchleimNav","setup_ms="+(SystemClock.elapsedRealtime()-startedAt));
    }
    static void enabled(boolean measure){
        measuring=measure;
        input=0;
        lastKind=lastTop=lastImages=-1;
    }
    static void stop(Window window){
        if(owner.get()!=window)return;
        enabled(false);
        owner.clear();
    }
    static void key(int code){
        if(!measuring)return;
        input=System.nanoTime();
    }
    static void grid(int kind,int top,int images,int expected){
        if(!measuring||input==0)return;
        if(lastKind==kind&&lastTop==top&&lastImages==images)return;
        lastKind=kind;lastTop=top;lastImages=images;
        Log.i("SchleimNav","grid="+kind+" row="+top+" images="+images+"/"+expected+
            " input_ns="+input+" draw_ns="+System.nanoTime());
    }
    static void presented(String name){
        if(!measuring||input==0)return;
        lastKind=-1;
        Log.i("SchleimNav","view="+name+" input_ns="+input+" draw_ns="+System.nanoTime());
    }
}
