package app.qingallery;

import android.content.ContentValues;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Crop, turn and colour a photo, saved as a new copy. Up and Down pick a setting, Left and Right
 * change it. On the Crop box row, OK moves a corner with the arrows.
 */
public class EditActivity extends Screen {
    private static final String[] TOOLS = {"Brightness", "Contrast", "Saturation", "Warmth", "Filter", "Rotate",
            "Flip", "Straighten", "Crop shape", "Crop box",
            "Draw", "Text", "Save copy"};
    private static final String[] FILTERS = {"None", "Mono", "Sepia", "Vivid", "Fade", "Cool", "Warm"};
    private static final String[] SHAPES = {"Original", "Square", "4:3", "3:4", "16:9", "9:16"};
    private static final float[] RATIOS = {0, 1, 4f / 3, 3f / 4, 16f / 9, 9f / 16};

    private static final int CROP = 9, DRAW = 10, WORDS = 11;
    private static final String[] INKS = {"White", "Black", "Grey", "Red", "Yellow", "Blue"};
    private static final int[] INK = {0xFFE5E5EA, 0xFF000000, 0xFF8E8E93, 0xFFE5534B, 0xFFE8C547, 0xFF4C8DDB};

    /** Lines drawn on the picture, as fractions of it. */
    private final List<List<float[]>> strokes = new ArrayList<>();
    private final List<Integer> strokeInk = new ArrayList<>();
    private String words = "";
    private int ink;
    private float wordsX = 0.5f, wordsY = 0.9f, penX = 0.5f, penY = 0.5f;
    /** Moving the pen or the words with the arrows. */
    private boolean drawing, placing, penDown;

    private Bitmap preview;
    private Photo photo;
    private TextView title, name, value;
    private int tool;
    private int brightness, contrast, saturation, warmth, filter, turns, straighten, shape;
    private boolean mirrored;
    /** The part kept, as fractions of the turned picture. */
    private final RectF crop = new RectF(0, 0, 1, 1);
    /** 0: not moving a corner; 1: the lower right; 2: the upper left. */
    private int corner;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout page = column();
        title = text("Loading...", 20, BRIGHT, true);
        page.addView(header(title, text("Back: Cancel", 15, DIM, false)));
        photo = new Photo();
        page.addView(photo, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout card = column();
        card.setBackground(new Frame(CARD, px(22)));
        card.setPadding(px(20), px(16), px(20), px(16));
        LinearLayout line = new LinearLayout(this);
        name = text("", 21, BRIGHT, true);
        value = text("", 21, BRIGHT, false);
        line.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        line.addView(value);
        card.addView(line);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(px(10), px(10), px(10), 0);
        page.addView(card, p);
        line.setOnClickListener(v -> act());
        name.setOnClickListener(v -> pick(1));
        value.setOnClickListener(v -> change(1));
        page.addView(hints("{left} {right}: Change", "{up} {down}: Setting"));
        setContentView(page);
        photo.setFocusable(true);
        photo.setFocusableInTouchMode(true);
        photo.setDefaultFocusHighlightEnabled(false);
        photo.requestFocus();
        Uri uri = getIntent().getData();
        IO.execute(() -> {
            Bitmap made = load(uri, 1200);
            ui.post(() -> {
                if (isDestroyed()) return;
                if (made == null) {
                    toast("This picture cannot be edited");
                    finish();
                    return;
                }
                preview = made;
                title.setText("Edit");
                refresh();
            });
        });
        refresh();
    }

    private Bitmap load(Uri uri, int most) {
        try {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), uri),
                    (decoder, info, source) -> {
                        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        int side = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                        if (side > most) {
                            float s = most / (float) side;
                            decoder.setTargetSize(Math.max(1, Math.round(info.getSize().getWidth() * s)),
                                    Math.max(1, Math.round(info.getSize().getHeight() * s)));
                        }
                    });
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    private ColorMatrix colours() {
        ColorMatrix out = new ColorMatrix();
        ColorMatrix s = new ColorMatrix();
        float sat = 1 + saturation / 100f;
        if (filter == 1) sat = 0;
        if (filter == 3) sat *= 1.35f;
        if (filter == 4) sat *= 0.7f;
        s.setSaturation(sat);
        out.postConcat(s);
        if (filter == 2) {
            ColorMatrix grey = new ColorMatrix();
            grey.setSaturation(0);
            out.postConcat(grey);
            ColorMatrix tone = new ColorMatrix();
            tone.setScale(1.08f, 0.96f, 0.78f, 1);
            out.postConcat(tone);
        }
        float c = 1 + contrast / 100f, lift = 128 * (1 - c) + brightness * 1.6f;
        if (filter == 4) {
            c *= 0.85f;
            lift += 32;
        }
        out.postConcat(new ColorMatrix(new float[]{c, 0, 0, 0, lift, 0, c, 0, 0, lift, 0, 0, c, 0, lift,
                0, 0, 0, 1, 0}));
        float w = warmth / 400f + (filter == 6 ? 0.1f : filter == 5 ? -0.1f : 0);
        ColorMatrix heat = new ColorMatrix();
        heat.setScale(1 + w, 1, 1 - w, 1);
        out.postConcat(heat);
        return out;
    }

    /** The picture turned, flipped and straightened, without colour or crop. */
    private Bitmap turned(Bitmap from) {
        Matrix m = new Matrix();
        if (mirrored) m.postScale(-1, 1);
        m.postRotate(turns * 90);
        Bitmap a = turns == 0 && !mirrored ? from
                : Bitmap.createBitmap(from, 0, 0, from.getWidth(), from.getHeight(), m, true);
        if (straighten == 0) return a;
        // Rotate about the middle and enlarge so that no empty corners show.
        int wide = a.getWidth(), high = a.getHeight();
        double rad = Math.toRadians(Math.abs(straighten));
        float grow = (float) (Math.cos(rad) + Math.sin(rad) * Math.max(wide, high) / Math.min(wide, high));
        Bitmap out = Bitmap.createBitmap(wide, high, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.translate(wide / 2f, high / 2f);
        c.rotate(straighten);
        c.scale(grow, grow);
        c.drawBitmap(a, -wide / 2f, -high / 2f, new Paint(Paint.FILTER_BITMAP_FLAG));
        return out;
    }

    private Bitmap cached;

    private void geometryChanged() {
        cached = null;
        refresh();
    }

    private void shapeCrop() {
        if (preview == null) return;
        if (cached == null) cached = turned(preview);
        crop.set(0, 0, 1, 1);
        float want = RATIOS[shape];
        if (want == 0) return;
        float have = cached.getWidth() / (float) cached.getHeight();
        if (have > want) crop.inset((1 - want / have) / 2, 0);
        else crop.inset(0, (1 - have / want) / 2);
    }

    private static String signed(int v) {
        return v > 0 ? "+" + v : String.valueOf(v);
    }

    private void refresh() {
        String[] values = {signed(brightness), signed(contrast), signed(saturation), signed(warmth), FILTERS[filter],
                turns * 90 + "\u00b0", mirrored ? "Mirrored" : "No", signed(straighten) + "\u00b0", SHAPES[shape],
                corner == 1 ? "Lower right corner" : corner == 2 ? "Upper left corner" : "OK: Move",
                drawing ? (penDown ? "Pen down" : "Pen up") : INKS[ink],
                placing ? "Place, then OK" : words.isEmpty() ? "OK: Write" : INKS[ink], "OK"};
        name.setText(TOOLS[tool]);
        value.setText(values[tool]);
        photo.invalidate();
    }

    private void pick(int by) {
        tool = (tool + by + TOOLS.length) % TOOLS.length;
        refresh();
    }

    private static int within(int v, int limit) {
        return Math.max(-limit, Math.min(limit, v));
    }

    private void change(int by) {
        switch (tool) {
            case 0: brightness = within(brightness + by * 5, 60); break;
            case 1: contrast = within(contrast + by * 5, 60); break;
            case 2: saturation = within(saturation + by * 10, 100); break;
            case 3: warmth = within(warmth + by * 10, 60); break;
            case 4: filter = Math.floorMod(filter + by, FILTERS.length); break;
            case 5:
                turns = Math.floorMod(turns + by, 4);
                cached = null;
                shapeCrop();
                break;
            case 6:
                mirrored = !mirrored;
                cached = null;
                break;
            case 7:
                straighten = within(straighten + by, 15);
                cached = null;
                break;
            case 8:
                shape = Math.floorMod(shape + by, SHAPES.length);
                shapeCrop();
                break;
            case DRAW:
            case WORDS: ink = Math.floorMod(ink + by, INKS.length); break;
            default:
        }
        refresh();
    }

    private void act() {
        if (tool == CROP) {
            corner = (corner + 1) % 3;
            refresh();
        } else if (tool == DRAW) {
            if (!drawing) {
                drawing = true;
                penDown = false;
            } else {
                penDown = !penDown;
                if (penDown) startStroke(penX, penY);
            }
            refresh();
        } else if (tool == WORDS) {
            if (placing) {
                placing = false;
                refresh();
            } else {
                ask("Text", words, s -> {
                    words = s;
                    placing = true;
                    refresh();
                });
            }
        } else if (tool == TOOLS.length - 1) {
            save();
        } else {
            change(1);
        }
    }

    private void startStroke(float x, float y) {
        List<float[]> stroke = new ArrayList<>();
        stroke.add(new float[]{x, y});
        strokes.add(stroke);
        strokeInk.add(INK[ink]);
    }

    private static float unit(float v) {
        return Math.max(0, Math.min(1, v));
    }

    /** The drawn lines and the words, over a picture that covers [on]. */
    private void marks(Canvas c, RectF on) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float side = Math.max(on.width(), on.height());
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(side / 120);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        Path line = new Path();
        for (int i = 0; i < strokes.size(); i++) {
            line.rewind();
            List<float[]> s = strokes.get(i);
            for (int j = 0; j < s.size(); j++) {
                float x = on.left + s.get(j)[0] * on.width(), y = on.top + s.get(j)[1] * on.height();
                if (j == 0) line.moveTo(x, y);
                line.lineTo(x, y);
            }
            p.setColor(strokeInk.get(i));
            c.drawPath(line, p);
        }
        if (!words.isEmpty()) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(INK[ink]);
            p.setTypeface(bold);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(side / 16);
            p.setShadowLayer(side / 200, 0, 0, ink == 1 ? 0x99FFFFFF : 0x99000000);
            c.drawText(words, on.left + wordsX * on.width(), on.top + wordsY * on.height(), p);
        }
    }

    private void nudge(float dx, float dy) {
        float least = 0.1f;
        if (corner == 1) {
            crop.right = Math.max(crop.left + least, Math.min(1, crop.right + dx));
            crop.bottom = Math.max(crop.top + least, Math.min(1, crop.bottom + dy));
        } else {
            crop.left = Math.min(crop.right - least, Math.max(0, crop.left + dx));
            crop.top = Math.min(crop.bottom - least, Math.max(0, crop.top + dy));
        }
        photo.invalidate();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean arrow = k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_CENTER
                || k == KeyEvent.KEYCODE_ENTER;
        if (!arrow) return super.dispatchKeyEvent(e);
        if (e.getAction() != KeyEvent.ACTION_DOWN || preview == null) return true;
        if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) {
            if (e.getRepeatCount() == 0) act();
        } else if (drawing) {
            penX = unit(penX + (k == KeyEvent.KEYCODE_DPAD_LEFT ? -0.02f
                    : k == KeyEvent.KEYCODE_DPAD_RIGHT ? 0.02f : 0));
            penY = unit(penY + (k == KeyEvent.KEYCODE_DPAD_UP ? -0.02f : k == KeyEvent.KEYCODE_DPAD_DOWN ? 0.02f : 0));
            if (penDown) strokes.get(strokes.size() - 1).add(new float[]{penX, penY});
            photo.invalidate();
        } else if (placing) {
            wordsX = unit(wordsX + (k == KeyEvent.KEYCODE_DPAD_LEFT ? -0.03f
                    : k == KeyEvent.KEYCODE_DPAD_RIGHT ? 0.03f : 0));
            wordsY = unit(wordsY
                    + (k == KeyEvent.KEYCODE_DPAD_UP ? -0.03f : k == KeyEvent.KEYCODE_DPAD_DOWN ? 0.03f : 0));
            photo.invalidate();
        } else if (corner > 0) {
            nudge(k == KeyEvent.KEYCODE_DPAD_LEFT ? -0.04f : k == KeyEvent.KEYCODE_DPAD_RIGHT ? 0.04f : 0,
                    k == KeyEvent.KEYCODE_DPAD_UP ? -0.04f : k == KeyEvent.KEYCODE_DPAD_DOWN ? 0.04f : 0);
        } else if (k == KeyEvent.KEYCODE_DPAD_UP) {
            pick(-1);
        } else if (k == KeyEvent.KEYCODE_DPAD_DOWN) {
            pick(1);
        } else {
            change(k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
        }
        return true;
    }

    private boolean changed() {
        return brightness != 0 || contrast != 0 || saturation != 0 || warmth != 0 || filter != 0 || turns != 0
                || straighten != 0 || mirrored || !strokes.isEmpty() || !words.isEmpty()
                || !crop.equals(new RectF(0, 0, 1, 1));
    }

    @Override
    public void onBackPressed() {
        if (corner > 0 || drawing || placing) {
            corner = 0;
            drawing = placing = penDown = false;
            refresh();
        } else if (changed()) {
            confirm("Discard changes?", "Discard", this::finish);
        } else {
            finish();
        }
    }

    @Override
    void options() {
        List<Row> rows = new ArrayList<>();
        rows.add(row("Save copy", this::save));
        if (!strokes.isEmpty()) {
            rows.add(row("Undo line", () -> {
                strokes.remove(strokes.size() - 1);
                strokeInk.remove(strokeInk.size() - 1);
                penDown = false;
                refresh();
            }));
        }
        rows.add(row("Reset", () -> {
            strokes.clear();
            strokeInk.clear();
            words = "";
            drawing = placing = penDown = false;
            brightness = contrast = saturation = warmth = filter = turns = straighten = shape = 0;
            mirrored = false;
            crop.set(0, 0, 1, 1);
            corner = 0;
            geometryChanged();
        }));
        sheet("Edit", rows);
    }

    private boolean saving;

    private void save() {
        if (saving || preview == null) return;
        saving = true;
        title.setText("Saving...");
        String path = getIntent().getStringExtra("path");
        String folder = path != null && (path.startsWith("DCIM/") || path.startsWith("Pictures/"))
                ? path : "Pictures/Edited/";
        String old = String.valueOf(getIntent().getStringExtra("name"));
        int dot = old.lastIndexOf('.');
        String made = (dot > 0 ? old.substring(0, dot) : old) + "_edited.jpg";
        Uri source = getIntent().getData();
        RectF keep = new RectF(crop);
        ColorMatrixColorFilter tint = new ColorMatrixColorFilter(colours());
        IO.execute(() -> {
            boolean ok = false;
            Uri out = null;
            try {
                Bitmap full = load(source, 4096);
                if (full == null) throw new IOException("Not read");
                Bitmap a = turned(full);
                Rect from = new Rect(Math.round(keep.left * a.getWidth()), Math.round(keep.top * a.getHeight()),
                        Math.round(keep.right * a.getWidth()), Math.round(keep.bottom * a.getHeight()));
                Bitmap result = Bitmap.createBitmap(Math.max(1, from.width()), Math.max(1, from.height()),
                        Bitmap.Config.ARGB_8888);
                Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
                paint.setColorFilter(tint);
                Canvas c = new Canvas(result);
                c.drawColor(BLACK);
                c.drawBitmap(a, from, new Rect(0, 0, result.getWidth(), result.getHeight()), paint);
                marks(c, new RectF(-from.left, -from.top, a.getWidth() - from.left, a.getHeight() - from.top));
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, made);
                v.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, folder);
                v.put(MediaStore.MediaColumns.IS_PENDING, 1);
                out = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                if (out == null) throw new IOException("Not created");
                try (OutputStream s = getContentResolver().openOutputStream(out)) {
                    if (s == null || !result.compress(Bitmap.CompressFormat.JPEG, 95, s)) {
                        throw new IOException("Not written");
                    }
                }
                v.clear();
                v.put(MediaStore.MediaColumns.IS_PENDING, 0);
                getContentResolver().update(out, v, null, null);
                ok = true;
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                if (out != null) getContentResolver().delete(out, null, null);
            }
            boolean saved = ok;
            ui.post(() -> {
                toast(saved ? "Saved a copy" : "Could not save it");
                if (saved) {
                    finish();
                } else {
                    saving = false;
                    title.setText("Edit");
                }
            });
        });
    }

    /** The preview with the crop box over it; drag a corner by touch. */
    private final class Photo extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF at = new RectF();
        private final Path shade = new Path();

        Photo() {
            super(EditActivity.this);
        }

        @Override
        protected void onDraw(Canvas c) {
            if (preview == null) return;
            if (cached == null) cached = turned(preview);
            float scale = Math.min((getWidth() - px(20)) / (float) cached.getWidth(),
                    getHeight() / (float) cached.getHeight());
            float w = cached.getWidth() * scale, h = cached.getHeight() * scale;
            at.set((getWidth() - w) / 2, (getHeight() - h) / 2, (getWidth() + w) / 2, (getHeight() + h) / 2);
            paint.setColorFilter(new ColorMatrixColorFilter(colours()));
            paint.setStyle(Paint.Style.FILL);
            c.drawBitmap(cached, null, at, paint);
            paint.setColorFilter(null);
            marks(c, at);
            if (drawing) {
                float x = at.left + penX * w, y = at.top + penY * h;
                paint.setColor(INK[ink]);
                c.drawCircle(x, y, px(penDown ? 5 : 8), paint);
            }
            RectF box = new RectF(at.left + crop.left * w, at.top + crop.top * h,
                    at.left + crop.right * w, at.top + crop.bottom * h);
            shade.rewind();
            shade.setFillType(Path.FillType.EVEN_ODD);
            shade.addRect(at, Path.Direction.CW);
            shade.addRect(box, Path.Direction.CW);
            paint.setColor(0xB3000000);
            c.drawPath(shade, paint);
            if (corner > 0) {
                paint.setColor(BRIGHT);
                c.drawCircle(corner == 1 ? box.right : box.left, corner == 1 ? box.bottom : box.top, px(11), paint);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (cached == null || tool != CROP && tool != DRAW && tool != WORDS) return false;
            float x = unit((e.getX() - at.left) / at.width());
            float y = unit((e.getY() - at.top) / at.height());
            if (tool == DRAW) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) startStroke(x, y);
                else if (!strokes.isEmpty()) strokes.get(strokes.size() - 1).add(new float[]{x, y});
                invalidate();
                return true;
            }
            if (tool == WORDS) {
                wordsX = x;
                wordsY = y;
                invalidate();
                return true;
            }
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                corner = Math.hypot(x - crop.left, y - crop.top) < Math.hypot(x - crop.right, y - crop.bottom) ? 2 : 1;
                refresh();
            }
            nudge(x - (corner == 1 ? crop.right : crop.left), y - (corner == 1 ? crop.bottom : crop.top));
            return true;
        }
    }
}
