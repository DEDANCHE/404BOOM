from pathlib import Path
s=next(Path('app').rglob('PresetVaultStorage.kt')).read_text()
checks=['private val ioLock = vaultIoLock','private val vaultIoLock = Any()','targetCanonical.name == kitId','canonical.name == kit.audioRevision','check(kitFolder.mkdir())','onReplaced()\n        cachedIndex = kits\n        PcmStorageIo.syncDirectory']
for c in checks:
    assert c in s, c
    print('PASS',c.replace('\n',' '))
