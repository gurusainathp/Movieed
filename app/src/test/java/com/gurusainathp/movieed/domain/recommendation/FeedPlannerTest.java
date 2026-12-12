package com.gurusainathp.movieed.domain.recommendation;

import com.gurusainathp.movieed.data.remote.dto.TmdbMovieDto;
import com.gurusainathp.movieed.domain.model.RecommendedMovie;

import org.junit.Before;
import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.*;

public class FeedPlannerTest {

    private FeedPlanner planner;

    @Before
    public void setUp() {
        planner = new FeedPlanner(new Random(777));
    }

    @Test
    public void testIsValidMovie_filtersInvalidAndFeaturettes() {
        TasteProfile profile = new TasteProfile();

        TmdbMovieDto validMovie = new TmdbMovieDto(1, "Valid Film", "Great Overview", "2022", "/p.jpg", "/b.jpg", 8.0, "movie");
        assertTrue(planner.isValidMovie(validMovie, profile));

        TmdbMovieDto makingOf = new TmdbMovieDto(2, "The Making of Valid Film", "Overview", "2022", "/p.jpg", "/b.jpg", 7.0, "movie");
        assertFalse(planner.isValidMovie(makingOf, profile));

        TmdbMovieDto noPosterNoBackdrop = new TmdbMovieDto(3, "No Art Film", "Overview", "2022", null, null, 7.0, "movie");
        assertFalse(planner.isValidMovie(noPosterNoBackdrop, profile));

        TmdbMovieDto noOverview = new TmdbMovieDto(4, "No Overview Film", "", "2022", "/p.jpg", "/b.jpg", 7.0, "movie");
        assertFalse(planner.isValidMovie(noOverview, profile));
    }

    @Test
    public void testPersonSeparationAndAntiBackToBack() {
        FeedPlanner p = new FeedPlanner(new Random(123));
        RecommendationConfig config = new RecommendationConfig();
        config.minSourceSeparation = 5;

        java.util.List<RecommendedMovie> candidates = new java.util.ArrayList<>();
        TmdbMovieDto d1 = new TmdbMovieDto(101, "Movie A", "Overview", "2022", "/p.jpg", "/b.jpg", 8.0, "movie");
        TmdbMovieDto d2 = new TmdbMovieDto(102, "Movie B", "Overview", "2022", "/p.jpg", "/b.jpg", 7.9, "movie");
        TmdbMovieDto d3 = new TmdbMovieDto(103, "Movie C", "Overview", "2022", "/p.jpg", "/b.jpg", 7.8, "movie");

        RecommendedMovie rm1 = new RecommendedMovie(d1, 9.0f, java.util.Arrays.asList("Because you love Pattinson"), "/p.jpg", RecommendedMovie.Category.PEOPLE, RecommendedMovie.SourceType.PERSON, 1, "Pattinson");
        RecommendedMovie rm2 = new RecommendedMovie(d2, 8.9f, java.util.Arrays.asList("Because you love Pattinson"), "/p.jpg", RecommendedMovie.Category.PEOPLE, RecommendedMovie.SourceType.PERSON, 1, "Pattinson");
        RecommendedMovie rm3 = new RecommendedMovie(d3, 8.5f, java.util.Arrays.asList("Because you love Christian Bale"), "/p.jpg", RecommendedMovie.Category.PEOPLE, RecommendedMovie.SourceType.PERSON, 2, "Bale");

        candidates.add(rm1);
        candidates.add(rm2);
        candidates.add(rm3);

        p.addCandidates(candidates, new TasteProfile());
        java.util.List<RecommendedMovie> batch = p.nextBatch(2, new TasteProfile());
        assertEquals(2, batch.size());
        // First should be Pattinson (rm1), second should not be Pattinson (rm2 should be skipped due to anti-back-to-back/same person check), so it should be rm3 (Bale).
        assertEquals("Pattinson", batch.get(0).getSourceName());
        assertEquals("Bale", batch.get(1).getSourceName());
    }
}
