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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.LongConsumer;
import net.runelite.api.AnimationController;
import net.runelite.api.Client;
import net.runelite.api.CollisionData;
import net.runelite.api.CollisionDataFlag;
import net.runelite.api.GameObject;
import net.runelite.api.Model;
import net.runelite.api.ModelData;
import net.runelite.api.Perspective;
import net.runelite.api.Renderable;
import net.runelite.api.RuneLiteObject;
import net.runelite.api.Scene;
import net.runelite.api.SceneTilePaint;
import net.runelite.api.SceneTileModel;
import net.runelite.api.Tile;
import net.runelite.api.WallObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;

/**
 * The Enchanted Valley's own scenery, placed in the arena. Every model, recolor and light value
 * comes from the valley's objects (found with ::nmzscan at fairy ring BKQ, region 12102):
 * grass, mossy clumps and little flowers on the floor, lilies and bullrushes in the water, and
 * the valley's tree wall and treetops in place of the cave walls.
 */
final class MeadowScenery
{
	/** A model as an object draws it: the model, its recolors and its light. */
	private static final class Part
	{
		final int model;
		final int weight;
		final int ambient;
		final int contrast;
		final short[][] recolors;

		Part(int model, int weight, int ambient, int contrast, short[][] recolors)
		{
			this.model = model;
			this.weight = weight;
			this.ambient = ambient;
			this.contrast = contrast;
			this.recolors = recolors;
		}
	}

	private static final short[][] NONE = {};
	/** grassland_short_grass_1-4 (objects 16382-16385). */
	private static final short[][] GRASS = {{22131, 7650}, {16846, 6593}, {11561, 5536}};
	/** fairy2_little_flowers_2 and _4 (objects 16272, 16274): blue and cyan turned yellow and white. */
	private static final short[][] FLOWERS = {{2014, 23221}, {1118, 32748}, {320, 5536}};

	/**
	 * Floor cover, weighted by how often each one is in the valley scan: grass 672, little flowers 68
	 * (white daisies 16271 and 16273 keep their colors; 16272 and 16274 are recolored to yellow).
	 * Recolors are 15-bit RGB pairs as the cache dump writes them. The scan's pebble clumps are left
	 * out (not in the meadow itself).
	 */
	private static final Part[] FLOOR = {
		new Part(4401, 107, 20, 0, GRASS),
		new Part(4402, 65, 20, 0, GRASS),
		new Part(4403, 135, 20, 0, GRASS),
		new Part(4404, 365, 20, 0, GRASS),
		new Part(16286, 15, 20, 0, NONE),
		new Part(16287, 16, 0, 0, FLOWERS),
		new Part(16288, 17, 20, 0, NONE),
		new Part(16289, 20, 0, 0, FLOWERS),
	};
	/** Share of open floor tiles (in 100ths) that get floor cover. */
	private static final int FLOOR_PERCENT = 55;

	/** Waterlilies (objects 1175-1177), weighted by the scan. */
	private static final Part[] LILIES = {
		new Part(1703, 14, 0, 0, NONE),
		new Part(1704, 7, 0, 0, NONE),
		new Part(1705, 6, 0, 0, NONE),
	};
	/** Bullrushes: fairy2_bullrush_small, _tile and _falloff (objects 16276, 16277, 16278). */
	private static final Part[] RUSHES = {
		new Part(16084, 17, 25, 30, NONE),
		new Part(16085, 11, 25, 0, NONE),
		new Part(16082, 24, 25, 0, NONE),
	};
	/**
	 * One shore water tile in this many gets bullrushes; one open water tile in this many a lily, and
	 * one shore tile without bullrushes in SHORE_LILY_ONE_IN.
	 */
	private static final int RUSH_ONE_IN = 2;
	private static final int LILY_ONE_IN = 2;
	private static final int SHORE_LILY_ONE_IN = 3;
	/**
	 * waterfall_foam (2016-2018): model 2329, animation water_foam (522), ambient 80, contrast 80.
	 * _big is stretched 200/128, _small 64/128.
	 */
	private static final int FOAM_MODEL = 2329;
	private static final int FOAM_ANIMATION = 522;
	private static final int FOAM_BIG = 120;
	private static final int FOAM_SMALL = 48;
	/** How far back from the falls' front edge the big foam sits, under the falling water (1/128 tile). */
	private static final int FOAM_BACK = 176;
	/**
	 * fairytale2_rock_pool_small (16303), the small rock with ripples: model 5514 at 70/128 size,
	 * animation rock_pool (1727), recolored (15-bit RGB).
	 */
	private static final int POND_ROCK_MODEL = 5514;
	private static final int POND_ROCK_ANIMATION = 1727;
	private static final int POND_ROCK_SIZE = 70;
	private static final short[][] POND_ROCK = {{16846, 7296}};
	/** How many pond rocks, and how many tiles apart they stay at least. */
	private static final int POND_ROCKS = 3;
	private static final int POND_ROCK_SPACING = 4;
	/** How far (tiles) from the falls a pond rock counts as in front of them. */
	private static final int FALLS_ROCK_REACH = 4;

	/**
	 * cavewall_face1_dark (1459): its 3 models, in the same slots as the valley's tree wall below;
	 * and cavewall_face1_for_lever (6628, behind the arena lever), whose one model is in the first slot.
	 */
	static final int CAVE_FACE = 1459;
	static final int LEVER_FACE = 6628;
	private static final int[] CAVE_FACE_MODELS = {782, 783, 784, 5804};
	/** fairy2_forest (object 16285): the valley's tree wall, ambient 30. */
	private static final int[] FOREST_MODELS = {16144, 16145, 16146, 16144};
	/**
	 * fairy2_forest_top (object 16286): the treetops along the valley's wall, in the same 3 slots.
	 * Each goes on its tree wall piece, raised by the cave wall's height, to close the gap between
	 * the wall and the cliff top behind it.
	 */
	private static final int[] FOREST_TOP_MODELS = {16154, 16155, 16156, 16154};
	private static final int FOREST_AMBIENT = 30;
	/**
	 * fairy2_cliffwall (object 16292): the valley's stone cliff wall, in the same 3 slots as the tree
	 * wall, ambient 30, with these recolors (15-bit RGB). The valley has it where its waterfall falls.
	 */
	private static final int[] CLIFF_MODELS = {15954, 15955, 15956, 15954};
	private static final short[][] CLIFF = {{6374, 17796}, {7431, 19909}, {8488, 21989}, {9545, 21990},
		{10602, 25126}};
	/** How many rows behind the north wall's front row the stone cliff (and no canopy) runs. */
	private static final int STONE_DEPTH = 4;
	/** Tiles of stone cliff each side of the pond's middle (the waterfall is 3 tiles wide). */
	private static final int STONE_HALF_WIDTH = 2;
	/** Half the waterfall's width (it is 3 tiles wide), 1/128 tile. */
	private static final int FALLS_HALF_WIDTH = 192;
	/**
	 * How far the flat cliff top sits below the cliff wall's top edge. At the same height the two
	 * flicker through each other; this way the cliff's own rocky lip shows on top.
	 */
	private static final int CAP_SINK = 8;
	/** How far down from the cliff's top the edge recolor reaches (a little more than CAP_SINK). */
	private static final int EDGE_BAND = 12;
	/** Edge faces darker than this (game lightness, 0-127) are recolored tan. */
	private static final int EDGE_DARK = 20;
	/** One more tile of stone on the east side, where the trees stand further in. */
	private static final int STONE_EXTRA_EAST = 1;
	/** The valley's cliff top recolor (fairy2_cliff_wall_top, 16297), 15-bit RGB. */
	private static final int VALLEY_TOP_RGB15 = 19909;
	/** cavewall_top_dark: the cave top, the same model as the valley's cliff top. */
	static final int CAVE_TOP = 1460;
	/**
	 * The valley's canopy chunks, as its layout scan shows them: the centerpiece models of
	 * fairy2_forest_top, _top2 and _top3 (16141, 16150, 16152, used about 217:78:57), in the tiles
	 * right behind the tree wall, two levels (2 x 240) above the wall's ground. Only one row is used
	 * here, so the cave tops past it stay as they are.
	 */
	private static final int[] CANOPY_CHUNKS = {16141, 16150, 16152};
	/** The dream vial (the potion you drink to leave), and the fairy ring placed in front of it. */
	private static final int DREAM_VIAL = 26276;
	/** fairyring_minorhub (object 29495): model 47197, animation light_beam_butterfly (9845), ambient 60. */
	private static final int FAIRY_RING_MODEL = 47197;
	private static final int FAIRY_RING_ANIMATION = 9845;
	private static final int FAIRY_RING_AMBIENT = 60;
	/**
	 * The mushroom circle around a fairy ring: 10_fairy_mushroom_ring_edge (14074, model 11942) on the
	 * 4 side tiles and _corner (14075, model 11941) on the 4 corner tiles, ambient 20, with these
	 * recolors (15-bit RGB). The fairy ring object itself is only the butterflies in the middle.
	 */
	private static final short[][] MUSHROOMS = {{8140, 14755}, {6026, 12641}, {1595, 17704}, {1464, 14599}};
	private static final Part MUSHROOM_EDGE = new Part(11942, 1, 20, 0, MUSHROOMS);
	private static final Part MUSHROOM_CORNER = new Part(11941, 1, 20, 0, MUSHROOMS);
	/** The bigger mushrooms in the ring's middle: 10_fairy_mushroom_ring (14073), model 11940. */
	private static final Part MUSHROOM_MIDDLE = new Part(11940, 1, 20, 0, MUSHROOMS);
	/**
	 * fairy2_waterfall_bottom (object 16302): 3 x 4 tiles, models 16078-16080 drawn together, stretched
	 * to 205/128 tall, ambient 45. About 1056 tall in the valley, which towers over the shorter NMZ
	 * walls, so it is stretched less here (dev: ::nmzmeadow fall N).
	 */
	private static final int[] WATERFALL_MODELS = {16078, 16079, 16080};
	private static final int WATERFALL_AMBIENT = 45;
	/** How many tiles in front of the vial the ring's middle sits, toward the arena's middle. */
	private static final int FAIRY_RING_TILES = 1;
	private static final int[] CANOPY_CHUNK_WEIGHTS = {217, 78, 57};
	/** One level of the valley's forest, measured: wall treetops one level up, canopy two. */
	private static final int LEVEL = 240;
	/** The cave top's own flat quad (834), reused as a raised forest floor behind the canopy. */
	private static final int CANOPY_FLOOR = 834;
	/** Canopy is merged into blocks this many tiles wide, so it's a few dozen objects, not thousands. */
	private static final int CANOPY_BLOCK = 8;

	private final Client client;
	/** Shows a hidden cave wall again, for a face no tree wall model matched. */
	private final LongConsumer unhide;
	private final List<RuneLiteObject> objects = new ArrayList<>();
	private final Map<Long, Model> models = new HashMap<>();
	/** Dev counts from the last spawn. */
	private int floorCount;
	private int waterCount;
	private int wallCount;
	/** Faces with no cave model of the same size, and faces whose best match was still too far off. */
	private int wallNoSize;
	private int wallTooFar;
	/** Average distance per vertex of the worst face that still matched, and of the best miss. */
	private float worstMatch;
	private float bestMiss = Float.MAX_VALUE;
	private int canopyTiles;
	private int ringCount;
	/** Dev: animate the fairy rings (off until we know the animation fits the model). */
	private boolean ringAnimated = true;
	private String waterfallInfo = "off";
	/** The waterfall's height stretch (128 = the model's own height; the valley uses 205). */
	private int waterfallResizeY;
	/** How tall the stone cliff and the waterfall stand above the arena floor. Dev: ::nmzmeadow cliff N. */
	private int cliffTop = 360;
	/** Dev nudge east along the wall after centering on the pond (128 = 1 tile). */
	private int waterfallShift;
	/** The waterfall's wall tile (scene x, y; fallX -1 = none), the pond's x range, and its distance. */
	private int fallX = -1;
	private int fallY;
	private int fallLo;
	private int fallHi;
	private int fallWater;
	private int stoneCount;
	private int cliffHeight;
	private int foamCount;
	private int rockCount;
	/** Cliff edge faces recolored tan (counted once per cached model). */
	private int edgeFaces;
	/** Local x range of the stone cliff's front row, to center the waterfall on it. */
	private int stoneMinX = Integer.MAX_VALUE;
	private int stoneMaxX = Integer.MIN_VALUE;
	private int canopyBlocks;
	/** Dev: rows of canopy behind the wall, and its height (1/128 tile). ::nmzmeadow canopy ROWS RISE. */
	private int canopyRows = 2;
	/** Dev: rows of raised forest floor past the canopy; the last row slopes down to the cave top. */
	private int floorRows = 3;
	private int canopyRise = 2 * LEVEL;
	/** Dev: extra drop of the wall treetops, in 1/128 tile. */
	private int topDrop;
	/** Middle of the arena in local units, or -1 when unknown. */
	private int centerX = -1;
	private int centerY = -1;
	/**
	 * How far the tree walls sit in from the cave walls' spot (1/128 tile): about the width of the floor
	 * strip the cave walls covered. Dev: ::nmzmeadow inset N.
	 */
	private int wallInset = 40;

	MeadowScenery(Client client, LongConsumer unhide)
	{
		this.client = client;
		this.unhide = unhide;
	}

	/** Places everything for the loaded dream. Call on the client thread once the scene is loaded. */
	void spawn(Set<Integer> regions, int waterTexture, boolean floor, boolean water, boolean walls,
		boolean rings, boolean waterfall)
	{
		clear();
		WorldView view = client.getTopLevelWorldView();
		Scene scene = view.getScene();
		int plane = view.getPlane();
		CollisionData[] maps = view.getCollisionMaps();
		Tile[][] tiles = scene.getTiles()[plane];
		int[][] flags = maps == null || maps[plane] == null ? null : maps[plane].getFlags();
		boolean[][] wet = new boolean[tiles.length][];
		boolean[][] wall = new boolean[tiles.length][];
		for (int x = 0; x < tiles.length; x++)
		{
			wet[x] = new boolean[tiles[x].length];
			wall[x] = new boolean[tiles[x].length];
			for (int y = 0; y < tiles[x].length; y++)
			{
				Tile tile = tiles[x][y];
				wet[x][y] = tile != null && NmzThemesPlugin.hasTexture(tile, waterTexture);
				wall[x][y] = tile != null && hasCaveFace(tile);
			}
		}
		findCenter(tiles, flags, plane, regions);
		fallX = -1;
		if (waterfall)
		{
			findWaterfall(tiles, wall, wet, plane, regions);
		}
		int[][] wallDist = walls ? wallDistance(wall) : null;
		List<int[]> canopy = new ArrayList<>();
		boolean[][] caveTop = new boolean[tiles.length][];
		for (int x = 0; x < tiles.length; x++)
		{
			caveTop[x] = new boolean[tiles[x].length];
			for (int y = 0; y < tiles[x].length; y++)
			{
				caveTop[x][y] = tiles[x][y] != null && hasCaveTop(tiles[x][y]);
			}
		}

		for (int x = 0; x < tiles.length; x++)
		{
			for (int y = 0; y < tiles[x].length; y++)
			{
				Tile tile = tiles[x][y];
				if (tile == null)
				{
					continue;
				}
				LocalPoint lp = tile.getLocalLocation();
				WorldPoint wp = WorldPoint.fromLocalInstance(client, lp, plane);
				if (!regions.contains(wp.getRegionID()))
				{
					continue;
				}
				Random random = new Random(wp.getX() * 73_856_093L ^ wp.getY() * 19_349_663L);
				if (rings)
				{
					fairyRings(tile, plane);
				}
				if (walls)
				{
					swapWalls(tile, plane, nearWaterfall(x, y));
					if (capTile(x, y)
						|| caveTop[x][y] && wallDist[x][y] > 0 && wallDist[x][y] <= canopyRows + floorRows)
					{
						canopy.add(new int[]{x, y});
					}
				}
				if (wet[x][y])
				{
					if (water)
					{
						waterPlant(tile, waterTexture, lp, plane, random, isShore(wet, x, y));
					}
					continue;
				}
				boolean open = flags != null && x < flags.length && y < flags[x].length
					&& (flags[x][y] & CollisionDataFlag.BLOCK_MOVEMENT_FULL) == 0;
				if (floor && open && !hasGameObject(tile) && !NmzThemesPlugin.hasLava(tile)
					&& random.nextInt(100) < FLOOR_PERCENT)
				{
					// Floor cover turns in quarter turns, like ground decorations do.
					place(pick(FLOOR, random), 0, lp, plane, random.nextInt(4) * 512, 0, 0);
					floorCount++;
				}
			}
		}
		if (walls)
		{
			buildCanopy(view, plane, canopy, wallDist, caveTop);
		}
		waterfallInfo = "off";
		if (waterfall)
		{
			waterfall(tiles, plane);
		}
		if (water)
		{
			pondRocks(tiles, wet, plane, regions);
		}
	}

	/**
	 * The valley's waterfall against the north wall, at the straight stretch closest to the pond there
	 * (with the most water in front of it), its top toward the wall and its foot toward the arena.
	 */
	private void findWaterfall(Tile[][] tiles, boolean[][] wall, boolean[][] wet, int plane, Set<Integer> regions)
	{
		fallX = -1;
		if (centerX < 0)
		{
			return;
		}
		int[][] toWater = wallDistance(wet);
		int bestX = -1;
		int bestY = -1;
		int bestStepX = 0;
		int bestStepY = 0;
		int best = Integer.MAX_VALUE;
		for (int x = 1; x < tiles.length - 1; x++)
		{
			for (int y = 1; y < tiles[x].length - 1; y++)
			{
				Tile tile = tiles[x][y];
				if (!wall[x][y] || tile == null || hasLever(tile))
				{
					continue;
				}
				LocalPoint lp = tile.getLocalLocation();
				if (!regions.contains(WorldPoint.fromLocalInstance(client, lp, plane).getRegionID()))
				{
					continue;
				}
				int dx = centerX - lp.getX();
				int dy = centerY - lp.getY();
				int stepX = Math.abs(dx) > Math.abs(dy) ? Integer.signum(dx) : 0;
				int stepY = stepX == 0 ? Integer.signum(dy) : 0;
				// North wall only: the arena's middle is south of it.
				if (stepY != -1)
				{
					continue;
				}
				// A straight wall: wall on both sides along it, open in front.
				if (!wall[x - stepY][y - stepX] || !wall[x + stepY][y + stepX] || wall[x + stepX][y + stepY])
				{
					continue;
				}
				// Closest to the water first, then the most water in the 5 x 3 tiles in front.
				int score = toWater[x][y] * 100 - wetInFront(wet, x, y, stepX, stepY);
				if (score >= best)
				{
					continue;
				}
				best = score;
				bestX = x;
				bestY = y;
				bestStepX = stepX;
				bestStepY = stepY;
			}
		}
		if (bestX < 0)
		{
			return;
		}
		// The pond's stretch along the wall, to center the waterfall on it.
		int lo = bestX;
		int hi = bestX;
		while (lo > 0 && pondColumn(wet, lo - 1, bestY))
		{
			lo--;
		}
		while (hi < tiles.length - 1 && pondColumn(wet, hi + 1, bestY))
		{
			hi++;
		}
		fallX = bestX;
		fallY = bestY;
		fallLo = lo;
		fallHi = hi;
		fallWater = toWater[bestX][bestY];
	}

	/**
	 * Whether a tile is part of the stone cliff around the waterfall: 5 tiles of the north wall at the
	 * pond's middle, as the valley has stone cliff (not trees) where its waterfall falls. The tree line
	 * runs right up to it on both sides.
	 */
	private boolean nearWaterfall(int x, int y)
	{
		int mid = (fallLo + fallHi) / 2;
		return fallX >= 0 && x >= mid - STONE_HALF_WIDTH && x <= mid + STONE_HALF_WIDTH + STONE_EXTRA_EAST
			&& y >= fallY - 1 && y <= fallY + STONE_DEPTH;
	}

	/** The waterfall at the spot findWaterfall picked, its top toward the wall. */
	private void waterfall(Tile[][] tiles, int plane)
	{
		waterfallInfo = "no spot";
		if (fallX < 0)
		{
			return;
		}
		int bestX = fallX;
		int bestY = fallY;
		int bestStepX = 0;
		int bestStepY = -1;
		ModelData[] parts = new ModelData[WATERFALL_MODELS.length];
		for (int i = 0; i < parts.length; i++)
		{
			parts[i] = client.loadModelData(WATERFALL_MODELS[i]);
			if (parts[i] == null)
			{
				waterfallInfo = "model " + WATERFALL_MODELS[i] + " didn't load";
				return;
			}
		}
		ModelData src = client.mergeModels(parts);
		// Turn it so its top (the highest part) is toward the wall.
		int turns = 0;
		double bestBack = Double.MAX_VALUE;
		for (int t = 0; t < 4; t++)
		{
			ModelData d = turned(src, t);
			float[] xs = d.getVerticesX();
			float[] ys = d.getVerticesY();
			float[] zs = d.getVerticesZ();
			float top = 0;
			for (int i = 0; i < d.getVerticesCount(); i++)
			{
				top = Math.min(top, ys[i]);
			}
			double sum = 0;
			int n = 0;
			for (int i = 0; i < d.getVerticesCount(); i++)
			{
				if (ys[i] < top * 0.6f)
				{
					sum += xs[i] * bestStepX + zs[i] * bestStepY;
					n++;
				}
			}
			double back = n == 0 ? 0 : sum / n;
			if (back < bestBack)
			{
				bestBack = back;
				turns = t;
			}
		}
		ModelData d = turned(src, turns).cloneColors();
		// Stretched so its top meets the cliff top, unless set by hand.
		int stretch = waterfallResizeY;
		if (stretch <= 0)
		{
			float top = 0;
			float[] ys = d.getVerticesY();
			for (int i = 0; i < d.getVerticesCount(); i++)
			{
				top = Math.min(top, ys[i]);
			}
			stretch = top < 0 ? Math.round(128f * cliffTop / -top) : 128;
		}
		d.scale(128, stretch, 128);
		// Its back edge sits at the middle of the wall tile, so the top tucks into the tree wall.
		float back = 0;
		float minX = Float.MAX_VALUE;
		float maxX = -Float.MAX_VALUE;
		float[] xs = d.getVerticesX();
		float[] zs = d.getVerticesZ();
		for (int i = 0; i < d.getVerticesCount(); i++)
		{
			back = Math.max(back, -(xs[i] * bestStepX + zs[i] * bestStepY));
			minX = Math.min(minX, xs[i]);
			maxX = Math.max(maxX, xs[i]);
		}
		Model model = d.light(64 + WATERFALL_AMBIENT, 768, ModelData.DEFAULT_X, ModelData.DEFAULT_Y,
			ModelData.DEFAULT_Z);
		// Slide it along the wall to the middle of the stone cliff's front faces (not counting the extra
		// column on the right), with the model's own middle there: it isn't drawn centered on its origin.
		LocalPoint wallTile = tiles[bestX][bestY].getLocalLocation();
		int middle = stoneMinX <= stoneMaxX ? (stoneMinX + stoneMaxX) / 2
			: wallTile.getX() + (fallLo + fallHi - 2 * bestX) * 64;
		int along = middle - wallTile.getX() - Math.round((minX + maxX) / 2) + waterfallShift;
		LocalPoint lp = wallTile.plus(along, 0);
		int shift = Math.round(back);
		RuneLiteObject obj = client.createRuneLiteObject();
		obj.setModel(model);
		obj.setLocation(lp.plus(bestStepX * shift, bestStepY * shift), plane);
		obj.setActive(true);
		objects.add(obj);
		// Foam where the falls hit the pond: a big patch at the foot, two small ones drifting off it.
		float front = 0;
		for (int i = 0; i < d.getVerticesCount(); i++)
		{
			front = Math.max(front, xs[i] * bestStepX + zs[i] * bestStepY);
		}
		LocalPoint foot = lp.plus(bestStepX * (shift + Math.round(front) - FOAM_BACK),
			bestStepY * (shift + Math.round(front) - FOAM_BACK));
		int foam = 0;
		foam += animated(FOAM_MODEL, FOAM_BIG, NONE, 80, 80, FOAM_ANIMATION, foot, plane, 0) ? 1 : 0;
		foam += animated(FOAM_MODEL, FOAM_SMALL, NONE, 80, 80, FOAM_ANIMATION,
			foot.plus(-128 * bestStepY + 64 * bestStepX, 128 * bestStepX + 64 * bestStepY), plane, 512) ? 1 : 0;
		foam += animated(FOAM_MODEL, FOAM_SMALL, NONE, 80, 80, FOAM_ANIMATION,
			foot.plus(144 * bestStepY + 80 * bestStepX, -144 * bestStepX + 80 * bestStepY), plane, 1536) ? 1 : 0;
		foamCount = foam;
		waterfallInfo = "at wall tile " + bestX + "," + bestY + ", " + fallWater
			+ " tiles from water, pond tiles " + fallLo + ".." + fallHi + ", stone walls " + stoneCount
			+ " (front x " + stoneMinX / 128 + ".." + stoneMaxX / 128 + ", "
			+ cliffHeight + " tall), slid " + along + ", turns " + turns + ", back " + shift + ", stretch "
			+ stretch + ", cliff top " + cliffTop + ", foam " + foamCount;
	}

	/** Whether there is water in this column of the 3 tiles south of the north wall's row y. */
	private static boolean pondColumn(boolean[][] wet, int x, int y)
	{
		for (int out = 1; out <= 3; out++)
		{
			if (y - out >= 0 && y - out < wet[x].length && wet[x][y - out])
			{
				return true;
			}
		}
		return false;
	}

	/** Dev: slides the waterfall east (or west, if negative) along the wall (128 = 1 tile). */
	void setWaterfallShift(int shift)
	{
		waterfallShift = shift;
	}

	/** Water tiles in the 5 x 3 tiles in front of a wall tile. */
	private static int wetInFront(boolean[][] wet, int x, int y, int stepX, int stepY)
	{
		int count = 0;
		for (int along = -2; along <= 2; along++)
		{
			for (int out = 1; out <= 3; out++)
			{
				int tx = x + stepX * out + stepY * along;
				int ty = y + stepY * out + stepX * along;
				if (tx >= 0 && tx < wet.length && ty >= 0 && ty < wet[tx].length && wet[tx][ty])
				{
					count++;
				}
			}
		}
		return count;
	}

	/** Dev: the waterfall's height stretch (128 = the model's own height, 0 = meet the cliff top). */
	void setWaterfallResize(int resizeY)
	{
		waterfallResizeY = Math.max(0, resizeY);
	}

	/** Dev: how tall the stone cliff and the waterfall stand. */
	void setCliffTop(int top)
	{
		cliffTop = Math.max(32, top);
	}

	private static boolean hasLever(Tile tile)
	{
		WallObject w = tile.getWallObject();
		if (w != null && w.getId() == LEVER_FACE)
		{
			return true;
		}
		for (GameObject g : tile.getGameObjects())
		{
			if (g != null && g.getId() == LEVER_FACE)
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * The middle of the arena: the average of its open floor tiles. Tree walls are moved toward it,
	 * off the strip of floor the cave walls used to cover.
	 */
	private void findCenter(Tile[][] tiles, int[][] flags, int plane, Set<Integer> regions)
	{
		long sumX = 0;
		long sumY = 0;
		int count = 0;
		for (int x = 0; x < tiles.length && flags != null && x < flags.length; x++)
		{
			for (int y = 0; y < tiles[x].length && y < flags[x].length; y++)
			{
				Tile tile = tiles[x][y];
				if (tile == null || (flags[x][y] & CollisionDataFlag.BLOCK_MOVEMENT_FULL) != 0)
				{
					continue;
				}
				LocalPoint lp = tile.getLocalLocation();
				if (!regions.contains(WorldPoint.fromLocalInstance(client, lp, plane).getRegionID()))
				{
					continue;
				}
				sumX += lp.getX();
				sumY += lp.getY();
				count++;
			}
		}
		centerX = count == 0 ? -1 : (int) (sumX / count);
		centerY = count == 0 ? -1 : (int) (sumY / count);
	}

	/** How far (1/128 tile) to move a wall piece toward the middle of the arena: {x, y}. */
	private int[] inward(LocalPoint lp)
	{
		if (centerX < 0 || wallInset == 0)
		{
			return new int[]{0, 0};
		}
		double dx = centerX - lp.getX();
		double dy = centerY - lp.getY();
		double len = Math.max(1, Math.sqrt(dx * dx + dy * dy));
		return new int[]{(int) Math.round(dx / len * wallInset), (int) Math.round(dy / len * wallInset)};
	}

	/** Dev: how far the tree walls move toward the arena (128 = 1 tile). */
	void setWallInset(int inset)
	{
		wallInset = inset;
	}

	void clear()
	{
		for (RuneLiteObject obj : objects)
		{
			obj.setActive(false);
		}
		objects.clear();
		floorCount = 0;
		waterCount = 0;
		wallCount = 0;
		wallNoSize = 0;
		wallTooFar = 0;
		worstMatch = 0;
		bestMiss = Float.MAX_VALUE;
		canopyTiles = 0;
		ringCount = 0;
		stoneCount = 0;
		foamCount = 0;
		rockCount = 0;
		stoneMinX = Integer.MAX_VALUE;
		stoneMaxX = Integer.MIN_VALUE;
		canopyBlocks = 0;
	}

	String status()
	{
		return "inset " + wallInset + ", floor " + floorCount + ", water " + waterCount + ", wall pieces " + wallCount
			+ " (worst " + String.format("%.1f", worstMatch) + " per vertex), unmatched: " + wallNoSize
			+ " no size match, " + wallTooFar + " too far"
			+ (wallTooFar > 0 ? String.format(" (best %.1f)", bestMiss) : "") + ", canopy " + canopyTiles
			+ " tiles in " + canopyBlocks + " blocks (rows " + canopyRows + ", rise " + canopyRise + ", floor "
			+ floorRows + "), fairy rings " + ringCount + ", pond rocks " + rockCount + ", cliff edge faces "
			+ edgeFaces + ", waterfall " + waterfallInfo;
	}

	private void waterPlant(Tile tile, int waterTexture, LocalPoint lp, int plane, Random random, boolean shore)
	{
		// A point on the water part of the tile: shore tiles are only partly water.
		int[] at = waterPoint(tile, waterTexture, random);
		if (at == null)
		{
			return;
		}
		if (shore && random.nextInt(RUSH_ONE_IN) == 0)
		{
			place(pick(RUSHES, random), 0, lp, plane, random.nextInt(4) * 512, at[0], at[1]);
			waterCount++;
		}
		else if (random.nextInt(shore ? SHORE_LILY_ONE_IN : LILY_ONE_IN) == 0)
		{
			place(pick(LILIES, random), 0, lp, plane, random.nextInt(2048), at[0], at[1]);
			waterCount++;
		}
	}

	/**
	 * A random point on the tile's water, as an offset from the tile's middle, or null if the tile
	 * has no water. A fully painted water tile can take any point near its middle; a shore tile's
	 * point is inside one of its water triangles, so plants stay off the floor beside the water.
	 */
	private int[] waterPoint(Tile tile, int waterTexture, Random random)
	{
		SceneTilePaint paint = tile.getSceneTilePaint();
		if (paint != null && paint.getTexture() == waterTexture)
		{
			return new int[]{random.nextInt(65) - 32, random.nextInt(65) - 32};
		}
		SceneTileModel model = tile.getSceneTileModel();
		int[] textures = model == null ? null : model.getTriangleTextureId();
		if (textures == null)
		{
			return null;
		}
		List<Integer> water = new ArrayList<>();
		for (int i = 0; i < textures.length; i++)
		{
			if (textures[i] == waterTexture)
			{
				water.add(i);
			}
		}
		if (water.isEmpty())
		{
			return null;
		}
		int t = water.get(random.nextInt(water.size()));
		int[] vx = model.getVertexX();
		int[] vz = model.getVertexZ();
		int a = model.getFaceX()[t];
		int b = model.getFaceY()[t];
		int c = model.getFaceZ()[t];
		// A point well inside the triangle, not on its edge.
		float u = 0.2f + random.nextFloat() * 0.6f;
		float w = 0.2f + random.nextFloat() * (0.8f - u);
		float x = vx[a] + u * (vx[b] - vx[a]) + w * (vx[c] - vx[a]);
		float z = vz[a] + u * (vz[b] - vz[a]) + w * (vz[c] - vz[a]);
		LocalPoint lp = tile.getLocalLocation();
		// The vertices are scene coordinates; if they look tile-relative, measure from the tile's corner.
		boolean relative = vx[a] < 256 && vz[a] < 256 && lp.getX() > 256;
		int middleX = relative ? 64 : lp.getX();
		int middleZ = relative ? 64 : lp.getY();
		return new int[]{Math.round(x) - middleX, Math.round(z) - middleZ};
	}

	/**
	 * A few of the valley's small rocks with ripples, on open water away from the shore and from each
	 * other. The spots are fixed per arena (seeded by the tiles), so they don't move between dreams.
	 */
	private void pondRocks(Tile[][] tiles, boolean[][] wet, int plane, Set<Integer> regions)
	{
		List<int[]> open = new ArrayList<>();
		for (int x = 0; x < tiles.length; x++)
		{
			for (int y = 0; y < tiles[x].length; y++)
			{
				if (wet[x][y] && tiles[x][y] != null && !isShore(wet, x, y) && !nearWaterfall(x, y + 1)
					&& regions.contains(WorldPoint.fromLocalInstance(client, tiles[x][y].getLocalLocation(), plane)
						.getRegionID()))
				{
					open.add(new int[]{x, y});
				}
			}
		}
		Random random = new Random(open.size() * 7_919L);
		List<int[]> chosen = new ArrayList<>();
		for (int tries = 0; tries < 200 && chosen.size() < POND_ROCKS && !open.isEmpty(); tries++)
		{
			int[] spot = open.get(random.nextInt(open.size()));
			boolean clear = true;
			for (int[] c : chosen)
			{
				clear &= Math.max(Math.abs(c[0] - spot[0]), Math.abs(c[1] - spot[1])) >= POND_ROCK_SPACING;
			}
			if (!clear)
			{
				continue;
			}
			// The turn is drawn right after the spot, as before, so the same rocks are picked.
			chosen.add(new int[]{spot[0], spot[1], random.nextInt(4) * 512});
		}
		// The west one of the rocks in front of the falls is left out; it crowds the falls.
		int[] westFalls = null;
		for (int[] c : chosen)
		{
			if (inFrontOfFalls(c[0], c[1]) && (westFalls == null || c[0] < westFalls[0]))
			{
				westFalls = c;
			}
		}
		for (int[] c : chosen)
		{
			if (c == westFalls)
			{
				continue;
			}
			if (animated(POND_ROCK_MODEL, POND_ROCK_SIZE, POND_ROCK, 0, 0, POND_ROCK_ANIMATION,
				tiles[c[0]][c[1]].getLocalLocation(), plane, c[2]))
			{
				rockCount++;
			}
		}
	}

	/** A pond tile in front of the waterfall, within a few tiles of it. */
	private boolean inFrontOfFalls(int x, int y)
	{
		int mid = (fallLo + fallHi) / 2;
		return fallX >= 0 && Math.abs(x - mid) <= FALLS_ROCK_REACH && y < fallY && y >= fallY - FALLS_ROCK_REACH - 1;
	}

	/** Places a model at a size (128 = its own), recolored and lit, playing an animation on a loop. */
	private boolean animated(int modelId, int size, short[][] recolors, int ambient, int contrast, int animation,
		LocalPoint lp, int plane, int orientation)
	{
		ModelData src = client.loadModelData(modelId);
		if (src == null)
		{
			return false;
		}
		ModelData d = src.shallowCopy().cloneVertices().cloneColors();
		if (size != 128)
		{
			d.scale(size, size, size);
		}
		MeadowPalette.recolorRgb15(d.getFaceColors(), recolors);
		Model model = d.light(64 + ambient, 768 + contrast * 25, ModelData.DEFAULT_X, ModelData.DEFAULT_Y,
			ModelData.DEFAULT_Z);
		RuneLiteObject obj = client.createRuneLiteObject();
		obj.setModel(model);
		AnimationController anim = new AnimationController(client, animation);
		anim.setOnFinished(AnimationController::loop);
		obj.setAnimationController(anim);
		obj.setLocation(lp, plane);
		obj.setOrientation(orientation);
		obj.setActive(true);
		objects.add(obj);
		return true;
	}

	/** True if a water tile touches a tile that isn't water. */
	private static boolean isShore(boolean[][] wet, int x, int y)
	{
		int[][] near = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
		for (int[] d : near)
		{
			int nx = x + d[0];
			int ny = y + d[1];
			if (nx >= 0 && nx < wet.length && ny >= 0 && ny < wet[nx].length && !wet[nx][ny])
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * Replaces each cave wall face on this tile with the valley's tree wall. Which of the 3 cave models
	 * a face uses, and how it is turned, is read from the face itself: its vertices are compared with
	 * each cave model at each quarter turn, and the tree wall model from the same slot, turned the same
	 * way, goes in its place.
	 */
	private void swapWalls(Tile tile, int plane, boolean stone)
	{
		WallObject w = tile.getWallObject();
		if (w != null && isCaveFace(w.getId()))
		{
			boolean ok = swapWall(w.getRenderable1(), w.getLocalLocation(), plane, stone);
			ok &= swapWall(w.getRenderable2(), w.getLocalLocation(), plane, stone);
			if (!ok)
			{
				unhide.accept(w.getHash());
			}
		}
		for (GameObject g : tile.getGameObjects())
		{
			if (g != null && isCaveFace(g.getId()) && !swapWall(g.getRenderable(), g.getLocalLocation(), plane, stone))
			{
				unhide.accept(g.getHash());
			}
		}
	}

	/**
	 * Returns false if the face couldn't be matched (it stays a cave wall then). A stone face becomes
	 * the valley's stone cliff wall where the cave wall stood, with no treetops.
	 */
	private boolean swapWall(Renderable r, LocalPoint lp, int plane, boolean stone)
	{
		if (r == null)
		{
			return true;
		}
		if (!(r instanceof Model))
		{
			wallNoSize++;
			return false;
		}
		Model m = (Model) r;
		int n = m.getVerticesCount();
		float[] mx = m.getVerticesX();
		float[] mz = m.getVerticesZ();
		int bestSlot = -1;
		int bestTurns = 0;
		float best = Float.MAX_VALUE;
		for (int slot = 0; slot < CAVE_FACE_MODELS.length; slot++)
		{
			ModelData src = client.loadModelData(CAVE_FACE_MODELS[slot]);
			if (src == null || src.getVerticesCount() != n)
			{
				continue;
			}
			for (int turns = 0; turns < 4; turns++)
			{
				ModelData d = turned(src, turns);
				float[] dx = d.getVerticesX();
				float[] dz = d.getVerticesZ();
				float err = 0;
				for (int v = 0; v < n && err < best; v++)
				{
					err += Math.abs(mx[v] - dx[v]) + Math.abs(mz[v] - dz[v]);
				}
				if (err < best)
				{
					best = err;
					bestSlot = slot;
					bestTurns = turns;
				}
			}
		}
		if (bestSlot < 0)
		{
			wallNoSize++;
			return false;
		}
		// A match is off by at most a few units per vertex (rounding); anything more isn't this model.
		float perVertex = best / Math.max(1, n);
		if (perVertex > 4f)
		{
			wallTooFar++;
			bestMiss = Math.min(bestMiss, perVertex);
			return false;
		}
		if (stone)
		{
			// Stacked up to the raised floor behind it, like the valley's cliff, which stands two levels tall.
			Part cliff = new Part(CLIFF_MODELS[bestSlot], 1, FOREST_AMBIENT, 0, CLIFF);
			int height = Math.max(32, modelHeight(CLIFF_MODELS[bestSlot]));
			// The top piece overlaps the one below, so the cliff ends exactly at cliffTop.
			for (int up = 0; ; up += height)
			{
				boolean last = up + height >= cliffTop;
				RuneLiteObject piece = last ? placeModel(cliffTopPiece(cliff, bestTurns), lp, plane)
					: place(cliff, bestTurns, lp, plane, 0, 0, 0);
				if (piece == null)
				{
					wallNoSize++;
					return false;
				}
				piece.setZ(piece.getZ() - Math.max(0, Math.min(up, cliffTop - height)));
				if (last)
				{
					break;
				}
			}
			cliffHeight = height;
			if (lp.getSceneY() == fallY && lp.getSceneX() - (fallLo + fallHi) / 2 <= STONE_HALF_WIDTH)
			{
				stoneMinX = Math.min(stoneMinX, lp.getX());
				stoneMaxX = Math.max(stoneMaxX, lp.getX());
			}
			worstMatch = Math.max(worstMatch, perVertex);
			wallCount++;
			stoneCount++;
			return true;
		}
		int[] in = inward(lp);
		if (place(new Part(FOREST_MODELS[bestSlot], 1, FOREST_AMBIENT, 0, NONE), bestTurns, lp, plane, 0, in[0],
			in[1]) == null)
		{
			wallNoSize++;
			return false;
		}
		placeTop(bestSlot, bestTurns, lp, plane, in);
		if (in[0] != 0 || in[1] != 0)
		{
			// A second row of trees where the cave wall stood, filling the gap the moved row leaves.
			place(new Part(FOREST_MODELS[bestSlot], 1, FOREST_AMBIENT, 0, NONE), bestTurns, lp, plane, 0, 0, 0);
			placeTop(bestSlot, bestTurns, lp, plane, new int[]{0, 0});
		}
		worstMatch = Math.max(worstMatch, perVertex);
		wallCount++;
		return true;
	}

	/** A cave wall face: the plain one or the lever's wall. */
	static boolean isCaveFace(int id)
	{
		return id == CAVE_FACE || id == LEVER_FACE;
	}

	static boolean hasCaveFace(Tile tile)
	{
		if (tile.getWallObject() != null && isCaveFace(tile.getWallObject().getId()))
		{
			return true;
		}
		for (GameObject g : tile.getGameObjects())
		{
			if (g != null && isCaveFace(g.getId()))
			{
				return true;
			}
		}
		return false;
	}

	private static boolean hasGameObject(Tile tile)
	{
		for (GameObject g : tile.getGameObjects())
		{
			if (g != null)
			{
				return true;
			}
		}
		return false;
	}

	private static Part pick(Part[] parts, Random random)
	{
		int total = 0;
		for (Part p : parts)
		{
			total += p.weight;
		}
		int roll = random.nextInt(total);
		for (Part p : parts)
		{
			roll -= p.weight;
			if (roll < 0)
			{
				return p;
			}
		}
		return parts[parts.length - 1];
	}

	/** A fairy ring in front of each dream vial on this tile. */
	private void fairyRings(Tile tile, int plane)
	{
		for (GameObject g : tile.getGameObjects())
		{
			fairyRing(g, plane);
		}
	}

	/**
	 * A fairy ring in front of a dream vial: the mushroom circle on the 3x3 tiles around a middle tile
	 * a little toward the arena's middle, and the butterflies on the middle tile. The vials can show up
	 * after the scene has loaded, so the plugin also calls this when one spawns.
	 */
	String fairyRing(GameObject g, int plane)
	{
		if (g == null || g.getId() != DREAM_VIAL)
		{
			return null;
		}
		LocalPoint vial = g.getLocalLocation();
		// Step straight along whichever axis points most toward the arena's middle, so the ring
		// lines up with the tiles.
		int stepX = 0;
		int stepY = 0;
		if (centerX >= 0)
		{
			int dx = centerX - vial.getX();
			int dy = centerY - vial.getY();
			if (Math.abs(dx) > Math.abs(dy))
			{
				stepX = Integer.signum(dx);
			}
			else
			{
				stepY = Integer.signum(dy);
			}
		}
		LocalPoint middle = vial.plus(stepX * FAIRY_RING_TILES * 128, stepY * FAIRY_RING_TILES * 128);
		int pieces = 0;
		float[] radii = ringRadii();
		if (place(MUSHROOM_MIDDLE, 0, middle, plane, 0, 0, 0) != null)
		{
			pieces++;
		}
		for (int tx = -1; tx <= 1; tx++)
		{
			for (int ty = -1; ty <= 1; ty++)
			{
				if (tx == 0 && ty == 0)
				{
					continue;
				}
				boolean corner = tx != 0 && ty != 0;
				Part part = corner ? MUSHROOM_CORNER : MUSHROOM_EDGE;
				int turns = corner && radii != null ? cornerTurns(tx, ty, radii) : ringTurns(part, tx, ty);
				if (place(part, turns, middle.plus(tx * 128, ty * 128), plane, 0, 0, 0) != null)
				{
					pieces++;
				}
			}
		}
		RuneLiteObject ring = place(new Part(FAIRY_RING_MODEL, 1, FAIRY_RING_AMBIENT, 0, NONE), 0, middle, plane,
			0, 0, 0);
		if (ring != null && ringAnimated)
		{
			AnimationController anim = new AnimationController(client, FAIRY_RING_ANIMATION);
			anim.setOnFinished(AnimationController::loop);
			ring.setAnimationController(anim);
		}
		ringCount++;
		return "placed (" + ringCount + " total), middle " + middle.getX() + "," + middle.getY() + ", vial at "
			+ vial.getX() + "," + vial.getY() + (centerX < 0 ? ", no arena middle" : "") + ", mushroom pieces "
			+ pieces + " of 9, butterflies " + (ring != null) + ", animated " + ringAnimated;
	}

	/**
	 * The quarter turn that fits a mushroom piece to its tile (tx, ty from the ring's middle): the one
	 * that keeps its mushrooms closest to one even distance from the middle, the way a circle does.
	 */
	/**
	 * The two ring sizes (inner and outer circle, distance from the middle), read from an edge piece
	 * that ringTurns already fits right: its mushrooms split into two groups by distance. Null if the
	 * model didn't load.
	 */
	private float[] ringRadii()
	{
		ModelData src = client.loadModelData(MUSHROOM_EDGE.model);
		if (src == null || src.getVerticesCount() < 2)
		{
			return null;
		}
		ModelData d = turned(src, ringTurns(MUSHROOM_EDGE, 1, 0));
		int n = d.getVerticesCount();
		float[] r = new float[n];
		for (int i = 0; i < n; i++)
		{
			r[i] = (float) Math.hypot(128 + d.getVerticesX()[i], d.getVerticesZ()[i]);
		}
		Arrays.sort(r);
		int split = 1;
		for (int i = 1; i < n; i++)
		{
			if (r[i] - r[i - 1] > r[split] - r[split - 1])
			{
				split = i;
			}
		}
		return new float[]{mean(r, 0, split), mean(r, split, n)};
	}

	private static float mean(float[] v, int from, int to)
	{
		float sum = 0;
		for (int i = from; i < to; i++)
		{
			sum += v[i];
		}
		return sum / Math.max(1, to - from);
	}

	/** The quarter turn that puts a corner piece's mushrooms on the two circles the edges draw. */
	private int cornerTurns(int tx, int ty, float[] radii)
	{
		ModelData src = client.loadModelData(MUSHROOM_CORNER.model);
		if (src == null)
		{
			return 0;
		}
		int best = 0;
		double bestErr = Double.MAX_VALUE;
		for (int turns = 0; turns < 4; turns++)
		{
			ModelData d = turned(src, turns);
			double err = 0;
			for (int i = 0; i < d.getVerticesCount(); i++)
			{
				double r = Math.hypot(tx * 128 + d.getVerticesX()[i], ty * 128 + d.getVerticesZ()[i]);
				err += Math.min(Math.abs(r - radii[0]), Math.abs(r - radii[1]));
			}
			if (err < bestErr)
			{
				bestErr = err;
				best = turns;
			}
		}
		return best;
	}

	private int ringTurns(Part part, int tx, int ty)
	{
		ModelData src = client.loadModelData(part.model);
		if (src == null)
		{
			return 0;
		}
		int best = 0;
		double bestSpread = Double.MAX_VALUE;
		for (int turns = 0; turns < 4; turns++)
		{
			ModelData d = turned(src, turns);
			float[] xs = d.getVerticesX();
			float[] zs = d.getVerticesZ();
			int n = d.getVerticesCount();
			double sum = 0;
			double sumSq = 0;
			for (int i = 0; i < n; i++)
			{
				double r = Math.hypot(tx * 128 + xs[i], ty * 128 + zs[i]);
				sum += r;
				sumSq += r * r;
			}
			double mean = sum / Math.max(1, n);
			double spread = sumSq / Math.max(1, n) - mean * mean;
			if (spread < bestSpread)
			{
				bestSpread = spread;
				best = turns;
			}
		}
		return best;
	}

	private static boolean hasCaveTop(Tile tile)
	{
		for (GameObject g : tile.getGameObjects())
		{
			if (g != null && g.getId() == CAVE_TOP)
			{
				return true;
			}
		}
		return false;
	}

	/** Each tile's distance in tiles (8 directions, as the valley scan measured it) to the nearest cave wall. */
	private static int[][] wallDistance(boolean[][] wall)
	{
		int[][] dist = new int[wall.length][];
		ArrayDeque<int[]> queue = new ArrayDeque<>();
		for (int x = 0; x < wall.length; x++)
		{
			dist[x] = new int[wall[x].length];
			for (int y = 0; y < wall[x].length; y++)
			{
				dist[x][y] = wall[x][y] ? 0 : Integer.MAX_VALUE;
				if (wall[x][y])
				{
					queue.add(new int[]{x, y});
				}
			}
		}
		while (!queue.isEmpty())
		{
			int[] p = queue.poll();
			for (int dx = -1; dx <= 1; dx++)
			{
				for (int dy = -1; dy <= 1; dy++)
				{
					int nx = p[0] + dx;
					int ny = p[1] + dy;
					if (nx >= 0 && nx < dist.length && ny >= 0 && ny < dist[nx].length
						&& dist[nx][ny] > dist[p[0]][p[1]] + 1)
					{
						dist[nx][ny] = dist[p[0]][p[1]] + 1;
						queue.add(new int[]{nx, ny});
					}
				}
			}
		}
		return dist;
	}

	/**
	 * A row of canopy chunks along the back of the tree wall, two levels up like the valley's, on a
	 * raised forest floor in the chunks' own color that runs a few rows past them and slopes back down
	 * to the cave top. The floor's corners are shared between tiles, so it has no steps or seams.
	 * Merged into blocks of tiles; each block is one object.
	 */
	private void buildCanopy(WorldView view, int plane, List<int[]> spots, int[][] wallDist, boolean[][] caveTop)
	{
		ModelData floorSrc = client.loadModelData(CANOPY_FLOOR);
		ModelData chunkSrc = client.loadModelData(CANOPY_CHUNKS[0]);
		short floorColor = (short) (chunkSrc == null ? 0 : mostCommonColor(chunkSrc));
		// Above the stone cliff the raised floor is the valley's tan cliff top instead of forest.
		short stoneTop = (short) MeadowPalette.fromRgb15(VALLEY_TOP_RGB15);
		Map<Long, List<ModelData>> blocks = new HashMap<>();
		for (int[] spot : spots)
		{
			int x = spot[0];
			int y = spot[1];
			int ax = x / CANOPY_BLOCK * CANOPY_BLOCK;
			int ay = y / CANOPY_BLOCK * CANOPY_BLOCK;
			LocalPoint anchor = new LocalPoint(ax * 128 + 64, ay * 128 + 64, view);
			LocalPoint here = new LocalPoint(x * 128 + 64, y * 128 + 64, view);
			int rise = Perspective.getTileHeight(client, here, plane) - Perspective.getTileHeight(client, anchor,
				plane);
			List<ModelData> parts = blocks.computeIfAbsent((long) ax << 32 | ay, k -> new ArrayList<>());
			boolean stone = capTile(x, y);
			if (floorSrc != null)
			{
				parts.add(floorTile(floorSrc, stone ? stoneTop : floorColor, x, y, wallDist, caveTop)
					.translate((x - ax) * 128, rise, (y - ay) * 128));
			}
			if (!stone && wallDist[x][y] <= canopyRows)
			{
				Random random = new Random(x * 73_856_093L ^ y * 19_349_663L);
				ModelData src = client.loadModelData(pickChunk(random));
				if (src != null)
				{
					parts.add(turned(src, random.nextInt(4)).translate((x - ax) * 128, rise - canopyRise,
						(y - ay) * 128));
				}
			}
			canopyTiles++;
		}
		for (Map.Entry<Long, List<ModelData>> e : blocks.entrySet())
		{
			int ax = (int) (e.getKey() >> 32);
			int ay = (int) (long) e.getKey();
			ModelData merged = client.mergeModels(e.getValue().toArray(new ModelData[0]));
			if (merged == null)
			{
				continue;
			}
			Model model = merged.light(64 + FOREST_AMBIENT, 768, ModelData.DEFAULT_X, ModelData.DEFAULT_Y,
				ModelData.DEFAULT_Z);
			RuneLiteObject obj = client.createRuneLiteObject();
			obj.setModel(model);
			obj.setLocation(new LocalPoint(ax * 128 + 64, ay * 128 + 64, view), plane);
			obj.setActive(true);
			objects.add(obj);
			canopyBlocks++;
		}
	}

	/**
	 * One tile of raised forest floor. Each corner is up at the canopy's height unless a tile past the
	 * floor's last row touches it; then it's down at the cave top, so the outer row slopes.
	 */
	private ModelData floorTile(ModelData src, short color, int x, int y, int[][] wallDist, boolean[][] caveTop)
	{
		ModelData tile = src.shallowCopy().cloneVertices().cloneColors();
		short[] colors = tile.getFaceColors();
		for (int i = 0; colors != null && i < colors.length; i++)
		{
			colors[i] = color;
		}
		float[] vx = tile.getVerticesX();
		float[] vy = tile.getVerticesY();
		float[] vz = tile.getVerticesZ();
		for (int v = 0; v < tile.getVerticesCount(); v++)
		{
			int cx = x + (vx[v] > 0 ? 1 : 0);
			int cy = y + (vz[v] > 0 ? 1 : 0);
			// A little over the cave top where it slopes down, so the two don't flicker through each other.
			if (capTile(x, y))
			{
				vy[v] = -(cliffTop - CAP_SINK);
				continue;
			}
			vy[v] = !cornerUp(cx, cy, wallDist, caveTop) ? -LEVEL - 2
				: stoneCorner(cx, cy) ? -(cliffTop - CAP_SINK) : -canopyRise;
		}
		return tile;
	}

	/**
	 * True if any tile at this corner is flat cliff top: the forest floor next to it comes down to the
	 * cliff's height there, so the two meet in a slope, not a gap.
	 */
	private boolean stoneCorner(int cx, int cy)
	{
		return capTile(cx - 1, cy - 1) || capTile(cx, cy - 1) || capTile(cx - 1, cy) || capTile(cx, cy);
	}

	/**
	 * A tile of the flat cliff top: the stone cliff's tiles from its front row (the wall itself) back,
	 * so the top starts right at the cliff face, with no gap in front.
	 */
	private boolean capTile(int x, int y)
	{
		return nearWaterfall(x, y) && y >= fallY && !overFalls(x, y);
	}

	/**
	 * The cliff's front row where the waterfall pours: the cliff top there would stick out in front of
	 * the cliff face as a strip over the falls, so it's left out.
	 */
	private boolean overFalls(int x, int y)
	{
		if (y != fallY || stoneMinX > stoneMaxX)
		{
			return false;
		}
		int middle = (stoneMinX + stoneMaxX) / 2 + waterfallShift;
		return Math.abs(x * 128 + 64 - middle) < FALLS_HALF_WIDTH;
	}

	/** True if no cave top past the floor's last row touches this tile corner (corner x, y is a tile's SW). */
	private boolean cornerUp(int cx, int cy, int[][] wallDist, boolean[][] caveTop)
	{
		int last = canopyRows + floorRows;
		for (int tx = cx - 1; tx <= cx; tx++)
		{
			for (int ty = cy - 1; ty <= cy; ty++)
			{
				if (tx >= 0 && tx < caveTop.length && ty >= 0 && ty < caveTop[tx].length && caveTop[tx][ty]
					&& wallDist[tx][ty] > last)
				{
					return false;
				}
			}
		}
		return true;
	}

	private static int mostCommonColor(ModelData data)
	{
		Map<Integer, Integer> counts = new HashMap<>();
		short[] colors = data.getFaceColors();
		int best = 0;
		int bestCount = 0;
		for (int i = 0; colors != null && i < colors.length; i++)
		{
			int c = colors[i] & 0xFFFF;
			int n = counts.merge(c, 1, Integer::sum);
			if (n > bestCount)
			{
				best = c;
				bestCount = n;
			}
		}
		return best;
	}

	/** Dev: turns the fairy ring animation on or off; takes effect at the next load. */
	void setRingAnimated(boolean animated)
	{
		ringAnimated = animated;
	}

	/** Dev: rows of canopy, its height and rows of floor past it; takes effect at the next load. */
	void setCanopy(int rows, int rise, int floor)
	{
		canopyRows = Math.max(0, rows);
		canopyRise = rise;
		floorRows = Math.max(0, floor);
	}

	private static int pickChunk(Random random)
	{
		int total = 0;
		for (int w : CANOPY_CHUNK_WEIGHTS)
		{
			total += w;
		}
		int r = random.nextInt(total);
		for (int i = 0; i < CANOPY_CHUNKS.length; i++)
		{
			r -= CANOPY_CHUNK_WEIGHTS[i];
			if (r < 0)
			{
				return CANOPY_CHUNKS[i];
			}
		}
		return CANOPY_CHUNKS[0];
	}

	/** Returns false if the model didn't load. */
	/** The treetops for a tree wall piece, raised by the cave wall's height. */
	private void placeTop(int slot, int turns, LocalPoint lp, int plane, int[] off)
	{
		RuneLiteObject top = place(new Part(FOREST_TOP_MODELS[slot], 1, FOREST_AMBIENT, 0, NONE), turns, lp,
			plane, 0, off[0], off[1]);
		if (top != null)
		{
			top.setZ(top.getZ() - caveHeight(slot) + topDrop);
		}
	}

	/** Height of a model (its top is the most negative Y), or 0 if it didn't load. */
	private int modelHeight(int id)
	{
		ModelData d = client.loadModelData(id);
		if (d == null)
		{
			return 0;
		}
		float top = 0;
		float[] ys = d.getVerticesY();
		for (int i = 0; i < d.getVerticesCount(); i++)
		{
			top = Math.min(top, ys[i]);
		}
		return Math.round(-top);
	}

	/** Height of a cave wall model (its top is the most negative Y). */
	private int caveHeight(int slot)
	{
		ModelData d = client.loadModelData(CAVE_FACE_MODELS[slot]);
		float top = 0;
		for (int v = 0; d != null && v < d.getVerticesCount(); v++)
		{
			top = Math.min(top, d.getVerticesY()[v]);
		}
		return Math.round(-top);
	}

	/** Dev: moves the treetops along the wall down (or up, if negative) by this much. */
	void setTopDrop(int drop)
	{
		topDrop = drop;
	}

	/** Returns the placed object, or null if the model didn't load. */
	private RuneLiteObject place(Part part, int turns, LocalPoint lp, int plane, int orientation, int offX,
		int offY)
	{
		Model model = model(part, turns);
		if (model == null)
		{
			return null;
		}
		RuneLiteObject obj = client.createRuneLiteObject();
		obj.setModel(model);
		obj.setLocation(lp.plus(offX, offY), plane);
		obj.setOrientation(orientation);
		obj.setActive(true);
		objects.add(obj);
		return obj;
	}

	/** Places a ready model, or returns null if there is none. */
	private RuneLiteObject placeModel(Model model, LocalPoint lp, int plane)
	{
		if (model == null)
		{
			return null;
		}
		RuneLiteObject obj = client.createRuneLiteObject();
		obj.setModel(model);
		obj.setLocation(lp, plane);
		obj.setActive(true);
		objects.add(obj);
		return obj;
	}

	/**
	 * The top piece of the stone cliff, with its top edge in the cliff top's tan. The flat cliff top
	 * sits CAP_SINK below the edge, so the edge shows; its flat faces and its back (black from behind)
	 * would stand out, so they become tan. The rocky faces of the edge keep their colors.
	 */
	private Model cliffTopPiece(Part part, int turns)
	{
		long key = 1L << 40 | (long) part.model << 2 | turns;
		Model cached = models.get(key);
		if (cached != null)
		{
			return cached;
		}
		ModelData src = client.loadModelData(part.model);
		if (src == null)
		{
			return null;
		}
		ModelData data = turned(src, turns).cloneColors();
		// cloneTextures throws on a model with no textures (the cliff has none).
		if (data.getFaceTextures() != null)
		{
			data = data.cloneTextures();
		}
		short[] colors = data.getFaceColors();
		short[] before = colors == null ? null : colors.clone();
		MeadowPalette.recolorRgb15(colors, part.recolors);
		short[] textures = data.getFaceTextures();
		float[] vx = data.getVerticesX();
		float[] vy = data.getVerticesY();
		float[] vz = data.getVerticesZ();
		float top = 0;
		for (int v = 0; v < data.getVerticesCount(); v++)
		{
			top = Math.min(top, vy[v]);
		}
		int[] fa = data.getFaceIndices1();
		int[] fb = data.getFaceIndices2();
		int[] fc = data.getFaceIndices3();
		short tan = (short) MeadowPalette.fromRgb15(VALLEY_TOP_RGB15);
		for (int i = 0; colors != null && i < data.getFaceCount(); i++)
		{
			int a = fa[i];
			int b = fb[i];
			int c = fc[i];
			boolean textured = textures != null && i < textures.length && textures[i] != -1;
			boolean dark = (colors[i] & 127) < EDGE_DARK;
			// The cliff's back is one tall face that pokes up past the flat cliff top and shows black from
			// behind. Any face reaching the top edge that is dark, textured or not part of the cliff's
			// recolor (so not its rocky front) becomes plain tan. The rest of it is hidden under the top.
			boolean reachesTop = Math.min(vy[a], Math.min(vy[b], vy[c])) < top + EDGE_BAND;
			if (dark || reachesTop && (textured || colors[i] == before[i]))
			{
				tanFace(colors, textures, i, tan);
				continue;
			}
			if (Math.max(vy[a], Math.max(vy[b], vy[c])) > top + EDGE_BAND)
			{
				continue;
			}
			// The face's normal: mostly up or down means a flat face.
			float ux = vx[b] - vx[a];
			float uy = vy[b] - vy[a];
			float uz = vz[b] - vz[a];
			float wx = vx[c] - vx[a];
			float wy = vy[c] - vy[a];
			float wz = vz[c] - vz[a];
			float nx = uy * wz - uz * wy;
			float ny = uz * wx - ux * wz;
			float nz = ux * wy - uy * wx;
			if (ny * ny > 2 * (nx * nx + nz * nz))
			{
				tanFace(colors, textures, i, tan);
			}
		}
		Model model = data.light(64 + part.ambient, 768 + part.contrast * 25, ModelData.DEFAULT_X,
			ModelData.DEFAULT_Y, ModelData.DEFAULT_Z);
		models.put(key, model);
		return model;
	}

	/** Makes one face plain tan, with no texture, and counts it for ::nmzmeadow status. */
	private void tanFace(short[] colors, short[] textures, int i, short tan)
	{
		colors[i] = tan;
		if (textures != null && i < textures.length)
		{
			textures[i] = -1;
		}
		edgeFaces++;
	}

	/** The part's model with its recolors and light, turned by quarter turns; cached. */
	private Model model(Part part, int turns)
	{
		long key = (long) part.model << 2 | turns;
		Model cached = models.get(key);
		if (cached != null)
		{
			return cached;
		}
		ModelData src = client.loadModelData(part.model);
		if (src == null)
		{
			return null;
		}
		ModelData data = turned(src, turns).cloneColors();
		MeadowPalette.recolorRgb15(data.getFaceColors(), part.recolors);
		Model model = data.light(64 + part.ambient, 768 + part.contrast * 25, ModelData.DEFAULT_X,
			ModelData.DEFAULT_Y, ModelData.DEFAULT_Z);
		models.put(key, model);
		return model;
	}

	private static ModelData turned(ModelData src, int turns)
	{
		ModelData d = src.shallowCopy().cloneVertices();
		if (turns == 1)
		{
			d.rotateY90Ccw();
		}
		else if (turns == 2)
		{
			d.rotateY180Ccw();
		}
		else if (turns == 3)
		{
			d.rotateY270Ccw();
		}
		return d;
	}
}
