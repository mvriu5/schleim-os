package de.schleimos.tv;

import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.FrameMetrics;
import android.view.Window;
import java.util.function.BiConsumer;

/** Samples only frames already drawn by Android. Only changes reach the controller. */
final class FrameMonitor {
    private final Window window;
    private final BiConsumer<Integer,Integer> report;
    private final HandlerThread thread=new HandlerThread("SchleimOS frames");
    private final Handler worker;
    private final Handler main=new Handler(android.os.Looper.getMainLooper());
    private volatile Session session;

    FrameMonitor(Window window,BiConsumer<Integer,Integer> report){
        this.window=window;
        this.report=report;
        thread.start();
        worker=new Handler(thread.getLooper());
    }
    void start(){
        if(session!=null)return;
        Session current=session=new Session();
        window.addOnFrameMetricsAvailableListener(current,worker);
        if(Build.VERSION.SDK_INT>=29){
            try{
                current.unsubscribe=Thermal.listen(window.getContext().getSystemService(PowerManager.class),current);
            }catch(RuntimeException unsupported){/* Vendor without a thermal status service. */}
        }
        worker.post(current::publish);
    }
    void stop(){
        if(session==null)return;
        Session old=session;
        session=null;
        window.removeOnFrameMetricsAvailableListener(old);
        if(old.unsubscribe!=null){
            try{old.unsubscribe.run();}catch(RuntimeException unavailable){/* Service disconnected. */}
        }
        worker.removeCallbacksAndMessages(null);
    }
    void memory(){
        Session active=session;
        if(active!=null)worker.post(()->{active.policy.memory(SystemClock.uptimeMillis());active.publish();});
    }
    void destroy(){stop();thread.quitSafely();}

    private final class Session implements Window.OnFrameMetricsAvailableListener {
        final FramePolicy policy=new FramePolicy();
        long lastVsync;
        int pressure=-1,heat,lastHeat=-1;
        Runnable unsubscribe;
        final Runnable recovery=()->{
            policy.quiet(SystemClock.uptimeMillis());
            if(pressure==policy.level())schedule();
            else publish();
        };
        void schedule(){
            worker.removeCallbacks(recovery);
            if(session==this&&policy.level()>0)worker.postDelayed(recovery,policy.remaining(SystemClock.uptimeMillis()));
        }
        void publish(){
            int next=policy.level(),floor=heat;
            if(pressure==next&&lastHeat==floor)return;
            pressure=next;lastHeat=floor;
            schedule();
            main.post(()->{if(session==this)report.accept(next,floor);});
        }
        @Override public void onFrameMetricsAvailable(Window ignored,FrameMetrics data,int dropped){
            if(data.getMetric(FrameMetrics.FIRST_DRAW_FRAME)!=0)return;
            long now=SystemClock.uptimeMillis();
            if(policy.sampleDue(now))policy.cpu(now,android.os.Process.getElapsedCpuTime());
            policy.dropped(dropped,now);
            // The duration includes waiting for the display, so a full pipeline looks slow
            // although every refresh is served. Only a gap between two refreshes is a real miss.
            long vsync=Build.VERSION.SDK_INT>=26?data.getMetric(FrameMetrics.VSYNC_TIMESTAMP):0;
            long gap=vsync-lastVsync;
            lastVsync=vsync;
            policy.frame(data.getMetric(FrameMetrics.TOTAL_DURATION),now,
                Motion.active(now)&&gap>28000000L&&gap<200000000L);
            publish();
        }
        void thermal(int status){
            worker.post(()->{heat=FramePolicy.thermalFloor(status);publish();});
        }
    }
    // Keep references to API 29 types out of the Fire OS 7 class loader.
    private static final class Thermal {
        static Runnable listen(PowerManager manager,Session session){
            PowerManager.OnThermalStatusChangedListener listener=session::thermal;
            manager.addThermalStatusListener(listener);
            return ()->manager.removeThermalStatusListener(listener);
        }
    }
}
