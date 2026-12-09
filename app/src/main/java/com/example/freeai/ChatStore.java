package com.example.freeai;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

/** Local-only chat and agent-run persistence. No network access is performed here. */
public final class ChatStore extends SQLiteOpenHelper {
    private static final String DB_NAME = "pyzagent.db";
    private static final int DB_VERSION = 1;

    public ChatStore(Context context) { super(context, DB_NAME, null, DB_VERSION); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE conversations (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE messages (id INTEGER PRIMARY KEY AUTOINCREMENT, conversation_id INTEGER NOT NULL, role TEXT NOT NULL, content TEXT NOT NULL, created_at INTEGER NOT NULL, FOREIGN KEY(conversation_id) REFERENCES conversations(id) ON DELETE CASCADE)");
        db.execSQL("CREATE INDEX messages_conversation_idx ON messages(conversation_id, created_at)");
        db.execSQL("PRAGMA foreign_keys=ON");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Future schema changes must use explicit migrations; never drop user chats.
    }

    public synchronized long createConversation(String title) {
        long now = System.currentTimeMillis();
        ContentValues values = new ContentValues();
        values.put("title", title == null || title.trim().isEmpty() ? "Cuộc trò chuyện mới" : title.trim());
        values.put("created_at", now);
        values.put("updated_at", now);
        return getWritableDatabase().insertOrThrow("conversations", null, values);
    }

    public synchronized long addMessage(long conversationId, ChatTurn.Role role, String content) {
        if (role == null) throw new IllegalArgumentException("role is required");
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues message = new ContentValues();
            message.put("conversation_id", conversationId);
            message.put("role", role.name());
            message.put("content", content == null ? "" : content);
            message.put("created_at", System.currentTimeMillis());
            long id = db.insertOrThrow("messages", null, message);
            ContentValues update = new ContentValues();
            update.put("updated_at", System.currentTimeMillis());
            db.update("conversations", update, "id=?", new String[]{String.valueOf(conversationId)});
            db.setTransactionSuccessful();
            return id;
        } finally { db.endTransaction(); }
    }

    public synchronized List<ChatTurn> getMessages(long conversationId) {
        List<ChatTurn> result = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query("messages",
                new String[]{"role", "content"}, "conversation_id=?",
                new String[]{String.valueOf(conversationId)}, null, null, "created_at ASC, id ASC")) {
            while (cursor.moveToNext()) {
                try {
                    result.add(new ChatTurn(ChatTurn.Role.valueOf(cursor.getString(0)), cursor.getString(1)));
                } catch (IllegalArgumentException ignored) { }
            }
        }
        return result;
    }

    public synchronized int deleteConversation(long conversationId) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("messages", "conversation_id=?", new String[]{String.valueOf(conversationId)});
            int count = db.delete("conversations", "id=?", new String[]{String.valueOf(conversationId)});
            db.setTransactionSuccessful();
            return count;
        } finally { db.endTransaction(); }
    }
}
