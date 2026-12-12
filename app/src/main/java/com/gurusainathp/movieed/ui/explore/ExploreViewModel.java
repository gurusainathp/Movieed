package com.gurusainathp.movieed.ui.explore;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;

import com.gurusainathp.movieed.BuildConfig;
import com.gurusainathp.movieed.data.local.entity.MovieCreditEntity;
import com.gurusainathp.movieed.data.local.entity.MovieEntity;
import com.gurusainathp.movieed.data.local.entity.MovieLogEntity;
import com.gurusainathp.movieed.data.local.entity.MovieLogWithDetails;
import com.gurusainathp.movieed.data.remote.api.TmdbClient;
import com.gurusainathp.movieed.data.remote.dto.TmdbCountryWatchProvidersDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbMovieDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbWatchProvidersResponseDto;
import com.gurusainathp.movieed.data.remote.dto.WatchProviderItem;
import com.gurusainathp.movieed.ui.movie.LocalProviderMapper;
import com.gurusainathp.movieed.data.repository.CreditsRepository;
import com.gurusainathp.movieed.data.repository.MovieRepository;
import com.gurusainathp.movieed.domain.model.RecommendedMovie;
import com.gurusainathp.movieed.domain.recommendation.CandidateFetcher;
import com.gurusainathp.movieed.domain.recommendation.FeedPlanner;
import com.gurusainathp.movieed.domain.recommendation.RecommendationConfig;
import com.gurusainathp.movieed.domain.recommendation.SeedSampler;
import com.gurusainathp.movieed.domain.recommendation.TasteProfile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Response;

/**
 * Flow: fetch a round of candidates from many lanes -> FeedPlanner pools them ->
 * the feed is served in batches. When the pool runs low a new round is fetched
 * (new seeds, new genres, deeper pages), so the feed never ends or repeats.
 */
public class ExploreViewModel extends AndroidViewModel {

    private final MovieRepository repository;
    private final CreditsRepository creditsRepository;
    private List<MovieCreditEntity> latestCredits;
    private final Observer<List<MovieCreditEntity>> creditsObserver = credits -> latestCredits = credits;
    private final Random random = new Random();
    private final RecommendationConfig config = new RecommendationConfig();
    private final FeedPlanner planner;
    private final SeedSampler seedSampler;
    private final CandidateFetcher fetcher;
    private final ExecutorService enrichmentExecutor = Executors.newFixedThreadPool(3);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final MutableLiveData<List<RecommendedMovie>> exploreFeed = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> isLoading = new MutableLiveData<>(false);
    private final MutableLiveData<ExploreViewState> viewState = new MutableLiveData<>(ExploreViewState.LOADING);
    private final MutableLiveData<Map<Long, MovieLogEntity>> logsMapLiveData = new MutableLiveData<>(new HashMap<>());

    private final List<RecommendedMovie> feed = new ArrayList<>();
    private final Set<Integer> usedSeedIds = new HashSet<>();
    private volatile TasteProfile profile = new TasteProfile(random);
    private volatile boolean profileDirty = false;
    private volatile boolean profileRebuildInFlight = false;

    private long requestId = 0;          // bumped on every full reload; stale callbacks are ignored
    private int round = 0;
    private boolean roundInFlight = false;
    private boolean starving = false;    // user reached the end of the pool while a round was pending

    public ExploreViewModel(@NonNull Application application) {
        super(application);
        this.repository = new MovieRepository(application);
        this.creditsRepository = CreditsRepository.getInstance(application);
        this.creditsRepository.getAllCredits().observeForever(creditsObserver);
        this.planner = new FeedPlanner(random, config);
        this.seedSampler = new SeedSampler(random);
        this.fetcher = new CandidateFetcher(random, planner.getScorer());
    }

    public LiveData<List<RecommendedMovie>> getExploreFeed() {
        return exploreFeed;
    }

    public LiveData<Boolean> getIsLoading() {
        return isLoading;
    }

    public LiveData<ExploreViewState> getViewState() {
        return viewState;
    }

    public LiveData<Map<Long, MovieLogEntity>> getLogsMap() {
        return logsMapLiveData;
    }

    public LiveData<List<MovieLogWithDetails>> getAllLogsWithDetails() {
        return repository.getAllLogsWithDetails();
    }

    public void updateLogsMap(List<MovieLogEntity> logs) {
        Map<Long, MovieLogEntity> map = new HashMap<>();
        if (logs != null) {
            for (MovieLogEntity log : logs) {
                map.put(log.getMovieId(), log);
            }
        }
        Map<Long, MovieLogEntity> current = logsMapLiveData.getValue();
        if (areLogMapsEquivalent(current, map)) {
            return;
        }
        profileDirty = true;
        logsMapLiveData.setValue(map);
    }

    private static boolean areLogMapsEquivalent(Map<Long, MovieLogEntity> a, Map<Long, MovieLogEntity> b) {
        if (a == b) return true;
        if (a == null || b == null || a.size() != b.size()) return false;
        for (Map.Entry<Long, MovieLogEntity> entry : a.entrySet()) {
            MovieLogEntity other = b.get(entry.getKey());
            MovieLogEntity self = entry.getValue();
            if (other == null) return false;
            if (self.isWatchlist() != other.isWatchlist()) return false;
            if (!Objects.equals(self.getReaction(), other.getReaction())) return false;
        }
        return true;
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        mainHandler.removeCallbacksAndMessages(null);
        fetcher.cancelAll();
        enrichmentExecutor.shutdownNow();
        creditsRepository.getAllCredits().removeObserver(creditsObserver);
    }

    // ------------------------------------------------------------------- feed

    public void loadExploreMovies(List<MovieLogWithDetails> userLogs) {
        loadExploreMovies(userLogs, false);
    }

    /**
     * Starts a brand new feed session.
     */
    public void loadExploreMovies(List<MovieLogWithDetails> userLogs, boolean forceReload) {
        if (!forceReload && roundInFlight) return;

        fetcher.cancelAll();
        fetcher.resetSession();
        requestId++;
        round = 0;
        roundInFlight = false;
        starving = false;
        planner.reset();
        feed.clear();
        usedSeedIds.clear();
        profileDirty = false;
        profile = TasteProfile.build(userLogs, latestCredits, random);

        isLoading.setValue(true);
        viewState.setValue(ExploreViewState.LOADING);
        startRound(true);
    }

    /**
     * Called when the user nears the end of the feed.
     */
    public void loadNextPage(List<MovieLogWithDetails> userLogs) {
        if (userLogs != null && profileDirty && !profileRebuildInFlight) {
            // Rebuild off the main thread so swiping stays smooth while reactions steer future pages.
            profileDirty = false;
            profileRebuildInFlight = true;
            final List<MovieLogWithDetails> logsSnapshot = new ArrayList<>(userLogs);
            final List<MovieCreditEntity> creditsSnapshot =
                    latestCredits != null ? new ArrayList<>(latestCredits) : null;
            enrichmentExecutor.execute(() -> {
                try {
                    profile = TasteProfile.build(logsSnapshot, creditsSnapshot, random);
                } finally {
                    profileRebuildInFlight = false;
                }
            });
        }

        int added = appendBatch(config.pageBatch);
        starving = added == 0;

        if (planner.remaining() < config.refillThreshold && !roundInFlight) {
            startRound(false);
        }
    }

    private void startRound(final boolean initial) {
        roundInFlight = true;
        final long id = requestId;

        List<MovieEntity> seeds = seedSampler.sampleMovieSeeds(profile, config.seedsPerRound, usedSeedIds, true);
        for (MovieEntity seed : seeds) {
            usedSeedIds.add(seed.getTmdbId());
        }

        fetcher.fetchRound(profile, seeds, round, candidates -> {
            if (id != requestId) return;
            roundInFlight = false;
            round++;
            planner.addCandidates(candidates, profile);

            if (initial) {
                appendBatch(config.initialBatch);
                if (feed.isEmpty()) {
                    // Trending alone always returns something, so empty means the network failed.
                    viewState.setValue(candidates.isEmpty() ? ExploreViewState.ERROR : ExploreViewState.EMPTY);
                }
                isLoading.setValue(false);
            } else if (starving) {
                if (appendBatch(config.pageBatch) > 0) starving = false;
            }
        });
    }

    private int appendBatch(int n) {
        List<RecommendedMovie> batch = planner.nextBatch(n, profile);
        if (!batch.isEmpty()) {
            enrichBatchRuntimes(batch);
            feed.addAll(batch);
            exploreFeed.setValue(new ArrayList<>(feed));
            viewState.setValue(ExploreViewState.CONTENT);
        }
        return batch.size();
    }

    private void enrichBatchRuntimes(List<RecommendedMovie> batch) {
        if (batch == null || batch.isEmpty()) return;

        final List<RecommendedMovie> itemsToEnrich = new ArrayList<>(batch);
        final long id = requestId;

        enrichmentExecutor.execute(() -> {
            boolean updatedAny = false;
            for (RecommendedMovie item : itemsToEnrich) {
                if (item == null || item.getMovie() == null) continue;
                TmdbMovieDto dto = item.getMovie();

                // 1. Check local Room DB cache
                MovieEntity entity = repository.getMovieByTmdbIdSync(dto.getId());
                if (entity != null) {
                    if (entity.getRuntime() > 0 && dto.getRuntime() == 0) {
                        dto.setRuntime(entity.getRuntime());
                        updatedAny = true;
                    }
                    if (entity.isTv()) {
                        dto.setMediaType("tv");
                    }
                }

                // 2. Fetch missing runtime/episodes/status/providers from TMDB API
                boolean isTv = "tv".equalsIgnoreCase(dto.getMediaType());
                boolean needsDetails = isTv
                        ? (dto.getNumberOfEpisodes() <= 0 || dto.getRuntime() <= 0 || dto.getStatus() == null || dto.getStatus().isEmpty())
                        : (dto.getRuntime() <= 0);

                if (needsDetails) {
                    try {
                        Response<TmdbMovieDto> response = (isTv
                                ? TmdbClient.getApiService().getTvDetails(dto.getId(), BuildConfig.TMDB_API_KEY)
                                : TmdbClient.getApiService().getMovieDetails(dto.getId(), BuildConfig.TMDB_API_KEY)
                        ).execute();

                        if (!response.isSuccessful() || response.body() == null) {
                            response = (isTv
                                    ? TmdbClient.getApiService().getMovieDetails(dto.getId(), BuildConfig.TMDB_API_KEY)
                                    : TmdbClient.getApiService().getTvDetails(dto.getId(), BuildConfig.TMDB_API_KEY)
                            ).execute();
                        }

                        if (response.isSuccessful() && response.body() != null) {
                            TmdbMovieDto details = response.body();
                            if (details.getRuntime() > 0 && dto.getRuntime() != details.getRuntime()) {
                                dto.setRuntime(details.getRuntime());
                                updatedAny = true;
                            }
                            if (details.getNumberOfEpisodes() > 0 && dto.getNumberOfEpisodes() != details.getNumberOfEpisodes()) {
                                dto.setNumberOfEpisodes(details.getNumberOfEpisodes());
                                updatedAny = true;
                            }
                            if (details.getStatus() != null && !details.getStatus().isEmpty() && !details.getStatus().equals(dto.getStatus())) {
                                dto.setStatus(details.getStatus());
                                updatedAny = true;
                            }

                            // Save to local Room DB
                            repository.insertMovie(toEntity(dto));
                        }
                    } catch (IOException ignored) {
                        // Skipping network error
                    }
                }

                if (dto.getWatchProviders() == null) {
                    try {
                        Response<TmdbWatchProvidersResponseDto> pResponse = (isTv
                                ? TmdbClient.getApiService().getTvWatchProviders(dto.getId(), BuildConfig.TMDB_API_KEY)
                                : TmdbClient.getApiService().getMovieWatchProviders(dto.getId(), BuildConfig.TMDB_API_KEY)
                        ).execute();

                        if (pResponse.isSuccessful() && pResponse.body() != null && pResponse.body().getResults() != null) {
                            TmdbCountryWatchProvidersDto in = pResponse.body().getResults().get("IN");
                            if (in != null) {
                                List<WatchProviderItem> providers = LocalProviderMapper.parseWatchProviders(in);
                                dto.setWatchProviders(providers);
                                if (!providers.isEmpty()) {
                                    updatedAny = true;
                                }
                            } else {
                                dto.setWatchProviders(new ArrayList<>());
                            }
                        } else {
                            dto.setWatchProviders(new ArrayList<>());
                        }
                    } catch (IOException ignored) {
                        // Skipping network error
                    }
                }
            }

            if (updatedAny) {
                mainHandler.post(() -> {
                    if (id == requestId) {
                        exploreFeed.setValue(new ArrayList<>(feed));
                    }
                });
            }
        });
    }

    // ---------------------------------------------------------------- actions

    public void toggleWatchlist(TmdbMovieDto dto, MovieLogEntity existingLog) {
        if (dto == null) return;
        repository.toggleWatchlist(toEntity(dto), existingLog);
    }

    public void saveReaction(TmdbMovieDto dto, String reaction, MovieLogEntity existingLog) {
        if (dto == null) return;
        repository.saveReaction(toEntity(dto), reaction, existingLog);
    }

    private MovieEntity toEntity(TmdbMovieDto dto) {
        String genreString = dto.getGenreIds() != null
                ? dto.getGenreIds().toString().replaceAll("[\\[\\] ]", "")
                : null;
        return new MovieEntity(
                dto.getId(),
                dto.getTitle(),
                dto.getOverview(),
                dto.getReleaseDate(),
                dto.getPosterPath(),
                dto.getBackdropPath(),
                dto.getRuntime(),
                System.currentTimeMillis(),
                genreString,
                dto.getOriginalLanguage(),
                dto.getVoteAverage(),
                "tv".equalsIgnoreCase(dto.getMediaType())
        );
    }
}