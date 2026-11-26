from pathlib import Path
p=next(Path('app').rglob('PadPatchStorage.kt')).read_text()
v=next(Path('app').rglob('PresetVaultStorage.kt')).read_text()
checks=[ 'format.optInt("version") != 1' in p, 'it !== pad && it.renderRecipe' in p, 'mutesArr.optInt(idx, 0).coerceIn(0, 10)' in v, 'if (stereo != null) {\n                    PcmStorageIo.readFloatAudio' in v ]
assert all(checks)
print('4/4 static source checks passed; no runtime JSON tests')
