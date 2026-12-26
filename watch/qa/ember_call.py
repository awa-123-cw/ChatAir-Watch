"""Bake the brass astrolabe for the in-call screen at twice the watch resolution.

The aperture is centred on LiveOrb. Metal is milled in a height field so the
rims, screws, tentacles and cog teeth share the same highlights and shadows.
"""
from pathlib import Path
import argparse
import cv2
import numpy as np
from numpy import pi, sin, cos, hypot, abs as mag
from PIL import Image
from watch_materials import OUT, engraver, grid, noise, bell, mix, ramp

S = 3
CX, CY = 189, 259
W, H = 378, 496


def smooth(v, low, high):
    t = np.clip((v-low)/(high-low), 0, 1)
    return t*t*(3-2*t)


def bake():
    # Mirror the casting about the pupil, but not the surface wear or light.
    x, y = grid(CX, H, S)
    dx, dy = CX-x, y-CY
    r, theta = hypot(dx, dy), np.arctan2(dy, dx)
    z = np.zeros_like(r)
    metal = np.full_like(r, .09)
    light = np.zeros_like(r)
    machine, wheel, arm = engraver(x, y, S, z, metal)

    def stud(u, v, size, depth, glow=False):
        d = hypot(x-u, y-v)
        machine(d < size, depth, 1.15, size*.38)
        machine(d < size*.7, depth-1, .16, .85)
        if glow:
            cap = d < size*.53
            z[cap] = depth + np.sqrt((.53*size)**2-d[cap]**2)
            metal[cap] = .94
            light[:] += bell(d/(size*.38)) + .28*bell(d/(size*1.3))
        else:
            slot = mag(x-u+.47*(y-v)) > size*.094
            machine((d < size*.52) & slot, depth+.72, .85, .62)

    # Gear train seen through gaps in the cast frame.
    for i, gear in enumerate([(15,129,43,32), (57,91,19,15), (91,137,35,29),
                              (67,171,16,16), (27,206,39,33), (74,243,23,18),
                              (31,310,52,39), (4,361,20,17), (84,367,32,27),
                              (125,402,30,21), (12,455,32,23), (133,74,33,24)]):
        wheel(*gear, .56*i, 3+.16*i, .67+.14*sin(i*5))
    # Cathedral ribs, pipes and mouldings on the walls of the receiver.
    for u in (4, 10, 16):
        dist = mag(x-u-6*sin((y-60)/46))
        tube = (dist < 2.6) & (y>62) & (y<407)
        z[tube] = 5+np.sqrt(7-dist[tube]**2)
        metal[tube] = .91
    machine((r<143) & (r>134) & (mag(cos(theta*6))>.24), 5, .46, 2)
    machine((r<140) & (r>138), 5.8, 1.15, .94)
    # Coil around the dial. The smaller arm peels back into the upper scroll.
    arm([(160,164), ((100,116), (36,175), (60,206)),
         ((83,233), (85,181), (67,191)), ((60,196),(67,205),(70,199))], 11, 7, .83, 1)
    arm([(72,385), ((58,346), (9,366), (14,317)),
         ((17,286), (58,302), (43,326)), ((32,338), (20,315), (34,316))], 11, 7, .81, -1)
    arm([(-24,98), ((72,134), (-32,236), (57,254)),
         ((105,264), (39,169), (39,218)), ((39,234), (56,226), (47,219))], 14, 12, .92, -1)
    arm([(154,392), ((68,384), (88,247), (32,267)),
         ((-6,280), (65,297), (51,344)), ((43,373), (12,348), (29,336)),
         ((40,330), (46,348), (37,345))], 16, 13, .95, 1)
    arm([(-28,408), ((42,353), (87,427), (124,360)),
         ((146,324), (74,303), (92,350)), ((99,367), (117,344), (102,344))], 10, 11, .87, -1)

    # Recessed sun disc, cut through in concentric steps. The hour markers
    # are die struck in the dark band between the two knurled shoulders.
    machine(r < 120+3*np.clip(cos(84*theta)*3,-1,1), 20, .77, 1.3)
    machine(r < 115, 21, 1.1, 2)
    machine(r < 111.7, 20.5, .21)
    machine((r < 111.2) & (r > 108-2.75*(cos(theta*12)>.96)) &
            (mag(sin(60*theta)) < .39), 21.15, 1.46, .64)
    machine(r < 105, 22.2, 1.22, 1.5)
    machine(r < 102.2, 21.5, .29)
    machine(r < 100, 22.5, 1.12, 1)
    machine(r < 97.7, 17.2, .016, 2.4)
    for angle in np.arange(-75,90,30)*pi/180:
        stud(CX-114*cos(angle),CY+114*sin(angle),6.25,23,True)
    light += .74*bell((r-98)/.88)*(.61+.39*cos(theta*8+.52))
    # Enameled inscription under the moving sun, visible on connection.
    woven = mag(r-75-13*cos(theta*12)) < .53
    crossed = mag(r-75+13*cos(theta*12)) < .53
    machine(crossed|woven|(mag(r-52)<.73), 17.65, .40, .7)
    light += .05*bell((r-62)/11)+.14*bell((r-86)/16)
    # The vents above the buttons and the broad black-iron footplate.
    sill = 384-10*bell((x-26)/36)+2.3*sin(.042*x)
    machine(y>sill,19,.39,2.3)
    machine(y>sill+3,19.6,1.2,1.1)
    machine(y>sill+5,19,.17,1.3)
    machine((y>sill+10)&(y<473)&(sin(1.02*x)>.44),18.83,.055,.68)
    machine((y>473+3*cos(x*.073)) & (y<483+3*cos(x*.073)),20,.58,1.4)
    machine((y>478+3*cos(x*.073)) & (y<480+3*cos(x*.073)),21,1.13,.65)
    for u in [16,104,184]:
        stud(u,389 if u>20 else 384,4,21)
        stud(u,478+3*cos(u*.073),3.45,22)
    # Side inset and the winged stone on the lower bridge.
    for u,v in ((16,247), (189,477)):
        gem = hypot((x-u)*(.89 if u==189 else 1),y-v)
        machine(gem<14+3*cos(np.arctan2(y-v,x-u)*4),23,.84,2)
        machine(gem<11,24,.33)
        stud(u,v,8,25,True)
    # Scrollwork enclosing the status lettering and smoked glass transcript.
    border = np.minimum(x-7, np.minimum(y-6, 134+.00110*dx*dx-y))
    machine(border>-3, 13, .48, 1.5)
    machine(border>0, 14.3, 1.1, 1.4)
    machine(border>2.4, 14.5, .33, .9)
    machine(border>5.4, 15, .86, 1.7)
    machine(border>8, 12, .10, 3)
    # The inner rim is scalloped around the dial.
    machine((border>10) & (border<12) & (x>27) & (y>58),13,.8,.66)
    # Thin concentric rings in the smoked top panel.
    arch = hypot(dx, y-204)
    machine((border>12)&(mag(arch-149)<.83),12.36,.62,.75)
    machine((border>12)&(mag(arch-152)<.42),12.49,1.15,.77)
    arc = np.arctan2(dx, 204-y)
    machine((border>12)&(arch>142)&(arch<147)&(mag(sin(arc*72))<.28),12.6,.82,.65)
    # Perforated celestial canopy: etched sectors catch just enough light under captions.
    machine((border>13)&(arch<148)&(arch>74)&(mag(sin(arc*12))<.06),12.52,.56,.74)
    machine((border>12)&(mag(arch-116)<.56),12.38,.51,.62)
    arm([(-12,88), ((21,76), (-14,21), (34,17)),
         ((79,12), (56,57), (33,43)), ((16,34),(44,22),(40,33))], 9, 19, .94, 1)
    arm([(1,-9), ((51,21), (83,-5), (129,10)),
         ((157,22),(176,5),(167,3))], 6, 18, .92, -1)
    stud(20,20,6.5,26,True)
    stud(12,124,4.4,21)

    def mirror(a):
        return np.concatenate((a,a[:,::-1]),axis=1)

    return render(*map(mirror,(z,metal,light)))


def render(z,metal,light):
    x,y = grid(W,H,S)
    r = hypot(x-CX,y-CY)
    theta = np.arctan2(y-CY,x-CX)
    grain = noise(x, .88)*.037 + noise(x, 5)*.047 + noise(x, 28)*.035
    z = cv2.GaussianBlur(z, (0,0), S*.33)
    gy,gx = np.gradient(z)
    nx,ny = -gx*S,-gy*S
    nz = 1/np.sqrt(1+nx*nx+ny*ny)
    # Top-left amber key, cool right-hand reflection, and a red bounce from below.
    occlusion = np.exp(-.40*np.maximum(0,cv2.GaussianBlur(z,(0,0),3*S)-z))
    key = np.clip((.61-.59*nx-.68*ny)*nz,0,1)
    glint = np.clip((.914-.21*nx-.35*ny)*nz,0,1)**19
    fill = np.clip((.78+.58*nx+.24*ny)*nz,0,1)**13
    glow = np.clip((.62+.77*ny+.08*nx)*nz,0,1)**6
    streaks = .082*cos(.057*x+.029*y)+.065*cos(6*theta)+.10*sin(.14*x-.044*y)
    value = ((.15+.46*key+grain+streaks)*metal+.56*glint+.65*fill+.21*glow)*occlusion
    value *= .74+.28*bell((r-114)/31)+.13*bell((y-246)/72)
    rgb = ramp(value, '090807 25140e 52270f 995323 c98945 f6bf71 ffe6ab fff3dc')
    # Deep green verdigris between the carved ridges.
    patina = (.42+.30*noise(x,9)+.15*noise(x,1.6))*smooth(.57-value,0,.41)
    bronze = ramp(value,'050c0b 18312d 486358 a0a56b ffe4b6')
    rgb = mix(rgb,bronze,patina*.70)
    rgb += (grain*24)[...,None]
    rgb += light[...,None]*[249,89,15]
    rgb += (cv2.GaussianBlur(light,(0,0),S*3)*.62)[...,None]*[252,84,9]
    # Quiet the upper 150 px of the plate behind multi-line captions.
    side = smooth(mag(x-CX),154,171)
    text = smooth(y,7,20)*(1-smooth(y,141,157))*(1-side)
    text *= 1-(1-smooth(y,41,62))*smooth(mag(x-CX),128,159)
    rgb = mix(rgb,np.array([13,10,9]),.80*text)
    rgb = mix(rgb,np.array([15,11,9]),.45*smooth(y,390,403)*(1-smooth(y,460,477)))
    rng = np.random.default_rng(371)
    # A thin haze of hot filings around the crucible. Keep their centres below
    # the text and outside the sun's silhouette.
    spark = np.zeros_like(x)
    for _ in range(126):
        u,v = rng.uniform(0, W),rng.uniform(158,381)
        if 95<hypot(u-CX,v-CY)<125:
            continue
        rr = rng.uniform(.25,1.12)
        cv2.circle(spark,(round(u*S),round(v*S)),round(rr*S),rng.uniform(.35,1),-1)
    heat = spark + 3*cv2.GaussianBlur(spark,(0,0),S*1.66)
    rgb += heat[...,None]*[254,134,40]
    # Film on the inside of the dial. Angle bands pick out the polished curve.
    sheen = .064*bell((y-196+.41*(x-CX))/33)+.047*bell((r-94)/23)
    rgb += ((r<96)*sheen)[...,None]*[225,153,88]
    img = Image.fromarray(np.clip(rgb+.5,0,255).astype('uint8'))
    return img.resize((2*W,2*H),Image.Resampling.LANCZOS)


if __name__ == '__main__':
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--proof',type=Path)
    options=p.parse_args()
    asset=OUT/'ember_call.webp'
    bake().save(asset, quality=96, method=6)
    if options.proof:
        with Image.open(asset) as picture:
            picture.resize((W,H),Image.Resampling.LANCZOS).save(options.proof)
