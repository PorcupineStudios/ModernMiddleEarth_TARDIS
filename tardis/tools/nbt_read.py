"""Reads gzipped NBT (all tag types), for tools/room_feel.py."""
import gzip, struct
def read(path):
    b = gzip.open(path).read(); i = [0]
    def u(fmt):
        v = struct.unpack_from('>' + fmt, b, i[0]); i[0] += struct.calcsize('>' + fmt); return v[0]
    def s():
        n = u('H'); v = b[i[0]:i[0]+n].decode('utf8', 'replace'); i[0] += n; return v
    def p(t):
        if t == 1: return u('b')
        if t == 2: return u('h')
        if t == 3: return u('i')
        if t == 4: return u('q')
        if t == 5: return u('f')
        if t == 6: return u('d')
        if t == 7: n = u('i'); v = b[i[0]:i[0]+n]; i[0] += n; return v
        if t == 8: return s()
        if t == 9: tt = u('b'); n = u('i'); return [p(tt) for _ in range(n)]
        if t == 10:
            o = {}
            while True:
                tt = u('b')
                if tt == 0: return o
                k = s(); o[k] = p(tt)
        if t == 11: n = u('i'); v = list(struct.unpack_from('>%di' % n, b, i[0])); i[0] += 4 * n; return v
        if t == 12: n = u('i'); v = list(struct.unpack_from('>%dq' % n, b, i[0])); i[0] += 8 * n; return v
        raise ValueError(t)
    t = u('b'); s(); return p(t)
