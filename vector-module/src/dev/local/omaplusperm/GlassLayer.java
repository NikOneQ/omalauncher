package dev.local.omaplusperm;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.hardware.HardwareBuffer;
import android.media.Image;
import android.media.ImageReader;
import android.view.SurfaceControl;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewTreeObserver;

import org.json.JSONObject;

import java.io.File;

import de.robv.android.xposed.XposedBridge;

/**
 * Liquid Glass under a live widget, for a launcher that draws its own wallpaper in its window (Folio): the widget's
 * SurfaceView sits under the launcher's window, so through its hole only the phone's wallpaper would show, which isn't
 * the picture the launcher shows. This layer goes between: a child of the SurfaceView's surface, under the tile, so it
 * moves with the widget. It draws the launcher's picture exactly as its home shows it (scaled to cover the window, with
 * Folio's dark dim and its bands behind text) and over it, inside the widget's rounded shape, the glass: the picture
 * blurred, Folio's edge that bends it, its rim of light and its darkening, from Folio's own Liquid Glass settings. Outside
 * the shape it is clear when the tile is over the launcher's window, and the picture as home shows it when the tile is
 * under it (an older Omalauncher+). It's drawn again whenever the widget moves, and handed to the screen with the
 * launcher's frame that moved it (applyTransactionOnDraw), so it never lags behind a scroll.
 */
final class GlassLayer implements ViewTreeObserver.OnPreDrawListener {
    private static final String TAG = "OmaPlusWidgets: ";
    /** Folio's background, in its files. */
    private static final String PICTURE = "launcher-background.jpg";
    /** The picture is kept at most this many pixels on its longer side, like Folio's (BEND_PICTURE_PX). */
    private static final float PICTURE_PX = 1600f;
    /** The blurred copy is this much smaller; blurred again when drawn bigger, by the bilinear lookup. */
    private static final int BLUR_DOWN = 6;

    private final SurfaceView view;
    private SurfaceControl layer;
    private ImageReader reader;
    /** Over the launcher's window (the module put the SurfaceView on top): outside the glass shows the launcher itself. */
    private boolean onTop;
    private int width, height;
    private final int[] at = new int[2];
    private int drawnX = Integer.MIN_VALUE, drawnY, drawnW, drawnH;
    private boolean listening;

    private static Backdrop backdrop;

    /** The launcher's picture as home shows it, sharp and blurred, for one window size; and Folio's glass settings. */
    private static final class Backdrop {
        String key;
        Bitmap sharp, soft;
        float bevel = 0.30f, bend = 2f, shine = 0.70f, edge = 0.50f, darken = 0.30f;
        boolean dark;
    }

    private GlassLayer(SurfaceView view) {
        this.view = view;
    }

    /** A glass layer for [view], or null in a launcher without a picture of its own (its holes show the real wallpaper). */
    static GlassLayer forWidget(SurfaceView view) {
        if (!new File(view.getContext().getFilesDir(), PICTURE).isFile()) return null;
        return new GlassLayer(view);
    }

    /** The tile is over the launcher's window from now on. */
    void overWindow() {
        onTop = true;
        drawnX = Integer.MIN_VALUE;
        draw();
        view.invalidate();
    }

    /** The SurfaceView has a surface (again), [w] x [h]. Main thread. */
    void shown(int w, int h) {
        width = w;
        height = h;
        try {
            SurfaceControl parent = view.getSurfaceControl();
            if (parent == null || !parent.isValid()) return;
            if (layer == null || !layer.isValid()) {
                release();
                layer = new SurfaceControl.Builder().setName("OmaPlus glass").setParent(parent)
                        .setFormat(PixelFormat.TRANSLUCENT).setHidden(false).build();
                new SurfaceControl.Transaction().setLayer(layer, -1).setVisibility(layer, true).apply();
            }
            if (reader == null || reader.getWidth() != w || reader.getHeight() != h) {
                if (reader != null) reader.close();
                reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 4,
                        HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE | HardwareBuffer.USAGE_GPU_COLOR_OUTPUT | HardwareBuffer.USAGE_COMPOSER_OVERLAY);
            }
            if (!listening) {
                view.getViewTreeObserver().addOnPreDrawListener(this);
                listening = true;
            }
            drawnX = Integer.MIN_VALUE;
            draw();
            view.invalidate();
        } catch (Throwable t) {
            XposedBridge.log(TAG + "no glass: " + t);
            release();
        }
    }

    /** The surface went away: so does the layer. */
    void hidden() {
        if (listening) {
            ViewTreeObserver o = view.getViewTreeObserver();
            if (o.isAlive()) o.removeOnPreDrawListener(this);
            listening = false;
        }
        release();
    }

    private void release() {
        if (reader != null) reader.close();
        reader = null;
        if (layer != null && layer.isValid()) new SurfaceControl.Transaction().reparent(layer, null).apply();
        if (layer != null) layer.release();
        layer = null;
    }

    @Override
    public boolean onPreDraw() {
        try {
            draw();
        } catch (Throwable t) {
            XposedBridge.log(TAG + "glass not drawn: " + t);
            hidden();
        }
        return true;
    }

    private void draw() {
        if (reader == null || layer == null || !layer.isValid() || width <= 0 || height <= 0) return;
        View root = view.getRootView();
        int ww = root.getWidth(), wh = root.getHeight();
        if (ww <= 0 || wh <= 0) return;
        view.getLocationInWindow(at);
        Backdrop b = backdrop(view.getContext(), ww, wh);
        if (b == null) return;
        if (at[0] == drawnX && at[1] == drawnY && width == drawnW && height == drawnH) return;
        drawnX = at[0];
        drawnY = at[1];
        drawnW = width;
        drawnH = height;
        float density = view.getResources().getDisplayMetrics().density;
        float shortSide = Math.min(width, height);
        RuntimeShader s = new RuntimeShader(SOURCE);
        Matrix m = new Matrix();
        m.setScale(ww / (float) b.sharp.getWidth(), wh / (float) b.sharp.getHeight());
        m.postTranslate(-at[0], -at[1]);
        BitmapShader sharp = new BitmapShader(b.sharp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        sharp.setLocalMatrix(m);
        Matrix ms = new Matrix();
        ms.setScale(ww / (float) b.soft.getWidth(), wh / (float) b.soft.getHeight());
        ms.postTranslate(-at[0], -at[1]);
        BitmapShader soft = new BitmapShader(b.soft, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        soft.setLocalMatrix(ms);
        s.setInputShader("sharp", sharp);
        s.setInputShader("soft", soft);
        s.setFloatUniform("size", width, height);
        s.setFloatUniform("radius", Math.min(24f * density, shortSide / 2f));
        s.setFloatUniform("bevel", Math.max(Math.min(shortSide * b.bevel, 24f * density), 2f));
        s.setFloatUniform("strength", b.bend);
        s.setFloatUniform("shine", b.shine);
        s.setFloatUniform("edge", b.edge);
        s.setFloatUniform("tint", b.dark ? b.darken : 0f);
        s.setFloatUniform("clear", onTop ? 1f : 0f);
        Paint p = new Paint();
        p.setShader(s);
        Canvas c = reader.getSurface().lockHardwareCanvas();
        try {
            c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
            c.drawRect(0, 0, width, height, p);
        } finally {
            reader.getSurface().unlockCanvasAndPost(c);
        }
        final Image image;
        try {
            image = reader.acquireLatestImage();
        } catch (IllegalStateException full) {
            drawnX = Integer.MIN_VALUE;
            return;
        }
        if (image == null) {
            drawnX = Integer.MIN_VALUE;
            return;
        }
        HardwareBuffer hb = image.getHardwareBuffer();
        if (hb == null) {
            image.close();
            return;
        }
        android.hardware.SyncFence ready = null;
        try {
            ready = image.getFence();
        } catch (java.io.IOException noFence) {
            ready = null;
        }
        SurfaceControl.Transaction t = new SurfaceControl.Transaction()
                .setBuffer(layer, hb, ready, fence -> image.close());
        hb.close();
        if (view.getRootSurfaceControl() != null) view.getRootSurfaceControl().applyTransactionOnDraw(t);
        else t.apply();
    }

    /** Made once per window size, picture and appearance; read on the main thread, as it is drawn. */
    private static Backdrop backdrop(Context ctx, int ww, int wh) {
        File f = new File(ctx.getFilesDir(), PICTURE);
        boolean dark = (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        String key = ww + "x" + wh + " " + f.lastModified() + " " + dark;
        Backdrop b = backdrop;
        if (b != null && key.equals(b.key)) return b;
        Bitmap photo = BitmapFactory.decodeFile(f.getPath());
        if (photo == null) return null;
        b = new Backdrop();
        b.key = key;
        b.dark = dark;
        boolean scrim = true, dimDark = true;
        try {
            String state = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE).getString("state", null);
            if (state != null) {
                JSONObject o = new JSONObject(state);
                scrim = o.optBoolean("homeScrim", false) && !"DARK".equals(o.optString("homeInk"));
                dimDark = o.optBoolean("dimWallpaperDark", true);
                JSONObject g = o.optJSONObject("liquidGlass");
                if (g != null) {
                    float i = (float) g.optDouble("intensity", 1);
                    b.bevel = 0.30f * i;
                    b.bend = 2f * i;
                    b.shine = (float) g.optDouble("shine", b.shine);
                    b.edge = (float) g.optDouble("edge", b.edge);
                    b.darken = (float) g.optDouble("darken", b.darken);
                }
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + "Folio's settings not read: " + t);
        }
        // As Folio's LiquidGlassWallpaper: the window's shape, at most 1600 px long, the picture scaled to cover it.
        float k = Math.min(1f, PICTURE_PX / Math.max(ww, wh));
        int bw = Math.max(1, Math.round(ww * k)), bh = Math.max(1, Math.round(wh * k));
        Bitmap sharp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(sharp);
        float sourceAspect = photo.getWidth() / (float) photo.getHeight(), aspect = bw / (float) bh;
        int sw, sh;
        if (sourceAspect > aspect) {
            sh = photo.getHeight();
            sw = Math.max(1, Math.min(photo.getWidth(), (int) (sh * aspect)));
        } else {
            sw = photo.getWidth();
            sh = Math.max(1, Math.min(photo.getHeight(), (int) (sw / aspect)));
        }
        int sx = (photo.getWidth() - sw) / 2, sy = (photo.getHeight() - sh) / 2;
        c.drawBitmap(photo, new Rect(sx, sy, sx + sw, sy + sh), new Rect(0, 0, bw, bh), new Paint(Paint.FILTER_BITMAP_FLAG));
        // Home's dark dim, then its bands behind text: HomeScrim's raised cosines, a third of the window each.
        float dim = dark && dimDark ? 0.3f : 0f;
        if (dim > 0f) c.drawColor(Color.argb(dim, 0f, 0f, 0f));
        if (scrim) {
            band(c, bw, bh, under(0.29f, dim), true);
            band(c, bw, bh, under(0.32f, dim), false);
        }
        b.sharp = sharp;
        b.soft = blur(sharp);
        photo.recycle();
        backdrop = b;
        return b;
    }

    private static float under(float target, float dim) {
        return dim >= 1f ? 0f : Math.max(0f, Math.min(1f, (target - dim) / (1f - dim)));
    }

    private static void band(Canvas c, int w, int h, float peak, boolean top) {
        if (peak <= 0f) return;
        float band = h * 0.34f;
        int n = 7;
        int[] colors = new int[n];
        float[] stops = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f);
            colors[i] = Color.argb(peak * (0.5f + 0.5f * (float) Math.cos(Math.PI * t)), 0f, 0f, 0f);
            stops[i] = t;
        }
        Paint p = new Paint();
        p.setShader(top ? new LinearGradient(0, 0, 0, band, colors, stops, Shader.TileMode.CLAMP)
                : new LinearGradient(0, h, 0, h - band, colors, stops, Shader.TileMode.CLAMP));
        if (top) c.drawRect(0, 0, w, band, p);
        else c.drawRect(0, h - band, w, h, p);
    }

    /** The picture blurred: made small, then three box blurs, close to a Gaussian of about 7 dp once drawn full size. */
    private static Bitmap blur(Bitmap src) {
        int w = Math.max(1, src.getWidth() / BLUR_DOWN), h = Math.max(1, src.getHeight() / BLUR_DOWN);
        Bitmap small = Bitmap.createScaledBitmap(src, w, h, true);
        int[] px = new int[w * h], tmp = new int[w * h];
        small.getPixels(px, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < 3; pass++) {
            box(px, tmp, w, h, 2, true);
            box(tmp, px, w, h, 2, false);
        }
        small.setPixels(px, 0, w, 0, 0, w, h);
        return small;
    }

    private static void box(int[] in, int[] out, int w, int h, int r, boolean across) {
        int len = across ? w : h, lines = across ? h : w;
        for (int line = 0; line < lines; line++) {
            for (int i = 0; i < len; i++) {
                int a = 0, rr = 0, g = 0, bb = 0, n = 0;
                for (int k = -r; k <= r; k++) {
                    int j = Math.max(0, Math.min(len - 1, i + k));
                    int c = in[across ? line * w + j : j * w + line];
                    a += c >>> 24; rr += (c >> 16) & 255; g += (c >> 8) & 255; bb += c & 255; n++;
                }
                out[across ? line * w + i : i * w + line] = ((a / n) << 24) | ((rr / n) << 16) | ((g / n) << 8) | (bb / n);
            }
        }
    }

    /**
     * Folio's LiquidGlassRim shader (its edge's dome profile, the coloured glow and the rim of light are by 3n1r0pia, see
     * Folio's THIRD_PARTY_NOTICES), drawn over the whole widget: inside, the blurred picture with Folio's faint white and
     * its dark tint; in the edge band, the sharp picture bent inward; outside the rounded shape, the picture as home shows it.
     */
    private static final String SOURCE =
            "uniform shader sharp;\n"
            + "uniform shader soft;\n"
            + "uniform float2 size;\n"
            + "uniform float radius;\n"
            + "uniform float bevel;\n"
            + "uniform float strength;\n"
            + "uniform float shine;\n"
            + "uniform float edge;\n"
            + "uniform float tint;\n"
            + "uniform float clear;\n"
            + "half4 main(float2 p) {\n"
            + "  float2 c = size * 0.5;\n"
            + "  float2 q = abs(p - c) - (c - float2(radius));\n"
            + "  float d = -(length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - radius);\n"
            + "  half3 home = sharp.eval(p).rgb;\n"
            + "  if (d < -1.0) return clear > 0.5 ? half4(0.0) : half4(home, 1.0);\n"
            + "  float W = bevel;\n"
            + "  half3 inside = mix(soft.eval(p).rgb, half3(1.0), half(0.04)) * half(1.0 - tint);\n"
            + "  half3 col = inside;\n"
            + "  if (d < W * 0.95) {\n"
            + "    float2 s = sign(p - c);\n"
            + "    float2 g;\n"
            + "    if (q.x > 0.0 || q.y > 0.0) { float2 qq = max(q, float2(0.0)); g = s * qq / (length(qq) + 0.0001); }\n"
            + "    else {\n"
            + "      float wx = clamp(1.0 + q.x / W, 0.0, 1.0); wx = wx * wx;\n"
            + "      float wy = clamp(1.0 + q.y / W, 0.0, 1.0); wy = wy * wy;\n"
            + "      float2 v = float2(s.x * wx, s.y * wy);\n"
            + "      g = v / (length(v) + 0.0001);\n"
            + "    }\n"
            + "    float2 n = -g;\n"
            + "    float dd = max(d, 0.0);\n"
            + "    float t = clamp(dd / W, 0.0, 1.0);\n"
            + "    float pr = 1.0 - t;\n"
            + "    float bend = 1.0 - sqrt(max(1.0 - pr * pr, 0.0));\n"
            + "    float2 sp = p + n * (bend * strength * W);\n"
            + "    float disp = 0.035 * W * bend * strength;\n"
            + "    half3 b;\n"
            + "    b.r = sharp.eval(sp + n * disp).r;\n"
            + "    b.g = sharp.eval(sp).g;\n"
            + "    b.b = sharp.eval(sp - n * disp).b;\n"
            + "    float rim = 1.0 - smoothstep(0.5, 1.9, dd);\n"
            + "    float facing = clamp(dot(g, float2(-0.707, -0.707)) * 0.5 + 0.5, 0.0, 1.0);\n"
            + "    float sheen = 0.25 + 0.75 * facing;\n"
            + "    half3 refl = sharp.eval(p + n * (0.12 * W)).rgb;\n"
            + "    half lum = dot(refl, half3(0.299, 0.587, 0.114));\n"
            + "    half3 reflSat = clamp(mix(half3(lum), refl, half(2.6)) * half(1.4), half3(0.0), half3(1.0));\n"
            + "    half chroma = half(clamp((max(refl.r, max(refl.g, refl.b)) - min(refl.r, min(refl.g, refl.b))) * 2.5, 0.0, 1.0));\n"
            + "    float glow = exp(-dd / max(0.06 * W, 1.0));\n"
            + "    b = mix(b, reflSat, half(glow * edge) * chroma);\n"
            + "    b = mix(b, half3(1.0), half(0.04));\n"
            + "    b *= half(1.0 - tint);\n"
            + "    half3 rimCol = mix(half3(1.0), reflSat, half(edge));\n"
            + "    b = mix(b, rimCol, half(rim * sheen * shine));\n"
            + "    float a = 1.0 - smoothstep(0.45, 0.95, t);\n"
            + "    col = mix(inside, b, half(a));\n"
            + "  }\n"
            + "  half k = half(clamp(d + 1.0, 0.0, 1.0));\n"
            + "  return clear > 0.5 ? half4(col * k, k) : half4(mix(home, col, k), 1.0);\n"
            + "}\n";
}
