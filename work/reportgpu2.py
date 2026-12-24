import statistics as s
from pathlib import Path
f=Path('outputs/gpu2/timing.txt')
a=[list(map(int,l.split())) for l in f.read_text().splitlines() if len(l.split())==5]
print(len(a),a[0],a[-1])
print('unique',len(set(round(r[1]*60/1000000) for r in a)))
for v in [[x[4] for x in a],[x[2]-x[1] for x in a],[y[3]-x[3] for x,y in zip(a,a[1:])]]:
 print('us median p95 max',s.median(v),sorted(v)[int(len(v)*.95)],max(v))
print('submit minus pts change us',s.median(x[3]-x[1] for x in a[-150:])-s.median(x[3]-x[1] for x in a[1:151]))
from collections import Counter
idx=[round(x[1]*60/1e6) for x in a]
print("missing",sorted(set(range(idx[-1]+1))-set(idx))[:30])
t=set()
for p in f.parent.glob("s[0-9]*.txt"):
 for l in p.read_text(encoding='utf8').splitlines():
  if len(l.split())==3:
   x,y,z=map(int,l.split())
   if 0<y<10**17:t.add(y)
t=sorted(t)
print("display sample",len(t),(t[-1]-t[0])/1e9,(len(t)-1)*1e9/(t[-1]-t[0]),Counter(round((y-x)/16666667) for x,y in zip(t,t[1:])))

