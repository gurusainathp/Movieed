package com.gurusainathp.movieed.ui.explore;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DecodeFormat;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.imageview.ShapeableImageView;
import com.gurusainathp.movieed.R;
import com.gurusainathp.movieed.data.local.entity.MovieLogEntity;
import com.gurusainathp.movieed.data.remote.dto.TmdbGenreDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbMovieDto;
import com.gurusainathp.movieed.data.remote.dto.WatchProviderItem;
import com.gurusainathp.movieed.domain.model.RecommendedMovie;
import com.gurusainathp.movieed.domain.util.GenreMapper;
import com.gurusainathp.movieed.ui.movie.GenreBadgeAdapter;
import com.gurusainathp.movieed.ui.movie.ProviderAdapter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public class ExploreAdapter extends RecyclerView.Adapter<ExploreAdapter.ExploreViewHolder> {

    private static final Object PAYLOAD_LOGS = new Object();
    private static final Object PAYLOAD_ENRICHMENT = new Object();
    private static final String TMDB_IMAGE_W500 = "https://image.tmdb.org/t/p/w500";
    private static final String TMDB_IMAGE_W780 = "https://image.tmdb.org/t/p/w780";

    public interface OnExploreActionListener {
        void onMovieClick(TmdbMovieDto movie);

        void onReasonClick(RecommendedMovie recommendedMovie);

        void onWatchlistClick(TmdbMovieDto movie, MovieLogEntity currentLog);

        void onRateClick(TmdbMovieDto movie, MovieLogEntity currentLog);
    }

    private static final class ItemSnapshot {
        final long stableId;
        final int movieId;
        final boolean isTv;
        final int runtime;
        final int episodes;
        final String status;
        final int providersSignature;

        ItemSnapshot(RecommendedMovie item) {
            TmdbMovieDto movie = item != null ? item.getMovie() : null;
            if (movie == null) {
                this.stableId = RecyclerView.NO_ID;
                this.movieId = -1;
                this.isTv = false;
                this.runtime = 0;
                this.episodes = 0;
                this.status = null;
                this.providersSignature = 0;
            } else {
                this.isTv = "tv".equalsIgnoreCase(movie.getMediaType());
                this.movieId = movie.getId();
                this.stableId = movie.getId() * 2L + (isTv ? 1L : 0L);
                this.runtime = movie.getRuntime();
                this.episodes = movie.getNumberOfEpisodes();
                this.status = movie.getStatus();
                this.providersSignature = computeProvidersSignature(movie.getWatchProviders());
            }
        }

        boolean hasSameEnrichment(ItemSnapshot other) {
            return this.isTv == other.isTv
                    && this.runtime == other.runtime
                    && this.episodes == other.episodes
                    && this.providersSignature == other.providersSignature
                    && Objects.equals(this.status, other.status);
        }
    }

    private static final class LogState {
        final boolean isWatchlist;
        final String reaction;

        LogState(MovieLogEntity entity) {
            this.isWatchlist = entity != null && entity.isWatchlist();
            this.reaction = entity != null ? entity.getReaction() : null;
        }

        boolean sameAs(LogState other) {
            if (other == null) {
                return !isWatchlist && (reaction == null || reaction.isEmpty());
            }
            return isWatchlist == other.isWatchlist && Objects.equals(reaction, other.reaction);
        }
    }

    private final List<RecommendedMovie> items = new ArrayList<>();
    private final List<ItemSnapshot> snapshots = new ArrayList<>();
    private final OnExploreActionListener actionListener;
    private final RecyclerView.RecycledViewPool providerViewPool = new RecyclerView.RecycledViewPool();
    private final RecyclerView.RecycledViewPool genreViewPool = new RecyclerView.RecycledViewPool();
    private Map<Long, MovieLogEntity> logsMap;
    private final Map<Long, LogState> logStates = new HashMap<>();

    // Cached theme colors & ColorStateLists to avoid allocating on every bind
    private boolean colorsInitialized = false;
    private ColorStateList tintPrimaryDark;
    private ColorStateList tintSurface;
    private ColorStateList tintAccent;
    private ColorStateList tintPrimary;
    private int colorTextPrimary;
    private int colorBackground;
    private int colorStatusCompleted;
    private int colorStatusCancelled;
    private int colorStatusAiring;
    private int colorStatusProduction;
    private int colorTextSecondary;

    public ExploreAdapter(OnExploreActionListener actionListener) {
        this.actionListener = actionListener;
        genreViewPool.setMaxRecycledViews(0, 24);
        providerViewPool.setMaxRecycledViews(0, 20);
        setHasStableIds(true);
    }

    private void ensureColors(Context context) {
        if (colorsInitialized) return;
        colorTextPrimary = ContextCompat.getColor(context, R.color.movieed_text_primary);
        colorBackground = ContextCompat.getColor(context, R.color.movieed_background);
        tintPrimaryDark = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.movieed_primary_dark));
        tintSurface = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.movieed_surface));
        tintAccent = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.movieed_accent));
        tintPrimary = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.movieed_primary));
        colorStatusCompleted = ContextCompat.getColor(context, R.color.movieed_status_completed);
        colorStatusCancelled = ContextCompat.getColor(context, R.color.movieed_status_cancelled);
        colorStatusAiring = ContextCompat.getColor(context, R.color.movieed_status_airing);
        colorStatusProduction = ContextCompat.getColor(context, R.color.movieed_status_production);
        colorTextSecondary = ContextCompat.getColor(context, R.color.movieed_text_secondary);
        colorsInitialized = true;
    }

    private static int computeProvidersSignature(List<WatchProviderItem> providers) {
        if (providers == null || providers.isEmpty()) return 0;
        int hash = 1;
        for (WatchProviderItem item : providers) {
            if (item == null || item.getProvider() == null) continue;
            hash = 31 * hash + item.getProvider().getProviderId();
            hash = 31 * hash + (item.isFlatrate() ? 1 : 0);
            hash = 31 * hash + (item.isRent() ? 2 : 0);
            hash = 31 * hash + (item.isBuy() ? 4 : 0);
        }
        return hash;
    }

    public void setItems(List<RecommendedMovie> newItems) {
        if (newItems == null || newItems.isEmpty()) {
            int oldSize = items.size();
            items.clear();
            snapshots.clear();
            if (oldSize > 0) notifyItemRangeRemoved(0, oldSize);
            return;
        }

        List<ItemSnapshot> newSnapshots = new ArrayList<>(newItems.size());
        for (RecommendedMovie item : newItems) {
            newSnapshots.add(new ItemSnapshot(item));
        }

        int oldSize = items.size();
        int newSize = newItems.size();

        if (oldSize == 0) {
            items.addAll(newItems);
            snapshots.addAll(newSnapshots);
            notifyItemRangeInserted(0, newSize);
            return;
        }

        // Check if existing prefix matches (covers both pagination appends and in-place enrichment)
        int commonSize = Math.min(oldSize, newSize);
        boolean samePrefix = true;
        for (int i = 0; i < commonSize; i++) {
            ItemSnapshot oldSnap = snapshots.get(i);
            ItemSnapshot newSnap = newSnapshots.get(i);
            if (oldSnap.stableId != newSnap.stableId || oldSnap.movieId != newSnap.movieId) {
                samePrefix = false;
                break;
            }
        }

        if (samePrefix) {
            List<ItemSnapshot> previousSnapshots = new ArrayList<>(snapshots);
            items.clear();
            items.addAll(newItems);
            snapshots.clear();
            snapshots.addAll(newSnapshots);

            for (int i = 0; i < commonSize; i++) {
                if (!previousSnapshots.get(i).hasSameEnrichment(newSnapshots.get(i))) {
                    notifyItemChanged(i, PAYLOAD_ENRICHMENT);
                }
            }

            if (newSize > oldSize) {
                notifyItemRangeInserted(oldSize, newSize - oldSize);
            } else if (newSize < oldSize) {
                notifyItemRangeRemoved(newSize, oldSize - newSize);
            }
        } else {
            items.clear();
            items.addAll(newItems);
            snapshots.clear();
            snapshots.addAll(newSnapshots);
            notifyDataSetChanged();
        }
    }

    public void setLogsMap(Map<Long, MovieLogEntity> map) {
        Map<Long, LogState> previousStates = new HashMap<>(logStates);
        logStates.clear();
        if (map != null) {
            for (Map.Entry<Long, MovieLogEntity> entry : map.entrySet()) {
                logStates.put(entry.getKey(), new LogState(entry.getValue()));
            }
        }
        this.logsMap = map;

        for (int i = 0; i < items.size(); i++) {
            RecommendedMovie item = items.get(i);
            if (item == null || item.getMovie() == null) continue;
            long movieId = item.getMovie().getId();
            LogState oldState = previousStates.get(movieId);
            LogState newState = logStates.get(movieId);
            boolean unchanged = (oldState == null && newState == null)
                    || (oldState != null && oldState.sameAs(newState))
                    || (newState != null && newState.sameAs(oldState));
            if (!unchanged) {
                notifyItemChanged(i, PAYLOAD_LOGS);
            }
        }
    }

    @Override
    public long getItemId(int position) {
        return snapshots.get(position).stableId;
    }

    @NonNull
    @Override
    public ExploreViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ensureColors(parent.getContext());
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_explore_movie, parent, false);
        return new ExploreViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ExploreViewHolder holder, int position) {
        holder.bind(items.get(position));
    }

    @Override
    public void onBindViewHolder(@NonNull ExploreViewHolder holder, int position, @NonNull List<Object> payloads) {
        if (payloads.isEmpty()) {
            holder.bind(items.get(position));
            return;
        }
        RecommendedMovie item = items.get(position);
        boolean updateLogs = false;
        boolean updateEnrichment = false;
        for (Object payload : payloads) {
            if (payload == PAYLOAD_LOGS) {
                updateLogs = true;
            } else if (payload == PAYLOAD_ENRICHMENT) {
                updateEnrichment = true;
            }
        }
        if (updateEnrichment) {
            holder.bindEnrichment(item);
        }
        if (updateLogs) {
            holder.bindLogs(item);
        }
    }

    @Override
    public void onViewRecycled(@NonNull ExploreViewHolder holder) {
        super.onViewRecycled(holder);
        holder.recycle();
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    class ExploreViewHolder extends RecyclerView.ViewHolder {
        private final View layoutHeaderDetails;
        private final View cardReason;
        private final ImageView ivBackdrop;
        private final ShapeableImageView ivPoster;
        private final TextView tvTypeBadge;
        private final TextView tvStatusBadge;
        private final TextView tvTitle;
        private final TextView tvYear;
        private final RecyclerView cgGenres;
        private final GenreBadgeAdapter genreAdapter;
        private final RecyclerView rvProviders;
        private final ProviderAdapter providerAdapter;
        private final TextView tvReasonText;
        private final TextView tvStatRuntime;
        private final TextView tvLabelRuntime;
        private final TextView tvStatRating;
        private final TextView tvStatVotes;
        private final TextView tvOverview;
        private final MaterialButton btnWatchlist;
        private final MaterialButton btnRate;

        private String currentPosterUrl;
        private String currentBackdropUrl;
        private List<String> boundGenres;
        private int boundProvidersSignature = Integer.MIN_VALUE;
        private Boolean boundInWatchlist;
        private String boundReaction = "\0";

        ExploreViewHolder(@NonNull View itemView) {
            super(itemView);
            layoutHeaderDetails = itemView.findViewById(R.id.layout_explore_header_details);
            cardReason = itemView.findViewById(R.id.card_explore_reason);
            ivBackdrop = itemView.findViewById(R.id.iv_backdrop);
            ivPoster = itemView.findViewById(R.id.iv_details_poster);
            tvTypeBadge = itemView.findViewById(R.id.tv_details_type_badge);
            tvStatusBadge = itemView.findViewById(R.id.tv_details_status_badge);
            tvTitle = itemView.findViewById(R.id.tv_details_title);
            tvYear = itemView.findViewById(R.id.tv_details_year);
            cgGenres = itemView.findViewById(R.id.cg_movie_genres);
            tvReasonText = itemView.findViewById(R.id.tv_explore_reason_text);

            tvStatRuntime = itemView.findViewById(R.id.tv_stat_runtime);
            tvLabelRuntime = itemView.findViewById(R.id.tv_label_runtime);
            tvStatRating = itemView.findViewById(R.id.tv_stat_rating);
            tvStatVotes = itemView.findViewById(R.id.tv_stat_votes);

            tvOverview = itemView.findViewById(R.id.tv_details_overview);

            btnWatchlist = itemView.findViewById(R.id.btn_action_watchlist);
            btnRate = itemView.findViewById(R.id.btn_action_rate);

            if (cgGenres != null) {
                genreAdapter = new GenreBadgeAdapter();
                cgGenres.setLayoutManager(new LinearLayoutManager(itemView.getContext(), LinearLayoutManager.HORIZONTAL, false));
                cgGenres.setAdapter(genreAdapter);
                cgGenres.setRecycledViewPool(genreViewPool);
                cgGenres.setItemAnimator(null);
                cgGenres.setNestedScrollingEnabled(false);
            } else {
                genreAdapter = null;
            }

            rvProviders = itemView.findViewById(R.id.rv_movie_providers);
            if (rvProviders != null) {
                providerAdapter = new ProviderAdapter();
                rvProviders.setLayoutManager(new LinearLayoutManager(itemView.getContext(), LinearLayoutManager.HORIZONTAL, false));
                rvProviders.setAdapter(providerAdapter);
                rvProviders.setRecycledViewPool(providerViewPool);
                rvProviders.setItemAnimator(null);
                rvProviders.setNestedScrollingEnabled(false);
            } else {
                providerAdapter = null;
            }
        }

        void recycle() {
            if (ivPoster != null) {
                Glide.with(ivPoster).clear(ivPoster);
            }
            if (ivBackdrop != null) {
                Glide.with(ivBackdrop).clear(ivBackdrop);
            }
            currentPosterUrl = null;
            currentBackdropUrl = null;
            boundGenres = null;
            boundProvidersSignature = Integer.MIN_VALUE;
            boundInWatchlist = null;
            boundReaction = "\0";
        }

        void bind(RecommendedMovie item) {
            if (item == null || item.getMovie() == null) return;
            TmdbMovieDto movie = item.getMovie();
            boolean isTv = "tv".equalsIgnoreCase(movie.getMediaType());

            // Type Badge
            if (tvTypeBadge != null) {
                tvTypeBadge.setText(isTv ? "Series" : "Movie");
            }

            // Title
            if (tvTitle != null) {
                tvTitle.setText(movie.getTitle());
            }

            // Release Year
            String releaseDate = movie.getReleaseDate();
            if (releaseDate != null && releaseDate.length() >= 4) {
                if (tvYear != null) {
                    tvYear.setText(releaseDate.substring(0, 4));
                    tvYear.setVisibility(View.VISIBLE);
                }
            } else if (tvYear != null) {
                tvYear.setVisibility(View.GONE);
            }

            // Genres
            if (cgGenres != null && genreAdapter != null) {
                List<String> genreNames = new ArrayList<>();
                if (movie.getGenres() != null && !movie.getGenres().isEmpty()) {
                    for (TmdbGenreDto genre : movie.getGenres()) {
                        if (genre != null) {
                            genreNames.add(GenreMapper.getGenreName(genre.getId()));
                        }
                    }
                } else if (movie.getGenreIds() != null && !movie.getGenreIds().isEmpty()) {
                    for (Integer gId : movie.getGenreIds()) {
                        if (gId != null) {
                            genreNames.add(GenreMapper.getGenreName(gId));
                        }
                    }
                }

                if (!genreNames.isEmpty()) {
                    if (!genreNames.equals(boundGenres)) {
                        boundGenres = genreNames;
                        genreAdapter.setGenres(genreNames);
                    }
                    cgGenres.setVisibility(View.VISIBLE);
                } else {
                    boundGenres = genreNames;
                    cgGenres.setVisibility(View.GONE);
                }
            }

            // Reason Image / Poster
            if (ivPoster != null) {
                String imagePath = item.getReasonPosterPath();
                if (imagePath == null) {
                    imagePath = movie.getPosterPath();
                }
                String posterUrl = imagePath != null ? (TMDB_IMAGE_W500 + imagePath) : null;
                if (!Objects.equals(currentPosterUrl, posterUrl)) {
                    currentPosterUrl = posterUrl;
                    if (posterUrl != null) {
                        Glide.with(ivPoster)
                                .load(posterUrl)
                                .into(ivPoster);
                    } else {
                        Glide.with(ivPoster).clear(ivPoster);
                        ivPoster.setImageDrawable(null);
                    }
                }
            }

            // Reason Text (Overlay on poster if present)
            if (tvReasonText != null) {
                String primaryReason = item.getPrimaryReason();
                if (primaryReason != null && !primaryReason.isEmpty() && !"Recommended for you".equalsIgnoreCase(primaryReason)) {
                    tvReasonText.setText(primaryReason);
                    tvReasonText.setVisibility(View.VISIBLE);
                } else {
                    tvReasonText.setVisibility(View.GONE);
                }
            }

            double voteAvg = movie.getVoteAverage();
            if (tvStatRating != null) {
                tvStatRating.setText(voteAvg > 0 ? ("★ " + String.format(Locale.US, "%.1f", voteAvg)) : "—");
            }

            if (tvStatVotes != null) {
                tvStatVotes.setText(formatVoteCount(movie.getVoteCount()));
            }

            // Overview (Full description shown on explore page)
            if (tvOverview != null) {
                String overview = movie.getOverview();
                if (overview != null && !overview.trim().isEmpty()) {
                    tvOverview.setText(overview);
                } else {
                    tvOverview.setText("No overview available.");
                }
            }

            // Backdrop (RGB_565 halves bitmap memory behind the opaque 75% dim scrim)
            if (ivBackdrop != null) {
                String backdropPath = movie.getBackdropPath() != null ? movie.getBackdropPath() : movie.getPosterPath();
                String backdropUrl = backdropPath != null ? (TMDB_IMAGE_W780 + backdropPath) : null;
                if (!Objects.equals(currentBackdropUrl, backdropUrl)) {
                    currentBackdropUrl = backdropUrl;
                    if (backdropUrl != null) {
                        Glide.with(ivBackdrop)
                                .load(backdropUrl)
                                .format(DecodeFormat.PREFER_RGB_565)
                                .into(ivBackdrop);
                    } else {
                        Glide.with(ivBackdrop).clear(ivBackdrop);
                        ivBackdrop.setImageDrawable(null);
                    }
                }
            }

            bindEnrichment(item);
            bindLogs(item);

            if (layoutHeaderDetails != null) {
                layoutHeaderDetails.setOnClickListener(v -> {
                    if (actionListener != null) {
                        actionListener.onMovieClick(movie);
                    }
                });
            }

            if (cardReason != null) {
                cardReason.setOnClickListener(v -> {
                    if (actionListener != null) {
                        actionListener.onReasonClick(item);
                    }
                });
            }
        }

        void bindEnrichment(RecommendedMovie item) {
            if (item == null || item.getMovie() == null) return;
            TmdbMovieDto movie = item.getMovie();
            boolean isTv = "tv".equalsIgnoreCase(movie.getMediaType());

            // Status Badge
            updateStatusBadge(movie.getStatus(), isTv);

            // Providers
            if (rvProviders != null && providerAdapter != null) {
                List<WatchProviderItem> providers = movie.getWatchProviders();
                int sig = computeProvidersSignature(providers);
                if (providers != null && !providers.isEmpty()) {
                    if (sig != boundProvidersSignature) {
                        boundProvidersSignature = sig;
                        providerAdapter.setProviders(providers);
                    }
                    rvProviders.setVisibility(View.VISIBLE);
                } else {
                    boundProvidersSignature = 0;
                    rvProviders.setVisibility(View.GONE);
                }
            }

            // Runtime / Episodes stat
            if (tvStatRuntime != null) {
                if (isTv) {
                    int episodes = movie.getNumberOfEpisodes();
                    if (episodes > 0) {
                        if (tvLabelRuntime != null) tvLabelRuntime.setText("EPISODES");
                        tvStatRuntime.setText(String.valueOf(episodes));
                    } else {
                        int runtime = movie.getRuntime();
                        if (runtime > 0) {
                            if (tvLabelRuntime != null) tvLabelRuntime.setText("RUNTIME");
                            int hrs = runtime / 60;
                            int mins = runtime % 60;
                            tvStatRuntime.setText(hrs > 0 ? (hrs + "h " + mins + "m") : (mins + "m"));
                        } else {
                            if (tvLabelRuntime != null) tvLabelRuntime.setText("EPISODES");
                            tvStatRuntime.setText("—");
                        }
                    }
                } else {
                    if (tvLabelRuntime != null) tvLabelRuntime.setText("RUNTIME");
                    int runtime = movie.getRuntime();
                    if (runtime > 0) {
                        int hrs = runtime / 60;
                        int mins = runtime % 60;
                        tvStatRuntime.setText(hrs > 0 ? (hrs + "h " + mins + "m") : (mins + "m"));
                    } else {
                        tvStatRuntime.setText("—");
                    }
                }
            }
        }

        void bindLogs(RecommendedMovie item) {
            if (item == null || item.getMovie() == null) return;
            TmdbMovieDto movie = item.getMovie();
            MovieLogEntity currentLog = logsMap != null ? logsMap.get((long) movie.getId()) : null;

            boolean inWatchlist = currentLog != null && currentLog.isWatchlist();
            if (boundInWatchlist == null || boundInWatchlist != inWatchlist) {
                boundInWatchlist = inWatchlist;
                if (inWatchlist) {
                    btnWatchlist.setText("✓ In Watchlist");
                    btnWatchlist.setBackgroundTintList(tintPrimaryDark);
                    btnWatchlist.setTextColor(colorTextPrimary);
                } else {
                    btnWatchlist.setText("+ Watchlist");
                    btnWatchlist.setBackgroundTintList(tintSurface);
                    btnWatchlist.setTextColor(colorTextPrimary);
                }
            }

            String rawReaction = (currentLog != null && currentLog.getReaction() != null && !currentLog.getReaction().isEmpty())
                    ? currentLog.getReaction()
                    : null;
            if (!Objects.equals(boundReaction, rawReaction)) {
                boundReaction = rawReaction;
                if (rawReaction != null) {
                    btnRate.setText("Rated " + MovieLogEntity.getEmojiForReaction(rawReaction));
                    btnRate.setBackgroundTintList(tintAccent);
                    btnRate.setTextColor(colorBackground);
                } else {
                    btnRate.setText("Rate");
                    btnRate.setBackgroundTintList(tintPrimary);
                    btnRate.setTextColor(colorBackground);
                }
            }

            btnWatchlist.setOnClickListener(v -> {
                if (actionListener != null) {
                    actionListener.onWatchlistClick(movie, currentLog);
                }
            });

            btnRate.setOnClickListener(v -> {
                if (actionListener != null) {
                    actionListener.onRateClick(movie, currentLog);
                }
            });
        }

        private void updateStatusBadge(String rawStatus, boolean isTv) {
            if (tvStatusBadge == null) return;

            if (rawStatus == null || rawStatus.trim().isEmpty() || !isTv) {
                tvStatusBadge.setVisibility(View.GONE);
                return;
            }

            String status = rawStatus.trim().toLowerCase(Locale.US);
            String label;
            int textColor;

            if (status.contains("ended")) {
                label = "COMPLETED";
                textColor = colorStatusCompleted;
            } else if (status.contains("cancel")) {
                label = "CANCELLED";
                textColor = colorStatusCancelled;
            } else if (status.contains("returning") || status.contains("airing") || status.contains("ongoing")) {
                label = "AIRING";
                textColor = colorStatusAiring;
            } else if (status.contains("production") || status.contains("pilot") || status.contains("plan")) {
                label = "IN PRODUCTION";
                textColor = colorStatusProduction;
            } else {
                label = rawStatus.toUpperCase(Locale.US);
                textColor = colorTextSecondary;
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
            return count > 0 ? String.valueOf(count) : "—";
        }
    }
}
