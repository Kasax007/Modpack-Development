# Dreamcraft 26.3 V1.7.2

**Fix: Korean and Vietnamese work again.**

- Switching the game to Korean showed raw keys such as `gui.done` instead of text, even for vanilla. The cause was a
  broken Korean language file in the Chalk mod (a missing comma): Minecraft then drops the whole language. The same
  happened to Vietnamese because of a broken file in Debugify.
- **Quest Icons 1.3.10** now skips such a file and loads everything else. Korean and Vietnamese work again; only the
  texts of Chalk (in Korean) and Debugify (in Vietnamese) stay in English.
- If you switched to Korean before: start the game again after the update.
- Nothing else changed.
