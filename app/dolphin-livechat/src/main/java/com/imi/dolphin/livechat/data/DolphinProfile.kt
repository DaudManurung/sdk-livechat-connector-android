package com.imi.dolphin.livechat.data

import android.os.Parcel
import android.os.Parcelable
import androidx.versionedparcelable.VersionedParcelize

data class DolphinProfile(
    val username: String?,
    val email: String,
    val phoneNumber: String?,
    val customerId: String?,
    val uid: String?
)
