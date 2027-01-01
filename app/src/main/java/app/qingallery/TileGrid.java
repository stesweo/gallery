package app.qingallery;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.util.Size;
import android.view.GestureDetector;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.OverScroller;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A scrolling grid of pictures with date headings, drawn by hand so that only what is on the screen
 * costs anything. The focused tile sits on a grey card instead of getting a border.
 */
final class TileGrid extends View {
    static final class Tile {
        String heading;          // set on headings only
        Media cover;             // the picture shown
        String title, note;      // set on folder tiles
        Object what;

        static Tile heading(String s) {
            Tile t = new Tile();
            t.heading = s;
            return t;
        }
    }

    interface Listener {
        void open(Tile t);

        void hold(Tile t);

        void focus(Tile t);
    }

    private static final LruCache<String, Bitmap> THUMBS = new LruCache<String, Bitmap>(
            (int) (Runtime.getRuntime().maxMemory() / 1024 / 6)) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount() / 1024;
        }
    };
    private static final ExecutorService LOADER = Executors.newFixedThreadPool(2);

    private final Screen screen;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint picture = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path();
    private final Set<String> loading = new HashSet<>();
    private final List<Tile> tiles = new ArrayList<>();
    private final List<RectF> places = new ArrayList<>();
    private final OverScroller scroller;
    private final GestureDetector gestures;
    private Listener listener;
    private Set<Long> marked;
    private int columns = 3, focus = -1;
    private float total;

    TileGrid(Screen screen) {
        super((Context) screen);
        this.screen = screen;
        setFocusable(true);
        setFocusableInTouchMode(true);
        setDefaultFocusHighlightEnabled(false);
        scroller = new OverScroller(screen);
        gestures = new GestureDetector(screen, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                scroller.forceFinished(true);
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                scrollTo(0, clamp(getScrollY() + (int) dy));
                return true;
            }

            @Override
            public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                scroller.fling(0, getScrollY(), 0, (int) -vy, 0, 0, 0, bottom());
                postInvalidateOnAnimation();
                return true;
            }

            @Override
            public boolean onSingleTapUp(MotionEvent e) {
                int i = at(e.getX(), e.getY());
                if (i >= 0) {
                    select(i);
                    listener.open(tiles.get(i));
                }
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                int i = at(e.getX(), e.getY());
                if (i >= 0) {
                    select(i);
                    listener.hold(tiles.get(i));
                }
            }
        });
    }

    void listen(Listener l) {
        listener = l;
    }

    /** [marked] is non-null while picking several. */
    void marked(Set<Long> marked) {
        this.marked = marked;
        invalidate();
    }

    void show(List<Tile> list, int columns) {
        Object keep = focused() == null ? null : key(focused());
        int old = focus;
        this.columns = columns;
        tiles.clear();
        tiles.addAll(list);
        focus = -1;
        for (int i = 0; i < tiles.size(); i++) {
            if (tiles.get(i).heading == null && keep != null && keep.equals(key(tiles.get(i)))) focus = i;
        }
        if (focus < 0) focus = near(Math.max(0, old));
        layoutTiles();
        reveal();
        invalidate();
        if (listener != null) listener.focus(focused());
    }

    private static Object key(Tile t) {
        return t.title != null ? t.title : t.cover == null ? null : t.cover.id;
    }

    private int near(int from) {
        for (int i = Math.min(from, tiles.size() - 1); i < tiles.size() && i >= 0; i++) {
            if (tiles.get(i).heading == null) return i;
        }
        for (int i = tiles.size() - 1; i >= 0; i--) if (tiles.get(i).heading == null) return i;
        return -1;
    }

    Tile focused() {
        return focus >= 0 && focus < tiles.size() ? tiles.get(focus) : null;
    }

    private void layoutTiles() {
        places.clear();
        float width = getWidth();
        if (width == 0) return;
        float side = screen.px(8), cell = (width - 2 * side) / columns;
        float y = 0, x = 0;
        int in = 0;
        float high = cell;
        for (Tile t : tiles) {
            if (t.heading != null) {
                if (in > 0) y += high;
                in = 0;
                places.add(new RectF(side, y, width - side, y + screen.px(40)));
                y += screen.px(40);
                continue;
            }
            high = t.title == null ? cell : cell * 0.74f + screen.px(58);
            x = side + in * cell;
            places.add(new RectF(x, y, x + cell, y + high));
            if (++in == columns) {
                in = 0;
                y += high;
            }
        }
        total = in > 0 ? y + high : y;
        scrollTo(0, clamp(getScrollY()));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        layoutTiles();
        reveal();
    }

    private int bottom() {
        return Math.max(0, (int) total - getHeight());
    }

    private int clamp(int y) {
        return Math.max(0, Math.min(y, bottom()));
    }

    private int at(float x, float y) {
        for (int i = 0; i < places.size(); i++) {
            if (tiles.get(i).heading == null && places.get(i).contains(x, y + getScrollY())) return i;
        }
        return -1;
    }

    private void select(int i) {
        focus = i;
        reveal();
        invalidate();
        if (listener != null) listener.focus(focused());
    }

    private void reveal() {
        if (focus < 0 || focus >= places.size() || getHeight() == 0) return;
        RectF r = places.get(focus);
        float top = r.top;
        if (focus > 0 && tiles.get(focus - 1).heading != null) top = places.get(focus - 1).top;
        int y = getScrollY();
        if (top < y) y = (int) top;
        if (r.bottom > y + getHeight()) y = (int) r.bottom - getHeight();
        if (focus < columns) y = 0;
        scrollTo(0, clamp(y));
    }

    /** One step sideways goes along the list; up and down go to the closest tile in the next row. */
    private boolean move(int key) {
        if (focus < 0) return false;
        if (key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT) {
            int step = key == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
            for (int i = focus + step; i >= 0 && i < tiles.size(); i += step) {
                if (tiles.get(i).heading == null) {
                    select(i);
                    break;
                }
            }
            return true;
        }
        boolean down = key == KeyEvent.KEYCODE_DPAD_DOWN;
        RectF from = places.get(focus);
        int best = -1;
        float bestRow = Float.MAX_VALUE, bestOff = Float.MAX_VALUE;
        for (int i = 0; i < tiles.size(); i++) {
            if (tiles.get(i).heading != null) continue;
            RectF r = places.get(i);
            float row = down ? r.top - from.top : from.top - r.top;
            if (row <= 1) continue;
            float off = Math.abs(r.left - from.left);
            if (row < bestRow - 1 || row < bestRow + 1 && off < bestOff) {
                best = i;
                bestRow = row;
                bestOff = off;
            }
        }
        if (best >= 0) select(best);
        return true;
    }

    private boolean held;

    @Override
    public boolean onKeyDown(int key, KeyEvent e) {
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
                return move(key);
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (e.getRepeatCount() == 0) {
                    e.startTracking();
                    held = false;
                } else if (!held && focused() != null) {
                    held = true;
                    listener.hold(focused());
                }
                return true;
            default:
                return super.onKeyDown(key, e);
        }
    }

    @Override
    public boolean onKeyUp(int key, KeyEvent e) {
        if (key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER) {
            if (e.isTracking() && !held && focused() != null) listener.open(focused());
            return true;
        }
        return super.onKeyUp(key, e);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        return gestures.onTouchEvent(e);
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollTo(0, scroller.getCurrY());
            postInvalidateOnAnimation();
        }
    }

    private Bitmap thumb(Media m) {
        String key = m.uri + "@" + m.time + "," + m.size;
        Bitmap b = THUMBS.get(key);
        if (b == null && loading.add(key)) {
            LOADER.execute(() -> {
                try {
                    Bitmap made = screen.getContentResolver().loadThumbnail(m.uri, new Size(320, 320), null);
                    THUMBS.put(key, made);
                    ui.post(() -> {
                        loading.remove(key);
                        invalidate();
                    });
                } catch (IOException | RuntimeException broken) {
                    // Left in `loading`, so a file with no picture is not tried again and again.
                }
            });
        }
        return b;
    }

    private void picture(Canvas c, Media m, float l, float t, float r, float b, float radius) {
        Frame.path(path, l, t, r, b, radius);
        Bitmap bitmap = m == null ? null : thumb(m);
        if (bitmap == null) {
            paint.setColor(0xFF1C1C1E);
            c.drawPath(path, paint);
            return;
        }
        BitmapShader shader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        float scale = Math.max((r - l) / bitmap.getWidth(), (b - t) / bitmap.getHeight());
        Matrix fit = new Matrix();
        fit.setScale(scale, scale);
        fit.postTranslate(l + (r - l - bitmap.getWidth() * scale) / 2, t + (b - t - bitmap.getHeight() * scale) / 2);
        shader.setLocalMatrix(fit);
        picture.setShader(shader);
        c.drawPath(path, picture);
    }

    private void words(Canvas c, String s, float x, float y, float size, boolean heavy, int color, float room) {
        paint.setTypeface(heavy ? screen.bold : screen.medium);
        paint.setTextSize(size);
        paint.setColor(color);
        if (room > 0 && paint.measureText(s) > room) {
            int n = paint.breakText(s, true, room - paint.measureText("\u2026"), null);
            s = s.substring(0, n) + "\u2026";
        }
        c.drawText(s, x, y, paint);
    }

    @Override
    protected void onDraw(Canvas c) {
        if (places.size() != tiles.size()) layoutTiles();
        int top = getScrollY(), low = top + getHeight();
        for (int i = 0; i < places.size(); i++) {
            Tile t = tiles.get(i);
            RectF r = places.get(i);
            if (r.bottom < top || r.top > low) continue;
            if (t.heading != null) {
                words(c, t.heading, screen.px(20), r.bottom - screen.px(10), screen.px(17), true, Screen.BRIGHT, 0);
                continue;
            }
            boolean on = i == focus;
            if (on) {
                Frame.path(path, r.left, r.top, r.right, r.bottom, screen.px(t.title == null ? 18 : 22));
                paint.setColor(Screen.HIGH);
                c.drawPath(path, paint);
            }
            if (t.title != null) {
                float in = screen.px(8);
                float pictureBottom = r.bottom - screen.px(58);
                picture(c, t.cover, r.left + in, r.top + in, r.right - in, pictureBottom, screen.px(16));
                float room = r.width() - screen.px(24);
                words(c, t.title, r.left + screen.px(12), pictureBottom + screen.px(24), screen.px(19), true,
                        Screen.BRIGHT, room);
                words(c, t.note, r.left + screen.px(12), pictureBottom + screen.px(45), screen.px(14), false,
                        on ? Screen.TEXT : Screen.DIM, room);
                continue;
            }
            float in = screen.px(on ? 6 : 2);
            picture(c, t.cover, r.left + in, r.top + in, r.right - in, r.bottom - in, screen.px(12));
            Media m = t.cover;
            if (m.video) badge(c, Screen.clock(m.duration), r.right - in - screen.px(6), r.bottom - in - screen.px(6));
            if (m.favourite) {
                Icon heart = new Icon(Icon.HEART_FULL, Screen.BRIGHT, screen.px(18));
                heart.setBounds((int) (r.left + in) + screen.px(7), (int) (r.bottom - in) - screen.px(25),
                        (int) (r.left + in) + screen.px(25), (int) (r.bottom - in) - screen.px(7));
                heart.draw(c);
            }
            if (marked != null) {
                float x = r.right - in - screen.px(18), y = r.top + in + screen.px(18);
                paint.setColor(marked.contains(m.id) ? 0xFFE5E5EA : 0x99000000);
                c.drawCircle(x, y, screen.px(11), paint);
                if (marked.contains(m.id)) {
                    paint.setColor(Screen.BLACK);
                    c.drawCircle(x, y, screen.px(5), paint);
                }
            }
        }
    }

    private void badge(Canvas c, String s, float right, float bottom) {
        paint.setTypeface(screen.medium);
        paint.setTextSize(screen.px(13));
        float w = paint.measureText(s) + screen.px(14);
        Frame.path(path, right - w, bottom - screen.px(20), right, bottom, screen.px(8));
        paint.setColor(0xB3000000);
        c.drawPath(path, paint);
        paint.setColor(Screen.BRIGHT);
        c.drawText(s, right - w + screen.px(7), bottom - screen.px(5), paint);
    }
}
