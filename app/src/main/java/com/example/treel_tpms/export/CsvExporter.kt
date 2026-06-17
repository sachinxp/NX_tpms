package com.example.treel_tpms.export

import android.content.Context
import com.example.treel_tpms.data.db.dao.SensorReadingDao
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CsvExporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val readingDao: SensorReadingDao
) {
    private val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

    suspend fun exportLatestReadings(sensorMac: String): File? = withContext(Dispatchers.IO) {
        try {
            val readings = readingDao.getLatestReadings(sensorMac).first()
            if (readings.isEmpty()) return@withContext null

            val fileName = "TPMS_Export_${sensorMac.replace(":", "")}_${System.currentTimeMillis()}.csv"
            val file = File(context.cacheDir, fileName)
            
            file.bufferedWriter().use { out ->
                out.write("Timestamp,Tyre,Pressure(PSI),Temp(C),Battery(%),RSSI\n")
                readings.forEach { r ->
                    out.write("${sdf.format(Date(r.timestampMs))},${r.tyrePosition},${r.pressurePsi},${r.tempC},${r.batteryPct},${r.rssi}\n")
                }
            }
            file
        } catch (e: Exception) {
            null
        }
    }
}
