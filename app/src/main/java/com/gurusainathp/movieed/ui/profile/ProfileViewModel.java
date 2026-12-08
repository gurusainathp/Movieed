package com.gurusainathp.movieed.ui.profile;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;

import com.gurusainathp.movieed.data.local.entity.MovieCreditEntity;
import com.gurusainathp.movieed.data.local.entity.MovieLogWithDetails;
import com.gurusainathp.movieed.data.remote.dto.TmdbCastDto;
import com.gurusainathp.movieed.data.repository.CreditsRepository;
import com.gurusainathp.movieed.data.repository.MovieRepository;
import com.gurusainathp.movieed.domain.model.Movie;
import com.gurusainathp.movieed.domain.util.GenreMapper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ProfileViewModel extends AndroidViewModel {

    private static final long RECOMPUTE_DEBOUNCE_MS = 200L;
    private static final String NO_DATA = "Log a few more films";

    public static class GenreStat {
        public final String name;
        public final int percentage;

        public GenreStat(String name, int percentage) {
            this.name = name;
            this.percentage = percentage;
        }
    }

    public static class ProfileStats {
        public final int totalFilms;
        public final int totalRuntimeHours;
        public final int inWatchlistCount;
        public final int watchedCount;
        public final Map<String, Integer> reactionCounts; // "LOVE", "LIKE", "UMM", "DISLIKE", "HATE"
        public final String favActor;
        public final String favActress;
        public final String favDirector;
        public final String favComposer;

        public ProfileStats(int totalFilms, int totalRuntimeHours, int inWatchlistCount, int watchedCount,
                            Map<String, Integer> reactionCounts,
                            String favActor, String favActress, String favDirector, String favComposer) {
            this.totalFilms = totalFilms;
            this.totalRuntimeHours = totalRuntimeHours;
            this.inWatchlistCount = inWatchlistCount;
            this.watchedCount = watchedCount;
            this.reactionCounts = reactionCounts;
            this.favActor = (favActor != null && !favActor.isEmpty()) ? favActor : NO_DATA;
            this.favActress = (favActress != null && !favActress.isEmpty()) ? favActress : NO_DATA;
            this.favDirector = (favDirector != null && !favDirector.isEmpty()) ? favDirector : NO_DATA;
            this.favComposer = (favComposer != null && !favComposer.isEmpty()) ? favComposer : NO_DATA;
        }

        public String getFormattedWatchTime() {
            if (totalRuntimeHours == 0) return "0 hrs";
            return "~" + totalRuntimeHours + " hrs";
        }
    }

    public static class PersonRecord {
        public final int personId;
        public final String name;
        public final int gender; // 1 = Female, 2 = Male
        public double effectiveCountN = 0.0;
        public double weightedReactionSum = 0.0;
        public int loveCount = 0;
        public long lastLoggedTime = 0;
        public int movieCount = 0;

        public PersonRecord(int personId, String name, int gender) {
            this.personId = personId;
            this.name = name;
            this.gender = gender;
        }

        public void addAppearance(float appearanceWeight, float reactionWeight, boolean isLove, long logTime) {
            this.effectiveCountN += appearanceWeight;
            this.weightedReactionSum += (appearanceWeight * reactionWeight);
            if (isLove) this.loveCount++;
            if (logTime > this.lastLoggedTime) this.lastLoggedTime = logTime;
            this.movieCount++;
        }

        public double calculateScore(double userMeanMu, double k) {
            double shrunk = (weightedReactionSum + (k * userMeanMu)) / (effectiveCountN + k);
            if (effectiveCountN < 2.0 || shrunk < userMeanMu) {
                return -1.0; // Ineligible per Gate rule
            }
            return shrunk * Math.log(1.0 + effectiveCountN);
        }
    }

    /**
     * Everything evaluateFavoritePeople needs from the latest log emission.
     */
    private static class StatsSnapshot {
        final List<MovieLogWithDetails> watchedLogs;
        final double userMeanMu;
        final int totalLoggedFilms;
        final int hours;
        final int inWatchlistCount;
        final int watchedCount;
        final Map<String, Integer> reactionCounts;

        StatsSnapshot(List<MovieLogWithDetails> watchedLogs, double userMeanMu, int totalLoggedFilms,
                      int hours, int inWatchlistCount, int watchedCount, Map<String, Integer> reactionCounts) {
            this.watchedLogs = watchedLogs;
            this.userMeanMu = userMeanMu;
            this.totalLoggedFilms = totalLoggedFilms;
            this.hours = hours;
            this.inWatchlistCount = inWatchlistCount;
            this.watchedCount = watchedCount;
            this.reactionCounts = reactionCounts;
        }
    }

    private final MovieRepository repository;
    private final CreditsRepository creditsRepository;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final MutableLiveData<ProfileStats> profileStats = new MutableLiveData<>();

    private final MutableLiveData<List<TmdbCastDto>> actorListLiveData = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<TmdbCastDto>> actressListLiveData = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<TmdbCastDto>> directorListLiveData = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<TmdbCastDto>> composerListLiveData = new MutableLiveData<>(new ArrayList<>());

    private final MutableLiveData<String> topDecadeLiveData = new MutableLiveData<>("2020s");
    private final MutableLiveData<List<Movie>> topDecadeMoviesLiveData = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<GenreStat>> topGenresLiveData = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<String> memberSinceLiveData = new MutableLiveData<>("Member recently");

    private StatsSnapshot snapshot;
    private List<MovieCreditEntity> latestCredits;

    private final Runnable recomputeFavorites = new Runnable() {
        @Override
        public void run() {
            if (snapshot != null && latestCredits != null) {
                evaluateFavoritePeople(snapshot, latestCredits);
            }
        }
    };

    private final Observer<List<MovieLogWithDetails>> logsObserver = logs -> {
        if (logs == null || logs.isEmpty()) {
            snapshot = null;
            profileStats.setValue(new ProfileStats(0, 0, 0, 0, new HashMap<>(), null, null, null, null));
            clearPeopleLists();
            topDecadeLiveData.setValue("2020s");
            topDecadeMoviesLiveData.setValue(new ArrayList<>());
            topGenresLiveData.setValue(new ArrayList<>());
            memberSinceLiveData.setValue("Member recently");
            return;
        }
        computeProfileStats(logs);
    };

    private final Observer<List<MovieCreditEntity>> creditsObserver = credits -> {
        latestCredits = credits;
        scheduleFavoritesRecompute();
    };

    public ProfileViewModel(@NonNull Application application) {
        super(application);
        repository = new MovieRepository(application);
        creditsRepository = CreditsRepository.getInstance(application);

        repository.getAllLogsWithDetails().observeForever(logsObserver);
        creditsRepository.getAllCredits().observeForever(creditsObserver);
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        repository.getAllLogsWithDetails().removeObserver(logsObserver);
        creditsRepository.getAllCredits().removeObserver(creditsObserver);
        mainHandler.removeCallbacks(recomputeFavorites);
    }

    public LiveData<ProfileStats> getProfileStats() {
        return profileStats;
    }

    public LiveData<List<TmdbCastDto>> getActorList() {
        return actorListLiveData;
    }

    public LiveData<List<TmdbCastDto>> getActressList() {
        return actressListLiveData;
    }

    public LiveData<List<TmdbCastDto>> getDirectorList() {
        return directorListLiveData;
    }

    public LiveData<List<TmdbCastDto>> getComposerList() {
        return composerListLiveData;
    }

    public LiveData<String> getTopDecade() {
        return topDecadeLiveData;
    }

    public LiveData<List<Movie>> getTopDecadeMovies() {
        return topDecadeMoviesLiveData;
    }

    public LiveData<List<GenreStat>> getTopGenres() {
        return topGenresLiveData;
    }

    public LiveData<String> getMemberSince() {
        return memberSinceLiveData;
    }

    public static float getReactionVibeWeight(String reaction) {
        if (reaction == null) return 0.4f;
        switch (reaction.toUpperCase()) {
            case "LOVE":
                return 1.0f;
            case "LIKE":
                return 0.75f;
            case "UMM":
                return 0.4f;
            case "DISLIKE":
                return 0.1f;
            case "HATE":
                return 0.0f;
            default:
                return 0.4f;
        }
    }

    private void clearPeopleLists() {
        actorListLiveData.setValue(new ArrayList<>());
        actressListLiveData.setValue(new ArrayList<>());
        directorListLiveData.setValue(new ArrayList<>());
        composerListLiveData.setValue(new ArrayList<>());
    }

    private void scheduleFavoritesRecompute() {
        mainHandler.removeCallbacks(recomputeFavorites);
        mainHandler.postDelayed(recomputeFavorites, RECOMPUTE_DEBOUNCE_MS);
    }

    // ------------------------------------------------------------------ stats

    private void computeProfileStats(List<MovieLogWithDetails> logs) {
        long minCreatedAt = Long.MAX_VALUE;
        for (MovieLogWithDetails item : logs) {
            if (item.log != null) {
                long t = item.log.getCreatedAt();
                if (t > 0 && t < minCreatedAt) {
                    minCreatedAt = t;
                }
            }
        }
        if (minCreatedAt != Long.MAX_VALUE) {
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("MMM yyyy", java.util.Locale.getDefault());
            memberSinceLiveData.setValue("Member since " + sdf.format(new java.util.Date(minCreatedAt)));
        } else {
            memberSinceLiveData.setValue("Member recently");
        }

        int inWatchlistCount = 0;
        int watchedCount = 0;
        int totalRuntimeMinutes = 0;
        double totalVibeWeightSum = 0.0;
        Set<Long> uniqueLoggedMovieIds = new HashSet<>();

        Map<String, Integer> reactionCounts = new HashMap<>();
        reactionCounts.put("LOVE", 0);
        reactionCounts.put("LIKE", 0);
        reactionCounts.put("UMM", 0);
        reactionCounts.put("DISLIKE", 0);
        reactionCounts.put("HATE", 0);

        List<MovieLogWithDetails> watchedLogs = new ArrayList<>();

        for (MovieLogWithDetails item : logs) {
            if (item.log == null) continue;

            boolean isWatchlist = item.log.isWatchlist();
            String reaction = item.log.getReaction();
            boolean hasReaction = reaction != null && !reaction.isEmpty();

            if (isWatchlist || hasReaction) {
                uniqueLoggedMovieIds.add(item.log.getMovieId());
            }

            if (isWatchlist) {
                inWatchlistCount++;
            }

            if (hasReaction) {
                watchedCount++;
                watchedLogs.add(item);
                float vibe = getReactionVibeWeight(reaction);
                totalVibeWeightSum += vibe;

                if (reactionCounts.containsKey(reaction.toUpperCase())) {
                    reactionCounts.put(reaction.toUpperCase(), reactionCounts.get(reaction.toUpperCase()) + 1);
                }

                if (item.movie != null && item.movie.getRuntime() > 0) {
                    totalRuntimeMinutes += item.movie.getRuntime();
                }
            }
        }

        int totalLoggedFilms = uniqueLoggedMovieIds.size();
        int hours = Math.max(0, Math.round((float) totalRuntimeMinutes / 60f));
        double userMeanMu = watchedCount > 0 ? (totalVibeWeightSum / watchedCount) : 0.7;

        if (watchedLogs.isEmpty()) {
            snapshot = null;
            profileStats.setValue(new ProfileStats(totalLoggedFilms, hours, inWatchlistCount, watchedCount, reactionCounts, null, null, null, null));
            clearPeopleLists();
            return;
        }

        // Decades and genres only need the logs (no network).
        computeDecadeStats(watchedLogs);
        computeTopGenres(watchedLogs);

        snapshot = new StatsSnapshot(watchedLogs, userMeanMu, totalLoggedFilms, hours,
                inWatchlistCount, watchedCount, reactionCounts);

        // Publish the numbers immediately; favourite people are filled in from stored credits.
        ProfileStats previous = profileStats.getValue();
        profileStats.setValue(new ProfileStats(
                totalLoggedFilms, hours, inWatchlistCount, watchedCount, reactionCounts,
                previous != null ? previous.favActor : null,
                previous != null ? previous.favActress : null,
                previous != null ? previous.favDirector : null,
                previous != null ? previous.favComposer : null));

        // Download credits, runtimes, and providers for anything logged but not stored yet (no-op once stored).
        creditsRepository.backfill(watchedLogs);
        repository.backfillRuntimes(logs);
        repository.backfillProviders(logs);
        scheduleFavoritesRecompute();
    }

    private void computeDecadeStats(List<MovieLogWithDetails> watchedLogs) {
        Map<String, Float> decadeWeights = new HashMap<>();
        Map<String, List<Movie>> decadeMoviesMap = new HashMap<>();

        for (MovieLogWithDetails item : watchedLogs) {
            if (item == null || item.movie == null) continue;

            String releaseDate = item.movie.getReleaseDate();
            if (releaseDate != null && releaseDate.length() >= 4) {
                try {
                    int year = Integer.parseInt(releaseDate.substring(0, 4));
                    int decadeStart = (year / 10) * 10;
                    String decadeStr = decadeStart + "s";

                    float weight = (item.log != null && item.log.getReaction() != null) ? getReactionVibeWeight(item.log.getReaction()) : 0.5f;
                    decadeWeights.put(decadeStr, decadeWeights.getOrDefault(decadeStr, 0f) + weight);

                    String mediaType = item.movie.isTv() ? "tv" : "movie";

                    List<Movie> mList = decadeMoviesMap.computeIfAbsent(decadeStr, k -> new ArrayList<>());
                    mList.add(new Movie(
                            item.movie.getTmdbId(),
                            item.movie.getTitle(),
                            item.movie.getOverview(),
                            item.movie.getReleaseDate(),
                            item.movie.getPosterPath(),
                            item.movie.getBackdropPath(),
                            item.movie.getVoteAverage(),
                            mediaType
                    ));
                } catch (Exception ignored) {
                }
            }
        }

        String bestDecade = "2020s";
        float maxDecadeWeight = -1f;
        for (Map.Entry<String, Float> entry : decadeWeights.entrySet()) {
            if (entry.getValue() > maxDecadeWeight) {
                maxDecadeWeight = entry.getValue();
                bestDecade = entry.getKey();
            }
        }

        topDecadeLiveData.setValue(bestDecade);

        List<Movie> decadeMovies = decadeMoviesMap.get(bestDecade);
        if (decadeMovies != null) {
            Collections.sort(decadeMovies, (a, b) -> Double.compare(b.getVoteAverage(), a.getVoteAverage()));
            int limit = Math.min(5, decadeMovies.size());
            topDecadeMoviesLiveData.setValue(new ArrayList<>(decadeMovies.subList(0, limit)));
        } else {
            topDecadeMoviesLiveData.setValue(new ArrayList<>());
        }
    }

    private void computeTopGenres(List<MovieLogWithDetails> watchedLogs) {
        if (watchedLogs == null || watchedLogs.isEmpty()) {
            topGenresLiveData.setValue(new ArrayList<>());
            return;
        }

        Map<Integer, Integer> genreCounts = new HashMap<>();
        int totalWatched = watchedLogs.size();

        for (MovieLogWithDetails item : watchedLogs) {
            if (item.movie == null || item.movie.getGenreIds() == null) continue;
            String genreStr = item.movie.getGenreIds();
            String[] parts = genreStr.split(",");
            for (String part : parts) {
                try {
                    int genreId = Integer.parseInt(part.trim());
                    genreCounts.put(genreId, genreCounts.getOrDefault(genreId, 0) + 1);
                } catch (Exception ignored) {
                }
            }
        }

        List<Map.Entry<Integer, Integer>> sortedGenres = new ArrayList<>(genreCounts.entrySet());
        Collections.sort(sortedGenres, (a, b) -> Integer.compare(b.getValue(), a.getValue()));

        List<GenreStat> stats = new ArrayList<>();
        int limit = Math.min(6, sortedGenres.size());
        for (int i = 0; i < limit; i++) {
            Map.Entry<Integer, Integer> entry = sortedGenres.get(i);
            int genreId = entry.getKey();
            int count = entry.getValue();
            int percentage = Math.round(((float) count / totalWatched) * 100);
            String name = GenreMapper.getGenreName(genreId);
            stats.add(new GenreStat(name, percentage));
        }

        topGenresLiveData.setValue(stats);
    }

    // ------------------------------------------------------- favourite people

    /**
     * Same scoring as before, but reads the stored credits instead of calling TMDB.
     */
    private void evaluateFavoritePeople(StatsSnapshot snap, List<MovieCreditEntity> credits) {
        Map<Integer, List<MovieCreditEntity>> creditsByMovie = new HashMap<>();
        for (MovieCreditEntity c : credits) {
            List<MovieCreditEntity> list = creditsByMovie.get(c.getMovieId());
            if (list == null) {
                list = new ArrayList<>();
                creditsByMovie.put(c.getMovieId(), list);
            }
            list.add(c);
        }

        Map<Integer, PersonRecord> actorMap = new HashMap<>();
        Map<Integer, PersonRecord> actressMap = new HashMap<>();
        Map<Integer, PersonRecord> directorMap = new HashMap<>();
        Map<Integer, PersonRecord> composerMap = new HashMap<>();
        Map<Integer, String> profilePathMap = new HashMap<>();

        for (MovieLogWithDetails item : snap.watchedLogs) {
            List<MovieCreditEntity> movieCredits = creditsByMovie.get((int) item.log.getMovieId());
            if (movieCredits == null) continue;

            float reactionWeight = getReactionVibeWeight(item.log.getReaction());
            boolean isLove = "LOVE".equalsIgnoreCase(item.log.getReaction());
            long logTime = item.log.getUpdatedAt() > 0 ? item.log.getUpdatedAt() : item.log.getCreatedAt();

            for (MovieCreditEntity c : movieCredits) {
                if (c.getProfilePath() != null) {
                    profilePathMap.put(c.getPersonId(), c.getProfilePath());
                }

                Map<Integer, PersonRecord> target;
                float appearanceWeight;
                switch (c.getRole()) {
                    case MovieCreditEntity.ROLE_ACTOR:
                    case MovieCreditEntity.ROLE_ACTRESS:
                        appearanceWeight = c.getBillingOrder() < 3 ? 1.0f : (c.getBillingOrder() < 8 ? 0.5f : 0f);
                        target = MovieCreditEntity.ROLE_ACTRESS.equals(c.getRole()) ? actressMap : actorMap;
                        break;
                    case MovieCreditEntity.ROLE_DIRECTOR:
                        appearanceWeight = 1.0f;
                        target = directorMap;
                        break;
                    case MovieCreditEntity.ROLE_COMPOSER:
                        appearanceWeight = 1.0f;
                        target = composerMap;
                        break;
                    default:
                        continue;
                }
                if (appearanceWeight <= 0f) continue;

                PersonRecord record = target.get(c.getPersonId());
                if (record == null) {
                    record = new PersonRecord(c.getPersonId(), c.getName(), c.getGender());
                    target.put(c.getPersonId(), record);
                }
                record.addAppearance(appearanceWeight, reactionWeight, isLove, logTime);
            }
        }

        List<TmdbCastDto> actors = findTopCastList(actorMap, profilePathMap, snap.userMeanMu);
        List<TmdbCastDto> actresses = findTopCastList(actressMap, profilePathMap, snap.userMeanMu);
        List<TmdbCastDto> directors = findTopCastList(directorMap, profilePathMap, snap.userMeanMu);
        List<TmdbCastDto> composers = findTopCastList(composerMap, profilePathMap, snap.userMeanMu);

        actorListLiveData.setValue(actors);
        actressListLiveData.setValue(actresses);
        directorListLiveData.setValue(directors);
        composerListLiveData.setValue(composers);

        String favActor = !actors.isEmpty() ? actors.get(0).getName() : NO_DATA;
        String favActress = !actresses.isEmpty() ? actresses.get(0).getName() : NO_DATA;
        String favDirector = !directors.isEmpty() ? directors.get(0).getName() : NO_DATA;
        String favComposer = !composers.isEmpty() ? composers.get(0).getName() : NO_DATA;

        // Only emit again if a favourite actually changed (avoids restarting the stats animation).
        ProfileStats current = profileStats.getValue();
        boolean changed = current == null
                || !favActor.equals(current.favActor)
                || !favActress.equals(current.favActress)
                || !favDirector.equals(current.favDirector)
                || !favComposer.equals(current.favComposer);
        if (changed) {
            profileStats.setValue(new ProfileStats(
                    snap.totalLoggedFilms, snap.hours, snap.inWatchlistCount, snap.watchedCount,
                    snap.reactionCounts, favActor, favActress, favDirector, favComposer));
        }
    }

    private List<TmdbCastDto> findTopCastList(Map<Integer, PersonRecord> map, Map<Integer, String> profilePathMap, double userMeanMu) {
        if (map == null || map.isEmpty()) return new ArrayList<>();

        List<PersonRecord> list = new ArrayList<>(map.values());
        double k = 2.0;

        List<ScoredPerson> eligibleList = new ArrayList<>();
        for (PersonRecord record : list) {
            double score = record.calculateScore(userMeanMu, k);
            if (score > 0) {
                eligibleList.add(new ScoredPerson(record, score));
            }
        }

        if (eligibleList.isEmpty()) return new ArrayList<>();

        Collections.sort(eligibleList, (a, b) -> {
            int scoreComp = Double.compare(b.score, a.score);
            if (scoreComp != 0) return scoreComp;
            int loveComp = Integer.compare(b.record.loveCount, a.record.loveCount);
            if (loveComp != 0) return loveComp;
            return Long.compare(b.record.lastLoggedTime, a.record.lastLoggedTime);
        });

        int limit = Math.min(5, eligibleList.size());
        List<TmdbCastDto> result = new ArrayList<>();
        for (int i = 0; i < limit; i++) {
            PersonRecord r = eligibleList.get(i).record;
            result.add(new TmdbCastDto(
                    r.personId,
                    r.name,
                    r.movieCount + " films",
                    profilePathMap.get(r.personId),
                    r.gender
            ));
        }

        return result;
    }

    private static class ScoredPerson {
        final PersonRecord record;
        final double score;

        ScoredPerson(PersonRecord record, double score) {
            this.record = record;
            this.score = score;
        }
    }
}