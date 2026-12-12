"""Turn the crawled pictures into WebP and pack them into one zip to share.

Needs Pillow (``pip install pillow``). Converting rewrites the ``anh`` column of
``products.csv`` so the app and the preview keep finding each picture.
"""

from __future__ import annotations

import csv
import zipfile
from collections import deque
from pathlib import Path

CONVERTIBLE = {".jpg", ".jpeg", ".png"}


def convert_to_webp(data_dir: str | Path, quality: int = 80, max_side: int = 600) -> dict:
    try:
        from PIL import Image
    except ImportError as exc:
        raise RuntimeError("Cần cài Pillow: python -m pip install pillow") from exc
    data_dir = Path(data_dir)
    images = data_dir / "images"
    products_path = data_dir / "products.csv"
    with products_path.open(encoding="utf-8", newline="") as stream:
        reader = csv.DictReader(stream)
        fields = reader.fieldnames
        rows = list(reader)

    before = after = converted = 0
    for row in rows:
        source = images / row["anh"] if row["anh"] else None
        if source is None or source.suffix.lower() not in CONVERTIBLE or not source.exists():
            continue
        target = source.with_suffix(".webp")
        with Image.open(source) as picture:
            has_alpha = picture.mode in {"RGBA", "LA"} or "transparency" in picture.info
            picture = picture.convert("RGBA" if has_alpha else "RGB")
            picture.thumbnail((max_side, max_side))
            picture.save(target, "WEBP", quality=quality, method=6)
        before += source.stat().st_size
        after += target.stat().st_size
        source.unlink()
        row["anh"] = target.name
        converted += 1

    with products_path.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=fields, lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)
    return {"converted": converted, "bytes_before": before, "bytes_after": after}


def _spans(content, axis: int):
    """True between the first and last content pixel of every row (axis=1) or column (axis=0)."""
    import numpy as np

    size = content.shape[axis]
    has = content.any(axis=axis)
    first = content.argmax(axis=axis)
    last = size - 1 - np.flip(content, axis=axis).argmax(axis=axis)
    index = np.arange(size)
    if axis == 1:
        inside = (index[None, :] >= first[:, None]) & (index[None, :] <= last[:, None])
        return inside & has[:, None]
    inside = (index[:, None] >= first[None, :]) & (index[:, None] <= last[None, :])
    return inside & has[None, :]


def _connected_to_edge(candidate):
    """Pixels of ``candidate`` reachable from the picture's border (4-neighbour fill)."""
    import numpy as np

    try:
        from scipy import ndimage
    except ImportError:
        ndimage = None
    if ndimage is not None:
        labels, _ = ndimage.label(candidate)
        edge = np.concatenate([labels[0], labels[-1], labels[:, 0], labels[:, -1]])
        touching = np.unique(edge[edge > 0])
        return np.isin(labels, touching)

    height, width = candidate.shape
    reached = np.zeros_like(candidate)
    queue = deque()
    for y in range(height):
        for x in (0, width - 1):
            if candidate[y, x] and not reached[y, x]:
                reached[y, x] = True
                queue.append((y, x))
    for x in range(width):
        for y in (0, height - 1):
            if candidate[y, x] and not reached[y, x]:
                reached[y, x] = True
                queue.append((y, x))
    while queue:
        y, x = queue.popleft()
        for ny, nx in ((y + 1, x), (y - 1, x), (y, x + 1), (y, x - 1)):
            if 0 <= ny < height and 0 <= nx < width and candidate[ny, nx] and not reached[ny, nx]:
                reached[ny, nx] = True
                queue.append((ny, nx))
    return reached


def remove_white_background(
    data_dir: str | Path,
    threshold: int = 248,
    max_tint: int = 8,
    min_share: float = 0.02,
    quality: int = 85,
) -> dict:
    """Make the white backdrop of product shots transparent.

    White packaging often touches a white backdrop, so two guards keep it:
    only almost pure white counts as backdrop, and a pixel lying between product
    pixels on both its row and its column is never removed. What is left and
    reaches the picture's edge becomes transparent. Pictures without a white
    edge, such as full-frame tray photos, stay as they are. The first run keeps
    the untouched pictures in ``images_original/``.
    """
    try:
        import numpy as np
        from PIL import Image, ImageFilter
    except ImportError as exc:
        raise RuntimeError("Cần cài Pillow và numpy: python -m pip install pillow numpy") from exc
    data_dir = Path(data_dir)
    images = data_dir / "images"
    backup = data_dir / "images_original"
    if not backup.exists():
        backup.mkdir()
        for path in images.iterdir():
            if path.is_file():
                (backup / path.name).write_bytes(path.read_bytes())

    changed: list[str] = []
    skipped: list[str] = []
    for path in sorted(p for p in images.iterdir() if p.is_file()):
        with Image.open(path) as opened:
            picture = opened.convert("RGBA")
        pixels = np.array(picture, dtype=np.int16)
        rgb, alpha = pixels[..., :3], pixels[..., 3]
        low, high = rgb.min(axis=2), rgb.max(axis=2)
        backdrop = (low >= threshold) & (high - low <= max_tint) & (alpha > 0)
        content = ~((low >= 235) & (high - low <= 18)) & (alpha > 0)
        protected = _spans(content, axis=1) & _spans(content, axis=0)
        background = _connected_to_edge(backdrop & ~protected)
        if background.mean() < min_share:
            skipped.append(path.name)
            continue
        # Defringe: off-white pixels hugging the removed area are leftover halo.
        ring = np.zeros_like(background)
        for dy in range(-2, 3):
            for dx in range(-2, 3):
                ring |= np.roll(np.roll(background, dy, axis=0), dx, axis=1)
        halo = ring & ~background & (low >= 225) & (high - low <= 20)
        background |= halo
        cut = Image.fromarray(np.where(background, 0, 255).astype(np.uint8), "L")
        # A slight blur softens the cut edge instead of leaving jagged pixels.
        soft = np.asarray(cut.filter(ImageFilter.GaussianBlur(0.8))).astype(np.int16)
        pixels[..., 3] = np.minimum(alpha, soft)
        Image.fromarray(pixels.astype(np.uint8), "RGBA").save(
            path.with_suffix(".webp"), "WEBP", quality=quality, method=6
        )
        changed.append(path.name)
    return {"changed": changed, "skipped": skipped}


def pack_images(data_dir: str | Path, zip_path: str | Path) -> dict:
    """Zip ``images/`` as ``images/<file>`` so it unpacks straight into the data folder."""
    images = Path(data_dir) / "images"
    files = sorted(p for p in images.iterdir() if p.is_file())
    if not files:
        raise ValueError(f"no images in {images}")
    zip_path = Path(zip_path)
    zip_path.parent.mkdir(parents=True, exist_ok=True)
    partial = zip_path.with_name(zip_path.name + ".part")
    # WebP is already compressed; storing avoids wasted work for no gain.
    with zipfile.ZipFile(partial, "w", compression=zipfile.ZIP_STORED) as archive:
        for path in files:
            archive.write(path, f"images/{path.name}")
    partial.replace(zip_path)
    return {"files": len(files), "bytes": zip_path.stat().st_size, "path": str(zip_path)}


__all__ = ["convert_to_webp", "pack_images", "remove_white_background"]
