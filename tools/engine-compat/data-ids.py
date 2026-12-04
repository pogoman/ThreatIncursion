import sys, os, re, json, csv, glob
mod, core = sys.argv[1], sys.argv[2]
def loose(path):
    t = open(path, encoding='utf-8', errors='replace').read()
    t = re.sub(r'#.*', '', t)
    return t
def ids_csv(path, col='id'):
    with open(path, encoding='utf-8', errors='replace', newline='') as f:
        return {r[col].strip() for r in csv.DictReader(f) if r.get(col) and not r[col].startswith('#')}
hulls = ids_csv(core + '/data/hulls/ship_data.csv')
weapons = ids_csv(core + '/data/weapons/weapon_data.csv')
wings = ids_csv(core + '/data/hulls/wing_data.csv')
hullmods = ids_csv(core + '/data/hullmods/hull_mods.csv')
# vanilla skins and slot ids per hull
slots = {}
for p in glob.glob(core + '/data/hulls/*.ship'):
    t = loose(p)
    hid = re.search(r'"hullId"\s*:\s*"([^"]+)"', t)
    if hid: slots[hid.group(1)] = set(re.findall(r'"id"\s*:\s*"([^"]+)"', t))
vskins = {}
for p in glob.glob(core + '/data/hulls/skins/*.skin'):
    t = loose(p)
    sid = re.search(r'"skinHullId"\s*:\s*"([^"]+)"', t); b = re.search(r'"baseHullId"\s*:\s*"([^"]+)"', t)
    if sid and b: vskins[sid.group(1)] = b.group(1)
problems = 0
mskins = {}
for p in sorted(glob.glob(mod + '/data/hulls/skins/*.skin')):
    t = loose(p)
    sid = re.search(r'"skinHullId"\s*:\s*"([^"]+)"', t).group(1); b = re.search(r'"baseHullId"\s*:\s*"([^"]+)"', t).group(1)
    mskins[sid] = b
    if b not in hulls: problems += 1; print('SKIN base hull missing:', os.path.basename(p), b)
    base_slots = slots.get(b, set())
    # slot ids referenced by the skin
    for key in ('removeWeaponSlots', 'removeEngineSlots'):
        m = re.search(r'"%s"\s*:\s*\[([^\]]*)\]' % key, t)
        if m and key == 'removeWeaponSlots':
            for s in re.findall(r'"([^"]+)"', m.group(1)):
                if s not in base_slots: problems += 1; print('SKIN slot missing:', os.path.basename(p), key, s)
    for key in ('weaponSlotChanges', 'builtInWeapons'):
        m = re.search(r'"%s"\s*:\s*\{' % key, t)
        if m:
            depth = 0; i = m.end() - 1; j = i
            while j < len(t):
                if t[j] == '{': depth += 1
                elif t[j] == '}':
                    depth -= 1
                    if depth == 0: break
                j += 1
            body = t[i:j+1]
            if key == 'builtInWeapons':
                for s, w in re.findall(r'"([^"]+)"\s*:\s*"([^"]+)"', body):
                    if s not in base_slots: problems += 1; print('SKIN builtin slot missing:', os.path.basename(p), s)
                    if w not in weapons: problems += 1; print('SKIN builtin weapon missing:', os.path.basename(p), w)
            else:
                for s in re.findall(r'"([^"]+)"\s*:\s*\{', body):
                    if s not in base_slots: problems += 1; print('SKIN changed slot missing:', os.path.basename(p), s)
    for key in ('builtInMods', 'removeBuiltInMods'):
        m = re.search(r'"%s"\s*:\s*\[([^\]]*)\]' % key, t)
        if m:
            for h in re.findall(r'"([^"]+)"', m.group(1)):
                if h not in hullmods: problems += 1; print('SKIN hullmod missing:', os.path.basename(p), key, h)
nvar = 0
for p in sorted(glob.glob(mod + '/data/variants/**/*.variant', recursive=True)):
    nvar += 1
    t = loose(p)
    hid = re.search(r'"hullId"\s*:\s*"([^"]+)"', t).group(1)
    base = mskins.get(hid) or vskins.get(hid) or hid
    if hid not in hulls and hid not in mskins and hid not in vskins: problems += 1; print('VARIANT hull missing:', os.path.basename(p), hid)
    for h in re.findall(r'"(?:hullMods|permaMods|sMods)"\s*:\s*\[([^\]]*)\]', t):
        for x in re.findall(r'"([^"]+)"', h):
            if x not in hullmods: problems += 1; print('VARIANT hullmod missing:', os.path.basename(p), x)
    m = re.search(r'"wings"\s*:\s*\[([^\]]*)\]', t)
    if m:
        for x in re.findall(r'"([^"]+)"', m.group(1)):
            if x not in wings: problems += 1; print('VARIANT wing missing:', os.path.basename(p), x)
    for body in re.findall(r'"weapons"\s*:\s*\{([^}]*)\}', t):
        for s, w in re.findall(r'"([^"]+)"\s*:\s*"([^"]+)"', body):
            if w not in weapons: problems += 1; print('VARIANT weapon missing:', os.path.basename(p), w)
            if base in slots and s not in slots[base]: problems += 1; print('VARIANT slot missing:', os.path.basename(p), base, s)
print('skins', len(mskins), 'variants', nvar, 'vanilla hulls', len(hulls), 'ship files', len(slots), 'problems', problems)
