"""Only the part of pc.py about Rainmeter's manual in the editor."""
import os
import sys

sys.argv.append("manual")
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "pc.py")).read())
