package com.gurusainathp.movieed.domain.recommendation;

import com.gurusainathp.movieed.domain.model.RecommendedMovie.Category;

import java.util.EnumMap;
import java.util.Map;

/**
 * Every tunable number of the explore feed lives here.
 */
public class RecommendationConfig {

    // ---- Bayesian quality (damps movies with few votes) ----
    public double globalAverageVote = 6.8;
    public double minVoteThreshold = 200.0;
    public double tvMinVoteThreshold = 100.0;     // series have far fewer votes than movies

    // ---- Series ----
    public float seriesShare = 0.25f;             // target share of series in the feed
    public float mediaBalanceWeight = 0.5f;       // how strongly the feed is steered toward that share

    // ---- Final score blend (each component is roughly 0..1) ----
    public float seedWeight = 0.40f;
    public float tasteWeight = 0.30f;
    public float qualityWeight = 0.30f;
    public float avoidWeight = 0.80f;
    public float noiseMax = 0.08f;

    // ---- Taste breakdown (genre/language/decade affinities are -1..1) ----
    public float genreWeight = 0.60f;
    public float languageWeight = 0.15f;
    public float decadeWeight = 0.25f;

    // ---- "Because you loved X" lane ----
    public float seedHitStrength = 0.60f;
    public int seedsPerRound = 4;

    // ---- Lane mix of the feed (renormalised over lanes that have candidates) ----
    public final Map<Category, Float> laneQuota = new EnumMap<>(Category.class);

    // ---- Diversity ----
    public int recentWindow = 6;
    public float sameReasonPenalty = 0.35f;
    public float genreOverlapPenalty = 0.12f;
    public float sessionReasonPenalty = 0.20f;   // per earlier serving of the same reason (max 4)
    public int minSourceSeparation = 15;         // minimum items served between two servings of the exact same movie seed or person

    // ---- Paging ----
    public int initialBatch = 24;
    public int pageBatch = 12;
    public int refillThreshold = 20;

    public RecommendationConfig() {
        laneQuota.put(Category.PERSONAL, 0.16f);
        laneQuota.put(Category.PEOPLE, 0.12f);
        laneQuota.put(Category.GENRE, 0.18f);
        laneQuota.put(Category.GEM, 0.16f);
        laneQuota.put(Category.CLASSIC, 0.14f);
        laneQuota.put(Category.WILDCARD, 0.10f);
        laneQuota.put(Category.LANGUAGE, 0.07f);
        laneQuota.put(Category.TRENDING, 0.07f);
    }
}