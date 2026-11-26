import numpy as np, csv
from pathlib import Path
p=Path(__file__).parent
rows=[]
for f in sorted(p.glob('*.f32')):
 r,g,e=f.stem.split('-',2); r=int(r); x=np.fromfile(f,dtype='<f4').astype(float); assert np.isfinite(x).all()
 s=abs(np.fft.rfft(x*np.hanning(len(x))))**2; hz=np.fft.rfftfreq(len(x),1/r); total=s.sum(); assert total>0
 rows.append(dict(rate=r,geometry=g,exciter=e,peak_hz=round(hz[np.argmax(s)],2),centroid_hz=round((hz*s).sum()/total,2),above_20k_db=round(10*np.log10(max(s[hz>=20000].sum()/total,1e-30)),2),tail_db=round(20*np.log10(max(np.sqrt(np.mean(x[-len(x)//10:]**2))/np.sqrt(np.mean(x**2)),1e-15)),2)))
with open(p/'spectral.csv','w') as f:
 w=csv.DictWriter(f,fieldnames=rows[0]);w.writeheader();w.writerows(rows)
print(len(rows)); print(min(a['peak_hz'] for a in rows),max(a['peak_hz'] for a in rows)); print(min(a['above_20k_db'] for a in rows),max(a['above_20k_db'] for a in rows)); print(min(a['tail_db'] for a in rows),max(a['tail_db'] for a in rows))
