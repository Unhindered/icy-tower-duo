package com.icytower.duo.engine;

/**
 * Exact 1-to-1 Icy Tower (v1.3 / v1.4) deterministic 60Hz physics simulation.
 *
 * Key authentic mechanics preserved:
 * - Horizontal velocity directly amplifies jump height (standing = 1 floor, max chained bounce = 5 floors).
 * - Full mid-air steering and direction reversal.
 * - Wall bouncing reverses direction and amplifies horizontal speed for huge 4-5 floor combo chains.
 * - Swept one-way floor collision (eliminates the pre-1.3 ghost-floor bug).
 * - Rejump support (hold jump to chain instantly on landing with preserved momentum).
 * - Exact combo rules: 2+ floor jumps within 3.0s, squared bonus points on >=4 floors & >=2 jumps.
 * - Exact Hurry-Up clock: activates at floor 5, speeds up every 30s, clock breaks at level 5.
 */
public final class IcyTowerWorld {
    public static final float DT = 1f / 60f;
    public static final float VIEWPORT_HEIGHT = 480f;

    // Character collision & visual box in logical tower units
    public static final float PLAYER_WIDTH = 28f;
    public static final float PLAYER_HEIGHT = 42f;
    public static final float FOOT_HALF_WIDTH = 13f;

    // 1-to-1 Icy Tower physics constants (per 60Hz tick)
    public static final float GRAVITY = 0.62f;
    public static final float GROUND_ACCEL = 0.60f;
    public static final float TURN_ACCEL = 1.24f;
    public static final float AIR_ACCEL = 0.38f;
    public static final float MAX_RUN_VX = 9.6f;
    public static final float MAX_WALL_VX = 13.6f;
    public static final float GROUND_FRICTION = 0.855f;
    public static final float OVERDRIVE_DRAG = 0.968f;
    public static final float AIR_DRAG = 0.994f;

    public static final float BASE_JUMP_VY = 11.4f;
    public static final float JUMP_SPEED_BONUS = 0.86f;
    public static final float WALL_BOUNCE_MULT = 1.23f;
    public static final float WALL_BOUNCE_MIN_VX = 1.8f;

    public static final float COMBO_DURATION = 3.0f;
    public static final float CLOCK_ROTATION_SEC = 30.0f;

    // Scroll speeds per tick for speed levels 0..5
    public static final float[] SCROLL_SPEEDS = {
            0.0f,   // Level 0 (before Floor 5)
            0.92f,  // Level 1 (0-30s)
            1.50f,  // Level 2 (30-60s)
            2.20f,  // Level 3 (60-90s)
            3.00f,  // Level 4 (90-120s)
            3.90f   // Level 5 (120s+, clock broken)
    };

    public final TowerGenerator tower;
    private GameEvents events;

    // Player kinematics
    public float playerX;
    public float playerY;
    public float vx;
    public float vy;
    public int facing = 1; // 1 = right, -1 = left
    public boolean onGround = true;
    public int currentFloor = 0;
    public int highestFloor = 0;
    public boolean spinning = false;
    public float spinAngle = 0f;
    public float spinSpeed = 0f;
    public float walkPhase = 0f;

    // Modern visual squash & stretch spring
    public float scaleX = 1f;
    public float scaleY = 1f;

    // Input polish
    public boolean rejumpEnabled = true;
    private int coyoteTicks = 0;
    private int jumpBufferTicks = 0;
    private boolean usedAirWallLift = false;
    private int wallBounceCooldown = 0;

    // Combo & scoring state
    public int comboFloors = 0;
    public int comboJumps = 0;
    public float comboTimer = 0f;
    public int totalComboPoints = 0;
    public int bestCombo = 0;
    public int score = 0;

    // Active combo award banner
    public String noticeLabel = "";
    public int noticeColor = 0xFF38BDF8;
    public int noticePoints = 0;
    public float noticeTimer = 0f;

    // Hurry-Up & Camera state
    public float cameraY = -24f;
    public int speedLevel = 0;
    public float clockElapsedSec = 0f;
    public float clockAngle = 0f; // 0..360
    public boolean clockBroken = false;
    public float hurryUpBannerTimer = 0f;
    public float screenShakeTimer = 0f;

    // Theme tracking
    public TowerTheme currentTheme = TowerTheme.STONE;

    // Match / life state
    public boolean alive = true;
    public boolean reachedGoal = false;
    public float elapsedMatchSec = 0f;
    public int targetFloor = 0;
    public int timeLimitSec = 0;
    public long tickCount = 0L;

    public IcyTowerWorld(long seed, GameEvents events) {
        this.tower = new TowerGenerator(seed);
        this.events = (events != null) ? events : GameEvents.NONE;
        resetState();
    }

    public void setEvents(GameEvents events) {
        this.events = (events != null) ? events : GameEvents.NONE;
    }

    public void configureMatchMode(MatchMode mode) {
        if (mode == null) {
            this.targetFloor = 0;
            this.timeLimitSec = 0;
        } else {
            this.targetFloor = mode.targetFloor;
            this.timeLimitSec = mode.timeLimitSec;
        }
    }

    private void resetState() {
        playerX = TowerGenerator.SHAFT_WIDTH * 0.5f - PLAYER_WIDTH * 0.5f;
        playerY = 0f;
        vx = 0f;
        vy = 0f;
        facing = 1;
        onGround = true;
        currentFloor = 0;
        highestFloor = 0;
        spinning = false;
        spinAngle = 0f;
        spinSpeed = 0f;
        walkPhase = 0f;
        scaleX = 1f;
        scaleY = 1f;
        coyoteTicks = 0;
        jumpBufferTicks = 0;
        usedAirWallLift = false;
        wallBounceCooldown = 0;

        comboFloors = 0;
        comboJumps = 0;
        comboTimer = 0f;
        totalComboPoints = 0;
        bestCombo = 0;
        score = 0;

        noticeLabel = "";
        noticePoints = 0;
        noticeTimer = 0f;

        cameraY = -24f;
        speedLevel = 0;
        clockElapsedSec = 0f;
        clockAngle = 0f;
        clockBroken = false;
        hurryUpBannerTimer = 0f;
        screenShakeTimer = 0f;

        currentTheme = TowerTheme.STONE;
        alive = true;
        reachedGoal = false;
        elapsedMatchSec = 0f;
        tickCount = 0L;
    }

    /**
     * Advances simulation by exactly 1 fixed tick (1/60s).
     */
    public void step(PlayerInput input) {
        if (!alive || reachedGoal) {
            updateTimersOnly();
            return;
        }

        tickCount++;
        elapsedMatchSec += DT;

        if (timeLimitSec > 0 && elapsedMatchSec >= timeLimitSec) {
            completeCombo();
            reachedGoal = true;
            return;
        }

        // Decay helper timers
        if (wallBounceCooldown > 0) wallBounceCooldown--;
        if (noticeTimer > 0f) noticeTimer = Math.max(0f, noticeTimer - DT);
        if (hurryUpBannerTimer > 0f) hurryUpBannerTimer = Math.max(0f, hurryUpBannerTimer - DT);
        if (screenShakeTimer > 0f) screenShakeTimer = Math.max(0f, screenShakeTimer - DT);

        // Relax squash & stretch smoothly back to (1, 1)
        scaleX += (1f - scaleX) * 0.20f;
        scaleY += (1f - scaleY) * 0.20f;

        // 1. Horizontal movement (ground vs mid-air)
        int moveDir = 0;
        if (input.left && !input.right) moveDir = -1;
        else if (input.right && !input.left) moveDir = 1;

        if (moveDir != 0) {
            facing = moveDir;
            if (onGround) {
                boolean reversing = (vx != 0f) && (Math.signum(vx) != moveDir);
                if (reversing) {
                    vx += moveDir * TURN_ACCEL;
                } else if (Math.abs(vx) < MAX_RUN_VX) {
                    vx += moveDir * GROUND_ACCEL;
                    if (Math.abs(vx) > MAX_RUN_VX) {
                        vx = moveDir * MAX_RUN_VX;
                    }
                } else {
                    // Preserve wall-bounce overdrive momentum while running in same direction
                    vx *= OVERDRIVE_DRAG;
                }
            } else {
                // Full mid-air control (core Icy Tower mechanic!)
                boolean reversing = (vx != 0f) && (Math.signum(vx) != moveDir);
                float accel = reversing ? AIR_ACCEL * 1.25f : AIR_ACCEL;
                if (reversing || Math.abs(vx) < MAX_RUN_VX) {
                    vx += moveDir * accel;
                    if (!reversing && Math.abs(vx) > MAX_RUN_VX) {
                        vx = moveDir * MAX_RUN_VX;
                    }
                } else {
                    vx *= 0.996f;
                }
            }
        } else {
            if (onGround) {
                vx *= GROUND_FRICTION;
                if (Math.abs(vx) < 0.14f) vx = 0f;
            } else {
                vx *= AIR_DRAG;
                if (Math.abs(vx) < 0.08f) vx = 0f;
            }
        }

        // Clamp horizontal speed to absolute max wall-bounce speed
        if (vx > MAX_WALL_VX) vx = MAX_WALL_VX;
        if (vx < -MAX_WALL_VX) vx = -MAX_WALL_VX;

        // 2. Jump buffering, coyote time & Rejump
        if (input.jumpJustPressed) {
            jumpBufferTicks = 5;
        } else if (jumpBufferTicks > 0) {
            jumpBufferTicks--;
        }

        if (onGround) {
            coyoteTicks = 4;
        } else if (coyoteTicks > 0) {
            coyoteTicks--;
        }

        boolean wantsJump = (jumpBufferTicks > 0) || (rejumpEnabled && input.jumpHeld && onGround);
        if (wantsJump && (onGround || coyoteTicks > 0)) {
            performJump();
        }

        // 3. Integrate horizontal position + Wall Bounce!
        playerX += vx;
        if (playerX <= 0f) {
            playerX = 0f;
            handleWallHit(true);
        } else if (playerX + PLAYER_WIDTH >= TowerGenerator.SHAFT_WIDTH) {
            playerX = TowerGenerator.SHAFT_WIDTH - PLAYER_WIDTH;
            handleWallHit(false);
        }

        // 4. Ground support check or vertical ballistic physics
        if (onGround) {
            FloorPlatform plat = tower.getFloor(currentFloor);
            if (!isHorizontallyOnPlatform(plat)) {
                onGround = false;
                // Keep small coyote grace when running off a ledge
            } else {
                playerY = plat.y;
                vy = 0f;
                if (Math.abs(vx) > 0.25f) {
                    walkPhase += Math.abs(vx) * 0.16f;
                }
            }
        }

        if (!onGround) {
            float prevY = playerY;
            vy -= GRAVITY;
            if (vy < -24f) vy = -24f; // terminal velocity
            float nextY = playerY + vy;

            if (spinning) {
                spinAngle = (spinAngle + spinSpeed) % 360f;
            }

            // Swept one-way floor collision (only while falling)
            boolean landed = false;
            if (vy <= 0f) {
                int topCandidate = (int) Math.floor((prevY + 0.5f) / TowerGenerator.FLOOR_SPACING);
                int bottomCandidate = Math.max(0, (int) Math.floor((nextY - 0.5f) / TowerGenerator.FLOOR_SPACING));
                for (int idx = topCandidate; idx >= bottomCandidate; idx--) {
                    FloorPlatform plat = tower.getFloor(idx);
                    if (prevY >= plat.y - 1.0f && nextY <= plat.y + 0.5f && isHorizontallyOnPlatform(plat)) {
                        playerY = plat.y;
                        vy = 0f;
                        onGround = true;
                        usedAirWallLift = false;
                        spinning = false;
                        spinAngle = 0f;
                        spinSpeed = 0f;
                        scaleX = 1.24f;
                        scaleY = 0.78f;
                        handleLanding(idx);
                        landed = true;
                        break;
                    }
                }
            }

            if (!landed) {
                playerY = nextY;
            }
        }

        // 5. Combo 3-second decay timer
        if (comboFloors > 0) {
            comboTimer -= DT;
            if (comboTimer <= 0f) {
                completeCombo();
            }
        }

        // 6. Camera scroll & Hurry-Up Clock (starts upon reaching Floor 5)
        updateCameraAndClock();

        // 7. Recompute exact Icy Tower score
        score = Math.max(0, currentFloor * 10) + totalComboPoints;

        // 8. Check race goal (e.g. 100-Floor Race)
        if (targetFloor > 0 && highestFloor >= targetFloor) {
            completeCombo();
            score = Math.max(0, currentFloor * 10) + totalComboPoints;
            reachedGoal = true;
            return;
        }

        // 9. Check falling below bottom edge of screen
        if (playerY + PLAYER_HEIGHT < cameraY - 10f) {
            alive = false;
            events.onGameOver(highestFloor, score, bestCombo);
        }
    }

    private void updateTimersOnly() {
        if (noticeTimer > 0f) noticeTimer = Math.max(0f, noticeTimer - DT);
        if (hurryUpBannerTimer > 0f) hurryUpBannerTimer = Math.max(0f, hurryUpBannerTimer - DT);
        if (screenShakeTimer > 0f) screenShakeTimer = Math.max(0f, screenShakeTimer - DT);
    }

    private void performJump() {
        float absVx = Math.abs(vx);
        vy = BASE_JUMP_VY + absVx * JUMP_SPEED_BONUS;
        onGround = false;
        coyoteTicks = 0;
        jumpBufferTicks = 0;
        usedAirWallLift = false;

        scaleX = 0.78f;
        scaleY = 1.28f;

        int powerTier;
        if (vy >= 20.0f) {
            powerTier = 3; // 4-5 floor mega jump!
        } else if (vy >= 16.4f) {
            powerTier = 2; // 3 floor power jump!
        } else if (vy >= 13.8f) {
            powerTier = 1; // 2 floor combo jump!
        } else {
            powerTier = 0; // 1 floor standing jump
        }

        if (powerTier >= 2) {
            spinning = true;
            float dir = (vx != 0f) ? Math.signum(vx) : facing;
            spinSpeed = dir * (14.5f + absVx * 1.1f);
        } else {
            spinning = false;
            spinAngle = 0f;
            spinSpeed = 0f;
        }

        events.onJump(powerTier, getPlayerCenterX(), playerY, vy);
    }

    private void handleWallHit(boolean leftWall) {
        boolean movingIntoWall = leftWall ? (vx < -WALL_BOUNCE_MIN_VX) : (vx > WALL_BOUNCE_MIN_VX);
        if (movingIntoWall && wallBounceCooldown == 0) {
            float bounceSpeed = Math.min(MAX_WALL_VX, Math.abs(vx) * WALL_BOUNCE_MULT);
            vx = leftWall ? bounceSpeed : -bounceSpeed;
            facing = leftWall ? 1 : -1;
            wallBounceCooldown = 6;

            // Classic Icy Tower wall-bounce snap + single air-bounce lift for fluid wall combos
            if (!onGround) {
                if (!usedAirWallLift && vy > -8.5f) {
                    vy = Math.min(21.5f, Math.max(vy + 2.6f, 6.8f));
                    usedAirWallLift = true;
                }
                spinning = true;
                spinSpeed = facing * (17f + bounceSpeed * 1.15f);
            }

            scaleX = 0.72f;
            scaleY = 1.24f;
            events.onWallBounce(leftWall, leftWall ? 0f : TowerGenerator.SHAFT_WIDTH,
                    playerY + PLAYER_HEIGHT * 0.5f, bounceSpeed);
        } else {
            vx = 0f;
        }
    }

    private void handleLanding(int landedFloor) {
        int delta = landedFloor - currentFloor;
        currentFloor = landedFloor;
        if (landedFloor > highestFloor) {
            highestFloor = landedFloor;
        }

        // Theme milestone check
        TowerTheme newTheme = TowerTheme.forFloor(highestFloor);
        if (newTheme != currentTheme) {
            currentTheme = newTheme;
            events.onThemeChanged(newTheme, highestFloor);
        }

        // Activate auto-scroll once player reaches Floor 5
        if (speedLevel == 0 && highestFloor >= 5) {
            speedLevel = 1;
        }

        // Exact Icy Tower combo rules
        if (delta >= 2) {
            comboFloors += delta;
            comboJumps++;
            comboTimer = COMBO_DURATION;
            events.onComboProgress(comboFloors, getPlayerCenterX(), playerY);
        } else if (delta == 1 || delta < 0) {
            completeCombo();
        }
        // delta == 0 (landed back on same floor) preserves active combo while comboTimer > 0

        events.onLand(landedFloor, delta, getPlayerCenterX(), playerY);
    }

    private void completeCombo() {
        if (comboFloors >= 4 && comboJumps >= 2) {
            int points = comboFloors * comboFloors;
            totalComboPoints += points;
            if (comboFloors > bestCombo) {
                bestCombo = comboFloors;
            }
            ComboNotice notice = ComboNotice.forFloors(comboFloors);
            if (notice != null) {
                noticeLabel = notice.label;
                noticeColor = notice.color;
                noticePoints = points;
                noticeTimer = 2.2f;
                events.onComboComplete(notice, comboFloors, points);
            }
        }
        comboFloors = 0;
        comboJumps = 0;
        comboTimer = 0f;
    }

    private void updateCameraAndClock() {
        if (speedLevel > 0) {
            if (!clockBroken) {
                clockElapsedSec += DT;
                clockAngle = ((clockElapsedSec % CLOCK_ROTATION_SEC) / CLOCK_ROTATION_SEC) * 360f;
                int expectedLevel = 1 + (int) (clockElapsedSec / CLOCK_ROTATION_SEC);
                if (expectedLevel > speedLevel) {
                    speedLevel = Math.min(5, expectedLevel);
                    if (speedLevel >= 5) {
                        clockBroken = true;
                    }
                    hurryUpBannerTimer = 2.4f;
                    screenShakeTimer = 0.55f;
                    events.onHurryUp(speedLevel);
                }
            }
            cameraY += SCROLL_SPEEDS[speedLevel];
        }

        // Keep player smoothly framed when climbing rapidly above top 66% of viewport
        float highThreshold = cameraY + VIEWPORT_HEIGHT * 0.64f;
        if (playerY > highThreshold) {
            float targetCamY = playerY - VIEWPORT_HEIGHT * 0.64f;
            cameraY += (targetCamY - cameraY) * 0.24f;
        }
        // Hard ceiling clamp so high 5-floor jumps never leave viewport top
        float ceilingClamp = playerY + PLAYER_HEIGHT - VIEWPORT_HEIGHT * 0.92f;
        if (ceilingClamp > cameraY) {
            cameraY = ceilingClamp;
        }

        // Pre-generate floors well above camera
        int topNeededFloor = (int) ((cameraY + VIEWPORT_HEIGHT * 1.8f) / TowerGenerator.FLOOR_SPACING) + 12;
        tower.ensureUpTo(Math.max(30, topNeededFloor));
    }

    private boolean isHorizontallyOnPlatform(FloorPlatform plat) {
        float centerX = getPlayerCenterX();
        return (centerX + FOOT_HALF_WIDTH >= plat.x)
                && (centerX - FOOT_HALF_WIDTH <= plat.x + plat.width);
    }

    public float getPlayerCenterX() {
        return playerX + PLAYER_WIDTH * 0.5f;
    }

    /**
     * Computes official Icy Tower 1.4-inspired player rank from personal best floor & combo.
     */
    public static String computeRank(int bestFloor, int bestCombo) {
        if (bestFloor >= 1500 && bestCombo >= 650) return "*****";
        if (bestFloor >= 1000 && bestCombo >= 400) return "****";
        if (bestFloor >= 750 && bestCombo >= 300) return "***";
        if (bestFloor >= 600 && bestCombo >= 200) return "**";
        if (bestFloor >= 500 && bestCombo >= 120) return "*";
        if (bestFloor >= 400 && bestCombo >= 70) return "A";
        if (bestFloor >= 300 && bestCombo >= 35) return "B";
        if (bestFloor >= 200 && bestCombo >= 25) return "C";
        if (bestFloor >= 150 && bestCombo >= 15) return "D";
        if (bestFloor >= 100 && bestCombo >= 7) return "E";
        return "F";
    }
}
