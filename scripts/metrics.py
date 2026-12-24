from pathlib import Path
from statistics import median
for name in ['sync60','fhd','fhd60','gpu2']:
    rows=[list(map(int,s.split())) for s in (Path(__file__).resolve().parents[1]/'outputs'/name/'timing.txt').read_text().splitlines()]
    print(name, 'unique PTS:',len({x[1] for x in rows}), 'median ms:',median(x[4] for x in rows)/1000)
