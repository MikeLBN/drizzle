"""Only the part of pc.py about the skins in use, on the page and on the phone."""
import os
import sys

sys.argv.append("active")
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "pc.py")).read())
