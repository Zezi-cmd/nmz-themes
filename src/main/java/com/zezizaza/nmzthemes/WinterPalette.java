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
 * Maps game colours to winter colours.
 * Game colours are 16-bit HSL: hue (6 bits), saturation (3 bits), lightness (7 bits).
 * Values outside 0..0xFFFF are special markers (hidden faces etc.) and are left alone.
 */
final class WinterPalette
{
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
		return pack(SNOW_HUE, 1, newLight);
	}

	/** Walls, rocks and scenery: pale icy blue, lighter than the original. */
	static int object(int hsl)
	{
		if (!isColor(hsl))
		{
			return hsl;
		}
		int light = hsl & 127;
		int newLight = 50 + light / 2;
		return pack(ICE_HUE, 2, newLight);
	}

	private static boolean isColor(int hsl)
	{
		return hsl >= 0 && hsl <= 0xFFFF;
	}

	private static int pack(int hue, int sat, int light)
	{
		return (hue & 63) << 10 | (sat & 7) << 7 | Math.min(127, Math.max(0, light));
	}
}
