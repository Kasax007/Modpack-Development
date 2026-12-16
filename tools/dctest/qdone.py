"""Hex ids of quests to complete before a quest-book screenshot, so the book looks like a player in the middle of the
pack (green paths, check marks, a percentage per chapter). Per chapter the first share of its quests in dependency
order. Prints a comma list for -Pqdone of the quest scene (PackTest.questScene).

  python3 tools/dctest/qdone.py prologue:1 settler:1 deep:1 industry:0.45 power:0.3 kitchen:0.6 island:0.4 pets:0.25 \\
      creatures:0.3
  (the set of the CurseForge picture of 16.12.2026; chapter = file name in pack/overrides/config/questsicons/quests/chapters)
"""
import os
import re
import sys

D = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'pack', 'overrides', 'config', 'questsicons',
                 'quests', 'chapters')


def quests(name):
    """(id, dependencies) of the top-level quests of a chapter file."""
    s = open(os.path.join(D, name + '.snbt'), encoding='utf-8').read()
    body = s[s.index('quests: ['):]
    out = []
    for m in re.finditer(r'\n\t\t\{\s*\n\t\t\tid: "([0-9A-F]{16})"(.*?)\n\t\t\}', body, re.S):
        deps = re.search(r'\n\t\t\tdependencies: \[([^\]]*)\]', m.group(2))
        out.append((m.group(1), re.findall(r'"([0-9A-F]{16})"', deps.group(1)) if deps else []))
    return out


def first(name, share):
    """The first share of the chapter's quests, each after its dependencies inside the chapter."""
    qs = quests(name)
    ids = {q for q, _ in qs}
    done, order = set(), []
    while True:
        ready = [q for q, deps in qs if q not in done and all(d in done or d not in ids for d in deps)]
        if not ready:
            break
        for q in ready:
            done.add(q)
            order.append(q)
    return order[:max(1, round(len(qs) * share))]


if __name__ == '__main__':
    ids = []
    for arg in sys.argv[1:]:
        name, share = arg.split(':')
        ids += first(name, float(share))
    print(','.join(ids))
