#!/usr/bin/env python3
"""Stage only the approved local codec sources, not the launcher or network adapters."""
import shutil
from pathlib import Path
src=Path("app/src/liquidcastPreview")
dest=Path("castdiagnostic/build/staged")
java="java/com/liquidglasstv/launcher/liquidcast/miracast"
names="AacAdts AacPlayer AvcAccessUnit DecoderMailbox EncodedInputQueue PcmPlayoutQueue PlayoutClock VideoCodecConfiguration VideoDecoder VideoFramePacer VideoProfile VideoProfileProbe WfdDemux".split()
(dest/java).mkdir(parents=True,exist_ok=True)
for name in names:
    shutil.copyfile(src/java/(name+".java"),dest/java/(name+".java"))
raw=dest/"res/raw"
raw.mkdir(parents=True,exist_ok=True)
shutil.copyfile(src/"res/raw/liquidcast_wfd_selftest.ts",raw/"liquidcast_wfd_selftest.ts")

# Exact notices for the included Miracast source; no Outfit, ZXing or ADB content.
assets=Path("castdiagnostic/src/main/assets/licenses")
assets.mkdir(parents=True,exist_ok=True)
for path in [src/"assets/licenses/liquidcast-miracast-LICENSE.txt",src/"assets/licenses/liquidcast-miracast-LICENSE-UPSTREAM.txt",Path("app/src/main/assets/licenses/LiquidGlassTV-MIT.txt")]:
    shutil.copyfile(path,assets/path.name)
