package com.gurusainathp.movieed.data.remote.dto;

import com.google.gson.annotations.SerializedName;
import java.io.Serializable;
import java.util.List;

public class TmdbVideosResponseDto implements Serializable {

    @SerializedName("id")
    private int id;

    @SerializedName("results")
    private List<TmdbVideoDto> results;

    public int getId() {
        return id;
    }

    public List<TmdbVideoDto> getResults() {
        return results;
    }
}
