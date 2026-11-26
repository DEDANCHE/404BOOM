from pathlib import Path
s=next(Path('app').rglob('Sp404LocalZipExporter.kt')).read_text()
p=s[s.index('saveZipPublication(stagedHash)'):s.index('output.use { out ->')]
assert p.index('wroteDestination = true') < p.index('resolver.openOutputStream')
assert 'clearZipPublication(key, unverified = true)' in s
h=s[s.index('fun sha256Stream'):s.index('fun exportBatchLocalZip')]
assert 'if (count == 0)' in h and 'digest.update(byte.toByte())' in h
assert 'if (wroteDestination) false' in s
print('4 static checks passed')
