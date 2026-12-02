package dev.local.omaplusperm;

import android.animation.ValueAnimator;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Binder;
import android.os.Handler;
import android.os.Looper;
import android.view.SurfaceControl;
import android.view.animation.PathInterpolator;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.XposedBridge;

/**
 * In SystemUI, while another app than Omalauncher+ is home: an app that closes right after the back preview was let go
 * closes from where the preview left its window, instead of Android's own closing starting again from full size (the
 * window jumped back to full size first). Armed for a moment at each release, as a remote transition filter (app
 * closing, home coming forward) that SystemUI itself plays: the window keeps shrinking and fades, home grows in
 * underneath as the backdrop fades; or, by default, falls into the middle as Omalauncher+'s own closing does. It plays
 * here in SystemUI, not in Omalauncher+: Samsung freezes a launcher that isn't home, and a closing left to a frozen
 * app held every transition until it thawed. Every other transition stays Android's.
 */
final class CloseAnimation {
    private static final String TAG = "OmaPlusClose: ";
    private static final long ARMED_MS = 1200;
    private static final long DURATION = 380;

    /** Where the preview left the window, and its task. */
    static final class From {
        final int taskId;
        final float scale, dx, dy, corner;
        final Point base;
        final Rect bounds;

        From(int taskId, float scale, float dx, float dy, float corner, Point base, Rect bounds) {
            this.taskId = taskId;
            this.scale = scale;
            this.dx = dx;
            this.dy = dy;
            this.corner = corner;
            this.base = base;
            this.bounds = bounds;
        }
    }

    private static Object pair;
    private static volatile From from;
    private static volatile boolean playing;
    private static Method setCornerRadius;
    private static final Handler main = new Handler(Looper.getMainLooper());

    private CloseAnimation() {}

    static boolean playing() {
        return playing;
    }

    /** At release: the next app closing to home, within a moment, plays here. */
    static void arm(From f) {
        Object handler = SystemUi.remoteHandler();
        if (handler == null) return;
        try {
            if (pair == null) pair = make();
            from = f;
            final Object p = pair;
            SystemUi.onShell(handler, () -> {
                try {
                    List<Object> filters = filters(handler);
                    filters.removeIf(x -> x == p);
                    // Both ends: which end the shell looks at first differs between versions; one of ours is first either way.
                    filters.add(0, p);
                    filters.add(p);
                } catch (Throwable t) {
                    XposedBridge.log(TAG + "not armed: " + t);
                }
            });
            main.removeCallbacks(EXPIRE);
            main.postDelayed(EXPIRE, ARMED_MS);
        } catch (Throwable t) {
            XposedBridge.log(TAG + "not armed: " + t);
        }
    }

    /** Nothing closed in time (back stayed in the app, or another handler took it): disarmed, and the preview cleaned up. */
    private static final Runnable EXPIRE = () -> {
        disarm();
        if (!playing && from != null) {
            from = null;
            BackPreview.closed();
        }
    };

    static void disarm() {
        Object handler = SystemUi.remoteHandler();
        final Object p = pair;
        if (handler == null || p == null) return;
        SystemUi.onShell(handler, () -> {
            try {
                filters(handler).removeIf(x -> x == p);
            } catch (Throwable ignored) {
                // gone with SystemUI
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static List<Object> filters(Object handler) throws Exception {
        return (ArrayList<Object>) SystemUi.field(handler, "mFilters");
    }

    /** The filter and a RemoteTransition whose IRemoteTransition is answered here, whatever methods this Android has. */
    private static Object make() throws Exception {
        Class<?> iRemote = Class.forName("android.window.IRemoteTransition");
        final Binder binder = new Binder();
        Object remote = Proxy.newProxyInstance(iRemote.getClassLoader(), new Class<?>[] {iRemote}, (proxy, m, args) -> {
            switch (m.getName()) {
                case "asBinder": return binder;
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "toString": return "OmalauncherPlusModuleClose";
                case "startAnimation":
                    start(args);
                    return null;
                default:
                    // mergeAnimation, takeOverAnimation, onTransitionConsumed: nothing to merge or hand over.
                    return null;
            }
        });
        Object transition = Class.forName("android.window.RemoteTransition").getConstructor(iRemote, String.class).newInstance(remote, "OmaPlusModuleClose");
        Class<?> filterClass = Class.forName("android.window.TransitionFilter");
        Class<?> reqClass = Class.forName("android.window.TransitionFilter$Requirement");
        Object filter = filterClass.getConstructor().newInstance();
        Object home = reqClass.getConstructor().newInstance();
        Object app = reqClass.getConstructor().newInstance();
        reqClass.getField("mActivityType").setInt(home, 2);
        reqClass.getField("mModes").set(home, new int[] {1, 3});
        reqClass.getField("mActivityType").setInt(app, 1);
        reqClass.getField("mModes").set(app, new int[] {2, 4});
        Object reqs = java.lang.reflect.Array.newInstance(reqClass, 2);
        java.lang.reflect.Array.set(reqs, 0, home);
        java.lang.reflect.Array.set(reqs, 1, app);
        filterClass.getField("mRequirements").set(filter, reqs);
        filterClass.getField("mTypeSet").set(filter, new int[] {2, 4});
        try {
            setCornerRadius = SurfaceControl.Transaction.class.getMethod("setCornerRadius", SurfaceControl.class, float.class);
        } catch (Throwable ignored) {
            // square corners then
        }
        return new android.util.Pair<>(filter, transition);
    }

    private static final class Part {
        SurfaceControl leash;
        boolean closing;
        Point at;
        int w, h;
        float s0, dx0, dy0, r0;
    }

    /** startAnimation(transition, info, startTransaction, finishedCallback), found by type. */
    private static void start(Object[] args) {
        main.removeCallbacks(EXPIRE);
        disarm();
        Object info = null, callback = null;
        SurfaceControl.Transaction startT = null;
        for (Object a : args) {
            if (a == null) continue;
            String n = a.getClass().getName();
            if (n.equals("android.window.TransitionInfo")) info = a;
            else if (a instanceof SurfaceControl.Transaction) startT = (SurfaceControl.Transaction) a;
            else if (n.contains("FinishedCallback") || hasMethod(a, "onTransitionFinished")) callback = a;
        }
        final Object cb = callback;
        final List<Part> parts = new ArrayList<>();
        From f = from;
        from = null;
        try {
            for (Object change : (List<?>) info.getClass().getMethod("getChanges").invoke(info)) {
                Object task = change.getClass().getMethod("getTaskInfo").invoke(change);
                if (task == null) continue;
                int mode = (Integer) change.getClass().getMethod("getMode").invoke(change);
                Part p = new Part();
                p.leash = (SurfaceControl) change.getClass().getMethod("getLeash").invoke(change);
                p.closing = mode == 2 || mode == 4;
                Rect r = (Rect) change.getClass().getMethod(p.closing ? "getStartAbsBounds" : "getEndAbsBounds").invoke(change);
                p.w = r.width();
                p.h = r.height();
                p.at = relOffset(change, p.closing, r);
                p.s0 = 1;
                int id = (Integer) SystemUi.field(task, "taskId");
                if (p.closing && f != null && id == f.taskId) {
                    // From where the window is now: the release's draw-in may still be going.
                    p.s0 = BackPreview.stopCommit();
                    p.dx0 = f.dx;
                    p.dy0 = f.dy;
                    p.r0 = f.corner;
                }
                parts.add(p);
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + "changes not read: " + t);
        }
        // Where each starts: the closing window where the preview left it, home as the motion has it at first.
        final Motion m = fade ? null : motion;
        for (Part p : parts) {
            if (m != null) fallFrame(startT, p, 0f, m);
            else frame(startT, p, 0f);
        }
        if (startT != null) startT.apply();
        playing = true;
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        if (m != null) {
            a.setDuration(m.ms);
            a.setInterpolator(m::at);
        } else {
            a.setDuration(DURATION);
            a.setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f));
        }
        final SurfaceControl.Transaction tx = new SurfaceControl.Transaction();
        a.addUpdateListener(v -> {
            float x = (Float) v.getAnimatedValue();
            for (Part p : parts) {
                if (m != null) fallFrame(tx, p, x, m);
                else frame(tx, p, x);
            }
            tx.apply();
            BackPreview.backdropAlpha(Math.max(0f, 1f - Math.min(1f, x) * (m != null ? 1.6f : 1.4f)));
        });
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animator) {
                finish(parts, cb);
            }
        });
        main.post(a::start);
    }

    /**
     * How the window goes: a spring (as UIKit's: response, roughly the seconds of one swing, and damping, 1 for no
     * bounce) carrying it from where the finger let go into an icon-sized square, in the middle of the screen or just
     * above the dock, its corners rounding to the end shape; home goes from homeFrom to its own size meanwhile.
     */
    static final class Motion {
        final float damping, omega, endRound, homeFrom;
        final boolean bottom;
        final long ms;

        Motion(float response, float damping, boolean bottom, float endRound, float homeFrom) {
            this.damping = damping;
            this.omega = (float) (2 * Math.PI / response);
            this.bottom = bottom;
            this.endRound = endRound;
            this.homeFrom = homeFrom;
            this.ms = Math.max(120, Math.min(1600, (long) (Math.log(500.0) / (damping * omega) * 1000)));
        }

        float at(float f) {
            float t = f * ms / 1000f;
            if (damping < 1f) {
                float wd = omega * (float) Math.sqrt(1 - damping * damping);
                return (float) (1 - Math.exp(-damping * omega * t) * (Math.cos(wd * t) + damping * omega / wd * Math.sin(wd * t)));
            }
            return (float) (1 - Math.exp(-omega * t) * (1 + omega * t));
        }
    }

    /**
     * The closing styles. ios: Omalauncher+'s "ios" closing (a spring with a little bounce into the middle, home settling
     * from slightly zoomed in, as iOS's home screen does). pixel: Launcher3's, which Pixels and Nothing phones use: with
     * no icon to go to, an icon-sized circle centred just above the dock (SwipeUpAnimationLogic.getWindowTargetRect),
     * home rising from 92%. oneplus: ColorOS/OxygenOS's quick spring without bounce, as Omalauncher+'s "coloros".
     * target: "style", "center" or "bottom"; speed: 1 as the style has it, 2 twice as fast.
     */
    static Motion motion(String style, String target, float speed) {
        float response, damping, endRound, homeFrom;
        boolean bottom;
        switch (style) {
            case "pixel":
                response = 0.42f; damping = 0.95f; bottom = true; endRound = 0.5f; homeFrom = 0.92f;
                break;
            case "oneplus":
                response = 0.30f; damping = 0.97f; bottom = false; endRound = 0.24f; homeFrom = 0.95f;
                break;
            default:
                response = 0.55f; damping = 0.76f; bottom = false; endRound = 0.24f; homeFrom = 1.06f;
                break;
        }
        if ("center".equals(target)) bottom = false;
        else if ("bottom".equals(target)) bottom = true;
        return new Motion(response / Math.max(0.25f, Math.min(4f, speed)), damping, bottom, endRound, homeFrom);
    }

    /** The closing as the settings have it. */
    static volatile Motion motion = motion("ios", "style", 1f);
    /** The simple closing instead (shrinks on and fades). */
    static volatile boolean fade;
    private static final float ICON = 0.15f;

    private static void fallFrame(SurfaceControl.Transaction t, Part p, float q, Motion m) {
        if (t == null || p.leash == null || !p.leash.isValid()) return;
        if (!p.closing) {
            // Home: from homeFrom to its own size about its middle.
            float s = m.homeFrom + (1 - m.homeFrom) * q;
            t.setScale(p.leash, s, s);
            t.setPosition(p.leash, p.at.x + p.w * (1 - s) / 2, p.at.y + p.h * (1 - s) / 2);
            return;
        }
        // From: the window as the preview left it (or whole), in the transition root's coordinates.
        float fw = p.w * p.s0, fh = p.h * p.s0;
        float fl = p.at.x + (p.w - fw) / 2 + p.dx0, ft = p.at.y + (p.h - fh) / 2 + p.dy0;
        // To: an icon-sized square in the middle, or centred just above the dock.
        float density = BackPreview.density();
        float size = m.bottom ? 56 * density : p.w * ICON;
        float il = p.at.x + (p.w - size) / 2;
        float it = m.bottom ? p.at.y + p.h - 112 * density - size / 2 : p.at.y + (p.h - size) / 2;
        float l = fl + (il - fl) * q, tp = ft + (it - ft) * q;
        float w = fw + (size - fw) * q, h = fh + (size - fh) * q;
        float s = Math.max(w / p.w, 0.01f);
        float cropH = Math.min(p.h, Math.max(h, 1f) / s);
        float cropTop = (p.h - cropH) / 2;
        float c = Math.min(Math.max(q, 0f), 1f);
        float r0 = p.r0 > 0 ? p.r0 : BackPreview.cornerPx();
        float radius = r0 + (size * m.endRound - r0) * c;
        t.setCrop(p.leash, new Rect(0, (int) cropTop, p.w, (int) (cropTop + cropH)));
        t.setScale(p.leash, s, s);
        t.setPosition(p.leash, l, tp - cropTop * s);
        t.setAlpha(p.leash, q < 0.82f ? 1f : Math.max(0f, 1 - (q - 0.82f) / 0.18f));
        if (setCornerRadius != null) {
            try {
                setCornerRadius.invoke(t, p.leash, radius / s);
            } catch (Throwable ignored) {
                // square corners then
            }
        }
    }

    /** One step, x from 0 to 1. */
    private static void frame(SurfaceControl.Transaction t, Part p, float x) {
        if (t == null || p.leash == null || !p.leash.isValid()) return;
        float s, dx, dy, r, alpha;
        if (p.closing) {
            s = p.s0 * (1 - 0.35f * x);
            dx = p.dx0 * (1 - x);
            dy = p.dy0 * (1 - x) + p.h * 0.04f * x;
            r = p.r0 > 0 ? p.r0 : BackPreview.cornerPx() * Math.min(1f, x * 4);
            alpha = x < 0.2f ? 1f : Math.max(0f, 1f - (x - 0.2f) / 0.6f);
        } else {
            s = 0.94f + 0.06f * x;
            dx = 0;
            dy = 0;
            r = 0;
            alpha = 1f;
        }
        t.setCrop(p.leash, new Rect(0, 0, p.w, p.h));
        t.setScale(p.leash, s, s);
        t.setPosition(p.leash, p.at.x + p.w * (1 - s) / 2 + dx, p.at.y + p.h * (1 - s) / 2 + dy);
        t.setAlpha(p.leash, alpha);
        if (setCornerRadius != null) {
            try {
                setCornerRadius.invoke(t, p.leash, r / Math.max(s, 0.01f));
            } catch (Throwable ignored) {
                // square corners then
            }
        }
    }

    /** Done: windows whole again (in the same transaction that hides the closed one) and the shell told. */
    private static void finish(List<Part> parts, Object cb) {
        SurfaceControl.Transaction reset = new SurfaceControl.Transaction();
        for (Part p : parts) {
            if (p.leash == null || !p.leash.isValid()) continue;
            reset.setScale(p.leash, 1, 1);
            reset.setPosition(p.leash, p.at.x, p.at.y);
            reset.setCrop(p.leash, null);
            if (setCornerRadius != null) {
                try {
                    setCornerRadius.invoke(reset, p.leash, 0f);
                } catch (Throwable ignored) {
                    // square already
                }
            }
            if (p.closing) reset.setVisibility(p.leash, false);
            reset.setAlpha(p.leash, 1f);
        }
        BackPreview.closed();
        playing = false;
        try {
            for (Method m : cb.getClass().getMethods()) {
                if (!m.getName().equals("onTransitionFinished")) continue;
                Object[] args = new Object[m.getParameterCount()];
                Class<?>[] types = m.getParameterTypes();
                for (int i = 0; i < args.length; i++) if (types[i] == SurfaceControl.Transaction.class) args[i] = reset;
                m.invoke(cb, args);
                return;
            }
            reset.apply();
        } catch (Throwable t) {
            XposedBridge.log(TAG + "not finished: " + t);
            reset.apply();
        }
    }

    /** The change's place in the transition's root: getStartRelOffset/getEndRelOffset where Android has them. */
    private static Point relOffset(Object change, boolean start, Rect abs) {
        try {
            Point p = (Point) change.getClass().getMethod(start ? "getStartRelOffset" : "getEndRelOffset").invoke(change);
            if (p != null) return new Point(p);
        } catch (Throwable ignored) {
            // older Android
        }
        return new Point(abs.left, abs.top);
    }

    private static boolean hasMethod(Object o, String name) {
        for (Method m : o.getClass().getMethods()) if (m.getName().equals(name)) return true;
        return false;
    }
}
