package com.gurusainathp.movieed.data.repository;

import android.app.Application;

import androidx.lifecycle.LiveData;

import com.gurusainathp.movieed.BuildConfig;
import com.gurusainathp.movieed.data.local.dao.MovieDao;
import com.gurusainathp.movieed.data.local.dao.MovieLogDao;
import com.gurusainathp.movieed.data.local.database.AppDatabase;
import com.gurusainathp.movieed.data.local.entity.MovieEntity;
import com.gurusainathp.movieed.data.local.entity.MovieLogEntity;
import com.gurusainathp.movieed.data.local.entity.MovieLogWithDetails;
import com.gurusainathp.movieed.data.remote.api.TmdbClient;
import com.gurusainathp.movieed.data.remote.dto.TmdbCountryWatchProvidersDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbMovieDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbWatchProvidersResponseDto;
import com.gurusainathp.movieed.domain.AppPreloader;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Response;

public class MovieRepository {

    private final MovieDao movieDao;
    private final MovieLogDao movieLogDao;
    private final CreditsRepository creditsRepository;
    private final LiveData<List<MovieEntity>> allMovies;
    private final LiveData<List<MovieLogEntity>> allLogs;
    private final LiveData<List<MovieLogWithDetails>> allLogsWithDetails;
    private final ExecutorService executor;
    private final Set<Integer> inFlightRuntimes = Collections.synchronizedSet(new HashSet<>());
    private final Set<Integer> inFlightProviders = Collections.synchronizedSet(new HashSet<>());

    public MovieRepository(Application application) {
        AppDatabase database = AppDatabase.getInstance(application);
        movieDao = database.movieDao();
        movieLogDao = database.movieLogDao();
        creditsRepository = CreditsRepository.getInstance(application);
        allMovies = movieDao.getAllMovies();
        allLogs = movieLogDao.getAllLogs();
        allLogsWithDetails = movieLogDao.getAllLogsWithDetails();
        executor = Executors.newSingleThreadExecutor();
    }

    public LiveData<List<MovieEntity>> getAllMovies() {
        return allMovies;
    }

    public LiveData<List<MovieLogEntity>> getAllLogs() {
        return allLogs;
    }

    public LiveData<List<MovieLogWithDetails>> getAllLogsWithDetails() {
        return allLogsWithDetails;
    }

    public LiveData<Long> getFirstLogTimestamp() {
        return movieLogDao.getFirstLogTimestamp();
    }

    public LiveData<MovieEntity> getMovieByTmdbId(int tmdbId) {
        return movieDao.getMovieByTmdbId(tmdbId);
    }

    public MovieEntity getMovieByTmdbIdSync(int tmdbId) {
        return movieDao.getMovieByTmdbIdSync(tmdbId);
    }

    public LiveData<List<MovieLogEntity>> getLogsForMovie(long movieId) {
        return movieLogDao.getLogsForMovie(movieId);
    }

    public void toggleWatchlist(MovieEntity movie, MovieLogEntity existingLog) {
        executor.execute(() -> {
            movieDao.upsert(movie);
            long now = System.currentTimeMillis();
            if (existingLog != null) {
                existingLog.setWatchlist(!existingLog.isWatchlist());
                existingLog.setUpdatedAt(now);

                if (existingLog.getReaction() == null && !existingLog.isWatchlist()) {
                    movieLogDao.delete(existingLog);
                } else {
                    movieLogDao.update(existingLog);
                }
            } else {
                MovieLogEntity newLog = new MovieLogEntity(
                        movie.getTmdbId(),
                        null,
                        true,
                        now,
                        now
                );
                movieLogDao.insert(newLog);
            }
        });
    }

    public void saveReaction(MovieEntity movie, String reaction, MovieLogEntity existingLog) {
        executor.execute(() -> {
            movieDao.upsert(movie);
            long now = System.currentTimeMillis();
            if (existingLog != null) {
                if (existingLog.isWatchlist() && existingLog.getReaction() == null && reaction != null) {
                    existingLog.setWatchlist(false);
                }
                existingLog.setReaction(reaction);
                existingLog.setUpdatedAt(now);

                if (existingLog.getReaction() == null && !existingLog.isWatchlist()) {
                    movieLogDao.delete(existingLog);
                } else {
                    movieLogDao.update(existingLog);
                }
            } else {
                if (reaction != null) {
                    MovieLogEntity newLog = new MovieLogEntity(
                            movie.getTmdbId(),
                            reaction,
                            false,
                            now,
                            now
                    );
                    movieLogDao.insert(newLog);
                }
            }

            // Store this title's cast/crew once, so Profile and the recommender can use it.
            if (reaction != null) {
                creditsRepository.ensureCredits(movie.getTmdbId(), movie.isTv());
            }
        });
    }

    public void insertMovie(MovieEntity movie) {
        executor.execute(() -> movieDao.upsert(movie));
    }

    public void updateMovie(MovieEntity movie) {
        executor.execute(() -> movieDao.update(movie));
    }

    public void deleteMovie(MovieEntity movie) {
        executor.execute(() -> movieDao.delete(movie));
    }

    public void insertLog(MovieLogEntity log) {
        executor.execute(() -> movieLogDao.insert(log));
    }

    public void updateLog(MovieLogEntity log) {
        executor.execute(() -> movieLogDao.update(log));
    }

    public void deleteLog(MovieLogEntity log) {
        executor.execute(() -> movieLogDao.delete(log));
    }

    public void backfillRuntimes(final List<MovieLogWithDetails> logs) {
        if (logs == null || logs.isEmpty()) return;

        final List<int[]> wanted = new ArrayList<>();
        for (MovieLogWithDetails item : logs) {
            if (item == null || item.log == null) continue;
            long movieId = item.log.getMovieId();
            if (item.movie == null || item.movie.getRuntime() <= 0) {
                boolean isTv = item.movie != null && item.movie.isTv();
                wanted.add(new int[]{(int) movieId, isTv ? 1 : 0});
            }
        }
        if (wanted.isEmpty()) return;

        executor.execute(() -> {
            for (int[] w : wanted) {
                int movieId = w[0];
                boolean isTv = w[1] == 1;
                fetchAndStoreRuntime(movieId, isTv);
            }
        });
    }

    private void fetchAndStoreRuntime(int movieId, boolean isTv) {
        if (!inFlightRuntimes.add(movieId)) return;
        try {
            MovieEntity existing = movieDao.getMovieByTmdbIdSync(movieId);
            if (existing != null && existing.getRuntime() > 0) {
                return;
            }

            Response<TmdbMovieDto> response = (isTv
                    ? TmdbClient.getApiService().getTvDetails(movieId, BuildConfig.TMDB_API_KEY)
                    : TmdbClient.getApiService().getMovieDetails(movieId, BuildConfig.TMDB_API_KEY)
            ).execute();

            if (!response.isSuccessful() || response.body() == null) {
                response = (isTv
                        ? TmdbClient.getApiService().getMovieDetails(movieId, BuildConfig.TMDB_API_KEY)
                        : TmdbClient.getApiService().getTvDetails(movieId, BuildConfig.TMDB_API_KEY)
                ).execute();
            }

            if (response.isSuccessful() && response.body() != null) {
                TmdbMovieDto dto = response.body();
                int runtime = dto.getRuntime();
                if (runtime > 0) {
                    if (existing != null) {
                        existing.setRuntime(runtime);
                        movieDao.update(existing);
                    } else {
                        MovieEntity entity = new MovieEntity(
                                dto.getId(),
                                dto.getTitle(),
                                dto.getOverview(),
                                dto.getReleaseDate(),
                                dto.getPosterPath(),
                                dto.getBackdropPath(),
                                runtime,
                                System.currentTimeMillis(),
                                dto.getGenreIds() != null ? dto.getGenreIds().toString().replaceAll("[\\[\\] ]", "") : null,
                                dto.getOriginalLanguage(),
                                dto.getVoteAverage(),
                                isTv || "tv".equalsIgnoreCase(dto.getMediaType())
                        );
                        movieDao.upsert(entity);
                    }
                }
            }
        } catch (IOException ignored) {
            // Retry on future launch/backfill
        } finally {
            inFlightRuntimes.remove(movieId);
        }
    }

    public void updateProviderIds(int tmdbId, String providerIds) {
        executor.execute(() -> movieDao.updateProviderIds(tmdbId, providerIds));
    }

    public void backfillProviders(final List<MovieLogWithDetails> logs) {
        if (logs == null || logs.isEmpty()) return;

        final List<int[]> wanted = new ArrayList<>();
        for (MovieLogWithDetails item : logs) {
            if (item == null || item.log == null) continue;
            long movieId = item.log.getMovieId();
            if (item.movie != null && item.movie.getProviderIds() != null) {
                AppPreloader.getGlobalMovieProvidersCache().put(movieId, item.movie.getProviderIdSet());
            } else {
                boolean isTv = item.movie != null && item.movie.isTv();
                wanted.add(new int[]{(int) movieId, isTv ? 1 : 0});
            }
        }
        if (wanted.isEmpty()) return;

        executor.execute(() -> {
            for (int[] w : wanted) {
                int movieId = w[0];
                boolean isTv = w[1] == 1;
                fetchAndStoreProviders(movieId, isTv);
            }
        });
    }

    private void fetchAndStoreProviders(int movieId, boolean isTv) {
        if (!inFlightProviders.add(movieId)) return;
        try {
            Response<TmdbWatchProvidersResponseDto> response = (isTv
                    ? TmdbClient.getApiService().getTvWatchProviders(movieId, BuildConfig.TMDB_API_KEY)
                    : TmdbClient.getApiService().getMovieWatchProviders(movieId, BuildConfig.TMDB_API_KEY)
            ).execute();

            if (response.isSuccessful() && response.body() != null && response.body().getResults() != null) {
                TmdbCountryWatchProvidersDto in = response.body().getResults().get("IN");
                if (in != null) {
                    Set<Integer> providerIds = new HashSet<>();
                    AppPreloader.addProvidersToSet(in.getFlatrate(), providerIds);
                    AppPreloader.addProvidersToSet(in.getRent(), providerIds);
                    AppPreloader.addProvidersToSet(in.getBuy(), providerIds);

                    AppPreloader.getGlobalMovieProvidersCache().put((long) movieId, providerIds);
                    if (!providerIds.isEmpty()) {
                        String csv = providerIds.toString().replaceAll("[\\[\\] ]", "");
                        movieDao.updateProviderIds(movieId, csv);
                    } else {
                        movieDao.updateProviderIds(movieId, "none");
                    }
                } else {
                    movieDao.updateProviderIds(movieId, "none");
                }
            }
        } catch (IOException ignored) {
            // Retry on future launch
        } finally {
            inFlightProviders.remove(movieId);
        }
    }
}