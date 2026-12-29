package dev.qsred;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.view.animation.*;
import android.widget.LinearLayout;

/** Nav row with a liquid indicator: the leading edge runs ahead and the trailing edge catches up. */
class Dock extends LinearLayout {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float left = -1, right;
    private int target;
    private ValueAnimator a, b;
    Dock(Context c, int accent) { super(c); paint.setColor(accent); setWillNotDraw(false); }

    private ValueAnimator run(float from, float to, long ms, final boolean isLeft) {
        ValueAnimator v = ValueAnimator.ofFloat(from, to).setDuration(ms);
        v.setInterpolator(new OvershootInterpolator(0.9f));
        v.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { public void onAnimationUpdate(ValueAnimator x) {
            if (isLeft) left = (Float) x.getAnimatedValue(); else right = (Float) x.getAnimatedValue();
            invalidate();
        }});
        v.start();
        return v;
    }

    void move(int index) {
        target = index;
        View t = getChildAt(index);
        if (t == null || t.getWidth() == 0 || left < 0) { left = -1; invalidate(); return; }
        if (a != null) { a.cancel(); b.cancel(); }
        boolean forward = t.getLeft() > left;
        a = run(left, t.getLeft(), forward ? 520 : 260, true);
        b = run(right, t.getRight(), forward ? 260 : 520, false);
    }

    protected void onSizeChanged(int w, int h, int ow, int oh) { left = -1; }

    protected void dispatchDraw(Canvas c) {
        View t = getChildAt(target);
        if (t != null) {
            if (left < 0) { left = t.getLeft(); right = t.getRight(); }
            c.drawRoundRect(left, t.getTop(), right, t.getBottom(), t.getHeight() / 2f, t.getHeight() / 2f, paint);
        }
        super.dispatchDraw(c);
    }
}
