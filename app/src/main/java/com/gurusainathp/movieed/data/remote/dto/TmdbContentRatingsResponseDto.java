package com.gurusainathp.movieed.data.remote.dto;

import com.google.gson.annotations.SerializedName;

import java.util.List;

public class TmdbContentRatingsResponseDto {

    @SerializedName("id")
    private int id;

    @SerializedName("results")
    private List<ContentRating> results;

    public int getId() {
        return id;
    }

    public List<ContentRating> getResults() {
        return results;
    }

    public static class ContentRating {

        @SerializedName("iso_3166_1")
        private String iso31661;

        @SerializedName("rating")
        private String rating;

        @SerializedName("descriptors")
        private List<String> descriptors;

        public String getIso31661() {
            return iso31661;
        }

        public String getRating() {
            return rating;
        }

        public List<String> getDescriptors() {
            return descriptors;
        }
    }
}
