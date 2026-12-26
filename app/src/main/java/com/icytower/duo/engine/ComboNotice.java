package com.icytower.duo.engine;

/**
 * Official Icy Tower 1.2–1.5 combo award tiers and notices.
 */
public enum ComboNotice {
    GOOD(4, "GOOD!", 0xFF38BDF8, 0),
    SWEET(7, "SWEET!", 0xFF34D399, 1),
    GREAT(15, "GREAT!", 0xFFA3E635, 2),
    SUPER(25, "SUPER!", 0xFFFACC15, 3),
    WOW(35, "WOW!", 0xFFFB923C, 4),
    AMAZING(50, "AMAZING!", 0xFFF472B6, 5),
    EXTREME(70, "EXTREME!", 0xFFEF4444, 6),
    FANTASTIC(100, "FANTASTIC!", 0xFFC084FC, 7),
    SPLENDID(140, "SPLENDID!", 0xFF22D3EE, 8),
    NO_WAY(200, "NO WAY!", 0xFFFDE047, 9);

    public final int minFloors;
    public final String label;
    public final int color;
    public final int tier;

    ComboNotice(int minFloors, String label, int color, int tier) {
        this.minFloors = minFloors;
        this.label = label;
        this.color = color;
        this.tier = tier;
    }

    public static ComboNotice forFloors(int comboFloors) {
        if (comboFloors < 4) return null;
        ComboNotice[] all = values();
        ComboNotice result = GOOD;
        for (ComboNotice n : all) {
            if (comboFloors >= n.minFloors) {
                result = n;
            }
        }
        return result;
    }
}
