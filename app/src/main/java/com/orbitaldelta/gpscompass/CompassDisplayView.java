package com.orbitaldelta.gpscompass;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

public class CompassDisplayView extends View {
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float bearing = 0f;
    private boolean hasBearing = false;

    public CompassDisplayView(Context context) { super(context); init(); }
    public CompassDisplayView(Context context, AttributeSet attrs) { super(context, attrs); init(); }

    private void init() {
        ringPaint.setColor(Color.rgb(38, 56, 76));
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(6f);

        tickPaint.setColor(Color.rgb(170, 182, 196));
        tickPaint.setStrokeWidth(3f);

        textPaint.setColor(Color.WHITE);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);

        arrowPaint.setColor(Color.rgb(216, 58, 52));
        arrowPaint.setStyle(Paint.Style.FILL);

        centerPaint.setColor(Color.WHITE);
        centerPaint.setStyle(Paint.Style.FILL);
    }

    public void setBearing(float bearing, boolean hasBearing) {
        this.bearing = bearing;
        this.hasBearing = hasBearing;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        float cx = w / 2f;
        float cy = h / 2f;
        float r = Math.min(w, h) * 0.42f;

        canvas.drawCircle(cx, cy, r, ringPaint);

        String[] labels = {"N", "E", "S", "W"};
        float[] angles = {-90, 0, 90, 180};
        textPaint.setTextSize(r * 0.16f);
        for (int i = 0; i < 4; i++) {
            double rad = Math.toRadians(angles[i]);
            float tx = cx + (float) Math.cos(rad) * r * 0.76f;
            float ty = cy + (float) Math.sin(rad) * r * 0.76f + textPaint.getTextSize() / 3f;
            canvas.drawText(labels[i], tx, ty, textPaint);
        }

        for (int i = 0; i < 360; i += 30) {
            double rad = Math.toRadians(i - 90);
            float outerX = cx + (float) Math.cos(rad) * r;
            float outerY = cy + (float) Math.sin(rad) * r;
            float innerX = cx + (float) Math.cos(rad) * r * 0.92f;
            float innerY = cy + (float) Math.sin(rad) * r * 0.92f;
            canvas.drawLine(innerX, innerY, outerX, outerY, tickPaint);
        }

        if (hasBearing) {
            canvas.save();
            canvas.rotate(bearing, cx, cy);
            Path arrow = new Path();
            arrow.moveTo(cx, cy - r * 0.58f);
            arrow.lineTo(cx - r * 0.12f, cy + r * 0.18f);
            arrow.lineTo(cx, cy + r * 0.08f);
            arrow.lineTo(cx + r * 0.12f, cy + r * 0.18f);
            arrow.close();
            canvas.drawPath(arrow, arrowPaint);
            canvas.restore();
            canvas.drawCircle(cx, cy, r * 0.055f, centerPaint);
        }
    }
}
