package com.gurusainathp.movieed.data.remote.dto;

import com.google.gson.annotations.SerializedName;

import java.util.List;

public class TmdbKeywordsResponseDto {

    @SerializedName("id")
    private int id;

    // Movie endpoint uses "keywords", TV endpoint uses "results".
    @SerializedName(value = "keywords", alternate = {"results"})
    private List<Keyword> keywords;

    public int getId() {
        return id;
    }

    public List<Keyword> getKeywords() {
        return keywords;
    }

    public static class Keyword {

        @SerializedName("id")
        private int id;

        @SerializedName("name")
        private String name;

        public int getId() {
            return id;
        }

        public String getName() {
            return name;
        }
    }
}
