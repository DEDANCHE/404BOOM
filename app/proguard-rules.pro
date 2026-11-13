# Add project specific ProGuard / R8 rules here.
# Keep JSON model enums serialized by name via enumValueOf/name
-keepclassmembers class * extends java.lang.Enum {
    <fields>;
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
