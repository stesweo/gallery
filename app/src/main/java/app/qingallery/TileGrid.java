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
 * costs anything. It can start with a sideways row of folders. The focused tile gets a white outline.
 */
final class TileGrid extends View {
    static final class Tile {
        String heading;          // set on headings only
        String side;             // a tappable word at the right of a heading
        Media cover;             // the picture shown
        String title, note;      // set on folder tiles
        boolean strip;           // one of the folders in the sideways row
        int icon = -1;           // set on the buttons above the folders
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

        default void side() {
        }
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
    private float total, stripX, stripWide, stripHigh;
    private boolean dragging;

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
                dragging = stripWide > getWidth() && e.getY() + getScrollY() < stripHigh;
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                if (dragging && Math.abs(dx) > Math.abs(dy)) {
                    stripX = Math.max(0, Math.min(stripX + dx, stripWide - getWidth()));
                    invalidate();
                    return true;
                }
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
                } else if (onSide(e.getX(), e.getY())) {
                    listener.side();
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
        float y = 0;
        int in = 0, inStrip = 0;
        float high = 0;
        stripWide = stripHigh = 0;
        for (Tile t : tiles) {
            if (t.strip) {
                float x = screen.px(16) + inStrip++ * screen.px(110);
                places.add(new RectF(x, screen.px(4), x + screen.px(96), screen.px(138)));
                stripWide = x + screen.px(112);
                stripHigh = y = screen.px(140);
                continue;
            }
            if (t.heading != null) {
                if (in > 0) y += high;
                in = 0;
                places.add(new RectF(0, y, width, y + screen.px(48)));
                y += screen.px(48);
                continue;
            }
            float x, w;
            int across;
            if (t.icon >= 0) {                      // Favourites and Trash
                across = 2;
                w = (width - screen.px(60)) / 2;
                x = screen.px(20) + in * (w + screen.px(20));
                high = screen.px(78);
            } else if (t.title != null) {           // folders
                across = columns;
                w = (width - screen.px(20) * (across + 1)) / across;
                x = screen.px(20) + in * (w + screen.px(20));
                high = w + screen.px(66);
            } else {                                // photos
                across = columns;
                w = width / across;
                x = in * w;
                high = w;
            }
            places.add(new RectF(x, y, x + w, y + high));
            if (++in == across) {
                in = 0;
                y += high;
            }
        }
        total = in > 0 ? y + high : y;
        stripX = Math.max(0, Math.min(stripX, stripWide - width));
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
            Tile t = tiles.get(i);
            if (t.heading == null && places.get(i).contains(t.strip ? x + stripX : x, y + getScrollY())) return i;
        }
        return -1;
    }

    private boolean onSide(float x, float y) {
        for (int i = 0; i < places.size(); i++) {
            if (tiles.get(i).side != null && x > getWidth() / 2f
                    && places.get(i).contains(x, y + getScrollY())) return true;
        }
        return false;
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
        if (tiles.get(focus).strip) {
            if (r.left - screen.px(16) < stripX) stripX = r.left - screen.px(16);
            if (r.right + screen.px(16) > stripX + getWidth()) stripX = r.right + screen.px(16) - getWidth();
        }
        float top = r.top;
        if (focus > 0 && tiles.get(focus - 1).heading != null) top = places.get(focus - 1).top;
        int y = getScrollY();
        if (top < y) y = (int) top;
        if (r.bottom > y + getHeight()) y = (int) r.bottom - getHeight();
        if (r.bottom <= getHeight()) y = 0;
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
        return best >= 0;
    }

    private boolean held;

    @Override
    public boolean onKeyDown(int key, KeyEvent e) {
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
                return move(key) || super.onKeyDown(key, e);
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
    protected void onFocusChanged(boolean gained, int direction, android.graphics.Rect previous) {
        super.onFocusChanged(gained, direction, previous);
        invalidate();
    }

    private void outline(Canvas c, float l, float t, float r, float b, float radius) {
        Frame.path(path, l, t, r, b, radius);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(screen.px(3));
        paint.setColor(0xFFFFFFFF);
        c.drawPath(path, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void icon(Canvas c, int kind, int color, float x, float y, int size) {
        Icon i = new Icon(kind, color, size);
        i.setBounds((int) x - size / 2, (int) y - size / 2, (int) x + size / 2, (int) y + size / 2);
        i.draw(c);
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
                words(c, t.heading, screen.px(16), r.bottom - screen.px(14), screen.px(22), true, Screen.BRIGHT, 0);
                if (t.side != null) {
                    paint.setTextAlign(Paint.Align.RIGHT);
                    words(c, t.side, r.right - screen.px(40), r.bottom - screen.px(15), screen.px(17), false,
                            Screen.TEXT, 0);
                    paint.setTextAlign(Paint.Align.LEFT);
                    icon(c, Icon.DOWN, Screen.TEXT, r.right - screen.px(28), r.bottom - screen.px(21), screen.px(20));
                }
                continue;
            }
            boolean on = i == focus && isFocused();
            if (t.icon >= 0) {
                Frame.path(path, r.left, r.top + screen.px(8), r.right, r.bottom - screen.px(8), screen.px(12));
                paint.setColor(Screen.CARD);
                c.drawPath(path, paint);
                if (on) outline(c, r.left, r.top + screen.px(8), r.right, r.bottom - screen.px(8), screen.px(12));
                icon(c, t.icon, Screen.BRIGHT, r.left + screen.px(34), r.centerY(), screen.px(28));
                words(c, t.title, r.left + screen.px(62), r.centerY() + screen.px(8), screen.px(21), false,
                        Screen.BRIGHT, r.width() - screen.px(70));
                continue;
            }
            if (t.strip) {
                float x = r.left - stripX;
                if (x > getWidth() || x + r.width() < 0) continue;
                picture(c, t.cover, x, r.top, x + r.width(), r.top + r.width(), 0);
                if (on) outline(c, x, r.top, x + r.width(), r.top + r.width(), 0);
                paint.setTextAlign(Paint.Align.CENTER);
                words(c, t.title, x + r.width() / 2, r.top + r.width() + screen.px(24), screen.px(16), on,
                        on ? 0xFFFFFFFF : Screen.TEXT, screen.px(106));
                paint.setTextAlign(Paint.Align.LEFT);
                continue;
            }
            if (t.title != null) {
                float side = r.width();
                picture(c, t.cover, r.left, r.top, r.right, r.top + side, 0);
                if (on) outline(c, r.left, r.top, r.right, r.top + side, 0);
                words(c, t.title, r.left, r.top + side + screen.px(27), screen.px(21), true,
                        on ? 0xFFFFFFFF : Screen.BRIGHT, side);
                words(c, t.note, r.left, r.top + side + screen.px(50), screen.px(15), false,
                        on ? Screen.TEXT : Screen.DIM, side);
                continue;
            }
            float in = screen.px(1);
            picture(c, t.cover, r.left + in, r.top + in, r.right - in, r.bottom - in, 0);
            Media m = t.cover;
            if (m.video) badge(c, Screen.clock(m.duration), r.right - in - screen.px(6), r.top + in + screen.px(28));
            if (m.favourite) {
                icon(c, Icon.STAR_FULL, Screen.BRIGHT, r.left + screen.px(17), r.bottom - screen.px(17), screen.px(18));
            }
            if (marked != null) {
                float x = r.left + in + screen.px(20), y = r.top + in + screen.px(20);
                boolean chosen = marked.contains(m.id);
                paint.setColor(chosen ? 0xFFFFFFFF : 0x80000000);
                c.drawCircle(x, y, screen.px(11), paint);
                if (chosen) {
                    icon(c, Icon.CHECK, Screen.BLACK, x, y, screen.px(18));
                } else {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(screen.px(2));
                    paint.setColor(0xFFFFFFFF);
                    c.drawCircle(x, y, screen.px(11), paint);
                    paint.setStyle(Paint.Style.FILL);
                }
            }
            if (on) outline(c, r.left + screen.px(2), r.top + screen.px(2), r.right - screen.px(2),
                    r.bottom - screen.px(2), 0);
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
