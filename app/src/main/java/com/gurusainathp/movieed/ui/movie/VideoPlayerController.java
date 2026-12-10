package com.gurusainathp.movieed.ui.movie;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.net.Uri;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.gurusainathp.movieed.R;
import com.gurusainathp.movieed.data.remote.dto.TmdbVideoDto;
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants;
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer;
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener;
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.FullscreenListener;
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions;
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView;

import java.util.ArrayList;
import java.util.List;

import kotlin.Unit;
import kotlin.jvm.functions.Function0;

/**
 * Owns the whole "Trailers & Videos" section of the details screen:
 * thumbnail -> lazy player -> auto-advance -> fullscreen -> error fallback.
 * <p>
 * The YouTube player is only initialised the first time the user taps play.
 */
public class VideoPlayerController {

    public interface FullscreenCallback {
        void onFullscreenChanged(boolean isFullscreen);
    }

    private final AppCompatActivity activity;
    private final FullscreenCallback fullscreenCallback;

    private final View layoutHeader;
    private final TextView tvCounter;
    private final ImageButton btnPrev;
    private final ImageButton btnNext;
    private final View cardPlayer;
    private final ImageView ivThumbnail;
    private final View scrim;
    private final View btnPlay;
    private final View progress;
    private final View errorOverlay;
    private final YouTubePlayerView playerView;
    private final TextView tvTypeBadge;
    private final TextView tvTitle;
    private final RecyclerView rvStrip;
    private final VideoThumbnailAdapter stripAdapter;
    private final FrameLayout fullscreenContainer;

    private List<TmdbVideoDto> videos = new ArrayList<>();
    private int index = 0;
    private boolean isPlaying = false;
    private boolean initStarted = false;
    private YouTubePlayer player;

    private boolean fullscreen = false;
    private Function0<Unit> exitFullscreenAction;

    public VideoPlayerController(@NonNull AppCompatActivity activity,
                                 @NonNull FullscreenCallback fullscreenCallback) {
        this.activity = activity;
        this.fullscreenCallback = fullscreenCallback;

        layoutHeader = activity.findViewById(R.id.layout_videos_header);
        tvCounter = activity.findViewById(R.id.tv_videos_counter);
        btnPrev = activity.findViewById(R.id.btn_chevron_left);
        btnNext = activity.findViewById(R.id.btn_chevron_right);
        cardPlayer = activity.findViewById(R.id.card_video_player);
        ivThumbnail = activity.findViewById(R.id.iv_video_thumbnail);
        scrim = activity.findViewById(R.id.view_thumbnail_scrim);
        btnPlay = activity.findViewById(R.id.btn_video_play);
        progress = activity.findViewById(R.id.progress_video_loading);
        errorOverlay = activity.findViewById(R.id.layout_video_error);
        playerView = activity.findViewById(R.id.youtube_player_view);
        tvTypeBadge = activity.findViewById(R.id.tv_video_type_badge);
        tvTitle = activity.findViewById(R.id.tv_video_title);
        rvStrip = activity.findViewById(R.id.rv_video_strip);
        fullscreenContainer = activity.findViewById(R.id.fullscreen_container);

        stripAdapter = new VideoThumbnailAdapter((position, video) -> select(position, isPlaying));
        rvStrip.setLayoutManager(new LinearLayoutManager(activity, LinearLayoutManager.HORIZONTAL, false));
        rvStrip.setAdapter(stripAdapter);

        View.OnClickListener playClick = v -> play();
        btnPlay.setOnClickListener(playClick);
        ivThumbnail.setOnClickListener(playClick);
        btnPrev.setOnClickListener(v -> select(index - 1, isPlaying));
        btnNext.setOnClickListener(v -> select(index + 1, isPlaying));
        activity.findViewById(R.id.btn_watch_on_youtube).setOnClickListener(v -> openOnYouTube());

        playerView.addFullscreenListener(new FullscreenListener() {
            @Override
            public void onEnterFullscreen(@NonNull View fullscreenView, @NonNull Function0<Unit> exitFullscreen) {
                fullscreen = true;
                exitFullscreenAction = exitFullscreen;
                playerView.setVisibility(View.GONE);
                fullscreenContainer.setVisibility(View.VISIBLE);
                fullscreenContainer.addView(fullscreenView);
                VideoPlayerController.this.fullscreenCallback.onFullscreenChanged(true);
                activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
                setSystemBarsHidden(true);
            }

            @Override
            public void onExitFullscreen() {
                fullscreen = false;
                exitFullscreenAction = null;
                playerView.setVisibility(View.VISIBLE);
                fullscreenContainer.setVisibility(View.GONE);
                fullscreenContainer.removeAllViews();
                VideoPlayerController.this.fullscreenCallback.onFullscreenChanged(false);
                activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
                setSystemBarsHidden(false);
            }
        });

        // Pauses on stop, releases on destroy. Safe even if never initialised.
        activity.getLifecycle().addObserver(playerView);
    }

    // ------------------------------------------------------------------ public API

    public void setVideos(List<TmdbVideoDto> list) {
        if (list == null || list.isEmpty()) {
            videos = new ArrayList<>();
            if (player != null) player.pause();
            layoutHeader.setVisibility(View.GONE);
            cardPlayer.setVisibility(View.GONE);
            rvStrip.setVisibility(View.GONE);
            return;
        }

        videos = list;
        index = 0;
        stripAdapter.setVideos(list);
        stripAdapter.setSelectedPosition(0);

        boolean multiple = list.size() > 1;
        int navVisibility = multiple ? View.VISIBLE : View.GONE;
        tvCounter.setVisibility(navVisibility);
        btnPrev.setVisibility(navVisibility);
        btnNext.setVisibility(navVisibility);
        rvStrip.setVisibility(navVisibility);

        layoutHeader.setVisibility(View.VISIBLE);
        cardPlayer.setVisibility(View.VISIBLE);

        showThumbnail();
        bind();
    }

    public boolean isFullscreen() {
        return fullscreen;
    }

    public void exitFullscreen() {
        if (exitFullscreenAction != null) exitFullscreenAction.invoke();
    }

    // ------------------------------------------------------------------ selection

    private void select(int newIndex, boolean autoPlay) {
        if (newIndex < 0 || newIndex >= videos.size()) return;
        index = newIndex;
        stripAdapter.setSelectedPosition(index);
        rvStrip.smoothScrollToPosition(index);
        bind();
        if (autoPlay) play();
        else showThumbnail();
    }

    private TmdbVideoDto current() {
        return (index >= 0 && index < videos.size()) ? videos.get(index) : null;
    }

    private void bind() {
        TmdbVideoDto v = current();
        if (v == null) return;

        tvTitle.setText(v.getName() != null ? v.getName() : "");
        if (v.getType() != null && !v.getType().trim().isEmpty()) {
            tvTypeBadge.setText(v.getType().toUpperCase());
            tvTypeBadge.setVisibility(View.VISIBLE);
        } else {
            tvTypeBadge.setVisibility(View.GONE);
        }

        tvCounter.setText((index + 1) + " / " + videos.size());
        boolean hasPrev = index > 0;
        boolean hasNext = index < videos.size() - 1;
        btnPrev.setEnabled(hasPrev);
        btnPrev.setAlpha(hasPrev ? 1f : 0.3f);
        btnNext.setEnabled(hasNext);
        btnNext.setAlpha(hasNext ? 1f : 0.3f);

        Glide.with(activity)
                .load("https://img.youtube.com/vi/" + v.getKey() + "/hqdefault.jpg")
                .centerCrop()
                .into(ivThumbnail);
    }

    // ------------------------------------------------------------------ playback states

    /**
     * Thumbnail + play button. Player hidden and paused.
     */
    private void showThumbnail() {
        isPlaying = false;
        if (player != null) player.pause();
        playerView.setVisibility(View.GONE);
        errorOverlay.setVisibility(View.GONE);
        progress.setVisibility(View.GONE);
        ivThumbnail.setVisibility(View.VISIBLE);
        scrim.setVisibility(View.VISIBLE);
        btnPlay.setVisibility(View.VISIBLE);
    }

    /**
     * User tapped play (or auto-advance). Thumbnail stays up with a spinner until playback starts.
     */
    private void play() {
        TmdbVideoDto v = current();
        if (v == null || v.getKey() == null || v.getKey().isEmpty()) return;

        isPlaying = true;
        errorOverlay.setVisibility(View.GONE);
        btnPlay.setVisibility(View.GONE);
        progress.setVisibility(View.VISIBLE);
        if (!fullscreen) playerView.setVisibility(View.VISIBLE);

        if (player != null) {
            player.loadVideo(v.getKey(), 0f);
        } else {
            initPlayer(); // onReady will load the current video
        }
    }

    /**
     * First frame is rolling: reveal the player.
     */
    private void showPlayer() {
        ivThumbnail.setVisibility(View.GONE);
        scrim.setVisibility(View.GONE);
        progress.setVisibility(View.GONE);
        btnPlay.setVisibility(View.GONE);
        errorOverlay.setVisibility(View.GONE);
    }

    private void showError() {
        isPlaying = false;
        if (fullscreen) exitFullscreen();
        playerView.setVisibility(View.GONE);
        progress.setVisibility(View.GONE);
        btnPlay.setVisibility(View.GONE);
        ivThumbnail.setVisibility(View.VISIBLE);
        scrim.setVisibility(View.VISIBLE);
        errorOverlay.setVisibility(View.VISIBLE);
    }

    // ------------------------------------------------------------------ YouTube player

    private void initPlayer() {
        if (initStarted) return;
        initStarted = true;

        IFramePlayerOptions options = new IFramePlayerOptions.Builder(activity.getApplicationContext())
                .controls(1)
                .fullscreen(1)
                .rel(0)
                .ivLoadPolicy(3)
                .build();

        playerView.initialize(new AbstractYouTubePlayerListener() {
            @Override
            public void onReady(@NonNull YouTubePlayer youTubePlayer) {
                player = youTubePlayer;
                TmdbVideoDto v = current();
                if (isPlaying && v != null) {
                    youTubePlayer.loadVideo(v.getKey(), 0f);
                }
            }

            @Override
            public void onStateChange(@NonNull YouTubePlayer youTubePlayer,
                                      @NonNull PlayerConstants.PlayerState state) {
                switch (state) {
                    case PLAYING:
                    case BUFFERING:
                    case PAUSED:
                        if (isPlaying) showPlayer();
                        break;
                    case ENDED:
                        if (index < videos.size() - 1) {
                            select(index + 1, true);
                        } else {
                            if (fullscreen) exitFullscreen();
                            showThumbnail();
                        }
                        break;
                    default:
                        break;
                }
            }

            @Override
            public void onError(@NonNull YouTubePlayer youTubePlayer,
                                @NonNull PlayerConstants.PlayerError error) {
                showError();
            }
        }, true, options);
    }

    // ------------------------------------------------------------------ helpers

    private void openOnYouTube() {
        TmdbVideoDto v = current();
        if (v == null || v.getKey() == null) return;
        Intent intent = new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://www.youtube.com/watch?v=" + v.getKey()));
        try {
            activity.startActivity(intent);
        } catch (ActivityNotFoundException ignored) {
        }
    }

    private void setSystemBarsHidden(boolean hidden) {
        WindowInsetsControllerCompat c = WindowCompat.getInsetsController(
                activity.getWindow(), activity.getWindow().getDecorView());
        if (hidden) {
            c.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            c.hide(WindowInsetsCompat.Type.systemBars());
        } else {
            c.show(WindowInsetsCompat.Type.systemBars());
        }
    }
}