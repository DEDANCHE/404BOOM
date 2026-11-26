import csv,math,pathlib
p=pathlib.Path(__file__).parent
prefix={'MDL':'mdl-final','LAT':'group-spectrum-LAT','ASI':'final-ASI','PRC':'fresh-PRC','AFR':'fresh-AFR','MLT':'fresh-MLT'}
with (p/'acceptance-matrix.csv').open('w') as f:
 w=csv.writer(f);w.writerow(['engine','count','max_peak','max_upper_fraction']);total=0
 for e,pre in prefix.items():
  rows=[r for s in (17,91) for r in csv.DictReader((p/f'{pre}-{s}.csv').open())]; assert len({(r['genre'],r['seed'],r['pad']) for r in rows})==len(rows)
  for r in rows:
   assert r['engine']==e and 0<int(r['peak'])<32767 and float(r['rms'])>0 and all(math.isfinite(float(r[k])) for k in ('rms','centroid_hz','upper_band_fraction'))
  w.writerow([e,len(rows),max(int(r['peak']) for r in rows),max(float(r['upper_band_fraction']) for r in rows)]);total+=len(rows)
 assert total==3392
print(total,'PASS')
