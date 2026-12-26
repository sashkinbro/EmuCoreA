// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

// Stand-in for the NDK header, for the PC builds in this directory.
#pragma once

#include <cstdarg>
#include <cstdio>

enum { ANDROID_LOG_INFO = 4, ANDROID_LOG_WARN = 5, ANDROID_LOG_ERROR = 6 };

inline int __android_log_print(int priority, const char *tag, const char *format, ...) {
	std::fprintf(stderr, "%d/%s: ", priority, tag);
	va_list args;
	va_start(args, format);
	const int written = std::vfprintf(stderr, format, args);
	va_end(args);
	std::fputc('\n', stderr);
	return written;
}
