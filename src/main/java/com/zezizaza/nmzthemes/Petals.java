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
import net.runelite.api.Client;
import net.runelite.api.Model;
import net.runelite.api.ModelData;

/**
 * Flower heads cut from the Enchanted Valley's little flowers (objects 16271-16274), for falling
 * petals. Each head is one flower's bright faces (petals and center), with the
 * stem and the other flowers of the model hidden.
 */
final class Petals
{
	/** Little flower models and their recolors (15-bit RGB pairs as the cache dump writes them). */
	private static final int[] HEAD_MODELS = {16286, 16287, 16288, 16289};
	private static final short[][] YELLOW_WHITE = {{2014, 23221}, {1118, 32748}, {320, 5536}};
	private static final short[][][] HEAD_RECOLORS = {{}, YELLOW_WHITE, {}, YELLOW_WHITE};
	/** Faces at least this light (0-127, before lighting) count as petals; stems are darker. */
	private static final int PETAL_LIGHT = 55;
	/** Light petals (white) also come in pink, for a few pink petals in the mix. */
	private static final int PINK = 61 << 10 | 4 << 7;
	/** Falling petal sizes (radius, in 1/128 tile). */
	private static final float[] FALL_SIZES = {6f, 9f};
	private static String info = "";

	private Petals()
	{
	}

	/** Falling petal models: every flower head, plain and pink, at each size. Null if none loaded. */
	static Model[] falling(Client client)
	{
		List<Model> out = new ArrayList<>();
		for (float size : FALL_SIZES)
		{
			for (ModelData head : heads(client, size))
			{
				out.add(head.light(64 + 40, 768 + 10 * 25, ModelData.DEFAULT_X, ModelData.DEFAULT_Y,
					ModelData.DEFAULT_Z));
			}
		}
		return out.isEmpty() ? null : out.toArray(new Model[0]);
	}

	static String info()
	{
		return info;
	}

	/** One head from each flower model, plus a pink copy of each, unlit, at this radius. */
	private static List<ModelData> heads(Client client, float radius)
	{
		List<ModelData> out = new ArrayList<>();
		StringBuilder kept = new StringBuilder("heads, faces kept:");
		for (int m = 0; m < HEAD_MODELS.length; m++)
		{
			ModelData src = client.loadModelData(HEAD_MODELS[m]);
			if (src == null || src.getFaceCount() == 0)
			{
				continue;
			}
			ModelData head = src.shallowCopy().cloneVertices().cloneColors().cloneTransparencies(true);
			MeadowPalette.recolorRgb15(head.getFaceColors(), HEAD_RECOLORS[m]);
			int keptFaces = keepHead(head, radius);
			kept.append(' ').append(HEAD_MODELS[m]).append('=').append(keptFaces)
				.append('/').append(head.getFaceCount());
			if (keptFaces == 0)
			{
				continue;
			}
			out.add(head);
			ModelData pink = head.shallowCopy().cloneColors();
			short[] colors = pink.getFaceColors();
			for (int f = 0; f < colors.length; f++)
			{
				int hsl = colors[f] & 0xFFFF;
				if ((hsl >> 7 & 7) <= 1 && (hsl & 127) >= 90)
				{
					colors[f] = (short) (PINK | Math.min(127, (hsl & 127) - 8));
				}
			}
			out.add(pink);
		}
		info = out.size() + " " + kept;
		return out;
	}

	/**
	 * Keeps the biggest connected group of light (petal) faces, centered and scaled to the radius.
	 * Every other face is made fully see-through and its unused points moved to the middle.
	 * Returns how many faces were kept (0 if the model has no petal faces).
	 */
	private static int keepHead(ModelData data, float radius)
	{
		int n = data.getVerticesCount();
		int faces = data.getFaceCount();
		int[] a = data.getFaceIndices1();
		int[] b = data.getFaceIndices2();
		int[] c = data.getFaceIndices3();
		short[] colors = data.getFaceColors();
		byte[] alpha = data.getFaceTransparencies();
		boolean[] petal = new boolean[faces];
		int[] group = new int[n];
		for (int i = 0; i < n; i++)
		{
			group[i] = i;
		}
		for (int f = 0; f < faces; f++)
		{
			int hsl = colors[f] & 0xFFFF;
			petal[f] = (hsl & 127) >= PETAL_LIGHT;
			if (petal[f])
			{
				join(group, a[f], b[f]);
				join(group, a[f], c[f]);
			}
		}
		int[] size = new int[n];
		int keep = -1;
		for (int f = 0; f < faces; f++)
		{
			if (petal[f])
			{
				int g = find(group, a[f]);
				size[g]++;
				if (keep < 0 || size[g] > size[keep])
				{
					keep = g;
				}
			}
		}
		if (keep < 0)
		{
			return 0;
		}
		int keptFaces = 0;
		boolean[] used = new boolean[n];
		for (int f = 0; f < faces; f++)
		{
			boolean kept = petal[f] && find(group, a[f]) == keep;
			if (kept)
			{
				keptFaces++;
				used[a[f]] = true;
				used[b[f]] = true;
				used[c[f]] = true;
			}
			else if (alpha != null)
			{
				alpha[f] = (byte) 255;
			}
		}
		float[] x = data.getVerticesX();
		float[] y = data.getVerticesY();
		float[] z = data.getVerticesZ();
		float[] lo = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
		float[] hi = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
		for (int i = 0; i < n; i++)
		{
			if (used[i])
			{
				float[] p = {x[i], y[i], z[i]};
				for (int axis = 0; axis < 3; axis++)
				{
					lo[axis] = Math.min(lo[axis], p[axis]);
					hi[axis] = Math.max(hi[axis], p[axis]);
				}
			}
		}
		float cx = (lo[0] + hi[0]) / 2;
		float cy = (lo[1] + hi[1]) / 2;
		float cz = (lo[2] + hi[2]) / 2;
		float widest = Math.max(hi[0] - lo[0], Math.max(hi[1] - lo[1], hi[2] - lo[2]));
		float scale = radius * 2 / Math.max(1f, widest);
		for (int i = 0; i < n; i++)
		{
			x[i] = used[i] ? (x[i] - cx) * scale : 0;
			y[i] = used[i] ? (y[i] - cy) * scale : 0;
			z[i] = used[i] ? (z[i] - cz) * scale : 0;
		}
		// Editing the vertex arrays leaves the model's cached size stale; a zero move resets it.
		data.translate(0, 0, 0);
		return keptFaces;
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
		group[find(group, i)] = find(group, j);
	}
}
