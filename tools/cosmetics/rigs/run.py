import os
import sys
import traceback

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import characters
import characters2  # noqa: F401  (adds its own)

for name in characters.args[4:]:
    try:
        characters.ALL[name]()
    except Exception:
        print('FAILED', name)
        traceback.print_exc(file=sys.stdout)
