package org.freeperiod.spike

import androidx.room.ConstructedBy
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "day_logs")
internal data class DayLogEntity(
    @PrimaryKey val epochDay: Long,
    val flow: String? = null,
    val symptoms: String = "",
    val note: String? = null,
    // The full app stores periods in a separate table.
    val period: Boolean = false,
)

@Dao
internal interface DayLogDao {
    @Query("SELECT COUNT(*) FROM day_logs")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM day_logs WHERE epochDay = :epochDay")
    suspend fun get(epochDay: Long): DayLogEntity?

    @Upsert
    suspend fun upsert(entry: DayLogEntity)
}

@Database(entities = [DayLogEntity::class], version = 1)
@ConstructedBy(SpikeDatabaseConstructor::class)
internal abstract class SpikeDatabase : RoomDatabase() {
    abstract fun dayLogDao(): DayLogDao
}

@Suppress("NO_ACTUAL_FOR_EXPECT")
internal expect object SpikeDatabaseConstructor : RoomDatabaseConstructor<SpikeDatabase> {
    override fun initialize(): SpikeDatabase
}
