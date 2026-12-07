(function(root){
 "use strict";
 function normalizeWords(input){
  return String(input||"").normalize("NFKC")
   .replace(/[\u064b-\u065f\u0670\u06d6-\u06ed]/g,"")
   .replace(/[أإآٱ]/g,"ا").replace(/ى/g,"ي")
   .replace(/ـ/g,"").replace(/[^\u0621-\u064a\s]/g," ")
   .trim().split(/\s+/).filter(Boolean);
 }
 function compare(expected,heard){
  const a=normalizeWords(expected),b=normalizeWords(heard);
  const n=a.length,m=b.length;
  const dp=Array.from({length:n+1},()=>Array(m+1).fill(0));
  for(let i=n-1;i>=0;i--)for(let j=m-1;j>=0;j--)
   dp[i][j]=a[i]===b[j]?1+dp[i+1][j+1]:Math.max(dp[i+1][j],dp[i][j+1]);
  let i=0,j=0;const missing=[],extra=[];
  while(i<n&&j<m){
   if(a[i]===b[j]){i++;j++;}
   else if(dp[i+1][j]>=dp[i][j+1])missing.push(a[i++]);
   else extra.push(b[j++]);
  }
  while(i<n)missing.push(a[i++]);while(j<m)extra.push(b[j++]);
  return {score:n?Math.round(dp[0][0]/n*100):0,match:dp[0][0],expected:n,missing,extra};
 }
 const api=Object.freeze({compare,normalizeWords});
 if(typeof module!=="undefined"&&module.exports)module.exports=api;
 if(root)root.RihlatTasmiScore=api;
})(typeof window!=="undefined"?window:null);