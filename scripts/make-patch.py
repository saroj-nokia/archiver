#!/usr/bin/env python3
"""Archiver update patches.

  make-patch.py OLD NEW OUT       write OUT (a patch OLD -> NEW), verify it, exit 3 if it is not worth publishing
  make-patch.py --fixtures DIR    write old.bin, new.bin, p.patch into DIR (used by the app's unit test)

Format (all numbers big-endian), read by app/.../Delta.kt:
  "ARCHPATCH1" | sha256(old) 32 | sha256(new) 32 | newSize i64 | ctrlZ i64 | diffZ i64 | extraZ i64
  | ctrl (zlib) | diff (zlib) | extra (zlib)
ctrl = repeated (x, y, z) i64 triples from bsdiff: add x bytes (diff + old), copy y bytes from extra, move old position by z.
"""
import hashlib, io, os, random, struct, sys, zlib

import bsdiff4
import bsdiff4.format as bf

MAGIC = b"ARCHPATCH1"
WORTH = 0.7  # a patch bigger than this share of the new file is not published


def make(old: bytes, new: bytes) -> bytes:
    ctrl_raw, diff, extra = bf.read_patch(io.BytesIO(bsdiff4.diff(old, new)))
    ctrl = b"".join(struct.pack(">qqq", *t) for t in bf.unpack_control_block(ctrl_raw))
    z = [zlib.compress(b, 9) for b in (ctrl, diff, extra)]
    head = MAGIC + hashlib.sha256(old).digest() + hashlib.sha256(new).digest() + struct.pack(">qqqq", len(new), *map(len, z))
    return head + b"".join(z)


def apply(old: bytes, patch: bytes) -> bytes:
    """Independent reference applier (the app's Kotlin code does the same)."""
    assert patch.startswith(MAGIC)
    p = len(MAGIC)
    old_sha, new_sha = patch[p:p + 32], patch[p + 32:p + 64]
    new_size, cz, dz, ez = struct.unpack(">qqqq", patch[p + 64:p + 96])
    p += 96
    assert len(patch) == p + cz + dz + ez
    ctrl, diff, extra = (zlib.decompress(patch[a:a + n]) for a, n in ((p, cz), (p + cz, dz), (p + cz + dz, ez)))
    assert hashlib.sha256(old).digest() == old_sha
    out = bytearray(); op = dp = ep = 0
    for i in range(0, len(ctrl), 24):
        x, y, z = struct.unpack(">qqq", ctrl[i:i + 24])
        assert x >= 0 and y >= 0 and len(out) + x + y <= new_size
        for k in range(x):
            o = old[op + k] if 0 <= op + k < len(old) else 0
            out.append((diff[dp + k] + o) & 255)
        dp += x; op += x
        out += extra[ep:ep + y]; ep += y
        op += z
    assert len(out) == new_size and hashlib.sha256(out).digest() == new_sha
    return bytes(out)


def fixtures(d: str):
    r = random.Random(7)
    old = bytes(r.getrandbits(8) for _ in range(200_000))
    new = old[:50_000] + b"inserted bytes" * 100 + old[50_000:120_000] + bytes(r.getrandbits(8) for _ in range(5_000)) + old[130_000:]
    new = new[:90_000] + bytes((b + 1) & 255 for b in new[90_000:90_100]) + new[90_100:]
    os.makedirs(d, exist_ok=True)
    patch = make(old, new)
    assert apply(old, patch) == new
    for n, b in (("old.bin", old), ("new.bin", new), ("p.patch", patch)):
        open(os.path.join(d, n), "wb").write(b)


if __name__ == "__main__":
    if sys.argv[1] == "--fixtures":
        fixtures(sys.argv[2]); sys.exit(0)
    old, new, out = sys.argv[1:4]
    o, n = open(old, "rb").read(), open(new, "rb").read()
    patch = make(o, n)
    assert apply(o, patch) == n, "patch does not rebuild the new file"
    print(f"{os.path.basename(out)}: {len(patch)} bytes ({len(patch) * 100 // len(n)}% of {len(n)})")
    if len(patch) > WORTH * len(n):
        print("not worth publishing"); sys.exit(3)
    open(out, "wb").write(patch)
