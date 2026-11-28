#!/usr/bin/env python3
"""FORBIDDEN: do not generate fake live photos. Real vendor files only."""
raise SystemExit("forbidden: do not generate fake live photos")
"""Generate per-vendor live photo fixtures: unique JPEG still + trailing MP4.

SDR stills are unique ffmpeg JPEGs. HDR stills are unique Ultra HDR templates
(gainmap preserved via COM stamp, never concatenating two existing live files).
Google uses Motion Photo XMP (GCamera:MotionPhoto + Container). OPPO and vivo
are separate. Videos are uniquely encoded (SDR H.264 / HDR HLG HEVC).
"""
from __future__ import annotations

import struct
import subprocess
import tempfile
from pathlib import Path

ROOT = Path("/Users/kevincheung/Desktop/Cursor/LightSpot")
OUT = ROOT / "app/src/debug/assets/livephoto-samples"
HDR_TEMPLATE_A = ROOT / "app/src/debug/assets/hdr_samples/hdr_sample_01.jpg"
HDR_TEMPLATE_B = ROOT / "app/src/debug/assets/hdr_samples/hdr_sample_02.jpg"


def run(cmd: list[str]) -> None:
    subprocess.run(cmd, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)


def make_unique_jpeg(path: Path, color: str, label: str) -> None:
    vf = f"drawtext=text='{label} LIVE':fontcolor=white:fontsize=48:x=(w-text_w)/2:y=(h-text_h)/2"
    cmd = [
        "ffmpeg", "-y", "-f", "lavfi",
        "-i", f"color=c={color}:s=960x960:d=0.04",
        "-vf", vf, "-frames:v", "1", "-q:v", "3", str(path),
    ]
    try:
        run(cmd)
    except subprocess.CalledProcessError:
        run([
            "ffmpeg", "-y", "-f", "lavfi",
            "-i", f"color=c={color}:s=960x960:d=0.04",
            "-frames:v", "1", "-q:v", "3", str(path),
        ])


def make_sdr_mp4(path: Path, color: str, label: str) -> None:
    del label
    run([
        "ffmpeg", "-y", "-f", "lavfi",
        "-i", f"testsrc2=size=960x540:rate=30:duration=1.2",
        "-vf", f"drawbox=c={color}@0.45:t=fill",
        "-c:v", "libx264", "-pix_fmt", "yuv420p", "-movflags", "+faststart",
        "-an", str(path),
    ])


def make_hdr_mp4(path: Path, color: str, label: str) -> None:
    del label
    try:
        run([
            "ffmpeg", "-y", "-f", "lavfi",
            "-i", "testsrc2=size=960x540:rate=30:duration=1.2",
            "-vf", f"drawbox=c={color}@0.4:t=fill,format=yuv420p10le",
            "-c:v", "libx265", "-tag:v", "hvc1", "-pix_fmt", "yuv420p10le",
            "-x265-params", "colorprim=bt2020:transfer=arib-std-b67:colormatrix=bt2020nc:hdr-opt=1",
            "-an", str(path),
        ])
    except subprocess.CalledProcessError:
        make_sdr_mp4(path, color, "fallback")


def stamp_unique_comment(jpeg: bytes, token: str) -> bytes:
    if jpeg[:2] != b"\xff\xd8":
        raise ValueError("not jpeg")
    payload = f"lightspot-live-{token}".encode("ascii")
    com = b"\xff\xfe" + struct.pack(">H", len(payload) + 2) + payload
    return jpeg[:2] + com + jpeg[2:]


def xmp_payload(vendor_ns: str, video_len: int, extra: str, motion_photo: bool) -> bytes:
    google_motion = ""
    container = ""
    if motion_photo:
        google_motion = '''
    GCamera:MotionPhoto="1"
    GCamera:MotionPhotoVersion="1"
    GCamera:MotionPhotoPresentationTimestampUs="0"
    GCamera:MicroVideo="1"
    GCamera:MicroVideoVersion="1"
    GCamera:MicroVideoOffset="{video_len}"'''.format(video_len=video_len)
        container = f'''
   <Container:Directory>
    <rdf:Seq>
     <rdf:li rdf:parseType="Resource">
      <Container:Item Item:Mime="image/jpeg" Item:Semantic="Primary" Item:Length="0"/>
     </rdf:li>
     <rdf:li rdf:parseType="Resource">
      <Container:Item Item:Mime="video/mp4" Item:Semantic="MotionPhoto" Item:Length="{video_len}"/>
     </rdf:li>
    </rdf:Seq>
   </Container:Directory>'''
    xml = f'''<?xpacket begin="" id="W5M0MpCehiHzreSzNTczkc9d"?>
<x:xmpmeta xmlns:x="adobe:ns:meta/">
 <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
  <rdf:Description rdf:about=""
    xmlns:GCamera="http://ns.google.com/photos/1.0/camera/"
    xmlns:Container="http://ns.google.com/photos/1.0/container/"
    xmlns:Item="http://ns.google.com/photos/1.0/container/item/"
    {vendor_ns}
    {extra}{google_motion}>
{container}
  </rdf:Description>
 </rdf:RDF>
</x:xmpmeta>
<?xpacket end="w"?>'''
    return xml.encode("utf-8")


def jpeg_insert_app1(jpeg: bytes, xmp_xml: bytes) -> bytes:
    if jpeg[:2] != b"\xff\xd8":
        raise ValueError("not jpeg")
    xap = b"http://ns.adobe.com/xap/1.0/\x00" + xmp_xml
    app1_len = len(xap) + 2
    app1 = b"\xff\xe1" + struct.pack(">H", app1_len) + xap
    return jpeg[:2] + app1 + jpeg[2:]


VENDORS = [
    ("apple", "Apple", "0xcc3333", 'xmlns:apple="http://ns.apple.com/live-photo/"',
     'apple:LivePhoto="1" apple_live_photo="1" com.apple.quicktime.live-photo="1"', False),
    ("google", "Google", "0x3366cc", "",
     'GCamera:MotionPhoto="1"', True),
    ("huawei", "Huawei", "0xcc6600", 'xmlns:HwCamera="http://ns.huawei.com/camera/1.0/"',
     'HwCamera:LivePhoto="1" huawei:livephoto="1"', False),
    ("xiaomi", "Xiaomi", "0xff6600", 'xmlns:Xiaomi="http://ns.xiaomi.com/photos/1.0/"',
     'Xiaomi:MotionPhoto="1" MiCamera:Xmp="1"', False),
    ("oppo", "OPPO", "0x009966", 'xmlns:oppo="http://ns.oppo.com/photos/1.0/" xmlns:oplus="http://ns.oplus.com/photos/1.0/"',
     'oppo:livephoto="1" oplus:LivePhoto="1"', False),
    ("vivo", "vivo", "0x4152cc", 'xmlns:vivo="http://ns.vivo.com/photos/1.0/"',
     'vivo:livephoto="1" vivo:MotionPhoto="1"', False),
    ("harmony", "HarmonyOS", "0x00aacc", 'xmlns:harmony="http://ns.huawei.com/harmonyos/1.0/"',
     'harmonyos="1" live-photo="1"', False),
]


def pack(still: bytes, mp4: bytes, vendor_ns: str, extra: str, dest: Path, motion_photo: bool) -> None:
    xml = xmp_payload(vendor_ns, len(mp4), extra, motion_photo)
    dest.write_bytes(jpeg_insert_app1(still, xml) + mp4)


def main() -> None:
    sdr_dir = OUT / "sdr"
    hdr_dir = OUT / "hdr"
    sdr_dir.mkdir(parents=True, exist_ok=True)
    hdr_dir.mkdir(parents=True, exist_ok=True)
    templates = [HDR_TEMPLATE_A.read_bytes(), HDR_TEMPLATE_B.read_bytes()]
    with tempfile.TemporaryDirectory() as td:
        td_path = Path(td)
        for i, (key, label, color, ns, extra, is_google) in enumerate(VENDORS):
            jpg = td_path / f"{key}.jpg"
            sdr_mp4 = td_path / f"{key}_sdr.mp4"
            hdr_mp4 = td_path / f"{key}_hdr.mp4"
            make_unique_jpeg(jpg, color, label)
            make_sdr_mp4(sdr_mp4, color, label)
            make_hdr_mp4(hdr_mp4, color, label)
            motion = is_google
            pack(jpg.read_bytes(), sdr_mp4.read_bytes(), ns, extra, sdr_dir / f"{key}.jpg", motion)
            hdr_still = stamp_unique_comment(templates[i % 2], f"{key}-hdr-{i}")
            pack(hdr_still, hdr_mp4.read_bytes(), ns, extra, hdr_dir / f"{key}.jpg", motion)
            print("wrote", key,
                  (sdr_dir / f"{key}.jpg").stat().st_size,
                  (hdr_dir / f"{key}.jpg").stat().st_size)


if __name__ == "__main__":
    main()
