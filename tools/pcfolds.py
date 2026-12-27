"""Only the part of pc.py about folding sections and the colors."""
import os
import sys

sys.argv.append("folds")
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "pc.py")).read())
