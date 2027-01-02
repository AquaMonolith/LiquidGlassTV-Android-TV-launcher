#!/usr/bin/env python3
"""Generate a test-only unprotected 30-second WFD-ish AVC/AAC-LC transport, never publish it."""
import argparse
import hashlib
import json
from pathlib import Path
import subprocess

def generate(out, manifest):
    # Original moving calibration pattern and quiet test oscillator, not music or protected content.
    # Constant TS mux rate matches the diagnostic's fixed one-Mbit/s source pacer.
    cmd = ["ffmpeg", "-hide_banner", "-v", "error",
           "-f", "lavfi", "-i", "testsrc2=size=1280x720:rate=30",
           "-f", "lavfi", "-i", "sine=frequency=997:sample_rate=48000",
           "-t", "30", "-map", "0:v:0", "-map", "1:a:0",
           "-c:v", "libx264", "-preset", "veryfast", "-tune", "zerolatency",
           "-profile:v", "baseline", "-pix_fmt", "yuv420p",
           "-b:v", "500k", "-minrate", "500k", "-maxrate", "500k", "-bufsize", "250k",
           "-g", "30", "-keyint_min", "30", "-sc_threshold", "0", "-bf", "0",
           "-x264-params", "nal-hrd=cbr:force-cfr=1:aud=1:repeat-headers=1",
           "-c:a", "aac", "-profile:a", "aac_low", "-b:a", "96k",
           "-ar", "48000", "-ac", "2", "-af", "volume=0.15",
           "-muxrate", "1000000", "-f", "mpegts", "-y", str(out)]
    subprocess.run(cmd, check=True)
    metadata = json.loads(subprocess.check_output([
        "ffprobe", "-v", "error", "-count_frames", "-count_packets",
        "-show_entries",
        "stream=codec_name,profile,width,height,sample_rate,channels,nb_read_frames,nb_read_packets,start_time",
        "-of", "json", str(out)]))
    streams = metadata["streams"]
    assert len(streams)==2, streams
    v = next(s for s in streams if s["codec_name"]=="h264")
    a = next(s for s in streams if s["codec_name"]=="aac")
    assert (v["width"],v["height"],int(v["nb_read_frames"]))==(1280,720,900), v
    assert (a["profile"],int(a["sample_rate"]),a["channels"])==("LC",48000,2), a
    # Independent decoder confirms the exact output length, including encoder padding/priming.
    pcm = subprocess.check_output(["ffmpeg","-v","error","-i",str(out),"-map","0:a:0",
                                   "-c:a","pcm_s16le","-f","s16le","-"])
    assert len(pcm)%4==0
    expected_pcm=len(pcm)//4
    aac_frames=int(a["nb_read_frames"])
    assert aac_frames==int(a["nb_read_packets"]) and expected_pcm==aac_frames*1024, a
    assert 30*48000<=expected_pcm<31*48000, expected_pcm
    ts=out.read_bytes()
    nominal_seconds=len(ts)*8/1_000_000
    assert len(ts)%188==0 and 30<=nominal_seconds<31, len(ts)
    result=dict(video_frames=900,aac_frames=aac_frames,pcm_frames=expected_pcm,
                sha256=hashlib.sha256(ts).hexdigest(), bytes=len(ts),
                nominal_seconds=nominal_seconds,width=1280,height=720,
                sample_rate=48000,channels=2,muxrate=1000000)
    manifest.write_text(json.dumps(result,indent=2)+"\n")
    print("INDEPENDENT_REFERENCE",json.dumps(result,sort_keys=True),flush=True)

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--out",required=True,type=Path)
    p.add_argument("--manifest",required=True,type=Path)
    a=p.parse_args()
    generate(a.out,a.manifest)
if __name__=="__main__":main()
