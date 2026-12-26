package com.icytower.duo.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.view.Choreographer;
import android.view.DisplayCutout;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;

import com.icytower.duo.audio.SoundEngine;
import com.icytower.duo.engine.CharacterSkin;
import com.icytower.duo.engine.ComboNotice;
import com.icytower.duo.engine.GameEvents;
import com.icytower.duo.engine.IcyTowerWorld;
import com.icytower.duo.engine.MatchMode;
import com.icytower.duo.engine.PlayerInput;
import com.icytower.duo.engine.RemotePlayerState;
import com.icytower.duo.engine.TowerTheme;
import com.icytower.duo.net.RoomSession;
import com.icytower.duo.render.ParticleSystem;
import com.icytower.duo.render.TowerRenderer;

/**
 * Hardware-accelerated VSync-locked 60Hz fixed-timestep game canvas.
 * Fully DPI-scaled for modern 1080p/1440p Android phones with notch/cutout awareness.
 */
public final class GameView extends View implements Choreographer.FrameCallback {

    public static final int PLAY_SOLO = 0;
    public static final int PLAY_ROOM_SPLIT = 1;
    public static final int PLAY_COUCH_SPLIT = 2;

    public interface Callback {
        void onSoloGameOver(int finalFloor, int finalScore, int bestCombo);
        void onRoomMatchFinished(boolean iWon, boolean isDraw, String headline,
                                 int myFloor, int myScore, int myBestCombo,
                                 int partnerFloor, int partnerScore, int partnerBestCombo);
        void onCouchMatchFinished(String winnerTitle,
                                  int p1Floor, int p1Score, int p1Combo,
                                  int p2Floor, int p2Score, int p2Combo);
        void onRequestPauseMenu();
        void onRequestOrientationToggle();
    }

    private final SoundEngine sound;
    private final Vibrator vibrator;
    private final float density;
    private float topSafeInset = 0f;

    private final TowerRenderer renderer = new TowerRenderer();
    private final ParticleSystem particlesP1 = new ParticleSystem();
    private final ParticleSystem particlesP2 = new ParticleSystem();

    private final PlayerInput inputP1 = new PlayerInput();
    private final PlayerInput inputP2 = new PlayerInput();

    private Callback callback;
    private RoomSession roomSession;

    private int playMode = PLAY_SOLO;
    private MatchMode matchMode = MatchMode.CLASSIC_DUEL;
    private IcyTowerWorld worldP1;
    private IcyTowerWorld worldP2;
    private RemotePlayerState remotePartner;

    private String p1Name = "Sen";
    private String p2Name = "Eşin";
    private CharacterSkin p1Skin = CharacterSkin.HAROLD;
    private CharacterSkin p2Skin = CharacterSkin.MIRA;

    private int mySeriesWins = 0;
    private int partnerSeriesWins = 0;

    public boolean vibrationEnabled = true;
    public boolean rejumpEnabled = true;

    private boolean running = false;
    private boolean paused = false;
    private boolean matchFinished = false;
    private float countdownSec = 0f;
    private int lastCountdownInt = 0;
    private float postFallGraceSec = 0f;

    private long lastFrameNanos = 0L;
    private float accumulator = 0f;
    private float animTimeSec = 0f;
    private int netSendTickCounter = 0;
    private int lastPartnerFloorSeen = 0;

    private final RectF towerRectP1 = new RectF();
    private final RectF towerRectP2 = new RectF();
    private final RectF leftBtnRect = new RectF();
    private final RectF rightBtnRect = new RectF();
    private final RectF dpadZoneRect = new RectF();
    private final RectF jumpBtnRect = new RectF();

    private final RectF p2LeftRect = new RectF();
    private final RectF p2RightRect = new RectF();
    private final RectF p2DpadRect = new RectF();
    private final RectF p2JumpRect = new RectF();

    private final RectF pauseBtnRect = new RectF();
    private final RectF rotateBtnRect = new RectF();

    private boolean leftPressedVisual = false;
    private boolean rightPressedVisual = false;
    private boolean jumpPressedVisual = false;
    private boolean p2LeftPressedVisual = false;
    private boolean p2RightPressedVisual = false;
    private boolean p2JumpPressedVisual = false;

    private final Paint uiPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint uiStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint uiText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tmpRect = new RectF();

    @SuppressWarnings("deprecation")
    public GameView(Context context, SoundEngine soundEngine) {
        super(context);
        this.sound = soundEngine;
        this.density = context.getResources().getDisplayMetrics().density;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibratorManager vm = (VibratorManager) context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
            this.vibrator = (vm != null) ? vm.getDefaultVibrator() : null;
        } else {
            this.vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        }
        setFocusable(true);
        setKeepScreenOn(true);
        uiStroke.setStyle(Paint.Style.STROKE);
        uiText.setFakeBoldText(true);
        uiText.setTextAlign(Paint.Align.CENTER);
    }

    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            DisplayCutout cutout = insets.getDisplayCutout();
            topSafeInset = (cutout != null) ? cutout.getSafeInsetTop() : 0f;
        }
        recomputeLayout(getWidth(), getHeight());
        return super.onApplyWindowInsets(insets);
    }

    public void setCallback(Callback cb) {
        this.callback = cb;
    }

    public void startSolo(long seed, String playerName, CharacterSkin skin) {
        this.playMode = PLAY_SOLO;
        this.matchMode = MatchMode.CLASSIC_DUEL;
        this.roomSession = null;
        this.remotePartner = null;
        this.worldP2 = null;
        this.p1Name = playerName;
        this.p1Skin = skin;
        this.particlesP1.clear();
        this.particlesP2.clear();
        this.inputP1.reset();
        this.inputP2.reset();

        this.worldP1 = new IcyTowerWorld(seed, createLocalEvents(particlesP1, skin, true));
        this.worldP1.rejumpEnabled = this.rejumpEnabled;
        this.paused = false;
        this.matchFinished = false;
        this.countdownSec = 0f;
        this.lastCountdownInt = 0;
        recomputeLayout(getWidth(), getHeight());
        startLoop();
    }

    public void startRoomSplitScreen(long seed, MatchMode mode, RoomSession session,
                                     String myName, CharacterSkin mySkin,
                                     int myWins, int partnerWins) {
        this.playMode = PLAY_ROOM_SPLIT;
        this.matchMode = (mode != null) ? mode : MatchMode.CLASSIC_DUEL;
        this.roomSession = session;
        this.remotePartner = session.getPartnerState();
        this.remotePartner.reset(remotePartner.name, remotePartner.skinId);
        this.worldP2 = null;
        this.p1Name = myName;
        this.p1Skin = mySkin;
        this.p2Name = remotePartner.name;
        this.p2Skin = CharacterSkin.byId(remotePartner.skinId);
        this.mySeriesWins = myWins;
        this.partnerSeriesWins = partnerWins;

        this.particlesP1.clear();
        this.particlesP2.clear();
        this.inputP1.reset();
        this.inputP2.reset();

        this.worldP1 = new IcyTowerWorld(seed, createLocalEvents(particlesP1, mySkin, true));
        this.worldP1.rejumpEnabled = this.rejumpEnabled;
        this.worldP1.configureMatchMode(this.matchMode);

        this.paused = false;
        this.matchFinished = false;
        this.countdownSec = 3.0f;
        this.lastCountdownInt = 4;
        this.postFallGraceSec = 0f;
        this.netSendTickCounter = 0;
        this.lastPartnerFloorSeen = 0;

        recomputeLayout(getWidth(), getHeight());
        startLoop();
    }

    public void startCouchSplitScreen(long seed, MatchMode mode,
                                      String name1, CharacterSkin skin1,
                                      String name2, CharacterSkin skin2) {
        this.playMode = PLAY_COUCH_SPLIT;
        this.matchMode = (mode != null) ? mode : MatchMode.CLASSIC_DUEL;
        this.roomSession = null;
        this.remotePartner = null;
        this.p1Name = name1;
        this.p1Skin = skin1;
        this.p2Name = name2;
        this.p2Skin = skin2;

        this.particlesP1.clear();
        this.particlesP2.clear();
        this.inputP1.reset();
        this.inputP2.reset();

        this.worldP1 = new IcyTowerWorld(seed, createLocalEvents(particlesP1, skin1, true));
        this.worldP1.rejumpEnabled = this.rejumpEnabled;
        this.worldP1.configureMatchMode(this.matchMode);

        this.worldP2 = new IcyTowerWorld(seed, createLocalEvents(particlesP2, skin2, false));
        this.worldP2.rejumpEnabled = this.rejumpEnabled;
        this.worldP2.configureMatchMode(this.matchMode);

        this.paused = false;
        this.matchFinished = false;
        this.countdownSec = 3.0f;
        this.lastCountdownInt = 4;
        this.postFallGraceSec = 0f;

        recomputeLayout(getWidth(), getHeight());
        startLoop();
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
        if (!paused) {
            lastFrameNanos = System.nanoTime();
        }
    }

    public void setRejumpEnabled(boolean enabled) {
        this.rejumpEnabled = enabled;
        if (worldP1 != null) worldP1.rejumpEnabled = enabled;
        if (worldP2 != null) worldP2.rejumpEnabled = enabled;
    }

    public void startLoop() {
        if (running) return;
        running = true;
        lastFrameNanos = System.nanoTime();
        accumulator = 0f;
        Choreographer.getInstance().postFrameCallback(this);
    }

    public void stopLoop() {
        running = false;
        Choreographer.getInstance().removeFrameCallback(this);
    }

    private GameEvents createLocalEvents(ParticleSystem ps, CharacterSkin skin, boolean primaryAudio) {
        return new GameEvents() {
            @Override
            public void onJump(int powerTier, float x, float y, float vy) {
                ps.spawnJumpBurst(x, y, powerTier, skin.trailPrimary, skin.trailSecondary);
                if (primaryAudio) sound.playJump(powerTier);
            }

            @Override
            public void onLand(int floorIndex, int floorsJumped, float x, float y) {
                TowerTheme th = TowerTheme.forFloor(floorIndex);
                ps.spawnLandDust(x, y, th.platAccent);
                if (primaryAudio && floorsJumped <= 1) sound.playLand();
            }

            @Override
            public void onWallBounce(boolean leftWall, float x, float y, float bounceSpeed) {
                ps.spawnWallBounce(leftWall, x, y);
                if (primaryAudio) {
                    sound.playWallBounce();
                    vibrateShort(18);
                }
            }

            @Override
            public void onComboProgress(int comboFloors, float x, float y) {
                ps.spawnPopup(x, y + 36f, comboFloors + " KAT!", 0xFFFDE047);
                if (primaryAudio) sound.playComboTick(comboFloors);
            }

            @Override
            public void onComboComplete(ComboNotice notice, int comboFloors, int pointsEarned) {
                if (worldP1 != null && primaryAudio) {
                    ps.spawnComboFireworks(worldP1.getPlayerCenterX(), worldP1.playerY, notice.color, notice.tier);
                } else if (worldP2 != null && !primaryAudio) {
                    ps.spawnComboFireworks(worldP2.getPlayerCenterX(), worldP2.playerY, notice.color, notice.tier);
                }
                if (primaryAudio) {
                    sound.playComboAward(notice.tier);
                    vibrateShort(32);
                }
            }

            @Override
            public void onHurryUp(int speedLevel) {
                if (primaryAudio) {
                    sound.playHurryUp();
                    vibrateShort(45);
                }
            }

            @Override
            public void onThemeChanged(TowerTheme newTheme, int floorIndex) {
                ps.spawnPopup(224f, floorIndex * 75f + 42f, newTheme.titleTr.toUpperCase(), newTheme.platAccent);
            }

            @Override
            public void onGameOver(int finalFloor, int finalScore, int bestCombo) {
                if (primaryAudio) {
                    sound.playGameOver();
                    vibrateShort(65);
                    if (playMode == PLAY_ROOM_SPLIT && roomSession != null && worldP1 != null) {
                        roomSession.sendGameState(worldP1, p1Skin.id);
                    }
                }
                if (playMode == PLAY_SOLO && !matchFinished) {
                    matchFinished = true;
                    if (callback != null) {
                        post(() -> callback.onSoloGameOver(finalFloor, finalScore, bestCombo));
                    }
                }
            }
        };
    }

    private void vibrateShort(long ms) {
        if (!vibrationEnabled || vibrator == null || !vibrator.hasVibrator()) return;
        try {
            vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        recomputeLayout(w, h);
    }

    private void recomputeLayout(int w, int h) {
        if (w <= 0 || h <= 0) return;
        boolean landscape = w > h;
        boolean split = (playMode != PLAY_SOLO);

        float hudBottom = topSafeInset + TowerRenderer.computeHudBarHeight(split, density);
        float btnW = 38f * density;
        float btnH = 32f * density;
        float margin = 8f * density;

        if (playMode == PLAY_SOLO) {
            float controlDeckH = landscape ? 0f : h * 0.21f;
            float towerH = h - controlDeckH;
            float maxTowerW = landscape ? Math.min(w * 0.62f, towerH * 0.92f) : w;
            float left = (w - maxTowerW) * 0.5f;
            towerRectP1.set(left, 0f, left + maxTowerW, towerH);
            setupSinglePlayerControls(w, h, towerH, landscape);
        } else if (playMode == PLAY_ROOM_SPLIT) {
            float controlDeckH = landscape ? 0f : h * 0.22f;
            float towerH = h - controlDeckH;
            float halfW = w * 0.5f;
            float gap = 3f * density;
            towerRectP1.set(0f, 0f, halfW - gap * 0.5f, towerH);
            towerRectP2.set(halfW + gap * 0.5f, 0f, w, towerH);
            setupSinglePlayerControls(w, h, towerH, landscape);
        } else {
            float controlDeckH = landscape ? h * 0.24f : h * 0.22f;
            float towerH = h - controlDeckH;
            float halfW = w * 0.5f;
            float gap = 3f * density;
            towerRectP1.set(0f, 0f, halfW - gap * 0.5f, towerH);
            towerRectP2.set(halfW + gap * 0.5f, 0f, w, towerH);
            setupCouchControls(w, h, towerH);
        }

        float utilY = hudBottom + 8f * density;
        pauseBtnRect.set(w - btnW - margin, utilY, w - margin, utilY + btnH);
        rotateBtnRect.set(w - btnW * 2f - margin * 1.8f, utilY, w - btnW - margin * 1.8f, utilY + btnH);
    }

    private void setupSinglePlayerControls(int w, int h, float towerBottom, boolean landscape) {
        if (!landscape) {
            float pad = 12f * density;
            float deckTop = towerBottom + 8f * density;
            float deckBottom = h - 12f * density;

            float dpadW = w * 0.53f;
            float gap = 8f * density;
            float singleW = (dpadW - gap) * 0.5f;
            leftBtnRect.set(pad, deckTop + 4f * density, pad + singleW, deckBottom - 4f * density);
            rightBtnRect.set(pad + singleW + gap, deckTop + 4f * density, pad + dpadW, deckBottom - 4f * density);
            dpadZoneRect.set(0f, towerBottom - 10f * density, pad + dpadW + 18f * density, h);

            float jumpLeft = w - w * 0.36f - pad;
            jumpBtnRect.set(jumpLeft, deckTop, w - pad, deckBottom);
        } else {
            float btnH = Math.min(h * 0.25f, 82f * density);
            float btnW = Math.min(w * 0.12f, 88f * density);
            float pad = 14f * density;
            float yTop = h - btnH - pad;
            leftBtnRect.set(pad, yTop, pad + btnW, h - pad);
            rightBtnRect.set(pad + btnW + 10f * density, yTop, pad + btnW * 2f + 10f * density, h - pad);
            dpadZoneRect.set(0f, yTop - 16f * density, pad + btnW * 2f + 24f * density, h);

            float jumpW = btnW * 1.35f;
            jumpBtnRect.set(w - jumpW - pad, yTop - 6f * density, w - pad, h - pad);
        }
    }

    private void setupCouchControls(int w, int h, float towerBottom) {
        float halfW = w * 0.5f;
        float top = towerBottom + 6f * density;
        float bot = h - 8f * density;
        float pad = 5f * density;

        float p1Unit = (halfW - pad * 4f) / 3.2f;
        leftBtnRect.set(pad, top, pad + p1Unit, bot);
        rightBtnRect.set(pad * 2f + p1Unit, top, pad * 2f + p1Unit * 2f, bot);
        dpadZoneRect.set(0f, towerBottom, pad * 2.5f + p1Unit * 2f, h);
        jumpBtnRect.set(halfW - p1Unit * 1.2f - pad, top, halfW - pad, bot);

        float rx = halfW + pad;
        p2LeftRect.set(rx, top, rx + p1Unit, bot);
        p2RightRect.set(rx + p1Unit + pad, top, rx + p1Unit * 2f + pad, bot);
        p2DpadRect.set(halfW, towerBottom, rx + p1Unit * 2f + pad * 1.5f, h);
        p2JumpRect.set(w - p1Unit * 1.2f - pad, top, w - pad, bot);
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!running) return;
        Choreographer.getInstance().postFrameCallback(this);

        if (lastFrameNanos == 0L) lastFrameNanos = frameTimeNanos;
        float frameDt = (frameTimeNanos - lastFrameNanos) / 1_000_000_000f;
        lastFrameNanos = frameTimeNanos;
        if (frameDt > 0.1f) frameDt = 0.1f;

        if (!paused) {
            animTimeSec += frameDt;
            updateSimulation(frameDt);
        }
        invalidate();
    }

    private void updateSimulation(float frameDt) {
        if (worldP1 == null) return;

        if (countdownSec > 0f) {
            countdownSec -= frameDt;
            int ceil = (int) Math.ceil(countdownSec);
            if (ceil != lastCountdownInt && ceil >= 1) {
                lastCountdownInt = ceil;
                sound.playCountdown(false);
            }
            if (countdownSec <= 0f) {
                countdownSec = 0f;
                sound.playCountdown(true);
                vibrateShort(35);
            }
            return;
        }

        accumulator += frameDt;
        while (accumulator >= IcyTowerWorld.DT) {
            accumulator -= IcyTowerWorld.DT;

            worldP1.step(inputP1);
            inputP1.clearEdge();
            if (worldP1.spinning && worldP1.alive) {
                particlesP1.spawnSpinStar(worldP1.getPlayerCenterX(),
                        worldP1.playerY + IcyTowerWorld.PLAYER_HEIGHT * 0.5f,
                        p1Skin.trailPrimary, p1Skin.trailSecondary);
            }
            particlesP1.update(IcyTowerWorld.DT);

            if (playMode == PLAY_COUCH_SPLIT && worldP2 != null) {
                worldP2.step(inputP2);
                inputP2.clearEdge();
                if (worldP2.spinning && worldP2.alive) {
                    particlesP2.spawnSpinStar(worldP2.getPlayerCenterX(),
                            worldP2.playerY + IcyTowerWorld.PLAYER_HEIGHT * 0.5f,
                            p2Skin.trailPrimary, p2Skin.trailSecondary);
                }
                particlesP2.update(IcyTowerWorld.DT);
                checkCouchMatchCompletion();
            } else if (playMode == PLAY_ROOM_SPLIT && remotePartner != null) {
                remotePartner.interpolate(0.32f);
                if (remotePartner.spinning && remotePartner.alive) {
                    CharacterSkin rSkin = CharacterSkin.byId(remotePartner.skinId);
                    particlesP2.spawnSpinStar(remotePartner.renderX + IcyTowerWorld.PLAYER_WIDTH * 0.5f,
                            remotePartner.renderY + IcyTowerWorld.PLAYER_HEIGHT * 0.5f,
                            rSkin.trailPrimary, rSkin.trailSecondary);
                }
                if (remotePartner.currentFloor > lastPartnerFloorSeen + 1) {
                    particlesP2.spawnJumpBurst(remotePartner.renderX + IcyTowerWorld.PLAYER_WIDTH * 0.5f,
                            remotePartner.renderY, 2, p2Skin.trailPrimary, p2Skin.trailSecondary);
                }
                lastPartnerFloorSeen = remotePartner.currentFloor;
                particlesP2.update(IcyTowerWorld.DT);

                netSendTickCounter++;
                int interval = worldP1.alive ? 2 : 10;
                if (roomSession != null && (netSendTickCounter % interval == 0)) {
                    roomSession.sendGameState(worldP1, p1Skin.id);
                }

                checkRoomMatchCompletion();
            }
        }
    }

    private void checkRoomMatchCompletion() {
        if (matchFinished || worldP1 == null || remotePartner == null) return;

        boolean p1Done = !worldP1.alive || worldP1.reachedGoal;
        boolean p2Done = !remotePartner.alive || remotePartner.reachedGoal;

        if (matchMode == MatchMode.RACE_100) {
            if (worldP1.reachedGoal || remotePartner.reachedGoal || (p1Done && p2Done)) {
                finishRoomMatch();
            }
        } else if (matchMode == MatchMode.SCORE_BLITZ) {
            if (p1Done && p2Done) {
                finishRoomMatch();
            }
        } else {
            if (p1Done && p2Done) {
                finishRoomMatch();
            } else if (!remotePartner.alive && worldP1.alive && worldP1.highestFloor > remotePartner.highestFloor) {
                postFallGraceSec += IcyTowerWorld.DT;
                if (postFallGraceSec >= 1.1f) finishRoomMatch();
            } else if (!worldP1.alive && remotePartner.alive && remotePartner.highestFloor > worldP1.highestFloor) {
                postFallGraceSec += IcyTowerWorld.DT;
                if (postFallGraceSec >= 1.1f) finishRoomMatch();
            }
        }
    }

    private void finishRoomMatch() {
        matchFinished = true;
        if (roomSession != null) {
            roomSession.sendGameState(worldP1, p1Skin.id);
        }

        int myF = worldP1.highestFloor;
        int myS = worldP1.score;
        int myC = worldP1.bestCombo;
        int pF = remotePartner.highestFloor;
        int pS = remotePartner.score;
        int pC = remotePartner.bestCombo;

        boolean iWon;
        boolean isDraw = false;
        String headline;

        if (matchMode == MatchMode.RACE_100) {
            if (worldP1.reachedGoal && !remotePartner.reachedGoal) {
                iWon = true;
                headline = "100. KATA İLK SEN ULAŞTIN!";
            } else if (remotePartner.reachedGoal && !worldP1.reachedGoal) {
                iWon = false;
                headline = remotePartner.name.toUpperCase() + " 100. KATA ULAŞTI!";
            } else if (myF != pF) {
                iWon = myF > pF;
                headline = iWon ? "YARIŞI SEN KAZANDIN!" : remotePartner.name.toUpperCase() + " KAZANDI!";
            } else if (myS != pS) {
                iWon = myS > pS;
                headline = iWon ? "SKORLA SEN KAZANDIN!" : remotePartner.name.toUpperCase() + " KAZANDI!";
            } else {
                iWon = false;
                isDraw = true;
                headline = "BERABERE!";
            }
        } else if (matchMode == MatchMode.SCORE_BLITZ) {
            if (myS != pS) {
                iWon = myS > pS;
                headline = iWon ? "SKOR KRALI SENSİN!" : remotePartner.name.toUpperCase() + " KAZANDI!";
            } else if (myF != pF) {
                iWon = myF > pF;
                headline = iWon ? "KAT FARKIYLA KAZANDIN!" : remotePartner.name.toUpperCase() + " KAZANDI!";
            } else {
                iWon = false;
                isDraw = true;
                headline = "BERABERE!";
            }
        } else {
            if (myF != pF) {
                iWon = myF > pF;
                headline = iWon ? "DÜELLOYU SEN KAZANDIN!" : remotePartner.name.toUpperCase() + " KAZANDI!";
            } else if (myS != pS) {
                iWon = myS > pS;
                headline = iWon ? "SKOR FARKIYLA KAZANDIN!" : remotePartner.name.toUpperCase() + " KAZANDI!";
            } else {
                iWon = false;
                isDraw = true;
                headline = "TAM BERABERE!";
            }
        }

        if (iWon) sound.playWin();

        if (callback != null) {
            boolean finalIWon = iWon;
            boolean finalDraw = isDraw;
            String finalHeadline = headline;
            post(() -> callback.onRoomMatchFinished(
                    finalIWon, finalDraw, finalHeadline, myF, myS, myC, pF, pS, pC));
        }
    }

    private void checkCouchMatchCompletion() {
        if (matchFinished || worldP1 == null || worldP2 == null) return;
        boolean p1Done = !worldP1.alive || worldP1.reachedGoal;
        boolean p2Done = !worldP2.alive || worldP2.reachedGoal;
        boolean done = false;

        if (matchMode == MatchMode.RACE_100) {
            done = worldP1.reachedGoal || worldP2.reachedGoal || (p1Done && p2Done);
        } else if (p1Done && p2Done) {
            done = true;
        } else if (!worldP1.alive && worldP2.alive && worldP2.highestFloor > worldP1.highestFloor) {
            postFallGraceSec += IcyTowerWorld.DT;
            if (postFallGraceSec >= 1.1f) done = true;
        } else if (!worldP2.alive && worldP1.alive && worldP1.highestFloor > worldP2.highestFloor) {
            postFallGraceSec += IcyTowerWorld.DT;
            if (postFallGraceSec >= 1.1f) done = true;
        }

        if (done) {
            matchFinished = true;
            sound.playWin();
            String winner;
            if (worldP1.highestFloor > worldP2.highestFloor) winner = p1Name + " KAZANDI!";
            else if (worldP2.highestFloor > worldP1.highestFloor) winner = p2Name + " KAZANDI!";
            else if (worldP1.score > worldP2.score) winner = p1Name + " KAZANDI!";
            else if (worldP2.score > worldP1.score) winner = p2Name + " KAZANDI!";
            else winner = "BERABERE!";

            if (callback != null) {
                String wTitle = winner;
                post(() -> callback.onCouchMatchFinished(
                        wTitle,
                        worldP1.highestFloor, worldP1.score, worldP1.bestCombo,
                        worldP2.highestFloor, worldP2.score, worldP2.bestCombo));
            }
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(0xFF070B17);
        if (worldP1 == null) return;

        if (playMode == PLAY_SOLO) {
            renderer.renderLocalTower(canvas, towerRectP1, density, topSafeInset,
                    worldP1, p1Skin, particlesP1,
                    p1Name, 0xFF38BDF8, false, 0, animTimeSec, true);
        } else if (playMode == PLAY_ROOM_SPLIT && remotePartner != null) {
            int diffMe = worldP1.highestFloor - remotePartner.highestFloor;
            boolean iLead = diffMe > 0 || (diffMe == 0 && worldP1.score >= remotePartner.score);
            renderer.renderLocalTower(canvas, towerRectP1, density, topSafeInset,
                    worldP1, p1Skin, particlesP1,
                    p1Name, 0xFF34D399, true, diffMe, animTimeSec, iLead);
            renderer.renderRemoteTower(canvas, towerRectP2, density, topSafeInset,
                    worldP1.tower, remotePartner, particlesP2,
                    0xFFF472B6, -diffMe, animTimeSec, !iLead);

            uiPaint.setStyle(Paint.Style.FILL);
            uiPaint.setColor(0xFF0F172A);
            canvas.drawRect(towerRectP1.right, 0f, towerRectP2.left, towerRectP1.bottom, uiPaint);

            drawCenterMatchPill(canvas);
        } else if (playMode == PLAY_COUCH_SPLIT && worldP2 != null) {
            int diffP1 = worldP1.highestFloor - worldP2.highestFloor;
            renderer.renderLocalTower(canvas, towerRectP1, density, topSafeInset,
                    worldP1, p1Skin, particlesP1,
                    p1Name, 0xFF34D399, true, diffP1, animTimeSec, diffP1 >= 0);
            renderer.renderLocalTower(canvas, towerRectP2, density, topSafeInset,
                    worldP2, p2Skin, particlesP2,
                    p2Name, 0xFFF472B6, true, -diffP1, animTimeSec, diffP1 < 0);
        }

        drawControls(canvas);
        drawUtilityButtons(canvas);

        if (countdownSec > 0f) {
            drawCountdownOverlay(canvas);
        }
    }

    private void drawCenterMatchPill(Canvas canvas) {
        float cx = getWidth() * 0.5f;
        float cy = topSafeInset + TowerRenderer.computeHudBarHeight(true, density) + 15f * density;
        String label;
        if (matchMode == MatchMode.SCORE_BLITZ) {
            int rem = Math.max(0, matchMode.timeLimitSec - (int) worldP1.elapsedMatchSec);
            label = String.format("%02d:%02d • %d-%d", rem / 60, rem % 60, mySeriesWins, partnerSeriesWins);
        } else if (matchMode == MatchMode.RACE_100) {
            label = "100 KAT • " + mySeriesWins + "-" + partnerSeriesWins;
        } else {
            label = mySeriesWins + " - " + partnerSeriesWins;
        }

        uiText.setTextSize(12f * density);
        float w = Math.max(66f * density, uiText.measureText(label) + 20f * density);
        float halfH = 12f * density;
        tmpRect.set(cx - w * 0.5f, cy - halfH, cx + w * 0.5f, cy + halfH);

        uiPaint.setStyle(Paint.Style.FILL);
        uiPaint.setColor(0xEE0F172A);
        canvas.drawRoundRect(tmpRect, halfH, halfH, uiPaint);

        uiStroke.setColor(0xFFFDE047);
        uiStroke.setStrokeWidth(1.5f * density);
        canvas.drawRoundRect(tmpRect, halfH, halfH, uiStroke);

        uiText.setColor(0xFFFDE047);
        canvas.drawText(label, cx, cy + 4f * density, uiText);
    }

    private void drawControls(Canvas canvas) {
        boolean landscape = getWidth() > getHeight();
        if (!landscape || playMode == PLAY_COUCH_SPLIT) {
            uiPaint.setStyle(Paint.Style.FILL);
            uiPaint.setColor(0xFF0A0F1E);
            canvas.drawRect(0f, towerRectP1.bottom, getWidth(), getHeight(), uiPaint);
            uiPaint.setColor(0xFF1E293B);
            canvas.drawRect(0f, towerRectP1.bottom, getWidth(), towerRectP1.bottom + 2f * density, uiPaint);
        }

        int alpha = (landscape && playMode != PLAY_COUCH_SPLIT) ? 0x99 : 0xFF;

        drawActionPad(canvas, leftBtnRect, "◀", leftPressedVisual,
                applyAlpha(0xFF1E293B, alpha), applyAlpha(0xFF38BDF8, alpha), 0xFFFFFFFF);
        drawActionPad(canvas, rightBtnRect, "▶", rightPressedVisual,
                applyAlpha(0xFF1E293B, alpha), applyAlpha(0xFF38BDF8, alpha), 0xFFFFFFFF);
        drawActionPad(canvas, jumpBtnRect, playMode == PLAY_COUCH_SPLIT ? "▲" : "ZIPLA", jumpPressedVisual,
                applyAlpha(0xFF059669, alpha), applyAlpha(0xFF34D399, alpha), 0xFFFFFFFF);

        if (playMode == PLAY_COUCH_SPLIT) {
            drawActionPad(canvas, p2LeftRect, "◀", p2LeftPressedVisual,
                    0xFF1E293B, 0xFFF472B6, 0xFFFFFFFF);
            drawActionPad(canvas, p2RightRect, "▶", p2RightPressedVisual,
                    0xFF1E293B, 0xFFF472B6, 0xFFFFFFFF);
            drawActionPad(canvas, p2JumpRect, "▲", p2JumpPressedVisual,
                    0xFFDB2777, 0xFFF472B6, 0xFFFFFFFF);
        }
    }

    private void drawActionPad(Canvas canvas, RectF r, String label, boolean pressed,
                               int fillColor, int borderColor, int textColor) {
        float rad = Math.min(r.width(), r.height()) * 0.26f;
        uiPaint.setStyle(Paint.Style.FILL);
        uiPaint.setColor(pressed ? borderColor : fillColor);
        canvas.drawRoundRect(r, rad, rad, uiPaint);

        uiStroke.setColor(pressed ? 0xFFFFFFFF : borderColor);
        uiStroke.setStrokeWidth((pressed ? 2.8f : 2.0f) * density);
        canvas.drawRoundRect(r, rad, rad, uiStroke);

        float maxText = (label.length() > 2) ? 20f * density : 28f * density;
        float sz = Math.min(r.height() * 0.38f, maxText);
        uiText.setTextSize(sz);
        uiText.setColor(pressed ? 0xFF0F172A : textColor);
        canvas.drawText(label, r.centerX(), r.centerY() + sz * 0.35f, uiText);
    }

    private void drawUtilityButtons(Canvas canvas) {
        drawSmallIconBtn(canvas, rotateBtnRect, "⟳");
        drawSmallIconBtn(canvas, pauseBtnRect, "❚❚");
    }

    private void drawSmallIconBtn(Canvas canvas, RectF r, String icon) {
        float rad = 10f * density;
        uiPaint.setStyle(Paint.Style.FILL);
        uiPaint.setColor(0xAA0F172A);
        canvas.drawRoundRect(r, rad, rad, uiPaint);
        uiStroke.setColor(0x9994A3B8);
        uiStroke.setStrokeWidth(1.5f * density);
        canvas.drawRoundRect(r, rad, rad, uiStroke);
        float sz = 14f * density;
        uiText.setTextSize(sz);
        uiText.setColor(0xFFFFFFFF);
        canvas.drawText(icon, r.centerX(), r.centerY() + sz * 0.35f, uiText);
    }

    private void drawCountdownOverlay(Canvas canvas) {
        uiPaint.setStyle(Paint.Style.FILL);
        uiPaint.setColor(0x88070B17);
        canvas.drawRect(0f, 0f, getWidth(), towerRectP1.bottom, uiPaint);

        int num = Math.max(1, (int) Math.ceil(countdownSec));
        float frac = countdownSec - (float) Math.floor(countdownSec);
        float pop = 0.85f + frac * 0.42f;

        canvas.save();
        canvas.translate(getWidth() * 0.5f, towerRectP1.centerY());
        canvas.scale(pop, pop);

        float numSize = Math.min(getWidth() * 0.24f, 84f * density);
        uiText.setTextSize(numSize);
        uiText.setColor(0xFF000000);
        canvas.drawText(String.valueOf(num), 3f * density, numSize * 0.35f + 3f * density, uiText);
        uiText.setColor(0xFFFDE047);
        canvas.drawText(String.valueOf(num), 0f, numSize * 0.35f, uiText);

        uiText.setTextSize(18f * density);
        uiText.setColor(0xFFE2E8F0);
        canvas.drawText("HAZIRLAN!", 0f, numSize * 0.82f, uiText);
        canvas.restore();
    }

    private static int applyAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        int idx = event.getActionIndex();

        if (action == MotionEvent.ACTION_DOWN) {
            float tx = event.getX(idx);
            float ty = event.getY(idx);
            if (expandedContains(pauseBtnRect, tx, ty, 6f * density)) {
                if (callback != null) callback.onRequestPauseMenu();
                return true;
            }
            if (expandedContains(rotateBtnRect, tx, ty, 6f * density)) {
                if (callback != null) callback.onRequestOrientationToggle();
                return true;
            }
        }

        boolean prevJump1 = inputP1.jumpHeld;
        boolean prevJump2 = inputP2.jumpHeld;

        boolean p1L = false, p1R = false, p1J = false;
        boolean p2L = false, p2R = false, p2J = false;

        int pointerCount = event.getPointerCount();
        float touchPad = 12f * density;
        for (int i = 0; i < pointerCount; i++) {
            if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP
                    || action == MotionEvent.ACTION_CANCEL) && i == idx) {
                continue;
            }
            float x = event.getX(i);
            float y = event.getY(i);

            if (playMode == PLAY_COUCH_SPLIT) {
                if (checkDpad(x, y, dpadZoneRect, leftBtnRect, rightBtnRect, touchPad * 0.5f)) {
                    float mid = (leftBtnRect.right + rightBtnRect.left) * 0.5f;
                    if (x < mid) p1L = true;
                    else p1R = true;
                } else if (expandedContains(jumpBtnRect, x, y, touchPad * 0.7f)) {
                    p1J = true;
                }

                if (checkDpad(x, y, p2DpadRect, p2LeftRect, p2RightRect, touchPad * 0.5f)) {
                    float mid = (p2LeftRect.right + p2RightRect.left) * 0.5f;
                    if (x < mid) p2L = true;
                    else p2R = true;
                } else if (expandedContains(p2JumpRect, x, y, touchPad * 0.7f)) {
                    p2J = true;
                }
            } else {
                if (dpadZoneRect.contains(x, y)) {
                    float mid = (leftBtnRect.right + rightBtnRect.left) * 0.5f;
                    if (x < mid) p1L = true;
                    else p1R = true;
                } else if (expandedContains(jumpBtnRect, x, y, touchPad)) {
                    p1J = true;
                }
            }
        }

        inputP1.left = p1L;
        inputP1.right = p1R;
        inputP1.jumpHeld = p1J;
        if (p1J && !prevJump1) inputP1.jumpJustPressed = true;

        leftPressedVisual = p1L;
        rightPressedVisual = p1R;
        jumpPressedVisual = p1J;

        if (playMode == PLAY_COUCH_SPLIT) {
            inputP2.left = p2L;
            inputP2.right = p2R;
            inputP2.jumpHeld = p2J;
            if (p2J && !prevJump2) inputP2.jumpJustPressed = true;
            p2LeftPressedVisual = p2L;
            p2RightPressedVisual = p2R;
            p2JumpPressedVisual = p2J;
        }
        return true;
    }

    private static boolean checkDpad(float x, float y, RectF zone, RectF leftR, RectF rightR, float pad) {
        return zone.contains(x, y) || expandedContains(leftR, x, y, pad) || expandedContains(rightR, x, y, pad);
    }

    private static boolean expandedContains(RectF r, float x, float y, float pad) {
        return x >= r.left - pad && x <= r.right + pad && y >= r.top - pad && y <= r.bottom + pad;
    }
}
