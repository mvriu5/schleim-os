import math, struct, wave
from pathlib import Path
folder=Path('res/raw')
folder.mkdir(exist_ok=True)
for name,length,hz in [('tick',.047,610),('confirm',.092,820)]:
    with wave.open(str(folder/(name+'.wav')),'wb') as w:
        w.setparams((1,2,44100,0,'NONE','NONE'))
        for i in range(round(44100*length)):
            t=i/44100
            envelope=min(1,t/.002)*math.exp(-5*t/length)
            phase=math.tau*hz*t*(1.15-.34*t/length)
            sample=9500*envelope*(math.sin(phase)+.24*math.sin(1.51*phase))
            w.writeframesraw(struct.pack('<h',int(sample)))
