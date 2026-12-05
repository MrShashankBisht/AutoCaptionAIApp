package com.weshot.core.database.dao

import androidx.room.EntityDeleteOrUpdateAdapter
import androidx.room.EntityInsertAdapter
import androidx.room.EntityUpsertAdapter
import androidx.room.RoomDatabase
import androidx.room.coroutines.createFlow
import androidx.room.util.getColumnIndexOrThrow
import androidx.room.util.performSuspending
import androidx.sqlite.SQLiteStatement
import com.weshot.core.database.entity.ProjectEntity
import javax.`annotation`.processing.Generated
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.Suppress
import kotlin.Unit
import kotlin.collections.List
import kotlin.collections.MutableList
import kotlin.collections.mutableListOf
import kotlin.reflect.KClass
import kotlinx.coroutines.flow.Flow

@Generated(value = ["androidx.room.RoomProcessor"])
@Suppress(names = ["UNCHECKED_CAST", "DEPRECATION", "REDUNDANT_PROJECTION", "REMOVAL"])
public class ProjectDao_Impl(
  __db: RoomDatabase,
) : ProjectDao {
  private val __db: RoomDatabase

  private val __upsertAdapterOfProjectEntity: EntityUpsertAdapter<ProjectEntity>
  init {
    this.__db = __db
    this.__upsertAdapterOfProjectEntity = EntityUpsertAdapter<ProjectEntity>(object :
        EntityInsertAdapter<ProjectEntity>() {
      protected override fun createQuery(): String =
          "INSERT INTO `projects` (`id`,`title`,`createdAtEpochMs`,`updatedAtEpochMs`,`durationMs`,`coverUri`,`projectJson`) VALUES (?,?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: ProjectEntity) {
        statement.bindText(1, entity.id)
        statement.bindText(2, entity.title)
        statement.bindLong(3, entity.createdAtEpochMs)
        statement.bindLong(4, entity.updatedAtEpochMs)
        statement.bindLong(5, entity.durationMs)
        val _tmpCoverUri: String? = entity.coverUri
        if (_tmpCoverUri == null) {
          statement.bindNull(6)
        } else {
          statement.bindText(6, _tmpCoverUri)
        }
        statement.bindText(7, entity.projectJson)
      }
    }, object : EntityDeleteOrUpdateAdapter<ProjectEntity>() {
      protected override fun createQuery(): String =
          "UPDATE `projects` SET `id` = ?,`title` = ?,`createdAtEpochMs` = ?,`updatedAtEpochMs` = ?,`durationMs` = ?,`coverUri` = ?,`projectJson` = ? WHERE `id` = ?"

      protected override fun bind(statement: SQLiteStatement, entity: ProjectEntity) {
        statement.bindText(1, entity.id)
        statement.bindText(2, entity.title)
        statement.bindLong(3, entity.createdAtEpochMs)
        statement.bindLong(4, entity.updatedAtEpochMs)
        statement.bindLong(5, entity.durationMs)
        val _tmpCoverUri: String? = entity.coverUri
        if (_tmpCoverUri == null) {
          statement.bindNull(6)
        } else {
          statement.bindText(6, _tmpCoverUri)
        }
        statement.bindText(7, entity.projectJson)
        statement.bindText(8, entity.id)
      }
    })
  }

  public override suspend fun upsert(entity: ProjectEntity): Unit = performSuspending(__db, false,
      true) { _connection ->
    __upsertAdapterOfProjectEntity.upsert(_connection, entity)
  }

  public override fun observeAll(): Flow<List<ProjectEntity>> {
    val _sql: String = "SELECT * FROM projects ORDER BY updatedAtEpochMs DESC"
    return createFlow(__db, false, arrayOf("projects")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfCreatedAtEpochMs: Int = getColumnIndexOrThrow(_stmt, "createdAtEpochMs")
        val _columnIndexOfUpdatedAtEpochMs: Int = getColumnIndexOrThrow(_stmt, "updatedAtEpochMs")
        val _columnIndexOfDurationMs: Int = getColumnIndexOrThrow(_stmt, "durationMs")
        val _columnIndexOfCoverUri: Int = getColumnIndexOrThrow(_stmt, "coverUri")
        val _columnIndexOfProjectJson: Int = getColumnIndexOrThrow(_stmt, "projectJson")
        val _result: MutableList<ProjectEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: ProjectEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpTitle: String
          _tmpTitle = _stmt.getText(_columnIndexOfTitle)
          val _tmpCreatedAtEpochMs: Long
          _tmpCreatedAtEpochMs = _stmt.getLong(_columnIndexOfCreatedAtEpochMs)
          val _tmpUpdatedAtEpochMs: Long
          _tmpUpdatedAtEpochMs = _stmt.getLong(_columnIndexOfUpdatedAtEpochMs)
          val _tmpDurationMs: Long
          _tmpDurationMs = _stmt.getLong(_columnIndexOfDurationMs)
          val _tmpCoverUri: String?
          if (_stmt.isNull(_columnIndexOfCoverUri)) {
            _tmpCoverUri = null
          } else {
            _tmpCoverUri = _stmt.getText(_columnIndexOfCoverUri)
          }
          val _tmpProjectJson: String
          _tmpProjectJson = _stmt.getText(_columnIndexOfProjectJson)
          _item =
              ProjectEntity(_tmpId,_tmpTitle,_tmpCreatedAtEpochMs,_tmpUpdatedAtEpochMs,_tmpDurationMs,_tmpCoverUri,_tmpProjectJson)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getById(id: String): ProjectEntity? {
    val _sql: String = "SELECT * FROM projects WHERE id = ? LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, id)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfTitle: Int = getColumnIndexOrThrow(_stmt, "title")
        val _columnIndexOfCreatedAtEpochMs: Int = getColumnIndexOrThrow(_stmt, "createdAtEpochMs")
        val _columnIndexOfUpdatedAtEpochMs: Int = getColumnIndexOrThrow(_stmt, "updatedAtEpochMs")
        val _columnIndexOfDurationMs: Int = getColumnIndexOrThrow(_stmt, "durationMs")
        val _columnIndexOfCoverUri: Int = getColumnIndexOrThrow(_stmt, "coverUri")
        val _columnIndexOfProjectJson: Int = getColumnIndexOrThrow(_stmt, "projectJson")
        val _result: ProjectEntity?
        if (_stmt.step()) {
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpTitle: String
          _tmpTitle = _stmt.getText(_columnIndexOfTitle)
          val _tmpCreatedAtEpochMs: Long
          _tmpCreatedAtEpochMs = _stmt.getLong(_columnIndexOfCreatedAtEpochMs)
          val _tmpUpdatedAtEpochMs: Long
          _tmpUpdatedAtEpochMs = _stmt.getLong(_columnIndexOfUpdatedAtEpochMs)
          val _tmpDurationMs: Long
          _tmpDurationMs = _stmt.getLong(_columnIndexOfDurationMs)
          val _tmpCoverUri: String?
          if (_stmt.isNull(_columnIndexOfCoverUri)) {
            _tmpCoverUri = null
          } else {
            _tmpCoverUri = _stmt.getText(_columnIndexOfCoverUri)
          }
          val _tmpProjectJson: String
          _tmpProjectJson = _stmt.getText(_columnIndexOfProjectJson)
          _result =
              ProjectEntity(_tmpId,_tmpTitle,_tmpCreatedAtEpochMs,_tmpUpdatedAtEpochMs,_tmpDurationMs,_tmpCoverUri,_tmpProjectJson)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun count(): Int {
    val _sql: String = "SELECT COUNT(*) FROM projects"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _result: Int
        if (_stmt.step()) {
          val _tmp: Int
          _tmp = _stmt.getLong(0).toInt()
          _result = _tmp
        } else {
          _result = 0
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteById(id: String) {
    val _sql: String = "DELETE FROM projects WHERE id = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, id)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public companion object {
    public fun getRequiredConverters(): List<KClass<*>> = emptyList()
  }
}
