package com.vakedit.core.database.web

import kotlinx.coroutines.await
import kotlin.js.JsAny
import kotlin.js.JsArray
import kotlin.js.JsBoolean
import kotlin.js.JsNumber
import kotlin.js.JsString
import kotlin.js.Promise
import kotlin.js.get
import kotlin.js.toInt

/**
 * Abstract key-value JSON store for [WebProjectRepository], enabling offline browser
 * IndexedDB storage in production and deterministic fake storage in WasmJs unit tests.
 */
interface ProjectRecordStore {
    suspend fun getAllProjectJsons(): List<String>
    suspend fun getProjectJson(id: String): String?
    suspend fun putProject(id: String, updatedAtEpochMs: Double, projectJson: String)
    suspend fun deleteProject(id: String)
    suspend fun count(): Int
}

/**
 * Browser IndexedDB-backed [ProjectRecordStore] persisting serialized `VideoProject` records
 * in database `vakedit_projects_db` (object store `projects`) completely offline.
 */
class IndexedDbProjectStore(
    private val dbName: String = "vakedit_projects_db",
    private val storeName: String = "projects"
) : ProjectRecordStore {

    private val memoryFallback = linkedMapOf<String, Pair<Double, String>>()

    override suspend fun getAllProjectJsons(): List<String> {
        if (!hasIndexedDb()) {
            return memoryFallback.entries
                .sortedByDescending { it.value.first }
                .map { it.value.second }
        }
        val array = idbGetAllJs(dbName, storeName).await<JsArray<JsString>>()
        return List(array.length) { index -> array[index]?.toString().orEmpty() }
            .filter { it.isNotBlank() }
    }

    override suspend fun getProjectJson(id: String): String? {
        if (!hasIndexedDb()) return memoryFallback[id]?.second
        return idbGetByIdJs(dbName, storeName, id).await<JsString?>()?.toString()
    }

    override suspend fun putProject(id: String, updatedAtEpochMs: Double, projectJson: String) {
        if (!hasIndexedDb()) {
            memoryFallback[id] = updatedAtEpochMs to projectJson
            return
        }
        idbPutJs(dbName, storeName, id, updatedAtEpochMs, projectJson).await<JsAny?>()
    }

    override suspend fun deleteProject(id: String) {
        if (!hasIndexedDb()) {
            memoryFallback.remove(id)
            return
        }
        idbDeleteJs(dbName, storeName, id).await<JsAny?>()
    }

    override suspend fun count(): Int {
        if (!hasIndexedDb()) return memoryFallback.size
        return idbCountJs(dbName, storeName).await<JsNumber>().toInt()
    }
}

private fun hasIndexedDb(): Boolean = hasIndexedDbJs().toBoolean()

private fun hasIndexedDbJs(): JsBoolean = js(
    """(() => typeof indexedDB !== 'undefined' && indexedDB !== null)()"""
)

private fun idbGetAllJs(dbName: String, storeName: String): Promise<JsArray<JsString>> = js(
    """
    new Promise((resolve, reject) => {
        const req = indexedDB.open(dbName, 2);
        req.onupgradeneeded = (e) => {
            const db = e.target.result;
            if (!db.objectStoreNames.contains(storeName)) {
                const store = db.createObjectStore(storeName, { keyPath: 'id' });
                store.createIndex('updatedAtEpochMs', 'updatedAtEpochMs', { unique: false });
            }
            if (!db.objectStoreNames.contains('media_blobs')) {
                db.createObjectStore('media_blobs', { keyPath: 'key' });
            }
        };
        req.onerror = () => reject(req.error);
        req.onsuccess = () => {
            const db = req.result;
            const tx = db.transaction(storeName, 'readonly');
            const store = tx.objectStore(storeName);
            const allReq = store.getAll();
            allReq.onerror = () => reject(allReq.error);
            allReq.onsuccess = () => {
                const rows = (allReq.result || []).slice();
                rows.sort((a, b) => (b.updatedAtEpochMs || 0) - (a.updatedAtEpochMs || 0));
                resolve(rows.map(r => r.projectJson));
            };
        };
    })
    """
)

private fun idbGetByIdJs(dbName: String, storeName: String, id: String): Promise<JsString?> = js(
    """
    new Promise((resolve, reject) => {
        const req = indexedDB.open(dbName, 2);
        req.onupgradeneeded = (e) => {
            const db = e.target.result;
            if (!db.objectStoreNames.contains(storeName)) {
                const store = db.createObjectStore(storeName, { keyPath: 'id' });
                store.createIndex('updatedAtEpochMs', 'updatedAtEpochMs', { unique: false });
            }
            if (!db.objectStoreNames.contains('media_blobs')) {
                db.createObjectStore('media_blobs', { keyPath: 'key' });
            }
        };
        req.onerror = () => reject(req.error);
        req.onsuccess = () => {
            const db = req.result;
            const tx = db.transaction(storeName, 'readonly');
            const getReq = tx.objectStore(storeName).get(id);
            getReq.onerror = () => reject(getReq.error);
            getReq.onsuccess = () => resolve(getReq.result ? getReq.result.projectJson : null);
        };
    })
    """
)

private fun idbPutJs(
    dbName: String,
    storeName: String,
    id: String,
    updatedAtEpochMs: Double,
    projectJson: String
): Promise<JsAny?> = js(
    """
    new Promise((resolve, reject) => {
        const req = indexedDB.open(dbName, 2);
        req.onupgradeneeded = (e) => {
            const db = e.target.result;
            if (!db.objectStoreNames.contains(storeName)) {
                const store = db.createObjectStore(storeName, { keyPath: 'id' });
                store.createIndex('updatedAtEpochMs', 'updatedAtEpochMs', { unique: false });
            }
            if (!db.objectStoreNames.contains('media_blobs')) {
                db.createObjectStore('media_blobs', { keyPath: 'key' });
            }
        };
        req.onerror = () => reject(req.error);
        req.onsuccess = () => {
            const db = req.result;
            const tx = db.transaction(storeName, 'readwrite');
            tx.oncomplete = () => resolve(null);
            tx.onerror = () => reject(tx.error);
            tx.objectStore(storeName).put({ id, updatedAtEpochMs, projectJson });
        };
    })
    """
)

private fun idbDeleteJs(dbName: String, storeName: String, id: String): Promise<JsAny?> = js(
    """
    new Promise((resolve, reject) => {
        const req = indexedDB.open(dbName, 2);
        req.onupgradeneeded = (e) => {
            const db = e.target.result;
            if (!db.objectStoreNames.contains(storeName)) {
                const store = db.createObjectStore(storeName, { keyPath: 'id' });
                store.createIndex('updatedAtEpochMs', 'updatedAtEpochMs', { unique: false });
            }
            if (!db.objectStoreNames.contains('media_blobs')) {
                db.createObjectStore('media_blobs', { keyPath: 'key' });
            }
        };
        req.onerror = () => reject(req.error);
        req.onsuccess = () => {
            const db = req.result;
            const tx = db.transaction(storeName, 'readwrite');
            tx.oncomplete = () => resolve(null);
            tx.onerror = () => reject(tx.error);
            tx.objectStore(storeName).delete(id);
        };
    })
    """
)

private fun idbCountJs(dbName: String, storeName: String): Promise<JsNumber> = js(
    """
    new Promise((resolve, reject) => {
        const req = indexedDB.open(dbName, 2);
        req.onupgradeneeded = (e) => {
            const db = e.target.result;
            if (!db.objectStoreNames.contains(storeName)) {
                const store = db.createObjectStore(storeName, { keyPath: 'id' });
                store.createIndex('updatedAtEpochMs', 'updatedAtEpochMs', { unique: false });
            }
            if (!db.objectStoreNames.contains('media_blobs')) {
                db.createObjectStore('media_blobs', { keyPath: 'key' });
            }
        };
        req.onerror = () => reject(req.error);
        req.onsuccess = () => {
            const db = req.result;
            const tx = db.transaction(storeName, 'readonly');
            const countReq = tx.objectStore(storeName).count();
            countReq.onerror = () => reject(countReq.error);
            countReq.onsuccess = () => resolve(countReq.result || 0);
        };
    })
    """
)
