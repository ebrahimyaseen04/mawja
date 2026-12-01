package com.mawja.player;

import android.content.res.Configuration;
import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(NativePlayerPlugin.class);
        super.onCreate(savedInstanceState);
    }

    /** Pressing Home while a channel plays keeps it going in a small floating window. */
    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        NativePlayerPlugin p = NativePlayerPlugin.instance;
        if (p != null && p.isPlaying()) p.enterPip();
    }

    /** Turning the phone sideways while a channel plays opens it full screen. */
    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        NativePlayerPlugin p = NativePlayerPlugin.instance;
        if (p != null) p.onOrientation(newConfig.orientation);
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, Configuration newConfig) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
        NativePlayerPlugin p = NativePlayerPlugin.instance;
        if (p != null) p.onPipChanged(isInPictureInPictureMode);
    }
}
