package com.gurusainathp.movieed.ui.movie;

import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.graphics.Typeface;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.gurusainathp.movieed.R;
import com.gurusainathp.movieed.data.local.entity.MovieLogEntity;
import com.gurusainathp.movieed.data.remote.dto.TmdbGenreDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbMovieDto;
import com.gurusainathp.movieed.domain.model.Movie;
import com.gurusainathp.movieed.domain.util.ContentAdvisoryHelper;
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
    private TextView tvDetailsRating;
    private View layoutContentAdvisory;
    private View viewAdvisoryBar;
    private TextView tvAdvisoryLabel;
    private TextView tvAdvisoryText;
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

    private VideoPlayerController videoController;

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
        tvDetailsRating = findViewById(R.id.tv_details_rating);
        layoutContentAdvisory = findViewById(R.id.layout_content_advisory);
        viewAdvisoryBar = findViewById(R.id.view_advisory_bar);
        tvAdvisoryLabel = findViewById(R.id.tv_advisory_label);
        tvAdvisoryText = findViewById(R.id.tv_advisory_text);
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

        View scrollContent = findViewById(R.id.scroll_content);
        View actionBar = findViewById(R.id.layout_floating_action_bar);

        OnBackPressedCallback exitFullscreenOnBack = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                videoController.exitFullscreen();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, exitFullscreenOnBack);

        videoController = new VideoPlayerController(this, isFullscreen -> {
            scrollContent.setVisibility(isFullscreen ? View.GONE : View.VISIBLE);
            actionBar.setVisibility(isFullscreen ? View.GONE : View.VISIBLE);
            exitFullscreenOnBack.setEnabled(isFullscreen);
        });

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
                        tvReadMore.setVisibility(View.GONE);
                        tvReadMore.setText("Read More");
                        tvOverview.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
                            @Override
                            public boolean onPreDraw() {
                                tvOverview.getViewTreeObserver().removeOnPreDrawListener(this);
                                android.text.Layout layout = tvOverview.getLayout();
                                if (layout != null) {
                                    int lineCount = layout.getLineCount();
                                    boolean isTruncated = lineCount > 4 || (lineCount > 0 && layout.getEllipsisCount(lineCount - 1) > 0);
                                    tvReadMore.setVisibility(isTruncated ? View.VISIBLE : View.GONE);
                                }
                                return true;
                            }
                        });
                    }
                } else {
                    tvOverview.setText("No overview available.");
                    if (tvReadMore != null) {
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

        viewModel.getVideoList().observe(this, videos -> videoController.setVideos(videos));

        viewModel.getContentAdvisory().observe(this, this::updateRatingAndAdvisory);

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

    private void updateRatingAndAdvisory(ContentAdvisoryHelper.ResolvedAdvisory advisory) {
        if (advisory == null) {
            if (tvDetailsRating != null) tvDetailsRating.setVisibility(View.GONE);
            if (layoutContentAdvisory != null) layoutContentAdvisory.setVisibility(View.GONE);
            return;
        }

        boolean hasCertification = advisory.certification != null && !advisory.certification.trim().isEmpty();
        boolean hasWarnings = !advisory.warnings.isEmpty();

        if (!hasCertification && !hasWarnings) {
            if (tvDetailsRating != null) tvDetailsRating.setVisibility(View.GONE);
            if (layoutContentAdvisory != null) layoutContentAdvisory.setVisibility(View.GONE);
            return;
        }

        int strokeWidthPx = Math.max(1, Math.round(getResources().getDisplayMetrics().density));

        if (tvDetailsRating != null) {
            if (hasCertification) {
                int[] badgePalette = resolveSeverityColors(advisory.certificationSeverity);
                tvDetailsRating.setText(advisory.certification);
                tvDetailsRating.setTextColor(badgePalette[0]);
                tintShapeDrawable(tvDetailsRating.getBackground(), badgePalette[1], badgePalette[2], strokeWidthPx);
                tvDetailsRating.setVisibility(View.VISIBLE);
            } else {
                tvDetailsRating.setVisibility(View.GONE);
            }
        }

        if (layoutContentAdvisory != null && tvAdvisoryText != null) {
            int[] cardPalette = resolveSeverityColors(
                    hasWarnings ? advisory.advisorySeverity : advisory.certificationSeverity
            );
            tintShapeDrawable(layoutContentAdvisory.getBackground(), cardPalette[1], cardPalette[2], strokeWidthPx);
            if (viewAdvisoryBar != null) {
                tintShapeDrawable(viewAdvisoryBar.getBackground(), cardPalette[0], 0, 0);
            }
            if (tvAdvisoryLabel != null) {
                tvAdvisoryLabel.setTextColor(cardPalette[0]);
            }
            if (hasWarnings) {
                tvAdvisoryText.setText(formatAdvisorySpannable(advisory.warnings));
            } else {
                tvAdvisoryText.setText(ContentAdvisoryHelper.getDefaultSummaryForCertification(
                        advisory.certification, advisory.certificationSeverity
                ));
            }
            layoutContentAdvisory.setVisibility(View.VISIBLE);
        }
    }

    private SpannableStringBuilder formatAdvisorySpannable(List<String> warnings) {
        SpannableStringBuilder builder = new SpannableStringBuilder();
        String separator = "  ·  ";
        for (int i = 0; i < warnings.size(); i++) {
            String item = warnings.get(i);
            if (i > 0) {
                int sepStart = builder.length();
                builder.append(separator);
                int dotColor = resolveSeverityColors(ContentAdvisoryHelper.classifyWarning(item))[0];
                builder.setSpan(new ForegroundColorSpan(dotColor), sepStart, builder.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                builder.setSpan(new StyleSpan(Typeface.BOLD), sepStart, builder.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            int itemStart = builder.length();
            builder.append(item);
            builder.setSpan(
                    new ForegroundColorSpan(ContextCompat.getColor(this, R.color.movieed_text_primary)),
                    itemStart,
                    builder.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            );
        }
        return builder;
    }

    private void tintShapeDrawable(Drawable drawable, int fillColor, int strokeColor, int strokeWidthPx) {
        if (drawable == null) return;
        Drawable mutated = drawable.mutate();
        if (mutated instanceof LayerDrawable) {
            Drawable tintLayer = ((LayerDrawable) mutated).findDrawableByLayerId(R.id.advisory_tint_layer);
            if (tintLayer != null) {
                mutated = tintLayer.mutate();
            }
        }
        if (mutated instanceof GradientDrawable) {
            GradientDrawable shape = (GradientDrawable) mutated;
            shape.setColor(fillColor);
            if (strokeWidthPx > 0) {
                shape.setStroke(strokeWidthPx, strokeColor);
            }
        }
    }

    /**
     * Returns {foreground/accent, translucent fill, translucent border} aligned with the Movieed theme.
     */
    private int[] resolveSeverityColors(ContentAdvisoryHelper.Severity severity) {
        switch (severity) {
            case SAFE:
                return new int[]{
                        ContextCompat.getColor(this, R.color.movieed_status_completed),
                        ContextCompat.getColor(this, R.color.movieed_rating_safe_bg),
                        ContextCompat.getColor(this, R.color.movieed_rating_safe_stroke)
                };
            case MILD:
                return new int[]{
                        ContextCompat.getColor(this, R.color.movieed_bubble_glass),
                        ContextCompat.getColor(this, R.color.movieed_rating_mild_bg),
                        ContextCompat.getColor(this, R.color.movieed_rating_mild_stroke)
                };
            case MODERATE:
                return new int[]{
                        ContextCompat.getColor(this, R.color.movieed_accent),
                        ContextCompat.getColor(this, R.color.movieed_rating_moderate_bg),
                        ContextCompat.getColor(this, R.color.movieed_rating_moderate_stroke)
                };
            case STRONG:
                return new int[]{
                        ContextCompat.getColor(this, R.color.movieed_bubble_clay),
                        ContextCompat.getColor(this, R.color.movieed_rating_strong_bg),
                        ContextCompat.getColor(this, R.color.movieed_rating_strong_stroke)
                };
            case MATURE:
                return new int[]{
                        ContextCompat.getColor(this, R.color.movieed_status_cancelled),
                        ContextCompat.getColor(this, R.color.movieed_rating_mature_bg),
                        ContextCompat.getColor(this, R.color.movieed_rating_mature_stroke)
                };
            case UNKNOWN:
            default:
                return new int[]{
                        ContextCompat.getColor(this, R.color.movieed_text_secondary),
                        ContextCompat.getColor(this, R.color.movieed_surface_elevated),
                        ContextCompat.getColor(this, R.color.movieed_border)
                };
        }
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
}
