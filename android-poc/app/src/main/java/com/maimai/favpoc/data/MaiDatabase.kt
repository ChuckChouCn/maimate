package com.maimai.favpoc.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class MaiDatabase(context: Context) : SQLiteOpenHelper(context, NAME, null, VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE songs(
                id INTEGER PRIMARY KEY,
                title TEXT NOT NULL,
                artist TEXT,
                genre TEXT,
                bpm INTEGER,
                version TEXT,
                is_new INTEGER,
                charts TEXT,
                aliases TEXT,
                search_text TEXT
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE slots(
                id TEXT PRIMARY KEY,
                song_id INTEGER NOT NULL UNIQUE,
                chart_type TEXT,
                level_index INTEGER,
                target REAL,
                sort_order INTEGER,
                source TEXT,
                created_at TEXT
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE playlists(
                id TEXT PRIMARY KEY,
                name TEXT,
                color TEXT,
                sort_order INTEGER,
                created_at TEXT,
                updated_at TEXT
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE playlist_items(
                id TEXT PRIMARY KEY,
                playlist_id TEXT NOT NULL,
                song_id INTEGER NOT NULL,
                chart_type TEXT,
                level_index INTEGER,
                target REAL,
                sort_order INTEGER,
                created_at TEXT
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE scores(
                score_key TEXT PRIMARY KEY,
                song_id INTEGER,
                chart_type TEXT,
                level_index INTEGER,
                achievements REAL,
                dx_rating INTEGER,
                dx_score INTEGER,
                rate TEXT,
                fc TEXT,
                fs TEXT,
                is_b15 INTEGER,
                is_b35 INTEGER,
                play_count INTEGER DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE prober(
                id TEXT PRIMARY KEY,
                provider TEXT,
                player_name TEXT,
                nickname TEXT,
                rating INTEGER,
                b35_floor INTEGER,
                b15_floor INTEGER,
                b35_sum INTEGER,
                b15_sum INTEGER,
                updated_at TEXT,
                icon_id INTEGER,
                plate_id INTEGER,
                frame_id INTEGER,
                course_rank INTEGER,
                class_rank INTEGER,
                trophy_name TEXT,
                trophy_color TEXT,
                star INTEGER
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE snapshots(
                id TEXT PRIMARY KEY,
                direction TEXT,
                status TEXT,
                summary TEXT,
                created_at TEXT,
                remote_before TEXT,
                remote_after TEXT,
                targets TEXT,
                session_id TEXT
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE settings(
                key TEXT PRIMARY KEY,
                value TEXT
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE friends(
                friend_code INTEGER PRIMARY KEY,
                alias TEXT,
                name TEXT NOT NULL,
                rating INTEGER NOT NULL DEFAULT 0,
                icon_id INTEGER,
                plate_id INTEGER,
                frame_id INTEGER,
                course_rank INTEGER,
                class_rank INTEGER,
                trophy_name TEXT,
                trophy_color TEXT,
                star INTEGER,
                upload_time TEXT,
                updated_at TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX idx_songs_title ON songs(title)")
        db.execSQL("CREATE INDEX idx_playlist_items_playlist ON playlist_items(playlist_id, sort_order)")
        db.execSQL("CREATE INDEX idx_slots_sort ON slots(sort_order)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // v2 — 官方名片补充背景收藏品 ID，用于上传落雪云端。
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE prober ADD COLUMN frame_id INTEGER")
        }
        // v3 — 补充单曲游玩次数（PC）。
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE scores ADD COLUMN play_count INTEGER DEFAULT 0")
        }
        // v4 — 搭子 / 好友本地关注列表。
        if (oldVersion < 4) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS friends(
                    friend_code INTEGER PRIMARY KEY,
                    alias TEXT,
                    name TEXT NOT NULL,
                    rating INTEGER NOT NULL DEFAULT 0,
                    icon_id INTEGER,
                    plate_id INTEGER,
                    frame_id INTEGER,
                    course_rank INTEGER,
                    class_rank INTEGER,
                    trophy_name TEXT,
                    trophy_color TEXT,
                    star INTEGER,
                    upload_time TEXT,
                    updated_at TEXT NOT NULL
                )
                """.trimIndent(),
            )
        }
    }

    companion object {
        private const val NAME = "maimate.db"
        private const val VERSION = 4
    }
}
