# Photo-like sample pictures, some portrait and some landscape, spread over three months.
mkdir -p media/Camera media/Screenshots media/Download
i=0
for tint in '#c98b5a' '#4f7cac' '#5f8f5a' '#a45a86' '#8a8a8a' '#c4664a' '#3f8f86' '#7767b0' '#b59a3a' '#556b8a' '#8f5f4a' '#6a9a6a'; do
  i=$((i+1))
  if [ $((i%3)) = 0 ]; then size=960x720; else size=720x960; fi
  convert -seed $i -size $size plasma:fractal -blur 0x3 -colorspace gray -fill "$tint" -tint 100 media/Camera/IMG_$i.jpg
  touch -d "$((i*i)) hours ago" media/Camera/IMG_$i.jpg
done
for i in 1 2 3; do
  convert -size 480x640 xc:'#101014' -fill '#e5e5ea' -pointsize 28 -annotate +30+60 "Chat $i" -fill '#2c2c2e' -draw 'roundrectangle 20,110 380,190 16,16' -draw 'roundrectangle 100,220 460,300 16,16' media/Screenshots/Screenshot_$i.png
  touch -d "$((i*30)) hours ago" media/Screenshots/Screenshot_$i.png
  ffmpeg -loglevel error -f lavfi -i "mandelbrot=size=640x480:rate=15" -t $((i*7)) -pix_fmt yuv420p media/Download/clip_$i.mp4
done
