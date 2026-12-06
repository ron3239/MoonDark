"""Минимальная запись NBT (gzip) для шаблонов структур Minecraft."""
import gzip
import struct

END, BYTE, SHORT, INT, LONG, FLOAT, DOUBLE, BYTE_ARRAY, STRING, LIST, COMPOUND, INT_ARRAY = range(12)


class Int(int):
    pass


class Byte(int):
    pass


def _tag_type(v):
    if isinstance(v, Byte) or isinstance(v, bool):
        return BYTE
    if isinstance(v, int):
        return INT
    if isinstance(v, float):
        return DOUBLE
    if isinstance(v, str):
        return STRING
    if isinstance(v, list):
        return LIST
    if isinstance(v, dict):
        return COMPOUND
    raise TypeError(type(v))


def _write_str(out, s):
    b = s.encode("utf-8")
    out += struct.pack(">H", len(b)) + b


def _write_payload(out, v):
    t = _tag_type(v)
    if t == BYTE:
        out += struct.pack(">b", int(v))
    elif t == INT:
        out += struct.pack(">i", v)
    elif t == DOUBLE:
        out += struct.pack(">d", v)
    elif t == STRING:
        _write_str(out, v)
    elif t == LIST:
        et = _tag_type(v[0]) if v else END
        out += struct.pack(">bi", et, len(v))
        for e in v:
            _write_payload(out, e)
    elif t == COMPOUND:
        for k, e in v.items():
            out += struct.pack(">b", _tag_type(e))
            _write_str(out, k)
            _write_payload(out, e)
        out += struct.pack(">b", END)


def write(path, root):
    out = bytearray()
    out += struct.pack(">b", COMPOUND)
    _write_str(out, "")
    _write_payload(out, root)
    with gzip.open(path, "wb") as f:
        f.write(bytes(out))
