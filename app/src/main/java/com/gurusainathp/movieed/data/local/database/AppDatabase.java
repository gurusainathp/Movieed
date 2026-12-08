package com.gurusainathp.movieed.data.local.database;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.gurusainathp.movieed.data.local.dao.MovieCreditDao;
import com.gurusainathp.movieed.data.local.dao.MovieDao;
import com.gurusainathp.movieed.data.local.dao.MovieLogDao;
import com.gurusainathp.movieed.data.local.entity.CreditsFetchedEntity;
import com.gurusainathp.movieed.data.local.entity.MovieCreditEntity;
import com.gurusainathp.movieed.data.local.entity.MovieEntity;
import com.gurusainathp.movieed.data.local.entity.MovieLogEntity;

@Database(
        entities = {MovieEntity.class, MovieLogEntity.class, MovieCreditEntity.class, CreditsFetchedEntity.class},
        version = 9,
        exportSchema = false
)
public abstract class AppDatabase extends RoomDatabase {

    private static final String DATABASE_NAME = "movieed_database";
    private static volatile AppDatabase INSTANCE;

    public abstract MovieDao movieDao();

    public abstract MovieLogDao movieLogDao();

    public abstract MovieCreditDao movieCreditDao();

    public static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE movies ADD COLUMN genreIds TEXT");
            database.execSQL("ALTER TABLE movies ADD COLUMN originalLanguage TEXT");
        }
    };

    public static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE movies ADD COLUMN voteAverage REAL NOT NULL DEFAULT 0.0");
        }
    };

    public static final Migration MIGRATION_5_6 = new Migration(5, 6) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE movies ADD COLUMN isTv INTEGER NOT NULL DEFAULT 0");
        }
    };

    /**
     * Adds movie_credits and credits_fetched. Existing data is untouched.
     */
    public static final Migration MIGRATION_6_7 = new Migration(6, 7) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS `movie_credits` ("
                    + "`movieId` INTEGER NOT NULL, "
                    + "`personId` INTEGER NOT NULL, "
                    + "`role` TEXT NOT NULL, "
                    + "`name` TEXT, "
                    + "`billingOrder` INTEGER NOT NULL, "
                    + "`gender` INTEGER NOT NULL, "
                    + "`profilePath` TEXT, "
                    + "PRIMARY KEY(`movieId`, `personId`, `role`))");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_movie_credits_personId` "
                    + "ON `movie_credits` (`personId`)");
            database.execSQL("CREATE TABLE IF NOT EXISTS `credits_fetched` ("
                    + "`movieId` INTEGER NOT NULL, "
                    + "`fetchedAt` INTEGER NOT NULL, "
                    + "PRIMARY KEY(`movieId`))");
        }
    };

    /**
     * Migration to version 8 for runtime calculations and backfilling.
     */
    public static final Migration MIGRATION_7_8 = new Migration(7, 8) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            // No DDL schema changes required; version bump triggers runtime backfill
        }
    };

    /**
     * Migration to version 9 for providerIds column on movies.
     */
    public static final Migration MIGRATION_8_9 = new Migration(8, 9) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE movies ADD COLUMN providerIds TEXT");
        }
    };

    public static AppDatabase getInstance(final Context context) {
        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    AppDatabase.class,
                                    DATABASE_NAME
                            )
                            .addMigrations(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                            .build();
                }
            }
        }
        return INSTANCE;
    }
}