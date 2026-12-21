package com.ironpulse.ui;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** An emoji or symbol drawn as an icon. Symbols take the tint; emoji keep their own colours. */
final class GlyphDrawable extends Drawable {
    private final String glyph;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    GlyphDrawable(String glyph) {
        this.glyph = glyph;
        paint.setTextAlign(Paint.Align.CENTER);
    }

    @Override public void draw(@NonNull Canvas canvas) {
        Rect b = getBounds();
        paint.setTextSize(b.height() * 0.85f);
        float w = paint.measureText(glyph);
        if (w > b.width()) paint.setTextSize(paint.getTextSize() * b.width() / w);
        Paint.FontMetrics m = paint.getFontMetrics();
        canvas.drawText(glyph, b.exactCenterX(), b.exactCenterY() - (m.ascent + m.descent) / 2, paint);
    }

    @Override public void setTintList(@Nullable ColorStateList tint) {
        if (tint != null) paint.setColor(tint.getDefaultColor());
        invalidateSelf();
    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
    @Override public void setColorFilter(@Nullable ColorFilter f) { paint.setColorFilter(f); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
