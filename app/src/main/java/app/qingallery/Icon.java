package app.qingallery;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

/** The small line icons, drawn on a 24 by 24 grid. */
final class Icon extends Drawable {
    static final int UP = 0, DOWN = 1, LEFT = 2, RIGHT = 3, SHARE = 4, HEART = 5, HEART_FULL = 6, EDIT = 7,
            TRIM = 8, TRASH = 9;

    private final int kind;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    Icon(int kind, int color, int size) {
        this.kind = kind;
        paint.setColor(color);
        paint.setStrokeWidth(2);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStyle(kind == HEART_FULL ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
        setBounds(0, 0, size, size);
        shape();
    }

    private void line(float... p) {
        path.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) path.lineTo(p[i], p[i + 1]);
    }

    private void shape() {
        switch (kind) {
            case UP: line(5, 15, 12, 8, 19, 15); break;
            case DOWN: line(5, 9, 12, 16, 19, 9); break;
            case LEFT: line(15, 5, 8, 12, 15, 19); break;
            case RIGHT: line(9, 5, 16, 12, 9, 19); break;
            case SHARE:
                line(12, 15, 12, 3);
                line(8, 7, 12, 3, 16, 7);
                line(7, 11, 5, 11, 5, 21, 19, 21, 19, 11, 17, 11);
                break;
            case HEART:
            case HEART_FULL:
                path.moveTo(12, 20);
                path.cubicTo(1, 13, 2, 4, 8, 4);
                path.cubicTo(10, 4, 11.5f, 5.5f, 12, 7);
                path.cubicTo(12.5f, 5.5f, 14, 4, 16, 4);
                path.cubicTo(22, 4, 23, 13, 12, 20);
                path.close();
                break;
            case EDIT:
                line(4, 20, 5, 15, 16, 4, 20, 8, 9, 19, 4, 20);
                line(14, 6, 18, 10);
                break;
            case TRIM:
                path.addCircle(6, 6, 3, Path.Direction.CW);
                path.addCircle(6, 18, 3, Path.Direction.CW);
                line(8.5f, 8, 20, 18);
                line(8.5f, 16, 20, 6);
                break;
            default:
                line(4, 7, 20, 7);
                line(9, 7, 9, 4, 15, 4, 15, 7);
                line(6, 7, 7, 21, 17, 21, 18, 7);
        }
    }

    @Override
    public void draw(Canvas c) {
        c.save();
        c.translate(getBounds().left, getBounds().top);
        c.scale(getBounds().width() / 24f, getBounds().height() / 24f);
        c.drawPath(path, paint);
        c.restore();
    }

    @Override
    public int getIntrinsicWidth() {
        return getBounds().width();
    }

    @Override
    public int getIntrinsicHeight() {
        return getBounds().height();
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        paint.setColorFilter(filter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
