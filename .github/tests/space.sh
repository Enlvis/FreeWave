#!/bin/sh
# Robi nagrania próbne dla SpaceSoundTest: szum tylko w lewym tylnym głośniku (5.1 i 7.1) albo tylko w lewym kanale stereo.
set -e
mkdir -p proba
noise="anoisesrc=d=12:c=pink:r=44100:a=0.4:seed=7"
make() { ffmpeg -v error -y -f lavfi -i "$noise" -af "$1" $2 "proba/$3"; }
back5="pan=5.1|FL=0*c0|FR=0*c0|FC=0*c0|LFE=0*c0|BL=c0|BR=0*c0"
make "$back5" "-c:a aac -b:a 384k" tyl51.m4a
make "$back5" "-c:a pcm_s24le" tyl51.wav
make "pan=7.1|FL=0*c0|FR=0*c0|FC=0*c0|LFE=0*c0|BL=c0|BR=0*c0|SL=0*c0|SR=0*c0" "-c:a pcm_s16le" tyl71.wav
make "pan=stereo|FL=c0|FR=0*c0" "-c:a libmp3lame -b:a 192k" lewy.mp3
make "pan=stereo|FL=c0|FR=0*c0" "-c:a aac -b:a 192k" lewy.m4a
