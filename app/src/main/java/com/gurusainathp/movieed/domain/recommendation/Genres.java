package com.gurusainathp.movieed.domain.recommendation;

import java.util.HashMap;
import java.util.Map;

/**
 * TMDB genre ids / language codes -> display names.
 */
public final class Genres {

    private Genres() {
    }

    /**
     * Genres used for exploration (TV Movie excluded on purpose).
     */
    public static final int[] ALL = {
            28, 12, 16, 35, 80, 99, 18, 10751, 14, 36, 27, 10402, 9648, 10749, 878, 53, 10752, 37
    };

    private static final Map<Integer, String> NAMES = new HashMap<>();
    private static final Map<String, String> LANGUAGES = new HashMap<>();

    static {
        NAMES.put(28, "Action");
        NAMES.put(12, "Adventure");
        NAMES.put(16, "Animation");
        NAMES.put(35, "Comedy");
        NAMES.put(80, "Crime");
        NAMES.put(99, "Documentary");
        NAMES.put(18, "Drama");
        NAMES.put(10751, "Family");
        NAMES.put(14, "Fantasy");
        NAMES.put(36, "History");
        NAMES.put(27, "Horror");
        NAMES.put(10402, "Music");
        NAMES.put(9648, "Mystery");
        NAMES.put(10749, "Romance");
        NAMES.put(878, "Sci-Fi");
        NAMES.put(10770, "TV Movie");
        NAMES.put(53, "Thriller");
        NAMES.put(10752, "War");
        NAMES.put(37, "Western");

        LANGUAGES.put("en", "English");
        LANGUAGES.put("hi", "Hindi");
        LANGUAGES.put("te", "Telugu");
        LANGUAGES.put("ta", "Tamil");
        LANGUAGES.put("ml", "Malayalam");
        LANGUAGES.put("kn", "Kannada");
        LANGUAGES.put("bn", "Bengali");
        LANGUAGES.put("mr", "Marathi");
        LANGUAGES.put("pa", "Punjabi");
        LANGUAGES.put("ko", "Korean");
        LANGUAGES.put("ja", "Japanese");
        LANGUAGES.put("zh", "Chinese");
        LANGUAGES.put("cn", "Cantonese");
        LANGUAGES.put("fr", "French");
        LANGUAGES.put("es", "Spanish");
        LANGUAGES.put("de", "German");
        LANGUAGES.put("it", "Italian");
        LANGUAGES.put("pt", "Portuguese");
        LANGUAGES.put("ru", "Russian");
        LANGUAGES.put("tr", "Turkish");
        LANGUAGES.put("th", "Thai");
        LANGUAGES.put("sv", "Swedish");
        LANGUAGES.put("da", "Danish");
    }

    public static String name(int genreId) {
        String n = NAMES.get(genreId);
        return n != null ? n : "Movie";
    }

    public static String languageName(String code) {
        if (code == null) return "World";
        String n = LANGUAGES.get(code.toLowerCase());
        return n != null ? n : code.toUpperCase();
    }
}