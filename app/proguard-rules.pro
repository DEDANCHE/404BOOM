# Add project specific ProGuard / R8 rules here.
# Keep JSON model enums serialized by name via enumValueOf/name
-keep class com.dedanche.sp404companion.** extends java.lang.Enum { *; }
-keepclassmembers class * extends java.lang.Enum {
    <fields>;
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep Gson-serialized synth patch models and nested types
-keepattributes Signature,InnerClasses,EnclosingMethod
-keep class com.dedanche.sp404companion.core.audio.**Patch { *; }
-keep class com.dedanche.sp404companion.core.audio.**Patch$* { *; }
-keep class com.dedanche.sp404companion.core.audio.FmOperatorShape { *; }
-keep class com.dedanche.sp404companion.core.audio.KitPad { *; }
-keep class com.dedanche.sp404companion.core.audio.NativeAudio { *; }
-keep class com.dedanche.sp404companion.core.audio.NativeDsp { *; }
-keep class com.dedanche.sp404companion.core.storage.** { *; }
