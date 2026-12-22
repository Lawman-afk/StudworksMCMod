"""Lists parts whose files draw a stud by hand instead of using LDraw's own (a round wall as wide and tall as a stud, standing on
the studs' level): the mesh tool would take it for body, and nothing could go on top. Real ones go in pivots.txt (cutstud).

    python tools/cut_studs.py CACHE   (every part in tools/mesh_parts.txt)
"""
import sys,re,math; sys.path.insert(0,"tools")
import ldraw_peek as lp
Z=sys.argv[1]
STUD=re.compile(r"^stu[dg]")
def flat(name,m,t,out,depth=0):
    if depth>8: return
    try: text=lp.fetch(Z,name)
    except Exception: return
    for l in text.splitlines():
        w=l.split()
        if len(w)<15 or w[0]!="1": continue
        a=[float(v) for v in w[2:14]]; n=" ".join(w[14:]).lower().replace("\\","/")
        mm=lp.mul(m,[a[3:6],a[6:9],a[9:12]]); tt=[sum(m[i][k]*a[k] for k in range(3))+t[i] for i in range(3)]
        b=n.split("/")[-1]
        if STUD.match(b): out.append(("stud",b,mm,tt)); 
        elif re.match(r"^\d+-\d+cyl",b): out.append(("cyl",b,mm,tt))
        if b.startswith("stug") or not re.match(r"^(stud|\d+-\d+|rect|box)",b): flat(n,mm,tt,out,depth+1)
I=[[1,0,0],[0,1,0],[0,0,1]]
for line in open("tools/mesh_parts.txt"):
    p=line.strip().split("=")[0].split()[0] if line.strip() and not line.startswith("#") else None
    if not p: continue
    out=[]; flat(p+".dat",I,[0,0,0],out)
    st=[o[3] for o in out if o[0]=="stud"]
    hit=set()
    for k,b,m,t in out:
        if k!="cyl": continue
        r=[math.sqrt(sum(m[i][c]**2 for i in range(3))) for c in (0,1,2)]
        if abs(r[0]-6)<.05 and abs(r[2]-6)<.05 and abs(r[1]-4)<.05:
            # both ends of the cylinder: a stud's base may be either
            e=[t[i]+m[i][1] for i in range(3)]
            if any(min(math.dist(s,t),math.dist(s,e))<1 for s in st): continue
            hit.add((b,tuple(round(v,1) for v in t),tuple(round(v,1) for v in e)))
    lv={round(s[1],1) for s in st}
    hit={h for h in hit if abs(abs(h[1][1]-h[2][1])-4)<.1 and (max(h[1][1],h[2][1]) in lv or min(h[1][1],h[2][1])<=-3.9)}
    if hit: print(line.strip(), lp.fetch(Z,p+".dat").split("\n")[0][2:60], sorted(hit)[:6], "studs",len(st), sorted(lv)[:4])
