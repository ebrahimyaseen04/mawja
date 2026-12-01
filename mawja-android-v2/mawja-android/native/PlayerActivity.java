package com.mawja.player;

import android.app.Activity;
import android.app.PictureInPictureParams;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.util.Rational;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;
import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.media3.common.C;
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
import java.util.ArrayList;

/** Full-screen player for movies and episodes. */
@OptIn(markerClass = UnstableApi.class)
public class PlayerActivity extends Activity {
    private ExoPlayer player;
    private PlayerView view;
    private LinearLayout topBar;
    private ArrayList<String> urls;
    private int idx = 0;
    private boolean live;
    private boolean ended = false;
    private boolean finished = false;
    private boolean inPip = false;
    private long startMs;
    private GestureFrame root;
    private String lastError = null;
    private String fit = "contain";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Intent in = getIntent();
        urls = in.getStringArrayListExtra("urls");
        if (urls == null) urls = new ArrayList<>();
        live = in.getBooleanExtra("live", false);
        startMs = in.getLongExtra("startMs", 0);
        long back = in.getLongExtra("seekBackMs", 10000);
        long fwd = in.getLongExtra("seekFwdMs", 10000);

        root = new GestureFrame(this);
        root.setBackgroundColor(Color.BLACK);

        view = new PlayerView(this);
        view.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS);
        view.setShowNextButton(false);
        view.setShowPreviousButton(false);
        view.setControllerShowTimeoutMs(3000);
        root.addView(view, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        Object[] tb = UiBits.topBar(this, in.getStringExtra("title"), in.getStringExtra("subtitle"));
        topBar = (LinearLayout) tb[0];
        ((View) tb[3]).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { finishWithResult(); }
        });
        root.addView(topBar, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        final boolean arabic = !"en".equals(in.getStringExtra("lang"));
        fit = UiBits.savedFit(this, in.getStringExtra("fit"));
        view.setResizeMode(UiBits.resizeFor(fit));

        view.setControllerVisibilityListener(new PlayerView.ControllerVisibilityListener() {
            @Override
            public void onVisibilityChanged(int visibility) {
                topBar.setVisibility(inPip ? View.GONE : visibility);
                UiBits.hideLibrarySettings(view);
            }
        });

        root.bringBadgeToFront();
        setContentView(root);
        hideSystemUi();

        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::finishWithResult);
        }

        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android) Mawja/2.1")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(20000);
        DefaultRenderersFactory renderers = new DefaultRenderersFactory(this).setEnableDecoderFallback(true);
        player = new ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(new DefaultMediaSourceFactory(http))
            .setSeekBackIncrementMs(Math.max(1000, back))
            .setSeekForwardIncrementMs(Math.max(1000, fwd))
            .build();
        view.setPlayer(player);
        UiBits.installBottomButtons(this, view,
            Build.VERSION.SDK_INT >= 26 ? new View.OnClickListener() {
                @Override
                public void onClick(View v) { enterPip(); }
            } : null,
            new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    UiBits.showSettings(PlayerActivity.this, player, view, arabic, !live, new UiBits.FitListener() {
                        @Override
                        public void onFit(String f) { fit = f; }
                    });
                }
            });

        player.addListener(new Player.Listener() {
            @Override
            public void onPlayerError(@NonNull PlaybackException error) {
                lastError = error.getErrorCodeName();
                if (idx + 1 < urls.size()) {
                    idx++;
                    start();
                } else {
                    root.showMessage("\u062a\u0639\u0630\u0651\u0631 \u0627\u0644\u062a\u0634\u063a\u064a\u0644", 0);
                }
            }

            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_READY) root.hideMessage();
                if (state == Player.STATE_ENDED && !live) {
                    ended = true;
                    finishWithResult();
                }
            }
        });
        start();
    }

    private void start() {
        if (urls.isEmpty()) return;
        String u = urls.get(idx);
        MediaItem.Builder b = new MediaItem.Builder().setUri(u);
        if (u.toLowerCase().contains(".m3u8")) b.setMimeType(MimeTypes.APPLICATION_M3U8);
        player.setMediaItem(b.build());
        if (!live && startMs > 0) player.seekTo(startMs);
        player.prepare();
        player.setPlayWhenReady(true);
    }

    private void enterPip() {
        if (Build.VERSION.SDK_INT < 26) return;
        view.hideController();
        topBar.setVisibility(View.GONE);
        try {
            enterPictureInPictureMode(new PictureInPictureParams.Builder().setAspectRatio(new Rational(16, 9)).build());
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (player != null && player.getPlayWhenReady() && !finished) enterPip();
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPip, Configuration newConfig) {
        super.onPictureInPictureModeChanged(isInPip, newConfig);
        inPip = isInPip;
        view.setUseController(!isInPip);
        topBar.setVisibility(isInPip ? View.GONE : View.VISIBLE);
        if (!isInPip) hideSystemUi();
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && !inPip) hideSystemUi();
    }

    private void finishWithResult() {
        if (finished) return;
        finished = true;
        Intent d = new Intent();
        if (player != null) {
            d.putExtra("position", Math.max(0, player.getCurrentPosition()));
            long du = player.getDuration();
            d.putExtra("duration", du == C.TIME_UNSET ? 0L : du);
        }
        d.putExtra("ended", ended);
        d.putExtra("fit", fit);
        if (lastError != null) d.putExtra("error", lastError);
        setResult(RESULT_OK, d);
        finish();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        finishWithResult();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (player != null) player.pause();
        // closing the picture-in-picture window ends playback and returns the position
        if (inPip && !finished) finishWithResult();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (player != null) {
            player.release();
            player = null;
        }
    }
}
