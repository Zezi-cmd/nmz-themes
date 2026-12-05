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

import java.awt.Shape;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.BooleanSupplier;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Model;
import net.runelite.api.ModelData;
import net.runelite.api.Perspective;
import net.runelite.api.Player;
import net.runelite.api.RuneLiteObject;
import net.runelite.api.coords.LocalPoint;

/**
 * A snow pile that slowly builds up on the player while they stand still, until after six hours
 * (a long AFK log) they're buried. Stepping off it bursts the pile into flying chunks of snow and
 * the build-up starts over. Runs on the client thread.
 */
final class SnowPiles
{
	/** How much room a pile may take at a spot (keeps plinths, potions and power-ups clear). */
	interface Room
	{
		/** Widest a pile centered here may be (128 = 1 tile), or Integer.MAX_VALUE if no limit. */
		int widthAt(int x, int y);
	}

	/** Round goblin village "Snow" model (object 19033), picked in game. */
	private static final int PILE_MODEL = 20485;

	/** The pile starts after this long standing still and is full size after six hours. */
	private static final long START_MS = 30_000;
	private static final long FULL_MS = 6 * 60 * 60_000L;
	/** Sizes (128 = 1 tile): full size covers the player completely. */
	private static final int START_WIDTH = 60;
	private static final int FULL_WIDTH = 190;
	private static final int START_HEIGHT = 6;
	private static final int FULL_HEIGHT = 230;
	/** Snow lighting: brighter than the game's default, so the shaded sides aren't near black. */
	private static final int SNOW_AMBIENT = 100;
	private static final int SNOW_CONTRAST = 500;

	/** Burst: chunks for a tiny pile, extra chunks for a full one, and chunk sizes. */
	private static final int BURST_MIN_CHUNKS = 8;
	private static final int BURST_EXTRA_CHUNKS = 32;
	private static final int[] CHUNK_SIZES = {14, 20, 28};
	/** Chunk motion, per client cycle (20 ms): outward speed, upward speed, gravity. */
	private static final float CHUNK_OUT_MIN = 2f;
	private static final float CHUNK_OUT_MAX = 6f;
	private static final float CHUNK_UP_MIN = 4f;
	private static final float CHUNK_UP_MAX = 10f;
	private static final float GRAVITY = 0.5f;
	/** A chunk lives this many client cycles (50 = one second), then disappears. */
	private static final int CHUNK_LIFE = 55;

	/** Sizes are rounded to steps of this, so models are shared and rebuilt rarely. */
	private static final int SIZE_STEP = 4;
	/** Most snow models kept in memory; the oldest sizes are dropped first. */
	private static final int MODEL_CACHE = 200;

	private final Client client;
	private final Room room;
	private final BooleanSupplier hd;
	private final Random random = new Random();
	private final List<Chunk> chunks = new ArrayList<>();
	private final Map<Long, Model> models = new LinkedHashMap<Long, Model>(64, 0.75f, true)
	{
		@Override
		protected boolean removeEldestEntry(Map.Entry<Long, Model> eldest)
		{
			return size() > MODEL_CACHE;
		}
	};
	/** Width (x/z) and height (y) of the pile model, measured once. */
	private float[] modelSize;
	/**
	 * Snow brightness (0-127) while 117 HD is on. 117 HD lights the floor much darker than the
	 * normal renderer, so a full-white pile stood out. Dev: ::nmzpiles light N to match it by eye.
	 */
	private int hdLight = 70;

	/** Where the player is standing still, in local units; -1 when unknown. */
	/**
	 * How far (in 1/128 tile) you move off the pile's tile center before it bursts when you walk
	 * or run out: most of a tile, so it pops as your character actually leaves the spot.
	 */
	private int moveSlack = 96;
	private int anchorX = -1;
	private int anchorY = -1;
	private int anchorPlane = -1;
	private long stillMs;
	/** The pile on the player right now, or null. */
	private Pile pile;
	private long lastUpdate;

	SnowPiles(Client client, Room room, BooleanSupplier hd)
	{
		this.client = client;
		this.room = room;
		this.hd = hd;
	}

	/** Called every game tick while the theme and the setting are on. */
	void update()
	{
		long now = System.currentTimeMillis();
		long elapsed = lastUpdate == 0 ? 0 : Math.max(0, Math.min(5_000, now - lastUpdate));
		lastUpdate = now;
		chunks.removeIf(c -> !c.isActive());
		Player player = client.getLocalPlayer();
		if (player == null)
		{
			return;
		}
		LocalPoint lp = player.getLocalLocation();
		int plane = client.getTopLevelWorldView().getPlane();
		int tileX = lp.getX() >> 7 << 7 | 64;
		int tileY = lp.getY() >> 7 << 7 | 64;
		if (tileX != anchorX || tileY != anchorY || plane != anchorPlane)
		{
			// Stepped off: the pile bursts, and the build-up starts over at the new spot.
			if (pile != null)
			{
				burst(pile);
				pile.remove();
				pile = null;
			}
			anchorX = tileX;
			anchorY = tileY;
			anchorPlane = plane;
			stillMs = 0;
		}
		else
		{
			advance(elapsed);
		}
		show();
	}

	/**
	 * Called every frame: bursts the pile the moment you click away (a walk destination off the
	 * pile's tile) or start sliding off its spot, instead of waiting for the next game tick.
	 */
	void checkMoving()
	{
		if (pile == null)
		{
			return;
		}
		Player player = client.getLocalPlayer();
		if (player == null)
		{
			return;
		}
		LocalPoint lp = player.getLocalLocation();
		if (Math.abs(lp.getX() - anchorX) > moveSlack || Math.abs(lp.getY() - anchorY) > moveSlack)
		{
			pop();
		}
	}

	/**
	 * Called on a "Walk here" click. Clicking your own tile (or the pile) bursts it right away;
	 * a click elsewhere waits until you have moved off the spot (see checkMoving).
	 */
	void walkClicked(LocalPoint target)
	{
		if (pile == null)
		{
			return;
		}
		boolean ownTile = target != null && (target.getX() >> 7 << 7 | 64) == anchorX
			&& (target.getY() >> 7 << 7 | 64) == anchorY;
		if (ownTile || hovered() != null)
		{
			pop();
		}
	}

	/** The "Shake off" menu option on the pile itself: bursts right away. */
	void shakeOff()
	{
		pop();
	}

	/** The pile's object if the mouse is over it, else null. */
	RuneLiteObject hovered()
	{
		if (pile == null || pile.obj == null || client.isMenuOpen())
		{
			return null;
		}
		RuneLiteObject obj = pile.obj;
		Model model = obj.getModel();
		net.runelite.api.Point mouse = client.getMouseCanvasPosition();
		if (model == null || mouse == null)
		{
			return null;
		}
		LocalPoint lp = obj.getLocation();
		Shape box = Perspective.getClickbox(client, client.getTopLevelWorldView(), model, obj.getOrientation(),
			lp.getX(), lp.getY(), Perspective.getTileHeight(client, lp, pile.plane));
		return box != null && box.contains(mouse.getX(), mouse.getY()) ? obj : null;
	}

	/** Dev: ::nmzpiles slack N sets how far you move (128 = 1 tile) before a walked-off pile bursts. */
	void setMoveSlack(int units)
	{
		moveSlack = Math.max(0, units);
	}

	private void pop()
	{
		if (pile == null)
		{
			return;
		}
		burst(pile);
		pile.remove();
		pile = null;
		// The next tick anchors the build-up at wherever you end up.
		anchorX = -1;
		anchorY = -1;
		anchorPlane = -1;
		stillMs = 0;
	}

	/** Dev: pretends the player has stood still this much longer. */
	void fastForward(long ms)
	{
		advance(ms);
		show();
	}

	private void advance(long ms)
	{
		if (anchorX < 0)
		{
			return;
		}
		stillMs += ms;
		if (pile == null && stillMs >= START_MS)
		{
			pile = new Pile(anchorX, anchorY, anchorPlane, random.nextInt(2048));
		}
		if (pile != null)
		{
			pile.age = stillMs - START_MS;
		}
	}

	/** Sizes the pile for how long the player has stood still and keeps its object in the scene. */
	private void show()
	{
		if (pile == null)
		{
			return;
		}
		float f = Math.min(1f, pile.age / (float) FULL_MS);
		int width = Math.round(START_WIDTH + (FULL_WIDTH - START_WIDTH) * f);
		int height = Math.round(START_HEIGHT + (FULL_HEIGHT - START_HEIGHT) * f);
		// Never reach a plinth, potion or power-up (they can spawn next to the pile later).
		int allowed = room.widthAt(pile.x, pile.y);
		if (width > allowed)
		{
			height = allowed <= 0 ? 0 : height * allowed / Math.max(1, width);
			width = Math.max(0, allowed);
		}
		pile.shownWidth = width;
		pile.shownHeight = height;
		pile.show(width, height);
	}

	/** Throws chunks of snow out of the pile; more for a bigger pile. */
	private void burst(Pile p)
	{
		if (p.obj == null || p.shownHeight <= 0)
		{
			return;
		}
		float size = Math.min(1f, p.shownHeight / (float) FULL_HEIGHT);
		int count = BURST_MIN_CHUNKS + Math.round(BURST_EXTRA_CHUNKS * size);
		int light = hd.getAsBoolean() ? hdLight : -1;
		LocalPoint center = new LocalPoint(p.x, p.y, client.getTopLevelWorldView());
		int ground = Perspective.getTileHeight(client, center, p.plane);
		float radius = p.shownWidth / 2f;
		for (int i = 0; i < count; i++)
		{
			int chunkSize = CHUNK_SIZES[random.nextInt(CHUNK_SIZES.length)];
			Model m = model(chunkSize, chunkSize * 3 / 4, light);
			if (m == null)
			{
				return;
			}
			double angle = random.nextDouble() * Math.PI * 2;
			float start = (float) Math.sqrt(random.nextFloat()) * radius * 0.8f;
			float out = CHUNK_OUT_MIN + random.nextFloat() * (CHUNK_OUT_MAX - CHUNK_OUT_MIN);
			Chunk c = new Chunk(m, ground);
			c.x = p.x + (float) Math.cos(angle) * start;
			c.y = p.y + (float) Math.sin(angle) * start;
			c.height = random.nextFloat() * p.shownHeight * 0.8f;
			c.vx = (float) Math.cos(angle) * out;
			c.vy = (float) Math.sin(angle) * out;
			c.vz = CHUNK_UP_MIN + random.nextFloat() * (CHUNK_UP_MAX - CHUNK_UP_MIN);
			c.setLocation(new LocalPoint((int) c.x, (int) c.y, client.getTopLevelWorldView()), p.plane);
			c.setOrientation(random.nextInt(2048));
			c.place();
			c.setActive(true);
			chunks.add(c);
		}
	}

	/** Takes the pile out of the scene but keeps it, so it comes back after a reload. */
	void hide()
	{
		if (pile != null)
		{
			pile.remove();
		}
		for (Chunk c : chunks)
		{
			c.setActive(false);
		}
		chunks.clear();
	}

	/** Removes the pile and starts over. */
	void clear()
	{
		hide();
		pile = null;
		anchorX = -1;
		anchorY = -1;
		anchorPlane = -1;
		stillMs = 0;
		lastUpdate = 0;
	}

	/** Dev status line. */
	String status()
	{
		return "still for " + stillMs / 60_000 + " min, pile "
			+ (pile == null ? "none" : pile.shownWidth + " wide, " + pile.shownHeight + " tall")
			+ " (full: " + FULL_WIDTH + " x " + FULL_HEIGHT + " after 6 hours), 117 HD snow brightness " + hdLight;
	}

	/** Dev: snow brightness while 117 HD is on (0-127). */
	void setHdLight(int light)
	{
		hdLight = Math.max(0, Math.min(127, light));
		show();
	}

	/** The pile model at this size, snow colored (before lighting, so the shading stays). */
	private Model model(int width, int height, int light)
	{
		if (modelSize == null)
		{
			ModelData base = client.loadModelData(PILE_MODEL);
			if (base == null || base.getVerticesCount() == 0)
			{
				return null;
			}
			int n = base.getVerticesCount();
			modelSize = new float[]{
				Math.max(1f, Math.max(extent(base.getVerticesX(), n), extent(base.getVerticesZ(), n))),
				Math.max(1f, extent(base.getVerticesY(), n))};
		}
		long key = (long) (light + 1) << 32 | (long) width << 16 | height;
		return models.computeIfAbsent(key, k ->
		{
			int sx = Math.max(1, Math.round(width * 128f / modelSize[0]));
			int sy = Math.max(1, Math.round(height * 128f / modelSize[1]));
			ModelData data = client.loadModelData(PILE_MODEL).shallowCopy().cloneVertices().cloneColors();
			short[] colors = data.getFaceColors();
			short[] tex = data.getFaceTextures();
			for (int i = 0; i < colors.length; i++)
			{
				if (tex == null || i >= tex.length || tex[i] == -1)
				{
					colors[i] = (short) (light < 0 ? WinterPalette.ground(colors[i] & 0xFFFF)
						: WinterPalette.snowAt(colors[i] & 0xFFFF, light));
				}
			}
			return data.scale(sx, sy, sx).light(SNOW_AMBIENT, SNOW_CONTRAST,
				ModelData.DEFAULT_X, ModelData.DEFAULT_Y, ModelData.DEFAULT_Z);
		});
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
		return hi - lo;
	}

	/** One chunk of a burst pile: flies out, falls, lands and disappears. Moved every frame. */
	private final class Chunk extends RuneLiteObject
	{
		private final int ground;
		float x;
		float y;
		float height;
		float vx;
		float vy;
		float vz;
		private int age;

		Chunk(Model model, int ground)
		{
			super(client);
			this.ground = ground;
			setModel(model);
		}

		@Override
		public void tick(int ticksSinceLastFrame)
		{
			if (client.getGameState() != GameState.LOGGED_IN)
			{
				return;
			}
			int elapsed = Math.max(0, Math.min(10, ticksSinceLastFrame));
			age += elapsed;
			if (age >= CHUNK_LIFE)
			{
				setActive(false);
				return;
			}
			if (height > 0 || vz > 0)
			{
				x += vx * elapsed;
				y += vy * elapsed;
				height += vz * elapsed;
				vz -= GRAVITY * elapsed;
				if (height <= 0)
				{
					// Landed: stays put until it disappears.
					height = 0;
					vz = 0;
				}
			}
			place();
		}

		void place()
		{
			setX((int) x);
			setY((int) y);
			// Z points down: ground height minus height is above the ground.
			setZ(Math.round(ground - height));
		}
	}

	private final class Pile
	{
		final int x;
		final int y;
		final int plane;
		final int orientation;
		long age;
		int shownWidth;
		int shownHeight;
		long key = -1;
		RuneLiteObject obj;

		Pile(int x, int y, int plane, int orientation)
		{
			this.x = x;
			this.y = y;
			this.plane = plane;
			this.orientation = orientation;
		}

		void show(int w, int h)
		{
			w = w / SIZE_STEP * SIZE_STEP;
			h = h / SIZE_STEP * SIZE_STEP;
			if (w <= 0 || h <= 0)
			{
				remove();
				return;
			}
			// -1 = normal snow color; otherwise the darker 117 HD snow brightness.
			int light = hd.getAsBoolean() ? hdLight : -1;
			long k = (long) (light + 1) << 32 | (long) w << 16 | h;
			if (obj != null && k == key)
			{
				return;
			}
			Model m = model(w, h, light);
			if (m == null)
			{
				return;
			}
			if (obj == null)
			{
				obj = client.createRuneLiteObject();
				obj.setLocation(new LocalPoint(x, y, client.getTopLevelWorldView()), plane);
				obj.setOrientation(orientation);
			}
			obj.setModel(m);
			if (!obj.isActive())
			{
				obj.setActive(true);
			}
			key = k;
		}

		void remove()
		{
			if (obj != null)
			{
				obj.setActive(false);
				obj = null;
			}
			key = -1;
		}
	}
}
