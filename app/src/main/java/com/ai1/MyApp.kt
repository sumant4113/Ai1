package com.ai1

import android.app.Application
import com.ai1.models.Embedder
import com.ai1.models.NotesDb
import com.ai1.models.findEmbeddingModelFile
import com.ai1.models.openNotesDb
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.initialize
import java.io.File

class MyApp : Application() {

    val notesDb: NotesDb by lazy { openNotesDb(this) }

    private var sharedEmbedder: Embedder? = null

    fun getOrCreateEmbedder(): Embedder? {
        sharedEmbedder?.let { return it }
        val file = findEmbeddingModelFile(this) ?: return null
        val cache = File(cacheDir, "embedder_cache").apply { mkdirs() }
        return Embedder(file, cache).also { sharedEmbedder = it }
    }

    override fun onCreate() {
        super.onCreate()

        Firebase.initialize(this)
        Firebase.appCheck.installAppCheckProviderFactory(
            if (BuildConfig.DEBUG) DebugAppCheckProviderFactory.getInstance()
            else PlayIntegrityAppCheckProviderFactory.getInstance()
        )

    }
}