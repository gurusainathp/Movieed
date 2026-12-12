package com.gurusainathp.movieed.domain.recommendation;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.gurusainathp.movieed.BuildConfig;
import com.gurusainathp.movieed.data.local.entity.MovieEntity;
import com.gurusainathp.movieed.data.remote.api.TmdbApiService;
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
 * <p>
 * Every lane can return movies or series: about {@code seriesShare} of the lane calls are made
 * against the TV endpoints. Each result is stamped with its media type because TMDB's discover
 * endpoints don't include it.
 */
public class CandidateFetcher {

    public interface RoundListener {
        void onRoundComplete(List<RecommendedMovie> candidates);
    }

    private interface ResultHandler {
        void handle(Round round, List<TmdbMovieDto> results);
    }

    private static final long ROUND_TIMEOUT_MS = 10000L;
    private static final String KEY = BuildConfig.TMDB_API_KEY;

    private static final int ROLE_CAST = 0;
    private static final int ROLE_DIRECTOR = 1;
    private static final int ROLE_COMPOSER = 2;
    private static final int MAX_MOVIES_PER_PERSON = 4;

    private final Random random;
    private final CandidateScorer scorer;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<Call<?>> inFlight = Collections.synchronizedSet(new HashSet<Call<?>>());

    /**
     * People already used in this feed session, so each round shows different ones.
     */
    private final Set<Integer> usedPeople = new HashSet<>();

    public CandidateFetcher(Random random, CandidateScorer scorer) {
        this.random = random != null ? random : new Random();
        this.scorer = scorer;
    }

    /**
     * Call when a brand new feed session starts.
     */
    public void resetSession() {
        usedPeople.clear();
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

        // PERSONAL: recommendations for each seed movie/series (aggregated when the round finishes)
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
        // PEOPLE (movies only): one director, one actor, one actress, sometimes a composer
        for (Map.Entry<Integer, Integer> person : pickPeople(profile).entrySet()) {
            Job personJob = personJob(person.getKey(), person.getValue(), round, profile);
            if (personJob != null) jobs.add(personJob);
        }
        // WILDCARD: a genre the user hasn't explored yet
        Integer wildcard = profile.pickWildcardGenre();
        if (wildcard != null) {
            jobs.add(wildcardJob(wildcard, round));
        }
        jobs.add(classicJob(profile, round));
        jobs.add(gemJob(profile, round));
        jobs.add(trendingJob());
        jobs.add(trendingSeriesJob());

        r.pending = jobs.size();
        handler.postDelayed(r.timeout, ROUND_TIMEOUT_MS);
        for (Job job : jobs) {
            enqueue(r, job);
        }
    }

    // ------------------------------------------------------------------- jobs

    private Job seedJob(final MovieEntity seed) {
        Call<TmdbMovieResponseDto> call = seed.isTv()
                ? api().getTvRecommendations(seed.getTmdbId(), KEY)
                : api().getMovieRecommendations(seed.getTmdbId(), KEY);
        final String type = seed.isTv() ? "tv" : "movie";
        return new Job(call, (round, results) -> {
            List<TmdbMovieDto> items = new ArrayList<>();
            for (TmdbMovieDto d : results) {
                if (d == null) continue;
                d.setMediaType(type);
                items.add(d);
                if (items.size() >= 5) break;
            }
            round.seedResults.put(seed, items);
        });
    }

    private Job genreJob(int genreId, int round) {
        Integer tvGenre = Genres.toTvGenre(genreId);
        boolean tv = tvGenre != null && pickSeries();
        boolean byRating = random.nextBoolean();
        String sort = byRating ? "vote_average.desc" : "popularity.desc";

        Call<TmdbMovieResponseDto> call;
        if (tv) {
            call = api().discoverTv(KEY, sort, 6.8f, byRating ? 200 : 100,
                    String.valueOf(tvGenre), null, null, randomPage(round, 3));
        } else {
            call = api().discoverMovies(KEY, sort, 6.5f, byRating ? 500 : 200,
                    String.valueOf(genreId), null, null, false, randomPage(round, 3));
        }
        String reason = "Top " + Genres.name(genreId) + (tv ? " series" : "") + " picks for you";
        return new Job(call, laneHandler(Category.GENRE, reason, 0, tv));
    }

    private Job languageJob(String lang, int round, TasteProfile profile) {
        boolean tv = pickSeries();
        Integer genre = random.nextFloat() < 0.4f ? firstOrNull(profile.sampleGenres(1)) : null;

        String genreParam = null;
        if (genre != null) {
            if (tv) {
                Integer tvGenre = Genres.toTvGenre(genre);
                if (tvGenre != null) {
                    genreParam = String.valueOf(tvGenre);
                } else {
                    genre = null;   // no TV equivalent: use the language alone
                }
            } else {
                genreParam = String.valueOf(genre);
            }
        }

        String langName = Genres.languageName(lang);
        String reason = "Top " + langName + (genre != null ? " " + Genres.name(genre) : "")
                + (tv ? " series" : "") + " picks";

        boolean byRating = random.nextBoolean();
        String sort = byRating ? "vote_average.desc" : "popularity.desc";
        int minCount = byRating ? 200 : 100;   // regional cinema has fewer votes

        Call<TmdbMovieResponseDto> call = tv
                ? api().discoverTv(KEY, sort, 6.5f, minCount / 2, genreParam, lang, null, randomPage(round, 3))
                : api().discoverMovies(KEY, sort, 6.5f, minCount, genreParam, lang, null, false, randomPage(round, 3));
        return new Job(call, laneHandler(Category.LANGUAGE, reason, 0, tv));
    }

    // ---- people lane (movies only: discover/tv has no person filter) ----

    /**
     * One slot per role so directors and actresses are never outvoted by actors.
     */
    private Map<Integer, Integer> pickPeople(TasteProfile profile) {
        Map<Integer, Integer> picked = new LinkedHashMap<>();
        if (random.nextFloat() < 0.5f) {
            pickFromGroup(picked, profile.directorIds, ROLE_DIRECTOR, 0.15f, 1, profile);
        }
        if (random.nextFloat() < 0.6f) {
            pickFromGroup(picked, profile.actorIds, ROLE_CAST, 0.30f, 2, profile);
        }
        if (random.nextFloat() < 0.6f) {
            pickFromGroup(picked, profile.actressIds, ROLE_CAST, 0.30f, 2, profile);
        }
        if (random.nextFloat() < 0.25f) {
            pickFromGroup(picked, profile.composerIds, ROLE_COMPOSER, 0.30f, 2, profile);
        }
        return picked;
    }

    private void pickFromGroup(Map<Integer, Integer> out, Set<Integer> group, int role,
                               float minAffinity, int minMovies, TasteProfile profile) {
        List<Integer> chosen = profile.samplePeople(group, 1, minAffinity, minMovies, usedPeople);
        if (chosen.isEmpty()) {
            usedPeople.removeAll(group);
            chosen = profile.samplePeople(group, 1, minAffinity, minMovies, usedPeople);
            if (chosen.isEmpty()) {
                chosen = profile.samplePeople(group, 1, minAffinity, minMovies, null);
            }
        }
        for (int id : chosen) {
            if (!out.containsKey(id)) {
                out.put(id, role);
                usedPeople.add(id);
            }
        }
    }

    private Job personJob(final int personId, int role, int round, final TasteProfile profile) {
        final String name = profile.personNames.get(String.valueOf(personId));
        Float affinityObj = profile.personAffinity.get(personId);
        if (name == null || affinityObj == null) return null;

        final float affinity = affinityObj;
        final String photo = profile.personProfilePaths.get(personId);
        final String reason = role == ROLE_DIRECTOR ? "More from director " + name
                : role == ROLE_COMPOSER ? "Music by " + name
                : "Because you love " + name;

        boolean byRating = random.nextBoolean();
        String sort = byRating ? "vote_average.desc" : "popularity.desc";
        int minCount = byRating ? 300 : 100;
        Call<TmdbMovieResponseDto> call = api().discoverMoviesByPerson(
                KEY, String.valueOf(personId), sort, minCount, false, randomPage(round, 2));

        return new Job(call, (r, results) -> {
            List<RecommendedMovie> mine = new ArrayList<>();
            for (TmdbMovieDto d : results) {
                if (d == null) continue;
                d.setMediaType("movie");
                mine.add(scorer.scorePerson(d, r.profile, personId, name, photo, affinity, reason));
            }
            // Cap per person so one actor can't flood the feed.
            Collections.sort(mine, (a, b) -> Float.compare(b.getScore(), a.getScore()));
            r.out.addAll(mine.subList(0, Math.min(MAX_MOVIES_PER_PERSON, mine.size())));
        });
    }

    private Job wildcardJob(int genreId, int round) {
        Integer tvGenre = Genres.toTvGenre(genreId);
        boolean tv = tvGenre != null && pickSeries();

        Call<TmdbMovieResponseDto> call = tv
                ? api().discoverTv(KEY, "vote_average.desc", 7.2f, 300,
                String.valueOf(tvGenre), null, null, randomPage(round, 3))
                : api().discoverMovies(KEY, "vote_average.desc", 7.0f, 1000,
                String.valueOf(genreId), null, null, false, randomPage(round, 3));
        String reason = "Branch out: " + Genres.name(genreId) + (tv ? " series" : "");
        return new Job(call, laneHandler(Category.WILDCARD, reason, 0, tv));
    }

    private Job classicJob(TasteProfile profile, int round) {
        if (pickSeries()) {
            Call<TmdbMovieResponseDto> call = api().getTopRatedTv(KEY, randomPage(round, 4));
            return new Job(call, laneHandler(Category.CLASSIC, "Hall of Fame series", 0, true));
        }

        String[] cutoffs = {"1999-12-31", "2009-12-31", "2015-12-31"};
        String cutoff = cutoffs[random.nextInt(cutoffs.length)];

        Integer genre = random.nextFloat() < 0.5f ? firstOrNull(profile.sampleGenres(1)) : null;
        boolean withGenre = genre != null;
        String genreParam = withGenre ? String.valueOf(genre) : null;
        float minVote = withGenre ? 7.3f : 7.8f;
        int minCount = withGenre ? 800 : 1000;
        String reason = withGenre ? "Hall of Fame " + Genres.name(genre) : "Hall of Fame classic";

        Call<TmdbMovieResponseDto> call = api().discoverMovies(
                KEY, "vote_average.desc", minVote, minCount,
                genreParam, null, cutoff, false, randomPage(round, 4));
        return new Job(call, laneHandler(Category.CLASSIC, reason, 0, false));
    }

    /**
     * Well rated but not mainstream: high rating, vote count capped client-side.
     */
    private Job gemJob(TasteProfile profile, int round) {
        boolean tv = pickSeries();
        Integer genre = random.nextFloat() < 0.7f ? firstOrNull(profile.sampleGenres(1)) : null;

        String genreParam = null;
        if (genre != null) {
            if (tv) {
                Integer tvGenre = Genres.toTvGenre(genre);
                if (tvGenre != null) genreParam = String.valueOf(tvGenre);
            } else {
                genreParam = String.valueOf(genre);
            }
        }
        List<String> lang = random.nextFloat() < 0.35f ? profile.sampleLanguages(1) : new ArrayList<String>();
        String langParam = lang.isEmpty() ? null : lang.get(0);
        int page = randomPage(round, 4) + 1;

        Call<TmdbMovieResponseDto> call = tv
                ? api().discoverTv(KEY, "vote_average.desc", 7.5f, 100, genreParam, langParam, null, page)
                : api().discoverMovies(KEY, "vote_average.desc", 7.2f, 250, genreParam, langParam, null, false, page);
        return new Job(call, laneHandler(Category.GEM, tv ? "Hidden gem series" : "Hidden gem", tv ? 1500 : 2500, tv));
    }

    private Job trendingJob() {
        Call<TmdbMovieResponseDto> call = api().getTrendingMovies(KEY);
        return new Job(call, laneHandler(Category.TRENDING, "Trending right now", 0, false));
    }

    private Job trendingSeriesJob() {
        Call<TmdbMovieResponseDto> call = api().getTrendingTv(KEY);
        return new Job(call, laneHandler(Category.TRENDING, "Trending series", 0, true));
    }

    // ---------------------------------------------------------------- helpers

    private TmdbApiService api() {
        return TmdbClient.getApiService();
    }

    private boolean pickSeries() {
        return random.nextFloat() < scorer.getConfig().seriesShare;
    }

    private static Integer firstOrNull(List<Integer> list) {
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * Stamps the media type and scores every title of the response for a lane. maxVotes > 0 drops over-popular titles.
     */
    private ResultHandler laneHandler(final Category category, final String reason,
                                      final int maxVotes, final boolean tv) {
        final String type = tv ? "tv" : "movie";
        return (round, results) -> {
            for (TmdbMovieDto d : results) {
                if (d == null) continue;
                d.setMediaType(type);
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