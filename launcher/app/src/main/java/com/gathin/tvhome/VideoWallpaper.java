package com.gathin.tvhome;

import android.content.Context;
import android.media.MediaPlayer;
import android.util.Log;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.io.File;

/**
 * wallpaper_video: the theme's wallpaper.mp4, muted and looping behind Home while Home is in front.
 *
 * A SurfaceView, not a TextureView: the frames go from the hardware decoder to their own layer, which the display
 * composer puts under Home's window, so the GPU never copies a 1080p frame (a Mali-470 would). The player is
 * released in onPause, so the app Home opens gets the TV's video decoder, and the still wallpaper shows again
 * until the first frame of the next start, so Home never flashes black.
 */
final class VideoWallpaper implements SurfaceHolder.Callback {
    private static final String TAG = "TvHome.VideoWallpaper";
    private final File file;
    private final SurfaceView surface;
    private final WallpaperPlayer still;
    private MediaPlayer player;
    private boolean wanted;
    private boolean surfaceReady;

    VideoWallpaper(Context context, FrameLayout root, File file, WallpaperPlayer still) {
        this.file = file;
        this.still = still;
        surface = new SurfaceView(context);
        surface.setFocusable(false);
        surface.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        surface.getHolder().addCallback(this);
        // First child: the window punches a hole for the surface, and every other view draws over it.
        root.addView(surface, 0, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    void start() {
        wanted = true;
        play();
    }

    void stop() {
        wanted = false;
        release();
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        surfaceReady = true;
        play();
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        surfaceReady = false;
        release();
    }

    private void play() {
        if (!wanted || !surfaceReady || player != null) return;
        MediaPlayer p = new MediaPlayer();
        player = p;
        try {
            p.setDataSource(file.getPath());
            p.setSurface(surface.getHolder().getSurface());
            p.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);
            p.setLooping(true);
            p.setVolume(0f, 0f);
            p.setOnPreparedListener(MediaPlayer::start);
            p.setOnInfoListener((mp, what, extra) -> {
                // The still picture under the surface's hole is only cleared once a frame is there to replace it.
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START && mp == player) still.setVisible(false);
                return false;
            });
            p.setOnErrorListener((mp, what, extra) -> {
                Log.w(TAG, "Playback failed: " + what + "/" + extra);
                release();
                return true;
            });
            p.prepareAsync();
        } catch (Exception failure) {
            Log.w(TAG, "Cannot play " + file.getName(), failure);
            release();
        }
    }

    private void release() {
        still.setVisible(true);
        if (player == null) return;
        MediaPlayer p = player;
        player = null;
        try {
            p.release();
        } catch (Exception ignored) {
            // already gone
        }
    }

    void close() {
        stop();
        surface.getHolder().removeCallback(this);
    }
}
