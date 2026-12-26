"""Full-bleed view from the cab of the desert relay station.

Rebuild with Python, NumPy, Pillow and OpenCV. Drawing coordinates correspond
to the watch's 378 x 496 design grid. --proof DIR writes a native-size proof.
"""
import argparse
from pathlib import Path
from math import cos, sin, radians, pi
import random

import cv2
import numpy as np
from PIL import Image, ImageColor, ImageDraw

OUT = Path(__file__).resolve().parents[1] / "src/main/res/drawable-nodpi/radio_call.webp"
S = 4
W, H = 378 * S, 496 * S
r = random.Random(8715)
rnd = r.uniform
pick = r.choice

K = "#101217"
iron = "#28292c"
tin = "#454040"
brown = "#562326"
ox = "#972e1e"
brick = "#c13b1c"
red = "#fa4d17"
amber = "#ff9621"
gold = "#ffca39"
cream = "#fff1b2"
paper = "#ffdb81"
rust = "#ab512a"
dusk = "#372028"


def path(seq):
    vs = [seq[0]]
    for v in seq[1:]:
        if len(v) == 2:
            vs.append(v)
            continue
        x, y = vs[-1]
        a, b, c, f, *t = v
        for i in range(1, 37):
            u = i / 36
            z = 1 - u
            if t:
                vs.append((z**3*x+3*u*z*z*a+3*u*u*z*c+u**3*t[0],
                           z**3*y+3*u*z*z*b+3*u*u*z*f+u**3*t[1]))
            else:
                vs.append((z*z*x+2*u*z*a+u*u*c, z*z*y+2*u*z*b+u*u*f))
    return [(round(x*S), round(y*S)) for x, y in vs]


def p(c, *vs):
    d.polygon(path(vs), fill=c)


def l(c, w, *vs):
    d.line(path(vs), fill=c, width=max(1, round(w*S)), joint="curve")


def o(c, x, y, a, b=None):
    b = b or a
    d.ellipse(path([(x-a, y-b), (x+a, y+b)]), fill=c)


def b(c, x, y, u, v):
    d.rectangle(path([(x, y), (u, v)]), fill=c)


def slash(c, x, y, w, h, slope=-.12):
    end = y + w*slope
    p(c, (x,y),(x+w*.29,y+h*.72+slope*w*.29),(x+w*.46,y+h*.19+slope*w*.46),
      (x+w,end),(x+w*.41,y-h*.48+slope*w*.41))


def sky():
    global canvas, d
    stops = [(0, "#53212b"),(80,"#993122"),(144,"#d63d16"),(175,"#ea4618"),
             (225, "#fe7b18"),(260,"#ffbc27"),(294,"#ffdc69"),(320,"#d7581c"),(496,K)]
    vals = [ImageColor.getrgb(c) for _, c in stops]
    band = np.array([np.interp(np.arange(H)/S, [i for i,_ in stops], z) for z in zip(*vals)]).T
    canvas = Image.fromarray(np.repeat(band[:, None, :].astype(np.uint8), W, 1))
    d = ImageDraw.Draw(canvas)
    # Rays from the gap between the mesas. Angular bands of warm backlight.
    def ray(a, radius):
        return 188+cos(radians(a))*radius, 274+sin(radians(a))*radius
    for a in range(176,365,13):
        a += rnd(-1,1)
        p("#ff861b", ray(a,17), ray(a,332), ray(a+7,332))
        p("#ffb322", ray(a+3,12), ray(a+.7,174), ray(a+7,184))
        p("#ffcf39",ray(a,0),ray(a+2,135),ray(a+6,132))
        p(gold,ray(a+8,22),ray(a+9,218),ray(a+9.4,215))
    o("#ffdf52",188,267,68)
    o("#fff3a9",188,267,61)
    # Wind-sheared storm front. Four irregular banks have distinct silhouettes.
    p("#ffb425",(-5,221),(64,203),(44,202),(121,177),(98,181),(126,168),(160,165),
      (190,157),(243,147),(213,158),(270,145),(247,158),(297,151),(265,165),
      (332,153),(319,160),(382,146),(383,-5),(-5,-5))
    p(red,(-8,205),(62,196),(41,192),(136,171),(109,169),(202,146),(223,146),
      (249,135),(273,138),(246,149),(284,141),(269,151),(305,143),(293,155),
      (385,137),(385,-5),(-6,-5))
    p(ox,(-8,195),(31,187),(22,183),(101,171),(88,170),(120,158),(127,161),
      (163,150),(155,149),(213,136),(198,135),(276,107),(262,120),(301,113),
      (262,133),(315,124),(291,137),(379,124),(382,-6),(-4,-6))
    p(brown,(-5,173),(39,168),(38,161),(100,153),(81,151),(156,131),(125,133),
      (178,115),(206,110),(188,119),(234,108),(241,102),(286,86),(263,100),
      (339,93),(315,110),(379,99),(383,-4),(-4,-4))
    p(dusk,(-3,152),(29,149),(23,142),(66,137),(89,126),(117,122),(111,118),
      (163,111),(152,104),(186,91),(173,90),(245,74),(267,78),(282,69),(320,73),
      (305,82),(379,63),(380,-3),(-4,-3))
    for y,col,c2 in [(115,ox,brown),(99,brown,dusk),(62,iron,K)]:
        x = -12
        while x < 404:
            u = rnd(15,57)
            v = y+15*sin(.027*x)-.09*x+rnd(-8,12)
            o(col,x,v,u,u*.49)
            o(c2,x-u*.18,v-u*.17,u*.94,u*.52)
            x += u*.78
    for i in range(76):
        x,y = rnd(-8,375),rnd(15,173)
        slash(pick([red,ox,rust,brick]),x,y-x*.12,rnd(9,78),rnd(.35,2.1),-.2)
    p("#ff881c",(388,139),(342,159),(317,158),(298,176),(273,174),(247,187),
      (205,197),(243,195),(197,209),(253,204),(230,209),(293,204),(322,211),(381,197))
    p(ox,(384,142),(346,157),(332,156),(308,176),(281,178),(259,185),(283,183),
      (247,193),(298,187),(268,198),(385,181))
    p("#e64618",(-6,210),(22,207),(39,201),(48,204),(77,202),(66,206),
      (134,197),(91,210),(120,210),(86,220),(35,218),(-6,227))
    for x,y,w in [(2,229,132),(51,243,69),(87,227,59),(158,188,55),(73,192,99),
                  (242,211,115),(224,230,93),(262,247,83),(289,264,86),(114,265,99),
                  (201,252,76),(144,245,36),(50,262,145),(130,280,122)]:
        slash(amber,x,y,w,rnd(2,5))
        slash(gold,x+6,y+3,w*.77,1.6)
        slash(cream,x+10,y+4,w*.63,.84)
    for i in range(30):
        slash(pick([gold,amber,paper]),rnd(-15,320),rnd(259,298),rnd(8,63),rnd(.3,2),-.065)


def canyon():
    # Eroded sandstone in receding planes. Bright faces turn toward the sun.
    for z, (base, col, shade, rim) in enumerate([
            (299,"#f17a22","#e7611e",gold),(313,"#df4918","#aa321f",amber),
            (330,"#a5321c","#632427",red),(353,"#582428",dusk,brick)]):
        for sign in [-1,1]:
            x = 186 + sign*(6+z*17)
            while -33 < x < 413:
                y = base - abs(x-189)*(.21+z*.026) + rnd(-6,6)
                w = rnd(20,43)
                t = y - rnd(11,43)*(abs(x-189)/145+.21)
                def pt(u,v):
                    return x+u*w*sign,v
                p(col,pt(-.55,y+15),pt(.1,y+2),pt(.2,y-3),pt(.27,t+5),pt(.36,t+5),
                  pt(.38,t),pt(.8,t-1),pt(.82,t+7),pt(1,t+9),pt(1.2,y),
                  pt(1.55,y+8),pt(1.55,379),pt(-.55,379))
                p(shade,pt(-.13,y+14),pt(.37,y-1),pt(.51,t+4),pt(.56,t+11),
                  pt(.62,t),pt(.8,t),pt(.82,t+7),pt(1,t+9),pt(1.2,y),
                  pt(1.55,y+8),pt(1.55,363),pt(-.13,363))
                p(rim,pt(.22,y-4),pt(.27,t+5),pt(.38,t+4),pt(.44,t),pt(.39,t+8),pt(.32,t+7))
                slash(rim,x+.13*w*sign,t+7,w*.62*sign,1.8,-sign*.12)
                x += sign*w*.82
        for i in range(21):
            slash(pick([rim,shade,col]),rnd(35,280),rnd(base-3,base+10),rnd(7,60),rnd(.55,2),-.035)
    # Two chimney rocks casting long, cool shadows down the faces of the cliffs.
    for side, ox0, oy0, scale in [(1,76,256,.81),(-1,305,248,1.04)]:
        def at(x,y): return (ox0+side*x*scale,oy0+y*scale)
        def rock(c,*pts): p(c, *[at(*pt) for pt in pts])
        rock(amber,(-8,64),(12,48),(14,31),(18,22),(20,4),(24,3),(25,0),
             (41,1),(44,9),(45,23),(47,27),(49,40),(57,46),(59,60),(83,77))
        rock(brick,(-9,70),(11,46),(13,25),(18,22),(19,5),(22,5),(24,1),
             (40,1),(42,12),(43,26),(47,35),(48,43),(67,55),(70,67),(82,77))
        rock(ox,(-9,70),(11,46),(13,25),(18,22),(19,5),(22,5),(24,1),
             (31,1),(32,10),(33,10),(33,32),(38,38),(37,51),(44,54),(48,64))
        rock(brown,(-9,70),(6,52),(16,43),(17,28),(21,27),(24,11),
             (26,33),(23,48),(28,56),(49,62))
        rock("#fc6321",(33,36),(34,14),(36,15),(37,7),(38,30),(44,37),(40,36),(41,44))
        rock(red,(21,22),(22,10),(23,10),(22,19))
        rock(brown,(27,19),(28,12),(27,7),(28,2),(29,2),(30,9))
        rock(amber,(33,2),(41,2),(42,10),(39,4),(26,3))
        rock(ox,(4,57),(35,47),(30,52),(39,49),(43,54),(49,54),(65,66))
        for u,v,n,w in [(12,19,14,1),(14,27,22,1),(28,29,13,1.5),(22,15,16,1),
                        (25,45,27,2),(5,50,36,1.3),(39,55,34,2.3),(14,41,24,1)]:
            slash(pick([red,brick,ox]),*at(u,v),n*side,w,-.08*side)
    # Road at the foot of the mesas takes two bends before reaching us.
    p(ox,(180,297),(204,297),(171,304),(240,316),(204,349),(249,374),
      (93,375),(98,351),(213,316),(153,304))
    p(red,(189,296),(198,296),(165,304),(235,315),(176,342),(126,370),
      (103,363),(145,345),(217,316),(157,304))
    p(amber,(189,296),(196,296),(164,304),(227,316),(138,350),(214,316),(156,304))
    slash(gold,139,297,84,1.4,-.024)
    slash(amber,151,305,30,1.1,-.03)
    slash(amber,151,336,43,1,-.2)
    # Power lines run down to the road.
    for sign in [-1,1]:
        prev = None
        for delta, y, half in [(28,293,4),(62,276,7),(96,247,11),(162,213,19),(218,163,25)]:
            x=188+delta*sign
            l(dusk,half*.39,(x,y),(x+half*.8*sign,361))
            l(dusk,half*.25,(x-half,y+half*.6),(x+half,y+half*.35))
            l(dusk,half*.17,(x-half*.92,y+half),(x+half*.86,y+half*.81))
            for u in [-.78,-.52,.57,.78]:
                l(dusk,half*.16,(x+half*u,y+.45*half),(x+half*u,y+.07*half))
            if prev:
                a,v,w=prev
                for u,sag in [(-.78,19),(.57,26),(.78,24)]:
                    l(dusk,half*.062,(x+half*u,y+half*.22),
                      ((x+a)*.5,(y+v)*.5+sag,a+w*u,v+w*.2))
            prev=x,y,half
    # Foreground shale, gullies and dry brush.
    for sign in [-1,1]:
        def pt(x,y): return (x if sign<0 else 378-x,y)
        for i in range(90):
            x=rnd(-13,174)
            y=rnd(312,374)+x*.16
            u=pt(x,y)[0]
            slash(pick([dusk,brown,ox,iron,brick]),u,y,-sign*rnd(4,49),rnd(.4,3),-sign*.14)
        for x,y in [(79,326),(117,344),(100,347),(38,301)]:
            for i in range(11):
                u,v=rnd(-12,12),rnd(7,18)
                p(K,pt(x-3,y+1),pt(x+u,y-v+abs(u)*.54),pt(x+2,y+2))
        pts=[(-4,295),(34,299),(62,323),(75,321),(84,328),(98,333),(106,342),
             (114,340),(119,347),(141,355),(166,359),(178,365),(190,361),(194,407),(-5,404)]
        p(K,*[pt(x,y+rnd(-2,2)) for x,y in pts])
        for i in range(26):
            x=rnd(0,145)
            y=307+x*.37+rnd(-2,33)
            slash(pick([tin,iron,brown,rust]),pt(x,y)[0],y,-sign*rnd(2,24),rnd(.45,3),-sign*.24)



def convoy():
    # A single dust-streaked truck with headlights aimed back at the radio station.
    p(brown,(127,338),(175,326),(193,330),(166,341),(193,350),(152,353),(107,349))
    slash(red,127,333,64,2,-.147)
    slash(amber,135,330,36,1,-.085)
    p(K,(121,347),(121,337),(125,334),(128,324),(130,322),(147,320),
      (152,323),(157,331),(162,333),(165,343),(164,346),(154,348))
    p(iron,(126,333),(130,324),(148,322),(153,331),(157,334))
    p(amber,(128,333),(131,325),(147,324),(152,332))
    p(red,(129,332),(132,326),(147,325),(151,330),(138,327))
    p(K,(140,333),(141,329),(145,328),(147,330),(150,332))
    p(K,(147,324),(148,333),(150,332))
    l(K,1.5,(136,324),(136,333))
    l(K,1.2,(124,337),(121,311))
    l(red,.86,(129,323),(146,321),(151,323))
    l(rust,1.3,(122,344),(161,343))
    for i in range(6):
        u=136+i*2.15
        l(tin,1,(u,337),(u+.4,341))
    for x in (128,154):
        o(K,x,345,3.7,5)
        o(red,x,338,4.3,3.8)
        o(gold,x,338,3.3,2.9)
        o(cream,x,338,2.2)
        p(amber,(x-1,341),(x+1,341),(x+1,355),(x-16,353))
        p(gold,(x-1,341),(x+1,341),(x-3,352),(x-13,352))
        slash(cream,x-6,338,14,1.3,-.04)
    slash(ox,104,351,52,1.8,-.024)
    slash(red,127,355,62,1.2,-.047)
    slash(K,99,350,39,2,.11)


def beacon(x,y,s=1):
    for c,radius in [(K,5),(ox,3.6),("#ff4318",2.8),(cream,1.45)]:
        o(c,x,y,radius*s)


def tower():
    # Suspended cable loops and the high-tension guy wire.
    for y,w in [(14,3),(21,1.6),(37,1)]:
        l(K,w,(-8,y),(32,106+y,44,112,56,135))
    for y,w in [(-25,2.3),(14,1.1),(39,1.6)]:
        l(K,w,(57,131),(211,136+y,303,87+y,396,8+y))
    l(K,1.25,(23,371),(62,115),(155,322))
    l(K,1,(52,165),(123,300))
    l(K,1.4,(52,165),(-10,266))
    # Mast and insulators.
    l(K,5,(61,91),(54,150))
    l(paper,1.5,(62,98),(56,143))
    for y in [102,115,127]:
        x=61-(y-91)*.116
        l(K,2.1,(x-13,y-1),(x+13,y+1))
        for dx in (-11,11):
            l(K,2,(x+dx+1,y-6),(x+dx-1,y+6))
        l(red,1.8,(x+1.6,y),(x+1,y+5))
    def span(y):
        center=61-.154*(y-91)
        width=7+.16*(y-130)
        return center-width,center+width
    levels=[130,149,174,203,240,284,336]
    for i,(y,v) in enumerate(zip(levels,levels[1:])):
        a,b=span(y)
        c,e=span(v)
        color = paper if i%2 else red
        l(K,3,(a,y),(e,v))
        l(K,3.7,(b,y),(c,v))
        l(iron,1.2,(a,y+1),(e,v+1))
        l(rust,1,(b-2,y),(c-1,v))
        l(K,3.6,(a+6,y),(c+13,v))
        l(K,4,(a,y),(b,y+1))
        for x,u in [(a,c),(b,e)]:
            l(K,8,(x,y-2),(u,v+2))
            l(color,3.6,(x+.6,y),(u+.6,v))
            l(cream,1,(x+2,y),(u+2,v))
            for j in range(2):
                o(K,x+.2,y+2+j*3,.76)
        l(K,1.5,(a-3,y),(b+3,y+1))
    for y,w in [(131,16),(172,24),(239,37)]:
        a,b=span(y)
        x=(a+b)/2
        p(K,(x-w-2,y-3),(x+w,y),(x+w-4,y+8),(x-w+6,y+5))
        l(red,2.1,(x-w,y-2),(x+w-2,y+.6))
        l(gold,.94,(x-w,y-3),(x+w,y))
        l(K,1.4,(x-w,y-1),(x-w+1,y-13),(x+w+1,y-9),(x+w,y+2))
        for u in np.linspace(-.75,.75,6):
            l(K,1.35,(x+w*u,y-11+2*u),(x+w*u-.5,y+1+1.5*u))
    for x,y in [(35,103),(76,112),(27,139),(83,136),(10,187)]:
        l(K,2.3,(x,y+14),(52,y+15))
        p(K,(x-3,y),(x+5,y+1),(x+2,y+22),(x-6,y+21))
        l(paper,3.3,(x+1,y+3),(x-1.8,y+19))
        l(rust,1.1,(x-1,y+2),(x-4,y+19))
    # Ragged radio pennant.
    p(K,(67,164),(87,157),(105,163),(123,158),(139,164),(152,160),(143,169),
      (125,167),(132,173),(110,171),(102,175),(83,171),(66,175))
    p(red,(69,166),(87,159),(105,165),(123,160),(139,166),(147,164),(142,167),
      (121,165),(126,170),(110,168),(104,173),(83,169),(68,173))
    p(cream,(80,162),(87,159),(86,170),(77,171))
    p(cream,(96,163),(105,165),(103,173),(96,171))
    p(ox,(109,166),(127,162),(115,166),(109,170))
    # Keep the working lamp on the platform below the last line of captions.
    beacon(49,172,1.15)
    l(K,2,(5,181),(26,263,45,269,67,236))
    l(K,1,(4,171),(24,247,40,265,63,236))
    l(K,2.5,(70,236),(82,275,41,302,31,303))


def receiver():
    # Massive gear-driven hinge and its supply cables.
    l(K,4,(312,231),(296,283,331,294,383,238))
    l(K,2,(313,230),(296,274,338,282,386,225))
    p(K,(301,327),(314,248),(340,218),(380,228),(386,320))
    p(iron,(310,317),(319,254),(333,244),(327,312))
    p(rust,(311,321),(318,252),(323,251),(317,320))
    p(paper,(313,289),(317,254),(320,254))
    p(ox,(349,241),(379,307),(358,298))
    for i in range(9):
        l(K,2,(310,264+i*5),(334,263+i*5))
    # View through the oblique ellipse of the mesh reflector.
    def pt(u,v):
        return (332+u*.693-v*.72,204-u*.72-v*.693)
    def arc(a,b,rx,ry,dy=0):
        return [pt(rx*cos(t),dy+ry*sin(t)) for t in np.linspace(radians(a),radians(b),96)]
    p(K,pt(-80,0),(*pt(-57,-55),*pt(-12,-61)),
      (*pt(57,-61),*pt(80,0)))
    p(iron,pt(-76,-4),(*pt(-49,-66),*pt(29,-87),*pt(73,-3)))
    for u in range(-68,82,17):
        l(K,4.7,pt(-9,-54),pt(u,-10))
        l(rust,1.5,pt(-10,-51),pt(u-1.5,-10))
    p(K,*arc(0,360,83,30))
    p(rust,*arc(0,360,80,27.5))
    p(cream,*arc(0,360,80,26,1.5))
    p(K,*arc(0,360,77,23.5,1.5))
    p("#bb4823",*arc(0,360,74,21,1))
    p(amber,*arc(5,175,71,14,-2),*arc(187,353,71,17,-2))
    p(paper,*arc(8,171,72,8,-3),*arc(184,356,73,16,-3))
    p(cream,*arc(190,346,72,15,-3),*arc(344,191,72,9,-4))
    for t in range(12,180,14):
        u=72*cos(radians(t))
        v=20*sin(radians(t))
        l(brown,1,pt(u,v+1),(*pt(u*.73,-v*.45),*pt(u,-v-1)))
    for t in range(185,360,9):
        o(K,*pt(79*cos(radians(t)),26*sin(radians(t))),1.1)
    for z in (34,56):
        l(ox,1,*arc(0,360,z,z*.27,-1))
    p(ox,*arc(0,360,19,6,-3))
    p(K,*arc(0,360,14,4,-3))
    for a in [-64,2,57]:
        l(K,3,pt(a,-12),(291,157))
    l(K,1.8,(287,160),(274,214,316,228,350,233))
    l(K,1,(290,157),(284,202,316,222,351,232))
    p(K,pt(-10,44),pt(-12,65),pt(12,65),pt(10,44))
    p(rust,pt(-7,47),pt(-9,62),pt(6,62),pt(6,47))
    l(cream,2.3,pt(-7,48),pt(-9,63))
    l(K,4,pt(-14,44),pt(14,44))
    l(K,3,pt(-14,66),pt(14,66))
    l(K,4,pt(0,66),pt(0,77))
    for c,a in [(K,20),(rust,16),(iron,14),(K,11),(red,7),(K,4),(gold,2)]:
        o(c,347,243,a)
    for i in range(9):
        t=i*pi*2/9
        o(paper,347+13*cos(t),243+13*sin(t),1)
    l(K,2,(355,285),(353,236,384,245,389,176))


def outpost():
    # The lights are still on. Corrugated metal shed, aerials, steam pipe.
    for x,y,w in [(-5,285,78),(59,313,36),(310,296,75),(291,321,29)]:
        h=w*.44
        p(K,(x-5,y),(x+w-10,y-6),(x+w+7,y+6),(x+w+3,y+8),
          (x+w+3,y+h+15),(x-4,y+h+13))
        p(iron,(x,y+4),(x+w-12,y),(x+w-12,y+h),(x,y+h-4))
        l(brick,2.4,(x-3,y+2),(x+w-11,y-4),(x+w+5,y+7))
        l(gold,1,(x,y+1),(x+w-10,y-5))
        for i in range(0,w-13,5):
            l(K,1.9,(x+i,y+5-i*.06),(x+i+2,y+h))
        for i in range(1,int(w*.14)-2):
            u=x+i*6
            v=y+10-i*.5
            b(K,u-1,v-2,u+5,v+10)
            b(pick([amber,red,cream,ox]),u,v,u+3,v+6)
            l(brown,.8,(u,v+3),(u+4,v+3))
    for x,y in [(82,279),(312,269)]:
        l(K,2,(x,y-8),(x+1,y+41))
        for i in range(3):
            l(K,1.7,(x-6+i,y-2+i*5),(x+7-i,y-4+i*5))
    for x,y,w in [(107,216,24),(130,205,15),(97,226,13),(244,174,11),(266,164,16)]:
        p(K,(x-w*.51,y-3),(x-w*.22,y-5,x,y+1),
          (x+w*.14,y-5,x+w*.55,y-6),(x+w*.12,y-2,x,y+4),
          (x-w*.17,y-.7,x-w*.51,y-3))

def bolt(x,y,rad=4):
    o(K,x,y,rad+1.4)
    o(rust,x,y-.5,rad)
    o(tin,x,y,rad-.4)
    l(K,1.35,(x-rad*.71,y+rad*.49),(x+rad*.71,y-rad*.49))
    l("#ae7b46",.67,(x-rad*.79,y),(x+rad*.2,y-rad*.69))


def console():
    # Hand-painted radio chassis. Top face and two folded flanges.
    p(K,(-3,336),(43,337),(87,348),(103,356),(120,356),(126,362),
      (256,362),(265,355),(284,355),(302,343),(386,335),(386,510),(-3,510))
    p(iron,(-3,344),(93,357),(104,365),(118,364),(125,369),(257,369),
      (265,362),(279,363),(303,351),(382,343),(386,510),(-3,510))
    l(red,2.3,(-3,339),(42,340),(85,351),(102,359),(118,359),(125,365),
      (256,365),(263,358),(283,358),(303,346),(385,338))
    l(cream,.86,(-2,337),(43,339),(84,349))
    l(gold,1,(285,356),(304,344),(384,336))
    # Analog meters. Markings are parallax-corrected to match sloping bezels.
    for sgn in [-1,1]:
        def pt(u,v):
            return (189+sgn*(124-u),378+v+u*.116)
        def plate(c,w,h,q):
            p(c,pt(-w,-h+q),pt(-w+q,-h),pt(w-q,-h),pt(w,-h+q),
              pt(w,h-q),pt(w-q,h),pt(-w+q,h),pt(-w,h-q))
        plate(K,47,24,6)
        plate(rust,44,21,5)
        plate(tin,43,19,5)
        plate(K,40,18,4)
        plate(red,36,14,3)
        plate(amber,34.5,13,3)
        p(gold,pt(-33,-8),pt(-29,-11),pt(31,-11),pt(33,-6),pt(28,6),pt(-30,6))
        def gauge(t,r):
            a=radians(t)
            return pt(sin(a)*r,37-cos(a)*r)
        l(brown,.86,*[gauge(a,41) for a in range(-44,45)])
        l(ox,3.5,*[gauge(a,41) for a in range(22,44)])
        for t in range(-44,45,4):
            l(K,1.5 if t%12==0 else .8,gauge(t,45),gauge(t,38 if t%12==0 else 41))
        p(iron,pt(-34,9),pt(-18,6),pt(14,6),pt(29,8),pt(34,13),pt(-34,13))
        p(K,pt(-34,12),pt(-17,7),pt(15,7),pt(33,13))
        # Glass glints and the slots around the fasteners.
        l(paper,1.1,pt(-32,-9),pt(13,-10))
        l(cream,.68,pt(9,-10),pt(-2,3))
        for u in [-40,40]:
            for v in [-16,16]:
                bolt(*pt(u,v),1.8)
    # Recessed shortwave dial, fine tuning marks and a travelling pointer.
    p(K,(111,365),(267,365),(269,408),(109,408))
    p(tin,(115,369),(263,369),(265,402),(113,402))
    b(rust,116,370,262,399)
    b(K,117,371,261,398)
    b("#55251c",120,374,258,395)
    b("#302322",120,383,258,394)
    for i in range(45):
        x=123+i*3
        h=8 if i%5==2 else 4 if i%2==0 else 2
        l(amber if i%5==2 else "#ca833f",1.2,(x,376),(x,376+h))
        l(rust,.86,(x,393),(x,393-h*.5))
    l(amber,.72,(121,386),(257,386))
    p("#843721",(122,374),(163,374),(153,381),(122,381))
    for i in range(13):
        x=123+i*3
        l(paper,.8,(x,376),(x,376+(4 if i%2==0 else 2)))
    b(red,187,373,191,395)
    b(cream,188.5,373,189.5,394)
    l("#a76332",1,(114,370),(264,370))
    # Embossed speaker cloth, vents and service panels under the controls.
    b(K,0,406,378,496)
    for x in [-15,92,191,290]:
        p(tin,(x,409),(x+92,409),(x+85,471),(x-4,471))
        p(iron,(x+1,411),(x+90,411),(x+84,470),(x-3,470))
        p(K,(x+5,417),(x+84,417),(x+78,465),(x+1,465))
        for i in range(15):
            u=x+i*4.9
            l(iron,1,(u+5,419),(u+1,464))
        for i in range(9):
            h=418+i*5.4
            l(iron,.87,(x+3,h),(x+80,h))
    for sign in [-1,1]:
        def pt(u,v):
            return (u if sign<0 else 378-u,v)
        p(K,pt(-4,351),pt(13,355),pt(31,411),pt(20,471),pt(-5,477))
        p(iron,pt(-4,357),pt(11,361),pt(26,410),pt(16,467),pt(-4,469))
        for i in range(9):
            t=411+i*5
            l(rust,1.1,pt(1,t+2),pt(16,t+2))
            l(K,4,pt(1,t),pt(17,t))
        for i in range(4):
            y=360+9*i
            p("#9e5328",pt(i*2,y),pt(i*2+9,y+3),pt(i*2+11,y+8),pt(i*2+1,y+5))
        bolt(*pt(14,401),3)
        bolt(*pt(7,463),3.8)
        p(tin,pt(-4,474),pt(53,474),pt(64,479),pt(191,479),pt(191,492),pt(-5,492))
        p(iron,pt(-4,475),pt(52,475),pt(64,481),pt(192,481),pt(192,496),pt(-5,496))
        p(K,pt(0,479),pt(45,479),pt(57,490),pt(0,490))
        for i in range(4):
            u=i*12
            p(rust,pt(u,480),pt(u+6,480),pt(u+15,489),pt(u+9,489))
        for i in range(12):
            u=73+i*8
            l("#574032",2,pt(u,484),pt(u-4,494))
            l(K,4.2,pt(u,483),pt(u-4,493))
        bolt(*pt(60,487),4)
    for i in range(92):
        x,y=rnd(-5,378),rnd(399,497)
        slash(pick([K,tin,"#534033"]),x,y,rnd(2,32),rnd(.4,1.65),-.15)


def canopy():
    # Aircraft-style roof truss and loose coax overhead. Kept behind captions.
    for sign in [-1,1]:
        def pt(u,v):
            return u if sign<0 else 378-u,v
        p(K,pt(-10,-5),pt(174,-6),pt(147,10),pt(50,22),pt(14,59),pt(7,99),pt(-8,101))
        p(tin,pt(-8,-2),pt(148,-3),pt(44,13),pt(-10,59))
        for i in range(8):
            x=i*12+14
            l(K,5,pt(x,0),pt(x-13,19-x*.14))
        l(ox,3,pt(7,72),pt(12,51),pt(49,17),pt(159,1))
        l(rust,1.7,pt(6,62),pt(9,49),pt(48,15),pt(127,4))
        bolt(*pt(16,33),5)
        bolt(*pt(41,9),3.7)
        l(K,2,pt(15,7),(*pt(18,76),*pt(65,27),*pt(73,1)))
        l(K,4,pt(8,14),(*pt(28,73),*pt(66,28),*pt(78,1)))
    for h,w in [(3,4.5),(17,2),(32,1.5)]:
        l(K,w,(55,-7),(124,39+h,248,20+h,387,-22))
    # Triangular gussets, grommets and two split loose cables in silhouette.
    for sign in [-1,1]:
        def pt(u,v): return u if sign<0 else 378-u,v
        p(K,pt(-7,18),pt(11,33),pt(20,45),pt(12,71),pt(10,117),pt(5,125),pt(-4,127))
        p(tin,pt(-7,27),pt(10,35),pt(15,48),pt(8,67),pt(7,95),pt(2,115),pt(-2,112))
        p(iron,pt(-6,41),pt(6,39),pt(12,44),pt(5,63),pt(4,91),pt(-5,106))
        l(amber,.94,pt(11,38),pt(16,47),pt(10,71),pt(10,78))
        bolt(*pt(5,48),3.6)
        bolt(*pt(4,80),2.3)
        for j in range(5):
            x=16+j*15
            p(rust,pt(x,1),pt(x+8,1),pt(x+1,9-j),pt(x-7,10-j))
        l(red,1.3,pt(17,42),pt(45,16),pt(110,6))
        l(rust,2.3,pt(25,31),pt(44,14))
        l(K,2.2,pt(4,82),(*pt(11,111),*pt(43,104),*pt(37,76)))
        l(K,1.2,pt(4,90),(*pt(14,123),*pt(50,111),*pt(39,74)))
        l(K,3.7,pt(38,79),pt(40,70))
        l(rust,1.2,pt(40,79),pt(42,71))
        l(K,.9,pt(40,70),pt(41,65),pt(43,62))
        l(K,.9,pt(40,70),pt(39,63),pt(41,59))
    for x,y in [(86,12),(131,24),(267,13),(296,5)]:
        l(K,4,(x,y-3),(x+1,y+19))


def finish():
    # Dusk over the text-safe part of the sky. Keep a warm rim at each side.
    y,x=np.indices((H,W),np.float32)
    x/=S
    y/=S
    plate=np.asarray(canvas).astype(np.float32)
    rng=np.random.default_rng(66)
    def noise(pitch):
        field=rng.normal(size=(round(496/pitch),round(378/pitch))).astype(np.float32)
        return cv2.resize(field,(W,H),interpolation=cv2.INTER_CUBIC)
    def ramp(v): return np.clip(v,0,1)
    side=ramp((abs(x-189)-116)/71)
    dark=ramp((176-y)/36)*(.68-.37*side)
    dark+=ramp((y-110)/24)*ramp((162-y)/18)*.06
    dark-=.30*ramp((14-y)/12)
    dark+=.20*ramp((y-386)/25)
    dark-=.12*ramp((y-456)/22)
    # A tinted shadow, retaining the ink keyline in the upper third.
    plate*=1-dark[:,:,None]*np.array([.99,.96,.97],np.float32)
    plate+=dark[:,:,None]*np.array([17,18,19],np.float32)
    # Mild plate wobble, variable screen density and scratches in the ink.
    def offset(): return .62*noise(2.7)+.32*noise(.83)+.24*noise(.25)
    plate=cv2.remap(plate,S*x+offset(),S*y+offset(),cv2.INTER_LINEAR,borderMode=cv2.BORDER_REPLICATE)
    dots=np.cos((x+y*.41)*1.635)+np.cos((y-x*.41)*1.635)
    field=noise(27)*.44+noise(7)*.17+.55
    screen=(dots>2.04-ramp(field)*1.92)
    plate*=1-.24*screen[:,:,None]
    plate+=screen[:,:,None]*(plate[:,:,0:1]<57)*8
    fibers=noise(.64)
    grain=noise(.25)*5+fibers*3+noise(1.6)*1.1
    wear=fibers+.5*noise(2.2)+.32*noise(16)
    grain+=np.where(wear>2.5,44,0)-np.where(wear<-2.6,33,0)
    # Dry streaks and flecks cling to the rough cabin edges.
    exposed=ramp((24-y)/17)+ramp((abs(x-189)-143)/46)*ramp((148-y)/41)+ramp((y-352)/51)
    grain+=exposed*(np.maximum(fibers-.55,0)*9+np.where(wear>2.24,31,0))
    plate+=grain[:,:,None]
    # Compress only the bright glints under possible subtitle strokes.
    # Reserve a little headroom for ringing around antenna edges in WebP.
    band=plate[:165*S]
    glow=np.linalg.norm(band*np.array([.46,.846,.269],np.float32),axis=2)
    knee=np.maximum(0,glow-77)
    rolloff=(knee-15*(1-np.exp(-knee/15)))/np.maximum(glow,1)
    band*=1-(ramp((160-y[:165*S])/9)*rolloff)[:,:,None]
    image=Image.fromarray(np.clip(plate,0,255).astype(np.uint8))
    return image.resize((756,992),Image.Resampling.LANCZOS)


if __name__ == "__main__":
    ap=argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--proof",type=Path)
    args=ap.parse_args()
    sky()
    canyon()
    tower()
    convoy()
    receiver()
    outpost()
    console()
    canopy()
    final=finish()
    final.save(OUT,quality=96,method=6)
    if args.proof:
        args.proof.mkdir(exist_ok=True,parents=True)
        with Image.open(OUT) as result:
            result.resize((378,496),Image.Resampling.LANCZOS).save(args.proof/"native.png")
