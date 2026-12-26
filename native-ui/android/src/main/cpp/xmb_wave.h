// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#pragma once

#include <algorithm>
#include <cmath>

// The background of the firmware's Original theme: two overlapping silhouettes that add light to
// the month's gradient. Everything here was measured from frames of the 6.60 shell (see
// native-ui/docs/reference.md); the firmware's own model (mdl_bg.gmo) is the other wave, the thin
// lines of the Classic theme.
namespace xmb {

constexpr float kFillWaveLoopSeconds = 96.0f;

struct FillWaveTerm {
	float amplitude;  // virtual pixels
	float k;          // radians per virtual pixel
	int turns;        // whole cycles per loop, so the loop has no seam
	float phase;
};

// Mean height of the two crests, and half of the distance between them.
constexpr float kFillWaveMeanY = 153.6f;
constexpr FillWaveTerm kFillWaveMean[] = {
	{36.03f, 0.00590f, 3, 0.238f},  {17.05f, 0.00820f, 2, 1.701f},  {15.14f, 0.00860f, 5, -2.412f},
	{12.70f, 0.00930f, 6, -2.558f}, {14.75f, 0.00300f, 1, 2.869f},  {3.70f, 0.00460f, 0, 1.748f},
	{4.50f, 0.00770f, 7, -2.403f},
};
constexpr float kFillWaveHalfGapY = 0.31f;
constexpr FillWaveTerm kFillWaveHalfGap[] = {
	{2.33f, 0.00590f, 3, -0.968f}, {2.13f, 0.01660f, 7, -1.875f}, {2.44f, 0.00780f, 4, 0.052f},
	{2.60f, 0.00820f, 2, 0.418f},  {1.58f, 0.00050f, 9, -0.952f},
};

// Crest heights of both silhouettes at x (virtual pixels from the left) and time (seconds).
inline void FillWaveCrests(float x, float seconds, float *first, float *second) {
	const float turn = seconds * (6.28318531f / kFillWaveLoopSeconds);
	float mean = kFillWaveMeanY;
	for (const FillWaveTerm &term : kFillWaveMean) {
		mean += term.amplitude * std::sin(term.k * x - (float)term.turns * turn + term.phase);
	}
	float half_gap = kFillWaveHalfGapY;
	for (const FillWaveTerm &term : kFillWaveHalfGap) {
		half_gap += term.amplitude * std::sin(term.k * x - (float)term.turns * turn + term.phase);
	}
	// The highest crest ever measured is at 105; ease anything above it instead of letting a
	// coincidence of all the terms push the wave into the category row.
	if (mean < 112.0f) {
		mean = 112.0f - (112.0f - mean) * 0.35f;
	}
	*first = mean + half_gap;
	*second = mean - half_gap;
}

// Light the wave adds at full depth (0..255 per channel).
struct FillWaveLight {
	unsigned char r, g, b;
	bool crest_only;  // the four gradient colours: bright at the crest, fading out below it
};

constexpr FillWaveLight kFillWaveMonths[12] = {
	{38, 38, 36, false},  {42, 42, 0, false},   {89, 60, 8, false},   {60, 87, 25, false},
	{96, 74, 25, false},  {116, 68, 40, false}, {97, 77, 32, false},  {60, 70, 74, false},
	{118, 35, 60, false}, {60, 77, 28, false},  {128, 54, 7, false},  {48, 80, 18, false},
};

constexpr FillWaveLight kFillWaveColors[22] = {
	{60, 61, 26, false},   {100, 109, 31, false}, {120, 158, 102, false}, {75, 90, 65, false},
	{88, 110, 83, false},  {107, 100, 99, false}, {73, 65, 62, false},    {91, 74, 74, false},
	{103, 80, 82, false},  {33, 50, 56, false},   {57, 70, 81, false},    {73, 95, 97, false},
	{80, 80, 84, false},   {80, 80, 83, false},   {77, 77, 80, false},    {76, 76, 76, false},
	{58, 43, 33, false},   {54, 54, 54, false},   {112, 65, 110, true},   {112, 45, 58, true},
	{64, 65, 3, true},     {80, 78, 39, true},
};

// Colour of the option panels, drawn over the background at the alpha of tex_optionmenu_base.
constexpr unsigned char kPanelMonths[12][3] = {
	{105, 105, 105}, {196, 148, 0},  {61, 118, 0},   {212, 50, 95},  {0, 88, 0},     {156, 50, 161},
	{0, 148, 133},   {5, 172, 194},  {148, 82, 179}, {197, 118, 0},  {118, 62, 50},  {149, 24, 0},
};

constexpr unsigned char kPanelColors[22][3] = {
	{212, 50, 95},   {212, 50, 95},   {212, 50, 95},   {115, 20, 82},   {115, 20, 82},   {115, 20, 82},
	{72, 38, 128},   {72, 38, 128},   {72, 38, 128},   {0, 123, 42},    {0, 123, 42},    {0, 123, 42},
	{113, 113, 133}, {113, 113, 133}, {113, 113, 133}, {113, 113, 133}, {180, 158, 197}, {113, 113, 133},
	{191, 82, 215},  {212, 50, 95},   {196, 148, 0},   {104, 79, 28},
};

}  // namespace xmb
