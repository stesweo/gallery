package app.qingallery;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** One photo or video, and the queries that find them. */
final class Media {
    long id, size, time, modified, duration;
    int width, height;
    boolean video, favourite;
    String name = "", bucket = "", bucketName = "", path = "", mime = "image/*";
    Uri uri;

    /** A folder and what is in it, newest first. */
    static final class Folder {
        String id, name, path;
        final List<Media> items = new ArrayList<>();
    }

    private static final String[] COLUMNS = {"_id", "media_type", "_display_name", "_size", "datetaken",
            "date_modified", "duration", "bucket_id", "bucket_display_name", "relative_path", "width", "height",
            "is_favorite", "mime_type"};

    /** Everything on the phone, or with [trashed] only what is in the trash. */
    static List<Media> all(Context context, boolean trashed) {
        List<Media> out = new ArrayList<>();
        ContentResolver resolver = context.getContentResolver();
        Bundle query = new Bundle();
        query.putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "media_type IN (1,3)");
        if (trashed) query.putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY);
        try (Cursor c = resolver.query(MediaStore.Files.getContentUri("external"), COLUMNS, query, null)) {
            while (c != null && c.moveToNext()) {
                Media m = new Media();
                m.id = c.getLong(0);
                m.video = c.getInt(1) == 3;
                m.name = text(c.getString(2), "");
                m.size = c.getLong(3);
                long taken = c.getLong(4);
                m.modified = c.getLong(5) * 1000;
                m.time = taken > 0 ? taken : m.modified;
                m.duration = c.getLong(6);
                m.bucket = text(c.getString(7), "");
                m.bucketName = text(c.getString(8), "Phone");
                m.path = text(c.getString(9), "");
                m.width = c.getInt(10);
                m.height = c.getInt(11);
                m.favourite = c.getInt(12) == 1;
                m.mime = text(c.getString(13), m.video ? "video/*" : "image/*");
                m.uri = ContentUris.withAppendedId(m.video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                        : MediaStore.Images.Media.EXTERNAL_CONTENT_URI, m.id);
                out.add(m);
            }
        } catch (RuntimeException unavailable) {
            // No permission or no storage: an empty gallery says so.
        }
        out.sort((a, b) -> Long.compare(b.time, a.time));
        return out;
    }

    /** A screenshot, whichever folder it ended up in. */
    boolean screenshot() {
        if (video) return false;
        return path.toLowerCase(Locale.ROOT).contains("screenshot")
                || name.toLowerCase(Locale.ROOT).startsWith("screenshot");
    }

    private static String text(String s, String otherwise) {
        return s == null ? otherwise : s;
    }

    static List<Folder> folders(List<Media> all) {
        Map<String, Folder> map = new LinkedHashMap<>();
        for (Media m : all) {
            Folder f = map.get(m.bucket);
            if (f == null) {
                f = new Folder();
                f.id = m.bucket;
                f.name = m.bucketName;
                f.path = m.path;
                map.put(m.bucket, f);
            }
            f.items.add(m);
        }
        return new ArrayList<>(map.values());
    }

    static Comparator<Media> order(String by) {
        switch (by) {
            case "Oldest first":
                return (a, b) -> Long.compare(a.time, b.time);
            case "Name":
                return (a, b) -> a.name.toLowerCase(Locale.ROOT).compareTo(b.name.toLowerCase(Locale.ROOT));
            case "Largest first":
                return (a, b) -> Long.compare(b.size, a.size);
            default:
                return (a, b) -> Long.compare(b.time, a.time);
        }
    }
}
