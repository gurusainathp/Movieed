package com.gurusainathp.movieed.domain.recommendation;

import com.gurusainathp.movieed.data.local.entity.MovieEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Picks which loved/liked movies drive the "Because you loved X" lane.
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
     * Weighted sampling without replacement (loves and recent movies are likelier than likes
     * and old ones). Seeds in {@code exclude} are skipped so each refill round uses different
     * ones; when every seed has been used, {@code exclude} is cleared and the cycle restarts.
     */
    public List<MovieEntity> sampleMovieSeeds(TasteProfile profile, int count, Set<Integer> exclude) {
        List<MovieEntity> result = new ArrayList<>();
        if (profile == null || profile.positiveSeeds.isEmpty() || count <= 0) return result;

        List<MovieEntity> pool = new ArrayList<>();
        for (MovieEntity m : profile.positiveSeeds) {
            if (exclude == null || !exclude.contains(m.getTmdbId())) {
                pool.add(m);
            }
        }
        if (pool.isEmpty()) {
            if (exclude != null) exclude.clear();
            pool.addAll(profile.positiveSeeds);
        }

        int target = Math.min(count, pool.size());
        while (result.size() < target) {
            float[] weights = new float[pool.size()];
            float total = 0f;
            for (int i = 0; i < pool.size(); i++) {
                Float w = profile.seedWeights.get(pool.get(i).getTmdbId());
                weights[i] = w != null ? w : 0.5f;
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