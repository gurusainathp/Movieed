package com.gurusainathp.movieed.domain.util;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.gurusainathp.movieed.data.remote.dto.TmdbContentRatingsResponseDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbKeywordsResponseDto;
import com.gurusainathp.movieed.data.remote.dto.TmdbReleaseDatesResponseDto;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Resolves displayable age certifications and content advisories from TMDB payloads,
 * prioritizing the India ("IN") region to match the app's watch-provider locale.
 */
public final class ContentAdvisoryHelper {

    public enum Severity {
        UNKNOWN,
        SAFE,      // U, G, TV-Y, TV-G
        MILD,      // PG, TV-PG, TV-Y7, U/A 7+
        MODERATE,  // PG-13, U/A, U/A 13+, 12, 12A
        STRONG,    // TV-14, U/A 16+, 15, M, MA15+
        MATURE     // R, A, TV-MA, NC-17, 18, S, R18
    }

    public static final class AdvisoryData {
        @Nullable
        public final String certification;
        @NonNull
        public final List<String> officialDescriptors;
        @NonNull
        public final Severity certificationSeverity;

        public AdvisoryData(@Nullable String certification,
                            @NonNull List<String> officialDescriptors,
                            @NonNull Severity certificationSeverity) {
            this.certification = certification;
            this.officialDescriptors = officialDescriptors;
            this.certificationSeverity = certificationSeverity;
        }
    }

    public static final class ResolvedAdvisory {
        @Nullable
        public final String certification;
        @NonNull
        public final Severity certificationSeverity;
        @NonNull
        public final List<String> warnings;
        @NonNull
        public final Severity advisorySeverity;

        public ResolvedAdvisory(@Nullable String certification,
                                @NonNull Severity certificationSeverity,
                                @NonNull List<String> warnings,
                                @NonNull Severity advisorySeverity) {
            this.certification = certification;
            this.certificationSeverity = certificationSeverity;
            this.warnings = warnings;
            this.advisorySeverity = advisorySeverity;
        }
    }

    private static final List<String> CERTIFICATION_REGION_PRIORITY = Arrays.asList(
            "IN", "US", "GB", "AU", "CA", "NZ", "SG"
    );

    private static final List<String> DESCRIPTOR_REGION_PRIORITY = Arrays.asList(
            "IN", "US", "GB", "AU", "CA", "NZ", "SG", "IE"
    );

    // Preferred TMDB movie release types: Theatrical (3), Digital (4), Theatrical limited (2),
    // Premiere (1), Physical (5), TV (6).
    private static final int[] RELEASE_TYPE_PRIORITY = {3, 4, 2, 1, 5, 6};

    private static final int MAX_WARNING_ITEMS = 5;

    private static final class KeywordRule {
        final String[] tokens;
        final String label;
        final Severity severity;

        KeywordRule(String label, Severity severity, String... tokens) {
            this.label = label;
            this.severity = severity;
            this.tokens = tokens;
        }
    }

    // Ordered from highest severity to lowest so severe advisories are always surfaced first.
    private static final List<KeywordRule> KEYWORD_RULES = Arrays.asList(
            new KeywordRule("Sexual violence", Severity.MATURE,
                    "sexual violence", "sexual assault", "rape", "non-consensual"),
            new KeywordRule("Self-harm", Severity.MATURE,
                    "suicide", "self-harm", "self harm", "suicidal"),
            new KeywordRule("Graphic violence", Severity.MATURE,
                    "graphic violence", "extreme violence", "ultra violence", "brutality", "torture", "dismemberment"),
            new KeywordRule("Gore", Severity.MATURE,
                    "gore", "splatter", "body horror", "bloodshed", "blood and gore", "cannibal"),
            new KeywordRule("Explicit sex", Severity.MATURE,
                    "explicit sex", "erotica", "pornography", "sexual content", "softcore"),
            new KeywordRule("Child abuse", Severity.MATURE,
                    "child abuse", "child exploitation", "pedophilia"),
            new KeywordRule("Animal cruelty", Severity.MATURE,
                    "animal cruelty", "animal abuse"),
            new KeywordRule("Nudity", Severity.STRONG,
                    "nudity", "full frontal nudity", "male nudity", "female nudity", "topless"),
            new KeywordRule("Domestic violence", Severity.STRONG,
                    "domestic violence", "domestic abuse", "abusive relationship"),
            new KeywordRule("Substance abuse", Severity.STRONG,
                    "substance abuse", "drug addiction", "drug abuse", "heroin", "cocaine",
                    "methamphetamine", "overdose", "opioid", "drug dealing", "drug trafficking", "narcotics"),
            new KeywordRule("Strong language", Severity.MODERATE,
                    "profanity", "strong language", "vulgar", "foul language", "coarse language", "obscenity"),
            new KeywordRule("Violence", Severity.MODERATE,
                    "violence", "shootout", "massacre", "gunfight", "murder", "serial killer", "slasher", "assassination"),
            new KeywordRule("Alcohol", Severity.MODERATE,
                    "alcoholism", "heavy drinking", "drunkenness", "alcohol abuse"),
            new KeywordRule("Sexual themes", Severity.MODERATE,
                    "infidelity", "adultery", "prostitution", "sex worker", "strip club", "affair", "sensuality"),
            new KeywordRule("Discrimination", Severity.MODERATE,
                    "racism", "racial slur", "hate crime", "antisemitism", "homophobia", "slavery"),
            new KeywordRule("Smoking", Severity.MILD,
                    "smoking", "tobacco", "cigarette"),
            new KeywordRule("Intense scenes", Severity.MILD,
                    "psychological thriller", "disturbing", "jumpscare", "jump scare", "supernatural horror", "terror")
    );

    private ContentAdvisoryHelper() {
    }

    @NonNull
    public static AdvisoryData fromMovieReleaseDates(@Nullable TmdbReleaseDatesResponseDto response) {
        if (response == null || response.getResults() == null || response.getResults().isEmpty()) {
            return new AdvisoryData(null, new ArrayList<>(), Severity.UNKNOWN);
        }

        Map<String, TmdbReleaseDatesResponseDto.CountryReleaseDates> byCountry = new LinkedHashMap<>();
        for (TmdbReleaseDatesResponseDto.CountryReleaseDates entry : response.getResults()) {
            if (entry != null && entry.getIso31661() != null && entry.getReleaseDates() != null) {
                byCountry.put(entry.getIso31661().trim().toUpperCase(Locale.US), entry);
            }
        }

        String certification = null;
        for (String region : CERTIFICATION_REGION_PRIORITY) {
            certification = pickBestMovieCertification(byCountry.get(region));
            if (certification != null) break;
        }
        if (certification == null) {
            for (TmdbReleaseDatesResponseDto.CountryReleaseDates entry : byCountry.values()) {
                certification = pickBestMovieCertification(entry);
                if (certification != null) break;
            }
        }

        List<String> descriptors = new ArrayList<>();
        for (String region : DESCRIPTOR_REGION_PRIORITY) {
            List<String> found = collectDescriptors(byCountry.get(region));
            if (!found.isEmpty()) {
                descriptors = found;
                break;
            }
        }

        String normalized = normalizeCertification(certification);
        return new AdvisoryData(normalized, descriptors, classifyCertification(normalized));
    }

    @NonNull
    public static AdvisoryData fromTvContentRatings(@Nullable TmdbContentRatingsResponseDto response) {
        if (response == null || response.getResults() == null || response.getResults().isEmpty()) {
            return new AdvisoryData(null, new ArrayList<>(), Severity.UNKNOWN);
        }

        Map<String, TmdbContentRatingsResponseDto.ContentRating> byCountry = new LinkedHashMap<>();
        for (TmdbContentRatingsResponseDto.ContentRating entry : response.getResults()) {
            if (entry != null && entry.getIso31661() != null) {
                byCountry.put(entry.getIso31661().trim().toUpperCase(Locale.US), entry);
            }
        }

        String certification = null;
        for (String region : CERTIFICATION_REGION_PRIORITY) {
            TmdbContentRatingsResponseDto.ContentRating entry = byCountry.get(region);
            if (entry != null && isNotBlank(entry.getRating())) {
                certification = entry.getRating().trim();
                break;
            }
        }
        if (certification == null) {
            for (TmdbContentRatingsResponseDto.ContentRating entry : byCountry.values()) {
                if (entry != null && isNotBlank(entry.getRating())) {
                    certification = entry.getRating().trim();
                    break;
                }
            }
        }

        List<String> descriptors = new ArrayList<>();
        for (String region : DESCRIPTOR_REGION_PRIORITY) {
            TmdbContentRatingsResponseDto.ContentRating entry = byCountry.get(region);
            if (entry != null && entry.getDescriptors() != null && !entry.getDescriptors().isEmpty()) {
                List<String> cleaned = cleanDescriptors(entry.getDescriptors());
                if (!cleaned.isEmpty()) {
                    descriptors = cleaned;
                    break;
                }
            }
        }

        String normalized = normalizeCertification(certification);
        return new AdvisoryData(normalized, descriptors, classifyCertification(normalized));
    }

    @NonNull
    public static List<String> extractWarningsFromKeywords(@Nullable TmdbKeywordsResponseDto response) {
        List<String> warnings = new ArrayList<>();
        if (response == null || response.getKeywords() == null || response.getKeywords().isEmpty()) {
            return warnings;
        }

        List<String> normalizedKeywords = new ArrayList<>();
        for (TmdbKeywordsResponseDto.Keyword kw : response.getKeywords()) {
            if (kw != null && isNotBlank(kw.getName())) {
                normalizedKeywords.add(kw.getName().trim().toLowerCase(Locale.US));
            }
        }
        if (normalizedKeywords.isEmpty()) {
            return warnings;
        }

        Set<String> matched = new LinkedHashSet<>();
        for (KeywordRule rule : KEYWORD_RULES) {
            if (matched.size() >= MAX_WARNING_ITEMS) break;
            if (matchesAny(normalizedKeywords, rule.tokens)) {
                matched.add(rule.label);
            }
        }

        warnings.addAll(matched);
        return warnings;
    }

    @NonNull
    public static List<String> resolveWarnings(@NonNull List<String> officialDescriptors,
                                               @NonNull List<String> keywordWarnings) {
        if (!officialDescriptors.isEmpty()) {
            return officialDescriptors.size() > MAX_WARNING_ITEMS
                    ? new ArrayList<>(officialDescriptors.subList(0, MAX_WARNING_ITEMS))
                    : new ArrayList<>(officialDescriptors);
        }
        return keywordWarnings.size() > MAX_WARNING_ITEMS
                ? new ArrayList<>(keywordWarnings.subList(0, MAX_WARNING_ITEMS))
                : new ArrayList<>(keywordWarnings);
    }

    @NonNull
    public static Severity classifyCertification(@Nullable String rawCert) {
        if (!isNotBlank(rawCert)) return Severity.UNKNOWN;
        String cert = rawCert.trim().toUpperCase(Locale.US);

        switch (cert) {
            case "U":
            case "G":
            case "TV-Y":
            case "TV-G":
            case "NR":
            case "E":
                return cert.equals("NR") ? Severity.UNKNOWN : Severity.SAFE;

            case "PG":
            case "TV-PG":
            case "TV-Y7":
            case "TV-Y7-FV":
            case "U/A 7+":
            case "UA 7+":
            case "7":
            case "7+":
                return Severity.MILD;

            case "PG-13":
            case "U/A":
            case "UA":
            case "U/A 13+":
            case "UA 13+":
            case "12":
            case "12A":
            case "13+":
            case "PG13":
                return Severity.MODERATE;

            case "TV-14":
            case "U/A 16+":
            case "UA 16+":
            case "14":
            case "14+":
            case "15":
            case "16":
            case "16+":
            case "M":
            case "MA15+":
            case "NC16":
                return Severity.STRONG;

            case "R":
            case "A":
            case "S":
            case "TV-MA":
            case "NC-17":
            case "18":
            case "18+":
            case "R18":
            case "R18+":
            case "R21":
            case "X":
            case "M18":
                return Severity.MATURE;

            default:
                if (cert.contains("18") || cert.contains("MA") || cert.contains("NC-17")) {
                    return Severity.MATURE;
                }
                if (cert.contains("16") || cert.contains("15") || cert.contains("14")) {
                    return Severity.STRONG;
                }
                if (cert.contains("13") || cert.contains("12") || cert.contains("U/A") || cert.contains("UA")) {
                    return Severity.MODERATE;
                }
                if (cert.contains("PG") || cert.contains("7")) {
                    return Severity.MILD;
                }
                return Severity.UNKNOWN;
        }
    }

    @NonNull
    public static Severity classifyWarning(@Nullable String warning) {
        if (!isNotBlank(warning)) return Severity.UNKNOWN;
        String w = warning.trim().toLowerCase(Locale.US);

        if (w.contains("sexual violence") || w.contains("rape") || w.contains("self-harm")
                || w.contains("suicide") || w.contains("gore") || w.contains("graphic violence")
                || w.contains("extreme violence") || w.contains("torture") || w.contains("explicit sex")
                || w.contains("child abuse") || w.contains("animal cruelty")) {
            return Severity.MATURE;
        }
        if (w.contains("nudity") || w.contains("substance") || w.contains("drug")
                || w.contains("domestic violence") || w.contains("abuse") || w.contains("sex")) {
            return Severity.STRONG;
        }
        if (w.contains("violence") || w.contains("language") || w.contains("profanity")
                || w.contains("alcohol") || w.contains("discrimination") || w.contains("fear")
                || w.contains("threat")) {
            return Severity.MODERATE;
        }
        if (w.contains("mild") || w.contains("smoking") || w.contains("tobacco")
                || w.contains("intense") || w.contains("disturbing") || w.contains("peril")) {
            return Severity.MILD;
        }
        return Severity.MODERATE;
    }

    @NonNull
    public static Severity resolveAdvisorySeverity(@NonNull Severity certSeverity,
                                                   @NonNull List<String> warnings) {
        Severity max = certSeverity;
        for (String warning : warnings) {
            Severity s = classifyWarning(warning);
            if (s.ordinal() > max.ordinal()) {
                max = s;
            }
        }
        return max == Severity.UNKNOWN ? Severity.MODERATE : max;
    }

    @NonNull
    public static String getDefaultSummaryForCertification(@Nullable String rawCert,
                                                           @NonNull Severity severity) {
        if (isNotBlank(rawCert) && "NR".equals(rawCert.trim().toUpperCase(Locale.US))) {
            return "Not rated by classification board";
        }
        switch (severity) {
            case SAFE:
                return "Suitable for all audiences";
            case MILD:
                return "Parental guidance suggested for younger viewers";
            case MODERATE:
                return "May contain material unsuitable for younger viewers";
            case STRONG:
                return "Recommended for mature teen audiences";
            case MATURE:
                return "Restricted to mature adult audiences";
            case UNKNOWN:
            default:
                return "Viewer discretion advised";
        }
    }

    @Nullable
    private static String pickBestMovieCertification(
            @Nullable TmdbReleaseDatesResponseDto.CountryReleaseDates country) {
        if (country == null || country.getReleaseDates() == null) return null;

        List<TmdbReleaseDatesResponseDto.ReleaseDate> dates = country.getReleaseDates();
        for (int targetType : RELEASE_TYPE_PRIORITY) {
            for (TmdbReleaseDatesResponseDto.ReleaseDate rd : dates) {
                if (rd != null && rd.getType() == targetType && isNotBlank(rd.getCertification())) {
                    return rd.getCertification().trim();
                }
            }
        }
        for (TmdbReleaseDatesResponseDto.ReleaseDate rd : dates) {
            if (rd != null && isNotBlank(rd.getCertification())) {
                return rd.getCertification().trim();
            }
        }
        return null;
    }

    @NonNull
    private static List<String> collectDescriptors(
            @Nullable TmdbReleaseDatesResponseDto.CountryReleaseDates country) {
        if (country == null || country.getReleaseDates() == null) return new ArrayList<>();
        Set<String> unique = new LinkedHashSet<>();
        for (TmdbReleaseDatesResponseDto.ReleaseDate rd : country.getReleaseDates()) {
            if (rd != null && rd.getDescriptors() != null) {
                unique.addAll(cleanDescriptors(rd.getDescriptors()));
            }
        }
        return new ArrayList<>(unique);
    }

    @NonNull
    private static List<String> cleanDescriptors(@NonNull List<String> raw) {
        Set<String> cleaned = new LinkedHashSet<>();
        for (String item : raw) {
            if (isNotBlank(item)) {
                String trimmed = item.trim();
                // Sentence-case nicely while preserving short acronyms
                if (trimmed.length() > 1) {
                    cleaned.add(trimmed.substring(0, 1).toUpperCase(Locale.US) + trimmed.substring(1));
                } else {
                    cleaned.add(trimmed.toUpperCase(Locale.US));
                }
            }
        }
        return new ArrayList<>(cleaned);
    }

    @Nullable
    private static String normalizeCertification(@Nullable String cert) {
        if (!isNotBlank(cert)) return null;
        String trimmed = cert.trim().toUpperCase(Locale.US);
        if ("UA".equals(trimmed)) return "U/A";
        if (trimmed.startsWith("UA ")) return "U/A " + trimmed.substring(3);
        return trimmed;
    }

    private static boolean matchesAny(@NonNull List<String> keywords, @NonNull String[] tokens) {
        for (String kw : keywords) {
            for (String token : tokens) {
                if (kw.equals(token) || containsWholePhrase(kw, token)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean containsWholePhrase(@NonNull String text, @NonNull String phrase) {
        int index = text.indexOf(phrase);
        while (index >= 0) {
            boolean startOk = index == 0 || !Character.isLetterOrDigit(text.charAt(index - 1));
            int end = index + phrase.length();
            boolean endOk = end == text.length() || !Character.isLetterOrDigit(text.charAt(end));
            if (startOk && endOk) {
                return true;
            }
            index = text.indexOf(phrase, index + 1);
        }
        return false;
    }

    private static boolean isNotBlank(@Nullable String value) {
        return value != null && !value.trim().isEmpty();
    }
}
