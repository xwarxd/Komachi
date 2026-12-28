package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

@Serializable
class BackupGallery(
    @ProtoNumber(1) val name: String,
    @ProtoNumber(2) val type: Long = 0,
    @ProtoNumber(3) val order: Long = 0,
    @ProtoNumber(4) val isMain: Boolean = false,
)
