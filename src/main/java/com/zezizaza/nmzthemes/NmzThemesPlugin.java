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

import com.google.inject.Provides;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.DecorativeObject;
import net.runelite.api.GameObject;
import net.runelite.api.GameState;
import net.runelite.api.GroundObject;
import net.runelite.api.Model;
import net.runelite.api.Player;
import net.runelite.api.Renderable;
import net.runelite.api.Scene;
import net.runelite.api.SceneTileModel;
import net.runelite.api.SceneTilePaint;
import net.runelite.api.Tile;
import net.runelite.api.WallObject;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.CommandExecuted;
import net.runelite.api.events.GameObjectSpawned;
import net.runelite.api.events.PreMapLoad;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;

@Slf4j
@PluginDescriptor(
	name = "NMZ Themes",
	description = "Cosmetic themes for Nightmare Zone dreams, starting with a winter wonderland. Visual only.",
	tags = {"nmz", "nightmare zone", "theme", "winter", "christmas", "recolor", "snow"}
)
public class NmzThemesPlugin extends Plugin
{
	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private NmzThemesConfig config;

	@Inject
	private ConfigManager configManager;

	/**
	 * Original face colours of everything we changed, keyed by the colour array itself
	 * (models can share arrays, so keying on the Model could recolour an array twice).
	 */
	private final Map<int[], int[][]> originals = new IdentityHashMap<>();

	private volatile Set<Integer> regions = Collections.emptySet();
	private volatile boolean themeActive;

	@Provides
	NmzThemesConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(NmzThemesConfig.class);
	}

	@Override
	protected void startUp()
	{
		regions = parseRegions(config.regionIds());
		clientThread.invoke(this::reloadScene);
	}

	@Override
	protected void shutDown()
	{
		themeActive = false;
		clientThread.invoke(() ->
		{
			restoreModels();
			reloadScene();
		});
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!NmzThemesConfig.GROUP.equals(event.getGroup()))
		{
			return;
		}
		regions = parseRegions(config.regionIds());
		clientThread.invoke(() ->
		{
			restoreModels();
			reloadScene();
		});
	}

	@Subscribe
	public void onPreMapLoad(PreMapLoad event)
	{
		Scene scene = event.getScene();
		themeActive = config.theme() != NmzTheme.OFF && sceneTouchesRegions(scene);
		if (!themeActive)
		{
			// Leaving the dream: put shared models back so scenery elsewhere looks normal.
			restoreModels();
			return;
		}

		for (Tile[][] plane : scene.getTiles())
		{
			for (Tile[] row : plane)
			{
				for (Tile tile : row)
				{
					if (tile != null)
					{
						themeTile(tile);
					}
				}
			}
		}
	}

	@Subscribe
	public void onGameObjectSpawned(GameObjectSpawned event)
	{
		if (themeActive && config.recolorObjects())
		{
			themeRenderable(event.getGameObject().getRenderable(), false);
		}
	}

	@Subscribe
	public void onCommandExecuted(CommandExecuted event)
	{
		String cmd = event.getCommand();
		if (!"nmzregion".equalsIgnoreCase(cmd) && !"nmzhere".equalsIgnoreCase(cmd))
		{
			return;
		}

		int region = currentRegion();
		if (region < 0)
		{
			return;
		}

		if ("nmzregion".equalsIgnoreCase(cmd))
		{
			chat("Region " + region + (regions.contains(region) ? " (themed)" : " (not themed)")
				+ ", theme active: " + themeActive);
			return;
		}

		Set<Integer> updated = new HashSet<>(regions);
		if (updated.add(region))
		{
			StringBuilder sb = new StringBuilder();
			for (int r : updated)
			{
				sb.append(sb.length() == 0 ? "" : ",").append(r);
			}
			// Saving fires ConfigChanged, which reloads the scene with the theme.
			configManager.setConfiguration(NmzThemesConfig.GROUP, NmzThemesConfig.REGION_IDS_KEY, sb.toString());
		}
		chat("Region " + region + " added to NMZ Themes.");
	}

	private void themeTile(Tile tile)
	{
		if (config.recolorGround())
		{
			SceneTilePaint paint = tile.getSceneTilePaint();
			if (paint != null)
			{
				paint.setSwColor(WinterPalette.ground(paint.getSwColor()));
				paint.setSeColor(WinterPalette.ground(paint.getSeColor()));
				paint.setNwColor(WinterPalette.ground(paint.getNwColor()));
				paint.setNeColor(WinterPalette.ground(paint.getNeColor()));
			}

			SceneTileModel tileModel = tile.getSceneTileModel();
			if (tileModel != null)
			{
				groundColors(tileModel.getTriangleColorA());
				groundColors(tileModel.getTriangleColorB());
				groundColors(tileModel.getTriangleColorC());
			}
		}

		if (!config.recolorObjects())
		{
			return;
		}

		for (GameObject obj : tile.getGameObjects())
		{
			if (obj != null)
			{
				themeRenderable(obj.getRenderable(), true);
			}
		}

		WallObject wall = tile.getWallObject();
		if (wall != null)
		{
			themeRenderable(wall.getRenderable1(), true);
			themeRenderable(wall.getRenderable2(), true);
		}

		DecorativeObject deco = tile.getDecorativeObject();
		if (deco != null)
		{
			themeRenderable(deco.getRenderable(), true);
			themeRenderable(deco.getRenderable2(), true);
		}

		GroundObject ground = tile.getGroundObject();
		if (ground != null)
		{
			themeRenderable(ground.getRenderable(), true);
		}
	}

	private static void groundColors(int[] colors)
	{
		if (colors == null)
		{
			return;
		}
		for (int i = 0; i < colors.length; i++)
		{
			colors[i] = WinterPalette.ground(colors[i]);
		}
	}

	/**
	 * @param mapLoading true during PreMapLoad. Like the CG recolor plugin, only
	 *                   ready-made Models are touched then, never renderable.getModel().
	 */
	private void themeRenderable(Renderable renderable, boolean mapLoading)
	{
		if (renderable == null)
		{
			return;
		}
		Model model;
		if (renderable instanceof Model)
		{
			model = (Model) renderable;
		}
		else if (mapLoading)
		{
			return;
		}
		else
		{
			model = renderable.getModel();
		}
		if (model == null)
		{
			return;
		}

		int[] c1 = model.getFaceColors1();
		int[] c2 = model.getFaceColors2();
		int[] c3 = model.getFaceColors3();
		if (c1 == null || c2 == null || c3 == null)
		{
			return;
		}
		synchronized (originals)
		{
			recolorOnce(c1);
			recolorOnce(c2);
			recolorOnce(c3);
		}
	}

	/** Recolours an array unless we already did; keeps a copy to restore later. */
	private void recolorOnce(int[] colors)
	{
		if (originals.containsKey(colors))
		{
			return;
		}
		originals.put(colors, new int[][]{colors.clone()});
		for (int i = 0; i < colors.length; i++)
		{
			colors[i] = WinterPalette.object(colors[i]);
		}
	}

	private void restoreModels()
	{
		synchronized (originals)
		{
			for (Map.Entry<int[], int[][]> e : originals.entrySet())
			{
				int[] saved = e.getValue()[0];
				System.arraycopy(saved, 0, e.getKey(), 0, saved.length);
			}
			originals.clear();
		}
	}

	private boolean sceneTouchesRegions(Scene scene)
	{
		Set<Integer> wanted = regions;
		if (wanted.isEmpty())
		{
			return false;
		}

		if (scene.isInstance())
		{
			// Same decoding RuneLite uses in WorldPoint.fromLocalInstance.
			for (int[][] plane : scene.getInstanceTemplateChunks())
			{
				for (int[] row : plane)
				{
					for (int chunk : row)
					{
						if (chunk == -1)
						{
							continue;
						}
						int x = (chunk >> 14 & 0x3FF) * 8;
						int y = (chunk >> 3 & 0x7FF) * 8;
						if (wanted.contains((x >> 6) << 8 | (y >> 6)))
						{
							return true;
						}
					}
				}
			}
			return false;
		}

		int baseX = scene.getBaseX();
		int baseY = scene.getBaseY();
		for (int x = baseX; x < baseX + 104; x += 8)
		{
			for (int y = baseY; y < baseY + 104; y += 8)
			{
				if (wanted.contains((x >> 6) << 8 | (y >> 6)))
				{
					return true;
				}
			}
		}
		return false;
	}

	private int currentRegion()
	{
		Player player = client.getLocalPlayer();
		if (player == null)
		{
			return -1;
		}
		return WorldPoint.fromLocalInstance(client, player.getLocalLocation()).getRegionID();
	}

	private void reloadScene()
	{
		if (client.getGameState() == GameState.LOGGED_IN)
		{
			client.setGameState(GameState.LOADING);
		}
	}

	private void chat(String message)
	{
		client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "[NMZ Themes] " + message, null);
	}

	private static Set<Integer> parseRegions(String text)
	{
		Set<Integer> out = new HashSet<>();
		if (text == null)
		{
			return out;
		}
		for (String part : text.split(","))
		{
			try
			{
				out.add(Integer.parseInt(part.trim()));
			}
			catch (NumberFormatException ignored)
			{
				// skip blanks and typos
			}
		}
		return out;
	}
}
