"""Render ChatAir launcher artwork. Run with Pillow, NumPy and OpenCV.

The coordinate radius 1 is the visible 72 dp disk of a 108 dp adaptive icon.
Android can move the artwork and the full-bleed background independently.
"""
from pathlib import Path
import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFont

WATCH = Path(__file__).resolve().parents[1]
RES = WATCH / 'src/main/res'
OUT = WATCH / 'build/qa'
S = 324
Y, X = (np.indices((3*S, 3*S), dtype=np.float32)+.5)/S-1.5
R, A = np.hypot(X, Y), np.arctan2(Y, X)
sin, cos, pi = np.sin, np.cos, np.pi


def clip(t):
    return np.clip(t, 0, 1)


def bell(x):
    return np.exp(-x*x)


def ramp(t, colors):
    stops = np.asarray([list(bytes.fromhex(c)) for c in colors.split()])
    return np.stack([np.interp(t, np.linspace(0, 1, len(stop)), stop)
                     for stop in stops.T], axis=-1).astype(np.float32)


def byte(channel):
    return np.clip(channel+.5, 0, 255).astype(np.uint8)


def blank():
    return Image.new('RGBA', (3*S, 3*S))


def paint(image, mask, color):
    if isinstance(color, str):
        layer = Image.new('RGBA', image.size, '#'+color)
    else:
        layer = Image.fromarray(byte(color)).convert('RGBA')
    layer.putalpha(Image.fromarray(byte(255.*mask)))
    image.alpha_composite(layer)


def bars(image, color, scale=1):
    # ChatAir's five sound pins, drawn as capsules to survive a 32 px launcher grid.
    x = np.abs(X)/scale
    i = np.minimum(2, np.round(x/.145))
    d = np.hypot(x-i*.145, np.maximum(0, np.abs(Y)/scale-.246+i*.111))
    paint(image, d < .048, color)


def silver():
    field = .35*bell((R-.62)/.22)+.25*bell((X+.43)/.4)*bell((Y+.44)/.4)
    field += .13*bell((Y+X*.33+.38)/.22)+.07*X
    back, mark = blank(), blank()
    paint(back, R >= 0, ramp(field, '020306 0c1422 1a2c46 506782'))
    paint(mark, .53*bell((R-.63)/.19), '41628d')
    bands = []
    for sign in [-1, 1]:
        u, v = .834*X+sign*.552*Y, -.552*sign*X+.834*Y
        t = np.arctan2(v/.535, u/.83)
        d = (np.hypot(u/.83, v/.535)-1)*.67
        sheen = .51+.32*cos(2*t+sign*1.16)+.09*sin(5*t-.9)+.07*cos(7*t+.6)
        sheen += .26*bell((d+.015)/.019)-.28*bell((d-.023)/.018)
        sheen += .41*bell((np.abs(d)-.051)/.006)
        metal = ramp(sheen, '213656 607ea5 adcae8 edf7ff ffffff')
        band = blank()
        paint(band, .58*bell((d-.021)/.072), '020813')
        paint(band, np.abs(d) < .056, metal)
        paint(band, np.abs(d+.09) < .007, 'd6ecff')
        bands.append(band)
    # Interleave the rings at successive crossings.
    bottom = Image.alpha_composite(*bands)
    top = Image.alpha_composite(*bands[::-1])
    mark.alpha_composite(Image.composite(top, bottom, Image.fromarray(byte(255.*(X*X > Y*Y)))))
    bars(mark, 'f4fbff')
    return back, mark


def snow():
    back, mark = blank(), blank()
    field = .42+.35*R+.18*Y+.12*X-.22*bell((Y-.16*X-.64)/.37)
    paint(back, R >= 0, ramp(field, 'fcffff f6faff e4edf9 c6d6ed'))
    paint(mark, .33*bell((R-.64)/.23), '8ba8c5')
    # A continuous cup rolls from a deep blue fold to a white lip on each petal.
    phase = A*8/(2*pi)-.51*R**1.75+.18
    side = (phase+.5)%1-.5
    width = .56*np.sqrt(clip(1-((R-.495)/.37)**2))
    edge = width-np.abs(side)
    u = side/(width+.001)
    glaze = .18+.54*(1+u)/2+.21*bell((R-.85)/.148)
    glaze -= .21*bell((u+.48)/.39)+.17*bell((R-.31)/.16)
    glaze += .23*bell((edge-.008)/.041)+.11*bell((u-.39)/.24)
    petal = ramp(glaze, '0b1c33 1b334f 3d597b 87a1be caddf4 ffffff')
    paint(mark, edge > 0, petal)
    paint(mark, (R < .327), ramp(.49+Y*1.85, 'ffffff f5fbff b1c9e4 6a8aa9'))
    paint(mark, (R < .3), ramp(.33+Y, 'ffffff f3faff dbe8fa'))
    bars(mark, '10213b', .735)
    return back, mark


def path(points):
    mask = np.zeros_like(R, np.uint8)
    cv2.fillPoly(mask, [np.rint((np.array(points)+1.5)*S).astype('int32')], 1)
    return mask


def outline(shape, radius):
    return cv2.distanceTransform(1-shape, cv2.DIST_L2, 5) < radius*S


def transmitter_bolt():
    return path([(-.026, -.721), (.343, -.721), (.067, -.151), (.347, -.194),
                 (-.228, .727), (-.087, .071), (-.333, .115)])


def radio():
    back, mark = blank(), blank()
    ink, cream = '15171a', 'fff3c4'
    paper = ramp(.51+.45*Y+.17*X, 'ffd150 ff9d21 f35419 a02a18')
    paint(back, R >= 0, paper)
    # Offset screen dots and flat rays, as on a comic printed in three inks.
    dots = np.hypot(((X+.38*Y)*19+.5)%1-.5, ((Y-.38*X)*19+.5)%1-.5)
    paint(back, (dots < .25+.1*Y)*.61, 'ab2316')
    rays = sin(19*A+2.5*sin(6*A+.13)+3)
    paint(back, rays > .77+.11*cos(7*A), 'ffcf43')
    paint(back, (.48*sin(37*A+.7)+.52*sin(18*A) > .72)*.9, '91221b')
    paint(back, (sin(49*A+4*sin(13*A)) > .984)*(R < 1.12), ink)
    n = np.arange(32)
    angle = n*pi/16-.11
    radius = np.where(n%2, .59+.05*cos(3*angle), .86+.068*sin(7*angle+.16))
    burst = path(np.stack([radius*cos(angle), radius*sin(angle)], axis=1))
    paint(mark, outline(burst, .031), ink)
    paint(mark, burst, cream)
    paint(mark, np.hypot(X, Y) < .592, ink)
    for position, height in [(.489, .189), (.631, .086)]:
        d = np.hypot(np.abs(X)-position, np.maximum(0, np.abs(Y)-height))
        paint(mark, d < .091, ink)
        paint(mark, d < .046, cream)
    # Replace the middle sound pin with the transmitter bolt.
    bolt = transmitter_bolt()
    offset = np.roll(bolt, (round(.038*S), round(.047*S)), axis=(0, 1))
    paint(mark, outline(offset, .056), ink)
    paint(mark, offset, 'e2500c')
    paint(mark, outline(bolt, .037), ink)
    paint(mark, bolt, ramp(.51+.68*Y, 'fffab9 ffe730 ffc018 ff730a'))
    paint(mark, path([(-.003, -.694), (.300, -.694), (.248, -.599), (.048, -.599),
                      (-.241, .014)]), 'fffcd9')
    paint(mark, path([(.042, -.113), (.289, -.147), (.224, -.057),
                      (.005, -.033)]), cream)
    paint(mark, bolt*(dots < .237)*(Y > .08), 'ec7706')
    return back, mark


def ember():
    back, mark = blank(), blank()
    gold = '39190c 79401a c47d32 ffc76a fff6ce'
    paint(back, R >= 0, ramp(.81-.28*R+.13*sin(12*A), '0d0706 210e07 502109 8c370b'))
    # A recessed train of brass gears continues under the mask edges.
    for i in range(8):
        phase = i*pi/4+pi/8
        u, v = X-1.011*cos(phase), Y-1.011*sin(phase)
        d, t = np.hypot(u, v), np.arctan2(v, u)
        tooth = .201+.019*np.clip(cos(16*t+phase)*4, -1, 1)
        blanking = (d < tooth) & ((d > .138) | (np.abs(sin(3*t)) < .26) | (d < .054))
        edge = .37*bell((d-.155)/.011)
        alloy = ramp(.33+.18*sin(2*t-1)+edge+.25*bell((d-tooth)/.01), gold)
        paint(back, blanking, alloy)
    paint(mark, .86*bell((R-.77)/.106), '130702')
    paint(mark, R < .828, '1c0d06')
    shine = .53+.25*cos(2*A-1.3)+.10*sin(5*A+.3)+.06*cos(11*A)
    # Alternating long and short faceted rays beneath the retaining bezel.
    phase = A*24/(2*pi)
    flank = (phase+.5)%1-.5
    length = .811+.047*cos(np.round(phase)*pi)
    ray = (np.abs(flank) < .49*(length-R)/(length-.55)) & (R > .55)
    paint(mark, ray, ramp(shine+.29*np.sign(flank)+.13*bell((R-.68)/.08), gold))
    paint(mark, (R < .871) & (R > .858), ramp(shine, gold))
    paint(mark, (R < .627) & (R > .51),
          ramp(shine+.31*sin(145*R-1.35)+.18*cos(71*R), gold))
    paint(mark, np.abs(R-.569) < .009, '321305')
    # Countersunk screw heads on the four cardinal points of the housing.
    u = np.maximum(np.abs(X), np.abs(Y))-.845
    v = np.minimum(np.abs(X), np.abs(Y))*np.sign(X*Y)
    d = np.hypot(u, v)
    paint(mark, d < .071, '241105')
    paint(mark, d < .054, ramp(.39+.27*sin(84*d)+.32*sin(34*u), gold))
    paint(mark, (d < .041) & (np.abs(v-.67*u) < .008), '3a1707')
    # Fibres grow outward from a luminous inner rim. The dark pupil holds the voice mark.
    fibre = .14*sin(69*A+2*sin(13*A)+14*R)+.11*cos(137*A+sin(9*A)-8*R)
    iris = .36+.1*Y+.1*sin(11*A)+.12*sin(26*A+R)+fibre
    iris += .26*bell((R-.428)/.115)+.48*bell((R-.335)/.047)-.29*bell((R-.517)/.03)
    paint(mark, R < .518, ramp(iris, '531309 a22a08 df4e0b ff9421 ffd05c fff7cd'))
    paint(mark, np.abs(R-.309) < .019, 'fff2b3')
    paint(mark, R < .301, ramp(.17+.33*R+.18*Y, '0c0504 260c02 753400'))
    bars(mark, 'fff1ba', .734)
    return back, mark


def monochrome(name):
    """Draw the silhouette explicitly. Android supplies the two wallpaper colors."""
    mark, ink = blank(), 'ffffff'
    if name == 'obsidian':
        # Give the passing band a cutout through the one behind it.
        u, v = .834*X+.552*Y, -.552*X+.834*Y
        d = np.abs(np.hypot(u/.82, v/.49)-1)*.65
        front = np.where(X*X > Y*Y, d, d[::-1])
        rear = np.where(X*X > Y*Y, d[::-1], d)
        paint(mark, (front < .056) | ((rear < .056) & (front > .119)), ink)
        bars(mark, ink)
    elif name == 'snow':
        phase = A*8/(2*pi)-.51*R**1.75+.18
        side = (phase+.5)%1-.5
        petal = ((R-.61)/.254)**2+(side/.405)**2 < 1
        paint(mark, petal, ink)
        bars(mark, ink, .84)
    elif name == 'radio':
        paint(mark, transmitter_bolt(), ink)
        for position, height in [(.48, .222), (.686, .09)]:
            d = np.hypot(np.abs(X)-position, np.maximum(0, np.abs(Y)-height))
            paint(mark, d < .068, ink)
        for side in [-1, 1]:
            flash = np.array([[-.68, -.398], [-.553, -.553], [-.426, -.464],
                              [-.412, -.676], [-.255, -.717], [-.295, -.334]])
            paint(mark, path(flash*side), ink)
    elif name == 'ember':
        phase = A*16/(2*pi)
        length = .818+.065*cos(np.round(phase)*pi)
        tooth = np.abs((phase+.5)%1-.5) < .445*(length-R)/(length-.494)
        paint(mark, (R > .39) & ((R < .506) | tooth), ink)
        bars(mark, ink, .91)
    return mark


def save(name, image, layer):
    path = RES / 'drawable-nodpi' / f'launcher_{name}_{layer}.webp'
    image = image.resize((324, 324), Image.Resampling.LANCZOS)
    if layer == 'back':
        image = image.convert('RGB')
    image.save(path, quality=97, method=6)
    # Proof the decoded resources, including compression and adaptive icon crop.
    with Image.open(path) as im:
        return im.convert('RGBA')


def render(name, illustrator):
    back, mark = illustrator()
    image = Image.alpha_composite(save(name, back, 'back'), save(name, mark, 'mark'))
    visible = image.crop((54, 54, 270, 270))
    legacy = visible.resize((192, 192), Image.Resampling.LANCZOS)
    legacy.putalpha(Image.fromarray(byte((R < 1)*255.)).crop((S//2, S//2, 5*S//2, 5*S//2))
                    .resize(legacy.size, Image.Resampling.LANCZOS))
    legacy.save(RES / 'mipmap-xxxhdpi' / f'launcher_{name}.png', optimize=True)
    xml = f'''<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/launcher_{name}_back"/>
    <foreground android:drawable="@drawable/launcher_{name}_mark"/>
    <monochrome android:drawable="@drawable/launcher_{name}_mono"/>
</adaptive-icon>
'''
    (RES / 'mipmap-anydpi-v26' / f'launcher_{name}.xml').write_bytes(xml.encode('utf-8'))
    return visible


def proof(images, mono=False):
    sheet = Image.new('RGB', (1200, 564), '#10141b')
    draw = ImageDraw.Draw(sheet)
    font = Path('C:/Windows/Fonts/msyhbd.ttc')
    face = ImageFont.truetype(str(font), 24) if font.exists() else ImageFont.load_default(24)
    labels = ['曜黑', '初雪', '荒原电台', '熔金余烬'] if font.exists() else [f.__name__ for _, f in ICONS]
    draw.rectangle((0, 450, 1200, 564), fill='#e4e8ef')
    for i, image in enumerate(images):
        x = 159+294*i
        draw.text((x, 41), labels[i], anchor='mm', fill='#eff4fc', font=face)
        for y, size, rounded in [(185, 216, False), (367, 80, True), (506, 48, False)]:
            mask = Image.new('L', (size*4, size*4))
            ImageDraw.Draw(mask).rounded_rectangle((0, 0, size*4-1, size*4-1),
                                                  radius=size if rounded else 2*size, fill=255)
            icon = image.resize((size, size), Image.Resampling.LANCZOS)
            if mono:
                colors = ('#b2d4ff', '#193754') if y < 450 else ('#193754', '#b2d4ff')
                icon = Image.composite(*(Image.new('RGB', icon.size, c) for c in colors),
                                       icon.getchannel('A'))
            sheet.paste(icon,
                        (x-size//2, y-size//2), mask.resize((size, size), Image.Resampling.LANCZOS))
    sheet.save(OUT / ('launcher-monochrome.png' if mono else 'launcher-icons.png'))


ICONS = [('obsidian', silver), ('snow', snow), ('radio', radio), ('ember', ember)]
if __name__ == '__main__':
    for folder in ['mipmap-anydpi-v26', 'mipmap-xxxhdpi', 'drawable-nodpi']:
        (RES / folder).mkdir(exist_ok=True)
    OUT.mkdir(parents=True, exist_ok=True)
    proof([save(name, monochrome(name), 'mono').crop((54, 54, 270, 270))
           for name, _ in ICONS], mono=True)
    proof([render(name, f) for name, f in ICONS])
