# SPDX-FileCopyrightText: 2026 EmuCore Team
# SPDX-License-Identifier: GPL-2.0-or-later

"""Builds tests/xmb_frames.cpp for this Windows PC and runs it.

The renderer is plain C++ and OpenGL ES 3, so the scene can be drawn off-screen with the
OpenGL ES libraries of the Android emulator. Needs MSYS2 (UCRT64 g++ and zlib) and the
Android SDK with an NDK and the emulator.

    python render_frames.py OUT_DIR 1920x1080 wait:2 shot:start.ppm key:down wait:1 shot:down.ppm

Shots are written to OUT_DIR and converted to PNG when Pillow is installed.
"""

import os
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CPP = ROOT / "android/src/main/cpp"
TESTS = ROOT / "tests"
SDK = Path(os.environ.get("ANDROID_HOME", Path.home() / "AppData/Local/Android/Sdk"))
MSYS = Path(os.environ.get("MSYS2_ROOT", "C:/msys64")) / "ucrt64/bin"
SOURCES = [
    TESTS / "xmb_frames.cpp",
    CPP / "xmb_renderer.cpp",
    CPP / "png_image.cpp",
    CPP / "pgf_font.cpp",
    *(CPP / "third_party/vlnky" / name for name in ("psp_wave.cpp", "rco_error.cpp", "rco/rco_reader.cpp")),
]


def newest(paths) -> float:
    return max(path.stat().st_mtime for path in paths)


def build(out: Path, env: dict) -> Path:
    gles = SDK / "emulator/lib64/gles_angle"
    ndk = sorted((SDK / "ndk").iterdir(), key=lambda p: [int(n) for n in p.name.split(".") if n.isdigit()])[-1]
    # Only the OpenGL ES headers: the rest of the NDK's sysroot is not for this compiler.
    sysroot = ndk / "toolchains/llvm/prebuilt/windows-x86_64/sysroot/usr/include"
    headers = out / "include"
    for name in ("EGL", "GLES3", "KHR"):
        (headers / name).mkdir(parents=True, exist_ok=True)
        for header in (sysroot / name).glob("*.h"):
            (headers / name / header.name).write_bytes(header.read_bytes())
    include = [headers, TESTS / "host", CPP, CPP / "third_party/vlnky"]
    header_time = newest([*CPP.glob("*.h"), *CPP.glob("third_party/vlnky/**/*.h*")])
    objects = []
    jobs = []
    for source in SOURCES:
        obj = out / (source.stem + ".o")
        objects.append(obj)
        if obj.exists() and obj.stat().st_mtime > max(source.stat().st_mtime, header_time):
            continue
        command = [str(MSYS / "g++.exe"), "-std=c++17", "-O2", "-Wall", "-c", str(source), "-o", str(obj)]
        command += ["-D_POSIX_C_SOURCE=200809L", *(f"-I{path}" for path in include)]
        jobs.append(subprocess.Popen(command, env=env))
    if any([job.wait() for job in jobs]):
        sys.exit("the build failed")
    exe = out / "xmb_frames.exe"
    if not exe.exists() or exe.stat().st_mtime < newest(objects):
        link = [str(MSYS / "g++.exe"), *map(str, objects), "-o", str(exe)]
        link += [str(gles / "libEGL.dll"), str(gles / "libGLESv2.dll"), "-lz"]
        subprocess.run(link, env=env, check=True)
    return exe


def main() -> None:
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    out = Path(sys.argv[1]).resolve()
    out.mkdir(parents=True, exist_ok=True)
    env = dict(os.environ)
    env["PATH"] = os.pathsep.join([str(MSYS), str(SDK / "emulator/lib64/gles_angle"), str(SDK / "emulator/lib64"), env["PATH"]])
    exe = build(out, env)
    resources = Path(os.environ.get("XMB_RESOURCES", ROOT / "resources"))
    subprocess.run([str(exe), str(resources), *sys.argv[2:]], cwd=out, env=env, check=True)
    try:
        from PIL import Image
    except ImportError:
        return
    for shot in out.glob("*.ppm"):
        Image.open(shot).save(shot.with_suffix(".png"))
        shot.unlink()


if __name__ == "__main__":
    main()
