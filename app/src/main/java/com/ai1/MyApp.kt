package com.ai1

import android.app.Application
import com.ai1.models.Embedder
import com.ai1.models.NotesDb
import com.ai1.models.Yaad
import com.ai1.models.indexSoon
import com.ai1.models.openNotesDb
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.initialize

class MyApp : Application() {

    val notesDb: NotesDb by lazy { openNotesDb(this) }

    val tasksDb by lazy { com.ai1.models.openTasksDb(this) }
    fun getOrCreateEmbedder(): Embedder? = Yaad.getOrCreateEmbedder()

    override fun onCreate() {
        super.onCreate()

        Firebase.initialize(this)
        Firebase.appCheck.installAppCheckProviderFactory(
            if (BuildConfig.DEBUG) DebugAppCheckProviderFactory.getInstance()
            else PlayIntegrityAppCheckProviderFactory.getInstance()
        )
        Yaad.init(this)
        indexSoon(this)
    }
}