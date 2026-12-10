package com.gurusainathp.movieed.data.remote.dto;

import com.google.gson.annotations.SerializedName;
import java.io.Serializable;

public class TmdbVideoDto implements Serializable {

    @SerializedName("id")
    private String id;

    @SerializedName("iso_639_1")
    private String isoLanguage;

    @SerializedName("iso_3166_1")
    private String isoCountry;

    @SerializedName("name")
    private String name;

    @SerializedName("key")
    private String key;

    @SerializedName("site")
    private String site;

    @SerializedName("size")
    private int size;

    @SerializedName("type")
    private String type;

    @SerializedName("official")
    private Boolean official;

    @SerializedName("published_at")
    private String publishedAt;

    public String getId() {
        return id;
    }

    public String getIsoLanguage() {
        return isoLanguage;
    }

    public String getIsoCountry() {
        return isoCountry;
    }

    public String getName() {
        return name;
    }

    public String getKey() {
        return key;
    }

    public String getSite() {
        return site;
    }

    public int getSize() {
        return size;
    }

    public String getType() {
        return type;
    }

    public Boolean getOfficial() {
        return official;
    }

    public String getPublishedAt() {
        return publishedAt;
    }
}
