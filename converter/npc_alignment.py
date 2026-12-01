"""
What killing each LOTR NPC is worth, read from the LOTR jar's bytecode (no LOTR code copied):

  alignment_bonus   LOTR's getAlignmentBonus() for the entity class (the most specific class that declares it):
                    most soldiers 2, captains and chieftains 5, a few bosses 50, civilians 1, some 0
  civilian          LOTR's isCivilianNPC(): not a target seeker (its last addTargetTasks(false) in the constructor
                    chain), not a unit for hire (LOTRUnitTradeable), not a mercenary, not a boss; a class can
                    override it (Bree ruffians are never civilians). Killing a civilian earns nothing with factions
                    that don't approve of war crimes.

npcs.py adds both to each NPC type it writes. Run on its own to patch the NPC types already generated, when the
converter export isn't at hand:

  python3 converter/npc_alignment.py "converter/libs/LOTRMod v36.15.jar"
"""
import json
import os
import sys

from classfile import ClassFile

ENTITIES = "lotr/common/entity/LOTREntities"
NOT_CIVILIAN = {"lotr/common/entity/npc/LOTRUnitTradeable", "lotr/common/entity/npc/LOTRMercenary",
                "lotr/common/entity/npc/LOTRBoss"}


class NpcAlignment:
    def __init__(self, jar):
        self.jar = jar
        self.cache = {}

    def cls(self, name):
        if name not in self.cache:
            path = name + ".class"
            self.cache[name] = ClassFile(self.jar.read(path)) if self.jar.has(path) else None
        return self.cache[name]

    def chain(self, name):
        """The class and its superclasses, most specific first (internal names)."""
        out = []
        while name and name != "java/lang/Object":
            cf = self.cls(name)
            if cf is None:
                break
            out.append(name)
            name = cf.super_name
        return out

    def interfaces(self, name):
        """Every interface the class or a superclass implements, with their super-interfaces."""
        seen, todo = set(), []
        for c in self.chain(name):
            todo.extend(self.cls(c).interfaces)
        while todo:
            i = todo.pop()
            if i in seen:
                continue
            seen.add(i)
            cf = self.cls(i)
            if cf is not None:
                todo.extend(cf.interfaces)
        return seen

    def _constant_return(self, cf, method, desc):
        """The constant a no-argument getter returns (ldc 2.0f / fconst_1 / iconst_0), else None."""
        code = cf.methods.get((method, desc))
        if not code:
            return None
        op = code[0]
        if op == 0x12:
            value = cf.constant(code[1])
        elif op == 0x13:
            value = cf.constant(int.from_bytes(code[1:3], "big"))
        elif 0x0B <= op <= 0x0D:
            value = float(op - 0x0B)
        elif 0x03 <= op <= 0x08:
            value = op - 0x03
        else:
            return None
        ret = code[2] if op == 0x12 else code[3] if op == 0x13 else code[1]
        return value if ret in (0xAE, 0xAC) else None  # freturn / ireturn

    def alignment_bonus(self, name):
        for c in self.chain(name):
            v = self._constant_return(self.cls(c), "getAlignmentBonus", "()F")
            if v is not None:
                return float(v)
        return 0.0

    def target_seeker(self, name):
        """The boolean of the last addTargetTasks(...) call a constructor in the chain makes (subclasses run last)."""
        for c in self.chain(name):
            cf = self.cls(c)
            found = None
            for (m, _), code in cf.methods.items():
                if m != "<init>" or not code:
                    continue
                for j in range(len(code) - 2):
                    if code[j] != 0xB6:  # invokevirtual
                        continue
                    try:
                        _, called = cf.ref_name(int.from_bytes(code[j + 1:j + 3], "big"))
                    except (KeyError, TypeError, IndexError):
                        continue
                    if called != "addTargetTasks":
                        continue
                    # aload_0, iconst_0|1, [ldc Class], invokevirtual
                    for k in range(j - 1, max(j - 6, 0), -1):
                        if code[k] in (0x03, 0x04) and code[k - 1] == 0x2A:
                            found = code[k] == 0x04
                            break
            if found is not None:
                return found
        return False

    def civilian(self, name):
        for c in self.chain(name):
            v = self._constant_return(self.cls(c), "isCivilianNPC", "()Z")
            if v is not None and c != "lotr/common/entity/npc/LOTREntityNPC":
                return bool(v)
        if "lotr/common/entity/npc/LOTREntityNPC" not in self.chain(name):
            return False
        return not self.target_seeker(name) and not (self.interfaces(name) & NOT_CIVILIAN)

    def of(self, name):
        """{alignment_bonus, civilian} for an entity class (dots or slashes)."""
        name = name.replace(".", "/")
        return {"alignment_bonus": self.alignment_bonus(name), "civilian": self.civilian(name)}

    def registered(self):
        """LOTR's entity names (as registered, e.g. GondorSoldier) to their classes."""
        cf = self.cls(ENTITIES)
        out = {}
        if cf is None:
            return out
        for (m, d) in list(cf.methods):
            for call, args in cf.static_calls(m, d):
                if call == "registerCreature" and len(args) >= 2 and isinstance(args[0], tuple) \
                        and isinstance(args[1], str):
                    out[args[1]] = args[0][1]
        return out


def patch(jar_path, npc_dir):
    """Adds alignment_bonus and civilian to every generated NPC type whose LOTR entity is in the jar."""
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    from assets import Jar, snake, write_json
    reader = NpcAlignment(Jar(jar_path))
    by_type = {snake(name): cls for name, cls in reader.registered().items()}
    patched, missing = 0, []
    for f in sorted(os.listdir(npc_dir)):
        if not f.endswith(".json"):
            continue
        tid = f[:-5]
        cls = by_type.get(tid)
        if cls is None:
            missing.append(tid)
            continue
        path = os.path.join(npc_dir, f)
        with open(path, encoding="utf-8") as fh:
            data = json.load(fh)
        values = reader.of(cls)
        data["alignment_bonus"] = values["alignment_bonus"]
        if values["civilian"]:
            data["civilian"] = True
        else:
            data.pop("civilian", None)
        write_json(path, data)
        patched += 1
    return patched, missing


if __name__ == "__main__":
    jar = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), "libs", "LOTRMod v36.15.jar")
    root = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
    npc_dir = os.path.join(root, "lotr", "src", "generated", "resources", "data", "lotr_port", "npc")
    n, missing = patch(jar, npc_dir)
    print(f"patched {n} NPC types; not LOTR entities: {', '.join(missing) or 'none'}")
