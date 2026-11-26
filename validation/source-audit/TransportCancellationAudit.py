from pathlib import Path
s=next(Path('app').rglob('Sp404UsbTransport.kt')).read_text()
assert s.index('return try {\n            val session = UsbSession') < s.index('controlClaimed = conn.claimInterface')
assert 'catch (e: CancellationException) {\n                throw e' in s
assert s.count('check(n <= readBuf.size)') == 2
assert s.count('check(n <= readBuf.size) { "Invalid USB bulk read length: $n" }\n            kotlin.coroutines.coroutineContext.ensureActive()') == 2
assert 'kotlin.coroutines.coroutineContext.ensureActive()\n        pollFileReply()' in s
assert 'kotlin.coroutines.coroutineContext.ensureActive()\n        throwIfDeviceError(session.framer, "device control")' in s
print('6 static checks passed; no Android runtime exercised')
