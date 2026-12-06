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
 * Maps game colors to Enchanted Valley meadow colors: green grass, tan earth cliffs with grass on
 * top, mossy stones. Game colors are 16-bit HSL: hue (6 bits), saturation (3 bits), lightness (7 bits).
 * The starting values are estimated by eye from a screenshot of the valley, not taken from the game's
 * own floor colors, so they can be tuned in game with ::nmzmeadow.
 */
final class MeadowPalette
{
	/** Grass on the floor and on top of walls and rocks. */
	static int grassHue = 17;
	static int grassSat = 4;
	static int grassLight = 34;
	/** Earth cliffs, rocks and scenery. */
	static int earthHue = 6;
	static int earthSat = 3;
	static int earthLight = 40;

	private MeadowPalette()
	{
	}

	/** Floor tiles: grass, keeping some of the original shading so the floor isn't flat. */
	static int ground(int hsl)
	{
		if (!isColor(hsl))
		{
			return hsl;
		}
		int light = hsl & 127;
		// The original hue nudges the green a little, so the grass isn't one flat color.
		int hue = grassHue - 1 + ((hsl >> 10) & 63) % 3;
		return pack(hue, grassSat, grassLight - 10 + light * 30 / 127);
	}

	/** Walls, rocks and scenery: tan earth with a wide light-to-dark range, so shapes stay readable. */
	static int object(int hsl)
	{
		if (!isColor(hsl))
		{
			return hsl;
		}
		int hue = earthHue - 1 + ((hsl >> 10) & 63) % 3;
		int light = hsl & 127;
		return pack(hue, earthSat, earthLight - 28 + light * 80 / 127);
	}

	/** Grass on the flat tops of walls and rocks. */
	static int cap(int hsl)
	{
		if (!isColor(hsl))
		{
			return hsl;
		}
		int light = hsl & 127;
		return pack(grassHue, grassSat, grassLight - 6 + light * 24 / 127);
	}

	/** Small floor bits: mossy gray-green stones. */
	static int bump(int hsl)
	{
		if (!isColor(hsl))
		{
			return hsl;
		}
		int light = hsl & 127;
		return pack(grassHue - 3, 1, 30 + light * 40 / 127);
	}

	/** The cave top's recolor and the valley cliff top's, as 15-bit RGB from the cache dump. */
	private static final int CAVE_TOP_RGB = 7329;
	private static final int VALLEY_TOP_RGB = 19909;

	/**
	 * Cave tops in the valley's tan. The cave top and the valley's cliff top are the same model
	 * (834) with one recolor each: dark brown in the cave, tan in the valley. These colors are
	 * already lit, so faces near the cave's hue and saturation get the valley's, with their
	 * lightness scaled up by the same ratio (an estimate); other faces are the same in both.
	 */
	static int cliffTop(int hsl)
	{
		int cave = fromRgb15(CAVE_TOP_RGB);
		int valley = fromRgb15(VALLEY_TOP_RGB);
		if (!isColor(hsl) || Math.abs((hsl >> 10 & 63) - (cave >> 10 & 63)) > 1
			|| Math.abs((hsl >> 7 & 7) - (cave >> 7 & 7)) > 1)
		{
			return hsl;
		}
		int light = (hsl & 127) * Math.max(1, valley & 127) / Math.max(1, cave & 127);
		return (valley & ~127) | clamp(light, 0, 127);
	}

	/** How close (in 15-bit RGB steps) a model color must be to a recolor's source color to match. */
	private static final int RECOLOR_MATCH = 6;

	/**
	 * Applies recolors written as 15-bit RGB pairs {from, to}, the way the cache dump lists them.
	 * The model's colors are game colors, so each one is matched to the nearest source color within
	 * a few steps instead of exactly. Call cloneColors() first.
	 */
	static void recolorRgb15(short[] colors, short[][] pairs)
	{
		if (colors == null)
		{
			return;
		}
		for (int i = 0; i < colors.length; i++)
		{
			int rgb = toRgb15(colors[i] & 0xFFFF);
			int best = RECOLOR_MATCH + 1;
			for (short[] pair : pairs)
			{
				int d = rgbDistance(rgb, pair[0]);
				if (d < best)
				{
					best = d;
					colors[i] = (short) fromRgb15(pair[1]);
				}
			}
		}
	}

	/**
	 * A dump color (15-bit RGB, 5 bits each: how the valley's recolors are written in the cache
	 * dump) as a game color, the way the game's own floor colors are converted.
	 */
	static int fromRgb15(int rgb)
	{
		float r = (rgb >> 10 & 31) / 31f;
		float g = (rgb >> 5 & 31) / 31f;
		float b = (rgb & 31) / 31f;
		float max = Math.max(r, Math.max(g, b));
		float min = Math.min(r, Math.min(g, b));
		float l = (max + min) / 2;
		float h = 0;
		float sat = 0;
		if (max != min)
		{
			float d = max - min;
			sat = l < 0.5f ? d / (max + min) : d / (2 - max - min);
			if (max == r)
			{
				h = (g - b) / d;
			}
			else if (max == g)
			{
				h = 2 + (b - r) / d;
			}
			else
			{
				h = 4 + (r - g) / d;
			}
			h /= 6;
			if (h < 0)
			{
				h += 1;
			}
		}
		int hue = Math.min(255, (int) (h * 256));
		int s = Math.min(255, (int) (sat * 256));
		int lum = Math.min(255, (int) (l * 256));
		// The game keeps less saturation for light colors.
		if (lum > 179)
		{
			s /= 2;
		}
		if (lum > 192)
		{
			s /= 2;
		}
		if (lum > 217)
		{
			s /= 2;
		}
		if (lum > 243)
		{
			s /= 2;
		}
		return (hue / 4) << 10 | (s / 32) << 7 | lum / 2;
	}

	/** A game color as 15-bit RGB (5 bits each), for comparing with dump colors. */
	static int toRgb15(int hsl)
	{
		double h = (hsl >> 10 & 63) / 64.0 + 0.0078125;
		double s = (hsl >> 7 & 7) / 8.0 + 0.0625;
		double l = (hsl & 127) / 128.0;
		double q = l < 0.5 ? l * (1 + s) : l + s - l * s;
		double p = 2 * l - q;
		int r = channel(p, q, h + 1 / 3.0);
		int g = channel(p, q, h);
		int b = channel(p, q, h - 1 / 3.0);
		return r << 10 | g << 5 | b;
	}

	private static int channel(double p, double q, double t)
	{
		t = t < 0 ? t + 1 : t > 1 ? t - 1 : t;
		double v;
		if (t < 1 / 6.0)
		{
			v = p + (q - p) * 6 * t;
		}
		else if (t < 0.5)
		{
			v = q;
		}
		else if (t < 2 / 3.0)
		{
			v = p + (q - p) * (2 / 3.0 - t) * 6;
		}
		else
		{
			v = p;
		}
		return clamp((int) Math.round(v * 31), 0, 31);
	}

	/** Distance between two 15-bit RGB colors (sum of the channel differences, 0-93). */
	static int rgbDistance(int a, int b)
	{
		return Math.abs((a >> 10 & 31) - (b >> 10 & 31)) + Math.abs((a >> 5 & 31) - (b >> 5 & 31))
			+ Math.abs((a & 31) - (b & 31));
	}

	/** Dev tuning: sets grass or earth colors. Returns false for an unknown name. */
	static boolean tune(String what, int hue, int sat, int light)
	{
		if ("grass".equals(what))
		{
			grassHue = hue & 63;
			grassSat = sat & 7;
			grassLight = clamp(light, 0, 127);
			return true;
		}
		if ("earth".equals(what))
		{
			earthHue = hue & 63;
			earthSat = sat & 7;
			earthLight = clamp(light, 0, 127);
			return true;
		}
		return false;
	}

	static String status()
	{
		return "grass " + grassHue + " " + grassSat + " " + grassLight
			+ ", earth " + earthHue + " " + earthSat + " " + earthLight;
	}

	private static boolean isColor(int hsl)
	{
		return hsl >= 0 && hsl <= 0xFFFF;
	}

	private static int clamp(int v, int lo, int hi)
	{
		return Math.max(lo, Math.min(hi, v));
	}

	private static int pack(int hue, int sat, int light)
	{
		return (hue & 63) << 10 | (sat & 7) << 7 | clamp(light, 0, 127);
	}
}
