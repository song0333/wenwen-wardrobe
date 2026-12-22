# Token audit scan (issue #328/#330 slice 0). Run from repo root:
#   python3 docs/pr-evidence/token-audit/scan330.py
# Scans app/src/main *.kt outside ui/theme with fixed regexes; stdout is the evidence.
# Rerun output at main 4aa56a08: scan-rerun-20261222.txt in this directory.
import re, collections, pathlib, json
root=pathlib.Path(__file__).resolve().parents[3]
main=sorted((root/"app/src/main").rglob("*.kt"))
def rel(p): return str(p.relative_to(root))
texts={rel(p):p.read_text(errors='ignore') for p in main}
non_theme={f:t for f,t in texts.items() if "/ui/theme/" not in f}
print("MAIN_KT",len(main),"NON_THEME",len(non_theme))

def scan(name,pat,src=non_theme):
    hits=[]
    for f,t in src.items():
        for i,line in enumerate(t.splitlines(),1):
            for m in pat.finditer(line):
                hits.append(dict(file=f,line=i,match=m.group(0),groups=[g for g in m.groups()],text=line.strip()[:180]))
    byfile=collections.Counter(h['file'] for h in hits)
    print(f"\n== {name} TOTAL {len(hits)} FILES {len(byfile)}")
    print(" BYVAL",collections.Counter(h['match'] for h in hits).most_common(20))
    print(" BYFILE",[(f.split('/')[-1],c) for f,c in byfile.most_common(30)])
    return hits

res={}
# old口径 exact patterns
res['ColorHex']=scan("ColorHex",re.compile(r'Color\(0x[0-9A-Fa-f]+\)'))
res['ColorNamed']=scan("ColorNamed",re.compile(r'Color\.(White|Black|Transparent|Gray|Red|Green|Blue|Yellow|Magenta|Cyan)\b'))
res['RoundedOld']=scan("RoundedOld_firstarg",re.compile(r'RoundedCornerShape\(\s*([0-9.]+)\.dp'))
res['RoundedAllArgs']=scan("RoundedAllArgs_any_dp_inside",re.compile(r'RoundedCornerShape\(([^)]*?\.dp[^)]*)\)'))
# every dp inside RoundedCornerShape(...) single-line
hits=[]
for f,t in non_theme.items():
    for i,line in enumerate(t.splitlines(),1):
        for m in re.finditer(r'RoundedCornerShape\(([^)]*)\)',line):
            for d in re.finditer(r'([0-9.]+)\.dp',m.group(1)):
                hits.append(dict(file=f,line=i,match=d.group(1)+'.dp',text=line.strip()[:180]))
res['RoundedDpValues']=hits
print("\n== RoundedDpValues TOTAL",len(hits),"FILES",len(set(h['file'] for h in hits)))
print(" BYVAL",collections.Counter(h['match'] for h in hits).most_common())
print(" BYFILE",[(f.split('/')[-1],c) for f,c in collections.Counter(h['file'] for h in hits).most_common(30)])
for v in ['14.dp','16.dp','12.dp','10.dp','18.dp','20.dp','24.dp']:
    hs=[h for h in hits if h['match']==v]
    print(f" RADIUS {v} n={len(hs)} files={len(set(h['file'] for h in hs))} {[(f.split('/')[-1],c) for f,c in collections.Counter(h['file'] for h in hs).most_common()]}")
# multiline RoundedCornerShape check
ml=[]
for f,t in non_theme.items():
    for m in re.finditer(r'RoundedCornerShape\(\s*\n',t): ml.append((f,t[:m.start()].count('\n')+1))
print("Rounded multiline-open",ml)
res['PaddingDp']=scan("PaddingDp_old",re.compile(r'padding\([^)]*?([0-9.]+)\.dp'))
res['SizeDp']=scan("SizeDp_old",re.compile(r'\.size\(\s*([0-9.]+)\.dp'))
res['TweenMs']=scan("TweenMs_old",re.compile(r'tween\(\s*(?:durationMillis\s*=)?\s*([0-9]+)'))
res['AlphaOld']=scan("AlphaOld",re.compile(r'\.copy\(alpha\s*=\s*([0-9.]+)f?\)|alpha\s*=\s*([0-9.]+)f\b'))
res['AlphaCopy']=scan("AlphaCopyOnly",re.compile(r'\.copy\(alpha\s*=\s*([0-9.]+)f?\)'))
res['DpLiteral']=scan("DpLiteral",re.compile(r'\b([0-9]+(?:\.[0-9]+)?)\.dp\b'))
res['SpLiteral']=scan("SpLiteral",re.compile(r'\b([0-9]+(?:\.[0-9]+)?)\.sp\b'))
# sp classification
def classify_sp(h):
    line=h['text']; m=re.search(re.escape(h['match']),line)
    before=line[:m.start()] if m else line
    # nearest param name before
    params=re.findall(r'(fontSize|lineHeight|letterSpacing)\s*=\s*[^,)]*$',before)
    if params: return params[-1]
    if 'fontSize' in before: return 'fontSize?'
    if 'lineHeight' in before: return 'lineHeight?'
    return 'other:'+before[-40:]
for v in ['14.sp','12.sp','16.sp','18.sp','13.sp','15.sp','17.sp','11.sp']:
    hs=[h for h in res['SpLiteral'] if h['match']==v]
    cls=collections.Counter(classify_sp(h) for h in hs)
    print(f" SP {v} n={len(hs)} files={len(set(h['file'] for h in hs))} class={dict(cls)} byfile={[(f.split('/')[-1],c) for f,c in collections.Counter(h['file'] for h in hs).most_common()]}")
    if v=='14.sp':
        for h in hs: print("   14sp",classify_sp(h),h['file'].split('/')[-1],h['line'],h['text'][:150])
# fontSize bare all values
fs=[]
for f,t in non_theme.items():
    for i,line in enumerate(t.splitlines(),1):
        for m in re.finditer(r'fontSize\s*=\s*([0-9.]+)\.sp',line): fs.append((f,i,m.group(1)))
print("\nfontSize= bare TOTAL",len(fs),collections.Counter(x[2] for x in fs).most_common(),"files",len(set(x[0] for x in fs)))
lh=[]
for f,t in non_theme.items():
    for i,line in enumerate(t.splitlines(),1):
        for m in re.finditer(r'lineHeight\s*=\s*([0-9.]+)\.sp',line): lh.append((f,i,m.group(1)))
print("lineHeight= bare TOTAL",len(lh),collections.Counter(x[2] for x in lh).most_common(),"files",len(set(x[0] for x in lh)))
# durations broader
for name,pat in [
 ("durationMillis=",re.compile(r'durationMillis\s*=\s*([0-9]+)')),
 ("delay(",re.compile(r'\bdelay\(\s*([0-9]+)')),
 ("animate* tween/keyframes/spring bare",re.compile(r'\b(tween|keyframes|spring|snap|repeatable|infiniteRepeatable)\(')),
 ("Motion refs",re.compile(r'WenwenMotion\.([A-Za-z]+)')),
 ("duration constants refs",re.compile(r'\b([A-Z_]*DURATION[A-Z_]*|duration[A-Z][A-Za-z]*|cardSettleMs|bookmarkPulseLegMs|searchCapsuleMs|bottomBarPillMs|bottomBarPressMs|drawerDismissMs)\b')),
]:
    hs=scan(name,pat)
    for h in hs[:40]: print("  ",h['file'].split('/')[-1],h['line'],h['match'],h['text'][:130])
# color direct
for name in ["lightColors","darkColors"]:
    hs=[]
    for f,t in non_theme.items():
        for i,line in enumerate(t.splitlines(),1):
            if name in line: hs.append((f,i,line.strip()[:170]))
    print(f"\n{name} lines={len(hs)} files={len(set(h[0] for h in hs))}")
    for h in hs: print("  ",h[0].split('/')[-1],h[1],h[2])
# alpha values/files detail
print("\nalpha values",collections.Counter(h['match'] for h in res['AlphaCopy']).most_common())
# token defs
dt=texts['app/src/main/java/com/wenwen/wardrobe/ui/theme/DesignTokens.kt']
print("\n=== DesignTokens radius/typography/motion lines")
for i,line in enumerate(dt.splitlines(),1):
    if re.search(r'object (Radius|Typography|Motion|Spacing|Header)|val (card|entry|search|capsule|title|body|caption|label|micro|nano|header|duration|bottomBar|bookmark|cardSettle|searchCapsule|drawer|pageMargin|cardGap|sectionGap|grid|primary|secondary|segmented|icon|tab)',line):
        print(i,line.strip()[:170])
