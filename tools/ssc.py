"""Reads Celestia's catalog files."""
import re
C='/home/claude/solar/git_CelestiaContent/data/'
def tok(s):
    return [m[0] for m in re.finditer(r'"[^"\n]*"|#[^\n]*|[{}\[\]]|<[^>\n]*>|[^\s{}\[\]"<>#]+',s) if m[0][0]!='#']
def val(t,i):
    x=t[i]
    if x=='{':
        d={}; i+=1
        while t[i]!='}':
            k=t[i]; i+=1; u=None
            if t[i][0]=='<': u=t[i]; i+=1
            v,i=val(t,i); d[k]=v if u is None else (v,u)
        return d,i+1
    if x=='[':
        a=[]; i+=1
        while t[i]!=']': v,i=val(t,i); a.append(v)
        return a,i+1
    if x[0]=='"': return x[1:-1],i+1
    try: return float(x),i+1
    except ValueError: return x,i+1
def load(f):
    t=tok(open(C+f+'.ssc').read()); i=0; o=[]
    while i<len(t):
        kind='Body'
        while t[i][0]!='"': kind=t[i]; i+=1
        n=t[i][1:-1]; p=t[i+1][1:-1]; i+=2
        while t[i]!='{': i+=1
        v,i=val(t,i); o.append((kind,n,p,v))
    return o
