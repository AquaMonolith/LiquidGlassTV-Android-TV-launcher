#!/usr/bin/env python3
"""Inspect exact Conscrypt Android AAR and its source-provenance records; no execution."""
import argparse, hashlib, io, re, struct, subprocess, tempfile, zipfile
from pathlib import Path

AAR_SHA = "ac0f6c1b6ae6625603b8f68bb1dd5b9120115d97f2428e98679bf97c3e520551"
BORING = "3dc4b63808921e914a3fb1fa61869abc3938781b"
ABIS = ("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
PLATFORM_LIBS = {"liblog.so", "libdl.so", "libc.so", "libm.so"}

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("aar", type=Path)
    args=p.parse_args()
    original=args.aar.read_bytes()
    if hashlib.sha256(original).hexdigest()!=AAR_SHA: raise ValueError("Unrecognized AAR")
    with zipfile.ZipFile(io.BytesIO(original)) as aar, tempfile.TemporaryDirectory() as t:
        with zipfile.ZipFile(io.BytesIO(aar.read("classes.jar"))) as jar:
            props=jar.read("org/conscrypt/conscrypt.properties").decode()
            if BORING not in props: raise ValueError("Unexpected BoringSSL provenance")
        entries={n for n in aar.namelist() if n.endswith(".so")}
        if entries!={f"jni/{abi}/libconscrypt_jni.so" for abi in ABIS}: raise ValueError("Unexpected native library inventory")
        for abi in ABIS:
            data=aar.read(f"jni/{abi}/libconscrypt_jni.so")
            path=Path(t)/"jni.so";path.write_bytes(data)
            notes=subprocess.check_output(["readelf","-n",str(path)],text=True)
            # Match NDK note descriptor: API 21, r27d, build 13750724.
            marker=b"Android\x00"+struct.pack("<I",21)+b"r27d"+b"\x00"*60+b"13750724"
            if marker not in data or "NT_VERSION" not in notes: raise ValueError("Unexpected NDK build note")
            dynamic=subprocess.check_output(["readelf","-d",str(path)],text=True)
            needed=set(re.findall(r"\(NEEDED\).*?\[(.*?)\]",dynamic))
            if not needed or not needed<=PLATFORM_LIBS: raise ValueError("Unexpected native dynamic dependency")
            program=subprocess.check_output(["readelf","-lW",str(path)],text=True)
            loads=[int(line.split()[-1],16) for line in program.splitlines() if line.strip().startswith("LOAD ")]
            if not loads or min(loads)<16384: raise ValueError("Unexpected LOAD page alignment")
            print(f"{abi}: {len(data)} bytes {hashlib.sha256(data).hexdigest()} NDK r27d/13750724; DT_NEEDED={','.join(sorted(needed))}; min PT_LOAD alignment {min(loads)}")
    print("PASS: exact ELF inventory, NDK provenance, dynamic dependencies, 16-KiB segment alignment")
if __name__=="__main__": main()
