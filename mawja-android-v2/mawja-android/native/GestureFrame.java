package com.mawja.player;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * Player container with swipe gestures:
 * vertical swipe on the right half = volume, on the left half = brightness.
 * Taps pass through to the player controls; a double tap calls onDoubleTap.
 */
public class GestureFrame extends FrameLayout {
    public interface Listener { void onDoubleTap(); }
    public interface KeyListener { boolean onKey(int keyCode); }
    private KeyListener keyListener;
    public void setKeyListener(KeyListener l) { keyListener = l; }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (keyListener != null && e.getAction() == KeyEvent.ACTION_DOWN && keyListener.onKey(e.getKeyCode())) return true;
        return super.dispatchKeyEvent(e);
    }

    private final Activity activity;
    private final AudioManager audio;
    private final TextView badge;
    private final int slop;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideBadge;
    private Listener listener;

    private float downX, downY;
    private boolean dragging = false;
    private boolean leftSide = false;
    private float startBrightness;
    private int startVolume;
    private long lastTapUp = 0;

    public GestureFrame(Activity activity) {
        super(activity);
        this.activity = activity;
        audio = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
        slop = ViewConfiguration.get(activity).getScaledTouchSlop() * 2;

        badge = new TextView(activity);
        badge.setTextColor(Color.WHITE);
        badge.setTextSize(18);
        badge.setPadding(40, 20, 40, 20);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xCC15100D);
        bg.setCornerRadius(36);
        badge.setBackground(bg);
        badge.setVisibility(GONE);
        LayoutParams lp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        addView(badge, lp);
        hideBadge = new Runnable() {
            @Override
            public void run() { badge.setVisibility(GONE); }
        };
    }

    public void setListener(Listener l) { listener = l; }

    /** Keeps the badge above any views added later (the player). */
    public void bringBadgeToFront() { badge.bringToFront(); }

    public void showMessage(String text, long ms) {
        badge.setText(text);
        badge.setVisibility(VISIBLE);
        badge.bringToFront();
        handler.removeCallbacks(hideBadge);
        if (ms > 0) handler.postDelayed(hideBadge, ms);
    }

    public void hideMessage() {
        handler.removeCallbacks(hideBadge);
        badge.setVisibility(GONE);
    }

    private float currentBrightness() {
        float b = activity.getWindow().getAttributes().screenBrightness;
        if (b < 0) {
            try {
                b = android.provider.Settings.System.getInt(activity.getContentResolver(),
                    android.provider.Settings.System.SCREEN_BRIGHTNESS) / 255f;
            } catch (Exception e) {
                b = 0.5f;
            }
        }
        return b;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                dragging = false;
                leftSide = downX < getWidth() / 2f;
                startBrightness = currentBrightness();
                startVolume = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
                return false;
            case MotionEvent.ACTION_MOVE:
                float dy = e.getY() - downY;
                float dx = e.getX() - downX;
                if (!dragging && Math.abs(dy) > slop && Math.abs(dy) > Math.abs(dx) * 1.5f) {
                    dragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                }
                return false;
            case MotionEvent.ACTION_UP:
                if (!dragging) handleTap();
                return false;
            default:
                return false;
        }
    }

    private void handleTap() {
        long now = System.currentTimeMillis();
        if (now - lastTapUp < 300 && listener != null) {
            lastTapUp = 0;
            listener.onDoubleTap();
        } else {
            lastTapUp = now;
        }
    }

    private void adjust(MotionEvent e) {
        float h = Math.max(1, getHeight());
        float delta = (downY - e.getY()) / (h * 0.8f);
        if (leftSide) {
            float b = Math.max(0.02f, Math.min(1f, startBrightness + delta));
            WindowManager.LayoutParams a = activity.getWindow().getAttributes();
            a.screenBrightness = b;
            activity.getWindow().setAttributes(a);
            showMessage("\u2600  " + Math.round(b * 100) + "%", 800);
        } else {
            int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int v = Math.max(0, Math.min(max, Math.round(startVolume + delta * max)));
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0);
            showMessage("\uD83D\uDD0A  " + Math.round(v * 100f / Math.max(1, max)) + "%", 800);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging) {
                    float dy = e.getY() - downY;
                    float dx = e.getX() - downX;
                    if (Math.abs(dy) > slop && Math.abs(dy) > Math.abs(dx) * 1.5f) {
                        dragging = true;
                        getParent().requestDisallowInterceptTouchEvent(true);
                    } else {
                        return true;
                    }
                }
                adjust(e);
                return true;
            case MotionEvent.ACTION_UP:
                if (!dragging) handleTap();
                dragging = false;
                return true;
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                return true;
            default:
                return true;
        }
    }
}
