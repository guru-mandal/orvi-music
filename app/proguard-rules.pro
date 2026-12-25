# Orvi Release R8 / ProGuard Rules (AGP 9.3+)

-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*

# Strip verbose & debug logs in release while keeping warning/error logs diagnosable
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Manifest components & launcher aliases
-keep class com.dotwave.music.OttApp {
    public <init>();
}
-keep class com.dotwave.music.ui.MainActivity {
    public <init>();
}
-keep class com.dotwave.music.music.MusicPlayerActivity {
    public <init>();
}
-keep class com.dotwave.music.music.MusicVideoActivity {
    public <init>();
}
-keep class com.dotwave.music.music.MusicFlowActivity {
    public <init>();
}
-keep class com.dotwave.music.music.ArtistProfileActivity {
    public <init>();
}
-keep class com.dotwave.music.music.MusicPlaybackService {
    public <init>();
}

# Keep Fragment classes and constructors referenced by FragmentManager / XML
-keep class * extends androidx.fragment.app.Fragment {
    public <init>(...);
}

# Keep ViewBinding inflate/bind reflection helpers
-keepclassmembers class * implements androidx.viewbinding.ViewBinding {
    public static *** inflate(...);
    public static *** bind(...);
}

# Keep Serializable extras passed between Activities in Intents
-keepnames class * implements java.io.Serializable
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    !static !transient <fields>;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}
-keep class com.dotwave.music.music.MusicTrack { *; }
-keep class com.dotwave.music.music.MusicAlbum { *; }
-keep class com.dotwave.music.music.MusicArtist { *; }
-keep class com.dotwave.music.music.MusicCollection { *; }
-keep class com.dotwave.music.music.LyricLine { *; }
-keep class com.dotwave.music.music.LyricsData { *; }
-keep class com.dotwave.music.music.MusicVideoActivity$VideoOptionPayload { *; }
-keep class com.dotwave.music.music.YouTubeNewPipeSource$VideoQualityOption { *; }
-keep class com.dotwave.music.download.DownloadQualityOption { *; }
-keep class com.dotwave.music.data.** { *; }

# NewPipeExtractor, NanoJSON & Mozilla Rhino JS engine rules
-keep class org.schabi.newpipe.** { *; }
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.** { *; }
-keep class com.grack.nanojson.** { *; }
-dontwarn org.mozilla.javascript.**
-dontwarn org.mozilla.classfile.**
-dontwarn org.schabi.newpipe.**
-dontwarn com.grack.nanojson.**

# Media3 / ExoPlayer & Coil
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Room entities & DAOs generated code
-keep class * extends androidx.room.RoomDatabase {
    public <init>();
}
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }

# Suppress benign third-party R8 missing-annotation warnings
-dontwarn okio.**
-dontwarn okhttp3.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.**
-dontwarn org.apache.commons.**
-dontwarn com.opencsv.**
-dontwarn java.beans.**
-dontwarn java.lang.invoke.**
