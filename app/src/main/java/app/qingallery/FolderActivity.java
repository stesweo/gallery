package app.qingallery;

import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The pictures of one folder (or all, favourites, videos, a search, the trash). */
public class FolderActivity extends Screen {
    private TileGrid grid;
    private TopBar top;
    private LinearLayout bar;
    /** Opened only to select, so leaving the selection goes back home. */
    private boolean fromHome;
    private String kind;
    private final List<Media> items = new ArrayList<>();
    /** Non-null while picking several. */
    private Set<Long> marked;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        kind = getIntent().getStringExtra("kind");
        LinearLayout page = column();
        top = topBar(Icon.LEFT, () -> onBackPressed());
        page.addView(top);
        grid = new TileGrid(this);
        page.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        bar = new LinearLayout(this);
        bar.setBackgroundColor(CARD);
        bar.setPadding(px(6), px(4), px(6), px(4));
        add("Share", Icon.SHARE, () -> share(picked()));
        add("Favourite", Icon.STAR, () -> {
            List<Media> chosen = picked();
            boolean all = true;
            for (Media m : chosen) all &= m.favourite;
            favourite(chosen, !all, this::done);
        });
        add("Move", Icon.MOVE, () -> transfer(picked(), false, this::done));
        add("Delete", Icon.TRASH, () -> trash(picked(), true, this::done));
        bar.setVisibility(View.GONE);
        page.addView(bar);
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

    private void add(String label, int icon, Runnable run) {
        bar.addView(action(label, icon, () -> {
            if (marked != null && !marked.isEmpty()) run.run();
        }), new LinearLayout.LayoutParams(0, -2, 1));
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
                if (kind.equals("screenshots") && !m.screenshot()) continue;
                if (kind.equals("search") && !m.name.toLowerCase(Locale.ROOT)
                        .contains(query.toLowerCase(Locale.ROOT))) continue;
                if (!kind.equals("videos") && !kind.equals("screenshots") && !kind.equals("trash")) {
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
                if (getIntent().hasExtra("select")) {
                    long first = getIntent().getLongExtra("select", -1);
                    getIntent().removeExtra("select");
                    fromHome = true;
                    select(true);
                    if (first >= 0) marked.add(first);
                    title();
                }
            });
        });
    }

    private void fill() {
        String group = prefs().getString("group", "Month");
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
        String kindName = getIntent().getStringExtra("title");
        int n = items.size();
        boolean picking = marked != null;
        top.title.setText(picking ? marked.size() + " selected" : kindName);
        top.lead.setImageDrawable(new Icon(picking ? Icon.CLOSE : Icon.LEFT, BRIGHT, px(26)));
        String what = kind.equals("videos") ? "video" : kind.equals("screenshots") ? "screenshot" : "item";
        String many = n == 0 ? "Nothing here" : n + " " + what + (n == 1 ? "" : "s");
        boolean everywhere = kind.equals("videos") || kind.equals("screenshots");
        top.note.setText(everywhere ? "From all folders  \u00b7  " + many : many);
        top.note.setVisibility(picking ? View.GONE : View.VISIBLE);
        bar.setVisibility(picking && !kind.equals("trash") ? View.VISIBLE : View.GONE);
    }

    private void select(boolean on) {
        marked = on ? new HashSet<>() : null;
        grid.marked(marked);
        title();
        if (!on && fromHome) finish();
        else if (!on) grid.requestFocus();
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
            choice(rows, "Group by", "group", "Month", "Day", "Month", "None");
            if (!kind.equals("videos") && !kind.equals("screenshots") && !kind.equals("trash")) {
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
