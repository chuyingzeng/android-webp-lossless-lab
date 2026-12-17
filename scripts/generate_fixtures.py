"""Generate four 8-bit PNG fixtures and encode each one with cwebp."""

import argparse
import os
from pathlib import Path
import shlex
import shutil
import struct
import subprocess
from tempfile import TemporaryDirectory
import zlib


ROOT = Path(__file__).resolve().parents[1]
WIDTH, HEIGHT = 32, 24
PALETTE = ((24, 66, 148), (228, 125, 52), (26, 180, 115), (244, 220, 80))
CASES = {
    "rgb_opaque": None,
    "rgba_opaque": 255,
    "rgba_semitransparent": 128,
    "rgba_transparent": 0,
}


def png_chunk(kind, data):
    return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))


def make_png(tile_alpha, *, change_first_pixel=False):
    rows = bytearray()
    for y in range(HEIGHT):
        rows.append(0)  # PNG filter type None.
        for x in range(WIDTH):
            index = ((x // 4) + (y // 4)) % len(PALETTE)
            if change_first_pixel and x == 0 and y == 0:
                index = 1
            rows.extend(PALETTE[index])
            if tile_alpha is not None:
                # The central tile retains its RGB even in the fully transparent case.
                rows.append(tile_alpha if 8 <= x < 16 and 8 <= y < 16 else 255)

    color_type = 2 if tile_alpha is None else 6  # Truecolor RGB or RGBA.
    header = struct.pack(">IIBBBBB", WIDTH, HEIGHT, 8, color_type, 0, 0, 0)
    return (
        b"\x89PNG\r\n\x1a\n"
        + png_chunk(b"IHDR", header)
        + png_chunk(b"IDAT", zlib.compress(rows, level=9))
        + png_chunk(b"IEND", b"")
    )


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cwebp", default="cwebp", help="encoder executable or path")
    parser.add_argument("--counterexample-only", action="store_true",
                        help="generate only the visible-pixel mismatch test")
    args = parser.parse_args()
    encoder = shutil.which(args.cwebp)
    if encoder is None:
        parser.error(f"cwebp executable not found: {args.cwebp}")
    encoder = str(Path(encoder).resolve())

    if args.counterexample_only:
        target = ROOT / "counterexamples" / "rgb_changed.webp"
        target.parent.mkdir(exist_ok=True)
        with TemporaryDirectory(dir=target.parent) as directory:
            source = Path(directory) / "rgb_changed.png"
            source.write_bytes(make_png(CASES["rgb_opaque"], change_first_pixel=True))
            subprocess.run([encoder, "-lossless", "-exact", str(source), "-o", str(target)], check=True)
        return

    (ROOT / "fixtures").mkdir(exist_ok=True)
    (ROOT / "results").mkdir(exist_ok=True)
    version = subprocess.check_output([encoder, "-version"], text=True).strip()
    log = [f"$ cwebp -version\n{version}"]

    for name, tile_alpha in CASES.items():
        png = f"fixtures/{name}.png"
        webp = f"fixtures/{name}.webp"
        (ROOT / png).write_bytes(make_png(tile_alpha))
        arguments = ["-lossless", "-exact", png, "-o", webp]
        command = ["cwebp", *arguments]
        display = subprocess.list2cmdline(command) if os.name == "nt" else shlex.join(command)
        completed = subprocess.run(
            [encoder, *arguments], cwd=ROOT, check=True, capture_output=True, text=True
        )
        log.append(f"$ {display}\n{(completed.stdout + completed.stderr).strip()}")

    report = "\n\n".join(log) + "\n"
    (ROOT / "results" / "encoding.log").write_text(report, encoding="utf-8")
    print(report, end="")


if __name__ == "__main__":
    main()
