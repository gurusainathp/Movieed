package com.gurusainathp.movieed.data.repository;

import android.content.Context;

import androidx.lifecycle.LiveData;

import com.gurusainathp.movieed.BuildConfig;
import com.gurusainathp.movieed.data.local.dao.MovieCreditDao;
import com.gurusainathp.movieed.data.local.database.AppDatabase;
import com.gurusainathp.movieed.data.local.entity.MovieCreditEntity;
import com.gurusainathp.movieed.data.local.entity.MovieLogWithDetails;
import com.gurusainathp.movieed.data.remote.api.TmdbClient;
import com.gurusainathp.movieed.data.remote.dto.TmdbCastDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbCreditsResponseDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbCrewDto;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Response;

/**
 * Downloads each movie's/series' credits exactly once and keeps them in Room.
 * Shared by the Profile screen (favourite people) and the recommender (people affinities).
 */
public class CreditsRepository {

    private static final int MAX_CAST = 10;

    private static volatile CreditsRepository INSTANCE;

    public static CreditsRepository getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (CreditsRepository.class) {
                if (INSTANCE == null) {
                    INSTANCE = new CreditsRepository(context.getApplicationContext());
                }
            }
        }
        return INSTANCE;
    }

    private final MovieCreditDao dao;
    private final LiveData<List<MovieCreditEntity>> allCredits;
    private final ExecutorService executor = Executors.newFixedThreadPool(3);
    private final Set<Integer> inFlight = Collections.synchronizedSet(new HashSet<Integer>());

    private CreditsRepository(Context appContext) {
        dao = AppDatabase.getInstance(appContext).movieCreditDao();
        allCredits = dao.observeAllCredits();
    }

    public LiveData<List<MovieCreditEntity>> getAllCredits() {
        return allCredits;
    }

    /**
     * Fetches and stores credits for one title unless they are already stored.
     */
    public void ensureCredits(final int movieId, final boolean isTv) {
        if (!inFlight.add(movieId)) return;
        executor.execute(() -> fetchAndStore(movieId, isTv));
    }

    /**
     * Fetches credits for every rated title that doesn't have them yet. Safe to call often.
     */
    public void backfill(final List<MovieLogWithDetails> logs) {
        if (logs == null || logs.isEmpty()) return;

        // Snapshot on the caller's thread; the list may change afterwards.
        final List<int[]> wanted = new ArrayList<>();   // {movieId, isTv}
        for (MovieLogWithDetails item : logs) {
            if (item == null || item.log == null || item.movie == null) continue;
            String reaction = item.log.getReaction();
            if (reaction == null || reaction.isEmpty()) continue;
            wanted.add(new int[]{(int) item.log.getMovieId(), item.movie.isTv() ? 1 : 0});
        }
        if (wanted.isEmpty()) return;

        executor.execute(() -> {
            Set<Integer> fetched = new HashSet<>(dao.getFetchedMovieIds());
            for (int[] w : wanted) {
                if (!fetched.contains(w[0])) {
                    ensureCredits(w[0], w[1] == 1);
                }
            }
        });
    }

    private void fetchAndStore(int movieId, boolean isTv) {
        try {
            if (dao.countFetched(movieId) > 0) return;

            Response<TmdbCreditsResponseDto> response = (isTv
                    ? TmdbClient.getApiService().getTvCredits(movieId, BuildConfig.TMDB_API_KEY)
                    : TmdbClient.getApiService().getMovieCredits(movieId, BuildConfig.TMDB_API_KEY)
            ).execute();

            if (response.isSuccessful() && response.body() != null) {
                dao.saveCredits(movieId, toEntities(movieId, response.body()));
            } else if (response.code() == 404) {
                dao.saveCredits(movieId, new ArrayList<MovieCreditEntity>());   // nothing to find; don't retry forever
            }
            // Other errors (rate limit, server): leave unmarked so the next backfill retries.
        } catch (IOException ignored) {
            // Offline: retried on the next backfill.
        } finally {
            inFlight.remove(movieId);
        }
    }

    private List<MovieCreditEntity> toEntities(int movieId, TmdbCreditsResponseDto body) {
        List<MovieCreditEntity> out = new ArrayList<>();

        if (body.getCast() != null) {
            int order = 0;
            for (TmdbCastDto cast : body.getCast()) {
                if (order >= MAX_CAST) break;
                if (cast != null && cast.getName() != null) {
                    String role = cast.getGender() == 1
                            ? MovieCreditEntity.ROLE_ACTRESS : MovieCreditEntity.ROLE_ACTOR;
                    out.add(new MovieCreditEntity(movieId, cast.getId(), role, cast.getName(),
                            order, cast.getGender(), cast.getProfilePath()));
                }
                order++;
            }
        }

        if (body.getCrew() != null) {
            for (TmdbCrewDto crew : body.getCrew()) {
                if (crew == null || crew.getJob() == null || crew.getName() == null) continue;
                String job = crew.getJob().trim().toLowerCase();
                String role = null;
                if ("director".equals(job)) {
                    role = MovieCreditEntity.ROLE_DIRECTOR;
                } else if ("original music composer".equals(job) || "composer".equals(job) || "music".equals(job)) {
                    role = MovieCreditEntity.ROLE_COMPOSER;
                }
                if (role != null) {
                    out.add(new MovieCreditEntity(movieId, crew.getId(), role, crew.getName(),
                            0, crew.getGender(), crew.getProfilePath()));
                }
            }
        }
        return out;
    }
}