"""Bake the arm joints, firebox and vanes of the live Ember emblem.

Run with Python, NumPy, OpenCV and Pillow. Source coordinates match EmberMechanism
and use the same height-field tools as the full-size call illustration.
"""
import cv2
import numpy as np
from PIL import Image
from watch_materials import OUT, grid, engraver, noise, ramp, mix, bell

S = 5
atlas = Image.new('RGBA', (600, 400))


def tile(left, top, width, height, carve):
    x, y = grid(width, height, S)
    z, metal, heat = [np.zeros_like(x) for _ in range(3)]
    machine, wheel, arm = engraver(x, y, S, z, metal)

    def stud(u, v, size):
        r = np.hypot(x-u, y-v)
        machine(r < size, 11, 1.39, 1.3)
        machine(r < .76*size, 10, .14)
        machine(r < .55*size, 11.5, .92)
        machine(r < .32*size, 12, 1.55)
        heat[:] += 1.4*bell(r/(size*.31))

    carve(x, y, machine, wheel, arm, stud, heat)
    mask = (z > 0).astype('uint8')
    edge = cv2.distanceTransform(1-mask, cv2.DIST_L2, 5)/S
    z = cv2.GaussianBlur(z, (0, 0), .38*S)
    ny, nx = np.gradient(-z*S)
    inv = 1/np.sqrt(1+nx*nx+ny*ny)
    key = np.clip((.65-.48*nx-.64*ny)*inv, 0, 1)
    softbox = np.clip((.90-.22*nx-.37*ny)*inv, 0, 1)**15
    rim = np.clip((.77+.64*nx+.12*ny)*inv, 0, 1)**9
    ao = np.exp(-.46*np.maximum(0, cv2.GaussianBlur(z, (0, 0), 2*S)-z))
    grain = .045*noise(x, 2)+.032*noise(x, 9)
    value = ((.16+.45*key+grain+.12*np.cos(.27*x+.13*y))*metal+.77*softbox+.80*rim)*ao
    warm = ramp(value, '100907 30160c 683311 b06024 e29d4a ffd582 fff3c6')
    cool = ramp(value, '080808 132122 21433d 5b7261 e6ce82 fff7d1')
    rgb = mix(warm, cool, np.clip((.78-metal)*1.8, 0, .83))
    rgb += (heat+cv2.GaussianBlur(heat, (0, 0), S*2.1)*.42)[..., None]*[305, 108, 18]
    rgb[mask == 0] = [16, 8, 6]
    alpha = np.maximum(mask, np.clip((2.0-edge)*1.15, 0, .98))
    rgba = np.dstack((rgb, alpha*255)).clip(0, 255).astype('uint8')
    img = Image.fromarray(rgba).resize((width*2, height*2), Image.Resampling.LANCZOS)
    atlas.paste(img, (left*2, top*2))


def firebox(x, y, cut, wheel, arm, stud, heat):
    r = np.hypot(x-100, y-100)
    a = np.arctan2(y-100, x-100)
    tooth = np.clip(3*np.cos(a*48), -1, 1)
    cut((r < 89+3*tooth) & (r > 47), 3, .52)
    cut((r < 86) & (r > 51), 4, .75)
    cut((r < 83.2) & (r > 52), 3, .32)
    # Strata in the molten well continue moving beneath the sliding armour.
    river = r-68 + 2*np.sin(8*a+1.4*np.sin(3*a))+1.25*np.sin(15*a)
    hot = bell(river/9) * (.84+.4*np.sin(9*a+.15*r)+noise(r, 9)*.08)
    heat[:] = hot + 1.52*bell((river+1.7*np.cos(23*a))/2.4) + .94*bell((r-58)/1.5)
    cut((r > 76) & (r < 82) & (np.cos(a*32+.1*r) < -.12), 5, .91)
    cut((r > 83) & (r < 85), 5.5, 1.25, .8)
    cut((r < 65) & (r > 59) & (np.cos(16*a-.13*r) > .71), 6, .38)
    for i in range(8):
        u = i*np.pi/4
        stud(100+85*np.cos(u), 100+85*np.sin(u), 4.6)


def root(x, y, cut, wheel, arm, stud, heat):
    arm([(25, 61), ((24, 39), (5, 38), (22, 23)), ((31, 16), (41, 32), (32, 35))],
        11, 3, .56, -1)
    arm([(25, 60), ((27, 39), (7, 10), (52, 18)), ((54, 19), (56, 20), (58, 22))],
        15, 5, 1.02, 1)
    stud(24, 46, 9.3)


def finger(x, y, cut, wheel, arm, stud, heat):
    arm([(14, 21), ((39, 17), (78, 29), (68, 50)),
         ((59, 68), (38, 53), (47, 41)), ((55, 32), (62, 45), (54, 46))],
        10.6, 6, 1.1, 1)
    stud(20, 21, 8.3)


def valve(x, y, cut, wheel, arm, stud, heat):
    u, v = x-40, y-25
    d = np.abs(u)
    # Two opposing cheeks and an inlaid Gothic spear on a dark steel valve.
    cut((d < 28) & (v > -16+d*.32) & (v < 19-d*.53), 4, 1.04, 2)
    cut((d < 24) & (v > -13+d*.32) & (v < 16-d*.53), 5, .37, 2)
    cut((d < 21) & (np.abs(v-.24*d) < 1.2) & (d > 9), 6, 1.41)
    cut((d < 11) & (v > -20+.66*d) & (v < 21-1.92*d), 7, 1.22, 2.3)
    cut((d < 7) & (v > -16+.66*d) & (v < 16-1.92*d), 8, .44, 1.8)
    heat[:] = np.where((v > -8) & (v < 11-2*d), 1.7*bell(d/2.1), 0)
    stud(40, 20, 6.5)
    for side in (-1, 1):
        stud(40+side*17, 24, 2.65)


if __name__ == '__main__':
    tile(0, 0, 200, 200, firebox)
    tile(202, 0, 84, 74, root)
    tile(202, 76, 96, 64, finger)
    tile(202, 142, 80, 50, valve)
    atlas.save(OUT/'ember_mechanism.webp', lossless=True, method=6)
