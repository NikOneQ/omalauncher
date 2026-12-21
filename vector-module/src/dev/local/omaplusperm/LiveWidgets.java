package dev.local.omaplusperm;

import android.app.ActivityOptions;
import android.app.PendingIntent;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.graphics.PixelFormat;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.view.MotionEvent;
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
 * the SurfaceView shows. That surface is under the launcher's window, so the launcher's folders and menus still cover
 * it, and the launcher gets the touches: a copy of each goes on to the tile, the launcher keeping its own (a long press
 * still moves the widget). What the tile opens (a terminal, an app) comes back as a PendingIntent that the launcher, in
 * front, starts: Android doesn't let Omalauncher+ start activities from the background. If anything fails, the stand-in
 * stays.
 */
final class LiveWidgets {
    private static final String TAG = "OmaPlusWidgets: ";
    private static final String PKG = "dev.omalauncher.plus";
    private static final Uri PROVIDER = Uri.parse("content://dev.omalauncher.plus.livewidgets");
    private static boolean installed;
    private static final Map<AppWidgetHostView, Holder> holders = new WeakHashMap<>();
    private static final Handler main = new Handler(Looper.getMainLooper());
    /** The live widget the gesture under way started on; its events go to it until the lift. Main thread. */
    private static Holder active;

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
        // Touches on a live widget. Its gesture starts when the launcher hands the widget the touch down (so it's on the
        // widget, not on a folder or the drawer over it). The rest of it is taken at the window's root view, before the
        // launcher sees it: launchers take a gesture over from their widgets after the touch down (Glass Home does, for its
        // long press), and the widget never got the lift. Both through ViewGroup's dispatchTouchEvent (AppWidgetHostView
        // and the window's DecorView declare none of their own that skips it); View.dispatchPointerEvent, being final, is
        // compiled into its callers and never reaches a hook.
        try {
            XposedBridge.hookMethod(ViewGroup.class.getDeclaredMethod("dispatchTouchEvent", MotionEvent.class), new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        Object v = param.thisObject;
                        MotionEvent e = (MotionEvent) param.args[0];
                        int action = e.getActionMasked();
                        Holder h = active;
                        if (h != null && v == h.root()) {
                            // A new gesture: the widget's own dispatch below decides whether it's the widget's.
                            if (action == MotionEvent.ACTION_DOWN) active = null;
                            else {
                                h.forward(e);
                                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) active = null;
                            }
                            return;
                        }
                        if (action != MotionEvent.ACTION_DOWN || !(v instanceof AppWidgetHostView)) return;
                        h = holders.get(v);
                        if (h != null && h.forward(e)) active = h;
                    } catch (Throwable t) {
                        active = null;
                    }
                }
            });
            hooked++;
        } catch (Throwable t) {
            XposedBridge.log(TAG + "touches not hooked: " + t);
        }
        XposedBridge.log(TAG + "watching " + pkg + "'s widgets (" + hooked + " hooks)");
    }

    /** A widget's view got its provider or new content: Omalauncher+'s get a live tile over it. Main thread. */
    private static void check(AppWidgetHostView view) {
        AppWidgetProviderInfo info = view.getAppWidgetInfo();
        if (info == null || info.provider == null || !PKG.equals(info.provider.getPackageName())) return;
        // A preview in the launcher's widget list, not a placed widget.
        if (view.getAppWidgetId() < 0) return;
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
        private Messenger input;
        /** Starts what the tile opens, as the launcher (allowed: it's in front). */
        private final Messenger launcher = new Messenger(new Handler(Looper.getMainLooper(), msg -> {
            if (!(msg.obj instanceof PendingIntent)) return true;
            AppWidgetHostView view = Holder.this.host.get();
            try {
                ActivityOptions o = ActivityOptions.makeBasic();
                o.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                ((PendingIntent) msg.obj).send(view != null ? view.getContext() : null, 0, null, null, null, null, o.toBundle());
            } catch (Throwable t) {
                XposedBridge.log(TAG + "not opened: " + t);
            }
            return true;
        }));
        private boolean asking;
        private int width, height;
        /** Folio's glass under the tile, or null in a launcher whose holes show the real wallpaper. */
        private final GlassLayer glass;

        Holder(AppWidgetHostView view) {
            host = new WeakReference<>(view);
            Context ctx = view.getContext();
            surface = new SurfaceView(ctx);
            // Under the launcher's window, through a hole it punches: what the launcher draws over the widget (a folder,
            // the drawer, a drag) still covers it.
            surface.getHolder().setFormat(PixelFormat.TRANSLUCENT);
            surface.getHolder().addCallback(this);
            surface.addOnAttachStateChangeListener(this);
            glass = GlassLayer.forWidget(surface);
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
            if (glass != null) glass.shown(w, h);
            if (!attached) ask();
            else if (resized) call("resize", null);
        }

        @Override
        public void surfaceDestroyed(SurfaceHolder holder) {
            if (glass != null) glass.hidden();
        }

        @Override
        public void onViewAttachedToWindow(View v) {}

        /** The launcher let the widget's view go (or made it anew): Omalauncher+ lets the tile go too. */
        @Override
        public void onViewDetachedFromWindow(View v) {
            if (!attached) return;
            attached = false;
            call("detach", null);
        }

        /** The root view of the widget's window, where the rest of a gesture on it is taken. */
        View root() {
            AppWidgetHostView view = host.get();
            return view != null ? view.getRootView() : null;
        }

        /** A copy of a touch on the widget, in the tile's coordinates, to Omalauncher+ (one-way, in order). */
        boolean forward(MotionEvent event) {
            Messenger to = input;
            if (!attached || to == null) return false;
            // Made anew in the tile's own coordinates, raw ones included: Compose places a touch by its raw (screen)
            // position, and the tile's window takes itself to be at the screen's corner. Worked out from the screen position
            // through the SurfaceView's transform to the screen, as launchers hand their widgets events in their own ways
            // (one in its window's coordinates) and may move or scale them.
            android.graphics.Matrix toScreen = new android.graphics.Matrix();
            surface.transformMatrixToGlobal(toScreen);
            android.graphics.Matrix toTile = new android.graphics.Matrix();
            if (!toScreen.invert(toTile)) return false;
            int n = event.getPointerCount();
            MotionEvent.PointerProperties[] props = new MotionEvent.PointerProperties[n];
            MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[n];
            float[] at = new float[2];
            for (int i = 0; i < n; i++) {
                props[i] = new MotionEvent.PointerProperties();
                event.getPointerProperties(i, props[i]);
                coords[i] = new MotionEvent.PointerCoords();
                event.getPointerCoords(i, coords[i]);
                at[0] = event.getRawX(i);
                at[1] = event.getRawY(i);
                toTile.mapPoints(at);
                coords[i].x = at[0];
                coords[i].y = at[1];
            }
            MotionEvent copy = MotionEvent.obtain(event.getDownTime(), event.getEventTime(), event.getAction(), n, props, coords,
                    event.getMetaState(), event.getButtonState(), 1f, 1f, event.getDeviceId(), event.getEdgeFlags(), event.getSource(), event.getFlags());
            int am = event.getActionMasked();
            if (am == MotionEvent.ACTION_DOWN || am == MotionEvent.ACTION_UP) XposedBridge.log(TAG + MotionEvent.actionToString(am) + " at " + (int) coords[0].x + "," + (int) coords[0].y + " of " + surface.getWidth() + "x" + surface.getHeight() + " (screen " + (int) event.getRawX() + "," + (int) event.getRawY() + ", given " + (int) event.getX() + "," + (int) event.getY() + ")");
            Message m = Message.obtain();
            m.obj = copy;
            try {
                to.send(m);
            } catch (Throwable t) {
                input = null;
            }
            copy.recycle();
            return true;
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
                Messenger in = null;
                boolean overWindow = false;
                try {
                    Bundle b = new Bundle();
                    b.putInt("id", id);
                    b.putInt("width", w);
                    b.putInt("height", h);
                    b.putBinder("hostToken", token);
                    b.putInt("displayId", display);
                    b.putParcelable("launcher", launcher);
                    Bundle r = ctx.getContentResolver().call(PROVIDER, "attach", null, b);
                    if (r != null) {
                        pkg = r.getParcelable("package", SurfaceControlViewHost.SurfacePackage.class);
                        in = r.getParcelable("input", Messenger.class);
                        overWindow = r.getBoolean("transfersTouches");
                    }
                    if (pkg == null) XposedBridge.log(TAG + "widget " + id + ": no live tile (none picked, or Omalauncher+ not answering)");
                } catch (Throwable t) {
                    XposedBridge.log(TAG + "widget " + id + " not live: " + t);
                }
                final SurfaceControlViewHost.SurfacePackage got = pkg;
                final Messenger gotInput = in;
                final boolean over = overWindow && glass != null;
                main.post(() -> {
                    asking = false;
                    if (got == null) return;
                    try {
                        // Over the window only where the launcher's own picture would cover a hole (Folio's offscreen
                        // fade layers do while its list scrolls), and only with an Omalauncher+ whose tile hands every
                        // touch straight back to the launcher, which then copies it to the tile as before.
                        if (over) {
                            surface.setZOrderOnTop(true);
                            glass.overWindow();
                        }
                        surface.setChildSurfacePackage(got);
                        input = gotInput;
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
