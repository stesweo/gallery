package app.qingallery;

import android.content.ContentValues;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.VideoView;

import java.io.IOException;
import java.nio.ByteBuffer;

/**
 * Cuts the start and end off a video without re-encoding it, so it is quick and keeps its quality.
 * The start lands on the nearest full frame before the chosen point.
 */
public class TrimActivity extends Screen {
    private VideoView video;
    private TextView[] labels = new TextView[3];
    private int row;
    private long start, end, length;
    private boolean saving;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout page = column();
        page.addView(header(text("Trim", 30, BRIGHT, true), text("Back: Cancel", 15, DIM, false)));
        FrameLayout stage = new FrameLayout(this);
        video = new VideoView(this);
        video.setFocusable(false);
        stage.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        page.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));
        for (int i = 0; i < 3; i++) {
            int n = i;
            labels[i] = text("", 20, BRIGHT, i == 2);
            labels[i].setPadding(px(20), px(13), px(20), px(13));
            labels[i].setOnClickListener(v -> {
                row = n;
                if (n == 2) save();
                else move(1000);
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            p.setMargins(px(10), px(4), px(10), 0);
            page.addView(labels[i], p);
        }
        page.addView(hints("{left} {right}: 1 second", "OK: Play"));
        setContentView(page);
        video.setOnPreparedListener(p -> {
            length = video.getDuration();
            end = length;
            video.seekTo(1);
            refresh();
        });
        video.setOnErrorListener((p, what, extra) -> {
            toast("This video cannot be trimmed");
            finish();
            return true;
        });
        video.setVideoURI(getIntent().getData());
        refresh();
    }

    private void refresh() {
        String[] words = {"Start   " + clock(start), "End   " + clock(end),
                saving ? "Saving..." : "Save copy  (" + clock(end - start) + ")"};
        for (int i = 0; i < 3; i++) {
            labels[i].setText(words[i]);
            labels[i].setBackground(new Frame(i == row ? HIGH : CARD, px(16)));
        }
    }

    private void move(long by) {
        if (row == 0) {
            start = Math.max(0, Math.min(start + by, end - 1000));
            video.seekTo((int) start);
        } else if (row == 1) {
            end = Math.min(length, Math.max(end + by, start + 1000));
            video.seekTo((int) end);
        }
        refresh();
    }

    private final Runnable stopAtEnd = new Runnable() {
        @Override
        public void run() {
            if (!video.isPlaying()) return;
            if (video.getCurrentPosition() >= end) video.pause();
            else ui.postDelayed(this, 100);
        }
    };

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean arrow = k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_CENTER
                || k == KeyEvent.KEYCODE_ENTER;
        if (!arrow) return super.dispatchKeyEvent(e);
        if (e.getAction() != KeyEvent.ACTION_DOWN || length == 0 || saving) return true;
        if (k == KeyEvent.KEYCODE_DPAD_UP) {
            row = Math.max(0, row - 1);
        } else if (k == KeyEvent.KEYCODE_DPAD_DOWN) {
            row = Math.min(2, row + 1);
        } else if (k == KeyEvent.KEYCODE_DPAD_LEFT) {
            move(-1000);
        } else if (k == KeyEvent.KEYCODE_DPAD_RIGHT) {
            move(1000);
        } else if (row == 2) {
            save();
        } else if (video.isPlaying()) {
            video.pause();
        } else {
            video.seekTo((int) start);
            video.start();
            ui.postDelayed(stopAtEnd, 100);
        }
        refresh();
        return true;
    }

    private void save() {
        if (saving || length == 0) return;
        saving = true;
        video.pause();
        refresh();
        Uri source = getIntent().getData();
        String old = String.valueOf(getIntent().getStringExtra("name"));
        String path = getIntent().getStringExtra("path");
        String folder = path != null && (path.startsWith("DCIM/") || path.startsWith("Movies/"))
                ? path : "Movies/Trimmed/";
        int dot = old.lastIndexOf('.');
        String name = (dot > 0 ? old.substring(0, dot) : old) + "_trimmed.mp4";
        long from = start * 1000, to = end * 1000;
        IO.execute(() -> {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4");
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, folder);
            v.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri out = null;
            boolean ok = false;
            try {
                out = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v);
                if (out == null) throw new IOException("Not created");
                cut(source, out, from, to);
                v.clear();
                v.put(MediaStore.MediaColumns.IS_PENDING, 0);
                getContentResolver().update(out, v, null, null);
                ok = true;
            } catch (IOException | RuntimeException e) {
                if (out != null) getContentResolver().delete(out, null, null);
            }
            boolean saved = ok;
            ui.post(() -> {
                toast(saved ? "Saved a copy" : "This video's format cannot be trimmed");
                if (saved) {
                    finish();
                } else {
                    saving = false;
                    refresh();
                }
            });
        });
    }

    private void cut(Uri source, Uri target, long from, long to) throws IOException {
        MediaExtractor in = new MediaExtractor();
        MediaMuxer out = null;
        try (ParcelFileDescriptor file = getContentResolver().openFileDescriptor(target, "rw")) {
            if (file == null) throw new IOException("Not opened");
            in.setDataSource(this, source, null);
            out = new MediaMuxer(file.getFileDescriptor(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int[] tracks = new int[in.getTrackCount()];
            int biggest = 1 << 20;
            for (int i = 0; i < tracks.length; i++) {
                MediaFormat f = in.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                tracks[i] = -1;
                if (mime == null || !mime.startsWith("video/") && !mime.startsWith("audio/")) continue;
                tracks[i] = out.addTrack(f);
                in.selectTrack(i);
                if (f.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    biggest = Math.max(biggest, f.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE));
                }
            }
            MediaMetadataRetriever facts = new MediaMetadataRetriever();
            try {
                facts.setDataSource(this, source);
                String turn = facts.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
                if (turn != null) out.setOrientationHint(Integer.parseInt(turn));
            } finally {
                facts.release();
            }
            out.start();
            in.seekTo(from, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            long first = Math.max(0, in.getSampleTime());
            ByteBuffer buffer = ByteBuffer.allocate(biggest);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            while (true) {
                int size = in.readSampleData(buffer, 0);
                long time = in.getSampleTime();
                if (size < 0 || time > to) break;
                int track = tracks[in.getSampleTrackIndex()];
                if (track >= 0 && time >= first) {
                    int key = (in.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                            ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0;
                    info.set(0, size, time - first, key);
                    out.writeSampleData(track, buffer, info);
                }
                in.advance();
            }
            out.stop();
        } finally {
            if (out != null) out.release();
            in.release();
        }
    }
}
