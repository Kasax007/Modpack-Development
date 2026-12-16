"""nbt.py - read and write Minecraft's binary NBT (gzip or plain). Tags become Python values with their type kept:
compounds are dicts, lists are Lst (a list with the element type), numbers are Tag(type, value)."""
import gzip, io, struct

END, BYTE, SHORT, INT, LONG, FLOAT, DOUBLE, BYTE_ARRAY, STRING, LIST, COMPOUND, INT_ARRAY, LONG_ARRAY = range(13)
_FMT = {BYTE: '>b', SHORT: '>h', INT: '>i', LONG: '>q', FLOAT: '>f', DOUBLE: '>d'}


class Tag:
    """A number with its NBT type (byte, short, int, long, float, double) or a typed array."""
    __slots__ = ('type', 'value')

    def __init__(self, type_, value):
        self.type, self.value = type_, value

    def __eq__(self, other):
        return isinstance(other, Tag) and other.type == self.type and other.value == self.value

    def __repr__(self):
        return f'Tag({self.type}, {self.value!r})'


class Lst(list):
    def __init__(self, elem_type=END, items=()):
        super().__init__(items)
        self.elem_type = elem_type


def _read(f, t):
    if t in _FMT:
        fmt = _FMT[t]
        return Tag(t, struct.unpack(fmt, f.read(struct.calcsize(fmt)))[0])
    if t == STRING:
        n = struct.unpack('>H', f.read(2))[0]
        return f.read(n).decode('utf-8', 'replace')
    if t == BYTE_ARRAY:
        n = struct.unpack('>i', f.read(4))[0]
        return Tag(t, f.read(n))
    if t in (INT_ARRAY, LONG_ARRAY):
        n = struct.unpack('>i', f.read(4))[0]
        fmt = '>%d%s' % (n, 'i' if t == INT_ARRAY else 'q')
        return Tag(t, list(struct.unpack(fmt, f.read(struct.calcsize(fmt)))))
    if t == LIST:
        et = f.read(1)[0]
        n = struct.unpack('>i', f.read(4))[0]
        return Lst(et, [_read(f, et) for _ in range(n)])
    if t == COMPOUND:
        d = {}
        while True:
            et = f.read(1)[0]
            if et == END:
                return d
            name = _read(f, STRING)
            d[name] = _read(f, et)
    raise ValueError(f'unknown tag type {t}')


def _type_of(v):
    if isinstance(v, Tag):
        return v.type
    if isinstance(v, str):
        return STRING
    if isinstance(v, Lst):
        return LIST
    if isinstance(v, list):
        return LIST
    if isinstance(v, dict):
        return COMPOUND
    if isinstance(v, bool):
        return BYTE
    if isinstance(v, int):
        return INT
    if isinstance(v, float):
        return DOUBLE
    raise TypeError(f'no NBT type for {v!r}')


def _write(f, t, v):
    if t in _FMT:
        val = v.value if isinstance(v, Tag) else v
        f.write(struct.pack(_FMT[t], int(val) if t not in (FLOAT, DOUBLE) else float(val)))
    elif t == STRING:
        b = v.encode('utf-8')
        f.write(struct.pack('>H', len(b)) + b)
    elif t == BYTE_ARRAY:
        f.write(struct.pack('>i', len(v.value)) + bytes(v.value))
    elif t in (INT_ARRAY, LONG_ARRAY):
        f.write(struct.pack('>i', len(v.value)))
        f.write(struct.pack('>%d%s' % (len(v.value), 'i' if t == INT_ARRAY else 'q'), *v.value))
    elif t == LIST:
        et = v.elem_type if isinstance(v, Lst) and (v.elem_type != END or not v) else (_type_of(v[0]) if v else END)
        f.write(bytes([et]) + struct.pack('>i', len(v)))
        for x in v:
            _write(f, et, x)
    elif t == COMPOUND:
        for k, x in v.items():
            xt = _type_of(x)
            f.write(bytes([xt]))
            _write(f, STRING, k)
            _write(f, xt, x)
        f.write(bytes([END]))
    else:
        raise ValueError(f'unknown tag type {t}')


def load(path):
    """Returns (root name, root compound)."""
    data = open(path, 'rb').read()
    if data[:2] == b'\x1f\x8b':
        data = gzip.decompress(data)
    f = io.BytesIO(data)
    t = f.read(1)[0]
    if t != COMPOUND:
        raise ValueError('root is not a compound')
    name = _read(f, STRING)
    return name, _read(f, COMPOUND)


def save(path, root, name=''):
    f = io.BytesIO()
    f.write(bytes([COMPOUND]))
    _write(f, STRING, name)
    _write(f, COMPOUND, root)
    open(path, 'wb').write(gzip.compress(f.getvalue()))


def plain(v):
    """The value without the NBT types (for printing and comparing)."""
    if isinstance(v, Tag):
        return v.value if not isinstance(v.value, bytes) else list(v.value)
    if isinstance(v, dict):
        return {k: plain(x) for k, x in v.items()}
    if isinstance(v, list):
        return [plain(x) for x in v]
    return v
