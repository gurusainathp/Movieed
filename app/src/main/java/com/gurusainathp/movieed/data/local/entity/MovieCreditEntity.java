package com.gurusainathp.movieed.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;

/**
 * One person's role on one movie/series. Only the credits that matter for taste are stored:
 * top-billed cast, directors and composers.
 * movieId is the TMDB id of the movie or series (same key as MovieEntity.tmdbId).
 */
@Entity(
        tableName = "movie_credits",
        primaryKeys = {"movieId", "personId", "role"},
        indices = {@Index("personId")}
)
public class MovieCreditEntity {

    public static final String ROLE_ACTOR = "ACTOR";
    public static final String ROLE_ACTRESS = "ACTRESS";
    public static final String ROLE_DIRECTOR = "DIRECTOR";
    public static final String ROLE_COMPOSER = "COMPOSER";

    private final int movieId;
    private final int personId;
    @NonNull
    private final String role;
    private final String name;
    private final int billingOrder;   // 0 = top billed (cast only, 0 for crew)
    private final int gender;         // TMDB: 1 = female, 2 = male, 0 = unknown
    private final String profilePath;

    public MovieCreditEntity(int movieId, int personId, @NonNull String role, String name,
                             int billingOrder, int gender, String profilePath) {
        this.movieId = movieId;
        this.personId = personId;
        this.role = role;
        this.name = name;
        this.billingOrder = billingOrder;
        this.gender = gender;
        this.profilePath = profilePath;
    }

    public int getMovieId() {
        return movieId;
    }

    public int getPersonId() {
        return personId;
    }

    @NonNull
    public String getRole() {
        return role;
    }

    public String getName() {
        return name;
    }

    public int getBillingOrder() {
        return billingOrder;
    }

    public int getGender() {
        return gender;
    }

    public String getProfilePath() {
        return profilePath;
    }
}