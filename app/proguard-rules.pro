# Aturan R8 untuk AI Chat.
# Compose, AndroidX, dan Kotlin sudah membawa aturan bawaan lewat AAR-nya,
# jadi di sini hanya yang khusus aplikasi ini.

# Enum/kelas yang dibaca lewat nama di JSON (org.json) tidak perlu keep,
# karena semua akses dilakukan langsung dengan kunci string literal.

# Simpan nama kelas ViewModel agar factory tetap jelas saat debugging.
-keep class project.alan.aichat.ChatState { *; }
-keep class project.alan.aichat.Store { *; }

# Jangan buang anotasi Compose.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault

# Hilangkan log verbose di build release.
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
}

# Kotlin metadata dibutuhkan untuk refleksi ringan AndroidX.
-keep class kotlin.Metadata { *; }
