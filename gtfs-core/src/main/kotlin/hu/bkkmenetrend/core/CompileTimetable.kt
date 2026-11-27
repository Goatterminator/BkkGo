package hu.bkkmenetrend.core

import java.io.File

/** Parancssori belépési pont: GTFS zip -> offline menetrendfájl (APK assets). */
fun main(args: Array<String>) {
    require(args.size >= 2) { "Használat: CompileTimetable <gtfs.zip> <kimenet.bin>" }
    val input = File(args[0])
    val out = File(args[1])
    require(input.exists()) { "Nem található: $input — töltsd le: ${GtfsCompiler.DEFAULT_GTFS_URL}" }
    val t0 = System.currentTimeMillis()
    var lastStage = ""
    val tt = GtfsCompiler(progress = { stage, _ -> if (stage != lastStage) { println("… $stage"); lastStage = stage } }).compile(input)
    out.parentFile?.mkdirs()
    val tmp = File(out.path + ".tmp")
    tmp.outputStream().use { TimetableIO.write(tt, it) }
    tmp.renameTo(out)
    println(
        "Kész: ${out.path} (${out.length() / 1024} KiB), feed ${tt.meta.feedVersion}, " +
            "${tt.stops.size} megálló, ${tt.routes.size} vonal, ${tt.patterns.size} minta, " +
            "${tt.patterns.sumOf { it.tripCount }} járat, ${(System.currentTimeMillis() - t0) / 1000} s",
    )
}
