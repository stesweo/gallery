package app.qingallery;

import android.app.WallpaperManager;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.ImageDecoder;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.media.ExifInterface;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.GestureDetector;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.VideoView;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One picture or video at a time. Left and Right: the next one (pan when zoomed, seek while a video
 * plays). OK: zoom, or play and pause. Up: details. Down: the action bar. Hold #: everything else.
 */
public class ViewerActivity extends Screen {
    /** The pictures being browsed, handed over by the grid. */
    static List<Media> list = new ArrayList<>();

    private int at;
    private FrameLayout root;
    private ImageView image;
    private VideoView video;
    private MediaPlayer player;
    private TextView heading, sub, state;
    private LinearLayout bar, top, bottom;
    private float zoom = 1, speed = 1;
    private boolean muted, sliding;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Uri asked = getIntent().getData();
        if (asked != null) {
            list = new ArrayList<>();
            list.add(outside(asked, getIntent().getType()));
            at = 0;
        } else {
            at = b != null ? b.getInt("at") : getIntent().getIntExtra("at", 0);
        }
        if (list.isEmpty()) {
            finish();
            return;
        }
        at = Math.max(0, Math.min(at, list.size() - 1));
        build();
        show();
    }

    /** A file another app handed over: only its address and kind are known. */
    private Media outside(Uri uri, String type) {
        Media m = new Media();
        m.uri = uri;
        if (type == null) type = getContentResolver().getType(uri);
        m.mime = type == null ? "image/*" : type;
        m.video = m.mime.startsWith("video");
        m.id = -1;
        m.time = System.currentTimeMillis();
        m.name = String.valueOf(uri.getLastPathSegment());
        try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME,
                OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                if (c.getString(0) != null) m.name = c.getString(0);
                m.size = c.getLong(1);
            }
        } catch (RuntimeException ignored) {
            // The name from the address will do.
        }
        return m;
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("at", at);
    }

    private Media media() {
        return list.get(at);
    }

    private void build() {
        root = new FrameLayout(this);
        root.setBackgroundColor(BLACK);
        root.setFocusable(true);
        root.setFocusableInTouchMode(true);
        root.setDefaultFocusHighlightEnabled(false);
        image = new ImageView(this);
        root.addView(image, new FrameLayout.LayoutParams(-1, -1));
        video = new VideoView(this);
        video.setFocusable(false);
        root.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));

        top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setGravity(Gravity.CENTER_HORIZONTAL);
        top.setPadding(px(20), px(14), px(20), px(10));
        top.setBackgroundColor(0x99000000);
        heading = text("", 20, BRIGHT, true);
        sub = text("", 14, TEXT, false);
        top.addView(heading);
        top.addView(sub);
        root.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setBackgroundColor(0x99000000);
        state = text("", 16, BRIGHT, false);
        state.setGravity(Gravity.CENTER);
        bottom.addView(state);
        bar = new LinearLayout(this);
        bar.setBackground(new Frame(CARD, px(24)));
        bar.setPadding(px(6), px(8), px(6), px(8));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(px(12), px(8), px(12), 0);
        bottom.addView(bar, p);
        bottom.addView(hints("#: Options (hold)", "{up}: Details"));
        root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        setContentView(root);
        root.requestFocus();
        touch();
    }

    private void touch() {
        GestureDetector taps = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (media().video) playPause();
                else chrome(top.getVisibility() != View.VISIBLE);
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (!media().video) zoomTo(zoom > 1 ? 1 : 2.5f);
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                if (zoom > 1) pan(-dx, -dy);
                return true;
            }

            @Override
            public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                if (zoom > 1 || a == null) return false;
                if (Math.abs(vx) > Math.abs(vy)) step(vx < 0 ? 1 : -1);
                else if (vy < 0) details();
                else finish();
                return true;
            }
        });
        ScaleGestureDetector pinch = new ScaleGestureDetector(this,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScale(ScaleGestureDetector d) {
                        if (!media().video) zoomTo(Math.max(1, Math.min(8, zoom * d.getScaleFactor())));
                        return true;
                    }
                });
        root.setOnTouchListener((v, e) -> {
            pinch.onTouchEvent(e);
            if (!pinch.isInProgress()) taps.onTouchEvent(e);
            return true;
        });
    }

    private void chrome(boolean on) {
        top.setVisibility(on ? View.VISIBLE : View.GONE);
        bottom.setVisibility(on ? View.VISIBLE : View.GONE);
        if (!on) root.requestFocus();
    }

    private void button(String label, int icon, Runnable run) {
        TextView t = text(label, 13, TEXT, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, px(9), 0, px(9));
        t.setCompoundDrawables(null, new Icon(icon, BRIGHT, px(28)), null, null);
        t.setCompoundDrawablePadding(px(5));
        android.graphics.drawable.StateListDrawable look = new android.graphics.drawable.StateListDrawable();
        look.addState(new int[]{android.R.attr.state_focused}, new Frame(HIGH, px(16)));
        look.addState(new int[]{}, new android.graphics.drawable.ColorDrawable(0));
        t.setBackground(look);
        t.setFocusable(true);
        t.setDefaultFocusHighlightEnabled(false);
        t.setOnClickListener(v -> run.run());
        bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private void buttons() {
        bar.removeAllViews();
        Media m = media();
        button("Share", Icon.SHARE, () -> share(Collections.singletonList(m)));
        if (m.id >= 0) {
            button("Favourite", m.favourite ? Icon.HEART_FULL : Icon.HEART,
                    () -> favourite(Collections.singletonList(m), !m.favourite, this::buttons));
        }
        button(m.video ? "Trim" : "Edit", m.video ? Icon.TRIM : Icon.EDIT, this::edit);
        if (m.id >= 0) button("Delete", Icon.TRASH, this::delete);
    }

    private void show() {
        Media m = media();
        zoomTo(1);
        stop();
        heading.setText(m.id < 0 ? m.name : date(m.time, "EEE, MMM d"));
        sub.setText(m.id < 0 ? "" : date(m.time, "HH:mm") + "  \u00b7  " + (at + 1) + " of " + list.size());
        state.setText("");
        buttons();
        chrome(true);
        root.requestFocus();
        image.setImageDrawable(null);
        image.setVisibility(m.video ? View.GONE : View.VISIBLE);
        video.setVisibility(m.video ? View.VISIBLE : View.GONE);
        if (m.video) {
            video.setOnPreparedListener(p -> {
                player = p;
                apply();
                video.seekTo(1);
                state.setText("OK: Play  \u00b7  " + clock(video.getDuration()));
                if (sliding) video.start();
            });
            video.setOnCompletionListener(p -> {
                state.setText("OK: Play again");
                chrome(true);
                if (sliding) step(1);
            });
            video.setOnErrorListener((p, what, extra) -> {
                state.setText("This video cannot be played here");
                return true;
            });
            video.setVideoURI(m.uri);
        } else {
            decode(m);
        }
    }

    private void decode(Media m) {
        IO.execute(() -> {
            Drawable d = null;
            try {
                d = ImageDecoder.decodeDrawable(ImageDecoder.createSource(getContentResolver(), m.uri),
                        (decoder, info, source) -> {
                            int most = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                            if (most > 2048) decoder.setTargetSampleSize((int) Math.ceil(most / 2048.0));
                        });
            } catch (IOException | RuntimeException | OutOfMemoryError broken) {
                // Said below.
            }
            Drawable made = d;
            ui.post(() -> {
                if (isDestroyed() || list.isEmpty() || media() != m) return;
                if (made == null) state.setText("This picture cannot be opened");
                image.setImageDrawable(made);
                if (made instanceof AnimatedImageDrawable) ((AnimatedImageDrawable) made).start();
            });
        });
    }

    private void stop() {
        player = null;
        video.stopPlayback();
    }

    private void apply() {
        if (player == null) return;
        try {
            player.setVolume(muted ? 0 : 1, muted ? 0 : 1);
            boolean playing = player.isPlaying();
            player.setPlaybackParams(player.getPlaybackParams().setSpeed(speed));
            if (!playing) player.pause();
        } catch (IllegalStateException | IllegalArgumentException ignored) {
            // Some videos cannot change speed.
        }
    }

    private void playPause() {
        if (video.isPlaying()) {
            video.pause();
            state.setText("Paused  \u00b7  " + clock(video.getCurrentPosition()) + " / " + clock(video.getDuration()));
            chrome(true);
        } else {
            video.start();
            apply();
            state.setText("");
            chrome(false);
        }
    }

    private void zoomTo(float z) {
        zoom = z;
        image.setScaleX(z);
        image.setScaleY(z);
        if (z <= 1) {
            image.setTranslationX(0);
            image.setTranslationY(0);
        } else {
            pan(0, 0);
        }
        if (top != null && z > 1) chrome(false);
    }

    private void pan(float dx, float dy) {
        float x = image.getWidth() * (zoom - 1) / 2, y = image.getHeight() * (zoom - 1) / 2;
        image.setTranslationX(Math.max(-x, Math.min(x, image.getTranslationX() + dx)));
        image.setTranslationY(Math.max(-y, Math.min(y, image.getTranslationY() + dy)));
    }

    private void step(int by) {
        int to = at + by;
        if (to < 0 || to >= list.size()) {
            if (!sliding) return;
            to = 0;
        }
        at = to;
        show();
        if (sliding) chrome(false);
    }

    private final Runnable slide = new Runnable() {
        @Override
        public void run() {
            if (!sliding) return;
            if (media().video) return;   // the end of the video moves on
            step(1);
            ui.postDelayed(this, 3500);
        }
    };

    private void slideshow(boolean on) {
        sliding = on;
        ui.removeCallbacks(slide);
        if (on) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            chrome(false);
            if (media().video) video.start();
            ui.postDelayed(slide, 3500);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            chrome(true);
        }
    }

    private void edit() {
        video.pause();
        startActivity(new Intent(this, media().video ? TrimActivity.class : EditActivity.class)
                .setData(media().uri).putExtra("name", media().name).putExtra("path", media().path));
    }

    private void delete() {
        Media m = media();
        trash(Collections.singletonList(m), true, () -> {
            list.remove(m);
            if (list.isEmpty()) {
                finish();
                return;
            }
            at = Math.min(at, list.size() - 1);
            show();
        });
    }

    private void details() {
        Media m = media();
        List<Row> rows = new ArrayList<>();
        rows.add(new Row("Name", m.name, null));
        if (m.id >= 0) rows.add(new Row("Date", date(m.time, "MMM d, yyyy  HH:mm"), null));
        if (m.size > 0) rows.add(new Row("Size", size(m.size), null));
        if (m.width > 0) rows.add(new Row("Dimensions", m.width + " \u00d7 " + m.height, null));
        if (m.video && m.duration > 0) rows.add(new Row("Length", clock(m.duration), null));
        rows.add(new Row("Type", m.mime, null));
        if (!m.path.isEmpty()) rows.add(new Row("Folder", m.path, null));
        if (!m.video) {
            try (InputStream in = getContentResolver().openInputStream(m.uri)) {
                ExifInterface x = new ExifInterface(in);
                exif(rows, "Camera", x.getAttribute(ExifInterface.TAG_MODEL), "");
                exif(rows, "Aperture", x.getAttribute(ExifInterface.TAG_F_NUMBER), "f/");
                String t = x.getAttribute(ExifInterface.TAG_EXPOSURE_TIME);
                if (t != null) {
                    double s = Double.parseDouble(t);
                    exif(rows, "Shutter", s > 0 && s < 1 ? "1/" + Math.round(1 / s) + " s" : t + " s", "");
                }
                exif(rows, "ISO", x.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS), "");
            } catch (IOException | RuntimeException ignored) {
                // No camera notes in this file.
            }
        }
        sheet("Details", rows);
    }

    private static void exif(List<Row> rows, String label, String value, String before) {
        if (value != null) rows.add(new Row(label, before + value, null));
    }

    @Override
    void options() {
        Media m = media();
        List<Row> rows = new ArrayList<>();
        if (m.video) {
            rows.add(new Row("Speed", speed + "\u00d7", () -> {
                float[] speeds = {0.25f, 0.5f, 1, 1.5f, 2};
                int i = 0;
                while (i < speeds.length - 1 && speeds[i] != speed) i++;
                speed = speeds[(i + 1) % speeds.length];
                apply();
                options();
            }));
            rows.add(new Row("Sound", muted ? "Off" : "On", () -> {
                muted = !muted;
                apply();
            }));
        }
        rows.add(row(sliding ? "Stop slideshow" : "Slideshow", () -> slideshow(!sliding)));
        rows.add(row("Details", this::details));
        rows.add(row(m.video ? "Trim" : "Edit", this::edit));
        rows.add(row("Share", () -> share(Collections.singletonList(m))));
        if (!m.video) {
            rows.add(row("Set as wallpaper", () -> {
                try {
                    startActivity(WallpaperManager.getInstance(this).getCropAndSetWallpaperIntent(m.uri));
                } catch (RuntimeException e) {
                    startActivity(Intent.createChooser(new Intent(Intent.ACTION_ATTACH_DATA)
                            .setDataAndType(m.uri, m.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                            "Use as"));
                }
            }));
        }
        rows.add(row("Open with", () -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_VIEW)
                .setDataAndType(m.uri, m.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Open with"))));
        if (m.id >= 0) {
            rows.add(row("Copy to", () -> transfer(Collections.singletonList(m), true, () -> {
            })));
            rows.add(row("Move to", () -> transfer(Collections.singletonList(m), false, this::finish)));
            rows.add(row("Rename", () -> rename(m, this::show)));
            rows.add(row("Move to trash", this::delete));
        }
        sheet("Options", rows);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean inBar = bar != null && bar.hasFocus();
        if (e.getAction() == KeyEvent.ACTION_DOWN && !inBar && !list.isEmpty()) {
            boolean playing = media().video && video.isPlaying();
            switch (k) {
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_DPAD_RIGHT: {
                    int way = k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
                    if (zoom > 1) pan(-way * px(90), 0);
                    else if (playing) video.seekTo(video.getCurrentPosition() + way * 10_000);
                    else step(way);
                    return true;
                }
                case KeyEvent.KEYCODE_DPAD_UP:
                    if (zoom > 1) pan(0, px(90));
                    else details();
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    if (zoom > 1) {
                        pan(0, -px(90));
                    } else {
                        chrome(true);
                        if (bar.getChildCount() > 0) bar.getChildAt(0).requestFocus();
                    }
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                    if (e.getRepeatCount() > 0) return true;
                    if (sliding) slideshow(false);
                    else if (media().video) playPause();
                    else if (zoom < 4) zoomTo(zoom * 2);
                    else {
                        zoomTo(1);
                        chrome(true);
                    }
                    return true;
                default:
            }
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN && inBar && k == KeyEvent.KEYCODE_DPAD_UP) {
            root.requestFocus();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    public void onBackPressed() {
        if (sliding) slideshow(false);
        else if (zoom > 1) {
            zoomTo(1);
            chrome(true);
        } else if (bar.hasFocus()) {
            root.requestFocus();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (video != null) video.pause();
        ui.removeCallbacks(slide);
    }
}
