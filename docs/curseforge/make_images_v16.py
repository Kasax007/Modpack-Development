"""Images of the Dreamcraft CurseForge page, version 16 (December 2026, "less is more"): a few large shader pictures
in landscape with one title and one line each, the trailer card, the numbers strip and the quick-start strip.
The colours follow the official BisectHosting graphics of Dreamcraft (night sky, lavender, cream), like version 15.

  python3 docs/curseforge/make_images_v16.py FOOTAGE_DIR FONTS_DIR JAR_DIRS STILLS_DIR [what ...]

FOOTAGE_DIR, FONTS_DIR, JAR_DIRS: as for make_images_v15.py (its helpers and counts() are reused).
STILLS_DIR: the stills (1920x1080 PNG). Only needed for new pictures: the ones in use are kept in src_v16.
  Shader stills from the film harness (Complementary Reimagined in run/client/shaderpacks, shaderPack= set in
  run/client/config/iris.properties; enableEasterEggs = false in run/client/config/subtle_effects/general.toml, or every
  player wears a party hat: Subtle Effects shows its holiday hats all year in a development launch):
    cd tools/dctest && ./dcrun.sh stills -Pscene=film -Pstillsonly=1 -Prd=12 -Pfov=70 -Pxmx=6G -Pout=DIR \\
        -Pshots=castle,village,duel,tech,petsfront -Ptimes=castle:11300,village:3000,duel:4500,tech:4500,petsfront:4500
    (the stills land in DIR/stills; one takes about 4.5 minutes with shaders on llvmpipe)
  The quest book (questbook.png), shaders off, with the progress of a player in the middle of the pack:
    ./dcrun.sh qbook -Pscene=quests -Pchapters=power -Pwin=1920x1080 -Pgui=3 -Pqdone=<hex ids of finished quests>
    (screenshot q_g3_c01_power.png in $SP/dcrun/qbook; the ids: python3 tools/dctest/qdone.py, see there)
what: hero facts cards start html (default: all; html writes docs/curseforge/description.html from
description_v16.template.html with the numbers and the mod list of pack/mods.json).

Every number on the pictures comes from make_images_v15.counts()."""
import os
import sys

from PIL import Image, ImageDraw, ImageEnhance, ImageFilter, ImageFont

STILLS = sys.argv[4]
WHAT = sys.argv[5:] or ['all']
sys.argv = sys.argv[:4]
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import make_images_v15 as v15  # noqa: E402  (reads FOOTAGE_DIR FONTS_DIR JAR_DIRS from sys.argv)

W = 1600
CARD_H = 700
SRC = os.environ.get('DC16_SRC') or os.path.join(v15.HERE, 'src_v16')
NIGHT = v15.SKY0
CREAM = v15.CREAM
LAVENDER = (196, 184, 255)
WHITE = (255, 255, 255)
C = v15.counts()
PETS = os.environ.get('DC16_PETS', 'petsfront')       # the still of the pets card
BOOK_CROP = (0, 0, 0.697, 1.0)                         # chapter list and map, without the buttons at the top right


def lilita(size):
    return v15.font(size)


def bold(size):
    return v15.small(size)


def semi(size):
    return ImageFont.truetype(os.path.join(v15.FONTS, 'InterDisplay-SemiBold.otf'), size)


# ----------------------------------------------------------------------------------------------- pictures
def still(name):
    """A landscape still: src_v16/<name>.jpg (kept in the repository) or STILLS_DIR/<name>.png (fresh from the film)."""
    kept = os.path.join(SRC, name + '.jpg')
    fresh = os.path.join(STILLS, name + '.png')
    if os.path.exists(fresh):
        os.makedirs(SRC, exist_ok=True)
        im = Image.open(fresh).convert('RGB')
        if not os.path.exists(kept) or os.path.getmtime(kept) < os.path.getmtime(fresh):
            im.save(kept, quality=92, optimize=True)
        return im
    return Image.open(kept).convert('RGB')


def footage(spec):
    """'group/clip@t' of the archive footage, kept in src_v16 as well."""
    kept = os.path.join(SRC, spec.replace('/', '_').replace('@', '_') + '.jpg')
    if os.path.exists(kept):
        return Image.open(kept).convert('RGB')
    im = v15.frame(spec)
    os.makedirs(SRC, exist_ok=True)
    im.save(kept, quality=92, optimize=True)
    return im


def grade(im, b=1.0, c=1.04, s=1.06):
    return ImageEnhance.Color(ImageEnhance.Contrast(ImageEnhance.Brightness(im).enhance(b)).enhance(c)).enhance(s)


# ----------------------------------------------------------------------------------------------- type
def spaced(d, xy, text, f, fill, track=0.16):
    """Text with letter spacing (track: fraction of the font size), left aligned at xy (top)."""
    x, y = xy
    for ch in text:
        d.text((x, y), ch, font=f, fill=fill)
        x += d.textlength(ch, font=f) + f.size * track
    return x


def spaced_width(d, text, f, track=0.16):
    return sum(d.textlength(ch, font=f) for ch in text) + f.size * track * (len(text) - 1)


def soft_shadow(im, draw_fn, blur=14, alpha=170, color=(10, 0, 30)):
    """Draws draw_fn(d) twice: blurred in a dark colour (shadow), then sharp on top."""
    lay = Image.new('RGBA', im.size, (0, 0, 0, 0))
    draw_fn(ImageDraw.Draw(lay), color + (alpha,))
    im.alpha_composite(lay.filter(ImageFilter.GaussianBlur(blur)))
    top = Image.new('RGBA', im.size, (0, 0, 0, 0))
    draw_fn(ImageDraw.Draw(top), None)
    im.alpha_composite(top)


def wrap(d, s, f, width):
    """Wraps s into as few lines as width allows, then evens them out (no single word alone on the last line)."""
    def greedy(w):
        lines = ['']
        for word in s.split():
            t = (lines[-1] + ' ' + word).strip()
            if d.textlength(t, font=f) <= w or not lines[-1]:
                lines[-1] = t
            else:
                lines.append(word)
        return lines

    n = len(greedy(width))
    lo, hi = 1, int(width)
    while lo < hi:                       # the narrowest width that still needs only n lines
        mid = (lo + hi) // 2
        if len(greedy(mid)) <= n:
            hi = mid
        else:
            lo = mid + 1
    return greedy(lo)


def text_block(im, kicker, title, line, side='left', margin=84, bottom=78, width=760):
    """Kicker (small caps, spaced), title, one line of text; bottom-left or bottom-right of the picture."""
    d = ImageDraw.Draw(im)
    fk, ft, fl = bold(32), lilita(104), semi(46)          # sized so the line still reads on a phone (1600 px -> 390 px)
    lines = wrap(d, line, fl, width) if line else []
    lh = 58
    h = 40 + 112 + lh * len(lines)
    y0 = im.height - bottom - h
    right = side == 'right'

    def x_of(w):
        return im.width - margin - w if right else margin

    def draw(dd, col):
        kw = spaced_width(dd, kicker, fk)
        kx = x_of(kw + 44)
        v15.sparkle(dd, kx + 13, y0 + 18, 14, col or CREAM)
        spaced(dd, (kx + 40, y0), kicker, fk, col or LAVENDER)
        tw = dd.textlength(title, font=ft)
        dd.text((x_of(tw), y0 + 34), title, font=ft, fill=col or CREAM)
        for i, ln in enumerate(lines):
            lw = dd.textlength(ln, font=fl)
            dd.text((x_of(lw), y0 + 40 + 112 + lh * i), ln, font=fl, fill=col or (255, 255, 255, 236))

    soft_shadow(im, draw, blur=16, alpha=200)


# ----------------------------------------------------------------------------------------------- shading
def shade(w, h, side='left', strength=1.0):
    """Night-coloured gradient behind the text (from the text corner) plus a light vignette."""
    a = Image.new('L', (w, h), 0)
    px = a.load()
    for y in range(h):
        ty = max(0.0, (y / h - 0.32) / 0.68)                        # 0 above a third, 1 at the bottom
        for x in range(0, w, 4):
            tx = x / w if side == 'left' else 1 - x / w
            side_t = max(0.0, 1 - tx / 0.62)                          # 1 at the text edge, 0 at 62 % of the width
            v = max(ty ** 1.6 * 0.82, (side_t ** 1.5) * ty ** 0.6 * 0.9)
            vign = ((x / w - 0.5) ** 2 + (y / h - 0.5) ** 2) * 0.55
            val = int(255 * min(0.94, (v + vign) * strength))
            for k in range(4):
                if x + k < w:
                    px[x + k, y] = val
    lay = Image.new('RGBA', (w, h), NIGHT + (255,))
    lay.putalpha(a.filter(ImageFilter.GaussianBlur(6)))
    return lay


def frame_line(im, width=3, col=(150, 140, 249, 200)):
    """A thin lavender frame, like the outline of the official graphics."""
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, im.width - 1, im.height - 1], outline=col, width=width)


# ----------------------------------------------------------------------------------------------- the cards
def card(name, pic, kicker, title, line, side='left', focus=(0.5, 0.5), zoom=1.0, enh=(1.0, 1.04, 1.06), strength=1.0,
         width=760):
    """One feature card. zoom 1.2 is a 1:1 crop of a 1920x1080 still; with focus the player can be moved away from the
    text (focus is the centre of the crop as a fraction of the picture)."""
    im = v15.fit(grade(pic, *enh), W, CARD_H, focus=focus, zoom=zoom).convert('RGBA')
    im.alpha_composite(shade(W, CARD_H, side, strength))
    text_block(im, kicker, title, line, side, width=width)
    frame_line(im)
    v15.save(im.convert('RGB'), name)


def window(pic, w, r=18, border=4):
    """A screenshot as a floating window: rounded corners and a cream border."""
    h = round(pic.height * w / pic.width)
    s = pic.resize((w, h), Image.LANCZOS)
    out = Image.new('RGBA', (w + 2 * border, h + 2 * border), (0, 0, 0, 0))
    ImageDraw.Draw(out).rounded_rectangle([0, 0, out.width - 1, out.height - 1], r + border, fill=CREAM + (255,))
    out.alpha_composite(v15.rounded(s, r), (border, border))
    return out


def quests_card(name, book, bg):
    """The quest book floats over a blurred shader landscape; the Dream Star glows next to the text."""
    im = v15.fit(grade(bg, 0.9, 1.0, 1.05), W, CARD_H, focus=(0.5, 0.45)).filter(ImageFilter.GaussianBlur(7)).convert('RGBA')
    im.alpha_composite(shade(W, CARD_H, 'left', 1.05))
    # the book: the left part of the quest screen (chapter list and the quest map), as a window on the right,
    # as wide as the room next to the title allows
    title = 'Follow the Dream'
    tw = ImageDraw.Draw(im).textlength(title, font=lilita(104))
    room = W - 70 - (84 + tw + 56) - 8
    b = book.crop(BOOK_CROP and tuple(int(v * s) for v, s in zip(BOOK_CROP, (book.width, book.height) * 2))
                  or (0, 0, int(book.width * 0.70), book.height))
    win = window(b, int(min(720, room)))
    x, y = W - win.width - 70, (CARD_H - win.height) // 2
    v15.glow(im, win.split()[3], (x, y), radius=26, alpha=70)
    v15.shadowed(im, win, (x, y), blur=18, offset=(0, 12), alpha=190)
    star = v15.tex('questsicons:item/dream_star', 112)
    sx, sy = 84, 96
    v15.glow(im, star.split()[3], (sx, sy), radius=22, alpha=150, color=(255, 170, 255))
    im.alpha_composite(star, (sx, sy))
    text_block(im, 'THE QUEST BOOK', title,
               f"{C['quests']} quests in {C['chapters']} chapters lead you to the Dream Star.",
               'left', width=min(640, int(x - 84 - 40)))
    frame_line(im)
    v15.save(im.convert('RGB'), name)


def cards():
    quests_card('card_quests_v16.jpg', still('questbook'), still('castle'))
    # the player stands in the middle of each still: the crops move them to the side opposite the text
    card('card_magic_v16.jpg', still('duel'), 'MAGIC & MONSTERS', 'Master Magic',
         'Become a wizard, paladin, archer or rogue. Fight mutant monsters.', 'right', focus=(1.0, 0.55), zoom=1.2,
         width=700)
    card('card_worlds_v16.jpg', still('village'), 'EXPLORATION', 'Explore New Worlds',
         f"{C['biomes']} new biomes, castles and villages, a new Nether and a new End.", 'left', focus=(0.0, 0.53),
         zoom=1.4, width=820)
    card('card_tech_v16.jpg', still('tech'), 'TECHNOLOGY', 'Build Machines',
         'Tech Reborn, Energized Power and all of RFTools: power, ores, quarries and teleporters.', 'right',
         focus=(1.0, 0.55), zoom=1.2)
    card('card_sea_v16.jpg', footage('bc3v2/r_setsail@2.0'), 'FROM MY MOD BEACH CRAFT', 'Sail the Endless Sea',
         'Build your own raft and explore a whole ocean dimension.', 'left', focus=(0.5, 0.5))
    card('card_pets_v16.jpg', still(PETS), 'FROM MY MOD TAMACRAFT', 'Find Rare Pets',
         f"{C['pets']} rare pets to tame, each with its own talent.".replace('10 ', 'Ten ', 1), 'right',
         focus=(0.52, 0.55), zoom=1.2, width=600, strength=0.9)


# ----------------------------------------------------------------------------------------------- trailer card
def hero(name='hero_v16.jpg', length='0:44'):
    """The trailer card: the castle shot, the play button and the title bottom-left (the player stands in the middle)."""
    h = 820
    im = v15.fit(grade(still('castle'), 1.0, 1.04, 1.05), W, h, focus=(0.5, 0.5)).convert('RGBA')
    im.alpha_composite(shade(W, h, 'left', 1.05))
    text_block(im, f'DREAMCRAFT IN {length.split(":")[1]} SECONDS', 'Watch the Trailer', '', 'left', bottom=70)
    p = v15.play_glyph(150)
    v15.shadowed(im, p, (84, h - 70 - 152 - 150 - 34), blur=16, offset=(0, 10), alpha=170)
    d = ImageDraw.Draw(im)
    f = bold(30)
    tw = d.textlength(length, font=f)
    d.rounded_rectangle([W - 70 - tw - 36, h - 92, W - 70, h - 40], 12, fill=(0, 0, 0, 200))
    d.text((W - 70 - 18, h - 66), length, font=f, fill=WHITE, anchor='rm')
    frame_line(im)
    v15.save(im.convert('RGB'), name)


# ----------------------------------------------------------------------------------------------- strips
def panel(w, h, seed):
    im = v15.night(w, h, seed=seed, n_stars=w * h // 14000)
    return im


def facts(name='facts_v16.png'):
    h = 290
    im = panel(W, h, 31)
    d = ImageDraw.Draw(im)
    items = [(C['mods'], 'MODS'), (C['quests'], 'QUESTS'), (C['biomes'], 'NEW BIOMES'), (C['pets'], 'RARE PETS')]
    cw = W / len(items)
    for i, (n, label) in enumerate(items):
        cx = cw * i + cw / 2
        if i:
            d.line([(cw * i, 70), (cw * i, h - 70)], fill=(150, 140, 249, 120), width=2)

        def draw(dd, col, cx=cx, n=n, label=label):
            dd.text((cx, 136), str(n), font=lilita(132), fill=col or CREAM, anchor='ms')
            fk = bold(32)
            lw = spaced_width(dd, label, fk, 0.2)
            spaced(dd, (cx - lw / 2, 176), label, fk, col or LAVENDER, 0.2)
        soft_shadow(im, draw, blur=10, alpha=150)
    d = ImageDraw.Draw(im)
    d.rounded_rectangle([0, 0, W - 1, h - 1], 28, outline=(150, 140, 249, 220), width=3)
    v15.save(v15.rounded(im, 28), name)


def start(name='start_v16.png'):
    h = 360
    im = panel(W, h, 47)
    d = ImageDraw.Draw(im)
    fk = bold(30)
    k = 'BEFORE YOU START'
    kw = spaced_width(d, k, fk)
    spaced(d, (W / 2 - kw / 2, 44), k, fk, LAVENDER)
    items = [(v15.ram_glyph(76), '8 GB RAM', 'recommended'),
             (v15.tex('farmersdelight:item/hot_cocoa', 72), 'Java 25', 'comes with the app'),
             (v15.tex('minecraft:item/amethyst_shard', 72), f"{C['shaders']} Shaders", 'included, off by default'),
             (v15.tex('minecraft:item/ender_eye', 72), 'Server Pack', 'in the Files tab')]
    cw = W / len(items)
    for i, (ic, big, sub) in enumerate(items):
        cx = cw * i + cw / 2
        if i:
            d.line([(cw * i, 120), (cw * i, h - 60)], fill=(150, 140, 249, 110), width=2)
        im.alpha_composite(ic, (int(cx - ic.width / 2), 118 + (76 - ic.height) // 2))
        d = ImageDraw.Draw(im)
        d.text((cx, 262), big, font=lilita(58), fill=CREAM, anchor='ms')
        d.text((cx, 306), sub, font=semi(29), fill=(255, 255, 255, 220), anchor='ms')
    d.rounded_rectangle([0, 0, W - 1, h - 1], 28, outline=(150, 140, 249, 220), width=3)
    v15.save(v15.rounded(im, 28), name)


# ----------------------------------------------------------------------------------------------- the page
IMG_URL = 'https://raw.githubusercontent.com/Kasax007/Modpack-Development/26.3/docs/curseforge/img/'
BISECT = ('https://www.bisecthosting.com/configure?id=597&amp;plan=minecraft&amp;billing_cycle=monthly&amp;game_version=java'
          '&amp;modpack=27187&amp;source=mod&amp;aid=4395')


def esc(s):
    return s.replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;')


def modlist():
    """The mod list from pack/mods.json plus the two own mods tools/mkpack.py adds (Quest Icons, Beach Craft). "(client)" =
    not in the server pack: client mods and what tools/slim_server.py and the upload plans leave out there."""
    import glob
    import json
    sys.path.insert(0, os.path.join(v15.REPO, 'tools'))
    import slim_server
    # each server pack is built from the one before, so what one release left out stays out
    plans = [json.load(open(p)) for p in glob.glob(os.path.join(v15.REPO, 'tools', 'weekly', 'plan-*.json'))]
    # Drippy says it runs on both sides, but mkpack.py keeps it out of the server pack (client_only.json)
    out_ids = set(slim_server.DROP) | {i for d in plans for p in d.get('packs', []) for i in p.get('server_nojar', {})} | {'drippyloadingscreen'}
    mods = json.load(open(os.path.join(v15.REPO, 'pack', 'mods.json')))
    own = [{'title': 'Quest Icons', 'slug': 'quest-icons', 'file': 'QuestIcons.jar', 'env': '*'},
           {'title': 'Beach Craft', 'slug': 'beach-craft', 'file': 'raft.jar', 'env': '*'}]
    jars = sorted((m for m in mods + own if m['file'].endswith('.jar') and not v15.server_only(m)), key=lambda m: m['title'].lower())
    server = sorted((m for m in mods if v15.server_only(m)), key=lambda m: m['title'].lower())
    shaders = sorted((m for m in mods if not m['file'].endswith('.jar')), key=lambda m: m['title'].lower())
    out = ['<ul>']
    for m in jars:
        side = ' <em>(client)</em>' if m.get('env') == 'client' or m.get('modid') in out_ids else ''
        out.append(f'<li><a href="https://www.curseforge.com/minecraft/mc-mods/{m["slug"]}" rel="nofollow">{esc(m["title"])}</a>{side}</li>')
    out.append('</ul>')
    if server:
        out.append('<p><strong>Only in the server pack</strong></p>')
        out.append('<ul>')
        for m in server:
            out.append(f'<li><a href="https://www.curseforge.com/minecraft/mc-mods/{m["slug"]}" rel="nofollow">{esc(m["title"])}</a></li>')
        out.append('</ul>')
    out.append('<p><strong>Shader packs</strong> (off by default)</p>')
    out.append('<ul>')
    for m in shaders:
        out.append(f'<li><a href="https://www.curseforge.com/minecraft/shaders/{m["slug"]}" rel="nofollow">{esc(m["title"])}</a></li>')
    out.append('</ul>')
    if len(jars) != C['mods']:
        sys.exit(f'mod list has {len(jars)} mods, counts() says {C["mods"]}')
    return '\n'.join(out)


def html(name='description.html'):
    from string import Template
    t = Template(open(os.path.join(v15.HERE, 'description_v16.template.html'), encoding='utf-8').read())
    page = t.substitute(img=IMG_URL, bisect=BISECT, mods=C['mods'], quests=C['quests'], chapters=C['chapters'],
                        biomes=C['biomes'], pets=C['pets'], shaders=C['shaders'], modlist=modlist())
    path = os.path.join(os.environ.get('DC16_HTML') or v15.HERE, name)
    open(path, 'w', encoding='utf-8').write(page)
    print(f'{name}: {len(page.encode())} bytes')


if __name__ == '__main__':
    v15.OUT = os.environ.get('DC16_OUT') or os.path.join(v15.HERE, 'img')
    jobs = {'hero': hero, 'facts': facts, 'cards': cards, 'start': start, 'html': html}
    for k, f in jobs.items():
        if 'all' in WHAT or k in WHAT:
            f()
