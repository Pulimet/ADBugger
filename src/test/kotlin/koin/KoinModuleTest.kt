package koin

import org.koin.dsl.koinApplication
import org.koin.dsl.module
import store.AppStore
import terminal.CommandLauncher
import terminal.Terminal
import kotlin.test.Test
import kotlin.test.assertSame

class KoinModuleTest {
    @Test
    fun `module graph resolves and shares singletons`() {
        val app = koinApplication { modules(mainKoinModule) }
        val koin = app.koin
        assertSame(koin.get<Terminal>(), koin.get<Terminal>())
        assertSame(koin.get<terminal.ios.IosTerminal>(), koin.get<terminal.ios.IosTerminal>())
        assertSame(koin.get<CommandLauncher>(), koin.get<CommandLauncher>())
        assertSame(koin.get<pref.MacroStore>(), koin.get<pref.MacroStore>())
        app.close()
    }

    @Test
    fun `app store receives the registered stores`() {
        val macros = pref.MacroStore()
        val app = koinApplication {
            modules(mainKoinModule, module { single { macros } })
        }
        assertSame(macros, app.koin.get<AppStore>().macroStore)
        app.close()
    }
}
