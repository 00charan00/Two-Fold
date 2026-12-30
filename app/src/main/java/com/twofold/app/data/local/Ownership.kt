package com.twofold.app.data.local

/**
 * True when a record is the other partner's "just me" item. Both partners can read those, but only their owner can change or
 * delete them (the security rules enforce it; the repositories check it first so nobody sends a write the server will refuse).
 * [scope] is the stored key (`shared` or `personal`).
 */
internal fun isPartnersPrivate(scope: String, ownerUid: String, me: String): Boolean = scope == "personal" && ownerUid != me
