from pathlib import Path
s=next(Path('app').rglob('Sp404UsbTransport.kt')).read_text()
assert 'sendRaw(session.conn, session.epOut, data) { context.ensureActive() }' in s
assert 'if (isFile) session.fileReplyPending = true\n                context.ensureActive()' in s
assert 'while (offset < data.size) {\n            checkActive()\n            val len = minOf(16384' in s
assert 'check(n <= buf.size)' in s
assert 'check(n <= buf.size) { "Invalid USB drain length: $n" }\n            kotlin.coroutines.coroutineContext.ensureActive()' in s
print('5 static checks passed')
