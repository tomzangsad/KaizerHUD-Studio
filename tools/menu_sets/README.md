# Menu sets drawn by script

Each file here draws one set of GUI Studio (`ui/templates/sets/kaizer_*.json`): pictures, pages, buttons and all.

- `pip install numpy scipy pillow`, then `python3 gate.py` (or any other set) writes its JSON again.
- `art.py` is the pixel-art engine, `lib.py` the shared pieces and the writer of a set.
- `python3 lint.py [set ...]` checks the sets by the plugin's own rules and presses every button in play.
- After a change: `node tests/studio_export.test.mjs --update`.

In `{calc:}` write `max(x,0)`, never `max(0,x)`: the plugin reads `0,100` as the number 0100.
