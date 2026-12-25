#!/usr/bin/env python3
"""Generate copyright-free OBB/SAF manifest (manifest.tsv) from a legal Crow Country_Data folder (Playbook 05)."""
import os
import sys
import zlib


def crc32_file(path, chunk_size=1024 * 1024):
    crc = 0
    size = 0
    with open(path, "rb") as f:
        while True:
            buf = f.read(chunk_size)
            if not buf:
                break
            crc = zlib.crc32(buf, crc)
            size += len(buf)
    return size, crc & 0xFFFFFFFF


def main():
    if len(sys.argv) < 3:
        print(f"Usage: {sys.argv[0]} <Crow Country_Data_dir> <output_manifest.tsv>")
        sys.exit(1)

    data_dir = os.path.abspath(sys.argv[1])
    out_path = os.path.abspath(sys.argv[2])
    os.makedirs(os.path.dirname(out_path), exist_ok=True)

    entries = []
    for root, _, files in os.walk(data_dir):
        for fname in sorted(files):
            full = os.path.join(root, fname)
            rel = os.path.relpath(full, data_dir).replace("\\", "/")
            # Skip Windows native DLLs/configs
            if rel.startswith("Plugins/") or rel.startswith("Managed/"):
                continue
            size, crc = crc32_file(full)
            kind = "B" if rel.startswith("StreamingAssets/aa/") else "D"
            entries.append((kind, rel, size, crc))

    with open(out_path, "w", encoding="utf-8") as f:
        f.write("# kind\trel_path\tsize\tcrc32\n")
        for kind, rel, size, crc in entries:
            f.write(f"{kind}\t{rel}\t{size}\t{crc:08x}\n")

    print(f"Generated {out_path} with {len(entries)} entries.")


if __name__ == "__main__":
    main()
