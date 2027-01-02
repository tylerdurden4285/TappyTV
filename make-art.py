"""Draws the icon, the TV banner and Tappy's poses from the pictures in art/."""
from PIL import Image,ImageDraw
import os
HERE=os.path.dirname(os.path.abspath(__file__)); ART=os.path.join(HERE,'art/'); OUT=os.path.join(HERE,'app/src/main/res/drawable-nodpi/')
cat=lambda pose,k:(lambda i:i.resize((i.width*k,i.height*k),0))(Image.open(f'{ART}tappy-{pose}.png'))
# talking is the normal face with the shocked mouth, which is the two rows under the nose
t=Image.open(ART+'tappy-normal.png');t.paste(Image.open(ART+'tappy-shocked.png').crop((4,13,16,15)),(4,13));t.save(ART+'tappy-talk.png')
for p in('normal','blink','shocked','tail-flick','talk'): cat(p,12).save(OUT+'tappy_'+p.replace('-','_')+'.png')
ORANGE=(243,140,62);DARK=(43,29,22);PAPER=(255,245,233)
i=Image.new('RGBA',(512,512),(0,0,0,0));ImageDraw.Draw(i).rounded_rectangle((0,0,511,511),110,fill=PAPER);c=cat('normal',17);i.paste(c,(66,512-c.height-40),c);i.save(OUT+'icon.png')
# the sheet's own lettering: 5 x 6 squares, with V added in the same hand
F={'T':'11111 00100 00100 00100 00100 00100','A':'01110 10001 10001 11111 10001 10001','P':'11110 10001 10001 11110 10000 10000','Y':'10001 10001 01010 00100 00100 00100','V':'10001 10001 10001 01010 01010 00100'}
def word(s,k,colour):
    im=Image.new('RGBA',(len(s)*6*k-k,6*k),(0,0,0,0));d=ImageDraw.Draw(im)
    for n,ch in enumerate(s):
        for y,r in enumerate(F[ch].split()):
            for x,b in enumerate(r):
                if b=='1': d.rectangle(((n*6+x)*k,y*k,(n*6+x+1)*k-1,(y+1)*k-1),fill=colour)
    return im
b=Image.new('RGB',(640,360),PAPER);c=cat('normal',10);b.paste(c,(34,360-c.height),c)
w=word('TAPPY',11,(205,100,40));b.paste(w,(282,92),w);w=word('TV',11,DARK);b.paste(w,(282,180),w);b.save(OUT+'banner.png')
im=Image.new('RGBA',(41*6,36),(0,0,0,0));a=word('TAPPY',6,PAPER);t=word('TV',6,ORANGE);im.paste(a,(0,0));im.paste(t,(30*6,0));im.save(OUT+'wordmark.png')
