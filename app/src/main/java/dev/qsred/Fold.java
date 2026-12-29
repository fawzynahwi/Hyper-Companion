package dev.qsred;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.content.res.ColorStateList;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.*;
import java.util.ArrayList;

/** Each tab is a bento grid of sub-categories; tapping a tile opens its own screen. */
final class Fold {
    private static String open;
    private static Runnable back;

    static boolean back() {
        if (back == null) return false;
        back.run();
        return true;
    }
    static void reset() { if (back != null) back.run(); }

    static void apply(final Main m, final LinearLayout page) {
        style(m, page);
        ArrayList<View> loose = new ArrayList<View>();
        ArrayList<String> names = new ArrayList<String>();
        ArrayList<LinearLayout> bodies = new ArrayList<LinearLayout>();
        LinearLayout body = null;
        View[] kids = new View[page.getChildCount()];
        for (int i = 0; i < kids.length; i++) kids[i] = page.getChildAt(i);
        page.removeAllViews();
        for (View k : kids) {
            if ("sec".equals(k.getTag())) {
                names.add(((TextView) k).getText().toString());
                bodies.add(body = m.box(LinearLayout.VERTICAL));
            } else if (body == null) loose.add(k);
            else body.addView(k);
        }
        for (View v : loose) page.addView(v);
        if (names.size() < 2) {                       // nothing to nest
            for (LinearLayout b : bodies) page.addView(b);
            return;
        }
        final LinearLayout hub = m.box(LinearLayout.VERTICAL);
        page.addView(hub);
        LinearLayout row = null;
        for (int i = 0; i < names.size(); i++) {
            final String name = names.get(i);
            final LinearLayout detail = m.box(LinearLayout.VERTICAL);
            TextView up = m.text("\u2039   " + name, 22, m.fgColor, true);
            up.setPadding(m.dp(6), m.dp(14), 0, m.dp(8));
            detail.addView(up);
            detail.addView(bodies.get(i));
            detail.setVisibility(View.GONE);
            page.addView(detail);

            boolean wide = i == 0 || (i == names.size() - 1 && i % 2 == 1);
            View tile = tile(m, name, i);
            if (wide) m.add(hub, tile, -1, m.dp(150), 14);
            else {
                if (i % 2 == 1) { row = m.box(LinearLayout.HORIZONTAL); m.add(hub, row, -1, m.dp(170), 12); }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
                lp.setMargins(i % 2 == 1 ? 0 : m.dp(6), 0, i % 2 == 1 ? m.dp(6) : 0, 0);
                row.addView(tile, lp);
            }
            final Runnable close = new Runnable() { public void run() {
                back = null; open = null;
                detail.setVisibility(View.GONE);
                hub.setVisibility(View.VISIBLE);
                enter(hub, -m.dp(60));
            }};
            final Runnable show = new Runnable() { public void run() {
                back = close; open = name;
                hub.setVisibility(View.GONE);
                detail.setVisibility(View.VISIBLE);
                enter(detail, m.dp(90));
                m.scroll.scrollTo(0, 0);
            }};
            tile.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { show.run(); }});
            up.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { close.run(); }});
            if (name.equals(open)) { back = close; hub.setVisibility(View.GONE); detail.setVisibility(View.VISIBLE); }
        }
    }

    private static View tile(Main m, String name, int i) {
        boolean solid = i == 0;
        int base = solid ? m.accent : Hero.mix(m.cardColor, m.accent, 0.09f);
        int end = solid ? Hero.mix(m.accent, Color.BLACK, 0.45f) : m.cardColor;
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{base, end});
        g.setCornerRadius(m.dp(32));
        FrameLayout t = new FrameLayout(m);
        t.setBackground(m.press(g));
        t.setClipToOutline(true);
        t.setElevation(m.dp(3));
        TextView num = m.text("0" + (i + 1), 64, solid ? 0x40FFFFFF : (m.accent & 0xFFFFFF) | 0x33000000, true);
        t.addView(num, new FrameLayout.LayoutParams(-2, -2, Gravity.RIGHT | Gravity.TOP));
        num.setPadding(0, 0, m.dp(14), 0);
        TextView label = m.text(name, 19, solid ? m.onAccent : m.fgColor, true);
        label.setPadding(m.dp(18), 0, m.dp(14), m.dp(18));
        t.addView(label, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        m.bounce(t);
        return t;
    }

    private static void enter(ViewGroup g, int from) {
        for (int i = 0; i < g.getChildCount(); i++) {
            View v = g.getChildAt(i);
            v.animate().cancel();
            v.setAlpha(0); v.setTranslationX(from); v.setScaleX(0.9f); v.setScaleY(0.9f);
            v.animate().alpha(1).translationX(0).scaleX(1).scaleY(1).setStartDelay(i * 55L).setDuration(460)
                .setInterpolator(new OvershootInterpolator(0.8f)).start();
        }
    }

    /** Chunky gradient sliders, accent switches and soft card shadows. */
    private static void style(Main m, View v) {
        if (v instanceof SeekBar) {
            SeekBar s = (SeekBar) v;
            GradientDrawable track = m.round((m.accent & 0xFFFFFF) | 0x26000000, 12);
            GradientDrawable fill = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Hero.mix(m.accent, Color.BLACK, 0.3f), m.accent});
            fill.setCornerRadius(m.dp(12));
            LayerDrawable l = new LayerDrawable(new Drawable[]{track, new ClipDrawable(fill, Gravity.LEFT, ClipDrawable.HORIZONTAL)});
            l.setId(0, android.R.id.background);
            l.setId(1, android.R.id.progress);
            for (int i = 0; i < 2; i++) { l.setLayerHeight(i, m.dp(14)); l.setLayerGravity(i, Gravity.CENTER_VERTICAL | Gravity.FILL_HORIZONTAL); }
            int level = s.getProgress();
            s.setProgressTintList(null); s.setProgressBackgroundTintList(null); s.setThumbTintList(null);
            s.setProgressDrawable(l);
            s.setProgress(0); s.setProgress(level);
            GradientDrawable thumb = m.round(Color.WHITE, 8);
            thumb.setSize(m.dp(12), m.dp(28));
            thumb.setStroke(m.dp(2), m.accent);
            s.setThumb(thumb);
            s.setSplitTrack(false);
        } else if (v instanceof Switch) {
            Switch s = (Switch) v;
            int[][] states = {{android.R.attr.state_checked}, {}};
            s.setThumbTintList(new ColorStateList(states, new int[]{m.accent, 0xFFB8B8C0}));
            s.setTrackTintList(new ColorStateList(states, new int[]{m.accent, m.dimColor}));
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) style(m, g.getChildAt(i));
        }
    }
}
