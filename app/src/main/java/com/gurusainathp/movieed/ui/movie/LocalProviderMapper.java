package com.gurusainathp.movieed.ui.movie;

import com.gurusainathp.movieed.R;
import com.gurusainathp.movieed.data.remote.dto.TmdbCountryWatchProvidersDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbProviderDto;
import com.gurusainathp.movieed.data.remote.dto.WatchProviderItem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class LocalProviderMapper {

    public static List<WatchProviderItem> parseWatchProviders(TmdbCountryWatchProvidersDto countryProviders) {
        if (countryProviders == null) {
            return new ArrayList<>();
        }

        Map<Integer, WatchProviderItem> flatrateMap = new LinkedHashMap<>();
        Map<Integer, WatchProviderItem> paidMap = new LinkedHashMap<>();

        if (countryProviders.getFlatrate() != null) {
            for (TmdbProviderDto p : countryProviders.getFlatrate()) {
                int iconRes = getLocalDrawableRes(p);
                if (iconRes != 0) {
                    if (!flatrateMap.containsKey(iconRes)) {
                        WatchProviderItem item = new WatchProviderItem(p);
                        item.setFlatrate(true);
                        flatrateMap.put(iconRes, item);
                    }
                }
            }
        }

        if (countryProviders.getRent() != null) {
            for (TmdbProviderDto p : countryProviders.getRent()) {
                int iconRes = getLocalDrawableRes(p);
                if (iconRes != 0) {
                    WatchProviderItem item = paidMap.get(iconRes);
                    if (item == null) {
                        item = new WatchProviderItem(p);
                        paidMap.put(iconRes, item);
                    }
                    item.setRent(true);
                }
            }
        }

        if (countryProviders.getBuy() != null) {
            for (TmdbProviderDto p : countryProviders.getBuy()) {
                int iconRes = getLocalDrawableRes(p);
                if (iconRes != 0) {
                    WatchProviderItem item = paidMap.get(iconRes);
                    if (item == null) {
                        item = new WatchProviderItem(p);
                        paidMap.put(iconRes, item);
                    }
                    item.setBuy(true);
                }
            }
        }

        List<WatchProviderItem> flatrateList = new ArrayList<>(flatrateMap.values());
        List<WatchProviderItem> paidList = new ArrayList<>(paidMap.values());
        Collections.sort(paidList);

        List<WatchProviderItem> resultList = new ArrayList<>();
        resultList.addAll(flatrateList);
        resultList.addAll(paidList);
        return resultList;
    }

    public static int getLocalDrawableRes(TmdbProviderDto provider) {
        if (provider == null || provider.getProviderName() == null) {
            return 0;
        }

        String name = provider.getProviderName().toLowerCase();
        int id = provider.getProviderId();

        if (name.contains("netflix") || id == 8) {
            return R.drawable.ic_provider_netflix;
        }
        if (name.contains("prime") || name.contains("amazon") || id == 119 || id == 9) {
            return R.drawable.ic_provider_prime_video;
        }
        if (name.contains("hotstar") || name.contains("disney") || name.contains("jio") || id == 122 || id == 337) {
            return R.drawable.jiohotstar;
        }
        if (name.contains("apple") || id == 350 || id == 2) {
            return R.drawable.ic_provider_apple_tv_plus;
        }
        if (name.contains("sony") || id == 237) {
            return R.drawable.sonyliv;
        }
        if (name.contains("zee") || id == 232) {
            return R.drawable.zee5;
        }
        if (name.contains("mx") || id == 511) {
            return R.drawable.mx_player;
        }
        if (name.contains("youtube") || id == 192) {
            return R.drawable.ic_provider_youtube_premium;
        }
        if (name.contains("crunchyroll") || id == 283) {
            return R.drawable.ic_provider_crunchyroll;
        }
        if (name.contains("lionsgate") || id == 309) {
            return R.drawable.ic_provider_lionsgate_plus;
        }
        if (name.contains("paramount") || id == 531) {
            return R.drawable.ic_provider_paramount_plus;
        }
        if (name.contains("plex") || id == 538) {
            return R.drawable.ic_provider_plex;
        }
        if (name.contains("tubi") || id == 73) {
            return R.drawable.ic_provider_tubi;
        }
        if (name.contains("mubi") || id == 11) {
            return R.drawable.mubi_logo;
        }

        return 0;
    }
}
