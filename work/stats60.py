import statistics as s
from pathlib import Path
f=Path('outputs/sync60/timing.txt')
a=[list(map(int,l.split())) for l in f.read_text().splitlines() if len(l.split())==5]
print(len(a),a[0],a[-1])
print('unique',len(set(round(r[1]*30/1000000) for r in a)))
for v in [[x[4] for x in a],[x[2]-x[1] for x in a],[y[3]-x[3] for x,y in zip(a,a[1:])]]:
 print('us median p95 max',s.median(v),sorted(v)[int(len(v)*.95)],max(v))
print('submit minus pts change us',s.median(x[3]-x[1] for x in a[-150:])-s.median(x[3]-x[1] for x in a[1:151]))
for name in ('latency','late'):
 v=[(int(y)-int(x))/1e6 for x,y,z in (l.split() for l in f.with_name(name+'.txt').read_text().splitlines() if len(l.split())==3) if 0<int(y)<10**17]
 print(name,len(v),s.median(v))
