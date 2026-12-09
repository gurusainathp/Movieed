package com.gurusainathp.movieed.ui.movie;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.card.MaterialCardView;
import com.gurusainathp.movieed.R;
import com.gurusainathp.movieed.data.remote.dto.TmdbImageDto;

import java.util.ArrayList;
import java.util.List;

public class FilmstripAdapter extends RecyclerView.Adapter<FilmstripAdapter.ViewHolder> {

    public interface OnThumbnailClickListener {
        void onThumbnailClick(int position);
    }

    private final List<TmdbImageDto> images = new ArrayList<>();
    private final OnThumbnailClickListener listener;
    private int selectedIndex = 0;

    public FilmstripAdapter(OnThumbnailClickListener listener) {
        this.listener = listener;
    }

    public void setImages(List<TmdbImageDto> newImages) {
        images.clear();
        if (newImages != null) {
            images.addAll(newImages);
        }
        notifyDataSetChanged();
    }

    public void setSelectedIndex(int index) {
        if (selectedIndex != index) {
            int oldIndex = selectedIndex;
            selectedIndex = index;
            notifyItemChanged(oldIndex);
            notifyItemChanged(selectedIndex);
        }
    }

    @Override
    public int getItemCount() {
        return images.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_filmstrip_thumbnail, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        TmdbImageDto image = images.get(position);
        Glide.with(holder.itemView.getContext())
                .load("https://image.tmdb.org/t/p/w200" + image.getFilePath())
                .centerCrop()
                .into(holder.ivThumb);

        boolean isSelected = (position == selectedIndex);
        if (isSelected) {
            holder.cardView.setStrokeWidth(4);
            holder.cardView.setStrokeColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.movieed_primary));
            holder.ivThumb.setAlpha(1.0f);
        } else {
            holder.cardView.setStrokeWidth(0);
            holder.ivThumb.setAlpha(0.4f);
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onThumbnailClick(position);
            }
        });
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        MaterialCardView cardView;
        ImageView ivThumb;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            cardView = itemView.findViewById(R.id.card_filmstrip_item);
            ivThumb = itemView.findViewById(R.id.iv_filmstrip_thumb);
        }
    }
}
