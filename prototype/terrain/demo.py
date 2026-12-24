"""Draws one 20 km terrain map (no rivers) to demo.png."""
from terrain_prototype import *
o,_=world(1,16,1250);draw(o,1200,14,2,7,2.6).save('demo.png');print('wrote demo.png')
