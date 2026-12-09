package com.gurusainathp.movieed.ui.explore;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public class ExploreAdapter extends RecyclerView.Adapter<ExploreAdapter.ExploreViewHolder> {

    public interface OnExploreActionListener {
        void onMovieClick(TmdbMovieDto movie);

        void onReasonClick(RecommendedMovie recommendedMovie);

        void onWatchlistClick(TmdbMovieDto movie, MovieLogEntity currentLog);

        void onRateClick(TmdbMovieDto movie, MovieLogEntity currentLog);
    }

    private final List<RecommendedMovie> items = new ArrayList<>();
    private final OnExploreActionListener actionListener;
    private final RecyclerView.RecycledViewPool providerViewPool = new RecyclerView.RecycledViewPool();
    private final RecyclerView.RecycledViewPool genreViewPool = new RecyclerView.RecycledViewPool();
    private Map<Long, MovieLogEntity> logsMap;

    public ExploreAdapter(OnExploreActionListener actionListener) {
        this.actionListener = actionListener;
    }

    public void setItems(List<RecommendedMovie> newItems) {
        if (newItems == null || newItems.isEmpty()) {
            int oldSize = items.size();
            items.clear();
            if (oldSize > 0) notifyItemRangeRemoved(0, oldSize);
            return;
        }

        DiffUtil.DiffResult diffResult = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return items.size();
            }

            @Override
            public int getNewListSize() {
                return newItems.size();
            }

            @Override
            public boolean areItemsTheSame(int oldItemPosition, int newItemPosition) {
                RecommendedMovie oldItem = items.get(oldItemPosition);
                RecommendedMovie newItem = newItems.get(newItemPosition);
                if (oldItem == null || newItem == null) return false;
                if (oldItem.getMovie() == null || newItem.getMovie() == null) return false;
                return oldItem.getMovie().getId() == newItem.getMovie().getId();
            }

            @Override
            public boolean areContentsTheSame(int oldItemPosition, int newItemPosition) {
                RecommendedMovie oldItem = items.get(oldItemPosition);
                RecommendedMovie newItem = newItems.get(newItemPosition);
                if (oldItem == null || newItem == null) return false;
                TmdbMovieDto oldMovie = oldItem.getMovie();
                TmdbMovieDto newMovie = newItem.getMovie();
                if (oldMovie == null || newMovie == null) return false;

                return Objects.equals(oldMovie.getStatus(), newMovie.getStatus())
                        && oldMovie.getRuntime() == newMovie.getRuntime()
                        && oldMovie.getNumberOfEpisodes() == newMovie.getNumberOfEpisodes()
                        && Objects.equals(oldMovie.getWatchProviders(), newMovie.getWatchProviders());
            }
        });

        items.clear();
        items.addAll(newItems);
        diffResult.dispatchUpdatesTo(this);
    }

    public void setLogsMap(Map<Long, MovieLogEntity> map) {
        this.logsMap = map;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ExploreViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_explore_movie, parent, false);
        return new ExploreViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ExploreViewHolder holder, int position) {
        holder.bind(items.get(position));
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
        private final TextView tvReadMore;
        private final MaterialButton btnWatchlist;
        private final MaterialButton btnRate;
        private boolean isOverviewExpanded = false;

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
            tvReadMore = itemView.findViewById(R.id.tv_read_more);

            btnWatchlist = itemView.findViewById(R.id.btn_action_watchlist);
            btnRate = itemView.findViewById(R.id.btn_action_rate);

            if (cgGenres != null) {
                genreAdapter = new GenreBadgeAdapter();
                cgGenres.setLayoutManager(new LinearLayoutManager(itemView.getContext(), LinearLayoutManager.HORIZONTAL, false));
                cgGenres.setAdapter(genreAdapter);
                cgGenres.setRecycledViewPool(genreViewPool);
            } else {
                genreAdapter = null;
            }

            rvProviders = itemView.findViewById(R.id.rv_movie_providers);
            if (rvProviders != null) {
                providerAdapter = new ProviderAdapter();
                rvProviders.setLayoutManager(new LinearLayoutManager(itemView.getContext(), LinearLayoutManager.HORIZONTAL, false));
                rvProviders.setAdapter(providerAdapter);
                rvProviders.setRecycledViewPool(providerViewPool);
            } else {
                providerAdapter = null;
            }

            if (tvReadMore != null && tvOverview != null) {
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
        }

        void bind(RecommendedMovie item) {
            if (item == null || item.getMovie() == null) return;
            TmdbMovieDto movie = item.getMovie();

            boolean isTv = "tv".equalsIgnoreCase(movie.getMediaType());

            // Type Badge
            if (tvTypeBadge != null) {
                tvTypeBadge.setText(isTv ? "Series" : "Movie");
            }

            // Status Badge
            updateStatusBadge(movie.getStatus(), isTv);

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
                    genreAdapter.setGenres(genreNames);
                    cgGenres.setVisibility(View.VISIBLE);
                } else {
                    cgGenres.setVisibility(View.GONE);
                }
            }

            // Providers
            if (rvProviders != null && providerAdapter != null) {
                List<WatchProviderItem> providers = movie.getWatchProviders();
                if (providers != null && !providers.isEmpty()) {
                    providerAdapter.setProviders(providers);
                    rvProviders.setVisibility(View.VISIBLE);
                } else {
                    rvProviders.setVisibility(View.GONE);
                }
            }

            // Reason Image / Poster (Shows actor/director photo for People lane, seed poster for Personal lane, or movie poster)
            if (ivPoster != null) {
                String imagePath = item.getReasonPosterPath();
                if (imagePath == null) {
                    imagePath = movie.getPosterPath();
                }
                if (imagePath != null) {
                    Glide.with(itemView.getContext())
                            .load("https://image.tmdb.org/t/p/w500" + imagePath)
                            .into(ivPoster);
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

            // Stats Bar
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

            double voteAvg = movie.getVoteAverage();
            if (tvStatRating != null) {
                tvStatRating.setText(voteAvg > 0 ? ("★ " + String.format(Locale.US, "%.1f", voteAvg)) : "—");
            }

            if (tvStatVotes != null) {
                tvStatVotes.setText(formatVoteCount(movie.getVoteCount()));
            }

            // Overview & Read More
            if (tvOverview != null) {
                if (movie.getOverview() != null && !movie.getOverview().isEmpty()) {
                    tvOverview.setText(movie.getOverview());
                    if (tvReadMore != null) {
                        tvReadMore.setVisibility(View.VISIBLE);
                    }
                } else {
                    tvOverview.setText("No overview available.");
                    if (tvReadMore != null) {
                        tvReadMore.setVisibility(View.GONE);
                    }
                }
            }

            // Backdrop
            if (ivBackdrop != null) {
                if (movie.getBackdropPath() != null) {
                    Glide.with(itemView.getContext())
                            .load("https://image.tmdb.org/t/p/w780" + movie.getBackdropPath())
                            .into(ivBackdrop);
                } else if (movie.getPosterPath() != null) {
                    Glide.with(itemView.getContext())
                            .load("https://image.tmdb.org/t/p/w780" + movie.getPosterPath())
                            .into(ivBackdrop);
                }
            }

            // Watchlist & Rate buttons
            MovieLogEntity currentLog = logsMap != null ? logsMap.get((long) movie.getId()) : null;

            if (currentLog != null) {
                if (currentLog.isWatchlist()) {
                    btnWatchlist.setText("✓ In Watchlist");
                    btnWatchlist.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                            ContextCompat.getColor(itemView.getContext(), R.color.movieed_primary_dark)));
                    btnWatchlist.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.movieed_text_primary));
                } else {
                    btnWatchlist.setText("+ Watchlist");
                    btnWatchlist.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                            ContextCompat.getColor(itemView.getContext(), R.color.movieed_surface)));
                    btnWatchlist.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.movieed_text_primary));
                }

                if (currentLog.getReaction() != null && !currentLog.getReaction().isEmpty()) {
                    btnRate.setText("Rated " + MovieLogEntity.getEmojiForReaction(currentLog.getReaction()));
                    btnRate.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                            ContextCompat.getColor(itemView.getContext(), R.color.movieed_accent)));
                    btnRate.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.movieed_background));
                } else {
                    btnRate.setText("Rate");
                    btnRate.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                            ContextCompat.getColor(itemView.getContext(), R.color.movieed_primary)));
                    btnRate.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.movieed_background));
                }
            } else {
                btnWatchlist.setText("+ Watchlist");
                btnWatchlist.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                        ContextCompat.getColor(itemView.getContext(), R.color.movieed_surface)));
                btnWatchlist.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.movieed_text_primary));

                btnRate.setText("Rate");
                btnRate.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                        ContextCompat.getColor(itemView.getContext(), R.color.movieed_primary)));
                btnRate.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.movieed_background));
            }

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

            String status = rawStatus.trim().toLowerCase();
            String label;
            int textColor;

            if (status.contains("ended")) {
                label = "COMPLETED";
                textColor = ContextCompat.getColor(itemView.getContext(), R.color.movieed_status_completed);
            } else if (status.contains("cancel")) {
                label = "CANCELLED";
                textColor = ContextCompat.getColor(itemView.getContext(), R.color.movieed_status_cancelled);
            } else if (status.contains("returning") || status.contains("airing") || status.contains("ongoing")) {
                label = "AIRING";
                textColor = ContextCompat.getColor(itemView.getContext(), R.color.movieed_status_airing);
            } else if (status.contains("production") || status.contains("pilot") || status.contains("plan")) {
                label = "IN PRODUCTION";
                textColor = ContextCompat.getColor(itemView.getContext(), R.color.movieed_status_production);
            } else {
                label = rawStatus.toUpperCase();
                textColor = ContextCompat.getColor(itemView.getContext(), R.color.movieed_text_secondary);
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
