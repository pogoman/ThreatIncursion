import sys, struct, zipfile, subprocess, re
modjar, core = sys.argv[1], sys.argv[2]
libs = ["starfarer.api.jar","starfarer_obf.jar","fs.common_obf.jar","lwjgl.jar","lwjgl_util.jar","json.jar","log4j-1.2.9.jar","xstream-1.4.10.jar"]
cp = ";".join([modjar] + [core + "/" + l for l in libs])
def refs(b):
    n = struct.unpack(">H", b[8:10])[0]; i = 10; cp_ = [None]*n; k = 1
    while k < n:
        t = b[i]
        if t == 1:
            l = struct.unpack(">H", b[i+1:i+3])[0]; cp_[k] = (1, b[i+3:i+3+l].decode("utf-8", "replace")); i += 3+l
        elif t in (3,4): i += 5
        elif t in (5,6): i += 9; k += 1
        elif t in (7,8,16,19,20): cp_[k] = (t, struct.unpack(">H", b[i+1:i+3])[0]); i += 3
        elif t in (9,10,11,12,17,18): cp_[k] = (t,) + struct.unpack(">HH", b[i+1:i+5]); i += 5
        elif t == 15: i += 4
        else: raise Exception("tag %d" % t)
        k += 1
    out = set(); classes = set()
    for e in cp_:
        if not e: continue
        if e[0] == 7:
            classes.add(cp_[e[1]][1])
        if e[0] in (9,10,11):
            cls = cp_[cp_[e[1]][1]][1]; nt = cp_[e[2]]
            out.add((e[0], cls, cp_[nt[1]][1], cp_[nt[2]][1]))
    return out, classes
z = zipfile.ZipFile(modjar)
own = {n[:-6] for n in z.namelist() if n.endswith(".class")}
allrefs = {}; allcls = {}
for n in z.namelist():
    if not n.endswith(".class"): continue
    r, c = refs(z.read(n))
    for x in r: allrefs.setdefault(x, n[:-6])
    for x in c: allcls.setdefault(x, n[:-6])
def want(c): return not c.startswith("java/") and not c.startswith("[") and c not in own and not c.startswith("javax/") and not c.startswith("lunalib/") and not c.startswith("exerelin/")
targets = sorted({c for (_, c, _, _) in allrefs if want(c)} | {c for c in allcls if want(c)})
info = {}
def javap(names):
    for i in range(0, len(names), 50):
        r = subprocess.run(["javap", "-p", "-s", "-cp", cp] + [x.replace("/", ".") for x in names[i:i+50]], capture_output=True, text=True, errors="replace")
        cur = None; last = None
        for line in r.stdout.splitlines():
            if line and not line.startswith(" ") and line.rstrip().endswith("{"):
                m = re.match(r'^(.*?)\b(class|interface|enum) ([\w.$]+)', line)
                if not m: cur = None; continue
                hdr = re.sub(r'<[^<>]*>', '', re.sub(r'<[^<>]*>', '', re.sub(r'<[^<>]*>', '', line)))
                sup = re.search(r' extends ([\w.$, ]+?)( implements| \{)', hdr); imp = re.search(r' implements ([\w.$, ]+?) \{', hdr)
                parents = []
                if sup: parents += [x.strip() for x in sup.group(1).split(",")]
                if imp: parents += [x.strip() for x in imp.group(1).split(",")]
                cur = {"iface": m.group(2) == "interface", "parents": [p.replace(".", "/") for p in parents if p], "m": set()}
                info[m.group(3).replace(".", "/")] = cur; continue
            if cur is None: continue
            s = line.strip()
            if s.endswith(";") and not s.startswith("descriptor"):
                mm = re.search(r'([\w$]+)\(', s) if "(" in s else re.search(r'([\w$]+);$', s)
                if mm: last = mm.group(1)
                continue
            if s.startswith("descriptor:") and last:
                cur["m"].add((last, s.split(":",1)[1].strip())); last = None
def ensure(names):
    need = [n for n in names if n not in info]
    if need:
        javap(need)
        for n in need: info.setdefault(n, None)
ensure(targets)
def find(c, name, desc, depth=0):
    if c.startswith("java/") or c.startswith("javax/"): return True
    ensure([c]); ci = info.get(c)
    if ci is None: return None
    nm = c.rsplit("/",1)[-1] if name == "<init>" else name
    if (nm, desc) in ci["m"]: return True
    if name == "<init>": return False
    res = False
    for p in ci["parents"]:
        r = find(p, name, desc, depth+1)
        if r: return True
        if r is None: res = None
    if not ci["parents"] and not ci["iface"]: return False
    return res if ci["parents"] else (None if ci["iface"] else False)
bad = 0; unk = 0
for c in targets:
    if info.get(c) is None: bad += 1; print("MISSING CLASS", c, "used by", allcls.get(c) or "")
for (kind, c, name, desc), user in sorted(allrefs.items(), key=lambda x: (x[0][1], x[0][2])):
    if not want(c) or info.get(c) is None: continue
    ci = info[c]
    if kind == 10 and ci["iface"] and name != "<init>": bad += 1; print("KIND: class-call on interface", c, name, "from", user)
    if kind == 11 and not ci["iface"]: bad += 1; print("KIND: interface-call on class", c, name, "from", user)
    r = find(c, name, desc)
    if r is False: bad += 1; print("UNRESOLVED", {9:"field",10:"method",11:"imethod"}[kind], c + "." + name + " " + desc, "from", user)
    elif r is None: unk += 1
print("classes in jar", len(own), "external classes", len(targets), "member refs", sum(1 for x in allrefs if want(x[1])), "problems", bad, "undetermined", unk)
