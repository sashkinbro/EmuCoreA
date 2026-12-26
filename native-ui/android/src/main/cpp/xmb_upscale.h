// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#pragma once

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <vector>

namespace xmb {

// Four channels handled at once (NEON on the phone, SSE on the PC).
typedef float Float4 __attribute__((vector_size(16)));

inline Float4 Splat(float v) { return Float4{v, v, v, v}; }
inline Float4 Min4(Float4 a, Float4 b) { return a < b ? a : b; }
inline Float4 Max4(Float4 a, Float4 b) { return a > b ? a : b; }

// Enlarges a small firmware picture for a high-resolution screen: a smooth cubic filter gives round
// outlines, and the result is then steepened between the darkest and the lightest value around each
// point, which brings the edges back to the width of a screen pixel or two without halos. Flat and
// softly shaded areas are left as they are. Every channel has its own steepness; 1 only smooths.
inline std::vector<Float4> UpscaleSharp(const std::vector<Float4> &source, int width, int height, int factor,
                                        Float4 steepness) {
	auto cubic = [](float x) {  // Mitchell-Netravali
		x = std::fabs(x);
		if (x < 1.0f) return (7.0f * x * x * x - 12.0f * x * x + 16.0f / 3.0f) / 6.0f;
		if (x < 2.0f) return (-7.0f / 3.0f * x * x * x + 12.0f * x * x - 20.0f * x + 32.0f / 3.0f) / 6.0f;
		return 0.0f;
	};
	// The same few phases repeat for every source pixel.
	struct Phase {
		int base;  // the lower of the two source pixels around the point, relative to the current one
		Float4 weight[4];
		Float4 blend;
	};
	std::vector<Phase> phases((size_t)factor);
	for (int i = 0; i < factor; ++i) {
		const float centre = ((float)i + 0.5f) / (float)factor - 0.5f;
		Phase &phase = phases[(size_t)i];
		phase.base = (int)std::floor(centre);
		phase.blend = Splat(centre - (float)phase.base);
		for (int k = 0; k < 4; ++k) phase.weight[k] = Splat(cubic(centre - (float)(phase.base - 1 + k)));
	}
	auto at = [](int value, int size) { return std::clamp(value, 0, size - 1); };

	// Darkest and lightest value of the 3x3 pixels around each one.
	const size_t count = (size_t)width * height;
	std::vector<Float4> across_low(count), across_high(count), low(count), high(count);
	for (int y = 0; y < height; ++y) {
		const Float4 *row = &source[(size_t)y * width];
		for (int x = 0; x < width; ++x) {
			const Float4 left = row[at(x - 1, width)];
			const Float4 right = row[at(x + 1, width)];
			across_low[(size_t)y * width + x] = Min4(Min4(left, right), row[x]);
			across_high[(size_t)y * width + x] = Max4(Max4(left, right), row[x]);
		}
	}
	for (int y = 0; y < height; ++y) {
		const size_t above = (size_t)at(y - 1, height) * width;
		const size_t below = (size_t)at(y + 1, height) * width;
		const size_t here = (size_t)y * width;
		for (int x = 0; x < width; ++x) {
			low[here + x] = Min4(Min4(across_low[above + x], across_low[below + x]), across_low[here + x]);
			high[here + x] = Max4(Max4(across_high[above + x], across_high[below + x]), across_high[here + x]);
		}
	}

	const int out_w = width * factor;
	std::vector<Float4> rows((size_t)out_w * height), rows_low(rows.size()), rows_high(rows.size());
	for (int y = 0; y < height; ++y) {
		const Float4 *in = &source[(size_t)y * width];
		const Float4 *in_low = &low[(size_t)y * width];
		const Float4 *in_high = &high[(size_t)y * width];
		size_t o = (size_t)y * out_w;
		for (int x = 0; x < width; ++x) {
			for (const Phase &phase : phases) {
				const int p0 = at(x + phase.base - 1, width);
				const int p1 = at(x + phase.base, width);
				const int p2 = at(x + phase.base + 1, width);
				const int p3 = at(x + phase.base + 2, width);
				rows[o] = phase.weight[0] * in[p0] + phase.weight[1] * in[p1] + phase.weight[2] * in[p2] +
				          phase.weight[3] * in[p3];
				rows_low[o] = in_low[p1] + (in_low[p2] - in_low[p1]) * phase.blend;
				rows_high[o] = in_high[p1] + (in_high[p2] - in_high[p1]) * phase.blend;
				++o;
			}
		}
	}
	std::vector<Float4> out((size_t)out_w * height * factor);
	Float4 *to = out.data();
	const Float4 half = Splat(0.5f);
	for (int y = 0; y < height; ++y) {
		for (const Phase &phase : phases) {
			const size_t p0 = (size_t)at(y + phase.base - 1, height) * out_w;
			const size_t p1 = (size_t)at(y + phase.base, height) * out_w;
			const size_t p2 = (size_t)at(y + phase.base + 1, height) * out_w;
			const size_t p3 = (size_t)at(y + phase.base + 2, height) * out_w;
			for (int x = 0; x < out_w; ++x) {
				const Float4 value = phase.weight[0] * rows[p0 + x] + phase.weight[1] * rows[p1 + x] +
				                     phase.weight[2] * rows[p2 + x] + phase.weight[3] * rows[p3 + x];
				const Float4 lo = rows_low[p1 + x] + (rows_low[p2 + x] - rows_low[p1 + x]) * phase.blend;
				const Float4 hi = rows_high[p1 + x] + (rows_high[p2 + x] - rows_high[p1 + x]) * phase.blend;
				const Float4 middle = (lo + hi) * half;
				*to++ = Min4(Max4(middle + (value - middle) * steepness, lo), hi);
			}
		}
	}
	return out;
}

// The same for an RGBA picture. Works on premultiplied colour, so no dark or light rim appears.
inline std::vector<uint8_t> UpscaleSharpRgba(const std::vector<uint8_t> &rgba, int width, int height, int factor,
                                             float steepness) {
	std::vector<Float4> source((size_t)width * height);
	for (size_t i = 0; i < source.size(); ++i) {
		const float alpha = rgba[i * 4 + 3];
		const float scale = alpha / 255.0f;
		source[i] = Float4{rgba[i * 4] * scale, rgba[i * 4 + 1] * scale, rgba[i * 4 + 2] * scale, alpha};
	}
	const std::vector<Float4> large = UpscaleSharp(source, width, height, factor, Splat(steepness));
	std::vector<uint8_t> out(large.size() * 4, 0);
	for (size_t i = 0; i < large.size(); ++i) {
		const float alpha = large[i][3];
		if (alpha <= 0.5f) continue;
		const float scale = 255.0f / alpha;
		for (int c = 0; c < 3; ++c) out[i * 4 + c] = (uint8_t)std::min(large[i][c] * scale + 0.5f, 255.0f);
		out[i * 4 + 3] = (uint8_t)std::min(alpha + 0.5f, 255.0f);
	}
	return out;
}

}  // namespace xmb
