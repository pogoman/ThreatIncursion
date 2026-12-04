import sys, subprocess, zipfile, re
modjar, core = sys.argv[1], sys.argv[2]
cp = ";".join([modjar, core + "/starfarer.api.jar", core + "/starfarer_obf.jar", core + "/lwjgl.jar", core + "/json.jar", core + "/log4j-1.2.9.jar", core + "/xstream-1.4.10.jar"])
def javap(names):
    out = {}
    for i in range(0, len(names), 60):
        r = subprocess.run(["javap", "-p", "-s", "-cp", cp] + names[i:i+60], capture_output=True, text=True, errors="replace")
        cur = None; last = None
        for line in r.stdout.splitlines():
            m = re.match(r'^(?:public |protected |private |abstract |final |static |strictfp )*(?:class|interface|enum) ([\w.$]+)(?:<.*?>)?(?: extends ([\w.$]+))?(.*)\{$', line.strip()) if not line.startswith(' ') else None
            if m:
                cur = {"super": m.group(2), "ifaces": [], "methods": []}
                rest = m.group(3)
                rest = re.sub(r'<[^<>]*(<[^<>]*>)?[^<>]*>', '', rest)
                mi = re.search(r'implements (.*)', rest)
                if mi: cur["ifaces"] = [x.strip() for x in mi.group(1).split(',') if x.strip()]
                if ' interface ' in ' ' + line and m.group(2):
                    pass
                out[m.group(1)] = cur
                continue
            if cur is None: continue
            s = line.strip()
            mm = re.match(r'^((?:public |protected |private |abstract |final |static |synchronized |native |default |strictfp )*)(?:<.*> )?[\w.$\[\]<>?, ]+ ([\w$]+)\(.*\).*;$', s)
            if mm: last = (mm.group(1), mm.group(2)); continue
            if s.startswith('descriptor:') and last:
                d = s.split(':',1)[1].strip()
                if d.startswith('('):
                    cur["methods"].append((last[0], last[1], d))
                last = None
    return out
z = zipfile.ZipFile(modjar)
modnames = [n[:-6].replace('/', '.') for n in z.namelist() if n.endswith('.class')]
mod = javap(modnames)
cache = {}
def info(name):
    if name in mod: return mod[name]
    if name not in cache:
        r = javap([name]); cache[name] = r.get(name)
    return cache[name]
def ancestors(name, seen):
    c = info(name)
    if not c: return
    for p in ([c["super"]] if c["super"] else []) + c["ifaces"]:
        if p and p not in seen and not p.startswith('java.'):
            seen.append(p); ancestors(p, seen)
flag = 0
for name in sorted(mod):
    seen = []; ancestors(name, seen)
    van = [a for a in seen if a not in mod]
    names = {}
    for a in van:
        c = info(a)
        if not c: print("UNRESOLVED ancestor", a, "of", name); continue
        for mods, mn, d in c["methods"]:
            if 'private' in mods or 'static' in mods: continue
            names.setdefault(mn, set()).add(d[:d.index(')')+1])
    for mods, mn, d in mod[name]["methods"]:
        if 'private' in mods or 'static' in mods or mn.startswith('lambda$') or mn.startswith('access$'): continue
        if mn in names and d[:d.index(')')+1] not in names[mn]:
            flag += 1
            print(f"{name}.{mn}{d[:d.index(')')+1]}  vanilla has: {sorted(names[mn])}")
tot=sum(len(c["methods"]) for c in mod.values()); ov=0
for name in mod:
    seen=[]; ancestors(name, seen)
    vn=set()
    for a in seen:
        if a in mod: continue
        c=info(a)
        if c: vn |= {(mn, d[:d.index(")")+1]) for _,mn,d in c["methods"]}
    ov += sum(1 for _,mn,d in mod[name]["methods"] if (mn, d[:d.index(")")+1]) in vn)
print("classes", len(mod), "methods", tot, "matching a vanilla ancestor method", ov, "flagged", flag, "vanilla classes read", len(cache), "unresolved", [k for k,v in cache.items() if v is None][:10])
