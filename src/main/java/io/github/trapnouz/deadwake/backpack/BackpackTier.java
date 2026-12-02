package io.github.trapnouz.deadwake.backpack;

/**
 * How big a backpack is. Each tier is made from the one before it (the contents come along), up to
 * netherite, which also survives fire and lava.
 */
public enum BackpackTier {
	LEATHER("leather", 2),
	IRON("iron", 3),
	GOLD("gold", 4),
	DIAMOND("diamond", 5),
	NETHERITE("netherite", 6);

	private final String name;
	private final int rows;

	BackpackTier(String name, int rows) {
		this.name = name;
		this.rows = rows;
	}

	/** The id part: "leather" for deadwake:leather_backpack. */
	public String id() {
		return this.name;
	}

	/** Rows of nine slots, as in a chest. */
	public int rows() {
		return this.rows;
	}

	public int slots() {
		return this.rows * 9;
	}

	/** The tier with this ordinal, or null for anything else (no backpack). */
	public static BackpackTier byIndex(int index) {
		BackpackTier[] tiers = values();
		return index >= 0 && index < tiers.length ? tiers[index] : null;
	}
}
