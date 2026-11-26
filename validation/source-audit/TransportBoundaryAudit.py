from pathlib import Path
p=next(Path('app').rglob('Sp404UsbTransport.kt'))
s=p.read_text()
assert 'if (lcRes != lineCoding.size)' in s
assert 'if (clsRes != 0)' in s
assert 'if (sent !in 1..len)' in s
assert 'offset + minOf(Sp404UsbProtocol.CHUNK_SIZE, data.size - offset)' in s
print('4 source-level boundary checks passed; no Android runtime exercised')
