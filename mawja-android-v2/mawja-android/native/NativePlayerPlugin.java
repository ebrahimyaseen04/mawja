package com.mawja.player;

import android.app.Activity;
import android.app.PictureInPictureParams;
import android.app.UiModeManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.view.KeyEvent;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.util.Rational;
import android.view.Gravity;
import android.view.OrientationEventListener;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.result.ActivityResult;
import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.lifecycle.Lifecycle;
import androidx.media3.common.ForwardingPlayer;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.util.ArrayList;

/**
 * Native ExoPlayer for Mawja.
 *  - play():   movies / episodes in a full-screen activity (returns position when closed)
 *  - inline(): live TV inside the page's video box, laid over the WebView.
 *              Turning the phone sideways opens full screen; it stays there until \u2715 or Back.
 */
@OptIn(markerClass = UnstableApi.class)
@CapacitorPlugin(name = "NativePlayer")
public class NativePlayerPlugin extends Plugin {

    static NativePlayerPlugin instance;

    private ExoPlayer exo;
    private PlayerView view;
    private GestureFrame frame;
    private LinearLayout topBar;
    private TextView topTitle;
    private TextView topSub;
    private OrientationEventListener uprightWatcher;
    private boolean fullscreen = false;
    private boolean inPip = false;
    private boolean arabic = true;
    private boolean resumeOnStart = false;
    private boolean autoArmed = true;
    private long exitedAt = 0;
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable armLater = new Runnable() {
        @Override
        public void run() {
            autoArmed = true;
            getActivity().setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        }
    };
    private float[] lastRect = null;
    private ArrayList<String> urls = new ArrayList<>();
    private int idx = 0;

    @Override
    public void load() {
        super.load();
        instance = this;
    }

    /** Tells the page whether it runs on a TV (remote control, no touch screen). */
    private volatile boolean updBusy = false;

    private void updEvent(String state, int p, String msg) {
        JSObject e = new JSObject();
        e.put("state", state);
        e.put("p", p);
        if (msg != null) e.put("msg", msg);
        notifyListeners("update", e);
    }

    /** Downloads the new APK into the app cache and opens the system installer. */
    @PluginMethod
    public void installUpdate(PluginCall call) {
        final String url = call.getString("url");
        if (url == null || url.isEmpty()) { call.reject("no url"); return; }
        if (updBusy) { call.resolve(); return; }
        updBusy = true;
        call.resolve();
        new Thread(() -> {
            java.io.File dir = new java.io.File(getContext().getCacheDir(), "updates");
            java.io.File out = new java.io.File(dir, "Mawja-update.apk");
            try {
                dir.mkdirs();
                if (out.exists()) out.delete();
                String u = url;
                java.net.HttpURLConnection c = null;
                for (int i = 0; i < 6; i++) {
                    c = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
                    c.setInstanceFollowRedirects(false);
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(30000);
                    c.setRequestProperty("Cache-Control", "no-cache");
                    int code = c.getResponseCode();
                    if (code >= 300 && code < 400) {
                        String loc = c.getHeaderField("Location");
                        c.disconnect();
                        if (loc == null) throw new Exception("redirect");
                        u = new java.net.URL(new java.net.URL(u), loc).toString();
                        continue;
                    }
                    if (code != 200) throw new Exception("HTTP " + code);
                    break;
                }
                long total = c.getContentLength();
                java.io.InputStream in = c.getInputStream();
                java.io.FileOutputStream fo = new java.io.FileOutputStream(out);
                byte[] buf = new byte[65536];
                long got = 0;
                int n, last = -1;
                while ((n = in.read(buf)) > 0) {
                    fo.write(buf, 0, n);
                    got += n;
                    int p = total > 0 ? (int) (got * 100 / total) : -1;
                    if (p != last) { last = p; updEvent("progress", p, null); }
                }
                fo.close();
                in.close();
                c.disconnect();
                updEvent("downloaded", 100, null);
                getActivity().runOnUiThread(() -> openInstaller(out));
            } catch (Exception e) {
                updEvent("error", 0, String.valueOf(e.getMessage()));
            } finally {
                updBusy = false;
            }
        }).start();
    }

    private void openInstaller(java.io.File apk) {
        try {
            Context ctx = getContext();
            if (Build.VERSION.SDK_INT >= 26 && !ctx.getPackageManager().canRequestPackageInstalls()) {
                updEvent("permission", 100, null);
                try {
                    Intent s = new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            android.net.Uri.parse("package:" + ctx.getPackageName()));
                    s.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    ctx.startActivity(s);
                } catch (Exception e2) {
                    Intent s = new Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS);
                    s.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    try { ctx.startActivity(s); } catch (Exception ignored) { }
                }
                return;
            }
            android.net.Uri uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".fileprovider", apk);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            updEvent("installing", 100, null);
        } catch (Exception e) {
            updEvent("error", 100, String.valueOf(e.getMessage()));
        }
    }

    /** Re-opens the installer for an APK that was already downloaded (after the user allowed installs). */
    @PluginMethod
    public void openDownloadedUpdate(PluginCall call) {
        java.io.File apk = new java.io.File(new java.io.File(getContext().getCacheDir(), "updates"), "Mawja-update.apk");
        if (!apk.exists()) { call.reject("missing"); return; }
        call.resolve();
        getActivity().runOnUiThread(() -> openInstaller(apk));
    }

    @PluginMethod
    public void info(PluginCall call) {
        JSObject r = new JSObject();
        boolean tv = false;
        try {
            UiModeManager m = (UiModeManager) getContext().getSystemService(Context.UI_MODE_SERVICE);
            tv = m != null && m.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION;
            tv = tv || !getContext().getPackageManager().hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN);
        } catch (Exception ignored) {
        }
        r.put("tv", tv);
        try {
            android.content.pm.PackageInfo pi = getContext().getPackageManager().getPackageInfo(getContext().getPackageName(), 0);
            r.put("versionName", pi.versionName);
            r.put("versionCode", Build.VERSION.SDK_INT >= 28 ? (int) pi.getLongVersionCode() : pi.versionCode);
        } catch (Exception ignored) {
        }
        call.resolve(r);
    }

    // ---------------------------------------------------------------- movies / episodes

    @PluginMethod
    public void play(PluginCall call) {
        ArrayList<String> list = readUrls(call);
        if (list.isEmpty()) {
            call.reject("no urls");
            return;
        }
        getActivity().runOnUiThread(new Runnable() {
            @Override
            public void run() { releaseInline(); }
        });
        Double start = call.getDouble("start", 0.0);
        Double back = call.getDouble("seekBack", 10.0), fwd = call.getDouble("seekFwd", 10.0);
        Intent intent = new Intent(getContext(), PlayerActivity.class);
        intent.putStringArrayListExtra("urls", list);
        intent.putExtra("title", call.getString("title", ""));
        intent.putExtra("subtitle", call.getString("subtitle", ""));
        intent.putExtra("live", Boolean.TRUE.equals(call.getBoolean("live", false)));
        intent.putExtra("fit", call.getString("fit", "contain"));
        intent.putExtra("lang", call.getString("lang", "ar"));
        intent.putExtra("startMs", (long) ((start == null ? 0.0 : start) * 1000));
        intent.putExtra("seekBackMs", (long) ((back == null ? 10.0 : back) * 1000));
        intent.putExtra("seekFwdMs", (long) ((fwd == null ? 10.0 : fwd) * 1000));
        startActivityForResult(call, intent, "playerResult");
    }

    @ActivityCallback
    private void playerResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        JSObject r = new JSObject();
        Intent d = result.getData();
        if (d != null) {
            r.put("position", d.getLongExtra("position", 0) / 1000.0);
            r.put("duration", d.getLongExtra("duration", 0) / 1000.0);
            r.put("ended", d.getBooleanExtra("ended", false));
            String fit = d.getStringExtra("fit");
            if (fit != null) r.put("fit", fit);
            String err = d.getStringExtra("error");
            if (err != null) r.put("error", err);
        }
        call.resolve(r);
    }

    // ---------------------------------------------------------------- live TV, inline

    @PluginMethod
    public void inline(final PluginCall call) {
        final ArrayList<String> list = readUrls(call);
        if (list.isEmpty()) {
            call.reject("no urls");
            return;
        }
        final float[] rect = readRect(call);
        final String title = call.getString("title", ""), subtitle = call.getString("subtitle", "");
        final String fit = call.getString("fit", "contain");
        arabic = !"en".equals(call.getString("lang", "ar"));
        getActivity().runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    ensureViews();
                    topTitle.setText(title);
                    topSub.setText(subtitle);
                    view.setResizeMode(UiBits.resizeFor(UiBits.savedFit(getContext(), fit)));
                    if (rect != null) lastRect = rect;
                    if (!fullscreen && !inPip) applyRect();
                    frame.setVisibility(View.VISIBLE);
                    urls = list;
                    idx = 0;
                    startCurrent();
                    call.resolve();
                } catch (Exception e) {
                    call.reject(String.valueOf(e.getMessage()));
                }
            }
        });
    }

    @PluginMethod
    public void rect(final PluginCall call) {
        final float[] rect = readRect(call);
        getActivity().runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (rect != null) lastRect = rect;
                if (frame != null && !fullscreen && !inPip) applyRect();
                call.resolve();
            }
        });
    }

    @PluginMethod
    public void visible(final PluginCall call) {
        final boolean on = Boolean.TRUE.equals(call.getBoolean("on", true));
        getActivity().runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (frame != null) frame.setVisibility(on ? View.VISIBLE : View.INVISIBLE);
                call.resolve();
            }
        });
    }

    @PluginMethod
    public void toggle(final PluginCall call) {
        getActivity().runOnUiThread(new Runnable() {
            @Override
            public void run() {
                JSObject r = new JSObject();
                if (exo != null) {
                    exo.setPlayWhenReady(!exo.getPlayWhenReady());
                    r.put("playing", exo.getPlayWhenReady());
                }
                call.resolve(r);
            }
        });
    }

    @PluginMethod
    public void mute(final PluginCall call) {
        final boolean on = Boolean.TRUE.equals(call.getBoolean("on", true));
        getActivity().runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (exo != null) exo.setVolume(on ? 0f : 1f);
                call.resolve();
            }
        });
    }

    @PluginMethod
    public void fullscreen(final PluginCall call) {
        final boolean on = Boolean.TRUE.equals(call.getBoolean("on", true));
        getActivity().runOnUiThread(new Runnable() {
            @Override
            public void run() {
                setFullscreen(on);
                call.resolve();
            }
        });
    }

    @PluginMethod
    public void pip(final PluginCall call) {
        getActivity().runOnUiThread(new Runnable() {
            @Override
            public void run() {
                enterPip();
                call.resolve();
            }
        });
    }

    @PluginMethod
    public void stop(final PluginCall call) {
        getActivity().runOnUiThread(new Runnable() {
            @Override
            public void run() {
                releaseInline();
                call.resolve();
            }
        });
    }

    // ---------------------------------------------------------------- internals

    private ArrayList<String> readUrls(PluginCall call) {
        ArrayList<String> list = new ArrayList<>();
        JSArray a = call.getArray("urls");
        if (a == null) return list;
        try {
            for (int i = 0; i < a.length(); i++) list.add(a.getString(i));
        } catch (Exception e) {
            list.clear();
        }
        return list;
    }

    private float[] readRect(PluginCall call) {
        Double x = call.getDouble("x"), y = call.getDouble("y"), w = call.getDouble("w"), h = call.getDouble("h");
        if (x == null || y == null || w == null || h == null) return null;
        return new float[] { x.floatValue(), y.floatValue(), w.floatValue(), h.floatValue() };
    }

    private void ensureViews() {
        if (frame != null) return;
        final Activity act = getActivity();
        frame = new GestureFrame(act);
        frame.setBackgroundColor(Color.BLACK);
        frame.setListener(new GestureFrame.Listener() {
            @Override
            public void onDoubleTap() { if (!inPip) setFullscreen(!fullscreen); }
        });
        frame.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        frame.setFocusable(false);
        // TV remote in full screen: channel keys (and up / down while the controls are hidden) switch channels
        frame.setKeyListener(new GestureFrame.KeyListener() {
            @Override
            public boolean onKey(int code) {
                if (!fullscreen) return false;
                if (code == KeyEvent.KEYCODE_CHANNEL_UP || code == KeyEvent.KEYCODE_PAGE_UP) { channel(-1); return true; }
                if (code == KeyEvent.KEYCODE_CHANNEL_DOWN || code == KeyEvent.KEYCODE_PAGE_DOWN) { channel(1); return true; }
                if (view != null && !view.isControllerFullyVisible()) {
                    if (code == KeyEvent.KEYCODE_DPAD_UP) { channel(-1); return true; }
                    if (code == KeyEvent.KEYCODE_DPAD_DOWN) { channel(1); return true; }
                }
                return false;
            }
        });

        view = new PlayerView(act);
        view.setUseController(false);
        view.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS);
        view.setShowRewindButton(false);
        view.setShowFastForwardButton(false);
        view.setShowNextButton(true);
        view.setShowPreviousButton(true);
        view.setControllerShowTimeoutMs(3000);
        frame.addView(view, 0, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        Object[] tb = UiBits.topBar(act, "", "");
        topBar = (LinearLayout) tb[0];
        topTitle = (TextView) tb[1];
        topSub = (TextView) tb[2];
        ((View) tb[3]).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { setFullscreen(false); }
        });
        topBar.setVisibility(View.GONE);
        frame.addView(topBar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        view.setControllerVisibilityListener(new PlayerView.ControllerVisibilityListener() {
            @Override
            public void onVisibilityChanged(int visibility) {
                topBar.setVisibility(fullscreen && !inPip ? visibility : View.GONE);
                UiBits.hideLibrarySettings(view);
            }
        });
        frame.bringBadgeToFront();

        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android) Mawja/2.1")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(20000);
        exo = new ExoPlayer.Builder(act, new DefaultRenderersFactory(act).setEnableDecoderFallback(true))
            .setMediaSourceFactory(new DefaultMediaSourceFactory(http))
            .build();
        exo.addListener(new Player.Listener() {
            @Override
            public void onPlayerError(@NonNull PlaybackException error) {
                if (idx + 1 < urls.size()) {
                    idx++;
                    startCurrent();
                } else {
                    frame.showMessage(arabic ? "\u062a\u0639\u0630\u0651\u0631 \u062a\u0634\u063a\u064a\u0644 \u0647\u0630\u0647 \u0627\u0644\u0642\u0646\u0627\u0629" : "This channel could not be played", 0);
                    JSObject r = new JSObject();
                    r.put("error", error.getErrorCodeName());
                    notifyListeners("state", r);
                }
            }

            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_READY) frame.hideMessage();
            }
        });

        // Live TV: next / previous buttons switch channels; no speed control.
        Player channelPlayer = new ForwardingPlayer(exo) {
            @Override
            public boolean isCommandAvailable(int command) {
                if (command == COMMAND_SET_SPEED_AND_PITCH) return false;
                if (command == COMMAND_SEEK_TO_NEXT || command == COMMAND_SEEK_TO_PREVIOUS
                    || command == COMMAND_SEEK_TO_NEXT_MEDIA_ITEM || command == COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM) return true;
                return super.isCommandAvailable(command);
            }

            @Override
            public Player.Commands getAvailableCommands() {
                return super.getAvailableCommands().buildUpon()
                    .add(COMMAND_SEEK_TO_NEXT).add(COMMAND_SEEK_TO_PREVIOUS)
                    .add(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM).add(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .remove(COMMAND_SET_SPEED_AND_PITCH)
                    .build();
            }

            @Override
            public void seekToNext() { channel(1); }

            @Override
            public void seekToPrevious() { channel(-1); }

            @Override
            public void seekToNextMediaItem() { channel(1); }

            @Override
            public void seekToPreviousMediaItem() { channel(-1); }
        };
        view.setPlayer(channelPlayer);

        UiBits.installBottomButtons(act, view,
            Build.VERSION.SDK_INT >= 26 ? new View.OnClickListener() {
                @Override
                public void onClick(View v) { enterPip(); }
            } : null,
            new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    UiBits.showSettings(act, exo, view, arabic, false, new UiBits.FitListener() {
                        @Override
                        public void onFit(String f) {
                            JSObject r = new JSObject();
                            r.put("fit", f);
                            notifyListeners("fit", r);
                        }
                    });
                }
            });

        ViewGroup content = act.findViewById(android.R.id.content);
        content.addView(frame, new FrameLayout.LayoutParams(1, 1, Gravity.TOP | Gravity.LEFT));
    }

    private void channel(int dir) {
        JSObject r = new JSObject();
        r.put("dir", dir);
        notifyListeners("channel", r);
    }

    private void startCurrent() {
        if (exo == null || urls.isEmpty()) return;
        String u = urls.get(idx);
        MediaItem.Builder b = new MediaItem.Builder().setUri(u);
        if (u.toLowerCase().contains(".m3u8")) b.setMimeType(MimeTypes.APPLICATION_M3U8);
        frame.hideMessage();
        exo.setMediaItem(b.build());
        exo.prepare();
        exo.setPlayWhenReady(true);
    }

    private void fillWindow() {
        frame.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void applyRect() {
        if (frame == null || lastRect == null) return;
        Activity act = getActivity();
        WebView wv = getBridge().getWebView();
        ViewGroup content = act.findViewById(android.R.id.content);
        int[] wl = new int[2];
        int[] cl = new int[2];
        wv.getLocationInWindow(wl);
        content.getLocationInWindow(cl);
        float d = act.getResources().getDisplayMetrics().density;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            Math.max(1, Math.round(lastRect[2] * d)), Math.max(1, Math.round(lastRect[3] * d)), Gravity.TOP | Gravity.LEFT);
        lp.leftMargin = wl[0] - cl[0] + Math.round(lastRect[0] * d);
        lp.topMargin = wl[1] - cl[1] + Math.round(lastRect[1] * d);
        frame.setLayoutParams(lp);
    }

    private void setFullscreen(boolean on) {
        if (frame == null || on == fullscreen) return;
        fullscreen = on;
        Activity act = getActivity();
        WindowInsetsControllerCompat ic = WindowCompat.getInsetsController(act.getWindow(), act.getWindow().getDecorView());
        if (on) {
            if (uprightWatcher != null) uprightWatcher.disable();
            ui.removeCallbacks(armLater);
            fillWindow();
            ic.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            ic.hide(WindowInsetsCompat.Type.systemBars());
            act.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
            view.setUseController(true);
            frame.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
            view.showController();
            view.requestFocus();
        } else {
            ic.show(WindowInsetsCompat.Type.systemBars());
            view.hideController();
            view.setUseController(false);
            topBar.setVisibility(View.GONE);
            portraitUntilUpright();
            frame.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            getBridge().getWebView().requestFocus();
            applyRect();
        }
        frame.bringToFront();
        JSObject r = new JSObject();
        r.put("on", on);
        notifyListeners("fullscreen", r);
    }

    /** After leaving full screen: back to portrait, then follow the sensor again once the phone is upright. */
    private void portraitUntilUpright() {
        final Activity act = getActivity();
        act.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        if (uprightWatcher == null) {
            uprightWatcher = new OrientationEventListener(act) {
                @Override
                public void onOrientationChanged(int deg) {
                    if (deg == ORIENTATION_UNKNOWN) return;
                    if ((deg < 30 || deg > 330) && System.currentTimeMillis() - exitedAt > 800) {
                        ui.removeCallbacks(armLater);
                        autoArmed = true;
                        getActivity().setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
                        disable();
                    }
                }
            };
        }
        autoArmed = false;
        exitedAt = System.currentTimeMillis();
        ui.removeCallbacks(armLater);
        if (uprightWatcher.canDetectOrientation()) uprightWatcher.enable();
        else ui.postDelayed(armLater, 2500);
    }

    boolean isPlaying() {
        return exo != null && exo.getPlayWhenReady() && frame != null && frame.getVisibility() == View.VISIBLE;
    }

    /** Called by MainActivity when the screen turns. */
    void onOrientation(int orientation) {
        // turning sideways enlarges the channel, but not in the 2 seconds after leaving full screen
        // and not until the phone has been held upright again
        if (orientation == Configuration.ORIENTATION_LANDSCAPE && autoArmed && !fullscreen && !inPip && isPlaying()
            && System.currentTimeMillis() - exitedAt > 2000) setFullscreen(true);
    }

    void enterPip() {
        if (Build.VERSION.SDK_INT < 26 || frame == null) return;
        // the floating window shows only the video, filling it
        fillWindow();
        view.hideController();
        view.setUseController(false);
        topBar.setVisibility(View.GONE);
        frame.bringToFront();
        try {
            getActivity().enterPictureInPictureMode(new PictureInPictureParams.Builder().setAspectRatio(new Rational(16, 9)).build());
        } catch (Exception e) {
            onPipChanged(false);
        }
    }

    /** Called by MainActivity when the app enters or leaves picture-in-picture. */
    void onPipChanged(boolean pip) {
        inPip = pip;
        if (frame == null) return;
        if (pip) {
            fillWindow();
            view.hideController();
            view.setUseController(false);
            topBar.setVisibility(View.GONE);
            frame.bringToFront();
        } else {
            // window closed with its \u2715 (the app is no longer started): stop playback completely
            if (!getActivity().getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED)) {
                closedFromPip();
                return;
            }
            if (fullscreen) {
                fillWindow();
                view.setUseController(true);
            } else {
                applyRect();
            }
        }
        JSObject r = new JSObject();
        r.put("on", pip);
        notifyListeners("pip", r);
    }

    private void closedFromPip() {
        inPip = false;
        releaseInline();
        notifyListeners("closed", new JSObject());
    }

    private void releaseInline() {
        if (fullscreen) setFullscreen(false);
        if (exo != null) {
            exo.release();
            exo = null;
        }
        if (frame != null) {
            ViewGroup p = (ViewGroup) frame.getParent();
            if (p != null) p.removeView(frame);
            frame = null;
            view = null;
        }
    }

    @Override
    protected void handleOnPause() {
        super.handleOnPause();
        boolean pip = Build.VERSION.SDK_INT >= 24 && getActivity().isInPictureInPictureMode();
        if (exo != null && !pip) {
            resumeOnStart = exo.getPlayWhenReady();
            exo.setPlayWhenReady(false);
        }
    }

    @Override
    protected void handleOnStop() {
        super.handleOnStop();
        // stopping while in the floating window means it was closed
        if (inPip) closedFromPip();
    }

    @Override
    protected void handleOnResume() {
        super.handleOnResume();
        if (exo != null && resumeOnStart) exo.setPlayWhenReady(true);
        resumeOnStart = false;
    }

    @Override
    protected void handleOnDestroy() {
        releaseInline();
        super.handleOnDestroy();
    }
}
