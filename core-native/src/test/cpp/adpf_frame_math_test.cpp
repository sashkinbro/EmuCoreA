// Checks the ADPF hint session's frame math (header-only, no session calls).
#include "../../main/cpp/android_adpf.h"

#include <cstdio>
#include <cstdlib>

namespace {

using namespace emucorea::adpf;

bool Near(int64_t actual, int64_t expected, int64_t tolerance) {
    return std::llabs(actual - expected) <= tolerance;
}

bool TargetFollowsSpeedLimit() {
    bool ok = Near(TargetFrameNs(60), kBaseFrameNs, 1);
    ok = Near(TargetFrameNs(120), kBaseFrameNs / 2, 1) && ok;
    ok = Near(TargetFrameNs(30), kBaseFrameNs * 2, 2) && ok;
    // Fast-forward / limiter off: no session.
    ok = TargetFrameNs(0) == 0 && ok;
    ok = TargetFrameNs(-5) == 0 && ok;
    // Extreme limits stay inside what the scheduler accepts.
    ok = TargetFrameNs(1000) == kMinTargetNs && ok;
    ok = TargetFrameNs(5) == kMaxTargetNs && ok;
    return ok;
}

bool FullSpeedFramesReportTheTarget() {
    // 60 fps game: one vblank of emulated time per 16.68 ms host frame.
    bool ok = Near(NormalizedFrameNs(16'683'000, 16'683), kBaseFrameNs, 1'000);
    // 30 fps game: a flip every two vblanks is still on target, not a 2x overrun.
    ok = Near(NormalizedFrameNs(33'366'000, 33'366), kBaseFrameNs, 1'000) && ok;
    return ok;
}

bool SlowFramesReportTheOverrun() {
    // 60 fps content running at 40 fps: 25 ms of wall time per 16.68 ms emulated.
    const int64_t actual = NormalizedFrameNs(25'000'000, 16'683);
    return Near(actual, 24'975'000, 50'000);
}

bool InvalidSamplesAreDropped() {
    bool ok = NormalizedFrameNs(0, 16'683) == 0;
    ok = NormalizedFrameNs(16'683'000, 0) == 0 && ok;
    // Rewind and state loads move emulated time backwards or far ahead.
    ok = NormalizedFrameNs(16'683'000, -16'683) == 0 && ok;
    ok = NormalizedFrameNs(16'683'000, kMaxEmulatedFrameUs + 1) == 0 && ok;
    // A pause or a lost surface is not a frame.
    ok = NormalizedFrameNs(kMaxFrameGapNs + 1, 16'683) == 0 && ok;
    return ok;
}

bool ThreadsAreNormalized() {
    const int32_t tids[] = {42, 0, 7, 42, -1};
    const std::vector<int32_t> threads = NormalizeThreads(tids, 5);
    bool ok = threads.size() == 2 && threads[0] == 7 && threads[1] == 42;
    ok = NormalizeThreads(nullptr, 3).empty() && ok;
    const int32_t none[] = {0, 0};
    ok = NormalizeThreads(none, 2).empty() && ok;
    return ok;
}

}  // namespace

int main() {
    int failures = 0;
    const auto run = [&](const char *name, bool result) {
        std::printf("adpf %s: %s\n", name, result ? "PASS" : "FAIL");
        if (!result) ++failures;
    };
    run("target follows the speed limit", TargetFollowsSpeedLimit());
    run("full-speed frames report the target", FullSpeedFramesReportTheTarget());
    run("slow frames report the overrun", SlowFramesReportTheOverrun());
    run("invalid samples are dropped", InvalidSamplesAreDropped());
    run("threads are normalized", ThreadsAreNormalized());
    return failures ? 1 : 0;
}
