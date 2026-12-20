"""Rebuild the four original fluid colour fields and the translucent surface film.
Optional art tooling only. Run with NumPy and Pillow. No inputs or network requests.
The sphere projection, interaction, lighting and animation run on the device.
"""
from pathlib import Path
import numpy as np
from PIL import Image

SIZE = 320
OUT = Path(__file__).resolve().parents[1] / 'src/main/res/drawable-nodpi'
OUT.mkdir(exist_ok=True)
y, x = (np.indices((SIZE, SIZE)) + .5) * (2.08 / SIZE) - 1.04
r = np.hypot(x, y)
angle = np.arctan2(y, x)


def sat(v):
    return np.clip(v, 0, 1)


def smooth(v):
    v = sat(v)
    return v * v * (3 - 2*v)


def noise(u, v, seed, octaves=5):
    rng = np.random.default_rng(seed)
    value = 0
    for i in range(octaves):
        table = rng.standard_normal((256, 256))
        a, b = u * (2.05**i), v * (2.05**i)
        ax, by = np.floor(a).astype(int), np.floor(b).astype(int)
        fx, fy = smooth(a-ax), smooth(b-by)
        upper = (1-fx)*table[ax%256, by%256]+fx*table[(ax+1)%256, by%256]
        lower = (1-fx)*table[ax%256, (by+1)%256]+fx*table[(ax+1)%256, (by+1)%256]
        value += ((1-fy)*upper+fy*lower) * (.53**i)
    return value


def curl(u, v, a, b, w, turn):
    d, e = u-a, v-b
    z = turn*np.exp(-(d*d+e*e)/(w*w))
    return a+d*np.cos(z)-e*np.sin(z), b+d*np.sin(z)+e*np.cos(z)


def crest(distance, width):
    return np.exp(-(distance/width)**2)


def save(name, value, colors, alpha=1):
    palette = np.array([list(bytes.fromhex(t)) for t in colors.split()])
    stops = np.linspace(0, 1, len(palette))
    # A fine dither preserves the long, dark gradients on low precision screens.
    v = sat(value + np.random.default_rng(141).normal(0, .0025, r.shape))
    rgb = [np.interp(v, stops, c) for c in palette.T]
    rgba = np.stack(rgb + [255*sat(alpha)*smooth((1.005-r)/.016)], axis=2)
    Image.fromarray(np.round(rgba).astype('uint8')).save(OUT / ('orb_'+name+'.webp'),
                                                        quality=96, method=6, exact=True)


# Two opposing vortices carry a bright pearl cloud over a deep blue hollow.
u, v = curl(x,y, .36,-.08,.44,1.68)
u, v = curl(u,v,-.34,.22,.33,-1.75)
a = noise(2.0*u,2.6*v,23)
b = noise(2.1*u+.26*a,2.7*v,19)
u += .058*b
v += .082*a+.038*b
h = v+.18*u+.22*np.sin(3.8*u+.52)+.1
f = noise(4.6*u,6.8*h,22,4)
cloud = .66*smooth(.52-1.7*h) + .36*crest(h+.04,.2) + .08*f
cloud += .16*crest(h,.046)+.08*crest(h+.32,.07)+.28*crest(h-.64,.21)
cloud += .12 - .10*x - .21*r*r + .065*a
save('cloud',cloud, '01142b 032448 064268 007494 18abc2 4bdeeb 9af5fa e3fcfd ffffff')

# Refracted bands on a tilted water surface.
u, v = curl(x,y, .34,-.13,.44,-1.22)
u, v = curl(u,v,-.43,.22,.42,1.41)
h = v-.29*u+.09*np.sin(4*u+.55)+.02*noise(u*2,v*4,9)
f = noise(u*1.6,h*12,7,4)
sea = .15-.12*v+.10*u+.058*f
for k, base in enumerate([-.58,-.26,-.07,.16,.48,.72]):
    d = h-base+.09*np.sin(u*3+1.34*k)+.011*f
    sea += .46*crest(d+.048,.092)+.36*crest(d,.013)+.12*crest(d-.04,.015)
sea += .24*crest(h-.12,.36)
save('tide',sea,'002038 003a58 016580 00969e 07cebf 57edde a1fff4 f4ffff')

# Curved interstellar dust with two unequal arms.
u, v = curl(x,y,0,0,.67,3.25)
f = noise(4*u,6*v,14)
plane = v+.3*u-.08*f
nebula = .14+.09*f+.09*noise(x*3,y*3,17)+.47*crest(plane,.16)+.27*crest(r,.51)
save('dust',nebula,'010e24 081b3d 073a67 145697 137ca9 62c9ef c8f0ff')

# A lens with an eclipse and an inclined equatorial band.
u, v = curl(x,y,.05,0,.5,1.04)
p = np.hypot(u+.07,v-.09)
h = v+.36*u
lens = .1+.18*p+.18*crest(p-.77,.15)+.13*crest(p-.79,.026)
lens += .47*crest(h,.14)+.36*crest(h,.018)+.28*crest(p-.28,.12)+.15*x
save('lens',lens,'001126 042040 063d5e 116485 0fa0b7 70ecfa e6ffff')

# Translucent strands in front of the main currents. Edges taper into the rim.
u, v = curl(x,y, -.13,-.22,.52,-1.24)
u, v = curl(u,v,.38,.21,.32,1.12)
a = noise(2*u,3.2*v,124,4)
h = v-.19*u-.27*np.sin(3.4*u)+.035*a
f = noise(1.3*u,12*h,177,4)
film = .23*crest(h,.35)+.31*crest(h+.12,.08)+.42*crest(h+.075,.014)+.24*crest(h-.28,.11)
film += .14*crest(h-.25,.02)+.24*crest(h+.49,.035)+.19*crest(h+.56,.026)
film *= (.9+.25*f)*smooth((.99-r)*4)
save('film',.29+.87*film+.17*a,'007dc0 27c7dc 67e9f0 d8ffff ffffff',film)
