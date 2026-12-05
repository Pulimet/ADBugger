package terminal.commands

import model.ExtraType
import model.Extras
import model.RunEmulatorParams
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import utils.PlatformX

class CommandsTest {
    @Test
    fun `system image installation validates values and builds a quoted command`() {
        val image = EmulatorCommands.systemImageId("35", "google_apis", "arm64-v8a")
        assertEquals("system-images;android-35;google_apis;arm64-v8a", image)
        assertNull(EmulatorCommands.systemImageId("35; echo", "google_apis", "arm64-v8a"))
        assertNull(EmulatorCommands.systemImageId("35", "", "arm64-v8a"))
        assertNull(EmulatorCommands.systemImageId("35", "google_apis", "x86_64;echo"))
        val command = EmulatorCommands.getInstallSystemImage("/SDK path/", image!!)
        val expected = if (PlatformX.isWindows) "\"/SDK path/sdkmanager.bat\"" else "'/SDK path/sdkmanager'"
        assertTrue(command.startsWith("$expected --install \"$image\""))
    }

    @Test
    fun `emulator extra args and avd commands`() {
        assertTrue(
            EmulatorCommands.getLaunchEmulator("a", RunEmulatorParams(extraArgs = " -gpu host ")).endsWith(" -gpu host")
        )
        assertEquals("avdmanager delete avd -n a", EmulatorCommands.getDeleteAvd("a"))
        assertEquals(
            "echo no | \"/sdk/avdmanager\" create avd --force -n a -k \"img\" -d pixel",
            EmulatorCommands.getCreateAvd("/sdk/", "a", "img", "pixel")
        )
        assertTrue(EmulatorCommands.isValidAvdName("Pixel_4.API-30"))
        assertTrue(!EmulatorCommands.isValidAvdName("a; rm -rf /"))
    }

    @Test
    fun `adb commands`() {
        assertEquals("adb devices", Commands.getDeviceList())
        val dir = java.io.File("/tmp/out")
        assertEquals("pull /sdcard/f.png ${utils.ShellQuote.host("/tmp/out/f.png")}", Commands.getAdbPull("f.png", dir))
        assertEquals("getprop", Commands.getDeviceProps())
        assertEquals("pm list features", Commands.getDeviceFeatures())
        assertEquals("monkey -p a.b -c android.intent.category.LAUNCHER 1", Commands.getLaunchCommand("a.b"))
        assertEquals("adb start-server", Commands.getAdbStartServer())
        assertEquals("adb kill-server", Commands.getAdbKillServer())
        assertEquals("usb", Commands.getAdbUsb())
        assertEquals("tcpip 5555", Commands.getAdbTcpIp("5555"))
        assertEquals("adb connect 1.2.3.4:5555", Commands.getAdbConnect("1.2.3.4", "5555"))
        assertEquals("adb disconnect 1.2.3.4:5555", Commands.getAdbDisconnect("1.2.3.4", "5555"))
        assertEquals("adb pair 1.2.3.4:1 123456", Commands.getAdbPair("1.2.3.4", "1", "123456"))
        assertEquals("adb disconnect", Commands.getAdbDisconnectAll())
        assertTrue(Commands.getDeviceIp().startsWith("ip addr show wlan0"))
    }

    @Test
    fun `am commands`() {
        assertEquals("am start -a android.intent.action.MAIN -c android.intent.category.HOME", AmCommands.getShowHome())
        assertEquals("am start com.android.settings", AmCommands.getShowSettings())
        assertEquals("am force-stop  p", AmCommands.getCloseCommand("p"))
        assertEquals(
            "am start -W -a android.intent.action.VIEW -d \"http://x\" p",
            AmCommands.getOpenDeepLink("http://x", "p")
        )
        assertEquals(AmCommands.typesLists.size, AmCommands.typesListsDetails.size)
    }

    @Test
    fun `open package maps every extra type`() {
        val extras = listOf(
            Extras("a", "1", ExtraType.STRING), Extras("b", "2", ExtraType.INT),
            Extras("c", "3", ExtraType.LONG), Extras("d", "4", ExtraType.FLOAT),
            Extras("e", "true", ExtraType.BOOLEAN), Extras("f", "u", ExtraType.URI),
        )
        assertEquals(
            "am start -n p/.A -a android.intent.action.VIEW -c android.intent.category.DEFAULT " +
                "--es a 1 --ei b 2 --el c 3 --ef d 4 --ez e true --eu f u",
            AmCommands.getOpenPackageCommand("p/.A", extras)
        )
        assertEquals(
            "am start -n p/.A -a android.intent.action.VIEW -c android.intent.category.DEFAULT ",
            AmCommands.getOpenPackageCommand("p/.A", emptyList())
        )
    }

    @Test
    fun `pm commands`() {
        assertEquals("pm clear p", PmCommands.getClearDataCommand("p"))
        assertEquals("pm path p", PmCommands.getApkPathCommand("p"))
        assertEquals("pm reset-permissions -p p", PmCommands.getRevokeAllPermissions("p"))
        assertEquals("pm list packages -3", PmCommands.getPackageList("-3"))
        assertEquals(PmCommands.optionsList.size, PmCommands.optionsListDetails.size)
    }

    @Test
    fun `permission normalization`() {
        assertEquals("CAMERA", PmCommands.normalizePermission("CAMERA"))
        assertEquals("CAMERA", PmCommands.normalizePermission("  android.permission.CAMERA "))
        assertEquals(
            "CAMERA",
            PmCommands.normalizePermission("<uses-permission android:name=\"android.permission.CAMERA\" />")
        )
        assertEquals("pm grant p android.permission.CAMERA", PmCommands.addSpecificPermission("p", "CAMERA"))
        assertEquals(
            "pm revoke p android.permission.CAMERA",
            PmCommands.revokeSpecificPermission("p", "android.permission.CAMERA")
        )
    }

    @Test
    fun `input commands`() {
        assertEquals("input keyevent 61", InputCommands.getPressTab())
        assertEquals("input keyevent 66", InputCommands.getPressEnter())
        assertEquals("input keyevent 26", InputCommands.getPressPower())
        assertEquals("input keyevent 19", InputCommands.getUp())
        assertEquals("input keyevent 20", InputCommands.getDown())
        assertEquals("input keyevent 21", InputCommands.getLeft())
        assertEquals("input keyevent 22", InputCommands.getRight())
        assertEquals("input keyevent 67", InputCommands.getDelete())
        assertEquals("input keyevent 4", InputCommands.getPressBack())
        assertEquals("input tap 10 20", InputCommands.getTap(10, 20))
        assertEquals("input swipe 1 2 3 4 300", InputCommands.getSwipe(1, 2, 3, 4, 300))
        assertEquals("input keyevent 187", InputCommands.getShowRecentApps())
        assertEquals("input keyevent 7", InputCommands.sendInputCommand(7))
        assertEquals("input text hi", InputCommands.sendTextCommand("hi"))
    }

    @Test
    fun `simple command groups`() {
        assertEquals("cmd uimode night no", CmdCommands.getDarkModeOff())
        assertEquals("cmd uimode night yes", CmdCommands.getDarkModeOn())
        assertEquals("cmd connectivity airplane-mode enable", CmdCommands.getAirplaneOn())
        assertEquals("cmd connectivity airplane-mode disable", CmdCommands.getAirplaneOff())
        assertEquals("cmd -w wifi set-wifi-enabled enabled", CmdCommands.getWifiOn())
        assertEquals("cmd -w wifi set-wifi-enabled disabled", CmdCommands.getWifiOff())
        assertEquals("emu network speed lte", EmulatorCommands.getNetworkSpeed("lte"))
        assertEquals("emu network delay gprs", EmulatorCommands.getNetworkDelay("gprs"))
        assertEquals(listOf(true, false), listOf("emulator-5554", "R5CT123").map(EmulatorCommands::isEmulatorSerial))
        assertEquals("install a.apk", ApkCommands.getAdbInstall("a.apk"))
        assertEquals("uninstall p", ApkCommands.getUninstallCommand("p"))
        assertEquals("settings put secure location_mode 3", SettingsCommands.getGpdOn())
        assertEquals("settings put secure location_mode 0", SettingsCommands.getGpsOff())
        assertEquals("settings put system font_scale 1.5", SettingsCommands.getChangeFontSize(1.5))
        assertEquals("wm density 300", WmCommands.getChangeDisplayDensity("300"))
        assertEquals("wm size 10x10", WmCommands.getChangeDisplaySize("10x10"))
        assertEquals("dumpsys package p | grep permission | grep granted=true", DumpsysCommands.getGrantedPermissions("p"))
        assertEquals(
            "dumpsys package | grep -i \"p\" | grep Activity",
            DumpsysCommands.getPackageActivities("p")
        )
    }

    @Test
    fun `content rotation commands`() {
        assertTrue(ContentCommands.getRotationAutoTurnOff().endsWith("accelerometer_rotation --bind value:i:0"))
        assertTrue(ContentCommands.getRotationAutoTurnOn().endsWith("accelerometer_rotation --bind value:i:1"))
        assertTrue(ContentCommands.getRotationPortrait().endsWith("user_rotation --bind value:i:0"))
        assertTrue(ContentCommands.getRotationLandscape().endsWith("user_rotation --bind value:i:1"))
        assertTrue(ContentCommands.getRotationUpSideDown().endsWith("user_rotation --bind value:i:2"))
        assertTrue(ContentCommands.getRotationLandscape2().endsWith("user_rotation --bind value:i:3"))
    }

    @Test
    fun `forward and reverse`() {
        assertEquals("reverse tcp:1 tcp:2", ForwardReverseCommands.adbReverse(1, 2))
        assertEquals("forward tcp:1 tcp:2", ForwardReverseCommands.adbForward(1, 2))
        assertEquals("reverse --list", ForwardReverseCommands.adbReverseList())
        assertEquals("forward --list", ForwardReverseCommands.adbForwardList())
        assertEquals("reverse --remove-all", ForwardReverseCommands.adbReverseListClear())
        assertEquals("forward --remove-all", ForwardReverseCommands.adbForwardListClear())
    }

    @Test
    fun `logcat command`() {
        assertEquals("adb -s S logcat \"ActivityTaskManager:V *:S\"", LogcatCommands.getListenForActivities("S"))
        assertEquals("adb logcat \"*:V\"", LogcatCommands.getLogCatCommand("", "", "", "V", ""))
        assertEquals("adb logcat \"*:V\"", LogcatCommands.getLogCatCommand("", "default", "threadtime", "V", ""))
        assertEquals(
            "adb -s S logcat -b crash -v brief \"Tag:E *:S\"",
            LogcatCommands.getLogCatCommand("S", "crash", "brief", "E", "Tag")
        )
        assertEquals(LogcatCommands.bufferList.size, LogcatCommands.bufferListDetails.size)
        assertEquals(LogcatCommands.formatLst.size, LogcatCommands.formatLstDetails.size)
        assertEquals(LogcatCommands.priorityLevelList.size, LogcatCommands.priorityLevelListDetails.size)
    }

    @Test
    fun `emulator simple commands and lists`() {
        assertEquals("emulator -list-avds", EmulatorCommands.getEmulatorList())
        assertEquals("emulator -avd X -wipe-data", EmulatorCommands.getWipeDataEmulatorByName("X"))
        assertEquals("emu kill", EmulatorCommands.getKillEmulatorBySerial())
        assertEquals("settings put global http_proxy h:1", EmulatorCommands.getSetProxy("h:1"))
        assertEquals("settings put global http_proxy :0", EmulatorCommands.getRemoveProxy())
        assertEquals("settings get global http_proxy", EmulatorCommands.getFetchProxy())
        assertEquals(EmulatorCommands.networkDelayList.size, EmulatorCommands.networkDelayListDetails.size)
        assertEquals(EmulatorCommands.networkSpeedList.size, EmulatorCommands.networkSpeedListDetails.size)
        assertEquals(EmulatorCommands.quickBootList.size, EmulatorCommands.quickBootListDetails.size)
        assertEquals(EmulatorCommands.touchList.size, EmulatorCommands.touchListDetails.size)
    }

    @Test
    fun `launch emulator defaults`() {
        assertEquals("emulator -avd X -netfast", EmulatorCommands.getLaunchEmulator("X", RunEmulatorParams()))
    }

    @Test
    fun `launch emulator with all options`() {
        val params = RunEmulatorParams(
            proxy = "h:1", ram = 2048, partition = 1000, latency = "gsm", speed = "lte",
            quickBoot = "-no-snapshot", touchMode = "multi-touch",
            bootAnimEnabled = false, audioEnabled = false,
        )
        assertEquals(
            "emulator -avd X -netdelay gsm -netspeed lte -http-proxy h:1 -memory 2048  -partition 1000 " +
                "-no-snapshot -no-boot-anim -noaudio -screen multi-touch",
            EmulatorCommands.getLaunchEmulator("X", params)
        )
    }

    @Test
    fun `launch emulator ignores out of range ram and partition`() {
        val cmd = EmulatorCommands.getLaunchEmulator("X", RunEmulatorParams(ram = 100, partition = 10))
        assertEquals("emulator -avd X -netfast", cmd)
    }

    @Test
    fun `file commands quote paths and use run-as`() {
        assertEquals("ls -la '/sdcard/My Files/'", terminal.commands.FileCommands.list("/sdcard/My Files", null))
        assertEquals("run-as com.example.app ls -la '/data/data/com.example.app/'", terminal.commands.FileCommands.list("/data/data/com.example.app/", "com.example.app"))
        assertEquals("rm -rf 'it'\\''s'", terminal.commands.FileCommands.delete("it's", null))
        assertEquals("run-as p cat '/a' > '/data/local/tmp/t'", terminal.commands.FileCommands.copyOut("/a", "/data/local/tmp/t", "p"))
    }

    @Test
    fun `package state commands target user 0`() {
        assertEquals("pm disable-user --user 0 a.b", PmCommands.disableUser("a.b"))
        assertEquals("pm enable a.b", PmCommands.enable("a.b"))
        assertEquals("pm uninstall --user 0 a.b", PmCommands.uninstallForUser("a.b"))
        assertEquals("pm install-existing a.b", PmCommands.installExisting("a.b"))
    }

    @Test
    fun `default app roles build commands and parse holders`() {
        assertEquals("cmd role get-role-holders --user 0 android.app.role.SMS", CmdCommands.getRoleHolders(model.DefaultRole.SMS.roleId))
        assertEquals("cmd role add-role-holder --user 0 android.app.role.HOME a.b", CmdCommands.addRoleHolder(model.DefaultRole.HOME.roleId, "a.b"))
        assertEquals("cmd package set-home-activity a.b/.Main", CmdCommands.setHomeActivity("a.b/.Main"))
        assertTrue(model.DefaultRole.isComponent("a.b/.Main"))
        assertEquals(listOf("a.b"), model.DefaultRole.parseHolders(listOf("", " a.b ", "[error]")))
    }

    @Test
    fun `mock location validates ranges and builds commands`() {
        assertEquals(40.5, model.MockLocations.parseLat(" 40.5 "))
        assertNull(model.MockLocations.parseLat("91"))
        assertNull(model.MockLocations.parseLon("-180.1"))
        assertNull(model.MockLocations.parseLon("abc"))
        assertEquals("emu geo fix 34.7 32.0", SettingsCommands.getEmuGeoFix(32.0, 34.7))
        assertEquals("appops set a.b android:mock_location allow", SettingsCommands.getAllowMockLocation("a.b"))
        assertEquals("am broadcast -a send.mock -e lon 2.0 -e lat 1.0", SettingsCommands.getMockBroadcast(1.0, 2.0))
    }

    @Test
    fun `settings list parser keeps equals signs, empty values and continuation lines`() {
        val entries = model.SettingsEntry.parseList(
            listOf("noise first", "b_key=a=b", "a_key=", "multi=line one", "line two", "")
        )
        assertEquals(listOf("a_key", "b_key", "multi"), entries.map { it.key })
        assertEquals("a=b", entries[1].value)
        assertEquals("", entries[0].value)
        assertEquals("line one\nline two", entries[2].value)
    }

    @Test
    fun `settings commands quote values and guard non system namespaces`() {
        assertEquals("settings put global 'k' 'it'\\''s'", SettingsCommands.put("global", "k", "it's"))
        assertEquals("settings delete secure 'k'", SettingsCommands.delete("secure", "k"))
        assertEquals("content query --uri 'content://sms/inbox'", ContentCommands.query("content://sms/inbox"))
        assertTrue(SettingsCommands.needsConfirmation("secure"))
        assertTrue(!SettingsCommands.needsConfirmation("system"))
    }

    @Test
    fun `stop all skips favorites and the keep list`() {
        val result = model.BackgroundApps.packagesToStop(
            listOf("a.one", "b.two", " c.three ", "a.one", ""),
            favorites = listOf("a.one"),
            keep = listOf("b.two"),
        )
        assertEquals(listOf("c.three"), result)
        assertEquals("am kill-all", AmCommands.getKillAll())
    }

    @Test
    fun `power controls clamp, parse and build commands`() {
        assertEquals(1, model.PowerControls.clampVolume(-3, 1, 7))
        assertEquals(7, model.PowerControls.clampVolume(99, 1, 7))
        assertEquals(45_000, model.PowerControls.parseTimeoutSeconds(" 45 "))
        assertEquals(Int.MAX_VALUE, model.PowerControls.parseTimeoutSeconds("999999999"))
        assertNull(model.PowerControls.parseTimeoutSeconds("0"))
        assertEquals(model.PowerControls.VolumeInfo(7, 0, 15), model.PowerControls.parseVolume(listOf("noise", "volume is 7 in range [0..15]")))
        assertTrue(model.PowerControls.looksFailed(listOf("Error: Unknown command: volume")))
        assertEquals("svc power stayon usb", SettingsCommands.stayOn("usb"))
        assertEquals("settings put system screen_off_timeout 30000", SettingsCommands.setScreenTimeout(30_000))
        assertEquals("cmd media_session volume --stream 3 --set 4", CmdCommands.setVolume(3, 4))
        assertEquals("dumpsys deviceidle disable", DumpsysCommands.doze(false))
    }

    @Test
    fun `hotspot validation and network parsers`() {
        assertNull(model.NetworkStatus.validateHotspot("net", "open", ""))
        assertNull(model.NetworkStatus.validateHotspot("net", "wpa2", "12345678"))
        assertTrue(model.NetworkStatus.validateHotspot("net", "wpa3", "short") != null)
        assertTrue(model.NetworkStatus.validateHotspot(" ", "open", "") != null)
        assertEquals("cmd wifi start-softap 'my net' wpa2 'pass1234'", CmdCommands.startSoftAp("my net", "wpa2", "pass1234"))
        assertEquals("cmd wifi start-softap 'x' open", CmdCommands.startSoftAp("x", "open", ""))
        assertEquals(true, model.NetworkStatus.parseWifiEnabled(listOf("Wifi is enabled", "Wi-Fi is enabled")))
        assertEquals(false, model.NetworkStatus.parseMobileData(listOf("0")))
        assertEquals("In service, Acme", model.NetworkStatus.parseTelephony(listOf("mServiceState=0 mOperatorAlphaLong=Acme, x")))
        assertEquals("Unknown", model.NetworkStatus.parseTelephony(listOf("nothing")))
    }

    @Test
    fun `component parser and commands`() {
        val dump = listOf(
            "Activity Resolver Table:",
            "  Non-Data Actions:",
            "      android.intent.action.MAIN:",
            "        1a2b3c com.example.app/.MainActivity filter 9f",
            "Receiver Resolver Table:",
            "  Non-Data Actions:",
            "        4d5e6f com.example.app/com.example.app.BootReceiver filter 1",
            "        7a8b9c com.other/.Nope filter 2",
            "Service Resolver Table:",
            "        0a0b0c com.example.app/.Sync\$Inner filter 3",
            "Registered ContentProviders:",
            "  com.example.app/.Data:",
            "Packages:",
            "  Package [com.example.app/.Ignored] (1):",
        )
        val parsed = model.PackageComponents.parse(dump, "com.example.app")
        assertEquals(
            listOf("com.example.app.MainActivity", "com.example.app.Sync\$Inner", "com.example.app.BootReceiver", "com.example.app.Data"),
            parsed.sortedBy { it.kind }.map { it.className },
        )
        assertEquals("pm disable 'com.example.app/.X\$Y'", PmCommands.setComponentEnabled("com.example.app/.X\$Y", false))
        assertEquals("am broadcast -n 'a/.B'", AmCommands.startComponent(model.ComponentKind.RECEIVER, "a/.B"))
        assertNull(AmCommands.startComponent(model.ComponentKind.PROVIDER, "a/.B"))
    }

    @Test
    fun `telephony commands escape and validate`() {
        assertEquals("+15551234567", TelephonyCommands.normalizeNumber(" +1 (555) 123-4567 "))
        assertNull(TelephonyCommands.normalizeNumber("123; reboot"))
        assertNull(TelephonyCommands.normalizeNumber("12"))
        assertEquals("am start -a android.intent.action.CALL -d tel:555", TelephonyCommands.call("555"))
        assertTrue(TelephonyCommands.addContact("O'Neil", "555").contains("-e name 'O'\\''Neil'"))
        assertTrue(TelephonyCommands.composeSms("555", "hi; rm -rf /").contains("--es sms_body 'hi; rm -rf /'"))
        assertEquals("pm clear com.android.providers.telephony", TelephonyCommands.clearMessages())
    }

    @Test
    fun `folder pull maps paths and skips unchanged files`() {
        val root = java.io.File("/tmp/pull")
        assertEquals(java.io.File("/tmp/pull/DCIM/a/b.jpg"), model.FolderPull.localFile(root, "/sdcard/DCIM", "/sdcard/DCIM/a/b.jpg"))
        assertEquals(java.io.File("/tmp/pull/DCIM/x"), model.FolderPull.localFile(root, "/sdcard/DCIM/", "/sdcard/DCIM/../x"))
        val file = java.io.File.createTempFile("pull", ".bin").apply { writeText("abcd"); deleteOnExit() }
        val stamp = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(java.util.Date(file.lastModified()))
        fun entry(size: Long, modified: String) = model.FileEntry("f", false, false, size, modified, "-rw-r--r--")
        assertTrue(model.FolderPull.shouldSkip(file, entry(4, stamp)))
        assertTrue(!model.FolderPull.shouldSkip(file, entry(5, stamp)))
        assertTrue(!model.FolderPull.shouldSkip(file, entry(4, "2001-01-01 00:00")))
        assertTrue(!model.FolderPull.shouldSkip(java.io.File("/nonexistent/x"), entry(4, stamp)))
    }

    @Test
    fun `network serials are detected`() {
        assertTrue(model.WirelessTargets.isNetworkSerial("192.168.1.20:5555"))
        assertTrue(model.WirelessTargets.isNetworkSerial("adb-R5CT123-abcDEF._adb-tls-connect._tcp"))
        assertTrue(!model.WirelessTargets.isNetworkSerial("emulator-5554"))
        assertTrue(!model.WirelessTargets.isNetworkSerial("R5CT1234ABC"))
        assertEquals(1, model.WirelessTargets.count(listOf("10.0.0.2:5555", "emulator-5554", "ABC")))
    }

    @Test
    fun `car mode and sensor privacy commands`() {
        assertEquals("cmd uimode car yes", CmdCommands.carMode(true))
        assertEquals("cmd uimode car no", CmdCommands.carMode(false))
        assertEquals("cmd sensor_privacy enable 0 camera", CmdCommands.sensorPrivacy("camera", true))
        assertEquals("cmd sensor_privacy disable 0 microphone", CmdCommands.sensorPrivacy("microphone", false))
        assertNull(CmdCommands.sensorPrivacy("camera; reboot", true))
        assertEquals("2 sensors: Accel, Gyro", model.SensorSummary.parse(listOf("0x00000001) Accel | Vendor | ver", "0x00000002) Gyro | V")))
        assertEquals("No sensor list available", model.SensorSummary.parse(listOf("x")))
    }

    @Test
    fun `folder pull summary and remote time`() {
        val state = model.FolderPullState(done = 5, total = 6, skipped = 2, failed = 1)
        assertEquals("Done: 2 pulled, 2 skipped, 1 failed of 6 files", model.FolderPull.summary(state, false))
        assertTrue(model.FolderPull.summary(state, true).startsWith("Cancelled: "))
        assertEquals(java.io.File("/tmp/pull/root/x"), model.FolderPull.localFile(java.io.File("/tmp/pull"), "/", "/x"))
        val bad = model.FileEntry("a", false, false, 1, "garbage", "-rw")
        assertEquals(null, model.FolderPull.remoteMillis(bad))
        assertTrue(model.FolderPull.remoteMillis(bad.copy(modified = "2024-01-02 03:04"))!! > 0)
    }
}
