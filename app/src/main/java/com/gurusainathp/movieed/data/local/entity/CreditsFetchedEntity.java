package com.gurusainathp.movieed.data.local.entity;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Marks a movie/series whose credits were already downloaded, so we never fetch twice.
 */
@Entity(tableName = "credits_fetched")
public class CreditsFetchedEntity {

    @PrimaryKey
    private final int movieId;
    private final long fetchedAt;

    public CreditsFetchedEntity(int movieId, long fetchedAt) {
        this.movieId = movieId;
        this.fetchedAt = fetchedAt;
    }

    public int getMovieId() {
        return movieId;
    }

    public long getFetchedAt() {
        return fetchedAt;
    }
}