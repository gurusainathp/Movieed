package com.gurusainathp.movieed.ui;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;

import com.gurusainathp.movieed.data.local.entity.MovieEntity;
import com.gurusainathp.movieed.data.local.entity.MovieLogWithDetails;
import com.gurusainathp.movieed.data.remote.api.TmdbApiService;
import com.gurusainathp.movieed.data.remote.api.TmdbClient;
import com.gurusainathp.movieed.data.remote.dto.TmdbMovieDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbMovieResponseDto;
import com.gurusainathp.movieed.data.repository.MovieRepository;
import com.gurusainathp.movieed.domain.model.Movie;
import com.gurusainathp.movieed.domain.model.RecommendedMovie;
import com.gurusainathp.movieed.domain.recommendation.FeedPlanner;
import com.gurusainathp.movieed.domain.recommendation.Genres;
import com.gurusainathp.movieed.domain.recommendation.SeedSampler;
import com.gurusainathp.movieed.domain.recommendation.TasteProfile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class HomeViewModel extends AndroidViewModel {

    private static final int RECOMMENDATION_COUNT = 12;
    private static final int RECOMMENDATION_SEEDS = 3;

    private final MovieRepository repository;
    private final LiveData<List<MovieLogWithDetails>> userLogs;
    private final Random random = new Random();
    private final SeedSampler seedSampler = new SeedSampler(random);

    private final MutableLiveData<List<Movie>> trendingMovies = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<Movie>> trendingSeries = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<Movie>> classicsMovies = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<Movie>> classicsSeries = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<Movie>> nowPlayingMovies = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<Movie>> recommendedMovies = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<Movie>> streamingSeries = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Movie> featuredMovie = new MutableLiveData<>(null);

    private final MutableLiveData<Boolean> isLoading = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>(null);

    private Call<TmdbMovieResponseDto> trendingCall;
    private Call<TmdbMovieResponseDto> trendingTvCall;
    private Call<TmdbMovieResponseDto> classicsCall;
    private Call<TmdbMovieResponseDto> classicsTvCall;
    private Call<TmdbMovieResponseDto> nowPlayingCall;
    private Call<TmdbMovieResponseDto> streamingTvCall;

    // The recommendations row now needs several calls (one per seed + one genre call).
    private final List<Call<TmdbMovieResponseDto>> recommendationCalls = new ArrayList<>();
    private int recsGeneration = 0;              // lets us ignore results of cancelled/older fetches
    private boolean recsUsedFallback = false;    // true when the row was filled with popular movies
    private boolean recsOwesLoadingCheck = false; // a loading-tracked fetch was cancelled and must still report
    private String lastApiKey = null;

    private int activePendingRequests = 0;
    private boolean hadNetworkSuccess = false;
    private boolean isContentLoaded = false;

    /**
     * Room may emit the user's logs after Home content has already loaded. If the row was
     * filled with the popular-movies fallback and a loved/liked movie shows up, personalise it.
     */
    private final Observer<List<MovieLogWithDetails>> logsObserver = logs -> {
        if (logs != null && recsUsedFallback && lastApiKey != null && hasPositiveReaction(logs)) {
            fetchPersonalizedRecommendations(lastApiKey, false);
        }
    };

    public HomeViewModel(@NonNull Application application) {
        super(application);
        repository = new MovieRepository(application);
        userLogs = repository.getAllLogsWithDetails();
        userLogs.observeForever(logsObserver);
    }

    public LiveData<List<MovieLogWithDetails>> getUserLogs() {
        return userLogs;
    }

    public LiveData<List<Movie>> getTrendingMovies() {
        return trendingMovies;
    }

    public LiveData<List<Movie>> getTrendingSeries() {
        return trendingSeries;
    }

    public LiveData<List<Movie>> getClassicsMovies() {
        return classicsMovies;
    }

    public LiveData<List<Movie>> getClassicsSeries() {
        return classicsSeries;
    }

    public LiveData<List<Movie>> getNowPlayingMovies() {
        return nowPlayingMovies;
    }

    public LiveData<List<Movie>> getRecommendedMovies() {
        return recommendedMovies;
    }

    public LiveData<List<Movie>> getStreamingSeries() {
        return streamingSeries;
    }

    public LiveData<Movie> getFeaturedMovie() {
        return featuredMovie;
    }

    public LiveData<Boolean> getIsLoading() {
        return isLoading;
    }

    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    public void loadHomeContent(String apiKey) {
        loadHomeContent(apiKey, false);
    }

    public void loadHomeContent(String apiKey, boolean forceReload) {
        if (!forceReload && (isContentLoaded || activePendingRequests > 0)) {
            return;
        }

        if (apiKey == null || apiKey.trim().isEmpty()) {
            errorMessage.setValue("TMDB API Key missing in local.properties");
            return;
        }

        lastApiKey = apiKey;
        cancelOngoingCalls();

        isLoading.setValue(true);
        errorMessage.setValue(null);
        hadNetworkSuccess = false;
        activePendingRequests = 7;

        TmdbApiService apiService = TmdbClient.getApiService();

        // 1. Trending movies
        trendingCall = apiService.getTrendingMovies(apiKey);
        trendingCall.enqueue(new Callback<TmdbMovieResponseDto>() {
            @Override
            public void onResponse(@NonNull Call<TmdbMovieResponseDto> call, @NonNull Response<TmdbMovieResponseDto> response) {
                if (response.isSuccessful() && response.body() != null) {
                    hadNetworkSuccess = true;
                    List<Movie> list = mapDtosToMovies(response.body().getResults(), "movie");
                    trendingMovies.setValue(list);
                    if (!list.isEmpty() && featuredMovie.getValue() == null) {
                        featuredMovie.setValue(list.get(0));
                    }
                }
                checkAllRequestsFinished();
            }

            @Override
            public void onFailure(@NonNull Call<TmdbMovieResponseDto> call, @NonNull Throwable t) {
                if (!call.isCanceled()) checkAllRequestsFinished();
            }
        });

        // 1b. Trending TV Series
        trendingTvCall = apiService.getTrendingTv(apiKey);
        trendingTvCall.enqueue(new Callback<TmdbMovieResponseDto>() {
            @Override
            public void onResponse(@NonNull Call<TmdbMovieResponseDto> call, @NonNull Response<TmdbMovieResponseDto> response) {
                if (response.isSuccessful() && response.body() != null) {
                    hadNetworkSuccess = true;
                    List<Movie> list = mapDtosToMovies(response.body().getResults(), "tv");
                    trendingSeries.setValue(list);
                }
                checkAllRequestsFinished();
            }

            @Override
            public void onFailure(@NonNull Call<TmdbMovieResponseDto> call, @NonNull Throwable t) {
                if (!call.isCanceled()) checkAllRequestsFinished();
            }
        });

        // 2. Hall of Fame Classics (Movies)
        int randomPage = new Random().nextInt(2) + 1;
        classicsCall = apiService.getTopRatedMovies(apiKey, randomPage);
        classicsCall.enqueue(new Callback<TmdbMovieResponseDto>() {
            @Override
            public void onResponse(@NonNull Call<TmdbMovieResponseDto> call, @NonNull Response<TmdbMovieResponseDto> response) {
                if (response.isSuccessful() && response.body() != null) {
                    hadNetworkSuccess = true;
                    List<TmdbMovieDto> raw = response.body().getResults();
                    if (raw != null) Collections.shuffle(raw);
                    classicsMovies.setValue(mapDtosToMovies(raw, "movie"));
                }
                checkAllRequestsFinished();
            }

            @Override
            public void onFailure(@NonNull Call<TmdbMovieResponseDto> call, @NonNull Throwable t) {
                if (!call.isCanceled()) checkAllRequestsFinished();
            }
        });

        // 2b. Hall of Fame Classic Series (TV)
        classicsTvCall = apiService.getTopRatedTv(apiKey, randomPage);
        classicsTvCall.enqueue(new Callback<TmdbMovieResponseDto>() {
            @Override
            public void onResponse(@NonNull Call<TmdbMovieResponseDto> call, @NonNull Response<TmdbMovieResponseDto> response) {
                if (response.isSuccessful() && response.body() != null) {
                    hadNetworkSuccess = true;
                    List<TmdbMovieDto> raw = response.body().getResults();
                    if (raw != null) Collections.shuffle(raw);
                    classicsSeries.setValue(mapDtosToMovies(raw, "tv"));
                }
                checkAllRequestsFinished();
            }

            @Override
            public void onFailure(@NonNull Call<TmdbMovieResponseDto> call, @NonNull Throwable t) {
                if (!call.isCanceled()) checkAllRequestsFinished();
            }
        });

        // 3. Now Playing (In Theaters)
        nowPlayingCall = apiService.getNowPlayingMovies(apiKey, 1);
        nowPlayingCall.enqueue(new Callback<TmdbMovieResponseDto>() {
            @Override
            public void onResponse(@NonNull Call<TmdbMovieResponseDto> call, @NonNull Response<TmdbMovieResponseDto> response) {
                if (response.isSuccessful() && response.body() != null) {
                    hadNetworkSuccess = true;
                    nowPlayingMovies.setValue(mapDtosToMovies(response.body().getResults(), "movie"));
                }
                checkAllRequestsFinished();
            }

            @Override
            public void onFailure(@NonNull Call<TmdbMovieResponseDto> call, @NonNull Throwable t) {
                if (!call.isCanceled()) checkAllRequestsFinished();
            }
        });

        // 3b. Currently Airing TV Series (On The Air)
        streamingTvCall = apiService.getOnTheAirTv(apiKey, 1);
        streamingTvCall.enqueue(new Callback<TmdbMovieResponseDto>() {
            @Override
            public void onResponse(@NonNull Call<TmdbMovieResponseDto> call, @NonNull Response<TmdbMovieResponseDto> response) {
                if (response.isSuccessful() && response.body() != null) {
                    hadNetworkSuccess = true;
                    streamingSeries.setValue(mapDtosToMovies(response.body().getResults(), "tv"));
                }
                checkAllRequestsFinished();
            }

            @Override
            public void onFailure(@NonNull Call<TmdbMovieResponseDto> call, @NonNull Throwable t) {
                if (!call.isCanceled()) checkAllRequestsFinished();
            }
        });

        // 4. Personalized Recommendations ("You May Like These")
        fetchPersonalizedRecommendations(apiKey, true);
    }

    // ------------------------------------------------------ recommendations row

    /**
     * Builds the "You May Like These" row with the same engine pieces as Explore:
     * taste profile -> weighted seeds -> TMDB recommendations (+ one favourite-genre call)
     * -> multi-seed scoring -> planner (validity filter + diversity) -> top N.
     *
     * @param trackLoading true when this fetch is one of the 7 requests counted by loadHomeContent.
     */
    private void fetchPersonalizedRecommendations(String apiKey, boolean trackLoading) {
        cancelRecommendationCalls();
        final int generation = ++recsGeneration;
        final boolean track = trackLoading || recsOwesLoadingCheck;
        recsOwesLoadingCheck = track;

        final TasteProfile profile = TasteProfile.build(userLogs.getValue(), random);
        List<MovieEntity> seeds = seedSampler.sampleMovieSeeds(profile, RECOMMENDATION_SEEDS, null);
        recsUsedFallback = seeds.isEmpty();

        if (seeds.isEmpty()) {
            fetchPopularFallback(apiKey, track, generation);
            return;
        }

        final FeedPlanner planner = new FeedPlanner(random);
        final Map<MovieEntity, List<TmdbMovieDto>> seedResults = new LinkedHashMap<>();
        final List<RecommendedMovie> genreCandidates = new ArrayList<>();

        List<Integer> genres = profile.sampleGenres(1);
        final Integer genreId = genres.isEmpty() ? null : genres.get(0);
        final int[] pending = {seeds.size() + (genreId != null ? 1 : 0)};

        final Runnable onCallDone = () -> {
            if (generation != recsGeneration) return;
            if (--pending[0] > 0) return;
            deliverPersonalized(planner, profile, seedResults, genreCandidates);
            finishRecommendations(track);
        };

        TmdbApiService api = TmdbClient.getApiService();

        for (final MovieEntity seed : seeds) {
            Call<TmdbMovieResponseDto> call = api.getMovieRecommendations(seed.getTmdbId(), apiKey);
            recommendationCalls.add(call);
            call.enqueue(new Callback<TmdbMovieResponseDto>() {
                @Override
                public void onResponse(@NonNull Call<TmdbMovieResponseDto> call, @NonNull Response<TmdbMovieResponseDto> response) {
                    if (generation != recsGeneration) return;
                    if (response.isSuccessful() && response.body() != null && response.body().getResults() != null) {
                        hadNetworkSuccess = true;
                        List<TmdbMovieDto> movies = new ArrayList<>();
                        for (TmdbMovieDto d : response.body().getResults()) {
                            if (d != null && !"tv".equalsIgnoreCase(d.getMediaType()))
                                movies.add(d);
                        }
                        seedResults.put(seed, movies);
                    }
                    onCallDone.run();
                }

                @Override
                public void onFailure(@NonNull Call<TmdbMovieResponseDto> call, @NonNull Throwable t) {
                    if (!call.isCanceled()) onCallDone.run();
                }
            });
        }

        if (genreId != null) {
            Call<TmdbMovieResponseDto> call = api.discoverMovies(
                    apiKey, "popularity.desc", 6.5f, 200,
                    String.valueOf(genreId), null, null, false, 1 + random.nextInt(3));
            recommendationCalls.add(call);
            final String reason = "Top " + Genres.name(genreId) + " picks for you";
            call.enqueue(new Callback<TmdbMovieResponseDto>() {
                @Override
                public void onResponse(@NonNull Call<TmdbMovieResponseDto> call, @NonNull Response<TmdbMovieResponseDto> response) {
                    if (generation != recsGeneration) return;
                    if (response.isSuccessful() && response.body() != null && response.body().getResults() != null) {
                        hadNetworkSuccess = true;
                        for (TmdbMovieDto d : response.body().getResults()) {
                            if (d == null || "tv".equalsIgnoreCase(d.getMediaType())) continue;
                            genreCandidates.add(planner.getScorer().scoreStandalone(
                                    d, profile, RecommendedMovie.Category.GENRE, reason));
                        }
                    }
                    onCallDone.run();
                }

                @Override
                public void onFailure(@NonNull Call<TmdbMovieResponseDto> call, @NonNull Throwable t) {
                    if (!call.isCanceled()) onCallDone.run();
                }
            });
        }
    }

    private void deliverPersonalized(FeedPlanner planner,
                                     TasteProfile profile,
                                     Map<MovieEntity, List<TmdbMovieDto>> seedResults,
                                     List<RecommendedMovie> genreCandidates) {
        List<RecommendedMovie> all = new ArrayList<>(
                planner.getScorer().aggregateMultiSeedRecommendations(seedResults, profile));
        all.addAll(genreCandidates);
        planner.addCandidates(all, profile);

        List<TmdbMovieDto> picked = new ArrayList<>();
        for (RecommendedMovie rm : planner.nextBatch(RECOMMENDATION_COUNT, profile)) {
            picked.add(rm.getMovie());
        }
        // Keep the previous row if this fetch produced nothing (e.g. network hiccup).
        if (!picked.isEmpty()) {
            recommendedMovies.setValue(mapDtosToMovies(picked, "movie"));
        }
    }

    /**
     * Cold start (no loved/liked movie yet, or logs not loaded): popular movies, as before.
     */
    private void fetchPopularFallback(String apiKey, final boolean track, final int generation) {
        Call<TmdbMovieResponseDto> call = TmdbClient.getApiService().getPopularMovies(apiKey, 1);
        recommendationCalls.add(call);
        call.enqueue(new Callback<TmdbMovieResponseDto>() {
            @Override
            public void onResponse(@NonNull Call<TmdbMovieResponseDto> call, @NonNull Response<TmdbMovieResponseDto> response) {
                if (generation != recsGeneration) return;
                if (response.isSuccessful() && response.body() != null) {
                    hadNetworkSuccess = true;
                    TasteProfile profile = TasteProfile.build(userLogs.getValue(), random);
                    FeedPlanner planner = new FeedPlanner(random);
                    List<RecommendedMovie> candidates = new ArrayList<>();
                    List<TmdbMovieDto> raw = response.body().getResults();
                    if (raw != null) {
                        for (TmdbMovieDto d : raw) {
                            if (d == null || "tv".equalsIgnoreCase(d.getMediaType())) continue;
                            candidates.add(planner.getScorer().scoreStandalone(
                                    d, profile, RecommendedMovie.Category.TRENDING, "Popular right now"));
                        }
                    }
                    planner.addCandidates(candidates, profile);
                    List<TmdbMovieDto> picked = new ArrayList<>();
                    for (RecommendedMovie rm : planner.nextBatch(RECOMMENDATION_COUNT, profile)) {
                        picked.add(rm.getMovie());
                    }
                    recommendedMovies.setValue(mapDtosToMovies(picked, "movie"));
                }
                finishRecommendations(track);
            }

            @Override
            public void onFailure(@NonNull Call<TmdbMovieResponseDto> call, @NonNull Throwable t) {
                if (!call.isCanceled() && generation == recsGeneration)
                    finishRecommendations(track);
            }
        });
    }

    private void finishRecommendations(boolean track) {
        if (track) {
            recsOwesLoadingCheck = false;
            checkAllRequestsFinished();
        }
    }

    private boolean hasPositiveReaction(List<MovieLogWithDetails> logs) {
        for (MovieLogWithDetails item : logs) {
            if (item != null && item.log != null && item.movie != null
                    && ("LOVE".equals(item.log.getReaction()) || "LIKE".equals(item.log.getReaction()))) {
                return true;
            }
        }
        return false;
    }

    private void cancelRecommendationCalls() {
        for (Call<TmdbMovieResponseDto> call : recommendationCalls) {
            if (call != null && !call.isCanceled()) call.cancel();
        }
        recommendationCalls.clear();
    }

    // ---------------------------------------------------------------- shared

    private synchronized void checkAllRequestsFinished() {
        activePendingRequests--;
        if (activePendingRequests <= 0) {
            isLoading.setValue(false);
            if (hadNetworkSuccess) {
                isContentLoaded = true;
            } else {
                errorMessage.setValue("Could not connect to TMDB. Please check your internet connection.");
            }
        }
    }

    private List<Movie> mapDtosToMovies(List<TmdbMovieDto> dtos, String defaultMediaType) {
        List<Movie> result = new ArrayList<>();
        if (dtos != null) {
            for (TmdbMovieDto dto : dtos) {
                if (dto.getPosterPath() != null) {
                    String type = dto.getMediaType() != null ? dto.getMediaType() : defaultMediaType;
                    result.add(new Movie(
                            dto.getId(),
                            dto.getTitle(),
                            dto.getOverview(),
                            dto.getReleaseDate(),
                            dto.getPosterPath(),
                            dto.getBackdropPath(),
                            dto.getVoteAverage(),
                            type
                    ));
                }
            }
        }
        return result;
    }

    private void cancelOngoingCalls() {
        if (trendingCall != null && !trendingCall.isCanceled()) trendingCall.cancel();
        if (trendingTvCall != null && !trendingTvCall.isCanceled()) trendingTvCall.cancel();
        if (classicsCall != null && !classicsCall.isCanceled()) classicsCall.cancel();
        if (classicsTvCall != null && !classicsTvCall.isCanceled()) classicsTvCall.cancel();
        if (nowPlayingCall != null && !nowPlayingCall.isCanceled()) nowPlayingCall.cancel();
        if (streamingTvCall != null && !streamingTvCall.isCanceled()) streamingTvCall.cancel();
        cancelRecommendationCalls();
        recsGeneration++;
        recsOwesLoadingCheck = false;   // a full reload resets the pending counter itself
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        userLogs.removeObserver(logsObserver);
        cancelOngoingCalls();
    }
}