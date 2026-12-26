package com.icytower.duo.engine;

/**
 * All 11 official Icy Tower floor themes (changing every 100 floors),
 * redesigned with vibrant modern HD color palettes and atmospheric accents.
 */
public enum TowerTheme {
    STONE(
            0, "Taş Kule",
            0xFF141B34, 0xFF232F56,
            0xFF334168, 0xFF1E2746,
            0xFF64748B, 0xFF94A3B8, 0xFF34D399, 0xFF0F172A,
            0xFF38BDF8, 0),
    FROZEN_STONE(
            100, "Buzlu Taş",
            0xFF0B2545, 0xFF1E4E79,
            0xFF2B6CB0, 0xFF153E6C,
            0xFF38BDF8, 0xFFE0F2FE, 0xFF7DD3FC, 0xFF0369A1,
            0xFFBAE6FD, 1),
    WOOD(
            200, "Ahşap Kule",
            0xFF2B1810, 0xFF542E1B,
            0xFF6B3A22, 0xFF3E2012,
            0xFFB45309, 0xFFF59E0B, 0xFFFDE68A, 0xFF78350F,
            0xFFFBBF24, 2),
    METAL(
            300, "Çelik Kule",
            0xFF0F172A, 0xFF1E293B,
            0xFF334155, 0xFF0F172A,
            0xFF64748B, 0xFFCBD5E1, 0xFF22D3EE, 0xFF1E293B,
            0xFF22D3EE, 3),
    POLLUTED_METAL(
            400, "Radyoaktif",
            0xFF091E16, 0xFF133A2A,
            0xFF1E4D3B, 0xFF0D281D,
            0xFF3F6212, 0xFF84CC16, 0xFFBEF264, 0xFF1A2E05,
            0xFFA3E635, 4),
    BONE(
            500, "Kemik Kule",
            0xFF240F24, 0xFF471B3E,
            0xFF58214A, 0xFF2E1028,
            0xFFD6D3D1, 0xFFFAF8F5, 0xFFF472B6, 0xFF78716C,
            0xFFE879F9, 5),
    VINE(
            600, "Sarmaşık",
            0xFF06251F, 0xFF0F4C3A,
            0xFF145C46, 0xFF0A3327,
            0xFF15803D, 0xFF4ADE80, 0xFFFDE047, 0xFF14532D,
            0xFF86EFAC, 6),
    PIXEL_BLOCKS(
            700, "Retro Bloklar",
            0xFF172554, 0xFF1D4ED8,
            0xFF2563EB, 0xFF1E3A8A,
            0xFFEA580C, 0xFFFB923C, 0xFFFDE047, 0xFF9A3412,
            0xFFFACC15, 7),
    CLOUDS(
            800, "Bulut Kule",
            0xFF3B1F6E, 0xFF7C3AED,
            0xFF6D28D9, 0xFF4C1D95,
            0xFFE2E8F0, 0xFFFFFFFF, 0xFFF9A8D4, 0xFF94A3B8,
            0xFFFCE7F3, 8),
    RAINBOWS(
            900, "Gökkuşağı",
            0xFF130F3A, 0xFF311068,
            0xFF43188A, 0xFF1E0B4B,
            0xFFEC4899, 0xFFFDE047, 0xFF38BDF8, 0xFF7E22CE,
            0xFFF472B6, 9),
    STARS(
            1000, "Yıldız Kule",
            0xFF050816, 0xFF11183D,
            0xFF1E2A5E, 0xFF0A0F29,
            0xFF6366F1, 0xFFE0E7FF, 0xFFFDE047, 0xFF312E81,
            0xFFFEF08A, 10);

    public final int minFloor;
    public final String titleTr;
    public final int bgTop;
    public final int bgBottom;
    public final int wallLight;
    public final int wallDark;
    public final int platBody;
    public final int platTop;
    public final int platAccent;
    public final int platShadow;
    public final int ambientColor;
    public final int styleId;

    TowerTheme(int minFloor, String titleTr,
               int bgTop, int bgBottom,
               int wallLight, int wallDark,
               int platBody, int platTop, int platAccent, int platShadow,
               int ambientColor, int styleId) {
        this.minFloor = minFloor;
        this.titleTr = titleTr;
        this.bgTop = bgTop;
        this.bgBottom = bgBottom;
        this.wallLight = wallLight;
        this.wallDark = wallDark;
        this.platBody = platBody;
        this.platTop = platTop;
        this.platAccent = platAccent;
        this.platShadow = platShadow;
        this.ambientColor = ambientColor;
        this.styleId = styleId;
    }

    public static TowerTheme forFloor(int floor) {
        if (floor < 0) return STONE;
        int bucket = Math.min(10, floor / 100);
        return values()[bucket];
    }
}
