package de.schleimos.tv;

import android.app.Activity;
import android.graphics.Color;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import java.util.Locale;

/**
 * UI-thread-only, opt-in player. Home owns the lifetime, including forced stop
 * before showing any other screen or modal. No launcher bridge is installed.
 */
final class TrailerPreview {
    private final Activity host;
    private final Handler timer = new Handler(Looper.getMainLooper());
    private WebView player;
    private boolean started;
    private Runnable fallback;

    TrailerPreview(Activity host) {
        this.host = host;
    }

    void show(String youtubeId, Runnable onFinished) {
        stop();
        if (youtubeId == null || !youtubeId.matches("[a-zA-Z0-9_-]{11}") ||
                host.isFinishing() || host.isDestroyed() || !host.hasWindowFocus()) { onFinished.run(); return; }

        View content = host.findViewById(android.R.id.content);
        if (content == null || !content.isShown()) { onFinished.run(); return; }
        int width = content.getWidth();
        int unit = (width * 38 / 100) / 16;
        int top = width * 5 / 100;
        if (unit * 9 < 200 || top + unit * 9 > content.getHeight()) { onFinished.run(); return; }
        fallback = onFinished;

        try {
            WebView web = new WebView(host) {
                @Override public void onWindowFocusChanged(boolean focused) {
                    super.onWindowFocusChanged(focused);
                    if (!focused) dismiss(this);
                }
            };
            player = web;
            web.setBackgroundColor(Color.BLACK);
            web.setFocusableInTouchMode(false);
            web.setFocusable(false);
            web.setVerticalScrollBarEnabled(false);
            web.setHorizontalScrollBarEnabled(false);
            WebSettings settings = web.getSettings();
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            settings.setAllowFileAccessFromFileURLs(false);
            settings.setAllowUniversalAccessFromFileURLs(false);
            settings.setGeolocationEnabled(false);
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            settings.setJavaScriptCanOpenWindowsAutomatically(false);
            settings.setSupportMultipleWindows(false);
            settings.setSupportZoom(false);
            settings.setUseWideViewPort(true);
            settings.setLoadWithOverviewMode(true);
            settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
            settings.setMediaPlaybackRequiresUserGesture(false);
            settings.setJavaScriptEnabled(true);
            CookieManager.getInstance().setAcceptThirdPartyCookies(web, false);

            web.setWebViewClient(new WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) {
                    if (r.isForMainFrame()) {
                        dismiss(w);
                        return true;
                    }
                    return !"https".equals(r.getUrl().getScheme());
                }

                private boolean essential(WebResourceRequest r) {
                    Uri url = r.getUrl();
                    String path = url.getPath();
                    return r.isForMainFrame() || "/iframe_api".equals(path) ||
                            (path != null && path.startsWith("/embed/") &&
                                    "www.youtube-nocookie.com".equals(url.getHost()));
                }

                @Override public void onReceivedError(WebView w, WebResourceRequest r, WebResourceError e) {
                    if (essential(r)) dismiss(w);
                }

                @Override public void onReceivedHttpError(WebView w, WebResourceRequest r, WebResourceResponse e) {
                    if (essential(r)) dismiss(w);
                }

                @Override public boolean onRenderProcessGone(WebView w, RenderProcessGoneDetail detail) {
                    if (player == w) finish(true);
                    return true;
                }
            });
            // These fixed, unprivileged signals can only expire this specific view.
            web.setWebChromeClient(new WebChromeClient() {
                @Override public void onReceivedTitle(WebView w, String title) {
                    if (player != w) return;
                    if ("preview-stop".equals(title)) dismiss(w);
                    else if ("preview-playing".equals(title)) started = true;
                }
            });

            FrameLayout.LayoutParams bounds = new FrameLayout.LayoutParams(unit * 16, unit * 9,
                    Gravity.RIGHT | Gravity.TOP);
            bounds.rightMargin = width * 3 / 100;
            bounds.topMargin = top;
            host.addContentView(web, bounds);

            // Android supplies the package identity as HTTPS Referer for this local page.
            String origin = "https://" + host.getPackageName().toLowerCase(Locale.ROOT);
            web.loadDataWithBaseURL(origin + "/", page(origin, youtubeId), "text/html", "UTF-8", null);
            timer.postDelayed(() -> { if (web == player && !started) finish(false); }, 12000);
            timer.postDelayed(() -> { if (web == player) finish(false); }, 90000);
        } catch (RuntimeException unavailable) {
            finish(false);
        }
    }

    private void dismiss(WebView web) {
        timer.post(() -> { if (web == player) finish(false); });
    }

    private void finish(boolean rendererGone) {
        Runnable callback = fallback;
        dispose(rendererGone);
        if (callback != null) callback.run();
    }

    void stop() { dispose(false); }

    private void dispose(boolean rendererGone) {
        fallback = null;
        timer.removeCallbacksAndMessages(null);
        WebView old = player;
        player = null;
        started = false;
        if (old == null) return;
        if (old.getParent() instanceof ViewGroup) ((ViewGroup) old.getParent()).removeView(old);
        if (!rendererGone) {
            old.stopLoading();
            old.onPause();
        }
        old.destroy();
    }

    private static String page(String origin, String id) {
        // The layout viewport is 480x270 CSS pixels even on high-density TVs.
        // Never initiate playback before verifying visibility, size and mute.
        return "<!doctype html><html><head><meta name='viewport' content='width=480'>"
                + "<meta name='referrer' content='strict-origin-when-cross-origin'>"
                + "<meta http-equiv='Content-Security-Policy' content=\"default-src 'none'; "
                + "script-src 'unsafe-inline' https://www.youtube.com https://s.ytimg.com; "
                + "frame-src https://www.youtube-nocookie.com; style-src 'unsafe-inline'\">"
                + "<style>html,body,#video{background:#000;margin:0;width:100%;height:100%;"
                + "overflow:hidden;border:0;display:block}</style></head><body><div id='video'></div>"
                + "<script>var p,dead=false,watch,requested=false,last=-1,stalled=0;"
                + "function end(){if(dead)return;dead=true;clearInterval(watch);"
                + "document.title='preview-stop';if(p&&p.destroy)p.destroy()}"
                + "window.onerror=end;document.addEventListener('visibilitychange',function(){if(document.hidden)end()});"
                + "function visible(){var b=document.getElementById('video').getBoundingClientRect();"
                + "return !document.hidden&&b.width>=200&&b.height>=200&&b.left>=0&&b.top>=0"
                + "&&b.right<=innerWidth+1&&b.bottom<=innerHeight+1}"
                + "function ready(){if(dead||!visible())return end();p.mute();"
                + "var attempts=0;function check(){if(dead)return;"
                + "if(!visible()||++attempts>20)return end();"
                + "if(!p.isMuted())return setTimeout(check,75);"
                + "requested=true;p.playVideo();"
                + "watch=setInterval(function(){if(!visible()||!p.isMuted())return end();"
                + "var now=p.getCurrentTime();if(now>last+.05){last=now;stalled=0}"
                + "else if(++stalled>=7)end()},1000)}check()}"
                + "function state(e){if(dead)return;"
                + "if(e.data===0||e.data===2)return end();"
                + "if(e.data===1){if(!requested||!visible()||!p.isMuted())return end();"
                + "document.title='preview-playing'}}"
                + "function onYouTubeIframeAPIReady(){if(dead||!visible())return end();"
                + "p=new YT.Player('video',{width:'100%',height:'100%',"
                + "host:'https://www.youtube-nocookie.com',videoId:'" + id + "',"
                + "playerVars:{origin:'" + origin + "',playsinline:1,autoplay:0,fs:0},"
                + "events:{onReady:ready,onStateChange:state,onError:end,onAutoplayBlocked:end}})}"
                + "</script><script src='https://www.youtube.com/iframe_api'></script></body></html>";
    }
}
