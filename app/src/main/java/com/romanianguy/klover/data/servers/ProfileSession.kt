package com.romanianguy.klover.data.servers

import com.romanianguy.klover.data.profiles.ProfileStore
import com.romanianguy.klover.data.session.Session
import com.romanianguy.klover.data.session.SessionHolder

// the login of a saved profile that is not the signed-in one. Renewed tokens go back to the profile; a refusal only stops
// this connection, it never signs the person out of the one they are using
class ProfileSession(private val key: String, private val profiles: ProfileStore) : SessionHolder {
    @Volatile
    var refused = false
        private set

    override val current: Session? get() = if (refused) null else profiles.session(key)

    override suspend fun updateTokens(token: String, refreshToken: String?) = profiles.updateTokens(key, token, refreshToken)

    override suspend fun signOut() {
        refused = true
    }
}
