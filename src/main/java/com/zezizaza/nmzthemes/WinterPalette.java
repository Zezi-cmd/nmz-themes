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

/**
 * Maps game colors to winter colors.
 * Game colors are 16-bit HSL: hue (6 bits), saturation (3 bits), lightness (7 bits).
 * Values outside 0..0xFFFF are special markers (hidden faces etc.) and are left alone.
 */
final class WinterPalette
{
	/** Green for the top of the potion vials. */
	private static final int VIAL_GREEN_HUE = 21;
	// Blue-ish hue on the 0-63 wheel. Tweak these to taste.
	private static final int SNOW_HUE = 42;
	private static final int ICE_HUE = 40;

	private WinterPalette()
	{
	}

	/** Floor tiles: near-white snow, keeping some of the original shading. */
	static int ground(int hsl)
	{
		if (!isColor(hsl))
		{
			return hsl;
		}
		int light = hsl & 127;
		int newLight = 90 + light * 30 / 127;
		return pack(SNOW_HUE, 0, newLight);
	}

	/** Snow at a set brightness (0-127), keeping a little of the original shading. */
	static int snowAt(int hsl, int light)
	{
		if (!isColor(hsl))
		{
			return hsl;
		}
		int shade = (hsl & 127) * 16 / 127 - 8;
		return pack(SNOW_HUE, 0, Math.max(0, Math.min(127, light + shade)));
	}

	/** Small floor rocks: gray-white, a bit darker than the snow floor so they read as bumps. */
	static int snowBump(int hsl)
	{
		if (!isColor(hsl))
		{
			return hsl;
		}
		int light = hsl & 127;
		return pack(SNOW_HUE, 0, 72 + light * 40 / 127);
	}

	/**
	 * Walls, rocks and scenery: frozen gray with a wide light-to-dark range, so shapes stay readable.
	 * The original hue nudges the blue a little, so different materials don't all match.
	 */
	static int object(int hsl)
	{
		if (!isColor(hsl))
		{
			return hsl;
		}
		int hue = ICE_HUE - 3 + ((hsl >> 10) & 63) % 7;
		int light = hsl & 127;
		int newLight = 12 + light * 95 / 127;
		// Saturation 1: frozen gray with only a hint of blue.
		return pack(hue, 1, newLight);
	}

	/** Snow on the flat tops of rocks: bright white with a little shading. */
	static int snowCap(int hsl)
	{
		if (!isColor(hsl))
		{
			return hsl;
		}
		int light = hsl & 127;
		return pack(SNOW_HUE, 0, 100 + light * 27 / 127);
	}

	/**
	 * Recolors unlit flame face colors in place. Keeps each face's lightness so the flame still has
	 * a bright core; red and white alternates faces between the two.
	 */
	static void flame(short[] colors, FlameColor color)
	{
		if (colors == null || color == FlameColor.CLASSIC)
		{
			return;
		}
		for (int i = 0; i < colors.length; i++)
		{
			int hsl = colors[i] & 0xFFFF;
			int light = hsl & 127;
			int out;
			if (i % 2 == 0)
			{
				out = pack(0, 7, Math.min(light, 70));
			}
			else
			{
				out = pack(0, 0, Math.max(light, 110));
			}
			colors[i] = (short) out;
		}
	}

	private static boolean isColor(int hsl)
	{
		return hsl >= 0 && hsl <= 0xFFFF;
	}

	/**
	 * Potion vial crown: same shading as the original brown and red crown, turned Christmas green.
	 * The rest of the vial keeps its original colors.
	 */
	static int vialTop(int hsl)
	{
		int sat = (hsl >> 7) & 7;
		int light = hsl & 127;
		return pack(VIAL_GREEN_HUE, Math.max(sat, 5), Math.max(light, 20));
	}

	/** Potion vial glass and the potion inside: red, like the spectator potion, keeping the shading. */
	static int vialBody(int hsl)
	{
		if (!isColor(hsl))
		{
			return hsl;
		}
		int light = hsl & 127;
		return pack(0, 6, clamp(light, 25, 90));
	}

	private static int clamp(int v, int lo, int hi)
	{
		return Math.max(lo, Math.min(hi, v));
	}

	private static int pack(int hue, int sat, int light)
	{
		return (hue & 63) << 10 | (sat & 7) << 7 | Math.min(127, Math.max(0, light));
	}
}
