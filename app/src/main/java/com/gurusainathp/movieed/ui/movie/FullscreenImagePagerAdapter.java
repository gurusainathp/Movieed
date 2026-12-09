package com.gurusainathp.movieed.ui.movie;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.gurusainathp.movieed.R;
import com.gurusainathp.movieed.data.remote.dto.TmdbImageDto;

import java.util.ArrayList;
import java.util.List;

public class FullscreenImagePagerAdapter extends RecyclerView.Adapter<FullscreenImagePagerAdapter.ViewHolder> {

    private final List<TmdbImageDto> images = new ArrayList<>();

    public void setImages(List<TmdbImageDto> newImages) {
        images.clear();
        if (newImages != null) {
            images.addAll(newImages);
        }
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        return images.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_fullscreen_image, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        TmdbImageDto image = images.get(position);
        Glide.with(holder.itemView.getContext())
                .load("https://image.tmdb.org/t/p/w1280" + image.getFilePath())
                .into(holder.ivFullscreenImage);
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        ImageView ivFullscreenImage;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            ivFullscreenImage = itemView.findViewById(R.id.iv_fullscreen_image);
        }
    }
}
