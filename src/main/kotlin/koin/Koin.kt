package koin

import terminal.Terminal
import terminal.process.Cmd
import terminal.CommandLauncher
import terminal.process.ProcessCreation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import utils.GlobalHotkeys
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module
import store.AppStore

fun appModule() = listOf(mainKoinModule)

val mainKoinModule = module {
    singleOf(::ProcessCreation)
    singleOf(::Cmd)
    singleOf(::CommandLauncher)
    singleOf(::Terminal)
    single { CoroutineScope(Dispatchers.IO + SupervisorJob()) }

    // Native hook callbacks arrive on the hook thread; hand them to the UI thread
    single {
        val scope = get<CoroutineScope>()
        AppStore(get(), scope) { onTriggered ->
            GlobalHotkeys { shortcut -> scope.launch(Dispatchers.Main) { onTriggered(shortcut) } }
        }
    }

}

