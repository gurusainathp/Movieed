package com.gurusainathp.movieed.data.local.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;

import com.gurusainathp.movieed.data.local.entity.CreditsFetchedEntity;
import com.gurusainathp.movieed.data.local.entity.MovieCreditEntity;

import java.util.List;

@Dao
public abstract class MovieCreditDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public abstract void insertCredits(List<MovieCreditEntity> credits);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public abstract void insertFetched(CreditsFetchedEntity fetched);

    /**
     * Credits and the "fetched" marker are written together or not at all.
     */
    @Transaction
    public void saveCredits(int movieId, List<MovieCreditEntity> credits) {
        if (credits != null && !credits.isEmpty()) {
            insertCredits(credits);
        }
        insertFetched(new CreditsFetchedEntity(movieId, System.currentTimeMillis()));
    }

    @Query("SELECT * FROM movie_credits")
    public abstract LiveData<List<MovieCreditEntity>> observeAllCredits();

    @Query("SELECT movieId FROM credits_fetched")
    public abstract List<Integer> getFetchedMovieIds();

    @Query("SELECT COUNT(*) FROM credits_fetched WHERE movieId = :movieId")
    public abstract int countFetched(int movieId);
}