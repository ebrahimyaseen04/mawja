package com.mawja.player;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.OptIn;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.Player;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;
import java.util.ArrayList;
import java.util.Locale;

/** Shared UI pieces for the native player screens. */
@OptIn(markerClass = UnstableApi.class)
public final class UiBits {
    private UiBits() {}

    public interface FitListener { void onFit(String fit); }

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    // ------------------------------------------------------------ picture size, remembered

    public static String savedFit(Context c, String fallback) {
        return c.getSharedPreferences("mawja_player", Context.MODE_PRIVATE).getString("fit", fallback == null ? "contain" : fallback);
    }

    public static void saveFit(Context c, String fit) {
        SharedPreferences.Editor e = c.getSharedPreferences("mawja_player", Context.MODE_PRIVATE).edit();
        e.putString("fit", fit);
        e.apply();
    }

    public static int resizeFor(String fit) {
        if ("cover".equals(fit)) return AspectRatioFrameLayout.RESIZE_MODE_ZOOM;
        if ("fill".equals(fit)) return AspectRatioFrameLayout.RESIZE_MODE_FILL;
        return AspectRatioFrameLayout.RESIZE_MODE_FIT;
    }

    // ------------------------------------------------------------ buttons

    private static TextView glyph(Context c, String glyph, String description, boolean round) {
        TextView b = new TextView(c);
        b.setText(glyph);
        b.setTextColor(Color.WHITE);
        b.setTextSize(22);
        b.setGravity(Gravity.CENTER);
        b.setContentDescription(description);
        if (round) {
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(0x66000000);
            b.setBackground(bg);
        }
        b.setClickable(true);
        b.setFocusable(true);
        int s = dp(c, 48);
        b.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        return b;
    }

    private static View pipIcon(Context c) {
        TextView b = glyph(c, "", "Picture in picture", false);
        GradientDrawable outer = new GradientDrawable();
        outer.setStroke(dp(c, 2), Color.WHITE);
        outer.setCornerRadius(dp(c, 2));
        GradientDrawable inner = new GradientDrawable();
        inner.setColor(Color.WHITE);
        inner.setCornerRadius(dp(c, 1));
        LayerDrawable icon = new LayerDrawable(new Drawable[] { outer, inner });
        icon.setLayerInset(0, dp(c, 12), dp(c, 15), dp(c, 12), dp(c, 15));
        icon.setLayerInset(1, dp(c, 24), dp(c, 24), dp(c, 15), dp(c, 18));
        b.setBackground(icon);
        return b;
    }

    /** Top bar: [close] title / subtitle. Returns {bar, titleView, subtitleView, closeButton}. */
    public static Object[] topBar(Context c, String title, String subtitle) {
        LinearLayout bar = new LinearLayout(c);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        int p = dp(c, 12);
        bar.setPadding(p, p, p, p);
        bar.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { 0xB3000000, 0x00000000 }));
        TextView close = glyph(c, "\u2715", "Close", true);
        bar.addView(close);
        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(c, 14), 0, dp(c, 14), 0);
        TextView t = new TextView(c);
        t.setText(title);
        t.setTextColor(Color.WHITE);
        t.setTextSize(18);
        t.setSingleLine(true);
        TextView s = new TextView(c);
        s.setText(subtitle);
        s.setTextColor(0xFFD9CBBB);
        s.setTextSize(13);
        s.setSingleLine(true);
        texts.addView(t);
        texts.addView(s);
        bar.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        return new Object[] { bar, t, s, close };
    }

    /**
     * Puts picture-in-picture and one settings button in the controller's bottom-right row,
     * replacing the library's own settings and subtitle buttons. Returns false if the row was not found.
     */
    public static boolean installBottomButtons(Context c, PlayerView v, View.OnClickListener onPip, View.OnClickListener onSettings) {
        v.setShowSubtitleButton(false);
        View row = v.findViewById(androidx.media3.ui.R.id.exo_basic_controls);
        if (!(row instanceof ViewGroup)) return false;
        hideLibrarySettings(v);
        ViewGroup g = (ViewGroup) row;
        if (onPip != null) {
            View pip = pipIcon(c);
            pip.setOnClickListener(onPip);
            g.addView(pip, 0, new LinearLayout.LayoutParams(dp(c, 48), dp(c, 48)));
        }
        TextView gear = glyph(c, "\u2699\ufe0e", "Settings", false);
        gear.setOnClickListener(onSettings);
        g.addView(gear, onPip != null ? 1 : 0, new LinearLayout.LayoutParams(dp(c, 48), dp(c, 48)));
        return true;
    }

    public static void hideLibrarySettings(PlayerView v) {
        View s = v.findViewById(androidx.media3.ui.R.id.exo_settings);
        if (s != null) s.setVisibility(View.GONE);
    }

    // ------------------------------------------------------------ one settings menu

    /** Picture size, audio, subtitles and (for movies) speed, in one menu. */
    public static void showSettings(final Activity a, final Player p, final PlayerView v, final boolean ar,
                                    final boolean allowSpeed, final FitListener fitListener) {
        final ArrayList<String> labels = new ArrayList<>();
        final ArrayList<Integer> kinds = new ArrayList<>();
        labels.add(ar ? "\u062d\u062c\u0645 \u0627\u0644\u0635\u0648\u0631\u0629" : "Picture size");
        kinds.add(0);
        if (count(p, C.TRACK_TYPE_AUDIO) > 1) {
            labels.add(ar ? "\u0627\u0644\u0635\u0648\u062a" : "Audio");
            kinds.add(1);
        }
        if (count(p, C.TRACK_TYPE_TEXT) > 0) {
            labels.add(ar ? "\u0627\u0644\u062a\u0631\u062c\u0645\u0629" : "Subtitles");
            kinds.add(2);
        }
        if (allowSpeed) {
            labels.add(ar ? "\u0633\u0631\u0639\u0629 \u0627\u0644\u062a\u0634\u063a\u064a\u0644" : "Playback speed");
            kinds.add(3);
        }
        new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    int k = kinds.get(which);
                    if (k == 0) sizeMenu(a, v, ar, fitListener);
                    else if (k == 1) trackMenu(a, p, C.TRACK_TYPE_AUDIO, ar);
                    else if (k == 2) trackMenu(a, p, C.TRACK_TYPE_TEXT, ar);
                    else speedMenu(a, p, ar);
                }
            })
            .show();
    }

    private static void sizeMenu(Activity a, final PlayerView v, boolean ar, final FitListener fl) {
        final String[] fits = { "contain", "cover", "fill" };
        final int[] modes = { AspectRatioFrameLayout.RESIZE_MODE_FIT, AspectRatioFrameLayout.RESIZE_MODE_ZOOM, AspectRatioFrameLayout.RESIZE_MODE_FILL };
        String[] names = ar
            ? new String[] { "\u0645\u0644\u0627\u0626\u0645\u0629 (\u0628\u062f\u0648\u0646 \u0642\u0635)", "\u0645\u0644\u0621 \u0627\u0644\u0634\u0627\u0634\u0629 (\u0642\u0635 \u0627\u0644\u0623\u0637\u0631\u0627\u0641)", "\u062a\u0645\u062f\u064a\u062f" }
            : new String[] { "Fit (no crop)", "Fill screen (crop edges)", "Stretch" };
        int cur = 0;
        for (int i = 0; i < modes.length; i++) if (v.getResizeMode() == modes[i]) cur = i;
        new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(ar ? "\u062d\u062c\u0645 \u0627\u0644\u0635\u0648\u0631\u0629" : "Picture size")
            .setSingleChoiceItems(names, cur, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    v.setResizeMode(modes[which]);
                    saveFit(v.getContext(), fits[which]);
                    if (fl != null) fl.onFit(fits[which]);
                    d.dismiss();
                }
            })
            .show();
    }

    private static int count(Player p, int type) {
        int n = 0;
        for (Tracks.Group g : p.getCurrentTracks().getGroups()) {
            if (g.getType() != type) continue;
            for (int i = 0; i < g.length; i++) if (g.isTrackSupported(i)) n++;
        }
        return n;
    }

    private static String trackName(Format f, int n, boolean ar) {
        String name = f.label;
        if (name == null || name.isEmpty()) {
            if (f.language != null && !"und".equals(f.language)) {
                name = new Locale(f.language).getDisplayLanguage(ar ? new Locale("ar") : Locale.ENGLISH);
            } else {
                name = (ar ? "\u0645\u0633\u0627\u0631 " : "Track ") + n;
            }
        }
        return name;
    }

    private static void trackMenu(Activity a, final Player p, final int type, boolean ar) {
        final ArrayList<String> names = new ArrayList<>();
        final ArrayList<Tracks.Group> groups = new ArrayList<>();
        final ArrayList<Integer> idx = new ArrayList<>();
        int checked = -1;
        if (type == C.TRACK_TYPE_TEXT) {
            names.add(ar ? "\u0625\u064a\u0642\u0627\u0641" : "Off");
            groups.add(null);
            idx.add(-1);
            if (p.getTrackSelectionParameters().disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)) checked = 0;
        }
        int n = 1;
        for (Tracks.Group g : p.getCurrentTracks().getGroups()) {
            if (g.getType() != type) continue;
            for (int i = 0; i < g.length; i++) {
                if (!g.isTrackSupported(i)) continue;
                if (g.isTrackSelected(i) && checked < 0) checked = names.size();
                names.add(trackName(g.getTrackFormat(i), n++, ar));
                groups.add(g);
                idx.add(i);
            }
        }
        new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setSingleChoiceItems(names.toArray(new String[0]), checked, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    Tracks.Group g = groups.get(which);
                    if (g == null) {
                        p.setTrackSelectionParameters(p.getTrackSelectionParameters().buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build());
                    } else {
                        p.setTrackSelectionParameters(p.getTrackSelectionParameters().buildUpon()
                            .setTrackTypeDisabled(type, false)
                            .setOverrideForType(new TrackSelectionOverride(g.getMediaTrackGroup(), idx.get(which)))
                            .build());
                    }
                    d.dismiss();
                }
            })
            .show();
    }

    private static void speedMenu(Activity a, final Player p, boolean ar) {
        final float[] speeds = { 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f };
        String[] names = new String[speeds.length];
        int cur = 2;
        for (int i = 0; i < speeds.length; i++) {
            names[i] = (speeds[i] == 1f ? (ar ? "\u0639\u0627\u062f\u064a" : "Normal") : String.valueOf(speeds[i]) + "\u00d7");
            if (Math.abs(p.getPlaybackParameters().speed - speeds[i]) < 0.01f) cur = i;
        }
        new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setSingleChoiceItems(names, cur, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    p.setPlaybackSpeed(speeds[which]);
                    d.dismiss();
                }
            })
            .show();
    }
}
