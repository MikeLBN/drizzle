"""Only the part of pc.py about what a font or a color in the editor stands for."""
import os
import sys

sys.argv.append("choice")
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "pc.py")).read())
