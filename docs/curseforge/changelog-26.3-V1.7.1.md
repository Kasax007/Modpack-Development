# Dreamcraft 26.3 V1.7.1

**Hotfix for V1.7.0: axolotls keep their colour, and Decocraft sinks no longer crash a world.**

- **Axolotls:** More Axolotl Variants (new in V1.7.0) turned every axolotl of an older world pink as soon as its
  chunk was loaded. Brown, gold, cyan and blue axolotls stayed pink after the next save. Axolotls saved before V1.7.0
  now load with their own colour again. Axolotls in buckets were never affected.
- **Decocraft sinks:** Some arrangements of Decocraft sinks (for example a sink on another sink, or a sink without a
  counter below it) could crash the server or the world with a StackOverflowError when their chunk was loaded. In
  such a case the sink now simply stands on its block. A sink on a counter was never affected.
- Both fixes come with **Quest Icons 1.3.9**, switched on in the pack's settings. Quest Icons now also holds the fixes
  for BetterEnd and the Farming for Blockheads Market that were part of Beach Craft before (**Beach Craft 3.4.14**).
  They work as before.
- An axolotl that already turned pink in V1.7.0 stays pink, because its old colour is no longer in the world. If you
  have an older world, update to V1.7.1 before you visit your axolotls.
- Nothing else changed.
