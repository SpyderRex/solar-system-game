"""Finer steps for spacecraft while they pass or circle planets."""
import sys,json; sys.argv=['x','x','/tmp']; exec(open('jpl.py').read().split("if sys.argv[1]=='moons'")[0])
L=[('Voyager 1',-31,'1979-02-15','1979-03-20','2 h'),('Voyager 1',-31,'1980-11-05','1980-11-20','1 h'),('Voyager 2',-32,'1979-06-25','1979-07-25','2 h'),('Voyager 2',-32,'1981-08-18','1981-09-04','1 h'),('Voyager 2',-32,'1986-01-16','1986-02-01','1 h'),('Voyager 2',-32,'1989-08-17','1989-09-03','1 h'),('Pioneer 10',-23,'1973-11-25','1973-12-15','2 h'),('Pioneer 11',-24,'1974-11-25','1974-12-12','1 h'),('Pioneer 11',-24,'1979-08-25','1979-09-08','1 h'),('New Horizons',-98,'2007-02-20','2007-03-10','2 h'),('New Horizons',-98,'2015-07-08','2015-07-20','1 h'),('New Horizons',-98,'2018-12-28','2019-01-04','1 h'),('Cassini',-82,'2000-12-15','2001-01-15','6 h'),('Cassini',-82,'2004-06-10','2017-09-15','6 h'),('Galileo',-77,'1995-12-01','2003-09-21','6 h'),('Hayabusa2',-37,'2026-07-01','2026-07-09','1 h'),('Lucy',-49,'2023-10-30','2023-11-04','1 h'),('Lucy',-49,'2025-04-17','2025-04-24','1 h')]
out=[]
for n,i,a,b,s in L:
    r,h=table(i,'500@10',a,b,s,'VECTORS'); print(n,a,len(r) if r else h[-200:],flush=True)
    if r: out.append((n,r))
json.dump(out,open('/home/claude/solar/jpl/flybys.json','w'))
