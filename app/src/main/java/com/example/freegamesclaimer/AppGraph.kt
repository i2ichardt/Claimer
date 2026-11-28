package com.example.freegamesclaimer

import android.content.Context
import com.example.freegamesclaimer.data.AppRepository
import com.example.freegamesclaimer.store.ClaimEngine
import com.example.freegamesclaimer.vault.SecureVault

object AppGraph {
    lateinit var repo: AppRepository
        private set
    lateinit var vault: SecureVault
        private set
    lateinit var engine: ClaimEngine
        private set

    fun init(context: Context) {
        if (::repo.isInitialized) return
        val app = context.applicationContext
        repo = AppRepository(app)
        vault = SecureVault(app)
        engine = ClaimEngine(repo, vault)
    }
}
