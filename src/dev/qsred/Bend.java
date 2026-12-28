package dev.qsred;
import android.app.AndroidAppHelper;
import android.os.Build;
import android.provider.Settings;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import de.robv.android.xposed.*;
import java.lang.reflect.Method;
import java.util.*;

/**
 * Bending recents cards, adapted from HyperSpring's RecentsCurtain (olilio3/HyperSpring).
 * Cards bend against the direction of a swipe and spring back. The shader needs Android 13+,
 * so the AGSL classes are used through reflection to build against an older SDK.
 */
final class Bend {
    static final String AGSL =
        "uniform shader content;\n"
        + "uniform float2 size;\n"
        + "uniform float bend;\n"
        + "uniform float mode;\n"
        + "uniform float amount;\n"
        + "half4 main(float2 p) {\n"
        + "  float w = size.x;\n"
        + "  float s = (w - abs(bend)) / w;\n"
        + "  float t = p.y / size.y * 2.0 - 1.0;\n"
        + "  float y = p.y / size.y;\n"
        + "  float prof = mix(1.0 - t * t, -pow(y, 2.4), mode);\n"
        + "  float off = bend * prof + mix(max(-bend, 0.0), max(bend, 0.0), mode);\n"
        + "  float x = (p.x - off) / s;\n"
        + "  float edge = clamp(min(x, w - x) * s + 0.5, 0.0, 1.0);\n"
        + "  half4 bent = edge <= 0.0 ? half4(0.0) : content.eval(float2(clamp(x, 0.0, w), p.y)) * half(edge);\n"
        + "  if (amount >= 1.0) { return bent; }\n"
        + "  return mix(content.eval(p), bent, half(clamp(amount, 0.0, 1.0)));\n"
        + "}\n";

    static final float GAIN = 0.02f, MAX = 0.13f, K = 380f, ZETA = 0.55f, EPS = 0.3f;
    static final long LINGER_NS = 300_000_000L, FLING_NS = 700_000_000L;
    static final float BLEND_IN_S = 0.06f, BLEND_OUT_S = 0.14f;

    static volatile float strength;
    static volatile float mode;
    static long lastRead;

    static Class<?> taskViewClass, shaderClass, effectClass;
    static Method setF1, setF2, makeEffect, setEffect;
    static final WeakHashMap<View, Card> cards = new WeakHashMap<>();
    static ViewGroup stack;
    static boolean running, touching, touchSeen;
    static long lastKickNs, lastFrameNs, releasedNs;

    static final class Card {
        float x, v, b, bv, blend;
        boolean init, effect;
        Object shader;
        View.OnAttachStateChangeListener gone;
    }

    static void refresh() {
        long now = System.nanoTime();
        if (now - lastRead < 1_000_000_000L) return;
        lastRead = now;
        try {
            android.content.ContentResolver cr = AndroidAppHelper.currentApplication().getContentResolver();
            strength = Settings.Global.getInt(cr, "qsred_bend", 0) / 100f;
            mode = Settings.Global.getInt(cr, "qsred_bend_style", 0) == 1 ? 1f : 0f;
        } catch (Throwable t) { strength = 0f; }
    }

    static void install(ClassLoader cl) {
        if (Build.VERSION.SDK_INT < 33) { XposedBridge.log("QsRed bend needs Android 13"); return; }
        try {
            shaderClass = Class.forName("android.graphics.RuntimeShader");
            effectClass = Class.forName("android.graphics.RenderEffect");
            setF1 = shaderClass.getMethod("setFloatUniform", String.class, float.class);
            setF2 = shaderClass.getMethod("setFloatUniform", String.class, float.class, float.class);
            makeEffect = effectClass.getMethod("createRuntimeShaderEffect", shaderClass, String.class);
            setEffect = View.class.getMethod("setRenderEffect", effectClass);
            taskViewClass = XposedHelpers.findClass("com.miui.home.recents.views.TaskView", cl);
            Class<?> stackClass = XposedHelpers.findClass("com.miui.home.recents.views.TaskStackView", cl);
            XposedBridge.hookAllMethods(stackClass, "onStackScrollChanged", new XC_MethodHook() {
                protected void afterHookedMethod(MethodHookParam p) { kick((ViewGroup) p.thisObject); }
            });
            XC_MethodHook touch = new XC_MethodHook() {
                protected void beforeHookedMethod(MethodHookParam p) {
                    if (p.args.length == 1 && p.args[0] instanceof MotionEvent) onTouch((MotionEvent) p.args[0]);
                }
            };
            XposedBridge.hookAllMethods(stackClass, "dispatchTouchEvent", touch);
            XposedBridge.hookAllMethods(stackClass, "onInterceptTouchEvent", touch);
            XposedBridge.hookAllMethods(stackClass, "onTouchEvent", touch);
            XposedBridge.log("QsRed recents bend hooked");
        } catch (Throwable t) { XposedBridge.log(t); }
    }

    static void onTouch(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
                touchSeen = true; touching = true; break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (touching) releasedNs = System.nanoTime();
                touching = false; break;
            default: break;
        }
    }

    static boolean userMoving() { return !touchSeen || touching || System.nanoTime() - releasedNs < FLING_NS; }

    static void kick(ViewGroup s) {
        refresh();
        if (strength <= 0f) return;
        if (stack != s) { stopTracking(); stack = s; }
        lastKickNs = System.nanoTime();
        if (!running) {
            running = true;
            lastFrameNs = 0;
            Choreographer.getInstance().postFrameCallback(FRAME);
        }
    }

    static final Choreographer.FrameCallback FRAME = new Choreographer.FrameCallback() {
        public void doFrame(long frameTimeNanos) {
            ViewGroup s = stack;
            if (s == null || !s.isAttachedToWindow() || !s.isShown()) { stopTracking(); return; }
            refresh();
            float dt = lastFrameNs == 0 ? 0f : Math.min(0.05f, (frameTimeNanos - lastFrameNs) / 1e9f);
            lastFrameNs = frameTimeNanos;
            boolean moving = false;
            try {
                for (int i = 0, n = s.getChildCount(); i < n; i++) {
                    View v = s.getChildAt(i);
                    if (!taskViewClass.isInstance(v) || v.getWidth() <= 0) continue;
                    if (step(v, dt)) moving = true;
                }
            } catch (Throwable t) { XposedBridge.log(t); stopTracking(); return; }
            if (moving || System.nanoTime() - lastKickNs < LINGER_NS) Choreographer.getInstance().postFrameCallback(this);
            else running = false;
        }
    };

    static boolean step(View view, float dt) throws Exception {
        Card c = cardFor(view);
        float x = view.getX() + view.getWidth() * 0.5f;
        if (!c.init || dt <= 0f) { c.x = x; c.init = true; return false; }
        float vNow = (x - c.x) / dt;
        c.x = x;
        c.v += (vNow - c.v) * 0.5f;
        float max = view.getWidth() * MAX, str = strength;
        float target = userMoving() && str > 0f ? max * (float) Math.tanh(c.v * GAIN * str / max) : 0f;
        float damp = 2f * ZETA * (float) Math.sqrt(K);
        for (float left = dt; left > 0f; left -= 0.004f) {
            float h = Math.min(0.004f, left);
            c.bv += (K * (target - c.b) - damp * c.bv) * h;
            c.b += c.bv * h;
        }
        boolean bending = Math.abs(c.b) > EPS || Math.abs(c.bv) > 5f;
        float want = bending ? 1f : 0f;
        c.blend += (want - c.blend) * (1f - (float) Math.exp(-dt / (want > c.blend ? BLEND_IN_S : BLEND_OUT_S)));
        boolean active = bending || c.blend > 0.01f;
        if (active) {
            if (c.shader == null) c.shader = shaderClass.getConstructor(String.class).newInstance(AGSL);
            setF2.invoke(c.shader, "size", (float) view.getWidth(), (float) view.getHeight());
            setF1.invoke(c.shader, "bend", c.b);
            setF1.invoke(c.shader, "mode", mode);
            setF1.invoke(c.shader, "amount", Math.min(1f, c.blend));
            setEffect.invoke(view, makeEffect.invoke(null, c.shader, "content"));
            c.effect = true;
        } else if (c.effect) {
            setEffect.invoke(view, new Object[]{null});
            c.effect = false;
            c.b = c.bv = c.blend = 0f;
        }
        return active || Math.abs(c.v) > 20f;
    }

    static Card cardFor(View view) {
        Card c = cards.get(view);
        if (c != null) return c;
        c = new Card();
        c.gone = new View.OnAttachStateChangeListener() {
            public void onViewAttachedToWindow(View v) {}
            public void onViewDetachedFromWindow(View v) { clearCard(v); }
        };
        view.addOnAttachStateChangeListener(c.gone);
        cards.put(view, c);
        return c;
    }

    static void clearCard(View view) {
        Card c = cards.remove(view);
        if (c == null) return;
        if (c.gone != null) view.removeOnAttachStateChangeListener(c.gone);
        if (c.effect) try { setEffect.invoke(view, new Object[]{null}); } catch (Throwable t) { XposedBridge.log(t); }
    }

    static void stopTracking() {
        stack = null;
        for (View v : new ArrayList<>(cards.keySet())) if (v != null) clearCard(v);
        cards.clear();
        running = false;
        lastFrameNs = 0;
        touching = false;
    }
}
