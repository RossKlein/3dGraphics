#!/bin/sh
gcc -O3 -march=native -shared -fPIC drainage.c -o drainage.so -lm
gcc -O3 -march=native -shared -fPIC priority_flood.c -o priority_flood.so
