package com.sagar.metalfolio.data

import com.sagar.metalfolio.data.db.FetchMetaDao
import com.sagar.metalfolio.data.db.FetchMetaEntity
import com.sagar.metalfolio.data.db.PriceDao
import com.sagar.metalfolio.data.db.PriceEntity
import com.sagar.metalfolio.data.db.TransactionDao
import com.sagar.metalfolio.data.db.TransactionEntity
import com.sagar.metalfolio.data.price.FetchedPrices
import com.sagar.metalfolio.data.price.PriceProvider
import com.sagar.metalfolio.domain.model.Bucket
import com.sagar.metalfolio.util.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** Mutable clock for policy tests. */
class FakeTimeProvider(var now: Long) : TimeProvider {
    override fun nowMillis(): Long = now
}

/** Scriptable price source that counts invocations. */
class FakePriceProvider(
    var nextResult: Result<FetchedPrices>,
) : PriceProvider {
    var callCount = 0
        private set

    override suspend fun fetchPrices(): Result<FetchedPrices> {
        callCount++
        return nextResult
    }
}

class FakeTransactionDao : TransactionDao {
    private val rows = MutableStateFlow<List<TransactionEntity>>(emptyList())
    private var nextId = 1L

    override suspend fun insert(entity: TransactionEntity): Long {
        val id = nextId++
        rows.value = rows.value + entity.copy(id = id)
        return id
    }

    override suspend fun update(entity: TransactionEntity) {
        rows.value = rows.value.map { if (it.id == entity.id) entity else it }
    }

    override suspend fun deleteById(id: Long) {
        rows.value = rows.value.filterNot { it.id == id }
    }

    override suspend fun getById(id: Long): TransactionEntity? =
        rows.value.firstOrNull { it.id == id }

    override suspend fun getAll(): List<TransactionEntity> = rows.value

    override fun observeAll(): Flow<List<TransactionEntity>> =
        rows.map { list -> list.sortedWith(compareByDescending<TransactionEntity> { it.dateEpochDay }.thenByDescending { it.id }) }
}

class FakePriceDao : PriceDao {
    val rows = MutableStateFlow<Map<Bucket, PriceEntity>>(emptyMap())

    override suspend fun upsert(entity: PriceEntity) {
        rows.value = rows.value + (entity.bucket to entity)
    }

    override suspend fun upsertAll(entities: List<PriceEntity>) {
        rows.value = rows.value + entities.associateBy { it.bucket }
    }

    override suspend fun getByBucket(bucket: Bucket): PriceEntity? = rows.value[bucket]

    override suspend fun getAll(): List<PriceEntity> = rows.value.values.toList()

    override fun observeAll(): Flow<List<PriceEntity>> = rows.map { it.values.toList() }
}

class FakeFetchMetaDao : FetchMetaDao {
    val meta = MutableStateFlow<FetchMetaEntity?>(null)

    override suspend fun upsert(entity: FetchMetaEntity) {
        meta.value = entity
    }

    override suspend fun get(): FetchMetaEntity? = meta.value

    override fun observe(): Flow<FetchMetaEntity?> = meta
}
