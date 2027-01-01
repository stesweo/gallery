package app.qingallery;

import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The pictures of one folder (or all, favourites, videos, a search, the trash). */
public class FolderActivity extends Screen {
    private TileGrid grid;
    private TextView count, left, right;
    private String kind;
    private final List<Media> items = new ArrayList<>();
    /** Non-null while picking several. */
    private Set<Long> marked;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        kind = getIntent().getStringExtra("kind");
        LinearLayout page = column();
        count = text("", 17, DIM, false);
        page.addView(header(text(getIntent().getStringExtra("title"), 30, BRIGHT, true), count));
        grid = new TileGrid(this);
        page.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout hints = hints("#: Options (hold)", "*: Select");
        left = (TextView) hints.getChildAt(0);
        right = (TextView) hints.getChildAt(1);
        page.addView(hints);
        setContentView(page);
        grid.listen(new TileGrid.Listener() {
            @Override
            public void open(TileGrid.Tile t) {
                Media m = t.cover;
                if (marked != null) {
                    mark(m);
                } else if (getIntent().getBooleanExtra("pick", false)) {
                    setResult(RESULT_OK, new Intent().setData(m.uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                    finish();
                } else if (kind.equals("trash")) {
                    trashSheet(picked());
                } else {
                    ViewerActivity.list = new ArrayList<>(items);
                    startActivity(new Intent(FolderActivity.this, ViewerActivity.class)
                            .putExtra("at", items.indexOf(m)));
                }
            }

            @Override
            public void hold(TileGrid.Tile t) {
                if (marked == null) {
                    select(true);
                    mark(t.cover);
                } else {
                    options();
                }
            }

            @Override
            public void focus(TileGrid.Tile t) {
            }
        });
        grid.requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        String bucket = getIntent().getStringExtra("bucket");
        String query = getIntent().getStringExtra("query");
        String type = getIntent().getStringExtra("type");
        String show = prefs().getString("show", "Photos and videos");
        String sort = prefs().getString("sort", "Newest first");
        Set<String> hidden = new HashSet<>(prefs().getStringSet("hidden", new HashSet<>()));
        IO.execute(() -> {
            List<Media> found = new ArrayList<>();
            for (Media m : Media.all(this, kind.equals("trash"))) {
                if (kind.equals("folder") && !m.bucket.equals(bucket)) continue;
                if (!kind.equals("folder") && !kind.equals("trash") && hidden.contains(m.bucket)) continue;
                if (kind.equals("favourites") && !m.favourite) continue;
                if (kind.equals("videos") && !m.video) continue;
                if (kind.equals("search") && !m.name.toLowerCase(Locale.ROOT)
                        .contains(query.toLowerCase(Locale.ROOT))) continue;
                if (!kind.equals("videos") && !kind.equals("trash")) {
                    if (show.equals("Photos") && m.video || show.equals("Videos") && !m.video) continue;
                }
                if (type != null && !type.startsWith("*") && !m.mime.startsWith(type.split("/")[0])) continue;
                found.add(m);
            }
            found.sort(Media.order(sort));
            ui.post(() -> {
                items.clear();
                items.addAll(found);
                fill();
            });
        });
    }

    private void fill() {
        String group = prefs().getString("group", "Day");
        String sort = prefs().getString("sort", "Newest first");
        boolean dated = sort.equals("Newest first") || sort.equals("Oldest first");
        List<TileGrid.Tile> tiles = new ArrayList<>();
        String last = "";
        String today = date(System.currentTimeMillis(), "yyyyMMdd");
        String yesterday = date(System.currentTimeMillis() - 86_400_000L, "yyyyMMdd");
        for (Media m : items) {
            if (dated && !group.equals("None")) {
                String heading;
                if (group.equals("Month")) {
                    heading = date(m.time, "MMMM yyyy");
                } else {
                    String day = date(m.time, "yyyyMMdd");
                    heading = day.equals(today) ? "Today" : day.equals(yesterday) ? "Yesterday"
                            : date(m.time, day.startsWith(today.substring(0, 4)) ? "EEE, MMM d" : "MMM d, yyyy");
                }
                if (!heading.equals(last)) tiles.add(TileGrid.Tile.heading(last = heading));
            }
            TileGrid.Tile t = new TileGrid.Tile();
            t.cover = m;
            tiles.add(t);
        }
        grid.show(tiles, prefs().getInt("columns", 3));
        title();
    }

    private void title() {
        count.setText(marked != null ? marked.size() + " selected"
                : items.isEmpty() ? "Nothing here" : items.size() + (items.size() == 1 ? " item" : " items"));
        left.setText("#: Options (hold)");
        right.setText(marked != null ? "*: Done" : "*: Select");
    }

    private void select(boolean on) {
        marked = on ? new HashSet<>() : null;
        grid.marked(marked);
        title();
    }

    private void mark(Media m) {
        if (!marked.remove(m.id)) marked.add(m.id);
        grid.invalidate();
        title();
    }

    /** What the options act on: the marked ones, or else the one under the cursor. */
    private List<Media> picked() {
        List<Media> out = new ArrayList<>();
        if (marked != null) {
            for (Media m : items) if (marked.contains(m.id)) out.add(m);
        } else if (grid.focused() != null) {
            out.add(grid.focused().cover);
        }
        return out;
    }

    private void done() {
        if (marked != null) select(false);
        load();
    }

    private void trashSheet(List<Media> chosen) {
        List<Row> rows = new ArrayList<>();
        rows.add(row("Restore", () -> trash(chosen, false, this::done)));
        rows.add(row("Delete forever", () -> deleteForever(chosen, this::done)));
        sheet(chosen.size() == 1 ? chosen.get(0).name : chosen.size() + " items", rows);
    }

    @Override
    void options() {
        List<Media> chosen = picked();
        List<Row> rows = new ArrayList<>();
        if (kind.equals("trash")) {
            if (!chosen.isEmpty()) {
                rows.add(row("Restore", () -> trash(chosen, false, this::done)));
                rows.add(row("Delete forever", () -> deleteForever(chosen, this::done)));
                rows.add(row("Empty trash", () -> deleteForever(new ArrayList<>(items), this::done)));
            }
        } else {
            if (!chosen.isEmpty()) {
                rows.add(row("Share", () -> share(chosen)));
                boolean all = true;
                for (Media m : chosen) all &= m.favourite;
                boolean on = !all;
                rows.add(row(on ? "Add to favourites" : "Remove from favourites",
                        () -> favourite(chosen, on, this::done)));
                rows.add(row("Copy to", () -> transfer(chosen, true, this::done)));
                rows.add(row("Move to", () -> transfer(chosen, false, this::done)));
                if (chosen.size() == 1) rows.add(row("Rename", () -> rename(chosen.get(0), this::done)));
                rows.add(row("Move to trash", () -> trash(chosen, true, this::done)));
            }
            rows.add(row(marked == null ? "Select items" : "Stop selecting", () -> select(marked == null)));
            if (marked != null) {
                rows.add(row("Select all", () -> {
                    for (Media m : items) marked.add(m.id);
                    grid.invalidate();
                    title();
                }));
            }
        }
        if (marked == null) {
            choice(rows, "Sort by", "sort", "Newest first", "Newest first", "Oldest first", "Name", "Largest first");
            choice(rows, "Group by", "group", "Day", "Day", "Month", "None");
            if (!kind.equals("videos") && !kind.equals("trash")) {
                choice(rows, "Show", "show", "Photos and videos", "Photos and videos", "Photos", "Videos");
            }
            int columns = prefs().getInt("columns", 3);
            rows.add(new Row("Columns", String.valueOf(columns), () -> {
                prefs().edit().putInt("columns", columns == 4 ? 2 : columns + 1).apply();
                fill();
            }));
        }
        sheet("Options", rows);
    }

    private void choice(List<Row> rows, String label, String key, String first, String... options) {
        String now = prefs().getString(key, first);
        rows.add(new Row(label, now, () -> choose(label, options, now, s -> {
            prefs().edit().putString(key, s).apply();
            load();
        })));
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_STAR) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) select(marked == null);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    public void onBackPressed() {
        if (marked != null) select(false);
        else super.onBackPressed();
    }
}
