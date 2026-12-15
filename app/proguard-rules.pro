# Model data core dibaca/ditulis lewat kotlinx.serialization
-keep class com.geochem.notulenai.core.** { *; }
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod

# Ktor / OkHttp: kelas opsional yang tidak dipakai di Android
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**
-dontwarn io.ktor.util.debug.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
