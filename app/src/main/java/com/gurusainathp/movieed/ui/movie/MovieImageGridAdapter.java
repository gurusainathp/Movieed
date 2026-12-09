package com.gurusainathp.movieed.ui.movie;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.gurusainathp.movieed.R;
import com.gurusainathp.movieed.data.remote.dto.TmdbImageDto;

import java.util.ArrayList;
import java.util.List;

public class MovieImageGridAdapter extends RecyclerView.Adapter<MovieImageGridAdapter.ViewHolder> {

    public interface OnImageClickListener {
        void onImageClick(int position);
    }

    private final List<TmdbImageDto> images = new ArrayList<>();
    private final OnImageClickListener listener;
    private static final int MAX_VISIBLE = 6;

    public MovieImageGridAdapter(OnImageClickListener listener) {
        this.listener = listener;
    }

    public void setImages(List<TmdbImageDto> newImages) {
        images.clear();
        if (newImages != null) {
            images.addAll(newImages);
        }
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        if (images.isEmpty()) return 0;
        return Math.min(images.size(), MAX_VISIBLE);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_movie_image_grid_cell, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        TmdbImageDto image = images.get(position);
        Glide.with(holder.itemView.getContext())
                .load("https://image.tmdb.org/t/p/w500" + image.getFilePath())
                .into(holder.ivGridImage);

        holder.itemView.post(() -> {
            int width = holder.itemView.getWidth();
            if (width > 0) {
                ViewGroup.LayoutParams params = holder.itemView.getLayoutParams();
                params.height = width; // Make thumbnails perfectly square
                holder.itemView.setLayoutParams(params);
            }
        });

        boolean showMoreOverlay = (position == MAX_VISIBLE - 1) && (images.size() > MAX_VISIBLE);
        if (showMoreOverlay) {
            int extraCount = images.size() - MAX_VISIBLE + 1;
            holder.viewOverlay.setVisibility(View.VISIBLE);
            holder.tvMoreCount.setVisibility(View.VISIBLE);
            holder.tvMoreCount.setText("+" + extraCount + " more");
        } else {
            holder.viewOverlay.setVisibility(View.GONE);
            holder.tvMoreCount.setVisibility(View.GONE);
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onImageClick(position);
            }
        });
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        ImageView ivGridImage;
        View viewOverlay;
        TextView tvMoreCount;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            ivGridImage = itemView.findViewById(R.id.iv_grid_image);
            viewOverlay = itemView.findViewById(R.id.view_overlay);
            tvMoreCount = itemView.findViewById(R.id.tv_more_count);
        }
    }
}
