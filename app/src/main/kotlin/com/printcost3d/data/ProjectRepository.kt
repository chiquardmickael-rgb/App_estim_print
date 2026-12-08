package com.printcost3d.data

import com.printcost3d.core.engine.QuoteResult
import com.printcost3d.core.model.Project
import com.printcost3d.data.db.ProjectDao
import com.printcost3d.data.db.ProjectEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

data class ProjectSummary(
    val id: Long,
    val name: String,
    val client: String,
    val partCount: Int,
    val totalQuantity: Int,
    val totalCost: Double,
    val totalPrice: Double,
    val netProfit: Double,
    val createdAt: Long,
    val updatedAt: Long
)

@Singleton
class ProjectRepository @Inject constructor(
    private val dao: ProjectDao,
    private val json: Json
) {
    fun search(query: String): Flow<List<ProjectSummary>> = dao.search(query.trim()).map { list -> list.map { it.toSummary() } }

    private fun ProjectEntity.toSummary() = ProjectSummary(id, name, client, partCount, totalQuantity, totalCost, totalPrice, netProfit, createdAt, updatedAt)

    suspend fun get(id: Long): Project? = dao.get(id)?.let { decode(it) }

    private fun decode(e: ProjectEntity): Project? = try {
        json.decodeFromString(Project.serializer(), e.json).copy(id = e.id, name = e.name, client = e.client, createdAt = e.createdAt, updatedAt = e.updatedAt)
    } catch (_: Exception) {
        null
    }

    suspend fun save(project: Project, result: QuoteResult?): Long {
        val now = System.currentTimeMillis()
        val created = if (project.id == 0L || project.createdAt == 0L) now else project.createdAt
        val toSave = project.copy(createdAt = created, updatedAt = now)
        val entity = ProjectEntity(
            id = project.id,
            name = toSave.name.ifBlank { "Projet sans nom" },
            client = toSave.client,
            json = json.encodeToString(Project.serializer(), toSave),
            partCount = toSave.parts.size,
            totalQuantity = toSave.totalQuantity,
            totalCost = result?.breakdown?.total ?: 0.0,
            totalPrice = result?.pricing?.recommended?.priceTtc ?: 0.0,
            netProfit = result?.pricing?.recommended?.netProfit ?: 0.0,
            createdAt = created,
            updatedAt = now
        )
        return dao.insert(entity)
    }

    suspend fun duplicate(id: Long, copySuffix: String): Long? {
        val e = dao.get(id) ?: return null
        val now = System.currentTimeMillis()
        val project = decode(e) ?: return null
        val copy = project.copy(id = 0, name = "${project.name} $copySuffix", createdAt = now, updatedAt = now)
        return dao.insert(e.copy(id = 0, name = copy.name, json = json.encodeToString(Project.serializer(), copy), createdAt = now, updatedAt = now))
    }

    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun all(): List<Project> = dao.getAll().mapNotNull { decode(it) }

    suspend fun allSummaries(): List<ProjectSummary> = dao.getAll().map { it.toSummary() }

    suspend fun replaceAll(projects: List<Project>) {
        dao.clear()
        projects.forEach { p ->
            dao.insert(
                ProjectEntity(
                    id = p.id,
                    name = p.name,
                    client = p.client,
                    json = json.encodeToString(Project.serializer(), p),
                    partCount = p.parts.size,
                    totalQuantity = p.totalQuantity,
                    totalCost = 0.0,
                    totalPrice = 0.0,
                    netProfit = 0.0,
                    createdAt = p.createdAt,
                    updatedAt = p.updatedAt
                )
            )
        }
    }
}
