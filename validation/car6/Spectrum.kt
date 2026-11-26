package com.dedanche.sp404companion.core.audio
import kotlin.math.*
fun spectralMetrics(a: FloatArray, rate: Int): String {
 val n=4096; val re=DoubleArray(n); val im=DoubleArray(n)
 for(i in 0 until minOf(n,a.size)) re[i]=a[i]*(0.5-0.5*cos(2*PI*i/(n-1)))
 var j=0
 for(i in 1 until n){var b=n shr 1; while(j and b != 0){j=j xor b;b=b shr 1};j=j xor b;if(i<j){val t=re[i];re[i]=re[j];re[j]=t}}
 var len=2
 while(len<=n){for(k in 0 until n step len) for(i in 0 until len/2){val x=k+i;val y=x+len/2;val t=-2*PI*i/len;val r=re[y]*cos(t)-im[y]*sin(t);val q=re[y]*sin(t)+im[y]*cos(t);re[y]=re[x]-r;im[y]=im[x]-q;re[x]+=r;im[x]+=q};len*=2}
 var sum=0.0;var weighted=0.0
 for(i in 0 until n/2){val e=re[i]*re[i]+im[i]*im[i];sum+=e;weighted+=e*i*rate/n}
 val rms=sqrt(a.sumOf{it.toDouble()*it}/a.size);val centroid=weighted/sum
 check(rms.isFinite() && rms>0 && centroid.isFinite() && centroid in 0.0..rate/2.0)
 return "$rms,$centroid"
}
