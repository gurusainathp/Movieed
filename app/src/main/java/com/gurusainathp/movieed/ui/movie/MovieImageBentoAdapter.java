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

public class MovieImageBentoAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface OnImageClickListener {
        void onImageClick(int position);
    }

    private static final int VIEW_TYPE_BENTO = 0;
    private static final int VIEW_TYPE_GRID = 1;
    private static final int MAX_VISIBLE = 6;

    private final List<TmdbImageDto> images = new ArrayList<>();
    private final OnImageClickListener listener;

    public MovieImageBentoAdapter(OnImageClickListener listener) {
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
        int totalToDisplay = Math.min(images.size(), MAX_VISIBLE);
        if (totalToDisplay <= 3) {
            return 1;
        } else {
            return 1 + (totalToDisplay - 3);
        }
    }

    @Override
    public int getItemViewType(int position) {
        return position == 0 ? VIEW_TYPE_BENTO : VIEW_TYPE_GRID;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == VIEW_TYPE_BENTO) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_movie_bento_header, parent, false);
            return new BentoViewHolder(view);
        } else {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_movie_image_grid_cell, parent, false);
            return new GridViewHolder(view);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof BentoViewHolder) {
            BentoViewHolder bento = (BentoViewHolder) holder;

            if (!images.isEmpty()) {
                Glide.with(bento.itemView.getContext())
                        .load("https://image.tmdb.org/t/p/w500" + images.get(0).getFilePath())
                        .centerCrop()
                        .into(bento.ivLarge);
                bento.cardLarge.setVisibility(View.VISIBLE);
                bento.cardLarge.setOnClickListener(v -> {
                    if (listener != null) listener.onImageClick(0);
                });
            } else {
                bento.cardLarge.setVisibility(View.GONE);
            }

            if (images.size() > 1) {
                Glide.with(bento.itemView.getContext())
                        .load("https://image.tmdb.org/t/p/w500" + images.get(1).getFilePath())
                        .centerCrop()
                        .into(bento.ivTop);
                bento.cardTop.setVisibility(View.VISIBLE);
                bento.cardTop.setOnClickListener(v -> {
                    if (listener != null) listener.onImageClick(1);
                });
            } else {
                bento.cardTop.setVisibility(View.GONE);
            }

            if (images.size() > 2) {
                Glide.with(bento.itemView.getContext())
                        .load("https://image.tmdb.org/t/p/w500" + images.get(2).getFilePath())
                        .centerCrop()
                        .into(bento.ivBottom);
                bento.cardBottom.setVisibility(View.VISIBLE);

                boolean showMore = (images.size() > MAX_VISIBLE && getItemCount() == 1);
                if (showMore) {
                    int extra = images.size() - MAX_VISIBLE + 1;
                    bento.viewOverlayBottom.setVisibility(View.VISIBLE);
                    bento.tvMoreBottom.setVisibility(View.VISIBLE);
                    bento.tvMoreBottom.setText("+" + extra + " more");
                } else {
                    bento.viewOverlayBottom.setVisibility(View.GONE);
                    bento.tvMoreBottom.setVisibility(View.GONE);
                }

                bento.cardBottom.setOnClickListener(v -> {
                    if (listener != null) listener.onImageClick(2);
                });
            } else {
                bento.cardBottom.setVisibility(View.GONE);
            }

            bento.itemView.post(() -> {
                int totalWidth = bento.itemView.getWidth();
                if (totalWidth > 0) {
                    int unitWidth = totalWidth / 3;
                    ViewGroup.LayoutParams largeParams = bento.cardLarge.getLayoutParams();
                    largeParams.height = unitWidth * 2;
                    bento.cardLarge.setLayoutParams(largeParams);

                    ViewGroup.LayoutParams topParams = bento.cardTop.getLayoutParams();
                    topParams.height = unitWidth;
                    bento.cardTop.setLayoutParams(topParams);

                    ViewGroup.LayoutParams botParams = bento.cardBottom.getLayoutParams();
                    botParams.height = unitWidth;
                    bento.cardBottom.setLayoutParams(botParams);
                }
            });

        } else if (holder instanceof GridViewHolder) {
            GridViewHolder grid = (GridViewHolder) holder;
            int imageIndex = position + 2;
            if (imageIndex < images.size()) {
                TmdbImageDto image = images.get(imageIndex);
                Glide.with(grid.itemView.getContext())
                        .load("https://image.tmdb.org/t/p/w500" + image.getFilePath())
                        .centerCrop()
                        .into(grid.ivGrid);

                grid.itemView.post(() -> {
                    int width = grid.itemView.getWidth();
                    if (width > 0) {
                        ViewGroup.LayoutParams params = grid.itemView.getLayoutParams();
                        params.height = width;
                        grid.itemView.setLayoutParams(params);
                    }
                });

                boolean showMore = (imageIndex == MAX_VISIBLE - 1) && (images.size() > MAX_VISIBLE);
                if (showMore) {
                    int extra = images.size() - MAX_VISIBLE + 1;
                    grid.viewOverlay.setVisibility(View.VISIBLE);
                    grid.tvMore.setVisibility(View.VISIBLE);
                    grid.tvMore.setText("+" + extra + " more");
                } else {
                    grid.viewOverlay.setVisibility(View.GONE);
                    grid.tvMore.setVisibility(View.GONE);
                }

                grid.itemView.setOnClickListener(v -> {
                    if (listener != null) listener.onImageClick(imageIndex);
                });
            }
        }
    }

    static class BentoViewHolder extends RecyclerView.ViewHolder {
        View cardLarge, cardTop, cardBottom;
        ImageView ivLarge, ivTop, ivBottom;
        View viewOverlayBottom;
        TextView tvMoreBottom;

        BentoViewHolder(@NonNull View itemView) {
            super(itemView);
            cardLarge = itemView.findViewById(R.id.card_bento_large);
            cardTop = itemView.findViewById(R.id.card_bento_top);
            cardBottom = itemView.findViewById(R.id.card_bento_bottom);
            ivLarge = itemView.findViewById(R.id.iv_bento_large);
            ivTop = itemView.findViewById(R.id.iv_bento_top);
            ivBottom = itemView.findViewById(R.id.iv_bento_bottom);
            viewOverlayBottom = itemView.findViewById(R.id.view_overlay_bottom);
            tvMoreBottom = itemView.findViewById(R.id.tv_more_count_bottom);
        }
    }

    static class GridViewHolder extends RecyclerView.ViewHolder {
        ImageView ivGrid;
        View viewOverlay;
        TextView tvMore;

        GridViewHolder(@NonNull View itemView) {
            super(itemView);
            ivGrid = itemView.findViewById(R.id.iv_grid_image);
            viewOverlay = itemView.findViewById(R.id.view_overlay);
            tvMore = itemView.findViewById(R.id.tv_more_count);
        }
    }
}
