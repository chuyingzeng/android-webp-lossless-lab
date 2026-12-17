"""Recalculate selection from phase-one evidence and verify the comparison APKs."""

import re
from zipfile import ZIP_STORED, ZipFile

from generate_fixtures import CASES, ROOT


MEASUREMENT = re.compile(
    r"case=(\w+); png=(\d+)B [^;]+; webp=(\d+)B [^;]+; "
    r"sizeEqual=(true|false); pixelsEqual=(true|false); hasAlphaDiffers=(true|false)"
)


def choose_files():
    original, strategy_one, strategy_two = [], [], []
    evidence = (ROOT / "results/android-api34.log").read_text(encoding="utf-8-sig")
    measurements = MEASUREMENT.findall(evidence)
    if [row[0] for row in measurements] != list(CASES):
        raise ValueError("Expected one phase-one measurement for each fixture")
    for name, png_bytes, webp_bytes, size_equal, pixels_equal, alpha_differs in measurements:
        png = ROOT / "fixtures" / f"{name}.png"
        webp = png.with_suffix(".webp")
        if (png.stat().st_size, webp.stat().st_size) != (int(png_bytes), int(webp_bytes)):
            raise ValueError(f"Fixture sizes differ from phase-one run: {name}")
        eligible = int(webp_bytes) < int(png_bytes) and size_equal == pixels_equal == "true"
        original.append(png)
        strategy_one.append(webp if eligible else png)
        strategy_two.append(webp if eligible and alpha_differs == "false" else png)
    return original, strategy_one, strategy_two


def print_totals(label, files, baseline):
    total = sum(path.stat().st_size for path in files)
    savings = baseline - total
    replaced = sum(path.suffix == ".webp" for path in files)
    print(f"{label}: replaced={replaced} retained={len(files) - replaced} "
          f"total={total} B saved={savings} B reduction={savings / baseline:.2%}")


def inspect_apk(apk, expected):
    selected = {f"assets/{path.name}": path for path in expected}
    with ZipFile(apk) as archive:
        assets = [info for info in archive.infolist()
                  if info.filename.startswith("assets/") and not info.is_dir()]
        if sorted(info.filename for info in assets) != sorted(selected):
            raise ValueError(f"Unexpected asset set in {apk.name}")
        payload = sum(info.compress_size for info in assets)
        apk_bytes = apk.stat().st_size
        print(f"{apk.name}: {apk_bytes} B; asset ZIP payload={payload} B; "
              f"other APK bytes={apk_bytes - payload} B")
        for info in sorted(assets, key=lambda info: info.filename):
            if archive.read(info) != selected[info.filename].read_bytes():
                raise ValueError(f"Packaged asset differs from fixture: {info.filename}")
            method = "STORED" if info.compress_type == ZIP_STORED else str(info.compress_type)
            print(f"  {info.filename}: file={info.file_size} B, "
                  f"ZIP payload={info.compress_size} B, method={method}")

        code = {name: archive.read(name) for name in archive.namelist()
                if re.fullmatch(r"classes\d*\.dex", name)}
        if not code:
            raise ValueError(f"No DEX payload in {apk.name}")
        return apk_bytes, payload, code, archive.read("AndroidManifest.xml")


def main():
    original, strategy_one, strategy_two = choose_files()
    baseline = sum(path.stat().st_size for path in original)
    for label, files in [("Original PNG", original), ("Strategy 1", strategy_one),
                         ("Strategy 2", strategy_two)]:
        print_totals(label, files, baseline)
    print()

    apk_dir = ROOT / "build/phase2"
    a_bytes, a_payload, a_code, a_manifest = inspect_apk(apk_dir / "A.apk", original)
    b_bytes, b_payload, b_code, b_manifest = inspect_apk(apk_dir / "B.apk", strategy_two)
    if a_code != b_code or a_manifest != b_manifest:
        raise ValueError("A and B have different DEX or manifest content")
    print("DEX and AndroidManifest.xml bytes: identical")
    print(f"A minus B: APK={a_bytes - b_bytes} B; asset ZIP payload={a_payload - b_payload} B; "
          f"other APK bytes={(a_bytes - a_payload) - (b_bytes - b_payload)} B")


if __name__ == "__main__":
    main()
