"""Bake the two light fields, a brushed bronze movement and its iris.
Only the compressed assets are needed by the watch. Run with NumPy, Pillow and OpenCV.
"""
from pathlib import Path
import numpy as np
from PIL import Image
import cv2

OUT = Path(__file__).resolve().parents[1] / 'src/main/res/drawable-nodpi'
OUT.mkdir(exist_ok=True)
rng = np.random.default_rng(176)
pi, cos, sin = np.pi, np.cos, np.sin


def grid(w, h, scale=1):
    y, x = (np.indices((h * scale, w * scale), dtype=np.float32) + .5) / scale
    return x, y


def save(name, rgb, size=None):
    img = Image.fromarray(np.clip(rgb + .5, 0, 255).astype('uint8'))
    if size:
        img = img.resize(size, Image.Resampling.LANCZOS)
    img.save(OUT / (name + '.webp'), quality=97, method=6)


def mix(a, b, t):
    return a + (b-a)*np.clip(t, 0, 1)[..., None]


def bell(x):
    return np.exp(-x*x)


def ramp(value, stops):
    colors = np.array([list(bytes.fromhex(c)) for c in stops.split()])
    return np.stack([np.interp(value, np.linspace(0, 1, len(c)), c)
                     for c in colors.T], axis=2).astype(np.float32)


def noise(ref, span):
    h, w = ref.shape
    raw = rng.standard_normal((max(2, int(h/span)), max(2, int(w/span))), dtype=np.float32)
    return cv2.resize(raw, (w, h), interpolation=cv2.INTER_CUBIC)


def light_fields():
    # A single uninterrupted sheet seen both through, and outside, the lenses.
    x, y = grid(378, 496)
    for dark in (True, False):
        v = (y-339)/80
        u = (x-190)/189
        ridge = v - .7*cos(u*2.35+.28) + .17*u
        opposite = v + .78*cos(u*2.5+.85) - .23
        mist = .13*bell((y-305)/120) + .17*bell((x-350)/135)*bell((y-210)/155)
        val = mist + .38*bell((ridge+.36)/.48) + .43*bell(ridge/.17) + .18*bell(ridge/.053)
        val += .36*bell((opposite-.34)/.38) + .27*bell(opposite/.13) + .24*bell(opposite/.042)
        val += .34*bell((v+.56*u-.77)/.33)*bell((x-82)/130)
        val += .16*bell((y-33-.13*x)/31)*bell((x-328)/88)
        val += .12*bell((y-157)/83)*bell((x-(188 if dark else 93))/102)
        pal = ('010205 101726 293954 657f9e d4e9ff' if dark else
               'fafbfe e4ebf5 b6cce3 7d98bd 425882')
        rgb = ramp(val, pal) + (noise(x, 1)*.94)[..., None]
        save('obsidian_light' if dark else 'snow_light', rgb)


def iris():
    x, y = grid(192, 192)
    radius = np.hypot(x-96, y-96)/96
    a = np.arctan2(y-96, x-96)
    fibres = (.19*cos(71*a + 2*sin(a*5) + radius*3) +
              .13*sin(131*a + sin(87*a) - 3*radius) +
              .08*cos(222*a + sin(11*a)*2 + radius*5))
    value = (.56 + .18*sin(a-.4) + .19*cos(10*radius+sin(a*11)*.3)
             + .41*bell((radius-.49)/.13) + fibres*bell((radius-.66)/.3)
             - .42*bell((radius-.97)/.11) + .04*noise(x, 2))
    save('ember_iris', ramp(value, '2b0c09 762507 d2470b ff912a ffd65b fff4bd'))


def engraver(x, y, s, height, alloy):
    """Punch metal relief at s samples per unit, shared by home and call scenes."""
    def machine(mask, level, gold=1, bevel=1.1):
        dist = cv2.distanceTransform(mask.astype(np.uint8), cv2.DIST_L2, 5) / s
        cut = np.clip(dist/bevel, 0, 1)
        height[mask] = level - bevel*(1-cut[mask])**2
        alloy[mask] = np.broadcast_to(gold, x.shape)[mask]

    def wheel(cx, cy, rad, teeth, phase, level, metal):
        d = np.hypot(x-cx, y-cy)
        t = np.arctan2(y-cy, x-cx)+phase
        tooth = rad*(.935+.065*np.clip(3*cos(t*teeth), -1, 1))
        spokes = (np.abs(sin(t*3)) < .15+.075*cos(t*3)) | (d < rad*.27)
        machine((d < tooth) & ((d > rad*.71) | spokes), level, metal)
        for w, h, gain in ((.78, .3, 1.3), (.245, 1.1, 1.5), (.13, 1.75, .72)):
            machine(np.abs(d-rad*w) < max(.64,rad*.038), level+h, metal*gain, .65)
        machine((d < rad*.115) & (np.abs((x-cx)*.7+y-cy) > .5), level+2, metal*1.8)

    def arm(path, width, layer, tint, side):
        # Taper the tentacle by arc length so the siphons stay equally spaced.
        points = [np.array(path[0])]
        for b, c, d in path[1:]:
            start = points[-1]
            for t0 in np.linspace(.01, 1, 100):
                f = 1-t0
                points.append(f**3*start+3*t0*f*f*np.array(b)+3*t0*t0*f*np.array(c)+t0**3*np.array(d))
        points = np.array(points)
        arc = np.r_[0, np.linalg.norm(np.diff(points, axis=0), axis=1).cumsum()]
        u = np.linspace(0, arc[-1], int(arc[-1]*s*2))
        p = np.stack([np.interp(u, arc, coord) for coord in points.T], axis=1)
        normal = np.gradient(p, axis=0)[:, ::-1]*[-1, 1]
        normal /= np.linalg.norm(normal, axis=1)[:, None]
        w = width*(1-u/arc[-1])**.79+.45
        tile = np.zeros_like(x)
        def stroke(k, bias, value):
            for (px, py), size in zip(p+normal*w[:, None]*bias, w):
                cv2.circle(tile, (round(px*s),round(py*s)), max(1,round(size*k*s)), value, -1)
        stroke(1, 0, 1)
        sel = tile > 0
        depth = cv2.distanceTransform(sel.astype(np.uint8), cv2.DIST_L2, 5)/s
        height[sel] = layer + np.sqrt(depth[sel])*1.7
        alloy[sel] = tint
        for k, bias, value in ((.04, -.74, 2), (.034, -.50, 3), (.32, .57, 4)):
            stroke(k, bias*side, value)
            idx = tile == value
            height[idx] += -.38 if value != 2 else .3
            alloy[idx] *= {2:1.52, 3:.53, 4:.62}[value]
        i = 0
        while i < len(p) and w[i] > 1.65:
            center = tuple(np.round(s*(p[i]+normal[i]*side*w[i]*.52)).astype(int))
            for k, value in ((.33, 5), (.18, 6)):
                cv2.circle(tile, center, max(1,round(k*s*w[i])), value, -1)
            i += round((.78*w[i]+.6)*s*2)
        height[tile==5] += .85
        height[tile==6] -= .45
        alloy[tile==5] = tint*1.45
        alloy[tile==6] = .20

    return machine, wheel, arm


def brass():
    # Only the left half of the housing is milled, then reflected around the lens.
    s = 3
    x, y = grid(189, 282, s)
    r = np.hypot(x-189, y-144)
    a = np.arctan2(y-144, 189-x)
    grunge = noise(x, 2)*.06 + noise(x, 11)*.04 + noise(x, 45)*.05
    # The height map carries the bevel of every tooth and screw into a shared light.
    height = np.zeros_like(x)
    alloy = np.zeros_like(x)
    heat = np.zeros_like(x)

    machine, wheel, arm = engraver(x, y, s, height, alloy)

    for i, gear in enumerate([(123, 86, 25, 25), (121, 192, 34, 28), (15, 208, 36, 26),
                              (49, 85, 32, 27), (10, 134, 29, 22), (91, 122, 19, 17),
                              (66, 173, 41, 30), (103, 217, 20, 18)]):
        wheel(*gear, i*.72, 3+i*.29, .44+i*.04)

    arm([(165, 120), ((108, 160), (111, 50), (72, 71)), ((48, 85), (89, 101), (83, 80))],
        8, 7, .70, -1)
    arm([(144, 193), ((71, 169), (108, 254), (50, 224)), ((30, 214), (61, 197), (64, 212))],
        8, 8, .78, 1)
    arm([(-20, 192), ((36, 195), (6, 88), (48, 107)), ((76, 121), (38, 150), (36, 128)),
         ((35, 119), (46, 118), (47, 124))], 11, 9, .8, 1)
    arm([(155, 133), ((118, 101), (89, 216), (49, 181)), ((28, 159), (77, 138), (71, 162)),
         ((69, 173), (54, 170), (60, 162))], 13, 10, .99, 1)

    # Recessed enamel and stepped bronze bezel. Keep the opening free for the live sun.
    machine(r < 78+2*np.clip(3*cos(54*a), -1, 1), 14, .85)
    machine(r < 74.5, 13, .23)
    machine(r < 71.8, 15, 1.17)
    machine(r < 69, 14, .49)
    machine(r < 67.5, 15, 1.36)
    machine(r < 65, 11, .06)
    for n in range(-2, 3):
        theta = n*pi/4
        d = np.hypot(x-189+73*cos(theta), y-144-73*sin(theta))
        machine(d < 5.5, 16.5, .92, 1.5)
        machine(d < 3.8, 15.5, .10)
        machine(d < 2.6, 17, 1.2)
        heat += bell(d/2.4)*.88
    heat += .62*bell((r-63.7)/.77)*(.62+.38*sin(4*a))
    for i in range(65):
        dx, dy = rng.uniform(0, 119), rng.uniform(57, 260)
        distance = np.hypot(x-dx, y-dy)
        heat += (bell(distance/.74)+.23*bell(distance/4))*rng.random()

    height = cv2.GaussianBlur(height, (0, 0), .38*s)
    gy, gx = np.gradient(height)
    gx, gy = gx*s, gy*s
    nz = 1/np.sqrt(1 + gx*gx + gy*gy)
    occlusion = np.exp(-.39*np.maximum(0, cv2.GaussianBlur(height, (0, 0), 3*s)-height))
    key = np.clip((.7*gy+.26*gx+.65)*nz, 0, 1)
    glare = np.clip((.4*gy+.19*gx+.894)*nz, 0, 1)**15
    glint = np.clip((-.54*gy-.27*gx+.798)*nz, 0, 1)**14
    reflected = .11*sin(x*.13+y*.03)+.075*cos(a*6)
    light = ((.15+.46*key+reflected+grunge)*alloy+.59*glare+.68*glint)*occlusion
    light *= .65+.35*bell((r-75)/35)
    rgb = ramp(light, '0e0a09 321c13 673918 b67335 e9a954 ffdfa1 fff3c9')
    rgb += np.clip(heat,0,1)[...,None]*[255,94,15]
    rgb += (grunge*20)[...,None]
    fade = np.clip((y-39)/48,0,1)*np.clip((268-y)/67,0,1)
    fade *= 1-.92*bell((x-189)/91)*bell((y-248)/24)
    rgb = mix(np.array([17,12,10]), rgb, fade)
    full = np.concatenate((rgb, rgb[:, ::-1]), axis=1)
    save('ember_movement', full, (756,564))


if __name__ == '__main__':
    light_fields()
    iris()
    brass()
