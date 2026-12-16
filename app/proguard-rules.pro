-keep class com.bbgboard.keyboard.** { *; }
# Shrink unused library code only; keep names so crash reports stay readable.
-dontobfuscate

# MediaPipe tasks-genai protobuf annotations & optional vision image classes (full flavor R8)
-dontwarn com.google.protobuf.Internal$ProtoMethodMayReturnNull
-dontwarn com.google.protobuf.Internal$ProtoNonnullApi
-dontwarn com.google.protobuf.ProtoField
-dontwarn com.google.protobuf.ProtoPresenceBits
-dontwarn com.google.protobuf.ProtoPresenceCheckedField
-dontwarn com.google.mediapipe.framework.image.**
-keep class com.google.mediapipe.tasks.genai.llminference.jni.proto.** { *; }
