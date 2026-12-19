package app.bettercast

import android.app.Application
import app.bettercast.data.LibraryStore
import app.bettercast.service.CastRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BetterCastApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val library = LibraryStore(this)
        CastRuntime.library = library
        CoroutineScope(Dispatchers.IO).launch { library.load() } // never block startup on provider queries
    }
}
