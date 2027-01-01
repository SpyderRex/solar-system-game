import mesh,glob,os,sys,logging
logging.disable(50); G='/home/claude/solar/git_nasa-3d-resources/3D Models/'; W='/home/claude/solar/work/mesh/'; k,p,n=sys.argv[1:4]
if k=='rock':
    f=p; b=os.path.basename(f)[:-5]; print(b,mesh.rock(f,W+'r_'+b+'.msh',n=int(n)))
else:
    f=p if p[0]=='/' else [x for x in glob.glob(G+p) if x.endswith('.glb')][0]; print(k,mesh.craft(f,W+k+'.msh',int(n)),os.path.getsize(W+k+'.msh')//1024,'KB')
