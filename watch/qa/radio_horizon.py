"""Draw the watch's sunset radio relay illustration. Run with Python, Pillow,
NumPy and OpenCV. All shapes are in 212 x 204 card coordinates.
"""
from pathlib import Path
import argparse
from math import sin, cos, radians
import random

import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageColor

OUTPUT = Path(__file__).resolve().parents[1] / "src/main/res/drawable-nodpi"
S = 9
W, H = 212 * S, 204 * S
rng = np.random.default_rng(136)
random.seed(243)
choose = random.choice
rnd = random.uniform

ink = "#131518"
iron = "#242b2c"
soot = "#352429"
oxide = "#752f23"
rust = "#b44824"
red = "#ed5924"
gold = "#ffae36"
sun = "#ffdb73"
milk = "#fff2bc"
paper = "#ffe295"


def rgb(c):
    return ImageColor.getrgb(c)


def px(points):
    return [(round(x*S), round(y*S)) for x, y in points]


def path(seq):
    """First point, then straight lines, quadratic or cubic segments."""
    pts = [seq[0]]
    for seg in seq[1:]:
        if len(seg) == 2:
            pts.append(seg)
        else:
            x0, y0 = pts[-1]
            x1, y1, x2, y2, *tail = seg
            for i in range(1, 37):
                t = i / 36
                u = 1 - t
                if tail:
                    x3, y3 = tail
                    pts.append((u**3*x0 + 3*u*u*t*x1 + 3*u*t*t*x2 + t**3*x3,
                                u**3*y0 + 3*u*u*t*y1 + 3*u*t*t*y2 + t**3*y3))
                else:
                    pts.append((u*u*x0 + 2*u*t*x1 + t*t*x2,
                                u*u*y0 + 2*u*t*y1 + t*t*y2))
    return px(pts)


def p(c, *seq):
    d.polygon(path(seq), fill=c)


def l(c, w, *seq):
    d.line(path(seq), fill=c, width=max(1, round(w*S)), joint="curve")


def circle(c, x, y, r):
    d.ellipse(px([(x-r, y-r), (x+r, y+r)]), fill=c)


def punch(c, x, y, length, h, rise=-.13):
    """Tapering dry brush stroke."""
    b = y+rise*length
    p(c, (x,y), (x+length*.2, y+h*.62+(b-y)*.2),
      (x+length, b), (x+length*.65, y-h*.53+(b-y)*.65))


def sky():
    global canvas, d
    stops = [(0,"#902c23"), (30,"#dd4220"), (65,"#f96d1e"), (95,"#ffb52f"),
             (122,"#ffe499"), (157,"#dc4f19"), (204,ink)]
    band = np.array([np.interp(np.arange(H)/S, [i[0] for i in stops],
                               [rgb(i[1])[channel] for i in stops]) for channel in range(3)]).T
    canvas = Image.fromarray(np.repeat(band[:, None, :].astype(np.uint8), W, 1))
    d = ImageDraw.Draw(canvas)
    # Rolled edges of the dust cloud above the rim of the canyon.
    p("#ef6622",(-2,-2),(186,-2),(159,7),(140,8),(149,9),(120,15),(101,20),
      (118,20),(80,26),(61,34),(20,38),(-2,44))
    p("#812922",(-2,-2),(150,-2),(121,6),(98,9),(110,10),(74,17),
      (59,16),(52,23),(40,27),(26,28),(14,33),(-2,32))
    p("#482025",(-2,-2),(111,-2),(67,7),(71,8),(46,11),(34,16),
      (30,16),(32,18),(5,23),(-2,30))
    p(iron,(-2,-2),(58,-2),(27,5),(18,10),(11,9),(-2,16))
    for i in range(22):
        x = rnd(-10,115)
        punch(choose([rust,"#e65b26","#ff8b21",red]), x, rnd(14,43)-x*.18,
              rnd(7,43),rnd(.28,1.15),-.18)
    p("#fc8323",(214,-1),(196,-1),(182,7),(173,6),(159,13),(158,16),
      (140,16),(132,21),(135,21),(120,24),(132,24),(112,29),(134,29),
      (130,32),(154,29),(160,29),(131,39),(146,39),(125,45),(145,44),
      (177,38),(186,44),(215,41))
    p("#a73220",(216,-1),(191,-1),(180,7),(165,10),(160,17),(141,19),
      (134,22),(163,21),(153,25),(181,23),(167,27),(158,32),(135,36),
      (165,35),(171,34),(152,40),(185,38),(214,35))
    p("#452027",(214,-2),(205,-2),(185,7),(180,11),(170,14),(195,12),
      (174,18),(204,15),(199,16),(209,17),(190,21),(185,25),(214,22))
    circle("#ffda62", 109,92,40)
    circle(milk,109,92,37)
    # Wind-stripped cloud bands cut across the setting sun.
    p("#ff9228",(-5,49),(20,39),(29,40),(43,37),(47,41),(104,32),
      (76,40),(92,39),(58,46),(104,43),(82,48),(39,53),(43,55),
      (31,58),(3,60))
    for x,y,s in [(15,61,65),(4,69,32),(49,63,54),(125,56,62),(154,61,51),
                  (91,40,42),(98,35,28),(155,49,36),(62,70,24)]:
        punch(gold, x,y,s,1.6)
        punch(sun, x-6,y+1.1,s*.7,.48)
    p("#d94420",(215,48),(205,49),(199,53),(193,52),(185,58),(171,58),
      (159,64),(130,68),(151,69),(128,73),(153,72),(173,70),(169,72),
      (187,70),(215,73))
    p("#ffb839",(215,63),(201,65),(194,71),(189,69),(183,70),(175,74),
      (157,76),(166,77),(127,81),(158,81),(140,84),(214,80))
    for i in range(22):
        x=rnd(0,165)
        punch(choose([sun,gold,paper,"#ff9a20"]),x,rnd(79,111),rnd(11,54),rnd(.35,2),-.08)


def mesas():
    # Far rim. A row of outcrops, flat-topped buttes and dust haze.
    p("#ed8029",(-2,98),(45,89),(52,96),(59,95),(65,103),(68,103),
      (69,99),(77,98),(78,108),(93,113),(98,117),(116,111),(118,106),
      (124,106),(125,109),(131,107),(133,95),(135,94),(135,89),
      (145,88),(147,94),(148,93),(149,88),(153,89),(154,104),
      (166,95),(188,105),(215,78),(215,158),(-2,158))
    p("#da5b21",(0,91),(32,86),(43,104),(67,108),(70,116),(88,117),
      (91,121),(126,119),(137,115),(141,109),(147,108),(147,96),
      (154,95),(154,90),(158,89),(158,85),(169,84),(170,89),(172,89),
      (174,104),(198,92),(214,88),(214,156),(-2,163))
    punch(gold,24,119,99,4,-.035)
    punch(sun,58,121,54,.8,-.04)
    punch(gold,108,121,48,2,-.06)
    p("#9a3723",(-2,123),(40,100),(54,106),(66,115),(72,114),(75,117),
      (86,118),(96,125),(130,126),(133,121),(143,120),(144,115),(151,113),
      (155,108),(156,94),(160,93),(160,90),(166,90),(167,95),(169,95),
      (168,106),(173,105),(177,102),(214,106),(214,151),(-2,150))
    # Thin, weathered sandstone strata on the two canyon walls.
    p("#ad3920",(-1,66),(12,65),(13,70),(16,71),(16,78),(23,79),
      (27,85),(36,84),(38,91),(44,90),(47,103),(62,115),(0,135))
    p("#f7671c",(215,60),(212,48),(203,49),(200,53),(195,53),(193,60),
      (194,62),(190,64),(189,73),(186,74),(185,84),(176,92),
      (173,103),(163,113),(214,119))
    p("#94331e",(214,51),(204,52),(202,57),(200,72),(199,59),(195,60),
      (196,67),(192,67),(192,77),(190,77),(188,80),(187,90),(179,96),
      (179,104),(163,119),(214,132))
    p(soot,(217,63),(206,64),(204,69),(198,70),(197,82),(192,83),
      (187,101),(175,112),(165,114),(159,120),(214,125))
    for x,y in [(188,76),(190,69),(193,65),(200,57),(195,60),(201,69),
                (148,98),(155,95),(157,100),(135,102),(140,98),(188,82)]:
        punch(choose(["#fc8723","#c6461a",gold]),x-2,y,rnd(6,20),rnd(.5,2))
    # Dust moving along the floor.
    for i in range(17):
        punch(choose([gold,rust,"#f36918"]),rnd(35,138),rnd(121,137),rnd(16,68),rnd(.4,1.8),-.065)


def aerial():
    # Two tensioned lines and a slack coax.
    l(soot,.62,(103,139),(174,30),(220,92))
    l(ink,.85,(170,36),(215,-6))
    l(ink,1.15,(-5,-17),(65,33,133,22,173,27))
    l(ink,.55,(-3,-9),(87,48,138,20,173,28))
    for x,y in [(71,18),(77,20),(127,25)]:
        l(ink,1,(x,y),(x-.7,y+3))
    # Narrow mast on a trussed steel tower. One bright plane faces the sun.
    def top(y): return 171+y*.105
    def legs(y):
        b=top(y)
        a=2.7+(y-31)*.121
        return b-a,b+a
    l(ink,2,(top(8),8),(top(33),33))
    l(milk,.65,(top(8)-.6,8),(top(30)-.6,30))
    for y in [10,16,22]:
        l(red,1.2,(top(y),y),(top(y+3),y+3))
    for y in [13,18]:
        x=top(y)
        l(ink,1,(x-5,y+.6),(x+5,y-.6))
    circle(ink,top(8),8,2.6)
    circle("#ff3b16",top(8),8,1.7)
    circle(milk,top(8)-.3,7.7,.96)
    tiers=[29,39,51,65,82,102,125]
    for i,(y,v) in enumerate(zip(tiers,tiers[1:])):
        a,b=legs(y)
        c,e=legs(v)
        col=milk if i%2 else red
        l(ink,1.3,(a,y),(e,v))
        l(ink,1.1,(b,y),(c,v))
        l(ink,1.8,(a+1.8,y+1),(c+2.5,v+1))
        l(ink,2.5,(a-1,y+.7),(b+1,y-.7))
        l(ink,4.3,(a,y-1),(c,v+1))
        l(ink,4.3,(b,y-1),(e,v+1))
        l(col,2.05,(a-.2,y),(c-.2,v))
        l(col,1.45,(b-.4,y),(e-.4,v))
        l(ink,.9,(a-1,y),(b+1,y-1))
    for y,w in [(28,9),(52,11),(81,14)]:
        x=top(y)
        p(ink,(x-w,y),(x+w,y-2),(x+w-2,y+2),(x-w+2,y+3))
        l(red if y==52 else milk,.8,(x-w+.5,y+.4),(x+w-3,y-1))
        l(ink,.7,(x-w+.5,y),(x-w,y-4),(x+w-.3,y-6),(x+w,y-2))
        for off in [-w/2,0,w/2]:
            l(ink,.7,(x+off,y),(x+off-.2,y-5))
    # Broadcast panels and their steel hangers.
    for x,y in [(164,19),(181,18),(160,39)]:
        l(ink,1,(x,y+4),(top(y),y+4))
        p(ink,(x-1,y),(x+3,y-1),(x+4,y+10),(x,y+11))
        l(milk,1.55,(x+.55,y+.4),(x+1.45,y+9))
    # Torn streamer caught on a railing.
    p(ink,(172,54),(161,54),(155,58),(143,55),(137,58),(151,59),
      (157,62),(167,56),(172,57))
    p(red,(169,54.4),(162,55),(155,58.8),(143,56.3),(140,57.3),(150,58.2),
      (156,60.8),(166,55.6),(170,56))


def dish():
    # Tower base, hinge, motor housing and suspended cable runs.
    l(ink,1.65,(-6,73),(12,111,24,113,29,84))
    l(ink,.85,(-5,68),(12,103,16,107,30,86))
    p(ink,(16,119),(21,89),(31,80),(40,117))
    p(iron,(29,90),(37,114),(28,114))
    p(rust,(32,89),(39,109),(37,109))
    l(milk,.9,(31,87),(37,105))
    l(ink,2.3,(38,79),(42,101),(43,111))
    l(gold,.7,(39,80),(43,103))
    p(ink,(16,89),(24,80),(39,83),(36,93),(21,97))
    circle(ink,24,87,7)
    circle(rust,24,87,4.6)
    circle(ink,24,87,3.4)
    circle(gold,24,87,1.45)
    # Dark steel pan and radial bracing behind its enameled face.
    p(ink,(7.5,29.5),(4,44,4,74,23,84),(37,94,54,89,66,83),(35,53))
    p(iron,(9,42),(7,68,17,82,36,86),(48,89,57,88,62,84))
    for x,y in [(7,48),(14,56),(23,60),(34,70),(45,78),(55,81)]:
        l(ink,2.2,(24,87),(x,y))
        l(oxide,1.05,(25,86),(x+1,y))
    # A foreshortened ellipse, its long axis falling away to the right.
    def point(u,v):
        return (36.4 + u*.698 + v*.682, 56.8 + u*.676 - v*.732)
    def rim(a,b,r,q,du=0,dv=0):
        return [point(r*cos(radians(t))+du,q*sin(radians(t))+dv) for t in np.linspace(a,b,100)]
    p(ink,*rim(0,360,42.5,14.7))
    p(milk,*rim(0,360,40.9,12.85))
    p(soot,*rim(0,360,39.8,11.85))
    p("#c05b30",*rim(9,174,39,10),*rim(201,341,36,7))
    p(paper,*rim(8,176,38,6,0,-3.4),*rim(193,347,38,8,0,-3.4))
    p(milk,*rim(194,335,36.5,7.8,0,-3.1),*rim(344,222,37,4.4,0,-2.2))
    l(soot,.72,*rim(150,376,23,6.8,0,-1))
    l(soot,.52,*rim(18,178,23,6.8,0,-1))
    p(rust,*rim(0,360,12,3.2,0,-1.25))
    p(soot,*rim(0,360,9,2.4,0,-.8))
    # Enamel panel seams.
    for t in range(15,180,20):
        u=39*cos(radians(t))
        v=11.8*sin(radians(t))
        l(soot,.55,point(u,v),(*point(.8*u,-.4*v),*point(u,-v)))
    for t in range(192,360,11):
        circle(ink,*point(40.6*cos(radians(t)),13*sin(radians(t))),.58)
    # Three struts, the feed horn and its trailing wire.
    for x,y in [point(-32,-5),point(3,-7),point(32,-3)]:
        l(ink,1.65,(x,y),(58,32))
    l(ink,.8,(55,30),(59,42,58,66,48,80))
    p(ink,(50,33),(59,25),(65,30),(56,39))
    p(oxide,(53,33),(59,27),(62,30),(56,36))
    l(milk,1.1,(53,33),(59,28))
    l(ink,1.7,(49,32),(57,40))
    l(ink,1.7,(57,25),(65,32))
    l(ink,2,(61,28),(65,23))


def ground():
    p(soot,(-4,119),(50,107),(63,116),(73,118),(77,121),(87,122),
      (103,131),(112,132),(123,127),(134,125),(137,121),(147,119),
      (158,111),(179,105),(214,82),(214,175),(-4,178))
    p(iron,(-2,111),(48,112),(55,121),(61,121),(78,126),(92,134),
      (118,137),(130,132),(141,126),(146,127),(166,116),(213,90),
      (215,174),(0,176))
    # Jagged tongues of backlight on exposed shale.
    p(oxide,(134,130),(142,122),(150,119),(153,114),(165,111),(168,108),
      (181,103),(179,106),(167,111),(171,111),(155,116),(147,122),
      (143,122))
    p(rust,(138,125),(150,117),(158,114),(154,117),(149,118))
    p(rust,(3,107),(6,106),(16,107),(22,105),(33,106),(51,108),(72,117),
      (56,112),(51,112),(28,109))
    # Broken silhouettes of a row of utility poles.
    poles=[(-4,79,11),(53,92,7),(76,111,4.5),(97,124,2.5),(125,115,3.4),
           (151,91,6.4),(205,63,11),(230,49,11)]
    for (x,y,w),(a,b,f) in zip(poles,poles[1:]):
        for j in [-.62,.65]:
            u=x+w*j
            v=a+f*j
            sag=abs(u-v)*.35
            l(ink,.28+w*.072,(u,y+4),((u+v)/2,(y+b)/2+4+sag,v,b+4))
        l(ink,w*.43,(x,y),(x+w*.55,144))
        l(ink,w*.24,(x-w,y+5),(x+w,y+3))
        l(ink,w*.17,(x-w*.82,y+9),(x+w*.85,y+7))
        for j in [-.84,-.55,.6,.86]:
            l(ink,w*.17,(x+w*j,y+5-j),(x+w*j,y+4-j-w*.24))
    # Uneven corrugated roof, braces and an outbuilding.
    p(ink,(-2,103),(14,103),(14,108),(43,104),(53,110),(50,112),
      (50,122),(57,120),(57,123),(62,123),(65,128),(78,130),
      (85,136),(102,137),(107,140),(116,137),(125,136),(137,131),
      (147,131),(159,120),(161,120),(164,116),(177,114),(181,109),
      (190,108),(194,96),(214,92),(214,210),(-2,210))
    p(iron,(2,112),(44,107),(44,118),(25,117),(27,122),(-1,126))
    l(rust,1.35,(9,110),(43,105),(48,108))
    l(gold,.75,(13,109),(41,105))
    for i in range(7):
        x=17+i*3.7
        l(ink,1.25,(x,111-i*.38),(x+1,122))
    for i in [0,1,2]:
        x=28+i*4.2
        p(gold if i else red,(x,112),(x+2.6,111.7),(x+2.6,115),(x+.4,115.3))
    # A sunlit edge on the nearest eroded outcrop.
    p(iron,(214,98),(203,101),(196,108),(183,111),(181,115),(173,116),
      (158,128),(175,123),(181,118),(184,121),(192,117),(202,120),(212,112))
    p(oxide,(205,100),(198,102),(191,107),(182,109),(181,113),(172,115),
      (166,119),(180,116),(188,112),(184,112),(193,108),(197,109))
    p(red,(200,101),(191,106),(181,109),(180,111),(193,107))
    p(rust,(159,120),(185,112),(171,117),(172,118),(162,119),(154,124))
    p(ink,(181,110),(173,104),(181,107),(175,99),(182,106),(181,95),
      (184,104),(186,97),(186,105),(191,99),(188,106),(195,103),(184,111))
    # Floor of the valley tapers to a winding stripe of reflected light.
    p(rust,(83,130),(117,130),(104,132),(121,135),(112,137),(106,137),
      (116,135),(96,132),(104,131))
    punch(gold,90,130,24,1,-.02)
    punch(red,96,136,17,.65,-.1)
    for i in range(39):
        x=rnd(0,212)
        y=143-abs(x-110)*.28+rnd(-3,12)
        punch(choose([iron,soot,oxide,rust,ink]),x,y,rnd(2,14),rnd(.4,2.5),-.1)
    for i in range(15):
        x=choose([rnd(0,76),rnd(131,212)])
        y=rnd(113,141)
        punch(choose([red,gold,rust]),x,y,rnd(.8,4.5),rnd(.4,1.2),-.44)


def finish():
    # Irregularities in the plate edge. Keep architectural lines legible
    # even at native watch size.
    y,x = np.indices((H,W),np.float32)
    def n(step):
        noise=rng.normal(size=(int(H/step)+1,int(W/step)+1)).astype(np.float32)
        return cv2.resize(noise,(W,H),interpolation=cv2.INTER_CUBIC)
    def shift():
        return .48*n(6)+.78*n(22)+.28*n(1)
    plate=cv2.remap(np.array(canvas),x+shift(),y+shift(),cv2.INTER_LINEAR,
                    borderMode=cv2.BORDER_REPLICATE).astype(np.float32)
    # Coarse half-tone with dots falling away at the horizon.
    screen=(np.cos((x+y*.48)*.273)+np.cos((y-x*.48)*.273))
    v=np.clip(1-y/(S*87)+n(150)*.27,0,1)
    mask=(screen>2.1-v*1.5)*(plate[:,:,0]>60)
    plate*=1-.35*mask[:,:,None]
    paper_grain=n(1)*6+n(3)*2.7+n(24)*.8
    plate+=paper_grain[:,:,None]
    return Image.fromarray(np.clip(plate,0,255).astype(np.uint8)).resize(
        (636,612), Image.Resampling.LANCZOS)


def ink_tile():
    # Generate alpha at 4x density so individual dots survive downsampling.
    # The noise tiles and both screen axes repeat every 192 by 128 pixels.
    scale=4
    h,w=128*scale,192*scale
    fields=np.random.default_rng(891)
    random.seed(4221)
    y,x=np.indices((h,w),np.float32)
    x/=w
    y/=h

    def periodic(nx,ny):
        lattice=fields.normal(size=(ny,nx)).astype(np.float32)
        return cv2.remap(lattice, nx*x, ny*y, cv2.INTER_CUBIC,
                         borderMode=cv2.BORDER_WRAP)

    roll=periodic(4,3)
    crease=periodic(9,8)
    tooth=periodic(67,54)
    grit=periodic(204,148)
    dots=np.cos(2*np.pi*(42*x+14*y))+np.cos(2*np.pi*(28*y-21*x))
    amount=np.clip(.49+.42*roll+.22*crease+.08*tooth,0,1)
    dots=dots>2.06-1.78*amount
    dark=(dots*(22+43*amount)
          +np.maximum(0,grit+tooth*.7-.68)*11
          +(tooth+.33*crease+.3*grit>1.9)*22)
    light=(np.maximum(0,-grit*.68-tooth*.45-.62)*9
           +(tooth+.34*crease+.25*grit<-1.85)*14)

    # Torn ink filaments. Duplicate strokes that meet a tile edge.
    def scratches(amount):
        mask=Image.new("L",(w,h))
        brush=ImageDraw.Draw(mask)
        for _ in range(amount):
            ox,oy=rnd(0,192),rnd(0,128)
            length=rnd(3,30)
            depth=rnd(.25,1.3)
            rise=rnd(-.34,-.10)
            points=[(0,0),(.16,.67),(.43,.08),(.65,.26),(1,0),
                    (.83,-.12),(.71,-.24),(.32,-.1),(.24,-.42)]
            value=random.randrange(23,62)
            for dx in [0,-192]:
                for dy in [0,128]:
                    brush.polygon([(round((ox+dx+u*length)*scale),
                                    round((oy+dy+v*depth+u*length*rise)*scale))
                                   for u,v in points],fill=value)
        return np.asarray(mask)
    dark+=scratches(43)*(grit>-.9)
    light+=scratches(29)*(grit<1.2)*.62
    coverage=np.clip(dark-light,-38,76)
    alpha=np.abs(coverage).astype(np.uint8)
    rgba=np.empty((h,w,4),np.uint8)
    rgba[:,:,:3]=np.where(coverage[:,:,None]>=0,rgb("#110e0d"),rgb("#ffe9ac"))
    rgba[:,:,3]=alpha
    # BOX uses a fixed footprint, avoiding seams at the texture boundary.
    return Image.fromarray(rgba).resize((192,128),Image.Resampling.BOX)


if __name__ == "__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--proof",type=Path,help="Write PNG proofs to this directory")
    args=parser.parse_args()
    sky()
    mesas()
    aerial()
    dish()
    ground()
    final=finish()
    tile=ink_tile()
    if args.proof:
        args.proof.mkdir(parents=True,exist_ok=True)
        tile.save(args.proof/"radio_ink.png")
        final.save(args.proof/"radio_horizon.png")
        final.resize((212,204),Image.Resampling.LANCZOS).save(args.proof/"radio_horizon_small.png")
    else:
        OUTPUT.mkdir(parents=True,exist_ok=True)
        final.save(OUTPUT/"radio_horizon.webp",quality=96,method=6)
        tile.save(OUTPUT/"radio_ink.webp",lossless=True,method=6)
