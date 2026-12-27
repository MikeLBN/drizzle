"""Only the part of pc.py about the files under the skin's picture and the zoom."""
import os
import sys

sys.argv.append("files")
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "pc.py")).read())
