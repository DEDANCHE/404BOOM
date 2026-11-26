from pathlib import Path
import re
p=Path('app/src/main/java/com/dedanche/sp404companion/core/audio')
s=(p/'AsciiGrooveSequencer.kt').read_text()
for name in ('SHATTA_GROOVE','SHATTA_BASS_GROOVE'):
    body=s.split('private val '+name+' =')[1].split('))')[0]
    steps=re.findall(r'(?:listOf|emptyList)\(([^()]*)\)',body)
    assert len(steps)==16,(name,len(steps))
    for step in steps:
        pads=[int(x) for x in step.split(',') if x.strip()]
        assert all(0<=x<16 for x in pads)
        if name=='SHATTA_BASS_GROOVE': assert len(pads)<=1 and all(x in (0,1) for x in pads)
    print(name, '16 steps valid')
assert 'Sub808Genre.SHATTA -> 99' in (p/'KitShaper.kt').read_text()
assert 'Sub808Genre.SHATTA -> Sub808Patch(' in (p/'Sub808Synth.kt').read_text()
print('Static checks passed')
