package com.kaelthr.xinxia;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class NotificationStore extends SQLiteOpenHelper {
    private static final String DB_NAME = "xinxia.db";
    private static final int DB_VERSION = 13;
    public static final String MANUAL_PKG = "__manual__";

    public static class Item {
        public long id;
        public String pkg;
        public String label;
        public String title;
        public String text;
        public long postTime;
        public String nkey;
        public String category;
        public boolean read;
        public boolean pinned;
        public boolean manualPinned;
        public boolean todoDone;
        public int groupCount = 1;
        public boolean child = false;
        public boolean expanded = false;
        public String groupKey = "";
        public boolean groupAllSelected = false;
        public long[] groupMemberIds = new long[0];
        public boolean groupPinned = false;
        public String groupPreviewText;
        public String groupPreviewCategory;
        public long groupPreviewTime = 0;
        public long deleteTime = 0;

        public Item copy() {
            Item copy = new Item();
            copy.id = id;
            copy.pkg = pkg;
            copy.label = label;
            copy.title = title;
            copy.text = text;
            copy.postTime = postTime;
            copy.nkey = nkey;
            copy.read = read;
            copy.category = category;
            copy.pinned = pinned;
            copy.manualPinned = manualPinned;
            copy.todoDone = todoDone;
            copy.groupCount = groupCount;
            copy.child = child;
            copy.expanded = expanded;
            copy.groupKey = groupKey;
            copy.groupAllSelected = groupAllSelected;
            copy.groupMemberIds = groupMemberIds == null ? new long[0] : groupMemberIds.clone();
            copy.groupPinned = groupPinned;
            copy.groupPreviewText = groupPreviewText;
            copy.groupPreviewCategory = groupPreviewCategory;
            copy.groupPreviewTime = groupPreviewTime;
            copy.deleteTime = deleteTime;
            return copy;
        }
    }

    public static class AppEntry {
        public String pkg;
        public String label;

        public AppEntry(String pkg, String label) {
            this.pkg = pkg;
            this.label = label;
        }
    }

    public NotificationStore(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE notifications (" +
                "_id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "pkg TEXT NOT NULL," +
                "label TEXT," +
                "title TEXT," +
                "text TEXT," +
                "post_time INTEGER NOT NULL," +
                "nkey TEXT," +
                "is_read INTEGER NOT NULL DEFAULT 0," +
                "category TEXT NOT NULL DEFAULT ''," +
                "pinned INTEGER NOT NULL DEFAULT 0," +
                "manual_pinned INTEGER NOT NULL DEFAULT 0," +
                "todo_done INTEGER NOT NULL DEFAULT 0," +
                "action_needed INTEGER NOT NULL DEFAULT 0," +
                "todo_cleared INTEGER NOT NULL DEFAULT 0," +
                "read_time INTEGER NOT NULL DEFAULT 0," +
                "todo_done_time INTEGER NOT NULL DEFAULT 0," +
                "deleted INTEGER NOT NULL DEFAULT 0," +
                "delete_time INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX idx_notif_time ON notifications(post_time)");
        db.execSQL("CREATE INDEX idx_notif_key ON notifications(nkey)");
        db.execSQL("CREATE INDEX idx_notif_pkg ON notifications(pkg)");
        createFts(db, false);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE notifications ADD COLUMN category TEXT NOT NULL DEFAULT ''");
        }
        if (oldVersion < 3) {
            backfillCategories(db);
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE notifications ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0");
        }
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE notifications ADD COLUMN manual_pinned INTEGER NOT NULL DEFAULT 0");
        }
        if (oldVersion < 6) {
            db.execSQL("ALTER TABLE notifications ADD COLUMN todo_done INTEGER NOT NULL DEFAULT 0");
        }
        if (oldVersion < 7) {
            db.execSQL("ALTER TABLE notifications ADD COLUMN action_needed INTEGER NOT NULL DEFAULT 0");
        }
        if (oldVersion < 8) {
            db.execSQL("ALTER TABLE notifications ADD COLUMN todo_cleared INTEGER NOT NULL DEFAULT 0");
        }
        if (oldVersion < 9) {
            db.execSQL("ALTER TABLE notifications ADD COLUMN read_time INTEGER NOT NULL DEFAULT 0");
            db.execSQL("UPDATE notifications SET read_time=post_time WHERE is_read=1");
        }
        if (oldVersion < 10) {
            db.execSQL("ALTER TABLE notifications ADD COLUMN todo_done_time INTEGER NOT NULL DEFAULT 0");
            db.execSQL("UPDATE notifications SET todo_done_time=post_time WHERE todo_done=1");
        }
        if (oldVersion < 11) {
            db.execSQL("ALTER TABLE notifications ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE notifications ADD COLUMN delete_time INTEGER NOT NULL DEFAULT 0");
        }
        if (oldVersion < 13) {
            createFts(db, true);
        }
    }

    private void createFts(SQLiteDatabase db, boolean backfill) {
        try {
            db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS notifications_fts USING fts4(" +
                    "search_text, tokenize=unicode61)");
            db.execSQL("CREATE TRIGGER IF NOT EXISTS notif_fts_ad AFTER DELETE ON notifications BEGIN " +
                    "DELETE FROM notifications_fts WHERE rowid=old._id; END");
            if (backfill) {
                rebuildFts(db);
            }
        } catch (Exception ignored) {
            // 设备 SQLite 不支持 FTS4 时自动回退 LIKE 查询
        }
    }

    private boolean hasFts(SQLiteDatabase db) {
        Cursor c = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='notifications_fts'", null);
        try {
            return c.moveToFirst();
        } finally {
            c.close();
        }
    }

    private static boolean ftsSearchable(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            if (Character.isLetterOrDigit(cp)) {
                return true;
            }
            i += Character.charCount(cp);
        }
        return false;
    }

    private static String buildSearchText(String pkg, String label, String title,
                                         String text, String category) {
        StringBuilder sb = new StringBuilder();
        appendSearchPart(sb, pkg);
        appendSearchPart(sb, label);
        appendSearchPart(sb, title);
        appendSearchPart(sb, text);
        appendSearchPart(sb, category);
        return sb.toString();
    }

    private static void appendSearchPart(StringBuilder sb, String part) {
        if (part == null) {
            return;
        }
        for (int i = 0; i < part.length(); ) {
            int cp = part.codePointAt(i);
            sb.appendCodePoint(cp).append(' ');
            i += Character.charCount(cp);
        }
        sb.append(' ');
    }

    private void rebuildFts(SQLiteDatabase db) {
        try {
            db.execSQL("DELETE FROM notifications_fts");
            Cursor c = db.query("notifications",
                    new String[]{"_id", "pkg", "label", "title", "text", "category"},
                    null, null, null, null, null);
            try {
                while (c.moveToNext()) {
                    long id = c.getLong(0);
                    String searchText = buildSearchText(c.getString(1), c.getString(2),
                            c.getString(3), c.getString(4), c.getString(5));
                    db.execSQL("INSERT INTO notifications_fts(rowid, search_text) VALUES (?,?)",
                            new Object[]{id, searchText});
                }
            } finally {
                c.close();
            }
        } catch (Exception ignored) {
        }
    }

    private void updateFts(SQLiteDatabase db, long id, String pkg, String label, String title,
                           String text, String category) {
        try {
            db.execSQL("DELETE FROM notifications_fts WHERE rowid=?", new Object[]{id});
            db.execSQL("INSERT INTO notifications_fts(rowid, search_text) VALUES (?,?)",
                    new Object[]{id, buildSearchText(pkg, label, title, text, category)});
        } catch (Exception ignored) {
        }
    }

    private void backfillCategories(SQLiteDatabase db) {
        List<long[]> ids = new ArrayList<>();
        List<String> titles = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        Cursor c = db.query("notifications", new String[]{"_id", "title", "text"},
                "category='' OR category IS NULL", null, null, null, null);
        try {
            while (c.moveToNext()) {
                long id = c.getLong(0);
                String title = c.isNull(1) ? "" : c.getString(1);
                String text = c.isNull(2) ? "" : c.getString(2);
                ids.add(new long[]{id});
                titles.add(title);
                texts.add(text);
            }
        } finally {
            c.close();
        }
        for (int i = 0; i < ids.size(); i++) {
            ContentValues cv = new ContentValues();
            cv.put("category", CategoryClassifier.classify(titles.get(i), texts.get(i)));
            db.update("notifications", cv, "_id=?", new String[]{String.valueOf(ids.get(i)[0])});
        }
    }

    public long save(String pkg, String label, String title, String text, long time, String key,
                     String category, boolean pinned, boolean actionNeeded) {
        SQLiteDatabase db = getWritableDatabase();
        if (key == null || key.trim().isEmpty()) {
            key = pkg + "|" + title + "|" + text;
        }
        Cursor c = db.query("notifications",
                new String[]{"_id", "title", "text", "category", "pinned", "manual_pinned"},
                "nkey=? AND deleted=0", new String[]{key}, null, null, "post_time DESC", "1");
        try {
            if (c.moveToFirst()) {
                long id = c.getLong(0);
                String oldTitle = c.isNull(1) ? "" : c.getString(1);
                String oldText = c.isNull(2) ? "" : c.getString(2);
                String oldCategory = c.isNull(3) ? "" : c.getString(3);
                boolean changed = !equal(oldTitle, title) || !equal(oldText, text);
                if (!changed) {
                    // 同一条通知被系统重复投递时只刷新时间，避免重复归档
                    ContentValues cv = new ContentValues();
                    cv.put("label", label);
                    cv.put("title", title);
                    cv.put("text", text);
                    cv.put("post_time", time);
                    if (oldCategory.isEmpty()) {
                        cv.put("category", category);
                    }
                    db.update("notifications", cv, "_id=?", new String[]{String.valueOf(id)});
                    String nowCategory = oldCategory.isEmpty() ? category : oldCategory;
                    updateFts(db, id, pkg, label, title, text, nowCategory);
                    return id;
                }
                // 同一个 key 但内容变了：说明是同一会话的新消息，追加新记录，
                // 不能覆盖旧记录，否则会看不到前几天的消息
            }
        } finally {
            c.close();
        }
        ContentValues cv = new ContentValues();
        cv.put("pkg", pkg);
        cv.put("label", label);
        cv.put("title", title);
        cv.put("text", text);
        cv.put("post_time", time);
        cv.put("nkey", key);
        cv.put("category", category);
        cv.put("is_read", 0);
        cv.put("pinned", pinned ? 1 : 0);
        cv.put("manual_pinned", 0);
        cv.put("action_needed", actionNeeded ? 1 : 0);
        cv.put("todo_cleared", 0);
        long id = db.insert("notifications", null, cv);
        if (id > 0) {
            updateFts(db, id, pkg, label, title, text, category);
        }
        return id;
    }

    private static boolean equal(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    public List<Item> query(String pkg, String search, String category) {
        return queryPage(pkg, search, category, false, false, 0);
    }

    public List<Item> queryPage(String pkg, String search, String category,
                                boolean onlyUnread, boolean onlyPinned, int limit) {
        List<Item> out = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        StringBuilder where = new StringBuilder("1=1");
        List<String> args = new ArrayList<>();
        where.append(" AND pkg!=?");
        args.add(MANUAL_PKG);
        where.append(" AND deleted=0");
        if (pkg != null && !pkg.isEmpty()) {
            where.append(" AND pkg=?");
            args.add(pkg);
        }
        if (category != null && !category.isEmpty()) {
            where.append(" AND category=?");
            args.add(category);
        }
        if (onlyUnread) {
            where.append(" AND is_read=0");
        }
        if (onlyPinned) {
            where.append(" AND pinned=1");
        }
        String term = search == null ? "" : search.trim();
        if (!term.isEmpty()) {
            if (hasFts(db) && ftsSearchable(term)) {
                StringBuilder qb = new StringBuilder();
                appendSearchPart(qb, term);
                String fts = "\"" + qb.toString().trim().replace("\"", "\"\"") + "\"";
                where.append(" AND _id IN (SELECT rowid FROM notifications_fts WHERE notifications_fts MATCH ?)");
                args.add(fts);
            } else {
                String like = "%" + term + "%";
                where.append(" AND (title LIKE ? OR text LIKE ? OR label LIKE ? OR pkg LIKE ? OR category LIKE ?)");
                args.add(like);
                args.add(like);
                args.add(like);
                args.add(like);
                args.add(like);
            }
        }
        Cursor c = db.query("notifications",
                new String[]{"_id", "pkg", "label", "title", "text", "post_time", "nkey", "is_read", "category", "pinned", "manual_pinned", "todo_done"},
                where.toString(), args.toArray(new String[0]), null, null, "pinned DESC, post_time DESC",
                limit > 0 ? String.valueOf(limit) : null);
        try {
            while (c.moveToNext()) {
                Item it = new Item();
                it.id = c.getLong(0);
                it.pkg = c.getString(1);
                it.label = c.getString(2);
                it.title = c.getString(3);
                it.text = c.getString(4);
                it.postTime = c.getLong(5);
                it.nkey = c.getString(6);
                it.read = c.getInt(7) != 0;
                it.category = c.getString(8);
                it.pinned = c.getInt(9) != 0;
                it.manualPinned = c.getInt(10) != 0;
                it.todoDone = c.getInt(11) != 0;
                out.add(it);
            }
        } finally {
            c.close();
        }
        return out;
    }

    public Map<String, Integer> countConversations(String pkg, String search, String category,
                                                   boolean onlyUnread, boolean onlyPinned) {
        Map<String, Integer> out = new HashMap<>();
        SQLiteDatabase db = getReadableDatabase();
        StringBuilder where = new StringBuilder("1=1");
        List<String> args = new ArrayList<>();
        where.append(" AND pkg!=?");
        args.add(MANUAL_PKG);
        where.append(" AND deleted=0");
        if (pkg != null && !pkg.isEmpty()) {
            where.append(" AND pkg=?");
            args.add(pkg);
        }
        if (category != null && !category.isEmpty()) {
            where.append(" AND category=?");
            args.add(category);
        }
        if (onlyUnread) {
            where.append(" AND is_read=0");
        }
        if (onlyPinned) {
            where.append(" AND pinned=1");
        }
        String term = search == null ? "" : search.trim();
        if (!term.isEmpty()) {
            if (hasFts(db) && ftsSearchable(term)) {
                StringBuilder qb = new StringBuilder();
                appendSearchPart(qb, term);
                String fts = "\"" + qb.toString().trim().replace("\"", "\"\"") + "\"";
                where.append(" AND _id IN (SELECT rowid FROM notifications_fts WHERE notifications_fts MATCH ?)");
                args.add(fts);
            } else {
                String like = "%" + term + "%";
                where.append(" AND (title LIKE ? OR text LIKE ? OR label LIKE ? OR pkg LIKE ? OR category LIKE ?)");
                args.add(like);
                args.add(like);
                args.add(like);
                args.add(like);
                args.add(like);
            }
        }
        Cursor c = db.rawQuery("SELECT pkg, title, COUNT(*) FROM notifications WHERE " +
                where + " GROUP BY pkg, title", args.toArray(new String[0]));
        try {
            while (c.moveToNext()) {
                String title = c.isNull(1) ? "" : c.getString(1);
                out.put(c.getString(0) + "\u0000" + title, c.getInt(2));
            }
        } finally {
            c.close();
        }
        return out;
    }

    public int unreadCount() {
        return scalar("SELECT COUNT(*) FROM notifications WHERE is_read=0 AND pkg!=? AND deleted=0",
                new String[]{MANUAL_PKG});
    }

    public int totalCount() {
        return scalar("SELECT COUNT(*) FROM notifications WHERE pkg!=? AND deleted=0",
                new String[]{MANUAL_PKG});
    }

    public int countSince(long t) {
        return scalar("SELECT COUNT(*) FROM notifications WHERE post_time>? AND pkg!=? AND deleted=0",
                new String[]{String.valueOf(t), MANUAL_PKG});
    }

    private int scalar(String sql, String[] args) {
        Cursor c = getReadableDatabase().rawQuery(sql, args);
        try {
            return c.moveToFirst() ? c.getInt(0) : 0;
        } finally {
            c.close();
        }
    }

    public void markAllRead() {
        ContentValues cv = new ContentValues();
        cv.put("is_read", 1);
        cv.put("read_time", System.currentTimeMillis());
        getWritableDatabase().update("notifications", cv, "is_read=0 AND deleted=0", null);
    }

    public void markRead(long id) {
        ContentValues cv = new ContentValues();
        cv.put("is_read", 1);
        cv.put("read_time", System.currentTimeMillis());
        getWritableDatabase().update("notifications", cv, "_id=?", new String[]{String.valueOf(id)});
    }

    public int cleanupOldNotifications() {
        return cleanupOldNotifications(24);
    }

    public int cleanupOldNotifications(int hours) {
        long cutoff = System.currentTimeMillis() - Math.max(1, hours) * 60L * 60L * 1000L;
        String where = "pkg!=? AND deleted=0 AND is_read=1 AND read_time>0 AND read_time<?"
                + " AND pinned=0 AND NOT (action_needed=1 AND todo_cleared=0)";
        return getWritableDatabase().delete("notifications", where,
                new String[]{MANUAL_PKG, String.valueOf(cutoff)});
    }

    public void updateCategory(long id, String category) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("category", category);
        db.update("notifications", cv, "_id=?", new String[]{String.valueOf(id)});
        Cursor c = db.query("notifications",
                new String[]{"pkg", "label", "title", "text", "category"},
                "_id=?", new String[]{String.valueOf(id)}, null, null, null);
        try {
            if (c.moveToFirst()) {
                updateFts(db, id, c.getString(0), c.getString(1), c.getString(2),
                        c.getString(3), c.getString(4));
            }
        } finally {
            c.close();
        }
    }

    public void setPinnedByUser(long id, boolean pinned) {
        ContentValues cv = new ContentValues();
        cv.put("pinned", pinned ? 1 : 0);
        cv.put("manual_pinned", 1);
        if (pinned) {
            cv.put("todo_cleared", 0);
        }
        getWritableDatabase().update("notifications", cv, "_id=?", new String[]{String.valueOf(id)});
    }

    public void setAutoPinned(long id, boolean pinned) {
        ContentValues cv = new ContentValues();
        cv.put("pinned", pinned ? 1 : 0);
        cv.put("manual_pinned", 0);
        if (pinned) {
            cv.put("todo_cleared", 0);
        }
        getWritableDatabase().update("notifications", cv, "_id=?", new String[]{String.valueOf(id)});
    }

    public void setTodoDone(long id, boolean done) {
        ContentValues cv = new ContentValues();
        cv.put("todo_done", done ? 1 : 0);
        cv.put("todo_done_time", done ? System.currentTimeMillis() : 0);
        getWritableDatabase().update("notifications", cv, "_id=?", new String[]{String.valueOf(id)});
    }

    public void cleanupCompletedTodos() {
        cleanupCompletedTodos(24);
    }

    public void cleanupCompletedTodos(int hours) {
        long cutoff = System.currentTimeMillis() - Math.max(1, hours) * 60L * 60L * 1000L;
        getWritableDatabase().delete("notifications",
                "todo_done=1 AND todo_done_time>0 AND todo_done_time<? AND pinned=0 AND deleted=0",
                new String[]{String.valueOf(cutoff)});
    }

    public void recomputeActionNeeded() {
        SQLiteDatabase db = getWritableDatabase();
        List<long[]> ids = new ArrayList<>();
        List<String> pkgs = new ArrayList<>();
        List<String> titles = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        List<Integer> flags = new ArrayList<>();
        Cursor c = db.query("notifications", new String[]{"_id", "pkg", "title", "text", "action_needed"},
                "deleted=0", null, null, null, null);
        try {
            while (c.moveToNext()) {
                ids.add(new long[]{c.getLong(0)});
                pkgs.add(c.isNull(1) ? "" : c.getString(1));
                titles.add(c.isNull(2) ? "" : c.getString(2));
                texts.add(c.isNull(3) ? "" : c.getString(3));
                flags.add(c.getInt(4));
            }
        } finally {
            c.close();
        }
        for (int i = 0; i < ids.size(); i++) {
            if (MANUAL_PKG.equals(pkgs.get(i))) {
                continue;
            }
            int needed = TodoClassifier.needsAction(titles.get(i), texts.get(i)) ? 1 : 0;
            if (needed != flags.get(i)) {
                ContentValues cv = new ContentValues();
                cv.put("action_needed", needed);
                db.update("notifications", cv, "_id=?", new String[]{String.valueOf(ids.get(i)[0])});
            }
        }
    }

    public List<Item> queryConversation(String pkg, String title) {
        List<Item> out = new ArrayList<>();
        Cursor c = getReadableDatabase().query("notifications",
                new String[]{"_id", "pkg", "label", "title", "text", "post_time", "nkey", "is_read", "category", "pinned", "manual_pinned", "todo_done"},
                "pkg=? AND pkg!=? AND title=? AND deleted=0", new String[]{pkg, MANUAL_PKG, title == null ? "" : title},
                null, null, "post_time DESC", "100");
        try {
            while (c.moveToNext()) {
                Item it = new Item();
                it.id = c.getLong(0);
                it.pkg = c.getString(1);
                it.label = c.getString(2);
                it.title = c.getString(3);
                it.text = c.getString(4);
                it.postTime = c.getLong(5);
                it.nkey = c.getString(6);
                it.read = c.getInt(7) != 0;
                it.category = c.getString(8);
                it.pinned = c.getInt(9) != 0;
                it.manualPinned = c.getInt(10) != 0;
                it.todoDone = c.getInt(11) != 0;
                out.add(it);
            }
        } finally {
            c.close();
        }
        return out;
    }

    public List<Item> queryTodo() {
        List<Item> out = new ArrayList<>();
        Cursor c = getReadableDatabase().query("notifications",
                new String[]{"_id", "pkg", "label", "title", "text", "post_time", "nkey", "is_read", "category", "pinned", "manual_pinned", "todo_done"},
                "(pinned=1 OR action_needed=1) AND todo_cleared=0 AND deleted=0", null, null, null, "todo_done ASC, pinned DESC, post_time DESC");
        try {
            while (c.moveToNext()) {
                Item it = new Item();
                it.id = c.getLong(0);
                it.pkg = c.getString(1);
                it.label = c.getString(2);
                it.title = c.getString(3);
                it.text = c.getString(4);
                it.postTime = c.getLong(5);
                it.nkey = c.getString(6);
                it.read = c.getInt(7) != 0;
                it.category = c.getString(8);
                it.pinned = c.getInt(9) != 0;
                it.manualPinned = c.getInt(10) != 0;
                it.todoDone = c.getInt(11) != 0;
                out.add(it);
            }
        } finally {
            c.close();
        }
        return out;
    }

    public void delete(long id) {
        ContentValues cv = new ContentValues();
        cv.put("deleted", 1);
        cv.put("delete_time", System.currentTimeMillis());
        getWritableDatabase().update("notifications", cv, "_id=?", new String[]{String.valueOf(id)});
    }

    public void clear() {
        ContentValues cv = new ContentValues();
        cv.put("deleted", 1);
        cv.put("delete_time", System.currentTimeMillis());
        getWritableDatabase().update("notifications", cv, "deleted=0", null);
    }

    public int trashCount() {
        return scalar("SELECT COUNT(*) FROM notifications WHERE deleted=1", null);
    }

    public List<Item> queryTrash() {
        List<Item> out = new ArrayList<>();
        Cursor c = getReadableDatabase().query("notifications",
                new String[]{"_id", "pkg", "label", "title", "text", "post_time", "nkey", "is_read", "category", "pinned", "manual_pinned", "todo_done", "delete_time"},
                "deleted=1", null, null, null, "delete_time DESC");
        try {
            while (c.moveToNext()) {
                Item it = new Item();
                it.id = c.getLong(0);
                it.pkg = c.getString(1);
                it.label = c.getString(2);
                it.title = c.getString(3);
                it.text = c.getString(4);
                it.postTime = c.getLong(5);
                it.nkey = c.getString(6);
                it.read = c.getInt(7) != 0;
                it.category = c.getString(8);
                it.pinned = c.getInt(9) != 0;
                it.manualPinned = c.getInt(10) != 0;
                it.todoDone = c.getInt(11) != 0;
                it.deleteTime = c.getLong(12);
                out.add(it);
            }
        } finally {
            c.close();
        }
        return out;
    }

    public void restore(long id) {
        ContentValues cv = new ContentValues();
        cv.put("deleted", 0);
        cv.put("delete_time", 0);
        getWritableDatabase().update("notifications", cv, "_id=?", new String[]{String.valueOf(id)});
    }

    public int restoreAllTrash() {
        ContentValues cv = new ContentValues();
        cv.put("deleted", 0);
        cv.put("delete_time", 0);
        return getWritableDatabase().update("notifications", cv, "deleted=1", null);
    }

    public void purgeAllTrash() {
        getWritableDatabase().delete("notifications", "deleted=1", null);
    }

    public int purgeTrashSelected(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        SQLiteDatabase db = getWritableDatabase();
        int deleted = 0;
        db.beginTransaction();
        try {
            for (Long id : ids) {
                if (id == null) {
                    continue;
                }
                deleted += db.delete("notifications", "deleted=1 AND _id=?",
                        new String[]{String.valueOf(id)});
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return deleted;
    }

    public int purgeExpiredTrash() {
        return purgeExpiredTrash(7);
    }

    public int purgeExpiredTrash(int days) {
        long cutoff = System.currentTimeMillis()
                - Math.max(1, days) * 24L * 60L * 60L * 1000L;
        return getWritableDatabase().delete("notifications",
                "deleted=1 AND delete_time>0 AND delete_time<?",
                new String[]{String.valueOf(cutoff)});
    }

    public void clearCompletedTodos() {
        ContentValues cv = new ContentValues();
        cv.put("todo_cleared", 1);
        cv.put("todo_done", 0);
        getWritableDatabase().update("notifications", cv, "todo_done=1", null);
    }

    public boolean hasAiTodo(long sourceId) {
        Cursor c = getReadableDatabase().query("notifications", new String[]{"_id"},
                "nkey=? AND deleted=0", new String[]{"ai_todo|" + sourceId}, null, null, null, "1");
        try {
            return c.moveToFirst();
        } finally {
            c.close();
        }
    }

    public void updateTodo(long id, String title, String text, String category) {
        ContentValues cv = new ContentValues();
        cv.put("title", title);
        cv.put("text", text == null ? "" : text);
        cv.put("category", category == null ? "" : category);
        getWritableDatabase().update("notifications", cv, "_id=?", new String[]{String.valueOf(id)});
    }

    public void clearTodo(long id) {
        ContentValues cv = new ContentValues();
        cv.put("todo_cleared", 1);
        cv.put("todo_done", 0);
        getWritableDatabase().update("notifications", cv, "_id=?", new String[]{String.valueOf(id)});
    }

    public long addAiTodo(long sourceId, String title, String note, String category) {
        long now = System.currentTimeMillis();
        ContentValues cv = new ContentValues();
        cv.put("pkg", MANUAL_PKG);
        cv.put("label", "AI");
        cv.put("title", title);
        cv.put("text", note == null ? "" : note);
        cv.put("post_time", now);
        cv.put("nkey", "ai_todo|" + sourceId);
        cv.put("is_read", 1);
        cv.put("category", category == null ? "" : category);
        cv.put("pinned", 0);
        cv.put("manual_pinned", 0);
        cv.put("todo_done", 0);
        cv.put("action_needed", 1);
        cv.put("todo_cleared", 0);
        return getWritableDatabase().insert("notifications", null, cv);
    }

    public long addManualTodo(String title, String text, String category) {
        long now = System.currentTimeMillis();
        ContentValues cv = new ContentValues();
        cv.put("pkg", MANUAL_PKG);
        cv.put("label", "手动");
        cv.put("title", title);
        cv.put("text", text == null ? "" : text);
        cv.put("post_time", now);
        cv.put("nkey", "manual|" + now + "|" + System.nanoTime());
        cv.put("is_read", 1);
        cv.put("category", category == null ? "" : category);
        cv.put("pinned", 0);
        cv.put("manual_pinned", 0);
        cv.put("todo_done", 0);
        cv.put("action_needed", 1);
        cv.put("todo_cleared", 0);
        return getWritableDatabase().insert("notifications", null, cv);
    }

    public List<AppEntry> apps() {
        List<AppEntry> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT pkg, COALESCE(MAX(label), pkg) AS label FROM notifications WHERE pkg!=? AND deleted=0 GROUP BY pkg ORDER BY label COLLATE NOCASE",
                new String[]{MANUAL_PKG});
        try {
            while (c.moveToNext()) {
                out.add(new AppEntry(c.getString(0), c.getString(1)));
            }
        } finally {
            c.close();
        }
        return out;
    }
}
