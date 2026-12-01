"""
A small reader for Java class files: the constant pool and the constants an enum's static initialiser passes to its
constructor. Enough to read tables LOTR keeps in code (its map labels) without running or copying that code.
"""
import struct


class ClassFile:
    def __init__(self, data):
        self.data = data
        self.pos = 8
        count = self.u2()
        self.pool = [None] * count
        i = 1
        while i < count:
            tag = self.u1()
            if tag == 1:
                n = self.u2()
                self.pool[i] = ("utf8", self.data[self.pos:self.pos + n].decode("utf-8", "replace"))
                self.pos += n
            elif tag == 3:
                self.pool[i] = ("int", struct.unpack(">i", self.take(4))[0])
            elif tag == 4:
                self.pool[i] = ("float", struct.unpack(">f", self.take(4))[0])
            elif tag == 5:
                self.pool[i] = ("long", struct.unpack(">q", self.take(8))[0])
                i += 1
            elif tag == 6:
                self.pool[i] = ("double", struct.unpack(">d", self.take(8))[0])
                i += 1
            elif tag in (7, 8, 16, 19, 20):
                self.pool[i] = ({7: "class", 8: "string"}.get(tag, "other"), self.u2())
            elif tag in (9, 10, 11, 12, 17, 18):
                self.pool[i] = ({9: "field", 10: "method", 11: "imethod", 12: "nat"}.get(tag, "other"),
                                (self.u2(), self.u2()))
            elif tag == 15:
                self.take(3)
                self.pool[i] = ("other", None)
            else:
                raise ValueError(f"constant tag {tag}")
            i += 1
        self.take(2)  # access
        self.this_name = self.utf8(self.pool[self.u2()][1])
        sup = self.u2()
        self.super_name = self.utf8(self.pool[sup][1]) if sup else None
        self.interfaces = [self.utf8(self.pool[self.u2()][1]) for _ in range(self.u2())]
        for _ in range(self.u2()):  # fields
            self.take(6)
            self.skip_attributes()
        self.methods = {}
        for _ in range(self.u2()):
            self.take(2)
            name = self.utf8(self.u2())
            desc = self.utf8(self.u2())
            code = None
            for _ in range(self.u2()):
                aname = self.utf8(self.u2())
                alen = struct.unpack(">I", self.take(4))[0]
                body = self.take(alen)
                if aname == "Code":
                    clen = struct.unpack(">I", body[4:8])[0]
                    code = body[8:8 + clen]
            self.methods[(name, desc)] = code

    def u1(self):
        self.pos += 1
        return self.data[self.pos - 1]

    def u2(self):
        self.pos += 2
        return struct.unpack(">H", self.data[self.pos - 2:self.pos])[0]

    def take(self, n):
        self.pos += n
        return self.data[self.pos - n:self.pos]

    def skip_attributes(self):
        for _ in range(self.u2()):
            self.take(2)
            self.take(struct.unpack(">I", self.take(4))[0])

    def utf8(self, i):
        return self.pool[i][1]

    def ref_name(self, i):
        """(owner class, member name) of a field or method reference."""
        cls, nat = self.pool[i][1]
        return self.utf8(self.pool[cls][1]), self.utf8(self.pool[nat][1][0])

    def ref_full(self, i):
        """(owner class, member name, descriptor) of a field or method reference."""
        cls, nat = self.pool[i][1]
        name, desc = self.pool[nat][1]
        return self.utf8(self.pool[cls][1]), self.utf8(name), self.utf8(desc)

    def constant(self, i):
        kind, v = self.pool[i]
        if kind == "string":
            return self.utf8(v)
        if kind == "class":
            return ("class", self.utf8(v))
        if kind in ("int", "float", "long", "double"):
            return v
        return None

    def static_calls(self, method="<clinit>", desc="()V"):
        """Each invokestatic in a method as (method name, [constant arguments]): ldc'd classes come as
        ('class', name). Enough for register(SomeClass.class, 1.5F)-style tables."""
        code = self.methods.get((method, desc)) or b""
        out, args, i = [], [], 0
        while i < len(code):
            op = code[i]
            if op == 0x12:
                args.append(self.constant(code[i + 1]))
                i += 2
            elif op in (0x13, 0x14):
                args.append(self.constant(struct.unpack(">H", code[i + 1:i + 3])[0]))
                i += 3
            elif 0x02 <= op <= 0x08:
                args.append(op - 0x03)
                i += 1
            elif 0x0B <= op <= 0x0D:
                args.append(float(op - 0x0B))
                i += 1
            elif op == 0x10:
                args.append(struct.unpack(">b", code[i + 1:i + 2])[0])
                i += 2
            elif op == 0x11:
                args.append(struct.unpack(">h", code[i + 1:i + 3])[0])
                i += 3
            elif op == 0xB8:
                _, name, _ = self.ref_full(struct.unpack(">H", code[i + 1:i + 3])[0])
                out.append((name, args))
                args = []
                i += 3
            else:
                args = []
                if op in (0xB2, 0xB3, 0xB4, 0xB5, 0xB6, 0xB7, 0xBB, 0xBD, 0xC0, 0xC1):
                    i += 3
                elif op in (0xB9,):
                    i += 5
                elif op in (0x15, 0x16, 0x17, 0x18, 0x19, 0x36, 0x37, 0x38, 0x39, 0x3A, 0xBC, 0xA9):
                    i += 2
                elif op in (0x99, 0x9A, 0x9B, 0x9C, 0x9D, 0x9E, 0x9F, 0xA0, 0xA1, 0xA2, 0xA3, 0xA4, 0xA5, 0xA6,
                            0xA7, 0xA8, 0xC6, 0xC7, 0x84):
                    i += 3
                else:
                    i += 1
        return out

    def enum_entries(self):
        """Each constructor call in <clinit> as the list of its constant arguments (getstatic gives ('field', owner,
        name)). Only straight-line code of constants is understood; anything else ends the current entry."""
        code = self.methods.get(("<clinit>", "()V"))
        entries, args, i = [], None, 0
        while code and i < len(code):
            op = code[i]
            if op == 0xBB:  # new
                args = []
                i += 3
            elif op == 0x59:  # dup
                i += 1
            elif op in (0x12,):  # ldc
                if args is not None:
                    args.append(self.constant(code[i + 1]))
                i += 2
            elif op in (0x13,):  # ldc_w
                if args is not None:
                    args.append(self.constant(struct.unpack(">H", code[i + 1:i + 3])[0]))
                i += 3
            elif op == 0x10:  # bipush
                if args is not None:
                    args.append(struct.unpack(">b", code[i + 1:i + 2])[0])
                i += 2
            elif op == 0x11:  # sipush
                if args is not None:
                    args.append(struct.unpack(">h", code[i + 1:i + 3])[0])
                i += 3
            elif 0x02 <= op <= 0x08:  # iconst_m1..5
                if args is not None:
                    args.append(op - 0x03)
                i += 1
            elif 0x0B <= op <= 0x0D:  # fconst_0..2
                if args is not None:
                    args.append(float(op - 0x0B))
                i += 1
            elif op == 0xB2:  # getstatic
                if args is not None:
                    args.append(("field",) + self.ref_name(struct.unpack(">H", code[i + 1:i + 3])[0]))
                i += 3
            elif op == 0xB7:  # invokespecial
                _, name = self.ref_name(struct.unpack(">H", code[i + 1:i + 3])[0])
                if name == "<init>" and args is not None:
                    entries.append(args)
                args = None
                i += 3
            else:
                # the enum's values() array and anything else: stop collecting
                args = None
                if op in (0xB3, 0xB4, 0xB5, 0xB6, 0xB8, 0xBD, 0xC0):
                    i += 3
                elif op in (0xB9,):
                    i += 5
                elif op in (0x19, 0x15, 0x3A, 0x36, 0xBC):
                    i += 2
                else:
                    i += 1
        return entries

    def constructions(self, target):
        """The constant arguments of every `new target(...)` in any method, e.g. LOTR's
        `new LOTREntityAIRangedAttack(this, 1.25D, 30, 50, 16.0F)` -> [1.25, 30, 50, 16.0]."""
        out = []
        for code in self.methods.values():
            if not code:
                continue
            i, args, inside = 0, [], False
            while i < len(code):
                op = code[i]
                if op == 0xBB:
                    idx = struct.unpack(">H", code[i + 1:i + 3])[0]
                    if self.constant(idx) == ("class", target):
                        inside, args = True, []
                    i += 3
                    continue
                if not inside:
                    i += 1 if op not in (0x10, 0x12, 0x15, 0x16, 0x17, 0x18, 0x19, 0x36, 0x37, 0x38, 0x39, 0x3A,
                                         0xBC, 0xA9) else 2
                    if op in (0x11, 0x13, 0x14, 0xB2, 0xB3, 0xB4, 0xB5, 0xB6, 0xB7, 0xB8, 0xBD, 0xC0, 0xC1, 0x99,
                              0x9A, 0x9B, 0x9C, 0x9D, 0x9E, 0x9F, 0xA0, 0xA1, 0xA2, 0xA3, 0xA4, 0xA5, 0xA6, 0xA7,
                              0xA8, 0xC6, 0xC7, 0x84):
                        i += 2
                    elif op == 0xB9:
                        i += 4
                    continue
                if op == 0x12:
                    args.append(self.constant(code[i + 1]))
                    i += 2
                elif op in (0x13, 0x14):
                    args.append(self.constant(struct.unpack(">H", code[i + 1:i + 3])[0]))
                    i += 3
                elif 0x02 <= op <= 0x08:
                    args.append(op - 0x03)
                    i += 1
                elif 0x0B <= op <= 0x0D:
                    args.append(float(op - 0x0B))
                    i += 1
                elif 0x0E <= op <= 0x0F:
                    args.append(float(op - 0x0E))
                    i += 1
                elif op == 0x10:
                    args.append(struct.unpack(">b", code[i + 1:i + 2])[0])
                    i += 2
                elif op == 0x11:
                    args.append(struct.unpack(">h", code[i + 1:i + 3])[0])
                    i += 3
                elif op == 0xB7:
                    owner, name = self.ref_name(struct.unpack(">H", code[i + 1:i + 3])[0])
                    if owner == target and name == "<init>":
                        out.append(args)
                        inside = False
                    i += 3
                elif op in (0x59, 0x2A):  # dup, aload_0
                    i += 1
                else:
                    inside = False  # something computed: not a plain constant call
                    i += 1
        return out

