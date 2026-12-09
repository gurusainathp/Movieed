package com.gurusainathp.movieed.data.remote.dto;

import com.google.gson.annotations.SerializedName;
import java.io.Serializable;

public class TmdbImageDto implements Serializable {
    @SerializedName("file_path")
    private String filePath;

    @SerializedName("aspect_ratio")
    private double aspectRatio;

    @SerializedName("height")
    private int height;

    @SerializedName("width")
    private int width;

    @SerializedName("vote_average")
    private double voteAverage;

    @SerializedName("vote_count")
    private int voteCount;

    public String getFilePath() {
        return filePath;
    }

    public double getAspectRatio() {
        return aspectRatio;
    }

    public int getHeight() {
        return height;
    }

    public int getWidth() {
        return width;
    }

    public double getVoteAverage() {
        return voteAverage;
    }

    public int getVoteCount() {
        return voteCount;
    }
}
