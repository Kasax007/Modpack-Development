"""RPG Series loot rules of the pack (pack/overrides/config/rpg_series/loot_equipment_v2.json).

python3 tools/rpg_loot.py DEFAULT.json TAGS.json OUT.json

DEFAULT.json = the rules the mod writes by itself (delete the file, start the game once), TAGS.json = the tag_cache.json of that start.
What the pack changes:
 - No armour in chests and on bosses: every "#rpg_series:loot_tier/tier_N_armors" entry goes, except tier 5. Tier 5 holds no armour at all,
   but the Superior Armor Upgrade template and the eight upgrade crystals, and loot is their only source.
 - The rolls shrink by the share the armour had, so weapons, jewellery and relics stay as rare as before.
 - End City chests: an extra entry for the template, about one in 14 chests has it (the mod's own rules: one in 67).

tag_cache.json (same folder) belongs to the rules: the mod reads the item groups from there and writes the file anew at every start.  Without it
the first start of a new installation has no RPG loot at all, so the pack ships it.  After a change of the groups in the rules: put OUT.json into a
small server, start it once and copy its new config/rpg_series/tag_cache.json into the pack.
"""
import json, sys

ARMOUR = tuple('#rpg_series:loot_tier/tier_%d_armors' % i for i in range(5))
TEMPLATE = 'armory_rpgs:epic_armor_upgrade'
EXTRA = {'minecraft:chests/end_city_treasure': [{'id': TEMPLATE, 'weight': 8}]}


def main(default, tags, out):
    rules = json.load(open(default, encoding='utf8'))
    cache = json.load(open(tags, encoding='utf8'))['cache']

    def items(entry):
        i = entry['id']
        found = cache.get(i[1:], []) if i.startswith('#') else [i]
        for f in entry.get('filters') or []:
            keep = set(cache.get(f[1:], []))
            found = [x for x in found if x in keep]
        return found

    for part in ('injectors', 'regex_injectors'):
        for table, pool in rules[part].items():
            armour = [e for e in pool['entries'] if e['id'] in ARMOUR]
            if armour:
                weight = lambda L: sum(len(items(e)) * e.get('weight', 1) for e in L)
                rest = [e for e in pool['entries'] if e not in armour]
                share = weight(rest) / weight(pool['entries']) if rest else 1
                pool['entries'] = rest
                pool['rolls'] = round(pool['rolls'] * share, 3)
                pool['bonus_rolls'] = round(pool['bonus_rolls'] * share, 3)
            pool['entries'] += EXTRA.get(table, [])
    back = rules['fallback']['entries']
    rules['fallback']['entries'] = [e for e in back if not any(i['id'] in ARMOUR for i in e['items'])]
    json.dump(rules, open(out, 'w', encoding='utf8'), indent=2, ensure_ascii=False)


if __name__ == '__main__':
    main(*sys.argv[1:4])
