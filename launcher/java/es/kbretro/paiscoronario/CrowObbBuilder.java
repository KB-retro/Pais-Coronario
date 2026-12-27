package es.kbretro.paiscoronario;

import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.CRC32;

/** Genera la OBB de la APK genérica de Crow Country a partir del molde, el manifiesto y los
 *  archivos originales de la copia legal de PC (Steam). Sin dependencias de Android para
 *  poder verificarse en PC con java -Xmx64m (Playbook 05). */
public final class CrowObbBuilder {
    public interface Io {
        InputStream molde(String name) throws IOException;
        FileChannel source(String name) throws IOException;
        long base(String name) throws IOException;
        void progress(long done, long total);
    }

    public static final class Src {
        public String name;
        public long size;
        public long crc;
    }

    static final class Cmd {
        long dst, len;
        String src;
        long srcOff, srcLen;
        String mode;
        int w, h;
        long skip;
    }

    static final class Entry {
        String name;
        long size;
        long crc;
        String molde;
        final List<Cmd> cmds = new ArrayList<>();
    }

    private final Io mIo;
    public String mId = "";
    public final List<Src> mSrcs = new ArrayList<>();
    public final List<Src> mBanks = new ArrayList<>();
    final List<Entry> mEntries = new ArrayList<>();

    private long mDone, mTotal, mLastShown;
    private CRC32 mCrc;
    private OutputStream mOut;
    private long mPos;

    public CrowObbBuilder(Io io) {
        mIo = io;
    }

    public boolean parse(InputStream in) {
        mSrcs.clear();
        mBanks.clear();
        mEntries.clear();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            Entry cur = null;
            String line;
            while ((line = r.readLine()) != null) {
                if (line.length() == 0 || line.charAt(0) == '#') continue;
                String[] p = line.split("\t");
                switch (p[0]) {
                    case "V":
                        if (p.length > 1) mId = p[1];
                        break;
                    case "S":
                        if (p.length > 2) {
                            Src s = new Src();
                            s.name = p[1];
                            s.size = Long.parseLong(p[2]);
                            mSrcs.add(s);
                        }
                        break;
                    case "B":
                        if (p.length > 3) {
                            Src s = new Src();
                            s.name = p[1];
                            s.size = Long.parseLong(p[2]);
                            s.crc = Long.parseLong(p[3], 16);
                            mBanks.add(s);
                        }
                        break;
                    case "F":
                        if (p.length > 4) {
                            cur = new Entry();
                            cur.name = p[1];
                            cur.size = Long.parseLong(p[2]);
                            cur.crc = Long.parseLong(p[3], 16);
                            cur.molde = p[4];
                            mEntries.add(cur);
                        }
                        break;
                    case "C":
                        if (cur != null && p.length > 8) {
                            Cmd c = new Cmd();
                            c.dst = Long.parseLong(p[1]);
                            c.len = Long.parseLong(p[2]);
                            c.src = p[3];
                            c.srcOff = Long.parseLong(p[4]);
                            c.srcLen = Long.parseLong(p[5]);
                            c.mode = p[6];
                            c.w = Integer.parseInt(p[7]);
                            c.h = Integer.parseInt(p[8]);
                            c.skip = p.length > 9 ? Long.parseLong(p[9]) : 0;
                            cur.cmds.add(c);
                        }
                        break;
                    default:
                        break;
                }
            }
            return !mEntries.isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    private void readFully(String name, long off, byte[] buf, int len) throws IOException {
        FileChannel ch = mIo.source(name);
        ByteBuffer bb = ByteBuffer.wrap(buf, 0, len);
        long pos = mIo.base(name) + off;
        while (bb.hasRemaining()) {
            int n = ch.read(bb, pos);
            if (n < 0) throw new IOException("EOF inesperado en " + name);
            pos += n;
        }
    }

    private static int headerLen(Entry e) {
        return 30 + e.name.getBytes(StandardCharsets.UTF_8).length;
    }

    public long zipSize() {
        long pos = 0, cd = 0;
        for (Entry e : mEntries) {
            long h = headerLen(e);
            long pad = (16 - ((pos + h + 4) % 16)) % 16;
            pos += h + 4 + pad + e.size;
            cd += 46 + e.name.getBytes(StandardCharsets.UTF_8).length;
        }
        return pos + cd + 22;
    }

    private void out(byte[] b, int off, int len) throws IOException {
        mOut.write(b, off, len);
        mCrc.update(b, off, len);
        mPos += len;
        mDone += len;
        if (mDone - mLastShown > (4L << 20)) {
            mLastShown = mDone;
            mIo.progress(mDone, mTotal);
        }
    }

    private static void le16(OutputStream o, int v) throws IOException {
        o.write(v & 255);
        o.write((v >> 8) & 255);
    }

    private static void le32(OutputStream o, long v) throws IOException {
        le16(o, (int) (v & 0xFFFF));
        le16(o, (int) ((v >> 16) & 0xFFFF));
    }

    private void copyMolde(InputStream molde, long count, byte[] buf) throws IOException {
        if (count <= 0) return;
        if (molde == null) throw new IOException("Molde ausente para copia de " + count + " bytes");
        long left = count;
        while (left > 0) {
            int want = (int) Math.min(buf.length, left);
            int n = molde.read(buf, 0, want);
            if (n < 0) throw new IOException("EOF inesperado en molde");
            out(buf, 0, n);
            left -= n;
        }
    }

    private static void skipMolde(InputStream molde, long count, byte[] buf) throws IOException {
        if (molde == null || count <= 0) return;
        long left = count;
        while (left > 0) {
            long s = molde.skip(left);
            if (s > 0) {
                left -= s;
            } else {
                int n = molde.read(buf, 0, (int) Math.min(buf.length, left));
                if (n < 0) throw new IOException("EOF inesperado saltando molde");
                left -= n;
            }
        }
    }

    private void writeCmd(Cmd c, byte[] buf) throws IOException {
        if ("copy".equals(c.mode)) {
            long off = c.srcOff;
            long left = c.len;
            while (left > 0) {
                int n = (int) Math.min(buf.length, left);
                readFully(c.src, off, buf, n);
                out(buf, 0, n);
                off += n;
                left -= n;
            }
        } else if ("dxt1".equals(c.mode) || "dxt5".equals(c.mode)) {
            boolean five = "dxt5".equals(c.mode);
            int bs = five ? 16 : 8;
            int bw = Math.max(1, (c.w + 3) / 4);
            int bh = Math.max(1, (c.h + 3) / 4);
            byte[] src = new byte[bw * bs];
            byte[] row = new byte[c.w * 4 * 4];
            int[] px = new int[16];
            long rowBytes = (long) c.w * 4L;
            int first = (int) (c.skip / (rowBytes * 4L));
            long pos = (long) first * rowBytes * 4L;
            long end = c.skip + c.len;
            long off = c.srcOff + (long) first * src.length;
            for (int by = first; by < bh && pos < end; by++) {
                readFully(c.src, off, src, src.length);
                off += src.length;
                for (int bx = 0; bx < bw; bx++) {
                    decodeBlock(src, bx * bs, five, px);
                    for (int y = 0; y < 4; y++) {
                        for (int x = 0; x < 4; x++) {
                            int X = bx * 4 + x;
                            if (X >= c.w) continue;
                            int p = px[y * 4 + x];
                            int o = (y * c.w + X) * 4;
                            row[o] = (byte) (p >> 16);
                            row[o + 1] = (byte) (p >> 8);
                            row[o + 2] = (byte) p;
                            row[o + 3] = (byte) (p >>> 24);
                        }
                    }
                }
                int rows = Math.min(4, c.h - by * 4);
                int n = rows * c.w * 4;
                long a = Math.max(pos, c.skip);
                long b = Math.min(pos + n, end);
                if (b > a) out(row, (int) (a - pos), (int) (b - a));
                pos += n;
            }
        } else {
            throw new IOException("Modo desconocido: " + c.mode);
        }
    }

    public String writeZip(File file) throws IOException {
        mTotal = 0;
        for (Entry e : mEntries) mTotal += e.size;
        mDone = 0;
        mLastShown = 0;
        long[] offsets = new long[mEntries.size()];
        long pos = 0;
        // Buffer fijo de 256 KB para streaming seguro con poca memoria (Playbook 05)
        byte[] buf = new byte[256 * 1024];

        try (FileOutputStream fos = new FileOutputStream(file);
             BufferedOutputStream bos = new BufferedOutputStream(fos, 256 * 1024)) {
            for (int i = 0; i < mEntries.size(); i++) {
                Entry e = mEntries.get(i);
                byte[] nm = e.name.getBytes(StandardCharsets.UTF_8);
                int pad = (int) ((16 - ((pos + 30 + nm.length + 4) % 16)) % 16);
                offsets[i] = pos;
                le32(bos, 0x04034b50L);
                le16(bos, 10);
                le16(bos, 0);
                le16(bos, 0);
                le16(bos, 0);
                le16(bos, 0x21);
                le32(bos, e.crc);
                le32(bos, e.size);
                le32(bos, e.size);
                le16(bos, nm.length);
                le16(bos, 4 + pad);
                bos.write(nm);
                le16(bos, 0xD935);
                le16(bos, pad);
                for (int k = 0; k < pad; k++) bos.write(0);
                pos += 30 + nm.length + 4 + pad;

                mOut = bos;
                mCrc = new CRC32();
                mPos = 0;
                InputStream molde = "-".equals(e.molde) ? null : mIo.molde(e.molde);
                try {
                    for (Cmd c : e.cmds) {
                        copyMolde(molde, c.dst - mPos, buf);
                        skipMolde(molde, c.len, buf);
                        writeCmd(c, buf);
                    }
                    if (molde != null && mPos < e.size) {
                        copyMolde(molde, e.size - mPos, buf);
                    }
                } finally {
                    if (molde != null) molde.close();
                }
                if (mPos != e.size) {
                    throw new IOException("Tamaño distinto en " + e.name + ": " + mPos + " vs " + e.size);
                }
                long actualCrc = mCrc.getValue();
                if (actualCrc != e.crc) {
                    throw new IOException("CRC32 distinto en " + e.name);
                }
                pos += e.size;
            }

            long cdStart = pos;
            for (int i = 0; i < mEntries.size(); i++) {
                Entry e = mEntries.get(i);
                byte[] nm = e.name.getBytes(StandardCharsets.UTF_8);
                le32(bos, 0x02014b50L);
                le16(bos, 20);
                le16(bos, 10);
                le16(bos, 0);
                le16(bos, 0);
                le16(bos, 0);
                le16(bos, 0x21);
                le32(bos, e.crc);
                le32(bos, e.size);
                le32(bos, e.size);
                le16(bos, nm.length);
                le16(bos, 0);
                le16(bos, 0);
                le16(bos, 0);
                le16(bos, 0);
                le32(bos, 0);
                le32(bos, offsets[i]);
                bos.write(nm);
                pos += 46 + nm.length;
            }
            long cdSize = pos - cdStart;
            le32(bos, 0x06054b50L);
            le16(bos, 0);
            le16(bos, 0);
            le16(bos, mEntries.size());
            le16(bos, mEntries.size());
            le32(bos, cdSize);
            le32(bos, cdStart);
            le16(bos, 0);
            bos.flush();
        }
        mIo.progress(mTotal, mTotal);
        return mId;
    }

    private static int u16(byte[] b, int o) {
        return (b[o] & 255) | ((b[o + 1] & 255) << 8);
    }

    private static void decodeBlock(byte[] b, int o, boolean dxt5, int[] out) {
        if (dxt5) {
            int[] alpha = new int[8];
            int a0 = b[o] & 255;
            int a1 = b[o + 1] & 255;
            alpha[0] = a0;
            alpha[1] = a1;
            if (a0 > a1) {
                for (int i = 1; i < 7; i++) alpha[i + 1] = ((7 - i) * a0 + i * a1) / 7;
            } else {
                for (int i = 1; i < 5; i++) alpha[i + 1] = ((5 - i) * a0 + i * a1) / 5;
                alpha[6] = 0;
                alpha[7] = 255;
            }
            long bits = 0;
            for (int i = 0; i < 6; i++) bits |= ((long) (b[o + 2 + i] & 255)) << (8 * i);
            for (int i = 0; i < 16; i++) out[i] = alpha[(int) ((bits >> (3 * i)) & 7)] << 24;
            o += 8;
        }
        int c0 = u16(b, o);
        int c1 = u16(b, o + 2);
        int[] r = new int[4], g = new int[4], bl = new int[4];
        int[] a = { 255, 255, 255, 255 };
        r[0] = ((c0 >> 11) & 31) * 255 / 31;
        g[0] = ((c0 >> 5) & 63) * 255 / 63;
        bl[0] = (c0 & 31) * 255 / 31;
        r[1] = ((c1 >> 11) & 31) * 255 / 31;
        g[1] = ((c1 >> 5) & 63) * 255 / 63;
        bl[1] = (c1 & 31) * 255 / 31;
        if (c0 > c1 || dxt5) {
            r[2] = (2 * r[0] + r[1]) / 3;
            g[2] = (2 * g[0] + g[1]) / 3;
            bl[2] = (2 * bl[0] + bl[1]) / 3;
            r[3] = (r[0] + 2 * r[1]) / 3;
            g[3] = (g[0] + 2 * g[1]) / 3;
            bl[3] = (bl[0] + 2 * bl[1]) / 3;
        } else {
            r[2] = (r[0] + r[1]) / 2;
            g[2] = (g[0] + g[1]) / 2;
            bl[2] = (bl[0] + bl[1]) / 2;
            r[3] = 0;
            g[3] = 0;
            bl[3] = 0;
            a[3] = 0;
        }
        long idx = (b[o + 4] & 255L)
                | ((b[o + 5] & 255L) << 8)
                | ((b[o + 6] & 255L) << 16)
                | ((b[o + 7] & 255L) << 24);
        for (int i = 0; i < 16; i++) {
            int k = (int) ((idx >> (2 * i)) & 3);
            int rgb = (r[k] << 16) | (g[k] << 8) | bl[k];
            out[i] = dxt5 ? ((out[i] & 0xFF000000) | rgb) : ((a[k] << 24) | rgb);
        }
    }

    /** Desempaqueta un bundle UnityFS (.bundle) en streaming (memoria acotada < 64 MB)
     *  devolviendo el mapa nombre_en_minusculas -> File para cada CAB extraído. */
    public static Map<String, File> unpackUnityFs(File bundleFile, File outDir) throws IOException {
        if (!outDir.exists() && !outDir.mkdirs()) {
            throw new IOException("No se pudo crear carpeta temporal: " + outDir.getAbsolutePath());
        }
        Map<String, File> result = new HashMap<>();
        try (RandomAccessFile raf = new RandomAccessFile(bundleFile, "r")) {
            String sig = readCString(raf);
            if (!"UnityFS".equals(sig)) {
                throw new IOException("Bundle UnityFS inválido (" + sig + "): " + bundleFile.getName());
            }
            raf.readInt(); // version
            readCString(raf); // unityVersion
            readCString(raf); // unityRevision
            long totalSize = raf.readLong();
            long csize = raf.readInt() & 0xFFFFFFFFL;
            long usize = raf.readInt() & 0xFFFFFFFFL;
            int flags = raf.readInt();
            if ((flags & 0x200) != 0) {
                long pos = raf.getFilePointer();
                long rem = pos & 15L;
                if (rem != 0) raf.seek(pos + (16L - rem));
            }
            long dataStart;
            byte[] biRaw = new byte[(int) csize];
            if ((flags & 0x80) != 0) {
                dataStart = raf.getFilePointer();
                raf.seek(Math.min(raf.length(), totalSize) - csize);
                raf.readFully(biRaw);
                raf.seek(dataStart);
            } else {
                raf.readFully(biRaw);
                if ((flags & 0x200) != 0) {
                    long pos = raf.getFilePointer();
                    long rem = pos & 15L;
                    if (rem != 0) raf.seek(pos + (16L - rem));
                }
                dataStart = raf.getFilePointer();
            }

            int biComp = flags & 0x3F;
            byte[] biData;
            if (biComp == 0) {
                biData = biRaw;
            } else if (biComp == 2 || biComp == 3) {
                biData = decompressLz4Block(biRaw, 0, biRaw.length, (int) usize);
            } else {
                throw new IOException("Compresión blocksInfo no soportada: " + biComp);
            }

            DataInputStream br = new DataInputStream(new ByteArrayInputStream(biData));
            br.skipBytes(16); // uncompressedDataHash
            int blockCount = br.readInt();
            long[] blockUncomp = new long[blockCount];
            long[] blockComp = new long[blockCount];
            int[] blockFlags = new int[blockCount];
            for (int i = 0; i < blockCount; i++) {
                blockUncomp[i] = br.readInt() & 0xFFFFFFFFL;
                blockComp[i] = br.readInt() & 0xFFFFFFFFL;
                blockFlags[i] = br.readUnsignedShort();
            }
            int nodeCount = br.readInt();
            long[] nodeOffset = new long[nodeCount];
            long[] nodeSize = new long[nodeCount];
            String[] nodeName = new String[nodeCount];
            File[] nodeOutFiles = new File[nodeCount];
            RandomAccessFile[] nodeHandles = new RandomAccessFile[nodeCount];
            try {
                for (int i = 0; i < nodeCount; i++) {
                    nodeOffset[i] = br.readLong();
                    nodeSize[i] = br.readLong();
                    br.readInt(); // nodeFlags
                    String rawPath = readCString(br);
                    int slash = Math.max(rawPath.lastIndexOf('/'), rawPath.lastIndexOf('\\'));
                    String base = slash >= 0 ? rawPath.substring(slash + 1) : rawPath;
                    if (base.isEmpty() || ".".equals(base) || "..".equals(base)) {
                        throw new IOException("Nombre de nodo UnityFS inválido: " + rawPath);
                    }
                    nodeName[i] = base;
                    File dst = new File(outDir, base);
                    nodeOutFiles[i] = dst;
                    nodeHandles[i] = new RandomAccessFile(dst, "rw");
                    nodeHandles[i].setLength(nodeSize[i]);
                    result.put(base.toLowerCase(Locale.ROOT), dst);
                }

                raf.seek(dataStart);
                long uncompPos = 0;
                byte[] ioBuf = new byte[256 * 1024];
                for (int b = 0; b < blockCount; b++) {
                    int comp = blockFlags[b] & 0x3F;
                    long us = blockUncomp[b];
                    long cs = blockComp[b];
                    if (comp == 0) {
                        long left = us;
                        long chunkPos = uncompPos;
                        while (left > 0) {
                            int want = (int) Math.min(ioBuf.length, left);
                            raf.readFully(ioBuf, 0, want);
                            writeBlockOverlap(ioBuf, want, chunkPos, nodeOffset, nodeSize, nodeHandles);
                            chunkPos += want;
                            left -= want;
                        }
                    } else if (comp == 2 || comp == 3) {
                        byte[] compBuf = new byte[(int) cs];
                        raf.readFully(compBuf);
                        byte[] decompBuf = decompressLz4Block(compBuf, 0, compBuf.length, (int) us);
                        writeBlockOverlap(decompBuf, decompBuf.length, uncompPos, nodeOffset, nodeSize, nodeHandles);
                    } else {
                        throw new IOException("Compresión de bloque UnityFS no soportada: " + comp);
                    }
                    uncompPos += us;
                }
            } finally {
                for (RandomAccessFile h : nodeHandles) {
                    if (h != null) {
                        try { h.close(); } catch (IOException ignored) {}
                    }
                }
            }
        }
        return result;
    }

    private static void writeBlockOverlap(byte[] buf, int bufLen, long blockStart,
                                          long[] nodeOffset, long[] nodeSize,
                                          RandomAccessFile[] nodeHandles) throws IOException {
        long blockEnd = blockStart + bufLen;
        for (int n = 0; n < nodeOffset.length; n++) {
            long nStart = nodeOffset[n];
            long nEnd = nStart + nodeSize[n];
            long a = Math.max(blockStart, nStart);
            long b = Math.min(blockEnd, nEnd);
            if (a < b) {
                RandomAccessFile out = nodeHandles[n];
                out.seek(a - nStart);
                out.write(buf, (int) (a - blockStart), (int) (b - a));
            }
        }
    }

    private static String readCString(RandomAccessFile raf) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(32);
        int ch;
        while ((ch = raf.read()) != -1 && ch != 0) {
            baos.write(ch);
        }
        return baos.toString("UTF-8");
    }

    private static String readCString(DataInputStream in) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(32);
        int ch;
        while ((ch = in.read()) != -1 && ch != 0) {
            baos.write(ch);
        }
        return baos.toString("UTF-8");
    }

    private static byte[] decompressLz4Block(byte[] src, int srcOff, int srcLen, int dstLen) throws IOException {
        byte[] dst = new byte[dstLen];
        int ip = srcOff;
        int ipEnd = srcOff + srcLen;
        int op = 0;
        while (ip < ipEnd && op < dstLen) {
            int token = src[ip++] & 0xFF;
            int litLen = token >>> 4;
            if (litLen == 15) {
                int s;
                do {
                    if (ip >= ipEnd) throw new IOException("LZ4 literal length truncado");
                    s = src[ip++] & 0xFF;
                    litLen += s;
                } while (s == 255);
            }
            if (ip + litLen > ipEnd || op + litLen > dstLen) {
                throw new IOException("LZ4 literal fuera de rango");
            }
            System.arraycopy(src, ip, dst, op, litLen);
            ip += litLen;
            op += litLen;
            if (op >= dstLen || ip >= ipEnd) break;
            if (ip + 2 > ipEnd) throw new IOException("LZ4 offset truncado");
            int offset = (src[ip++] & 0xFF) | ((src[ip++] & 0xFF) << 8);
            if (offset == 0 || op - offset < 0) throw new IOException("LZ4 offset inválido: " + offset);
            int matchLen = (token & 0x0F) + 4;
            if ((token & 0x0F) == 15) {
                int s;
                do {
                    if (ip >= ipEnd) throw new IOException("LZ4 match length truncado");
                    s = src[ip++] & 0xFF;
                    matchLen += s;
                } while (s == 255);
            }
            if (op + matchLen > dstLen) throw new IOException("LZ4 match fuera de rango");
            for (int k = 0; k < matchLen; k++) {
                dst[op + k] = dst[op - offset + k];
            }
            op += matchLen;
        }
        if (op != dstLen) {
            throw new IOException("LZ4 tamaño descomprimido inesperado: " + op + " vs " + dstLen);
        }
        return dst;
    }
}
