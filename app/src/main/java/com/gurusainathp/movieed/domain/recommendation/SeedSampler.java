package com.gurusainathp.movieed.domain.recommendation;

import com.gurusainathp.movieed.data.local.entity.MovieEntity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Picks which loved/liked titles drive the "Because you loved X" lane.
 */
public class SeedSampler {

    private final Random random;

    public SeedSampler() {
        this(new Random());
    }

    public SeedSampler(Random random) {
        this.random = random != null ? random : new Random();
    }

    /**
     * Movies only (used by screens that show movie rows, like Home).
     */
    public List<MovieEntity> sampleMovieSeeds(TasteProfile profile, int count, Set<Integer> exclude) {
        return sampleMovieSeeds(profile, count, exclude, false);
    }

    /**
     * Weighted sampling without replacement (loves and recent titles are likelier than likes
     * and old ones). Seeds in {@code exclude} are skipped so each refill round uses different
     * ones; when every seed has been used, {@code exclude} is cleared and the cycle restarts.
     *
     * @param includeSeries true to also use loved/liked series as seeds
     */
    public List<MovieEntity> sampleMovieSeeds(TasteProfile profile, int count, Set<Integer> exclude,
                                              boolean includeSeries) {
        List<MovieEntity> result = new ArrayList<>();
        if (profile == null || count <= 0) return result;

        List<MovieEntity> eligible = new ArrayList<>();
        for (MovieEntity m : profile.positiveSeeds) {
            if (includeSeries || !m.isTv()) eligible.add(m);
        }
        if (eligible.isEmpty()) return result;

        List<MovieEntity> pool = new ArrayList<>();
        for (MovieEntity m : eligible) {
            if (exclude == null || !exclude.contains(m.getTmdbId())) {
                pool.add(m);
            }
        }
        if (pool.isEmpty()) {
            if (exclude != null && eligible.size() > count) {
                Set<Integer> recentlyUsed = new HashSet<>(exclude);
                exclude.clear();
                for (MovieEntity m : eligible) {
                    if (!recentlyUsed.contains(m.getTmdbId())) {
                        pool.add(m);
                    }
                }
                if (pool.isEmpty()) pool.addAll(eligible);
            } else {
                if (exclude != null) exclude.clear();
                pool.addAll(eligible);
            }
        }

        int target = Math.min(count, pool.size());
        while (result.size() < target) {
            float[] weights = new float[pool.size()];
            float total = 0f;
            for (int i = 0; i < pool.size(); i++) {
                Float w = profile.seedWeights.get(pool.get(i).getTmdbId());
                float baseWeight = w != null ? w : 0.5f;
                // Soften weight curve & add subtle jitter for balanced seed variety
                weights[i] = (float) Math.pow(Math.max(0.1f, baseWeight), 0.6) + random.nextFloat() * 0.15f;
                total += weights[i];
            }
            float r = random.nextFloat() * total;
            float running = 0f;
            int idx = pool.size() - 1;
            for (int i = 0; i < weights.length; i++) {
                running += weights[i];
                if (r <= running) {
                    idx = i;
                    break;
                }
            }
            result.add(pool.remove(idx));
        }
        return result;
    }
}