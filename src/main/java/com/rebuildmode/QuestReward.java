package com.rebuildmode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.gameval.ItemID;
import static net.runelite.api.Quest.*;

final class QuestReward
{
	// Direct quest rewards only. Buying access, mutually exclusive choices and
	// independently obtained upgrades need separate evidence.
	static final Map<Quest, List<Integer>> REWARDS = Map.ofEntries(
		Map.entry(THE_BLOOD_MOON_RISES, List.of(ItemID.SUNSPEAR, ItemID.HALLOWED_FLAIL)),
		Map.entry(A_TASTE_OF_HOPE, List.of(ItemID.IVANDIS_FLAIL)),
		Map.entry(SINS_OF_THE_FATHER, List.of(ItemID.BLISTERWOOD_FLAIL)),
		Map.entry(ANOTHER_SLICE_OF_HAM, List.of(ItemID.ANCIENT_GOBLIN_MACE)),
		Map.entry(BENEATH_CURSED_SANDS, List.of(ItemID.KERIS_PARTISAN)),
		Map.entry(CONTACT, List.of(ItemID.CONTACT_KERIS)),
		Map.entry(CREATURE_OF_FENKENSTRAIN, List.of(ItemID.RING_OF_CHAROS)),
		Map.entry(DEMON_SLAYER, List.of(ItemID.SILVERLIGHT)),
		Map.entry(FAIRYTALE_I__GROWING_PAINS, List.of(ItemID.FAIRY_ENCHANTED_SECATEURS)),
		Map.entry(LOST_CITY, List.of(ItemID.DRAMEN_STAFF)),
		Map.entry(LUNAR_DIPLOMACY, List.of(ItemID.LUNAR_MOONCLAN_LIMINAL_STAFF)),
		Map.entry(MERLINS_CRYSTAL, List.of(ItemID.EXCALIBUR)),
		Map.entry(NATURE_SPIRIT, List.of(ItemID.SILVER_SICKLE_BLESSED)),
		Map.entry(PRIEST_IN_PERIL, List.of(ItemID.DAGGER_WOLFBANE)),
		Map.entry(SHADOW_OF_THE_STORM, List.of(ItemID.DARKLIGHT)),
		Map.entry(THE_FREMENNIK_ISLES, List.of(ItemID.FRIS_KINGLY_HELM)),
		Map.entry(UNDERGROUND_PASS, List.of(ItemID.IBANSTAFF)));

	final Quest quest;
	final int id;

	private QuestReward(Quest quest, int id)
	{
		this.quest = quest;
		this.id = id;
	}

	static List<QuestReward> scan(Rebuild state, Function<Quest, QuestState> read)
	{
		List<QuestReward> results = new ArrayList<>();
		if (state.run > 0)
		{
			for (Quest quest : Quest.values())
			{
				List<Integer> rewards = REWARDS.get(quest);
				if (rewards != null && read.apply(quest) == QuestState.FINISHED)
				{
					for (int id : rewards)
					{
						if (!state.permissions.containsKey(id))
						{
							results.add(new QuestReward(quest, id));
						}
					}
				}
			}
		}
		return results;
	}

	void grant(Rebuild state)
	{
		if (!state.permissions.containsKey(id))
		{
			state.apply(Rebuild.Event.action(Rebuild.Kind.QUEST_REWARD, id, 0,
				Integer.toString(quest.getId()), quest.getName()));
		}
	}
}
