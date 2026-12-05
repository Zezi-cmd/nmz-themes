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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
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

/**
 * Green garland swoops hung along the arena walls, just under the snowy wall tops. The garland
 * comes from the 2022 Christmas event's candy cane fence (object 46460, model 46895) with the
 * candy canes taken out, so only the drape between them is left.
 */
final class Garlands
{
	/** xmas22_candycane_fence: two candy canes with a green garland draped between them. */
	private static final int FENCE_MODEL = 46895;
	/** Lighting of the fence object (ambient 15, contrast 10 in the cache), as the game applies it. */
	private static final int AMBIENT = 64 + 15;
	private static final int CONTRAST = 768 + 10 * 25;
	/** cavewall_face1_dark: the wall faces, on tile edges or across a tile diagonally. */
	private static final int WALL_FACE = 1459;
	/** cavewall_top_dark: the solid wall tops behind the faces. */
	private static final int WALL_TOP = 1460;
	private static final Set<Integer> WALL_IDS = Set.of(WALL_FACE, WALL_TOP);
	/** Object shape of a wall across a tile diagonally. */
	private static final int SHAPE_DIAGONAL = 9;
	/** One swoop per tile edge, a little longer than the edge so neighbors meet. */
	private static final int SWOOP_LENGTH = 136;
	/** The fence's drape spans 2 tiles; on 1 tile it is squashed this much in height too (128 = none). */
	private static final int SAG_SCALE = 96;
	/** Garland hues: gold (6) up to green (24) and a little past. Cane red is 0-4. */
	private static final int GARLAND_HUE_MIN = 6;
	private static final int GARLAND_HUE_MAX = 40;
	/** Garland height when a wall's height can't be read. */
	private static final int DEFAULT_HEIGHT = 260;
	private static final int MIN_HEIGHT = 120;
	private static final int MAX_HEIGHT = 700;
	/** How far a diagonal swoop sits off the wall's center line, toward the arena. */
	private static final int DIAGONAL_GAP = 8;

	/** North, east, south, west: tile steps, wall-object orientation bit and collision flag for that side. */
	private static final int[][] SIDES = {
		{0, 1, 2, CollisionDataFlag.BLOCK_MOVEMENT_NORTH},
		{1, 0, 4, CollisionDataFlag.BLOCK_MOVEMENT_EAST},
		{0, -1, 8, CollisionDataFlag.BLOCK_MOVEMENT_SOUTH},
		{-1, 0, 1, CollisionDataFlag.BLOCK_MOVEMENT_WEST}};
	/** How many tiles behind a wall face to look for the raised wall top. */
	private static final int WALL_DEPTH = 2;

	private final Client client;
	private final List<RuneLiteObject> swoops = new ArrayList<>();
	/** East-west, then the two diagonals: southwest-northeast and northwest-southeast. */
	private Model straight;
	private Model diagonalUp;
	private Model diagonalDown;
	private String modelInfo = "not built";
	/** How far under the wall top the garland hangs; set in game. */
	private int drop = 5;
	/** How far from the tile center toward the wall the garland hangs (64 = on the tile edge). */
	private int inset = 72;
	private int heightSum;
	/** Dev: highest ground rise and wall object height seen behind the walls. */
	private int maxRise;
	private int maxObject;
	private int diagonals;

	Garlands(Client client)
	{
		this.client = client;
	}

	/** Hangs a swoop on every walkable tile edge that faces a cave wall. Returns how many. */
	int spawn()
	{
		clear();
		if (straight == null && !build())
		{
			return 0;
		}
		WorldView wv = client.getTopLevelWorldView();
		Scene scene = wv.getScene();
		CollisionData[] maps = wv.getCollisionMaps();
		int plane = wv.getPlane();
		if (maps == null || maps[plane] == null)
		{
			return 0;
		}
		int[][] flags = maps[plane].getFlags();
		Tile[][] tiles = scene.getTiles()[plane];
		heightSum = 0;
		diagonals = 0;
		maxRise = 0;
		maxObject = 0;
		for (int x = 1; x < tiles.length - 1; x++)
		{
			for (int y = 1; y < tiles[x].length - 1; y++)
			{
				Tile tile = tiles[x][y];
				if (tile == null)
				{
					continue;
				}
				if ((flags[x][y] & CollisionDataFlag.BLOCK_MOVEMENT_FULL) != 0)
				{
					hangDiagonal(tile, x, y, plane, flags);
					continue;
				}
				for (int[] side : SIDES)
				{
					if (isWall(tiles, flags, x, y, side))
					{
						int top = wallHeight(tiles, x, y, plane, side);
						hang(straight, x, y, plane, side[0] * inset, side[1] * inset, side[0] != 0 ? 512 : 0, top);
					}
				}
			}
		}
		return swoops.size();
	}

	/**
	 * True if this open tile has a cave wall on the given side: movement that way is blocked (by a
	 * wall on the edge or a solid tile next to it) and a cave wall object is on either tile.
	 * Diagonal walls get their own swoop across the diagonal instead.
	 */
	private static boolean isWall(Tile[][] tiles, int[][] flags, int x, int y, int[] side)
	{
		int nx = x + side[0];
		int ny = y + side[1];
		boolean edge = (flags[x][y] & side[3]) != 0;
		// Any block counts: the cave tops can block as floor, not as an object.
		boolean solid = (flags[nx][ny] & CollisionDataFlag.BLOCK_MOVEMENT_FULL) != 0;
		if (!edge && !solid)
		{
			return false;
		}
		Tile next = tiles[nx][ny];
		if (next != null && diagonalWall(next) != null)
		{
			return false;
		}
		return hasCaveWall(tiles[x][y]) || hasCaveWall(next);
	}

	private static boolean hasCaveWall(Tile tile)
	{
		if (tile == null)
		{
			return false;
		}
		WallObject wall = tile.getWallObject();
		if (wall != null && WALL_IDS.contains(wall.getId()))
		{
			return true;
		}
		for (GameObject obj : tile.getGameObjects())
		{
			if (obj != null && WALL_IDS.contains(obj.getId()))
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * How high the wall top stands above this tile's floor. The cave tops sit on raised ground
	 * behind the wall face, so this reads the ground height of the next tiles out (plus the top
	 * object's own height) and keeps the highest; 0 if nothing is found.
	 */
	private int wallHeight(Tile[][] tiles, int x, int y, int plane, int[] side)
	{
		WorldView wv = client.getTopLevelWorldView();
		int floor = Perspective.getTileHeight(client, LocalPoint.fromScene(x, y, wv), plane);
		int best = 0;
		for (int k = 1; k <= WALL_DEPTH; k++)
		{
			int tx = x + side[0] * k;
			int ty = y + side[1] * k;
			if (tx < 0 || ty < 0 || tx >= tiles.length || ty >= tiles[tx].length)
			{
				break;
			}
			// Heights grow downward, so the floor minus the ground there is how much higher it is.
			int ground = floor - Perspective.getTileHeight(client, LocalPoint.fromScene(tx, ty, wv), plane);
			int object = 0;
			Tile t = tiles[tx][ty];
			if (t != null)
			{
				WallObject wall = t.getWallObject();
				if (wall != null && WALL_IDS.contains(wall.getId()))
				{
					object = Math.max(object, height(wall.getRenderable1()));
				}
				for (GameObject obj : t.getGameObjects())
				{
					if (obj != null && WALL_IDS.contains(obj.getId()))
					{
						object = Math.max(object, height(obj.getRenderable()));
					}
				}
			}
			best = Math.max(best, ground + object);
			maxRise = Math.max(maxRise, ground);
			maxObject = Math.max(maxObject, object);
		}
		return best;
	}

	private static GameObject diagonalWall(Tile tile)
	{
		for (GameObject obj : tile.getGameObjects())
		{
			if (obj != null && obj.getId() == WALL_FACE && (obj.getConfig() & 31) == SHAPE_DIAGONAL)
			{
				return obj;
			}
		}
		return null;
	}

	/**
	 * A wall across this tile diagonally: one longer swoop along it. Which way it runs comes from
	 * which neighbors are open floor (open to the southwest means the wall runs northwest-southeast).
	 */
	private void hangDiagonal(Tile tile, int x, int y, int plane, int[][] flags)
	{
		GameObject wall = diagonalWall(tile);
		if (wall == null)
		{
			return;
		}
		int openX = open(flags[x + 1][y]) ? 1 : open(flags[x - 1][y]) ? -1 : 0;
		int openY = open(flags[x][y + 1]) ? 1 : open(flags[x][y - 1]) ? -1 : 0;
		if (openX == 0 || openY == 0)
		{
			return;
		}
		Model model = openX * openY > 0 ? diagonalDown : diagonalUp;
		hang(model, x, y, plane, openX * DIAGONAL_GAP, openY * DIAGONAL_GAP, 0, height(wall.getRenderable()));
		diagonals++;
	}

	private static boolean open(int flags)
	{
		return (flags & CollisionDataFlag.BLOCK_MOVEMENT_FULL) == 0;
	}

	/** How tall a wall model stands above its base (0 if unknown, so the default height is used). */
	private static int height(Renderable r)
	{
		if (!(r instanceof Model))
		{
			return 0;
		}
		Model m = (Model) r;
		float[] y = m.getVerticesY();
		float top = 0;
		for (int i = 0; i < m.getVerticesCount(); i++)
		{
			top = Math.min(top, y[i]);
		}
		// Y points down, so the top is the most negative Y.
		return Math.round(-top);
	}

	private void hang(Model model, int x, int y, int plane, int offX, int offY, int orientation, int wallTop)
	{
		int h = wallTop == 0 ? DEFAULT_HEIGHT : Math.max(MIN_HEIGHT, Math.min(MAX_HEIGHT, wallTop - drop));
		LocalPoint center = LocalPoint.fromScene(x, y, client.getTopLevelWorldView());
		// Height from this tile's floor: pushed toward the wall, the spot can be over raised ground.
		int floor = Perspective.getTileHeight(client, center, plane);
		RuneLiteObject swoop = client.createRuneLiteObject();
		swoop.setModel(model);
		swoop.setLocation(center.plus(offX, offY), plane);
		swoop.setOrientation(orientation);
		swoop.setZ(floor - h);
		swoop.setActive(true);
		swoops.add(swoop);
		heightSum += h;
	}

	void clear()
	{
		for (RuneLiteObject swoop : swoops)
		{
			swoop.setActive(false);
		}
		swoops.clear();
	}

	/** Dev: ::nmzgarland drop N / inset N. */
	void tune(String what, int value)
	{
		if ("drop".equals(what))
		{
			drop = value;
		}
		else if ("inset".equals(what))
		{
			inset = value;
		}
	}

	String status()
	{
		int n = swoops.size();
		return n + " swoops (" + diagonals + " diagonal), average height " + (n == 0 ? 0 : heightSum / n)
			+ " (ground rise up to " + maxRise + ", wall objects up to " + maxObject + "), drop " + drop
			+ ", inset " + inset + "; " + modelInfo;
	}

	/**
	 * The fence model with its candy canes hidden, laid east-west (and along both diagonals), one
	 * tile long, with the top of the garland at height 0.
	 */
	private boolean build()
	{
		ModelData source = client.loadModelData(FENCE_MODEL);
		if (source == null)
		{
			modelInfo = "fence model failed to load";
			return false;
		}
		ModelData data = source.shallowCopy().cloneVertices();
		int faces = data.getFaceCount();
		boolean[] keep = garlandFaces(data);
		int kept = 0;
		for (boolean k : keep)
		{
			kept += k ? 1 : 0;
		}
		if (kept == 0)
		{
			modelInfo = "no garland faces found in the fence model";
			return false;
		}

		float[] ext = extents(data, keep);
		if (ext[5] - ext[4] > ext[1] - ext[0])
		{
			data.rotateY90Ccw();
			ext = extents(data, keep);
		}
		int length = Math.max(1, Math.round(ext[1] - ext[0]));
		data.translate(-Math.round((ext[0] + ext[1]) / 2), -Math.round(ext[2]), -Math.round((ext[4] + ext[5]) / 2));
		data.scale(SWOOP_LENGTH * 128 / length, SAG_SCALE, 128);
		straight = light(data, keep);
		// Diagonals are about 1.41 times as long as a tile edge.
		diagonalUp = light(turned(data, 45), keep);
		diagonalDown = light(turned(data, -45), keep);
		modelInfo = "garland " + kept + " of " + faces + " fence faces, drape " + length
			+ " long, " + Math.round(ext[3] - ext[2]) + " tall; colors " + colors(source);
		return true;
	}

	/**
	 * Which faces are garland: the green drape and the gold baubles. Checked in game, the fence's
	 * colors are green 24/2 and gold 6/6 (hue/saturation) for the garland, and white 0/1, red 0/4
	 * and dark red 4/5 for the candy canes.
	 */
	private static boolean[] garlandFaces(ModelData data)
	{
		short[] colors = data.getFaceColors();
		boolean[] keep = new boolean[data.getFaceCount()];
		for (int f = 0; f < keep.length; f++)
		{
			int hue = (colors[f] >> 10) & 63;
			int sat = (colors[f] >> 7) & 7;
			keep[f] = hue >= GARLAND_HUE_MIN && hue <= GARLAND_HUE_MAX && sat >= 2;
		}
		return keep;
	}

	/** Dev: the most common face colors as hue/saturation (count), to check the cane split. */
	private static String colors(ModelData data)
	{
		Map<String, Integer> counts = new TreeMap<>();
		for (short hsl : data.getFaceColors())
		{
			counts.merge(((hsl >> 10) & 63) + "/" + ((hsl >> 7) & 7), 1, Integer::sum);
		}
		StringBuilder sb = new StringBuilder();
		counts.entrySet().stream()
			.sorted((x, y) -> y.getValue() - x.getValue())
			.limit(6)
			.forEach(e -> sb.append(sb.length() == 0 ? "" : " ").append(e.getKey()).append('x').append(e.getValue()));
		return sb.toString();
	}

	/** A copy turned by the given degrees about the vertical axis (positive turns east toward north). */
	private static ModelData turned(ModelData data, double degrees)
	{
		ModelData copy = data.shallowCopy().cloneVertices();
		// Stretch along the garland first, so the diagonal still spans corner to corner.
		copy.scale(181, 128, 128);
		double r = Math.toRadians(degrees);
		float cos = (float) Math.cos(r);
		float sin = (float) Math.sin(r);
		float[] xs = copy.getVerticesX();
		float[] zs = copy.getVerticesZ();
		for (int i = 0; i < copy.getVerticesCount(); i++)
		{
			float x = xs[i];
			float z = zs[i];
			xs[i] = x * cos - z * sin;
			zs[i] = x * sin + z * cos;
		}
		// Editing the vertex arrays directly leaves the cached size stale; a zero move refreshes it.
		copy.translate(0, 0, 0);
		return copy;
	}

	private static Model light(ModelData data, boolean[] keep)
	{
		Model lit = data.light(AMBIENT, CONTRAST, ModelData.DEFAULT_X, ModelData.DEFAULT_Y, ModelData.DEFAULT_Z);
		int[] c3 = lit.getFaceColors3();
		for (int f = 0; f < keep.length && f < c3.length; f++)
		{
			if (!keep[f])
			{
				// -2 = face not drawn.
				c3[f] = -2;
			}
		}
		return lit;
	}

	/** {minX, maxX, minY, maxY, minZ, maxZ} of the vertices used by kept faces. */
	private static float[] extents(ModelData data, boolean[] keep)
	{
		float[] e = {Float.MAX_VALUE, -Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE,
			Float.MAX_VALUE, -Float.MAX_VALUE};
		float[][] axes = {data.getVerticesX(), data.getVerticesY(), data.getVerticesZ()};
		int[][] idx = {data.getFaceIndices1(), data.getFaceIndices2(), data.getFaceIndices3()};
		for (int f = 0; f < data.getFaceCount(); f++)
		{
			if (!keep[f])
			{
				continue;
			}
			for (int[] corner : idx)
			{
				int v = corner[f];
				for (int ax = 0; ax < 3; ax++)
				{
					e[ax * 2] = Math.min(e[ax * 2], axes[ax][v]);
					e[ax * 2 + 1] = Math.max(e[ax * 2 + 1], axes[ax][v]);
				}
			}
		}
		return e;
	}
}
