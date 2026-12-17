"""loading_layouts.py: FancyMenu v3 layouts that give Minecraft's loading screens the Dreamcraft background.

Since 26.x the world loading, connecting, saving, waiting and disconnected screens draw the vanilla menu background
(author, 17.12.2026: "bei den ganzen Loading Screens taucht jetzt der Vanilla-Hintergrund wieder auf"). Each screen
gets a layout with one image background (assets/dreamcraft/loading_dark.jpg: the Drippy loading art, blurred and
darkened so the white vanilla text stays readable); the vanilla texts, buttons and the chunk progress stay as they are.
The menu_background blocks are copied from the Drippy overlay layout (all types listed, only the image shown), with
new instance ids per layout. Run from the repository root; writes into pack/overrides/config/fancymenu.
"""
import hashlib, re

ROOT = 'pack/overrides/config/fancymenu'
SCREENS = {  # FancyMenu universal identifier -> screen class (UniversalScreenIdentifierRegistry of FancyMenu 3.11)
    'level_loading_screen': 'net.minecraft.client.gui.screens.LevelLoadingScreen',
    'connect_screen': 'net.minecraft.client.gui.screens.ConnectScreen',
    'progress_screen': 'net.minecraft.client.gui.screens.ProgressScreen',
    'generic_dirt_message_screen': 'net.minecraft.client.gui.screens.GenericMessageScreen',
    'generic_waiting_screen': 'net.minecraft.client.gui.screens.GenericWaitingScreen',
    'disconnected_screen': 'net.minecraft.client.gui.screens.DisconnectedScreen',
}
IMAGE = '[source:local]/config/fancymenu/assets/dreamcraft/loading_dark.jpg'


def uid(seed):
    h = hashlib.md5(seed.encode()).hexdigest()
    return f'{h[:8]}-{h[8:12]}-{h[12:16]}-{h[16:20]}-{h[20:32]}-1793600000000'


def main():
    drippy = open(f'{ROOT}/customization/drippy_loading_overlay_layout.txt').read()
    backgrounds = re.findall(r'\nmenu_background \{\n.*?\n\}', drippy, re.S)
    assert any('background_type = image' in b for b in backgrounds)
    for ident in SCREENS:
        out = ['type = fancymenu_layout', '', 'layout-meta {', f'  identifier = {ident}',
               '  render_custom_elements_behind_vanilla = true', '  last_edited_time = 1797000000000', '  is_enabled = true',
               '  randommode = false', '  randomgroup = 1', '  randomonlyfirsttime = false', '  layout_index = 0',
               f'  [loading_requirement_container_meta:{uid(ident + "/meta")}] = [groups:][instances:]', '}']
        for i, b in enumerate(backgrounds):
            b = re.sub(r'instance_identifier = \S+', f'instance_identifier = {uid(ident + "/bg" + str(i))}', b)
            if 'background_type = image' in b:
                b = re.sub(r'image_path = .*', f'image_path = {IMAGE}', b)
                b = re.sub(r'parallax = \w+', 'parallax = false', b)
                b = re.sub(r'show_background = \w+', 'show_background = true', b)
            else:
                b = re.sub(r'show_background = \w+', 'show_background = false', b)
            out.append(b.rstrip())
        open(f'{ROOT}/customization/dreamcraft_{ident}.txt', 'w').write('\n'.join(out) + '\n')
    menus = open(f'{ROOT}/customizablemenus.txt').read()
    for cls in SCREENS.values():
        if cls + ' {' not in menus:
            menus = menus.rstrip('\n') + f'\n\n{cls} {{\n}}\n'
    open(f'{ROOT}/customizablemenus.txt', 'w').write(menus)
    print('layouts:', len(SCREENS))


if __name__ == '__main__':
    main()
