# kotlinx.serialization: InnerTubeX のリクエスト/レスポンスのモデル
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.metrolist.innertubex.**$$serializer { *; }

# Ktor / OkHttp が参照する、Androidにないクラスの警告を無視する
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**
-dontwarn io.ktor.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# smbj（SMB）：Android にない Kerberos・EL のクラスは使わない。イベントの受け取りにリフレクションを使うので残す
-dontwarn javax.el.**
-dontwarn org.ietf.jgss.**
-keep class com.hierynomus.** { *; }
-keep class net.engio.mbassy.** { *; }
