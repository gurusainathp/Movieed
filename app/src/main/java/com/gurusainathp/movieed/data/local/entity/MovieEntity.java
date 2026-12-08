package com.gurusainathp.movieed.data.local.entity;

import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

import java.util.Objects;

@Entity(tableName = "movies")
public class MovieEntity {

    @PrimaryKey
    private int tmdbId;
    private String title;
    private String overview;
    private String releaseDate;
    private String posterPath;
    private String backdropPath;
    private int runtime;
    private long lastUpdated;
    private String genreIds;
    private String originalLanguage;
    private double voteAverage;
    private boolean isTv;

    public MovieEntity(int tmdbId, String title, String overview, String releaseDate,
                       String posterPath, String backdropPath, int runtime, long lastUpdated,
                       String genreIds, String originalLanguage, double voteAverage, boolean isTv) {
        this.tmdbId = tmdbId;
        this.title = title;
        this.overview = overview;
        this.releaseDate = releaseDate;
        this.posterPath = posterPath;
        this.backdropPath = backdropPath;
        this.runtime = runtime;
        this.lastUpdated = lastUpdated;
        this.genreIds = genreIds;
        this.originalLanguage = originalLanguage;
        this.voteAverage = voteAverage;
        this.isTv = isTv;
    }

    @Ignore
    public MovieEntity(int tmdbId, String title, String overview, String releaseDate,
                       String posterPath, String backdropPath, int runtime, long lastUpdated,
                       String genreIds, String originalLanguage, double voteAverage) {
        this(tmdbId, title, overview, releaseDate, posterPath, backdropPath, runtime, lastUpdated, genreIds, originalLanguage, voteAverage, false);
    }

    @Ignore
    public MovieEntity(int tmdbId, String title, String overview, String releaseDate,
                       String posterPath, String backdropPath, int runtime, long lastUpdated,
                       String genreIds, String originalLanguage) {
        this(tmdbId, title, overview, releaseDate, posterPath, backdropPath, runtime, lastUpdated, genreIds, originalLanguage, 0.0, false);
    }

    @Ignore
    public MovieEntity(int tmdbId, String title, String overview, String releaseDate,
                       String posterPath, String backdropPath, int runtime, long lastUpdated) {
        this(tmdbId, title, overview, releaseDate, posterPath, backdropPath, runtime, lastUpdated, null, null, 0.0, false);
    }

    public int getTmdbId() { return tmdbId; }
    public void setTmdbId(int tmdbId) { this.tmdbId = tmdbId; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getOverview() { return overview; }
    public void setOverview(String overview) { this.overview = overview; }

    public String getReleaseDate() { return releaseDate; }
    public void setReleaseDate(String releaseDate) { this.releaseDate = releaseDate; }

    public String getPosterPath() { return posterPath; }
    public void setPosterPath(String posterPath) { this.posterPath = posterPath; }

    public String getBackdropPath() { return backdropPath; }
    public void setBackdropPath(String backdropPath) { this.backdropPath = backdropPath; }

    public int getRuntime() { return runtime; }
    public void setRuntime(int runtime) { this.runtime = runtime; }

    public long getLastUpdated() { return lastUpdated; }
    public void setLastUpdated(long lastUpdated) { this.lastUpdated = lastUpdated; }

    public String getGenreIds() { return genreIds; }
    public void setGenreIds(String genreIds) { this.genreIds = genreIds; }

    public String getOriginalLanguage() { return originalLanguage; }
    public void setOriginalLanguage(String originalLanguage) { this.originalLanguage = originalLanguage; }

    public double getVoteAverage() { return voteAverage; }
    public void setVoteAverage(double voteAverage) { this.voteAverage = voteAverage; }

    public boolean isTv() { return isTv; }
    public void setTv(boolean tv) { isTv = tv; }

    private String providerIds;
    public String getProviderIds() { return providerIds; }
    public void setProviderIds(String providerIds) { this.providerIds = providerIds; }

    public java.util.Set<Integer> getProviderIdSet() {
        java.util.Set<Integer> set = new java.util.HashSet<>();
        if (providerIds == null || providerIds.trim().isEmpty()) return set;
        for (String part : providerIds.split(",")) {
            try {
                set.add(Integer.parseInt(part.trim()));
            } catch (NumberFormatException ignored) {}
        }
        return set;
    }

    public boolean hasProvider(int providerId) {
        if (providerIds == null || providerIds.isEmpty()) return false;
        for (String part : providerIds.split(",")) {
            try {
                if (Integer.parseInt(part.trim()) == providerId) return true;
            } catch (NumberFormatException ignored) {}
        }
        return false;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        MovieEntity that = (MovieEntity) o;
        return tmdbId == that.tmdbId;
    }

    @Override
    public int hashCode() {
        return Objects.hash(tmdbId);
    }
}
