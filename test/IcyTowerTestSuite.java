import com.icytower.duo.engine.*;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Pure-JVM verification suite testing exact 1-to-1 Icy Tower physics,
 * tower generation determinism, combo math, wall bounce, swept collision, and Hurry-Up clock.
 */
public final class IcyTowerTestSuite {

    private static int passed = 0;

    private static void assertTrue(String name, boolean cond) {
        if (!cond) {
            throw new AssertionError("FAILED: " + name);
        }
        passed++;
        System.out.println("  [PASS] " + name);
    }

    public static void main(String[] args) {
        System.out.println("=== Running Icy Tower Duo Physics & Engine Tests ===");

        testTowerDeterminismAndFloorWidths();
        testStandingJumpClearsExactlyOneFloor();
        testSpeedAmplifiesJumpUpToFiveFloorsMax();
        testWallBounceReversesAndBoostsVelocity();
        testSweptCollisionPreventsGhostFloorTunneling();
        testComboRulesAndSquaredPoints();
        testHurryUpClockAndSpeedLevels();
        testAllThemesAndRanks();

        System.out.println("=== ALL " + passed + " TESTS PASSED! ===");
    }

    private static void testTowerDeterminismAndFloorWidths() {
        TowerGenerator t1 = new TowerGenerator(987654321L);
        TowerGenerator t2 = new TowerGenerator(987654321L);
        t1.ensureUpTo(2100);
        t2.ensureUpTo(2100);

        for (int i = 0; i <= 2100; i++) {
            FloorPlatform p1 = t1.getFloor(i);
            FloorPlatform p2 = t2.getFloor(i);
            if (p1.x != p2.x || p1.width != p2.width || p1.segments != p2.segments) {
                throw new AssertionError("Determinism mismatch at floor " + i);
            }
        }
        assertTrue("Identical seed produces bit-identical 2100 floors for both players", true);
        assertTrue("Floor 0 is full-width (28 segments)", t1.getFloor(0).segments == 28);
        assertTrue("Floor 50 is full-width milestone", t1.getFloor(50).segments == 28 && t1.getFloor(50).milestone);
        assertTrue("Floor 100 is full-width milestone", t1.getFloor(100).segments == 28);
        assertTrue("Floor 1000 is full-width milestone", t1.getFloor(1000).segments == 28);
        assertTrue("Floor 1001 shrinks to 4 segments (v1.3/1.4 spec)", t1.getFloor(1001).segments == 4);
        assertTrue("Floor 1500 is full-width milestone", t1.getFloor(1500).segments == 28);
        assertTrue("Floor 1501 shrinks to 3 segments (v1.3/1.4 spec)", t1.getFloor(1501).segments == 3);
        assertTrue("Floor 2000 is full-width milestone", t1.getFloor(2000).segments == 28);
        assertTrue("Floor 2001 shrinks to 2 segments (v1.3/1.4 spec)", t1.getFloor(2001).segments == 2);
    }

    private static void testStandingJumpClearsExactlyOneFloor() {
        IcyTowerWorld w = new IcyTowerWorld(42L, GameEvents.NONE);
        w.rejumpEnabled = false;
        PlayerInput in = new PlayerInput();
        in.jumpJustPressed = true;
        in.jumpHeld = true;

        float peakY = 0f;
        for (int t = 0; t < 45; t++) {
            w.step(in);
            in.clearEdge();
            if (w.playerY > peakY) peakY = w.playerY;
        }
        assertTrue("Standing jump peak (" + peakY + ") clears Floor 1 (>= 75)", peakY >= 75f);
        assertTrue("Standing jump peak (" + peakY + ") cannot reach Floor 2 (< 150)", peakY < 150f);
    }

    private static void testSpeedAmplifiesJumpUpToFiveFloorsMax() {
        // Test max wall-bounce momentum jump peak height
        float maxVy = IcyTowerWorld.BASE_JUMP_VY + IcyTowerWorld.MAX_WALL_VX * IcyTowerWorld.JUMP_SPEED_BONUS;
        float theoreticalPeak = (maxVy * maxVy) / (2f * IcyTowerWorld.GRAVITY);
        assertTrue("Max chained bounce jump peak (" + theoreticalPeak + ") clears 5 floors (>= 375)",
                theoreticalPeak >= 375f);
        assertTrue("Max chained bounce jump peak (" + theoreticalPeak + ") capped below 6 floors (< 450)",
                theoreticalPeak < 450f);

        // Simulated sprint jump on floor 0
        IcyTowerWorld w = new IcyTowerWorld(77L, GameEvents.NONE);
        w.rejumpEnabled = false;
        w.playerX = 10f;
        PlayerInput in = new PlayerInput();
        in.right = true;
        for (int t = 0; t < 20; t++) w.step(in);
        float vxBeforeJump = w.vx;
        in.jumpJustPressed = true;
        in.jumpHeld = true;
        float peakY = 0f;
        for (int t = 0; t < 80; t++) {
            w.step(in);
            in.clearEdge();
            in.right = false;
            if (w.playerY > peakY) peakY = w.playerY;
            if (w.vy < 0f) break;
        }
        assertTrue("Sprinting (vx=" + vxBeforeJump + ") clears at least 3 floors (>= 225), got " + peakY,
                peakY >= 225f);
        assertTrue("High-speed jump triggers somersault spin", w.spinning);
    }

    private static void testWallBounceReversesAndBoostsVelocity() {
        AtomicBoolean bounced = new AtomicBoolean(false);
        IcyTowerWorld w = new IcyTowerWorld(123L, new GameEvents() {
            @Override public void onJump(int p, float x, float y, float vy) {}
            @Override public void onLand(int f, int d, float x, float y) {}
            @Override public void onWallBounce(boolean left, float x, float y, float spd) {
                if (!left && spd > 8f) bounced.set(true);
            }
            @Override public void onComboProgress(int c, float x, float y) {}
            @Override public void onComboComplete(ComboNotice n, int c, int pts) {}
            @Override public void onHurryUp(int s) {}
            @Override public void onThemeChanged(TowerTheme th, int f) {}
            @Override public void onGameOver(int f, int s, int bc) {}
        });
        w.playerX = TowerGenerator.SHAFT_WIDTH - IcyTowerWorld.PLAYER_WIDTH - 4f;
        w.playerY = 120f;
        w.onGround = false;
        w.vx = 9.0f;
        w.vy = 4.0f;

        PlayerInput in = new PlayerInput();
        w.step(in);

        assertTrue("Wall bounce event fired on right wall hit", bounced.get());
        assertTrue("Wall bounce reverses vx to negative and boosts magnitude (" + w.vx + ")",
                w.vx < -10.5f && Math.abs(w.vx) <= IcyTowerWorld.MAX_WALL_VX);
    }

    private static void testSweptCollisionPreventsGhostFloorTunneling() {
        IcyTowerWorld w = new IcyTowerWorld(555L, GameEvents.NONE);
        // Drop from just above Floor 50 (full width) at terminal fall speed vy = -24
        float floor50Y = 50 * TowerGenerator.FLOOR_SPACING;
        w.playerX = 200f;
        w.playerY = floor50Y + 10f;
        w.vy = -24f;
        w.onGround = false;
        w.cameraY = floor50Y - 200f;

        PlayerInput in = new PlayerInput();
        w.step(in);

        assertTrue("Swept collision catches terminal-velocity fall onto Floor 50 (no ghost floor bug)",
                w.onGround && w.currentFloor == 50 && Math.abs(w.playerY - floor50Y) < 0.01f);
    }

    private static void testComboRulesAndSquaredPoints() {
        AtomicInteger awardedPoints = new AtomicInteger(0);
        AtomicBoolean gotSweet = new AtomicBoolean(false);
        IcyTowerWorld w = new IcyTowerWorld(999L, new GameEvents() {
            @Override public void onJump(int p, float x, float y, float vy) {}
            @Override public void onLand(int f, int d, float x, float y) {}
            @Override public void onWallBounce(boolean l, float x, float y, float s) {}
            @Override public void onComboProgress(int c, float x, float y) {}
            @Override public void onComboComplete(ComboNotice n, int c, int pts) {
                awardedPoints.addAndGet(pts);
                if (n == ComboNotice.SWEET) gotSweet.set(true);
            }
            @Override public void onHurryUp(int s) {}
            @Override public void onThemeChanged(TowerTheme th, int f) {}
            @Override public void onGameOver(int f, int s, int bc) {}
        });

        // Simulate landing on Floor 50 (jump +3 from 47), then +4 to 54 -> 7-floor combo in 2 jumps -> wait 3s -> SWEET! (+49 pts)
        w.currentFloor = 47;
        w.highestFloor = 47;
        w.cameraY = 47 * 75f - 100f;

        // Land on Floor 50 (full width)
        w.playerX = 200f;
        w.playerY = 50 * 75f + 4f;
        w.vy = -8f;
        w.onGround = false;
        PlayerInput in = new PlayerInput();
        w.step(in);
        assertTrue("First +3 jump sets comboFloors=3, comboJumps=1", w.comboFloors == 3 && w.comboJumps == 1);

        // Land on Floor 54 (align directly over platform 54)
        FloorPlatform f54 = w.tower.getFloor(54);
        w.playerX = f54.x + f54.width * 0.5f - IcyTowerWorld.PLAYER_WIDTH * 0.5f;
        w.playerY = f54.y + 4f;
        w.vy = -8f;
        w.onGround = false;
        w.step(in);
        assertTrue("Second +4 jump sets comboFloors=7, comboJumps=2", w.comboFloors == 7 && w.comboJumps == 2);

        // Keep camera steady enough and wait 3.1 seconds so combo timer expires and pays out!
        w.speedLevel = 0;
        for (int t = 0; t < 190; t++) {
            w.step(in);
        }
        assertTrue("7-floor combo awards 7^2 = 49 bonus points", awardedPoints.get() == 49);
        assertTrue("7-floor combo triggers SWEET! notice", gotSweet.get());
        assertTrue("Total score equals floor*10 + comboPoints (" + w.score + ")", w.score == 54 * 10 + 49);

        // Verify exact official ComboNotice thresholds
        assertTrue("Combo 4 -> GOOD!", ComboNotice.forFloors(4) == ComboNotice.GOOD);
        assertTrue("Combo 15 -> GREAT!", ComboNotice.forFloors(15) == ComboNotice.GREAT);
        assertTrue("Combo 50 -> AMAZING!", ComboNotice.forFloors(50) == ComboNotice.AMAZING);
        assertTrue("Combo 70 -> EXTREME!", ComboNotice.forFloors(70) == ComboNotice.EXTREME);
        assertTrue("Combo 200 -> NO WAY!", ComboNotice.forFloors(200) == ComboNotice.NO_WAY);
    }

    private static void testHurryUpClockAndSpeedLevels() {
        AtomicInteger hurryCount = new AtomicInteger(0);
        IcyTowerWorld w = new IcyTowerWorld(321L, new GameEvents() {
            @Override public void onJump(int p, float x, float y, float vy) {}
            @Override public void onLand(int f, int d, float x, float y) {}
            @Override public void onWallBounce(boolean l, float x, float y, float s) {}
            @Override public void onComboProgress(int c, float x, float y) {}
            @Override public void onComboComplete(ComboNotice n, int c, int pts) {}
            @Override public void onHurryUp(int s) { hurryCount.incrementAndGet(); }
            @Override public void onThemeChanged(TowerTheme th, int f) {}
            @Override public void onGameOver(int f, int s, int bc) {}
        });

        assertTrue("Auto-scroll stays inactive (level 0) before Floor 5", w.speedLevel == 0);

        // Land on Floor 5
        FloorPlatform f5 = w.tower.getFloor(5);
        w.playerX = f5.x + f5.width * 0.5f - IcyTowerWorld.PLAYER_WIDTH * 0.5f;
        w.playerY = f5.y + 4f;
        w.vy = -8f;
        w.onGround = false;
        PlayerInput in = new PlayerInput();
        w.step(in);
        assertTrue("Reaching Floor 5 activates Speed Level 1", w.speedLevel == 1);

        // Advance 125 seconds while keeping player safely above camera
        for (int t = 0; t < 125 * 60; t++) {
            w.playerY = w.cameraY + 280f;
            w.onGround = true;
            w.currentFloor = (int) (w.playerY / 75f);
            w.step(in);
            // Force onGround high above so death doesn't trigger during clock test
            w.alive = true;
        }
        assertTrue("Clock fires 4 Hurry-Ups (Lv1->2->3->4->5)", hurryCount.get() == 4);
        assertTrue("Clock breaks at Speed Level 5", w.speedLevel == 5 && w.clockBroken);
    }

    private static void testAllThemesAndRanks() {
        assertTrue("Floor 0 theme is STONE", TowerTheme.forFloor(0) == TowerTheme.STONE);
        assertTrue("Floor 100 theme is FROZEN_STONE", TowerTheme.forFloor(100) == TowerTheme.FROZEN_STONE);
        assertTrue("Floor 900 theme is RAINBOWS", TowerTheme.forFloor(900) == TowerTheme.RAINBOWS);
        assertTrue("Floor 1200 theme is STARS", TowerTheme.forFloor(1200) == TowerTheme.STARS);
        assertTrue("Rank F for beginner", "F".equals(IcyTowerWorld.computeRank(20, 0)));
        assertTrue("Rank A for 400 floor / 70 combo", "A".equals(IcyTowerWorld.computeRank(400, 70)));
        assertTrue("Rank ***** for 1500 floor / 650 combo", "*****".equals(IcyTowerWorld.computeRank(1500, 650)));
    }
}
