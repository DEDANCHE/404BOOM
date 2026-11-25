package com.dedanche.sp404companion.core.audio
fun main() {
    val c = BoundedFloatCache<String>(16)
    val a = floatArrayOf(.000001f, -.2f)
    c.put("a", a to 2); a[0] = 0f
    check(c.get("a")!!.first[0] == .000001f)
    c.get("a")!!.first[0] = 0f
    check(c.get("a")!!.first[0] == .000001f)
    c.put("b", FloatArray(2) to 1); c.get("a")
    c.put("c", FloatArray(2) to 1)
    check(c.get("b") == null && c.get("a") != null)
    c.put("large", FloatArray(5) to 1); check(c.get("large") == null)
    c.put("a", FloatArray(4) to 2); check(c.get("c") == null)
    println("Float cache tests passed")
}
