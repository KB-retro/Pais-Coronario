#!/usr/bin/env python3
"""APK genérica (launcher sin copyright) de Crow Country (Playbook 05).

A partir de la compilación split binary de Unity (APK + OBB) y de Crow Country_Data (PC):
  - crea el «molde»: las entradas de la OBB con texturas, audios y fuentes puestos a cero,
  - genera assets/cc/manifest.tsv con las instrucciones para reconstruir la OBB desde el .zip/carpeta PC,
  - comprueba bit a bit que la reconstrucción coincide con la OBB y calcula los CRC32 exactos,
  - empaqueta moldes y manifiesto en assets/cc/ de la APK genérica.

Uso: make_generic.py <input.apk> <input.obb> <output_generic.apk> <Crow Country_Data_dir>
"""
import gc
import hashlib
import io
import os
import re
import resource
import struct
import sys
import tempfile
import zipfile
import zlib
from collections import defaultdict

try:
    _soft, _hard = resource.getrlimit(resource.RLIMIT_NOFILE)
    resource.setrlimit(resource.RLIMIT_NOFILE, (min(65536, _hard), _hard))
except Exception:
    pass

import numpy as np
import UnityPy
from UnityPy.enums import TextureFormat

MIN_RUN = 64


def log(*a):
    print(*a, flush=True)


# ---------------------------------------------------------------- DXT (idéntico a CrowObbBuilder.java)
def decode_dxt(data, w, h, dxt5):
    bs = 16 if dxt5 else 8
    bw, bh = max(1, (w + 3) // 4), max(1, (h + 3) // 4)
    b = np.frombuffer(data, np.uint8, bw * bh * bs).reshape(bw * bh, bs)
    n = len(b)
    row_idx = np.arange(n)[:, None]
    out_a = None
    if dxt5:
        a0 = b[:, 0].astype(np.int32)
        a1 = b[:, 1].astype(np.int32)
        tab = np.empty((n, 8), np.uint8)
        tab[:, 0] = a0
        tab[:, 1] = a1
        big = a0 > a1
        for i in range(1, 7):
            v6 = ((7 - i) * a0 + i * a1) // 7
            if i < 5:
                v4 = ((5 - i) * a0 + i * a1) // 5
                tab[:, i + 1] = np.where(big, v6, v4)
            elif i == 5:
                tab[:, 6] = np.where(big, v6, 0)
            else:
                tab[:, 7] = np.where(big, v6, 255)
        bits = (
            b[:, 2].astype(np.uint64)
            | (b[:, 3].astype(np.uint64) << 8)
            | (b[:, 4].astype(np.uint64) << 16)
            | (b[:, 5].astype(np.uint64) << 24)
            | (b[:, 6].astype(np.uint64) << 32)
            | (b[:, 7].astype(np.uint64) << 40)
        )
        aidx = ((bits[:, None] >> (3 * np.arange(16, dtype=np.uint64))) & 7).astype(np.int32)
        out_a = tab[row_idx, aidx]
        cb = b[:, 8:16]
    else:
        cb = b
    c0 = cb[:, 0].astype(np.int32) | (cb[:, 1].astype(np.int32) << 8)
    c1 = cb[:, 2].astype(np.int32) | (cb[:, 3].astype(np.int32) << 8)

    r0 = ((c0 >> 11) & 31) * 255 // 31
    g0 = ((c0 >> 5) & 63) * 255 // 63
    b0 = (c0 & 31) * 255 // 31
    r1 = ((c1 >> 11) & 31) * 255 // 31
    g1 = ((c1 >> 5) & 63) * 255 // 63
    b1 = (c1 & 31) * 255 // 31

    four = (c0 > c1) | dxt5
    pal = np.empty((n, 4, 4), np.uint8)
    pal[:, 0, 0] = r0; pal[:, 0, 1] = g0; pal[:, 0, 2] = b0; pal[:, 0, 3] = 255
    pal[:, 1, 0] = r1; pal[:, 1, 1] = g1; pal[:, 1, 2] = b1; pal[:, 1, 3] = 255
    pal[:, 2, 0] = np.where(four, (2 * r0 + r1) // 3, (r0 + r1) // 2)
    pal[:, 2, 1] = np.where(four, (2 * g0 + g1) // 3, (g0 + g1) // 2)
    pal[:, 2, 2] = np.where(four, (2 * b0 + b1) // 3, (b0 + b1) // 2)
    pal[:, 2, 3] = 255
    pal[:, 3, 0] = np.where(four, (r0 + 2 * r1) // 3, 0)
    pal[:, 3, 1] = np.where(four, (g0 + 2 * g1) // 3, 0)
    pal[:, 3, 2] = np.where(four, (b0 + 2 * b1) // 3, 0)
    pal[:, 3, 3] = np.where(four, 255, 0)

    idx = (
        cb[:, 4].astype(np.uint32)
        | (cb[:, 5].astype(np.uint32) << 8)
        | (cb[:, 6].astype(np.uint32) << 16)
        | (cb[:, 7].astype(np.uint32) << 24)
    )
    ci = ((idx[:, None] >> (2 * np.arange(16, dtype=np.uint32))) & 3).astype(np.int32)
    px = pal[row_idx, ci]
    if dxt5:
        px[:, :, 3] = out_a
    img = px.reshape(bh, bw, 4, 4, 4).transpose(0, 2, 1, 3, 4).reshape(bh * 4, bw * 4, 4)
    return img[:h, :w].tobytes()


BPP = {
    "RGBA32": 4,
    "ARGB32": 4,
    "BGRA32": 4,
    "ARGB4444": 2,
    "RGBA4444": 2,
    "RGB565": 2,
    "RGB24": 3,
    "Alpha8": 1,
    "R8": 1,
}


def level_size(fmt, w, h):
    if fmt in ("DXT1", "DXT5"):
        return max(1, (w + 3) // 4) * max(1, (h + 3) // 4) * (8 if fmt == "DXT1" else 16)
    return w * h * BPP[fmt]


def levels(fmt, w, h, mips):
    out, off = [], 0
    for i in range(mips):
        lw, lh = max(1, w >> i), max(1, h >> i)
        s = level_size(fmt, lw, lh)
        out.append((off, s, lw, lh))
        off += s
    return out, off


def tex_info(o):
    t = o.read()
    sd = getattr(t, "m_StreamData", None)
    fmt = TextureFormat(t.m_TextureFormat).name
    mips = getattr(t, "m_MipCount", None) or (1 if not getattr(t, "m_MipMap", False) else None)
    return t, fmt, mips, sd


def find_in_raw(o, blob):
    raw = o.get_raw_data()
    pos = raw.rfind(blob)
    if pos < 0:
        raise RuntimeError("No se encuentran los datos dentro del objeto %s" % o.path_id)
    return o.byte_start + pos


class Loc:
    def __init__(self, f, off, size):
        self.f, self.off, self.size = f, off, size


def texture_loc(o, t, sd):
    if sd is not None and sd.size:
        return Loc(os.path.basename(sd.path), sd.offset, sd.size)
    data = bytes(t.image_data)
    return Loc(os.path.basename(o.assets_file.name), find_in_raw(o, data), len(data))


def unpack_unityfs_nodes(bundle_path):
    """Unpack raw UnityFS nodes (exact bytes, matching CrowObbBuilder.unpackUnityFs)."""
    from UnityPy.streams import EndianBinaryReader
    from UnityPy.helpers import CompressionHelper

    with open(bundle_path, "rb") as fh:
        data = fh.read()
    r = EndianBinaryReader(data)
    sig = r.read_string_to_null()
    if sig != "UnityFS":
        raise RuntimeError(f"Bundle no soportado ({sig}): {bundle_path}")
    _ver = r.read_u_int()
    _vp = r.read_string_to_null()
    _vr = r.read_string_to_null()
    _size = r.read_long()
    csize = r.read_u_int()
    usize = r.read_u_int()
    flags = r.read_u_int()
    if flags & 0x200:
        r.align_stream(16)
    if flags & 0x80:
        end_pos = len(data) - csize
        bi_raw = data[end_pos:end_pos + csize]
        data_start = r.Position
    else:
        bi_raw = r.read_bytes(csize)
        if flags & 0x200:
            r.align_stream(16)
        data_start = r.Position
    bi_comp = flags & 0x3F
    if bi_comp == 0:
        bi = bi_raw
    elif bi_comp in (2, 3):
        bi = CompressionHelper.decompress_lz4(bi_raw, usize)
    else:
        raise RuntimeError(f"Compresión blocksInfo no soportada ({bi_comp}) en {bundle_path}")

    br = EndianBinaryReader(bi)
    br.read_bytes(16)  # uncompressedDataHash
    bcount = br.read_int()
    blocks = [(br.read_u_int(), br.read_u_int(), br.read_u_short()) for _ in range(bcount)]
    ncount = br.read_int()
    nodes = [(br.read_long(), br.read_long(), br.read_u_int(), br.read_string_to_null()) for _ in range(ncount)]

    r.Position = data_start
    raw_all = bytearray()
    for us, cs, fl in blocks:
        comp = fl & 0x3F
        chunk = r.read_bytes(cs)
        if comp == 0:
            raw_all += chunk
        elif comp in (2, 3):
            raw_all += CompressionHelper.decompress_lz4(chunk, us)
        else:
            raise RuntimeError(f"Compresión bloque no soportada ({comp}) en {bundle_path}")

    out = {}
    for off, sz, _nf, path in nodes:
        out[os.path.basename(path)] = bytes(raw_all[off:off + sz])
    return out


class Copy:
    def __init__(self, data):
        self.data = data
        self._bundle_cabs = {}

    def _get_bundle_cab(self, bundle_rel, cab_name):
        bkey = bundle_rel.replace("\\", "/")
        if bkey not in self._bundle_cabs:
            bpath = os.path.join(self.data, bkey)
            self._bundle_cabs[bkey] = unpack_unityfs_nodes(bpath)
        cabs = self._bundle_cabs[bkey]
        if cab_name in cabs:
            return cabs[cab_name]
        cl = cab_name.lower()
        for k, v in cabs.items():
            if k.lower() == cl:
                return v
        raise RuntimeError(f"CAB no encontrado en {bkey}: {cab_name}")

    def size(self, name):
        real = name.split("!", 1)[0].replace("\\", "/")
        return os.path.getsize(os.path.join(self.data, real))

    def read(self, name, off, size):
        if "!" in name:
            bundle_rel, cab_name = name.split("!", 1)
            cab = self._get_bundle_cab(bundle_rel, cab_name)
            return cab[off:off + size]
        with open(os.path.join(self.data, name.replace("\\", "/")), "rb") as fh:
            fh.seek(off)
            return fh.read(size)


def _index_env_objects(env, tex, tex_lower, aud, fonts, vids, source_prefix=None, allowed_top=None):
    for o in env.objects:
        if o.assets_file is None:
            continue
        af_name = os.path.basename(o.assets_file.name)
        if allowed_top is not None:
            if af_name not in allowed_top:
                continue
        tn = o.type.name
        if tn == "Texture2D":
            t, fmt, mips, sd = tex_info(o)
            if t.m_Width == 0:
                continue
            if source_prefix is None:
                loc = texture_loc(o, t, sd)
            elif sd is not None and sd.size:
                loc = Loc(f"{source_prefix}!{os.path.basename(sd.path)}", sd.offset, sd.size)
            else:
                data = bytes(t.image_data)
                loc = Loc(f"{source_prefix}!{af_name}", find_in_raw(o, data), len(data))
            mips = mips or 1
            _, total = levels(fmt, t.m_Width, t.m_Height, mips) if fmt in BPP or fmt in ("DXT1", "DXT5") else ([], -1)
            if total != loc.size:
                log("  aviso: tamaño inesperado en", t.m_Name, fmt, total, loc.size)
            try:
                img = np.array(t.image.convert("RGBA"))
            except Exception:
                img = None
            rec = dict(name=t.m_Name, w=t.m_Width, h=t.m_Height, fmt=fmt, mips=mips, loc=loc, img=img)
            tex[t.m_Name].append(rec)
            tex_lower[t.m_Name.lower()].append(rec)
        elif tn == "AudioClip":
            a = o.read()
            r = a.m_Resource
            src_name = os.path.basename(r.m_Source)
            if source_prefix is not None:
                src_name = f"{source_prefix}!{src_name}"
            aud[a.m_Name].append(dict(
                name=a.m_Name,
                loc=Loc(src_name, r.m_Offset, r.m_Size),
                fmt=a.m_CompressionFormat,
                freq=a.m_Frequency,
                ch=a.m_Channels,
                bits=a.m_BitsPerSample,
                length=a.m_Length,
            ))
        elif tn == "Font":
            f = o.read()
            fd = bytes(bytearray(f.m_FontData)) if f.m_FontData else b""
            if len(fd) > 1024:
                src_name = af_name if source_prefix is None else f"{source_prefix}!{af_name}"
                fonts[hashlib.sha1(fd).hexdigest()] = Loc(src_name, find_in_raw(o, fd), len(fd))
        elif tn == "VideoClip":
            v = o.read()
            r = v.m_ExternalResources
            if r is not None and r.m_Size > 0:
                src_name = os.path.basename(r.m_Source)
                if source_prefix is not None:
                    src_name = f"{source_prefix}!{src_name}"
                vids[v.m_Name].append(dict(
                    name=v.m_Name,
                    loc=Loc(src_name, r.m_Offset, r.m_Size),
                ))


def index_copy(copy):
    data = copy.data
    log("Leyendo la copia:", data)
    tex, tex_lower, aud, fonts, vids = defaultdict(list), defaultdict(list), defaultdict(list), {}, defaultdict(list)
    env = UnityPy.load(data)
    top = {n for n in os.listdir(data) if os.path.isfile(os.path.join(data, n))}
    _index_env_objects(env, tex, tex_lower, aud, fonts, vids, source_prefix=None, allowed_top=top)

    # Index Addressables bundles (StreamingAssets/aa/StandaloneWindows64/*.bundle)
    # using raw unpacked UnityFS nodes so byte offsets match CrowObbBuilder.unpackUnityFs bit-for-bit.
    aa_dir = os.path.join(data, "StreamingAssets", "aa", "StandaloneWindows64")
    if os.path.isdir(aa_dir):
        for fname in sorted(os.listdir(aa_dir)):
            if not fname.endswith(".bundle"):
                continue
            bpath = os.path.join(aa_dir, fname)
            if not os.path.isfile(bpath):
                continue
            brel = os.path.relpath(bpath, data).replace("\\", "/")
            log("  Leyendo bundle Addressables:", brel)
            cabs = unpack_unityfs_nodes(bpath)
            copy._bundle_cabs[brel] = cabs
            benv = UnityPy.Environment()
            for cname, cbytes in cabs.items():
                if cname.endswith(".resS") or cname.endswith(".resource"):
                    benv.cabs[cname] = io.BytesIO(cbytes)
            for cname, cbytes in cabs.items():
                if cname.endswith(".resS") or cname.endswith(".resource"):
                    continue
                try:
                    benv.load_file(io.BytesIO(cbytes), name=cname)
                except Exception:
                    pass
            _index_env_objects(benv, tex, tex_lower, aud, fonts, vids, source_prefix=brel, allowed_top=None)

    log("  texturas %d, audios %d, fuentes %d, vídeos %d" % (
        sum(map(len, tex.values())), sum(map(len, aud.values())), len(fonts), sum(map(len, vids.values()))
    ))
    return tex, tex_lower, aud, fonts, vids


class Gen:
    def __init__(self, obb, copy):
        self.copy = copy
        self.zobb = zipfile.ZipFile(obb)
        self.entries = [
            i for i in self.zobb.infolist()
            if not i.is_dir() and not i.filename.lower().endswith((".bank", ".mp4", ".avi"))
        ]
        self.chunks = defaultdict(list)
        for e in self.entries:
            m = re.match(r"(.*)\.split(\d+)$", e.filename)
            if m:
                self.chunks[m.group(1)].append((int(m.group(2)), e.filename))
            else:
                self.chunks[e.filename].append((0, e.filename))
        self.molde = {}
        for lg, lst in self.chunks.items():
            lst.sort()
            self.molde[lg] = bytearray(b"".join(self.zobb.read(n) for _, n in lst))
        self.res_cabs = {}
        for lg, data in self.molde.items():
            base = os.path.basename(lg)
            if base.endswith(".resS") or base.endswith(".resource"):
                self.res_cabs[base] = bytes(data)
        self.by_base = {}
        for lg in self.chunks:
            self.by_base.setdefault(os.path.basename(lg), lg)
        self.cmds = defaultdict(list)
        self.srcs = {}
        self.report = defaultdict(int)
        self.port_items = []

    def src(self, name):
        real = name.split("!", 1)[0].replace("\\", "/")
        if real not in self.srcs:
            self.srcs[real] = self.copy.size(real)
        return name

    def entry(self, base):
        e = self.by_base.get(base)
        if e is None:
            raise RuntimeError("No está en la OBB: " + base)
        return e

    def fill(self, entry, dst, length, src, srcoff, srclen, mode, w=0, h=0):
        self.molde[entry][dst:dst + length] = bytes(length)
        self.cmds[entry].append((dst, length, self.src(src), srcoff, srclen, mode, w, h))

    def load_obb_env(self):
        if hasattr(self, "_obb_env"):
            return self._obb_env
        env = UnityPy.Environment()
        for rname, rbytes in self.res_cabs.items():
            env.cabs[rname] = io.BytesIO(rbytes)
        for lg in sorted(self.chunks):
            if not lg.startswith("assets/bin/Data/"):
                continue
            rel = lg[len("assets/bin/Data/"):]
            if rel.endswith(".resS") or rel.endswith(".resource") or "/" in rel:
                continue
            try:
                env.load_file(io.BytesIO(bytes(self.molde[lg])), name=lg)
            except Exception:
                pass
        self._obb_env = env
        return env

    def iter_objects(self, typename):
        env = self.load_obb_env()
        for o in env.objects:
            if o.type.name == typename and o.assets_file is not None:
                lg = o.assets_file.name
                if lg not in self.molde:
                    lg = self.by_base.get(os.path.basename(lg))
                if lg and lg in self.molde:
                    yield lg, o

    def textures(self, stex, stex_lower):
        for lg, o in self.iter_objects("Texture2D"):
            t, fmt, mips, sd = tex_info(o)
            if t.m_Width == 0:
                continue
            mips = mips or 1
            clean = re.sub(r"(?:_\d+|_lc|__casefix\d+)$", "", t.m_Name)
            cands = [
                c for c in (
                    stex.get(t.m_Name)
                    or stex.get(clean)
                    or stex_lower.get(t.m_Name.lower())
                    or stex_lower.get(clean.lower(), [])
                )
                if c["w"] == t.m_Width and c["h"] == t.m_Height
            ]
            if not cands:
                self.port_items.append("textura %s (%dx%d %s)" % (t.m_Name, t.m_Width, t.m_Height, fmt))
                continue
            try:
                img = np.array(t.image.convert("RGBA"))
            except Exception:
                img = None
            best, bestd = None, None
            for s in cands:
                if img is None or s["img"] is None:
                    d = 1e9
                else:
                    vis = (img[..., 3] > 0) | (s["img"][..., 3] > 0)
                    d = float((np.abs(img.astype(int) - s["img"].astype(int)).max(-1) * vis).mean())
                if bestd is None or d < bestd:
                    best, bestd = s, d
            s = best
            loc = texture_loc(o, t, sd)
            entry = self.entry(loc.f) if sd is not None and sd.size else lg
            lv_o, tot_o = levels(fmt, t.m_Width, t.m_Height, mips) if fmt in BPP or fmt in ("DXT1", "DXT5") else ([], -1)
            if tot_o != loc.size:
                self.port_items.append("textura %s (fmt %s %d/%d)" % (t.m_Name, fmt, tot_o, loc.size))
                continue
            if s["mips"] != mips:
                self.port_items.append("textura %s (mipmaps %d/%d)" % (t.m_Name, s["mips"], mips))
                continue
            if s["fmt"] not in BPP and s["fmt"] not in ("DXT1", "DXT5"):
                self.port_items.append("textura %s (%s/%s)" % (t.m_Name, s["fmt"], fmt))
                continue
            lv_s, _ = levels(s["fmt"], s["w"], s["h"], s["mips"])
            dxt = s["fmt"] in ("DXT1", "DXT5")
            if dxt:
                if fmt != "RGBA32":
                    self.port_items.append("textura %s (DXT/%s)" % (t.m_Name, fmt))
                    continue
                mode = "dxt5" if s["fmt"] == "DXT5" else "dxt1"
                for (oo, osz, lw, lh), (so, ssz, _, _) in zip(lv_o, lv_s):
                    self.fill(entry, loc.off + oo, osz, s["loc"].f, s["loc"].off + so, ssz, mode, lw, lh)
                self.report["texturas DXT"] += 1
                continue
            if s["fmt"] != fmt:
                self.port_items.append("textura %s (%s/%s)" % (t.m_Name, s["fmt"], fmt))
                continue
            if bestd == 0:
                self.fill(entry, loc.off, loc.size, s["loc"].f, s["loc"].off, loc.size, "copy")
                self.report["texturas idénticas"] += 1
                continue
            o0, sz0 = lv_o[0][0], lv_o[0][1]
            ob = np.frombuffer(bytes(self.molde[entry][loc.off + o0: loc.off + o0 + sz0]), np.uint8)
            sb = np.frombuffer(self.copy.read(s["loc"].f, s["loc"].off, sz0), np.uint8)
            eq = ob == sb
            if fmt == "RGBA32":
                op, sp = ob.reshape(-1, 4), sb.reshape(-1, 4)
                peq = (op == sp).all(1) | ((op[:, 3] == 0) & (sp[:, 3] == 0))
                eq = np.repeat(peq, 4)
            n = len(eq)
            change = np.flatnonzero(np.diff(eq.astype(np.int8))) + 1
            bounds = np.concatenate([[0], change, [n]])
            for a, b in zip(bounds[:-1], bounds[1:]):
                if eq[a] and b - a >= MIN_RUN:
                    self.fill(entry, loc.off + o0 + a, b - a, s["loc"].f, s["loc"].off + a, b - a, "copy")
            for (oo, osz, _, _), (so, ssz, _, _) in list(zip(lv_o, lv_s))[1:]:
                self.fill(entry, loc.off + oo, osz, s["loc"].f, s["loc"].off + so, osz, "copy")
            self.report["texturas parcheadas"] += 1

    def audio(self, saud, svids):
        clips = defaultdict(list)
        for lg, o in self.iter_objects("AudioClip"):
            a = o.read()
            r = a.m_Resource
            cands = saud.get(a.m_Name) or saud.get(re.sub(r"_\d+$", "", a.m_Name), [])
            s = None
            if cands:
                s = min(cands, key=lambda c: (abs(c["length"] - a.m_Length), c["ch"] != a.m_Channels))
            if s is None:
                self.port_items.append("audio " + a.m_Name)
            clips[os.path.basename(r.m_Source)].append(("audio", r.m_Offset, r.m_Size, lg, o, a, s))
        for lg, o in self.iter_objects("VideoClip"):
            v = o.read()
            r = v.m_ExternalResources
            if r is None or r.m_Size == 0 or not r.m_Source:
                continue
            cands = svids.get(v.m_Name) or svids.get(re.sub(r"_\d+$", "", v.m_Name), [])
            s = cands[0] if cands else None
            if s is None:
                self.port_items.append("video " + v.m_Name)
            clips[os.path.basename(r.m_Source)].append(("video", r.m_Offset, r.m_Size, lg, o, v, s))
        for res, lst in clips.items():
            entry = self.entry(res)
            old = bytes(self.molde[entry])
            new = bytearray()
            pending = []
            for kind, off, size, lg, o, obj, s in sorted(lst, key=lambda x: x[1]):
                while len(new) % 32:
                    new.append(0)
                pos = len(new)
                if s is None:
                    new += old[off:off + size]
                    nsize = size
                else:
                    nsize = s["loc"].size
                    new += bytes(nsize)
                    pending.append((pos, nsize, s))
                    self.report["videos" if kind == "video" else "audios"] += 1
                if kind == "audio":
                    self.patch_clip(lg, o, obj, pos, nsize, s)
                else:
                    self.patch_video(lg, o, obj, pos, nsize)
            self.molde[entry] = new
            for pos, nsize, s in pending:
                self.cmds[entry].append((pos, nsize, self.src(s["loc"].f), s["loc"].off, nsize, "copy", 0, 0))

    def patch_video(self, entry, o, v, offset, size):
        buf = self.molde[entry]
        r = v.m_ExternalResources
        raw = bytes(buf[o.byte_start:o.byte_start + o.byte_size])
        src_bytes = r.m_Source.encode("utf-8")
        src_idx = raw.find(src_bytes)
        if src_idx < 0:
            raise RuntimeError("No se encontró m_Source en VideoClip %s" % v.m_Name)
        search_from = src_idx + len(src_bytes)
        needle = struct.pack("<QQ", r.m_Offset, r.m_Size)
        pos = raw.find(needle, search_from)
        if pos < 0:
            raise RuntimeError("No se encontró StreamedResource (off=%d, size=%d) en VideoClip %s" % (r.m_Offset, r.m_Size, v.m_Name))
        if raw.find(needle, pos + 1) >= 0:
            raise RuntimeError("Coincidencia ambigua de StreamedResource en VideoClip %s" % v.m_Name)
        struct.pack_into("<QQ", buf, o.byte_start + pos, offset, size)

    def patch_clip(self, entry, o, a, offset, size, s):
        buf = self.molde[entry]
        end = o.byte_start + o.byte_size
        tail = struct.unpack_from("<QQi", buf, end - 20)
        r = a.m_Resource
        if tail != (r.m_Offset, r.m_Size, a.m_CompressionFormat):
            raise RuntimeError("Estructura de AudioClip inesperada en %s: %r" % (a.m_Name, tail))
        fmt = a.m_CompressionFormat if s is None else s["fmt"]
        struct.pack_into("<QQi", buf, end - 20, offset, size, fmt)
        if s is not None:
            nlen = struct.unpack_from("<i", buf, o.byte_start)[0]
            p = o.byte_start + 4 + ((nlen + 3) & ~3) + 4
            cur = struct.unpack_from("<iiif", buf, p)
            if cur[0] != a.m_Channels or cur[1] != a.m_Frequency or cur[2] != a.m_BitsPerSample:
                raise RuntimeError("Campos de AudioClip inesperados en %s: %r" % (a.m_Name, cur))
            struct.pack_into("<iiif", buf, p, s["ch"], s["freq"], s["bits"], s["length"])

    def fonts(self, sfonts):
        for lg, o in self.iter_objects("Font"):
            f = o.read()
            data = bytes(bytearray(f.m_FontData)) if f.m_FontData else b""
            if len(data) <= 1024:
                continue
            s = sfonts.get(hashlib.sha1(data).hexdigest())
            if s is None:
                self.port_items.append("fuente %s (%d bytes)" % (f.m_Name, len(data)))
                continue
            pos = find_in_raw(o, data)
            self.fill(lg, pos, len(data), s.f, s.off, len(data), "copy")
            self.report["fuentes"] += 1

    def locate(self, entry):
        if not hasattr(self, "_loc_map"):
            lm = {}
            for lg, lst in self.chunks.items():
                pos = 0
                for _, n in lst:
                    size = self.zobb.getinfo(n).file_size
                    lm[n] = (lg, pos, size)
                    pos += size
            self._loc_map = lm
        return self._loc_map[entry]

    def rebuild(self, entry):
        out = bytearray(self.molde[entry])
        for dst, ln, src, so, sl, mode, w, h in self.cmds[entry]:
            raw = self.copy.read(src, so, sl)
            data = raw if mode == "copy" else decode_dxt(raw, w, h, mode == "dxt5")
            if len(data) != ln:
                raise RuntimeError("Longitud distinta en %s" % entry)
            out[dst:dst + ln] = data
        return bytes(out)

    def write(self):
        if hasattr(self, "_obb_env"):
            del self._obb_env
        if hasattr(self, "res_cabs"):
            self.res_cabs.clear()
        gc.collect()
        for lg in self.chunks:
            self.cmds[lg].sort()
            last = 0
            for c in self.cmds[lg]:
                if c[0] < last:
                    raise RuntimeError("Órdenes solapadas en " + lg)
                last = c[0] + c[1]
        body = []
        for name in sorted(self.srcs):
            body.append("S\t%s\t%d" % (name, self.srcs[name]))
        moldes = {}
        by_lg = defaultdict(list)
        for e in self.entries:
            lg, start, size = self.locate(e.filename)
            by_lg[lg].append((e, start, size))
        total_ok = 0
        for lg, elist in by_lg.items():
            rebuilt_lg = self.rebuild(lg) if self.cmds[lg] else bytes(self.molde[lg])
            cmds_lg = self.cmds[lg]
            is_single = len(self.chunks[lg]) == 1
            for e, start, size in elist:
                data = rebuilt_lg if is_single else rebuilt_lg[start:start + size]
                if len(data) != e.file_size and not is_single:
                    raise RuntimeError("Trozo con tamaño distinto: " + e.filename)
                crc = zlib.crc32(data) & 0xFFFFFFFF
                same = (crc == e.CRC) if not cmds_lg else (data == self.zobb.read(e))
                total_ok += same
                mdata = bytes(self.molde[lg][start:start + len(data)])
                mname = hashlib.sha1(mdata).hexdigest()[:16]
                moldes[mname] = mdata
                body.append("F\t%s\t%d\t%08x\t%s" % (e.filename, len(data), crc, mname))
                if cmds_lg:
                    end_pos = start + len(data)
                    for c in cmds_lg:
                        if c[0] >= end_pos:
                            break
                        a, b = max(c[0], start), min(c[0] + c[1], end_pos)
                        if a >= b:
                            continue
                        skip = 0
                        if (a, b) != (c[0], c[0] + c[1]):
                            d = a - c[0]
                            if c[5] == "copy":
                                c2 = (a - start, b - a, c[2], c[3] + d, b - a, "copy", 0, 0)
                            else:
                                c2 = (a - start, b - a) + c[2:]
                                skip = d
                        else:
                            c2 = (c[0] - start,) + c[1:]
                        line = "C\t%d\t%d\t%s\t%d\t%d\t%s\t%d\t%d" % c2
                        if skip:
                            line += "\t%d" % skip
                        body.append(line)
        log("Entradas idénticas a la compilación original: %d de %d" % (total_ok, len(self.entries)))
        mid = hashlib.sha1("\n".join(body).encode()).hexdigest()[:12]
        manifest = "# Manifiesto APK genérica Crow Country (scripts/make_generic.py)\nV\t%s\n" % mid + "\n".join(body) + "\n"
        log("Manifiesto %s: %d órdenes, %d fuentes" % (mid, sum(len(v) for v in self.cmds.values()), len(self.srcs)))
        return manifest, moldes


def check_apk_clean(apk):
    d = tempfile.mkdtemp(prefix="apk_")
    repo_root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    raw_dir = os.path.join(repo_root, "launcher", "res", "raw")
    allowed_raw_hashes = set()
    if os.path.isdir(raw_dir):
        for fname in os.listdir(raw_dir):
            if fname.lower().endswith(".mp4"):
                with open(os.path.join(raw_dir, fname), "rb") as rf:
                    allowed_raw_hashes.add(hashlib.sha256(rf.read()).hexdigest())

    with zipfile.ZipFile(apk) as z:
        all_names = z.namelist()
        bad_media = []
        for n in all_names:
            nl = n.lower()
            if not nl.endswith((".bank", ".mp4", ".avi")):
                continue
            if n.startswith("res/") and nl.endswith(".mp4") and allowed_raw_hashes:
                digest = hashlib.sha256(z.read(n)).hexdigest()
                if digest in allowed_raw_hashes:
                    log("Vídeo propio del lanzador verificado en APK:", n)
                    continue
            bad_media.append(n)
        if bad_media:
            raise RuntimeError("ERROR: la APK base contiene medios con copyright: %r" % bad_media)
        names = [n for n in all_names if n.startswith("assets/bin/Data/") and "/Managed/" not in n]
        for n in names:
            z.extract(n, d)
    env = UnityPy.load(os.path.join(d, "assets/bin/Data"))
    found = []
    for o in env.objects:
        if o.type.name in ("Texture2D", "AudioClip", "Font"):
            try:
                found.append("%s %s" % (o.type.name, o.read().m_Name))
            except Exception:
                found.append(o.type.name)
    log("Texturas/audio/fuentes dentro de la APK base:", found or "ninguna")
    return found


def main():
    if len(sys.argv) != 5:
        print(f"Uso: {sys.argv[0]} <input.apk> <input.obb> <output_generic.apk> <Crow Country_Data_dir>")
        sys.exit(1)

    apk, obb, out, data_dir = sys.argv[1:5]
    check_apk_clean(apk)
    copy = Copy(data_dir)
    stex, stex_lower, saud, sfonts, svids = index_copy(copy)
    g = Gen(obb, copy)
    log("Texturas…")
    g.textures(stex, stex_lower)
    log("Audio y vídeos…")
    g.audio(saud, svids)
    log("Fuentes…")
    g.fonts(sfonts)
    log("Resumen:", dict(g.report))
    stex.clear()
    stex_lower.clear()
    manifest, moldes = g.write()

    with zipfile.ZipFile(apk) as zi, zipfile.ZipFile(out, "w") as zo:
        for it in zi.infolist():
            if it.filename.startswith("META-INF/"):
                continue
            zo.writestr(it, zi.read(it), compress_type=it.compress_type)
        zo.writestr("assets/cc/manifest.tsv", manifest, compress_type=zipfile.ZIP_DEFLATED)
        for mname, mdata in moldes.items():
            zo.writestr("assets/cc/molde/" + mname, mdata, compress_type=zipfile.ZIP_DEFLATED)
    log("APK genérica escrita en:", out)


if __name__ == "__main__":
    main()
