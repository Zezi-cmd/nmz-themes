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
import java.util.ArrayList;
import java.util.Arrays;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Random;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import javax.inject.Inject;
import javax.inject.Named;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.AnimationController;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.DecorativeObject;
import net.runelite.api.GameObject;
import net.runelite.api.GameState;
import net.runelite.api.GroundObject;
import net.runelite.api.ItemComposition;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.Model;
import net.runelite.api.ModelData;
import net.runelite.api.ObjectComposition;
import net.runelite.api.Player;
import net.runelite.api.Renderable;
import net.runelite.api.RuneLiteObject;
import net.runelite.api.Scene;
import net.runelite.api.SceneTileModel;
import net.runelite.api.SceneTilePaint;
import net.runelite.api.Tile;
import net.runelite.api.TileObject;
import net.runelite.api.WallObject;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.PostMenuSort;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.CommandExecuted;
import net.runelite.api.events.GameObjectSpawned;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.PreMapLoad;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.client.RuneLite;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.callback.RenderCallback;
import net.runelite.client.callback.RenderCallbackManager;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.outline.ModelOutlineRenderer;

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
	private OverlayManager overlayManager;

	@Inject
	private ModelOutlineRenderer modelOutlineRenderer;

	private SnowPileOverlay pileOverlay;
	private static final String SHAKE_OFF = "Shake off";

	@Inject
	private ClientThread clientThread;

	@Inject
	private NmzThemesConfig config;

	@Inject
	private ConfigManager configManager;

	@Inject
	private RenderCallbackManager renderCallbackManager;

	@Inject
	@Named("developerMode")
	private boolean developerMode;

	/** 117 HD's config group and its "Object lights" setting (from 117 HD's HdPluginConfig). */
	private static final String HD_GROUP = "hd";
	private static final String HD_OBJECT_LIGHTS = "objectLights";
	/**
	 * Our record of the player's own 117 HD value while it is paused. Kept in its own group so
	 * writing it doesn't fire this plugin's config handler, and saved so it is restored even if
	 * the client closes inside a dream.
	 */
	private static final String STATE_GROUP = "nmzthemesHdState";
	private static final String STATE_SAVED = "objectLights";
	private static final String UNSET = "__unset__";

	/** Wall torches in the arena that get swapped for candy canes. */
	private static final Set<Integer> TORCH_IDS = Set.of(ObjectID.CAVE_TORCH);

	/**
	 * Hidden objects: lava bubbles (731, 3609) and lava fire (732), so the frozen lava is still, and
	 * the blood scratch marks on the walls (655, 656, 657), which turned into purple smears.
	 */
	private static final Set<Integer> HIDE_IDS = Set.of(731, 732, 3609, 655, 656, 657);

	/**
	 * Lava bubbles and lava fire are also taken out of the scene at load: 117 HD gives the lava
	 * fire an orange light, which hiding alone doesn't remove (it glowed under the ice).
	 */
	private static final Set<Integer> LAVA_EFFECT_IDS = Set.of(731, 732, 3609);

	/** The scene being loaded, only while PreMapLoad runs. */
	private Scene loadingScene;

	@Inject
	private PluginManager pluginManager;

	private static final String HD_PLUGIN_NAME = "117 HD";

	/**
	 * True while loading a scene with 117 HD on. 117 HD tints the ice texture with the tile's color,
	 * so frozen lava gets the snow color then; the normal renderers use only its brightness, and a
	 * bright color washes the ice out white there.
	 */
	private boolean hdLoading;

	/**
	 * Objects swapped for a festive model, mapped to the fallback size (128 = 1 tile): the
	 * stalagmite becomes a wintumber tree, the arena rocks piles of presents. The rockslides along
	 * the walls keep their own models and are recolored like the walls.
	 */
	private static final Map<Integer, Integer> ICE_ROCKS = Map.of(
		12576, 128, 10782, 128, 10783, 128, 10784, 128, 10785, 128);

	/** Wintumber tree (object 19038, gub_wintumber_tree_standard): 4 models drawn together. */
	private static final int[] TREE_MODELS = {20491, 20492, 20493, 20494};
	/** The tree's sparkle animation (gub_tree_sparkle). */
	private static final int TREE_SPARKLE = 5058;
	/** Festive Present models from the 2022 Christmas event (objects 46467-46470). */
	private static final int[] PRESENT_MODELS = {43050, 43064, 43082, 43079};
	/** Different present piles; each rock gets one of these, picked by its position. */
	private static final int PILE_VARIANTS = 8;
	/** One rock in this many becomes presents. */
	private static final int PRESENT_ONE_IN = 3;
	/** Present tops in this share of a present's height, facing up, get snow. */
	private static final float PRESENT_SNOW_DEPTH = 0.2f;
	private static final int KIND_TREE = 0;
	private static final int KIND_PRESENTS = 1;

	/** The arena stalagmite, swapped for the wintumber tree. */
	private static final int STALAGMITE_ID = 12576;

	/**
	 * Rock spots found at map load: {localX, localY, plane, orientation, width, height}. Width and
	 * height come from the original rock, so the boulder covers the same space (power-ups spawn
	 * right next to these rocks and would end up inside a bigger boulder).
	 */
	private final List<RockSpot> rockSpots = new ArrayList<>();
	private final List<RuneLiteObject> iceRocks = new ArrayList<>();

	/**
	 * Objects no boulder may cover: the plinth (26267) and the potion on it (26276), plus the
	 * power-ups Zapper, Power surge, Recurrent damage and Ultimate force (26256, 26264-26266).
	 */
	/** The arena potion vial (nzone_arena_vial): gets a green crown and red glass, like the spectator potion. */
	private static final int VIAL_ID = 26276;

	/** How scenery is recolored: icy (with snow on top), vial (green crown), or snow bump (floor bits). */
	private static final int STYLE_NORMAL = 0;
	private static final int STYLE_VIAL = 1;
	private static final int STYLE_BUMP = 2;
	/** Meadow cave tops: the valley's cliff top color (same model, other recolor). */
	private static final int STYLE_CLIFF_TOP = 3;
	/** How much of the vial's height, from the top, is the crown. */
	private static final float VIAL_CROWN_SHARE = 0.3f;
	/** How much of the vial's height, from the bottom, is the base (kept as is). */
	private static final float VIAL_BASE_SHARE = 0.21f;
	private static final int VIAL_BASE = 0;
	private static final int VIAL_CROWN = 1;
	private static final int VIAL_BODY = 2;

	private static final Set<Integer> KEEP_CLEAR_IDS = Set.of(26267, 26276, 26256, 26264, 26265, 26266);
	/** Half a tile: boulders stop at the edge of a keep-clear object's tile, plus a small gap. */
	private static final int CLEARANCE = 64 + 8;
	/** A boulder squeezed narrower than this would look odd; the original rubble stays instead. */
	private static final int MIN_BOULDER_WIDTH = 48;
	/** Spots of keep-clear objects in this scene: {localX, localY}. */
	private final List<int[]> keepClear = new ArrayList<>();
	/** Dev counts: rocks swapped at map load vs. caught after the scene loaded. */
	private int rocksAtLoad;
	private int rocksAfterLoad;

	/** One arena rock and the ice boulder standing in for it. */
	private static final class RockSpot
	{
		final long hash;
		final int x;
		final int y;
		final int plane;
		final int orientation;
		final int width;
		final int height;
		final int model;
		RuneLiteObject boulder;
		/** Too close to a plinth, potion or power-up: no boulder, original rubble stays. */
		boolean blocked;

		RockSpot(long hash, int x, int y, int plane, int orientation, int width, int height, int model)
		{
			this.model = model;
			this.hash = hash;
			this.x = x;
			this.y = y;
			this.plane = plane;
			this.orientation = orientation;
			this.width = width;
			this.height = height;
		}
	}
	private final Map<Long, Model> boulderModels = new ConcurrentHashMap<>();

	/** The cave torch model (object 198). Its shape sets the canes' height, lean and mounting height. */
	private static final int TORCH_MODEL = 2257;
	/** Cane length as a share of the torch's height (the torch's own flame is part of its height). */
	private static final float CANE_SHARE_OF_TORCH = 0.75f;

	/** Extra quarter turns applied to every candy cane, to make the hook face the arena. */
	private static final int CANE_TURN = 2;

	/** How far past the torch's base the cane is pushed into the wall, so it looks mounted. */
	private static final int CANE_WALL_CLIP = 6;

	/**
	 * Cane shape measured from the torch model: length, lean (radians), base height above the floor
	 * and how far the torch's base sits from its tile point toward the wall.
	 */
	private float caneLength;
	private float caneLean;
	private float caneBase;
	private float caneWallDistance;
	/** Top of the hook in each facing's model: {x, y, z}. The flame goes there. */
	private float[][] caneApex;

	/** How flat a face must be to hold snow (1 = perfectly flat). */
	private static final float SNOW_FLATNESS = 0.6f;
	/** Only faces in the top part of a model get snow (0.6 = upper 60%). */
	private static final float SNOW_DEPTH = 0.6f;

	/** Lava floor textures, swapped for the ice texture. */
	private static final Set<Integer> LAVA_TEXTURES = Set.of(31, 40, 56, 57);
	private static final int ICE_TEXTURE = 91;
	/**
	 * 117 HD floor IDs: 30 is its snow overlay; 1 has no 117 HD rule as an overlay or an underlay,
	 * so the tile's own texture (the ice) shows. Checked in 117 HD's tile info (::117hd tileinfo).
	 */
	private static final short HD_SNOW_OVERLAY = 30;
	private static final short HD_PLAIN_ID = 1;

	/**
	 * Meadow: lava becomes still water (texture 1, no scrolling) and the floor grass. In 117 HD,
	 * overlay 29 is its grass rule and overlay 6 its water rule, both for all areas (tile_overrides.json).
	 */
	private static final int WATER_TEXTURE = 1;
	private static final short HD_GRASS_OVERLAY = 29;
	private static final short HD_WATER_OVERLAY = 6;

	/**
	 * The Enchanted Valley pine (objects 16264 and 16265, the medium and large pine): 2 models drawn
	 * together, one recolor, ambient 25, contrast 10.
	 */
	private static final int[] PINE_MODELS = {16293, 16294};
	private static final short PINE_RECOLOR_FROM = 14659;
	private static final short PINE_RECOLOR_TO = 9444;

	/** The valley pine is the large one (object 16265), drawn at 170% like the valley's. */
	private static final int PINE_SCALE = 170;
	private MeadowScenery meadowScenery;
	/** Dev: cave wall faces hidden at map load, to compare with the tree wall pieces placed. */
	private int facesHidden;
	/** The game's mark for floor it doesn't draw. */
	private static final int HIDDEN_FLOOR = 12345678;
	/** Dev: floor pieces under the walls filled with grass at map load. */
	private int floorFilled;

	/** Torch spots found at map load: {localX, localY, plane, quarterTurns, wallOffsetX, wallOffsetY}. */
	private final List<int[]> torchSpots = new ArrayList<>();
	private final List<RuneLiteObject> canes = new ArrayList<>();
	/** Candy cane models for each of the 4 facings. */
	private Model[] caneModels;

	/** Small torch flame from the Viking longhall (object 4192): model 2261 with the "fire" animation. */
	private static final int FLAME_MODEL = 2261;
	private static final int FIRE_ANIMATION = 475;
	/**
	 * Flame size, same as object 4192 uses (128 = full size). Height must stay 128: the fire animation
	 * moves the sparks by fixed amounts, so a shorter flame leaves the sparks floating above it.
	 */
	private static final int FLAME_WIDTH = 80;
	private static final int FLAME_HEIGHT = 128;
	/** How far down from the cane top the flame starts, so it touches the hook. */
	private static final int FLAME_DROP = 10;
	private final List<RuneLiteObject> flames = new ArrayList<>();
	private Snowfall snowfall;
	private SnowPiles snowPiles;
	private Garlands garlands;
	/** Set by reloadScene: the coming reload is the same dream, so snow piles are kept. */
	private boolean keepPiles;
	private Model flameModel;

	/**
	 * Hashes of the torches to hide. Kept until the next scene has fully loaded, so torches don't
	 * flash back while the dream is still on screen during the loading screen.
	 */
	private final Set<Long> hiddenObjects = ConcurrentHashMap.newKeySet();
	private final Set<Long> sceneHidden = ConcurrentHashMap.newKeySet();

	/** Dev: the arena scan is written once per session, the first time a themed dream loads. */
	private boolean scanned;

	/** Hides the real torches while the candy canes stand in for them. */
	private final RenderCallback hideTorches = new RenderCallback()
	{
		@Override
		public boolean drawObject(Scene scene, TileObject object)
		{
			return !hiddenObjects.contains(object.getHash());
		}
	};

	/**
	 * Original face colors of everything we changed, keyed by the color array itself
	 * (models can share arrays, so keying on the Model could recolor an array twice).
	 */
	private final Map<int[], int[][]> originals = new IdentityHashMap<>();

	private volatile Set<Integer> regions = Collections.emptySet();
	private volatile boolean themeActive;
	/** The theme of the loaded scene: OFF outside a themed dream. Set at map load. */
	private volatile NmzTheme activeTheme = NmzTheme.OFF;

	@Provides
	NmzThemesConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(NmzThemesConfig.class);
	}

	@Override
	protected void startUp()
	{
		regions = parseRegions(config.regionIds());
		snowfall = new Snowfall(client);
		snowPiles = new SnowPiles(client, this::roomAt, this::is117HdEnabled);
		garlands = new Garlands(client);
		meadowScenery = new MeadowScenery(client, hash ->
		{
			hiddenObjects.remove(hash);
			sceneHidden.remove(hash);
		});
		pileOverlay = new SnowPileOverlay(snowPiles, modelOutlineRenderer);
		overlayManager.add(pileOverlay);
		clientThread.invoke(this::restoreHdLights);
		renderCallbackManager.register(hideTorches);
		clientThread.invoke(this::reloadScene);
	}

	@Override
	protected void shutDown()
	{
		themeActive = false;
		overlayManager.remove(pileOverlay);
		renderCallbackManager.unregister(hideTorches);
		hiddenObjects.clear();
		clientThread.invoke(() ->
		{
			despawnCanes();
			snowfall.stop();
			snowPiles.clear();
			restoreHdLights();
			restoreModels();
			reloadScene();
		});
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOADING)
		{
			// Piles come back after a reload of the same dream (settings change), not elsewhere.
			if (keepPiles)
			{
				snowPiles.hide();
			}
			else
			{
				snowPiles.clear();
			}
			keepPiles = false;
		}
		if (event.getGameState() == GameState.LOGGED_IN)
		{
			if (!themeActive || !pilesOn())
			{
				snowPiles.clear();
			}
			// The new scene is on screen now, so only its own torches stay hidden.
			hiddenObjects.retainAll(sceneHidden);
			despawnCanes();
			if (themeActive && winter() && config.candyCanes())
			{
				spawnCanes();
			}
			if (themeActive)
			{
				rocksAfterLoad += catchMissedRocks();
				findKeepClear();
				spawnIceRocks();
				if (winter() && config.garlands())
				{
					garlands.spawn();
				}
				if (meadow())
				{
					meadowScenery.spawn(regions, WATER_TEXTURE, config.flowers(), config.waterPlants(),
						config.forestWalls(), config.fairyRings(), config.waterfall());
				}
				if (developerMode)
				{
					chat("Rocks: " + rocksAtLoad + " swapped at load, " + rocksAfterLoad + " caught after load");
					chat("Garlands: " + garlands.status());
					chat("Meadow: " + meadowScenery.status() + "; cave faces hidden " + facesHidden
						+ ", floor under walls filled " + floorFilled);
				}
			}
			if (themeActive && winter())
			{
				int flakes = snowfall.start(config.snowAmount().flakes());
				if (developerMode)
				{
					chat("Snow: " + flakes + " flakes started, " + snowfall.modelInfo());
				}
			}
			else if (themeActive && meadow())
			{
				int petals = snowfall.startPetals(config.petalAmount().flakes());
				if (developerMode)
				{
					chat("Petals: " + petals + " falling, " + Petals.info());
				}
			}
			else
			{
				snowfall.stop();
			}
			if (developerMode && themeActive && !scanned)
			{
				scanned = true;
				scanScene();
			}
		}
	}

	/** A walk click on your own tile or the pile bursts the snow pile at once. */
	@Subscribe
	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		if (!themeActive || !pilesOn() || event.getMenuAction() != MenuAction.WALK)
		{
			return;
		}
		Tile target = client.getTopLevelWorldView().getSelectedSceneTile();
		snowPiles.walkClicked(target == null ? null : target.getLocalLocation());
	}

	/** Hovering the snow pile adds "Shake off" on top of the menu (left click), handled locally only. */
	@Subscribe
	public void onMenuEntryAdded(MenuEntryAdded event)
	{
		if (!themeActive || !pilesOn() || event.getType() != MenuAction.WALK.getId()
			|| snowPiles.hovered() == null)
		{
			return;
		}
		client.getMenu().createMenuEntry(-1)
			.setOption(SHAKE_OFF)
			.setTarget("<col=ffffff>Snow pile")
			.setType(MenuAction.RUNELITE)
			.onClick(e -> snowPiles.shakeOff());
	}

	/**
	 * Entries added after "Walk here" land above "Shake off"; move it back to the top, so a left
	 * click on the pile only shakes it off and you stay on your tile.
	 */
	@Subscribe
	public void onPostMenuSort(PostMenuSort event)
	{
		if (!themeActive || client.isMenuOpen())
		{
			return;
		}
		MenuEntry[] entries = client.getMenu().getMenuEntries();
		for (int i = 0; i < entries.length - 1; i++)
		{
			if (entries[i].getType() == MenuAction.RUNELITE && SHAKE_OFF.equals(entries[i].getOption()))
			{
				MenuEntry shake = entries[i];
				System.arraycopy(entries, i + 1, entries, i, entries.length - 1 - i);
				entries[entries.length - 1] = shake;
				client.getMenu().setMenuEntries(entries);
				return;
			}
		}
	}

	@Subscribe
	public void onClientTick(ClientTick event)
	{
		if (themeActive && pilesOn())
		{
			snowPiles.checkMoving();
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (themeActive && pilesOn())
		{
			snowPiles.update();
		}
	}

	private boolean pilesOn()
	{
		return winter() && config.snowPiles() && config.snowAmount() != SnowAmount.OFF;
	}

	private boolean winter()
	{
		return activeTheme == NmzTheme.WINTER;
	}

	private boolean meadow()
	{
		return activeTheme == NmzTheme.MEADOW;
	}

	/** How wide a snow pile centered here may be without reaching a plinth, potion or power-up. */
	private int roomAt(int x, int y)
	{
		int allowed = Integer.MAX_VALUE;
		synchronized (keepClear)
		{
			for (int[] k : keepClear)
			{
				int dist = Math.max(Math.abs(x - k[0]), Math.abs(y - k[1]));
				allowed = Math.min(allowed, 2 * (dist - CLEARANCE));
			}
		}
		return allowed;
	}

	/** 117 HD turned on or off: reload so frozen lava gets the right colors for it. */
	@Subscribe
	public void onPluginChanged(PluginChanged event)
	{
		if (HD_PLUGIN_NAME.equals(event.getPlugin().getName()) && themeActive)
		{
			clientThread.invoke(this::reloadScene);
		}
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
			flameModel = null;
			caneModels = null;
			restoreModels();
			reloadScene();
		});
	}

	@Subscribe
	public void onPreMapLoad(PreMapLoad event)
	{
		Scene scene = event.getScene();
		themeActive = config.theme() != NmzTheme.OFF && sceneTouchesRegions(scene);
		activeTheme = themeActive ? config.theme() : NmzTheme.OFF;
		synchronized (torchSpots)
		{
			torchSpots.clear();
		}
		synchronized (rockSpots)
		{
			rockSpots.clear();
		}
		synchronized (keepClear)
		{
			keepClear.clear();
		}
		rocksAtLoad = 0;
		rocksAfterLoad = 0;
		facesHidden = 0;
		floorFilled = 0;
		sceneHidden.clear();
		if (!themeActive)
		{
			// Leaving the dream: put shared models back so scenery elsewhere looks normal.
			restoreModels();
			hiddenObjects.retainAll(sceneHidden);
			return;
		}

		loadingScene = scene;
		hdLoading = is117HdEnabled();
		try
		{
			for (Tile[][] plane : scene.getExtendedTiles())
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
			if (meadow() && config.recolorGround() && config.forestWalls())
			{
				// After the whole floor is recolored, so the fill can copy its finished color.
				fillUnderWalls(scene);
			}
		}
		finally
		{
			loadingScene = null;
		}
		if (config.recolorGround())
		{
			setHdFloorIds(scene, meadow());
		}
		// The GPU asks which objects to draw while it uploads the new scene, right after this, and
		// keeps that answer. Hashes the new scene doesn't hide must be gone by then: an object has
		// the same hash after a reload, so a stale one (cave walls hidden for the meadow's tree
		// walls) would leave it out of the next scene for good.
		hiddenObjects.retainAll(sceneHidden);
	}

	/**
	 * 117 HD picks each floor tile's look from the tile's overlay ID (19 = lava, 30 = snow), not
	 * from its colors or texture. Lava tiles (now ice) get IDs 117 HD has no look for, so it uses
	 * the ice texture; plain floor tiles get the snow ID. The normal renderers don't use these IDs
	 * after loading, and the scene is rebuilt on every load, so nothing needs putting back.
	 */
	private static void setHdFloorIds(Scene scene, boolean meadow)
	{
		int lavaTexture = meadow ? WATER_TEXTURE : ICE_TEXTURE;
		short floorOverlay = meadow ? HD_GRASS_OVERLAY : HD_SNOW_OVERLAY;
		Tile[][][] tiles = scene.getExtendedTiles();
		short[][][] overlays = scene.getOverlayIds();
		short[][][] underlays = scene.getUnderlayIds();
		if (overlays == null || underlays == null)
		{
			return;
		}
		for (int z = 0; z < tiles.length; z++)
		{
			for (int x = 0; x < tiles[z].length; x++)
			{
				for (int y = 0; y < tiles[z][x].length; y++)
				{
					Tile tile = tiles[z][x][y];
					if (tile == null)
					{
						continue;
					}
					int level = tile.getRenderLevel();
					if (level < 0 || level >= overlays.length || x >= overlays[level].length
						|| y >= overlays[level][x].length)
					{
						continue;
					}
					if (hasTexture(tile, lavaTexture))
					{
						if (meadow)
						{
							// Former lava: 117 HD's own water.
							overlays[level][x][y] = HD_WATER_OVERLAY;
							continue;
						}
						// Both IDs: with no overlay rule, 117 HD falls back to the underlay's rule
						// (dirt, shown as gravel on whole tiles), which would hide the ice.
						overlays[level][x][y] = HD_PLAIN_ID;
						underlays[level][x][y] = HD_PLAIN_ID;
					}
					else if (overlays[level][x][y] == 0 && underlays[level][x][y] != 0)
					{
						overlays[level][x][y] = floorOverlay;
					}
				}
			}
		}
	}

	/** True if the tile uses this texture (the ice or water that replaced the lava). */
	static boolean hasTexture(Tile tile, int texture)
	{
		SceneTilePaint paint = tile.getSceneTilePaint();
		if (paint != null && paint.getTexture() == texture)
		{
			return true;
		}
		SceneTileModel model = tile.getSceneTileModel();
		int[] textures = model == null ? null : model.getTriangleTextureId();
		if (textures != null)
		{
			for (int t : textures)
			{
				if (t == texture)
				{
					return true;
				}
			}
		}
		return false;
	}

	@Subscribe
	public void onGameObjectSpawned(GameObjectSpawned event)
	{
		if (!themeActive)
		{
			return;
		}
		GameObject obj = event.getGameObject();
		if (meadow() && config.fairyRings() && client.getGameState() == GameState.LOGGED_IN)
		{
			// The dream vials can appear after the meadow scenery was placed.
			String ring = meadowScenery.fairyRing(obj, obj.getPlane());
			if (ring != null && developerMode)
			{
				chat("Fairy ring: " + ring);
			}
		}
		if (KEEP_CLEAR_IDS.contains(obj.getId()))
		{
			keepClear(obj);
		}
		if (swaps(obj) && !sceneHidden.contains(obj.getHash())
			&& client.getGameState() == GameState.LOGGED_IN)
		{
			// A rock that showed up after loading: swap it right away.
			spawnBoulder(addRock(obj));
			rocksAfterLoad++;
			if (config.recolorObjects())
			{
				themeRenderable(obj.getRenderable(), false);
			}
			return;
		}
		if (config.recolorObjects())
		{
			themeRenderable(obj.getRenderable(), false, styleOf(obj.getId()));
		}
	}


	/**
	 * Dev: logs each NPC that spawns in a themed dream, with the models its definition lists and the
	 * size of the model the game actually draws, to track down a boss drawn as the wrong model (a cow).
	 */
	@Subscribe
	public void onNpcSpawned(NpcSpawned event)
	{
		if (developerMode && themeActive)
		{
			NPC npc = event.getNpc();
			clientThread.invokeLater(() -> chat("NPC spawned: " + describeNpc(npc)));
		}
	}

	private String describeNpc(NPC npc)
	{
		NPCComposition def = npc.getTransformedComposition();
		Model model = npc.getModel();
		return npc.getId() + " " + npc.getName() + ", definition models "
			+ (def == null ? "?" : Arrays.toString(def.getModels())) + ", drawn model "
			+ (model == null ? "none" : model.getVerticesCount() + " vertices, " + model.getFaceCount() + " faces");
	}

	@Subscribe
	public void onCommandExecuted(CommandExecuted event)
	{
		String cmd = event.getCommand();
		if (developerMode && "nmznpcs".equalsIgnoreCase(cmd))
		{
			for (NPC npc : client.getTopLevelWorldView().npcs())
			{
				chat("NPC now: " + describeNpc(npc));
			}
			return;
		}
		if (developerMode && "nmzscan".equalsIgnoreCase(cmd))
		{
			scanScene();
			return;
		}
		if (developerMode && "nmzpiles".equalsIgnoreCase(cmd))
		{
			pilesCommand(event.getArguments());
			return;
		}
		if (developerMode && "nmzgarland".equalsIgnoreCase(cmd))
		{
			garlandCommand(event.getArguments());
			return;
		}
		if (developerMode && "nmzmeadow".equalsIgnoreCase(cmd))
		{
			meadowCommand(event.getArguments());
			return;
		}
		if (developerMode && "nmzsnow".equalsIgnoreCase(cmd))
		{
			// Run twice a few seconds apart: if the heights change, the flakes are falling.
			chat("Snow: " + snowfall.debug());
			return;
		}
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

	/**
	 * Dev: ::nmzmeadow (status), ::nmzmeadow grass|earth HUE SAT LIGHT (recolors and reloads),
	 * ::nmzmeadow top N (drops the wall treetops by N), ::nmzmeadow inset N (moves the tree walls in by N;
	 * 128 = 1 tile), ::nmzmeadow canopy ROWS RISE FLOOR (rows of canopy behind the wall, its height,
	 * rows of raised floor past it), ::nmzmeadow ringanim on|off (fairy ring animation),
	 * ::nmzmeadow fall N (waterfall height stretch), ::nmzmeadow fallshift N (slide it east),
	 * ::nmzmeadow cliff N (stone cliff and waterfall height).
	 */
	private void meadowCommand(String[] args)
	{
		if (args.length == 2 && "cliff".equalsIgnoreCase(args[0]))
		{
			try
			{
				meadowScenery.setCliffTop(Integer.parseInt(args[1]));
			}
			catch (NumberFormatException e)
			{
				chat("Usage: ::nmzmeadow cliff N (stone cliff and waterfall height, 240 = one wall)");
				return;
			}
			reloadScene();
			return;
		}
		if (args.length == 2 && "fallshift".equalsIgnoreCase(args[0]))
		{
			try
			{
				meadowScenery.setWaterfallShift(Integer.parseInt(args[1]));
			}
			catch (NumberFormatException e)
			{
				chat("Usage: ::nmzmeadow fallshift N (128 = 1 tile east, negative = west)");
				return;
			}
			reloadScene();
			return;
		}
		if (args.length == 2 && "fall".equalsIgnoreCase(args[0]))
		{
			try
			{
				meadowScenery.setWaterfallResize(Integer.parseInt(args[1]));
			}
			catch (NumberFormatException e)
			{
				chat("Usage: ::nmzmeadow fall N (128 = model height, 0 = meet the cliff top)");
				return;
			}
			reloadScene();
			return;
		}
		if (args.length == 2 && "ringanim".equalsIgnoreCase(args[0]))
		{
			meadowScenery.setRingAnimated("on".equalsIgnoreCase(args[1]));
			reloadScene();
			return;
		}
		if (args.length == 4 && "canopy".equalsIgnoreCase(args[0]))
		{
			try
			{
				meadowScenery.setCanopy(Integer.parseInt(args[1]), Integer.parseInt(args[2]),
					Integer.parseInt(args[3]));
			}
			catch (NumberFormatException e)
			{
				chat("Use ::nmzmeadow canopy ROWS RISE FLOOR");
				return;
			}
			reloadScene();
			return;
		}
		if (args.length == 2 && ("top".equalsIgnoreCase(args[0]) || "inset".equalsIgnoreCase(args[0])))
		{
			boolean top = "top".equalsIgnoreCase(args[0]);
			try
			{
				int n = Integer.parseInt(args[1]);
				if (top)
				{
					meadowScenery.setTopDrop(n);
				}
				else
				{
					meadowScenery.setWallInset(n);
				}
			}
			catch (NumberFormatException e)
			{
				chat("Use ::nmzmeadow top N or ::nmzmeadow inset N");
				return;
			}
			reloadScene();
			chat((top ? "Wall treetops dropped by " : "Tree walls moved in by ") + args[1]);
			return;
		}
		if (args.length > 3)
		{
			try
			{
				if (!MeadowPalette.tune(args[0].toLowerCase(), Integer.parseInt(args[1]),
					Integer.parseInt(args[2]), Integer.parseInt(args[3])))
				{
					throw new NumberFormatException();
				}
			}
			catch (NumberFormatException e)
			{
				chat("Use ::nmzmeadow or ::nmzmeadow grass|earth HUE(0-63) SAT(0-7) LIGHT(0-127)");
				return;
			}
			restoreModels();
			reloadScene();
		}
		chat("Meadow: " + MeadowPalette.status());
	}

	/** Dev: ::nmzgarland (status), ::nmzgarland drop N or inset N (rehangs them). */
	private void garlandCommand(String[] args)
	{
		if (args.length > 1)
		{
			try
			{
				garlands.tune(args[0].toLowerCase(), Integer.parseInt(args[1]));
			}
			catch (NumberFormatException e)
			{
				chat("Use ::nmzgarland, ::nmzgarland drop N or ::nmzgarland inset N");
				return;
			}
			if (themeActive && winter() && config.garlands())
			{
				garlands.spawn();
			}
		}
		chat("Garlands: " + garlands.status());
	}

	/** Dev: ::nmzpiles (status), ::nmzpiles light N (117 HD snow brightness), ::nmzpiles N (skip N minutes). */
	private void pilesCommand(String[] args)
	{
		String arg = args.length > 0 ? args[0].toLowerCase() : "";
		try
		{
			if ("light".equals(arg) && args.length > 1)
			{
				snowPiles.setHdLight(Integer.parseInt(args[1]));
			}
			else if ("slack".equals(arg) && args.length > 1)
			{
				snowPiles.setMoveSlack(Integer.parseInt(args[1]));
				chat("Pile bursts after moving " + args[1] + " (128 = 1 tile)");
				return;
			}
			else if (!arg.isEmpty())
			{
				snowPiles.fastForward(Long.parseLong(arg) * 60_000);
			}
		}
		catch (NumberFormatException e)
		{
			chat("Use ::nmzpiles, ::nmzpiles light N, ::nmzpiles slack N or ::nmzpiles N (minutes to skip)");
			return;
		}
		chat("Pile: " + snowPiles.status());
	}

	private void themeTile(Tile tile)
	{
		findSwaps(tile);

		if (config.recolorGround())
		{
			SceneTilePaint paint = tile.getSceneTilePaint();
			if (paint != null)
			{
				if (LAVA_TEXTURES.contains(paint.getTexture()))
				{
					if (hdLoading && winter())
					{
						paint.setSwColor(ground(paint.getSwColor()));
						paint.setSeColor(ground(paint.getSeColor()));
						paint.setNwColor(ground(paint.getNwColor()));
						paint.setNeColor(ground(paint.getNeColor()));
					}
					// Frozen lava (ice) or water, over the original shading (bright colors wash it out).
					paint.setTexture(lavaTexture());
				}
				else if (paint.getTexture() == -1)
				{
					paint.setSwColor(ground(paint.getSwColor()));
					paint.setSeColor(ground(paint.getSeColor()));
					paint.setNwColor(ground(paint.getNwColor()));
					paint.setNeColor(ground(paint.getNeColor()));
				}
			}

			SceneTileModel tileModel = tile.getSceneTileModel();
			if (tileModel != null)
			{
				int[] textures = tileModel.getTriangleTextureId();
				boolean hdIce = hdLoading && winter();
				groundColors(tileModel.getTriangleColorA(), textures, hdIce);
				groundColors(tileModel.getTriangleColorB(), textures, hdIce);
				groundColors(tileModel.getTriangleColorC(), textures, hdIce);
				if (textures != null)
				{
					for (int i = 0; i < textures.length; i++)
					{
						if (LAVA_TEXTURES.contains(textures[i]))
						{
							textures[i] = lavaTexture();
						}
					}
				}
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
				themeRenderable(obj.getRenderable(), true, styleOf(obj.getId()));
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
			// Small rocks and bits on the floor: gray-white bumps in the snow, hidden in the meadow.
			themeRenderable(ground.getRenderable(), true, STYLE_BUMP);
		}
	}

	private int styleOf(int id)
	{
		if (id == VIAL_ID)
		{
			return STYLE_VIAL;
		}
		return id == MeadowScenery.CAVE_TOP && meadow() ? STYLE_CLIFF_TOP : STYLE_NORMAL;
	}

	/**
	 * Floor under the cave walls that the game never draws (marked with the color 12345678): the cave
	 * walls covered it, the slimmer tree walls don't, so it showed as a black strip. Meadow fills it
	 * with the color of the floor right next to it, so it matches.
	 */
	private void fillUnderWalls(Scene scene)
	{
		for (Tile[][] plane : scene.getTiles())
		{
			for (Tile[] row : plane)
			{
				for (Tile tile : row)
				{
					if (tile != null && nearCaveFace(tile))
					{
						fillUnderWall(tile);
					}
				}
			}
		}
	}

	private void fillUnderWall(Tile tile)
	{
		SceneTilePaint paint = tile.getSceneTilePaint();
		SceneTileModel tileModel = tile.getSceneTileModel();
		boolean paintHidden = paint != null && paint.getNeColor() == HIDDEN_FLOOR;
		int[] ca = tileModel == null ? null : tileModel.getTriangleColorA();
		boolean modelHidden = false;
		for (int i = 0; ca != null && i < ca.length; i++)
		{
			modelHidden |= ca[i] == HIDDEN_FLOOR;
		}
		if (!paintHidden && !modelHidden)
		{
			return;
		}
		int color = floorColorNear(tile);
		if (paintHidden)
		{
			paint.setSwColor(color);
			paint.setSeColor(color);
			paint.setNwColor(color);
			paint.setNeColor(color);
			floorFilled++;
		}
		if (modelHidden)
		{
			int[] cb = tileModel.getTriangleColorB();
			int[] cc = tileModel.getTriangleColorC();
			for (int i = 0; i < ca.length; i++)
			{
				if (ca[i] == HIDDEN_FLOOR)
				{
					ca[i] = color;
					cb[i] = color;
					cc[i] = color;
					floorFilled++;
				}
			}
		}
	}

	/**
	 * A finished floor color next to this tile: a drawn, untextured triangle on the tile itself, or
	 * else the nearest drawn neighbor's floor. Falls back to plain meadow grass.
	 */
	private int floorColorNear(Tile tile)
	{
		int own = drawnColor(tile);
		if (own >= 0)
		{
			return own;
		}
		Tile[][] tiles = loadingScene.getTiles()[tile.getPlane()];
		int x = tile.getSceneLocation().getX();
		int y = tile.getSceneLocation().getY();
		int[][] near = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
		for (int[] d : near)
		{
			int nx = x + d[0];
			int ny = y + d[1];
			if (nx >= 0 && nx < tiles.length && ny >= 0 && ny < tiles[nx].length && tiles[nx][ny] != null)
			{
				int c = drawnColor(tiles[nx][ny]);
				if (c >= 0)
				{
					return c;
				}
			}
		}
		return MeadowPalette.ground(64);
	}

	/** A drawn, untextured floor color on this tile, or -1. */
	private static int drawnColor(Tile tile)
	{
		SceneTileModel model = tile.getSceneTileModel();
		int[] ca = model == null ? null : model.getTriangleColorA();
		int[] tex = model == null ? null : model.getTriangleTextureId();
		for (int i = 0; ca != null && i < ca.length; i++)
		{
			if (ca[i] >= 0 && ca[i] <= 0xFFFF && (tex == null || i >= tex.length || tex[i] == -1))
			{
				return ca[i];
			}
		}
		SceneTilePaint paint = tile.getSceneTilePaint();
		if (paint != null && paint.getTexture() == -1 && paint.getNeColor() >= 0 && paint.getNeColor() <= 0xFFFF)
		{
			return paint.getNeColor();
		}
		return -1;
	}

	/** True if this tile or one next to it has a cave wall face. Only during map load. */
	private boolean nearCaveFace(Tile tile)
	{
		if (loadingScene == null)
		{
			return false;
		}
		Tile[][] tiles = loadingScene.getTiles()[tile.getPlane()];
		int x = tile.getSceneLocation().getX();
		int y = tile.getSceneLocation().getY();
		for (int dx = -1; dx <= 1; dx++)
		{
			for (int dy = -1; dy <= 1; dy++)
			{
				int nx = x + dx;
				int ny = y + dy;
				if (nx >= 0 && nx < tiles.length && ny >= 0 && ny < tiles[nx].length && tiles[nx][ny] != null
					&& MeadowScenery.hasCaveFace(tiles[nx][ny]))
				{
					return true;
				}
			}
		}
		return false;
	}

	/** Snows the tile triangles, skipping lava triangles (they keep their shading under the ice texture). */
	private void groundColors(int[] colors, int[] textures, boolean hd)
	{
		if (colors == null)
		{
			return;
		}
		for (int i = 0; i < colors.length; i++)
		{
			int texture = textures != null && i < textures.length ? textures[i] : -1;
			if (texture != -1 && !(hd && LAVA_TEXTURES.contains(texture)))
			{
				// Textured triangles hold shading, not a color; leave them alone (except frozen lava
				// in 117 HD, which tints the ice with this color).
				continue;
			}
			colors[i] = ground(colors[i]);
		}
	}

	/** The texture that replaces lava: ice in winter, water in the meadow. */
	private int lavaTexture()
	{
		return meadow() ? WATER_TEXTURE : ICE_TEXTURE;
	}

	private int ground(int hsl)
	{
		return meadow() ? MeadowPalette.ground(hsl) : WinterPalette.ground(hsl);
	}

	/**
	 * @param mapLoading true during PreMapLoad. Like the CG recolor plugin, only
	 *                   ready-made Models are touched then, never renderable.getModel().
	 */
	private void themeRenderable(Renderable renderable, boolean mapLoading)
	{
		themeRenderable(renderable, mapLoading, STYLE_NORMAL);
	}

	private void themeRenderable(Renderable renderable, boolean mapLoading, int style)
	{
		boolean vial = style == STYLE_VIAL;
		boolean meadow = meadow();
		// The Christmas vial colors are winter only; the meadow keeps the vial as it is.
		if (renderable == null || vial && meadow)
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
			if (originals.containsKey(c1))
			{
				return;
			}
			boolean[] snow = style == STYLE_NORMAL ? snowyFaces(model) : null;
			int[] parts = vial ? vialParts(model) : null;
			short[] faceTextures = model.getFaceTextures();
			for (int[] colors : new int[][]{c1, c2, c3})
			{
				if (originals.containsKey(colors))
				{
					continue;
				}
				originals.put(colors, new int[][]{colors.clone()});
				for (int i = 0; i < colors.length; i++)
				{
					if (faceTextures != null && i < faceTextures.length && faceTextures[i] != -1)
					{
						// Textured faces hold shading, not a color; leave them alone.
						continue;
					}
					if (style == STYLE_CLIFF_TOP)
					{
						colors[i] = MeadowPalette.cliffTop(colors[i]);
						continue;
					}
					if (style == STYLE_BUMP && meadow)
					{
						// The cave's gray floor bits (bones, splats, pebbles) aren't in the meadow: a third
						// color of -2 tells the renderer to skip the face. Theme off restores the colors.
						if (colors == c3)
						{
							colors[i] = -2;
						}
						continue;
					}
					if (style == STYLE_BUMP)
					{
						colors[i] = WinterPalette.snowBump(colors[i]);
						continue;
					}
					if (parts != null)
					{
						int part = i < parts.length ? parts[i] : VIAL_BASE;
						if (part == VIAL_CROWN)
						{
							colors[i] = WinterPalette.vialTop(colors[i]);
						}
						else if (part == VIAL_BODY)
						{
							colors[i] = WinterPalette.vialBody(colors[i]);
						}
						continue;
					}
					boolean cap = snow != null && i < snow.length && snow[i];
					if (meadow)
					{
						// Grass on top, tan earth below.
						colors[i] = cap ? MeadowPalette.cap(colors[i]) : MeadowPalette.object(colors[i]);
					}
					else
					{
						colors[i] = cap ? WinterPalette.snowCap(colors[i]) : WinterPalette.object(colors[i]);
					}
				}
			}
		}
	}

	/**
	 * Splits the vial into crown (solid faces in the top 30%), base (bottom 21%) and body (the
	 * glass and the inside, between them). Model Y points down, so smaller is higher.
	 */
	private static int[] vialParts(Model model)
	{
		int n = model.getVerticesCount();
		int faces = model.getFaceCount();
		float[] y = model.getVerticesY();
		int[] a = model.getFaceIndices1();
		int[] b = model.getFaceIndices2();
		int[] c = model.getFaceIndices3();
		if (n == 0 || y == null || a == null || b == null || c == null)
		{
			return new int[0];
		}
		float lo = Float.MAX_VALUE;
		float hi = -Float.MAX_VALUE;
		for (int i = 0; i < n; i++)
		{
			lo = Math.min(lo, y[i]);
			hi = Math.max(hi, y[i]);
		}
		float crownCut = lo + (hi - lo) * VIAL_CROWN_SHARE;
		float baseCut = hi - (hi - lo) * VIAL_BASE_SHARE;
		byte[] alpha = model.getFaceTransparencies();
		int[] parts = new int[faces];
		for (int f = 0; f < faces; f++)
		{
			boolean solid = alpha == null || f >= alpha.length || alpha[f] == 0;
			float mid = (y[a[f]] + y[b[f]] + y[c[f]]) / 3;
			if (solid && mid < crownCut)
			{
				parts[f] = VIAL_CROWN;
			}
			else if (mid < baseCut)
			{
				parts[f] = VIAL_BODY;
			}
			else
			{
				parts[f] = VIAL_BASE;
			}
		}
		return parts;
	}

	/**
	 * Finds the faces that should carry snow: roughly flat faces in the upper part of the model,
	 * like the tops of rocks. Returns null if the model has no usable geometry.
	 */
	private static boolean[] snowyFaces(Model model)
	{
		float[] vx = model.getVerticesX();
		float[] vy = model.getVerticesY();
		float[] vz = model.getVerticesZ();
		int[] f1 = model.getFaceIndices1();
		int[] f2 = model.getFaceIndices2();
		int[] f3 = model.getFaceIndices3();
		int faces = model.getFaceCount();
		if (vx == null || vy == null || vz == null || f1 == null || f2 == null || f3 == null)
		{
			return null;
		}

		// Y points down in the game: the top of the model is the smallest Y.
		float top = Float.MAX_VALUE;
		float bottom = -Float.MAX_VALUE;
		for (int v = 0; v < model.getVerticesCount(); v++)
		{
			top = Math.min(top, vy[v]);
			bottom = Math.max(bottom, vy[v]);
		}
		float cutoff = top + (bottom - top) * SNOW_DEPTH;

		boolean[] snow = new boolean[faces];
		for (int i = 0; i < faces; i++)
		{
			int a = f1[i];
			int b = f2[i];
			int c = f3[i];
			float ux = vx[b] - vx[a];
			float uy = vy[b] - vy[a];
			float uz = vz[b] - vz[a];
			float wx = vx[c] - vx[a];
			float wy = vy[c] - vy[a];
			float wz = vz[c] - vz[a];
			float nx = uy * wz - uz * wy;
			float ny = uz * wx - ux * wz;
			float nz = ux * wy - uy * wx;
			float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
			float avgY = (vy[a] + vy[b] + vy[c]) / 3;
			snow[i] = len > 0 && Math.abs(ny) / len > SNOW_FLATNESS && avgY <= cutoff;
		}
		return snow;
	}

	/**
	 * Finds objects on this tile to hide or replace: torches (candy canes), rocks (ice boulders)
	 * and lava effects (hidden).
	 */
	private void findSwaps(Tile tile)
	{
		TileObject[] objects = {tile.getWallObject(), tile.getDecorativeObject(), tile.getGroundObject()};
		List<TileObject> all = new ArrayList<>(Arrays.asList(objects));
		Collections.addAll(all, tile.getGameObjects());
		for (TileObject obj : all)
		{
			if (obj == null)
			{
				continue;
			}
			int id = obj.getId();
			if (HIDE_IDS.contains(id))
			{
				hide(obj);
				if (LAVA_EFFECT_IDS.contains(id) && obj instanceof GameObject && loadingScene != null)
				{
					loadingScene.removeGameObject((GameObject) obj);
				}
				continue;
			}
			if (MeadowScenery.isCaveFace(id) && meadow() && config.forestWalls())
			{
				// The valley's tree wall stands in for it once the scene has loaded.
				hide(obj);
				facesHidden++;
				continue;
			}
			if (swaps(obj) && obj instanceof GameObject)
			{
				addRock((GameObject) obj);
				rocksAtLoad++;
				// Recolor it too: if a plinth or power-up is too close for a boulder, the rock shows again.
				if (config.recolorObjects())
				{
					themeRenderable(((GameObject) obj).getRenderable(), true);
				}
				continue;
			}
			if (!TORCH_IDS.contains(id) || !winter() || !config.candyCanes())
			{
				continue;
			}
			LocalPoint lp = obj.getLocalLocation();
			int x = lp.getX();
			int y = lp.getY();
			int offX = 0;
			int offY = 0;
			if (obj instanceof DecorativeObject)
			{
				// Wall decorations sit offset from the tile center, toward the wall.
				offX = ((DecorativeObject) obj).getXOffset();
				offY = ((DecorativeObject) obj).getYOffset();
				x += offX;
				y += offY;
			}
			int turns;
			if (obj instanceof GameObject)
			{
				turns = ((GameObject) obj).getOrientation() / 512;
			}
			else if (obj instanceof WallObject)
			{
				turns = (((WallObject) obj).getConfig() >> 6) & 3;
			}
			else if (obj instanceof DecorativeObject)
			{
				turns = (((DecorativeObject) obj).getConfig() >> 6) & 3;
			}
			else
			{
				turns = (((GroundObject) obj).getConfig() >> 6) & 3;
			}
			hide(obj);
			synchronized (torchSpots)
			{
				torchSpots.add(new int[]{x, y, obj.getPlane(), (turns + CANE_TURN) & 3, offX, offY});
			}
		}
	}

	private void hide(TileObject obj)
	{
		sceneHidden.add(obj.getHash());
		hiddenObjects.add(obj.getHash());
	}

	/** Hides a rock and remembers its spot and size, so an ice boulder can replace it. */
	private RockSpot addRock(GameObject obj)
	{
		hide(obj);
		LocalPoint lp = obj.getLocalLocation();
		int size = ICE_ROCKS.get(obj.getId());
		int width = size;
		int height = size / 2;
		Renderable r = obj.getRenderable();
		Model m = r instanceof Model ? (Model) r : null;
		if (m != null)
		{
			int n = m.getVerticesCount();
			width = (int) Math.max(extent(m.getVerticesX(), n), extent(m.getVerticesZ(), n));
			height = (int) extent(m.getVerticesY(), n);
		}
		RockSpot spot = new RockSpot(obj.getHash(), lp.getX(), lp.getY(), obj.getPlane(),
			obj.getOrientation(), width, height, rockModel(obj));
		synchronized (rockSpots)
		{
			rockSpots.add(spot);
		}
		return spot;
	}

	/** What replaces a rock: the stalagmite becomes the wintumber tree, the rest present piles. */
	private static int rockModel(GameObject obj)
	{
		return obj.getId() == STALAGMITE_ID ? KIND_TREE : KIND_PRESENTS;
	}

	/**
	 * True if this object gets swapped with the current settings. Only some rocks become presents
	 * (picked by tile, so the same ones every time); the rest stay snowy rocks for a natural mix.
	 */
	private boolean swaps(TileObject obj)
	{
		int id = obj.getId();
		if (!ICE_ROCKS.containsKey(id))
		{
			return false;
		}
		if (id == STALAGMITE_ID)
		{
			return meadow() ? config.meadowTree() : config.iceRocks();
		}
		if (!winter())
		{
			// Meadow rocks stay rocks, recolored like the valley's.
			return false;
		}
		LocalPoint lp = obj.getLocalLocation();
		int tile = (lp.getX() >> 7) * 73_856_093 ^ (lp.getY() >> 7) * 19_349_663;
		return config.presents() && Math.floorMod(tile, PRESENT_ONE_IN) == 0;
	}

	/** Spawns a boulder for every rock spot that doesn't have one yet. */
	private void spawnIceRocks()
	{
		synchronized (rockSpots)
		{
			for (RockSpot spot : rockSpots)
			{
				if (spot.boulder == null && !spot.blocked)
				{
					spawnBoulder(spot);
				}
			}
		}
	}

	private void spawnBoulder(RockSpot spot)
	{
		int width = Math.min(spot.width, allowedWidth(spot));
		if (width < MIN_BOULDER_WIDTH)
		{
			// No room next to a plinth, potion or power-up: keep the original rubble.
			spot.blocked = true;
			hiddenObjects.remove(spot.hash);
			sceneHidden.remove(spot.hash);
			return;
		}
		boolean tree = spot.model == KIND_TREE;
		// The tree keeps its own size unless a plinth or power-up is closer than that.
		Model model = tree ? treeModel(roomAt(spot.x, spot.y), meadow())
			: presentPile((spot.x >> 7) * 31 + (spot.y >> 7), width);
		if (model == null)
		{
			return;
		}
		RuneLiteObject rock = client.createRuneLiteObject();
		rock.setModel(model);
		rock.setLocation(new LocalPoint(spot.x, spot.y, client.getTopLevelWorldView()), spot.plane);
		rock.setOrientation(spot.orientation);
		if (tree && winter())
		{
			AnimationController sparkle = new AnimationController(client, TREE_SPARKLE);
			sparkle.setOnFinished(AnimationController::loop);
			rock.setAnimationController(sparkle);
		}
		rock.setActive(true);
		spot.boulder = rock;
		iceRocks.add(rock);
	}

	/**
	 * Second pass after the scene has loaded: swaps any arena rock the map-load pass didn't see.
	 * Returns how many it caught.
	 */
	private int catchMissedRocks()
	{
		int caught = 0;
		for (Tile[][] plane : client.getTopLevelWorldView().getScene().getExtendedTiles())
		{
			for (Tile[] row : plane)
			{
				for (Tile tile : row)
				{
					if (tile == null)
					{
						continue;
					}
					for (GameObject obj : tile.getGameObjects())
					{
						if (obj != null && swaps(obj) && !sceneHidden.contains(obj.getHash()))
						{
							addRock(obj);
							caught++;
							if (config.recolorObjects())
							{
								themeRenderable(obj.getRenderable(), false);
							}
						}
					}
				}
			}
		}
		return caught;
	}

	/**
	 * How wide a boulder at this spot may be without reaching a plinth, potion or power-up tile.
	 * Returns the rock's own width when nothing is close.
	 */
	private int allowedWidth(RockSpot spot)
	{
		int allowed = spot.width;
		synchronized (keepClear)
		{
			for (int[] k : keepClear)
			{
				int dist = Math.max(Math.abs(spot.x - k[0]), Math.abs(spot.y - k[1]));
				allowed = Math.min(allowed, 2 * (dist - CLEARANCE));
			}
		}
		return allowed;
	}

	/**
	 * A plinth, potion or power-up is here: remove any boulder that would reach it and show the
	 * original rubble instead, like the normal game.
	 */
	private void keepClear(GameObject obj)
	{
		LocalPoint p = obj.getLocalLocation();
		synchronized (keepClear)
		{
			keepClear.add(new int[]{p.getX(), p.getY()});
		}
		synchronized (rockSpots)
		{
			for (RockSpot spot : rockSpots)
			{
				if (spot.boulder != null && allowedWidth(spot) < spot.width)
				{
					// Too big for the space next to it now: rebuild it smaller (or drop it).
					spot.boulder.setActive(false);
					iceRocks.remove(spot.boulder);
					spot.boulder = null;
					spawnBoulder(spot);
				}
			}
		}
	}

	/** Finds keep-clear objects already in the scene (they can spawn before the rocks are swapped). */
	private void findKeepClear()
	{
		for (Tile[][] plane : client.getTopLevelWorldView().getScene().getExtendedTiles())
		{
			for (Tile[] row : plane)
			{
				for (Tile tile : row)
				{
					if (tile == null)
					{
						continue;
					}
					for (GameObject obj : tile.getGameObjects())
					{
						if (obj != null && KEEP_CLEAR_IDS.contains(obj.getId()))
						{
							keepClear(obj);
						}
					}
				}
			}
		}
	}


	/**
	 * The theme's tree at its own size, or smaller if it must fit in maxWidth: the wintumber tree,
	 * or the Enchanted Valley pine in the meadow.
	 */
	private Model treeModel(int maxWidth, boolean pine)
	{
		int[] ids = pine ? PINE_MODELS : TREE_MODELS;
		ModelData[] parts = new ModelData[ids.length];
		for (int i = 0; i < parts.length; i++)
		{
			parts[i] = client.loadModelData(ids[i]);
			if (parts[i] == null)
			{
				return null;
			}
		}
		ModelData tree = client.mergeModels(parts);
		int n = tree.getVerticesCount();
		float raw = Math.max(1f, Math.max(extent(tree.getVerticesX(), n), extent(tree.getVerticesZ(), n)));
		int natural = pine ? PINE_SCALE : 128;
		float width = raw * natural / 128f;
		int scale = width <= maxWidth ? natural : Math.max(8, Math.round(maxWidth * 128f / raw / 8) * 8);
		long key = (pine ? -1000L : -1L) - scale;
		return boulderModels.computeIfAbsent(key, k ->
		{
			ModelData data = tree.shallowCopy().cloneVertices();
			if (scale != 128)
			{
				data.scale(scale, scale, scale);
			}
			if (pine)
			{
				// Lit and recolored like the valley pine: ambient 25, contrast 10 in the cache.
				// The dump writes recolors as 15-bit RGB; matched to the model's game colors.
				MeadowPalette.recolorRgb15(data.cloneColors().getFaceColors(),
					new short[][]{{PINE_RECOLOR_FROM, PINE_RECOLOR_TO}});
				return data.light(64 + 25, 768 + 10 * 25, ModelData.DEFAULT_X, ModelData.DEFAULT_Y,
					ModelData.DEFAULT_Z);
			}
			// Lit like the tree object: ambient 30, contrast 30 in the cache.
			return data.light(64 + 30, 768 + 30 * 25, ModelData.DEFAULT_X, ModelData.DEFAULT_Y,
				ModelData.DEFAULT_Z);
		});
	}

	/**
	 * A pile of presents about as wide as the rock it replaces: three on the ground and one on top,
	 * with the present models and their turns picked per variant so the piles differ.
	 */
	private Model presentPile(int seed, int width)
	{
		int variant = Math.floorMod(seed, PILE_VARIANTS);
		int widthStep = Math.max(1, width / 8);
		long key = (long) variant << 16 | widthStep;
		return boulderModels.computeIfAbsent(key, k -> buildPile(variant, widthStep * 8));
	}

	private Model buildPile(int variant, int width)
	{
		Random random = new Random(variant * 7919L + 17);
		// {x, z} spots in units of one present's width. 1 to 3 presents; with 3, one sits on top.
		float[][] layout = {{0f, 0f}, {-0.3f, -0.2f}, {0.45f, 0.3f}, {0.05f, 0f}};
		int count = 1 + random.nextInt(3);
		int[] use = count == 1 ? new int[]{0} : count == 2 ? new int[]{1, 2} : new int[]{1, 2, 3};
		ModelData[] parts = new ModelData[use.length];
		float size = 1;
		float baseHeight = Float.MAX_VALUE;
		for (int i = 0; i < parts.length; i++)
		{
			ModelData src = client.loadModelData(PRESENT_MODELS[random.nextInt(PRESENT_MODELS.length)]);
			if (src == null)
			{
				return null;
			}
			ModelData p = src.shallowCopy().cloneVertices().cloneColors();
			int turns = random.nextInt(4);
			if (turns == 1)
			{
				p.rotateY90Ccw();
			}
			else if (turns == 2)
			{
				p.rotateY180Ccw();
			}
			else if (turns == 3)
			{
				p.rotateY270Ccw();
			}
			snowOnTop(p);
			int n = p.getVerticesCount();
			// Stand each present on the ground (Y points down, so the bottom is the largest Y).
			float bottom = -Float.MAX_VALUE;
			for (int v = 0; v < n; v++)
			{
				bottom = Math.max(bottom, p.getVerticesY()[v]);
			}
			p.translate(0, -Math.round(bottom), 0);
			size = Math.max(size, Math.max(extent(p.getVerticesX(), n), extent(p.getVerticesZ(), n)));
			if (use[i] != 3)
			{
				baseHeight = Math.min(baseHeight, extent(p.getVerticesY(), n));
			}
			parts[i] = p;
		}
		for (int i = 0; i < parts.length; i++)
		{
			// The top present sinks a little into the lower ones, so it never floats.
			int lift = use[i] == 3 ? -Math.round(baseHeight * 0.85f) : 0;
			float[] spot = layout[use[i]];
			parts[i].translate(Math.round(spot[0] * size), lift, Math.round(spot[1] * size));
		}
		ModelData pile = client.mergeModels(parts);
		// Presents keep about their own size: shrink only to fit the rock's spot, never grow.
		float fit = width / (size * (count == 1 ? 1f : 1.8f));
		int s = Math.round(128 * Math.max(0.6f, Math.min(1f, fit)));
		pile.scale(s, s, s);
		// Lit like the present objects: ambient 10, contrast 20 in the cache.
		return pile.light(64 + 10, 768 + 20 * 25, ModelData.DEFAULT_X, ModelData.DEFAULT_Y, ModelData.DEFAULT_Z);
	}

	/** Snow on the flat, upward faces at the top of a present; the bow sticks out of it. */
	private static void snowOnTop(ModelData p)
	{
		float[] x = p.getVerticesX();
		float[] y = p.getVerticesY();
		float[] z = p.getVerticesZ();
		int[] a = p.getFaceIndices1();
		int[] b = p.getFaceIndices2();
		int[] c = p.getFaceIndices3();
		short[] colors = p.getFaceColors();
		short[] textures = p.getFaceTextures();
		int n = p.getVerticesCount();
		float top = Float.MAX_VALUE;
		float bottom = -Float.MAX_VALUE;
		for (int v = 0; v < n; v++)
		{
			top = Math.min(top, y[v]);
			bottom = Math.max(bottom, y[v]);
		}
		// The bow is the very top; the lid is a little lower. Snow covers flat faces down to the lid.
		float cutoff = top + (bottom - top) * (PRESENT_SNOW_DEPTH + 0.35f);
		for (int f = 0; f < p.getFaceCount(); f++)
		{
			if (textures != null && textures[f] != -1)
			{
				continue;
			}
			float ux = x[b[f]] - x[a[f]];
			float uy = y[b[f]] - y[a[f]];
			float uz = z[b[f]] - z[a[f]];
			float wx = x[c[f]] - x[a[f]];
			float wy = y[c[f]] - y[a[f]];
			float wz = z[c[f]] - z[a[f]];
			float nx = uy * wz - uz * wy;
			float ny = uz * wx - ux * wz;
			float nz = ux * wy - uy * wx;
			float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
			float mid = (y[a[f]] + y[b[f]] + y[c[f]]) / 3;
			if (len > 0 && Math.abs(ny) / len > SNOW_FLATNESS && mid <= cutoff)
			{
				colors[f] = (short) WinterPalette.snowCap(colors[f] & 0xFFFF);
			}
		}
	}

	private void spawnCanes()
	{
		if (caneModels == null)
		{
			caneModels = buildCaneModels();
			if (caneModels == null)
			{
				log.debug("Candy cane model failed to load");
				return;
			}
		}
		synchronized (torchSpots)
		{
			for (int[] spot : torchSpots)
			{
				RuneLiteObject cane = client.createRuneLiteObject();
				cane.setModel(caneModels[spot[3]]);
				cane.setLocation(new LocalPoint(spot[0], spot[1], client.getTopLevelWorldView()), spot[2]);
				cane.setActive(true);
				canes.add(cane);
				spawnFlame(cane, caneApex[spot[3]]);
			}
		}
	}

	/**
	 * Puts a looping flame on the top of a candy cane's hook. Model x and z line up with the scene's
	 * local x and y, so the hook top from the model is also the offset from the cane's spot.
	 */
	private void spawnFlame(RuneLiteObject cane, float[] apex)
	{
		if (flameModel == null)
		{
			ModelData data = client.loadModelData(FLAME_MODEL);
			if (data == null)
			{
				return;
			}
			data = data.shallowCopy().cloneVertices().cloneColors().scale(FLAME_WIDTH, FLAME_HEIGHT, FLAME_WIDTH);
			WinterPalette.flame(data.getFaceColors(), config.flameColor());
			flameModel = data.light();
		}
		RuneLiteObject flame = client.createRuneLiteObject();
		flame.setModel(flameModel);
		flame.setLocation(cane.getLocation().plus(Math.round(apex[0]), Math.round(apex[2])), cane.getLevel());
		// apex[1] is negative (Y points down), so adding it raises the flame to the hook top.
		flame.setZ(cane.getZ() + Math.round(apex[1]) + FLAME_DROP);
		AnimationController fire = new AnimationController(client, FIRE_ANIMATION);
		fire.setOnFinished(AnimationController::loop);
		flame.setAnimationController(fire);
		flame.setActive(true);
		flames.add(flame);
	}

	/** Lava that wasn't turned to water (ground recolor off). */
	static boolean hasLava(Tile tile)
	{
		for (int texture : LAVA_TEXTURES)
		{
			if (hasTexture(tile, texture))
			{
				return true;
			}
		}
		return false;
	}

	private void despawnCanes()
	{
		meadowScenery.clear();
		for (RuneLiteObject cane : canes)
		{
			cane.setActive(false);
		}
		canes.clear();
		for (RuneLiteObject flame : flames)
		{
			flame.setActive(false);
		}
		flames.clear();
		for (RuneLiteObject rock : iceRocks)
		{
			rock.setActive(false);
		}
		iceRocks.clear();
		garlands.clear();
	}

	/**
	 * Measures the cave torch model: how tall it is, how far it leans out from the wall and how high
	 * its base sits. The canes copy that so they hang on the wall like the torches did.
	 */
	private boolean measureTorch()
	{
		ModelData torch = client.loadModelData(TORCH_MODEL);
		if (torch == null)
		{
			return false;
		}
		int n = torch.getVerticesCount();
		float[] xs = torch.getVerticesX();
		float[] ys = torch.getVerticesY();
		float[] zs = torch.getVerticesZ();
		float top = min(ys, n);
		float height = extent(ys, n);
		float bottom = top + height;

		// Lean: middle of the top quarter of vertices vs middle of the bottom quarter.
		float[] hi = band(xs, ys, zs, n, top, top + height / 4);
		float[] lo = band(xs, ys, zs, n, bottom - height / 4, bottom);
		float lean = (float) Math.hypot(hi[0] - lo[0], hi[1] - lo[1]);
		float rise = (bottom - height / 8) - (top + height / 8);

		caneLength = height * CANE_SHARE_OF_TORCH;
		caneLean = (float) Math.atan2(lean, Math.max(1f, rise));
		caneBase = Math.max(0f, -bottom);
		caneWallDistance = (float) Math.hypot(lo[0], lo[1]);
		if (developerMode)
		{
			chat(String.format("Torch: height %.0f, lean %.0f deg, base %.0f up, %.0f from tile point",
				height, Math.toDegrees(caneLean), caneBase, caneWallDistance));
		}
		return true;
	}

	/** Average x and z of the vertices whose y is between lo and hi. */
	private static float[] band(float[] xs, float[] ys, float[] zs, int n, float lo, float hi)
	{
		float sx = 0;
		float sz = 0;
		int count = 0;
		for (int i = 0; i < n; i++)
		{
			if (ys[i] >= lo && ys[i] <= hi)
			{
				sx += xs[i];
				sz += zs[i];
				count++;
			}
		}
		return count == 0 ? new float[]{0, 0} : new float[]{sx / count, sz / count};
	}

	/**
	 * Builds the candy canes from the Christmas 2018 candy cane item model. Item models can lie flat,
	 * so the longest axis is turned upright. The cane is then sized, leaned out toward its hook and
	 * raised to match the torch it replaces. Returns one model per facing.
	 */
	private Model[] buildCaneModels()
	{
		if (!measureTorch())
		{
			return null;
		}
		ItemComposition item = client.getItemDefinition(ItemID.XMAS18_CANDYCANE);
		ModelData data = client.loadModelData(item.getInventoryModel());
		if (data == null)
		{
			return null;
		}
		data = data.shallowCopy().cloneVertices();
		float[] xs = data.getVerticesX();
		float[] ys = data.getVerticesY();
		float[] zs = data.getVerticesZ();
		int n = data.getVerticesCount();

		float ex = extent(xs, n);
		float ey = extent(ys, n);
		float ez = extent(zs, n);
		for (int i = 0; i < n; i++)
		{
			if (ex > ey && ex >= ez)
			{
				// Rotate 90 degrees about Z so X becomes vertical.
				float x = xs[i];
				xs[i] = -ys[i];
				ys[i] = x;
			}
			else if (ez > ey && ez > ex)
			{
				// Rotate 90 degrees about X so Z becomes vertical.
				float z = zs[i];
				zs[i] = -ys[i];
				ys[i] = z;
			}
		}

		// Size it, and put the bottom of the shaft at the origin. Y points down in the game.
		float minY = min(ys, n);
		float tall = Math.max(1f, extent(ys, n));
		float maxY = minY + tall;
		float scale = caneLength / tall;
		float[] base = band(xs, ys, zs, n, maxY - tall / 5, maxY);
		for (int i = 0; i < n; i++)
		{
			xs[i] = (xs[i] - base[0]) * scale;
			ys[i] = (ys[i] - maxY) * scale;
			zs[i] = (zs[i] - base[1]) * scale;
		}

		// The hook points from the shaft toward the top's sideways bulge. Lean the cane that way, so
		// once it is turned to face the arena, it leans out from the wall like the torch.
		float[] hook = band(xs, ys, zs, n, -caneLength, -caneLength * 0.8f);
		float hookLen = (float) Math.hypot(hook[0], hook[1]);
		float dx = hookLen > 0 ? hook[0] / hookLen : 0;
		float dz = hookLen > 0 ? hook[1] / hookLen : 0;
		float cos = (float) Math.cos(caneLean);
		float sin = (float) Math.sin(caneLean);
		for (int i = 0; i < n; i++)
		{
			float up = -ys[i];
			float along = xs[i] * dx + zs[i] * dz;
			float newAlong = along * cos + up * sin;
			float newUp = up * cos - along * sin;
			xs[i] += (newAlong - along) * dx;
			zs[i] += (newAlong - along) * dz;
			// Raise it to where the torch was mounted, and push it back against the wall
			// (the wall is on the side away from the hook).
			ys[i] = -(newUp + caneBase);
			xs[i] -= dx * (caneWallDistance + CANE_WALL_CLIP);
			zs[i] -= dz * (caneWallDistance + CANE_WALL_CLIP);
		}

		Model[] models = new Model[4];
		caneApex = new float[4][];
		for (int turns = 0; turns < 4; turns++)
		{
			ModelData copy = data.shallowCopy().cloneVertices();
			for (int t = 0; t < turns; t++)
			{
				copy.rotateY90Ccw();
			}
			// Read the hook's top from the turned model itself, so the flame follows every facing.
			float[] cy = copy.getVerticesY();
			int top = 0;
			for (int i = 1; i < n; i++)
			{
				if (cy[i] < cy[top])
				{
					top = i;
				}
			}
			caneApex[turns] = new float[]{copy.getVerticesX()[top], cy[top], copy.getVerticesZ()[top]};
			models[turns] = copy.light();
		}
		return models;
	}

	private static float min(float[] v, int n)
	{
		float m = Float.MAX_VALUE;
		for (int i = 0; i < n; i++)
		{
			m = Math.min(m, v[i]);
		}
		return m;
	}

	private static float extent(float[] v, int n)
	{
		float lo = Float.MAX_VALUE;
		float hi = -Float.MAX_VALUE;
		for (int i = 0; i < n; i++)
		{
			lo = Math.min(lo, v[i]);
			hi = Math.max(hi, v[i]);
		}
		return n == 0 ? 0 : hi - lo;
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

	/**
	 * Dev helper: writes every object ID in the loaded scene (with name, type and count) and every
	 * floor texture to .runelite/nmz-themes-scan.txt, so we can pick replacement models.
	 */
	private void scanScene()
	{
		Map<String, Integer> counts = new TreeMap<>();
		StringBuilder layout = new StringBuilder("id | type | x | y | plane | turns | ground height | vertices"
			+ " | model top y | model bottom y\n");
		Scene scene = client.getTopLevelWorldView().getScene();
		Tile[][][] extended = scene.getExtendedTiles();
		short[][][] overlays = scene.getOverlayIds();
		short[][][] underlays = scene.getUnderlayIds();
		for (int z = 0; z < extended.length; z++)
		{
			for (int x = 0; x < extended[z].length; x++)
			{
				for (int y = 0; y < extended[z][x].length; y++)
				{
					Tile tile = extended[z][x][y];
					if (tile == null)
					{
						continue;
					}
					scanFloor(counts, tile, overlays, underlays, x, y);
					List<TileObject> all = new ArrayList<>(Arrays.asList(
						tile.getWallObject(), tile.getDecorativeObject(), tile.getGroundObject()));
					Collections.addAll(all, tile.getGameObjects());
					for (TileObject obj : all)
					{
						if (obj == null)
						{
							continue;
						}
						ObjectComposition def = client.getObjectDefinition(obj.getId());
						String type;
						Renderable r;
						int turns;
						if (obj instanceof GameObject)
						{
							type = "game";
							r = ((GameObject) obj).getRenderable();
							turns = ((GameObject) obj).getOrientation() / 512;
						}
						else if (obj instanceof WallObject)
						{
							type = "wall";
							r = ((WallObject) obj).getRenderable1();
							turns = (((WallObject) obj).getConfig() >> 6) & 3;
						}
						else if (obj instanceof DecorativeObject)
						{
							type = "decorative";
							r = ((DecorativeObject) obj).getRenderable();
							turns = (((DecorativeObject) obj).getConfig() >> 6) & 3;
						}
						else
						{
							type = "ground";
							r = ((GroundObject) obj).getRenderable();
							turns = (((GroundObject) obj).getConfig() >> 6) & 3;
						}
						type += " | turns " + turns + " | " + (r instanceof Model ? "model" : "animated/other");
						String name = def == null ? "?" : def.getName();
						String key = "object " + obj.getId() + " | " + type + " | " + name;
						counts.merge(key, 1, Integer::sum);
						if (LAYOUT_IDS.contains(obj.getId()))
						{
							layoutLine(layout, obj, type.substring(0, type.indexOf(' ')), r, turns, x, y, z);
						}
					}
					SceneTilePaint paint = tile.getSceneTilePaint();
					if (paint != null && paint.getTexture() != -1)
					{
						counts.merge("texture " + paint.getTexture() + " | paint | sw color " + paint.getSwColor(),
							1, Integer::sum);
					}
					SceneTileModel model = tile.getSceneTileModel();
					if (model != null && model.getTriangleTextureId() != null)
					{
						for (int t : model.getTriangleTextureId())
						{
							if (t != -1)
							{
								counts.merge("texture " + t + " | tile model", 1, Integer::sum);
							}
						}
					}
				}
			}
		}

		int region = currentRegion();
		StringBuilder sb = new StringBuilder("region " + region + "\n");
		counts.forEach((k, v) -> sb.append(k).append(" | x").append(v).append('\n'));
		// One file per region, so scanning another area doesn't overwrite the arena scan.
		File out = new File(RuneLite.RUNELITE_DIR, "nmz-themes-scan-" + region + ".txt");
		File layoutOut = new File(RuneLite.RUNELITE_DIR, "nmz-themes-layout-" + region + ".txt");
		try
		{
			Files.write(out.toPath(), sb.toString().getBytes(StandardCharsets.UTF_8));
			Files.write(layoutOut.toPath(), layout.toString().getBytes(StandardCharsets.UTF_8));
			chat("Scan saved: " + counts.size() + " entries to " + out.getName());
		}
		catch (IOException e)
		{
			chat("Scan failed: " + e.getMessage());
		}
	}

	/**
	 * Dev scan: objects whose exact spots we copy between the valley and the arena. Valley tree wall,
	 * wall treetops, plateau treetops, cliff top, waterfall and fairy ring; arena cave wall, cave top
	 * lever wall and dream vial. One line each, so their layout can be compared offline.
	 */
	private static final Set<Integer> LAYOUT_IDS = Set.of(16285, 16286, 16287, 16288, 16289, 16290, 16291,
		16292, 16295, 16296, 16297, 16298, 16299, 16300, 16301, 16302, 29495, 1459, 1460, 6628, VIAL_ID);

	private void layoutLine(StringBuilder sb, TileObject obj, String type, Renderable r, int turns, int x,
		int y, int plane)
	{
		int[][][] heights = client.getTopLevelWorldView().getScene().getTileHeights();
		int h = heights != null && plane < heights.length && x < heights[plane].length
			&& y < heights[plane][x].length ? heights[plane][x][y] : 0;
		int verts = 0;
		float top = 0;
		float bottom = 0;
		if (r instanceof Model)
		{
			Model m = (Model) r;
			verts = m.getVerticesCount();
			for (int v = 0; v < verts; v++)
			{
				top = Math.min(top, m.getVerticesY()[v]);
				bottom = Math.max(bottom, m.getVerticesY()[v]);
			}
		}
		sb.append(obj.getId()).append(" | ").append(type).append(" | ").append(x).append(" | ").append(y)
			.append(" | ").append(plane).append(" | ").append(turns).append(" | ").append(h).append(" | ")
			.append(verts).append(" | ").append(Math.round(top)).append(" | ").append(Math.round(bottom))
			.append('\n');
	}

	/**
	 * Dev scan of one floor tile: its overlay and underlay IDs, and its plain (untextured) colors as
	 * hue / saturation / lightness rounded to 4, so a theme can copy an area's real floor colors.
	 */
	private static void scanFloor(Map<String, Integer> counts, Tile tile, short[][][] overlays,
		short[][][] underlays, int x, int y)
	{
		int level = tile.getRenderLevel();
		if (overlays != null && underlays != null && level >= 0 && level < overlays.length
			&& x < overlays[level].length && y < overlays[level][x].length)
		{
			counts.merge("floor ids | overlay " + overlays[level][x][y] + " | underlay "
				+ underlays[level][x][y], 1, Integer::sum);
		}
		SceneTilePaint paint = tile.getSceneTilePaint();
		if (paint != null && paint.getTexture() == -1)
		{
			counts.merge("floor color | paint | " + hslKey(paint.getSwColor()), 1, Integer::sum);
		}
		SceneTileModel model = tile.getSceneTileModel();
		int[] colors = model == null ? null : model.getTriangleColorA();
		int[] textures = model == null ? null : model.getTriangleTextureId();
		if (colors != null)
		{
			for (int i = 0; i < colors.length; i++)
			{
				if (textures == null || i >= textures.length || textures[i] == -1)
				{
					counts.merge("floor color | tile model | " + hslKey(colors[i]), 1, Integer::sum);
				}
			}
		}
	}

	private static String hslKey(int hsl)
	{
		if (hsl < 0 || hsl > 0xFFFF)
		{
			return "special " + hsl;
		}
		return String.format("hue %02d sat %d light %03d", (hsl >> 10) & 63, (hsl >> 7) & 7, (hsl & 127) / 4 * 4);
	}

	/**
	 * Older test builds switched 117 HD's "Object lights" off in dreams. Put the player's own value
	 * back if that ever happened; the plugin no longer touches 117 HD settings.
	 */
	private void restoreHdLights()
	{
		String saved = configManager.getConfiguration(STATE_GROUP, STATE_SAVED);
		if (saved == null)
		{
			return;
		}
		if (UNSET.equals(saved))
		{
			configManager.unsetConfiguration(HD_GROUP, HD_OBJECT_LIGHTS);
		}
		else
		{
			configManager.setConfiguration(HD_GROUP, HD_OBJECT_LIGHTS, saved);
		}
		configManager.unsetConfiguration(STATE_GROUP, STATE_SAVED);
	}

	private boolean is117HdEnabled()
	{
		for (Plugin plugin : pluginManager.getPlugins())
		{
			if (HD_PLUGIN_NAME.equals(plugin.getName()))
			{
				return pluginManager.isPluginEnabled(plugin);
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
			keepPiles = true;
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
