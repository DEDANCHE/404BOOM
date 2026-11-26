import numpy as np,csv
from pathlib import Path
from scipy.signal import find_peaks,resample_poly
p=Path(__file__).parent
rows=[]
for file in sorted(p.glob('p-*.f32')):
 _,r,f,q=file.stem.split('-');r=int(r);f=float(f);q=float(q)
 x=np.fromfile(file,dtype='<f4'); assert np.isfinite(x).all()
 peaks=find_peaks(abs(x))[0]; a=abs(x[peaks]); mask=(a>a.max()*0.001)&(peaks>0); t=peaks[mask]/r
 tau=-1/np.polyfit(t,np.log(a[mask]),1)[0]
 g=np.tan(np.pi*f/r); pole=(1+g*(-1/(2*q)+1j*np.sqrt(1-1/(4*q*q))))/(1-g*(-1/(2*q)+1j*np.sqrt(1-1/(4*q*q))))
 expected=-1/r/np.log(abs(pole)); hz=np.angle(pole)*r/(2*np.pi)
 spec=abs(np.fft.rfft(x,n=r*8)); measured=np.argmax(spec)/8
 rows.append([r,f,q,measured,hz,tau,expected,tau/(q/(np.pi*f))])
 assert abs(tau/expected-1)<.06 and abs(measured/f-1)<.01
with open(p/'resonators.csv','w') as out:
 w=csv.writer(out);w.writerow(['rate','target_hz','q','fft_peak_hz','pole_hz','measured_tau','digital_tau','analog_tau_ratio']);w.writerows(rows)
comparisons=[]
for file in sorted(p.glob('48000-*.f32')):
 x=np.fromfile(file,dtype='<f4');y=resample_poly(np.fromfile(p/file.name.replace('48000-','96000-'),dtype='<f4'),1,2); n=min(len(x),len(y));x=x[:n];y=y[:n]; a=abs(np.fft.rfft(x*np.hanning(n)));b=abs(np.fft.rfft(y*np.hanning(n))); hz=np.fft.rfftfreq(n,1/48000); m=hz<20000
 comparisons.append([file.stem, float(np.dot(a[m],b[m])/(np.linalg.norm(a[m])*np.linalg.norm(b[m]))),float(20*np.log10(np.linalg.norm(y)/np.linalg.norm(x)))])
with open(p/'rate-comparison.csv','w') as out:
 w=csv.writer(out);w.writerow(['patch','spectral_cosine','rms_delta_db']);w.writerows(comparisons)
print(len(rows),min(x[-1] for x in rows),max(x[-1] for x in rows));print(len(comparisons),min(x[1] for x in comparisons),max(x[1] for x in comparisons))
