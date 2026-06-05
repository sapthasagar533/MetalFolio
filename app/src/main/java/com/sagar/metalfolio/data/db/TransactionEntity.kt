package com.sagar.metalfolio.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import com.sagar.metalfolio.domain.model.GoldPurity
import com.sagar.metalfolio.domain.model.Metal
import com.sagar.metalfolio.domain.model.Transaction
import com.sagar.metalfolio.domain.model.TxType
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/**
 * Persisted BUY/SELL row. Enums are stored as their names (Room built-in);
 * the date is stored as epoch-day to keep the column order-sortable.
 */
@Entity(
    tableName = "transactions",
    indices = [Index("metal", "purity"), Index("dateEpochDay")],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val metal: Metal,
    val purity: GoldPurity?,
    val type: TxType,
    val quantity: Double,
    val amountInr: Double,
    val dateEpochDay: Long,
    val note: String?,
) {
    fun toDomain() = Transaction(
        id = id,
        metal = metal,
        purity = purity,
        type = type,
        quantity = quantity,
        amountInr = amountInr,
        date = LocalDate.ofEpochDay(dateEpochDay),
        note = note,
    )
}

fun Transaction.toEntity() = TransactionEntity(
    id = id,
    metal = metal,
    purity = purity,
    type = type,
    quantity = quantity,
    amountInr = amountInr,
    dateEpochDay = date.toEpochDay(),
    note = note,
)

@Dao
interface TransactionDao {
    @Insert
    suspend fun insert(entity: TransactionEntity): Long

    @Update
    suspend fun update(entity: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions")
    suspend fun getAll(): List<TransactionEntity>

    @Query("SELECT * FROM transactions ORDER BY dateEpochDay DESC, id DESC")
    fun observeAll(): Flow<List<TransactionEntity>>
}
