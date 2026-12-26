// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

// Draws the XMB scene on the PC, into an off-screen surface, and saves frames, so a change
// can be looked at in any aspect ratio, and next to the reference captures, without a device.
// Build and run it with tools/render_frames.py.
//
// xmb_frames <resource root> <width>x<height> <command>...
//   key:up|down|left|right|confirm|back|options   press a button
//   tap:x,y     touch at a normalized position        swipe:0..3   up, down, left, right
//   wait:s      draw for that many seconds            shot:file    save the frame (PPM)
//   set:name=n  change a setting (see kSettings)      state:c,i    category and item
//   games:file  lines of title|icon|pic1|pic0         saves:file   lines of title|slot|date|preview
//   battery:n   level; negative when charging         touch:0|1    touch mode
//   status:wbcm Wi-Fi, Bluetooth, connected, muted as 0/1 digits
//   strings:f   lines of key|text                     stats:       frame cost since the last call

#include <EGL/egl.h>

#include <chrono>
#include <cstdlib>
#include <fstream>
#include <sstream>
#include <thread>

#include "xmb_renderer.h"

namespace xmb {
void PlaySound(int) {}
void GameSelected(int index) { std::printf("game selected %d\n", index); }
void GameFocused(int) {}
void ExitRequested() { std::printf("exit requested\n"); }
void SaveSelected(int index) { std::printf("save selected %d\n", index); }
void DeleteSaveRequested(int index) { std::printf("delete save %d\n", index); }
void DeleteGameRequested(int index) { std::printf("delete game %d\n", index); }
void SettingsChanged(const XmbSettings &) { std::printf("settings changed\n"); }
void OpenBrowserRequested(const std::string &url) { std::printf("open %s\n", url.c_str()); }
bool RasterizeFallbackGlyph(uint32_t, FallbackGlyph *, std::vector<uint8_t> *) { return false; }
}  // namespace xmb

namespace {

struct IntSetting {
	const char *name;
	int xmb::XmbSettings::*field;
};
const IntSetting kIntSettings[] = {
	{"theme", &xmb::XmbSettings::theme_style},     {"color", &xmb::XmbSettings::color_index},
	{"bg", &xmb::XmbSettings::bg_mode},            {"wave", &xmb::XmbSettings::wave_mode},
	{"date", &xmb::XmbSettings::date_format},      {"aspect", &xmb::XmbSettings::aspect_mode},
};
struct BoolSetting {
	const char *name;
	bool xmb::XmbSettings::*field;
};
const BoolSetting kBoolSettings[] = {
	{"24h", &xmb::XmbSettings::time_24h},          {"swap", &xmb::XmbSettings::swap_confirm},
	{"avls", &xmb::XmbSettings::avls_enabled},     {"keytone", &xmb::XmbSettings::key_tone},
	{"bgm", &xmb::XmbSettings::bgm_enabled},
};

std::vector<std::vector<std::string>> ReadRows(const std::string &path) {
	std::vector<std::vector<std::string>> rows;
	std::ifstream in(path, std::ios::binary);
	std::string line;
	while (std::getline(in, line)) {
		if (!line.empty() && line.back() == '\r') line.pop_back();
		if (line.empty()) continue;
		std::vector<std::string> row;
		std::stringstream cells(line);
		std::string cell;
		while (std::getline(cells, cell, '|')) row.push_back(cell);
		row.resize(std::max<size_t>(row.size(), 4));
		rows.push_back(row);
	}
	return rows;
}

int Fail(const char *what) {
	std::fprintf(stderr, "%s\n", what);
	return 1;
}

}  // namespace

int main(int argc, char **argv) {
	int width = 0;
	int height = 0;
	if (argc < 3 || std::sscanf(argv[2], "%dx%d", &width, &height) != 2) return Fail("usage: see the file header");

	EGLDisplay display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
	if (!eglInitialize(display, nullptr, nullptr)) return Fail("eglInitialize failed");
	const EGLint config_attributes[] = {EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT, EGL_SURFACE_TYPE, EGL_PBUFFER_BIT,
	                                    EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8, EGL_NONE};
	EGLConfig config = nullptr;
	EGLint configs = 0;
	if (!eglChooseConfig(display, config_attributes, &config, 1, &configs) || configs < 1) return Fail("no EGL config");
	const EGLint surface_attributes[] = {EGL_WIDTH, width, EGL_HEIGHT, height, EGL_NONE};
	EGLSurface surface = eglCreatePbufferSurface(display, config, surface_attributes);
	const EGLint context_attributes[] = {EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE};
	EGLContext context = eglCreateContext(display, config, EGL_NO_CONTEXT, context_attributes);
	if (!eglMakeCurrent(display, surface, surface, context)) return Fail("no OpenGL ES 3 context");

	xmb::XmbRenderer renderer;
	const auto init_start = std::chrono::steady_clock::now();
	if (!renderer.Initialize(argv[1])) return Fail("the scene did not initialize");
	std::printf("initialized in %.0f ms\n",
	            std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - init_start).count());
	renderer.Resize(width, height);
	renderer.SetGamesLoading(false);
	renderer.SetSavesLoading(false);
	xmb::XmbSettings settings;

	double busy_ms = 0.0;
	int frames = 0;
	auto draw_for = [&](double seconds) {
		const auto end = std::chrono::steady_clock::now() + std::chrono::duration<double>(seconds);
		do {
			const auto start = std::chrono::steady_clock::now();
			renderer.Draw();
			glFlush();
			busy_ms += std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - start).count();
			++frames;
			std::this_thread::sleep_for(std::chrono::milliseconds(8));
		} while (std::chrono::steady_clock::now() < end);
	};

	for (int i = 3; i < argc; ++i) {
		const std::string arg = argv[i];
		const size_t colon = arg.find(':');
		const std::string command = arg.substr(0, colon);
		const std::string value = colon == std::string::npos ? "" : arg.substr(colon + 1);
		if (command == "key") {
			static const char *const kNames[] = {"up", "down", "left", "right", "confirm", "back", "options"};
			int key = -1;
			for (int k = 0; k < 7; ++k) {
				if (value == kNames[k]) key = k;
			}
			if (key < 0) return Fail(("unknown key " + value).c_str());
			renderer.KeyPressed(static_cast<xmb::XmbRenderer::Key>(key));
		} else if (command == "tap") {
			float x = 0.0f;
			float y = 0.0f;
			std::sscanf(value.c_str(), "%f,%f", &x, &y);
			renderer.TouchTap(x, y);
		} else if (command == "swipe") {
			renderer.TouchSwipe(std::atoi(value.c_str()));
		} else if (command == "wait") {
			draw_for(std::atof(value.c_str()));
		} else if (command == "shot") {
			renderer.Draw();
			std::vector<uint8_t> rgba(static_cast<size_t>(width) * height * 4);
			glPixelStorei(GL_PACK_ALIGNMENT, 1);
			glReadPixels(0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, rgba.data());
			std::ofstream out(value, std::ios::binary);
			out << "P6\n" << width << " " << height << "\n255\n";
			for (int y = height - 1; y >= 0; --y) {
				for (int x = 0; x < width; ++x) {
					out.write(reinterpret_cast<const char *>(&rgba[(static_cast<size_t>(y) * width + x) * 4]), 3);
				}
			}
			if (!out) return Fail(("cannot write " + value).c_str());
		} else if (command == "set") {
			const size_t equals = value.find('=');
			const std::string name = value.substr(0, equals);
			const int number = equals == std::string::npos ? 0 : std::atoi(value.c_str() + equals + 1);
			bool known = false;
			for (const auto &entry : kIntSettings) {
				if (name == entry.name) settings.*entry.field = number, known = true;
			}
			for (const auto &entry : kBoolSettings) {
				if (name == entry.name) settings.*entry.field = number != 0, known = true;
			}
			if (!known) return Fail(("unknown setting " + name).c_str());
			renderer.ApplySettings(settings);
		} else if (command == "state") {
			int category = 0;
			int item = 0;
			std::sscanf(value.c_str(), "%d,%d", &category, &item);
			renderer.SetState(category, item);
		} else if (command == "games") {
			std::vector<xmb::GameInfo> games;
			for (const auto &row : ReadRows(value)) {
				xmb::GameInfo game;
				game.title = row[0];
				game.icon_path = row[1];
				game.pic1_path = row[2];
				game.pic0_path = row[3];
				game.serial = "ULES00000";
				game.version = "1.00";
				game.system_version = "6.00";
				game.size_str = "900.0 MB";
				game.date_str = "24/11/2009 10:00";
				games.push_back(game);
			}
			renderer.SetGames(games);
		} else if (command == "saves") {
			std::vector<xmb::SaveStateInfo> saves;
			for (const auto &row : ReadRows(value)) {
				xmb::SaveStateInfo save;
				save.game_title = row[0];
				save.slot_name = row[1];
				save.date_time = row[2];
				save.preview_path = row[3];
				save.size_str = "2048 KB";
				saves.push_back(save);
			}
			renderer.SetSaveStates(saves);
		} else if (command == "strings") {
			std::unordered_map<std::string, std::string> strings;
			for (const auto &row : ReadRows(value)) strings[row[0]] = row[1];
			renderer.SetStrings(strings);
		} else if (command == "battery") {
			const int level = std::atoi(value.c_str());
			renderer.SetBattery(std::abs(level), level < 0);
		} else if (command == "touch") {
			renderer.SetTouchMode(value == "1", false);
		} else if (command == "status") {
			const std::string bits = value + "0000";
			renderer.SetWirelessStatus(bits[0] == '1', bits[1] == '1', bits[2] == '1', bits[3] == '1');
		} else if (command == "stats") {
			std::printf("%d frames, %.3f ms each\n", frames, frames > 0 ? busy_ms / frames : 0.0);
			busy_ms = 0.0;
			frames = 0;
		} else {
			return Fail(("unknown command " + command).c_str());
		}
	}
	renderer.Shutdown();
	return 0;
}
