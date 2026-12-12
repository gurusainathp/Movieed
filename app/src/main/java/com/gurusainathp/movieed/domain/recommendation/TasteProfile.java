package com.gurusainathp.movieed.domain.recommendation;

import com.gurusainathp.movieed.data.local.entity.MovieCreditEntity;
import com.gurusainathp.movieed.data.local.entity.MovieEntity;
import com.gurusainathp.movieed.data.local.entity.MovieLogWithDetails;
import com.gurusainathp.movieed.domain.model.Reaction;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * What we know about the user's taste.
 * <p>
 * Affinities are in [-1, 1]: the (recency-weighted) average reaction to movies with that
 * attribute, shrunk toward 0 when there is little evidence (sum / (n + SHRINKAGE)).
 * One love in a genre -> 0.33, five loves -> 0.71, so a single movie can't define taste.
 */
public class TasteProfile {

    public static final double DEFAULT_HALF_LIFE_DAYS = 365.0;
    private static final float SHRINKAGE = 2f;
    private static final float MIN_RECENCY = 0.25f;   // old tastes fade but never vanish
    private static final float AVOID_THRESHOLD = -0.35f;

    // ---- What the user has logged ----
    public final Set<Long> loggedMovieIds = new HashSet<>();
    public final Set<Long> avoidedMovieIds = new HashSet<>();
    public final List<MovieEntity> lovedMovies = new ArrayList<>();
    public final List<MovieEntity> likedMovies = new ArrayList<>();
    public final List<MovieEntity> positiveSeeds = new ArrayList<>();
    public final Set<Integer> lovedIds = new HashSet<>();
    /**
     * tmdbId -> seed strength (love 1.0, like 0.5, times recency).
     */
    public final Map<Integer, Float> seedWeights = new HashMap<>();

    // ---- Affinities (-1..1) ----
    public final Map<Integer, Float> genreAffinities = new HashMap<>();
    public final Map<String, Float> languageAffinities = new HashMap<>();
    public final Map<String, Float> decadeAffinities = new HashMap<>();
    /**
     * How many rated movies the user has in each genre (for the wildcard lane).
     */
    public final Map<Integer, Integer> genreExposure = new HashMap<>();

    public final Set<Integer> avoidedGenreIds = new HashSet<>();
    public final Set<String> avoidedLanguages = new HashSet<>();

    // ---- People (filled only when credits are passed to build) ----
    public final Map<Integer, Float> directorAffinities = new HashMap<>();
    public final Map<Integer, Float> personAffinity = new HashMap<>();
    public final Map<String, String> personNames = new HashMap<>();       // key = String.valueOf(personId)
    public final Map<Integer, String> personProfilePaths = new HashMap<>();
    public final Map<Integer, Integer> personMovieCount = new HashMap<>();
    public final Set<Integer> directorIds = new HashSet<>();
    public final Set<Integer> actorIds = new HashSet<>();
    public final Set<Integer> actressIds = new HashSet<>();
    public final Set<Integer> composerIds = new HashSet<>();

    private final Random random;

    public TasteProfile() {
        this(new Random());
    }

    public TasteProfile(Random random) {
        this.random = random != null ? random : new Random();
    }

    // ------------------------------------------------------------------ build

    public static TasteProfile build(List<MovieLogWithDetails> logs) {
        return build(logs, System.currentTimeMillis(), DEFAULT_HALF_LIFE_DAYS, new Random());
    }

    public static TasteProfile build(List<MovieLogWithDetails> logs, Random random) {
        return build(logs, System.currentTimeMillis(), DEFAULT_HALF_LIFE_DAYS, random);
    }

    /**
     * Builds the profile including people affinities (actors, directors, composers).
     */
    public static TasteProfile build(List<MovieLogWithDetails> logs, List<MovieCreditEntity> credits, Random random) {
        return build(logs, credits, System.currentTimeMillis(), DEFAULT_HALF_LIFE_DAYS, random);
    }

    public static TasteProfile build(List<MovieLogWithDetails> logs, long nowMs, double halfLifeDays, Random random) {
        return build(logs, null, nowMs, halfLifeDays, random);
    }

    public static TasteProfile build(List<MovieLogWithDetails> logs, List<MovieCreditEntity> credits,
                                     long nowMs, double halfLifeDays, Random random) {
        TasteProfile profile = new TasteProfile(random);
        if (logs == null) return profile;

        Map<Long, Float> movieWeights = new HashMap<>();   // movieId -> signed, recency-weighted reaction
        Map<Integer, Acc> genres = new HashMap<>();
        Map<String, Acc> languages = new HashMap<>();
        Map<String, Acc> decades = new HashMap<>();

        for (MovieLogWithDetails item : logs) {
            if (item == null || item.log == null) continue;
            long movieId = item.log.getMovieId();
            profile.loggedMovieIds.add(movieId);

            Reaction reaction = Reaction.fromRawString(item.log.getReaction());
            if (reaction == null) continue;   // watchlist-only entry, no opinion yet

            if (reaction == Reaction.DISLIKE || reaction == Reaction.HATE) {
                profile.avoidedMovieIds.add(movieId);
            }

            MovieEntity movie = item.movie;
            if (movie == null) continue;

            long ts = item.log.getUpdatedAt() > 0 ? item.log.getUpdatedAt() : item.log.getCreatedAt();
            float recency = recencyFactor(ts, nowMs, halfLifeDays);
            float weight = signalFor(reaction) * recency;
            movieWeights.put(movieId, weight);

            if (reaction == Reaction.LOVE) {
                profile.lovedMovies.add(movie);
                profile.positiveSeeds.add(movie);
                profile.lovedIds.add(movie.getTmdbId());
                profile.seedWeights.put(movie.getTmdbId(), 1.0f * recency);
            } else if (reaction == Reaction.LIKE) {
                profile.likedMovies.add(movie);
                profile.positiveSeeds.add(movie);
                profile.seedWeights.put(movie.getTmdbId(), 0.5f * recency);
            }

            // UMM has signal 0: it still counts as evidence, which dilutes (cools) affinities.
            for (int genreId : Genres.toMovieGenres(parseGenreIds(movie.getGenreIds()), movie.isTv())) {
                acc(genres, genreId).add(weight);
                Integer exposure = profile.genreExposure.get(genreId);
                profile.genreExposure.put(genreId, exposure != null ? exposure + 1 : 1);
            }

            String lang = movie.getOriginalLanguage();
            if (lang != null && !lang.trim().isEmpty()) {
                acc(languages, lang.trim().toLowerCase()).add(weight);
            }

            String decade = decadeKey(movie.getReleaseDate());
            if (decade != null) {
                acc(decades, decade).add(weight);
            }
        }

        for (Map.Entry<Integer, Acc> e : genres.entrySet()) {
            float affinity = e.getValue().affinity();
            profile.genreAffinities.put(e.getKey(), affinity);
            if (affinity <= AVOID_THRESHOLD && e.getValue().n >= 2)
                profile.avoidedGenreIds.add(e.getKey());
        }
        for (Map.Entry<String, Acc> e : languages.entrySet()) {
            float affinity = e.getValue().affinity();
            profile.languageAffinities.put(e.getKey(), affinity);
            if (affinity <= AVOID_THRESHOLD && e.getValue().n >= 2)
                profile.avoidedLanguages.add(e.getKey());
        }
        for (Map.Entry<String, Acc> e : decades.entrySet()) {
            profile.decadeAffinities.put(e.getKey(), e.getValue().affinity());
        }
        if (credits != null) {
            profile.applyPeopleAffinities(credits, movieWeights);
        }
        return profile;
    }

    /**
     * LOVE=1, LIKE=0.5, UMM=0, DISLIKE=-0.5, HATE=-1 (derived from Reaction weights).
     */
    private static float signalFor(Reaction reaction) {
        return Math.max(-1f, Math.min(1f, reaction.getWeight() / 3f));
    }

    private static float recencyFactor(long timestampMs, long nowMs, double halfLifeDays) {
        long ageMs = Math.max(0L, nowMs - timestampMs);
        double halfLifeMs = halfLifeDays * 24.0 * 60.0 * 60.0 * 1000.0;
        float f = (float) Math.pow(0.5, ageMs / halfLifeMs);
        return Math.max(MIN_RECENCY, f);
    }

    private static <K> Acc acc(Map<K, Acc> map, K key) {
        Acc a = map.get(key);
        if (a == null) {
            a = new Acc();
            map.put(key, a);
        }
        return a;
    }

    private static class Acc {
        float sum;
        int n;

        void add(float w) {
            sum += w;
            n++;
        }

        float affinity() {
            return sum / (n + SHRINKAGE);
        }
    }

    // ---------------------------------------------------------------- helpers

    public static List<Integer> parseGenreIds(String csv) {
        List<Integer> ids = new ArrayList<>();
        if (csv == null || csv.trim().isEmpty()) return ids;
        for (String part : csv.split(",")) {
            try {
                ids.add(Integer.parseInt(part.trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        return ids;
    }

    /**
     * "2014-11-05" -> "2010s", or null.
     */
    public static String decadeKey(String releaseDate) {
        if (releaseDate == null || releaseDate.length() < 4) return null;
        try {
            int year = Integer.parseInt(releaseDate.substring(0, 4));
            return (year / 10 * 10) + "s";
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public float genreAffinity(int genreId) {
        Float v = genreAffinities.get(genreId);
        return v != null ? v : 0f;
    }

    public float languageAffinity(String lang) {
        if (lang == null) return 0f;
        Float v = languageAffinities.get(lang.toLowerCase());
        return v != null ? v : 0f;
    }

    public float decadeAffinity(String decade) {
        if (decade == null) return 0f;
        Float v = decadeAffinities.get(decade);
        return v != null ? v : 0f;
    }

    // --------------------------------------------------------------- sampling

    /**
     * Genres the user likes, sampled without replacement, favouring stronger affinities.
     */
    public List<Integer> sampleGenres(int k) {
        Map<Integer, Float> weights = new HashMap<>();
        for (Map.Entry<Integer, Float> e : genreAffinities.entrySet()) {
            float a = e.getValue();
            if (a > 0.15f && !avoidedGenreIds.contains(e.getKey())) {
                float weight = (float) Math.pow(Math.max(0.1f, a), 0.6) + random.nextFloat() * 0.1f;
                weights.put(e.getKey(), weight);
            }
        }
        return weightedSample(weights, k);
    }

    /**
     * Non-English languages the user likes (English is the default pool anyway).
     */
    public List<String> sampleLanguages(int k) {
        Map<String, Float> weights = new HashMap<>();
        for (Map.Entry<String, Float> e : languageAffinities.entrySet()) {
            float a = e.getValue();
            if (a > 0.15f && !"en".equals(e.getKey()) && !avoidedLanguages.contains(e.getKey())) {
                weights.put(e.getKey(), a * a);
            }
        }
        return weightedSample(weights, k);
    }

    /**
     * A genre the user has barely tried (and hasn't disliked) - for the "branch out" lane.
     */
    public Integer pickWildcardGenre() {
        List<Integer> options = new ArrayList<>();
        for (int id : Genres.ALL) {
            if (avoidedGenreIds.contains(id)) continue;
            Integer exposure = genreExposure.get(id);
            int n = exposure != null ? exposure : 0;
            Float affinity = genreAffinities.get(id);
            if (n <= 1 && (affinity == null || affinity >= 0f)) {
                options.add(id);
            }
        }
        if (options.isEmpty()) return null;
        return options.get(random.nextInt(options.size()));
    }

    private <K> List<K> weightedSample(Map<K, Float> weights, int k) {
        List<K> keys = new ArrayList<>();
        List<Float> w = new ArrayList<>();
        for (Map.Entry<K, Float> e : weights.entrySet()) {
            keys.add(e.getKey());
            w.add(e.getValue());
        }

        List<K> picked = new ArrayList<>();
        while (picked.size() < k && !keys.isEmpty()) {
            float total = 0f;
            for (float x : w) total += x;
            float r = random.nextFloat() * total;
            float running = 0f;
            int idx = keys.size() - 1;
            for (int i = 0; i < w.size(); i++) {
                running += w.get(i);
                if (r <= running) {
                    idx = i;
                    break;
                }
            }
            picked.add(keys.remove(idx));
            w.remove(idx);
        }
        return picked;
    }

    // ----------------------------------------------------------------- people

    /**
     * Same idea as genres: signed average reaction to movies a person worked on, shrunk toward 0.
     * Evidence per credit: director 1.0, top-3 cast 1.0, cast 4-8 0.5, composer 0.5.
     */
    private void applyPeopleAffinities(List<MovieCreditEntity> credits, Map<Long, Float> movieWeights) {
        Map<Integer, PersonAcc> people = new HashMap<>();
        Set<Integer> directors = new HashSet<>();

        for (MovieCreditEntity c : credits) {
            Float weight = movieWeights.get((long) c.getMovieId());
            if (weight == null) continue;

            float evidence = evidenceFor(c);
            if (evidence <= 0f) continue;

            PersonAcc acc = people.get(c.getPersonId());
            if (acc == null) {
                acc = new PersonAcc();
                people.put(c.getPersonId(), acc);
            }
            acc.sum += weight * evidence;
            acc.evidence += evidence;
            acc.movies++;

            if (c.getName() != null) personNames.put(String.valueOf(c.getPersonId()), c.getName());
            if (c.getProfilePath() != null)
                personProfilePaths.put(c.getPersonId(), c.getProfilePath());
            switch (c.getRole()) {
                case MovieCreditEntity.ROLE_DIRECTOR:
                    directors.add(c.getPersonId());
                    directorIds.add(c.getPersonId());
                    break;
                case MovieCreditEntity.ROLE_COMPOSER:
                    composerIds.add(c.getPersonId());
                    break;
                case MovieCreditEntity.ROLE_ACTRESS:
                    actressIds.add(c.getPersonId());
                    break;
                case MovieCreditEntity.ROLE_ACTOR:
                    actorIds.add(c.getPersonId());
                    break;
                default:
                    break;
            }
        }

        for (Map.Entry<Integer, PersonAcc> e : people.entrySet()) {
            float affinity = e.getValue().sum / (e.getValue().evidence + SHRINKAGE);
            personAffinity.put(e.getKey(), affinity);
            personMovieCount.put(e.getKey(), e.getValue().movies);
            if (directors.contains(e.getKey())) directorAffinities.put(e.getKey(), affinity);
        }
    }

    private static float evidenceFor(MovieCreditEntity c) {
        switch (c.getRole()) {
            case MovieCreditEntity.ROLE_DIRECTOR:
                return 1f;
            case MovieCreditEntity.ROLE_COMPOSER:
                return 0.5f;
            case MovieCreditEntity.ROLE_ACTOR:
            case MovieCreditEntity.ROLE_ACTRESS:
                return c.getBillingOrder() < 3 ? 1f : (c.getBillingOrder() < 8 ? 0.5f : 0f);
            default:
                return 0f;
        }
    }

    /**
     * Samples people from one role group (directors, actors, actresses or composers).
     * Takes the 15 strongest eligible people, then picks among them with probability
     * proportional to affinity (linear, so the order isn't always the same).
     *
     * @param exclude people already shown this session (may be null)
     */
    public List<Integer> samplePeople(Set<Integer> group, int k, float minAffinity,
                                      int minMovies, Set<Integer> exclude) {
        List<Integer> eligible = new ArrayList<>();
        for (int id : group) {
            Float affinity = personAffinity.get(id);
            Integer movies = personMovieCount.get(id);
            if (affinity == null || movies == null) continue;
            if (affinity < minAffinity || movies < minMovies) continue;
            if (exclude != null && exclude.contains(id)) continue;
            eligible.add(id);
        }

        Collections.sort(eligible, (a, b) -> Float.compare(personAffinity.get(b), personAffinity.get(a)));
        if (eligible.size() > 15) {
            eligible = new ArrayList<>(eligible.subList(0, 15));
        }

        Map<Integer, Float> weights = new HashMap<>();
        for (int id : eligible) {
            Float affObj = personAffinity.get(id);
            float aff = affObj != null ? affObj : 0.5f;
            float weight = (float) Math.pow(Math.max(0.1f, aff), 0.6) + random.nextFloat() * 0.1f;
            weights.put(id, weight);
        }
        return weightedSample(weights, k);
    }

    private static class PersonAcc {
        float sum;
        float evidence;
        int movies;
    }

    // ------------------------------------------------------- legacy accessors

    public void addDirectorAffinity(int directorId, String name, float weight) {
        Float current = directorAffinities.get(directorId);
        directorAffinities.put(directorId, (current != null ? current : 0f) + weight);
        addPersonAffinity(directorId, name, weight);
    }

    public void addPersonAffinity(int personId, String name, float weight) {
        Float current = personAffinity.get(personId);
        personAffinity.put(personId, (current != null ? current : 0f) + weight);
        if (name != null) {
            personNames.put(String.valueOf(personId), name);
        }
    }
}