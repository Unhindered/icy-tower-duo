package com.icytower.duo.render;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

import java.util.Random;

/**
 * Allocation-free particle pool for stars, wall-bounce sparks, dust puffs, and combo fireworks.
 */
public final class ParticleSystem {
    public static final int SHAPE_CIRCLE = 0;
    public static final int SHAPE_STAR = 1;
    public static final int SHAPE_RING = 2;

    private static final int MAX_PARTICLES = 180;
    private static final int MAX_POPUPS = 16;

    private final boolean[] active = new boolean[MAX_PARTICLES];
    private final float[] x = new float[MAX_PARTICLES];
    private final float[] y = new float[MAX_PARTICLES];
    private final float[] vx = new float[MAX_PARTICLES];
    private final float[] vy = new float[MAX_PARTICLES];
    private final float[] size = new float[MAX_PARTICLES];
    private final float[] life = new float[MAX_PARTICLES];
    private final float[] maxLife = new float[MAX_PARTICLES];
    private final float[] angle = new float[MAX_PARTICLES];
    private final float[] spin = new float[MAX_PARTICLES];
    private final float[] gravity = new float[MAX_PARTICLES];
    private final int[] color = new int[MAX_PARTICLES];
    private final int[] shape = new int[MAX_PARTICLES];
    private int cursor = 0;

    // Floating score / callout popups in world coordinates
    private final boolean[] popActive = new boolean[MAX_POPUPS];
    private final float[] popX = new float[MAX_POPUPS];
    private final float[] popY = new float[MAX_POPUPS];
    private final float[] popLife = new float[MAX_POPUPS];
    private final float[] popMaxLife = new float[MAX_POPUPS];
    private final String[] popText = new String[MAX_POPUPS];
    private final int[] popColor = new int[MAX_POPUPS];
    private int popCursor = 0;

    private final Random rng = new Random();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path starPath = new Path();

    public ParticleSystem() {
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);
    }

    public void clear() {
        for (int i = 0; i < MAX_PARTICLES; i++) active[i] = false;
        for (int i = 0; i < MAX_POPUPS; i++) popActive[i] = false;
    }

    private void spawn(float px, float py, float pvx, float pvy,
                       float pSize, float pLife, float pGrav, int pColor, int pShape) {
        int i = cursor;
        cursor = (cursor + 1) % MAX_PARTICLES;
        active[i] = true;
        x[i] = px;
        y[i] = py;
        vx[i] = pvx;
        vy[i] = pvy;
        size[i] = pSize;
        life[i] = pLife;
        maxLife[i] = pLife;
        angle[i] = rng.nextFloat() * 360f;
        spin[i] = (rng.nextFloat() - 0.5f) * 14f;
        gravity[i] = pGrav;
        color[i] = pColor;
        shape[i] = pShape;
    }

    public void spawnJumpBurst(float px, float py, int powerTier, int c1, int c2) {
        int count = 6 + powerTier * 4;
        for (int i = 0; i < count; i++) {
            float a = (float) (Math.PI * (0.1 + rng.nextFloat() * 0.8));
            float spd = 1.2f + rng.nextFloat() * (2.6f + powerTier * 1.1f);
            float pvx = (float) Math.cos(a) * spd * (rng.nextBoolean() ? 1 : -1);
            float pvy = -(0.5f + rng.nextFloat() * 2.2f);
            int col = (i % 2 == 0) ? c1 : c2;
            int shp = (powerTier >= 2 && i % 2 == 0) ? SHAPE_STAR : SHAPE_CIRCLE;
            spawn(px + (rng.nextFloat() - 0.5f) * 18f, py + 2f, pvx, pvy,
                    3.2f + rng.nextFloat() * 4.2f, 0.35f + rng.nextFloat() * 0.32f,
                    0.06f, col, shp);
        }
    }

    public void spawnSpinStar(float px, float py, int c1, int c2) {
        int col = rng.nextBoolean() ? c1 : c2;
        spawn(px + (rng.nextFloat() - 0.5f) * 16f, py + (rng.nextFloat() - 0.5f) * 16f,
                (rng.nextFloat() - 0.5f) * 2.2f, -0.6f - rng.nextFloat() * 1.4f,
                4.5f + rng.nextFloat() * 4.5f, 0.45f + rng.nextFloat() * 0.35f,
                0.04f, col, SHAPE_STAR);
    }

    public void spawnWallBounce(boolean leftWall, float px, float py) {
        float dir = leftWall ? 1f : -1f;
        // Expanding energy ring
        spawn(px, py, 0f, 0f, 10f, 0.28f, 0f, 0xFF38BDF8, SHAPE_RING);
        for (int i = 0; i < 16; i++) {
            float pvx = dir * (2.5f + rng.nextFloat() * 6.5f);
            float pvy = (rng.nextFloat() - 0.35f) * 7.0f;
            int col = (i % 3 == 0) ? 0xFFFDE047 : (i % 3 == 1 ? 0xFF38BDF8 : 0xFFFFFFFF);
            spawn(px, py + (rng.nextFloat() - 0.5f) * 20f, pvx, pvy,
                    3.5f + rng.nextFloat() * 4.0f, 0.32f + rng.nextFloat() * 0.28f,
                    0.18f, col, (i % 2 == 0) ? SHAPE_STAR : SHAPE_CIRCLE);
        }
        spawnPopup(px + dir * 34f, py + 14f, "WALL!", 0xFF38BDF8);
    }

    public void spawnLandDust(float px, float py, int accentColor) {
        for (int i = 0; i < 6; i++) {
            float dir = (i < 3) ? -1f : 1f;
            spawn(px + dir * (4f + rng.nextFloat() * 10f), py + 2f,
                    dir * (1.2f + rng.nextFloat() * 2.4f), 0.6f + rng.nextFloat() * 1.4f,
                    2.8f + rng.nextFloat() * 3.0f, 0.25f + rng.nextFloat() * 0.2f,
                    0.08f, accentColor, SHAPE_CIRCLE);
        }
    }

    public void spawnComboFireworks(float px, float py, int col, int tier) {
        int count = Math.min(36, 14 + tier * 4);
        for (int i = 0; i < count; i++) {
            float a = (float) (i * (Math.PI * 2.0 / count) + rng.nextFloat() * 0.25f);
            float spd = 2.8f + rng.nextFloat() * (4.5f + tier * 0.7f);
            int pCol = (i % 3 == 0) ? 0xFFFDE047 : (i % 3 == 1 ? col : 0xFFFFFFFF);
            spawn(px, py + 24f, (float) Math.cos(a) * spd, (float) Math.sin(a) * spd + 1.5f,
                    5.0f + rng.nextFloat() * 4.5f, 0.6f + rng.nextFloat() * 0.45f,
                    0.12f, pCol, SHAPE_STAR);
        }
    }

    public void spawnPopup(float px, float py, String text, int col) {
        int i = popCursor;
        popCursor = (popCursor + 1) % MAX_POPUPS;
        popActive[i] = true;
        popX[i] = px;
        popY[i] = py;
        popLife[i] = 0.95f;
        popMaxLife[i] = 0.95f;
        popText[i] = text;
        popColor[i] = col;
    }

    public void update(float dt) {
        for (int i = 0; i < MAX_PARTICLES; i++) {
            if (!active[i]) continue;
            life[i] -= dt;
            if (life[i] <= 0f) {
                active[i] = false;
                continue;
            }
            x[i] += vx[i];
            y[i] += vy[i];
            vy[i] -= gravity[i];
            angle[i] += spin[i];
            if (shape[i] == SHAPE_RING) {
                size[i] += 2.6f;
            }
        }
        for (int i = 0; i < MAX_POPUPS; i++) {
            if (!popActive[i]) continue;
            popLife[i] -= dt;
            popY[i] += 1.25f;
            if (popLife[i] <= 0f) popActive[i] = false;
        }
    }

    public void draw(Canvas canvas, float shaftLeftPx, float bottomPx, float scale, float cameraY) {
        for (int i = 0; i < MAX_PARTICLES; i++) {
            if (!active[i]) continue;
            float t = Math.max(0f, life[i] / maxLife[i]);
            float sx = shaftLeftPx + x[i] * scale;
            float sy = bottomPx - (y[i] - cameraY) * scale;
            float r = size[i] * scale * (shape[i] == SHAPE_RING ? 1f : (0.35f + 0.65f * t));

            int alpha = (int) (255 * t);
            paint.setColor((color[i] & 0x00FFFFFF) | (alpha << 24));

            if (shape[i] == SHAPE_CIRCLE) {
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(sx, sy, r, paint);
            } else if (shape[i] == SHAPE_RING) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(2f, 3.5f * scale * t));
                canvas.drawCircle(sx, sy, r, paint);
            } else {
                paint.setStyle(Paint.Style.FILL);
                drawStar(canvas, sx, sy, r, angle[i]);
            }
        }

        // Draw floating world popups
        for (int i = 0; i < MAX_POPUPS; i++) {
            if (!popActive[i]) continue;
            float t = Math.max(0f, popLife[i] / popMaxLife[i]);
            float sx = shaftLeftPx + popX[i] * scale;
            float sy = bottomPx - (popY[i] - cameraY) * scale;
            int alpha = (int) (255 * Math.min(1f, t * 1.5f));
            textPaint.setTextSize(Math.max(12f, 15f * scale));
            textPaint.setColor((0x000000) | ((alpha / 2) << 24));
            canvas.drawText(popText[i], sx + 2f, sy + 2f, textPaint);
            textPaint.setColor((popColor[i] & 0x00FFFFFF) | (alpha << 24));
            canvas.drawText(popText[i], sx, sy, textPaint);
        }
    }

    private void drawStar(Canvas canvas, float cx, float cy, float r, float rotDeg) {
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(rotDeg);
        starPath.rewind();
        float inner = r * 0.36f;
        for (int k = 0; k < 8; k++) {
            double a = k * (Math.PI / 4.0);
            float rad = (k % 2 == 0) ? r : inner;
            float px = (float) Math.cos(a) * rad;
            float py = (float) Math.sin(a) * rad;
            if (k == 0) starPath.moveTo(px, py);
            else starPath.lineTo(px, py);
        }
        starPath.close();
        canvas.drawPath(starPath, paint);
        canvas.restore();
    }
}
