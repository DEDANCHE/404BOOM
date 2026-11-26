import numpy as np
import sys
rate=int(sys.argv[1]); count=0; worst=0; capped=0
for f in np.geomspace(20,rate*.45,150):
 for q in np.geomspace(.5,4000,150):
  g=np.tan(np.pi*f/rate); decay=np.pi*f/(rate*q); raw=(1+g*g)*np.tanh(decay)/g; k=min(raw,2); a=1/(1+g*(g+k)); b=g*a; c=g*b
  M=np.array([[2*a-1,-2*b],[2*b,1-2*c]])
  radius=max(abs(np.linalg.eigvals(M))); assert radius<1,(f,q,radius)
  if raw<2: worst=max(worst,abs(-np.log(radius)/decay-1))
  else: capped+=1
  count+=1
print(f'{rate}: {count} stable pole pairs; uncapped maximum relative decay error {worst:.9g}; capped {capped}')
# Linear interpolation of state matrices, equivalent to coefficient interpolation.
rng=np.random.default_rng(17); worst=0
for _ in range(10000):
 matrices=[]
 for j in range(2):
  f=np.exp(rng.uniform(np.log(20),np.log(rate*.45))); q=np.exp(rng.uniform(np.log(.5),np.log(4000))); g=np.tan(np.pi*f/rate); k=min((1+g*g)*np.tanh(np.pi*f/(rate*q))/g,2); a=1/(1+g*(g+k)); b=g*a; c=g*b; matrices.append(np.array([[2*a-1,-2*b],[2*b,1-2*c]]))
 for t in (.25,.5,.75):
  radius=max(abs(np.linalg.eigvals((1-t)*matrices[0]+t*matrices[1]))); assert radius<1; worst=max(worst,radius)
print(f'{rate}: 30000 interpolated matrices stable; maximum radius {worst:.12f}')
