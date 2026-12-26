package com.icytower.duo.render;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;

import com.icytower.duo.engine.CharacterSkin;
import com.icytower.duo.engine.FloorPlatform;
import com.icytower.duo.engine.IcyTowerWorld;
import com.icytower.duo.engine.RemotePlayerState;
import com.icytower.duo.engine.TowerGenerator;
import com.icytower.duo.engine.TowerTheme;

/**
 * Modern, vibrant hardware-accelerated Canvas renderer for Icy Tower Duo.
 * Fully DPI-aware across 1x..4x density Android screens, supporting Solo full-screen
 * and Split-Screen (both Portrait and Landscape) viewports.
 */
public final class TowerRenderer {
    public static final float WALL_LOGICAL_WIDTH = 34f;
    public static final float TOTAL_LOGICAL_WIDTH = TowerGenerator.SHAFT_WIDTH + WALL_LOGICAL_WIDTH * 2f; // 516f

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tempRect = new RectF();
    private final Path tempPath = new Path();

    private static final int[] RAINBOW_COLORS = {
            0xFFFF3B30, 0xFFFF9500, 0xFFFFCC00, 0xFF34C759, 0xFF38BDF8, 0xFFA855F7, 0xFFEC4899
    };

    public TowerRenderer() {
        textPaint.setFakeBoldText(true);
        strokePaint.setStyle(Paint.Style.STROKE);
    }

    public static float computeHudBarHeight(boolean splitMode, float density) {
        return (splitMode ? 48f : 56f) * density;
    }

    public void renderLocalTower(Canvas canvas, RectF bounds, float density, float topSafeInset,
                                 IcyTowerWorld world, CharacterSkin skin, ParticleSystem particles,
                                 String playerName, int accentBorderColor,
                                 boolean splitMode, int floorDiffVsPartner,
                                 float animTimeSec, boolean isLeading) {
        TowerTheme theme = TowerTheme.forFloor(
                Math.max(0, (int) ((world.cameraY + 180f) / TowerGenerator.FLOOR_SPACING)));
        renderTowerCore(
                canvas, bounds, density, topSafeInset, world.tower, theme,
                world.cameraY,
                world.playerX, world.playerY, world.vx, world.vy,
                world.facing, world.onGround, world.spinning, world.spinAngle,
                world.walkPhase, world.scaleX, world.scaleY,
                world.alive, world.reachedGoal,
                world.highestFloor, world.score,
                world.comboFloors, world.comboTimer,
                world.speedLevel, world.clockAngle, world.clockBroken,
                world.hurryUpBannerTimer, world.screenShakeTimer,
                world.noticeLabel, world.noticeColor, world.noticePoints, world.noticeTimer,
                skin, particles, playerName, accentBorderColor,
                splitMode, floorDiffVsPartner, animTimeSec, isLeading
        );
    }

    public void renderRemoteTower(Canvas canvas, RectF bounds, float density, float topSafeInset,
                                  TowerGenerator sharedTower, RemotePlayerState remote,
                                  ParticleSystem particles, int accentBorderColor,
                                  int floorDiffVsMe, float animTimeSec, boolean isLeading) {
        float camY, rx, ry, vx, vy, spinAng, walkP, comboT, clkAng, notTimer;
        int facing, highFloor, sc, comboF, spdLvl, notCol, notPts, skinId;
        boolean onGrd, spin, alv, goal, clkBrk;
        String name, notLbl;

        synchronized (remote) {
            camY = remote.renderCameraY;
            rx = remote.renderX;
            ry = remote.renderY;
            vx = remote.vx;
            vy = remote.vy;
            facing = remote.facing;
            onGrd = remote.onGround;
            spin = remote.spinning;
            spinAng = remote.renderSpinAngle;
            walkP = remote.walkPhase;
            alv = remote.alive;
            goal = remote.reachedGoal;
            highFloor = remote.highestFloor;
            sc = remote.score;
            comboF = remote.comboFloors;
            comboT = remote.comboTimer;
            spdLvl = remote.speedLevel;
            clkAng = remote.clockAngle;
            clkBrk = remote.clockBroken;
            notLbl = remote.noticeLabel;
            notCol = remote.noticeColor;
            notPts = remote.noticePoints;
            notTimer = remote.noticeTimer;
            skinId = remote.skinId;
            name = remote.name;
        }

        TowerTheme theme = TowerTheme.forFloor(
                Math.max(0, (int) ((camY + 180f) / TowerGenerator.FLOOR_SPACING)));
        CharacterSkin skin = CharacterSkin.byId(skinId);
        renderTowerCore(
                canvas, bounds, density, topSafeInset, sharedTower, theme,
                camY, rx, ry, vx, vy,
                facing, onGrd, spin, spinAng,
                walkP, 1f, 1f,
                alv, goal, highFloor, sc,
                comboF, comboT,
                spdLvl, clkAng, clkBrk,
                0f, 0f,
                notLbl, notCol, notPts, notTimer,
                skin, particles, name, accentBorderColor,
                true, floorDiffVsMe, animTimeSec, isLeading
        );
    }

    private void renderTowerCore(
            Canvas canvas, RectF bounds, float density, float topSafeInset,
            TowerGenerator tower, TowerTheme theme,
            float cameraY,
            float playerX, float playerY, float vx, float vy,
            int facing, boolean onGround, boolean spinning, float spinAngle,
            float walkPhase, float scaleX, float scaleY,
            boolean alive, boolean reachedGoal,
            int highestFloor, int score,
            int comboFloors, float comboTimer,
            int speedLevel, float clockAngle, boolean clockBroken,
            float hurryUpBannerTimer, float screenShakeTimer,
            String noticeLabel, int noticeColor, int noticePoints, float noticeTimer,
            CharacterSkin skin, ParticleSystem particles,
            String playerName, int accentBorderColor,
            boolean splitMode, int floorDiff, float animTimeSec, boolean isLeading) {

        canvas.save();
        canvas.clipRect(bounds);

        if (screenShakeTimer > 0f) {
            float mag = screenShakeTimer * 5f * density;
            canvas.translate(
                    (float) Math.sin(animTimeSec * 90f) * mag,
                    (float) Math.cos(animTimeSec * 110f) * mag * 0.7f);
        }

        float scale = bounds.width() / TOTAL_LOGICAL_WIDTH;
        float wallPx = WALL_LOGICAL_WIDTH * scale;
        float shaftLeftPx = bounds.left + wallPx;
        float shaftRightPx = bounds.right - wallPx;
        float visibleLogicalH = bounds.height() / scale;
        float bottomPx = bounds.bottom;
        float hudBottomY = bounds.top + topSafeInset + computeHudBarHeight(splitMode, density);

        // 1. Vibrant gradient backdrop
        drawBackground(canvas, bounds, theme);

        // 2. Parallax arched tower windows & drifting motes
        drawParallaxDecor(canvas, shaftLeftPx, shaftRightPx, bounds.top, bounds.bottom,
                theme, cameraY, scale, animTimeSec);

        // 3. Textured 3D-feel left & right tower walls
        drawWalls(canvas, bounds, wallPx, theme, cameraY, scale);

        // 4. Visible platforms with distinct theme textures
        int minFloor = Math.max(0, (int) Math.floor((cameraY - 30f) / TowerGenerator.FLOOR_SPACING));
        int maxFloor = (int) Math.ceil((cameraY + visibleLogicalH + 60f) / TowerGenerator.FLOOR_SPACING);
        tower.ensureUpTo(maxFloor + 4);

        for (int idx = minFloor; idx <= maxFloor; idx++) {
            FloorPlatform plat = tower.getFloor(idx);
            TowerTheme platTheme = TowerTheme.forFloor(idx);
            float screenY = bottomPx - (plat.y - cameraY) * scale;
            drawPlatform(canvas, plat, platTheme, shaftLeftPx, screenY, scale, animTimeSec);
        }

        // 5. Particles
        if (particles != null) {
            particles.draw(canvas, shaftLeftPx, bottomPx, scale, cameraY);
        }

        // 6. Character sprite
        if (alive || playerY > cameraY - 80f) {
            float charCenterX = shaftLeftPx + (playerX + IcyTowerWorld.PLAYER_WIDTH * 0.5f) * scale;
            float charFeetY = bottomPx - (playerY - cameraY) * scale;
            drawCharacter(canvas, charCenterX, charFeetY, scale, skin,
                    vx, vy, facing, onGround, spinning, spinAngle, walkPhase, scaleX, scaleY, animTimeSec);
        }

        // 7. Classic vertical liquid Combo Meter
        if (comboFloors > 0 && comboTimer > 0f) {
            drawComboMeter(canvas, bounds, hudBottomY, density, comboFloors, comboTimer, animTimeSec, splitMode);
        }

        // 8. Classic Hurry-Up Alarm Clock
        drawHurryUpClock(canvas, bounds, hudBottomY, density, speedLevel, clockAngle, clockBroken,
                hurryUpBannerTimer, animTimeSec, splitMode);

        // 9. Floating Neon Combo Award Banner
        if (noticeTimer > 0f && noticeLabel != null && !noticeLabel.isEmpty()) {
            drawComboBanner(canvas, bounds, density, noticeLabel, noticeColor, noticePoints, noticeTimer, splitMode);
        }

        // 10. "HURRY UP!" flashing alert
        if (hurryUpBannerTimer > 0f) {
            drawHurryUpAlert(canvas, bounds, speedLevel, animTimeSec);
        }

        // 11. Sleek DPI-scaled HUD Header
        drawViewportHud(canvas, bounds, density, topSafeInset, playerName, skin, highestFloor, score,
                theme, accentBorderColor, splitMode, floorDiff, isLeading);

        // 12. Split-screen fallen / finished state overlay
        if (!alive && splitMode) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x990A0F1E);
            canvas.drawRect(bounds, paint);

            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(Math.min(bounds.width() * 0.14f, 24f * density));
            textPaint.setColor(0xFFF87171);
            canvas.drawText("DÜŞTÜ!", bounds.centerX(), bounds.centerY() - 6f * density, textPaint);

            textPaint.setTextSize(Math.min(bounds.width() * 0.082f, 14f * density));
            textPaint.setColor(0xFFE2E8F0);
            canvas.drawText("KAT " + highestFloor + "  •  " + score + "p",
                    bounds.centerX(), bounds.centerY() + 18f * density, textPaint);
        } else if (reachedGoal && splitMode) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x6614532D);
            canvas.drawRect(bounds, paint);

            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(Math.min(bounds.width() * 0.13f, 22f * density));
            textPaint.setColor(0xFFFDE047);
            canvas.drawText("BİTİRDİ!", bounds.centerX(), bounds.centerY(), textPaint);
        }

        // 13. Crisp glowing split-screen panel border
        if (splitMode) {
            strokePaint.setColor(accentBorderColor);
            strokePaint.setStrokeWidth(Math.max(2f, 2.2f * density));
            float halfSt = strokePaint.getStrokeWidth() * 0.5f;
            canvas.drawRect(bounds.left + halfSt, bounds.top + halfSt,
                    bounds.right - halfSt, bounds.bottom - halfSt, strokePaint);
        }

        canvas.restore();
    }

    private void drawBackground(Canvas canvas, RectF bounds, TowerTheme theme) {
        LinearGradient bgShader = new LinearGradient(
                0f, bounds.top, 0f, bounds.bottom,
                theme.bgTop, theme.bgBottom, Shader.TileMode.CLAMP);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(bgShader);
        canvas.drawRect(bounds, paint);
        paint.setShader(null);

        paint.setColor(0x16FFFFFF);
        float centerGlowW = bounds.width() * 0.44f;
        canvas.drawRect(bounds.centerX() - centerGlowW * 0.5f, bounds.top,
                bounds.centerX() + centerGlowW * 0.5f, bounds.bottom, paint);
    }

    private void drawParallaxDecor(Canvas canvas, float shaftLeft, float shaftRight,
                                   float top, float bottom, TowerTheme theme,
                                   float cameraY, float scale, float animTimeSec) {
        float shaftW = shaftRight - shaftLeft;
        float archSpacing = 175f * scale;
        float parallaxOffset = (cameraY * 0.35f * scale) % archSpacing;
        float startY = bottom + parallaxOffset;

        paint.setStyle(Paint.Style.FILL);
        for (float y = startY; y > top - archSpacing; y -= archSpacing) {
            float winW = shaftW * 0.16f;
            float winH = winW * 1.45f;
            drawWindowArch(canvas, shaftLeft + shaftW * 0.24f, y, winW, winH, theme);
            drawWindowArch(canvas, shaftLeft + shaftW * 0.76f, y, winW, winH, theme);
        }

        int moteCol = (theme.ambientColor & 0x00FFFFFF) | 0x55000000;
        paint.setColor(moteCol);
        float h = bottom - top;
        for (int i = 0; i < 16; i++) {
            float seedX = ((i * 73 + 19) % 100) / 100f;
            float drift = (float) Math.sin(animTimeSec * (0.9f + (i % 4) * 0.3f) + i) * 14f * scale;
            float mx = shaftLeft + seedX * shaftW + drift;
            float rawY = ((i * 137f) + cameraY * 0.55f + animTimeSec * (18f + (i % 5) * 6f)) % 600f;
            if (rawY < 0) rawY += 600f;
            float my = top + (rawY / 600f) * h;
            float r = (1.6f + (i % 3) * 1.1f) * scale;
            canvas.drawCircle(mx, my, r, paint);
        }
    }

    private void drawWindowArch(Canvas canvas, float cx, float cy, float w, float h, TowerTheme theme) {
        paint.setColor(0x22000000);
        tempRect.set(cx - w * 0.5f, cy - h * 0.5f, cx + w * 0.5f, cy + h * 0.5f);
        canvas.drawRoundRect(tempRect, w * 0.5f, w * 0.5f, paint);

        paint.setColor((theme.ambientColor & 0x00FFFFFF) | 0x1A000000);
        tempRect.inset(w * 0.14f, w * 0.14f);
        canvas.drawRoundRect(tempRect, w * 0.4f, w * 0.4f, paint);
    }

    private void drawWalls(Canvas canvas, RectF bounds, float wallPx,
                           TowerTheme theme, float cameraY, float scale) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(theme.wallDark);
        canvas.drawRect(bounds.left, bounds.top, bounds.left + wallPx, bounds.bottom, paint);
        canvas.drawRect(bounds.right - wallPx, bounds.top, bounds.right, bounds.bottom, paint);

        float brickH = 28f * scale;
        float offset = (cameraY * scale) % (brickH * 2f);
        int row = 0;
        for (float y = bounds.bottom + offset; y > bounds.top - brickH * 2f; y -= brickH) {
            boolean alt = (row++ % 2 == 0);
            paint.setColor(alt ? theme.wallLight : blendColors(theme.wallLight, theme.wallDark, 0.35f));

            tempRect.set(bounds.left + 2f, y - brickH + 2f,
                    bounds.left + wallPx - 3f, y - 2f);
            canvas.drawRoundRect(tempRect, 3f * scale, 3f * scale, paint);

            tempRect.set(bounds.right - wallPx + 3f, y - brickH + 2f,
                    bounds.right - 2f, y - 2f);
            canvas.drawRoundRect(tempRect, 3f * scale, 3f * scale, paint);
        }

        paint.setColor((theme.platAccent & 0x00FFFFFF) | 0xAA000000);
        float trimW = Math.max(2f, 2.6f * scale);
        canvas.drawRect(bounds.left + wallPx - trimW, bounds.top, bounds.left + wallPx, bounds.bottom, paint);
        canvas.drawRect(bounds.right - wallPx, bounds.top, bounds.right - wallPx + trimW, bounds.bottom, paint);
    }

    private void drawPlatform(Canvas canvas, FloorPlatform plat, TowerTheme theme,
                              float shaftLeftPx, float topY, float scale, float animTimeSec) {
        float left = shaftLeftPx + plat.x * scale;
        float width = plat.width * scale;
        float height = TowerGenerator.PLATFORM_HEIGHT * scale;
        float radius = Math.min(height * 0.42f, 7f * scale);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x55000000);
        tempRect.set(left + 2f * scale, topY + 4f * scale, left + width + 2f * scale, topY + height + 5f * scale);
        canvas.drawRoundRect(tempRect, radius, radius, paint);

        tempRect.set(left, topY, left + width, topY + height);
        if (theme == TowerTheme.RAINBOWS) {
            int idx0 = ((int) (animTimeSec * 4f) + plat.index) % RAINBOW_COLORS.length;
            int idx1 = (idx0 + 2) % RAINBOW_COLORS.length;
            int idx2 = (idx0 + 4) % RAINBOW_COLORS.length;
            LinearGradient rainbow = new LinearGradient(
                    left, topY, left + width, topY,
                    new int[]{RAINBOW_COLORS[idx0], RAINBOW_COLORS[idx1], RAINBOW_COLORS[idx2]},
                    null, Shader.TileMode.CLAMP);
            paint.setShader(rainbow);
            canvas.drawRoundRect(tempRect, radius, radius, paint);
            paint.setShader(null);
        } else if (theme == TowerTheme.CLOUDS) {
            paint.setColor(theme.platBody);
            canvas.drawRoundRect(tempRect, height * 0.5f, height * 0.5f, paint);
            paint.setColor(0xFFFFFFFF);
            int puffs = Math.max(3, (int) (plat.segments * 0.7f));
            float step = width / puffs;
            for (int p = 0; p < puffs; p++) {
                canvas.drawCircle(left + step * (p + 0.5f), topY + height * 0.35f,
                        Math.min(step * 0.65f, height * 0.55f), paint);
            }
        } else {
            paint.setColor(theme.platBody);
            canvas.drawRoundRect(tempRect, radius, radius, paint);
        }

        paint.setColor(theme.platShadow);
        tempRect.set(left + 1f, topY + height * 0.68f, left + width - 1f, topY + height);
        canvas.drawRoundRect(tempRect, radius * 0.7f, radius * 0.7f, paint);

        paint.setColor(theme.platTop);
        tempRect.set(left + 1f, topY, left + width - 1f, topY + height * 0.36f);
        canvas.drawRoundRect(tempRect, radius, radius, paint);

        if (theme == TowerTheme.FROZEN_STONE) {
            paint.setColor(0xCCBAE6FD);
            int icicles = Math.max(2, plat.segments / 2);
            float spacing = width / (icicles + 1);
            for (int k = 1; k <= icicles; k++) {
                float ix = left + spacing * k;
                float ih = (6f + ((plat.index + k * 3) % 5) * 2.2f) * scale;
                tempPath.rewind();
                tempPath.moveTo(ix - 3.5f * scale, topY + height - 1f);
                tempPath.lineTo(ix + 3.5f * scale, topY + height - 1f);
                tempPath.lineTo(ix, topY + height + ih);
                tempPath.close();
                canvas.drawPath(tempPath, paint);
            }
        } else if (theme == TowerTheme.STONE) {
            paint.setColor(theme.platAccent);
            tempRect.set(left + 3f * scale, topY, left + width - 3f * scale, topY + height * 0.24f);
            canvas.drawRoundRect(tempRect, 3f * scale, 3f * scale, paint);
        } else if (theme == TowerTheme.METAL || theme == TowerTheme.POLLUTED_METAL) {
            paint.setColor(theme.platAccent);
            canvas.drawRect(left + 5f * scale, topY + height * 0.44f,
                    left + width - 5f * scale, topY + height * 0.56f, paint);
        } else if (theme == TowerTheme.STARS) {
            paint.setColor(0xFFFDE047);
            int stars = Math.max(2, plat.segments / 2);
            for (int k = 0; k < stars; k++) {
                float sx = left + (k + 0.5f) * (width / stars);
                float sy = topY + height * 0.5f;
                float r = (1.6f + (float) Math.abs(Math.sin(animTimeSec * 4f + k + plat.index)) * 1.4f) * scale;
                canvas.drawCircle(sx, sy, r, paint);
            }
        }

        paint.setColor(0x28000000);
        float segPx = TowerGenerator.SEGMENT_WIDTH * scale;
        for (int s = 1; s < plat.segments; s++) {
            float sx = left + s * segPx;
            canvas.drawLine(sx, topY + height * 0.32f, sx, topY + height - 2f, paint);
        }

        if (plat.index > 0 && (plat.milestone || plat.fullWidth)) {
            boolean major = (plat.index % 50 == 0);
            String label = String.valueOf(plat.index);
            float badgeW = Math.max(32f * scale, (label.length() * 10f + 16f) * scale);
            float badgeH = (major ? 23f : 17f) * scale;
            float cx = left + width * 0.5f;
            float by = topY + height * 0.5f - badgeH * 0.5f;

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(major ? 0xFFF59E0B : 0xFF1E293B);
            tempRect.set(cx - badgeW * 0.5f, by, cx + badgeW * 0.5f, by + badgeH);
            canvas.drawRoundRect(tempRect, 5f * scale, 5f * scale, paint);

            strokePaint.setColor(major ? 0xFFFDE047 : theme.platAccent);
            strokePaint.setStrokeWidth(Math.max(1.5f, 1.8f * scale));
            canvas.drawRoundRect(tempRect, 5f * scale, 5f * scale, strokePaint);

            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize((major ? 13.5f : 10.5f) * scale);
            textPaint.setColor(major ? 0xFF0F172A : 0xFFFFFFFF);
            canvas.drawText(label, cx, by + badgeH * 0.76f, textPaint);
        }
    }

    private void drawCharacter(Canvas canvas, float cx, float feetY, float scale,
                               CharacterSkin skin, float vx, float vy, int facing,
                               boolean onGround, boolean spinning, float spinAngle,
                               float walkPhase, float scaleX, float scaleY, float animTimeSec) {
        float w = IcyTowerWorld.PLAYER_WIDTH * scale;
        float h = IcyTowerWorld.PLAYER_HEIGHT * scale;

        if (onGround) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x55000000);
            tempRect.set(cx - w * 0.48f, feetY - 3f * scale, cx + w * 0.48f, feetY + 3f * scale);
            canvas.drawOval(tempRect, paint);
        }

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(4.5f * scale);
        paint.setColor(skin.accentColor);
        float scarfBaseY = feetY - h * 0.54f;
        float trailDx = (-vx * 2.2f - facing * 5f) * scale;
        float trailDy = (vy * 1.1f + (float) Math.sin(animTimeSec * 14f) * 3.5f) * scale;
        tempPath.rewind();
        tempPath.moveTo(cx, scarfBaseY);
        tempPath.quadTo(cx + trailDx * 0.6f, scarfBaseY + trailDy * 0.5f,
                cx + trailDx, scarfBaseY + trailDy);
        canvas.drawPath(tempPath, paint);
        paint.setStyle(Paint.Style.FILL);

        canvas.save();
        if (spinning) {
            canvas.translate(cx, feetY - h * 0.5f);
            canvas.rotate(spinAngle);
            canvas.scale(scaleX, scaleY);
            canvas.translate(0f, h * 0.5f);
        } else {
            canvas.translate(cx, feetY);
            float leanDeg = Math.max(-14f, Math.min(14f, vx * 1.25f));
            canvas.rotate(leanDeg);
            canvas.scale(scaleX, scaleY);
        }

        float stride = onGround ? (float) Math.sin(walkPhase) * 4.5f * scale : 3.5f * scale;
        float liftL = onGround ? Math.max(0f, -(float) Math.cos(walkPhase) * 2.5f * scale) : 2.5f * scale;
        float liftR = onGround ? Math.max(0f, (float) Math.cos(walkPhase) * 2.5f * scale) : -1.5f * scale;

        paint.setColor(skin.shoeColor);
        tempRect.set(-w * 0.42f + stride, -9f * scale - liftL, -w * 0.04f + stride, -liftL);
        canvas.drawRoundRect(tempRect, 4f * scale, 4f * scale, paint);
        tempRect.set(w * 0.04f - stride, -9f * scale - liftR, w * 0.42f - stride, -liftR);
        canvas.drawRoundRect(tempRect, 4f * scale, 4f * scale, paint);

        paint.setColor(skin.bodyColor);
        tempRect.set(-w * 0.44f, -h * 0.60f, w * 0.44f, -7f * scale);
        canvas.drawRoundRect(tempRect, 8f * scale, 8f * scale, paint);

        paint.setColor(0x33FFFFFF);
        tempRect.set(-w * 0.30f, -h * 0.54f, w * 0.30f, -h * 0.36f);
        canvas.drawRoundRect(tempRect, 4f * scale, 4f * scale, paint);

        float armRaise = !onGround ? -7f * scale : (float) Math.cos(walkPhase) * 3f * scale;
        paint.setColor(skin.bodyColor);
        canvas.drawCircle(-w * 0.46f, -h * 0.40f + armRaise, 4.2f * scale, paint);
        canvas.drawCircle(w * 0.46f, -h * 0.40f - armRaise * 0.5f, 4.2f * scale, paint);

        float headCy = -h * 0.74f;
        float headR = w * 0.39f;
        paint.setColor(skin.faceColor);
        canvas.drawCircle(0f, headCy, headR, paint);

        float lookX = facing * 2.6f * scale;
        float lookY = (!onGround && vy > 2f) ? -1.5f * scale : (!onGround && vy < -4f ? 1.5f * scale : 0f);
        if (skin == CharacterSkin.DISCO_DAVE) {
            paint.setColor(0xFF0F172A);
            tempRect.set(-headR * 0.75f + lookX * 0.4f, headCy - 3.5f * scale + lookY,
                    headR * 0.75f + lookX * 0.4f, headCy + 2.5f * scale + lookY);
            canvas.drawRoundRect(tempRect, 2.5f * scale, 2.5f * scale, paint);
            paint.setColor(skin.accentColor);
            canvas.drawLine(-headR * 0.55f + lookX * 0.4f, headCy - 1.5f * scale + lookY,
                    headR * 0.55f + lookX * 0.4f, headCy - 1.5f * scale + lookY, paint);
        } else {
            paint.setColor(0xFF0F172A);
            canvas.drawCircle(-3.6f * scale + lookX, headCy - 1f * scale + lookY, 2.1f * scale, paint);
            canvas.drawCircle(3.6f * scale + lookX, headCy - 1f * scale + lookY, 2.1f * scale, paint);
            paint.setColor(0xFFFFFFFF);
            canvas.drawCircle(-4.2f * scale + lookX, headCy - 1.7f * scale + lookY, 0.8f * scale, paint);
            canvas.drawCircle(3.0f * scale + lookX, headCy - 1.7f * scale + lookY, 0.8f * scale, paint);
        }

        paint.setColor(0xFF991B1B);
        if (spinning || vy > 13f) {
            canvas.drawCircle(lookX * 0.7f, headCy + 4.2f * scale, 2.5f * scale, paint);
        } else {
            tempRect.set(-3.2f * scale + lookX * 0.6f, headCy + 2.2f * scale,
                    3.2f * scale + lookX * 0.6f, headCy + 6.0f * scale);
            canvas.drawArc(tempRect, 10f, 160f, false, paint);
        }

        if (skin == CharacterSkin.HAROLD) {
            paint.setColor(skin.hatColor);
            tempRect.set(-headR * 1.15f, headCy - headR * 1.55f, headR * 1.15f, headCy - headR * 0.1f);
            canvas.drawRoundRect(tempRect, headR * 0.75f, headR * 0.75f, paint);
            paint.setColor(skin.accentColor);
            tempRect.set(-headR * 1.22f, headCy - headR * 0.42f, headR * 1.22f, headCy - headR * 0.05f);
            canvas.drawRoundRect(tempRect, 3f * scale, 3f * scale, paint);
            canvas.drawCircle(0f, headCy - headR * 1.65f, 3.8f * scale, paint);
        } else if (skin == CharacterSkin.MIRA) {
            paint.setColor(skin.hatColor);
            canvas.drawCircle(-facing * headR * 0.95f, headCy - headR * 0.1f, headR * 0.62f, paint);
            tempRect.set(-headR * 1.05f, headCy - headR * 1.12f, headR * 1.05f, headCy - headR * 0.15f);
            canvas.drawArc(tempRect, 180f, 180f, true, paint);
            paint.setColor(skin.accentColor);
            canvas.drawCircle(facing * headR * 0.35f, headCy - headR * 0.95f, 3.8f * scale, paint);
        } else if (skin == CharacterSkin.DISCO_DAVE) {
            paint.setColor(skin.hatColor);
            canvas.drawCircle(0f, headCy - headR * 0.75f, headR * 1.15f, paint);
            canvas.drawCircle(-headR * 0.75f, headCy - headR * 0.45f, headR * 0.72f, paint);
            canvas.drawCircle(headR * 0.75f, headCy - headR * 0.45f, headR * 0.72f, paint);
        } else {
            paint.setColor(skin.hatColor);
            tempPath.rewind();
            tempPath.moveTo(-headR * 0.85f, headCy - headR * 0.4f);
            tempPath.lineTo(-headR * 0.55f, headCy - headR * 1.55f);
            tempPath.lineTo(-headR * 0.05f, headCy - headR * 0.75f);
            tempPath.close();
            canvas.drawPath(tempPath, paint);
            tempPath.rewind();
            tempPath.moveTo(headR * 0.85f, headCy - headR * 0.4f);
            tempPath.lineTo(headR * 0.55f, headCy - headR * 1.55f);
            tempPath.lineTo(headR * 0.05f, headCy - headR * 0.75f);
            tempPath.close();
            canvas.drawPath(tempPath, paint);
            paint.setColor(skin.accentColor);
            canvas.drawCircle(-headR * 0.52f, headCy - headR * 1.02f, 2.2f * scale, paint);
            canvas.drawCircle(headR * 0.52f, headCy - headR * 1.02f, 2.2f * scale, paint);
        }

        canvas.restore();
    }

    private void drawComboMeter(Canvas canvas, RectF bounds, float hudBottomY, float density,
                                int comboFloors, float comboTimer, float animTimeSec, boolean splitMode) {
        float barW = (splitMode ? 11f : 15f) * density;
        float barH = Math.min(bounds.height() * 0.28f, (splitMode ? 105f : 135f) * density);
        float x = bounds.left + (splitMode ? 7f : 12f) * density;
        float y = hudBottomY + (splitMode ? 52f : 62f) * density;

        float ratio = Math.max(0f, Math.min(1f, comboTimer / IcyTowerWorld.COMBO_DURATION));

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xAA0F172A);
        tempRect.set(x, y, x + barW, y + barH);
        canvas.drawRoundRect(tempRect, barW * 0.5f, barW * 0.5f, paint);

        int liquidCol = (comboFloors >= 50) ? 0xFFF472B6
                : (comboFloors >= 15 ? 0xFFFACC15 : 0xFF38BDF8);
        float inset = 2f * density;
        float fillH = Math.max(0f, (barH - inset * 2f) * ratio);
        paint.setColor(liquidCol);
        tempRect.set(x + inset, y + barH - inset - fillH, x + barW - inset, y + barH - inset);
        canvas.drawRoundRect(tempRect, barW * 0.4f, barW * 0.4f, paint);

        strokePaint.setColor(0xCCFFFFFF);
        strokePaint.setStrokeWidth(1.5f * density);
        tempRect.set(x, y, x + barW, y + barH);
        canvas.drawRoundRect(tempRect, barW * 0.5f, barW * 0.5f, strokePaint);

        float pulse = 1f + (float) Math.abs(Math.sin(animTimeSec * 8f)) * 0.12f;
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize((splitMode ? 13f : 17f) * density * pulse);
        textPaint.setColor(0xFF000000);
        canvas.drawText(comboFloors + "x", x + 1.5f * density, y + barH + 17f * density, textPaint);
        textPaint.setColor(liquidCol);
        canvas.drawText(comboFloors + "x", x, y + barH + 15.5f * density, textPaint);
    }

    private void drawHurryUpClock(Canvas canvas, RectF bounds, float hudBottomY, float density,
                                  int speedLevel, float clockAngle, boolean clockBroken,
                                  float hurryUpBannerTimer, float animTimeSec, boolean splitMode) {
        if (speedLevel <= 0) return;
        float r = (splitMode ? 14f : 19f) * density;
        float cx = bounds.left + r + (splitMode ? 7f : 12f) * density;
        float cy = hudBottomY + r + 8f * density;

        if (hurryUpBannerTimer > 0f) {
            cx += (float) Math.sin(animTimeSec * 55f) * 3f * density;
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(clockBroken ? 0xDD450A0A : 0xDD0F172A);
        canvas.drawCircle(cx, cy, r, paint);

        strokePaint.setStrokeWidth(2.2f * density);
        strokePaint.setColor(clockBroken ? 0xFFEF4444
                : (speedLevel >= 4 ? 0xFFFB923C : 0xFF38BDF8));
        canvas.drawCircle(cx, cy, r, strokePaint);

        paint.setColor(clockBroken ? 0x55EF4444 : 0x4438BDF8);
        tempRect.set(cx - r * 0.8f, cy - r * 0.8f, cx + r * 0.8f, cy + r * 0.8f);
        canvas.drawArc(tempRect, -90f, clockBroken ? 360f : clockAngle, true, paint);

        double rad = Math.toRadians(clockAngle - 90f);
        strokePaint.setColor(clockBroken ? 0xFFFDE047 : 0xFFFFFFFF);
        strokePaint.setStrokeWidth(2f * density);
        canvas.drawLine(cx, cy,
                cx + (float) Math.cos(rad) * r * 0.7f,
                cy + (float) Math.sin(rad) * r * 0.7f, strokePaint);

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize((splitMode ? 9.5f : 11f) * density);
        textPaint.setColor(0xFFFDE047);
        canvas.drawText("H" + speedLevel, cx, cy + r + 11f * density, textPaint);
    }

    private void drawComboBanner(Canvas canvas, RectF bounds, float density,
                                 String label, int color, int points, float timer, boolean splitMode) {
        float age = 2.2f - timer;
        float popScale = (age < 0.18f)
                ? (0.5f + (age / 0.18f) * 0.72f)
                : (age < 0.30f ? 1.22f - ((age - 0.18f) / 0.12f) * 0.22f : 1.0f);
        int alpha = (int) (255 * Math.min(1f, timer * 1.6f));

        float cx = bounds.centerX();
        float cy = bounds.top + bounds.height() * 0.30f - age * 14f * density;

        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(popScale, popScale);

        float titleSize = Math.min(bounds.width() * (splitMode ? 0.17f : 0.13f),
                (splitMode ? 24f : 36f) * density);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(titleSize);

        float off = 2f * density;
        textPaint.setColor(0x000000 | (alpha << 24));
        canvas.drawText(label, off, off, textPaint);
        canvas.drawText(label, -off * 0.7f, -off * 0.7f, textPaint);
        textPaint.setColor((color & 0x00FFFFFF) | (alpha << 24));
        canvas.drawText(label, 0f, 0f, textPaint);

        if (points > 0) {
            textPaint.setTextSize(titleSize * 0.56f);
            textPaint.setColor(0x000000 | (alpha << 24));
            canvas.drawText("+" + points, off * 0.8f, titleSize * 0.66f + off * 0.8f, textPaint);
            textPaint.setColor(0x00FDE047 | (alpha << 24));
            canvas.drawText("+" + points, 0f, titleSize * 0.66f, textPaint);
        }

        canvas.restore();
    }

    private void drawHurryUpAlert(Canvas canvas, RectF bounds, int speedLevel, float animTimeSec) {
        if (((int) (animTimeSec * 12f) % 2) == 0) {
            float cy = bounds.top + bounds.height() * 0.44f;
            float sz = Math.max(20f, bounds.width() * 0.105f);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(sz);
            textPaint.setColor(0xFF000000);
            canvas.drawText("HURRY UP! (" + speedLevel + "x)", bounds.centerX() + 3f, cy + 3f, textPaint);
            textPaint.setColor(0xFFF43F5E);
            canvas.drawText("HURRY UP! (" + speedLevel + "x)", bounds.centerX(), cy, textPaint);
        }
    }

    private void drawViewportHud(Canvas canvas, RectF bounds, float density, float topSafeInset,
                                 String playerName, CharacterSkin skin, int floor, int score,
                                 TowerTheme theme, int accentColor,
                                 boolean splitMode, int floorDiff, boolean isLeading) {
        float barH = computeHudBarHeight(splitMode, density);
        float topY = bounds.top + topSafeInset;

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xDD0B1120);
        canvas.drawRect(bounds.left, bounds.top, bounds.right, topY + barH, paint);

        paint.setColor(accentColor);
        canvas.drawRect(bounds.left, topY + barH - 2.5f * density, bounds.right, topY + barH, paint);

        float pad = (splitMode ? 7f : 12f) * density;
        float dotR = (splitMode ? 4.5f : 6f) * density;
        paint.setColor(skin.bodyColor);
        canvas.drawCircle(bounds.left + pad + dotR, topY + barH * 0.5f, dotR, paint);

        float nameSize = Math.min(bounds.width() * (splitMode ? 0.068f : 0.048f),
                (splitMode ? 12.5f : 15.5f) * density);
        float subSize = nameSize * 0.80f;

        String cleanName = playerName != null ? playerName : "Oyuncu";
        if (splitMode && cleanName.length() > 9) {
            cleanName = cleanName.substring(0, 8) + "…";
        }

        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(nameSize);
        textPaint.setColor(0xFFFFFFFF);
        String title = (isLeading && splitMode ? "★ " : "") + cleanName;
        canvas.drawText(title, bounds.left + pad + dotR * 2.7f, topY + barH * 0.44f, textPaint);

        textPaint.setTextSize(subSize);
        textPaint.setColor(0xFF94A3B8);
        canvas.drawText(theme.titleTr, bounds.left + pad + dotR * 2.7f, topY + barH * 0.80f, textPaint);

        textPaint.setTextAlign(Paint.Align.RIGHT);
        textPaint.setTextSize(nameSize * 1.12f);
        textPaint.setColor(0xFFFDE047);
        canvas.drawText("KAT " + floor, bounds.right - pad, topY + barH * 0.45f, textPaint);

        textPaint.setTextSize(subSize);
        if (splitMode && floorDiff != 0) {
            textPaint.setColor(floorDiff > 0 ? 0xFF34D399 : 0xFFF87171);
            String diffStr = (floorDiff > 0 ? "+" : "") + floorDiff + " • " + score + "p";
            canvas.drawText(diffStr, bounds.right - pad, topY + barH * 0.82f, textPaint);
        } else {
            textPaint.setColor(0xFF38BDF8);
            canvas.drawText(score + "p", bounds.right - pad, topY + barH * 0.82f, textPaint);
        }
    }

    private static int blendColors(int c1, int c2, float ratio) {
        float inv = 1f - ratio;
        int r = (int) (Color.red(c1) * inv + Color.red(c2) * ratio);
        int g = (int) (Color.green(c1) * inv + Color.green(c2) * ratio);
        int b = (int) (Color.blue(c1) * inv + Color.blue(c2) * ratio);
        return Color.rgb(r, g, b);
    }
}
