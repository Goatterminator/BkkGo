# Room, WorkManager és MapLibre saját consumer szabályokat hoz.
-keep class hu.bkkmenetrend.work.** extends androidx.work.ListenableWorker { *; }
-dontwarn org.slf4j.**
-dontwarn com.google.android.gms.**
