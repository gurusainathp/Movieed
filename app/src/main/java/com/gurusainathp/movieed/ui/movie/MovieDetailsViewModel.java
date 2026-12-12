package com.gurusainathp.movieed.ui.movie;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.gurusainathp.movieed.BuildConfig;
import com.gurusainathp.movieed.data.local.entity.MovieEntity;
import com.gurusainathp.movieed.data.local.entity.MovieLogEntity;
import com.gurusainathp.movieed.data.remote.api.TmdbClient;
import com.gurusainathp.movieed.data.remote.dto.TmdbCastDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbContentRatingsResponseDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbCountryWatchProvidersDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbCreditsResponseDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbCrewDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbKeywordsResponseDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbMovieDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbMovieResponseDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbProviderDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbReleaseDatesResponseDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbVideoDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbVideosResponseDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbWatchProvidersResponseDto;
import com.gurusainathp.movieed.data.remote.dto.WatchProviderItem;
import com.gurusainathp.movieed.data.repository.MovieRepository;
import com.gurusainathp.movieed.domain.AppPreloader;
import com.gurusainathp.movieed.domain.util.ContentAdvisoryHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class MovieDetailsViewModel extends AndroidViewModel {

    private final MovieRepository repository;
    private final MutableLiveData<TmdbMovieDto> tmdbMovieDetails = new MutableLiveData<>();
    private final MutableLiveData<List<TmdbCastDto>> castList = new MutableLiveData<>();
    private final MutableLiveData<List<TmdbCrewDto>> crewList = new MutableLiveData<>();
    private final MutableLiveData<List<WatchProviderItem>> providerList = new MutableLiveData<>();
    private final MutableLiveData<List<TmdbMovieDto>> recommendationList = new MutableLiveData<>();
    private final MutableLiveData<List<com.gurusainathp.movieed.data.remote.dto.TmdbImageDto>> imageList = new MutableLiveData<>();
    private final MutableLiveData<List<TmdbVideoDto>> videoList = new MutableLiveData<>();
    private final MutableLiveData<ContentAdvisoryHelper.ResolvedAdvisory> contentAdvisory = new MutableLiveData<>();
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();

    private int advisoryRequestId = 0;
    private ContentAdvisoryHelper.AdvisoryData latestAdvisoryData =
            new ContentAdvisoryHelper.AdvisoryData(null, new ArrayList<>(), ContentAdvisoryHelper.Severity.UNKNOWN);
    private List<String> latestKeywordWarnings = new ArrayList<>();

    public MovieDetailsViewModel(@NonNull Application application) {
        super(application);
        repository = new MovieRepository(application);
    }

    public LiveData<TmdbMovieDto> getTmdbMovieDetails() {
        return tmdbMovieDetails;
    }

    public LiveData<List<TmdbCastDto>> getCastList() {
        return castList;
    }

    public LiveData<List<TmdbCrewDto>> getCrewList() {
        return crewList;
    }

    public LiveData<List<WatchProviderItem>> getProviderList() {
        return providerList;
    }

    public LiveData<List<TmdbMovieDto>> getRecommendationList() {
        return recommendationList;
    }

    public LiveData<List<com.gurusainathp.movieed.data.remote.dto.TmdbImageDto>> getImageList() {
        return imageList;
    }

    public LiveData<List<TmdbVideoDto>> getVideoList() {
        return videoList;
    }

    public LiveData<ContentAdvisoryHelper.ResolvedAdvisory> getContentAdvisory() {
        return contentAdvisory;
    }

    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    public LiveData<MovieEntity> getMovieByTmdbId(int tmdbId) {
        return repository.getMovieByTmdbId(tmdbId);
    }

    public LiveData<List<MovieLogEntity>> getLogsForMovie(long movieId) {
        return repository.getLogsForMovie(movieId);
    }

    public void fetchMovieDetails(int tmdbId, boolean isTv) {
        loadDetails(tmdbId, isTv, true);
    }

    private void loadDetails(int tmdbId, boolean isTv, boolean allowFallback) {
        final int requestId = ++advisoryRequestId;
        latestAdvisoryData = new ContentAdvisoryHelper.AdvisoryData(
                null, new ArrayList<>(), ContentAdvisoryHelper.Severity.UNKNOWN);
        latestKeywordWarnings = new ArrayList<>();

        Call<TmdbMovieDto> detailsCall = isTv ?
                TmdbClient.getApiService().getTvDetails(tmdbId, BuildConfig.TMDB_API_KEY) :
                TmdbClient.getApiService().getMovieDetails(tmdbId, BuildConfig.TMDB_API_KEY);

        detailsCall.enqueue(new Callback<TmdbMovieDto>() {
            @Override
            public void onResponse(@NonNull Call<TmdbMovieDto> call, @NonNull Response<TmdbMovieDto> response) {
                if (response.isSuccessful() && response.body() != null) {
                    tmdbMovieDetails.setValue(response.body());
                } else if (allowFallback) {
                    loadDetails(tmdbId, !isTv, false);
                } else {
                    errorMessage.setValue("Failed to load details (" + response.code() + ")");
                }
            }

            @Override
            public void onFailure(@NonNull Call<TmdbMovieDto> call, @NonNull Throwable t) {
                if (allowFallback) {
                    loadDetails(tmdbId, !isTv, false);
                } else {
                    errorMessage.setValue("Error: " + t.getLocalizedMessage());
                }
            }
        });

        Call<TmdbCreditsResponseDto> creditsCall = isTv ?
                TmdbClient.getApiService().getTvCredits(tmdbId, BuildConfig.TMDB_API_KEY) :
                TmdbClient.getApiService().getMovieCredits(tmdbId, BuildConfig.TMDB_API_KEY);

        creditsCall.enqueue(new Callback<TmdbCreditsResponseDto>() {
            @Override
            public void onResponse(@NonNull Call<TmdbCreditsResponseDto> call, @NonNull Response<TmdbCreditsResponseDto> response) {
                if (response.isSuccessful() && response.body() != null) {
                    castList.setValue(response.body().getCast());
                    crewList.setValue(response.body().getCrew());
                }
            }

            @Override
            public void onFailure(@NonNull Call<TmdbCreditsResponseDto> call, @NonNull Throwable t) {}
        });

        Call<TmdbWatchProvidersResponseDto> providersCall = isTv ?
                TmdbClient.getApiService().getTvWatchProviders(tmdbId, BuildConfig.TMDB_API_KEY) :
                TmdbClient.getApiService().getMovieWatchProviders(tmdbId, BuildConfig.TMDB_API_KEY);

        providersCall.enqueue(new Callback<TmdbWatchProvidersResponseDto>() {
            @Override
            public void onResponse(@NonNull Call<TmdbWatchProvidersResponseDto> call,
                                   @NonNull Response<TmdbWatchProvidersResponseDto> response) {
                if (response.isSuccessful() && response.body() != null && response.body().getResults() != null) {
                    TmdbCountryWatchProvidersDto indiaProviders = response.body().getResults().get("IN");
                    if (indiaProviders != null) {
                        Set<Integer> providerIds = new HashSet<>();
                        AppPreloader.addProvidersToSet(indiaProviders.getFlatrate(), providerIds);
                        AppPreloader.addProvidersToSet(indiaProviders.getRent(), providerIds);
                        AppPreloader.addProvidersToSet(indiaProviders.getBuy(), providerIds);
                        AppPreloader.getGlobalMovieProvidersCache().put((long) tmdbId, providerIds);
                        if (!providerIds.isEmpty()) {
                            String csv = providerIds.toString().replaceAll("[\\[\\] ]", "");
                            repository.updateProviderIds(tmdbId, csv);
                        }

                        List<WatchProviderItem> resultList = LocalProviderMapper.parseWatchProviders(indiaProviders);
                        providerList.setValue(resultList);
                    } else {
                        providerList.setValue(new ArrayList<>());
                    }
                } else {
                    providerList.setValue(new ArrayList<>());
                }
            }

            @Override
            public void onFailure(@NonNull Call<TmdbWatchProvidersResponseDto> call, @NonNull Throwable t) {
                providerList.setValue(new ArrayList<>());
            }
        });

        Call<TmdbMovieResponseDto> recommendationsCall = isTv ?
                TmdbClient.getApiService().getTvRecommendations(tmdbId, BuildConfig.TMDB_API_KEY) :
                TmdbClient.getApiService().getMovieRecommendations(tmdbId, BuildConfig.TMDB_API_KEY);

        recommendationsCall.enqueue(new Callback<TmdbMovieResponseDto>() {
            @Override
            public void onResponse(@NonNull Call<TmdbMovieResponseDto> call, @NonNull Response<TmdbMovieResponseDto> response) {
                if (response.isSuccessful() && response.body() != null && response.body().getResults() != null) {
                    recommendationList.setValue(response.body().getResults());
                } else {
                    recommendationList.setValue(new ArrayList<>());
                }
            }

            @Override
            public void onFailure(@NonNull Call<TmdbMovieResponseDto> call, @NonNull Throwable t) {
                recommendationList.setValue(new ArrayList<>());
            }
        });

        Call<com.gurusainathp.movieed.data.remote.dto.TmdbImagesResponseDto> imagesCall = isTv ?
                TmdbClient.getApiService().getTvImages(tmdbId, BuildConfig.TMDB_API_KEY) :
                TmdbClient.getApiService().getMovieImages(tmdbId, BuildConfig.TMDB_API_KEY);

        imagesCall.enqueue(new Callback<com.gurusainathp.movieed.data.remote.dto.TmdbImagesResponseDto>() {
            @Override
            public void onResponse(@NonNull Call<com.gurusainathp.movieed.data.remote.dto.TmdbImagesResponseDto> call,
                                   @NonNull Response<com.gurusainathp.movieed.data.remote.dto.TmdbImagesResponseDto> response) {
                if (response.isSuccessful() && response.body() != null) {
                    List<com.gurusainathp.movieed.data.remote.dto.TmdbImageDto> allImages = new ArrayList<>();
                    if (response.body().getBackdrops() != null) {
                        allImages.addAll(response.body().getBackdrops());
                    }
                    if (response.body().getPosters() != null && allImages.isEmpty()) {
                        allImages.addAll(response.body().getPosters());
                    }
                    imageList.setValue(allImages);
                } else {
                    imageList.setValue(new ArrayList<>());
                }
            }

            @Override
            public void onFailure(@NonNull Call<com.gurusainathp.movieed.data.remote.dto.TmdbImagesResponseDto> call, @NonNull Throwable t) {
                imageList.setValue(new ArrayList<>());
            }
        });

        Call<TmdbVideosResponseDto> videosCall = isTv ?
                TmdbClient.getApiService().getTvVideos(tmdbId, BuildConfig.TMDB_API_KEY) :
                TmdbClient.getApiService().getMovieVideos(tmdbId, BuildConfig.TMDB_API_KEY);

        videosCall.enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<TmdbVideosResponseDto> call,
                                   @NonNull Response<TmdbVideosResponseDto> response) {
                if (response.isSuccessful() && response.body() != null && response.body().getResults() != null) {
                    List<TmdbVideoDto> rawVideos = response.body().getResults();
                    List<TmdbVideoDto> youtubeVideos = new ArrayList<>();
                    for (TmdbVideoDto v : rawVideos) {
                        if (v != null && "YouTube".equalsIgnoreCase(v.getSite()) && v.getKey() != null && !v.getKey().isEmpty()) {
                            youtubeVideos.add(v);
                        }
                    }
                    youtubeVideos.sort((a, b) -> {
                        int byType = Integer.compare(getVideoTypePriority(a), getVideoTypePriority(b));
                        if (byType != 0) return byType;

                        boolean officialA = Boolean.TRUE.equals(a.getOfficial());
                        boolean officialB = Boolean.TRUE.equals(b.getOfficial());
                        if (officialA != officialB) return officialA ? -1 : 1;

                        String dateA = a.getPublishedAt() != null ? a.getPublishedAt() : "";
                        String dateB = b.getPublishedAt() != null ? b.getPublishedAt() : "";
                        return dateB.compareTo(dateA); // ISO-8601 strings sort chronologically; newest first
                    });
                    videoList.setValue(youtubeVideos);
                } else {
                    videoList.setValue(new ArrayList<>());
                }
            }

            @Override
            public void onFailure(@NonNull Call<TmdbVideosResponseDto> call, @NonNull Throwable t) {
                videoList.setValue(new ArrayList<>());
            }
        });

        fetchContentAdvisory(tmdbId, isTv, requestId);
    }

    private void fetchContentAdvisory(int tmdbId, boolean isTv, int requestId) {
        if (isTv) {
            TmdbClient.getApiService().getTvContentRatings(tmdbId, BuildConfig.TMDB_API_KEY)
                    .enqueue(new Callback<TmdbContentRatingsResponseDto>() {
                        @Override
                        public void onResponse(@NonNull Call<TmdbContentRatingsResponseDto> call,
                                               @NonNull Response<TmdbContentRatingsResponseDto> response) {
                            if (requestId != advisoryRequestId) return;
                            if (response.isSuccessful() && response.body() != null) {
                                latestAdvisoryData = ContentAdvisoryHelper.fromTvContentRatings(response.body());
                                publishResolvedAdvisory();
                            }
                        }

                        @Override
                        public void onFailure(@NonNull Call<TmdbContentRatingsResponseDto> call,
                                              @NonNull Throwable t) {
                        }
                    });
        } else {
            TmdbClient.getApiService().getMovieReleaseDates(tmdbId, BuildConfig.TMDB_API_KEY)
                    .enqueue(new Callback<TmdbReleaseDatesResponseDto>() {
                        @Override
                        public void onResponse(@NonNull Call<TmdbReleaseDatesResponseDto> call,
                                               @NonNull Response<TmdbReleaseDatesResponseDto> response) {
                            if (requestId != advisoryRequestId) return;
                            if (response.isSuccessful() && response.body() != null) {
                                latestAdvisoryData = ContentAdvisoryHelper.fromMovieReleaseDates(response.body());
                                publishResolvedAdvisory();
                            }
                        }

                        @Override
                        public void onFailure(@NonNull Call<TmdbReleaseDatesResponseDto> call,
                                              @NonNull Throwable t) {
                        }
                    });
        }

        Call<TmdbKeywordsResponseDto> keywordsCall = isTv ?
                TmdbClient.getApiService().getTvKeywords(tmdbId, BuildConfig.TMDB_API_KEY) :
                TmdbClient.getApiService().getMovieKeywords(tmdbId, BuildConfig.TMDB_API_KEY);

        keywordsCall.enqueue(new Callback<TmdbKeywordsResponseDto>() {
            @Override
            public void onResponse(@NonNull Call<TmdbKeywordsResponseDto> call,
                                   @NonNull Response<TmdbKeywordsResponseDto> response) {
                if (requestId != advisoryRequestId) return;
                if (response.isSuccessful() && response.body() != null) {
                    latestKeywordWarnings = ContentAdvisoryHelper.extractWarningsFromKeywords(response.body());
                    publishResolvedAdvisory();
                }
            }

            @Override
            public void onFailure(@NonNull Call<TmdbKeywordsResponseDto> call,
                                  @NonNull Throwable t) {
            }
        });
    }

    private void publishResolvedAdvisory() {
        List<String> warnings = ContentAdvisoryHelper.resolveWarnings(
                latestAdvisoryData.officialDescriptors,
                latestKeywordWarnings
        );
        ContentAdvisoryHelper.Severity advisorySeverity = ContentAdvisoryHelper.resolveAdvisorySeverity(
                latestAdvisoryData.certificationSeverity,
                warnings
        );
        contentAdvisory.setValue(new ContentAdvisoryHelper.ResolvedAdvisory(
                latestAdvisoryData.certification,
                latestAdvisoryData.certificationSeverity,
                warnings,
                advisorySeverity
        ));
    }

    private int getVideoTypePriority(TmdbVideoDto video) {
        if (video == null || video.getType() == null) return 99;
        String type = video.getType().toLowerCase();
        if (type.contains("trailer")) return 0;
        if (type.contains("teaser")) return 1;
        if (type.contains("clip")) return 2;
        if (type.contains("featurette")) return 3;
        if (type.contains("behind")) return 4;
        return 5;
    }

    public void toggleWatchlist(TmdbMovieDto dto, boolean isTv, MovieLogEntity existingLog) {
        if (dto == null) return;
        MovieEntity movieEntity = new MovieEntity(
                dto.getId(),
                dto.getTitle(),
                dto.getOverview(),
                dto.getReleaseDate(),
                dto.getPosterPath(),
                dto.getBackdropPath(),
                dto.getRuntime(),
                System.currentTimeMillis(),
                null,
                null,
                dto.getVoteAverage()
        );
        movieEntity.setTv(isTv);
        repository.toggleWatchlist(movieEntity, existingLog);
    }

    public void saveReaction(TmdbMovieDto dto, String reaction, boolean isTv, MovieLogEntity existingLog) {
        if (dto == null) return;
        MovieEntity movieEntity = new MovieEntity(
                dto.getId(),
                dto.getTitle(),
                dto.getOverview(),
                dto.getReleaseDate(),
                dto.getPosterPath(),
                dto.getBackdropPath(),
                dto.getRuntime(),
                System.currentTimeMillis(),
                null,
                null,
                dto.getVoteAverage()
        );
        movieEntity.setTv(isTv);
        repository.saveReaction(movieEntity, reaction, existingLog);
    }

    public void deleteLog(MovieLogEntity log) {
        if (log != null) {
            repository.deleteLog(log);
        }
    }
}
