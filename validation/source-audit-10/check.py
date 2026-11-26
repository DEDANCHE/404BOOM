from pathlib import Path
s=next(Path('app').rglob('PresetVaultZipBackup.kt')).read_text()
checks=['check(mkdirs())','UUID.randomUUID()','require(stagedFile.canonicalPath.startsWith','requireNotNull(importedIndexBytes)','requireNotNull(importedArr.optJSONObject(i))','requireNotNull(resolveSafeKitDir(id))']
for c in checks:
    assert c in s,c
    print('PASS',c)
