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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.LongConsumer;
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
	/** One shore water tile in this many gets bullrushes; one open water tile in this many a lily. */
	private static final int RUSH_ONE_IN = 2;
	private static final int LILY_ONE_IN = 4;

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
	/** cavewall_top_dark: the cave top, the same model as the valley's cliff top. */
	static final int CAVE_TOP = 1460;
	/**
	 * The valley's forest canopy, as its layout scan shows it: two levels (2 x 240) above the tree
	 * wall's ground, over flat floor. The tile or two right behind the wall get canopy chunks (the
	 * centerpiece models of fairy2_forest_top, _top2 and _top3: 16141, 16150, 16152, used about
	 * 217:78:57); every tile past that gets a small cone (fairy2_forest_top_simple, 16159).
	 */
	private static final int CANOPY_CONE = 16159;
	private static final int[] CANOPY_CHUNKS = {16141, 16150, 16152};
	private static final int[] CANOPY_CHUNK_WEIGHTS = {217, 78, 57};
	/** One level of the valley's forest, measured: wall treetops one level up, canopy two. */
	private static final int LEVEL = 240;
	/** The flat canopy floor: the cave top's own quad (834), raised a level and colored like the cones. */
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
	private int canopyBlocks;
	private int canopyColor = -1;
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
	void spawn(Set<Integer> regions, int waterTexture, boolean floor, boolean water, boolean walls)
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
		int[][] wallDist = walls ? wallDistance(wall) : null;
		List<int[]> canopy = new ArrayList<>();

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
				if (walls)
				{
					swapWalls(tile, plane);
					if (hasCaveTop(tile) && wallDist[x][y] > 0)
					{
						canopy.add(new int[]{x, y});
					}
				}
				if (wet[x][y])
				{
					if (water)
					{
						waterPlant(lp, plane, random, isShore(wet, x, y));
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
			buildCanopy(view, tiles, plane, wallDist, canopy);
		}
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
		canopyBlocks = 0;
	}

	String status()
	{
		return "inset " + wallInset + ", floor " + floorCount + ", water " + waterCount + ", wall pieces " + wallCount
			+ " (worst " + String.format("%.1f", worstMatch) + " per vertex), unmatched: " + wallNoSize
			+ " no size match, " + wallTooFar + " too far"
			+ (wallTooFar > 0 ? String.format(" (best %.1f)", bestMiss) : "") + ", canopy " + canopyTiles
			+ " tiles in " + canopyBlocks + " blocks, color " + canopyColor + ", model vertices " + vertexCounts();
	}

	private void waterPlant(LocalPoint lp, int plane, Random random, boolean shore)
	{
		if (shore && random.nextInt(RUSH_ONE_IN) == 0)
		{
			place(pick(RUSHES, random), 0, lp, plane, random.nextInt(4) * 512, 0, 0);
			waterCount++;
		}
		else if (!shore && random.nextInt(LILY_ONE_IN) == 0)
		{
			// Lilies float anywhere on the tile, at any angle.
			place(pick(LILIES, random), 0, lp, plane, random.nextInt(2048),
				random.nextInt(65) - 32, random.nextInt(65) - 32);
			waterCount++;
		}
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
	private void swapWalls(Tile tile, int plane)
	{
		WallObject w = tile.getWallObject();
		if (w != null && isCaveFace(w.getId()))
		{
			boolean ok = swapWall(w.getRenderable1(), w.getLocalLocation(), plane);
			ok &= swapWall(w.getRenderable2(), w.getLocalLocation(), plane);
			if (!ok)
			{
				unhide.accept(w.getHash());
			}
		}
		for (GameObject g : tile.getGameObjects())
		{
			if (g != null && isCaveFace(g.getId()) && !swapWall(g.getRenderable(), g.getLocalLocation(), plane))
			{
				unhide.accept(g.getHash());
			}
		}
	}

	/** Returns false if the face couldn't be matched (it stays a cave wall then). */
	private boolean swapWall(Renderable r, LocalPoint lp, int plane)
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
	 * The forest canopy over the cave tops, laid out like the valley's: chunks one or two tiles behind
	 * the wall, cones past that, on a flat floor in the cones' color, all two levels up. Merged into
	 * blocks of tiles; each block is one object.
	 */
	private void buildCanopy(WorldView view, Tile[][] tiles, int plane, int[][] wallDist, List<int[]> spots)
	{
		ModelData cone = client.loadModelData(CANOPY_CONE);
		ModelData floorSrc = client.loadModelData(CANOPY_FLOOR);
		if (cone == null || floorSrc == null)
		{
			return;
		}
		canopyColor = mostCommonColor(cone);
		ModelData floor = floorSrc.shallowCopy().cloneVertices().cloneColors();
		short[] colors = floor.getFaceColors();
		for (int i = 0; colors != null && i < colors.length; i++)
		{
			colors[i] = (short) canopyColor;
		}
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
			int dx = (x - ax) * 128;
			int dz = (y - ay) * 128;
			Random random = new Random(x * 73_856_093L ^ y * 19_349_663L);
			int d = wallDist[x][y];
			boolean chunk = d == 1 || d == 2 && random.nextInt(3) != 0;
			ModelData src = chunk ? client.loadModelData(pickChunk(random)) : cone;
			if (src == null)
			{
				continue;
			}
			List<ModelData> parts = blocks.computeIfAbsent((long) ax << 32 | ay, k -> new ArrayList<>());
			parts.add(floor.shallowCopy().cloneVertices().translate(dx, rise - LEVEL, dz));
			parts.add(turned(src, random.nextInt(4)).translate(dx, rise - 2 * LEVEL, dz));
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

	/** Dev: vertex counts of the canopy models, to check them against the valley scan (37 and 9). */
	private String vertexCounts()
	{
		StringBuilder sb = new StringBuilder();
		for (int id : new int[]{CANOPY_CHUNKS[0], CANOPY_CHUNKS[1], CANOPY_CHUNKS[2], CANOPY_CONE})
		{
			ModelData d = client.loadModelData(id);
			sb.append(id).append('=').append(d == null ? "?" : d.getVerticesCount()).append(' ');
		}
		return sb.toString().trim();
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
