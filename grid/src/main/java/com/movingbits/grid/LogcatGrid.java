package com.movingbits.grid;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteStatement;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * A {@link DatabaseGrid} for logcat files.
 *
 * <p>The file is first imported into an SQLite database of its own through
 * {@link #importLogcat(File, InputStream)}; paging, sorting and searching then run as SQL, so
 * even large files need not be held in memory. Once the database is handed over through
 * {@link #setDatabase(SQLiteDatabase)}, the grid chooses the log table by itself and shows its
 * columns with readable titles: date, time, PID, TID, level, tag, any extra header fields and
 * the message. The line number of the file is the table's primary key, but is not displayed –
 * the grid's own row number takes its place.</p>
 *
 * <pre>{@code
 * File file = LogcatGrid.importLogcat(tempDir, inputStream);     // in the background
 * SQLiteDatabase db = SQLiteDatabase.openDatabase(file.getPath(), null, SQLiteDatabase.OPEN_READONLY);
 * LogcatGrid grid = new LogcatGrid(context);
 * grid.rowsPerPage(50).setDatabase(db);
 * grid.configuration(storedObject);
 * view.setGrid(grid);
 * // when done:
 * grid.close(); db.close(); LogcatGrid.deleteDatabase(file);
 * }</pre>
 *
 * <p>The database belongs to the application, like any other one handed to a
 * {@link DatabaseGrid}. It is meant to be temporary; {@link #cleanup(File, File)} removes
 * leftovers that a crash or a killed process left behind.</p>
 */
public class LogcatGrid extends DatabaseGrid {

    private static final String LOGTAG = "LogcatGrid";

    public static final String TABLE = "log";
    public static final String COL_LINE = "line";
    public static final String COL_DATE = "date";
    public static final String COL_TIME = "time";
    public static final String COL_PID = "pid";
    public static final String COL_TID = "tid";
    public static final String COL_LEVEL = "level";
    public static final String COL_TAG = "tag";
    public static final String COL_MESSAGE = "message";
    /** Extra header fields are stored as {@code extra1}, {@code extra2}, ... */
    public static final String COL_EXTRA_PREFIX = "extra";

    private static final String FILE_PREFIX = "logcat_";
    private static final String FILE_SUFFIX = ".sqlite";

    private final Context context;

    /**
     * @param context source of the column titles; an activity, so that they follow its locale
     */
    public LogcatGrid(final Context context) {
        super();
        this.context = context;
    }

    /**
     * Sets a database created by {@link #importLogcat(File, InputStream)} and shows its log
     * table right away.
     */
    @Override
    public LogcatGrid setDatabase(final SQLiteDatabase database) {
        super.setDatabase(database);
        if (database != null && setCurrentTable(TABLE)) {
            buildColumns(extraColumnCount(database));
        }
        return this;
    }

    /**
     * Replaces the columns derived from the table: the table only knows technical names, and
     * the extra columns, appended to it while importing, belong in front of the message.
     */
    private void buildColumns(final int extraColumns) {
        clearColumns();
        column(column(R.string.grid_logcat_date, COL_DATE, ColumnType.STRING, 60));
        column(column(R.string.grid_logcat_time, COL_TIME, ColumnType.STRING, 60));
        column(column(R.string.grid_logcat_pid, COL_PID, ColumnType.INTEGER, 50));
        column(column(R.string.grid_logcat_tid, COL_TID, ColumnType.INTEGER, 50));
        column(column(R.string.grid_logcat_level, COL_LEVEL, ColumnType.STRING, 50));
        column(column(R.string.grid_logcat_tag, COL_TAG, ColumnType.STRING, 80));
        for (int i = 1; i <= extraColumns; i++) {
            column(new GridColumn(context.getString(R.string.grid_logcat_extra, i)).name(COL_EXTRA_PREFIX + i)
                    .type(ColumnType.STRING).readOnly(true).widthDp(60));
        }
        column(column(R.string.grid_logcat_message, COL_MESSAGE, ColumnType.STRING, 800));
        fixedColumns(0);
    }

    private GridColumn column(final int titleId, final String name, final ColumnType type, final float widthDp) {
        // A log is evidence: nothing in it is to be edited.
        return new GridColumn(context.getString(titleId)).name(name).type(type).readOnly(true).widthDp(widthDp);
    }

    // ---------------------------------------------------------------- Files

    /**
     * Reads a logcat file into a new database file in the given folder.
     *
     * <p>This takes a while for large files and belongs on a background thread.</p>
     *
     * @param dir folder for the database; created if necessary
     * @param is  the file's content, read as UTF-8; it is not closed
     * @return the database file, already closed again
     * @throws IOException if the content cannot be read or stored; no file is left behind then
     */
    public static File importLogcat(final File dir, final InputStream is) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("cannot create " + dir);
        }
        final File file = File.createTempFile(FILE_PREFIX, FILE_SUFFIX, dir);
        // createTempFile leaves an empty file behind, which SQLite takes for a new database.
        boolean success = false;
        try (SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(file, null)) {
            db.execSQL("CREATE TABLE " + TABLE + " (" + COL_LINE + " INTEGER PRIMARY KEY, " + COL_DATE + " TEXT, " + COL_TIME + " TEXT, "
                    + COL_PID + " INTEGER, " + COL_TID + " INTEGER, " + COL_LEVEL + " TEXT, " + COL_TAG + " TEXT, " + COL_MESSAGE + " TEXT)");
            // One transaction for all rows: committing every row on its own would take minutes.
            db.beginTransaction();
            try {
                final Importer importer = new Importer(db);
                LogcatParser.parse(new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8)), importer::add);
                importer.close();
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
            success = true;
        } catch (RuntimeException e) {
            throw new IOException("cannot import logcat file", e);
        } finally {
            if (!success) {
                deleteDatabase(file);
            }
        }
        return file;
    }

    /** Deletes a database file together with its journal files. */
    public static void deleteDatabase(final File file) {
        if (file != null) {
            SQLiteDatabase.deleteDatabase(file);
        }
    }

    /**
     * Deletes every file in the folder except the database still in use (and its journal
     * files) – meant for the start of the application's viewer, to remove what a crash or a
     * killed process left behind.
     *
     * @param dir  folder handed to {@link #importLogcat(File, InputStream)}
     * @param keep database still in use, or {@code null} to delete everything
     */
    public static void cleanup(final File dir, final File keep) {
        final File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        final String keepName = keep == null ? null : keep.getName();
        for (File file : files) {
            // Journal files carry the database's name plus a suffix ("-journal", "-wal", ...).
            if ((keepName == null || !file.getName().startsWith(keepName)) && !file.delete()) {
                Log.w(LOGTAG, "cannot delete " + file);
            }
        }
    }

    private static int extraColumnCount(final SQLiteDatabase db) {
        int count = 0;
        try (Cursor cursor = db.rawQuery("PRAGMA table_info(" + TABLE + ")", null)) {
            final int name = cursor.getColumnIndex("name");
            while (cursor.moveToNext()) {
                if (name >= 0 && cursor.getString(name).startsWith(COL_EXTRA_PREFIX)) {
                    count++;
                }
            }
        } catch (RuntimeException e) {
            Log.w(LOGTAG, "table info not readable: " + e.getMessage());
        }
        return count;
    }

    /** Inserts the entries, adding a column whenever a line brings more extra fields than any before. */
    private static final class Importer {
        private static final int FIXED_COLUMNS = 8;
        private final SQLiteDatabase db;
        private SQLiteStatement insert;
        private int extraColumns = 0;

        Importer(final SQLiteDatabase db) {
            this.db = db;
            prepare();
        }

        private void prepare() {
            close();
            final StringBuilder sql = new StringBuilder("INSERT INTO " + TABLE + " (" + COL_LINE + ", " + COL_DATE + ", " + COL_TIME + ", "
                    + COL_PID + ", " + COL_TID + ", " + COL_LEVEL + ", " + COL_TAG + ", " + COL_MESSAGE);
            for (int i = 1; i <= extraColumns; i++) {
                sql.append(", ").append(COL_EXTRA_PREFIX).append(i);
            }
            sql.append(") VALUES (?");
            for (int i = 1; i < FIXED_COLUMNS + extraColumns; i++) {
                sql.append(", ?");
            }
            insert = db.compileStatement(sql.append(')').toString());
        }

        void add(final LogcatParser.Entry entry) {
            if (entry.extras.size() > extraColumns) {
                // Adding a column is cheap in SQLite: the rows stored so far are not rewritten, they read as NULL.
                for (int i = extraColumns + 1; i <= entry.extras.size(); i++) {
                    db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN " + COL_EXTRA_PREFIX + i + " TEXT");
                }
                extraColumns = entry.extras.size();
                prepare();
            }
            insert.clearBindings();
            insert.bindLong(1, entry.line);
            bindText(2, entry.date);
            bindText(3, entry.time);
            bindNumber(4, entry.pid);
            bindNumber(5, entry.tid);
            bindText(6, entry.level);
            bindText(7, entry.tag);
            insert.bindString(8, entry.message);
            for (int i = 0; i < entry.extras.size(); i++) {
                insert.bindString(FIXED_COLUMNS + 1 + i, entry.extras.get(i));
            }
            insert.executeInsert();
        }

        private void bindText(final int index, final String value) {
            if (value.isEmpty()) {
                insert.bindNull(index);
            } else {
                insert.bindString(index, value);
            }
        }

        private void bindNumber(final int index, final String value) {
            // NULL instead of 0 for lines without header, so that they sort apart and show empty.
            try {
                insert.bindLong(index, Long.parseLong(value));
            } catch (NumberFormatException e) {
                insert.bindNull(index);
            }
        }

        void close() {
            if (insert != null) {
                insert.close();
                insert = null;
            }
        }
    }
}
