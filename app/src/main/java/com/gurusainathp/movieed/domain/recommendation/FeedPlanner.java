package com.gurusainathp.movieed.domain.recommendation;

import android.util.Log;

import com.gurusainathp.movieed.data.remote.dto.TmdbMovieDto;
import com.gurusainathp.movieed.domain.model.RecommendedMovie;
import com.gurusainathp.movieed.domain.model.RecommendedMovie.Category;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Holds the pool of scored candidates (one bucket per lane) and serves the feed in batches.
 * <p>
 * Lane choice: the lane furthest below its quota goes next (never the same lane twice in a row).
 * Item choice inside the lane: best (score - diversity penalty), where the penalty punishes
 * genre overlap with the last few items and repeating the same reason ("Because you loved X").
 */
public class FeedPlanner {

    /**
     * When the same movie arrives from two lanes, the earlier (more specific) lane keeps it.
     */
    private static final Category[] LANE_PRIORITY = {
            Category.PERSONAL, Category.PEOPLE, Category.GENRE, Category.LANGUAGE, Category.GEM,
            Category.WILDCARD, Category.CLASSIC, Category.TRENDING, Category.DIRECTOR
    };

    private final Random random;
    private final RecommendationConfig config;
    private final CandidateScorer scorer;

    private final Map<Category, List<RecommendedMovie>> pool = new EnumMap<>(Category.class);
    private final Map<Category, Integer> served = new EnumMap<>(Category.class);
    private final Set<Long> seenIds = new HashSet<>();   // id + media type, so a movie and a series can't clash
    private final Map<String, Integer> reasonCounts = new HashMap<>();   // reason -> times served
    private final Map<String, Integer> sourceCounts = new HashMap<>();   // source (movie/person ID) -> times served
    private final Map<String, Integer> lastSourceServedAtIndex = new HashMap<>(); // source -> totalServed when last served
    private String lastPersonSrcKey = null;
    private String lastMovieSrcKey = null;
    private final LinkedList<RecommendedMovie> recent = new LinkedList<>();   // newest first
    private int totalServed = 0;
    private int seriesServed = 0;
    private Category lastCategory = null;

    public FeedPlanner() {
        this(new Random());
    }

    public FeedPlanner(Random random) {
        this(random, new RecommendationConfig());
    }

    public FeedPlanner(Random random, RecommendationConfig config) {
        this.random = random != null ? random : new Random();
        this.config = config != null ? config : new RecommendationConfig();
        this.scorer = new CandidateScorer(this.random, this.config);
    }

    public CandidateScorer getScorer() {
        return scorer;
    }

    public void reset() {
        pool.clear();
        served.clear();
        seenIds.clear();
        reasonCounts.clear();
        sourceCounts.clear();
        lastSourceServedAtIndex.clear();
        lastPersonSrcKey = null;
        lastMovieSrcKey = null;
        seriesServed = 0;
        recent.clear();
        totalServed = 0;
        lastCategory = null;
    }

    public int remaining() {
        int n = 0;
        for (List<RecommendedMovie> bucket : pool.values()) n += bucket.size();
        return n;
    }

    public boolean isValidMovie(TmdbMovieDto dto, TasteProfile profile) {
        if (dto == null || dto.getTitle() == null || dto.getTitle().trim().isEmpty()) return false;
        if (profile != null && profile.loggedMovieIds.contains((long) dto.getId())) return false;
        if (dto.getBackdropPath() == null && dto.getPosterPath() == null) return false;
        if (dto.getOverview() == null || dto.getOverview().trim().isEmpty()) return false;

        String t = dto.getTitle().toLowerCase(Locale.US);
        return !(t.contains("making of") || t.contains("behind the scenes") || t.contains("featurette")
                || t.contains("deleted scenes") || t.contains("bloopers"));
    }

    // ------------------------------------------------------------------- pool

    public void addCandidates(List<RecommendedMovie> candidates, TasteProfile profile) {
        if (candidates == null) return;

        List<RecommendedMovie> sorted = new ArrayList<>(candidates);
        Collections.sort(sorted, (a, b) -> Integer.compare(laneRank(a), laneRank(b)));   // stable

        for (RecommendedMovie rm : sorted) {
            if (rm == null || !isValidMovie(rm.getMovie(), profile)) continue;
            if (scorer.avoidSignal(rm.getMovie(), profile) >= 1f) continue;
            if (!seenIds.add(mediaKey(rm.getMovie()))) continue;
            bucket(laneOf(rm)).add(rm);
        }
    }

    /**
     * Takes up to {@code n} items out of the pool in feed order.
     */
    public List<RecommendedMovie> nextBatch(int n, TasteProfile profile) {
        List<RecommendedMovie> out = new ArrayList<>();
        while (out.size() < n) {
            Category lane = chooseLane();
            if (lane == null) break;

            RecommendedMovie pick = takeBest(bucket(lane), profile);
            if (pick == null) continue;   // bucket emptied by stale-filtering; re-choose

            out.add(pick);
            Integer count = served.get(lane);
            served.put(lane, count != null ? count + 1 : 1);
            totalServed++;
            lastCategory = lane;
            if (CandidateScorer.isTv(pick.getMovie())) seriesServed++;
            String servedReason = pick.getPrimaryReason();
            if (servedReason != null) {
                Integer m = reasonCounts.get(servedReason);
                reasonCounts.put(servedReason, m != null ? m + 1 : 1);
            }
            String srcKey = sourceKey(pick);
            int srcServedCount = 0;
            if (srcKey != null) {
                Integer sc = sourceCounts.get(srcKey);
                srcServedCount = sc != null ? sc + 1 : 1;
                sourceCounts.put(srcKey, srcServedCount);
                lastSourceServedAtIndex.put(srcKey, totalServed);
                if (pick.getSourceType() == RecommendedMovie.SourceType.PERSON) {
                    lastPersonSrcKey = srcKey;
                } else if (pick.getSourceType() == RecommendedMovie.SourceType.MOVIE) {
                    lastMovieSrcKey = srcKey;
                }
            }

            try {
                Log.d("ExploreFeed", String.format(Locale.US,
                    "[%d] Served: '%s' | Lane: %s | Reason: '%s' | SourceKey: %s (count: %d)",
                    totalServed,
                    pick.getMovie() != null ? pick.getMovie().getTitle() : "Unknown",
                    pick.getCategory(),
                    pick.getPrimaryReason(),
                    srcKey != null ? srcKey : "NONE",
                    srcServedCount
                ));
            } catch (Throwable ignored) {}

            recent.addFirst(pick);
            while (recent.size() > config.recentWindow) recent.removeLast();
        }
        return out;
    }

    // ----------------------------------------------------------- lane choice

    private Category chooseLane() {
        float quotaSum = 0f;
        int nonEmpty = 0;
        for (Map.Entry<Category, List<RecommendedMovie>> e : pool.entrySet()) {
            if (!e.getValue().isEmpty()) {
                quotaSum += quota(e.getKey());
                nonEmpty++;
            }
        }
        if (nonEmpty == 0) return null;

        Category best = null;
        float bestPriority = -Float.MAX_VALUE;
        for (Map.Entry<Category, List<RecommendedMovie>> e : pool.entrySet()) {
            Category lane = e.getKey();
            if (e.getValue().isEmpty()) continue;
            if (lane == lastCategory && nonEmpty > 1) continue;

            float share = quota(lane) / quotaSum;
            Integer count = served.get(lane);
            float actual = totalServed == 0 ? 0f : (count != null ? count : 0) / (float) totalServed;
            float priority = (share - actual) + random.nextFloat() * 0.15f;   // deficit + jitter
            if (priority > bestPriority) {
                bestPriority = priority;
                best = lane;
            }
        }
        return best;
    }

    private float quota(Category lane) {
        Float q = config.laneQuota.get(lane);
        return q != null ? q : 0.05f;
    }

    // ----------------------------------------------------- in-lane selection

    private RecommendedMovie takeBest(List<RecommendedMovie> bucket, TasteProfile profile) {
        RecommendedMovie best = null;
        float bestValue = -Float.MAX_VALUE;

        Iterator<RecommendedMovie> it = bucket.iterator();
        while (it.hasNext()) {
            RecommendedMovie rm = it.next();
            TmdbMovieDto d = rm.getMovie();
            // The profile may have changed since the candidate was pooled (user rated something).
            if (profile != null && (profile.loggedMovieIds.contains((long) d.getId())
                    || scorer.avoidSignal(d, profile) >= 0.5f)) {
                it.remove();
                continue;
            }
            // Hard expire seeds or persons that have already served 2 items in this session
            String srcKey = sourceKey(rm);
            if (srcKey != null) {
                Integer sc = sourceCounts.get(srcKey);
                if (sc != null && sc >= 2) {
                    it.remove();
                    continue;
                }
                Integer lastAt = lastSourceServedAtIndex.get(srcKey);
                if (lastAt != null && (totalServed - lastAt) < config.minSourceSeparation) {
                    it.remove();
                    continue;
                }
                if (rm.getSourceType() == RecommendedMovie.SourceType.PERSON && srcKey.equals(lastPersonSrcKey)) {
                    it.remove();
                    continue;
                }
                if (rm.getSourceType() == RecommendedMovie.SourceType.MOVIE && srcKey.equals(lastMovieSrcKey)) {
                    it.remove();
                    continue;
                }
            }
            float value = rm.getScore() - diversityPenalty(rm);
            // Keep the feed near the target share of series without starving any lane.
            float seriesRatio = totalServed == 0 ? config.seriesShare : seriesServed / (float) totalServed;
            float need = config.seriesShare - seriesRatio;   // > 0: too few series so far
            value += (CandidateScorer.isTv(d) ? need : -need) * config.mediaBalanceWeight;
            if (value > bestValue) {
                bestValue = value;
                best = rm;
            }
        }
        if (best != null) bucket.remove(best);
        return best;
    }

    private float diversityPenalty(RecommendedMovie rm) {
        Set<Integer> genres = genreSet(rm.getMovie());
        String reason = rm.getPrimaryReason();
        String srcKey = sourceKey(rm);
        float penalty = 0f;
        int idx = 0;
        for (RecommendedMovie prev : recent) {
            float recencyWeight = 1f - idx * 0.15f;   // newest counts most
            if (reason != null && reason.equals(prev.getPrimaryReason())) {
                penalty += config.sameReasonPenalty * recencyWeight;
            }
            if (srcKey != null && srcKey.equals(sourceKey(prev))) {
                penalty += config.sameReasonPenalty * recencyWeight;
            }
            if (idx < 3) {
                penalty += config.genreOverlapPenalty * jaccard(genres, genreSet(prev.getMovie())) * recencyWeight;
            }
            idx++;
        }
        // Long memory: after 2 suggestions based on the same seed or person in a session,
        // penalize heavily so the feed flushes and picks something else.
        if (reason != null) {
            Integer served = reasonCounts.get(reason);
            if (served != null) penalty += config.sessionReasonPenalty * Math.min(served, 4);
        }
        if (srcKey != null) {
            Integer sc = sourceCounts.get(srcKey);
            if (sc != null && sc >= 2) {
                penalty += 1.5f;
            }
        }
        return penalty;
    }

    private static String sourceKey(RecommendedMovie rm) {
        if (rm == null || rm.getSourceType() == null || rm.getSourceType() == RecommendedMovie.SourceType.NONE) {
            return null;
        }
        return rm.getSourceType() + ":" + rm.getSourceId();
    }

    private static long mediaKey(TmdbMovieDto d) {
        return d.getId() * 2L + (CandidateScorer.isTv(d) ? 1 : 0);
    }

    private static Set<Integer> genreSet(TmdbMovieDto d) {
        Set<Integer> set = new HashSet<>();
        if (d != null) {
            set.addAll(Genres.toMovieGenres(d.getGenreIds(), CandidateScorer.isTv(d)));
        }
        return set;
    }

    private static float jaccard(Set<Integer> a, Set<Integer> b) {
        if (a.isEmpty() || b.isEmpty()) return 0f;
        int inter = 0;
        for (Integer x : a) if (b.contains(x)) inter++;
        int union = a.size() + b.size() - inter;
        return union == 0 ? 0f : inter / (float) union;
    }

    // ---------------------------------------------------------------- helpers

    private List<RecommendedMovie> bucket(Category lane) {
        List<RecommendedMovie> b = pool.get(lane);
        if (b == null) {
            b = new ArrayList<>();
            pool.put(lane, b);
        }
        return b;
    }

    private static Category laneOf(RecommendedMovie rm) {
        return rm.getCategory() != null ? rm.getCategory() : Category.TRENDING;
    }

    private static int laneRank(RecommendedMovie rm) {
        Category c = laneOf(rm);
        for (int i = 0; i < LANE_PRIORITY.length; i++) {
            if (LANE_PRIORITY[i] == c) return i;
        }
        return LANE_PRIORITY.length;
    }
}