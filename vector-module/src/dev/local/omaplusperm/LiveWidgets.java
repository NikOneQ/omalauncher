package dev.local.omaplusperm;

import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.graphics.PixelFormat;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.SurfaceControlViewHost;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * In any launcher in the module's scope: Omalauncher+'s Android widgets ("omalauncher widget") show the user's .owl
 * widget live instead of their stand-in. AppWidgetHostView is Android's own class every launcher shows widgets with, so
 * this needs nothing of the launcher itself. For a widget of Omalauncher+'s, a SurfaceView goes over the stand-in and
 * Omalauncher+ (its LiveWidgetsProvider) is asked for the tile: a SurfacePackage of a window it draws the tile in, which
 * the SurfaceView shows. Touches go straight to that window. If anything fails, the stand-in stays.
 */
final class LiveWidgets {
    private static final String TAG = "OmaPlusWidgets: ";
    private static final String PKG = "dev.omalauncher.plus";
    private static final Uri PROVIDER = Uri.parse("content://dev.omalauncher.plus.livewidgets");
    private static boolean installed;
    private static final Map<AppWidgetHostView, Holder> holders = new WeakHashMap<>();
    private static final Handler main = new Handler(Looper.getMainLooper());

    private LiveWidgets() {}

    static void install(String pkg) {
        if (installed) return;
        installed = true;
        int hooked = 0;
        for (Method m : AppWidgetHostView.class.getDeclaredMethods()) {
            String n = m.getName();
            if (!(n.equals("updateAppWidget") || n.equals("setAppWidget"))) continue;
            try {
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            check((AppWidgetHostView) param.thisObject);
                        } catch (Throwable t) {
                            XposedBridge.log(TAG + "check: " + t);
                        }
                    }
                });
                hooked++;
            } catch (Throwable t) {
                XposedBridge.log(TAG + "not hooked: " + m + ": " + t);
            }
        }
        XposedBridge.log(TAG + "watching " + pkg + "'s widgets (" + hooked + " hooks)");
    }

    /** A widget's view got its provider or new content: Omalauncher+'s get a live tile over it. Main thread. */
    private static void check(AppWidgetHostView view) {
        AppWidgetProviderInfo info = view.getAppWidgetInfo();
        if (info == null || info.provider == null || !PKG.equals(info.provider.getPackageName())) return;
        Holder h = holders.get(view);
        if (h == null) {
            h = new Holder(view);
            holders.put(view, h);
        }
        h.onTop();
    }

    /** One widget's SurfaceView, over its stand-in, and what it has from Omalauncher+. */
    private static final class Holder implements SurfaceHolder.Callback, View.OnAttachStateChangeListener {
        private final WeakReference<AppWidgetHostView> host;
        private final SurfaceView surface;
        private boolean attached;
        private boolean asking;
        private int width, height;

        Holder(AppWidgetHostView view) {
            host = new WeakReference<>(view);
            Context ctx = view.getContext();
            surface = new SurfaceView(ctx);
            // Under the launcher's window, through a hole it punches: what the launcher draws over the widget (a folder,
            // the drawer, a drag) still covers it.
            surface.getHolder().setFormat(PixelFormat.TRANSLUCENT);
            surface.getHolder().addCallback(this);
            surface.addOnAttachStateChangeListener(this);
        }

        /** The SurfaceView as the widget's top child, the stand-in hidden while the live tile shows. */
        void onTop() {
            AppWidgetHostView view = host.get();
            if (view == null) return;
            if (surface.getParent() != view) {
                if (surface.getParent() instanceof ViewGroup) ((ViewGroup) surface.getParent()).removeView(surface);
                view.addView(surface, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            } else {
                surface.bringToFront();
            }
            standIn(!attached);
        }

        private void standIn(boolean show) {
            AppWidgetHostView view = host.get();
            if (view == null) return;
            for (int i = 0; i < view.getChildCount(); i++) {
                View c = view.getChildAt(i);
                if (c != surface) c.setVisibility(show ? View.VISIBLE : View.INVISIBLE);
            }
        }

        @Override
        public void surfaceCreated(SurfaceHolder holder) {
            // A tile already given to this SurfaceView comes back with the new surface by itself.
        }

        @Override
        public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {
            if (w <= 0 || h <= 0) return;
            boolean resized = attached && (w != width || h != height);
            width = w;
            height = h;
            if (!attached) ask();
            else if (resized) call("resize", null);
        }

        @Override
        public void surfaceDestroyed(SurfaceHolder holder) {}

        @Override
        public void onViewAttachedToWindow(View v) {}

        /** The launcher let the widget's view go (or made it anew): Omalauncher+ lets the tile go too. */
        @Override
        public void onViewDetachedFromWindow(View v) {
            if (!attached) return;
            attached = false;
            call("detach", null);
        }

        /** Asks Omalauncher+ for the live tile, off the main thread; shows it on it. */
        private void ask() {
            AppWidgetHostView view = host.get();
            if (view == null || asking) return;
            asking = true;
            final int id = view.getAppWidgetId();
            final IBinder token = surface.getHostToken();
            final int display = surface.getDisplay() != null ? surface.getDisplay().getDisplayId() : 0;
            final Context ctx = view.getContext();
            final int w = width, h = height;
            new Thread(() -> {
                SurfaceControlViewHost.SurfacePackage pkg = null;
                try {
                    Bundle b = new Bundle();
                    b.putInt("id", id);
                    b.putInt("width", w);
                    b.putInt("height", h);
                    b.putBinder("hostToken", token);
                    b.putInt("displayId", display);
                    Bundle r = ctx.getContentResolver().call(PROVIDER, "attach", null, b);
                    if (r != null) pkg = r.getParcelable("package", SurfaceControlViewHost.SurfacePackage.class);
                    if (pkg == null) XposedBridge.log(TAG + "widget " + id + ": no live tile (none picked, or Omalauncher+ not answering)");
                } catch (Throwable t) {
                    XposedBridge.log(TAG + "widget " + id + " not live: " + t);
                }
                final SurfaceControlViewHost.SurfacePackage got = pkg;
                main.post(() -> {
                    asking = false;
                    if (got == null) return;
                    try {
                        surface.setChildSurfacePackage(got);
                        attached = true;
                        standIn(false);
                        // The size may have changed while it was asked for.
                        if (width != w || height != h) call("resize", null);
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + "widget " + id + " not shown: " + t);
                    }
                });
            }, "OmaPlusWidget").start();
        }

        private void call(final String method, final Runnable after) {
            AppWidgetHostView view = host.get();
            if (view == null) return;
            final Context ctx = view.getContext();
            final int id = view.getAppWidgetId(), w = width, h = height;
            new Thread(() -> {
                try {
                    Bundle b = new Bundle();
                    b.putInt("id", id);
                    b.putInt("width", w);
                    b.putInt("height", h);
                    ctx.getContentResolver().call(PROVIDER, method, null, b);
                } catch (Throwable t) {
                    XposedBridge.log(TAG + "widget " + id + " " + method + ": " + t);
                }
                if (after != null) main.post(after);
            }, "OmaPlusWidget").start();
        }
    }
}
