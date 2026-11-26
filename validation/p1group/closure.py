import csv, math, pathlib, statistics
p=pathlib.Path(__file__).parent
for engine,expected in [('VA',1152),('FM',608),('ADD',672),('808',832),('CHP',416)]:
 rows=[]
 for seed in (17,91):
  name=f'808-final-{seed}.csv' if engine=='808' else f'fresh-CHP-{seed}.csv' if engine=='CHP' else f'final-{engine}-{seed}.csv'
  with (p/name).open() as f: rows.extend(csv.DictReader(f))
 assert len(rows)==expected
 assert len({(r['genre'],r['seed'],r['pad']) for r in rows})==expected
 for r in rows:
  peak,rms,c,u=map(float,(r['peak'],r['rms'],r['centroid_hz'],r['upper_band_fraction']))
  assert all(map(math.isfinite,(peak,rms,c,u))) and 0<rms<=peak<32767 and 0<=c<=24000 and 0<=u<=1
 print(engine,len(rows),'peak',max(int(r['peak']) for r in rows),'median centroid Hz',round(statistics.median(float(r['centroid_hz']) for r in rows),2),'max upper fraction',max(float(r['upper_band_fraction']) for r in rows))
