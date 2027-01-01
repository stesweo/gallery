package app.qingallery;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The home screen, with two tabs. Photos: a row of folders (Screenshots and Videos first, gathered
 * from everywhere) over everything by month. Folders: Favourites, Trash and every folder.
 * Also the picker other apps get when they ask for a photo or video.
 */
public class MainActivity extends Screen {
    private static final String[] SORTS = {"Recent", "Name (A\u2013Z)", "Name (Z\u2013A)", "Modified", "Size"};
    private static final int PHOTOS = 0, FOLDERS = 1;

    private TileGrid grid;
    private TopBar top;
    private final TextView[] tabs = new TextView[2];
    private final android.view.View[] pills = new android.view.View[2];
    private int tab = PHOTOS;
    private List<Media> all = new ArrayList<>();
    /** Everything the photos tab shows, for the viewer to page through. */
    private final List<Media> shown = new ArrayList<>();
    private boolean asked;

    /** Set while another app is waiting for a picture. */
    private boolean picking() {
        String a = getIntent().getAction();
        return Intent.ACTION_PICK.equals(a) || Intent.ACTION_GET_CONTENT.equals(a);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) tab = b.getInt("tab");
        LinearLayout page = column();
        top = topBar(-1, null);
        page.addView(top);
        grid = new TileGrid(this);
        page.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        page.addView(tabBar());
        setContentView(page);
        grid.listen(new TileGrid.Listener() {
            @Override
            public void open(TileGrid.Tile t) {
                if (t.what != null) openFolder((Intent) t.what);
                else openPhoto(t.cover);
            }

            @Override
            public void hold(TileGrid.Tile t) {
                if (t.what != null) folderOptions(t);
                else if (!picking()) openFolder(into("all", null, "All").putExtra("select", t.cover.id));
            }

            @Override
            public void focus(TileGrid.Tile t) {
            }

            @Override
            public void side() {
                sortMenu();
            }
        });
        grid.requestFocus();
    }

    private LinearLayout tabBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(CARD);
        String[] names = {"Photos", "Folders"};
        int[] icons = {Icon.PHOTOS, Icon.FOLDER};
        for (int i = 0; i < 2; i++) {
            int which = i;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(0, px(7), 0, px(8));
            FrameLayout pill = new FrameLayout(this);
            android.widget.ImageView mark = new android.widget.ImageView(this);
            mark.setImageDrawable(new Icon(icons[i], BRIGHT, px(26)));
            mark.setScaleType(android.widget.ImageView.ScaleType.CENTER);
            pill.addView(mark, new FrameLayout.LayoutParams(-1, -1));
            cell.addView(pill, new LinearLayout.LayoutParams(px(64), px(30)));
            TextView label = text(names[i], 18, DIM, false);
            label.setPadding(0, px(6), 0, 0);
            cell.addView(label);
            cell.setFocusable(true);
            cell.setDefaultFocusHighlightEnabled(false);
            cell.setOnClickListener(v -> show(which));
            cell.setOnFocusChangeListener((v, on) -> paintTabs());
            tabs[i] = label;
            pills[i] = pill;
            bar.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
        }
        return bar;
    }

    /** The open tab is white on a grey pill; a tab under the keys gets a white ring. */
    private void paintTabs() {
        for (int i = 0; i < 2; i++) {
            boolean open = i == tab, under = ((android.view.View) pills[i].getParent()).isFocused();
            tabs[i].setTextColor(open || under ? 0xFFFFFFFF : DIM);
            tabs[i].setTypeface(open ? bold : medium);
            android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
            pill.setCornerRadius(px(15));
            pill.setColor(open ? HIGH : 0);
            if (under) pill.setStroke(px(2), 0xFFFFFFFF);
            pills[i].setBackground(pill);
        }
    }

    private void show(int which) {
        tab = which;
        grid.show(new ArrayList<>(), 1);
        grid.scrollTo(0, 0);
        fill();
        grid.requestFocus();
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("tab", tab);
    }

    private boolean allowed() {
        return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    protected void onResume() {
        super.onResume();
        paintTabs();
        if (!allowed()) {
            note("No access. OK to allow");
            if (!asked) {
                asked = true;
                requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, 1);
            }
            return;
        }
        load();
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] names, int[] results) {
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) load();
    }

    private void load() {
        IO.execute(() -> {
            List<Media> found = Media.all(this, false);
            ui.post(() -> {
                all = found;
                fill();
            });
        });
    }

    private void note(String s) {
        top.note.setText(s);
        top.note.setVisibility(s.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
    }

    private Set<String> set(String key) {
        return new HashSet<>(prefs().getStringSet(key, new HashSet<>()));
    }

    private void fill() {
        paintTabs();
        top.title.setText(picking() ? "Choose" : "Gallery");
        Set<String> hidden = set("hidden");
        String type = getIntent().getType();
        shown.clear();
        for (Media m : all) {
            if (hidden.contains(m.bucket)) continue;
            if (picking() && type != null && !type.startsWith("*") && !m.mime.startsWith(type.split("/")[0])) continue;
            shown.add(m);
        }
        note(shown.isEmpty() ? "No photos yet" : "");
        // The folders start right at the top with Favourites and Trash.
        top.setVisibility(tab == FOLDERS && !picking() && !shown.isEmpty()
                ? android.view.View.GONE : android.view.View.VISIBLE);
        if (tab == PHOTOS) photos();
        else folders();
    }

    private List<Media.Folder> sorted() {
        Set<String> pinned = set("pinned");
        String sort = prefs().getString("albumSort", SORTS[0]);
        List<Media.Folder> folders = Media.folders(shown);
        folders.sort((a, b) -> {
            int pin = Boolean.compare(pinned.contains(b.id), pinned.contains(a.id));
            if (pin != 0) return pin;
            if (sort.equals(SORTS[1])) return a.name.compareToIgnoreCase(b.name);
            if (sort.equals(SORTS[2])) return b.name.compareToIgnoreCase(a.name);
            if (sort.equals(SORTS[3])) return Long.compare(modified(b), modified(a));
            if (sort.equals(SORTS[4])) return Long.compare(bytes(b), bytes(a));
            return Long.compare(b.items.get(0).time, a.items.get(0).time);
        });
        return folders;
    }

    private static long modified(Media.Folder f) {
        long latest = 0;
        for (Media m : f.items) latest = Math.max(latest, m.modified);
        return latest;
    }

    private static long bytes(Media.Folder f) {
        long sum = 0;
        for (Media m : f.items) sum += m.size;
        return sum;
    }

    private void photos() {
        List<TileGrid.Tile> tiles = new ArrayList<>();
        List<Media> screenshots = new ArrayList<>(), videos = new ArrayList<>();
        for (Media m : shown) {
            if (m.screenshot()) screenshots.add(m);
            if (m.video) videos.add(m);
        }
        strip(tiles, "Screenshots", screenshots, into("screenshots", null, "Screenshots"));
        strip(tiles, "Videos", videos, into("videos", null, "Videos"));
        for (Media.Folder f : sorted()) {
            // The Screenshots folder is already there, with the ones from elsewhere too.
            if (f.name.equalsIgnoreCase("Screenshots")) continue;
            strip(tiles, f.name, f.items, into("folder", f.id, f.name));
        }
        String last = "";
        String year = date(System.currentTimeMillis(), "yyyy");
        for (Media m : shown) {
            String month = date(m.time, date(m.time, "yyyy").equals(year) ? "MMMM" : "MMMM yyyy");
            if (!month.equals(last)) tiles.add(TileGrid.Tile.heading(last = month));
            TileGrid.Tile t = new TileGrid.Tile();
            t.cover = m;
            tiles.add(t);
        }
        grid.show(tiles, prefs().getInt("columns", 3));
    }

    private void strip(List<TileGrid.Tile> tiles, String name, List<Media> items, Intent open) {
        if (items.isEmpty()) return;
        TileGrid.Tile t = new TileGrid.Tile();
        t.title = name;
        t.strip = true;
        t.cover = items.get(0);
        t.what = open;
        tiles.add(t);
    }

    private void folders() {
        List<TileGrid.Tile> tiles = new ArrayList<>();
        button(tiles, "Favourites", Icon.STAR, into("favourites", null, "Favourites"));
        button(tiles, "Trash", Icon.TRASH, into("trash", null, "Trash"));
        TileGrid.Tile heading = TileGrid.Tile.heading("Folders");
        heading.side = prefs().getString("albumSort", SORTS[0]);
        tiles.add(heading);
        for (Media.Folder f : sorted()) {
            TileGrid.Tile t = new TileGrid.Tile();
            t.title = f.name;
            t.note = f.items.size() + (f.items.size() == 1 ? " item" : " items") + "  \u00b7  " + size(bytes(f));
            t.cover = f.items.get(0);
            t.what = into("folder", f.id, f.name);
            tiles.add(t);
        }
        grid.show(tiles, prefs().getInt("folderColumns", 2));
    }

    private void button(List<TileGrid.Tile> tiles, String name, int icon, Intent open) {
        TileGrid.Tile t = new TileGrid.Tile();
        t.title = name;
        t.icon = icon;
        t.what = open;
        tiles.add(t);
    }

    private Intent into(String kind, String bucket, String title) {
        return new Intent(this, FolderActivity.class).putExtra("kind", kind).putExtra("bucket", bucket)
                .putExtra("title", title);
    }

    private void openFolder(Intent i) {
        if (picking()) {
            i.putExtra("pick", true).putExtra("type", getIntent().getType());
            startActivityForResult(i, 2);
        } else {
            startActivity(i);
        }
    }

    private void openPhoto(Media m) {
        if (picking()) {
            setResult(RESULT_OK, new Intent().setData(m.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            finish();
            return;
        }
        ViewerActivity.list = new ArrayList<>(shown);
        startActivity(new Intent(this, ViewerActivity.class).putExtra("at", shown.indexOf(m)));
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request == 2) {
            if (result == RESULT_OK && data != null) {
                setResult(RESULT_OK, data.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                finish();
            }
            return;
        }
        super.onActivityResult(request, result, data);
    }

    private void folderOptions(TileGrid.Tile t) {
        String id = ((Intent) t.what).getStringExtra("bucket");
        if (id == null) {
            options();
            return;
        }
        boolean pinned = set("pinned").contains(id);
        List<Row> rows = new ArrayList<>();
        rows.add(row(pinned ? "Unpin folder" : "Pin folder", () -> toggle("pinned", id)));
        rows.add(row("Hide folder", () -> toggle("hidden", id)));
        sheet(t.title, rows);
    }

    private void toggle(String key, String id) {
        Set<String> s = set(key);
        if (!s.remove(id)) s.add(id);
        prefs().edit().putStringSet(key, s).apply();
        fill();
    }

    private void sortMenu() {
        menu(SORTS, prefs().getString("albumSort", SORTS[0]), s -> {
            prefs().edit().putString("albumSort", s).apply();
            fill();
        });
    }

    @Override
    void options() {
        List<Row> rows = new ArrayList<>();
        TileGrid.Tile t = grid.focused();
        if (t != null && t.what != null && ((Intent) t.what).getStringExtra("bucket") != null) {
            rows.add(row("This folder: pin or hide", () -> folderOptions(t)));
        }
        rows.add(row(tab == PHOTOS ? "Go to Folders" : "Go to Photos", () -> show(1 - tab)));
        rows.add(row("Search", this::search));
        if (tab == FOLDERS) {
            rows.add(new Row("Sort folders", prefs().getString("albumSort", SORTS[0]), this::sortMenu));
        } else if (!picking()) {
            rows.add(row("Select items", () -> openFolder(into("all", null, "All").putExtra("select", -1L))));
        }
        String key = tab == PHOTOS ? "columns" : "folderColumns";
        int columns = prefs().getInt(key, tab == PHOTOS ? 3 : 2);
        rows.add(new Row("Columns", String.valueOf(columns), () -> {
            int next = tab == PHOTOS ? (columns == 4 ? 2 : columns + 1) : (columns == 2 ? 3 : 2);
            prefs().edit().putInt(key, next).apply();
            fill();
        }));
        if (!set("hidden").isEmpty()) {
            rows.add(row("Show hidden folders", () -> {
                prefs().edit().remove("hidden").apply();
                fill();
            }));
        }
        sheet("Options", rows);
    }

    private void search() {
        ask("Search by name", "", s -> openFolder(into("search", null, "Search").putExtra("query", s)));
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int key = e.getKeyCode();
        boolean first = e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0;
        if ((key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER) && !allowed()) {
            if (e.getAction() == KeyEvent.ACTION_UP) {
                startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.fromParts("package", getPackageName(), null)));
            }
            return true;
        }
        if (key == KeyEvent.KEYCODE_1 || key == KeyEvent.KEYCODE_3) {
            if (first) show(key == KeyEvent.KEYCODE_1 ? PHOTOS : FOLDERS);
            return true;
        }
        if (key == KeyEvent.KEYCODE_STAR) {
            if (first) search();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    public void onBackPressed() {
        if (tab == FOLDERS) show(PHOTOS);
        else super.onBackPressed();
    }
}
