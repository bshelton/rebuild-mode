package com.rebuildmode;

import java.util.List;
import static net.runelite.api.gameval.ItemID.*;

enum Chest
{
	BARROWS(-1, "Barrows", "Barrows", List.of(
		BARROWS_AHRIM_HEAD, BARROWS_AHRIM_BODY, BARROWS_AHRIM_LEGS, BARROWS_AHRIM_WEAPON,
		BARROWS_DHAROK_HEAD, BARROWS_DHAROK_BODY, BARROWS_DHAROK_LEGS, BARROWS_DHAROK_WEAPON,
		BARROWS_GUTHAN_HEAD, BARROWS_GUTHAN_BODY, BARROWS_GUTHAN_LEGS, BARROWS_GUTHAN_WEAPON,
		BARROWS_KARIL_HEAD, BARROWS_KARIL_BODY, BARROWS_KARIL_LEGS, BARROWS_KARIL_WEAPON,
		BARROWS_TORAG_HEAD, BARROWS_TORAG_BODY, BARROWS_TORAG_LEGS, BARROWS_TORAG_WEAPON,
		BARROWS_VERAC_HEAD, BARROWS_VERAC_BODY, BARROWS_VERAC_LEGS, BARROWS_VERAC_WEAPON)),
	MOONS(-2, "Moons of Peril", "Lunar Chest", List.of(
		BLOOD_MOON_HELM, BLOOD_MOON_CHESTPLATE, BLOOD_MOON_TASSETS, DUAL_MACUAHUITL,
		FROST_MOON_HELM, FROST_MOON_CHESTPLATE, FROST_MOON_TASSETS, FROSTMOON_SPEAR,
		ECLIPSE_MOON_HELM, ECLIPSE_MOON_CHESTPLATE, ECLIPSE_MOON_TASSETS, ECLIPSE_ATLATL));

	// Negative journal keys never enter the equipment catalog or RuneLite APIs.
	// Reward positions are saved as bits in CHEST_GOAL. Append only.
	final int key;
	final String title;
	final String event;
	final List<Integer> rewards;

	Chest(int key, String title, String event, List<Integer> rewards)
	{
		this.key = key;
		this.title = title;
		this.event = event;
		this.rewards = rewards;
	}

	static Chest goal(int key)
	{
		return key == BARROWS.key ? BARROWS : key == MOONS.key ? MOONS : null;
	}

	static Chest source(String name)
	{
		return BARROWS.event.equals(name) ? BARROWS : MOONS.event.equals(name) ? MOONS : null;
	}

	static int sprite(int key, long choices)
	{
		Chest chest = goal(key);
		return chest == null ? key : chest.rewards.get(Long.numberOfTrailingZeros(choices));
	}

	boolean selected(long mask, int id)
	{
		int index = rewards.indexOf(id);
		return index >= 0 && (mask & (1L << index)) != 0;
	}

	void start(Rebuild state, long mask)
	{
		state.apply(Rebuild.Event.action(Rebuild.Kind.CHEST_GOAL, key, mask, "", title));
		state.apply(Rebuild.Event.action(Rebuild.Kind.GRIND, key, 0, "", title));
	}
}
