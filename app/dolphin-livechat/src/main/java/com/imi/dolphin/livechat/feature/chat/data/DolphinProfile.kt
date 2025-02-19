package com.imi.dolphin.livechat.feature.chat.data

import android.os.Parcel
import android.os.Parcelable
import androidx.versionedparcelable.VersionedParcelize

@VersionedParcelize
data class DolphinProfile(
    val username: String?,
    val email: String,
    val phoneNumber: String?,
    val customerId: String?,
    val uid: String?
) : Parcelable {
    constructor(parcel: Parcel) : this(
        parcel.readString(),
        parcel.readString().toString(),
        parcel.readString(),
        parcel.readString(),
        parcel.readString()
    ) {
    }

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeString(username)
        parcel.writeString(email)
        parcel.writeString(phoneNumber)
        parcel.writeString(customerId)
        parcel.writeString(uid)
    }

    override fun describeContents(): Int {
        return 0
    }

    companion object CREATOR : Parcelable.Creator<DolphinProfile> {
        override fun createFromParcel(parcel: Parcel): DolphinProfile {
            return DolphinProfile(parcel)
        }

        override fun newArray(size: Int): Array<DolphinProfile?> {
            return arrayOfNulls(size)
        }
    }
}
