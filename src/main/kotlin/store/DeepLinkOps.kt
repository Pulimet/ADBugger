package store

import kotlinx.coroutines.launch
import model.DeepLink
import model.DeviceProfile
import model.IntentSpec
import model.SavedIntent
import store.AppStore.Companion.PACKAGE_NONE

interface DeepLinkOps : StoreContext {
    fun onOpenDeepLink(url: String) {
        if (url.trim().isEmpty()) {
            log("Please enter deep link url")
            return
        }
        if (state.selectedPackage == PACKAGE_NONE) {
            log("Please select package before")
            return
        }
        launch { terminal.openDeepLink(state.selectedTargetsList, url, state.selectedPackage) }
    }

    // Returns false when the link was not saved
    fun saveDeepLink(link: DeepLink, replacedTitle: String? = null): Boolean {
        val trimmed = DeepLink(link.title.trim(), link.url.trim())
        if (trimmed.title.isEmpty() || trimmed.url.isEmpty()) {
            log("Deep link needs a title and a url")
            return false
        }
        if (!deepLinkStore.save(trimmed)) {
            log("Deep link is too long")
            return false
        }
        if (replacedTitle != null && replacedTitle != trimmed.title) deepLinkStore.delete(replacedTitle)
        setState { copy(savedDeepLinks = deepLinkStore.loadAll()) }
        return true
    }

    fun deleteDeepLink(title: String) {
        deepLinkStore.delete(title)
        setState { copy(savedDeepLinks = deepLinkStore.loadAll()) }
    }

    fun sendIntent(spec: IntentSpec) {
        spec.validate()?.let { log(it); return }
        launch { terminal.sendIntent(state.selectedTargetsList, spec.command()) }
    }

    // Returns false when the intent was not saved
    fun saveIntent(title: String, spec: IntentSpec, replacedTitle: String? = null): Boolean {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) {
            log("Intent needs a title")
            return false
        }
        if (!intentStore.save(SavedIntent(trimmed, spec))) {
            log("Intent is too long")
            return false
        }
        if (replacedTitle != null && replacedTitle != trimmed) intentStore.delete(replacedTitle)
        setState { copy(savedIntents = intentStore.loadAll()) }
        return true
    }

    fun deleteIntent(title: String) {
        intentStore.delete(title)
        setState { copy(savedIntents = intentStore.loadAll()) }
    }

    /** The profile whose serials are exactly the selected targets, or null. */
    val activeProfile: DeviceProfile?
        get() = state.profiles.firstOrNull { it.serials.isNotEmpty() && it.serials.toSet() == state.selectedTargetsList.toSet() }

    // Returns false when the profile was not saved
    fun saveProfile(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || state.selectedTargetsList.isEmpty()) {
            log("Select at least one target and enter a profile name")
            return false
        }
        if (trimmed.any { it == ',' } || !profileStore.save(DeviceProfile(trimmed, state.selectedTargetsList))) {
            log("Profile name or targets are not valid")
            return false
        }
        setState { copy(profiles = profileStore.loadAll()) }
        return true
    }

    fun deleteProfile(name: String) {
        profileStore.delete(name)
        setState { copy(profiles = profileStore.loadAll()) }
    }

    /** Selects the profile's targets that are connected right now. */
    fun applyProfile(name: String) {
        val profile = state.profiles.firstOrNull { it.name == name } ?: return
        val connected = profile.serials.filter { serial -> state.targetsList.any { it.serial == serial } }
        if (connected.isEmpty()) {
            log("Profile \"$name\": none of its targets is connected")
            return
        }
        setState { copy(selectedTargetsList = connected) }
        selectedTargetsPref = connected
        val missing = profile.serials.size - connected.size
        log("Profile \"$name\": ${connected.size} target(s) selected" + if (missing > 0) ", $missing not connected" else "")
    }

    fun switchToNextProfile() {
        val next = DeviceProfile.next(state.profiles, activeProfile)
        if (next == null) {
            log("No device profiles saved")
            return
        }
        applyProfile(next.name)
    }
}
