package com.gurusainathp.movieed.ui.movie;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.card.MaterialCardView;
import com.gurusainathp.movieed.R;
import com.gurusainathp.movieed.data.remote.dto.TmdbVideoDto;

import java.util.ArrayList;
import java.util.List;

public class VideoThumbnailAdapter extends RecyclerView.Adapter<VideoThumbnailAdapter.VideoViewHolder> {

    public interface OnVideoClickListener {
        void onVideoClick(int position, TmdbVideoDto video);
    }

    private final List<TmdbVideoDto> videos = new ArrayList<>();
    private final OnVideoClickListener listener;
    private int selectedPosition = 0;

    public VideoThumbnailAdapter(OnVideoClickListener listener) {
        this.listener = listener;
    }

    public void setVideos(List<TmdbVideoDto> newVideos) {
        videos.clear();
        if (newVideos != null) {
            videos.addAll(newVideos);
        }
        selectedPosition = 0;
        notifyDataSetChanged();
    }

    public void setSelectedPosition(int position) {
        if (position >= 0 && position < videos.size() && position != selectedPosition) {
            int previous = selectedPosition;
            selectedPosition = position;
            notifyItemChanged(previous);
            notifyItemChanged(selectedPosition);
        }
    }

    public int getSelectedPosition() {
        return selectedPosition;
    }

    @NonNull
    @Override
    public VideoViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_video_thumbnail, parent, false);
        return new VideoViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull VideoViewHolder holder, int position) {
        TmdbVideoDto video = videos.get(position);
        boolean isSelected = position == selectedPosition;
        holder.bind(video, isSelected, v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) {
                setSelectedPosition(pos);
                if (listener != null) {
                    listener.onVideoClick(pos, video);
                }
            }
        });
    }

    @Override
    public int getItemCount() {
        return videos.size();
    }

    static class VideoViewHolder extends RecyclerView.ViewHolder {
        private final MaterialCardView cardView;
        private final ImageView ivThumb;
        private final TextView tvBadge;
        private final View vActiveBorder;

        public VideoViewHolder(@NonNull View itemView) {
            super(itemView);
            cardView = itemView.findViewById(R.id.card_video_thumb);
            ivThumb = itemView.findViewById(R.id.iv_thumb_image);
            tvBadge = itemView.findViewById(R.id.tv_thumb_badge);
            vActiveBorder = itemView.findViewById(R.id.v_active_border);
        }

        public void bind(TmdbVideoDto video, boolean isSelected, View.OnClickListener clickListener) {
            String thumbnailUrl = "https://img.youtube.com/vi/" + video.getKey() + "/hqdefault.jpg";
            Glide.with(itemView.getContext())
                    .load(thumbnailUrl)
                    .centerCrop()
                    .into(ivThumb);

            String type = video.getType();
            if (type != null && !type.trim().isEmpty()) {
                tvBadge.setText(type.toUpperCase());
                tvBadge.setVisibility(View.VISIBLE);
            } else {
                tvBadge.setVisibility(View.GONE);
            }

            if (isSelected) {
                cardView.setStrokeColor(ContextCompat.getColor(itemView.getContext(), R.color.movieed_primary));
                cardView.setStrokeWidth(4);
                if (vActiveBorder != null) vActiveBorder.setVisibility(View.VISIBLE);
            } else {
                cardView.setStrokeColor(ContextCompat.getColor(itemView.getContext(), R.color.movieed_border));
                cardView.setStrokeWidth(2);
                if (vActiveBorder != null) vActiveBorder.setVisibility(View.GONE);
            }

            itemView.setOnClickListener(clickListener);
        }
    }
}
