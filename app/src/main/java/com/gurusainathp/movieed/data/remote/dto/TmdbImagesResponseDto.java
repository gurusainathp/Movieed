package com.gurusainathp.movieed.data.remote.dto;

import com.google.gson.annotations.SerializedName;
import java.io.Serializable;
import java.util.List;

public class TmdbImagesResponseDto implements Serializable {
    @SerializedName("id")
    private int id;

    @SerializedName("backdrops")
    private List<TmdbImageDto> backdrops;

    @SerializedName("posters")
    private List<TmdbImageDto> posters;

    @SerializedName("logos")
    private List<TmdbImageDto> logos;

    @SerializedName("profiles")
    private List<TmdbImageDto> profiles;

    public int getId() {
        return id;
    }

    public List<TmdbImageDto> getBackdrops() {
        return backdrops;
    }

    public List<TmdbImageDto> getPosters() {
        return posters;
    }

    public List<TmdbImageDto> getLogos() {
        return logos;
    }

    public List<TmdbImageDto> getProfiles() {
        return profiles;
    }
}
