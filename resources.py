from PIL import Image,ImageDraw,ImageFont
import numpy as np,wave
for name,w,h in [('icon',512,512),('banner',640,360)]:
    im=Image.new('RGB',(w,h),'#091c30')
    draw=ImageDraw.Draw(im)
    r=182 if name=='icon' else 90
    x,y=w//2, h//2 if name=='icon' else 142
    draw.rounded_rectangle((x-r,y-r,x+r,y+r),radius=int(.84*r),fill='#79ffcf')
    for s in (-1,1):
        a=x+s*r*.32
        draw.rounded_rectangle((a-r*.1,y-r*.22,a+r*.1,y+r*.22),radius=r*.1,fill='#091c30')
    if name=='banner':
        draw.text((x,286),'SchleimOS',font=ImageFont.truetype('arialbd.ttf',54),anchor='mm')
    im.save('res/drawable-nodpi/'+name+'.png')
rate=44100
t=np.arange(rate*2)/rate
audio=np.zeros_like(t)
for start,f in [(0,293.665),(.115,440),(.24,554.365),(.42,659.255),(.56,880)]:
    u=np.maximum(t-start,0)
    audio+=(1-np.exp(-u*65))*np.exp(-u*3.9)*(np.sin(2*np.pi*f*u)+.14*np.sin(4.01*np.pi*f*u))
audio*=np.minimum(1,(2-t)*10)
with wave.open('assets/start.wav','wb') as out:
    out.setparams((1,2,rate,0,'NONE','NONE'))
    out.writeframes((audio*9000).astype('<i2').tobytes())
