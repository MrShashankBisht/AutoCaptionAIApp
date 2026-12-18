package com.vakedit.core.mediaengine.asset

import kotlinx.coroutines.await
import kotlin.js.JsAny
import kotlin.js.JsNumber
import kotlin.js.JsString
import kotlin.js.Promise
import kotlin.js.toInt

/**
 * Web (`wasmJsMain`) offline asset resolver supporting:
 * - `opfs://<key>` local Origin Private File System / IndexedDB media blobs
 * - `blob:` and `data:` browser-local URLs
 * - Bundled `composeResources` (`files/luts/...`, `files/audio/...`, `files/demo/...`) via [BundledAssetDelegate]
 */
actual class OfflineAssetResolver(
    private val delegate: BundledAssetDelegate? = null
) {
    private val objectUrlCache = linkedMapOf<String, String>()

    actual suspend fun readAssetBytes(assetPath: String): ByteArray? {
        delegate?.readBytes(assetPath)?.let { return it }

        if (assetPath.startsWith("opfs://")) {
            val key = assetPath.removePrefix("opfs://")
            val uint8 = readOpfsBytesJs(key).await<JsAny?>() ?: return null
            return uint8ToByteArray(uint8)
        }

        if (assetPath.startsWith("blob:") || assetPath.startsWith("data:")) {
            val uint8 = readLocalUrlBytesJs(assetPath).await<JsAny?>() ?: return null
            return uint8ToByteArray(uint8)
        }

        val resolvedUri = delegate?.resolveUri(assetPath) ?: return null
        val uint8 = readLocalUrlBytesJs(resolvedUri).await<JsAny?>() ?: return null
        return uint8ToByteArray(uint8)
    }

    actual suspend fun resolveLocalFileUri(assetPath: String): String? {
        if (assetPath.startsWith("blob:") || assetPath.startsWith("data:")) {
            return assetPath
        }
        objectUrlCache[assetPath]?.let { return it }

        if (assetPath.startsWith("opfs://")) {
            val key = assetPath.removePrefix("opfs://")
            val url = readOpfsObjectUrlJs(key).await<JsString?>()?.toString() ?: return null
            objectUrlCache[assetPath] = url
            return url
        }

        val bytes = readAssetBytes(assetPath)
        if (bytes != null && bytes.isNotEmpty()) {
            val mime = guessMimeType(assetPath)
            val uint8 = byteArrayToUint8(bytes)
            val objUrl = uint8ToObjectUrlJs(uint8, mime).toString()
            objectUrlCache[assetPath] = objUrl
            return objUrl
        }

        return delegate?.resolveUri(assetPath)
    }

    private fun guessMimeType(path: String): String {
        val lower = path.lowercase()
        return when {
            lower.endsWith(".mp4") || lower.endsWith(".m4v") -> "video/mp4"
            lower.endsWith(".webm") -> "video/webm"
            lower.endsWith(".mov") -> "video/quicktime"
            lower.endsWith(".mp3") -> "audio/mpeg"
            lower.endsWith(".wav") -> "audio/wav"
            lower.endsWith(".m4a") || lower.endsWith(".aac") -> "audio/mp4"
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            lower.endsWith(".cube") -> "text/plain"
            else -> "application/octet-stream"
        }
    }
}

internal fun byteArrayToUint8(bytes: ByteArray): JsAny {
    val arr = newUint8ArrayJs(bytes.size)
    for (i in bytes.indices) {
        setUint8Js(arr, i, bytes[i].toInt() and 0xFF)
    }
    return arr
}

internal fun uint8ToByteArray(arr: JsAny): ByteArray {
    val len = getUint8LengthJs(arr).toInt()
    return ByteArray(len) { idx -> getUint8ByteJs(arr, idx).toInt().toByte() }
}

private fun newUint8ArrayJs(size: Int): JsAny = js("new Uint8Array(size)")
private fun setUint8Js(arr: JsAny, index: Int, value: Int): Unit = js("arr[index] = value")
private fun getUint8LengthJs(arr: JsAny): JsNumber = js("arr.length")
private fun getUint8ByteJs(arr: JsAny, index: Int): JsNumber = js("arr[index]")

private fun uint8ToObjectUrlJs(arr: JsAny, mimeType: String): JsString =
    js("URL.createObjectURL(new Blob([arr], { type: mimeType }))")

private fun readLocalUrlBytesJs(url: String): Promise<JsAny?> = js(
    """
    (async () => {
        try {
            const resp = await fetch(url);
            if (!resp.ok) return null;
            return new Uint8Array(await resp.arrayBuffer());
        } catch (_e) {
            return null;
        }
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
                const fh = await dir.getFileHandle(key, { create: false });
                const file = await fh.getFile();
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
                    const rec = getReq.result;
                    resolve(rec && rec.blob ? URL.createObjectURL(rec.blob) : null);
                };
            };
        });
    })()
    """
)

private fun readOpfsBytesJs(key: String): Promise<JsAny?> = js(
    """
    (async () => {
        try {
            if (navigator && navigator.storage && navigator.storage.getDirectory) {
                const root = await navigator.storage.getDirectory();
                const dir = await root.getDirectoryHandle('vakedit_media', { create: false });
                const fh = await dir.getFileHandle(key, { create: false });
                const file = await fh.getFile();
                return new Uint8Array(await file.arrayBuffer());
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
                    const rec = getReq.result;
                    if (rec && rec.blob) {
                        resolve(new Uint8Array(await rec.blob.arrayBuffer()));
                    } else {
                        resolve(null);
                    }
                };
            };
        });
    })()
    """
)
