#!/usr/bin/env python3
"""Extract only pinned notices from Google's exact Android NDK r27d Linux ZIP.

No NDK binaries are downloaded, expanded, committed or invoked. Each local
header, range, CRC and decompressed SHA-256 must match the reviewed entry.
"""
import argparse
import hashlib
from pathlib import Path
import struct
import subprocess
import tempfile
import zlib

URL = "https://dl.google.com/android/repository/android-ndk-r27d-linux.zip"
SIZE = 663956036
# output, relative member, local header offset, compressed/uncompressed lengths, crc, sha256.
PREFIX = "android-ndk-r27d/"
CLANG = "toolchains/llvm/prebuilt/linux-x86_64/"
ENTRIES = (
    ("NOTICE", "NOTICE", 642368812, 44306, 522923, 954033443, "4d5224d1c0b54ffa88b0dc0088191638fdbb7227835095dfb98f7f66b416a323"),
    ("NOTICE.toolchain", "NOTICE.toolchain", 642277280, 91272, 806124, 3527241965, "cbe3237be53c0a819f8df6aac5358fdee848eee3b6571b4e2ca20767ebd7465e"),
    ("NOTICE.clang", CLANG+"NOTICE", 298379346, 7405, 130424, 1578516871, "f96f763beb66a7ba7a667647fc64c0226ace875e590c831fdd9579ec1c1d91e1"),
    ("NOTICE.sysroot", CLANG+"sysroot/NOTICE", 311882633, 38965, 501406, 2047856502, "d5f5557f82bc42ce657d0513ba9a7d0c55e64eb99d4998994d92f2b5c2b1fb3c"),
    ("clang_source_info.md", CLANG+"clang_source_info.md", 298345150, 4178, 16590, 2792144696, "5c8a07e442b511e7749ccedc3005e3006bd9b688a0d396c4216307ec4c8c7ca4"),
)

def check(entry, content):
    if len(content) != entry[4] or zlib.crc32(content) != entry[5] or hashlib.sha256(content).hexdigest() != entry[6]:
        raise ValueError("NDK notice digest mismatch: " + entry[0])

def download(entry):
    _, member, start, compressed, _, _, _ = entry
    # ZIP local header/name/extra <= a small fixed 512 byte margin for these exact members.
    end = start + 512 + compressed - 1
    with tempfile.TemporaryDirectory() as t:
        header, body = Path(t)/"header", Path(t)/"body"
        subprocess.run(["curl", "-fsSL", "--max-time", "45", "--retry", "2", "--max-filesize", str(end-start+1),
                        "--range", f"{start}-{end}", "-D", str(header), "-o", str(body), URL], check=True)
        if f"content-range: bytes {start}-{end}/{SIZE}" not in header.read_text().lower().splitlines():
            raise ValueError("NDK server did not honor exact byte range")
        raw = body.read_bytes()
        if len(raw) != end-start+1:
            raise ValueError("NDK archive range length mismatch")
    local = struct.unpack_from("<4s5H3I2H", raw, 0)
    n, extra = local[-2:]
    if local[0] != b"PK\x03\x04" or local[3] != 8 or raw[30:30+n].decode() != PREFIX+member:
        raise ValueError("Unexpected ZIP local header")
    offset = 30+n+extra
    packed = raw[offset:offset+compressed]
    dec = zlib.decompressobj(-15)
    content = dec.decompress(packed, entry[4]+1)
    if not dec.eof or dec.unconsumed_tail or dec.unused_data:
        raise ValueError("Unexpected compressed data length")
    check(entry, content)
    return content

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--verify", action="store_true", help="Verify existing extracted notice contents, no network")
    parser.add_argument("directory", type=Path)
    args=parser.parse_args()
    if not args.verify: args.directory.mkdir(parents=True,exist_ok=True)
    for entry in ENTRIES:
        path=args.directory/entry[0]
        if args.verify or path.exists(): check(entry,path.read_bytes())
        else: path.write_bytes(download(entry))
    print("PASS: all five exact Android NDK r27d notices/source records verified")
if __name__=="__main__": main()
