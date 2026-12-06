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
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Model;
import net.runelite.api.ModelData;
import net.runelite.api.Perspective;
import net.runelite.api.Player;
import net.runelite.api.RuneLiteObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;

/**
 * Falling snow around the player. Each flake is a tiny client-side object that moves a little
 * every frame, then starts again at the top once it reaches the ground. Runs on the client thread.
 */
final class Snowfall
{
	/** "Ice storm" model from the Chambers of Xeric ice demon (object 29876). One piece of it is a flake. */
	private static final int SNOW_MODEL = 27835;
	/** Flakes fall within this distance of the player (128 = 1 tile). */
	private static final int RADIUS = 10 * 128;
	/** Height the flakes start falling from. */
	private static final float TOP = 1200;
	/** Flake sizes and see-through amounts (0 = solid, 255 = invisible). */
	private static final float[] SIZES = {6f, 8f, 10f};
	private static final int[] TRANSPARENCY = {0, 20, 40};
	/** White: hue 0, saturation 0, lightness 120. */
	static final short[] SNOW_COLORS = {120};
	/** Flower petals fall this much slower than snow, so they drift down. */
	private static final float PETAL_SPEED = 0.6f;

	private final Client client;
	private final Random random = new Random();
	private final List<Flake> flakes = new ArrayList<>();
	private Model[] snowModels;
	private Model[] petalModels;
	/** Fall speed of the current weather: 1 for snow. */
	private float speedScale = 1f;
	/** Dev info: vertices kept for one flake and the flake model's size after building. */
	private String modelInfo = "";
	/** Dev info: how many times the game has moved a flake. */
	private long moves;

	Snowfall(Client client)
	{
		this.client = client;
	}

	/** Starts the snow and returns how many flakes are falling (0 if it couldn't start). */
	int start(int count)
	{
		if (snowModels == null)
		{
			snowModels = buildModels(SNOW_COLORS);
		}
		return begin(count, snowModels, 1f);
	}

	/** Starts falling flower petals (real flower heads, see Petals); returns how many are falling. */
	int startPetals(int count)
	{
		if (petalModels == null)
		{
			petalModels = Petals.falling(client);
		}
		return begin(count, petalModels, PETAL_SPEED);
	}

	private int begin(int count, Model[] models, float speed)
	{
		stop();
		Player player = client.getLocalPlayer();
		if (count <= 0 || player == null || models == null)
		{
			return 0;
		}
		speedScale = speed;
		WorldView world = client.getTopLevelWorldView();
		for (int i = 0; i < count; i++)
		{
			Flake flake = new Flake(models[i % models.length]);
			flake.setWorldView(world.getId());
			flake.setLevel(world.getPlane());
			flake.setOrientation(random.nextInt(2048));
			flake.respawn(true);
			flakes.add(flake);
		}
		return flakes.size();
	}

	void stop()
	{
		for (Flake flake : flakes)
		{
			flake.setActive(false);
		}
		flakes.clear();
	}

	String modelInfo()
	{
		return modelInfo;
	}

	/** Dev info: flake count, how often they moved, and the first three flakes' heights. */
	String debug()
	{
		StringBuilder sb = new StringBuilder();
		sb.append(flakes.size()).append(" flakes, ").append(moves).append(" moves, heights");
		for (int i = 0; i < Math.min(3, flakes.size()); i++)
		{
			Flake f = flakes.get(i);
			sb.append(' ').append(Math.round(f.altitude)).append(f.isActive() ? "" : "(off)");
		}
		return sb.toString();
	}

	/** Small flakes in a few sizes and the given colors, cut from the ice storm model. */
	private Model[] buildModels(short[] colors)
	{
		ModelData source = client.loadModelData(SNOW_MODEL);
		if (source == null || source.getFaceCount() == 0)
		{
			return null;
		}
		Model[] out = new Model[SIZES.length * colors.length];
		int kept = 0;
		int size = 0;
		for (int i = 0; i < out.length; i++)
		{
			int v = i % SIZES.length;
			ModelData data = source.shallowCopy().cloneVertices().cloneColors().cloneTransparencies(true);
			if (data.getFaceTextures() != null)
			{
				data.cloneTextures();
				Arrays.fill(data.getFaceTextures(), (short) -1);
			}
			Arrays.fill(data.getFaceTransparencies(), (byte) TRANSPARENCY[v]);
			Arrays.fill(data.getFaceColors(), colors[i / SIZES.length]);
			kept = keepOnePiece(data, SIZES[v]);
			size = Math.round(extent(data));
			// Editing the vertex arrays directly leaves the model's cached size stale; a zero move
			// makes the game measure it again (the SeasonalScape plugin does the same).
			data.translate(0, 0, 0);
			out[i] = data.light(100, ModelData.DEFAULT_CONTRAST,
				ModelData.DEFAULT_X, ModelData.DEFAULT_Y, ModelData.DEFAULT_Z);
		}
		modelInfo = source.getFaceCount() + " faces in source, " + kept + " points kept, flake size " + size;
		return out;
	}

	/**
	 * The ice storm model is many flakes. Keeps only the piece with the biggest face, scaled to
	 * the given radius, and squashes every other vertex to the middle so those faces vanish.
	 */
	private static int keepOnePiece(ModelData data, float radius)
	{
		int n = data.getVerticesCount();
		int[] group = new int[n];
		for (int i = 0; i < n; i++)
		{
			group[i] = i;
		}
		int[] a = data.getFaceIndices1();
		int[] b = data.getFaceIndices2();
		int[] c = data.getFaceIndices3();
		for (int f = 0; f < data.getFaceCount(); f++)
		{
			join(group, a[f], b[f]);
			join(group, a[f], c[f]);
		}
		float[] x = data.getVerticesX();
		float[] y = data.getVerticesY();
		float[] z = data.getVerticesZ();
		// Keep the piece with the biggest face (face 0 can be a single point, which gave size 0).
		int best = 0;
		double bestArea = -1;
		for (int f = 0; f < data.getFaceCount(); f++)
		{
			double ux = x[b[f]] - x[a[f]];
			double uy = y[b[f]] - y[a[f]];
			double uz = z[b[f]] - z[a[f]];
			double vx = x[c[f]] - x[a[f]];
			double vy = y[c[f]] - y[a[f]];
			double vz = z[c[f]] - z[a[f]];
			double nx = uy * vz - uz * vy;
			double ny = uz * vx - ux * vz;
			double nz = ux * vy - uy * vx;
			double area = nx * nx + ny * ny + nz * nz;
			if (area > bestArea)
			{
				bestArea = area;
				best = f;
			}
		}
		int keep = find(group, a[best]);
		float[] lo = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
		float[] hi = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
		float cx = 0;
		float cy = 0;
		float cz = 0;
		int count = 0;
		for (int i = 0; i < n; i++)
		{
			if (find(group, i) == keep)
			{
				cx += x[i];
				cy += y[i];
				cz += z[i];
				count++;
				float[] p = {x[i], y[i], z[i]};
				for (int axis = 0; axis < 3; axis++)
				{
					lo[axis] = Math.min(lo[axis], p[axis]);
					hi[axis] = Math.max(hi[axis], p[axis]);
				}
			}
		}
		cx /= count;
		cy /= count;
		cz /= count;
		// Widest direction of the piece (measured per axis; mixing axes made flakes microscopic).
		float widest = Math.max(hi[0] - lo[0], Math.max(hi[1] - lo[1], hi[2] - lo[2]));
		float scale = radius * 2 / Math.max(1f, widest);
		for (int i = 0; i < n; i++)
		{
			boolean kept = find(group, i) == keep;
			x[i] = kept ? (x[i] - cx) * scale : 0;
			y[i] = kept ? (y[i] - cy) * scale : 0;
			z[i] = kept ? (z[i] - cz) * scale : 0;
		}
		return count;
	}

	/** Widest size of the model along any axis. */
	private static float extent(ModelData data)
	{
		float[][] axes = {data.getVerticesX(), data.getVerticesY(), data.getVerticesZ()};
		float widest = 0;
		for (float[] v : axes)
		{
			float lo = Float.MAX_VALUE;
			float hi = -Float.MAX_VALUE;
			for (int i = 0; i < data.getVerticesCount(); i++)
			{
				lo = Math.min(lo, v[i]);
				hi = Math.max(hi, v[i]);
			}
			widest = Math.max(widest, hi - lo);
		}
		return widest;
	}

	private static int find(int[] group, int i)
	{
		while (group[i] != i)
		{
			group[i] = group[group[i]];
			i = group[i];
		}
		return i;
	}

	private static void join(int[] group, int i, int j)
	{
		group[find(group, j)] = find(group, i);
	}

	private final class Flake extends RuneLiteObject
	{
		private final float speed = 1.5f + random.nextFloat() * 1.2f;
		private final float phase = random.nextFloat() * 6.28f;
		private float x;
		private float y;
		private float altitude;
		private float age;
		private int ground;

		Flake(Model model)
		{
			super(client);
			setModel(model);
		}

		/** Starts the flake at a random spot around the player; at a random height the first time. */
		void respawn(boolean anyHeight)
		{
			Player player = client.getLocalPlayer();
			if (player == null)
			{
				setActive(false);
				return;
			}
			LocalPoint center = player.getLocalLocation();
			double angle = random.nextDouble() * Math.PI * 2;
			double dist = Math.sqrt(random.nextDouble()) * RADIUS;
			x = center.getX() + (float) (Math.cos(angle) * dist);
			y = center.getY() + (float) (Math.sin(angle) * dist);
			altitude = anyHeight ? random.nextFloat() * TOP : TOP * (0.8f + random.nextFloat() * 0.2f);
			LocalPoint spot = new LocalPoint((int) x, (int) y, getWorldView());
			ground = Perspective.getTileHeight(client, spot, getLevel());
			// Full placement (tile and plane), not just x/y, so the game knows where the flake is.
			setLocation(spot, getLevel());
			place();
			if (!isActive())
			{
				setActive(true);
			}
		}

		@Override
		public void tick(int ticksSinceLastFrame)
		{
			if (client.getGameState() != GameState.LOGGED_IN)
			{
				return;
			}
			int elapsed = Math.max(0, Math.min(10, ticksSinceLastFrame));
			moves++;
			age += elapsed;
			altitude -= speed * speedScale * elapsed;
			if (speedScale < 1f)
			{
				// Petals turn slowly as they drift down.
				setOrientation((getOrientation() + 5 * elapsed) & 2047);
			}
			// Gentle side-to-side drift.
			x += (float) Math.sin(age * 0.035f + phase) * 0.5f * elapsed;
			y += (float) Math.cos(age * 0.024f + phase) * 0.4f * elapsed;
			if (altitude <= 0)
			{
				respawn(false);
				return;
			}
			followPlayer();
			place();
		}

		/**
		 * Keeps the snow around a running player: a flake more than RADIUS behind wraps to the same
		 * spot on the far side, at the same height, so there's never an empty patch to wait for.
		 */
		private void followPlayer()
		{
			Player player = client.getLocalPlayer();
			if (player == null)
			{
				return;
			}
			LocalPoint center = player.getLocalLocation();
			float nx = wrap(x, center.getX());
			float ny = wrap(y, center.getY());
			if (nx != x || ny != y)
			{
				x = nx;
				y = ny;
				LocalPoint spot = new LocalPoint((int) x, (int) y, getWorldView());
				ground = Perspective.getTileHeight(client, spot, getLevel());
				setLocation(spot, getLevel());
			}
		}

		private float wrap(float value, int center)
		{
			if (value > center + RADIUS)
			{
				return value - 2 * RADIUS;
			}
			if (value < center - RADIUS)
			{
				return value + 2 * RADIUS;
			}
			return value;
		}

		private void place()
		{
			setX((int) x);
			setY((int) y);
			// Z points down: ground height minus altitude is above the ground.
			setZ(Math.round(ground - altitude));
		}
	}
}
