package app.qingallery;

import android.app.Activity;
import android.app.Dialog;
import android.app.PendingIntent;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.SpannableStringBuilder;
import android.text.style.ImageSpan;
import android.text.format.Formatter;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * What every screen shares: the look, the option sheets, the # key, and changing files (Android asks
 * the person before an app changes a photo it did not make).
 */
public abstract class Screen extends Activity {
    static final int BLACK = 0xFF000000, CARD = 0xFF141416, HIGH = 0xFF2C2C2E, DIM = 0xFF8E8E93,
            TEXT = 0xFFC7C7CC, BRIGHT = 0xFFE5E5EA;

    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    final Handler ui = new Handler(Looper.getMainLooper());
    Typeface medium, bold;
    private float unit;
    private Runnable granted;
    private static final int ASK = 41;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        medium = Typeface.createFromAsset(getAssets(), "sf_medium.otf");
        bold = Typeface.createFromAsset(getAssets(), "sf_bold.otf");
        unit = getResources().getDisplayMetrics().widthPixels / 480f;
    }

    /** Sizes are the F21 Pro's own pixels, on a screen 480 wide. */
    int px(float v) {
        return Math.round(v * unit);
    }

    SharedPreferences prefs() {
        return getSharedPreferences("gallery", Context.MODE_PRIVATE);
    }

    TextView text(String s, float size, int color, boolean heavy) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * unit);
        t.setTextColor(color);
        t.setTypeface(heavy ? bold : medium);
        t.setIncludeFontPadding(false);
        return t;
    }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundColor(BLACK);
        return l;
    }

    /** A title with a smaller note on the right. */
    LinearLayout header(TextView title, TextView note) {
        LinearLayout l = new LinearLayout(this);
        l.setPadding(px(20), px(16), px(20), px(10));
        l.setGravity(Gravity.BOTTOM);
        title.setSingleLine();
        l.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        l.addView(note);
        return l;
    }

    /** Title at the left, with an optional back or close icon before it and the options dots after. */
    static final class TopBar extends LinearLayout {
        TextView title, note;
        android.widget.ImageView lead;

        TopBar(Context c) {
            super(c);
        }
    }

    TopBar topBar(int leadIcon, Runnable lead) {
        TopBar bar = new TopBar(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(px(16), px(14), px(6), px(10));
        bar.lead = tap(leadIcon < 0 ? Icon.LEFT : leadIcon, lead);
        bar.lead.setPadding(0, px(8), px(10), px(8));
        bar.addView(bar.lead, new LinearLayout.LayoutParams(px(38), px(44)));
        if (leadIcon < 0) bar.lead.setVisibility(View.GONE);
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        bar.title = text("", 28, BRIGHT, true);
        bar.title.setSingleLine();
        bar.note = text("", 15, DIM, false);
        bar.note.setPadding(0, px(5), 0, 0);
        bar.note.setVisibility(View.GONE);
        words.addView(bar.title);
        words.addView(bar.note);
        bar.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        android.widget.ImageView more = tap(Icon.MORE, this::options);
        more.setPadding(px(10), px(10), px(10), px(10));
        bar.addView(more, new LinearLayout.LayoutParams(px(44), px(44)));
        return bar;
    }

    /** An icon for touch only; the keys reach the same things through # and Back. */
    private android.widget.ImageView tap(int icon, Runnable run) {
        android.widget.ImageView v = new android.widget.ImageView(this);
        v.setImageDrawable(new Icon(icon, BRIGHT, px(26)));
        v.setScaleType(android.widget.ImageView.ScaleType.CENTER);
        v.setOnClickListener(x -> {
            if (run != null) run.run();
        });
        v.setFocusable(false);
        return v;
    }

    /** An icon over a word in a bottom bar; the focused one sits on a grey card and turns white. */
    TextView action(String label, int icon, Runnable run) {
        TextView t = text(label, 15, TEXT, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, px(8), 0, px(8));
        t.setCompoundDrawables(null, new Icon(icon, BRIGHT, px(28)), null, null);
        t.setCompoundDrawablePadding(px(6));
        t.setBackground(look(px(16)));
        t.setFocusable(true);
        t.setDefaultFocusHighlightEnabled(false);
        t.setOnFocusChangeListener((v, on) -> {
            t.setTextColor(on ? 0xFFFFFFFF : TEXT);
            t.setTypeface(on ? bold : medium);
        });
        t.setOnClickListener(v -> run.run());
        return t;
    }

    /** A small menu under the top right, the current choice ticked. */
    void menu(String[] options, String current, java.util.function.Consumer<String> then) {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(new Frame(CARD, px(16)));
        box.setPadding(px(8), px(8), px(8), px(8));
        View first = null;
        for (String o : options) {
            boolean now = o.equals(current);
            TextView t = text(o, 20, now ? 0xFFFFFFFF : TEXT, now);
            t.setPadding(px(14), px(14), px(14), px(14));
            t.setCompoundDrawables(new Icon(Icon.CHECK, now ? 0xFFFFFFFF : 0, px(22)), null, null, null);
            t.setCompoundDrawablePadding(px(10));
            t.setBackground(look(px(10)));
            t.setFocusable(true);
            t.setDefaultFocusHighlightEnabled(false);
            t.setOnClickListener(v -> {
                d.dismiss();
                then.accept(o);
            });
            box.addView(t, new LinearLayout.LayoutParams(-1, -2));
            if (now) first = t;
        }
        d.setContentView(box);
        Window w = d.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0));
        w.setGravity(Gravity.TOP | Gravity.END);
        WindowManager.LayoutParams p = w.getAttributes();
        p.x = px(14);
        p.y = px(140);
        w.setAttributes(p);
        w.setLayout(px(240), ViewGroup.LayoutParams.WRAP_CONTENT);
        w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        d.show();
        if (first != null) first.requestFocus();
    }

    /** The key hints along the bottom. */
    LinearLayout hints(String left, String right) {
        LinearLayout l = new LinearLayout(this);
        l.setPadding(px(18), px(8), px(18), px(10));
        TextView a = text("", 15, DIM, false);
        a.setText(arrows(left));
        TextView b = text("", 15, DIM, false);
        b.setText(arrows(right));
        l.addView(a, new LinearLayout.LayoutParams(0, -2, 1));
        l.addView(b);
        return l;
    }

    /** Puts drawn chevrons where a hint says {up}, {down}, {left} or {right}. */
    CharSequence arrows(String s) {
        SpannableStringBuilder out = new SpannableStringBuilder(s);
        String[] words = {"{up}", "{down}", "{left}", "{right}"};
        for (int i = 0; i < words.length; i++) {
            for (int at; (at = out.toString().indexOf(words[i])) >= 0; ) {
                out.replace(at, at + words[i].length(), "\u00a0");
                out.setSpan(new ImageSpan(new Icon(i, DIM, px(18)), ImageSpan.ALIGN_BASELINE), at, at + 1, 0);
            }
        }
        return out;
    }

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    // ---- option sheets ----

    static final class Row {
        final String label, value;
        final Runnable run;

        Row(String label, String value, Runnable run) {
            this.label = label;
            this.value = value;
            this.run = run;
        }
    }

    static Row row(String label, Runnable run) {
        return new Row(label, "", run);
    }

    private static StateListDrawable look(int radius) {
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_focused}, new Frame(HIGH, radius));
        d.addState(new int[]{android.R.attr.state_pressed}, new Frame(HIGH, radius));
        d.addState(new int[]{}, new ColorDrawable(0));
        return d;
    }

    private Dialog panel(String title, LinearLayout body) {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(new Frame(CARD, px(28)));
        box.setPadding(px(10), px(16), px(10), px(10));
        TextView head = text(title, 24, BRIGHT, true);
        head.setPadding(px(18), 0, px(18), px(10));
        box.addView(head);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);
        box.addView(scroll, new LinearLayout.LayoutParams(-1, -2));
        d.setContentView(box);
        Window w = d.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0));
        w.setGravity(Gravity.BOTTOM);
        w.setLayout(getResources().getDisplayMetrics().widthPixels - px(16), ViewGroup.LayoutParams.WRAP_CONTENT);
        w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        return d;
    }

    /** A list of choices from the bottom of the screen. */
    void sheet(String title, List<Row> rows) {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        Dialog d = panel(title, body);
        for (Row r : rows) {
            LinearLayout line = new LinearLayout(this);
            line.setPadding(px(18), px(13), px(18), px(13));
            // A long value goes under its label instead of squeezing it.
            if (r.value.length() > 20) {
                line.setOrientation(LinearLayout.VERTICAL);
                line.addView(text(r.label, 15, DIM, false));
                line.addView(text(r.value, 19, BRIGHT, false));
            } else {
                line.setGravity(Gravity.CENTER_VERTICAL);
                line.addView(text(r.label, 20, BRIGHT, false), new LinearLayout.LayoutParams(0, -2, 1));
                line.addView(text(r.value, 16, DIM, false));
            }
            line.setBackground(look(px(16)));
            line.setFocusable(true);
            line.setDefaultFocusHighlightEnabled(false);
            line.setOnClickListener(v -> {
                d.dismiss();
                if (r.run != null) r.run.run();
            });
            body.addView(line, new LinearLayout.LayoutParams(-1, -2));
        }
        d.show();
        if (body.getChildCount() > 0) body.getChildAt(0).requestFocus();
    }

    /** Pick one of some words; the current one is marked. */
    void choose(String title, String[] options, String current, java.util.function.Consumer<String> then) {
        List<Row> rows = new ArrayList<>();
        for (String o : options) rows.add(new Row(o, o.equals(current) ? "Current" : "", () -> then.accept(o)));
        sheet(title, rows);
    }

    void confirm(String title, String yes, Runnable then) {
        List<Row> rows = new ArrayList<>();
        rows.add(row("Cancel", null));
        rows.add(row(yes, then));
        sheet(title, rows);
    }

    void ask(String title, String value, java.util.function.Consumer<String> then) {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        Dialog d = panel(title, body);
        EditText field = new EditText(this);
        field.setText(value);
        field.setSingleLine(true);
        field.setTypeface(medium);
        field.setTextColor(BRIGHT);
        field.setTextSize(TypedValue.COMPLEX_UNIT_PX, 22 * unit);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.selectAll();
        field.setOnEditorActionListener((v, action, event) -> {
            if (event == null || event.getAction() == KeyEvent.ACTION_DOWN) {
                d.dismiss();
                String s = field.getText().toString().trim();
                if (!s.isEmpty()) then.accept(s);
            }
            return true;
        });
        body.addView(field, new LinearLayout.LayoutParams(-1, -2));
        d.show();
        field.requestFocus();
    }

    // ---- the # key, which stands in for a menu button ----

    /** What holding # opens. */
    void options() {
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_POUND || k == KeyEvent.KEYCODE_MENU) {
            if (e.getAction() == KeyEvent.ACTION_DOWN
                    && e.getRepeatCount() == (k == KeyEvent.KEYCODE_MENU ? 0 : 1)) {
                options();
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    // ---- changing files ----

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != ASK) return;
        Runnable then = granted;
        granted = null;
        if (result == RESULT_OK && then != null) then.run();
    }

    private void consent(PendingIntent intent, Runnable then) {
        granted = then;
        try {
            startIntentSenderForResult(intent.getIntentSender(), ASK, null, 0, 0, 0);
        } catch (IntentSender.SendIntentException e) {
            toast("Android did not allow that");
        }
    }

    private static List<Uri> uris(List<Media> items) {
        List<Uri> out = new ArrayList<>();
        for (Media m : items) out.add(m.uri);
        return out;
    }

    /** To the trash, or back out of it. Android shows its own question. */
    void trash(List<Media> items, boolean into, Runnable then) {
        if (items.isEmpty()) return;
        consent(MediaStore.createTrashRequest(getContentResolver(), uris(items), into), then);
    }

    void deleteForever(List<Media> items, Runnable then) {
        if (items.isEmpty()) return;
        consent(MediaStore.createDeleteRequest(getContentResolver(), uris(items)), then);
    }

    void favourite(List<Media> items, boolean on, Runnable then) {
        if (items.isEmpty()) return;
        consent(MediaStore.createFavoriteRequest(getContentResolver(), uris(items), on), () -> {
            for (Media m : items) m.favourite = on;
            then.run();
        });
    }

    private void write(List<Media> items, Runnable then) {
        consent(MediaStore.createWriteRequest(getContentResolver(), uris(items)), then);
    }

    void rename(Media m, Runnable then) {
        int dot = m.name.lastIndexOf('.');
        String end = dot < 0 ? "" : m.name.substring(dot);
        ask("Rename", dot < 0 ? m.name : m.name.substring(0, dot), name -> {
            String full = name.replace('/', '-') + end;
            write(Collections.singletonList(m), () -> {
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, full);
                try {
                    getContentResolver().update(m.uri, v, null, null);
                    m.name = full;
                    then.run();
                } catch (RuntimeException e) {
                    toast("Could not rename it");
                }
            });
        });
    }

    /** Move or copy into a folder picked from those the phone has, or a new one. */
    void transfer(List<Media> items, boolean copy, Runnable then) {
        if (items.isEmpty()) return;
        boolean anyVideo = false, anyImage = false;
        for (Media m : items) {
            if (m.video) anyVideo = true;
            else anyImage = true;
        }
        boolean videos = anyVideo, images = anyImage;
        IO.execute(() -> {
            List<Media.Folder> folders = Media.folders(Media.all(this, false));
            ui.post(() -> {
                List<Row> rows = new ArrayList<>();
                rows.add(row("New folder", () -> ask("New folder", "", name ->
                        put(items, (videos && !images ? "Movies/" : "Pictures/") + name.replace('/', '-') + "/",
                                copy, then))));
                for (Media.Folder f : folders) {
                    // Android only lets each kind live under some top folders.
                    String top = f.path.split("/")[0];
                    boolean fits = top.equals("DCIM") || top.equals("Pictures") || top.equals("Movies") && !images;
                    if (fits) rows.add(new Row(f.name, top, () -> put(items, f.path, copy, then)));
                }
                sheet(copy ? "Copy to" : "Move to", rows);
            });
        });
    }

    private void put(List<Media> items, String folder, boolean copy, Runnable then) {
        Runnable work = () -> IO.execute(() -> {
            int failed = 0;
            for (Media m : items) {
                try {
                    if (copy) {
                        copyTo(m, folder);
                    } else {
                        ContentValues v = new ContentValues();
                        v.put(MediaStore.MediaColumns.RELATIVE_PATH, folder);
                        getContentResolver().update(m.uri, v, null, null);
                    }
                } catch (IOException | RuntimeException e) {
                    failed++;
                }
            }
            int bad = failed;
            ui.post(() -> {
                toast(bad == 0 ? (copy ? "Copied" : "Moved") : bad + " could not be " + (copy ? "copied" : "moved"));
                then.run();
            });
        });
        if (copy) work.run();
        else write(items, work);
    }

    private void copyTo(Media m, String folder) throws IOException {
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, m.name);
        v.put(MediaStore.MediaColumns.MIME_TYPE, m.mime);
        v.put(MediaStore.MediaColumns.RELATIVE_PATH, folder);
        v.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri made = getContentResolver().insert(m.video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                : MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
        if (made == null) throw new IOException("Not created");
        try (InputStream in = getContentResolver().openInputStream(m.uri);
             OutputStream out = getContentResolver().openOutputStream(made)) {
            if (in == null || out == null) throw new IOException("Not opened");
            byte[] buf = new byte[65536];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        } catch (IOException | RuntimeException e) {
            getContentResolver().delete(made, null, null);
            throw e;
        }
        v.clear();
        v.put(MediaStore.MediaColumns.IS_PENDING, 0);
        getContentResolver().update(made, v, null, null);
    }

    void share(List<Media> items) {
        if (items.isEmpty()) return;
        Intent send;
        if (items.size() == 1) {
            send = new Intent(Intent.ACTION_SEND).setType(items.get(0).mime)
                    .putExtra(Intent.EXTRA_STREAM, items.get(0).uri);
        } else {
            send = new Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*")
                    .putParcelableArrayListExtra(Intent.EXTRA_STREAM, new ArrayList<>(uris(items)));
        }
        android.content.ClipData clip = android.content.ClipData.newRawUri("", items.get(0).uri);
        for (int i = 1; i < items.size(); i++) clip.addItem(new android.content.ClipData.Item(items.get(i).uri));
        send.setClipData(clip);
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(send, "Share"));
        } catch (RuntimeException e) {
            toast("This cannot be shared from here");
        }
    }

    // ---- words ----

    String size(long bytes) {
        return Formatter.formatShortFileSize(this, bytes);
    }

    static String clock(long millis) {
        long s = millis / 1000;
        return s >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    static String date(long millis, String pattern) {
        return new SimpleDateFormat(pattern, Locale.US).format(new Date(millis));
    }
}
