package com.vakedit.core.database.web

import kotlinx.coroutines.await
import kotlin.js.JsAny
import kotlin.js.JsBoolean
import kotlin.js.JsNumber
import kotlin.js.JsString
import kotlin.js.Promise
import kotlin.js.toInt

/**
 * Origin Private File System (OPFS) store for offline local media handles/blobs on Web (`wasmJs`),
 * with automatic IndexedDB `media_blobs` fallback when OPFS is unavailable.
 *
 * Media persisted under `opfs://<key>` survives page reloads completely offline without uploading
 * any data to a remote server.
 */
object OpfsMediaStore {

    const val OPFS_PREFIX = "opfs://"

    private val objectUrlCache = linkedMapOf<String, String>()

    fun isOpfsUri(uri: String): Boolean = uri.startsWith(OPFS_PREFIX)

    fun extractKey(uri: String): String = uri.removePrefix(OPFS_PREFIX)

    /**
     * Persists a JS `Blob` / `File` into OPFS under [key] and returns `"opfs://$key"`.
     */
    suspend fun storeBlob(key: String, blob: JsAny): String {
        val safeKey = sanitizeKey(key)
        storeBlobInternalJs(safeKey, blob).await<JsAny?>()
        val url = createObjectUrlFromBlobJs(blob).toString()
        objectUrlCache[safeKey] = url
        return "$OPFS_PREFIX$safeKey"
    }

    /**
     * Persists raw [bytes] into OPFS under [key] with [mimeType] and returns `"opfs://$key"`.
     */
    suspend fun storeBytes(key: String, bytes: ByteArray, mimeType: String = "application/octet-stream"): String {
        val uint8 = createUint8ArrayJs(bytes.size)
        for (i in bytes.indices) {
            setUint8ByteJs(uint8, i, bytes[i].toInt() and 0xFF)
        }
        val blob = uint8ArrayToBlobJs(uint8, mimeType)
        return storeBlob(key, blob)
    }

    /**
     * Resolves an `opfs://<key>` URI into a playable/readable `blob:` object URL, caching it
     * for the active session.
     */
    suspend fun resolveObjectUrl(uri: String): String? {
        if (!isOpfsUri(uri)) return uri
        val safeKey = sanitizeKey(extractKey(uri))
        objectUrlCache[safeKey]?.let { return it }
        val url = readOpfsObjectUrlJs(safeKey).await<JsString?>()?.toString() ?: return null
        objectUrlCache[safeKey] = url
        return url
    }

    /**
     * Reads raw bytes for an `opfs://<key>` URI.
     */
    suspend fun readBytes(uri: String): ByteArray? {
        if (!isOpfsUri(uri)) return null
        val safeKey = sanitizeKey(extractKey(uri))
        val uint8 = readOpfsUint8ArrayJs(safeKey).await<JsAny?>() ?: return null
        val length = getUint8LengthJs(uint8).toInt()
        return ByteArray(length) { index -> getUint8ByteJs(uint8, index).toInt().toByte() }
    }

    suspend fun exists(uri: String): Boolean {
        if (!isOpfsUri(uri)) return false
        val safeKey = sanitizeKey(extractKey(uri))
        return opfsExistsJs(safeKey).await<JsBoolean>().toBoolean()
    }

    suspend fun delete(uri: String) {
        if (!isOpfsUri(uri)) return
        val safeKey = sanitizeKey(extractKey(uri))
        objectUrlCache.remove(safeKey)?.let { revokeObjectUrlJs(it) }
        opfsDeleteJs(safeKey).await<JsAny?>()
    }

    private fun sanitizeKey(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "media_item" }
}

private fun createUint8ArrayJs(size: Int): JsAny = js("new Uint8Array(size)")

private fun setUint8ByteJs(arr: JsAny, index: Int, value: Int) {
    setUint8ByteRawJs(arr, index, value)
}

private fun setUint8ByteRawJs(arr: JsAny, index: Int, value: Int): Unit = js("arr[index] = value")

private fun getUint8LengthJs(arr: JsAny): JsNumber = js("arr.length")

private fun getUint8ByteJs(arr: JsAny, index: Int): JsNumber = js("arr[index]")

private fun uint8ArrayToBlobJs(arr: JsAny, mimeType: String): JsAny =
    js("new Blob([arr], { type: mimeType })")

private fun createObjectUrlFromBlobJs(blob: JsAny): JsString = js("URL.createObjectURL(blob)")

private fun revokeObjectUrlJs(url: String): Unit = js("URL.revokeObjectURL(url)")

private fun storeBlobInternalJs(key: String, blob: JsAny): Promise<JsAny?> = js(
    """
    (async () => {
        try {
            if (navigator && navigator.storage && navigator.storage.getDirectory) {
                const root = await navigator.storage.getDirectory();
                const dir = await root.getDirectoryHandle('vakedit_media', { create: true });
                const fileHandle = await dir.getFileHandle(key, { create: true });
                if (fileHandle.createWritable) {
                    const writable = await fileHandle.createWritable();
                    await writable.write(blob);
                    await writable.close();
                    return null;
                }
            }
        } catch (_e) {}
        return new Promise((resolve, reject) => {
            const req = indexedDB.open('vakedit_projects_db', 2);
            req.onupgradeneeded = (e) => {
                const db = e.target.result;
                if (!db.objectStoreNames.contains('projects')) {
                    const store = db.createObjectStore('projects', { keyPath: 'id' });
                    store.createIndex('updatedAtEpochMs', 'updatedAtEpochMs', { unique: false });
                }
                if (!db.objectStoreNames.contains('media_blobs')) {
                    db.createObjectStore('media_blobs', { keyPath: 'key' });
                }
            };
            req.onerror = () => reject(req.error);
            req.onsuccess = () => {
                const db = req.result;
                const tx = db.transaction('media_blobs', 'readwrite');
                tx.oncomplete = () => resolve(null);
                tx.onerror = () => reject(tx.error);
                tx.objectStore('media_blobs').put({ key, blob });
            };
        });
    })()
    """
)

private fun readOpfsObjectUrlJs(key: String): Promise<JsString?> = js(
    """
    (async () => {
        try {
            if (navigator && navigator.storage && navigator.storage.getDirectory) {
                const root = await navigator.storage.getDirectory();
                const dir = await root.getDirectoryHandle('vakedit_media', { create: false });
                const fileHandle = await dir.getFileHandle(key, { create: false });
                const file = await fileHandle.getFile();
                return URL.createObjectURL(file);
            }
        } catch (_e) {}
        return new Promise((resolve) => {
            if (typeof indexedDB === 'undefined') { resolve(null); return; }
            const req = indexedDB.open('vakedit_projects_db', 2);
            req.onerror = () => resolve(null);
            req.onsuccess = () => {
                const db = req.result;
                if (!db.objectStoreNames.contains('media_blobs')) { resolve(null); return; }
                const tx = db.transaction('media_blobs', 'readonly');
                const getReq = tx.objectStore('media_blobs').get(key);
                getReq.onerror = () => resolve(null);
                getReq.onsuccess = () => {
                    const record = getReq.result;
                    resolve(record && record.blob ? URL.createObjectURL(record.blob) : null);
                };
            };
        });
    })()
    """
)

private fun readOpfsUint8ArrayJs(key: String): Promise<JsAny?> = js(
    """
    (async () => {
        try {
            if (navigator && navigator.storage && navigator.storage.getDirectory) {
                const root = await navigator.storage.getDirectory();
                const dir = await root.getDirectoryHandle('vakedit_media', { create: false });
                const fileHandle = await dir.getFileHandle(key, { create: false });
                const file = await fileHandle.getFile();
                const buf = await file.arrayBuffer();
                return new Uint8Array(buf);
            }
        } catch (_e) {}
        return new Promise((resolve) => {
            if (typeof indexedDB === 'undefined') { resolve(null); return; }
            const req = indexedDB.open('vakedit_projects_db', 2);
            req.onerror = () => resolve(null);
            req.onsuccess = () => {
                const db = req.result;
                if (!db.objectStoreNames.contains('media_blobs')) { resolve(null); return; }
                const tx = db.transaction('media_blobs', 'readonly');
                const getReq = tx.objectStore('media_blobs').get(key);
                getReq.onerror = () => resolve(null);
                getReq.onsuccess = async () => {
                    const record = getReq.result;
                    if (record && record.blob) {
                        const buf = await record.blob.arrayBuffer();
                        resolve(new Uint8Array(buf));
                    } else {
                        resolve(null);
                    }
                };
            };
        });
    })()
    """
)

private fun opfsExistsJs(key: String): Promise<JsBoolean> = js(
    """
    (async () => {
        try {
            if (navigator && navigator.storage && navigator.storage.getDirectory) {
                const root = await navigator.storage.getDirectory();
                const dir = await root.getDirectoryHandle('vakedit_media', { create: false });
                await dir.getFileHandle(key, { create: false });
                return true;
            }
        } catch (_e) {}
        return false;
    })()
    """
)

private fun opfsDeleteJs(key: String): Promise<JsAny?> = js(
    """
    (async () => {
        try {
            if (navigator && navigator.storage && navigator.storage.getDirectory) {
                const root = await navigator.storage.getDirectory();
                const dir = await root.getDirectoryHandle('vakedit_media', { create: false });
                await dir.removeEntry(key);
            }
        } catch (_e) {}
        return null;
    })()
    """
)
