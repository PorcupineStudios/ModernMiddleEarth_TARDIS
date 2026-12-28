"""Wiring rules as a tiny simulator. Each example is one circuit, used both to test and to draw."""
ON=15
def on(v): return v is not None and v>=1
class Part:
    def __init__(s,kind,**k): s.kind=kind; s.k=k; s.mem=0; s.prev=False
    def step(s,i,dt):
        k=s.kind; g=lambda n,d=None: i[n] if i.get(n) is not None else s.k.get(n,d)
        if k=='both': return ON if on(g('A')) and on(g('B')) else 0
        if k=='either': return ON if on(g('A')) or on(g('B')) else 0
        if k=='xor': return ON if on(g('A'))!=on(g('B')) else 0
        if k=='not': return 0 if on(g('A')) else ON
        if k=='above':
            v=g('A',0); s.mem = 1 if v>=s.k['on'] else 0 if v<=s.k['off'] else s.mem; return ON*s.mem
        if k=='pick': return g('B',0) if on(g('Pick')) else g('A',0)
        if k=='hold':
            if on(g('Set')): s.mem=1
            if on(g('Clear')): s.mem=0
            return ON*s.mem
        if k=='timer':
            t=on(g('A')); 
            if t and not s.prev: s.mem=s.k['sec']
            s.prev=t; out=ON if s.mem>1e-9 else 0; s.mem=max(0,s.mem-dt); return out
        if k=='smaller': return min(g('A',ON),g('B',ON))
        if k=='add': return g('A',0)+g('B',0)
        if k=='scale': return g('A',0)*s.k['by']
        if k=='match': 
            v=g('A'); return ON if v and s.k['tag'] in v else 0
class Circuit:
    """parts in signal order; wires: (from, to part, port). An input takes one wire only."""
    def __init__(s,parts,wires):
        s.p=parts; s.w=wires; seen=set()
        for a,b,port in wires:
            assert (b,port) not in seen,f'two wires on {b}.{port}'; seen.add((b,port))
    def run(s,src,dt=.05):
        v=dict(src)
        for n,p in s.p.items(): v[n]=p.step({port:v.get(a) for a,b,port in s.w if b==n},dt)
        out={}
        for a,b,port in s.w:
            if b not in s.p: out[b]=v.get(a)
        return out,v
P=Part
def lamp(): return Circuit({'above':P('above',on=12,off=9)},[('heat','above','A'),('above','lamp','A')])
def cooler(): return Circuit({'above':P('above',on=12,off=9),'timer':P('timer',sec=3),'either':P('either')},[('heat','above','A'),('button','timer','A'),('above','either','A'),('timer','either','B'),('either','cooler','A')])
def clear(): return Circuit({'both':P('both')},[('doors','both','A'),('dim','both','B'),('both','clear','A')])
def governor(): return Circuit({'above':P('above',on=12,off=9),'pick':P('pick',A=15,B=6),'smaller':P('smaller')},[('heat','above','A'),('above','pick','Pick'),('throttle','smaller','B'),('pick','smaller','A'),('smaller','engine','A')])
def crew(): return Circuit({'pick1':P('pick'),'pick2':P('pick')},[('solo','pick1','A'),('eng','pick1','B'),('mode','pick1','Pick'),('auto','pick2','A'),('valve','pick2','B'),('mode','pick2','Pick'),('pick1','throttle','A'),('pick2','cool','A')])
def coord(): return Circuit({'s64':P('scale',by=64),'s8':P('scale',by=8),'add1':P('add'),'add2':P('add'),'neg':P('scale',by=-1),'pick':P('pick')},
 [('d1','s64','A'),('d2','s8','A'),('s64','add1','A'),('s8','add1','B'),('add1','add2','A'),('d3','add2','B'),('add2','neg','A'),('add2','pick','A'),('neg','pick','B'),('sign','pick','Pick'),('pick','x','A')])
def tele(): return Circuit({'match':P('match',tag='food')},[('scan','match','A'),('match','allow','A')])
def panel():
    """the medium logic panel in the breadboard picture: governor, cooler, launch check and lamp share one Above"""
    return Circuit({'above':P('above',on=12,off=9),'pick':P('pick',A=15,B=6),'smaller':P('smaller'),'timer':P('timer',sec=3),'either':P('either'),'both':P('both')},
     [('heat','above','A'),('above','pick','Pick'),('above','either','A'),('above','lamp','A'),('pick','smaller','A'),('throttle','smaller','B'),('smaller','thr','A'),('button','timer','A'),('timer','either','B'),('either','cooler','A'),('doors','both','A'),('dim','both','B'),('both','clear','A')])
SIZES={'small':(4,2,4),'medium':(8,4,12),'large':(16,8,32)}
def use(c):
    src={a for a,b,p in c.w if a not in c.p}; dst={b for a,b,p in c.w if b not in c.p}; return len(src),len(dst),len(c.p)
def fits(c): return next(n for n,z in SIZES.items() if all(a<=b for a,b in zip(use(c),z)))
def heat_step(h,t,cooler,dt):
    """toy engine for the examples only: h in %, t = throttle 0-15"""
    return max(0,min(100,h+((t/15)**2*6-2-(12 if cooler else 0))*dt))
if __name__=='__main__':
    lv=lambda h:int(h*15/100)
    c=lamp(); tr=[c.run({'heat':h})[0]['lamp'] for h in (0,11,12,10,9,11)]; assert tr==[0,0,15,15,0,0],tr; print('lamp',tr)
    c=clear(); r={(a,b):c.run({'doors':a,'dim':b})[0]['clear'] for a in(0,15) for b in(0,15)}; assert r=={(0,0):0,(0,15):0,(15,0):0,(15,15):15}; print('clear',r)
    c=governor(); f=lambda h,t:c.run({'heat':h,'throttle':t})[0]['engine']; seq=[f(5,15),f(12,15),f(10,15),f(12,4),f(9,15)]; assert seq==[15,6,6,4,15],seq; print('governor',seq)
    c=crew(); s=dict(solo=8,eng=13,auto=0,valve=10); a=c.run({**s,'mode':0})[0]; b=c.run({**s,'mode':15})[0]; assert a=={'throttle':8,'cool':0} and b=={'throttle':13,'cool':10}; print('crew',a,b)
    c=coord(); q=lambda a,b,d,s:c.run(dict(d1=a,d2=b,d3=d,sign=s))[0]['x']; assert (q(6,4,4,0),q(6,4,4,15),q(7,7,7,0),q(0,0,0,0))==(420,-420,511,0); print('coord',q(6,4,4,0),q(7,7,7,0))
    assert sorted({q(a,b,d,0) for a in range(8) for b in range(8) for d in range(8)})==list(range(512))
    c=tele(); assert c.run({'scan':{'item','food'}})[0]['allow']==15 and c.run({'scan':{'item'}})[0]['allow']==0 and c.run({'scan':None})[0]['allow']==0
    # cooler: a held button gives one 3 s burst; heat alone turns it on at 80 % and off at 60 %
    c=cooler(); on_t=sum(on(c.run({'heat':0,'button':ON if t<100 else 0})[0]['cooler']) for t in range(200))*.05; assert abs(on_t-3)<.051,on_t; print('burst s',on_t)
    c=cooler(); h=0; sw=[]; last=0
    for i in range(20*60):
        o=c.run({'heat':lv(h),'button':0})[0]['cooler']
        if o!=last: sw.append((round(i*.05,1),'on' if o else 'off',round(h))); last=o
        h=heat_step(h,15,o,.05)
    print('auto cooler at full throttle',sw[:5])
    h=0; t0=None
    for i in range(20*60):
        h=heat_step(h,15,0,.05)
        if h>=100: t0=i*.05; break
    print('no cooling: overload after',t0)
    c=governor(); h=0; sp=[]; hm=0
    for i in range(20*120):
        t=c.run({'heat':lv(h),'throttle':15})[0]['engine']; h=heat_step(h,t,0,.05); hm=max(hm,h); sp.append(t)
    print('governor max heat',round(hm,1),'mean throttle',round(sum(sp)/len(sp),1))
    print('steady level', [t for t in range(16) if (t/15)**2*6<=2][-1]); 
    print({f.__name__:(use(f()),fits(f())) for f in (lamp,clear,cooler,governor,crew,coord,tele,panel)})
    x=Circuit({'x':P('xor')},[('a','x','A'),('b','x','B'),('x','o','A')]); assert [x.run({'a':a,'b':b})[0]['o'] for a,b in ((0,0),(15,0),(0,15),(15,15))]==[0,15,15,0]
    v=dict(heat=13,throttle=15,button=0,doors=15,dim=15); a=panel().run(v)[0]; assert a=={'lamp':15,'thr':6,'cooler':15,'clear':15},a
    a=panel().run({**v,'heat':5})[0]; assert a=={'lamp':0,'thr':15,'cooler':0,'clear':15},a; print('ALL OK')
