"""A small NBT writer and reader for structure templates (.nbt, gzipped). Values: Byte/Int/Double wrappers, str, list,
dict (what write() writes, so read() round-trips the converter's own templates)."""
import gzip
import struct


class Byte(int):
    pass


class Int(int):
    pass


class Double(float):
    pass


def _tag_id(v):
    if isinstance(v, Byte):
        return 1
    if isinstance(v, bool):
        return 1
    if isinstance(v, (Int, int)):
        return 3
    if isinstance(v, (Double, float)):
        return 6
    if isinstance(v, str):
        return 8
    if isinstance(v, list):
        return 9
    if isinstance(v, dict):
        return 10
    raise TypeError(f"no NBT tag for {type(v)}")


def _str(s):
    b = s.encode("utf-8")
    return struct.pack(">H", len(b)) + b


def _payload(v):
    t = _tag_id(v)
    if t == 1:
        return struct.pack(">b", int(v))
    if t == 3:
        return struct.pack(">i", int(v))
    if t == 6:
        return struct.pack(">d", float(v))
    if t == 8:
        return _str(v)
    if t == 9:
        inner = _tag_id(v[0]) if v else 0
        return struct.pack(">bi", inner, len(v)) + b"".join(_payload(x) for x in v)
    out = b""
    for k, x in v.items():
        out += struct.pack(">b", _tag_id(x)) + _str(k) + _payload(x)
    return out + b"\x00"


def write(path, root):
    """Writes a gzipped NBT file whose root is the compound {@code root}."""
    data = struct.pack(">b", 10) + _str("") + _payload(root)
    with gzip.GzipFile(path, "wb", mtime=0) as f:
        f.write(data)


def read(path):
    """Reads a gzipped NBT file written by write() (bytes, ints, doubles, strings, lists, compounds) as its root."""
    with gzip.open(path) as f:
        buf = f.read()
    pos = [0]

    def take(fmt, n):
        v = struct.unpack_from(fmt, buf, pos[0])[0]
        pos[0] += n
        return v

    def string():
        n = take(">H", 2)
        s = buf[pos[0]:pos[0] + n].decode("utf-8")
        pos[0] += n
        return s

    def payload(t):
        if t == 1:
            return Byte(take(">b", 1))
        if t == 3:
            return Int(take(">i", 4))
        if t == 6:
            return Double(take(">d", 8))
        if t == 8:
            return string()
        if t == 9:
            inner = take(">b", 1)
            return [payload(inner) for _ in range(take(">i", 4))]
        if t == 10:
            out = {}
            while True:
                tt = take(">b", 1)
                if tt == 0:
                    return out
                key = string()
                out[key] = payload(tt)
        raise ValueError(f"NBT tag {t} is not one write() writes")

    if take(">b", 1) != 10:
        raise ValueError(f"{path}: root is not a compound")
    string()
    return payload(10)
