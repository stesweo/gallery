package app.qingallery;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.KeyEvent;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The folders. Also the picker other apps get when they ask for a photo or video. */
public class MainActivity extends Screen {
    private TileGrid grid;
    private TextView count;
    private List<Media> all = new ArrayList<>();
    private boolean asked;

    /** Set while another app is waiting for a picture. */
    private boolean picking() {
        String a = getIntent().getAction();
        return Intent.ACTION_PICK.equals(a) || Intent.ACTION_GET_CONTENT.equals(a);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout page = column();
        count = text("", 17, DIM, false);
        page.addView(header(text(picking() ? "Choose" : "Gallery", 34, BRIGHT, true), count));
        grid = new TileGrid(this);
        page.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        page.addView(hints("#: Options (hold)", "*: Search"));
        setContentView(page);
        grid.listen(new TileGrid.Listener() {
            @Override
            public void open(TileGrid.Tile t) {
                openFolder((Intent) t.what);
            }

            @Override
            public void hold(TileGrid.Tile t) {
                folderOptions(t);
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
        if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            count.setText("No access. OK to allow");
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

    private Set<String> set(String key) {
        return new HashSet<>(prefs().getStringSet(key, new HashSet<>()));
    }

    private void fill() {
        Set<String> pinned = set("pinned"), hidden = set("hidden");
        String type = getIntent().getType();
        List<Media> shown = new ArrayList<>(), favourites = new ArrayList<>(), videos = new ArrayList<>();
        for (Media m : all) {
            if (hidden.contains(m.bucket)) continue;
            if (picking() && type != null && !type.startsWith("*") && !m.mime.startsWith(type.split("/")[0])) continue;
            shown.add(m);
            if (m.favourite) favourites.add(m);
            if (m.video) videos.add(m);
        }
        List<Media.Folder> folders = Media.folders(shown);
        String sort = prefs().getString("folderSort", "Newest first");
        folders.sort((a, b) -> {
            int pin = Boolean.compare(pinned.contains(b.id), pinned.contains(a.id));
            if (pin != 0) return pin;
            if (sort.equals("Name")) return a.name.compareToIgnoreCase(b.name);
            if (sort.equals("Most items")) return b.items.size() - a.items.size();
            return Long.compare(b.items.get(0).time, a.items.get(0).time);
        });
        List<TileGrid.Tile> tiles = new ArrayList<>();
        tile(tiles, "All", shown, into("all", null, "All"));
        if (!favourites.isEmpty()) tile(tiles, "Favourites", favourites, into("favourites", null, "Favourites"));
        if (!videos.isEmpty()) tile(tiles, "Videos", videos, into("videos", null, "Videos"));
        for (Media.Folder f : folders) tile(tiles, f.name, f.items, into("folder", f.id, f.name));
        grid.show(shown.isEmpty() ? new ArrayList<>() : tiles, prefs().getInt("folderColumns", 2));
        count.setText(shown.isEmpty() ? "No photos yet" : folders.size() + " folders");
    }

    private Intent into(String kind, String bucket, String title) {
        return new Intent(this, FolderActivity.class).putExtra("kind", kind).putExtra("bucket", bucket)
                .putExtra("title", title);
    }

    private void tile(List<TileGrid.Tile> tiles, String name, List<Media> items, Intent open) {
        if (items.isEmpty()) return;
        TileGrid.Tile t = new TileGrid.Tile();
        t.title = name;
        t.note = items.size() + (items.size() == 1 ? " item" : " items");
        t.cover = items.get(0);
        t.what = open;
        tiles.add(t);
    }

    private void openFolder(Intent i) {
        if (picking()) {
            i.putExtra("pick", true).putExtra("type", getIntent().getType());
            startActivityForResult(i, 2);
        } else {
            startActivity(i);
        }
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
        Intent i = (Intent) t.what;
        String id = i.getStringExtra("bucket");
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

    @Override
    void options() {
        String sort = prefs().getString("folderSort", "Newest first");
        int columns = prefs().getInt("folderColumns", 2);
        List<Row> rows = new ArrayList<>();
        TileGrid.Tile t = grid.focused();
        if (t != null && ((Intent) t.what).getStringExtra("bucket") != null) {
            rows.add(row("This folder: pin or hide", () -> folderOptions(t)));
        }
        rows.add(new Row("Sort folders", sort, () -> choose("Sort folders",
                new String[]{"Newest first", "Name", "Most items"}, sort, s -> {
                    prefs().edit().putString("folderSort", s).apply();
                    fill();
                })));
        rows.add(new Row("Columns", String.valueOf(columns), () -> {
            prefs().edit().putInt("folderColumns", columns == 2 ? 3 : 2).apply();
            fill();
        }));
        if (!set("hidden").isEmpty()) {
            rows.add(row("Show hidden folders", () -> {
                prefs().edit().remove("hidden").apply();
                fill();
            }));
        }
        rows.add(row("Trash", () -> startActivity(into("trash", null, "Trash"))));
        sheet("Options", rows);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int key = e.getKeyCode();
        if ((key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER)
                && checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            if (e.getAction() == KeyEvent.ACTION_UP) {
                startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.fromParts("package", getPackageName(), null)));
            }
            return true;
        }
        if (e.getKeyCode() == KeyEvent.KEYCODE_STAR) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                ask("Search by name", "", s -> openFolder(into("search", null, "Search").putExtra("query", s)));
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
}
