package com.example

import android.app.Application
import com.example.data.local.ClinNoteDatabase
import com.example.data.local.ClinNoteRepository
import com.example.data.local.PenPreferencesRepository
import com.example.pdf.PdfRenderEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ClinNoteApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.applicationScope.launch {
            container.repository.ensureSeeded()
        }
    }
}

class AppContainer(application: Application) {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val database: ClinNoteDatabase = ClinNoteDatabase.getInstance(application)
    val renderEngine: PdfRenderEngine = PdfRenderEngine(application)
    val penPreferencesRepository: PenPreferencesRepository = PenPreferencesRepository(application)
    val repository: ClinNoteRepository = ClinNoteRepository(
        context = application,
        dao = database.clinNoteDao(),
        renderEngine = renderEngine
    )
}
