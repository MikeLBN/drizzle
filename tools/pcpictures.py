"""Only the pictures of the PC editor for the wiki, with pc.py."""
import os
import sys

sys.argv.append("pictures")
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "pc.py")).read())
