package com.gurusainathp.movieed.ui.diary;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.gurusainathp.movieed.BuildConfig;
import com.gurusainathp.movieed.R;
import com.gurusainathp.movieed.data.local.entity.MovieLogWithDetails;
import com.gurusainathp.movieed.data.remote.api.TmdbClient;
import com.gurusainathp.movieed.data.remote.dto.TmdbCountryWatchProvidersDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbProviderDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbWatchProvidersResponseDto;
import com.gurusainathp.movieed.domain.AppPreloader;
import com.gurusainathp.movieed.ui.movie.LocalProviderMapper;
import com.gurusainathp.movieed.ui.movie.MovieDetailsActivity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class DiaryTabFragment extends Fragment implements DiaryFilterBar.DataProvider {

    public static final int TAB_WATCHED = 0;
    public static final int TAB_WATCHLIST = 1;
    private static final String ARG_TAB_TYPE = "arg_tab_type";

    private int tabType = TAB_WATCHED;
    private DiaryViewModel viewModel;
    private DiaryAdapter adapter;
    private RecyclerView rvGrid;
    private TextView tvEmpty;
    private DiaryFilterBar filterBar;

    private List<MovieLogWithDetails> currentAllLogs = new ArrayList<>();
    private final Map<Long, Set<Integer>> movieProvidersMap = AppPreloader.getGlobalMovieProvidersCache();

    public static DiaryTabFragment newInstance(int tabType) {
        DiaryTabFragment fragment = new DiaryTabFragment();
        Bundle args = new Bundle();
        args.putInt(ARG_TAB_TYPE, tabType);
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_diary_tab, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        if (getArguments() != null) {
            tabType = getArguments().getInt(ARG_TAB_TYPE, TAB_WATCHED);
        }

        try {
            viewModel = new ViewModelProvider(requireParentFragment()).get(DiaryViewModel.class);
        } catch (Exception e) {
            viewModel = new ViewModelProvider(requireActivity()).get(DiaryViewModel.class);
        }

        rvGrid = view.findViewById(R.id.rv_tab_grid);
        tvEmpty = view.findViewById(R.id.tv_tab_empty);

        if (tabType == TAB_WATCHED) {
            tvEmpty.setText("No watched films logged yet.");
        } else {
            tvEmpty.setText("Your watchlist is empty.");
        }

        adapter = new DiaryAdapter(item -> {
            if (item != null && item.movie != null) {
                MovieDetailsActivity.launch(
                        requireContext(),
                        item.movie.getTmdbId(),
                        item.movie.getTitle(),
                        item.movie.getPosterPath(),
                        item.movie.isTv()
                );
            }
        }, tabType == TAB_WATCHLIST);

        rvGrid.setLayoutManager(new GridLayoutManager(requireContext(), 3));
        rvGrid.setAdapter(adapter);
        rvGrid.setHasFixedSize(true);

        filterBar = new DiaryFilterBar(view, tabType == TAB_WATCHED, this, state -> applyFilterAndRender());

        observeViewModel();
    }

    private void observeViewModel() {
        viewModel.getDiaryLogs().observe(getViewLifecycleOwner(), logs -> {
            currentAllLogs = logs != null ? logs : new ArrayList<>();
            applyFilterAndRender();
        });
    }

    @Override
    public int getTotalCount() {
        int count = 0;
        for (MovieLogWithDetails item : currentAllLogs) {
            if (item == null || item.log == null) continue;
            boolean isRelevant = (tabType == TAB_WATCHED && item.log.getReaction() != null && !item.log.getReaction().isEmpty())
                    || (tabType == TAB_WATCHLIST && item.log.isWatchlist());
            if (isRelevant) count++;
        }
        return count;
    }

    @Override
    public int getCountForReaction(@Nullable String reaction) {
        int count = 0;
        for (MovieLogWithDetails item : currentAllLogs) {
            if (item == null || item.log == null) continue;
            boolean isRelevant = (tabType == TAB_WATCHED && item.log.getReaction() != null && !item.log.getReaction().isEmpty())
                    || (tabType == TAB_WATCHLIST && item.log.isWatchlist());
            if (!isRelevant) continue;

            if (reaction != null) {
                String r = item.log.getReaction();
                if (r == null || !r.equalsIgnoreCase(reaction)) continue;
            }
            count++;
        }
        return count;
    }

    @Override
    public int getCountForMedia(@NonNull DiaryFilterBar.Media media) {
        int count = 0;
        for (MovieLogWithDetails item : currentAllLogs) {
            if (item == null || item.log == null) continue;
            boolean isRelevant = (tabType == TAB_WATCHED && item.log.getReaction() != null && !item.log.getReaction().isEmpty())
                    || (tabType == TAB_WATCHLIST && item.log.isWatchlist());
            if (!isRelevant) continue;

            if (media == DiaryFilterBar.Media.MOVIES && (item.movie == null || item.movie.isTv())) continue;
            if (media == DiaryFilterBar.Media.SERIES && (item.movie == null || !item.movie.isTv())) continue;
            count++;
        }
        return count;
    }

    @Override
    public int getCountForProvider(int providerId) {
        if (providerId == DiaryFilterBar.State.ALL_PROVIDERS) return getTotalCount();
        int count = 0;
        for (MovieLogWithDetails item : currentAllLogs) {
            if (item == null || item.log == null) continue;
            boolean isRelevant = (tabType == TAB_WATCHED && item.log.getReaction() != null && !item.log.getReaction().isEmpty())
                    || (tabType == TAB_WATCHLIST && item.log.isWatchlist());
            if (!isRelevant) continue;

            boolean has = (item.movie != null && item.movie.hasProvider(providerId));
            if (!has) {
                Set<Integer> providerIds = item.movie != null ? movieProvidersMap.get((long) item.movie.getTmdbId()) : null;
                has = providerIds != null && providerIds.contains(providerId);
            }
            if (has) {
                count++;
            }
        }
        return count;
    }

    private void applyFilterAndRender() {
        DiaryFilterBar.State state = filterBar != null ? filterBar.getState() : DiaryFilterBar.State.defaults();

        List<MovieLogWithDetails> filteredList = new ArrayList<>();
        for (MovieLogWithDetails item : currentAllLogs) {
            if (item == null || item.log == null) continue;

            boolean isRelevant = (tabType == TAB_WATCHED && item.log.getReaction() != null && !item.log.getReaction().isEmpty())
                    || (tabType == TAB_WATCHLIST && item.log.isWatchlist());

            if (!isRelevant) continue;

            // Reaction filter
            if (state.reaction != null) {
                String r = item.log.getReaction();
                if (r == null || !r.equalsIgnoreCase(state.reaction)) continue;
            }

            // Media type filter
            if (state.media == DiaryFilterBar.Media.MOVIES) {
                if (item.movie == null || item.movie.isTv()) continue;
            } else if (state.media == DiaryFilterBar.Media.SERIES) {
                if (item.movie == null || !item.movie.isTv()) continue;
            }

            // Provider filter
            if (state.providerId != DiaryFilterBar.State.ALL_PROVIDERS) {
                boolean has = (item.movie != null && item.movie.hasProvider(state.providerId));
                if (!has) {
                    Set<Integer> providerIds = item.movie != null ? movieProvidersMap.get((long) item.movie.getTmdbId()) : null;
                    has = providerIds != null && providerIds.contains(state.providerId);
                }
                if (!has) continue;
            }

            filteredList.add(item);
        }

        // Sort
        Collections.sort(filteredList, (a, b) -> {
            long timeA = a.log.getUpdatedAt() > 0 ? a.log.getUpdatedAt() : a.log.getCreatedAt();
            long timeB = b.log.getUpdatedAt() > 0 ? b.log.getUpdatedAt() : b.log.getCreatedAt();

            String dateA = a.movie != null && a.movie.getReleaseDate() != null ? a.movie.getReleaseDate() : "";
            String dateB = b.movie != null && b.movie.getReleaseDate() != null ? b.movie.getReleaseDate() : "";

            String titleA = a.movie != null && a.movie.getTitle() != null ? a.movie.getTitle() : "";
            String titleB = b.movie != null && b.movie.getTitle() != null ? b.movie.getTitle() : "";

            if (state.sort == DiaryFilterBar.Sort.RECENT) {
                return Long.compare(timeB, timeA);
            } else if (state.sort == DiaryFilterBar.Sort.NEWEST) {
                return dateB.compareTo(dateA);
            } else if (state.sort == DiaryFilterBar.Sort.OLDEST) {
                return dateA.compareTo(dateB);
            } else if (state.sort == DiaryFilterBar.Sort.TITLE_AZ) {
                return titleA.compareToIgnoreCase(titleB);
            } else if (state.sort == DiaryFilterBar.Sort.TITLE_ZA) {
                return titleB.compareToIgnoreCase(titleA);
            }
            return Long.compare(timeB, timeA);
        });

        adapter.setItems(filteredList);
        if (!filteredList.isEmpty()) {
            tvEmpty.setVisibility(View.GONE);
            rvGrid.setVisibility(View.VISIBLE);
        } else {
            rvGrid.setVisibility(View.GONE);
            tvEmpty.setVisibility(View.VISIBLE);
            if (tabType == TAB_WATCHLIST) {
                tvEmpty.setText("Your watchlist is empty.");
            } else {
                tvEmpty.setText("No watched films matching filters.");
            }
        }
    }
}
