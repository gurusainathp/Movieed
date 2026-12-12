package com.gurusainathp.movieed.data.remote.dto;

import com.google.gson.annotations.SerializedName;

import java.util.List;

public class TmdbReleaseDatesResponseDto {

    @SerializedName("id")
    private int id;

    @SerializedName("results")
    private List<CountryReleaseDates> results;

    public int getId() {
        return id;
    }

    public List<CountryReleaseDates> getResults() {
        return results;
    }

    public static class CountryReleaseDates {

        @SerializedName("iso_3166_1")
        private String iso31661;

        @SerializedName("release_dates")
        private List<ReleaseDate> releaseDates;

        public String getIso31661() {
            return iso31661;
        }

        public List<ReleaseDate> getReleaseDates() {
            return releaseDates;
        }
    }

    public static class ReleaseDate {

        @SerializedName("certification")
        private String certification;

        @SerializedName("descriptors")
        private List<String> descriptors;

        @SerializedName("iso_639_1")
        private String iso6391;

        @SerializedName("note")
        private String note;

        @SerializedName("release_date")
        private String releaseDate;

        @SerializedName("type")
        private int type;

        public String getCertification() {
            return certification;
        }

        public List<String> getDescriptors() {
            return descriptors;
        }

        public String getIso6391() {
            return iso6391;
        }

        public String getNote() {
            return note;
        }

        public String getReleaseDate() {
            return releaseDate;
        }

        public int getType() {
            return type;
        }
    }
}
