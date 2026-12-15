package com.vakedit.core.mediaengine.picker

import com.vakedit.core.domain.port.LocalAudioItem
import com.vakedit.core.domain.port.LocalMediaAlbum
import com.vakedit.core.domain.port.LocalMediaItem
import com.vakedit.core.domain.port.MediaPickerPort
import com.vakedit.core.domain.port.MediaType
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import platform.AVFoundation.AVURLAsset
import platform.CoreMedia.CMTimeGetSeconds
import platform.Foundation.NSDate
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSSortDescriptor
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.timeIntervalSince1970
import platform.Photos.PHAsset
import platform.Photos.PHAssetCollection
import platform.Photos.PHAssetCollectionSubtypeAny
import platform.Photos.PHAssetCollectionTypeAlbum
import platform.Photos.PHAssetCollectionTypeSmartAlbum
import platform.Photos.PHAssetMediaTypeImage
import platform.Photos.PHAssetMediaTypeVideo
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHFetchOptions
import platform.Photos.PHPhotoLibrary
import kotlin.math.roundToLong

/**
 * 100% offline iOS gallery query backed by PhotoKit ([PHAsset] / [PHAssetCollection]).
 */
class IosMediaPicker : MediaPickerPort {

    override suspend fun hasMediaPermission(): Boolean {
        val status = PHPhotoLibrary.authorizationStatus()
        return status == PHAuthorizationStatusAuthorized || status == PHAuthorizationStatusLimited
    }

    override fun observeAlbums(): Flow<List<LocalMediaAlbum>> = flow {
        emit(queryAlbums())
    }.flowOn(Dispatchers.IO)

    override fun observeMedia(albumId: String?): Flow<List<LocalMediaItem>> = flow {
        emit(queryMedia(albumId))
    }.flowOn(Dispatchers.IO)

    override fun observeAudioFiles(): Flow<List<LocalAudioItem>> = flow {
        emit(queryImportedAudioFiles())
    }.flowOn(Dispatchers.IO)

    @OptIn(ExperimentalForeignApi::class)
    @Suppress("UNCHECKED_CAST")
    private fun queryImportedAudioFiles(): List<LocalAudioItem> {
        val docs = NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true)
            .firstOrNull() as? String ?: return emptyList()
        val audioDir = "$docs/imported_audio"
        val fm = NSFileManager.defaultManager
        if (!fm.fileExistsAtPath(audioDir)) return emptyList()
        val files = fm.contentsOfDirectoryAtPath(audioDir, error = null) as? List<String> ?: return emptyList()
        val supportedExt = setOf("mp3", "m4a", "wav", "aac", "ogg", "flac")
        return files.mapNotNull { fileName ->
            val ext = fileName.substringAfterLast('.', "").lowercase()
            if (ext !in supportedExt) return@mapNotNull null
            val fullPath = "$audioDir/$fileName"
            val url = NSURL.fileURLWithPath(fullPath)
            val asset = AVURLAsset.URLAssetWithURL(url, options = null)
            val durMs = (CMTimeGetSeconds(asset.duration) * 1000.0).roundToLong().coerceAtLeast(200L)
            LocalAudioItem(
                id = fullPath,
                uri = url.absoluteString ?: fullPath,
                title = fileName.substringBeforeLast('.'),
                artist = "Imported Audio",
                durationMs = durMs,
                mimeType = "audio/$ext"
            )
        }
    }

    private fun queryAlbums(): List<LocalMediaAlbum> {
        val albums = ArrayList<LocalMediaAlbum>()
        val types = listOf(PHAssetCollectionTypeSmartAlbum, PHAssetCollectionTypeAlbum)
        for (collectionType in types) {
            val collections = PHAssetCollection.fetchAssetCollectionsWithType(
                type = collectionType,
                subtype = PHAssetCollectionSubtypeAny,
                options = null
            )
            val count = collections.count.toInt()
            for (i in 0 until count) {
                val collection = collections.objectAtIndex(i.toULong()) as? PHAssetCollection ?: continue
                val assets = PHAsset.fetchAssetsInAssetCollection(collection, options = createMediaFetchOptions())
                val assetCount = assets.count.toInt()
                if (assetCount == 0) continue
                val coverAsset = assets.firstObject as? PHAsset
                albums.add(
                    LocalMediaAlbum(
                        id = collection.localIdentifier,
                        name = collection.localizedTitle ?: "Album",
                        itemCount = assetCount,
                        coverUri = coverAsset?.let { "${OfflineAssetResolver.PH_SCHEME}${it.localIdentifier}" }
                    )
                )
            }
        }
        return albums.distinctBy { it.id }.sortedByDescending { it.itemCount }
    }

    private fun queryMedia(albumId: String?): List<LocalMediaItem> {
        val options = createMediaFetchOptions()
        val fetchResult = if (albumId != null) {
            val collections = PHAssetCollection.fetchAssetCollectionsWithLocalIdentifiers(
                listOf(albumId),
                options = null
            )
            val collection = collections.firstObject as? PHAssetCollection ?: return emptyList()
            PHAsset.fetchAssetsInAssetCollection(collection, options = options)
        } else {
            PHAsset.fetchAssetsWithOptions(options)
        }

        val items = ArrayList<LocalMediaItem>()
        val count = fetchResult.count.toInt()
        for (i in 0 until count) {
            val asset = fetchResult.objectAtIndex(i.toULong()) as? PHAsset ?: continue
            val type = when (asset.mediaType) {
                PHAssetMediaTypeVideo -> MediaType.VIDEO
                PHAssetMediaTypeImage -> MediaType.IMAGE
                else -> continue
            }
            val durationMs = if (type == MediaType.VIDEO) {
                (asset.duration * 1000.0).roundToLong().coerceAtLeast(200L)
            } else {
                3_000L
            }
            val dateSec = (asset.creationDate as? NSDate)?.timeIntervalSince1970?.toLong() ?: 0L
            items.add(
                LocalMediaItem(
                    id = asset.localIdentifier,
                    uri = "${OfflineAssetResolver.PH_SCHEME}${asset.localIdentifier}",
                    type = type,
                    durationMs = durationMs,
                    width = asset.pixelWidth.toInt(),
                    height = asset.pixelHeight.toInt(),
                    dateAddedEpochSec = dateSec,
                    albumId = albumId ?: "recents",
                    albumName = if (albumId == null) "Recents" else "Album"
                )
            )
        }
        return items
    }

    private fun createMediaFetchOptions(): PHFetchOptions = PHFetchOptions().apply {
        sortDescriptors = listOf(NSSortDescriptor(key = "creationDate", ascending = false))
    }
}
