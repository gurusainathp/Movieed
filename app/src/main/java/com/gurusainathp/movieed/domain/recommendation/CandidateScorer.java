package com.gurusainathp.movieed.domain.recommendation;

import com.gurusainathp.movieed.data.local.entity.MovieEntity;
import com.gurusainathp.movieed.data.remote.dto.TmdbMovieDto;
import com.gurusainathp.movieed.domain.model.RecommendedMovie;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * One scoring formula for every lane:
 * score = seedW*seed + tasteW*taste + qualityW*quality - avoidW*avoid + noise
 * Scores are compared inside a lane only; the FeedPlanner decides the mix between lanes.
 */
public class CandidateScorer {

    private final Random random;
    private final RecommendationConfig config;

    public CandidateScorer() {
        this(new Random(), new RecommendationConfig());
    }

    public CandidateScorer(Random random) {
        this(random, new RecommendationConfig());
    }

    public CandidateScorer(Random random, RecommendationConfig config) {
        this.random = random != null ? random : new Random();
        this.config = config != null ? config : new RecommendationConfig();
    }

    public RecommendationConfig getConfig() {
        return config;
    }

    // ------------------------------------------------------------ components

    /**
     * Bayesian-damped rating mapped to 0..1 (5.0 -> 0, 8.5 -> 1).
     */
    public float quality(double voteAvg, int voteCount, boolean tv) {
        double m = tv ? config.tvMinVoteThreshold : config.minVoteThreshold;
        double c = config.globalAverageVote;
        double bayes = (voteCount * voteAvg + m * c) / (voteCount + m);
        return clamp01((float) ((bayes - 5.0) / 3.5));
    }

    /**
     * -1..1: how well genres, language and decade match the user's affinities.
     */
    public float tasteMatch(TmdbMovieDto d, TasteProfile p) {
        if (d == null || p == null) return 0f;

        float genreSum = 0f;
        int n = 0;
        for (int g : Genres.toMovieGenres(d.getGenreIds(), isTv(d))) {
            genreSum += p.genreAffinity(g);
            n++;
        }
        float genre = n > 0 ? genreSum / n : 0f;
        float lang = p.languageAffinity(d.getOriginalLanguage());
        float decade = p.decadeAffinity(TasteProfile.decadeKey(d.getReleaseDate()));

        return config.genreWeight * genre + config.languageWeight * lang + config.decadeWeight * decade;
    }

    /**
     * 0..1: how strongly the user's dislikes apply to this movie.
     */
    public float avoidSignal(TmdbMovieDto d, TasteProfile p) {
        if (d == null || p == null) return 0f;
        float s = 0f;
        if (p.avoidedMovieIds.contains((long) d.getId())) s += 1f;
        for (int g : Genres.toMovieGenres(d.getGenreIds(), isTv(d))) {
            if (p.avoidedGenreIds.contains(g)) s += 0.5f;
        }
        if (d.getOriginalLanguage() != null && p.avoidedLanguages.contains(d.getOriginalLanguage().toLowerCase(Locale.US))) {
            s += 0.5f;
        }
        return Math.min(1f, s);
    }

    public float totalScore(float seedSignal, TmdbMovieDto d, TasteProfile p) {
        float taste = tasteMatch(d, p);
        float quality = quality(d.getVoteAverage(), d.getVoteCount(), isTv(d));
        float avoid = avoidSignal(d, p);
        float noise = random.nextFloat() * config.noiseMax;
        return config.seedWeight * seedSignal
                + config.tasteWeight * taste
                + config.qualityWeight * quality
                - config.avoidWeight * avoid
                + noise;
    }

    // ------------------------------------------------------------------ lanes

    /**
     * Scores a candidate from a non-seed lane (genre, language, classic, trending, ...).
     */
    public RecommendedMovie scoreStandalone(TmdbMovieDto d, TasteProfile p,
                                            RecommendedMovie.Category category, String reason) {
        List<String> reasons = new ArrayList<>();
        reasons.add(reason);
        return new RecommendedMovie(
                d,
                totalScore(0f, d, p),
                reasons,
                d.getPosterPath(),
                category,
                RecommendedMovie.SourceType.NONE,
                -1,
                null
        );
    }

    /**
     * People lane: a movie from the filmography of an actor/director the user likes.
     */
    public RecommendedMovie scorePerson(TmdbMovieDto d, TasteProfile p, int personId, String name,
                                        String profilePath, float affinity, String reason) {
        List<String> reasons = new ArrayList<>();
        reasons.add(reason);
        return new RecommendedMovie(
                d,
                totalScore(clamp01(affinity), d, p),
                reasons,
                profilePath != null ? profilePath : d.getPosterPath(),
                RecommendedMovie.Category.PEOPLE,
                RecommendedMovie.SourceType.PERSON,
                personId,
                name
        );
    }

    /**
     * "Because you loved X" lane. A movie recommended by several seeds gets a noisy-OR
     * seed signal, so overlap helps without any single seed dominating.
     */
    public List<RecommendedMovie> aggregateMultiSeedRecommendations(
            Map<MovieEntity, List<TmdbMovieDto>> seedToRecommendations,
            TasteProfile profile) {

        List<RecommendedMovie> scored = new ArrayList<>();
        if (seedToRecommendations == null || seedToRecommendations.isEmpty()) return scored;

        Map<Integer, SeedRecord> records = new LinkedHashMap<>();
        for (Map.Entry<MovieEntity, List<TmdbMovieDto>> entry : seedToRecommendations.entrySet()) {
            List<TmdbMovieDto> candidates = entry.getValue();
            if (candidates == null) continue;
            for (int rank = 0; rank < candidates.size(); rank++) {
                TmdbMovieDto dto = candidates.get(rank);
                if (dto == null) continue;
                if (profile != null && profile.loggedMovieIds.contains((long) dto.getId()))
                    continue;
                SeedRecord rec = records.get(dto.getId());
                if (rec == null) {
                    rec = new SeedRecord(dto);
                    records.put(dto.getId(), rec);
                }
                rec.ranks.put(entry.getKey(), rank);
            }
        }

        for (SeedRecord rec : records.values()) {
            float miss = 1f;
            for (Map.Entry<MovieEntity, Integer> e : rec.ranks.entrySet()) {
                float rankFactor = 1f - Math.min(e.getValue(), 19) / 20f * 0.5f;   // rank 0 -> 1.0, 19 -> ~0.52
                miss *= 1f - config.seedHitStrength * seedWeight(profile, e.getKey()) * rankFactor;
            }
            float seedSignal = 1f - miss;

            final TasteProfile fp = profile;
            List<MovieEntity> seeds = new ArrayList<>(rec.ranks.keySet());
            Collections.sort(seeds, (a, b) -> Float.compare(seedWeight(fp, b), seedWeight(fp, a)));

            MovieEntity primary = seeds.get(0);
            List<String> reasons = new ArrayList<>();
            reasons.add(seedReason(seeds, profile));

            RecommendedMovie rm = new RecommendedMovie(
                    rec.dto,
                    totalScore(seedSignal, rec.dto, profile),
                    reasons,
                    primary.getPosterPath(),
                    RecommendedMovie.Category.PERSONAL,
                    RecommendedMovie.SourceType.MOVIE,
                    primary.getTmdbId(),
                    primary.getTitle()
            );
            rm.setSourceIsTv(primary.isTv());
            scored.add(rm);
        }

        Collections.sort(scored, (a, b) -> Float.compare(b.getScore(), a.getScore()));
        return scored;
    }

    private float seedWeight(TasteProfile p, MovieEntity seed) {
        if (p == null) return 0.5f;
        Float w = p.seedWeights.get(seed.getTmdbId());
        return w != null ? w : 0.5f;
    }

    private String verb(MovieEntity seed, TasteProfile p) {
        return p != null && p.lovedIds.contains(seed.getTmdbId()) ? "loved" : "liked";
    }

    private String seedReason(List<MovieEntity> seeds, TasteProfile p) {
        MovieEntity a = seeds.get(0);
        if (seeds.size() == 1) {
            return "Because you " + verb(a, p) + " " + a.getTitle();
        }
        MovieEntity b = seeds.get(1);
        String va = verb(a, p);
        String vb = verb(b, p);
        if (va.equals(vb)) {
            return "Because you " + va + " " + a.getTitle() + " and " + b.getTitle();
        }
        return "Because you " + va + " " + a.getTitle() + " and " + vb + " " + b.getTitle();
    }

    public static boolean isTv(TmdbMovieDto d) {
        return d != null && "tv".equalsIgnoreCase(d.getMediaType());
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static class SeedRecord {
        final TmdbMovieDto dto;
        final Map<MovieEntity, Integer> ranks = new LinkedHashMap<>();

        SeedRecord(TmdbMovieDto dto) {
            this.dto = dto;
        }
    }
}