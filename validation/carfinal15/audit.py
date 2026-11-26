from pathlib import Path
import re
root=Path(__file__).resolve().parents[2]/'app/src/main/java/com/dedanche/sp404companion/core/audio'
bpm=(root/'KitShaper.kt').read_text(); groove=(root/'AsciiGrooveSequencer.kt').read_text()
alltext='\n'.join(p.read_text() for p in root.glob('*.kt'))
for name in ['KitFlavor','FmDrumGenre','ModalDrumGenre','AdditiveDrumGenre','Sub808Genre','ChipDrumGenre','MembraneDrumGenre','HandPercGenre','AfricanPercGenre']:
    body=re.search(r'enum class '+name+r'\b[^\{]*\{(.*?)(?:;|\n\})',alltext,re.S).group(1)
    for genre,tempo in [('SHATTA',99),('BELE',100),('GWO_KA',110)]:
        assert re.search(r'\b'+genre+r'\s*\(',body),(name,genre)
        assert f'{name}.{genre} -> {tempo}' in bpm,(name,genre)
        assert f'{name}.{genre}' in groove,(name,genre)
    print(name, '3 enum/BPM/groove references OK')
for name in ['AsianPercGenre','MalletGenre','Sfx2Genre']:
    body=re.search(r'enum class '+name+r'\b[^\{]*\{(.*?)(?:;|\n\})',alltext,re.S).group(1)
    assert not re.search(r'\b(SHATTA|BELE|GWO_KA)\s*\(',body),name
    print(name,'excluded OK')
