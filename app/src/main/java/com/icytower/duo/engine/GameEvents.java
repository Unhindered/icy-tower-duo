package com.icytower.duo.engine;

/**
 * Callbacks emitted by IcyTowerWorld for sound effects, haptics, and particle FX.
 */
public interface GameEvents {
    void onJump(int powerTier, float x, float y, float vy);
    void onLand(int floorIndex, int floorsJumped, float x, float y);
    void onWallBounce(boolean leftWall, float x, float y, float bounceSpeed);
    void onComboProgress(int comboFloors, float x, float y);
    void onComboComplete(ComboNotice notice, int comboFloors, int pointsEarned);
    void onHurryUp(int speedLevel);
    void onThemeChanged(TowerTheme newTheme, int floorIndex);
    void onGameOver(int finalFloor, int finalScore, int bestCombo);

    GameEvents NONE = new GameEvents() {
        @Override public void onJump(int powerTier, float x, float y, float vy) {}
        @Override public void onLand(int floorIndex, int floorsJumped, float x, float y) {}
        @Override public void onWallBounce(boolean leftWall, float x, float y, float bounceSpeed) {}
        @Override public void onComboProgress(int comboFloors, float x, float y) {}
        @Override public void onComboComplete(ComboNotice notice, int comboFloors, int pointsEarned) {}
        @Override public void onHurryUp(int speedLevel) {}
        @Override public void onThemeChanged(TowerTheme newTheme, int floorIndex) {}
        @Override public void onGameOver(int finalFloor, int finalScore, int bestCombo) {}
    };
}
