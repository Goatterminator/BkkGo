package hu.bkkmenetrend.ui.map

import hu.bkkmenetrend.core.Mode
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class VehicleModelTest {
    @Test fun buildsModelsAndDumps() {
        val out = StringBuilder("[")
        listOf(Mode.BUS to "#009EE3", Mode.TRAM to "#FFD200", Mode.TROLLEY to "#E41F18").forEachIndexed { i, (m, c) ->
            val parts = VehicleModel.build("v$i", 47.5, 19.05 + i * 0.0006, 30f, m, c, "#777777")
            assertTrue(parts.size > 15)
            parts.forEach { f ->
                if (out.length > 1) out.append(',')
                out.append("{\"g\":").append(f.geometry()!!.toJson()).append(",\"base\":").append(f.getNumberProperty("base"))
                    .append(",\"top\":").append(f.getNumberProperty("top")).append(",\"c\":\"").append(f.getStringProperty("c")).append("\"}")
            }
        }
        out.append(']')
        File(System.getProperty("java.io.tmpdir"), "vehicle_models.json").writeText(out.toString())
    }
}
