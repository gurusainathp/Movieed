package com.gurusainathp.movieed.domain.recommendation;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.gurusainathp.movieed.BuildConfig;
import com.gurusainathp.movieed.data.local.entity.MovieEntity;
import com.gurusainathp.movieed.data.remote.api.TmdbClient;
import com.gurusainathp.movieed.data.remote.dto.TmdbMovieDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbMovieResponseDto;
import com.gurusainathp.movieed.domain.model.RecommendedMovie;
import com.gurusainathp.movieed.domain.model.RecommendedMovie.Category;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Runs one "round" of parallel TMDB calls, one or more per lane, and hands back every scored
 * candidate at once. A round finishes when all calls are done or after ROUND_TIMEOUT_MS,
 * whichever comes first (late results are dropped). Callbacks arrive on the main thread.
 */
public class CandidateFetcher {

    public interface RoundListener {
        void onRoundComplete(List<RecommendedMovie> candidates);
    }

    private interface ResultHandler {
        void handle(Round round, List<TmdbMovieDto> results);
    }

    private static final long ROUND_TIMEOUT_MS = 4000L;

    private final Random random;
    private final CandidateScorer scorer;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<Call<?>> inFlight = Collections.synchronizedSet(new HashSet<Call<?>>());

    public CandidateFetcher(Random random, CandidateScorer scorer) {
        this.random = random != null ? random : new Random();
        this.scorer = scorer;
    }

    public void cancelAll() {
        handler.removeCallbacksAndMessages(null);
        synchronized (inFlight) {
            for (Call<?> call : inFlight) {
                if (call != null && !call.isCanceled()) call.cancel();
            }
            inFlight.clear();
        }
    }

    // ------------------------------------------------------------------ round

    public void fetchRound(TasteProfile profile, List<MovieEntity> seeds, int round, RoundListener listener) {
        Round r = new Round(profile, listener);
        List<Job> jobs = new ArrayList<>();

        // PERSONAL: TMDB recommendations for each seed (aggregated when the round finishes)
        for (MovieEntity seed : seeds) {
            jobs.add(seedJob(seed));
        }
        // GENRE: two genres sampled by affinity
        for (int genreId : profile.sampleGenres(2)) {
            jobs.add(genreJob(genreId, round));
        }
        // LANGUAGE: one liked non-English language (optionally combined with a genre)
        List<String> languages = profile.sampleLanguages(1);
        if (!languages.isEmpty()) {
            jobs.add(languageJob(languages.get(0), round, profile));
        }
        // WILDCARD: a genre the user hasn't explored yet
        Integer wildcard = profile.pickWildcardGenre();
        if (wildcard != null) {
            jobs.add(wildcardJob(wildcard, round));
        }
        jobs.add(classicJob(profile, round));
        jobs.add(gemJob(profile, round));
        jobs.add(trendingJob());

        r.pending = jobs.size();
        handler.postDelayed(r.timeout, ROUND_TIMEOUT_MS);
        for (Job job : jobs) {
            enqueue(r, job);
        }
    }

    // ------------------------------------------------------------------- jobs

    private Job seedJob(final MovieEntity seed) {
        Call<TmdbMovieResponseDto> call = TmdbClient.getApiService()
                .getMovieRecommendations(seed.getTmdbId(), BuildConfig.TMDB_API_KEY);
        return new Job(call, (round, results) -> {
            List<TmdbMovieDto> movies = new ArrayList<>();
            for (TmdbMovieDto d : results) {
                if (d != null && !isTv(d)) movies.add(d);
            }
            round.seedResults.put(seed, movies);
        });
    }

    private Job genreJob(int genreId, int round) {
        boolean byRating = random.nextBoolean();
        String sort = byRating ? "vote_average.desc" : "popularity.desc";
        int minCount = byRating ? 500 : 200;
        Call<TmdbMovieResponseDto> call = TmdbClient.getApiService().discoverMovies(
                BuildConfig.TMDB_API_KEY, sort, 6.5f, minCount,
                String.valueOf(genreId), null, null, false, randomPage(round, 3));
        return new Job(call, laneHandler(Category.GENRE, "Top " + Genres.name(genreId) + " picks for you", 0));
    }

    private Job languageJob(String lang, int round, TasteProfile profile) {
        List<Integer> genre = random.nextFloat() < 0.4f ? profile.sampleGenres(1) : new ArrayList<Integer>();
        String genreParam = genre.isEmpty() ? null : String.valueOf(genre.get(0));
        String langName = Genres.languageName(lang);
        String reason = genre.isEmpty()
                ? "Top " + langName + " picks for you"
                : "Top " + langName + " " + Genres.name(genre.get(0)) + " picks";

        boolean byRating = random.nextBoolean();
        String sort = byRating ? "vote_average.desc" : "popularity.desc";
        int minCount = byRating ? 200 : 100;   // regional cinema has fewer votes
        Call<TmdbMovieResponseDto> call = TmdbClient.getApiService().discoverMovies(
                BuildConfig.TMDB_API_KEY, sort, 6.5f, minCount,
                genreParam, lang, null, false, randomPage(round, 3));
        return new Job(call, laneHandler(Category.LANGUAGE, reason, 0));
    }

    private Job wildcardJob(int genreId, int round) {
        Call<TmdbMovieResponseDto> call = TmdbClient.getApiService().discoverMovies(
                BuildConfig.TMDB_API_KEY, "vote_average.desc", 7.0f, 1000,
                String.valueOf(genreId), null, null, false, randomPage(round, 3));
        return new Job(call, laneHandler(Category.WILDCARD, "Branch out: " + Genres.name(genreId), 0));
    }

    private Job classicJob(TasteProfile profile, int round) {
        String[] cutoffs = {"1999-12-31", "2009-12-31", "2015-12-31"};
        String cutoff = cutoffs[random.nextInt(cutoffs.length)];

        List<Integer> genre = random.nextFloat() < 0.5f ? profile.sampleGenres(1) : new ArrayList<Integer>();
        boolean withGenre = !genre.isEmpty();
        String genreParam = withGenre ? String.valueOf(genre.get(0)) : null;
        float minVote = withGenre ? 7.3f : 7.8f;
        int minCount = withGenre ? 800 : 1000;
        String reason = withGenre ? "Hall of Fame " + Genres.name(genre.get(0)) : "Hall of Fame classic";

        Call<TmdbMovieResponseDto> call = TmdbClient.getApiService().discoverMovies(
                BuildConfig.TMDB_API_KEY, "vote_average.desc", minVote, minCount,
                genreParam, null, cutoff, false, randomPage(round, 4));
        return new Job(call, laneHandler(Category.CLASSIC, reason, 0));
    }

    /**
     * Well rated but not mainstream: high rating, vote count capped client-side.
     */
    private Job gemJob(TasteProfile profile, int round) {
        List<Integer> genre = random.nextFloat() < 0.7f ? profile.sampleGenres(1) : new ArrayList<Integer>();
        String genreParam = genre.isEmpty() ? null : String.valueOf(genre.get(0));
        List<String> lang = random.nextFloat() < 0.35f ? profile.sampleLanguages(1) : new ArrayList<String>();
        String langParam = lang.isEmpty() ? null : lang.get(0);

        Call<TmdbMovieResponseDto> call = TmdbClient.getApiService().discoverMovies(
                BuildConfig.TMDB_API_KEY, "vote_average.desc", 7.2f, 250,
                genreParam, langParam, null, false, randomPage(round, 4) + 1);
        return new Job(call, laneHandler(Category.GEM, "Hidden gem", 2500));
    }

    private Job trendingJob() {
        Call<TmdbMovieResponseDto> call = TmdbClient.getApiService().getTrendingMovies(BuildConfig.TMDB_API_KEY);
        return new Job(call, laneHandler(Category.TRENDING, "Trending right now", 0));
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Scores every movie of the response for a lane. maxVotes > 0 drops over-popular titles.
     */
    private ResultHandler laneHandler(final Category category, final String reason, final int maxVotes) {
        return (round, results) -> {
            for (TmdbMovieDto d : results) {
                if (d == null || isTv(d)) continue;
                if (maxVotes > 0 && d.getVoteCount() > maxVotes) continue;
                round.out.add(scorer.scoreStandalone(d, round.profile, category, reason));
            }
        };
    }

    /**
     * Later rounds reach deeper pages so the feed doesn't repeat itself.
     */
    private int randomPage(int round, int basePages) {
        return 1 + random.nextInt(Math.min(12, basePages + round * 2));
    }

    private static boolean isTv(TmdbMovieDto d) {
        return "tv".equalsIgnoreCase(d.getMediaType());
    }

    private void enqueue(final Round round, final Job job) {
        inFlight.add(job.call);
        job.call.enqueue(new Callback<TmdbMovieResponseDto>() {
            @Override
            public void onResponse(@NonNull Call<TmdbMovieResponseDto> call,
                                   @NonNull Response<TmdbMovieResponseDto> response) {
                inFlight.remove(call);
                if (round.finished) return;
                try {
                    if (response.isSuccessful() && response.body() != null && response.body().getResults() != null) {
                        job.onResults.handle(round, response.body().getResults());
                    }
                } finally {
                    round.callDone();
                }
            }

            @Override
            public void onFailure(@NonNull Call<TmdbMovieResponseDto> call, @NonNull Throwable t) {
                inFlight.remove(call);
                if (call.isCanceled()) return;   // cancelled on purpose: abandon the round
                round.callDone();
            }
        });
    }

    private static class Job {
        final Call<TmdbMovieResponseDto> call;
        final ResultHandler onResults;

        Job(Call<TmdbMovieResponseDto> call, ResultHandler onResults) {
            this.call = call;
            this.onResults = onResults;
        }
    }

    private class Round {
        final TasteProfile profile;
        final RoundListener listener;
        final List<RecommendedMovie> out = new ArrayList<>();
        final Map<MovieEntity, List<TmdbMovieDto>> seedResults = new LinkedHashMap<>();
        int pending;
        boolean finished;
        final Runnable timeout = new Runnable() {
            @Override
            public void run() {
                finish();
            }
        };

        Round(TasteProfile profile, RoundListener listener) {
            this.profile = profile;
            this.listener = listener;
        }

        void callDone() {
            if (finished) return;
            if (--pending <= 0) finish();
        }

        void finish() {
            if (finished) return;
            finished = true;
            handler.removeCallbacks(timeout);
            out.addAll(scorer.aggregateMultiSeedRecommendations(seedResults, profile));
            listener.onRoundComplete(out);
        }
    }
}