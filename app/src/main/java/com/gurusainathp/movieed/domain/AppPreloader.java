package com.gurusainathp.movieed.domain;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.gurusainathp.movieed.BuildConfig;
import com.gurusainathp.movieed.R;
import com.gurusainathp.movieed.data.local.entity.MovieLogWithDetails;
import com.gurusainathp.movieed.data.remote.api.TmdbClient;
import com.gurusainathp.movieed.data.remote.dto.TmdbCountryWatchProvidersDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbProviderDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbWatchProvidersResponseDto;
import com.gurusainathp.movieed.data.repository.MovieRepository;
import com.gurusainathp.movieed.ui.HomeViewModel;
import com.gurusainathp.movieed.ui.explore.ExploreViewModel;
import com.gurusainathp.movieed.ui.movie.LocalProviderMapper;
import com.gurusainathp.movieed.ui.profile.ProfileViewModel;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AppPreloader {

    private static final MutableLiveData<Boolean> isPreloadReady = new MutableLiveData<>(false);
    private static final AtomicBoolean isPreloadingStarted = new AtomicBoolean(false);
    private static final ConcurrentHashMap<Long, Set<Integer>> globalMovieProvidersCache = new ConcurrentHashMap<>();

    public static LiveData<Boolean> getIsPreloadReady() {
        return isPreloadReady;
    }

    public static ConcurrentHashMap<Long, Set<Integer>> getGlobalMovieProvidersCache() {
        return globalMovieProvidersCache;
    }

    public static void startPreload(Application application,
                                    HomeViewModel homeViewModel,
                                    ExploreViewModel exploreViewModel,
                                    ProfileViewModel profileViewModel) {

        if (isPreloadingStarted.getAndSet(true)) return;

        Handler mainHandler = new Handler(Looper.getMainLooper());

        // Failsafe timeout guarantee: splash screen never stays longer than 3 seconds
        mainHandler.postDelayed(() -> {
            if (!Boolean.TRUE.equals(isPreloadReady.getValue())) {
                isPreloadReady.setValue(true);
            }
        }, 3000);

        AtomicInteger pendingTasks = new AtomicInteger(3);

        Runnable checkComplete = () -> {
            if (pendingTasks.decrementAndGet() <= 0) {
                mainHandler.removeCallbacksAndMessages(null);
                isPreloadReady.setValue(true);
            }
        };

        // 1. Preload Home Content
        if (homeViewModel != null) {
            homeViewModel.loadHomeContent(BuildConfig.TMDB_API_KEY);
            homeViewModel.getIsLoading().observeForever(loading -> {
                if (Boolean.FALSE.equals(loading)) {
                    checkComplete.run();
                }
            });
        } else {
            pendingTasks.decrementAndGet();
        }

        // 2. Preload Profile & User Logs + Watch Providers
        MovieRepository repository = new MovieRepository(application);
        repository.getAllLogsWithDetails().observeForever(logs -> {
            List<MovieLogWithDetails> userLogs = logs != null ? logs : Collections.emptyList();

            // Preload Watch Providers for all user logs in background under splash screen
            if (!userLogs.isEmpty()) {
                AtomicInteger providerCalls = new AtomicInteger(userLogs.size());
                for (MovieLogWithDetails item : userLogs) {
                    if (item != null && item.movie != null) {
                        long movieId = item.movie.getTmdbId();
                        if (globalMovieProvidersCache.containsKey(movieId)) {
                            if (providerCalls.decrementAndGet() == 0) {
                                checkComplete.run();
                            }
                        } else {
                            TmdbClient.getApiService().getMovieWatchProviders((int) movieId, BuildConfig.TMDB_API_KEY)
                                    .enqueue(new Callback<TmdbWatchProvidersResponseDto>() {
                                        @Override
                                        public void onResponse(@NonNull Call<TmdbWatchProvidersResponseDto> call,
                                                               @NonNull Response<TmdbWatchProvidersResponseDto> response) {
                                            Set<Integer> providerIds = new HashSet<>();
                                            if (response.isSuccessful() && response.body() != null && response.body().getResults() != null) {
                                                TmdbCountryWatchProvidersDto in = response.body().getResults().get("IN");
                                                if (in != null) {
                                                    addProvidersToSet(in.getFlatrate(), providerIds);
                                                    addProvidersToSet(in.getRent(), providerIds);
                                                    addProvidersToSet(in.getBuy(), providerIds);
                                                }
                                            }
                                            globalMovieProvidersCache.put(movieId, providerIds);
                                            if (providerCalls.decrementAndGet() == 0) {
                                                checkComplete.run();
                                            }
                                        }

                                        @Override
                                        public void onFailure(@NonNull Call<TmdbWatchProvidersResponseDto> call, @NonNull Throwable t) {
                                            if (providerCalls.decrementAndGet() == 0) {
                                                checkComplete.run();
                                            }
                                        }
                                    });
                        }
                    } else {
                        if (providerCalls.decrementAndGet() == 0) {
                            checkComplete.run();
                        }
                    }
                }
            } else {
                checkComplete.run();
            }

            // 3. Preload Explore Content with user history seeds
            if (exploreViewModel != null) {
                exploreViewModel.loadExploreMovies(userLogs, true);
                exploreViewModel.getIsLoading().observeForever(loading -> {
                    if (Boolean.FALSE.equals(loading)) {
                        checkComplete.run();
                    }
                });
            } else {
                pendingTasks.decrementAndGet();
            }

            checkComplete.run(); // Profile logs loaded
        });
    }

    private static void addProvidersToSet(List<TmdbProviderDto> list, Set<Integer> targetSet) {
        if (list == null) return;
        for (TmdbProviderDto p : list) {
            if (p != null) {
                targetSet.add(p.getProviderId());
                int localRes = LocalProviderMapper.getLocalDrawableRes(p);
                if (localRes == R.drawable.ic_provider_netflix) targetSet.add(8);
                else if (localRes == R.drawable.ic_provider_prime_video) { targetSet.add(9); targetSet.add(119); }
                else if (localRes == R.drawable.jiohotstar) { targetSet.add(122); targetSet.add(337); }
                else if (localRes == R.drawable.sonyliv) targetSet.add(237);
                else if (localRes == R.drawable.zee5) targetSet.add(232);
                else if (localRes == R.drawable.ic_provider_apple_tv_plus) { targetSet.add(2); targetSet.add(350); }
                else if (localRes == R.drawable.mx_player) targetSet.add(134);
                else if (localRes == R.drawable.ic_provider_youtube_premium) targetSet.add(192);
                else if (localRes == R.drawable.ic_provider_crunchyroll) targetSet.add(283);
                else if (localRes == R.drawable.mubi_logo) targetSet.add(11);
                else if (localRes == R.drawable.ic_provider_lionsgate_plus) targetSet.add(569);
                else if (localRes == R.drawable.ic_provider_paramount_plus) targetSet.add(531);
                else if (localRes == R.drawable.ic_provider_plex) targetSet.add(538);
                else if (localRes == R.drawable.ic_provider_tubi) targetSet.add(73);
            }
        }
    }
}
