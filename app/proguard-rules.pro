# PY-Droid: tidak ada refleksi khusus selain Build.VERSION.SEM_PLATFORM_INT (Samsung, dibaca aman).
-dontwarn org.jetbrains.annotations.**

# Pustaka arsip: dependensi opsional yang tidak dipakai di Android
-dontwarn org.apache.commons.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.brotli.**
-dontwarn org.objectweb.asm.**
-dontwarn org.osgi.**
-dontwarn org.slf4j.**
-dontwarn java.awt.**
-dontwarn java.beans.**
-dontwarn javax.**
-dontwarn com.github.junrar.**

# Tink: dependensi opsional
-dontwarn com.google.errorprone.**
-dontwarn com.google.api.client.**
-dontwarn org.joda.time.**
-dontwarn com.google.crypto.tink.**

# Anotasi AutoValue dari CameraX (tidak disertakan)
-dontwarn com.google.auto.value.**
