package io.github.domanell.arcvolume;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

/**
 * Draws a {@link QrCode} as large as the view allows. Every module is a whole number of pixels,
 * because uneven modules are harder to read from a photo.
 */
final class QrView extends View {
    /** The light border the standard asks for, in modules. */
    private static final int BORDER = 4;

    private final Paint paint = new Paint();
    private QrCode code;

    QrView(Context context) {
        super(context);
    }

    void setCode(QrCode code) {
        this.code = code;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int side = Math.min(MeasureSpec.getSize(widthSpec), MeasureSpec.getSize(heightSpec));
        setMeasuredDimension(side, side);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (code == null) {
            return;
        }
        int modules = code.size + 2 * BORDER;
        int cell = Math.min(getWidth(), getHeight()) / modules;
        int left = (getWidth() - cell * modules) / 2;
        int top = (getHeight() - cell * modules) / 2;
        paint.setColor(Color.WHITE);
        canvas.drawRect(left, top, left + cell * modules, top + cell * modules, paint);
        paint.setColor(Color.BLACK);
        for (int y = 0; y < code.size; y++) {
            for (int x = 0; x < code.size; x++) {
                if (code.dark(x, y)) {
                    int moduleLeft = left + (x + BORDER) * cell;
                    int moduleTop = top + (y + BORDER) * cell;
                    canvas.drawRect(moduleLeft, moduleTop, moduleLeft + cell, moduleTop + cell, paint);
                }
            }
        }
    }
}
