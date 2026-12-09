package koin

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module
import pref.CustomButtonStore
import pref.DeepLinkStore
import pref.IntentStore
import pref.MacroStore
import pref.MockLocationStore
import pref.ProfileStore
import pref.ShortcutStore
import store.AppStore
import terminal.CommandLauncher
import terminal.Terminal
import terminal.ios.IosTerminal
import terminal.process.Cmd
import terminal.process.ProcessCreation
import utils.GlobalHotkeys
import utils.PlatformX

val mainKoinModule = module {
    singleOf(::ProcessCreation)
    singleOf(::Cmd)
    singleOf(::CommandLauncher)
    singleOf(::Terminal)
    single { IosTerminal(get()) }
    single { CoroutineScope(Dispatchers.IO + SupervisorJob()) }

    // Stores keep their default preference nodes; registering them lets tests swap them
    single { MacroStore() }
    single { CustomButtonStore() }
    single { DeepLinkStore() }
    single { MockLocationStore() }
    single { IntentStore() }
    single { ProfileStore() }
    single { ShortcutStore() }

    // Native hook callbacks arrive on the hook thread; hand them to the UI thread
    single {
        val scope = get<CoroutineScope>()
        AppStore(get(), scope, get(), get(), get(), get(), get(), get(), get(), PlatformX.isMac, get()) { onTriggered ->
            GlobalHotkeys { shortcut -> scope.launch(Dispatchers.Main) { onTriggered(shortcut) } }
        }
    }
}

fun appModule() = listOf(mainKoinModule)
