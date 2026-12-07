/*
 * Copyright (c) 2026, ZeziZaZa
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.zezizaza.nmzthemes;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;

@ConfigGroup(NmzThemesConfig.GROUP)
public interface NmzThemesConfig extends Config
{
	String GROUP = "nmzthemes";
	String REGION_IDS_KEY = "regionIds";

	@ConfigSection(
		name = "Winter Wonderland",
		description = "Settings used by the Winter Wonderland theme",
		position = 3
	)
	String WINTER_SECTION = "winter";

	@ConfigSection(
		name = "Magical Meadow",
		description = "Settings used by the Magical Meadow theme",
		position = 4
	)
	String MEADOW_SECTION = "meadow";

	@ConfigItem(
		keyName = "theme",
		name = "Theme",
		description = "Which theme to show inside Nightmare Zone dreams. Visual only.",
		position = 0
	)
	default NmzTheme theme()
	{
		return NmzTheme.WINTER;
	}

	@ConfigItem(
		keyName = "recolorGround",
		name = "Recolor ground",
		description = "Turn the arena floor into snow or grass, to match the theme",
		position = 1
	)
	default boolean recolorGround()
	{
		return true;
	}

	@ConfigItem(
		keyName = "recolorObjects",
		name = "Recolor scenery",
		description = "Recolor walls, rocks and scenery to match the theme",
		position = 2
	)
	default boolean recolorObjects()
	{
		return true;
	}

	@ConfigItem(
		keyName = "candyCanes",
		name = "Candy cane torches",
		description = "Replace the wall torches with candy canes",
		position = 3,
		section = WINTER_SECTION
	)
	default boolean candyCanes()
	{
		return true;
	}

	@ConfigItem(
		keyName = "flameColor",
		name = "Cane flame color",
		description = "Color of the flames on the candy canes",
		position = 4,
		section = WINTER_SECTION
	)
	default FlameColor flameColor()
	{
		return FlameColor.RED_AND_WHITE;
	}

	@ConfigItem(
		keyName = "iceRocks",
		name = "Wintumber tree",
		description = "Replace the arena stalagmite with a wintumber tree",
		position = 5,
		section = WINTER_SECTION
	)
	default boolean iceRocks()
	{
		return true;
	}

	@ConfigItem(
		keyName = "snowAmount",
		name = "Falling snow",
		description = "How much snow falls in the dream",
		position = 6,
		section = WINTER_SECTION
	)
	default SnowAmount snowAmount()
	{
		return SnowAmount.MEDIUM;
	}

	@ConfigItem(
		keyName = "snowPiles",
		name = "Snow pile",
		description = "Snow slowly piles up on you while you stand still; after 6 hours you're buried."
			+ " Stepping off it bursts the pile. Needs falling snow on.",
		position = 7,
		section = WINTER_SECTION
	)
	default boolean snowPiles()
	{
		return true;
	}

	@ConfigItem(
		keyName = "presents",
		name = "Present piles",
		description = "Turn some of the arena rocks into snowy piles of presents",
		position = 8,
		section = WINTER_SECTION
	)
	default boolean presents()
	{
		return true;
	}

	@ConfigItem(
		keyName = "garlands",
		name = "Wall garlands",
		description = "Hang green garlands along the arena walls",
		position = 9,
		section = WINTER_SECTION
	)
	default boolean garlands()
	{
		return true;
	}

	@ConfigItem(
		keyName = "meadowTree",
		name = "Valley pine",
		description = "Replace the arena stalagmite with a pine from the Enchanted Valley",
		position = 0,
		section = MEADOW_SECTION
	)
	default boolean meadowTree()
	{
		return true;
	}

	@ConfigItem(
		keyName = "flowers",
		name = "Grass and flowers",
		description = "The valley's grass, mossy clumps and little flowers on the floor",
		position = 1,
		section = MEADOW_SECTION
	)
	default boolean flowers()
	{
		return true;
	}

	@ConfigItem(
		keyName = "waterPlants",
		name = "Lilies and bullrushes",
		description = "Waterlilies and bullrushes in the water, like the valley's pond",
		position = 2,
		section = MEADOW_SECTION
	)
	default boolean waterPlants()
	{
		return true;
	}

	@ConfigItem(
		keyName = "forestWalls",
		name = "Tree walls",
		description = "Replace the cave walls with the valley's wall of trees, with treetops above",
		position = 3,
		section = MEADOW_SECTION
	)
	default boolean forestWalls()
	{
		return true;
	}

	@ConfigItem(
		keyName = "petalAmount",
		name = "Falling petals",
		description = "How many flower petals drift down in the meadow",
		position = 4,
		section = MEADOW_SECTION
	)
	default SnowAmount petalAmount()
	{
		return SnowAmount.MEDIUM;
	}

	@ConfigItem(
		keyName = "fairyRings",
		name = "Fairy rings",
		description = "A fairy ring in front of each dream vial, as if you leave the meadow through it."
			+ " Decoration only: the vial still works as before.",
		position = 5,
		section = MEADOW_SECTION
	)
	default boolean fairyRings()
	{
		return true;
	}

	@ConfigItem(
		keyName = "waterfall",
		name = "Waterfall",
		description = "The Enchanted Valley's waterfall against the wall closest to the water.",
		position = 6,
		section = MEADOW_SECTION
	)
	default boolean waterfall()
	{
		return true;
	}

	@ConfigItem(
		keyName = REGION_IDS_KEY,
		name = "Arena region IDs",
		description = "Comma-separated region IDs where the theme applies."
			+ " Type ::nmzregion inside a dream to see the ID, or ::nmzhere to add it.",
		position = 20
	)
	default String regionIds()
	{
		// 9033 = the NMZ dream arena (checked in game with ::nmzregion).
		return "9033";
	}
}
