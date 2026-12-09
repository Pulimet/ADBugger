package ui.navigation.sidebar

/** Pages that have iOS content. It grows as each page gains iOS support. */
object IosPages {
    val enabled: Set<MenuItemId> = setOf(MenuItemId.WELCOME, MenuItemId.DEVICES, MenuItemId.EMULATORS, MenuItemId.PACKAGES, MenuItemId.PERMISSIONS, MenuItemId.KEYBOARD, MenuItemId.GALLERY, MenuItemId.LOGS, MenuItemId.PROPS, MenuItemId.PERFORMANCE, MenuItemId.SETTINGS, MenuItemId.FILES, MenuItemId.DEVICE_CONTROLS, MenuItemId.PORTS, MenuItemId.SHELL, MenuItemId.MACROS, MenuItemId.CUSTOM_BUTTONS)
}
