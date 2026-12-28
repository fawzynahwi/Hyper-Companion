package dev.qsred;
import android.animation.*;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;

/** Turns each section header and the views under it into a collapsible sub-category. */
final class Fold {
    static void apply(Main m, LinearLayout page) {
        View[] kids = new View[page.getChildCount()];
        for (int i = 0; i < kids.length; i++) kids[i] = page.getChildAt(i);
        page.removeAllViews();
        LinearLayout body = null;
        for (View k : kids) {
            if ("sec".equals(k.getTag())) body = group(m, page, ((TextView) k).getText().toString());
            else (body == null ? page : body).addView(k);
        }
    }

    private static LinearLayout group(final Main m, LinearLayout page, String name) {
        final SharedPreferences p = m.app();
        final String key = "open_" + name;
        LinearLayout head = m.box(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(m.dp(16), m.dp(14), m.dp(18), m.dp(14));
        head.setBackground(m.press(m.round(m.cardColor, 26)));
        View dot = new View(m);
        dot.setBackground(m.round(m.accent, 4));
        head.addView(dot, new LinearLayout.LayoutParams(m.dp(6), m.dp(22)));
        TextView t = m.text(name, 18, m.fgColor, true);
        t.setPadding(m.dp(14), 0, 0, 0);
        head.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        final TextView arrow = m.text("\u203A", 26, m.accent, false);
        head.addView(arrow);
        m.add(page, head, -1, -2, 12);

        final LinearLayout body = m.box(LinearLayout.VERTICAL);
        GradientDrawable rail = m.round(m.accent & 0x00FFFFFF | 0x55000000, 2);
        android.graphics.drawable.LayerDrawable line = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{rail});
        line.setLayerGravity(0, Gravity.LEFT | Gravity.FILL_VERTICAL);
        line.setLayerWidth(0, m.dp(2));
        line.setLayerInsetLeft(0, m.dp(8));
        body.setBackground(line);
        body.setPadding(m.dp(20), 0, 0, m.dp(4));
        page.addView(body, new LinearLayout.LayoutParams(-1, -2));
        boolean open = p.getBoolean(key, true);
        body.setVisibility(open ? View.VISIBLE : View.GONE);
        arrow.setRotation(open ? 90 : 0);

        head.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            final boolean show = !p.getBoolean(key, true);
            p.edit().putBoolean(key, show).apply();
            arrow.animate().rotation(show ? 90 : 0).setDuration(300).start();
            Object old = body.getTag();
            if (old != null) ((Animator) old).cancel();
            final int from = body.getVisibility() == View.VISIBLE ? body.getHeight() : 0;
            body.setVisibility(View.VISIBLE);
            body.measure(View.MeasureSpec.makeMeasureSpec(((View) body.getParent()).getWidth(), View.MeasureSpec.EXACTLY), 0);
            ValueAnimator a = ValueAnimator.ofInt(from, show ? body.getMeasuredHeight() : 0).setDuration(340);
            a.setInterpolator(new DecelerateInterpolator(2f));
            a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { public void onAnimationUpdate(ValueAnimator x) {
                body.getLayoutParams().height = (Integer) x.getAnimatedValue();
                body.setAlpha(show ? x.getAnimatedFraction() : 1 - x.getAnimatedFraction());
                body.requestLayout();
            }});
            a.addListener(new AnimatorListenerAdapter() {
                boolean cancelled;
                public void onAnimationCancel(Animator x) { cancelled = true; }
                public void onAnimationEnd(Animator x) {
                    if (cancelled) return;
                    body.getLayoutParams().height = -2;
                    body.setVisibility(show ? View.VISIBLE : View.GONE);
                    body.requestLayout();
                }
            });
            body.setTag(a);
            a.start();
        }});
        return body;
    }
}
