package info.flyun.chatair.watch;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static info.flyun.chatair.watch.WatchStore.Turn;

/** All activity instances use the same serial queue, including saves during onStop. */
final class ChatHistory extends SQLiteOpenHelper {
    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    static final int LIST_PAGE = 12;
    static final int CHAT_PAGE = 3;
    private final SharedPreferences prefs;
    private boolean migrated;

    ChatHistory(Context context, SharedPreferences prefs) {
        this(context, prefs, "conversations.db");
    }

    ChatHistory(Context context, SharedPreferences prefs, String file) {
        super(context.getApplicationContext(), file, null, 2);
        this.prefs = prefs;
    }

    @Override public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE chats (thread TEXT PRIMARY KEY NOT NULL, title TEXT NOT NULL,"
                + " mode TEXT NOT NULL, pinned INTEGER NOT NULL DEFAULT 0, last_id INTEGER NOT NULL DEFAULT 0,"
                + " turns INTEGER NOT NULL DEFAULT 0, partial INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX chat_order ON chats (pinned DESC,last_id DESC)");
        db.execSQL("CREATE TABLE messages (id INTEGER PRIMARY KEY AUTOINCREMENT, thread TEXT NOT NULL"
                + " REFERENCES chats(thread) ON DELETE CASCADE, mode TEXT NOT NULL, question TEXT NOT NULL,"
                + " body TEXT NOT NULL, partial INTEGER NOT NULL, speaker TEXT NOT NULL DEFAULT 'ChatAir')");
        db.execSQL("CREATE INDEX chat_messages ON messages(thread,id)");
        db.execSQL("CREATE TABLE migrations (name TEXT PRIMARY KEY)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if(oldVersion<2)db.execSQL("ALTER TABLE messages ADD COLUMN speaker TEXT NOT NULL DEFAULT 'ChatAir'");
    }

    private SQLiteDatabase open() {
        SQLiteDatabase db = getWritableDatabase();
        if (migrated) return db;
        String legacy = prefs.getString("recent", null);
        if (legacy != null) {
            // Mark the import in the same transaction as the rows. A crash between the commit
            // and clearing preferences cannot duplicate messages or undo a later deletion.
            db.beginTransaction();
            try {
                try (Cursor cursor = db.rawQuery("SELECT 1 FROM migrations WHERE name='recent'", null)) {
                    if (!cursor.moveToFirst()) importLegacy(db, legacy);
                }
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
            prefs.edit().remove("recent").apply();
        }
        migrated = true;
        return db;
    }

    private static void importLegacy(SQLiteDatabase db, String raw) {
        try {
            JSONArray rows = new JSONArray(raw);
            for (int i = rows.length() - 1; i >= 0; --i) {
                JSONObject row = rows.getJSONObject(i);
                String thread = row.getString("thread");
                Turn turn = new Turn(row.getString("mode"), row.getString("q"),
                        thread.isEmpty() ? UUID.randomUUID().toString() : thread);
                turn.body = row.getString("a");
                turn.partial = row.optBoolean("partial", false);
                insert(db, turn);
            }
            db.execSQL("INSERT INTO migrations(name) VALUES('recent')");
        } catch (JSONException badHistory) {
            throw new IllegalStateException("Could not migrate previous messages", badHistory);
        }
    }

    private static void insert(SQLiteDatabase db, Turn turn) {
        ContentValues meta = new ContentValues();
        meta.put("thread", turn.thread);
        meta.put("mode", turn.mode);
        meta.put("title", ChatNavigation.title(turn.question));
        db.insertWithOnConflict("chats", null, meta, SQLiteDatabase.CONFLICT_IGNORE);
        ContentValues row = new ContentValues();
        row.put("thread", turn.thread);
        row.put("question", turn.question);
        row.put("mode", turn.mode);
        row.put("body", turn.body);
        row.put("speaker",turn.speaker);
        row.put("partial", turn.partial);
        long last = db.insertOrThrow("messages", null, row);
        db.execSQL("UPDATE chats SET turns=turns+1,last_id=?,mode=?,partial=? WHERE thread=?",
                new Object[]{last, turn.mode, turn.partial ? 1 : 0, turn.thread});
    }

    void save(Turn turn) {
        if (turn.body.trim().isEmpty() || turn.saved) return;
        SQLiteDatabase db = open();
        db.beginTransaction();
        try {
            insert(db, turn);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        turn.saved = true;
    }

    static final class Chat {
        final String thread, title, mode;
        final boolean pinned, partial;
        final int turns;
        Chat(Cursor c) {
            thread = c.getString(0);
            title = c.getString(1);
            mode = c.getString(2);
            pinned = c.getInt(3) != 0;
            turns = c.getInt(4);
            partial = c.getInt(5) != 0;
        }
    }

    private static final String SELECT = "SELECT thread,title,mode,pinned,turns,partial FROM chats ";
    private static final String ORDER = "ORDER BY pinned DESC,last_id DESC ";
    int count() {
        try (Cursor c = open().rawQuery("SELECT COUNT(*) FROM chats", null)) {
            c.moveToFirst();
            return c.getInt(0);
        }
    }

    Chat chat(String thread) {
        try (Cursor c = open().rawQuery(SELECT + "WHERE thread=?", new String[]{thread})) {
            return c.moveToFirst() ? new Chat(c) : null;
        }
    }

    int indexOf(String thread) {
        if (thread == null) return 0;
        try (Cursor c = open().rawQuery("SELECT COUNT(*) FROM chats c JOIN chats t ON t.thread=? "
                + "WHERE c.pinned>t.pinned OR (c.pinned=t.pinned AND c.last_id>t.last_id)",
                new String[]{thread})) {
            c.moveToFirst();
            return c.getInt(0);
        }
    }

    List<Chat> list(int start, int limit) {
        List<Chat> result = new ArrayList<>();
        try (Cursor c = open().rawQuery(SELECT + ORDER + "LIMIT ? OFFSET ?",
                new String[]{String.valueOf(limit), String.valueOf(start)})) {
            while (c.moveToNext()) result.add(new Chat(c));
        }
        return result;
    }

    /** Offset is measured from the newest turn. Each page is returned in reading order. */
    List<Turn> messages(String thread, int offset, int limit) {
        List<Turn> result = new ArrayList<>();
        try (Cursor c = open().rawQuery("SELECT mode,question,body,partial,speaker FROM messages WHERE thread=? "
                + "ORDER BY id DESC LIMIT ? OFFSET ?",
                new String[]{thread, String.valueOf(limit), String.valueOf(offset)})) {
            while (c.moveToNext()) {
                Turn t = new Turn(c.getString(0), c.getString(1), thread);
                t.body = c.getString(2);
                t.partial = c.getInt(3) != 0;
                t.speaker=c.getString(4);
                t.saved = true;
                result.add(t);
            }
        }
        Collections.reverse(result);
        return result;
    }

    List<String> context(String thread) {
        return context(thread,6);
    }

    List<String> context(String thread,int count) {
        if (thread == null) return Collections.emptyList();
        List<String> result = new ArrayList<>();
        for (Turn row : messages(thread, 0, count)) {
            result.add(row.question);
            result.add(row.body);
        }
        return result;
    }

    void rename(String thread, String name) {
        String title = ChatNavigation.title(name);
        if (title.isEmpty()) throw new IllegalArgumentException("Empty title");
        open().execSQL("UPDATE chats SET title=? WHERE thread=?", new Object[]{title, thread});
    }

    void pin(String thread, boolean pinned) {
        open().execSQL("UPDATE chats SET pinned=? WHERE thread=?", new Object[]{pinned ? 1 : 0, thread});
    }

    void delete(String thread) {
        open().delete("chats", "thread=?", new String[]{thread});
    }

    void clear() {
        open().delete("chats", null, null);
    }
}
