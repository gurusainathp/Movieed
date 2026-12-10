package com.gurusainathp.movieed.ui.movie;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.gurusainathp.movieed.R;
import com.gurusainathp.movieed.data.local.entity.MovieLogEntity;
import com.gurusainathp.movieed.data.remote.dto.TmdbGenreDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbMovieDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbVideoDto;
import com.gurusainathp.movieed.domain.model.Movie;
import com.gurusainathp.movieed.domain.util.GenreMapper;
import com.gurusainathp.movieed.ui.person.PersonDetailsActivity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MovieDetailsActivity extends AppCompatActivity {

    private static final String EXTRA_TMDB_ID = "extra_tmdb_id";
    private static final String EXTRA_TITLE = "extra_title";
    private static final String EXTRA_POSTER = "extra_poster";
    private static final String EXTRA_IS_TV = "extra_is_tv";

    public static void launch(Context context, int tmdbId, String title, String posterPath) {
        launch(context, tmdbId, title, posterPath, false);
    }

    public static void launch(Context context, int tmdbId, String title, String posterPath, boolean isTv) {
        Intent intent = new Intent(context, MovieDetailsActivity.class);
        intent.putExtra(EXTRA_TMDB_ID, tmdbId);
        intent.putExtra(EXTRA_TITLE, title);
        intent.putExtra(EXTRA_POSTER, posterPath);
        intent.putExtra(EXTRA_IS_TV, isTv);
        context.startActivity(intent);
    }

    private MovieDetailsViewModel viewModel;
    private int tmdbId;
    private String movieTitle;
    private String posterPath;
    private boolean isTv;

    private ImageView ivBackdrop;
    private ImageView ivPoster;
    private TextView tvTypeBadge;
    private TextView tvStatusBadge;
    private TextView tvTitle;
    private TextView tvYear;
    private TextView tvOverview;
    private TextView tvReadMore;
    private boolean isOverviewExpanded = false;
    private RecyclerView cgGenres;
    private GenreBadgeAdapter genreAdapter;

    private TextView tvStatRuntime;
    private TextView tvLabelRuntime;
    private TextView tvStatRatingStat;
    private TextView tvStatVotes;

    private Button btnActionWatchlist;
    private Button btnActionRate;

    private RecyclerView rvCast;
    private CastAdapter castAdapter;
    private RecyclerView rvCrew;
    private CrewAdapter crewAdapter;
    private RecyclerView rvProviders;
    private ProviderAdapter providerAdapter;
    private RecyclerView rvRecommendations;
    private com.gurusainathp.movieed.ui.HomeMovieAdapter recommendationAdapter;
    private TextView tvRecommendationsHeader;
    private RecyclerView rvImages;
    private MovieImageBentoAdapter imageAdapter;
    private TextView tvPhotosHeader;
    private List<com.gurusainathp.movieed.data.remote.dto.TmdbImageDto> currentImageList = new ArrayList<>();

    private View layoutVideosHeader;
    private TextView tvVideosCounter;
    private com.google.android.material.card.MaterialCardView cardVideoPlayer;
    private ImageView ivVideoThumbnail;
    private View viewThumbnailScrim;
    private ImageView btnVideoPlay;
    private android.webkit.WebView wvVideoPlayer;
    private android.widget.ImageButton btnChevronLeft;
    private android.widget.ImageButton btnChevronRight;
    private TextView tvVideoTypeBadge;
    private TextView tvVideoTitle;
    private RecyclerView rvVideoStrip;
    private VideoThumbnailAdapter videoAdapter;

    private List<TmdbVideoDto> currentVideoList = new ArrayList<>();
    private int currentVideoIndex = 0;
    private boolean isVideoPlaying = false;

    private TmdbMovieDto currentMovieDto;
    private MovieLogEntity currentLogEntity;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_movie_details);

        tmdbId = getIntent().getIntExtra(EXTRA_TMDB_ID, -1);
        movieTitle = getIntent().getStringExtra(EXTRA_TITLE);
        posterPath = getIntent().getStringExtra(EXTRA_POSTER);
        isTv = getIntent().getBooleanExtra(EXTRA_IS_TV, false);

        viewModel = new ViewModelProvider(this).get(MovieDetailsViewModel.class);

        ivBackdrop = findViewById(R.id.iv_backdrop);
        ivPoster = findViewById(R.id.iv_details_poster);
        tvTypeBadge = findViewById(R.id.tv_details_type_badge);
        tvStatusBadge = findViewById(R.id.tv_details_status_badge);
        tvTitle = findViewById(R.id.tv_details_title);
        tvYear = findViewById(R.id.tv_details_year);
        tvOverview = findViewById(R.id.tv_details_overview);
        tvReadMore = findViewById(R.id.tv_read_more);

        if (tvReadMore != null) {
            tvReadMore.setOnClickListener(v -> {
                isOverviewExpanded = !isOverviewExpanded;
                if (isOverviewExpanded) {
                    tvOverview.setMaxLines(Integer.MAX_VALUE);
                    tvReadMore.setText("Read Less");
                } else {
                    tvOverview.setMaxLines(4);
                    tvReadMore.setText("Read More");
                }
            });
        }
        cgGenres = findViewById(R.id.cg_movie_genres);

        tvStatRuntime = findViewById(R.id.tv_stat_runtime);
        tvLabelRuntime = findViewById(R.id.tv_label_runtime);
        tvStatRatingStat = findViewById(R.id.tv_stat_rating);
        tvStatVotes = findViewById(R.id.tv_stat_votes);

        genreAdapter = new GenreBadgeAdapter();
        cgGenres.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        cgGenres.setAdapter(genreAdapter);

        btnActionWatchlist = findViewById(R.id.btn_action_watchlist);
        btnActionRate = findViewById(R.id.btn_action_rate);

        rvCast = findViewById(R.id.rv_movie_cast);
        castAdapter = new CastAdapter(cast -> PersonDetailsActivity.launch(this, cast.getId(), cast.getName()));
        rvCast.setAdapter(castAdapter);

        rvCrew = findViewById(R.id.rv_movie_crew);
        crewAdapter = new CrewAdapter(crew -> PersonDetailsActivity.launch(this, crew.getId(), crew.getName()));
        rvCrew.setAdapter(crewAdapter);

        rvProviders = findViewById(R.id.rv_movie_providers);
        providerAdapter = new ProviderAdapter();
        rvProviders.setAdapter(providerAdapter);

        tvRecommendationsHeader = findViewById(R.id.tv_recommendations_header);
        rvRecommendations = findViewById(R.id.rv_movie_recommendations);
        recommendationAdapter = new com.gurusainathp.movieed.ui.HomeMovieAdapter(movie -> {
            if (movie != null) {
                boolean recIsTv = "tv".equals(movie.getMediaType());
                MovieDetailsActivity.launch(this, movie.getId(), movie.getTitle(), movie.getPosterPath(), recIsTv);
            }
        });
        rvRecommendations.setAdapter(recommendationAdapter);

        tvPhotosHeader = findViewById(R.id.tv_photos_header);
        rvImages = findViewById(R.id.rv_movie_images);
        androidx.recyclerview.widget.GridLayoutManager gridLayoutManager = new androidx.recyclerview.widget.GridLayoutManager(this, 3);
        gridLayoutManager.setSpanSizeLookup(new androidx.recyclerview.widget.GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                return position == 0 ? 3 : 1;
            }
        });
        rvImages.setLayoutManager(gridLayoutManager);
        imageAdapter = new MovieImageBentoAdapter(position -> {
            if (!currentImageList.isEmpty()) {
                FullscreenImageDialogFragment dialog = FullscreenImageDialogFragment.newInstance(currentImageList, position);
                dialog.show(getSupportFragmentManager(), "fullscreen_images");
            }
        });
        rvImages.setAdapter(imageAdapter);

        layoutVideosHeader = findViewById(R.id.layout_videos_header);
        tvVideosCounter = findViewById(R.id.tv_videos_counter);
        cardVideoPlayer = findViewById(R.id.card_video_player);
        ivVideoThumbnail = findViewById(R.id.iv_video_thumbnail);
        viewThumbnailScrim = findViewById(R.id.view_thumbnail_scrim);
        btnVideoPlay = findViewById(R.id.btn_video_play);
        wvVideoPlayer = findViewById(R.id.wv_video_player);
        btnChevronLeft = findViewById(R.id.btn_chevron_left);
        btnChevronRight = findViewById(R.id.btn_chevron_right);
        tvVideoTypeBadge = findViewById(R.id.tv_video_type_badge);
        tvVideoTitle = findViewById(R.id.tv_video_title);
        rvVideoStrip = findViewById(R.id.rv_video_strip);

        if (wvVideoPlayer != null) {
            android.webkit.WebSettings webSettings = wvVideoPlayer.getSettings();
            webSettings.setJavaScriptEnabled(true);
            webSettings.setDomStorageEnabled(true);
            webSettings.setMediaPlaybackRequiresUserGesture(false);
            wvVideoPlayer.setWebChromeClient(new android.webkit.WebChromeClient());
            wvVideoPlayer.setWebViewClient(new android.webkit.WebViewClient());
        }

        videoAdapter = new VideoThumbnailAdapter((position, video) -> selectVideo(position, isVideoPlaying));
        rvVideoStrip.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvVideoStrip.setAdapter(videoAdapter);

        if (btnVideoPlay != null) {
            btnVideoPlay.setOnClickListener(v -> playActiveVideo());
        }
        if (ivVideoThumbnail != null) {
            ivVideoThumbnail.setOnClickListener(v -> playActiveVideo());
        }
        if (btnChevronLeft != null) {
            btnChevronLeft.setOnClickListener(v -> {
                if (currentVideoIndex > 0) {
                    selectVideo(currentVideoIndex - 1, isVideoPlaying);
                }
            });
        }
        if (btnChevronRight != null) {
            btnChevronRight.setOnClickListener(v -> {
                if (currentVideoList != null && currentVideoIndex < currentVideoList.size() - 1) {
                    selectVideo(currentVideoIndex + 1, isVideoPlaying);
                }
            });
        }

        if (tvTypeBadge != null) {
            tvTypeBadge.setText(isTv ? "Series" : "Movie");
        }
        tvTitle.setText(movieTitle != null ? movieTitle : "");
        if (posterPath != null) {
            Glide.with(this)
                    .load("https://image.tmdb.org/t/p/w500" + posterPath)
                    .into(ivPoster);
        }

        btnActionWatchlist.setOnClickListener(v -> {
            if (currentMovieDto == null && tmdbId != -1) {
                currentMovieDto = new TmdbMovieDto();
            }
            viewModel.toggleWatchlist(currentMovieDto, isTv, currentLogEntity);
        });

        btnActionRate.setOnClickListener(v -> openReactionPicker());

        observeViewModel();

        if (tmdbId != -1) {
            viewModel.fetchMovieDetails(tmdbId, isTv);
        }
    }

    private void observeViewModel() {
        viewModel.getTmdbMovieDetails().observe(this, dto -> {
            if (dto != null) {
                currentMovieDto = dto;
                tvTitle.setText(dto.getTitle());

                if (!isTv && (dto.getNumberOfEpisodes() > 0 || (dto.getStatus() != null && (dto.getStatus().equalsIgnoreCase("Returning Series") || dto.getStatus().equalsIgnoreCase("Ended") || dto.getStatus().equalsIgnoreCase("Canceled") || dto.getStatus().equalsIgnoreCase("Cancelled"))))) {
                    isTv = true;
                }

                if (tvTypeBadge != null) {
                    tvTypeBadge.setText(isTv ? "Series" : "Movie");
                }

                updateStatusBadge(dto.getStatus());

                String releaseDate = dto.getReleaseDate();
                if (releaseDate != null && releaseDate.length() >= 4) {
                    tvYear.setText(releaseDate.substring(0, 4));
                }
                if (dto.getOverview() != null && !dto.getOverview().trim().isEmpty()) {
                    tvOverview.setText(dto.getOverview());
                    tvOverview.setMaxLines(4);
                    isOverviewExpanded = false;
                    if (tvReadMore != null) {
                        tvReadMore.setText("Read More");
                        if (dto.getOverview().length() < 120) {
                            if (tvReadMore.getVisibility() != View.GONE) {
                                tvReadMore.setVisibility(View.GONE);
                            }
                        } else {
                            tvOverview.post(() -> {
                                android.text.Layout layout = tvOverview.getLayout();
                                if (layout != null) {
                                    int lineCount = layout.getLineCount();
                                    boolean isTruncated = lineCount > 0 && layout.getEllipsisCount(lineCount - 1) > 0;
                                    int targetVis = isTruncated ? View.VISIBLE : View.GONE;
                                    if (tvReadMore.getVisibility() != targetVis) {
                                        tvReadMore.setVisibility(targetVis);
                                    }
                                }
                            });
                        }
                    }
                } else {
                    tvOverview.setText("No overview available.");
                    if (tvReadMore != null && tvReadMore.getVisibility() != View.GONE) {
                        tvReadMore.setVisibility(View.GONE);
                    }
                }

                double voteAvg = dto.getVoteAverage();

                if (tvStatRuntime != null) {
                    if (isTv) {
                        if (tvLabelRuntime != null) tvLabelRuntime.setText("EPISODES");
                        int episodes = dto.getNumberOfEpisodes();
                        if (episodes > 0) {
                            tvStatRuntime.setText(String.valueOf(episodes));
                        } else {
                            tvStatRuntime.setText("—");
                        }
                    } else {
                        if (tvLabelRuntime != null) tvLabelRuntime.setText("RUNTIME");
                        int runtime = dto.getRuntime();
                        if (runtime > 0) {
                            int hrs = runtime / 60;
                            int mins = runtime % 60;
                            tvStatRuntime.setText(hrs > 0 ? (hrs + "h " + mins + "m") : (mins + "m"));
                        } else {
                            tvStatRuntime.setText("—");
                        }
                    }
                }
                if (tvStatRatingStat != null) {
                    tvStatRatingStat.setText(voteAvg > 0 ? ("★ " + String.format(Locale.US, "%.1f", voteAvg)) : "—");
                }
                if (tvStatVotes != null) {
                    tvStatVotes.setText(formatVoteCount(dto.getVoteCount()));
                }

                if (cgGenres != null) {
                    List<String> genreNames = new ArrayList<>();
                    if (dto.getGenres() != null && !dto.getGenres().isEmpty()) {
                        for (TmdbGenreDto genre : dto.getGenres()) {
                            if (genre != null) {
                                genreNames.add(GenreMapper.getGenreName(genre.getId()));
                            }
                        }
                    } else if (dto.getGenreIds() != null && !dto.getGenreIds().isEmpty()) {
                        for (Integer gId : dto.getGenreIds()) {
                            if (gId != null) {
                                genreNames.add(GenreMapper.getGenreName(gId));
                            }
                        }
                    }

                    if (!genreNames.isEmpty()) {
                        genreAdapter.setGenres(genreNames);
                        cgGenres.setVisibility(View.VISIBLE);
                    } else {
                        cgGenres.setVisibility(View.GONE);
                    }
                }

                if (dto.getBackdropPath() != null) {
                    Glide.with(this)
                            .load("https://image.tmdb.org/t/p/w780" + dto.getBackdropPath())
                            .into(ivBackdrop);
                }
            }
        });

        viewModel.getCastList().observe(this, castList -> {
            if (castList != null) {
                castAdapter.setCastList(castList);
            }
        });

        viewModel.getCrewList().observe(this, crewList -> {
            if (crewList != null) {
                crewAdapter.setCrewList(crewList);
            }
        });

        viewModel.getProviderList().observe(this, providers -> {
            if (providers != null && !providers.isEmpty()) {
                providerAdapter.setProviders(providers);
                rvProviders.setVisibility(View.VISIBLE);
            } else {
                rvProviders.setVisibility(View.GONE);
            }
        });

        viewModel.getRecommendationList().observe(this, recommendations -> {
            if (recommendations != null && !recommendations.isEmpty()) {
                List<Movie> movieList = new java.util.ArrayList<>();
                for (TmdbMovieDto dto : recommendations) {
                    if (dto != null && dto.getPosterPath() != null) {
                        movieList.add(new Movie(
                                dto.getId(),
                                dto.getTitle(),
                                dto.getOverview(),
                                dto.getReleaseDate(),
                                dto.getPosterPath(),
                                dto.getBackdropPath(),
                                dto.getVoteAverage(),
                                dto.getMediaType() != null ? dto.getMediaType() : (isTv ? "tv" : "movie")
                        ));
                    }
                }
                recommendationAdapter.setMovies(movieList);
                rvRecommendations.setVisibility(View.VISIBLE);
                if (tvRecommendationsHeader != null)
                    tvRecommendationsHeader.setVisibility(View.VISIBLE);
            } else {
                rvRecommendations.setVisibility(View.GONE);
                if (tvRecommendationsHeader != null)
                    tvRecommendationsHeader.setVisibility(View.GONE);
            }
        });

        viewModel.getImageList().observe(this, images -> {
            if (images != null && !images.isEmpty()) {
                currentImageList = images;
                imageAdapter.setImages(images);
                rvImages.setVisibility(View.VISIBLE);
                if (tvPhotosHeader != null) {
                    tvPhotosHeader.setVisibility(View.VISIBLE);
                }
            } else {
                rvImages.setVisibility(View.GONE);
                if (tvPhotosHeader != null) {
                    tvPhotosHeader.setVisibility(View.GONE);
                }
            }
        });

        viewModel.getVideoList().observe(this, videos -> {
            if (videos != null && !videos.isEmpty()) {
                currentVideoList = videos;
                currentVideoIndex = 0;
                isVideoPlaying = false;
                videoAdapter.setVideos(videos);

                if (layoutVideosHeader != null) layoutVideosHeader.setVisibility(View.VISIBLE);
                if (cardVideoPlayer != null) cardVideoPlayer.setVisibility(View.VISIBLE);
                if (rvVideoStrip != null) {
                    rvVideoStrip.setVisibility(videos.size() > 1 ? View.VISIBLE : View.GONE);
                }

                resetVideoToThumbnail();
                updateVideoUI();
            } else {
                if (layoutVideosHeader != null) layoutVideosHeader.setVisibility(View.GONE);
                if (cardVideoPlayer != null) cardVideoPlayer.setVisibility(View.GONE);
                if (rvVideoStrip != null) rvVideoStrip.setVisibility(View.GONE);
            }
        });

        viewModel.getMovieByTmdbId(tmdbId).observe(this, movieEntity -> {
            // Local entity update if needed
        });

        viewModel.getLogsForMovie(tmdbId).observe(this, logs -> {
            if (logs != null && !logs.isEmpty()) {
                currentLogEntity = logs.get(0);
                updateActionButtonsState();
            } else {
                currentLogEntity = null;
                updateActionButtonsState();
            }
        });

        viewModel.getErrorMessage().observe(this, error -> {
            if (error != null) {
                Toast.makeText(this, error, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void updateStatusBadge(String rawStatus) {
        if (tvStatusBadge == null) return;

        if (rawStatus == null || rawStatus.trim().isEmpty() || !isTv) {
            tvStatusBadge.setVisibility(View.GONE);
            return;
        }

        String status = rawStatus.trim().toLowerCase();
        String label;
        int textColor;

        if (status.contains("ended")) {
            label = "COMPLETED";
            textColor = ContextCompat.getColor(this, R.color.movieed_status_completed);
        } else if (status.contains("cancel")) {
            label = "CANCELLED";
            textColor = ContextCompat.getColor(this, R.color.movieed_status_cancelled);
        } else if (status.contains("returning") || status.contains("airing") || status.contains("ongoing")) {
            label = "AIRING";
            textColor = ContextCompat.getColor(this, R.color.movieed_status_airing);
        } else if (status.contains("production") || status.contains("pilot") || status.contains("plan")) {
            label = "IN PRODUCTION";
            textColor = ContextCompat.getColor(this, R.color.movieed_status_production);
        } else {
            label = rawStatus.toUpperCase();
            textColor = ContextCompat.getColor(this, R.color.movieed_text_secondary);
        }

        tvStatusBadge.setText(label);
        tvStatusBadge.setTextColor(textColor);
        tvStatusBadge.setVisibility(View.VISIBLE);
    }

    private String formatVoteCount(int count) {
        if (count >= 1000000) {
            return String.format(Locale.US, "%.1fM", count / 1000000.0);
        } else if (count >= 1000) {
            return String.format(Locale.US, "%dK", count / 1000);
        }
        return String.valueOf(count);
    }

    private void updateActionButtonsState() {
        if (currentLogEntity != null) {
            boolean inWatchlist = currentLogEntity.isWatchlist();
            String reaction = currentLogEntity.getReaction();

            if (inWatchlist) {
                btnActionWatchlist.setText("✓ In Watchlist");
                btnActionWatchlist.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                        ContextCompat.getColor(this, R.color.movieed_primary_dark)));
                btnActionWatchlist.setTextColor(ContextCompat.getColor(this, R.color.movieed_text_primary));
            } else {
                btnActionWatchlist.setText("+ Watchlist");
                btnActionWatchlist.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                        ContextCompat.getColor(this, R.color.movieed_surface)));
                btnActionWatchlist.setTextColor(ContextCompat.getColor(this, R.color.movieed_text_primary));
            }

            if (reaction != null && !reaction.isEmpty()) {
                btnActionRate.setText("Rated " + MovieLogEntity.getEmojiForReaction(reaction));
                btnActionRate.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                        ContextCompat.getColor(this, R.color.movieed_accent)));
                btnActionRate.setTextColor(ContextCompat.getColor(this, R.color.movieed_background));
            } else {
                btnActionRate.setText("Rate");
                btnActionRate.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                        ContextCompat.getColor(this, R.color.movieed_primary)));
                btnActionRate.setTextColor(ContextCompat.getColor(this, R.color.movieed_background));
            }
        } else {
            btnActionWatchlist.setText("+ Watchlist");
            btnActionWatchlist.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.movieed_surface)));
            btnActionWatchlist.setTextColor(ContextCompat.getColor(this, R.color.movieed_text_primary));

            btnActionRate.setText("Rate");
            btnActionRate.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.movieed_primary)));
            btnActionRate.setTextColor(ContextCompat.getColor(this, R.color.movieed_background));
        }
    }

    private void openReactionPicker() {
        String currentReaction = currentLogEntity != null ? currentLogEntity.getReaction() : null;
        ReactionPickerBottomSheetDialogFragment fragment = ReactionPickerBottomSheetDialogFragment.newInstance(currentReaction);
        fragment.setOnReactionSelectedListener(new ReactionPickerBottomSheetDialogFragment.OnReactionSelectedListener() {
            @Override
            public void onReactionSelected(String reaction) {
                viewModel.saveReaction(currentMovieDto, reaction, isTv, currentLogEntity);
            }

            @Override
            public void onReactionCleared() {
                viewModel.saveReaction(currentMovieDto, null, isTv, currentLogEntity);
            }
        });
        fragment.show(getSupportFragmentManager(), "reaction_picker");
    }

    private void selectVideo(int index, boolean shouldAutoPlay) {
        if (currentVideoList == null || currentVideoList.isEmpty()) return;
        if (index < 0 || index >= currentVideoList.size()) return;

        currentVideoIndex = index;
        videoAdapter.setSelectedPosition(currentVideoIndex);
        if (rvVideoStrip != null) {
            rvVideoStrip.smoothScrollToPosition(currentVideoIndex);
        }
        updateVideoUI();

        if (shouldAutoPlay) {
            playActiveVideo();
        } else {
            resetVideoToThumbnail();
        }
    }

    private void updateVideoUI() {
        if (currentVideoList == null || currentVideoList.isEmpty()) return;
        TmdbVideoDto video = currentVideoList.get(currentVideoIndex);

        tvVideoTitle.setText(video.getName() != null ? video.getName() : "");
        if (video.getType() != null && !video.getType().trim().isEmpty()) {
            tvVideoTypeBadge.setText(video.getType().toUpperCase());
            tvVideoTypeBadge.setVisibility(View.VISIBLE);
        } else {
            tvVideoTypeBadge.setVisibility(View.GONE);
        }

        if (tvVideosCounter != null) {
            tvVideosCounter.setText((currentVideoIndex + 1) + " / " + currentVideoList.size());
        }

        if (btnChevronLeft != null) {
            btnChevronLeft.setEnabled(currentVideoIndex > 0);
            btnChevronLeft.setAlpha(currentVideoIndex > 0 ? 1.0f : 0.3f);
        }
        if (btnChevronRight != null) {
            btnChevronRight.setEnabled(currentVideoIndex < currentVideoList.size() - 1);
            btnChevronRight.setAlpha(currentVideoIndex < currentVideoList.size() - 1 ? 1.0f : 0.3f);
        }

        String thumbnailUrl = "https://img.youtube.com/vi/" + video.getKey() + "/hqdefault.jpg";
        Glide.with(this)
                .load(thumbnailUrl)
                .centerCrop()
                .into(ivVideoThumbnail);
    }

    private void playActiveVideo() {
        if (currentVideoList == null || currentVideoList.isEmpty()) return;
        TmdbVideoDto video = currentVideoList.get(currentVideoIndex);
        if (video == null || video.getKey() == null) return;

        isVideoPlaying = true;
        ivVideoThumbnail.setVisibility(View.GONE);
        if (viewThumbnailScrim != null) viewThumbnailScrim.setVisibility(View.GONE);
        btnVideoPlay.setVisibility(View.GONE);
        if (wvVideoPlayer != null) {
            wvVideoPlayer.setVisibility(View.VISIBLE);
            String embedUrl = "https://www.youtube-nocookie.com/embed/" + video.getKey() + "?autoplay=1&enablejsapi=1&rel=0&modestbranding=1&playsinline=1";
            wvVideoPlayer.loadUrl(embedUrl);
        }
    }

    private void resetVideoToThumbnail() {
        isVideoPlaying = false;
        if (wvVideoPlayer != null) {
            wvVideoPlayer.stopLoading();
            wvVideoPlayer.loadUrl("about:blank");
            wvVideoPlayer.setVisibility(View.GONE);
        }
        ivVideoThumbnail.setVisibility(View.VISIBLE);
        if (viewThumbnailScrim != null) viewThumbnailScrim.setVisibility(View.VISIBLE);
        if (btnVideoPlay != null) btnVideoPlay.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (wvVideoPlayer != null) {
            wvVideoPlayer.onPause();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (wvVideoPlayer != null) {
            wvVideoPlayer.onResume();
        }
    }

    @Override
    protected void onDestroy() {
        if (wvVideoPlayer != null) {
            wvVideoPlayer.destroy();
        }
        super.onDestroy();
    }
}
