// Copyright (c) 2012- PPSSPP Project.

// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation, version 2.0 or later versions.

// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
// GNU General Public License 2.0 for more details.

// A copy of the GPL 2.0 should have been included with the program.
// If not, see http://www.gnu.org/licenses/

// Official git repository and contact information can be found at
// https://github.com/hrydgard/ppsspp and http://www.ppsspp.org/.

// PS1 EBOOTs, run by the firmware's own POPS manager (popsman.prx) and emulator (pops_0Xg.prx).
// This stands in for the parts of the POPS boot PPSSPP doesn't run: the kernel's init, and the
// Media Engine the manager's ME loop runs on. See docs/POPS.md.

#include <algorithm>
#include <cstring>
#include <memory>
#include <string>

#include "zlib.h"
#include "ext/libkirk/amctrl.h"

#include "Common/Serialize/Serializer.h"
#include "Common/Data/Text/I18n.h"
#include "Common/Serialize/SerializeFuncs.h"
#include "Core/CoreTiming.h"
#include "Core/Debugger/MemBlockInfo.h"
#include "Core/ELF/PBPReader.h"
#include "Core/ELF/PrxDecrypter.h"
#include "Core/FileSystems/MetaFileSystem.h"
#include "Core/HLE/FunctionWrappers.h"
#include "Core/HLE/HLE.h"
#include "Core/HLE/HLEHelperThread.h"
#include "Core/HLE/PopsBoot.h"
#include "Core/HLE/sceChnnlsv.h"
#include "Core/HLE/sceCtrl.h"
#include "Core/HLE/sceKernelMemory.h"
#include "Core/HLE/sceKernelModule.h"
#include "Core/HLE/sceKernelThread.h"
#include "Core/HW/PopsMMIO.h"
#include "Core/Loaders.h"
#include "Core/MIPS/MIPS.h"
#include "Core/MIPS/MIPSCodeUtils.h"
#include "Core/MIPS/MIPSTables.h"
#include "Core/MemMap.h"
#include "Core/MemMapHelpers.h"
#include "Core/Screenshot.h"
#include "Core/System.h"
#include "GPU/GPU.h"
#include "GPU/GPUCommon.h"

static bool g_popsBoot = false;
static bool g_popsConvertedPBP = false;
static bool g_popsIcon0Usable = true;
// The game's PBP on the host.
static Path g_popsPBPPath;
static std::unique_ptr<HLEHelperThread> g_popsInitThread;
static u32 g_popsInitPath = 0;

// The places in the POPS manager used here, from its base: scePopsManLoadModule, and the checks
// replaced for store and converted games. Its ME loop (6.60's +2F88) runs on the emulated ME.
struct PopsManLayout {
	u32 loadModule;
	u32 loadModuleFrame;  // Its first instruction, addiu sp, sp, -frame.
	// The license check (path, keyOut, fingerprintOut). Its first success latches the version key and
	// the content ID fingerprint (6.60's +0124). 5.x has none: the kernel hands the key to the manager.
	u32 keyProbe;
	u32 versionKey;
	u32 keyLatched;
	u32 keyFingerprint;
	// Whether data matches its MAC: its own, and the one it exports to the emulator (6.60's
	// sceMeAudio_F6637A72).
	u32 checkMac;
	u32 checkMacExport;
	// 5.x: the license lookup in the export the emulator opens the game with (5.55's
	// sceMeAudio_A1457825 calls scePspNpDrm_driver_4478C033 on the content ID).
	u32 licenseCall;
	// What scePopsManLoadModule's second argument has to be for it to load the emulator: 5.50 and later
	// skip it on 2, 5.0x on 0.
	u32 loadArg = 0;
};

// The managers have the same code at these places, and older ones import kernel functions by older
// NIDs (see GetHLENidAlias()).
static const PopsManLayout POPSMAN_LAYOUTS[] = {
	{ 0x1E20, 0x120, 0x266C, 0x49E0, 0x4A18, 0x4A1C, 0x0A28, 0x0AB8, 0 },  // 6.35-6.61
	{ 0x1E48, 0x120, 0x2694, 0x4AE0, 0x4B18, 0x4B1C, 0x0A28, 0x0AB8, 0 },  // 6.30-6.31
	{ 0x1E48, 0x130, 0x26F8, 0x4B30, 0x4B68, 0x4B6C, 0x0A28, 0x0AB8, 0 },  // 6.20
	{ 0x19E8, 0x130, 0x2270, 0x46D0, 0x4704, 0x4708, 0x07B8, 0x0848, 0 },  // 6.00-6.10
	{ 0x155C, 0x130, 0,      0x3550, 0x3570, 0x3578, 0x0500, 0x058C, 0x0144 },  // 5.55
	{ 0x1538, 0x130, 0,      0x34D0, 0x34F0, 0x34F8, 0x0500, 0x058C, 0x0144 },  // 5.50
	{ 0x1538, 0x020, 0,      0x33D0, 0x33F0, 0x33F8, 0x0500, 0x058C, 0x0144, 1 },  // 5.00-5.05
	{ 0x150C, 0x030, 0,      0x3510, 0x3530, 0x3538, 0x0538, 0x05C4, 0x0138, 1 },  // 4.01-4.05
	{ 0x1404, 0x030, 0,      0x3390, 0x33B0, 0x33B8, 0x0538, 0x05C4, 0x0138, 1 },  // 3.95-3.96
};
static int g_popsManLayout = 0;
// Where the emulator keeps its GP0 image transfer's rectangle, from its gp (0 if not found).
static u32 g_popsImageLoadState = 0;

static const u32 SCE_POPSMAN_LOAD_MODULE_NID = 0x29B3FB24;

// A PS1 controller port, as a DualShock (see __PopsPadTransfer).
struct PopsPad {
	u8 analog;
	u8 locked;
	u8 probed;  // the game has sent a config command (0x43)
	u8 config;
	u8 command;
	u8 length;  // of the response after the ID and 0x5A
	u8 rumbleMap[6];
	u8 response[6];
};
static PopsPad g_popsPads[2];

static void ResetPopsPads() {
	for (PopsPad &pad : g_popsPads) {
		pad = {};
		// Its analog light off, as a DualShock at power-on: it answers as the digital pad (0x41), which
		// is all the games from before the DualShock accept. A game that knows the DualShock asks it
		// for config mode (0x43) first, and it turns analog then, as after its ANALOG button: those
		// games read the sticks, and can still switch it themselves (0x44).
		memset(pad.rumbleMap, 0xFF, sizeof(pad.rumbleMap));
	}
}

void __PopsBootInit() {
	g_popsBoot = true;
	ResetPopsPads();
}

void __PopsBootShutdown() {
	g_popsBoot = false;
	g_popsConvertedPBP = false;
	g_popsIcon0Usable = true;
	g_popsManLayout = 0;
	g_popsImageLoadState = 0;
	ResetPopsPads();
	g_popsPBPPath.clear();
	// The kernel objects and memory are already gone with the kernel.
	if (g_popsInitThread) {
		g_popsInitThread->Forget();
	}
	g_popsInitThread.reset();
	g_popsInitPath = 0;
}

bool PopsBootActive() {
	return g_popsBoot;
}

static void DoHelperThread(PointerWrap &p, std::unique_ptr<HLEHelperThread> &thread) {
	bool has = thread != nullptr;
	Do(p, has);
	if (p.mode == PointerWrap::MODE_READ) {
		// The kernel objects come back with the kernel's own state.
		if (thread) {
			thread->Forget();
		}
		thread.reset(has ? new HLEHelperThread() : nullptr);
	}
	if (thread) {
		thread->DoState(p);
	}
}

void __PopsBootDoState(PointerWrap &p) {
	auto s = p.Section("PopsBoot", 0, 5);
	if (!s) {
		if (p.mode == PointerWrap::MODE_READ) {
			__PopsBootShutdown();
		}
		return;
	}
	Do(p, g_popsBoot);
	Do(p, g_popsConvertedPBP);
	Do(p, g_popsInitPath);
	DoHelperThread(p, g_popsInitThread);
	if (s >= 2) {
		Do(p, g_popsManLayout);
		if (g_popsManLayout < 0 || g_popsManLayout >= (int)ARRAY_SIZE(POPSMAN_LAYOUTS)) {
			p.SetError(p.ERROR_FAILURE);
			g_popsManLayout = 0;
		}
	} else {
		g_popsManLayout = 0;
	}
	if (s >= 3) {
		Do(p, g_popsImageLoadState);
	} else {
		// Older states don't have the hook in the emulator's code.
		g_popsImageLoadState = 0;
	}
	if (s >= 4) {
		for (PopsPad &pad : g_popsPads) {
			Do(p, pad.analog);
			Do(p, pad.locked);
			Do(p, pad.config);
			Do(p, pad.command);
			Do(p, pad.length);
			DoArray(p, pad.rumbleMap, ARRAY_SIZE(pad.rumbleMap));
			DoArray(p, pad.response, ARRAY_SIZE(pad.response));
			if (s >= 5) {
				Do(p, pad.probed);
			} else {
				// These started analog.
				pad.probed = 1;
			}
		}
	} else {
		ResetPopsPads();
	}
}

static const PopsManLayout &PopsMan() {
	return POPSMAN_LAYOUTS[g_popsManLayout];
}

static u32 PopsManBase() {
	const u32 loadModule = KernelFindModuleExport("scePopsMan", SCE_POPSMAN_LOAD_MODULE_NID);
	return loadModule ? loadModule - PopsMan().loadModule : 0;
}

// Picks the layout of the loaded manager, by the code at its places. False if none matches.
static bool FindPopsManLayout(bool converted) {
	const u32 loadModule = KernelFindModuleExport("scePopsMan", SCE_POPSMAN_LOAD_MODULE_NID);
	if (!loadModule) {
		return false;
	}
	for (int i = 0; i < (int)ARRAY_SIZE(POPSMAN_LAYOUTS); i++) {
		const PopsManLayout &layout = POPSMAN_LAYOUTS[i];
		const u32 base = loadModule - layout.loadModule;
		const struct {
			u32 offset;
			u32 original;
		} code[] = {
			{ layout.loadModule, 0x27BD0000 | ((0x10000 - layout.loadModuleFrame) & 0xFFFF) },
			{ layout.checkMac, 0x27BDFFC0 },  // addiu sp, sp, -0x40
			{ layout.checkMacExport, 0x27BDFFB0 },
		};
		bool match = true;
		for (const auto &c : code) {
			match = match && Memory::ReadUnchecked_U32(base + c.offset) == c.original;
		}
		if (layout.keyProbe != 0) {
			match = match && Memory::ReadUnchecked_U32(base + layout.keyProbe) == 0x27BDFEF0;
			match = match && Memory::ReadUnchecked_U32(base + layout.keyProbe + 4) == 0x2CA70001;
		} else {
			// Without the probe, only converted PBPs: a store game's key would come from the kernel.
			match = match && converted && (Memory::ReadUnchecked_U32(base + layout.licenseCall) >> 26) == 3;
		}
		if (match) {
			g_popsManLayout = i;
			return true;
		}
	}
	return false;
}

// A converted PBP's disc block, raw DEFLATE. Returns the output capacity - 1, as the emulator's
// own decoder does.
static int __PopsDeflateDecompress(u32 destSize, u32 src, u32 dest) {
	if (!Memory::IsValidRange(dest, destSize) || !Memory::IsValidAddress(src)) {
		return hleLogError(Log::sceKernel, -1, "bad buffers");
	}
	z_stream stream{};
	stream.next_in = (Bytef *)Memory::GetPointerUnchecked(src);
	stream.avail_in = (uInt)Memory::ClampValidSizeAt(src, destSize * 2);
	stream.next_out = (Bytef *)Memory::GetPointerWriteUnchecked(dest);
	stream.avail_out = (uInt)destSize;
	if (inflateInit2(&stream, -MAX_WBITS) != Z_OK) {
		return hleLogError(Log::sceKernel, -1, "inflateInit2 failed");
	}
	const int err = inflate(&stream, Z_FINISH);
	inflateEnd(&stream);
	if (err != Z_STREAM_END) {
		return hleLogError(Log::sceKernel, -1, "inflate failed %d", err);
	}
	NotifyMemInfo(MemBlockFlags::WRITE, dest, (u32)stream.total_out, "PopsDeflate");
	return hleLogDebug(Log::sceKernel, (int)(destSize - 1));
}

// A PS1 PBP's disc image starts after the PSAR's header: 0x400 in, or 0x200 for a multi-disc one.
static bool ReadDiscImage(const PBPReader &pbp, size_t size, u8 *out) {
	char psar[8];
	if (!pbp.ReadSubFile(PBP_UNKNOWN_PSAR, 0, sizeof(psar), psar)) {
		return false;
	}
	return pbp.ReadSubFile(PBP_UNKNOWN_PSAR, memcmp(psar, "PSTITLE", 7) == 0 ? 0x200 : 0x400, size, out);
}

// The content ID (DATA.PSP + 0x560, as in the license) and the disc image's PGD header.
static bool ReadPBPDrmHeaders(u8 *pgdHeader, u8 *contentId) {
	// A converted one has no PGD, and one made from a disc image isn't at its path.
	if (g_popsConvertedPBP) {
		return false;
	}
	std::unique_ptr<FileLoader> loader(ConstructFileLoader(g_popsPBPPath));
	PBPReader pbp(loader.get());
	return pbp.IsValid() && pbp.ReadSubFile(PBP_EXECUTABLE_PSP, 0x560, 0x30, contentId) &&
		ReadDiscImage(pbp, 0x90, pgdHeader) && memcmp(pgdHeader, "\0PGD", 4) == 0;
}

// Replaces the manager's license check, which needs the game's license and activation. The
// version key comes from the disc image's PGD header instead (its MAC_70 is the key's MAC), as
// CFW's popcorn does. Returns what the check does on failure.
static int __PopsGetVersionKey(u32 pathAddr, u32 keyOut, u32 fingerprintOut) {
	const char *path = Memory::GetCharPointer(pathAddr);
	if (!path || !Memory::IsValidRange(keyOut, 16)) {
		return hleLogError(Log::sceKernel, 0x80020148, "bad arguments");
	}
	u8 pgdHeader[0x90];
	u8 contentId[0x30]{};
	if (!ReadPBPDrmHeaders(pgdHeader, contentId)) {
		return hleLogWarning(Log::sceKernel, 0x80020148, "%s has no PGD disc image", path);
	}
	PGD_DESC *pgd = pgd_open(__ChnnlsvKirkState(), pgdHeader, 2, nullptr);
	if (!pgd) {
		return hleLogError(Log::sceKernel, 0x80020148, "%s: bad PGD header", path);
	}
	u8 versionKey[16];
	memcpy(versionKey, pgd->vkey, 16);
	pgd_close(pgd);

	Memory::Memcpy(keyOut, versionKey, 16, "PopsVersionKey");
	if (Memory::IsValidRange(fingerprintOut, sizeof(contentId))) {
		Memory::Memcpy(fingerprintOut, contentId, sizeof(contentId), "PopsVersionKey");
	}
	const u32 base = PopsManBase();
	if (Memory::ReadUnchecked_U32(base + PopsMan().keyLatched) == 0) {
		Memory::WriteUnchecked_U32(1, base + PopsMan().keyLatched);
		Memory::Memcpy(base + PopsMan().versionKey, versionKey, 16, "PopsVersionKey");
		Memory::Memcpy(base + PopsMan().keyFingerprint, contentId, sizeof(contentId), "PopsVersionKey");
	}
	return hleLogInfo(Log::sceKernel, 0, "%.36s", (const char *)contentId);
}

// An 80x80 PNG with nothing in it.
static const std::vector<u8> &BlankIcon0() {
	static std::vector<u8> png;
	if (png.empty()) {
		const std::vector<u8> pixels(80 * 80 * 4, 0);
		Save8888RGBAScreenshot(png, pixels.data(), 80, 80);
	}
	return png;
}

// The emulator's read of an ICON0 it can't use (see __PopsBootPatchEmulator): a blank one instead.
static int __PopsReadIcon0(u32 file, u32 buf, u32 offset, u32 size) {
	const std::vector<u8> &png = BlankIcon0();
	if (size != png.size() || !Memory::IsValidRange(buf, size)) {
		return hleLogError(Log::sceKernel, -1, "unexpected read");
	}
	Memory::Memcpy(buf, png.data(), size, "PopsIcon0");
	return hleLogDebug(Log::sceKernel, (int)size);
}

// The end of a row of a CPU-to-VRAM image transfer through the GP0 port, which the emulator writes
// pixel by pixel with the CPU. When it's the last row, the rectangle goes into the framebuffer. Its
// state: the rectangle (x0, y0, x1, y1), then the current x and y.
static void __PopsImageLoadRow() {
	// The loop's registers are live across the call.
	hleSkipDeadbeef();
	if (!g_popsImageLoadState) {
		return;
	}
	const u32 state = currentMIPS->r[MIPS_REG_GP] + g_popsImageLoadState;
	const u16 x0 = Memory::ReadUnchecked_U16(state), y0 = Memory::ReadUnchecked_U16(state + 2);
	const u16 x1 = Memory::ReadUnchecked_U16(state + 4), y1 = Memory::ReadUnchecked_U16(state + 6);
	const u16 y = Memory::ReadUnchecked_U16(state + 10);
	if ((u16)(y + 1) != y1 || !gpu) {
		return;
	}
	// VRAM is 1024x512 and the transfer wraps around its edges.
	const int w = std::min((u16)(x1 - x0), (u16)1024), h = std::min((u16)(y1 - y0), (u16)512);
	for (int ys = 0; ys < h;) {
		const int sy = (y0 + ys) & 511;
		const int sh = std::min(h - ys, 512 - sy);
		for (int xs = 0; xs < w;) {
			const int sx = (x0 + xs) & 1023;
			const int sw = std::min(w - xs, 1024 - sx);
			gpu->PerformWriteRectFromMemory(0x04000000 + (sy * 1024 + sx) * 2, 1024, sw, sh, GE_FORMAT_5551);
			xs += sw;
		}
		ys += sh;
	}
	DEBUG_LOG(Log::sceKernel, "POPS: image load %d,%d %dx%d", x0, y0, w, h);
}

// A stick's axis as a PS1 analog byte: 0 left or up, 0x80 centered, 0xFF right or down.
static u8 PadAxisByte(float value) {
	return (u8)std::clamp((int)(value * 127.5f + 128.0f), 0, 255);
}

// A poll's data: the buttons (active low, in the PS1's order), then in analog mode the right stick
// and the left one. The PSP's L and R are the PS1's L1 and R1.
static void PopsPadPoll(PopsPad &pad, u32 port) {
	u32 buttons = 0;
	float lx = 0.0f, ly = 0.0f, rx = 0.0f, ry = 0.0f;
	if (port == 0 && !__CtrlIsGameInputBlocked()) {
		buttons = __CtrlPeekButtons();
		__CtrlPeekAnalog(CTRL_STICK_LEFT, &lx, &ly);
		__CtrlPeekAnalog(CTRL_STICK_RIGHT, &rx, &ry);
	}
	const bool analog = pad.analog || pad.config;
	u16 pressed = buttons & (CTRL_SELECT | CTRL_START | CTRL_MASK_DPAD | CTRL_TRIANGLE | CTRL_CIRCLE | CTRL_CROSS | CTRL_SQUARE);
	if (buttons & CTRL_L2) pressed |= 0x0100;
	if (buttons & CTRL_R2) pressed |= 0x0200;
	if (buttons & CTRL_LTRIGGER) pressed |= 0x0400;
	if (buttons & CTRL_RTRIGGER) pressed |= 0x0800;
	if (analog) {
		pressed |= buttons & (CTRL_L3 | CTRL_R3);
	} else {
		// A digital pad has no sticks: the left one moves the D-pad.
		if (lx < -0.5f) pressed |= CTRL_LEFT;
		if (lx > 0.5f) pressed |= CTRL_RIGHT;
		if (ly > 0.5f) pressed |= CTRL_UP;
		if (ly < -0.5f) pressed |= CTRL_DOWN;
	}
	pad.response[0] = (u8)~pressed;
	pad.response[1] = (u8)(~pressed >> 8);
	pad.length = 2;
	if (analog) {
		pad.response[2] = PadAxisByte(rx);
		pad.response[3] = PadAxisByte(-ry);
		pad.response[4] = PadAxisByte(lx);
		pad.response[5] = PadAxisByte(-ly);
		pad.length = 6;
	}
}

// The emulator's controller is a digital pad that only answers a poll (0x42): no L3/R3 or sticks,
// and L2/R2 only from remapped PSP buttons. In its place, a DualShock, with the config commands
// games use to switch it to analog. Called for each byte of an exchange with the controller (the
// one after the 0x01 address byte is index 0) with what the game sent; returns what the controller
// sends, with 0x100 when it doesn't acknowledge (the exchange is over).
static u32 __PopsPadTransfer(u32 index, u32 port, u32 sent) {
	if (port >= ARRAY_SIZE(g_popsPads)) {
		return hleNoLog(0x1FF);
	}
	PopsPad &pad = g_popsPads[port];
	sent &= 0xFF;
	if (index == 0) {
		return hleNoLog(0xFF);
	}
	if (index == 1) {
		if (sent == 0x43 && !pad.probed) {
			pad.probed = 1;
			pad.analog = 1;
		}
		const u8 id = pad.config ? 0xF3 : pad.analog ? 0x73 : 0x41;
		pad.command = (u8)sent;
		pad.length = 0;
		if (sent == 0x42 || (sent == 0x43 && !pad.config)) {
			PopsPadPoll(pad, port);
		} else if (pad.config) {
			static const u8 status[6] = { 0x01, 0x02, 0x00, 0x02, 0x01, 0x00 };
			static const u8 actuators[6] = { 0x00, 0x00, 0x02, 0x00, 0x01, 0x00 };
			memset(pad.response, 0, sizeof(pad.response));
			pad.length = 6;
			if (sent == 0x45) {
				memcpy(pad.response, status, 6);
				pad.response[2] = pad.analog;
			} else if (sent == 0x47) {
				memcpy(pad.response, actuators, 6);
			} else if (sent == 0x4D) {
				memcpy(pad.response, pad.rumbleMap, 6);
			}
		}
		return hleNoLog((u32)id);
	}
	if (index == 2) {
		return hleNoLog(pad.length ? 0x5A : 0x1FF);
	}
	const u32 i = index - 3;
	if (pad.config || pad.command == 0x43) {
		switch (pad.command) {
		case 0x43:
			if (i == 0 && sent <= 1) {
				pad.config = (u8)sent;
			}
			break;
		case 0x44:
			if (i == 0 && sent <= 1) {
				pad.analog = (u8)sent;
			} else if (i == 1) {
				pad.locked = sent == 3;
			}
			break;
		case 0x46:
			// Which of two tables, picked by the first byte.
			if (i == 0) {
				static const u8 tables[2][6] = { { 0x00, 0x00, 0x01, 0x02, 0x00, 0x0A }, { 0x00, 0x00, 0x01, 0x01, 0x01, 0x14 } };
				if (sent <= 1) {
					memcpy(pad.response, tables[sent], 6);
				}
			}
			break;
		case 0x4C:
			if (i == 0 && sent <= 1) {
				pad.response[3] = sent == 0 ? 0x04 : 0x07;
			}
			break;
		case 0x4D:
			if (i < 6) {
				pad.rumbleMap[i] = (u8)sent;
			}
			break;
		}
	}
	return hleNoLog(i < pad.length ? (u32)pad.response[i] : 0x1FF);
}

const HLEFunction PopsBootCalls[] = {
	{ 0x13370006, &WrapI_UUU<__PopsDeflateDecompress>,  "__PopsDeflateDecompress", 'i', "xxx" },
	{ 0x13370007, &WrapI_UUU<__PopsGetVersionKey>,      "__PopsGetVersionKey",     'i', "xxx" },
	{ 0x13370008, &WrapI_UUUU<__PopsReadIcon0>,         "__PopsReadIcon0",         'i', "xxxx" },
	{ 0x13370009, &WrapV_V<__PopsImageLoadRow>,         "__PopsImageLoadRow",      'v', "" },
	{ 0x1337000A, &WrapU_UUU<__PopsPadTransfer>,        "__PopsPadTransfer",       'x', "xxx" },
};

void Register_PopsBootCalls() {
	RegisterHLEModule("PopsBootCalls", ARRAY_SIZE(PopsBootCalls), PopsBootCalls);
}

static void PatchCall(u32 addr, const char *func) {
	Memory::WriteUnchecked_U32(MIPS_MAKE_SYSCALL("PopsBootCalls", func), addr);
}

// The user modules the firmware's POPS boot configuration (flash0:/kd/pspbtcnf.bin) starts after the
// manager: those in its POPS mode under /vsh/module/. They differ by version (4.05 adds heaparea2.prx).
static std::vector<std::string> PopsUserModules() {
	std::vector<u8> file;
	if (pspFileSystem.ReadEntireFile("flash0:/kd/pspbtcnf.bin", file, true) < 0 || file.size() < 0x150) {
		return {};
	}
	std::vector<u8> plain(file.size());
	const int size = pspDecryptPRX(file.data(), plain.data(), (u32)file.size());
	auto word = [&](u32 offset) -> u32 {
		return offset + 4 <= (u32)size ? plain[offset] | (plain[offset + 1] << 8) | (plain[offset + 2] << 16) | ((u32)plain[offset + 3] << 24) : 0;
	};
	if (size <= 0 || word(0) != 0x0F803001) {
		return {};
	}
	// Header: modules at 0x20 (offset, count), names at 0x30. A module is 32 bytes: name offset, then
	// at +8 its mode flags (POPS is 8).
	const u32 modules = word(0x20), count = word(0x24), names = word(0x30);
	std::vector<std::string> paths;
	bool afterManager = false;
	for (u32 i = 0; i < count && modules + i * 32 + 12 <= (u32)size; i++) {
		const u32 nameOffset = names + word(modules + i * 32);
		if (nameOffset >= (u32)size || !(word(modules + i * 32 + 8) & 8)) {
			continue;
		}
		const std::string name((const char *)&plain[nameOffset], strnlen((const char *)&plain[nameOffset], size - nameOffset));
		if (name == "/kd/popsman.prx") {
			afterManager = true;
		} else if (afterManager && startsWith(name, "/vsh/module/")) {
			paths.push_back("flash0:" + name);
		}
	}
	return paths;
}

void __PopsBootLoadModules() {
	std::vector<std::string> paths = PopsUserModules();
	if (paths.empty()) {
		WARN_LOG(Log::sceKernel, "POPS: couldn't read the boot configuration, starting 6.60's modules");
		paths = {
			"flash0:/vsh/module/libfont_hv.prx",
			"flash0:/vsh/module/pafmini.prx",
			"flash0:/vsh/module/common_util.prx",
			"flash0:/vsh/module/libpspvmc.prx",
		};
	}
	for (const std::string &path : paths) {
		std::string error;
		const SceUID moduleId = KernelLoadModule(path, &error);
		if (moduleId < 0) {
			WARN_LOG(Log::sceKernel, "POPS: failed to load %s: %s", path.c_str(), error.c_str());
			continue;
		}
		if (__KernelStartModule(moduleId, 0, 0, 0, nullptr, nullptr) < 0) {
			WARN_LOG(Log::sceKernel, "POPS: failed to start %s", path.c_str());
		}
	}
}

// A store PBP's disc image is a PGD, a converted one's isn't.
static bool IsConvertedPBP(FileLoader *loader) {
	PBPReader pbp(loader);
	u8 magic[4];
	return pbp.IsValid() && ReadDiscImage(pbp, sizeof(magic), magic) && memcmp(magic, "\0PGD", 4) != 0;
}

// Sends code at addr to a syscall through a trampoline, then on to resume. The emulator takes
// syscalls in its own text for import stubs, so they can't go in place.
static void PatchTrampoline(u32 addr, const char *func, u32 delaySlotOp, u32 resume) {
	u32 size = 16;
	const u32 trampoline = kernelMemory.Alloc(size, false, func);
	PatchCall(trampoline, func);
	Memory::WriteUnchecked_U32(delaySlotOp, trampoline + 4);
	Memory::WriteUnchecked_U32(MIPS_MAKE_J(resume), trampoline + 8);
	Memory::WriteUnchecked_U32(MIPS_MAKE_NOP(), trampoline + 12);
	Memory::WriteUnchecked_U32(MIPS_MAKE_J(trampoline), addr);
	currentMIPS->InvalidateICacheRangeDeferred(addr, 8);
	currentMIPS->InvalidateICacheRangeDeferred(trampoline, size);
}

// A function that makes a syscall (jr ra; syscall), for the emulator to call in place of one of its own.
static u32 MakeCallStub(const char *func) {
	u32 size = 8;
	const u32 stub = kernelMemory.Alloc(size, false, func);
	Memory::WriteUnchecked_U32(MIPS_MAKE_JR_RA(), stub);
	PatchCall(stub + 4, func);
	currentMIPS->InvalidateICacheRangeDeferred(stub, size);
	return stub;
}

// Whether "li a0, 0x9300" comes up to five instructions before addr, with no jump or branch in between.
static bool SetsBlockSizeBefore(u32 addr, u32 textAddr) {
	for (int i = 1; i <= 5 && addr - 4 * i >= textAddr; i++) {
		const u32 op = Memory::ReadUnchecked_U32(addr - 4 * i);
		if (op == 0x34049300) {
			return true;
		}
		const MIPSInfo info = MIPSGetInfo(MIPSOpcode(op));
		if (info & (IS_JUMP | IS_CONDBRANCH)) {
			return false;
		}
	}
	return false;
}

void __PopsBootPatchEmulator(u32 textAddr, u32 textSize, u32 decodeStub) {
	// As CFW's popcorn does: the manual's name check always passes, and an ICON0 the emulator can't
	// use reads as a blank one.
	for (u32 addr = textAddr + 0x30; addr + 0x30 < textAddr + textSize; addr += 4) {
		const u32 op = Memory::ReadUnchecked_U32(addr);
		if (op == 0x24050080 && Memory::ReadUnchecked_U32(addr + 24) == 0x24030001) {
			// li a1, 0x80 (the size of the name it gets), then the check's call becomes li v0, 1.
			Memory::WriteUnchecked_U32(0x24020001, addr + 8);
		} else if (!g_popsIcon0Usable && op == 0x00432823 && Memory::ReadUnchecked_U32(addr - 8) == 0x8FA20010 &&
			Memory::ReadUnchecked_U32(addr - 4) == 0x8FA3000C && Memory::ReadUnchecked_U32(addr + 0x2C) == Memory::ReadUnchecked_U32(addr - 0x30)) {
			// subu a1, v0, v1: the ICON0's size, from the offsets in the PBP header it read 0x30 earlier
			// with the same call it then reads the ICON0 with.
			Memory::WriteUnchecked_U32(0x24050000 | (u32)BlankIcon0().size(), addr);
			Memory::WriteUnchecked_U32(MIPS_MAKE_JAL(MakeCallStub("__PopsReadIcon0")), addr + 0x2C);
		}
	}
	currentMIPS->InvalidateICacheRangeDeferred(textAddr, textSize);

	// The GP0 port's image transfer ends its rows in two places (after the word's first pixel or its
	// second): lhu rN, y1(gp); addiu rM, rY, 1; beq rM, rN; sh rM, y(gp), with y just after y1. The
	// registers and offsets differ between versions (3.80 to 6.61), the shape doesn't.
	std::vector<std::pair<u32, u32>> rowEnds;  // address, y1
	for (u32 addr = textAddr; addr + 16 <= textAddr + textSize; addr += 4) {
		const u32 lhu = Memory::ReadUnchecked_U32(addr);
		const u32 addiu = Memory::ReadUnchecked_U32(addr + 4);
		const u32 beq = Memory::ReadUnchecked_U32(addr + 8);
		const u32 sh = Memory::ReadUnchecked_U32(addr + 12);
		const u32 rN = (lhu >> 16) & 31, rM = (addiu >> 16) & 31;
		const u32 y1 = lhu & 0xFFFF;
		if ((lhu & 0xFFE00000) != 0x97800000 || (addiu & 0xFC00FFFF) != 0x24000001 || (beq >> 16) != (0x1000 | (rM << 5) | rN) ||
			sh != (0xA7800000 | (rM << 16) | ((y1 + 4) & 0xFFFF)) || y1 < 6) {
			continue;
		}
		rowEnds.emplace_back(addr, y1);
	}
	if (rowEnds.size() == 2 && rowEnds[0].second == rowEnds[1].second) {
		for (const auto &rowEnd : rowEnds) {
			PatchTrampoline(rowEnd.first, "__PopsImageLoadRow", Memory::ReadUnchecked_U32(rowEnd.first), rowEnd.first + 8);
		}
		g_popsImageLoadState = rowEnds[0].second - 6;
	} else {
		WARN_LOG(Log::sceKernel, "POPS: found %d GP0 image transfer row ends, not 2 alike, hardware renderers may miss its pixels", (int)rowEnds.size());
	}

	// The controller's byte exchange (see __PopsPadTransfer): its pad state is at gp + port * 0x30 +
	// an offset, and it compares the command with 0x42.
	static const u32 padTransferStart[] = { 0x00054040, 0x27BDFFC0, 0x01053821, 0xAFB00020, 0x00071900, 0x03831021, 0xAFBF0030 };
	u32 padTransfer = 0;
	for (u32 addr = textAddr; addr + 0x60 <= textAddr + textSize; addr += 4) {
		bool match = (Memory::ReadUnchecked_U32(addr + 28) & 0xFFFF0000) == 0x24500000 && Memory::ReadUnchecked_U32(addr + 0x58) == 0x240D0042;
		for (int i = 0; match && i < (int)ARRAY_SIZE(padTransferStart); i++) {
			match = Memory::ReadUnchecked_U32(addr + 4 * i) == padTransferStart[i];
		}
		if (match) {
			padTransfer = addr;
			break;
		}
	}
	if (padTransfer) {
		Memory::WriteUnchecked_U32(MIPS_MAKE_J(MakeCallStub("__PopsPadTransfer")), padTransfer);
		Memory::WriteUnchecked_U32(MIPS_MAKE_NOP(), padTransfer + 4);
		currentMIPS->InvalidateICacheRangeDeferred(padTransfer, 8);
		ResetPopsPads();
		INFO_LOG(Log::sceKernel, "POPS: the controller is a DualShock (%08x)", padTransfer);
	} else {
		WARN_LOG(Log::sceKernel, "POPS: didn't find the controller's byte exchange, it stays a digital pad");
	}

	// The settings a game starts with until its menu saves them (CONFIG.BIN in its savedata): their
	// screen mode is Original, the PS1's pixels 1:1, small and with wide black bars all around. Start
	// in Normal instead, the 4:3 picture the height of the screen. A saved choice still wins. The
	// defaults are written after the "POPS.CFG" magic: lui rX, 0x5350; ori rX, rX, 0x4F50, then
	// li rT, 0xA (Original; Normal is 0xB); sw rT, 0x10(the settings).
	bool screenModePatched = false;
	for (u32 addr = textAddr; addr + 8 <= textAddr + textSize && !screenModePatched; addr += 4) {
		const u32 lui = Memory::ReadUnchecked_U32(addr);
		const u32 rX = (lui >> 16) & 31;
		if ((lui & 0xFFE0FFFF) != 0x3C005350 || Memory::ReadUnchecked_U32(addr + 4) != (0x34004F50 | (rX << 21) | (rX << 16))) {
			continue;
		}
		for (u32 at = addr + 8; at + 8 <= addr + 0x60 && at + 8 <= textAddr + textSize; at += 4) {
			const u32 li = Memory::ReadUnchecked_U32(at);
			const u32 rT = (li >> 16) & 31;
			const u32 sw = Memory::ReadUnchecked_U32(at + 4);
			if ((li & 0xFFE0FFFF) == 0x2400000A && (sw & 0xFC1FFFFF) == (0xAC000010 | (rT << 16))) {
				Memory::WriteUnchecked_U32(li | 1, at);
				currentMIPS->InvalidateICacheRangeDeferred(at, 4);
				screenModePatched = true;
				break;
			}
		}
	}
	if (screenModePatched) {
		INFO_LOG(Log::sceKernel, "POPS: games start in the Normal screen mode");
	} else {
		WARN_LOG(Log::sceKernel, "POPS: didn't find the default settings, games start in the Original screen mode");
	}

	if (!g_popsConvertedPBP) {
		return;
	}
	if (!decodeStub) {
		ERROR_LOG(Log::sceKernel, "POPS: the emulator doesn't import scePopsMan_0090B2C8, the disc won't read");
		return;
	}
	// A converted PBP's disc blocks are raw DEFLATE. As CFW's popcorn does, send the disc read's
	// decoder call to the scePopsMan_0090B2C8 import, which inflates. That's the jal that gets
	// "li a0, 0x9300" (a block of 16 raw sectors): in its delay slot (6.x), or shortly before it with
	// no other jump or branch in between (5.x, 3.x).
	int sites = 0;
	int trackBranches = 0;
	for (u32 addr = textAddr + 4; addr + 8 < textAddr + textSize; addr += 4) {
		const u32 op = Memory::ReadUnchecked_U32(addr);
		const u32 next = Memory::ReadUnchecked_U32(addr + 4);
		if ((op >> 26) == 3 && (next == 0x34049300 || SetsBlockSizeBefore(addr, textAddr))) {
			Memory::WriteUnchecked_U32(MIPS_MAKE_JAL(decodeStub), addr);
			sites++;
		} else if ((op == 0x14C00014 && next == 0x24E2FFFF) || (op == 0x14A00014 && next == 0x24C2FFFF)) {
			// Also popcorn's: the track index's length doesn't count the CD audio tracks a converted
			// image adds, so always take the full-length branch (b +0x14; addiu v0, aN, 0).
			Memory::WriteUnchecked_U32(0x10000014, addr);
			Memory::WriteUnchecked_U32(next & 0xFFFF0000, addr + 4);
			trackBranches++;
		}
	}
	Memory::WriteUnchecked_U32(MIPS_MAKE_JR_RA(), decodeStub);
	PatchCall(decodeStub + 4, "__PopsDeflateDecompress");
	currentMIPS->InvalidateICacheRangeDeferred(textAddr, textSize);
	currentMIPS->InvalidateICacheRangeDeferred(decodeStub, 8);
	INFO_LOG(Log::sceKernel, "POPS: converted PBP, %d disc decoder calls now inflate, %d track index branches taken", sites, trackBranches);
}

// After the game path, a word for the version key function the manager registers.
static u32 KeyFuncSlot(const std::string &gamePath) {
	return g_popsInitPath + (((u32)gamePath.size() + 1 + 3) & ~3);
}

void __PopsBootSetVersionKeyFunc(u32 func) {
	if (g_popsInitPath) {
		Memory::WriteUnchecked_U32(func, KeyFuncSlot(Memory::GetCharPointer(g_popsInitPath)));
	}
}

static void PatchReturn(u32 addr, u32 delaySlotOp) {
	Memory::WriteUnchecked_U32(MIPS_MAKE_JR_RA(), addr);
	Memory::WriteUnchecked_U32(delaySlotOp, addr + 4);
	currentMIPS->InvalidateICacheRangeDeferred(addr, 8);
}

// The emulator only takes an 80x80 PNG as ICON0, and goes wrong on others. A 144x80 one (the size of
// a PSP game's) crashes it.
static bool IsUsableIcon0(FileLoader *loader) {
	PBPReader pbp(loader);
	u8 header[24];
	if (!pbp.IsValid() || !pbp.ReadSubFile(PBP_ICON0_PNG, 0, sizeof(header), header)) {
		return false;
	}
	static const u8 pngStart[16] = { 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 13, 'I', 'H', 'D', 'R' };
	static const u8 size80x80[8] = { 0, 0, 0, 80, 0, 0, 0, 80 };
	return memcmp(header, pngStart, 16) == 0 && memcmp(header + 16, size80x80, 8) == 0;
}

static bool HasPlainElf(FileLoader *loader) {
	PBPReader pbp(loader);
	const u8 elf[4] = { 0x7F, 'E', 'L', 'F' };
	u8 magic[4];
	return pbp.IsValid() && pbp.ReadSubFile(PBP_EXECUTABLE_PSP, 0, sizeof(magic), magic) && memcmp(magic, elf, sizeof(elf)) == 0;
}

// The manager keeps the first word of DATA.PSP, and returns it xored with 0x4A08B53F when the emulator
// opens the disc. If it was a plain ELF, as in a converted PBP, the emulator fills its settings for the
// game with -1. From 3.95 to 5.05, the CD audio queue then always looks full, and the game hangs once it
// streams some. Change the constant, so that an ELF gives what ~PSP would.
static void PatchElfCheck(u32 base, u32 size) {
	const u32 key = 0x4A08B53F ^ 0x464C457F ^ 0x5053507E;
	int sites = 0;
	for (u32 addr = base; addr < base + size; addr += 4) {
		const u32 lui = Memory::ReadUnchecked_U32(addr);
		if ((lui & 0xFFE0FFFF) != 0x3C004A08) {
			continue;
		}
		// The ori comes up to seven instructions later, and may have another destination.
		const u32 reg = (lui >> 16) & 31;
		for (u32 oriAddr = addr + 4; oriAddr <= addr + 7 * 4; oriAddr += 4) {
			const u32 ori = Memory::ReadUnchecked_U32(oriAddr);
			if ((ori & 0xFFE0FFFF) == (0x3400B53F | (reg << 21))) {
				Memory::WriteUnchecked_U32((lui & 0xFFFF0000) | (key >> 16), addr);
				Memory::WriteUnchecked_U32((ori & 0xFFFF0000) | (key & 0xFFFF), oriAddr);
				sites++;
				break;
			}
		}
	}
	currentMIPS->InvalidateICacheRangeDeferred(base, size);
	if (sites != 2) {
		WARN_LOG(Log::sceKernel, "POPS: found %d places that check for an ELF, not 2", sites);
	}
}

bool __PopsBootStartInit(FileLoader *pbp, const std::string &gamePath, std::string *error) {
	if (!FindPopsManLayout(IsConvertedPBP(pbp))) {
		auto er = GetI18NCategory(I18NCat::ERRORS);
		*error = er->T("PS1FirmwareVersion", "So far, PS1 games only run with firmware 6.00 to 6.61 (converted ones also with 3.95 to 5.55), and a different version is installed. Install one of those from an official PSP update file in Settings > System > PSP firmware (XMB).");
		return false;
	}
	const u32 base = PopsManBase();
	g_popsPBPPath = pbp->GetPath();
	g_popsConvertedPBP = IsConvertedPBP(pbp);
	g_popsIcon0Usable = IsUsableIcon0(pbp);
	// 4.05's manager allocates from a pool with the kernel's sceKernelAllocateFpl, which isn't resolved for
	// kernel modules (see ThreadManForKernel): only its import gets the user one.
	if (u32 stub = KernelFindModuleImport("scePops_Manager", "ThreadManForKernel", 0xD979E9BF)) {
		WriteHLESyscall("ThreadManForUser", 0xD979E9BF, stub);
		currentMIPS->InvalidateICacheRangeDeferred(stub, 8);
	}
	const u32 loadModule = base + PopsMan().loadModule;
	if (PopsMan().keyProbe != 0) {
		PatchReturn(base + PopsMan().keyProbe, MIPS_MAKE_SYSCALL("PopsBootCalls", "__PopsGetVersionKey"));
	}
	if (g_popsConvertedPBP) {
		// A converted PBP has no MACs. As popcorn does, take its data as authentic.
		PatchReturn(base + PopsMan().checkMac, 0x24020001);  // li v0, 1
		PatchReturn(base + PopsMan().checkMacExport, 0x24020001);
		if (PopsMan().licenseCall != 0) {
			// It has no license, so the lookup can only fail.
			Memory::WriteUnchecked_U32(0x24020000, base + PopsMan().licenseCall);  // li v0, 0
			currentMIPS->InvalidateICacheRangeDeferred(base + PopsMan().licenseCall, 4);
		}
		if (HasPlainElf(pbp)) {
			PatchElfCheck(base, PopsMan().loadModule);
		}
	}

	const u32 pathSize = (u32)gamePath.size() + 1;
	u32 allocSize = ((pathSize + 3) & ~3) + 4;
	g_popsInitPath = kernelMemory.Alloc(allocSize, false, "PopsInitPath");
	Memory::Memcpy(g_popsInitPath, gamePath.c_str(), pathSize, "PopsInitPath");
	const u32 keyFuncSlot = KeyFuncSlot(gamePath);
	Memory::WriteUnchecked_U32(0, keyFuncSlot);

	// The kernel's init: get the version key through the registered function, if any, then
	// scePopsManLoadModule(path, loadArg). Starts with a1 = its copy of the path, below the manager's
	// priority so it runs once module_start is done.
	const u32 code[] = {
		0x00A08021,                // move s0, a1
		0x03E08821,                // move s1, ra
		0x3C190000 | (((keyFuncSlot + 0x8000) >> 16) & 0xFFFF),  // lui t9, slot
		0x8F390000 | (keyFuncSlot & 0xFFFF),                     // lw t9, slot(t9)
		0x27BDFFF0,                // addiu sp, sp, -16
		0x13200003,                // beqz t9, +3
		0x02002021,                // move a0, s0
		0x0320F809,                // jalr t9: func(path, key)
		0x03A02821,                // move a1, sp
		0x02002021,                // move a0, s0
		0x24050000 | (PopsMan().loadArg & 0xFFFF),  // li a1, loadArg
		0x0220F821,                // move ra, s1
		MIPS_MAKE_J(loadModule),   // returns to the thread's end
		0x27BD0010,                // addiu sp, sp, 16
	};
	g_popsInitThread.reset(new HLEHelperThread("ScePopsInit", code, (u32)ARRAY_SIZE(code), 0x40, 0x4000));
	g_popsInitThread->Start(pathSize, g_popsInitPath);
	INFO_LOG(Log::sceKernel, "POPS: init will call scePopsManLoadModule(%s, %d)", gamePath.c_str(), PopsMan().loadArg);
	return true;
}
