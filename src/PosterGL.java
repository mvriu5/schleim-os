package de.schleimos.tv;

import android.content.Context;
import android.graphics.*;
import android.opengl.*;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.TextureView;
import java.nio.*;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import static android.opengl.GLES20.*;
import static android.opengl.EGL14.*;

/** Transparent ES 2.0 strip below the Android cursor. No continuous render loop. */
final class PosterGL extends TextureView implements TextureView.SurfaceTextureListener {
    private final IntConsumer presented;
    private final Consumer<PosterGL> failed;
    private Handler worker;
    private Engine engine;
    private Runnable pending;
    private int width,height;
    private Bitmap[] cards;
    private RectF[] boxes;
    private int token;

    PosterGL(Context context,IntConsumer presented,Consumer<PosterGL> failed){
        super(context);
        this.presented=presented;this.failed=failed;
        setOpaque(false);
        setAlpha(0);
        setSurfaceTextureListener(this);
    }
    void render(Bitmap[] images,RectF[] positions,int id){
        cards=images;boxes=positions;token=id;
        if(worker==null)return;
        if(pending!=null)worker.removeCallbacks(pending);
        Engine current=engine;
        int w=width,h=height;
        pending=()->{
            try{
                current.draw(images,positions,w,h);
                post(()->{if(engine==current)presented.accept(id);});
            }catch(RuntimeException error){fail(error);}
        };
        worker.post(pending);
    }
    private void fail(RuntimeException error){
        android.util.Log.w("SchleimRow","GL unavailable, using Canvas",error);
        post(()->failed.accept(this));
    }
    public void onSurfaceTextureAvailable(SurfaceTexture surface,int w,int h){
        HandlerThread thread=new HandlerThread("Poster GL");
        thread.start();
        worker=new Handler(thread.getLooper());
        Engine current=engine=new Engine();
        worker.post(()->{try{current.start(surface);}catch(RuntimeException error){fail(error);}});
        onSurfaceTextureSizeChanged(surface,w,h);
    }
    public void onSurfaceTextureSizeChanged(SurfaceTexture surface,int w,int h){
        width=w;height=h;
        if(cards!=null)render(cards,boxes,token);
    }
    public boolean onSurfaceTextureDestroyed(SurfaceTexture surface){
        Handler owner=worker;
        Engine current=engine;
        engine=null;worker=null;
        if(pending!=null)owner.removeCallbacks(pending);
        owner.post(()->{current.close();surface.release();owner.getLooper().quit();});
        return false;
    }
    public void onSurfaceTextureUpdated(SurfaceTexture surface){}

    private static final class Engine {
        private EGLDisplay display=EGL_NO_DISPLAY;
        private EGLContext context=EGL_NO_CONTEXT;
        private EGLSurface surface=EGL_NO_SURFACE;
        private int program,box;
        private final FloatBuffer quad=ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
        private final int[] textures=new int[5];
        private final Bitmap[] uploaded=new Bitmap[5];
        private static void check(boolean ok){
            if(!ok)throw new IllegalStateException("Poster renderer initialization or draw failed");
        }
        private int shader(int type,String source){
            int shader=glCreateShader(type);
            glShaderSource(shader,source);
            glCompileShader(shader);
            int[] status=new int[1];
            glGetShaderiv(shader,GL_COMPILE_STATUS,status,0);
            check(status[0]!=0);
            return shader;
        }
        void start(SurfaceTexture target){
            display=eglGetDisplay(EGL_DEFAULT_DISPLAY);
            check(display!=EGL_NO_DISPLAY&&eglInitialize(display,null,0,null,0));
            int[] attrs={EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,EGL_SURFACE_TYPE,EGL_WINDOW_BIT,
                EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,EGL_NONE};
            EGLConfig[] cfg=new EGLConfig[1];
            int[] count=new int[1];
            check(eglChooseConfig(display,attrs,0,cfg,0,1,count,0)&&count[0]>0);
            context=eglCreateContext(display,cfg[0],EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
            surface=eglCreateWindowSurface(display,cfg[0],target,new int[]{EGL_NONE},0);
            check(context!=EGL_NO_CONTEXT&&surface!=EGL_NO_SURFACE&&eglMakeCurrent(display,surface,surface,context));
            program=glCreateProgram();
            int vs=shader(GL_VERTEX_SHADER,"attribute vec2 p;uniform vec4 box;varying vec2 uv;"+
                "void main(){uv=p;gl_Position=vec4(box.xy+p*box.zw,0.,1.);}");
            // A single filtered sample plus a soft diagonal reflection on the glass label.
            int fs=shader(GL_FRAGMENT_SHADER,"precision mediump float;uniform sampler2D art;varying vec2 uv;"+
                "void main(){vec4 c=texture2D(art,uv);float a=smoothstep(.70,.74,uv.y)*"+
                "(1.-smoothstep(.72,1.35,uv.x*.52+uv.y));gl_FragColor=vec4(mix(c.rgb,vec3(c.a),a*.10),c.a);}");
            glAttachShader(program,vs);glAttachShader(program,fs);
            glBindAttribLocation(program,0,"p");
            glLinkProgram(program);
            glGetProgramiv(program,GL_LINK_STATUS,count,0);
            check(count[0]!=0);
            glDeleteShader(vs);glDeleteShader(fs);
            glUseProgram(program);
            box=glGetUniformLocation(program,"box");
            quad.put(new float[]{0,0,1,0,0,1,1,1}).position(0);
            glEnableVertexAttribArray(0);
            glVertexAttribPointer(0,2,GL_FLOAT,false,0,quad);
            glGenTextures(5,textures,0);
            for(int texture:textures){
                glBindTexture(GL_TEXTURE_2D,texture);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
            }
        }
        void draw(Bitmap[] images,RectF[] positions,int w,int h){
            check(program!=0);
            glViewport(0,0,w,h);
            glClearColor(0,0,0,0);
            glClear(GL_COLOR_BUFFER_BIT);
            for(int i=0;i<images.length;i++){
                glBindTexture(GL_TEXTURE_2D,textures[i]);
                if(uploaded[i]!=images[i]){
                    GLUtils.texImage2D(GL_TEXTURE_2D,0,images[i],0);
                    uploaded[i]=images[i];
                }
                RectF b=positions[i];
                glUniform4f(box,2*b.left/w-1,1-2*b.top/h,2*b.width()/w,-2*b.height()/h);
                glDrawArrays(GL_TRIANGLE_STRIP,0,4);
            }
            check(glGetError()==GL_NO_ERROR&&eglSwapBuffers(display,surface));
        }
        void close(){
            if(display==EGL_NO_DISPLAY)return;
            if(program!=0){glDeleteTextures(5,textures,0);glDeleteProgram(program);}
            eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
            if(surface!=EGL_NO_SURFACE)eglDestroySurface(display,surface);
            if(context!=EGL_NO_CONTEXT)eglDestroyContext(display,context);
            eglTerminate(display);
            eglReleaseThread();
        }
    }
}
