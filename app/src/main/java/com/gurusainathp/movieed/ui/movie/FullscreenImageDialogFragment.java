package com.gurusainathp.movieed.ui.movie;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.viewpager2.widget.ViewPager2;

import com.gurusainathp.movieed.R;
import com.gurusainathp.movieed.data.remote.dto.TmdbImageDto;

import java.util.ArrayList;
import java.util.List;

public class FullscreenImageDialogFragment extends DialogFragment {

    private static final String ARG_IMAGES = "arg_images";
    private static final String ARG_INITIAL_INDEX = "arg_initial_index";

    public static FullscreenImageDialogFragment newInstance(List<TmdbImageDto> images, int initialIndex) {
        FullscreenImageDialogFragment fragment = new FullscreenImageDialogFragment();
        Bundle args = new Bundle();
        args.putSerializable(ARG_IMAGES, new ArrayList<>(images));
        args.putInt(ARG_INITIAL_INDEX, initialIndex);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(DialogFragment.STYLE_NORMAL, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.dialog_fullscreen_images, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        ViewPager2 viewPager = view.findViewById(R.id.view_pager_images);
        ImageButton btnClose = view.findViewById(R.id.btn_close_fullscreen);
        TextView tvCounter = view.findViewById(R.id.tv_image_counter);

        List<TmdbImageDto> rawImages = (List<TmdbImageDto>) (getArguments() != null ? getArguments().getSerializable(ARG_IMAGES) : null);
        int initialIndex = getArguments() != null ? getArguments().getInt(ARG_INITIAL_INDEX, 0) : 0;

        List<TmdbImageDto> images = rawImages != null ? rawImages : new ArrayList<>();

        FullscreenImagePagerAdapter adapter = new FullscreenImagePagerAdapter();
        adapter.setImages(images);
        viewPager.setAdapter(adapter);

        if (initialIndex >= 0 && initialIndex < images.size()) {
            viewPager.setCurrentItem(initialIndex, false);
        }

        updateCounter(tvCounter, initialIndex + 1, images.size());

        viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                super.onPageSelected(position);
                updateCounter(tvCounter, position + 1, images.size());
            }
        });

        btnClose.setOnClickListener(v -> dismiss());
    }

    private void updateCounter(TextView tvCounter, int current, int total) {
        if (tvCounter != null) {
            tvCounter.setText(current + " / " + total);
        }
    }
}
