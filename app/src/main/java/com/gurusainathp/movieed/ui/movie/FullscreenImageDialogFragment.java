package com.gurusainathp.movieed.ui.movie;

import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.LinearSmoothScroller;
import androidx.recyclerview.widget.RecyclerView;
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
        RecyclerView rvFilmstrip = view.findViewById(R.id.rv_filmstrip);
        ImageButton btnClose = view.findViewById(R.id.btn_close_fullscreen);
        TextView tvCounter = view.findViewById(R.id.tv_image_counter);

        List<TmdbImageDto> rawImages = (List<TmdbImageDto>) (getArguments() != null ? getArguments().getSerializable(ARG_IMAGES) : null);
        int initialIndex = getArguments() != null ? getArguments().getInt(ARG_INITIAL_INDEX, 0) : 0;

        List<TmdbImageDto> images = rawImages != null ? rawImages : new ArrayList<>();

        FullscreenImagePagerAdapter adapter = new FullscreenImagePagerAdapter();
        adapter.setImages(images);
        viewPager.setAdapter(adapter);

        final FilmstripAdapter[] adapterHolder = new FilmstripAdapter[1];
        adapterHolder[0] = new FilmstripAdapter(position -> {
            viewPager.setCurrentItem(position, true);
            adapterHolder[0].setSelectedIndex(position);
            smoothScrollToCenter(rvFilmstrip, position);
        });
        FilmstripAdapter filmstripAdapter = adapterHolder[0];

        rvFilmstrip.setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
        rvFilmstrip.setAdapter(filmstripAdapter);
        filmstripAdapter.setImages(images);
        filmstripAdapter.setSelectedIndex(initialIndex);

        rvFilmstrip.post(() -> {
            int rvWidth = rvFilmstrip.getWidth();
            int itemWidth = (int) (64 * getResources().getDisplayMetrics().density); // 56dp item + 8dp total horizontal margins
            int padding = (rvWidth - itemWidth) / 2;
            rvFilmstrip.setPadding(Math.max(0, padding), 0, Math.max(0, padding), 0);
            rvFilmstrip.setClipToPadding(false);
            smoothScrollToCenter(rvFilmstrip, initialIndex);
        });

        if (initialIndex >= 0 && initialIndex < images.size()) {
            viewPager.setCurrentItem(initialIndex, false);
        }

        updateCounter(tvCounter, initialIndex + 1, images.size());

        viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                super.onPageSelected(position);
                updateCounter(tvCounter, position + 1, images.size());
                filmstripAdapter.setSelectedIndex(position);
                smoothScrollToCenter(rvFilmstrip, position);
            }
        });

        btnClose.setOnClickListener(v -> dismiss());
    }

    private void smoothScrollToCenter(RecyclerView recyclerView, int position) {
        LinearSmoothScroller smoothScroller = new LinearSmoothScroller(recyclerView.getContext()) {
            @Override
            public int calculateDtToFit(int viewStart, int viewEnd, int boxStart, int boxEnd, int snapPreference) {
                return (boxStart + (boxEnd - boxStart) / 2) - (viewStart + (viewEnd - viewStart) / 2);
            }

            @Override
            protected float calculateSpeedPerPixel(DisplayMetrics displayMetrics) {
                return 60f / displayMetrics.densityDpi;
            }
        };
        smoothScroller.setTargetPosition(position);
        if (recyclerView.getLayoutManager() != null) {
            recyclerView.getLayoutManager().startSmoothScroll(smoothScroller);
        }
    }

    private void updateCounter(TextView tvCounter, int current, int total) {
        if (tvCounter != null) {
            tvCounter.setText(current + " / " + total);
        }
    }
}
