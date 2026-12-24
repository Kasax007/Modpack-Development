#!/usr/bin/env python3
"""Packs a zip again with zopfli: the same files with the same bytes, only the compressed streams get smaller (about 0.3 % for a
server pack, which is mostly jars; 1.5 MiB of 500).

  pip install zopfli
  python3 tools/zipsqueeze.py IN.zip OUT.zip [--workers 3]

CurseForge refuses files above 500 MiB. tools/weekly/weekly_upload.py calls squeeze() for a server pack that is just above its limit.
About 8 minutes of processor time for 500 MiB. At the end every file is read again from the new zip and compared with the old one.
"""
import argparse, os, struct, sys, zipfile
from concurrent.futures import ProcessPoolExecutor, as_completed


def dos_time(t):
    return t[3] << 11 | t[4] << 5 | t[5] // 2, (t[0] - 1980) << 9 | t[1] << 5 | t[2]


def stored(path, i):
    """the compressed bytes of an entry as they lie in the zip"""
    with open(path, 'rb') as f:
        f.seek(i.header_offset)
        n, e = struct.unpack('<26xHH', f.read(30))
        f.seek(n + e, 1)
        return f.read(i.compress_size)


def smaller(path, k):
    import zopfli.zlib
    with zipfile.ZipFile(path) as z:
        i = z.infolist()[k]
        old = stored(path, i)
        if i.compress_type != zipfile.ZIP_DEFLATED or i.file_size < 200:
            return k, old
        new = zopfli.zlib.compress(z.read(i), numiterations=3)[2:-4]   # without the zlib header and checksum: a raw deflate stream
        return k, new if len(new) < len(old) else old


def squeeze(src, dst, workers=3):
    """writes dst and returns how many bytes it is smaller than src"""
    import zopfli.zlib   # noqa: F401  (fail here and not in a worker when it is missing)
    with zipfile.ZipFile(src) as z:
        entries = z.infolist()
    assert len(entries) < 65535 and os.path.getsize(src) < 2 ** 32 and not any(i.extra or i.flag_bits & ~0x800 for i in entries), 'a plain zip only'
    offset, size = {}, {}
    with open(dst, 'wb') as out, ProcessPoolExecutor(workers) as pool:
        big_first = sorted(range(len(entries)), key=lambda k: -entries[k].file_size)
        for job in as_completed([pool.submit(smaller, src, k) for k in big_first]):
            k, data = job.result()
            i = entries[k]
            name = i.filename.encode('utf-8' if i.flag_bits & 0x800 else 'cp437')
            offset[k], size[k] = out.tell(), len(data)
            out.write(struct.pack('<IHHHHHIIIHH', 0x04034b50, 20, i.flag_bits, i.compress_type, *dos_time(i.date_time), i.CRC, len(data), i.file_size, len(name), 0) + name + data)
        start = out.tell()
        for k, i in enumerate(entries):   # the list of files keeps its order
            name = i.filename.encode('utf-8' if i.flag_bits & 0x800 else 'cp437')
            out.write(struct.pack('<IHHHHHHIIIHHHHHII', 0x02014b50, i.create_system << 8 | 20, 20, i.flag_bits, i.compress_type, *dos_time(i.date_time), i.CRC, size[k],
                                  i.file_size, len(name), 0, 0, 0, 0, i.external_attr, offset[k]) + name)
        end = out.tell()
        out.write(struct.pack('<IHHHHIIH', 0x06054b50, 0, 0, len(entries), len(entries), end - start, start, 0))
    with zipfile.ZipFile(src) as a, zipfile.ZipFile(dst) as b:
        facts = lambda z: [(i.filename, i.file_size, i.CRC, i.date_time, i.external_attr, i.compress_type) for i in z.infolist()]
        assert facts(a) == facts(b), 'the new zip lists other files'
        broken = b.testzip()   # unpacks everything and compares the checksums
        assert broken is None, f'{broken} is damaged in the new zip'
    return os.path.getsize(src) - os.path.getsize(dst)


if __name__ == '__main__':
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument('src'); a.add_argument('dst'); a.add_argument('--workers', type=int, default=3)
    a = a.parse_args()
    if os.path.exists(a.dst):
        sys.exit(f'{a.dst} exists already')
    saved = squeeze(a.src, a.dst, a.workers)
    print(f'{os.path.getsize(a.dst) / 2 ** 20:.2f} MiB, {saved / 2 ** 20:.2f} MiB less')
